package io.github.andyrub18.openapi.dsl

import io.github.andyrub18.openapi.model.HeaderSpec
import io.github.andyrub18.openapi.model.MediaTypeSpec
import io.github.andyrub18.openapi.model.ResponseSpec
import org.springframework.http.HttpStatus
import kotlin.reflect.typeOf

@ApiDsl
public class ResponseDsl internal constructor(
    private val statusCodeValue: String
) {
    public var description: String? = null

    private val content = mutableListOf<MediaTypeSpec>()
    private val headerSpecs = mutableListOf<HeaderSpec>()

    public fun content(mediaTypeSpec: MediaTypeSpec) {
        content += mediaTypeSpec
    }

    /**
     * Adds headers, such as ones defined with [responseHeader] to be shared by several responses. A header
     * is unique in a response by name, ignoring case.
     */
    public fun headers(vararg specs: HeaderSpec) {
        specs.forEach { spec ->
            require(headerSpecs.none { it.name.equals(spec.name, ignoreCase = true) }) {
                "Header \"${spec.name}\" is declared twice in this response"
            }
            headerSpecs += spec
        }
    }

    /** A header the response sends, whose value has type [T]: required unless [T] is nullable, such as `Int?`. */
    public inline fun <reified T> header(name: String, block: HeaderDsl<T>.() -> Unit = {}) {
        headers(HeaderDsl<T>(name, typeOf<T>()).apply(block).build())
    }

    internal fun build(): ResponseSpec =
        ResponseSpec(
            statusCode = statusCodeValue,
            description = description,
            content = content.toList(),
            headers = headerSpecs.toList(),
        )
}

public fun response(
    status: HttpStatus,
    block: ResponseDsl.() -> Unit
): ResponseSpec =
    ResponseDsl(status.value().toString())
        .apply(block)
        .build()

public fun response(
    status: Int,
    block: ResponseDsl.() -> Unit
): ResponseSpec =
    ResponseDsl(status.toString())
        .apply(block)
        .build()

public fun response(
    status: HttpStatus,
    mediaTypeSpec: MediaTypeSpec,
    description: String? = null
): ResponseSpec =
    ResponseDsl(status.value().toString())
        .apply {
            this.description = description
            content(mediaTypeSpec)
        }
        .build()

public fun response(
    status: Int,
    mediaTypeSpec: MediaTypeSpec,
    description: String? = null
): ResponseSpec =
    ResponseDsl(status.toString())
        .apply {
            this.description = description
            content(mediaTypeSpec)
        }
        .build()