package io.github.andyrub18.openapi.dsl

import io.github.andyrub18.openapi.model.ParameterLocation
import io.github.andyrub18.openapi.model.ParameterSpec
import kotlin.reflect.KType
import kotlin.reflect.typeOf

/** Header parameters OpenAPI ignores: media types come from bodies, and `Authorization` from security. */
private val IGNORED_HEADERS = listOf("Accept", "Content-Type", "Authorization")

/** Describes a parameter whose value has type [T]. */
@ApiDsl
public class ParameterDsl<T> @PublishedApi internal constructor(
    private val name: String,
    private val location: ParameterLocation,
    private val kotlinType: KType,
) {
    public var description: String? = null

    /** An example value, written as JSON by the application's mapper, as body examples are. */
    public var example: T? = null

    public var deprecated: Boolean = false

    init {
        require(name.isNotBlank()) { "A parameter's name must not be blank" }
        require(location != ParameterLocation.HEADER || IGNORED_HEADERS.none { it.equals(name, ignoreCase = true) }) {
            "OpenAPI ignores a header parameter named \"$name\": " +
                "media types come from the bodies, and Authorization from security schemes"
        }
    }

    @PublishedApi
    internal fun build(): ParameterSpec =
        ParameterSpec(
            name = name,
            location = location,
            kotlinType = kotlinType,
            required = location == ParameterLocation.PATH || !kotlinType.isMarkedNullable,
            description = description,
            example = example,
            deprecated = deprecated,
        )
}

/**
 * A path parameter, `{name}` in the route's path, whose value has type [T]. Path parameters are always
 * required, so [T] can't be nullable. Every variable in a documented route's path is listed even when not
 * declared, as a string; declare one to give it a type, a description or an example.
 */
public inline fun <reified T : Any> pathParameter(name: String, block: ParameterDsl<T>.() -> Unit = {}): ParameterSpec =
    ParameterDsl<T>(name, ParameterLocation.PATH, typeOf<T>()).apply(block).build()

/** A query parameter whose value has type [T]: required unless [T] is nullable, such as `Int?`. */
public inline fun <reified T> queryParameter(name: String, block: ParameterDsl<T>.() -> Unit = {}): ParameterSpec =
    ParameterDsl<T>(name, ParameterLocation.QUERY, typeOf<T>()).apply(block).build()

/**
 * A header parameter whose value has type [T]: required unless [T] is nullable. OpenAPI ignores headers
 * named `Accept`, `Content-Type` and `Authorization`, so those are rejected.
 */
public inline fun <reified T> headerParameter(name: String, block: ParameterDsl<T>.() -> Unit = {}): ParameterSpec =
    ParameterDsl<T>(name, ParameterLocation.HEADER, typeOf<T>()).apply(block).build()

/** A cookie parameter whose value has type [T]: required unless [T] is nullable. */
public inline fun <reified T> cookieParameter(name: String, block: ParameterDsl<T>.() -> Unit = {}): ParameterSpec =
    ParameterDsl<T>(name, ParameterLocation.COOKIE, typeOf<T>()).apply(block).build()
