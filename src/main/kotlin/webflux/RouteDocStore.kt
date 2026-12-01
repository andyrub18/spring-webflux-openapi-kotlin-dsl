package io.github.andyrub18.openapi.webflux

import io.github.andyrub18.openapi.model.OperationSpec
import org.springframework.http.HttpMethod
import java.util.concurrent.ConcurrentHashMap

object RouteDocStore {
    private val operations = ConcurrentHashMap<RouteKey, OperationSpec>()

    fun put(key: RouteKey, spec: OperationSpec) {
        operations[key] = spec
    }

    fun get(key: RouteKey): OperationSpec? = operations[key]

    fun all(): Map<RouteKey, OperationSpec> = operations.toMap()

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