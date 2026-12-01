package io.github.andyrub18.openapi.model

data class RequestBodySpec(
    val description: String? = null,
    val required: Boolean = true,
    val content: List<MediaTypeSpec> = emptyList()
)