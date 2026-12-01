package io.github.andyrub18.openapi.springdoc

import io.github.andyrub18.openapi.registry.ExampleRegistry
import io.github.andyrub18.openapi.webflux.RouteDocStore
import io.github.andyrub18.openapi.webflux.coRouter
import io.github.andyrub18.openapi.webflux.router
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.TestInstance
import org.springframework.boot.SpringBootConfiguration
import org.springframework.boot.autoconfigure.EnableAutoConfiguration
import org.springframework.boot.builder.SpringApplicationBuilder
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.context.annotation.Bean
import org.springframework.http.HttpStatus
import org.springframework.web.reactive.function.server.ServerResponse
import org.springframework.web.reactive.function.server.buildAndAwait
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Starts an application wired as the README says, and reads the document springdoc serves.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class OpenApiIntegrationTest {

    @SpringBootConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    class DocumentedApp {
        @Bean
        fun orderRoutes() = router {
            GET("/orders/{id}") { ServerResponse.ok().build() } documents {
                operationId = "getOrder"
                summary = "Get an order"
                tags = listOf("Orders")
                response(HttpStatus.OK) { description = "The order" }
                response(HttpStatus.NOT_FOUND) { description = "No such order" }
            }
            DELETE("/orders/{id}") { ServerResponse.noContent().build() } documents {
                operationId = "deleteOrder"
            }
        }

        @Bean
        fun invoiceRoutes() = coRouter {
            POST("/invoices") { ServerResponse.ok().buildAndAwait() } documents {
                operationId = "createInvoice"
            }
        }

        @Bean
        fun openApiBridge(mapper: JsonMapper): OpenApiBridge = OpenApiFactory.bridge(mapper)

        @Bean
        fun schemaRegistrar(mapper: JsonMapper): SchemaRegistrar = OpenApiFactory.schemaRegistrar(mapper)
    }

    private lateinit var context: ConfigurableApplicationContext
    private lateinit var paths: JsonNode

    @BeforeAll
    fun start() {
        RouteDocStore.clear()
        ExampleRegistry.clear()
        context = SpringApplicationBuilder(DocumentedApp::class.java)
            .properties("server.port=0", "spring.main.banner-mode=off")
            .run()
        val port = context.environment.getRequiredProperty("local.server.port")
        val response = HttpClient.newHttpClient().send(
            HttpRequest.newBuilder(URI("http://localhost:$port/v3/api-docs")).build(),
            HttpResponse.BodyHandlers.ofString(),
        )
        assertEquals(200, response.statusCode(), response.body())
        paths = JsonMapper.builder().build().readTree(response.body()).path("paths")
    }

    @AfterAll
    fun stop() {
        context.close()
        RouteDocStore.clear()
    }

    @Test
    fun `a documented route is in the served document`() {
        val get = paths.path("/orders/{id}").path("get")
        assertEquals("getOrder", get.path("operationId").asString())
        assertEquals("Get an order", get.path("summary").asString())
        assertEquals("Orders", get.path("tags").path(0).asString())
        assertEquals("The order", get.path("responses").path("200").path("description").asString())
        assertEquals("No such order", get.path("responses").path("404").path("description").asString())
    }

    @Test
    fun `two methods on one path are both in the document`() {
        val pathItem = paths.path("/orders/{id}")
        assertTrue(pathItem.has("get"), pathItem.toString())
        assertEquals("deleteOrder", pathItem.path("delete").path("operationId").asString())
    }

    @Test
    fun `a route documented in coRouter is in the document`() {
        assertEquals("createInvoice", paths.path("/invoices").path("post").path("operationId").asString())
    }
}
