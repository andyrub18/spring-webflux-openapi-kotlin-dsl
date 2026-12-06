package io.github.andyrub18.openapi.model

@ConsistentCopyVisibility
public data class RequestBodySpec internal constructor(
    val description: String? = null,
    val required: Boolean = true,
    val content: List<MediaTypeSpec> = emptyList()
)