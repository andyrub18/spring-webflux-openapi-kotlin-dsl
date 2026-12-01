package io.github.andyrub18.openapi.springdoc

import io.github.andyrub18.openapi.internal.MappingUtils
import io.github.andyrub18.openapi.model.ExampleSpec
import io.github.andyrub18.openapi.model.MediaTypeSpec
import io.github.andyrub18.openapi.model.OperationSpec
import io.github.andyrub18.openapi.model.RequestBodySpec
import io.github.andyrub18.openapi.model.ResponseSpec
import io.swagger.v3.oas.models.Operation
import io.swagger.v3.oas.models.examples.Example
import io.swagger.v3.oas.models.media.Content
import io.swagger.v3.oas.models.media.MediaType
import io.swagger.v3.oas.models.media.Schema
import io.swagger.v3.oas.models.parameters.RequestBody
import io.swagger.v3.oas.models.responses.ApiResponse
import io.swagger.v3.oas.models.responses.ApiResponses
import tools.jackson.databind.ObjectMapper

/**
 * Converts DSL OperationSpec into SpringDoc/Swagger OpenAPI model objects.
 * Requires an ObjectMapper to serialize example values to JsonNode.
 */
class RouterOperationBridge(
    private val objectMapper: ObjectMapper
) {

    fun applyToOperation(operation: Operation, spec: OperationSpec) {
        spec.operationId?.let { operation.operationId = it }
        spec.summary?.let { operation.summary = it }
        spec.description?.let { operation.description = it }
        if (spec.tags.isNotEmpty()) operation.tags = spec.tags.toMutableList()

        spec.requestBody?.let {
            operation.requestBody = mapRequestBody(it)
        }

        if (spec.responses.isNotEmpty()) {
            val apiResponses = operation.responses ?: ApiResponses()
            spec.responses.forEach { responseSpec ->
                apiResponses.addApiResponse(responseSpec.statusCode, mapResponse(responseSpec))
            }
            operation.responses = apiResponses
        }
    }

    private fun mapRequestBody(spec: RequestBodySpec): RequestBody =
        RequestBody().apply {
            description = spec.description
            required = spec.required
            content = mapContent(spec.content)
        }

    private fun mapResponse(spec: ResponseSpec): ApiResponse =
        ApiResponse().apply {
            description = spec.description ?: spec.statusCode
            if (spec.content.isNotEmpty()) {
                content = mapContent(spec.content)
            }
        }

    private fun mapContent(mediaTypeSpecs: List<MediaTypeSpec>): Content =
        Content().apply {
            mediaTypeSpecs.forEach { spec ->
                addMediaType(spec.mediaType, mapMediaType(spec))
            }
        }

    private fun mapMediaType(spec: MediaTypeSpec): MediaType =
        MediaType().apply {
            spec.kotlinType?.let { kType ->
                MappingUtils.schemaRef(kType)?.let { ref ->
                    schema = Schema<Any>().apply { `$ref` = ref }
                }
            }
            if (spec.examples.isNotEmpty()) {
                spec.examples.forEach { exampleSpec ->
                    // Use $ref to components/examples for reuse
                    addExamples(exampleSpec.name, Example().apply {
                        `$ref` = MappingUtils.exampleRef(exampleSpec.name)
                    })
                }
            }
        }

    private fun mapExample(spec: ExampleSpec): Example =
        Example().apply {
            summary = spec.summary
            description = spec.description
            // Convert Kotlin object → JsonNode so Swagger UI renders it correctly
            value = spec.value?.let { objectMapper.valueToTree(it) }
        }
}