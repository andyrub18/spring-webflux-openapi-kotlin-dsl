package io.github.andyrub18.openapi.model

import kotlin.reflect.KType

data class MediaTypeSpec(
    val mediaType: String = "application/json",
    val kotlinType: KType? = null,
    val examples: List<ExampleSpec> = emptyList()
)