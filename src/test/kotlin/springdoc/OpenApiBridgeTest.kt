package io.github.andyrub18.openapi.springdoc

import com.fasterxml.jackson.databind.JsonNode
import io.github.andyrub18.openapi.dsl.requestExample
import io.github.andyrub18.openapi.dsl.responseExample
import io.github.andyrub18.openapi.fixtures.TestOrderDto
import io.github.andyrub18.openapi.fixtures.TestPageDto
import io.github.andyrub18.openapi.fixtures.TestRequestDto
import io.github.andyrub18.openapi.fixtures.TestResponseDto
import io.github.andyrub18.openapi.registry.ExampleRegistry
import io.github.andyrub18.openapi.webflux.RouteDocStore
import io.github.andyrub18.openapi.webflux.RouteHandle
import io.swagger.v3.core.util.Json
import io.swagger.v3.core.util.Json31
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.SpecVersion
import io.swagger.v3.oas.models.Operation
import io.swagger.v3.oas.models.PathItem
import io.swagger.v3.oas.models.Paths
import io.swagger.v3.oas.models.parameters.Parameter
import io.swagger.v3.oas.models.responses.ApiResponse
import io.swagger.v3.oas.models.responses.ApiResponses
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.springdoc.core.utils.SpringDocAnnotationsUtils
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import tools.jackson.module.kotlin.jacksonObjectMapper
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OpenApiBridgeTest {

    @BeforeTest
    fun setUp() {
        RouteDocStore.clear()
        ExampleRegistry.clear()
        // springdoc clears its per-thread schema cache after each document; these tests run outside it
        SpringDocAnnotationsUtils.clearCache(null)
    }

    /**
     * Runs both customizers on [openApi], as springdoc does, and returns the JSON swagger-core writes,
     * with the mapper springdoc uses for the document's OpenAPI version.
     */
    private fun customise(openApi: OpenAPI = OpenAPI()): JsonNode {
        OpenApiBridge(jacksonObjectMapper()).customise(openApi)
        SchemaRegistrar(jacksonObjectMapper()).customise(openApi)
        val mapper = if (openApi.specVersion == SpecVersion.V31) Json31.mapper() else Json.mapper()
        return mapper.readTree(mapper.writeValueAsString(openApi))
    }

    private fun openApi(version: SpecVersion): OpenAPI =
        if (version == SpecVersion.V31) OpenAPI(SpecVersion.V31).openapi("3.1.0") else OpenAPI()

    @Test
    fun `paths appear in the order the routes were declared`() {
        listOf("/zebras", "/apples", "/mangoes", "/bananas").forEach { path ->
            RouteHandle(HttpMethod.GET, path) documents { summary = path }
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
        RouteHandle(HttpMethod.GET, "/orders/{id}") documents {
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
        RouteHandle(HttpMethod.GET, "/orders") documents { operationId = "listOrders" }

        val paths = customise(openApi).path("paths")

        assertEquals("health", paths.path("/health").path("get").path("operationId").asText())
        assertEquals("listOrders", paths.path("/orders").path("get").path("operationId").asText())
    }

    @Test
    fun `an operation without responses gets 200 OK, since OpenAPI requires one`() {
        RouteHandle(HttpMethod.DELETE, "/orders/{id}") documents { operationId = "deleteOrder" }

        val responses = customise().path("paths").path("/orders/{id}").path("delete").path("responses")

        assertEquals(listOf("200"), responses.fieldNames().asSequence().toList())
        assertEquals("OK", responses.path("200").path("description").asText())
    }

    @Test
    fun `Spring path patterns become OpenAPI path templates`() {
        RouteHandle(HttpMethod.GET, "/orders/{id:\\d+}") documents {}
        RouteHandle(HttpMethod.GET, "/countries/{code:[A-Z]{2}}/cities/{city}") documents {}
        RouteHandle(HttpMethod.GET, "/files/{*path}") documents {}
        RouteHandle(HttpMethod.GET, "no-leading-slash") documents {}

        val paths = customise().path("paths").fieldNames().asSequence().toList()

        assertEquals(
            listOf("/orders/{id}", "/countries/{code}/cities/{city}", "/files/{path}", "/no-leading-slash"),
            paths,
        )
    }

    // ── body schemas, in OpenAPI 3.0 and 3.1 ─────────────────────────────────

    @ParameterizedTest
    @EnumSource(SpecVersion::class)
    fun `a class body refers to its schema in components`(version: SpecVersion) {
        RouteHandle(HttpMethod.POST, "/orders") documents {
            requestBody(requestExample<TestRequestDto> {})
            response(HttpStatus.OK, responseExample<TestResponseDto> {})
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
        RouteHandle(HttpMethod.GET, "/orders") documents {
            response(HttpStatus.OK, responseExample<List<TestResponseDto>> {})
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
        RouteHandle(HttpMethod.GET, "/orders/by-name") documents {
            response(HttpStatus.OK, responseExample<Map<String, TestResponseDto>> {})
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
        RouteHandle(HttpMethod.GET, "/greeting") documents {
            response(HttpStatus.OK, responseExample<String> { mediaType = "text/plain" })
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
        RouteHandle(HttpMethod.GET, "/orders/{id}") documents {
            response(HttpStatus.OK, responseExample<TestOrderDto> {})
        }

        val document = customise(openApi(version))
        val schemas = document.path("components").path("schemas")

        assertEquals(listOf("TestCustomerDto", "TestLineDto", "TestOrderDto"), schemas.names().sorted())
        assertEquals(emptyList(), danglingSchemaRefs(document))
    }

    @ParameterizedTest
    @EnumSource(SpecVersion::class)
    fun `a generic body refers to a schema that exists, with its type argument applied`(version: SpecVersion) {
        RouteHandle(HttpMethod.GET, "/orders") documents {
            response(HttpStatus.OK, responseExample<TestPageDto<TestResponseDto>> {})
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
        val body = responseExample<TestResponseDto> {}
        RouteHandle(HttpMethod.GET, "/a") documents { response(HttpStatus.OK, body) }
        RouteHandle(HttpMethod.GET, "/b") documents { response(HttpStatus.OK, body) }

        val document = customise()

        assertEquals(listOf("TestResponseDto"), document.path("components").path("schemas").names())
    }
}
