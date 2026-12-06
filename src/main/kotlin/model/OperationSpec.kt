package io.github.andyrub18.openapi.model

/**
 * An operation. Its [security] lists the ways to meet it, any one of which is enough: null when the operation
 * doesn't set it, and empty when it needs none.
 */
@ConsistentCopyVisibility
public data class OperationSpec internal constructor(
    val operationId: String? = null,
    val summary: String? = null,
    val description: String? = null,
    val tags: List<String> = emptyList(),
    val parameters: List<ParameterSpec> = emptyList(),
    val requestBody: RequestBodySpec? = null,
    val responses: List<ResponseSpec> = emptyList(),
    val security: List<SecurityRequirementSpec>? = null,
)