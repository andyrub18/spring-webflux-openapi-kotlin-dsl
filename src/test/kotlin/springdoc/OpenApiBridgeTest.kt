package io.github.andyrub18.openapi.springdoc

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.module.kotlin.KotlinModule
import io.github.andyrub18.openapi.dsl.DocumentDsl
import io.github.andyrub18.openapi.dsl.OperationDsl
import io.github.andyrub18.openapi.dsl.apiKeyScheme
import io.github.andyrub18.openapi.dsl.basicScheme
import io.github.andyrub18.openapi.dsl.bearerScheme
import io.github.andyrub18.openapi.dsl.body
import io.github.andyrub18.openapi.dsl.oauth2Scheme
import io.github.andyrub18.openapi.dsl.openIdConnectScheme
import io.github.andyrub18.openapi.fixtures.TestCodeDto
import io.github.andyrub18.openapi.fixtures.TestCountersDto
import io.github.andyrub18.openapi.fixtures.TestCustomerDto
import io.github.andyrub18.openapi.fixtures.TestEventDto
import io.github.andyrub18.openapi.fixtures.TestLineDto
import io.github.andyrub18.openapi.fixtures.TestOrderDto
import io.github.andyrub18.openapi.fixtures.TestPageDto
import io.github.andyrub18.openapi.fixtures.TestRequestDto
import io.github.andyrub18.openapi.fixtures.TestResponseDto
import io.github.andyrub18.openapi.fixtures.TestStatus
import io.github.andyrub18.openapi.model.ApiKeyLocation
import io.github.andyrub18.openapi.model.DocumentSpec
import io.github.andyrub18.openapi.webflux.documents
import io.swagger.v3.core.converter.AnnotatedType
import io.swagger.v3.core.converter.ModelConverters
import io.swagger.v3.core.converter.ResolvedSchema
import io.swagger.v3.core.util.Json
import io.swagger.v3.core.util.Json31
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.SpecVersion
import io.swagger.v3.oas.models.Components
import io.swagger.v3.oas.models.examples.Example
import io.swagger.v3.oas.models.media.Schema
import io.swagger.v3.oas.models.Operation
import io.swagger.v3.oas.models.PathItem
import io.swagger.v3.oas.models.Paths
import io.swagger.v3.oas.models.parameters.Parameter
import io.swagger.v3.oas.models.responses.ApiResponse
import io.swagger.v3.oas.models.responses.ApiResponses
import io.swagger.v3.oas.models.security.SecurityRequirement
import io.swagger.v3.oas.models.security.SecurityScheme
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.springdoc.core.converters.KotlinInlineClassUnwrappingConverter
import org.springdoc.core.models.GroupedOpenApi
import org.springdoc.core.properties.SpringDocConfigProperties
import org.springdoc.core.providers.ObjectMapperProvider
import org.springdoc.core.utils.SpringDocAnnotationsUtils
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.web.reactive.function.server.RouterFunction
import org.springframework.web.reactive.function.server.RouterFunctionDsl
import org.springframework.web.reactive.function.server.ServerResponse
import org.springframework.web.reactive.function.server.router
import tools.jackson.databind.ObjectMapper
import tools.jackson.databind.PropertyNamingStrategies
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.jacksonObjectMapper
import java.net.URI
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import kotlin.reflect.KType
import kotlin.reflect.jvm.javaType
import kotlin.reflect.typeOf
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OpenApiBridgeTest {

    @BeforeTest
    fun setUp() {
        // springdoc clears its per-thread schema cache after each document; these tests run outside it
        SpringDocAnnotationsUtils.clearCache(null)
        // As springdoc does when Jackson 2's Kotlin module is on the classpath, as the README asks: without it,
        // a value class property such as a UInt has a mangled name
        listOf(Json.mapper(), Json31.mapper()).forEach { it.registerModule(KotlinModule.Builder().build()) }
    }

    /** The application's router beans, which [customise] gives the bridge. */
    private val routers = mutableListOf<RouterFunction<*>>()

    /** The package of the class that declares each of [routers], where known. */
    private val packages = mutableMapOf<RouterFunction<*>, String>()

    /** Adds a router with one route, [method] [path], documented with [block], declared in [packageName]. */
    private fun documented(
        method: HttpMethod,
        path: String,
        packageName: String? = null,
        block: OperationDsl.() -> Unit = {},
    ) {
        val routerFunction = router {
            (method(method) and path(path)) { ServerResponse.ok().build() }
            documents(block)
        }
        routers += routerFunction
        packageName?.let { packages[routerFunction] = it }
    }

    /**
     * Runs the library's customizer on [openApi], as springdoc does, given the application's [routers],
     * [mapper], what applies to the whole [document] and its springdoc [properties], and returns the JSON
     * swagger-core writes, with the mapper springdoc uses for the document's OpenAPI version. With a [group],
     * [openApi] is the group's document, and the customizer the one the auto-configuration adds to the group.
     *
     * As in an application, the bridge is also one of swagger-core's model converters, behind springdoc's
     * Kotlin converter: springdoc adds the application's `ModelConverter` beans, the bridge among them, before
     * its own auto-configured ones, and swagger-core runs the converter added last first.
     */
    private fun customise(
        openApi: OpenAPI = OpenAPI(),
        mapper: ObjectMapper = jacksonObjectMapper(),
        document: DocumentSpec = DocumentSpec(),
        properties: SpringDocConfigProperties = SpringDocConfigProperties(),
        group: GroupedOpenApi? = null,
    ): JsonNode {
        val bridge = OpenApiBridge(mapper, routers, document, properties) { packages[it] }
        val converters = ModelConverters.getInstance(openApi.specVersion == SpecVersion.V31)
        val kotlinConverter = KotlinInlineClassUnwrappingConverter(ObjectMapperProvider(SpringDocConfigProperties()))
        val added = listOf(bridge, kotlinConverter)
        added.forEach(converters::addConverter)
        try {
            if (group == null) bridge.customise(openApi) else bridge.groupCustomizer(group).customise(openApi)
        } finally {
            added.forEach(converters::removeConverter)
        }
        return openApi.toJson()
    }

    /** The JSON swagger-core writes for this document, with the mapper springdoc uses for its OpenAPI version. */
    private fun OpenAPI.toJson(): JsonNode {
        val writer = if (specVersion == SpecVersion.V31) Json31.mapper() else Json.mapper()
        return writer.readTree(writer.writeValueAsString(this))
    }

    private fun openApi(version: SpecVersion): OpenAPI =
        if (version == SpecVersion.V31) OpenAPI(SpecVersion.V31).openapi("3.1.0") else OpenAPI()

    @Test
    fun `a router the application doesn't serve is not in its document`() {
        router {
            GET("/stray") { ServerResponse.ok().build() }
            documents { summary = "Not served" }
        }

        val paths = customise().path("paths")

        assertTrue(paths.path("/stray").isMissingNode, paths.toString())
    }

    @Test
    fun `paths appear in the order the routes were declared`() {
        routers += router {
            for (path in listOf("/zebras", "/apples", "/mangoes")) {
                GET(path) { ServerResponse.ok().build() }
                documents { summary = path }
            }
        }
        routers += router {
            GET("/bananas") { ServerResponse.ok().build() }
            documents { summary = "/bananas" }
        }

        val paths = customise().path("paths").fieldNames().asSequence().toList()

        assertEquals(listOf("/zebras", "/apples", "/mangoes", "/bananas"), paths)
    }

    @Test
    fun `an operation springdoc already built keeps what the route's description doesn't set`() {
        val existing = Operation()
            .operationId("fromAnnotation")
            .description("Written by springdoc")
            .addParametersItem(Parameter().name("id").`in`("path").required(true))
            .responses(ApiResponses().addApiResponse("200", ApiResponse().description("OK")))
        val openApi = OpenAPI().paths(Paths().addPathItem("/orders/{id}", PathItem().get(existing)))
        documented(HttpMethod.GET, "/orders/{id}") {
            operationId = "getOrder"
            summary = "Get an order"
            response(HttpStatus.NOT_FOUND) { description = "No such order" }
        }

        val get = customise(openApi).path("paths").path("/orders/{id}").path("get")

        assertEquals("getOrder", get.path("operationId").asText())
        assertEquals("Get an order", get.path("summary").asText())
        assertEquals("Written by springdoc", get.path("description").asText())
        assertEquals("id", get.path("parameters").path(0).path("name").asText())
        assertEquals("OK", get.path("responses").path("200").path("description").asText())
        assertEquals("No such order", get.path("responses").path("404").path("description").asText())
    }

    @Test
    fun `paths springdoc wrote for other routes are kept`() {
        val openApi = OpenAPI().paths(Paths().addPathItem("/health", PathItem().get(Operation().operationId("health"))))
        documented(HttpMethod.GET, "/orders") { operationId = "listOrders" }

        val paths = customise(openApi).path("paths")

        assertEquals("health", paths.path("/health").path("get").path("operationId").asText())
        assertEquals("listOrders", paths.path("/orders").path("get").path("operationId").asText())
    }

    @Test
    fun `an operation without responses gets 200 OK, since OpenAPI requires one`() {
        documented(HttpMethod.DELETE, "/orders/{id}") { operationId = "deleteOrder" }

        val responses = customise().path("paths").path("/orders/{id}").path("delete").path("responses")

        assertEquals(listOf("200"), responses.fieldNames().asSequence().toList())
        assertEquals("OK", responses.path("200").path("description").asText())
    }

    @Test
    fun `a response without a description gets the one springdoc gives its own responses`() {
        documented(HttpMethod.POST, "/orders") {
            response(HttpStatus.CREATED, body<TestResponseDto>())
            response(HttpStatus.NOT_FOUND) {}
            response(299) {}
            response(HttpStatus.BAD_REQUEST) { description = "Invalid input" }
        }

        val responses = customise().path("paths").path("/orders").path("post").path("responses")

        assertEquals(
            listOf("201" to "Created", "404" to "Not Found", "299" to "default response", "400" to "Invalid input"),
            responses.properties().map { (code, response) -> code to response.path("description").asText() },
        )
    }

    @Test
    fun `Spring path patterns become OpenAPI path templates`() {
        documented(HttpMethod.GET, "/orders/{id:\\d+}") {}
        documented(HttpMethod.GET, "/countries/{code:[A-Z]{2}}/cities/{city}") {}
        documented(HttpMethod.GET, "/files/{*path}") {}
        documented(HttpMethod.GET, "no-leading-slash") {}

        val paths = customise().path("paths").fieldNames().asSequence().toList()

        assertEquals(
            listOf("/orders/{id}", "/countries/{code}/cities/{city}", "/files/{path}", "/no-leading-slash"),
            paths,
        )
    }

    @Test
    fun `a route with a method OpenAPI has no operation for fails the startup check`() {
        documented(HttpMethod.valueOf("QUERY"), "/orders/search") {}

        val error = assertFailsWith<IllegalStateException> {
            OpenApiBridge(jacksonObjectMapper(), routers).afterSingletonsInstantiated()
        }

        assertContains(error.message.orEmpty(), "QUERY route, /orders/search")
    }

    // ── parameters ────────────────────────────────────────────────────────────

    /** The parameters of the [method] operation on [path], as JSON. */
    private fun JsonNode.parameters(path: String, method: String = "get"): String =
        path("paths").path(path).path(method).path("parameters").toString()

    @ParameterizedTest
    @EnumSource(SpecVersion::class)
    fun `every variable in a route's path is a required string path parameter`(version: SpecVersion) {
        documented(HttpMethod.GET, "/countries/{code:[A-Z]{2}}/cities/{city}") {}
        documented(HttpMethod.GET, "/files/{*path}") {}

        val document = customise(openApi(version))

        assertEquals(
            """[{"name":"code","in":"path","required":true,"schema":{"type":"string"}},""" +
                """{"name":"city","in":"path","required":true,"schema":{"type":"string"}}]""",
            document.parameters("/countries/{code}/cities/{city}"),
        )
        assertEquals(
            """[{"name":"path","in":"path","required":true,"schema":{"type":"string"}}]""",
            document.parameters("/files/{path}"),
        )
    }

    @Test
    fun `the variables of the nests a route is in are path parameters too`() {
        routers += router {
            "/orders/{orderId}".nest {
                GET("/lines/{line}") { ServerResponse.ok().build() }
                documents { pathParameter<Int>("line") }
            }
        }

        val document = customise()

        assertEquals(
            """[{"name":"orderId","in":"path","required":true,"schema":{"type":"string"}},""" +
                """{"name":"line","in":"path","required":true,"schema":{"type":"integer","format":"int32"}}]""",
            document.parameters("/orders/{orderId}/lines/{line}"),
        )
    }

    @Test
    fun `a route without variables or declared parameters has no parameters`() {
        documented(HttpMethod.GET, "/orders") {}

        val get = customise().path("paths").path("/orders").path("get")

        assertFalse(get.has("parameters"), get.toString())
    }

    @ParameterizedTest
    @EnumSource(SpecVersion::class)
    fun `a declared parameter's type becomes its schema, inline`(version: SpecVersion) {
        documented(HttpMethod.GET, "/orders/{id}") {
            pathParameter<UUID>("id")
            queryParameter<LocalDate?>("since")
            queryParameter<TestStatus?>("status")
            queryParameter<List<TestStatus>?>("statuses")
            headerParameter<Long>("X-Tenant")
            cookieParameter<Boolean?>("beta")
        }

        val document = customise(openApi(version))

        assertEquals(
            """[{"name":"id","in":"path","required":true,"schema":{"type":"string","format":"uuid"}},""" +
                """{"name":"since","in":"query","schema":{"type":"string","format":"date"}},""" +
                """{"name":"status","in":"query","schema":{"type":"string","enum":["OPEN","PAID"]}},""" +
                """{"name":"statuses","in":"query",""" +
                """"schema":{"type":"array","items":{"type":"string","enum":["OPEN","PAID"]}}},""" +
                """{"name":"X-Tenant","in":"header","required":true,"schema":{"type":"integer","format":"int64"}},""" +
                """{"name":"beta","in":"cookie","schema":{"type":"boolean"}}]""",
            document.parameters("/orders/{id}"),
        )
        assertFalse(document.path("components").has("schemas"), document.path("components").toString())
    }

    @Test
    fun `a parameter's description, deprecation and example are written, the example by the application's mapper`() {
        documented(HttpMethod.GET, "/orders") {
            queryParameter<LocalDate?>("since") {
                description = "Only orders placed since this day"
                example = LocalDate.of(2026, 12, 1)
                deprecated = true
            }
            queryParameter<TestStatus?>("status") { example = TestStatus.PAID }
        }

        assertEquals(
            """[{"name":"since","in":"query","description":"Only orders placed since this day","deprecated":true,""" +
                """"schema":{"type":"string","format":"date"},"example":"2026-12-01"},""" +
                """{"name":"status","in":"query","schema":{"type":"string","enum":["OPEN","PAID"]},""" +
                """"example":"PAID"}]""",
            customise().parameters("/orders"),
        )
    }

    @Test
    fun `path parameters come in the path's order, then the others in the order they were declared`() {
        documented(HttpMethod.GET, "/a/{first}/b/{second}") {
            queryParameter<String?>("q")
            pathParameter<Int>("second")
            headerParameter<String?>("X-Trace")
        }

        val names = customise().path("paths").path("/a/{first}/b/{second}").path("get").path("parameters")
            .map { it.path("name").asText() }

        assertEquals(listOf("first", "second", "q", "X-Trace"), names)
    }

    @Test
    fun `parameters springdoc already has are kept, unless a declared one has the same name and location`() {
        val existing = Operation()
            .addParametersItem(Parameter().name("id").`in`("path").required(true).description("From an annotation"))
            .addParametersItem(Parameter().name("fromAnnotation").`in`("query"))
            .addParametersItem(Parameter().name("X-Trace").`in`("header").description("Old"))
        val openApi = OpenAPI().paths(Paths().addPathItem("/orders/{id}", PathItem().get(existing)))
        documented(HttpMethod.GET, "/orders/{id}") {
            headerParameter<String?>("x-trace") { description = "New" }
            queryParameter<Int?>("page")
        }

        val parameters = customise(openApi).path("paths").path("/orders/{id}").path("get").path("parameters")

        assertEquals(
            listOf("id" to "From an annotation", "fromAnnotation" to "", "x-trace" to "New", "page" to ""),
            parameters.map { it.path("name").asText() to it.path("description").asText() },
        )
    }

    // ── response headers, in OpenAPI 3.0 and 3.1 ─────────────────────────────

    /** The headers of the [status] response of the [method] operation on [path], as JSON. */
    private fun JsonNode.headers(path: String, status: String, method: String = "get"): String =
        path("paths").path(path).path(method).path("responses").path(status).path("headers").toString()

    @ParameterizedTest
    @EnumSource(SpecVersion::class)
    fun `a response header's type becomes its schema, inline`(version: SpecVersion) {
        documented(HttpMethod.POST, "/orders") {
            response(HttpStatus.CREATED) {
                header<URI>("Location") {
                    description = "The new order's URL"
                    example = URI("https://api.example.com/orders/42")
                }
                header<Int?>("X-Rate-Limit-Remaining")
                header<UUID>("X-Request-Id") { deprecated = true }
                header<List<TestStatus>?>("X-Statuses")
            }
        }

        val document = customise(openApi(version))

        assertEquals(
            """{"Location":{"description":"The new order's URL","required":true,""" +
                """"schema":{"type":"string","format":"uri"},"example":"https://api.example.com/orders/42"},""" +
                """"X-Rate-Limit-Remaining":{"schema":{"type":"integer","format":"int32"}},""" +
                """"X-Request-Id":{"required":true,"deprecated":true,"schema":{"type":"string","format":"uuid"}},""" +
                """"X-Statuses":{"schema":{"type":"array","items":{"type":"string","enum":["OPEN","PAID"]}}}}""",
            document.headers("/orders", "201", method = "post"),
        )
        assertFalse(document.path("components").has("schemas"), document.path("components").toString())
    }

    @Test
    fun `a response header's example is written by the application's mapper`() {
        documented(HttpMethod.GET, "/orders") {
            response(HttpStatus.OK) {
                header<LocalDate>("X-Valid-Until") { example = LocalDate.of(2026, 12, 31) }
                header<TestStatus?>("X-Status") { example = TestStatus.PAID }
            }
        }

        assertEquals(
            """{"X-Valid-Until":{"required":true,"schema":{"type":"string","format":"date"},""" +
                """"example":"2026-12-31"},""" +
                """"X-Status":{"schema":{"type":"string","enum":["OPEN","PAID"]},"example":"PAID"}}""",
            customise().headers("/orders", "200"),
        )
    }

    @Test
    fun `headers come before the response's content, and a response without headers has none`() {
        documented(HttpMethod.GET, "/orders") {
            response(HttpStatus.OK) {
                description = "The orders"
                content(body<List<TestResponseDto>>())
                header<Int>("X-Total-Count")
            }
            response(HttpStatus.NOT_FOUND) { description = "No orders" }
        }

        val responses = customise().path("paths").path("/orders").path("get").path("responses")

        assertEquals(listOf("description", "headers", "content"), responses.path("200").names())
        assertFalse(responses.path("404").has("headers"), responses.toString())
    }

    // ── body schemas, in OpenAPI 3.0 and 3.1 ─────────────────────────────────

    @ParameterizedTest
    @EnumSource(SpecVersion::class)
    fun `a class body refers to its schema in components`(version: SpecVersion) {
        documented(HttpMethod.POST, "/orders") {
            requestBody(body<TestRequestDto> {})
            response(HttpStatus.OK, body<TestResponseDto> {})
        }

        val document = customise(openApi(version))
        val post = document.path("paths").path("/orders").path("post")

        val requestSchema = post.path("requestBody").contentSchema()
        assertEquals("#/components/schemas/TestRequestDto", requestSchema.path("\$ref").asText())
        val requestProperties = requestSchema.resolveIn(document).path("properties")
        assertEquals("string", requestProperties.path("name").path("type").asText())
        val responseSchema = post.path("responses").path("200").contentSchema()
        assertEquals("#/components/schemas/TestResponseDto", responseSchema.path("\$ref").asText())
        assertEquals(listOf("id", "name"), responseSchema.resolveIn(document).path("properties").names().sorted())
    }

    @ParameterizedTest
    @EnumSource(SpecVersion::class)
    fun `a List body is an array of its element's schema`(version: SpecVersion) {
        documented(HttpMethod.GET, "/orders") {
            response(HttpStatus.OK, body<List<TestResponseDto>> {})
        }

        val document = customise(openApi(version))
        val schema = document.path("paths").path("/orders").path("get").path("responses").path("200").contentSchema()

        assertEquals("array", schema.path("type").asText())
        assertEquals("#/components/schemas/TestResponseDto", schema.path("items").path("\$ref").asText())
        assertEquals(emptyList(), danglingSchemaRefs(document))
    }

    @ParameterizedTest
    @EnumSource(SpecVersion::class)
    fun `a Map body is an object whose values have the value type's schema`(version: SpecVersion) {
        documented(HttpMethod.GET, "/orders/by-name") {
            response(HttpStatus.OK, body<Map<String, TestResponseDto>> {})
        }

        val document = customise(openApi(version))
        val schema = document.path("paths").path("/orders/by-name").path("get").path("responses").path("200")
            .contentSchema()

        assertEquals("object", schema.path("type").asText())
        assertEquals("#/components/schemas/TestResponseDto", schema.path("additionalProperties").path("\$ref").asText())
        assertEquals(emptyList(), danglingSchemaRefs(document))
    }

    @ParameterizedTest
    @EnumSource(SpecVersion::class)
    fun `a String body is an inline string schema, and adds nothing to components`(version: SpecVersion) {
        documented(HttpMethod.GET, "/greeting") {
            response(HttpStatus.OK, body<String> { mediaType = "text/plain" })
        }

        val document = customise(openApi(version))
        val schema = document.path("paths").path("/greeting").path("get").path("responses").path("200")
            .contentSchema("text/plain")

        assertEquals("string", schema.path("type").asText())
        assertFalse(schema.has("\$ref"), schema.toString())
        assertTrue(document.path("components").path("schemas").isEmpty, document.path("components").toString())
    }

    @ParameterizedTest
    @EnumSource(SpecVersion::class)
    fun `classes a body's properties use are added to components too`(version: SpecVersion) {
        documented(HttpMethod.GET, "/orders/{id}") {
            response(HttpStatus.OK, body<TestOrderDto> {})
        }

        val document = customise(openApi(version))
        val schemas = document.path("components").path("schemas")

        assertEquals(listOf("TestCustomerDto", "TestLineDto", "TestOrderDto"), schemas.names().sorted())
        assertEquals(emptyList(), danglingSchemaRefs(document))
    }

    @ParameterizedTest
    @EnumSource(SpecVersion::class)
    fun `a generic body refers to a schema that exists, with its type argument applied`(version: SpecVersion) {
        documented(HttpMethod.GET, "/orders") {
            response(HttpStatus.OK, body<TestPageDto<TestResponseDto>> {})
        }

        val document = customise(openApi(version))
        val schema = document.path("paths").path("/orders").path("get").path("responses").path("200").contentSchema()
        val page = schema.resolveIn(document)

        assertEquals(emptyList(), danglingSchemaRefs(document))
        assertEquals("array", page.path("properties").path("items").path("type").asText())
        assertEquals(
            "#/components/schemas/TestResponseDto",
            page.path("properties").path("items").path("items").path("\$ref").asText(),
        )
    }

    @Test
    fun `one body used by several routes adds its schema once`() {
        val body = body<TestResponseDto> {}
        documented(HttpMethod.GET, "/a") { response(HttpStatus.OK, body) }
        documented(HttpMethod.GET, "/b") { response(HttpStatus.OK, body) }

        val document = customise()

        assertEquals(listOf("TestResponseDto"), document.path("components").path("schemas").names())
    }

    // ── Kotlin integers, in OpenAPI 3.0 and 3.1 ──────────────────────────────

    private val uint8 = """{"type":"integer","format":"uint8","minimum":0,"maximum":255}"""
    private val uint16 = """{"type":"integer","format":"uint16","minimum":0,"maximum":65535}"""
    private val uint32 = """{"type":"integer","format":"uint32","minimum":0,"maximum":4294967295}"""
    private val uint64 = """{"type":"integer","format":"uint64","minimum":0,"maximum":18446744073709551615}"""
    private val int8 = """{"type":"integer","format":"int8","minimum":-128,"maximum":127}"""

    @ParameterizedTest
    @EnumSource(SpecVersion::class)
    fun `unsigned integers and Byte are integers in their own range, as parameters and headers`(
        version: SpecVersion,
    ) {
        documented(HttpMethod.GET, "/counters") {
            queryParameter<UByte>("small")
            queryParameter<UShort?>("medium")
            queryParameter<UInt>("large")
            queryParameter<ULong>("huge")
            queryParameter<Byte>("signed")
            queryParameter<List<UInt>?>("history")
            response(HttpStatus.OK) { header<UInt?>("X-Remaining") }
        }

        val document = customise(openApi(version))

        assertJsonEquals(
            """[{"name":"small","in":"query","required":true,"schema":$uint8},""" +
                """{"name":"medium","in":"query","schema":$uint16},""" +
                """{"name":"large","in":"query","required":true,"schema":$uint32},""" +
                """{"name":"huge","in":"query","required":true,"schema":$uint64},""" +
                """{"name":"signed","in":"query","required":true,"schema":$int8},""" +
                """{"name":"history","in":"query","schema":{"type":"array","items":$uint32}}]""",
            document.parameters("/counters"),
        )
        assertJsonEquals("""{"X-Remaining":{"schema":$uint32}}""", document.headers("/counters", "200"))
        assertFalse(document.path("components").has("schemas"), document.path("components").toString())
    }

    @ParameterizedTest
    @EnumSource(SpecVersion::class)
    fun `a class's unsigned and Byte properties are integers in their own range, under their JSON names`(
        version: SpecVersion,
    ) {
        documented(HttpMethod.GET, "/counters") {
            response(HttpStatus.OK, body<TestCountersDto>())
        }

        val document = customise(openApi(version))

        assertJsonEquals(
            """{"small":$uint8,"medium":$uint16,"large":$uint32,"huge":$uint64,"optional":$uint32,"signed":$int8,""" +
                """"history":{"type":"array","items":$uint32},""" +
                """"totals":{"type":"object","additionalProperties":$uint64},""" +
                """"renamed":$uint32,"plain":{"type":"integer","format":"int32"}}""",
            document.path("components").path("schemas").path("TestCountersDto").path("properties").toString(),
        )
    }

    @ParameterizedTest
    @EnumSource(SpecVersion::class)
    fun `a generic class's properties of an unsigned type argument are integers in its range`(version: SpecVersion) {
        documented(HttpMethod.GET, "/history") {
            response(HttpStatus.OK, body<TestPageDto<UInt>>())
        }

        val document = customise(openApi(version))
        val page = document.path("paths").path("/history").path("get").path("responses").path("200").contentSchema()
            .resolveIn(document)

        assertJsonEquals("""{"type":"array","items":$uint32}""", page.path("properties").path("items").toString())
    }

    @ParameterizedTest
    @EnumSource(SpecVersion::class)
    fun `a body of an unsigned type, or of a list or map of one, is an integer in its range`(version: SpecVersion) {
        documented(HttpMethod.GET, "/counters/large") { response(HttpStatus.OK, body<UInt>()) }
        documented(HttpMethod.GET, "/counters/history") { response(HttpStatus.OK, body<List<UInt>>()) }
        documented(HttpMethod.GET, "/counters/totals") { response(HttpStatus.OK, body<Map<String, ULong>>()) }

        val document = customise(openApi(version))
        fun schema(path: String) =
            document.path("paths").path(path).path("get").path("responses").path("200").contentSchema().toString()

        assertJsonEquals(uint32, schema("/counters/large"))
        assertJsonEquals("""{"type":"array","items":$uint32}""", schema("/counters/history"))
        assertJsonEquals("""{"type":"object","additionalProperties":$uint64}""", schema("/counters/totals"))
        assertFalse(document.path("components").has("schemas"), document.path("components").toString())
    }

    @ParameterizedTest
    @EnumSource(SpecVersion::class)
    fun `an unsigned property whose schema an annotation sets keeps it`(version: SpecVersion) {
        documented(HttpMethod.GET, "/codes") { response(HttpStatus.OK, body<TestCodeDto>()) }

        val document = customise(openApi(version))

        assertJsonEquals(
            """{"code":{"type":"string"}}""",
            document.path("components").path("schemas").path("TestCodeDto").path("properties").toString(),
        )
    }

    @ParameterizedTest
    @EnumSource(SpecVersion::class)
    fun `in front of swagger-core alone, the bridge documents unsigned integers and the classes that use them`(
        version: SpecVersion,
    ) {
        // As when springdoc's Kotlin converter is turned off, or runs after the bridge: the bridge sees a UInt
        // itself, not the Int it wraps
        val converters = ModelConverters(version == SpecVersion.V31)
        converters.addConverter(OpenApiBridge(jacksonObjectMapper(), emptyList()))
        val writer = if (version == SpecVersion.V31) Json31.mapper() else Json.mapper()
        fun resolve(type: KType): ResolvedSchema =
            converters.resolveAsResolvedSchema(AnnotatedType(type.javaType).resolveAsRef(true))
        fun Schema<*>.json(): String = writer.writeValueAsString(this)

        assertJsonEquals(uint32, resolve(typeOf<UInt>()).schema.json())
        assertJsonEquals("""{"type":"array","items":$uint32}""", resolve(typeOf<List<UInt>>()).schema.json())
        val counters = resolve(typeOf<TestCountersDto>()).referencedSchemas.getValue("TestCountersDto")
        assertJsonEquals(uint8, counters.properties.getValue("small").json())
        assertJsonEquals(uint32, counters.properties.getValue("optional").json())
        assertJsonEquals("""{"type":"array","items":$uint32}""", counters.properties.getValue("history").json())
    }

    // ── examples, in OpenAPI 3.0 and 3.1 ─────────────────────────────────────

    @ParameterizedTest
    @EnumSource(SpecVersion::class)
    fun `an example's value is written as the JSON of the object`(version: SpecVersion) {
        documented(HttpMethod.GET, "/orders/{id}") {
            response(HttpStatus.OK, body<TestResponseDto> {
                example("found") {
                    summary = "An order"
                    description = "The order with id 1"
                    value = TestResponseDto(id = 1, name = "book")
                }
            })
        }

        val document = customise(openApi(version))
        val example = document.path("components").path("examples").path("found")

        assertEquals("""{"id":1,"name":"book"}""", example.path("value").toString())
        assertEquals("An order", example.path("summary").asText())
        assertEquals("The order with id 1", example.path("description").asText())
        val reference = document.path("paths").path("/orders/{id}").path("get").path("responses").path("200")
            .path("content").path("application/json").path("examples").path("found")
        assertEquals("#/components/examples/found", reference.path("\$ref").asText())
    }

    @ParameterizedTest
    @EnumSource(SpecVersion::class)
    fun `nested objects, lists and strings are written as JSON`(version: SpecVersion) {
        documented(HttpMethod.POST, "/orders") {
            requestBody(body<TestOrderDto> {
                example("order") {
                    value = TestOrderDto(1, TestCustomerDto("Alice"), listOf(TestLineDto("book", 2)))
                }
            })
            response(HttpStatus.OK, body<List<TestResponseDto>> {
                example("orders") { value = listOf(TestResponseDto(1, "book"), TestResponseDto(2, "pen")) }
            })
            response(HttpStatus.ACCEPTED, body<String> {
                mediaType = "text/plain"
                example("accepted") { value = "queued" }
            })
        }

        val examples = customise(openApi(version)).path("components").path("examples")

        assertEquals(
            """{"id":1,"customer":{"name":"Alice"},"lines":[{"item":"book","quantity":2}]}""",
            examples.path("order").path("value").toString(),
        )
        assertEquals(
            """[{"id":1,"name":"book"},{"id":2,"name":"pen"}]""",
            examples.path("orders").path("value").toString(),
        )
        assertEquals("\"queued\"", examples.path("accepted").path("value").toString())
    }

    @Test
    fun `an example is written with the application's mapper settings`() {
        val snakeCase = JsonMapper.builder().propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE).build()
        documented(HttpMethod.GET, "/events/{id}") {
            response(HttpStatus.OK, body<TestEventDto> {
                example("event") { value = TestEventDto("created", Instant.parse("2026-12-01T10:15:30Z")) }
            })
        }

        val value = customise(mapper = snakeCase).path("components").path("examples").path("event").path("value")

        assertEquals("""{"event_name":"created","occurred_at":"2026-12-01T10:15:30Z"}""", value.toString())
    }

    @Test
    fun `an example without a value has no value`() {
        documented(HttpMethod.GET, "/orders") {
            response(HttpStatus.OK, body<TestResponseDto> {
                example("placeholder") { summary = "To be written" }
            })
        }

        val example = customise().path("components").path("examples").path("placeholder")

        assertEquals("To be written", example.path("summary").asText())
        assertFalse(example.has("value"), example.toString())
    }

    // ── example names ─────────────────────────────────────────────────────────

    /** The example the operation's [mediaType] lists under [name], followed to `components/examples`. */
    private fun JsonNode.example(document: JsonNode, name: String, mediaType: String = "application/json") =
        path("content").path(mediaType).path("examples").path(name).resolveIn(document)

    @Test
    fun `two different examples with the same name each keep their own value`() {
        documented(HttpMethod.GET, "/orders/{id}") {
            response(HttpStatus.OK, body<TestResponseDto> {
                example("default") { value = TestResponseDto(1, "book") }
            })
        }
        documented(HttpMethod.POST, "/customers") {
            requestBody(body<TestRequestDto> {
                example("default") { value = TestRequestDto("Alice") }
            })
        }

        val document = customise()
        val paths = document.path("paths")

        val order = paths.path("/orders/{id}").path("get").path("responses").path("200").example(document, "default")
        assertEquals("""{"id":1,"name":"book"}""", order.path("value").toString())
        val customer = paths.path("/customers").path("post").path("requestBody").example(document, "default")
        assertEquals("""{"name":"Alice"}""", customer.path("value").toString())
        assertEquals(listOf("default", "default_2"), document.path("components").path("examples").names())
    }

    @Test
    fun `an example used by several routes is added once`() {
        val body = body<TestResponseDto> { example("book") { value = TestResponseDto(1, "book") } }
        documented(HttpMethod.GET, "/orders/{id}") { response(HttpStatus.OK, body) }
        documented(HttpMethod.PUT, "/orders/{id}") { response(HttpStatus.OK, body) }

        val document = customise()
        val pathItem = document.path("paths").path("/orders/{id}")

        assertEquals(listOf("book"), document.path("components").path("examples").names())
        for (method in listOf("get", "put")) {
            val reference = pathItem.path(method).path("responses").path("200")
                .path("content").path("application/json").path("examples").path("book")
            assertEquals("#/components/examples/book", reference.path("\$ref").asText(), method)
        }
    }

    @Test
    fun `equal examples defined separately are added once`() {
        for (path in listOf("/a", "/b")) {
            val body = body<TestResponseDto> { example("book") { value = TestResponseDto(1, "book") } }
            documented(HttpMethod.GET, path) { response(HttpStatus.OK, body) }
        }

        assertEquals(listOf("book"), customise().path("components").path("examples").names())
    }

    @Test
    fun `an example no documented route uses is not in the document`() {
        body<TestResponseDto> { example("unused") { value = TestResponseDto(9, "unused") } }
        documented(HttpMethod.GET, "/orders") { summary = "List orders" }

        val document = customise()

        assertFalse(document.path("components").path("examples").has("unused"), document.toString())
    }

    @Test
    fun `an example already in components is kept, and the route's gets another key`() {
        val openApi = OpenAPI().components(
            Components().addExamples("default", Example().summary("Written elsewhere").value("elsewhere")),
        )
        documented(HttpMethod.GET, "/orders/{id}") {
            response(HttpStatus.OK, body<TestResponseDto> {
                example("default") { value = TestResponseDto(1, "book") }
            })
        }

        val document = customise(openApi)
        val examples = document.path("components").path("examples")

        assertEquals("Written elsewhere", examples.path("default").path("summary").asText())
        val response = document.path("paths").path("/orders/{id}").path("get").path("responses").path("200")
        assertEquals("""{"id":1,"name":"book"}""", response.example(document, "default").path("value").toString())
    }

    // ── security, in OpenAPI 3.0 and 3.1 ─────────────────────────────────────

    private val bearer = bearerScheme { bearerFormat = "JWT" }
    private val apiKey = apiKeyScheme(ApiKeyLocation.HEADER, "X-API-Key")
    private val oauth = oauth2Scheme {
        authorizationCode(
            authorizationUrl = "https://auth.example.com/authorize",
            tokenUrl = "https://auth.example.com/token",
        ) {
            scope("orders:read", "Read orders")
            scope("orders:write", "Create and change orders")
        }
    }

    private fun document(block: DocumentDsl.() -> Unit): DocumentSpec = DocumentDsl().apply(block).build()

    /** The security of the [method] operation on [path], as JSON. */
    private fun JsonNode.security(path: String, method: String = "get"): String =
        path("paths").path(path).path(method).path("security").toString()

    @ParameterizedTest
    @EnumSource(SpecVersion::class)
    fun `every kind of scheme is written to components, under its name`(version: SpecVersion) {
        val allFlows = oauth2Scheme(name = "allFlows") {
            description = "Every flow"
            implicit(authorizationUrl = "https://auth.example.com/authorize") { scope("orders:read", "Read orders") }
            password(tokenUrl = "https://auth.example.com/token")
            clientCredentials(tokenUrl = "https://auth.example.com/token") { scope("orders:admin", "Manage orders") }
            authorizationCode(
                authorizationUrl = "https://auth.example.com/authorize",
                tokenUrl = "https://auth.example.com/token",
            ) {
                refreshUrl = "https://auth.example.com/refresh"
                scope("orders:read", "Read orders")
            }
        }
        documented(HttpMethod.GET, "/orders") {
            security(bearerScheme {
                bearerFormat = "JWT"
                description = "A token from the login endpoint"
            })
            security(basicScheme())
            security(apiKeyScheme(ApiKeyLocation.QUERY, "key", name = "queryKey"))
            security(allFlows)
            security(openIdConnectScheme("https://auth.example.com/.well-known/openid-configuration"))
        }

        val schemes = customise(openApi(version)).path("components").path("securitySchemes")

        assertEquals(
            """{"bearerAuth":{"type":"http","description":"A token from the login endpoint",""" +
                """"scheme":"bearer","bearerFormat":"JWT"},""" +
                """"basicAuth":{"type":"http","scheme":"basic"},""" +
                """"queryKey":{"type":"apiKey","name":"key","in":"query"},""" +
                """"allFlows":{"type":"oauth2","description":"Every flow","flows":{""" +
                """"implicit":{"authorizationUrl":"https://auth.example.com/authorize",""" +
                """"scopes":{"orders:read":"Read orders"}},""" +
                """"password":{"tokenUrl":"https://auth.example.com/token","scopes":{}},""" +
                """"clientCredentials":{"tokenUrl":"https://auth.example.com/token",""" +
                """"scopes":{"orders:admin":"Manage orders"}},""" +
                """"authorizationCode":{"authorizationUrl":"https://auth.example.com/authorize",""" +
                """"tokenUrl":"https://auth.example.com/token","refreshUrl":"https://auth.example.com/refresh",""" +
                """"scopes":{"orders:read":"Read orders"}}}},""" +
                """"openIdConnect":{"type":"openIdConnect",""" +
                """"openIdConnectUrl":"https://auth.example.com/.well-known/openid-configuration"}}""",
            schemes.toString(),
        )
    }

    @ParameterizedTest
    @EnumSource(SpecVersion::class)
    fun `an operation's security lists each way to meet it, with the scopes it needs`(version: SpecVersion) {
        documented(HttpMethod.GET, "/orders") {
            security(oauth.withScopes("orders:read", "orders:write"))
            security(apiKey, bearer)
        }

        val document = customise(openApi(version))

        assertEquals(
            """[{"oauth2":["orders:read","orders:write"]},{"apiKeyAuth":[],"bearerAuth":[]}]""",
            document.security("/orders"),
        )
        assertEquals(
            listOf("oauth2", "apiKeyAuth", "bearerAuth"),
            document.path("components").path("securitySchemes").names(),
        )
    }

    @ParameterizedTest
    @EnumSource(SpecVersion::class)
    fun `an operation that needs no security has an empty security list`(version: SpecVersion) {
        documented(HttpMethod.GET, "/health") { noSecurity() }

        val document = customise(openApi(version))

        assertEquals("[]", document.security("/health"))
        assertFalse(document.path("components").has("securitySchemes"), document.path("components").toString())
    }

    @Test
    fun `a route that declares no security has none, and only the schemes routes use are in components`() {
        basicScheme(name = "unused")
        documented(HttpMethod.GET, "/orders") { security(bearer) }
        documented(HttpMethod.GET, "/invoices") {}

        val document = customise()

        assertFalse(document.path("paths").path("/invoices").path("get").has("security"), document.toString())
        assertEquals(listOf("bearerAuth"), document.path("components").path("securitySchemes").names())
    }

    @Test
    fun `one scheme used by several routes, or equal schemes defined separately, are written once`() {
        documented(HttpMethod.GET, "/orders") { security(bearerScheme()) }
        documented(HttpMethod.GET, "/invoices") { security(bearerScheme()) }
        documented(HttpMethod.GET, "/customers") { security(bearerScheme()) }

        val schemes = customise().path("components").path("securitySchemes")

        assertEquals("""{"bearerAuth":{"type":"http","scheme":"bearer"}}""", schemes.toString())
    }

    @Test
    fun `a scheme already in components under the same name is kept`() {
        val openApi = OpenAPI().components(
            Components().addSecuritySchemes(
                "bearerAuth",
                SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").description("From the application"),
            ),
        )
        documented(HttpMethod.GET, "/orders") { security(bearer) }

        val document = customise(openApi)

        assertEquals(
            """{"bearerAuth":{"type":"http","description":"From the application","scheme":"bearer"}}""",
            document.path("components").path("securitySchemes").toString(),
        )
        assertEquals("""[{"bearerAuth":[]}]""", document.security("/orders"))
    }

    @Test
    fun `security springdoc already has on an operation is replaced only when the route declares its own`() {
        val basicAuth = listOf(SecurityRequirement().addList("basicAuth"))
        val openApi = OpenAPI().paths(
            Paths()
                .addPathItem("/orders", PathItem().get(Operation().security(basicAuth.toMutableList())))
                .addPathItem("/invoices", PathItem().get(Operation().security(basicAuth.toMutableList())))
                .addPathItem("/health", PathItem().get(Operation().security(basicAuth.toMutableList()))),
        )
        documented(HttpMethod.GET, "/orders") { security(bearer) }
        documented(HttpMethod.GET, "/invoices") { summary = "List invoices" }
        documented(HttpMethod.GET, "/health") { noSecurity() }

        val document = customise(openApi)

        assertEquals("""[{"bearerAuth":[]}]""", document.security("/orders"))
        assertEquals("""[{"basicAuth":[]}]""", document.security("/invoices"))
        assertEquals("[]", document.security("/health"))
    }

    @ParameterizedTest
    @EnumSource(SpecVersion::class)
    fun `the document's default security is its top-level security, and its schemes are in components`(
        version: SpecVersion,
    ) {
        val document = customise(
            openApi(version),
            document = document {
                security(bearer)
                security(oauth.withScopes("orders:read"))
            },
        )

        assertEquals("""[{"bearerAuth":[]},{"oauth2":["orders:read"]}]""", document.path("security").toString())
        assertEquals(listOf("bearerAuth", "oauth2"), document.path("components").path("securitySchemes").names())
    }

    @Test
    fun `the document's default security is added after the document's own, once`() {
        val basic = basicScheme()
        val openApi = OpenAPI().security(mutableListOf(SecurityRequirement().addList("basicAuth")))

        val document = customise(
            openApi,
            document = document {
                security(bearer)
                security(basic)
            },
        )

        assertEquals("""[{"basicAuth":[]},{"bearerAuth":[]}]""", document.path("security").toString())
    }

    @Test
    fun `two different schemes with the same name fail the startup check`() {
        documented(HttpMethod.GET, "/orders") { security(bearerScheme(name = "auth")) }
        documented(HttpMethod.GET, "/invoices") { security(basicScheme(name = "auth")) }

        val error = assertFailsWith<IllegalStateException> {
            OpenApiBridge(jacksonObjectMapper(), routers).afterSingletonsInstantiated()
        }

        assertEquals(
            "Two different security schemes are named \"auth\", and components/securitySchemes can hold only one " +
                "of them: give each its own name",
            error.message,
        )
    }

    @Test
    fun `a route's scheme and a different default scheme with the same name fail the startup check`() {
        documented(HttpMethod.GET, "/orders") { security(bearerScheme { bearerFormat = "JWT" }) }

        assertFailsWith<IllegalStateException> {
            OpenApiBridge(jacksonObjectMapper(), routers, document { security(bearerScheme()) })
                .afterSingletonsInstantiated()
        }
    }

    @Test
    fun `equal schemes defined separately pass the startup check`() {
        documented(HttpMethod.GET, "/orders") { security(bearerScheme()) }
        documented(HttpMethod.GET, "/invoices") { security(bearerScheme()) }

        OpenApiBridge(jacksonObjectMapper(), routers, document { security(bearerScheme()) })
            .afterSingletonsInstantiated()
    }

    // ── springdoc's groups and properties ────────────────────────────────────

    private fun group(block: GroupedOpenApi.Builder.() -> GroupedOpenApi.Builder): GroupedOpenApi =
        GroupedOpenApi.builder().group("test").block().build()

    private fun JsonNode.paths(): Set<String> = path("paths").names().toSet()

    @Test
    fun `a group lists the documented routes whose path it matches, but not those it excludes`() {
        documented(HttpMethod.GET, "/orders")
        documented(HttpMethod.GET, "/orders/{id:\\d+}")
        documented(HttpMethod.GET, "/orders/archive")
        documented(HttpMethod.GET, "/invoices")

        val document = customise(group = group { pathsToMatch("/orders/**").pathsToExclude("/orders/archive") })

        assertEquals(setOf("/orders", "/orders/{id}"), document.paths())
    }

    @Test
    fun `a group lists the routes of the router beans declared in the packages it selects, subpackages included`() {
        documented(HttpMethod.GET, "/orders", "com.example.orders")
        documented(HttpMethod.GET, "/orders/admin", "com.example.orders.admin")
        documented(HttpMethod.GET, "/orders/archive", "com.example.ordersarchive")
        documented(HttpMethod.GET, "/invoices", "com.example.billing")

        assertEquals(
            setOf("/orders", "/orders/admin"),
            customise(group = group { packagesToScan("com.example.orders") }).paths(),
        )
        assertEquals(
            setOf("/orders/archive", "/invoices"),
            customise(group = group { packagesToExclude("com.example.orders") }).paths(),
        )
    }

    @Test
    fun `the routes of a router bean in no known package are listed whatever packages a group selects`() {
        documented(HttpMethod.GET, "/orders")

        val document = customise(group = group { packagesToScan("com.example.billing") })

        assertEquals(setOf("/orders"), document.paths())
    }

    /** Adds a router built with [block], for routes with predicates that [documented] doesn't declare. */
    private fun documentedRouter(block: RouterFunctionDsl.() -> Unit) {
        routers += router(block)
    }

    @Test
    fun `a group selecting media types lists the routes that produce exactly those`() {
        val json = MediaType.APPLICATION_JSON
        val xml = MediaType.APPLICATION_XML
        documentedRouter {
            GET("/orders", accept(json)) { ServerResponse.ok().build() }
            documents { operationId = "listOrders" }
            GET("/reports", accept(json, xml)) { ServerResponse.ok().build() }
            documents { operationId = "listReports" }
            GET("/health") { ServerResponse.ok().build() }
            documents { operationId = "health" }
        }

        assertEquals(setOf("/orders"), customise(group = group { producesToMatch(json.toString()) }).paths())
        assertEquals(
            setOf("/reports"),
            customise(group = group { producesToMatch(json.toString(), xml.toString()) }).paths(),
        )
    }

    @Test
    fun `a group selecting media types consumed lists the routes that consume exactly those`() {
        documentedRouter {
            POST("/orders", contentType(MediaType.APPLICATION_JSON)) { ServerResponse.ok().build() }
            documents { operationId = "createOrder" }
            POST("/uploads", contentType(MediaType.MULTIPART_FORM_DATA)) { ServerResponse.ok().build() }
            documents { operationId = "upload" }
        }

        val document = customise(group = group { consumesToMatch(MediaType.APPLICATION_JSON_VALUE) })

        assertEquals(setOf("/orders"), document.paths())
    }

    @Test
    fun `a group selecting headers lists no documented route, as springdoc lists no functional route`() {
        documentedRouter {
            GET("/orders", headers { it.firstHeader("X-Version") == "1" }) { ServerResponse.ok().build() }
            documents { operationId = "listOrders" }
        }

        assertEquals(emptySet(), customise(group = group { headersToMatch("X-Version=1") }).paths())
    }

    @Test
    fun `the application's springdoc properties select by media type too, replacing a group's own`() {
        documentedRouter {
            GET("/orders", accept(MediaType.APPLICATION_JSON)) { ServerResponse.ok().build() }
            documents { operationId = "listOrders" }
            GET("/orders.xml", accept(MediaType.APPLICATION_XML)) { ServerResponse.ok().build() }
            documents { operationId = "listOrdersAsXml" }
        }
        val properties = SpringDocConfigProperties().apply { producesToMatch = listOf(MediaType.APPLICATION_XML_VALUE) }

        assertEquals(setOf("/orders.xml"), customise(properties = properties).paths())
        val group = group { producesToMatch(MediaType.APPLICATION_JSON_VALUE) }
        assertEquals(setOf("/orders.xml"), customise(properties = properties, group = group).paths())
    }

    @Test
    fun `the application's springdoc properties replace a group's own, as in springdoc`() {
        documented(HttpMethod.GET, "/orders")
        documented(HttpMethod.GET, "/invoices")
        val properties = SpringDocConfigProperties().apply { pathsToMatch = listOf("/invoices/**") }

        val document = customise(properties = properties, group = group { pathsToMatch("/orders/**") })

        assertEquals(setOf("/invoices"), document.paths())
    }

    @Test
    fun `the default document lists the documented routes the application's springdoc properties select`() {
        documented(HttpMethod.GET, "/orders", "com.example.orders")
        documented(HttpMethod.GET, "/internal/metrics", "com.example.orders")
        documented(HttpMethod.GET, "/invoices", "com.example.billing")
        val properties = SpringDocConfigProperties().apply {
            pathsToExclude = listOf("/internal/**")
            packagesToScan = listOf("com.example.orders")
        }

        assertEquals(setOf("/orders"), customise(properties = properties).paths())
    }

    @Test
    fun `a group's document has the default security, and the schemes it uses`() {
        documented(HttpMethod.GET, "/orders")

        val document = customise(
            document = document { security(bearerScheme()) },
            group = group { pathsToMatch("/orders/**") },
        )

        assertEquals("""[{"bearerAuth":[]}]""", document.path("security").toString())
        assertEquals(listOf("bearerAuth"), document.path("components").path("securitySchemes").names())
    }
}
