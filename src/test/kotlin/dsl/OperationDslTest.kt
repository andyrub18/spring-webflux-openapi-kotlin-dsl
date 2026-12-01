package io.github.andyrub18.openapi.dsl

import io.github.andyrub18.openapi.fixtures.TestRequestDto
import io.github.andyrub18.openapi.fixtures.TestResponseDto
import io.github.andyrub18.openapi.registry.ExampleRegistry
import org.springframework.http.HttpStatus
import kotlin.test.*

class OperationDslTest {

    @BeforeTest
    fun setUp() {
        ExampleRegistry.clear()
    }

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

    // ── ExampleRegistry ───────────────────────────────────────────────────────

    @Test
    fun `example is registered in ExampleRegistry`() {
        responseExample<TestResponseDto> {
            example("success") {
                summary = "A success"
                value = TestResponseDto(id = 1, name = "Test")
            }
        }

        val registered = ExampleRegistry.get("success")
        assertNotNull(registered)
        assertEquals("success", registered.name)
        assertEquals("A success", registered.summary)
        assertIs<TestResponseDto>(registered.value)
        assertEquals(1, registered.value.id)
    }

    @Test
    fun `multiple examples from one responseExample block are all registered`() {
        responseExample<TestResponseDto> {
            example("success") { value = TestResponseDto(1, "A") }
            example("another") { value = TestResponseDto(2, "B") }
        }

        assertNotNull(ExampleRegistry.get("success"))
        assertNotNull(ExampleRegistry.get("another"))
    }

    @Test
    fun `ExampleSpec in MediaTypeSpec matches registered ExampleSpec`() {
        val mediaType = responseExample<TestResponseDto> {
            example("success") {
                summary = "Summary"
                value = TestResponseDto(id = 42, name = "Name")
            }
        }

        val inMediaType = mediaType.examples.first()
        val inRegistry = ExampleRegistry.get("success")!!

        assertEquals(inMediaType.name, inRegistry.name)
        assertEquals(inMediaType.summary, inRegistry.summary)
        assertEquals(inMediaType.value, inRegistry.value)
    }
}