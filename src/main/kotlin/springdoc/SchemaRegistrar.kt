package io.github.andyrub18.openapi.springdoc

import io.github.andyrub18.openapi.registry.ExampleRegistry
import io.swagger.v3.oas.models.Components
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.examples.Example
import org.springdoc.core.customizers.OpenApiCustomizer
import tools.jackson.databind.ObjectMapper

/**
 * Adds the named examples to `components/examples`, where operations refer to them.
 *
 * The schemas of bodies are added by [OpenApiBridge], as it writes each body.
 */
class SchemaRegistrar(
    private val objectMapper: ObjectMapper
) : OpenApiCustomizer {

    override fun customise(openApi: OpenAPI) {
        val components = openApi.components ?: Components().also { openApi.components = it }
        registerComponentExamples(components)
    }

    private fun registerComponentExamples(components: Components) {
        ExampleRegistry.all().forEach { (name, spec) ->
            if (components.examples == null || !components.examples.containsKey(name)) {
                components.addExamples(name, Example().apply {
                    summary = spec.summary
                    description = spec.description
                    // Assigning null would still write "value": null
                    spec.value?.let { value = jsonValue(it) }
                })
            }
        }
    }

    /**
     * [value] as the maps, lists, strings, numbers and booleans its JSON is made of, as the application's
     * mapper writes it, so the example looks like the application's responses: same property names, same
     * date format. swagger-core, which runs on Jackson 2, writes these as they are, whereas a Jackson 3
     * node would come out as its internal properties.
     */
    private fun jsonValue(value: Any): Any? = objectMapper.convertValue(value, Any::class.java)
}
