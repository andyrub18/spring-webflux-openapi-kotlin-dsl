package io.github.andyrub18.openapi.dsl

import io.github.andyrub18.openapi.model.DocumentSpec
import io.github.andyrub18.openapi.model.SchemeRequirement
import io.github.andyrub18.openapi.model.SecurityRequirementSpec

/** What applies to the whole document, in the block of `OpenApiFactory.bridge(mapper) { }`. */
@ApiDsl
public class DocumentDsl internal constructor() {
    private val securitySpecs = mutableListOf<SecurityRequirementSpec>()

    /**
     * Adds a security requirement to the document's top-level `security`, which applies to every operation
     * that doesn't declare its own, controllers' included: all of [schemes] together. Each call adds another
     * way to meet it, and any one of them is enough.
     */
    public fun security(vararg schemes: SchemeRequirement) {
        securitySpecs.addRequirement(schemes)
    }

    internal fun build(): DocumentSpec = DocumentSpec(security = securitySpecs.toList())
}
