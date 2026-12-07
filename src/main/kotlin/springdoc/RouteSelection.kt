package io.github.andyrub18.openapi.springdoc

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
    private val conditionsToMatch: List<String>,
) {
    /**
     * Whether the document lists a route whose OpenAPI path template is [path], and whose router bean is declared
     * in [packageName], `null` when that isn't known.
     *
     * springdoc matches a route's produced and consumed media types and its headers, which a documented route
     * doesn't give, so a document that selects routes by those lists none of them.
     */
    fun includes(path: String, packageName: String?): Boolean =
        conditionsToMatch.isEmpty() && matchesPath(path) && (packageName == null || matchesPackage(packageName))

    private fun matchesPath(path: String): Boolean =
        (pathsToMatch.isEmpty() || pathsToMatch.any { pathMatcher.match(it, path) }) &&
            pathsToExclude.none { pathMatcher.match(it, path) }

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
                conditionsToMatch = criterion({ producesToMatch }, { producesToMatch }) +
                    criterion({ consumesToMatch }, { consumesToMatch }) +
                    criterion({ headersToMatch }, { headersToMatch }),
            )
        }
    }
}
