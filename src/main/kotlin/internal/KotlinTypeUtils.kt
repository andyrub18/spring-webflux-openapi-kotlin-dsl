package io.github.andyrub18.openapi.internal

import tools.jackson.databind.JavaType
import tools.jackson.databind.ObjectMapper
import kotlin.reflect.KClass
import kotlin.reflect.KType
import kotlin.reflect.full.isSubclassOf

object KotlinTypeUtils {

    /**
     * Resolves a KType to a Jackson JavaType, handling:
     * - Plain classes: MyDto → JavaType for MyDto
     * - Generics: List<MyDto>, Page<MyDto> → parameterized JavaType
     * - Nullable types: MyDto? → same JavaType as MyDto (nullability is a Kotlin concept)
     */
    fun toJavaType(kType: KType, objectMapper: ObjectMapper): JavaType? {
        val classifier = kType.classifier as? KClass<*> ?: return null
        val typeFactory = objectMapper.typeFactory

        return if (kType.arguments.isEmpty()) {
            typeFactory.constructType(classifier.java)
        } else {
            val typeParams = kType.arguments.mapNotNull { projection ->
                val argType = projection.type ?: return@mapNotNull null
                toJavaType(argType, objectMapper)
            }
            if (typeParams.size != kType.arguments.size) return null

            when {
                classifier.isSubclassOf(Collection::class) && typeParams.size == 1 ->
                    @Suppress("UNCHECKED_CAST")
                    typeFactory.constructCollectionType(
                        classifier.java as Class<out Collection<*>>,
                        typeParams[0]
                    )
                classifier.isSubclassOf(Map::class) && typeParams.size == 2 ->
                    @Suppress("UNCHECKED_CAST")
                    typeFactory.constructMapType(
                        classifier.java as Class<out Map<*, *>>,
                        typeParams[0],
                        typeParams[1]
                    )
                else ->
                    typeFactory.constructParametricType(
                        classifier.java,
                        *typeParams.toTypedArray()
                    )
            }
        }
    }

    /**
     * Extracts the raw KClass from a KType, ignoring nullability and type arguments.
     * Returns null for star projections or non-class types.
     */
    fun rawClass(kType: KType): KClass<*>? =
        kType.classifier as? KClass<*>

    /**
     * Derives the OpenAPI schema $ref name for a KType.
     * Uses the simple class name for plain types.
     * For generics, produces a compound name: e.g. PageOfMyDto, ListOfMyDto.
     */
    fun schemaRefName(kType: KType): String? {
        val kClass = rawClass(kType) ?: return null
        return if (kType.arguments.isEmpty()) {
            kClass.simpleName
        } else {
            val argNames = kType.arguments.joinToString("And") { projection ->
                projection.type?.let { schemaRefName(it) } ?: "Unknown"
            }
            "${kClass.simpleName}Of${argNames}"
        }
    }
}