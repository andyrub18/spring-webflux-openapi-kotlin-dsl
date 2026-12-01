package io.github.andyrub18.openapi.registry

import io.github.andyrub18.openapi.model.ExampleSpec
import java.util.concurrent.ConcurrentHashMap

/**
 * Stores named reusable examples to be registered under
 * OpenAPI components/examples, enabling $ref reuse across operations.
 *
 * Usage in DSL:
 *   val successExample = responseExample<MyDto> {
 *       example("success") { ... }
 *   }
 *   // The example named "success" is auto-registered here and
 *   // referenced via $ref in each operation that uses it.
 */
object ExampleRegistry {

    private val examples = ConcurrentHashMap<String, ExampleSpec>()

    fun register(name: String, spec: ExampleSpec) {
        examples[name] = spec
    }

    fun get(name: String): ExampleSpec? = examples[name]

    fun all(): Map<String, ExampleSpec> = examples.toMap()

    fun clear() {
        examples.clear()
    }
}