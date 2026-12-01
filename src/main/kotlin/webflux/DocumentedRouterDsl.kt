package io.github.andyrub18.openapi.webflux

import org.springframework.http.HttpMethod
import org.springframework.web.reactive.function.server.RouterFunction
import org.springframework.web.reactive.function.server.RouterFunctionDsl
import org.springframework.web.reactive.function.server.ServerRequest
import org.springframework.web.reactive.function.server.ServerResponse
import reactor.core.publisher.Mono
import org.springframework.web.reactive.function.server.router as springRouter

/**
 * Drop-in replacement for Spring's router { }.
 * Use this instead of router to get the `documents { }` inline syntax.
 */
fun router(
    block: DocumentedRouterDsl.() -> Unit
): RouterFunction<ServerResponse> =
    springRouter {
        DocumentedRouterDsl(this).apply(block)
    }


/**
 * Wraps RouterFunctionDsl and re-declares HTTP method functions returning
 * RouteHandle instead of Unit, enabling:
 *
 *   POST("/path", handler::fn) documents { ... }
 *
 * Identical pattern to DocumentedCoRouterDsl but for blocking/non-coroutine routers.
 */
class DocumentedRouterDsl(private val delegate: RouterFunctionDsl) {

    fun GET(pattern: String, f: (ServerRequest) -> Mono<out ServerResponse>): RouteHandle {
        delegate.GET(pattern, f)
        return RouteHandle(HttpMethod.GET, pattern)
    }

    fun POST(pattern: String, f: (ServerRequest) -> Mono<out ServerResponse>): RouteHandle {
        delegate.POST(pattern, f)
        return RouteHandle(HttpMethod.POST, pattern)
    }

    fun PUT(pattern: String, f: (ServerRequest) -> Mono<out ServerResponse>): RouteHandle {
        delegate.PUT(pattern, f)
        return RouteHandle(HttpMethod.PUT, pattern)
    }

    fun DELETE(pattern: String, f: (ServerRequest) -> Mono<out ServerResponse>): RouteHandle {
        delegate.DELETE(pattern, f)
        return RouteHandle(HttpMethod.DELETE, pattern)
    }

    fun PATCH(pattern: String, f: (ServerRequest) -> Mono<out ServerResponse>): RouteHandle {
        delegate.PATCH(pattern, f)
        return RouteHandle(HttpMethod.PATCH, pattern)
    }
}
