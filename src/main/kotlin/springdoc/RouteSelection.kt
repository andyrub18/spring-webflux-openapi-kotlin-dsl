package io.github.andyrub18.openapi.springdoc

import io.github.andyrub18.openapi.internal.MappingUtils
import io.github.andyrub18.openapi.webflux.DocumentedRoute
import org.springdoc.core.models.GroupedOpenApi
import org.springdoc.core.properties.SpringDocConfigProperties
import org.springframework.util.AntPathMatcher

/**
 * Which documented routes a springdoc document lists, by the criteria springdoc applies to the routes it lists
 * itself: the application's `springdoc.*` properties and, for a `GroupedOpenApi` group, the group's own. As in
 * springdoc, each of the application's properties that is set replaces the group's.
 */
internal class RouteSelection private constructor(
    private val pathsToMatch: List<String>,
    private val pathsToExclude: List<String>,
    private val packagesToScan: List<String>,
    private val packagesToExclude: List<String>,
    private val producesToMatch: List<String>,
    private val consumesToMatch: List<String>,
    private val headersToMatch: List<String>,
) {
    /**
     * Whether the document lists [route], whose router bean is declared in [packageName], `null` when that isn't
     * known.
     *
     * springdoc also selects by the headers a route requires, which Spring doesn't give a visitor of a functional
     * route: when that criterion is set, springdoc lists none of its own functional routes, and this lists no
     * documented route.
     */
    fun includes(route: DocumentedRoute, packageName: String?): Boolean =
        matchesPath(MappingUtils.openApiPath(route.path)) &&
            (packageName == null || matchesPackage(packageName)) &&
            matchesMediaTypes(producesToMatch, route.produces) &&
            matchesMediaTypes(consumesToMatch, route.consumes) &&
            headersToMatch.isEmpty()

    private fun matchesPath(path: String): Boolean =
        (pathsToMatch.isEmpty() || pathsToMatch.any { pathMatcher.match(it, path) }) &&
            pathsToExclude.none { pathMatcher.match(it, path) }

    /** As springdoc matches a route's media types: when [criterion] is set, they must be exactly its own. */
    private fun matchesMediaTypes(criterion: List<String>, mediaTypes: Set<String>): Boolean =
        criterion.isEmpty() || mediaTypes == criterion.toSet()

    /** As springdoc matches a controller's package: a package matches itself and the packages inside it. */
    private fun matchesPackage(packageName: String): Boolean {
        fun String.covers(name: String) = name == this || name.startsWith("$this.")
        return (packagesToScan.isEmpty() || packagesToScan.any { it.covers(packageName) }) &&
            packagesToExclude.none { it.covers(packageName) }
    }

    companion object {
        private val pathMatcher = AntPathMatcher()

        /** What [group]'s document lists, or without a group, the default document. */
        fun of(properties: SpringDocConfigProperties?, group: GroupedOpenApi? = null): RouteSelection {
            fun criterion(
                application: SpringDocConfigProperties.() -> List<String>?,
                own: GroupedOpenApi.() -> List<String>?,
            ): List<String> = properties?.application().orEmpty().ifEmpty { group?.own().orEmpty() }
            return RouteSelection(
                pathsToMatch = criterion({ pathsToMatch }, { pathsToMatch }),
                pathsToExclude = criterion({ pathsToExclude }, { pathsToExclude }),
                packagesToScan = criterion({ packagesToScan }, { packagesToScan }),
                packagesToExclude = criterion({ packagesToExclude }, { packagesToExclude }),
                producesToMatch = criterion({ producesToMatch }, { producesToMatch }),
                consumesToMatch = criterion({ consumesToMatch }, { consumesToMatch }),
                headersToMatch = criterion({ headersToMatch }, { headersToMatch }),
            )
        }
    }
}
