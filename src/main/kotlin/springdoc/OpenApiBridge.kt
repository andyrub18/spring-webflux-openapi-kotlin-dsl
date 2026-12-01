package io.github.andyrub18.openapi.springdoc

import io.github.andyrub18.openapi.internal.MappingUtils
import io.github.andyrub18.openapi.webflux.RouteDocStore
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.Operation
import io.swagger.v3.oas.models.PathItem
import io.swagger.v3.oas.models.Paths
import io.swagger.v3.oas.models.responses.ApiResponse
import io.swagger.v3.oas.models.responses.ApiResponses
import org.springdoc.core.customizers.OpenApiCustomizer
import tools.jackson.databind.ObjectMapper

/**
 * Adds every route documented with `documents { }` to the OpenAPI document, with the schemas and examples
 * of its bodies. It's the only bean an application registers.
 *
 * springdoc lists a functional route only when it carries springdoc's own annotations or route
 * attributes, so this customizer writes the paths itself. springdoc runs it after building the rest of
 * the document. When springdoc already has an operation for a route, the route's description is applied
 * on top of it. Example values are written as JSON by [objectMapper], the application's mapper.
 */
class OpenApiBridge(
    objectMapper: ObjectMapper
) : OpenApiCustomizer {

    private val bridge = RouterOperationBridge(objectMapper)

    override fun customise(openApi: OpenAPI) {
        val paths = openApi.paths ?: Paths().also { openApi.paths = it }
        RouteDocStore.all().forEach { (key, spec) ->
            val path = MappingUtils.openApiPath(key.path)
            val pathItem = paths[path] ?: PathItem().also { paths.addPathItem(path, it) }
            val method = PathItem.HttpMethod.valueOf(key.httpMethod.name())
            val operation = pathItem.readOperationsMap()[method]
                ?: Operation().also { pathItem.operation(method, it) }
            bridge.applyToOperation(operation, spec, openApi)
            // OpenAPI requires at least one response per operation
            if (operation.responses.isNullOrEmpty()) {
                operation.responses = ApiResponses().addApiResponse("200", ApiResponse().description("OK"))
            }
        }
    }
}
