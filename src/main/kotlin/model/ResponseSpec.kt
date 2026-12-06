package io.github.andyrub18.openapi.model

@ConsistentCopyVisibility
public data class ResponseSpec internal constructor(
    val statusCode: String,
    val description: String? = null,
    val content: List<MediaTypeSpec> = emptyList(),
    val headers: List<HeaderSpec> = emptyList(),
)
