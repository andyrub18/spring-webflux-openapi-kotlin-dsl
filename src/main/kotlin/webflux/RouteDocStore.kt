package io.github.andyrub18.openapi.webflux

import io.github.andyrub18.openapi.model.OperationSpec
import org.springframework.http.HttpMethod

/**
 * The routes documented with `documents { }`, kept in the order they were declared, which is the order
 * they appear in the OpenAPI document.
 */
object RouteDocStore {
    private val operations = LinkedHashMap<RouteKey, OperationSpec>()

    @Synchronized
    fun put(key: RouteKey, spec: OperationSpec) {
        operations[key] = spec
    }

    @Synchronized
    fun get(key: RouteKey): OperationSpec? = operations[key]

    @Synchronized
    fun all(): Map<RouteKey, OperationSpec> = operations.toMap()

    @Synchronized
    fun clear() = operations.clear()
}

data class RouteKey(
    val httpMethod: HttpMethod,
    val path: String
) {
    companion object {
        fun of(httpMethod: HttpMethod, path: String): RouteKey =
            RouteKey(httpMethod, normalizePath(path))
    }
}

private fun normalizePath(path: String): String =
    if (path.startsWith("/")) path else "/$path"