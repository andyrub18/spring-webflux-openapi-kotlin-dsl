package io.github.andyrub18.openapi.dsl

import io.github.andyrub18.openapi.model.MediaTypeSpec
import io.github.andyrub18.openapi.model.OperationSpec
import io.github.andyrub18.openapi.model.ParameterLocation
import io.github.andyrub18.openapi.model.ParameterSpec
import io.github.andyrub18.openapi.model.RequestBodySpec
import io.github.andyrub18.openapi.model.ResponseSpec
import io.github.andyrub18.openapi.model.SchemeRequirement
import io.github.andyrub18.openapi.model.SecurityRequirementSpec
import org.springframework.http.HttpStatus
import kotlin.reflect.typeOf

@ApiDsl
public class OperationDsl internal constructor() {
    public var operationId: String? = null
    public var summary: String? = null
    public var description: String? = null
    public var tags: List<String> = emptyList()

    private val parameterSpecs = mutableListOf<ParameterSpec>()
    private var requestBodySpec: RequestBodySpec? = null
    private val responseSpecs = mutableListOf<ResponseSpec>()
    private var securitySpecs: List<SecurityRequirementSpec>? = null

    /**
     * Adds parameters, such as ones defined with the top-level [pathParameter] or [queryParameter] to be
     * shared by several operations. A parameter is unique by name and location; header names ignore case.
     */
    public fun parameters(vararg specs: ParameterSpec) {
        specs.forEach { spec ->
            require(parameterSpecs.none { it.isSameAs(spec) }) {
                "Parameter \"${spec.name}\" in ${spec.location.name.lowercase()} is declared twice in this operation"
            }
            parameterSpecs += spec
        }
    }

    /** A path parameter, `{name}` in the route's path, whose value has type [T]; see the top-level [pathParameter]. */
    public inline fun <reified T : Any> pathParameter(name: String, block: ParameterDsl<T>.() -> Unit = {}) {
        parameters(ParameterDsl<T>(name, ParameterLocation.PATH, typeOf<T>()).apply(block).build())
    }

    /** A query parameter whose value has type [T]: required unless [T] is nullable, such as `Int?`. */
    public inline fun <reified T> queryParameter(name: String, block: ParameterDsl<T>.() -> Unit = {}) {
        parameters(ParameterDsl<T>(name, ParameterLocation.QUERY, typeOf<T>()).apply(block).build())
    }

    /** A header parameter whose value has type [T]: required unless [T] is nullable. */
    public inline fun <reified T> headerParameter(name: String, block: ParameterDsl<T>.() -> Unit = {}) {
        parameters(ParameterDsl<T>(name, ParameterLocation.HEADER, typeOf<T>()).apply(block).build())
    }

    /** A cookie parameter whose value has type [T]: required unless [T] is nullable. */
    public inline fun <reified T> cookieParameter(name: String, block: ParameterDsl<T>.() -> Unit = {}) {
        parameters(ParameterDsl<T>(name, ParameterLocation.COOKIE, typeOf<T>()).apply(block).build())
    }

    public fun requestBody(spec: RequestBodySpec) {
        requestBodySpec = spec
    }

    public fun requestBody(mediaTypeSpec: MediaTypeSpec, description: String? = null, required: Boolean = true) {
        requestBodySpec = RequestBodySpec(
            description = description,
            required = required,
            content = listOf(mediaTypeSpec)
        )
    }

    public fun requestBody(block: RequestBodyDsl.() -> Unit) {
        requestBodySpec = RequestBodyDsl()
            .apply(block)
            .build()
    }

    public fun response(spec: ResponseSpec) {
        responseSpecs += spec
    }

    public fun response(status: HttpStatus, block: ResponseDsl.() -> Unit) {
        responseSpecs += ResponseDsl(status.value().toString())
            .apply(block)
            .build()
    }

    public fun response(status: Int, block: ResponseDsl.() -> Unit) {
        responseSpecs += ResponseDsl(status.toString())
            .apply(block)
            .build()
    }

    public fun response(status: HttpStatus, mediaTypeSpec: MediaTypeSpec, description: String? = null) {
        responseSpecs += ResponseSpec(
            statusCode = status.value().toString(),
            description = description,
            content = listOf(mediaTypeSpec)
        )
    }

    public fun response(status: Int, mediaTypeSpec: MediaTypeSpec, description: String? = null) {
        responseSpecs += ResponseSpec(
            statusCode = status.toString(),
            description = description,
            content = listOf(mediaTypeSpec)
        )
    }

    /**
     * Adds a security requirement: the operation needs all of [schemes] together, OAuth2 and OpenID Connect
     * ones with the scopes `withScopes(...)` gives. Each call adds another way to meet it, and any one of them
     * is enough. The operation's requirements replace the document's default.
     */
    public fun security(vararg schemes: SchemeRequirement) {
        check(securitySpecs?.isEmpty() != true) { SECURITY_CONFLICT }
        securitySpecs = securitySpecs.orEmpty().toMutableList().apply { addRequirement(schemes) }
    }

    /** Marks the operation as needing no authentication, which overrides the document's default security. */
    public fun noSecurity() {
        check(securitySpecs.isNullOrEmpty()) { SECURITY_CONFLICT }
        securitySpecs = emptyList()
    }

    internal fun build(): OperationSpec =
        OperationSpec(
            operationId = operationId,
            summary = summary,
            description = description,
            tags = tags,
            parameters = parameterSpecs.toList(),
            requestBody = requestBodySpec,
            responses = responseSpecs.toList(),
            security = securitySpecs?.toList(),
        )
}

private const val SECURITY_CONFLICT =
    "An operation can't call both noSecurity(), which means it needs no authentication, and security(...)"

public fun operation(block: OperationDsl.() -> Unit): OperationSpec =
    OperationDsl()
        .apply(block)
        .build()

private fun ParameterSpec.isSameAs(other: ParameterSpec): Boolean =
    location == other.location && name.equals(other.name, ignoreCase = location == ParameterLocation.HEADER)
