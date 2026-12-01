package io.github.andyrub18.openapi.springdoc

import io.github.andyrub18.openapi.internal.KotlinTypeUtils
import io.github.andyrub18.openapi.registry.ExampleRegistry
import io.github.andyrub18.openapi.webflux.RouteDocStore
import io.swagger.v3.core.converter.AnnotatedType
import io.swagger.v3.core.converter.ModelConverters
import io.swagger.v3.oas.models.Components
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.examples.Example
import org.springdoc.core.customizers.OpenApiCustomizer
import tools.jackson.databind.ObjectMapper
import kotlin.reflect.KType

class SchemaRegistrar(
    private val objectMapper: ObjectMapper
) : OpenApiCustomizer {

    override fun customise(openApi: OpenAPI) {
        val components = openApi.components ?: Components().also { openApi.components = it }
        collectReferencedTypes().forEach { registerSchema(openApi, components, it) }
        registerComponentExamples(components)
    }

    private fun collectReferencedTypes(): Set<KType> {
        val types = mutableSetOf<KType>()
        RouteDocStore.all().values.forEach { spec ->
            spec.requestBody?.content?.forEach { it.kotlinType?.let(types::add) }
            spec.responses.forEach { response ->
                response.content.forEach { it.kotlinType?.let(types::add) }
            }
        }
        return types
    }

    private fun registerSchema(openApi: OpenAPI, components: Components, kType: KType) {
        val javaType = KotlinTypeUtils.toJavaType(kType, objectMapper) ?: return
        val refName = KotlinTypeUtils.schemaRefName(kType) ?: return

        // Resolve using Jackson JavaType for full generic support
        val resolvedSchemas = ModelConverters.getInstance()
            .readAll(AnnotatedType().type(javaType).resolveAsRef(false))

        resolvedSchemas.forEach { (name, schema) ->
            if (components.schemas == null || !components.schemas.containsKey(name)) {
                components.addSchemas(name, schema)
            }
        }

        // If compound name (generic), also register under the compound ref name
        if (!resolvedSchemas.containsKey(refName) && resolvedSchemas.isNotEmpty()) {
            components.addSchemas(refName, resolvedSchemas.values.first())
        }
    }

    private fun registerComponentExamples(components: Components) {
        ExampleRegistry.all().forEach { (name, spec) ->
            if (components.examples == null || !components.examples.containsKey(name)) {
                components.addExamples(name, Example().apply {
                    summary = spec.summary
                    description = spec.description
                    value = spec.value?.let { objectMapper.valueToTree(it) }
                })
            }
        }
    }
}