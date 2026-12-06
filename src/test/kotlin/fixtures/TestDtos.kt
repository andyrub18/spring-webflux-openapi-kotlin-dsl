package io.github.andyrub18.openapi.fixtures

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
