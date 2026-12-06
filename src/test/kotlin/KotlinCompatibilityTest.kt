package io.github.andyrub18.openapi

import io.github.andyrub18.openapi.dsl.OperationDsl
import io.github.andyrub18.openapi.model.OperationSpec
import io.github.andyrub18.openapi.springdoc.OpenApiBridge
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The library is for applications on Kotlin 2.2 or later, the version Spring Boot 4.0 manages. A Kotlin
 * compiler reads the metadata of classes compiled by its own version or the next one, so an application on
 * Kotlin 2.2 can't compile against classes with newer metadata.
 */
class KotlinCompatibilityTest {

    @Test
    fun `the library's classes have Kotlin 2_2 metadata`() {
        val classes = listOf(
            OperationDsl::class.java,
            OperationSpec::class.java,
            OpenApiBridge::class.java,
            // The file class of the top-level documents { } functions
            Class.forName("io.github.andyrub18.openapi.webflux.DocumentsKt"),
        )

        for (type in classes) {
            val version = type.getAnnotation(Metadata::class.java).metadataVersion
            assertEquals(listOf(2, 2), version.take(2), type.name)
        }
    }

    @Test
    fun `the tests run on the standard library of Kotlin 2_2`() {
        assertEquals("2.2", "${KotlinVersion.CURRENT.major}.${KotlinVersion.CURRENT.minor}")
    }
}
