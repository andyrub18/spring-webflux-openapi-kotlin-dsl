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

    /**
     * Turns a Spring path pattern into an OpenAPI path template: `{id:\d+}` becomes `{id}`, and the
     * catch-all `{*path}` becomes `{path}`. Everything outside braces is kept as it is.
     */
    fun openApiPath(pattern: String): String {
        val path = StringBuilder(pattern.length)
        var start = 0
        while (start < pattern.length) {
            val open = pattern.indexOf('{', start)
            if (open < 0) break
            val close = closingBrace(pattern, open)
            if (close < 0) break
            val name = pattern.substring(open + 1, close).substringBefore(':').removePrefix("*")
            path.append(pattern, start, open).append('{').append(name).append('}')
            start = close + 1
        }
        return path.append(pattern, start, pattern.length).toString()
    }

    /** The `}` matching the `{` at [open], or -1. A regex such as `\d{3}` nests braces inside a variable. */
    private fun closingBrace(pattern: String, open: Int): Int {
        var depth = 0
        for (i in open until pattern.length) {
            when (pattern[i]) {
                '{' -> depth++
                '}' -> if (--depth == 0) return i
            }
        }
        return -1
    }
}