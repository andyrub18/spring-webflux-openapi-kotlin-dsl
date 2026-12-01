package io.github.andyrub18.openapi.model

data class ExampleSpec(
    val name: String,
    val summary: String? = null,
    val description: String? = null,
    val value: Any? = null
)