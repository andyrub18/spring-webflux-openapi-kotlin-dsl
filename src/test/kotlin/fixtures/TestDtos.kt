package io.github.andyrub18.openapi.fixtures

import com.fasterxml.jackson.annotation.JsonProperty
import io.swagger.v3.oas.annotations.media.Schema
import java.time.Instant

data class TestRequestDto(val name: String)
data class TestResponseDto(val id: Int, val name: String)

data class TestCustomerDto(val name: String)
data class TestLineDto(val item: String, val quantity: Int)
data class TestOrderDto(val id: Int, val customer: TestCustomerDto, val lines: List<TestLineDto>)

data class TestPageDto<T>(val items: List<T>, val total: Int)

data class TestEventDto(val eventName: String, val occurredAt: Instant)

enum class TestStatus { OPEN, PAID }

sealed interface TestShapeDto
data class TestCircleDto(val radius: Double) : TestShapeDto
data class TestSquareDto(val side: Double) : TestShapeDto

data class TestNoteDto(val text: String, val author: String?, val pinned: Boolean = false)

/** A Kotlin value class, which Jackson writes as the value it wraps when it has its Kotlin module. */
@JvmInline
value class TestOrderId(val value: Long)

/** Kotlin types Jackson needs its Kotlin module for: an unsigned integer and a value class. */
data class TestTotalDto(val orderId: TestOrderId, val cents: UInt)

/**
 * Kotlin integers that swagger-core documents as the JVM types they compile to, whereas Jackson writes them as
 * numbers in their own range: the unsigned ones, and Byte, which isn't base64. [count] is renamed in JSON.
 */
data class TestCountersDto(
    val small: UByte,
    val medium: UShort,
    val large: UInt,
    val huge: ULong,
    val optional: UInt?,
    val signed: Byte,
    val history: List<UInt>,
    val totals: Map<String, ULong>,
    @get:JsonProperty("renamed") val count: UInt,
    val plain: Int,
)

/** An unsigned integer whose schema an annotation sets. */
data class TestCodeDto(@get:Schema(type = "string") val code: UInt)

/** What a controller returns, rather than a documented route. */
data class TestQuotaDto(val remaining: UInt, val burst: UByte)
