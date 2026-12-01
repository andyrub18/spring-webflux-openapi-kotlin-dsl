package io.github.andyrub18.openapi.springdoc

import io.github.andyrub18.openapi.internal.MappingUtils
import io.github.andyrub18.openapi.webflux.DocumentedRoute
import io.github.andyrub18.openapi.webflux.documentedRoutes
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.Operation
import io.swagger.v3.oas.models.PathItem
import io.swagger.v3.oas.models.Paths
import io.swagger.v3.oas.models.responses.ApiResponse
import io.swagger.v3.oas.models.responses.ApiResponses
import org.springdoc.core.customizers.OpenApiCustomizer
import org.springframework.beans.factory.SmartInitializingSingleton
import org.springframework.context.ApplicationContext
import org.springframework.context.ApplicationContextAware
import org.springframework.web.reactive.function.server.RouterFunction
import tools.jackson.databind.ObjectMapper

/**
 * Adds every route documented with `documents { }` to the OpenAPI document, with the schemas and examples
 * of its bodies. It's the only bean an application registers.
 *
 * It reads the documented routes from the application's `RouterFunction` beans, as springdoc reads the
 * functional routes it lists itself, so the document holds the routes this application serves. springdoc
 * lists a functional route only when it carries springdoc's own annotations or route attributes, so this
 * customizer writes the paths itself. springdoc runs it after building the rest of the document. When
 * springdoc already has an operation for a route, the route's description is applied on top of it. Example
 * values are written as JSON by [objectMapper], the application's mapper.
 *
 * Once the application's beans are created, it checks that each `documents { }` follows a route that can be
 * documented, so that a misplaced one fails the application's startup.
 */
class OpenApiBridge(
    objectMapper: ObjectMapper
) : OpenApiCustomizer, ApplicationContextAware, SmartInitializingSingleton {

    private val bridge = RouterOperationBridge(objectMapper)
    private var routerFunctions: () -> List<RouterFunction<*>> = { emptyList() }

    /** A bridge that documents [routerFunctions] instead of the application's router beans. */
    internal constructor(objectMapper: ObjectMapper, routerFunctions: List<RouterFunction<*>>) : this(objectMapper) {
        this.routerFunctions = { routerFunctions }
    }

    override fun setApplicationContext(applicationContext: ApplicationContext) {
        // In the order Spring matches them
        routerFunctions = { applicationContext.getBeanProvider(RouterFunction::class.java).orderedStream().toList() }
    }

    override fun afterSingletonsInstantiated() {
        routes().forEach { operationMethod(it) }
    }

    override fun customise(openApi: OpenAPI) {
        val paths = openApi.paths ?: Paths().also { openApi.paths = it }
        routes().forEach { route ->
            val path = MappingUtils.openApiPath(route.path)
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

    private fun routes(): List<DocumentedRoute> = routerFunctions().flatMap { it.documentedRoutes() }

    /** The OpenAPI operation for the route's method: Spring also accepts methods OpenAPI has no operation for. */
    private fun operationMethod(route: DocumentedRoute): PathItem.HttpMethod {
        val name = route.method.name()
        return PathItem.HttpMethod.entries.find { it.name == name }
            ?: error("documents { } follows a $name route, ${route.path}, and OpenAPI has no $name operation")
    }
}
