package io.github.andyrub18.openapi.springdoc

import com.fasterxml.jackson.databind.JsonNode

private const val SCHEMA_REF_PREFIX = "#/components/schemas/"

/** The names of this object's fields, in order. */
fun JsonNode.names(): List<String> = fieldNames().asSequence().toList()

/** The schema of [mediaType] in a request body or response's `content`. */
fun JsonNode.contentSchema(mediaType: String = "application/json"): JsonNode =
    path("content").path(mediaType).path("schema")

/** The component schema a `{"$ref": "#/components/schemas/..."}` node points to, in [document]. */
fun JsonNode.resolveIn(document: JsonNode): JsonNode =
    document.path("components").path("schemas").path(path("\$ref").asText().removePrefix(SCHEMA_REF_PREFIX))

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
