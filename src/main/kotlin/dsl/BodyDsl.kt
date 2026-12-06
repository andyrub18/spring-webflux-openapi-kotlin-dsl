package io.github.andyrub18.openapi.dsl

import io.github.andyrub18.openapi.model.ExampleSpec
import io.github.andyrub18.openapi.model.MediaTypeSpec
import kotlin.reflect.KType
import kotlin.reflect.typeOf

/** Describes an example of a body whose type is [T]. */
@ApiDsl
public class ExampleBuilder<T : Any> internal constructor(
    private val name: String
) {
    public var summary: String? = null
    public var description: String? = null

    /**
     * The example's value: an instance of the body's type, or of a subtype, which the compiler checks. It's
     * written as JSON by the application's mapper. Null, the default, gives an example without a value.
     */
    public var value: T? = null

    internal fun build(): ExampleSpec {
        return ExampleSpec(
            name = name,
            summary = summary,
            description = description,
            value = value
        )
    }
}

@ApiDsl
public class MediaTypeBuilder<T: Any> @PublishedApi internal constructor(
    private val defaultKType: KType?,
) {
    public var mediaType: String = "application/json"

    private val examples = mutableListOf<ExampleSpec>()

    /**
     * Adds an example named [name], unique within this body. Operations list it under that name; the
     * document holds it once under `components/examples`, however many operations use it.
     */
    public fun example(name: String, block: ExampleBuilder<T>.() -> Unit) {
        require(examples.none { it.name == name }) { "Example \"$name\" is defined twice in this body" }
        examples += ExampleBuilder<T>(name).apply(block).build()
    }

    @PublishedApi
    internal fun build(): MediaTypeSpec =
        MediaTypeSpec(
            mediaType = mediaType,
            kotlinType = defaultKType,
            examples = examples.toList()
        )
}

/**
 * A body of type [T], for a request or a response: its type, which becomes its schema, its media type,
 * `application/json` unless [MediaTypeBuilder.mediaType] is set, and its named examples, whose values are
 * of type [T]. Define it once and pass it to `requestBody(...)` or `response(...)` in every operation that
 * uses it:
 *
 * ```
 * val orderBody = body<Order> {
 *     example("paid") { value = Order(id = 1, item = "book", status = OrderStatus.PAID) }
 * }
 * ```
 */
public inline fun <reified T : Any> body(block: MediaTypeBuilder<T>.() -> Unit = {}): MediaTypeSpec =
    MediaTypeBuilder<T>(typeOf<T>())
        .apply(block)
        .build()
