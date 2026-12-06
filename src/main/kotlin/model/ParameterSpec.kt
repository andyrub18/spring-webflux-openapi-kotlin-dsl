package io.github.andyrub18.openapi.model

import kotlin.reflect.KType

/** Where a parameter is in a request. */
public enum class ParameterLocation { PATH, QUERY, HEADER, COOKIE }

/**
 * A parameter of an operation, unique by [name] and [location]. Its [kotlinType] becomes its schema; a path
 * parameter is always [required], and the others are required unless their type is nullable.
 */
@ConsistentCopyVisibility
public data class ParameterSpec internal constructor(
    val name: String,
    val location: ParameterLocation,
    val kotlinType: KType,
    val required: Boolean,
    val description: String? = null,
    val example: Any? = null,
    val deprecated: Boolean = false,
)
