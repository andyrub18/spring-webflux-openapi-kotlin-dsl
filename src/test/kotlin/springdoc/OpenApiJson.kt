package io.github.andyrub18.openapi.springdoc

import com.fasterxml.jackson.databind.JsonNode
import io.swagger.v3.core.util.Json
import kotlin.test.assertEquals

private const val SCHEMA_REF_PREFIX = "#/components/schemas/"

/**
 * Asserts that [actual] is the JSON [expected], whatever the order of each object's fields: swagger-core writes
 * a schema's fields in an order of its own, which differs between OpenAPI 3.0 and 3.1.
 */
fun assertJsonEquals(expected: String, actual: String) {
    assertEquals(Json.mapper().readTree(expected), Json.mapper().readTree(actual))
}

/** The names of this object's fields, in order. */
fun JsonNode.names(): List<String> = fieldNames().asSequence().toList()

/** The schema of [mediaType] in a request body or response's `content`. */
fun JsonNode.contentSchema(mediaType: String = "application/json"): JsonNode =
    path("content").path(mediaType).path("schema")

/** What a `{"$ref": "#/components/..."}` node points to in [document]: a schema, an example... */
fun JsonNode.resolveIn(document: JsonNode): JsonNode =
    path("\$ref").asText().removePrefix("#/").split("/").fold(document) { node, segment -> node.path(segment) }

/** Every `$ref` to a component schema in [document] that names no schema in `components`. */
fun danglingSchemaRefs(document: JsonNode): List<String> {
    val schemas = document.path("components").path("schemas")
    val refs = mutableListOf<String>()
    fun collect(node: JsonNode) {
        when {
            node.isObject -> node.properties().forEach { (name, value) ->
                if (name == "\$ref") refs += value.asText() else collect(value)
            }
            node.isArray -> node.forEach(::collect)
        }
    }
    collect(document)
    return refs.filter { it.startsWith(SCHEMA_REF_PREFIX) && !schemas.has(it.removePrefix(SCHEMA_REF_PREFIX)) }
}

private val PATH_TEMPLATE_VARIABLE = Regex("""\{([^}]+)}""")

private val OPERATION_METHODS = listOf("get", "put", "post", "delete", "options", "head", "patch", "trace")

/**
 * Every `{variable}` in [document]'s paths that an operation lists no path parameter for, as
 * `"get /orders/{id}: id"`. OpenAPI requires a path parameter for each, in the path item or the operation.
 */
fun missingPathParameters(document: JsonNode): List<String> =
    document.path("paths").properties().flatMap { (path, pathItem) ->
        val variables = PATH_TEMPLATE_VARIABLE.findAll(path).map { it.groupValues[1] }.toList()
        fun pathParameters(node: JsonNode) =
            node.path("parameters").filter { it.path("in").asText() == "path" }.map { it.path("name").asText() }
        OPERATION_METHODS.filter { pathItem.has(it) }.flatMap { method ->
            val listed = pathParameters(pathItem) + pathParameters(pathItem.path(method))
            (variables - listed.toSet()).map { "$method $path: $it" }
        }
    }
