package io.github.andyrub18.openapi.dsl

import io.github.andyrub18.openapi.model.MediaTypeSpec
import io.github.andyrub18.openapi.model.RequestBodySpec
import kotlin.reflect.typeOf

@ApiDsl
class RequestBodyDsl {
    var description: String? = null
    var required: Boolean = true

    private val content = mutableListOf<MediaTypeSpec>()

    fun addContent(mediaTypeSpec: MediaTypeSpec) {
        content += mediaTypeSpec
    }

    inline fun <reified T : Any> json(
        block: MediaTypeBuilder<T>.() -> Unit = {}
    ) {
        addContent(MediaTypeBuilder<T>(typeOf<T>())
            .apply {
                mediaType = "application/json"
                block()
            }
            .build())
    }

    fun build(): RequestBodySpec =
        RequestBodySpec(
            description = description,
            required = required,
            content = content.toList()
        )
}