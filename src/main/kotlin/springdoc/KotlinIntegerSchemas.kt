package io.github.andyrub18.openapi.springdoc

import com.fasterxml.jackson.databind.JavaType
import io.swagger.v3.core.converter.AnnotatedType
import io.swagger.v3.core.converter.ModelConverter
import io.swagger.v3.core.converter.ModelConverterContext
import io.swagger.v3.core.jackson.ModelResolver
import io.swagger.v3.core.util.Json
import io.swagger.v3.oas.models.Components
import io.swagger.v3.oas.models.SpecVersion
import io.swagger.v3.oas.models.media.Schema
import java.math.BigDecimal
import kotlin.reflect.KClass
import kotlin.reflect.KType
import kotlin.reflect.KTypeParameter
import kotlin.reflect.full.memberProperties
import kotlin.reflect.jvm.javaField
import kotlin.reflect.jvm.javaGetter

/**
 * Corrects the schemas swagger-core gives Kotlin's unsigned integers and `Byte`, which it documents as the JVM
 * types they compile to, whereas Jackson writes them all as numbers in their own range: a `UInt` as an `int32`,
 * which `4000000000` doesn't fit, and a `UByte` or `Byte` as a base64 string. Each becomes an integer in the
 * format the OpenAPI format registry gives it, with its range as `minimum` and `maximum`.
 *
 * A schema is corrected only while it's still the one swagger-core gives the JVM type, so one an annotation
 * sets, such as `@Schema(type = "string")`, is kept.
 */
internal object KotlinIntegerSchemas {

    /**
     * Resolves [type] as swagger-core's next converters do, correcting what they can't see:
     * - an unsigned integer itself, which springdoc's Kotlin converter, when it runs first, documents as the
     *   `Int` it wraps before this one sees it;
     * - the properties of a Kotlin class, whose getters return the JVM type, such as `int` for a `UInt`.
     */
    fun resolve(type: AnnotatedType, context: ModelConverterContext, chain: Iterator<ModelConverter>): Schema<*>? {
        if (!chain.hasNext()) return null
        val javaType = type.type?.let { Json.mapper().constructType(it) }
            ?: return chain.next().resolve(type, context, chain)
        val unsigned = KotlinInteger.of(javaType.rawClass)?.takeIf { it.isUnsigned }
        if (unsigned != null) {
            // As springdoc's Kotlin converter does, but keeping the type's range
            val jvmType = AnnotatedType(unsigned.jvmType)
                .ctxAnnotations(type.ctxAnnotations)
                .jsonViewAnnotation(type.jsonViewAnnotation)
                .resolveAsRef(false)
            return chain.next().resolve(jvmType, context, chain)?.also { unsigned.document(it) }
        }
        return chain.next().resolve(type, context, chain)?.also { documentProperties(javaType, it, context) }
    }

    /**
     * Corrects [schema], which swagger-core resolved from the JVM type [kType] compiles to, where [kType] is
     * an unsigned integer or `Byte`, or a collection, array or map of one. A type parameter is looked up with
     * [typeArgument], which gives the type it stands for.
     */
    fun document(schema: Schema<*>, kType: KType, typeArgument: (KTypeParameter) -> JavaType? = { null }) {
        val classifier = kType.classifier
        if (classifier is KTypeParameter) {
            typeArgument(classifier)?.let { document(schema, it) }
            return
        }
        val kClass = classifier as? KClass<*> ?: return
        KotlinInteger.entries.find { it.kClass == kClass }?.let { return it.document(schema) }
        val (element, elementType) = when {
            kClass.java.isArray || Iterable::class.java.isAssignableFrom(kClass.java) ->
                schema.items to kType.arguments.firstOrNull()?.type
            Map::class.java.isAssignableFrom(kClass.java) ->
                schema.additionalProperties as? Schema<*> to kType.arguments.getOrNull(1)?.type
            else -> return
        }
        if (element != null && elementType != null) document(element, elementType, typeArgument)
    }

    /**
     * Corrects [schema], which swagger-core resolved from [javaType], the type a Kotlin class's type parameter
     * stands for, in which unsigned integers are boxed as themselves: `kotlin.UInt`, not `int`.
     */
    private fun document(schema: Schema<*>, javaType: JavaType) {
        KotlinInteger.of(javaType.rawClass)?.let { return it.document(schema) }
        val element = when {
            javaType.isMapLikeType -> schema.additionalProperties as? Schema<*>
            javaType.isContainerType -> schema.items
            else -> null
        }
        if (element != null) document(element, javaType.contentType)
    }

    /**
     * Corrects the properties of [resolved], the schema of [javaType], if it's a Kotlin class. Properties are
     * matched by the names swagger-core gave them, which come from the same Jackson introspection, so a
     * property renamed with `@JsonProperty` is matched too.
     */
    private fun documentProperties(javaType: JavaType, resolved: Schema<*>, context: ModelConverterContext) {
        val rawClass = javaType.rawClass
        if (rawClass.getAnnotation(Metadata::class.java)?.kind != KOTLIN_CLASS) return
        val model = resolved.`$ref`
            ?.let { context.definedModels[it.removePrefix(Components.COMPONENTS_SCHEMAS_REF)] }
            ?: resolved
        val schemas = model.properties
        if (schemas.isNullOrEmpty()) return
        val kotlinProperties = rawClass.kotlin.memberProperties
        // What the class's own type parameters stand for, such as UInt in Page<UInt>
        val typeParameters = rawClass.kotlin.typeParameters
        val typeArgument = { parameter: KTypeParameter ->
            if (parameter in typeParameters) javaType.bindings.findBoundType(parameter.name) else null
        }
        val mapper = context.converters.asSequence().filterIsInstance<ModelResolver>().firstOrNull()?.objectMapper()
            ?: Json.mapper()
        mapper.serializationConfig.introspect(mapper.constructType(rawClass)).findProperties().forEach { property ->
            val schema = schemas[property.name] ?: return@forEach
            val getter = property.getter?.annotated
            val field = property.field?.annotated
            val kotlinProperty = kotlinProperties.find {
                (getter != null && it.javaGetter == getter) || (field != null && it.javaField == field)
            }
            kotlinProperty?.let { document(schema, it.returnType, typeArgument) }
        }
    }

    /** [Metadata.kind] of a class, rather than a file facade or a synthetic class. */
    private const val KOTLIN_CLASS = 1
}

/**
 * A Kotlin integer type, which swagger-core documents as [jvmSchemaType] in [jvmFormat], as it does the JVM type
 * the Kotlin type compiles to, and which is documented instead as an integer in [format], from [minimum] to
 * [maximum].
 */
private enum class KotlinInteger(
    val kClass: KClass<*>,
    val jvmSchemaType: String,
    val jvmFormat: String,
    val format: String,
    minimum: Any,
    maximum: Any,
) {
    BYTE(Byte::class, "string", "byte", "int8", Byte.MIN_VALUE, Byte.MAX_VALUE),
    UBYTE(UByte::class, "string", "byte", "uint8", UByte.MIN_VALUE, UByte.MAX_VALUE),
    USHORT(UShort::class, "integer", "int32", "uint16", UShort.MIN_VALUE, UShort.MAX_VALUE),
    UINT(UInt::class, "integer", "int32", "uint32", UInt.MIN_VALUE, UInt.MAX_VALUE),
    ULONG(ULong::class, "integer", "int64", "uint64", ULong.MIN_VALUE, ULong.MAX_VALUE);

    private val minimum = BigDecimal(minimum.toString())
    private val maximum = BigDecimal(maximum.toString())

    companion object {
        /** The type whose JVM class, boxed, is [jvmClass]. */
        fun of(jvmClass: Class<*>): KotlinInteger? = entries.find { it.kClass.javaObjectType == jvmClass }
    }

    /** Whether it's one of the unsigned value classes, rather than `Byte`, which Java has too. */
    val isUnsigned: Boolean get() = this != BYTE

    /** The JVM primitive the type compiles to. */
    val jvmType: Class<*>
        get() = when (this) {
            BYTE, UBYTE -> Byte::class
            USHORT -> Short::class
            UINT -> Int::class
            ULONG -> Long::class
        }.javaPrimitiveType!!

    /** Documents [schema] as this type, unless something other than swagger-core set its type or format. */
    fun document(schema: Schema<*>) {
        val current = schema.typeName() to schema.format
        if (current != (jvmSchemaType to jvmFormat) && current != (INTEGER to format)) return
        schema.typeName(INTEGER)
        schema.format = format
        schema.minimum = minimum
        schema.maximum = maximum
    }
}

private const val INTEGER = "integer"

/** The schema's type: OpenAPI 3.1 schemas list theirs in `types`, which swagger-core writes as `type`. */
private fun Schema<*>.typeName(): String? =
    if (specVersion == SpecVersion.V31) types?.singleOrNull() ?: type else type

private fun Schema<*>.typeName(name: String) {
    if (specVersion == SpecVersion.V31) {
        types = linkedSetOf(name)
        // swagger-core's 3.1 schemas may also have it in `type`
        if (type != null) type = name
    } else {
        type = name
    }
}
