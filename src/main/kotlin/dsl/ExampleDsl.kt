package io.github.andyrub18.openapi.dsl

import io.github.andyrub18.openapi.model.ExampleSpec
import io.github.andyrub18.openapi.model.MediaTypeSpec
import io.github.andyrub18.openapi.registry.ExampleRegistry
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

    fun example(name: String, block: ExampleBuilder.() -> Unit) {
        val spec = ExampleBuilder(name).apply(block).build()
        ExampleRegistry.register(name, spec)   // ← register for $ref reuse
        examples += spec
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
