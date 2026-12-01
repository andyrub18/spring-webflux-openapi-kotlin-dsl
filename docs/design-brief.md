# Project Briefing: Kotlin DSL Library for Spring WebFlux OpenAPI Documentation

## Context

This is a greenfield library project. The goal is to create a **Kotlin-idiomatic DSL library** that makes documenting **Spring WebFlux functional endpoints** with **SpringDoc OpenAPI** less verbose and more reusable.

## Problem Statement

When documenting Spring WebFlux functional endpoints (router functions) with SpringDoc OpenAPI (`springdoc-openapi`), the annotations approach is:

- Extremely verbose (e.g., `@Operation`, `@ApiResponse`, `@Content`, `@Schema`, `@RequestBody`, etc.)
- Not reusable — request/response example objects must be repeated across endpoints
- Not idiomatic Kotlin — no DSL, no type-safe builders, no object reuse

## Goal

Build a **Kotlin library** (publishable to Maven Central / GitHub Packages) that provides:

1. **A Kotlin DSL** to describe OpenAPI operations for WebFlux router endpoints in a clean, readable way
2. **Reusable building blocks** — define request/response body schemas and examples once, reference them everywhere
3. **A dependency on `springdoc-openapi-starter-webflux-ui`** (or equivalent) to integrate with the existing SpringDoc ecosystem
4. The DSL should produce the same OpenAPI metadata as the verbose annotation approach, but without the boilerplate

## Desired API (Rough Sketch)

```kotlin
// Define reusable response/request bodies
val myResponseExample = responseExample<MyResponseDto> {
    example("success") {
        value = MyResponseDto(id = 1, name = "Example")
        summary = "A successful response"
    }
}

val myRequestExample = requestExample<MyRequestDto> {
    example("default") {
        value = MyRequestDto(name = "Input")
    }
}

// Use in router documentation
val route = router {
    POST("/api/resource", handler::create) documents {
        operationId = "createResource"
        summary = "Create a new resource"
        tags = listOf("Resource")
        requestBody(myRequestExample)
        response(HttpStatus.OK, myResponseExample)
        response(HttpStatus.BAD_REQUEST) {
            description = "Invalid input"
        }
    }
}
```

## Technical Stack

- Language: Kotlin
- Build tool: Gradle with Kotlin DSL (**build.gradle.kts**)
- Framework target: Spring WebFlux (reactive, functional endpoints)
- OpenAPI integration: **springdoc-openapi-starter-webflux-ui** (Spring Boot 3.x compatible)
- Publishing target: Maven Central or GitHub Packages

## What Needs to Be Done

1. Set up the Gradle library project structure (no Spring Boot app, just a library)
2. Define the DSL interfaces and builders (type-safe, Kotlin-idiomatic)
3. Bridge the DSL output to SpringDoc's **RouterOperationCustomizer** or **OpenApiCustomizer** APIs
4. Handle schema registration and example object reuse
5. Write tests (ideally with a minimal Spring WebFlux test context)
6. Set up publishing configuration (Maven coordinates, POM metadata, signing)

## Starting Point

Please begin by:

1. Proposing the Gradle project structure
2. Designing the core DSL API surface (data classes, builders, extension functions)
3. Identifying the key SpringDoc extension points to hook into (**RouterOperationCustomizer, OpenApiCustomizer, GroupedOpenApi**, etc.)
