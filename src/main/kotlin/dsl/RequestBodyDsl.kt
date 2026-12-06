package io.github.andyrub18.openapi.dsl

import io.github.andyrub18.openapi.model.MediaTypeSpec
import io.github.andyrub18.openapi.model.RequestBodySpec
import kotlin.reflect.typeOf

@ApiDsl
public class RequestBodyDsl internal constructor() {
    public var description: String? = null
    public var required: Boolean = true

    private val content = mutableListOf<MediaTypeSpec>()

    /** Adds a body, such as one defined with `body<T> { }`, of any media type. */
    public fun content(mediaTypeSpec: MediaTypeSpec) {
        content += mediaTypeSpec
    }

    public inline fun <reified T : Any> json(
        block: MediaTypeBuilder<T>.() -> Unit = {}
    ) {
        content(MediaTypeBuilder<T>(typeOf<T>())
            .apply {
                mediaType = "application/json"
                block()
            }
            .build())
    }

    internal fun build(): RequestBodySpec =
        RequestBodySpec(
            description = description,
            required = required,
            content = content.toList()
        )
}