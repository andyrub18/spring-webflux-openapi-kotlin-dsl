package io.github.andyruban.model

import kotlin.reflect.KType

data class MediaTypeSpec(
    val mediaType: String = "application/json",
    val kotlinType: KType? = null,
    val examples: List<ExampleSpec> = emptyList()
)