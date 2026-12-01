package io.github.andyrub18.openapi.dsl

import io.github.andyrub18.openapi.model.MediaTypeSpec
import io.github.andyrub18.openapi.model.OperationSpec
import io.github.andyrub18.openapi.model.RequestBodySpec
import io.github.andyrub18.openapi.model.ResponseSpec
import org.springframework.http.HttpStatus

@ApiDsl
class OperationDsl {
    var operationId: String? = null
    var summary: String? = null
    var description: String? = null
    var tags: List<String> = emptyList()

    private var requestBodySpec: RequestBodySpec? = null
    private val responseSpecs = mutableListOf<ResponseSpec>()

    fun requestBody(spec: RequestBodySpec) {
        requestBodySpec = spec
    }

    fun requestBody(mediaTypeSpec: MediaTypeSpec, description: String? = null, required: Boolean = true) {
        requestBodySpec = RequestBodySpec(
            description = description,
            required = required,
            content = listOf(mediaTypeSpec)
        )
    }

    fun requestBody(block: RequestBodyDsl.() -> Unit) {
        requestBodySpec = RequestBodyDsl()
            .apply(block)
            .build()
    }

    fun response(spec: ResponseSpec) {
        responseSpecs += spec
    }

    fun response(status: HttpStatus, block: ResponseDsl.() -> Unit) {
        responseSpecs += ResponseDsl(status.value().toString())
            .apply(block)
            .build()
    }

    fun response(status: Int, block: ResponseDsl.() -> Unit) {
        responseSpecs += ResponseDsl(status.toString())
            .apply(block)
            .build()
    }

    fun response(status: HttpStatus, mediaTypeSpec: MediaTypeSpec, description: String? = null) {
        responseSpecs += ResponseSpec(
            statusCode = status.value().toString(),
            description = description,
            content = listOf(mediaTypeSpec)
        )
    }

    fun response(status: Int, mediaTypeSpec: MediaTypeSpec, description: String? = null) {
        responseSpecs += ResponseSpec(
            statusCode = status.toString(),
            description = description,
            content = listOf(mediaTypeSpec)
        )
    }

    fun build(): OperationSpec =
        OperationSpec(
            operationId = operationId,
            summary = summary,
            description = description,
            tags = tags,
            requestBody = requestBodySpec,
            responses = responseSpecs.toList()
        )
}

fun operation(block: OperationDsl.() -> Unit): OperationSpec =
    OperationDsl()
        .apply(block)
        .build()