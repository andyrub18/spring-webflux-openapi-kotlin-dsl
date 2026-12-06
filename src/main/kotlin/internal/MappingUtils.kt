package io.github.andyrub18.openapi.internal

internal object MappingUtils {

    private const val EXAMPLE_REF_PREFIX = "#/components/examples/"

    fun exampleRef(name: String): String =
        "$EXAMPLE_REF_PREFIX$name"

    /**
     * Turns a Spring path pattern into an OpenAPI path template: `{id:\d+}` becomes `{id}`, and the
     * catch-all `{*path}` becomes `{path}`. Everything outside braces is kept as it is.
     */
    fun openApiPath(pattern: String): String {
        val path = StringBuilder(pattern.length)
        var start = 0
        variables(pattern).forEach { (braces, name) ->
            path.append(pattern, start, braces.first).append('{').append(name).append('}')
            start = braces.last + 1
        }
        return path.append(pattern, start, pattern.length).toString()
    }

    /** The names of the variables in a Spring path pattern, in order: `id` for `{id}`, `{id:\d+}` or `{*id}`. */
    fun pathVariables(pattern: String): List<String> = variables(pattern).map { it.second }

    /** Each variable in [pattern]: where its braces are, and its name. */
    private fun variables(pattern: String): List<Pair<IntRange, String>> {
        val variables = mutableListOf<Pair<IntRange, String>>()
        var start = 0
        while (start < pattern.length) {
            val open = pattern.indexOf('{', start)
            if (open < 0) break
            val close = closingBrace(pattern, open)
            if (close < 0) break
            val name = pattern.substring(open + 1, close).substringBefore(':').removePrefix("*")
            variables += (open..close) to name
            start = close + 1
        }
        return variables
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