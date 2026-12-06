package io.github.andyrub18.openapi.webflux

import io.github.andyrub18.openapi.dsl.OperationDsl
import io.github.andyrub18.openapi.dsl.operation
import io.github.andyrub18.openapi.model.OperationSpec
import org.springframework.web.reactive.function.server.CoRouterFunctionDsl
import org.springframework.web.reactive.function.server.RouterFunctionDsl

/**
 * Documents the route declared just before, in Spring's `router { }`:
 *
 * ```
 * GET("/orders/{id}", handler::get)
 * documents {
 *     summary = "Get an order"
 *     response(HttpStatus.OK, orderBody)
 * }
 * ```
 *
 * The description is kept on the route, as a Spring route attribute, and `OpenApiBridge` adds it to the
 * OpenAPI document under the route's full path, `nest` prefixes included.
 *
 * @throws IllegalStateException if no route was declared before, or that route is already documented
 */
public fun RouterFunctionDsl.documents(block: OperationDsl.() -> Unit) {
    documents(operation(block))
}

/** Documents the route declared just before with [spec], which several routes may share. */
public fun RouterFunctionDsl.documents(spec: OperationSpec) {
    withAttributes(documentation(spec))
}

/**
 * Documents the route declared just before, in Spring's `coRouter { }`:
 *
 * ```
 * GET("/orders/{id}", handler::get)
 * documents {
 *     summary = "Get an order"
 *     response(HttpStatus.OK, orderBody)
 * }
 * ```
 *
 * The description is kept on the route, as a Spring route attribute, and `OpenApiBridge` adds it to the
 * OpenAPI document under the route's full path, `nest` prefixes included.
 *
 * @throws IllegalStateException if no route was declared before, or that route is already documented
 */
public fun CoRouterFunctionDsl.documents(block: OperationDsl.() -> Unit) {
    documents(operation(block))
}

/** Documents the route declared just before with [spec], which several routes may share. */
public fun CoRouterFunctionDsl.documents(spec: OperationSpec) {
    withAttributes(documentation(spec))
}

/** The route attribute that holds a route's [OperationSpec]. */
internal const val OPERATION_ATTRIBUTE = "io.github.andyrub18.openapi.operation"

/**
 * Adds [spec] to the attributes of the last route declared. Spring calls this with the attributes the
 * route already has, so a second `documents` for the same route is caught here.
 */
private fun documentation(spec: OperationSpec): (MutableMap<String, Any>) -> Unit = { attributes ->
    check(OPERATION_ATTRIBUTE !in attributes) {
        "The route before this documents { } is already documented: call documents { } once, right after the route"
    }
    attributes[OPERATION_ATTRIBUTE] = spec
}
