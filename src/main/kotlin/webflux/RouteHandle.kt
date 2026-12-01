package io.github.andyruban.webflux

import io.github.andyruban.dsl.OperationDsl
import io.github.andyruban.model.OperationSpec
import org.springframework.http.HttpMethod

/**
 * A lightweight wrapper returned by documented route declarations.
 * Carries enough info for `documents { }` to register the OperationSpec.
 */
class RouteHandle internal constructor(
    val httpMethod: HttpMethod,
    val path: String
) {
    infix fun documents(block: OperationDsl.() -> Unit): RouteHandle {
        val spec = OperationDsl().apply(block).build()
        RouteDocStore.put(RouteKey.of(httpMethod, path), spec)
        return this
    }

    fun documents(spec: OperationSpec): RouteHandle {
        RouteDocStore.put(RouteKey.of(httpMethod, path), spec)
        return this
    }
}