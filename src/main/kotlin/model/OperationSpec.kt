package io.github.andyrub18.openapi.model

data class OperationSpec(
    val operationId: String? = null,
    val summary: String? = null,
    val description: String? = null,
    val tags: List<String> = emptyList(),
    val parameters: List<ParameterSpec> = emptyList(),
    val requestBody: RequestBodySpec? = null,
    val responses: List<ResponseSpec> = emptyList()
)