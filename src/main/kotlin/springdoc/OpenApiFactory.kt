package io.github.andyrub18.openapi.springdoc

import tools.jackson.databind.ObjectMapper
import tools.jackson.module.kotlin.jacksonObjectMapper

/**
 * Creates the bean that adds documented routes to springdoc's OpenAPI document.
 *
 * Usage in a Spring Boot app:
 *
 *   @Bean
 *   fun openApiBridge(mapper: JsonMapper): OpenApiBridge = OpenApiFactory.bridge(mapper)
 */
object OpenApiFactory {
    /**
     * Creates an OpenApiBridge that writes example values with [objectMapper]. Pass the application's
     * mapper, so that examples look like its responses.
     */
    fun bridge(objectMapper: ObjectMapper = jacksonObjectMapper()): OpenApiBridge =
        OpenApiBridge(objectMapper)
}
