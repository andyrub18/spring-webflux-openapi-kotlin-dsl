package io.github.andyrub18.openapi.webflux

import org.springframework.http.HttpMethod
import org.springframework.web.reactive.function.server.CoRouterFunctionDsl
import org.springframework.web.reactive.function.server.RouterFunction
import org.springframework.web.reactive.function.server.ServerRequest
import org.springframework.web.reactive.function.server.ServerResponse
import org.springframework.web.reactive.function.server.coRouter as springCoRouter

/**
 * Drop-in replacement for Spring's coRouter.
 * Uses DocumentedCoRouterDsl so POST/GET etc. return RouteHandle,
 * enabling `POST("/x", handler::fn) documents { ... }`.
 */
fun coRouter(
    block: DocumentedCoRouterDsl.() -> Unit
): RouterFunction<ServerResponse> =
    springCoRouter {                               // ← calls Spring's, not ours
        DocumentedCoRouterDsl(this).apply(block)
    }


/**
 * Wrapper around CoRouterFunctionDsl giving you:
 *
 *   POST("/path", handler::fn) documents { ... }
 *
 * instead of the two-step approach.
 */
class DocumentedCoRouterDsl(private val delegate: CoRouterFunctionDsl) {

    fun GET(pattern: String, f: suspend (ServerRequest) -> ServerResponse): RouteHandle {
        delegate.GET(pattern, f)
        return RouteHandle(HttpMethod.GET, pattern)
    }

    fun POST(pattern: String, f: suspend (ServerRequest) -> ServerResponse): RouteHandle {
        delegate.POST(pattern, f)
        return RouteHandle(HttpMethod.POST, pattern)
    }

    fun PUT(pattern: String, f: suspend (ServerRequest) -> ServerResponse): RouteHandle {
        delegate.PUT(pattern, f)
        return RouteHandle(HttpMethod.PUT, pattern)
    }

    fun DELETE(pattern: String, f: suspend (ServerRequest) -> ServerResponse): RouteHandle {
        delegate.DELETE(pattern, f)
        return RouteHandle(HttpMethod.DELETE, pattern)
    }

    fun PATCH(pattern: String, f: suspend (ServerRequest) -> ServerResponse): RouteHandle {
        delegate.PATCH(pattern, f)
        return RouteHandle(HttpMethod.PATCH, pattern)
    }
}