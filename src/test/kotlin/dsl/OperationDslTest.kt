package io.github.andyrub18.openapi.dsl

import io.github.andyrub18.openapi.fixtures.TestRequestDto
import io.github.andyrub18.openapi.fixtures.TestCircleDto
import io.github.andyrub18.openapi.fixtures.TestPageDto
import io.github.andyrub18.openapi.fixtures.TestResponseDto
import io.github.andyrub18.openapi.fixtures.TestShapeDto
import io.github.andyrub18.openapi.fixtures.TestSquareDto
import io.github.andyrub18.openapi.fixtures.TestStatus
import io.github.andyrub18.openapi.model.ApiKeyLocation
import io.github.andyrub18.openapi.model.ApiKeySecurityScheme
import io.github.andyrub18.openapi.model.HttpSecurityScheme
import io.github.andyrub18.openapi.model.OAuth2FlowSpec
import io.github.andyrub18.openapi.model.OAuth2FlowType
import io.github.andyrub18.openapi.model.OpenIdConnectSecurityScheme
import io.github.andyrub18.openapi.model.ParameterLocation
import io.github.andyrub18.openapi.model.SecurityRequirementSpec
import org.springframework.http.HttpStatus
import java.net.URI
import java.time.LocalDate
import java.util.UUID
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
        val mediaType = body<TestRequestDto> {}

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
        val mediaType = body<TestRequestDto> {}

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

    @Test
    fun `a requestBody block takes bodies defined elsewhere with content, and in place with json`() {
        val text = body<String> { mediaType = "text/plain" }

        val spec = operation {
            requestBody {
                content(text)
                json<TestRequestDto>()
            }
        }

        assertEquals(listOf("text/plain", "application/json"), spec.requestBody!!.content.map { it.mediaType })
        assertSame(text, spec.requestBody.content.first())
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
        val mediaType = body<TestResponseDto> {}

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
        val mediaType = body<TestResponseDto> {}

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

    // ── body<T> ───────────────────────────────────────────────────────────────

    @Test
    fun `body captures its whole type, generic arguments included`() {
        assertEquals(typeOf<TestResponseDto>(), body<TestResponseDto>().kotlinType)
        assertEquals(typeOf<List<TestResponseDto>>(), body<List<TestResponseDto>>().kotlinType)
    }

    @Test
    fun `body is application json unless its media type is set`() {
        assertEquals("application/json", body<TestResponseDto>().mediaType)
        assertEquals("text/plain", body<String> { mediaType = "text/plain" }.mediaType)
    }

    @Test
    fun `two examples with the same name in one body are rejected`() {
        val error = assertFailsWith<IllegalArgumentException> {
            body<TestResponseDto> {
                example("default") { value = TestResponseDto(1, "A") }
                example("default") { value = TestResponseDto(2, "B") }
            }
        }
        assertEquals("Example \"default\" is defined twice in this body", error.message)
    }

    // ── examples ──────────────────────────────────────────────────────────────

    @Test
    fun `an example is kept in its body, with its name, summary and value`() {
        val body = body<TestResponseDto> {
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
    // body<TestResponseDto>, `value = TestRequestDto("A")` is an assignment type mismatch.

    @Test
    fun `an example of a sealed type may be any of its subtypes`() {
        val body = body<TestShapeDto> {
            example("circle") { value = TestCircleDto(radius = 1.0) }
            example("square") { value = TestSquareDto(side = 2.0) }
        }

        assertEquals(listOf(TestCircleDto(1.0), TestSquareDto(2.0)), body.examples.map { it.value })
    }

    @Test
    fun `an example of a generic body has the body's type arguments`() {
        val page = TestPageDto(items = listOf(TestResponseDto(1, "A")), total = 1)
        val body = body<TestPageDto<TestResponseDto>> {
            example("page") { value = page }
        }
        val list = body<List<TestResponseDto>> {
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
        val body = body<TestResponseDto> {
            example("placeholder") { summary = "To be written" }
        }

        assertNull(body.examples.single().value)
    }

    @Test
    fun `a body keeps its examples in the order they were defined`() {
        val body = body<TestResponseDto> {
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

    // ── response headers ──────────────────────────────────────────────────────

    @Test
    fun `a response header keeps its name, type, description, example and deprecation`() {
        val spec = response(HttpStatus.CREATED) {
            header<URI>("Location") {
                description = "The new order's URL"
                example = URI("https://api.example.com/orders/42")
                deprecated = true
            }
        }

        val header = spec.headers.single()
        assertEquals("Location", header.name)
        assertEquals(typeOf<URI>(), header.kotlinType)
        assertEquals("The new order's URL", header.description)
        assertEquals(URI("https://api.example.com/orders/42"), header.example)
        assertTrue(header.deprecated)
    }

    @Test
    fun `a response header is required unless its type is nullable`() {
        val spec = operation {
            response(HttpStatus.OK) {
                header<UUID>("X-Request-Id")
                header<Int?>("X-Rate-Limit-Remaining")
            }
        }

        assertEquals(
            listOf("X-Request-Id" to true, "X-Rate-Limit-Remaining" to false),
            spec.responses.single().headers.map { it.name to it.required },
        )
    }

    @Test
    fun `a response has no headers unless it declares some`() {
        assertTrue(response(HttpStatus.OK) { description = "OK" }.headers.isEmpty())
        assertTrue(response(HttpStatus.OK, body<TestResponseDto>()).headers.isEmpty())
    }

    @Test
    fun `a header defined once can be shared by several responses`() {
        val rateLimit = responseHeader<Int>("X-Rate-Limit-Remaining") { description = "Requests left this hour" }

        val spec = operation {
            response(HttpStatus.OK) {
                headers(rateLimit)
                header<UUID>("X-Request-Id")
            }
            response(HttpStatus.TOO_MANY_REQUESTS) {
                headers(rateLimit, responseHeader<Long>("Retry-After"))
            }
        }

        assertEquals(listOf("X-Rate-Limit-Remaining", "X-Request-Id"), spec.responses[0].headers.map { it.name })
        assertEquals(listOf("X-Rate-Limit-Remaining", "Retry-After"), spec.responses[1].headers.map { it.name })
        assertSame(rateLimit, spec.responses[1].headers.first())
    }

    @Test
    fun `the same header twice in one response is rejected, ignoring case`() {
        val error = assertFailsWith<IllegalArgumentException> {
            response(HttpStatus.OK) {
                header<String>("X-Request-Id")
                headers(responseHeader<String>("x-request-id"))
            }
        }

        assertEquals("Header \"x-request-id\" is declared twice in this response", error.message)
    }

    @Test
    fun `a response header named Content-Type, or with a blank name, is rejected`() {
        for (name in listOf("Content-Type", "content-type")) {
            val error = assertFailsWith<IllegalArgumentException>(name) { responseHeader<String>(name) }
            assertEquals(
                "OpenAPI ignores a response header named \"$name\": the media type comes from the response's content",
                error.message,
            )
        }
        val blank = assertFailsWith<IllegalArgumentException> { response(HttpStatus.OK) { header<String>(" ") } }
        assertEquals("A header's name must not be blank", blank.message)
    }

    // ── security schemes ──────────────────────────────────────────────────────

    private val oauth = oauth2Scheme {
        authorizationCode(
            authorizationUrl = "https://auth.example.com/authorize",
            tokenUrl = "https://auth.example.com/token",
        ) {
            scope("orders:read", "Read orders")
            scope("orders:write", "Create and change orders")
        }
        clientCredentials(tokenUrl = "https://auth.example.com/token") { scope("orders:admin", "Manage orders") }
    }

    @Test
    fun `bearer, basic, API key and OpenID Connect schemes keep what they're given, under default names`() {
        val discovery = "https://auth.example.com/.well-known/openid-configuration"

        assertEquals(
            HttpSecurityScheme("bearerAuth", "bearer", bearerFormat = "JWT", description = "A token"),
            bearerScheme {
                bearerFormat = "JWT"
                description = "A token"
            },
        )
        assertEquals(HttpSecurityScheme("basicAuth", "basic"), basicScheme())
        assertEquals(
            ApiKeySecurityScheme("apiKeyAuth", ApiKeyLocation.HEADER, "X-API-Key"),
            apiKeyScheme(ApiKeyLocation.HEADER, "X-API-Key"),
        )
        assertEquals(OpenIdConnectSecurityScheme("openIdConnect", discovery), openIdConnectScheme(discovery))
        assertEquals("admin", basicScheme(name = "admin").name)
    }

    @Test
    fun `an OAuth2 scheme keeps its flows, with their URLs and scopes in order`() {
        val scheme = oauth2Scheme(name = "auth") {
            description = "Our identity provider"
            implicit(authorizationUrl = "https://auth.example.com/authorize")
            password(tokenUrl = "https://auth.example.com/token") {
                refreshUrl = "https://auth.example.com/refresh"
                scope("b", "Second letter")
                scope("a", "First letter")
            }
        }

        assertEquals("auth", scheme.name)
        assertEquals("Our identity provider", scheme.description)
        assertEquals(
            listOf(
                OAuth2FlowSpec(OAuth2FlowType.IMPLICIT, authorizationUrl = "https://auth.example.com/authorize"),
                OAuth2FlowSpec(
                    OAuth2FlowType.PASSWORD,
                    tokenUrl = "https://auth.example.com/token",
                    refreshUrl = "https://auth.example.com/refresh",
                    scopes = mapOf("b" to "Second letter", "a" to "First letter"),
                ),
            ),
            scheme.flows,
        )
        assertEquals(listOf("b", "a"), scheme.flows[1].scopes.keys.toList())
    }

    @Test
    fun `an OAuth2 scheme needs a flow, defines each flow once and each scope once in a flow`() {
        val noFlow = assertFailsWith<IllegalArgumentException> { oauth2Scheme {} }
        assertEquals(
            "OAuth2 scheme \"oauth2\" has no flow: define authorizationCode, clientCredentials, password or implicit",
            noFlow.message,
        )

        val twice = assertFailsWith<IllegalArgumentException> {
            oauth2Scheme {
                clientCredentials(tokenUrl = "https://auth.example.com/token")
                clientCredentials(tokenUrl = "https://other.example.com/token")
            }
        }
        assertEquals("The clientCredentials flow is defined twice in this scheme", twice.message)

        val scope = assertFailsWith<IllegalArgumentException> {
            oauth2Scheme {
                implicit(authorizationUrl = "https://auth.example.com/authorize") {
                    scope("orders:read", "Read orders")
                    scope("orders:read", "Read the orders")
                }
            }
        }
        assertEquals("Scope \"orders:read\" is defined twice in this flow", scope.message)
    }

    @Test
    fun `withScopes takes only scopes one of the OAuth2 scheme's flows defines`() {
        assertEquals(listOf("orders:read", "orders:admin"), oauth.withScopes("orders:read", "orders:admin").scopes)

        val error = assertFailsWith<IllegalArgumentException> { oauth.withScopes("orders:reed") }
        assertEquals("Scope \"orders:reed\" isn't defined by any flow of OAuth2 scheme \"oauth2\"", error.message)
    }

    @Test
    fun `withScopes on an OpenID Connect scheme takes any scope, since its provider defines them`() {
        val oidc = openIdConnectScheme("https://auth.example.com/.well-known/openid-configuration")

        assertEquals(listOf("openid", "orders"), oidc.withScopes("openid", "orders").scopes)
    }

    @Test
    fun `a scheme's name must be usable as a key in components`() {
        val error = assertFailsWith<IllegalArgumentException> { bearerScheme(name = "bearer auth") }
        assertTrue(error.message.orEmpty().startsWith("A security scheme's name, its key in components"))

        assertEquals("my.auth-2_b", bearerScheme(name = "my.auth-2_b").name)
    }

    // ── security requirements ─────────────────────────────────────────────────

    private val bearer = bearerScheme()
    private val apiKey = apiKeyScheme(ApiKeyLocation.HEADER, "X-API-Key")

    @Test
    fun `each security call is a way to meet the operation's security, and needs all its schemes`() {
        val spec = operation {
            security(oauth.withScopes("orders:read"))
            security(apiKey, bearer)
        }

        assertEquals(
            listOf(
                SecurityRequirementSpec(mapOf(oauth to listOf("orders:read"))),
                SecurityRequirementSpec(mapOf(apiKey to emptyList(), bearer to emptyList())),
            ),
            spec.security,
        )
    }

    @Test
    fun `an operation's security is null unless set, and empty with noSecurity`() {
        assertNull(operation {}.security)
        assertEquals(emptyList(), operation { noSecurity() }.security)
    }

    @Test
    fun `an operation can't call both noSecurity and security`() {
        val message = "An operation can't call both noSecurity(), which means it needs no authentication, " +
            "and security(...)"

        val after = assertFailsWith<IllegalStateException> {
            operation {
                noSecurity()
                security(bearer)
            }
        }
        assertEquals(message, after.message)
        val before = assertFailsWith<IllegalStateException> {
            operation {
                security(bearer)
                noSecurity()
            }
        }
        assertEquals(message, before.message)
    }

    @Test
    fun `a security requirement declared twice is rejected, whatever the order of its schemes and scopes`() {
        val error = assertFailsWith<IllegalArgumentException> {
            operation {
                security(apiKey, oauth.withScopes("orders:read", "orders:write"))
                security(oauth.withScopes("orders:write", "orders:read"), apiKey)
            }
        }
        assertEquals(
            "The security requirement oauth2 with orders:write, orders:read and apiKeyAuth is declared twice",
            error.message,
        )

        val spec = operation {
            security(oauth.withScopes("orders:read"))
            security(oauth.withScopes("orders:write"))
        }
        assertEquals(2, spec.security!!.size)
    }

    @Test
    fun `a security call that names a scheme twice, or none, is rejected`() {
        val twice = assertFailsWith<IllegalArgumentException> {
            operation { security(oauth.withScopes("orders:read"), oauth.withScopes("orders:write")) }
        }
        assertEquals(
            "security(...) names scheme \"oauth2\" twice: list each scheme once, with all the scopes it needs",
            twice.message,
        )

        val none = assertFailsWith<IllegalArgumentException> { operation { security() } }
        assertEquals("security() needs a scheme: for an operation that needs none, call noSecurity()", none.message)
    }

    @Test
    fun `the document's default security is declared the same way`() {
        val document = DocumentDsl().apply {
            security(bearer)
            security(oauth.withScopes("orders:read"))
        }.build()

        assertEquals(
            listOf(
                SecurityRequirementSpec(mapOf(bearer to emptyList())),
                SecurityRequirementSpec(mapOf(oauth to listOf("orders:read"))),
            ),
            document.security,
        )
        assertFailsWith<IllegalArgumentException> {
            DocumentDsl().apply {
                security(bearer)
                security(bearer)
            }
        }
    }
}
