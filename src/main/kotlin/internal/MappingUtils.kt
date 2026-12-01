package io.github.andyrub18.openapi.internal

import kotlin.reflect.KType

object MappingUtils {

    private const val SCHEMA_REF_PREFIX = "#/components/schemas/"
    private const val EXAMPLE_REF_PREFIX = "#/components/examples/"

    fun schemaRef(kType: KType): String? =
        KotlinTypeUtils.schemaRefName(kType)
            ?.let { "$SCHEMA_REF_PREFIX$it" }

    fun schemaRef(name: String): String =
        "$SCHEMA_REF_PREFIX$name"

    fun exampleRef(name: String): String =
        "$EXAMPLE_REF_PREFIX$name"
}