package io.github.andyrub18.openapi.springdoc

import io.github.andyrub18.openapi.dsl.DocumentDsl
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
public object OpenApiFactory {
    /**
     * Creates an OpenApiBridge that writes example values with [objectMapper]. Pass the application's
     * mapper, so that examples look like its responses. [block] sets what applies to the whole document,
     * such as the security every operation needs unless it declares its own.
     */
    public fun bridge(
        objectMapper: ObjectMapper = jacksonObjectMapper(),
        block: DocumentDsl.() -> Unit = {},
    ): OpenApiBridge =
        OpenApiBridge(objectMapper, DocumentDsl().apply(block).build())
}
