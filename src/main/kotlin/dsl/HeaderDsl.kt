package io.github.andyrub18.openapi.dsl

import io.github.andyrub18.openapi.model.HeaderSpec
import kotlin.reflect.KType
import kotlin.reflect.typeOf

/** Describes a response header whose value has type [T]. */
@ApiDsl
class HeaderDsl<T> @PublishedApi internal constructor(
    private val name: String,
    private val kotlinType: KType,
) {
    var description: String? = null

    /** An example value, written as JSON by the application's mapper, as body examples are. */
    var example: T? = null

    var deprecated: Boolean = false

    init {
        require(name.isNotBlank()) { "A header's name must not be blank" }
        require(!name.equals("Content-Type", ignoreCase = true)) {
            "OpenAPI ignores a response header named \"$name\": the media type comes from the response's content"
        }
    }

    @PublishedApi
    internal fun build(): HeaderSpec =
        HeaderSpec(
            name = name,
            kotlinType = kotlinType,
            required = !kotlinType.isMarkedNullable,
            description = description,
            example = example,
            deprecated = deprecated,
        )
}

/**
 * A response header whose value has type [T], to share between responses with `headers(...)`: required,
 * meaning the response always sends it, unless [T] is nullable. OpenAPI ignores a response header named
 * `Content-Type`, so it's rejected.
 */
inline fun <reified T> responseHeader(name: String, block: HeaderDsl<T>.() -> Unit = {}): HeaderSpec =
    HeaderDsl<T>(name, typeOf<T>()).apply(block).build()
