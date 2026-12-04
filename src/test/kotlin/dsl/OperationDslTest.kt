package io.github.andyrub18.openapi.dsl

import io.github.andyrub18.openapi.fixtures.TestRequestDto
import io.github.andyrub18.openapi.fixtures.TestCircleDto
import io.github.andyrub18.openapi.fixtures.TestPageDto
import io.github.andyrub18.openapi.fixtures.TestResponseDto
import io.github.andyrub18.openapi.fixtures.TestShapeDto
import io.github.andyrub18.openapi.fixtures.TestSquareDto
import io.github.andyrub18.openapi.fixtures.TestStatus
import io.github.andyrub18.openapi.model.ParameterLocation
import org.springframework.http.HttpStatus
import java.time.LocalDate
import kotlin.reflect.typeOf
import kotlin.test.*

class OperationDslTest {

    // ── operation { } scalar fields ───────────────────────────────────────────

    @Test
    fun `operation sets operationId, summary, description, tags`() {
        val spec = operation {
            operationId = "createResource"
            summary = "Create a resource"
            description = "Creates a new resource"
            tags = listOf("Resource", "Admin")
        }

        assertEquals("createResource", spec.operationId)
        assertEquals("Create a resource", spec.summary)
        assertEquals("Creates a new resource", spec.description)
        assertEquals(listOf("Resource", "Admin"), spec.tags)
    }

    @Test
    fun `operation with no fields produces null defaults`() {
        val spec = operation {}

        assertNull(spec.operationId)
        assertNull(spec.summary)
        assertNull(spec.description)
        assertTrue(spec.tags.isEmpty())
        assertNull(spec.requestBody)
        assertTrue(spec.responses.isEmpty())
    }

    // ── requestBody ───────────────────────────────────────────────────────────

    @Test
    fun `requestBody from MediaTypeSpec stores correct content`() {
        val mediaType = requestExample<TestRequestDto> {}

        val spec = operation {
            requestBody(mediaType)
        }

        assertNotNull(spec.requestBody)
        assertEquals(1, spec.requestBody.content.size)
        assertEquals("application/json", spec.requestBody.content[0].mediaType)
        assertEquals(true, spec.requestBody.required)
    }

    @Test
    fun `requestBody from MediaTypeSpec with description and required=false`() {
        val mediaType = requestExample<TestRequestDto> {}

        val spec = operation {
            requestBody(mediaType, description = "The payload", required = false)
        }

        assertEquals("The payload", spec.requestBody!!.description)
        assertEquals(false, spec.requestBody.required)
    }

    @Test
    fun `requestBody from DSL block produces correct spec`() {
        val spec = operation {
            requestBody {
                description = "Body description"
                required = true
                json<TestRequestDto> {}
            }
        }

        assertNotNull(spec.requestBody)
        assertEquals("Body description", spec.requestBody.description)
        assertEquals(1, spec.requestBody.content.size)
        assertEquals("application/json", spec.requestBody.content[0].mediaType)
    }

    // ── response ──────────────────────────────────────────────────────────────

    @Test
    fun `response with HttpStatus and block sets status code and description`() {
        val spec = operation {
            response(HttpStatus.OK) {
                description = "Success"
            }
        }

        assertEquals(1, spec.responses.size)
        assertEquals("200", spec.responses[0].statusCode)
        assertEquals("Success", spec.responses[0].description)
    }

    @Test
    fun `response with Int status code`() {
        val spec = operation {
            response(404) {
                description = "Not found"
            }
        }

        assertEquals("404", spec.responses[0].statusCode)
        assertEquals("Not found", spec.responses[0].description)
    }

    @Test
    fun `response with HttpStatus and MediaTypeSpec`() {
        val mediaType = responseExample<TestResponseDto> {}

        val spec = operation {
            response(HttpStatus.OK, mediaType, "Created")
        }

        assertEquals("200", spec.responses[0].statusCode)
        assertEquals("Created", spec.responses[0].description)
        assertEquals(1, spec.responses[0].content.size)
        assertEquals("application/json", spec.responses[0].content[0].mediaType)
    }

    @Test
    fun `multiple responses are all stored`() {
        val mediaType = responseExample<TestResponseDto> {}

        val spec = operation {
            response(HttpStatus.OK, mediaType)
            response(HttpStatus.BAD_REQUEST) { description = "Invalid input" }
            response(HttpStatus.NOT_FOUND) { description = "Not found" }
        }

        assertEquals(3, spec.responses.size)
        assertEquals("200", spec.responses[0].statusCode)
        assertEquals("400", spec.responses[1].statusCode)
        assertEquals("404", spec.responses[2].statusCode)
    }

    // ── responseExample / requestExample KType ────────────────────────────────

    @Test
    fun `responseExample captures KType of generic parameter`() {
        val mediaType = responseExample<TestResponseDto> {}

        val kClass = mediaType.kotlinType?.classifier
        assertEquals(TestResponseDto::class, kClass)
    }

    @Test
    fun `requestExample captures KType of generic parameter`() {
        val mediaType = requestExample<TestRequestDto> {}

        val kClass = mediaType.kotlinType?.classifier
        assertEquals(TestRequestDto::class, kClass)
    }

    @Test
    fun `responseExample default mediaType is application json`() {
        val mediaType = responseExample<TestResponseDto> {}
        assertEquals("application/json", mediaType.mediaType)
    }

    @Test
    fun `two examples with the same name in one body are rejected`() {
        val error = assertFailsWith<IllegalArgumentException> {
            responseExample<TestResponseDto> {
                example("default") { value = TestResponseDto(1, "A") }
                example("default") { value = TestResponseDto(2, "B") }
            }
        }
        assertEquals("Example \"default\" is defined twice in this body", error.message)
    }

    // ── examples ──────────────────────────────────────────────────────────────

    @Test
    fun `an example is kept in its body, with its name, summary and value`() {
        val body = responseExample<TestResponseDto> {
            example("success") {
                summary = "A success"
                value = TestResponseDto(id = 1, name = "Test")
            }
        }

        val example = body.examples.single()
        assertEquals("success", example.name)
        assertEquals("A success", example.summary)
        assertEquals(TestResponseDto(id = 1, name = "Test"), example.value)
    }

    // An example's value has the body's type, T?, so a value of another type doesn't compile: in a
    // responseExample<TestResponseDto>, `value = TestRequestDto("A")` is an assignment type mismatch.

    @Test
    fun `an example of a sealed type may be any of its subtypes`() {
        val body = responseExample<TestShapeDto> {
            example("circle") { value = TestCircleDto(radius = 1.0) }
            example("square") { value = TestSquareDto(side = 2.0) }
        }

        assertEquals(listOf(TestCircleDto(1.0), TestSquareDto(2.0)), body.examples.map { it.value })
    }

    @Test
    fun `an example of a generic body has the body's type arguments`() {
        val page = TestPageDto(items = listOf(TestResponseDto(1, "A")), total = 1)
        val body = requestExample<TestPageDto<TestResponseDto>> {
            example("page") { value = page }
        }
        val list = responseExample<List<TestResponseDto>> {
            example("list") { value = listOf(TestResponseDto(2, "B")) }
        }

        assertEquals(page, body.examples.single().value)
        assertEquals(listOf(TestResponseDto(2, "B")), list.examples.single().value)
    }

    @Test
    fun `an example in a request body's json block has the body's type`() {
        val spec = operation {
            requestBody {
                json<TestRequestDto> { example("default") { value = TestRequestDto(name = "A") } }
            }
        }

        assertEquals(TestRequestDto(name = "A"), spec.requestBody!!.content.single().examples.single().value)
    }

    @Test
    fun `an example without a value has none`() {
        val body = responseExample<TestResponseDto> {
            example("placeholder") { summary = "To be written" }
        }

        assertNull(body.examples.single().value)
    }

    @Test
    fun `a body keeps its examples in the order they were defined`() {
        val body = responseExample<TestResponseDto> {
            example("success") { value = TestResponseDto(1, "A") }
            example("another") { value = TestResponseDto(2, "B") }
        }

        assertEquals(listOf("success", "another"), body.examples.map { it.name })
    }

    // ── parameters ────────────────────────────────────────────────────────────

    @Test
    fun `a parameter keeps its name, location, type, description, example and deprecation`() {
        val spec = operation {
            queryParameter<LocalDate?>("since") {
                description = "Only orders placed since this day"
                example = LocalDate.of(2026, 12, 1)
                deprecated = true
            }
        }

        val parameter = spec.parameters.single()
        assertEquals("since", parameter.name)
        assertEquals(ParameterLocation.QUERY, parameter.location)
        assertEquals(typeOf<LocalDate?>(), parameter.kotlinType)
        assertEquals("Only orders placed since this day", parameter.description)
        assertEquals(LocalDate.of(2026, 12, 1), parameter.example)
        assertTrue(parameter.deprecated)
    }

    @Test
    fun `a parameter is required unless its type is nullable, and a path parameter always is`() {
        val spec = operation {
            pathParameter<Long>("id")
            queryParameter<Int?>("page")
            queryParameter<List<TestStatus>>("status")
            headerParameter<String>("X-Request-Id")
            cookieParameter<String?>("session")
        }

        assertEquals(
            listOf("id" to true, "page" to false, "status" to true, "X-Request-Id" to true, "session" to false),
            spec.parameters.map { it.name to it.required },
        )
        assertEquals(
            listOf(ParameterLocation.PATH, ParameterLocation.QUERY, ParameterLocation.QUERY,
                ParameterLocation.HEADER, ParameterLocation.COOKIE),
            spec.parameters.map { it.location },
        )
    }

    @Test
    fun `a parameter defined once can be shared by several operations`() {
        val page = queryParameter<Int?>("page") { description = "Page number, from 0" }
        val size = queryParameter<Int?>("size")

        val orders = operation { parameters(page, size) }
        val invoices = operation {
            parameters(page)
            queryParameter<String?>("customer")
        }

        assertEquals(listOf(page, size), orders.parameters)
        assertEquals(listOf("page", "customer"), invoices.parameters.map { it.name })
        assertSame(page, invoices.parameters.first())
    }

    @Test
    fun `two parameters with the same name and location in one operation are rejected`() {
        val page = queryParameter<Int>("page")

        val error = assertFailsWith<IllegalArgumentException> {
            operation {
                queryParameter<Int?>("page")
                parameters(page)
            }
        }
        assertEquals("Parameter \"page\" in query is declared twice in this operation", error.message)
    }

    @Test
    fun `header names ignore case, other names don't`() {
        assertFailsWith<IllegalArgumentException> {
            operation {
                headerParameter<String>("X-Request-Id")
                headerParameter<String>("x-request-id")
            }
        }

        val spec = operation {
            queryParameter<String?>("sort")
            queryParameter<String?>("Sort")
            headerParameter<String?>("sort")
        }
        assertEquals(3, spec.parameters.size)
    }

    @Test
    fun `header parameters OpenAPI ignores are rejected`() {
        for (name in listOf("Accept", "content-type", "AUTHORIZATION")) {
            val error = assertFailsWith<IllegalArgumentException>(name) { headerParameter<String>(name) }
            assertTrue(error.message.orEmpty().startsWith("OpenAPI ignores a header parameter named \"$name\""))
        }
        assertEquals("Accept", queryParameter<String?>("Accept").name)
    }
}
