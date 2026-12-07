package io.github.andyrub18.openapi.springdoc

import com.fasterxml.jackson.databind.JsonNode
import io.github.andyrub18.openapi.dsl.apiKeyScheme
import io.github.andyrub18.openapi.dsl.basicScheme
import io.github.andyrub18.openapi.dsl.bearerScheme
import io.github.andyrub18.openapi.dsl.body
import io.github.andyrub18.openapi.dsl.oauth2Scheme
import io.github.andyrub18.openapi.fixtures.TestCountersDto
import io.github.andyrub18.openapi.fixtures.TestCustomerDto
import io.github.andyrub18.openapi.fixtures.TestEventDto
import io.github.andyrub18.openapi.fixtures.TestLineDto
import io.github.andyrub18.openapi.fixtures.TestNoteDto
import io.github.andyrub18.openapi.fixtures.TestOrderId
import io.github.andyrub18.openapi.fixtures.TestOrderDto
import io.github.andyrub18.openapi.fixtures.TestQuotaDto
import io.github.andyrub18.openapi.fixtures.TestRequestDto
import io.github.andyrub18.openapi.fixtures.TestResponseDto
import io.github.andyrub18.openapi.fixtures.TestStatus
import io.github.andyrub18.openapi.fixtures.TestTotalDto
import io.github.andyrub18.openapi.fixtures.billing.BillingRoutes
import io.github.andyrub18.openapi.fixtures.orders.OrderRoutes
import io.github.andyrub18.openapi.model.ApiKeyLocation
import io.github.andyrub18.openapi.webflux.documents
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.TestInstance
import org.springdoc.core.models.GroupedOpenApi
import org.springframework.boot.SpringBootConfiguration
import org.springframework.boot.autoconfigure.EnableAutoConfiguration
import org.springframework.boot.builder.SpringApplicationBuilder
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.reactive.function.server.ServerResponse
import org.springframework.web.reactive.function.server.buildAndAwait
import org.springframework.web.reactive.function.server.coRouter
import org.springframework.web.reactive.function.server.router
import io.swagger.v3.core.converter.ModelConverters
import io.swagger.v3.core.util.Json
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Instant
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val bearer = bearerScheme { bearerFormat = "JWT" }
private val apiKey = apiKeyScheme(ApiKeyLocation.HEADER, "X-API-Key")
private val oauth = oauth2Scheme {
    clientCredentials(tokenUrl = "https://auth.example.com/token") { scope("orders:read", "Read orders") }
}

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
                security(oauth.withScopes("orders:read"))
                security(apiKey)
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
                noSecurity()
                response(HttpStatus.OK, body<String> { mediaType = "text/plain" })
            }
            PUT("/orders/{id}/note") { ServerResponse.noContent().build() }
            documents {
                operationId = "updateOrderNote"
                requestBody(body<TestNoteDto>())
            }
            GET("/orders/{id}/total") { ServerResponse.ok().build() }
            documents {
                operationId = "getOrderTotal"
                queryParameter<ULong?>("since") { example = ULong.MAX_VALUE }
                response(HttpStatus.OK, body<TestTotalDto> {
                    example("total") { value = TestTotalDto(TestOrderId(42), cents = 4_000_000_000u) }
                })
            }
            GET("/counters") { ServerResponse.ok().build() }
            documents {
                operationId = "getCounters"
                queryParameter<UInt?>("limit")
                response(HttpStatus.OK, body<TestCountersDto>())
            }
            GET("/health") { ServerResponse.ok().build() }
        }

        @Bean
        fun invoiceRoutes() = coRouter {
            "/invoices".nest {
                POST(accept(MediaType.APPLICATION_JSON)) { ServerResponse.ok().buildAndAwait() }
                documents {
                    operationId = "createInvoice"
                    response(HttpStatus.CREATED) {
                        header<URI>("Location") {
                            description = "The new invoice's URL"
                            example = URI("https://api.example.com/invoices/7")
                        }
                    }
                }
                HEAD("/{id}") { ServerResponse.ok().buildAndAwait() }
                documents { operationId = "checkInvoice" }
            }
            filter { request, next -> next(request) }
        }

        @Bean
        fun quotaController() = QuotaController()

        @Bean
        fun openApiBridge(mapper: JsonMapper): OpenApiBridge = OpenApiFactory.bridge(mapper) {
            security(bearer)
        }
    }

    /** A controller, which springdoc documents itself. */
    @RestController
    class QuotaController {
        @GetMapping("/quota")
        fun quota() = TestQuotaDto(remaining = 4_000_000_000u, burst = 200u)
    }

    /** An application that declares no bridge, which the library's auto-configuration then registers. */
    @SpringBootConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    class OtherApp {
        @Bean
        fun reportRoutes() = router {
            GET("/reports") { ServerResponse.ok().build() }
            documents {
                operationId = "listReports"
                queryParameter<UInt?>("limit")
                response(HttpStatus.OK, body<TestEventDto> {
                    example("event") { value = TestEventDto("created", Instant.parse("2026-12-01T10:00:00Z")) }
                })
                response(HttpStatus.TOO_MANY_REQUESTS, body<TestQuotaDto>())
            }
        }
    }

    /**
     * An application whose document is split into springdoc groups: by path, by the package of the router
     * beans' classes, and by media type, with `GroupedOpenApi` beans, and by path with springdoc's properties
     * ([groupedAppProperties]).
     */
    @SpringBootConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @Import(OrderRoutes::class, BillingRoutes::class)
    class GroupedApp {
        @Bean
        fun metricsRoutes() = router {
            GET("/internal/metrics") { ServerResponse.ok().build() }
            documents { operationId = "getMetrics" }
            GET("/exports", accept(MediaType.APPLICATION_JSON)) { ServerResponse.ok().build() }
            documents { operationId = "listExports" }
        }

        @Bean
        fun ordersGroup(): GroupedOpenApi = GroupedOpenApi.builder().group("orders").pathsToMatch("/orders/**").build()

        @Bean
        fun billingGroup(): GroupedOpenApi =
            GroupedOpenApi.builder().group("billing").packagesToScan(BillingRoutes::class.java.packageName).build()

        @Bean
        fun jsonGroup(): GroupedOpenApi =
            GroupedOpenApi.builder().group("json").producesToMatch(MediaType.APPLICATION_JSON_VALUE).build()

        @Bean
        fun openApiBridge(mapper: JsonMapper): OpenApiBridge = OpenApiFactory.bridge(mapper) {
            security(bearer)
        }
    }

    private val groupedAppProperties = arrayOf(
        "springdoc.group-configs[0].group=invoices",
        "springdoc.group-configs[0].paths-to-match=/invoices/**",
        "springdoc.paths-to-exclude=/internal/**",
    )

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
    }

    @SpringBootConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    class ConflictingSchemesApp {
        @Bean
        fun orderRoutes() = router {
            GET("/orders") { ServerResponse.ok().build() }
            documents { security(bearerScheme(name = "auth")) }
            GET("/invoices") { ServerResponse.ok().build() }
            documents { security(basicScheme(name = "auth")) }
        }
    }

    private fun start(application: Class<*>, vararg properties: String): ConfigurableApplicationContext =
        SpringApplicationBuilder(application)
            .properties("server.port=0", "spring.main.banner-mode=off", *properties)
            .run()

    /** Starts [application] with [properties], runs [block] on it, and closes it. */
    private fun <T> withApplication(
        application: Class<*>,
        vararg properties: String,
        block: (ConfigurableApplicationContext) -> T,
    ): T = start(application, *properties).use(block)

    /** The document at [path]: the default one, or a group's at `/v3/api-docs/{group}`. */
    private fun fetchDocument(context: ConfigurableApplicationContext, path: String = "/v3/api-docs"): JsonNode {
        val port = context.environment.getRequiredProperty("local.server.port")
        val response = HttpClient.newHttpClient().send(
            HttpRequest.newBuilder(URI("http://localhost:$port$path")).build(),
            HttpResponse.BodyHandlers.ofString(),
        )
        assertEquals(200, response.statusCode(), response.body())
        return Json.mapper().readTree(response.body())
    }

    private lateinit var context: ConfigurableApplicationContext
    private lateinit var document: JsonNode
    private val paths get() = document.path("paths")

    /**
     * The documents [GroupedApp] serves, by group, the default one under `null`. They're read as soon as it has
     * started, as [document] is, since closing any application stops the Reactor Netty threads that all the
     * servers in the JVM share.
     */
    private lateinit var groupedDocuments: Map<String?, JsonNode>

    @BeforeAll
    fun start() {
        context = start(DocumentedApp::class.java)
        document = fetchDocument(context)
        groupedDocuments = withApplication(GroupedApp::class.java, *groupedAppProperties) { grouped ->
            listOf(null, "orders", "invoices", "billing", "json").associateWith { group ->
                fetchDocument(grouped, if (group == null) "/v3/api-docs" else "/v3/api-docs/$group")
            }
        }
    }

    @AfterAll
    fun stop() {
        context.close()
    }

    @Test
    fun `another application in the same JVM lists only its own routes`() {
        withApplication(OtherApp::class.java) { other ->
            assertEquals(listOf("/reports"), fetchDocument(other).path("paths").names())
        }
    }

    // ── auto-configuration ────────────────────────────────────────────────────

    @Test
    fun `an application without a bridge of its own gets one, which writes examples with its JsonMapper`() {
        withApplication(OtherApp::class.java, "spring.jackson.property-naming-strategy=SNAKE_CASE") { other ->
            val document = fetchDocument(other)
            val get = document.path("paths").path("/reports").path("get")
            assertEquals("listReports", get.path("operationId").asText())
            assertEquals(
                """{"event_name":"created","occurred_at":"2026-12-01T10:00:00Z"}""",
                document.path("components").path("examples").path("event").path("value").toString(),
            )
        }
    }

    @Test
    fun `the bridge the library configures is one of springdoc's model converters too`() {
        val uint32 = """{"type":"integer","format":"uint32","minimum":0,"maximum":4294967295}"""
        withApplication(OtherApp::class.java) { other ->
            // swagger-core's converters are global, and still hold the bridge of the application this class
            // started, so check that springdoc registered this one
            val bridge = other.getBean(OpenApiBridge::class.java)
            assertTrue(ModelConverters.getInstance(true).converters.any { it === bridge })
            val document = fetchDocument(other)
            val limit = document.path("paths").path("/reports").path("get").path("parameters").path(0)
            assertJsonEquals(uint32, limit.path("schema").toString())
            val quota = document.path("components").path("schemas").path("TestQuotaDto")
            assertJsonEquals(uint32, quota.path("properties").path("remaining").toString())
        }
    }

    @Test
    fun `an application's own bridge replaces the one the library would configure`() {
        assertEquals(setOf("openApiBridge"), context.getBeansOfType(OpenApiBridge::class.java).keys)
        // Set by DocumentedApp's own bridge
        assertEquals("""[{"bearerAuth":[]}]""", document.path("security").toString())
    }

    @Test
    fun `no bridge is configured when springdoc is turned off`() {
        withApplication(OtherApp::class.java, "springdoc.api-docs.enabled=false") { other ->
            assertEquals(emptyMap(), other.getBeansOfType(OpenApiBridge::class.java))
        }
    }

    @Test
    fun `no bridge is configured outside a reactive web application`() {
        withApplication(OtherApp::class.java, "spring.main.web-application-type=none") { other ->
            assertEquals(emptyMap(), other.getBeansOfType(OpenApiBridge::class.java))
        }
    }

    @Test
    fun `no bridge is configured without the application's JsonMapper`() {
        val jackson = "org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration"
        withApplication(OtherApp::class.java, "spring.autoconfigure.exclude=$jackson") { other ->
            assertEquals(emptyMap(), other.getBeansOfType(OpenApiBridge::class.java))
        }
    }

    // ── groups ────────────────────────────────────────────────────────────────

    private fun groupPaths(group: String?): Set<String> = groupedDocuments.getValue(group).path("paths").names().toSet()

    @Test
    fun `a group lists the documented routes whose path it matches`() {
        assertEquals(setOf("/orders", "/orders/{id}"), groupPaths("orders"))
    }

    @Test
    fun `a group configured with springdoc's properties lists the documented routes it matches`() {
        assertEquals(setOf("/invoices"), groupPaths("invoices"))
    }

    @Test
    fun `a group selecting packages lists the routes of the router beans whose class is in them`() {
        assertEquals(setOf("/invoices", "/payments"), groupPaths("billing"))
    }

    @Test
    fun `a group selecting a media type lists the documented routes whose accept predicate lists it`() {
        assertEquals(setOf("/exports"), groupPaths("json"))
    }

    @Test
    fun `a group's document has the default security, and Kotlin integers in their own range`() {
        val document = groupedDocuments.getValue("orders")
        assertEquals("""[{"bearerAuth":[]}]""", document.path("security").toString())
        val id = document.path("paths").path("/orders/{id}").path("get").path("parameters").path(0)
        assertJsonEquals(
            """{"name":"id","in":"path","required":true,""" +
                """"schema":{"type":"integer","format":"uint32","minimum":0,"maximum":4294967295}}""",
            id.toString(),
        )
        assertEquals(emptyList(), missingPathParameters(document))
    }

    @Test
    fun `the default document leaves out the documented routes springdoc's properties exclude`() {
        assertEquals(setOf("/orders", "/orders/{id}", "/invoices", "/payments", "/exports"), groupPaths(null))
    }

    @Test
    fun `groups list documented routes with the bridge the library configures too`() {
        val group = arrayOf("springdoc.group-configs[0].group=reports", "springdoc.group-configs[0].paths-to-match=/**")
        withApplication(OtherApp::class.java, *group) { other ->
            val paths = fetchDocument(other, "/v3/api-docs/reports").path("paths")
            assertEquals(listOf("/reports"), paths.names())
        }
    }

    // ── documents ─────────────────────────────────────────────────────────────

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

    @Test
    fun `the default security is the document's, and each route's own is on its operation`() {
        assertEquals("""[{"bearerAuth":[]}]""", document.path("security").toString())
        assertEquals(
            """[{"oauth2":["orders:read"]},{"apiKeyAuth":[]}]""",
            paths.path("/orders/{id}").path("get").path("security").toString(),
        )
        assertEquals("[]", paths.path("/orders/{id}/note").path("get").path("security").toString())
        val delete = paths.path("/orders/{id}").path("delete")
        assertFalse(delete.has("security"), delete.toString())
    }

    @Test
    fun `the schemes the default and the routes use are served in components`() {
        assertEquals(
            """{"bearerAuth":{"type":"http","scheme":"bearer","bearerFormat":"JWT"},""" +
                """"oauth2":{"type":"oauth2","flows":{"clientCredentials":{""" +
                """"tokenUrl":"https://auth.example.com/token","scopes":{"orders:read":"Read orders"}}}},""" +
                """"apiKeyAuth":{"type":"apiKey","name":"X-API-Key","in":"header"}}""",
            document.path("components").path("securitySchemes").toString(),
        )
    }

    @Test
    fun `an application whose routes use two different schemes with the same name fails to start`() {
        val error = assertFailsWith<IllegalStateException> { start(ConflictingSchemesApp::class.java) }

        assertContains(error.message.orEmpty(), "Two different security schemes are named \"auth\"")
    }

    @Test
    fun `a response's headers are served with their schema and example`() {
        val headers = paths.path("/invoices").path("post").path("responses").path("201").path("headers")
        assertEquals(
            """{"Location":{"description":"The new invoice's URL","required":true,""" +
                """"schema":{"type":"string","format":"uri"},"example":"https://api.example.com/invoices/7"}}""",
            headers.toString(),
        )
    }

    @Test
    fun `examples of Kotlin types are written by the application's mapper, with Jackson's Kotlin module`() {
        val total = document.path("components").path("examples").path("total").path("value")
        assertEquals("""{"orderId":42,"cents":4000000000}""", total.toString())
        val since = paths.path("/orders/{id}/total").path("get").path("parameters").path(1)
        assertEquals("since", since.path("name").asText())
        assertEquals("18446744073709551615", since.path("example").toString())
    }

    @Test
    fun `unsigned integers and Byte are served as integers in their own range, in routes and controllers alike`() {
        val uint8 = """{"type":"integer","format":"uint8","minimum":0,"maximum":255}"""
        val uint32 = """{"type":"integer","format":"uint32","minimum":0,"maximum":4294967295}"""
        val uint64 = """{"type":"integer","format":"uint64","minimum":0,"maximum":18446744073709551615}"""
        val schemas = document.path("components").path("schemas")

        val limit = paths.path("/counters").path("get").path("parameters").path(0)
        assertJsonEquals("""{"name":"limit","in":"query","schema":$uint32}""", limit.toString())
        val since = paths.path("/orders/{id}/total").path("get").path("parameters").path(1)
        assertJsonEquals(uint64, since.path("schema").toString())
        assertJsonEquals(
            """{"small":$uint8,"medium":{"type":"integer","format":"uint16","minimum":0,"maximum":65535},""" +
                """"large":$uint32,"huge":$uint64,"optional":$uint32,""" +
                """"signed":{"type":"integer","format":"int8","minimum":-128,"maximum":127},""" +
                """"history":{"type":"array","items":$uint32},""" +
                """"totals":{"type":"object","additionalProperties":$uint64},""" +
                """"renamed":$uint32,"plain":{"type":"integer","format":"int32"}}""",
            schemas.path("TestCountersDto").path("properties").toString(),
        )
        assertJsonEquals(uint32, schemas.path("TestTotalDto").path("properties").path("cents").toString())
        assertJsonEquals(
            """{"remaining":$uint32,"burst":$uint8}""",
            schemas.path("TestQuotaDto").path("properties").toString(),
        )
    }
}
