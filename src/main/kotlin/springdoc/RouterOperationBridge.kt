package io.github.andyrub18.openapi.springdoc

import io.github.andyrub18.openapi.internal.MappingUtils
import io.github.andyrub18.openapi.model.ExampleSpec
import io.github.andyrub18.openapi.model.HeaderSpec
import io.github.andyrub18.openapi.model.MediaTypeSpec
import io.github.andyrub18.openapi.model.OperationSpec
import io.github.andyrub18.openapi.model.ParameterLocation
import io.github.andyrub18.openapi.model.ParameterSpec
import io.github.andyrub18.openapi.model.RequestBodySpec
import io.github.andyrub18.openapi.model.ResponseSpec
import io.swagger.v3.oas.models.Components
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.Operation
import io.swagger.v3.oas.models.examples.Example
import io.swagger.v3.oas.models.headers.Header
import io.swagger.v3.oas.models.media.Content
import io.swagger.v3.oas.models.media.MediaType
import io.swagger.v3.oas.models.media.Schema
import io.swagger.v3.oas.models.parameters.Parameter
import io.swagger.v3.oas.models.parameters.RequestBody
import io.swagger.v3.oas.models.responses.ApiResponse
import io.swagger.v3.oas.models.responses.ApiResponses
import org.springdoc.core.service.GenericResponseService
import org.springdoc.core.utils.SpringDocAnnotationsUtils
import tools.jackson.databind.ObjectMapper
import kotlin.reflect.KType
import kotlin.reflect.jvm.javaType
import kotlin.reflect.typeOf

/**
 * Converts DSL OperationSpec into SpringDoc/Swagger OpenAPI model objects, within the [OpenAPI] document
 * the operation belongs to.
 *
 * The schemas of bodies, parameters and response headers are resolved by springdoc: the classes they use are
 * added to the document's `components`, in its OpenAPI version. Examples are added to `components/examples`,
 * their values written as JSON by the application's [objectMapper], as are the examples of parameters and
 * headers. The security schemes an operation requires are added to `components/securitySchemes`.
 */
internal class RouterOperationBridge(
    private val objectMapper: ObjectMapper
) {

    /**
     * Applies [spec] to [operation], the operation of a route whose path has the variables [pathVariables],
     * in order.
     */
    fun applyToOperation(operation: Operation, spec: OperationSpec, pathVariables: List<String>, openApi: OpenAPI) {
        spec.operationId?.let { operation.operationId = it }
        spec.summary?.let { operation.summary = it }
        spec.description?.let { operation.description = it }
        if (spec.tags.isNotEmpty()) operation.tags = spec.tags.toMutableList()

        val parameters = parameters(operation.parameters.orEmpty(), spec.parameters, pathVariables, openApi)
        if (parameters.isNotEmpty()) operation.parameters = parameters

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

        spec.security?.let { requirements ->
            operation.security = requirements.mapTo(mutableListOf()) { securityRequirement(it, openApi) }
        }
    }

    /**
     * The operation's parameters: one for each path variable, in the path's order, then those [existing]
     * already had, then the [declared] ones in the order they were declared. A path variable's parameter is
     * the declared one, else the existing one, else a required string; a declared parameter replaces an
     * existing one with the same name and location.
     */
    private fun parameters(
        existing: List<Parameter>,
        declared: List<ParameterSpec>,
        pathVariables: List<String>,
        openApi: OpenAPI,
    ): MutableList<Parameter> {
        val path = pathVariables.map { variable ->
            declared.find { it.location == ParameterLocation.PATH && it.name == variable }
                ?.let { mapParameter(it, openApi) }
                ?: existing.find { it.isAt(ParameterLocation.PATH, variable) }
                ?: Parameter().name(variable).`in`(ParameterLocation.PATH.openApiName).required(true)
                    .schema(schemaOf(typeOf<String>(), openApi))
        }
        val others = declared.filter { it.location != ParameterLocation.PATH }
        val kept = existing.filter { parameter ->
            pathVariables.none { parameter.isAt(ParameterLocation.PATH, it) } &&
                others.none { parameter.isAt(it.location, it.name) }
        }
        return (path + kept + others.map { mapParameter(it, openApi) }).toMutableList()
    }

    private fun mapParameter(spec: ParameterSpec, openApi: OpenAPI): Parameter =
        Parameter().apply {
            name = spec.name
            `in` = spec.location.openApiName
            // Absent means optional; assigning false would still write "required": false
            if (spec.required) required = true
            description = spec.description
            if (spec.deprecated) deprecated = true
            schema = schemaOf(spec.kotlinType, openApi)
            spec.example?.let { example = jsonValue(it) }
        }

    /** Whether this parameter is [name] in [location]; HTTP header names ignore case. */
    private fun Parameter.isAt(location: ParameterLocation, name: String): Boolean =
        `in` == location.openApiName &&
            this.name.equals(name, ignoreCase = location == ParameterLocation.HEADER)

    private fun mapRequestBody(spec: RequestBodySpec, openApi: OpenAPI): RequestBody =
        RequestBody().apply {
            description = spec.description
            required = spec.required
            content = mapContent(spec.content, openApi)
        }

    private fun mapResponse(spec: ResponseSpec, openApi: OpenAPI): ApiResponse =
        ApiResponse().apply {
            // Without one, the description springdoc gives its own responses: the status's reason phrase
            if (spec.description != null) description = spec.description
            else GenericResponseService.setDescription(spec.statusCode, this)
            spec.headers.forEach { addHeaderObject(it.name, mapHeader(it, openApi)) }
            if (spec.content.isNotEmpty()) {
                content = mapContent(spec.content, openApi)
            }
        }

    private fun mapHeader(spec: HeaderSpec, openApi: OpenAPI): Header =
        Header().apply {
            description = spec.description
            // Absent means optional; assigning false would still write "required": false
            if (spec.required) required = true
            if (spec.deprecated) deprecated = true
            schema = schemaOf(spec.kotlinType, openApi)
            spec.example?.let { example = jsonValue(it) }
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
            spec.examples.forEach { example ->
                val key = addToComponents(example, openApi)
                addExamples(example.name, Example().apply { `$ref` = MappingUtils.exampleRef(key) })
            }
        }

    /**
     * The schema of a body, parameter or header of type [kType], resolved by springdoc as it resolves its own:
     * a `$ref` for a class, whose schema is added to `components` with those of the classes it uses, and an inline
     * schema for arrays, maps and built-in types such as `String`. Null if springdoc can't resolve it,
     * which it logs.
     */
    private fun schemaOf(kType: KType, openApi: OpenAPI): Schema<*>? {
        val components = openApi.components ?: Components().also { openApi.components = it }
        return SpringDocAnnotationsUtils.extractSchema(components, kType.javaType, null, null, openApi.specVersion)
            // springdoc's Kotlin converter documents a UInt as the Int it wraps, before the bridge's sees it
            ?.also { KotlinIntegerSchemas.document(it, kType) }
    }

    /**
     * Adds [spec] to `components/examples`, unless an equal example is already there, and returns its key:
     * the example's name, or `name_2`, `name_3`... when a different example already has the name. So the
     * same example used by several operations is added once, and examples that share a name, on different
     * bodies or written by something else, each keep their own value.
     */
    private fun addToComponents(spec: ExampleSpec, openApi: OpenAPI): String {
        val components = openApi.components ?: Components().also { openApi.components = it }
        val example = mapExample(spec)
        val key = generateSequence(1) { it + 1 }
            .map { n -> if (n == 1) spec.name else "${spec.name}_$n" }
            .first { candidate -> components.examples?.get(candidate).let { it == null || it == example } }
        if (components.examples?.get(key) == null) components.addExamples(key, example)
        return key
    }

    private fun mapExample(spec: ExampleSpec): Example =
        Example().apply {
            summary = spec.summary
            description = spec.description
            // Assigning null would still write "value": null
            spec.value?.let { value = jsonValue(it) }
        }

    /**
     * [value] as the maps, lists, strings, numbers and booleans its JSON is made of, as the application's
     * mapper writes it, so the example looks like the application's responses: same property names, same
     * date format. swagger-core, which runs on Jackson 2, writes these as they are, whereas a Jackson 3
     * node would come out as its internal properties.
     */
    private fun jsonValue(value: Any): Any? = objectMapper.convertValue(value, Any::class.java)
}

/** The location's name in OpenAPI's `in` field: `path`, `query`, `header` or `cookie`. */
private val ParameterLocation.openApiName: String get() = name.lowercase()
