package io.github.andyrub18.openapi.springdoc

import tools.jackson.databind.ObjectMapper
import tools.jackson.module.kotlin.jacksonObjectMapper

/**
 * Factory helpers for wiring OpenApiBridge into a Spring context.
 *
 * Usage in a Spring Boot app:
 *
 *   @Bean
 *   fun openApiBridge(): OpenApiBridge = OpenApiFactory.bridge()
 */
object OpenApiFactory {
    /**
     * Creates an OpenApiBridge with the provided ObjectMapper.
     * Prefer passing your app's existing ObjectMapper bean for consistency.
     */
    fun bridge(objectMapper: ObjectMapper = jacksonObjectMapper()): OpenApiBridge =
        OpenApiBridge(objectMapper)

    fun schemaRegistrar(objectMapper: ObjectMapper = jacksonObjectMapper()): SchemaRegistrar =
        SchemaRegistrar(objectMapper)
}