package io.github.andyruban.model

data class ResponseSpec(
    val statusCode: String,
    val description: String? = null,
    val content: List<MediaTypeSpec> = emptyList()
)