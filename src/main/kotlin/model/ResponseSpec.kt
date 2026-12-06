package io.github.andyrub18.openapi.model

data class ResponseSpec(
    val statusCode: String,
    val description: String? = null,
    val content: List<MediaTypeSpec> = emptyList(),
    val headers: List<HeaderSpec> = emptyList(),
)
