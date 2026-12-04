package io.github.andyrub18.openapi.springdoc

import com.fasterxml.jackson.databind.JsonNode
import io.github.andyrub18.openapi.dsl.body
import io.github.andyrub18.openapi.fixtures.TestCustomerDto
import io.github.andyrub18.openapi.fixtures.TestLineDto
import io.github.andyrub18.openapi.fixtures.TestNoteDto
import io.github.andyrub18.openapi.fixtures.TestOrderDto
import io.github.andyrub18.openapi.fixtures.TestRequestDto
import io.github.andyrub18.openapi.fixtures.TestResponseDto
import io.github.andyrub18.openapi.fixtures.TestStatus
import io.github.andyrub18.openapi.webflux.documents
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.TestInstance
import org.springframework.boot.SpringBootConfiguration
import org.springframework.boot.autoconfigure.EnableAutoConfiguration
import org.springframework.boot.builder.SpringApplicationBuilder
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.context.annotation.Bean
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.web.reactive.function.server.ServerResponse
import org.springframework.web.reactive.function.server.buildAndAwait
import org.springframework.web.reactive.function.server.coRouter
import org.springframework.web.reactive.function.server.router
import io.swagger.v3.core.util.Json
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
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
            GET("/orders/{id}") { ServerResponse.ok().build() }
            documents {
                operationId = "getOrder"
                summary = "Get an order"
                tags = listOf("Orders")
                pathParameter<Long>("id") {
                    description = "The order's id"
                    example = 42
                }
                headerParameter<UUID>("X-Request-Id")
                response(HttpStatus.OK) { description = "The order" }
                response(HttpStatus.NOT_FOUND) { description = "No such order" }
            }
            DELETE("/orders/{id}") { ServerResponse.noContent().build() }
            documents { operationId = "deleteOrder" }
            POST("/orders") { ServerResponse.ok().build() }
            documents {
                operationId = "createOrder"
                requestBody(body<TestRequestDto> {
                    example("newOrder") {
                        summary = "A new order"
                        value = TestRequestDto(name = "book")
                    }
                })
                response(HttpStatus.OK, body<TestOrderDto> {
                    example("default") {
                        value = TestOrderDto(1, TestCustomerDto("Alice"), listOf(TestLineDto("book", 1)))
                    }
                })
            }
            GET("/orders") { ServerResponse.ok().build() }
            documents {
                operationId = "listOrders"
                queryParameter<List<TestStatus>?>("status") { description = "Only orders with these statuses" }
                response(HttpStatus.OK, body<List<TestResponseDto>> {
                    example("default") { value = listOf(TestResponseDto(1, "book")) }
                })
            }
            GET("/orders/{id}/note") { ServerResponse.ok().build() }
            documents {
                operationId = "getOrderNote"
                response(HttpStatus.OK, body<String> { mediaType = "text/plain" })
            }
            PUT("/orders/{id}/note") { ServerResponse.noContent().build() }
            documents {
                operationId = "updateOrderNote"
                requestBody(body<TestNoteDto>())
            }
            GET("/health") { ServerResponse.ok().build() }
        }

        @Bean
        fun invoiceRoutes() = coRouter {
            "/invoices".nest {
                POST(accept(MediaType.APPLICATION_JSON)) { ServerResponse.ok().buildAndAwait() }
                documents { operationId = "createInvoice" }
                HEAD("/{id}") { ServerResponse.ok().buildAndAwait() }
                documents { operationId = "checkInvoice" }
            }
            filter { request, next -> next(request) }
        }

        @Bean
        fun openApiBridge(mapper: JsonMapper): OpenApiBridge = OpenApiFactory.bridge(mapper)
    }

    @SpringBootConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    class OtherApp {
        @Bean
        fun reportRoutes() = router {
            GET("/reports") { ServerResponse.ok().build() }
            documents { operationId = "listReports" }
        }

        @Bean
        fun openApiBridge(mapper: JsonMapper): OpenApiBridge = OpenApiFactory.bridge(mapper)
    }

    @SpringBootConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    class MisplacedDocumentsApp {
        @Bean
        fun orderRoutes() = router {
            "/orders".nest {
                GET("/{id}") { ServerResponse.ok().build() }
            }
            documents { operationId = "getOrder" }
        }

        @Bean
        fun openApiBridge(mapper: JsonMapper): OpenApiBridge = OpenApiFactory.bridge(mapper)
    }

    private fun start(application: Class<*>): ConfigurableApplicationContext =
        SpringApplicationBuilder(application)
            .properties("server.port=0", "spring.main.banner-mode=off")
            .run()

    private fun fetchDocument(context: ConfigurableApplicationContext): JsonNode {
        val port = context.environment.getRequiredProperty("local.server.port")
        val response = HttpClient.newHttpClient().send(
            HttpRequest.newBuilder(URI("http://localhost:$port/v3/api-docs")).build(),
            HttpResponse.BodyHandlers.ofString(),
        )
        assertEquals(200, response.statusCode(), response.body())
        return Json.mapper().readTree(response.body())
    }

    private lateinit var context: ConfigurableApplicationContext
    private lateinit var document: JsonNode
    private val paths get() = document.path("paths")

    @BeforeAll
    fun start() {
        context = start(DocumentedApp::class.java)
        document = fetchDocument(context)
    }

    @AfterAll
    fun stop() {
        context.close()
    }

    @Test
    fun `another application in the same JVM lists only its own routes`() {
        val other = start(OtherApp::class.java)
        try {
            assertEquals(listOf("/reports"), fetchDocument(other).path("paths").names())
        } finally {
            other.close()
        }
    }

    @Test
    fun `a documented route is in the served document`() {
        val get = paths.path("/orders/{id}").path("get")
        assertEquals("getOrder", get.path("operationId").asText())
        assertEquals("Get an order", get.path("summary").asText())
        assertEquals("Orders", get.path("tags").path(0).asText())
        assertEquals("The order", get.path("responses").path("200").path("description").asText())
        assertEquals("No such order", get.path("responses").path("404").path("description").asText())
    }

    @Test
    fun `two methods on one path are both in the document`() {
        val pathItem = paths.path("/orders/{id}")
        assertTrue(pathItem.has("get"), pathItem.toString())
        assertEquals("deleteOrder", pathItem.path("delete").path("operationId").asText())
    }

    @Test
    fun `routes in a nest, with predicates and filters, are listed under their full path`() {
        assertEquals("createInvoice", paths.path("/invoices").path("post").path("operationId").asText())
        assertEquals("checkInvoice", paths.path("/invoices/{id}").path("head").path("operationId").asText())
    }

    @Test
    fun `a route without documents is not listed`() {
        assertTrue(paths.path("/health").isMissingNode, paths.toString())
    }

    @Test
    fun `an application whose documents follows a nest instead of a route fails to start`() {
        val error = assertFailsWith<IllegalStateException> { start(MisplacedDocumentsApp::class.java) }

        assertContains(error.message.orEmpty(), "documents { } follows a nest, /orders, instead of a route")
    }

    @Test
    fun `the document is OpenAPI 3_1, springdoc's default`() {
        assertEquals("3.1.0", document.path("openapi").asText())
    }

    @Test
    fun `a class body refers to its schema, which components holds with the classes it uses`() {
        val post = paths.path("/orders").path("post")

        val request = post.path("requestBody").contentSchema()
        assertEquals("#/components/schemas/TestRequestDto", request.path("\$ref").asText())
        assertEquals("string", request.resolveIn(document).path("properties").path("name").path("type").asText())
        val response = post.path("responses").path("200").contentSchema()
        assertEquals("#/components/schemas/TestOrderDto", response.path("\$ref").asText())
        val schemas = document.path("components").path("schemas")
        assertTrue(schemas.has("TestCustomerDto") && schemas.has("TestLineDto"), schemas.names().toString())
    }

    @Test
    fun `a List body is an array, and a String body an inline string`() {
        val list = paths.path("/orders").path("get").path("responses").path("200").contentSchema()
        assertEquals("array", list.path("type").asText())
        assertEquals("#/components/schemas/TestResponseDto", list.path("items").path("\$ref").asText())

        val note = paths.path("/orders/{id}/note").path("get").path("responses").path("200").contentSchema("text/plain")
        assertEquals("string", note.path("type").asText())
    }

    @Test
    fun `with Jackson 2's Kotlin module, non-null properties are required and nullable ones aren't`() {
        val note = document.path("components").path("schemas").path("TestNoteDto")
        // pinned has a default value, but it's non-null
        assertEquals(listOf("pinned", "text"), note.path("required").map { it.asText() })
    }

    @Test
    fun `every variable in a path has a path parameter`() {
        assertEquals(emptyList(), missingPathParameters(document))
    }

    @Test
    fun `declared parameters are served with their schema, and undeclared path variables as strings`() {
        val get = paths.path("/orders/{id}").path("get").path("parameters")
        assertEquals(
            """[{"name":"id","in":"path","description":"The order's id","required":true,""" +
                """"schema":{"type":"integer","format":"int64"},"example":42},""" +
                """{"name":"X-Request-Id","in":"header","required":true,"schema":{"type":"string","format":"uuid"}}]""",
            get.toString(),
        )
        val delete = paths.path("/orders/{id}").path("delete").path("parameters")
        assertEquals("""[{"name":"id","in":"path","required":true,"schema":{"type":"string"}}]""", delete.toString())
        val list = paths.path("/orders").path("get").path("parameters")
        assertEquals(
            """[{"name":"status","in":"query","description":"Only orders with these statuses",""" +
                """"schema":{"type":"array","items":{"type":"string","enum":["OPEN","PAID"]}}}]""",
            list.toString(),
        )
    }

    @Test
    fun `every schema reference in the document resolves`() {
        assertEquals(emptyList(), danglingSchemaRefs(document))
    }

    @Test
    fun `an example's value is served as JSON, written by the application's mapper`() {
        val example = document.path("components").path("examples").path("newOrder")
        assertEquals("""{"name":"book"}""", example.path("value").toString())
        assertEquals("A new order", example.path("summary").asText())

        val reference = paths.path("/orders").path("post").path("requestBody")
            .path("content").path("application/json").path("examples").path("newOrder")
        assertEquals("#/components/examples/newOrder", reference.path("\$ref").asText())
    }

    @Test
    fun `examples with the same name on different bodies each keep their own value`() {
        fun example(operation: JsonNode) = operation.path("responses").path("200")
            .path("content").path("application/json").path("examples").path("default").resolveIn(document)

        assertEquals(
            """{"id":1,"customer":{"name":"Alice"},"lines":[{"item":"book","quantity":1}]}""",
            example(paths.path("/orders").path("post")).path("value").toString(),
        )
        val list = example(paths.path("/orders").path("get"))
        assertEquals("""[{"id":1,"name":"book"}]""", list.path("value").toString())
    }
}
