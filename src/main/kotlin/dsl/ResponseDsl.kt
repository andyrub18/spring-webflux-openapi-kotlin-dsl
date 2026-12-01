package io.github.andyrub18.openapi.dsl

import io.github.andyrub18.openapi.model.MediaTypeSpec
import io.github.andyrub18.openapi.model.ResponseSpec
import org.springframework.http.HttpStatus

@ApiDsl
class ResponseDsl internal constructor(
    private val statusCodeValue: String
) {
    var description: String? = null

    private val content = mutableListOf<MediaTypeSpec>()

    fun content(mediaTypeSpec: MediaTypeSpec) {
        content += mediaTypeSpec
    }

    fun build(): ResponseSpec =
        ResponseSpec(
            statusCode = statusCodeValue,
            description = description,
            content = content.toList()
        )
}

fun response(
    status: HttpStatus,
    block: ResponseDsl.() -> Unit
): ResponseSpec =
    ResponseDsl(status.value().toString())
        .apply(block)
        .build()

fun response(
    status: Int,
    block: ResponseDsl.() -> Unit
): ResponseSpec =
    ResponseDsl(status.toString())
        .apply(block)
        .build()

fun response(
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

fun response(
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