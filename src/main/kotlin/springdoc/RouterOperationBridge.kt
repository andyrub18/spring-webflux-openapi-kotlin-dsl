package io.github.andyrub18.openapi.springdoc

import io.github.andyrub18.openapi.internal.MappingUtils
import io.github.andyrub18.openapi.model.ExampleSpec
import io.github.andyrub18.openapi.model.MediaTypeSpec
import io.github.andyrub18.openapi.model.OperationSpec
import io.github.andyrub18.openapi.model.RequestBodySpec
import io.github.andyrub18.openapi.model.ResponseSpec
import io.swagger.v3.oas.models.Components
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.Operation
import io.swagger.v3.oas.models.examples.Example
import io.swagger.v3.oas.models.media.Content
import io.swagger.v3.oas.models.media.MediaType
import io.swagger.v3.oas.models.media.Schema
import io.swagger.v3.oas.models.parameters.RequestBody
import io.swagger.v3.oas.models.responses.ApiResponse
import io.swagger.v3.oas.models.responses.ApiResponses
import org.springdoc.core.utils.SpringDocAnnotationsUtils
import tools.jackson.databind.ObjectMapper
import kotlin.reflect.KType
import kotlin.reflect.jvm.javaType

/**
 * Converts DSL OperationSpec into SpringDoc/Swagger OpenAPI model objects.
 * Requires an ObjectMapper to serialize example values to JsonNode.
 *
 * The schemas of bodies are resolved by springdoc, into the [OpenAPI] document the operation belongs to:
 * the classes they use are added to its `components`, in its OpenAPI version.
 */
class RouterOperationBridge(
    private val objectMapper: ObjectMapper
) {

    fun applyToOperation(operation: Operation, spec: OperationSpec, openApi: OpenAPI) {
        spec.operationId?.let { operation.operationId = it }
        spec.summary?.let { operation.summary = it }
        spec.description?.let { operation.description = it }
        if (spec.tags.isNotEmpty()) operation.tags = spec.tags.toMutableList()

        spec.requestBody?.let {
            operation.requestBody = mapRequestBody(it, openApi)
        }

        if (spec.responses.isNotEmpty()) {
            val apiResponses = operation.responses ?: ApiResponses()
            spec.responses.forEach { responseSpec ->
                apiResponses.addApiResponse(responseSpec.statusCode, mapResponse(responseSpec, openApi))
            }
            operation.responses = apiResponses
        }
    }

    private fun mapRequestBody(spec: RequestBodySpec, openApi: OpenAPI): RequestBody =
        RequestBody().apply {
            description = spec.description
            required = spec.required
            content = mapContent(spec.content, openApi)
        }

    private fun mapResponse(spec: ResponseSpec, openApi: OpenAPI): ApiResponse =
        ApiResponse().apply {
            description = spec.description ?: spec.statusCode
            if (spec.content.isNotEmpty()) {
                content = mapContent(spec.content, openApi)
            }
        }

    private fun mapContent(mediaTypeSpecs: List<MediaTypeSpec>, openApi: OpenAPI): Content =
        Content().apply {
            mediaTypeSpecs.forEach { spec ->
                addMediaType(spec.mediaType, mapMediaType(spec, openApi))
            }
        }

    private fun mapMediaType(spec: MediaTypeSpec, openApi: OpenAPI): MediaType =
        MediaType().apply {
            spec.kotlinType?.let { schema = schemaOf(it, openApi) }
            if (spec.examples.isNotEmpty()) {
                spec.examples.forEach { exampleSpec ->
                    // Use $ref to components/examples for reuse
                    addExamples(exampleSpec.name, Example().apply {
                        `$ref` = MappingUtils.exampleRef(exampleSpec.name)
                    })
                }
            }
        }

    /**
     * The schema of a body of type [kType], resolved by springdoc as it resolves its own: a `$ref` for a
     * class, whose schema is added to `components` with those of the classes it uses, and an inline
     * schema for arrays, maps and built-in types such as `String`. Null if springdoc can't resolve it,
     * which it logs.
     */
    private fun schemaOf(kType: KType, openApi: OpenAPI): Schema<*>? {
        val components = openApi.components ?: Components().also { openApi.components = it }
        return SpringDocAnnotationsUtils.extractSchema(components, kType.javaType, null, null, openApi.specVersion)
    }

    private fun mapExample(spec: ExampleSpec): Example =
        Example().apply {
            summary = spec.summary
            description = spec.description
            // Convert Kotlin object → JsonNode so Swagger UI renders it correctly
            value = spec.value?.let { objectMapper.valueToTree(it) }
        }
}