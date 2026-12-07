package io.github.andyrub18.openapi.webflux

import io.github.andyrub18.openapi.dsl.operation
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.web.reactive.function.server.RouterFunction
import org.springframework.web.reactive.function.server.ServerResponse
import org.springframework.web.reactive.function.server.buildAndAwait
import org.springframework.web.reactive.function.server.coRouter
import org.springframework.web.reactive.function.server.router
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class DocumentedRoutesTest {

    /** Each documented route as "METHOD path operationId". */
    private fun RouterFunction<*>.listed(): List<String> =
        documentedRoutes().map { "${it.method.name()} ${it.path} ${it.spec.operationId}" }

    @Test
    fun `documents applies to the route declared just before it`() {
        val routes = router {
            GET("/orders") { ServerResponse.ok().build() }
            documents { operationId = "listOrders" }
            GET("/health") { ServerResponse.ok().build() }
            POST("/orders") { ServerResponse.ok().build() }
            documents { operationId = "createOrder" }
        }

        assertEquals(listOf("GET /orders listOrders", "POST /orders createOrder"), routes.listed())
    }

    @Test
    fun `documents in coRouter applies to the route declared just before it`() {
        val routes = coRouter {
            GET("/orders/{id}") { ServerResponse.ok().buildAndAwait() }
            documents { operationId = "getOrder" }
        }

        assertEquals(listOf("GET /orders/{id} getOrder"), routes.listed())
    }

    @Test
    fun `one spec can document several routes`() {
        val deleteOrder = operation { operationId = "deleteOrder" }
        val routes = router {
            DELETE("/orders/{id}") { ServerResponse.noContent().build() }
            documents(deleteOrder)
            DELETE("/archive/orders/{id}") { ServerResponse.noContent().build() }
            documents(deleteOrder)
        }

        val documented = routes.documentedRoutes()

        assertEquals(listOf("/orders/{id}", "/archive/orders/{id}"), documented.map { it.path })
        documented.forEach { assertSame(deleteOrder, it.spec) }
    }

    @Test
    fun `a route in a nest is listed under the nest's path followed by its own`() {
        val routes = coRouter {
            "/api".nest {
                "/orders".nest {
                    GET("/{id}") { ServerResponse.ok().buildAndAwait() }
                    documents { operationId = "getOrder" }
                }
                GET("/status") { ServerResponse.ok().buildAndAwait() }
                documents { operationId = "status" }
            }
            GET("/health") { ServerResponse.ok().buildAndAwait() }
            documents { operationId = "health" }
        }

        assertEquals(
            listOf("GET /api/orders/{id} getOrder", "GET /api/status status", "GET /health health"),
            routes.listed(),
        )
    }

    @Test
    fun `a route without a path of its own in a nest is listed under the nest's path`() {
        val routes = router {
            "/orders".nest {
                GET { ServerResponse.ok().build() }
                documents { operationId = "listOrders" }
                POST(accept(MediaType.APPLICATION_JSON)) { ServerResponse.ok().build() }
                documents { operationId = "createOrder" }
            }
        }

        assertEquals(listOf("GET /orders listOrders", "POST /orders createOrder"), routes.listed())
    }

    @Test
    fun `a nest that isn't a path keeps the route's path`() {
        val routes = router {
            accept(MediaType.APPLICATION_JSON).nest {
                GET("/orders") { ServerResponse.ok().build() }
                documents { operationId = "listOrders" }
            }
        }

        assertEquals(listOf("GET /orders listOrders"), routes.listed())
    }

    @Test
    fun `HEAD, OPTIONS and routes declared with method are listed with their method`() {
        val routes = router {
            HEAD("/orders/{id}") { ServerResponse.ok().build() }
            documents { operationId = "checkOrder" }
            OPTIONS("/orders") { ServerResponse.ok().build() }
            documents { operationId = "orderOptions" }
            (method(HttpMethod.TRACE) and path("/trace")) { ServerResponse.ok().build() }
            documents { operationId = "trace" }
        }

        assertEquals(
            listOf("HEAD /orders/{id} checkOrder", "OPTIONS /orders orderOptions", "TRACE /trace trace"),
            routes.listed(),
        )
    }

    @Test
    fun `a route matching either of two predicates is listed for each`() {
        val routes = router {
            (GET("/orders") or POST("/orders/search")) { ServerResponse.ok().build() }
            documents { operationId = "findOrders" }
        }

        assertEquals(listOf("GET /orders findOrders", "POST /orders/search findOrders"), routes.listed())
    }

    @Test
    fun `predicates on headers, media types and query parameters don't change the method or path`() {
        val routes = router {
            GET("/orders", accept(MediaType.APPLICATION_JSON) and queryParam("status") { true }) {
                ServerResponse.ok().build()
            }
            documents { operationId = "listOrders" }
            POST("/orders", contentType(MediaType.APPLICATION_JSON) and !headers { false }) {
                ServerResponse.ok().build()
            }
            documents { operationId = "createOrder" }
        }

        assertEquals(listOf("GET /orders listOrders", "POST /orders createOrder"), routes.listed())
    }

    @Test
    fun `filters and other attributes don't hide documented routes`() {
        val routes = router {
            GET("/orders") { ServerResponse.ok().build() }
            withAttribute("cache", "none")
            documents { operationId = "listOrders" }
            withAttribute("audit", true)
            before { it }
            filter { request, next -> next(request) }
        }

        assertEquals(listOf("GET /orders listOrders"), routes.listed())
    }

    @Test
    fun `routers composed with and are all read`() {
        val orders = router {
            GET("/orders") { ServerResponse.ok().build() }
            documents { operationId = "listOrders" }
        }
        val invoices = router {
            GET("/invoices") { ServerResponse.ok().build() }
            documents { operationId = "listInvoices" }
        }

        assertEquals(listOf("GET /orders listOrders", "GET /invoices listInvoices"), orders.and(invoices).listed())
    }

    // ── media types, which springdoc's groups select by ──────────────────────

    /** Each documented route as "METHOD path produces [...] consumes [...]". */
    private fun RouterFunction<*>.mediaTypes(): List<String> =
        documentedRoutes().map { "${it.method.name()} ${it.path} produces ${it.produces} consumes ${it.consumes}" }

    @Test
    fun `a route produces the media types its accept predicate lists, and consumes those of contentType`() {
        val routes = router {
            GET("/orders", accept(MediaType.APPLICATION_JSON)) { ServerResponse.ok().build() }
            documents { operationId = "listOrders" }
            POST("/orders", contentType(MediaType.APPLICATION_JSON, MediaType.APPLICATION_XML)) {
                ServerResponse.ok().build()
            }
            documents { operationId = "createOrder" }
            GET("/health") { ServerResponse.ok().build() }
            documents { operationId = "health" }
        }

        assertEquals(
            listOf(
                "GET /orders produces [application/json] consumes []",
                "POST /orders produces [] consumes [application/json, application/xml]",
                "GET /health produces [] consumes []",
            ),
            routes.mediaTypes(),
        )
    }

    @Test
    fun `a nest's media types apply to the routes inside it, unless a route has its own`() {
        val routes = router {
            (path("/orders") and accept(MediaType.APPLICATION_JSON)).nest {
                GET("") { ServerResponse.ok().build() }
                documents { operationId = "listOrders" }
                GET("/export", accept(MediaType.TEXT_PLAIN)) { ServerResponse.ok().build() }
                documents { operationId = "exportOrders" }
            }
            GET("/invoices") { ServerResponse.ok().build() }
            documents { operationId = "listInvoices" }
        }

        assertEquals(
            listOf(
                "GET /orders produces [application/json] consumes []",
                "GET /orders/export produces [text/plain] consumes []",
                "GET /invoices produces [] consumes []",
            ),
            routes.mediaTypes(),
        )
    }

    @Test
    fun `a route accepting either of two media types produces both, and is listed once`() {
        val routes = router {
            GET("/orders", accept(MediaType.APPLICATION_JSON) or accept(MediaType.APPLICATION_XML)) {
                ServerResponse.ok().build()
            }
            documents { operationId = "listOrders" }
        }

        assertEquals(
            listOf("GET /orders produces [application/json, application/xml] consumes []"),
            routes.mediaTypes(),
        )
    }

    @Test
    fun `a negated media type isn't one the route produces`() {
        val routes = router {
            GET("/orders", !accept(MediaType.APPLICATION_XML)) { ServerResponse.ok().build() }
            documents { operationId = "listOrders" }
        }

        assertEquals(listOf("GET /orders produces [] consumes []"), routes.mediaTypes())
    }

    // ── documents in the wrong place ─────────────────────────────────────────

    @Test
    fun `documents before any route fails when the router is built`() {
        val error = assertFailsWith<IllegalStateException> {
            router { documents { operationId = "orphan" } }
        }

        assertContains(error.message.orEmpty(), "attributes can only be called after any other method")
    }

    @Test
    fun `documents twice for one route fails when the router is built`() {
        val error = assertFailsWith<IllegalStateException> {
            coRouter {
                GET("/orders") { ServerResponse.ok().buildAndAwait() }
                documents { operationId = "listOrders" }
                documents { operationId = "listOrdersAgain" }
            }
        }

        assertContains(error.message.orEmpty(), "already documented")
    }

    @Test
    fun `documents after a nest fails when the routes are read`() {
        val routes = router {
            "/orders".nest {
                GET("/{id}") { ServerResponse.ok().build() }
            }
            documents { operationId = "getOrder" }
        }

        val error = assertFailsWith<IllegalStateException> { routes.documentedRoutes() }

        assertContains(error.message.orEmpty(), "documents { } follows a nest, /orders, instead of a route")
    }

    @Test
    fun `documents after resources fails when the routes are read`() {
        val routes = router {
            resources { _ -> reactor.core.publisher.Mono.empty() }
            documents { operationId = "files" }
        }

        val error = assertFailsWith<IllegalStateException> { routes.documentedRoutes() }

        assertContains(error.message.orEmpty(), "follows resources(...)")
    }

    @Test
    fun `a declared path parameter that isn't in the route's path fails when the routes are read`() {
        val routes = router {
            "/orders/{id}".nest {
                GET("/lines") { ServerResponse.ok().build() }
                documents { pathParameter<Long>("orderId") }
            }
        }

        val error = assertFailsWith<IllegalStateException> { routes.documentedRoutes() }

        assertEquals(
            "documents { } declares pathParameter \"orderId\", but the route's path, /orders/{id}/lines, " +
                "has no {orderId}",
            error.message,
        )
    }

    @Test
    fun `a declared path parameter may be a variable of the route's nest`() {
        val routes = router {
            "/orders/{id}".nest {
                GET("/lines") { ServerResponse.ok().build() }
                documents {
                    operationId = "listLines"
                    pathParameter<Long>("id")
                }
            }
        }

        assertEquals(listOf("GET /orders/{id}/lines listLines"), routes.listed())
    }

    @Test
    fun `a documented route that matches every HTTP method fails when the routes are read`() {
        val routes = router {
            path("/orders") { ServerResponse.ok().build() }
            documents { operationId = "orders" }
        }

        val error = assertFailsWith<IllegalStateException> { routes.documentedRoutes() }

        assertContains(error.message.orEmpty(), "matches every HTTP method")
    }

    @Test
    fun `a documented route that matches every path fails when the routes are read`() {
        val routes = router {
            GET { ServerResponse.ok().build() }
            documents { operationId = "anything" }
        }

        val error = assertFailsWith<IllegalStateException> { routes.documentedRoutes() }

        assertContains(error.message.orEmpty(), "matches every path")
    }
}
