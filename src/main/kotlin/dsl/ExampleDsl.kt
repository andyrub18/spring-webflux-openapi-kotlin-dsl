package io.github.andyrub18.openapi.dsl

import io.github.andyrub18.openapi.model.ExampleSpec
import io.github.andyrub18.openapi.model.MediaTypeSpec
import kotlin.reflect.KType
import kotlin.reflect.typeOf

@ApiDsl
class ExampleBuilder internal constructor(
    private val name: String
) {
    var summary: String? = null
    var description: String? = null
    var value: Any? = null

    fun build(): ExampleSpec {
        return ExampleSpec(
            name = name,
            summary = summary,
            description = description,
            value = value
        )
    }
}

@ApiDsl
class MediaTypeBuilder<T: Any> @PublishedApi internal constructor(
    private val defaultKType: KType?,
) {
    var mediaType: String = "application/json"

    private val examples = mutableListOf<ExampleSpec>()

    /**
     * Adds an example named [name], unique within this body. Operations list it under that name; the
     * document holds it once under `components/examples`, however many operations use it.
     */
    fun example(name: String, block: ExampleBuilder.() -> Unit) {
        require(examples.none { it.name == name }) { "Example \"$name\" is defined twice in this body" }
        examples += ExampleBuilder(name).apply(block).build()
    }

    fun build(): MediaTypeSpec =
        MediaTypeSpec(
            mediaType = mediaType,
            kotlinType = defaultKType,
            examples = examples.toList()
        )
}


inline fun <reified T: Any> requestExample(
    block: MediaTypeBuilder<T>.() -> Unit
): MediaTypeSpec = MediaTypeBuilder<T>(typeOf<T>())
    .apply(block)
    .build()

inline fun <reified T : Any> responseExample(
    block: MediaTypeBuilder<T>.() -> Unit
): MediaTypeSpec =
    MediaTypeBuilder<T>(typeOf<T>())
        .apply(block)
        .build()
