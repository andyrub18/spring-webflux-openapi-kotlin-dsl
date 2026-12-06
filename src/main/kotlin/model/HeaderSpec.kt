package io.github.andyrub18.openapi.model

import kotlin.reflect.KType

/**
 * A header a response sends, unique in its response by [name], ignoring case. Its [kotlinType] becomes its
 * schema; it's [required], always sent, unless its type is nullable.
 */
@ConsistentCopyVisibility
public data class HeaderSpec internal constructor(
    val name: String,
    val kotlinType: KType,
    val required: Boolean,
    val description: String? = null,
    val example: Any? = null,
    val deprecated: Boolean = false,
)
