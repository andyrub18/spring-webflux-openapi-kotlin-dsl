package io.github.andyrub18.openapi.model

import kotlin.reflect.KType

@ConsistentCopyVisibility
public data class MediaTypeSpec internal constructor(
    val mediaType: String = "application/json",
    val kotlinType: KType? = null,
    val examples: List<ExampleSpec> = emptyList()
)