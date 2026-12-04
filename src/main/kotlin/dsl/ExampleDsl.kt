package io.github.andyrub18.openapi.dsl

import io.github.andyrub18.openapi.model.ExampleSpec
import io.github.andyrub18.openapi.model.MediaTypeSpec
import kotlin.reflect.KType
import kotlin.reflect.typeOf

/** Describes an example of a body whose type is [T]. */
@ApiDsl
class ExampleBuilder<T : Any> internal constructor(
    private val name: String
) {
    var summary: String? = null
    var description: String? = null

    /**
     * The example's value: an instance of the body's type, or of a subtype, which the compiler checks. It's
     * written as JSON by the application's mapper. Null, the default, gives an example without a value.
     */
    var value: T? = null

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
    fun example(name: String, block: ExampleBuilder<T>.() -> Unit) {
        require(examples.none { it.name == name }) { "Example \"$name\" is defined twice in this body" }
        examples += ExampleBuilder<T>(name).apply(block).build()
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
