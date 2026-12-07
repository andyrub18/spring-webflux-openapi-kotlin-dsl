package io.github.andyrub18.openapi.webflux

import io.github.andyrub18.openapi.internal.MappingUtils
import io.github.andyrub18.openapi.model.OperationSpec
import io.github.andyrub18.openapi.model.ParameterLocation
import org.springframework.core.io.Resource
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.web.reactive.function.server.HandlerFunction
import org.springframework.web.reactive.function.server.RequestPredicate
import org.springframework.web.reactive.function.server.RequestPredicates
import org.springframework.web.reactive.function.server.RouterFunction
import org.springframework.web.reactive.function.server.RouterFunctions
import org.springframework.web.reactive.function.server.ServerRequest
import reactor.core.publisher.Mono
import java.util.function.Function

/**
 * A route documented with `documents { }`: an HTTP method, the route's full Spring path pattern and its spec, and
 * the media types it [produces] and [consumes], which its `accept(...)` and `contentType(...)` predicates list,
 * as springdoc reads them from a functional route.
 */
internal data class DocumentedRoute(
    val method: HttpMethod,
    val path: String,
    val spec: OperationSpec,
    val produces: Set<String>,
    val consumes: Set<String>,
)

/**
 * The routes of this router function documented with `documents { }`, in the order Spring matches them.
 * A route inside `nest` gets the nest's path in front of its own. A route that matches several methods or
 * paths, such as `GET("/a") or POST("/b")`, gives one [DocumentedRoute] for each.
 *
 * A route's media types are those of its nests, unless it lists its own, and an `or` adds up the media types of
 * its alternatives. A negated predicate, such as `!accept(...)`, gives none.
 *
 * @throws IllegalStateException if a `documents { }` follows something other than a route, such as a
 * `nest`, or follows a route that matches every path or every HTTP method, or declares a path parameter
 * that isn't in the route's path
 */
internal fun RouterFunction<*>.documentedRoutes(): List<DocumentedRoute> =
    DocumentedRoutesVisitor().also { accept(it) }.routes

/** Collects documented routes as Spring visits a router function, nests included. */
private class DocumentedRoutesVisitor : RouterFunctions.Visitor {
    val routes = mutableListOf<DocumentedRoute>()

    /** What each enclosing nest matches, outermost first. */
    private val nests = ArrayDeque<List<Match>>()

    /** The attributes of the router function Spring visits next: it calls [attributes] just before. */
    private var attributes: Map<String, Any> = emptyMap()

    override fun attributes(attributes: Map<String, Any>) {
        this.attributes = attributes
    }

    override fun route(predicate: RequestPredicate, handlerFunction: HandlerFunction<*>) {
        val spec = takeSpec() ?: return
        val matches = (nests + listOf(predicate.matches()))
            .fold(listOf(Match.ANY)) { outer, inner -> outer.flatMap { o -> inner.mapNotNull { o.then(it) } } }
        // The media types of each method and path, in the order of the matches: an `or` adds them up
        val produces = LinkedHashMap<Pair<HttpMethod, String>, MutableSet<String>>()
        val consumes = HashMap<Pair<HttpMethod, String>, MutableSet<String>>()
        for (match in matches) {
            val path = checkNotNull(match.path) {
                "documents { } follows a route that matches every path, $predicate, so it has no path to be " +
                    "listed under"
            }
            val methods = checkNotNull(match.methods) {
                "documents { } follows a route that matches every HTTP method, $predicate: restrict it with GET, " +
                    "POST... or method(...)"
            }
            val variables = MappingUtils.pathVariables(path)
            spec.parameters.firstOrNull { it.location == ParameterLocation.PATH && it.name !in variables }?.let {
                error(
                    "documents { } declares pathParameter \"${it.name}\", but the route's path, $path, " +
                        "has no {${it.name}}"
                )
            }
            methods.forEach { method ->
                produces.getOrPut(method to path) { linkedSetOf() } += match.produces.orEmpty()
                consumes.getOrPut(method to path) { linkedSetOf() } += match.consumes.orEmpty()
            }
        }
        produces.forEach { (key, types) ->
            routes += DocumentedRoute(key.first, key.second, spec, types, consumes.getValue(key))
        }
    }

    override fun startNested(predicate: RequestPredicate) {
        check(takeSpec() == null) {
            "documents { } follows a nest, $predicate, instead of a route: put it right after the route it documents"
        }
        nests.addLast(predicate.matches())
    }

    override fun endNested(predicate: RequestPredicate) {
        nests.removeLast()
    }

    override fun resources(lookupFunction: Function<ServerRequest, Mono<Resource>>) {
        check(takeSpec() == null) { "documents { } follows resources(...), which can't be documented" }
    }

    override fun unknown(routerFunction: RouterFunction<*>) {
        check(takeSpec() == null) {
            "documents { } follows a router function whose routes Spring can't list, $routerFunction"
        }
    }

    /** The spec in the attributes of the router function being visited, which apply to it alone. */
    private fun takeSpec(): OperationSpec? =
        (attributes[OPERATION_ATTRIBUTE] as OperationSpec?).also { attributes = emptyMap() }
}

/**
 * Part of what a request predicate matches: some HTTP methods, a path pattern, and the media types of its
 * `accept(...)` and `contentType(...)` predicates, each null when the predicate doesn't restrict it.
 */
private data class Match(
    val methods: Set<HttpMethod>? = null,
    val path: String? = null,
    val produces: Set<String>? = null,
    val consumes: Set<String>? = null,
) {

    /**
     * Requests matching both this and [other], or null if none can: a path or media types in [other] replace this
     * one's.
     */
    fun and(other: Match): Match? {
        val methods = when {
            methods == null -> other.methods
            other.methods == null -> methods
            else -> methods intersect other.methods
        }
        if (methods != null && methods.isEmpty()) return null
        return Match(methods, other.path ?: path, other.produces ?: produces, other.consumes ?: consumes)
    }

    /** Requests matching [inner] inside a nest that matches this: the paths add up. */
    fun then(inner: Match): Match? =
        and(inner)?.copy(path = if (path != null && inner.path != null) path + inner.path else inner.path ?: path)

    companion object {
        val ANY = Match(null, null)
    }
}

/** What this predicate matches, one [Match] for each alternative of an `or`. */
private fun RequestPredicate.matches(): List<Match> =
    MatchVisitor().also { accept(it) }.result()

/**
 * Works out what a predicate matches as Spring visits it: `and`, `or` and `!` arrive as start, separator and
 * end calls around their operands.
 */
private class MatchVisitor : RequestPredicates.Visitor {
    private enum class Operator { AND, OR, NOT }

    private class Group(val operator: Operator) {
        val operands = mutableListOf<List<Match>>()
    }

    private val groups = ArrayDeque(listOf(Group(Operator.AND)))

    fun result(): List<Match> = combine(groups.single())

    private fun add(matches: List<Match>) {
        groups.last().operands += matches
    }

    private fun start(operator: Operator) = groups.addLast(Group(operator))

    private fun end() = add(combine(groups.removeLast()))

    private fun combine(group: Group): List<Match> = when (group.operator) {
        Operator.AND -> group.operands.fold(listOf(Match.ANY)) { all, operand ->
            all.flatMap { a -> operand.mapNotNull { a.and(it) } }
        }
        Operator.OR -> group.operands.flatten()
        // A negation matches requests of any method and path
        Operator.NOT -> listOf(Match.ANY)
    }

    override fun method(methods: Set<HttpMethod>) = add(listOf(Match(methods = methods)))

    override fun path(pattern: String) = add(listOf(Match(path = pattern)))

    /** Spring calls this for `accept(...)` and `contentType(...)` only: other header predicates are unknown. */
    override fun header(name: String, value: String) = add(
        listOf(
            when (name) {
                HttpHeaders.ACCEPT -> Match(produces = mediaTypes(value))
                HttpHeaders.CONTENT_TYPE -> Match(consumes = mediaTypes(value))
                else -> Match.ANY
            },
        ),
    )

    /** The media types in a header predicate's value: Spring gives one as it is, and several as `[a, b]`. */
    private fun mediaTypes(value: String): Set<String> =
        MediaType.parseMediaTypes(value.removeSurrounding("[", "]")).mapTo(linkedSetOf()) { it.toString() }

    // Query parameters, extensions and versions don't restrict the method, path or media types
    @Deprecated("Spring deprecates path extension predicates, but its visitor still calls this for them")
    override fun pathExtension(extension: String) = add(listOf(Match.ANY))

    override fun queryParam(name: String, value: String) = add(listOf(Match.ANY))

    override fun version(version: String) = add(listOf(Match.ANY))

    override fun unknown(predicate: RequestPredicate) = add(listOf(Match.ANY))

    override fun startAnd() = start(Operator.AND)

    override fun and() {}

    override fun endAnd() = end()

    override fun startOr() = start(Operator.OR)

    override fun or() {}

    override fun endOr() = end()

    override fun startNegate() = start(Operator.NOT)

    override fun endNegate() = end()
}
