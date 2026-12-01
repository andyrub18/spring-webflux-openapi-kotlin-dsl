package io.github.andyrub18.openapi.springdoc

import io.github.andyrub18.openapi.webflux.RouteDocStore
import io.github.andyrub18.openapi.webflux.RouteKey
import org.springdoc.core.customizers.RouterOperationCustomizer
import org.springdoc.core.fn.RouterOperation
import org.springframework.http.HttpMethod
import org.springframework.web.method.HandlerMethod
import tools.jackson.databind.ObjectMapper

class OpenApiBridge(
    objectMapper: ObjectMapper
) : RouterOperationCustomizer {

    private val bridge = RouterOperationBridge(objectMapper)

    override fun customize(routerOperation: RouterOperation, handlerMethod: HandlerMethod): RouterOperation {
        val path = routerOperation.path ?: return routerOperation
        val operation = routerOperation.operationModel ?: return routerOperation
        val methods = routerOperation.methods
        if (methods.isNullOrEmpty()) return routerOperation

        methods.firstNotNullOfOrNull { requestMethod ->
            val httpMethod = HttpMethod.valueOf(requestMethod.name)
            RouteDocStore.get(RouteKey.of(httpMethod, path))
        }
            ?.let { spec -> bridge.applyToOperation(operation, spec) }

        return routerOperation
    }
}