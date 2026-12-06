package io.github.andyrub18.openapi.model

@ConsistentCopyVisibility
public data class ExampleSpec internal constructor(
    val name: String,
    val summary: String? = null,
    val description: String? = null,
    val value: Any? = null
)