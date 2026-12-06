package io.github.andyrub18.openapi.springdoc

import io.github.andyrub18.openapi.dsl.DocumentDsl
import tools.jackson.databind.ObjectMapper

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
     * Creates an OpenApiBridge that writes example values with [objectMapper]: the application's mapper, so
     * that examples are written as its responses are, Kotlin types such as `UInt` included when it has
     * Jackson's Kotlin module. [block] sets what applies to the whole document, such as the security every
     * operation needs unless it declares its own.
     */
    public fun bridge(
        objectMapper: ObjectMapper,
        block: DocumentDsl.() -> Unit = {},
    ): OpenApiBridge =
        OpenApiBridge(objectMapper, DocumentDsl().apply(block).build())
}
