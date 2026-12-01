package io.github.andyrub18.openapi.springdoc

import com.fasterxml.jackson.databind.JsonNode
import io.github.andyrub18.openapi.registry.ExampleRegistry
import io.github.andyrub18.openapi.webflux.RouteDocStore
import io.github.andyrub18.openapi.webflux.RouteHandle
import io.swagger.v3.core.util.Json
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.Operation
import io.swagger.v3.oas.models.PathItem
import io.swagger.v3.oas.models.Paths
import io.swagger.v3.oas.models.parameters.Parameter
import io.swagger.v3.oas.models.responses.ApiResponse
import io.swagger.v3.oas.models.responses.ApiResponses
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import tools.jackson.module.kotlin.jacksonObjectMapper
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class OpenApiBridgeTest {

    @BeforeTest
    fun setUp() {
        RouteDocStore.clear()
        ExampleRegistry.clear()
    }

    /** Runs the bridge on [openApi] and returns the JSON swagger-core writes, as springdoc serves it. */
    private fun customise(openApi: OpenAPI = OpenAPI()): JsonNode {
        OpenApiBridge(jacksonObjectMapper()).customise(openApi)
        return Json.mapper().readTree(Json.mapper().writeValueAsString(openApi))
    }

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
}
