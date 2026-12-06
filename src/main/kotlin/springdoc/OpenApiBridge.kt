package io.github.andyrub18.openapi.springdoc

import io.github.andyrub18.openapi.internal.MappingUtils
import io.github.andyrub18.openapi.model.DocumentSpec
import io.github.andyrub18.openapi.model.SecurityRequirementSpec
import io.github.andyrub18.openapi.webflux.DocumentedRoute
import io.github.andyrub18.openapi.webflux.documentedRoutes
import io.swagger.v3.core.converter.AnnotatedType
import io.swagger.v3.core.converter.ModelConverter
import io.swagger.v3.core.converter.ModelConverterContext
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.media.Schema
import io.swagger.v3.oas.models.Operation
import io.swagger.v3.oas.models.PathItem
import io.swagger.v3.oas.models.Paths
import io.swagger.v3.oas.models.responses.ApiResponse
import io.swagger.v3.oas.models.responses.ApiResponses
import org.springdoc.core.customizers.OpenApiCustomizer
import org.springdoc.core.models.GroupedOpenApi
import org.springdoc.core.properties.SpringDocConfigProperties
import org.springframework.beans.factory.SmartInitializingSingleton
import org.springframework.context.ApplicationContext
import org.springframework.context.ApplicationContextAware
import org.springframework.web.reactive.function.server.RouterFunction
import tools.jackson.databind.ObjectMapper

/**
 * Adds every route documented with `documents { }` to the OpenAPI document, with the schemas and examples
 * of its bodies. Spring Boot's auto-configuration registers it, unless the application declares its own,
 * created with [OpenApiFactory.bridge], to set what applies to the whole document.
 *
 * It reads the documented routes from the application's `RouterFunction` beans, as springdoc reads the
 * functional routes it lists itself, so the document holds the routes this application serves. springdoc
 * lists a functional route only when it carries springdoc's own annotations or route attributes, so this
 * customizer writes the paths itself. springdoc runs it after building the rest of the document. When
 * springdoc already has an operation for a route, the route's description is applied on top of it. Example
 * values are written as JSON by [objectMapper], the application's mapper. The security requirements of
 * [document] are added to the document's top-level `security`.
 *
 * Each document lists the routes springdoc's criteria select: the `springdoc.*` properties that select paths
 * and packages, and for a `GroupedOpenApi` group, the group's own. springdoc runs this customizer for the
 * default document only; the auto-configuration adds one for each group to the group's customizers.
 *
 * Once the application's beans are created, it checks that each `documents { }` follows a route that can be
 * documented, so that a misplaced one fails the application's startup, and that no two different security
 * schemes have the same name.
 *
 * It's also a swagger-core model converter, which springdoc registers as it does every `ModelConverter` bean:
 * it documents Kotlin's unsigned integers and `Byte` as the numbers Jackson writes, rather than as the JVM
 * types they compile to.
 */
public class OpenApiBridge internal constructor(
    objectMapper: ObjectMapper,
    private val document: DocumentSpec,
) : OpenApiCustomizer, ApplicationContextAware, SmartInitializingSingleton, ModelConverter {

    private val bridge = RouterOperationBridge(objectMapper)
    private var routerBeans: () -> List<RouterBean> = { emptyList() }
    private var springDocProperties: () -> SpringDocConfigProperties? = { null }

    /**
     * A bridge that documents [routerFunctions] instead of the application's router beans, each declared in the
     * package [packageOf] gives, and selects them with [springDocProperties] instead of the application's.
     */
    internal constructor(
        objectMapper: ObjectMapper,
        routerFunctions: List<RouterFunction<*>>,
        document: DocumentSpec = DocumentSpec(),
        springDocProperties: SpringDocConfigProperties? = null,
        packageOf: (RouterFunction<*>) -> String? = { null },
    ) : this(objectMapper, document) {
        routerBeans = { routerFunctions.map { RouterBean(it, packageOf(it)) } }
        this.springDocProperties = { springDocProperties }
    }

    override fun setApplicationContext(applicationContext: ApplicationContext) {
        routerBeans = { applicationContext.routerBeans() }
        springDocProperties = { applicationContext.getBeanProvider(SpringDocConfigProperties::class.java).ifAvailable }
    }

    override fun afterSingletonsInstantiated() {
        val routes = routerBeans().flatMap { it.routerFunction.documentedRoutes() }
        routes.forEach { operationMethod(it) }
        checkSchemeNames(document.security + routes.flatMap { it.spec.security.orEmpty() })
    }

    /** Writes the documented routes into springdoc's default document. */
    override fun customise(openApi: OpenAPI) {
        customise(openApi, RouteSelection.of(springDocProperties()))
    }

    /**
     * The customizer of [group]'s document, which writes into it the documented routes the group selects:
     * springdoc runs a group's own customizers there, and the global ones, which aren't told which group's
     * document they customize.
     */
    internal fun groupCustomizer(group: GroupedOpenApi): OpenApiCustomizer = OpenApiCustomizer { openApi ->
        customise(openApi, RouteSelection.of(springDocProperties(), group))
    }

    private fun customise(openApi: OpenAPI, selection: RouteSelection) {
        // Added to, not replacing, what the application or springdoc's properties set: springdoc runs
        // customizers in no set order
        val existing = openApi.security.orEmpty()
        val added = document.security.map { securityRequirement(it, openApi) }.filter { it !in existing }
        if (added.isNotEmpty()) openApi.security = (existing + added).toMutableList()

        val paths = openApi.paths ?: Paths().also { openApi.paths = it }
        routes(selection).forEach { (route, path) ->
            val pathItem = paths[path] ?: PathItem().also { paths.addPathItem(path, it) }
            val method = operationMethod(route)
            val operation = pathItem.readOperationsMap()[method]
                ?: Operation().also { pathItem.operation(method, it) }
            bridge.applyToOperation(operation, route.spec, MappingUtils.pathVariables(route.path), openApi)
            // OpenAPI requires at least one response per operation
            if (operation.responses.isNullOrEmpty()) {
                operation.responses = ApiResponses().addApiResponse("200", ApiResponse().description("OK"))
            }
        }
    }

    /**
     * swagger-core's model converter step, which corrects the schemas of Kotlin's unsigned integers and `Byte`:
     * each is an integer in its own range, rather than the JVM type it compiles to. springdoc adds every
     * `ModelConverter` bean to swagger-core's converters, so this applies to every schema springdoc builds,
     * your controllers' included.
     */
    override fun resolve(
        type: AnnotatedType,
        context: ModelConverterContext,
        chain: Iterator<ModelConverter>,
    ): Schema<*>? = KotlinIntegerSchemas.resolve(type, context, chain)

    /** The documented routes [selection] includes, each with the OpenAPI path it's listed under. */
    private fun routes(selection: RouteSelection): List<Pair<DocumentedRoute, String>> =
        routerBeans().flatMap { bean ->
            bean.routerFunction.documentedRoutes()
                .map { it to MappingUtils.openApiPath(it.path) }
                .filter { (_, path) -> selection.includes(path, bean.packageName) }
        }

    /** Fails if two different schemes have the same name, since `components/securitySchemes` can hold one. */
    private fun checkSchemeNames(requirements: List<SecurityRequirementSpec>) {
        requirements.flatMap { it.schemes.keys }.distinct().groupBy { it.name }.forEach { (name, schemes) ->
            check(schemes.size == 1) {
                "Two different security schemes are named \"$name\", and components/securitySchemes can hold " +
                    "only one of them: give each its own name"
            }
        }
    }

    /** The OpenAPI operation for the route's method: Spring also accepts methods OpenAPI has no operation for. */
    private fun operationMethod(route: DocumentedRoute): PathItem.HttpMethod {
        val name = route.method.name()
        return PathItem.HttpMethod.entries.find { it.name == name }
            ?: error("documents { } follows a $name route, ${route.path}, and OpenAPI has no $name operation")
    }
}
