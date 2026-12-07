# Changelog

Notable changes to this library, newest first. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and versions follow
[Semantic Versioning](https://semver.org/). Before 1.0, a minor version may include breaking changes;
they are listed under **Changed**.

## [Unreleased]

Nothing has been released yet; the first version will be 0.1.0. These are the changes for anyone who
installed a build from this repository.

### Added

- springdoc's `GroupedOpenApi` groups list documented routes, whether declared as beans or with the
  `springdoc.group-configs` properties: those whose path a group matches, those whose router bean is
  declared in a package it scans, and those whose `accept(...)` and `contentType(...)` predicates list the
  media types it selects. springdoc's properties that select routes, such as `springdoc.paths-to-match`,
  select those of the default document too. The auto-configuration adds the bridge to each group, the
  application's own bridge included.
- Spring Boot auto-configuration, `OpenApiDslAutoConfiguration`: it registers `OpenApiBridge` with the
  application's `JsonMapper`, in a reactive web application with springdoc on, so applications no longer
  declare a bean. Declare it yourself with `OpenApiFactory.bridge(mapper) { }` to set what applies to the
  whole document, and the auto-configuration backs off.
- Kotlin's unsigned integers and `Byte` are documented as integers in their own range, in the `uint8`,
  `uint16`, `uint32`, `uint64` and `int8` formats, instead of as the JVM types they compile to: an `int32`
  for a `UInt`, a base64 string for a `UByte` or `Byte`. `OpenApiBridge` does this as a swagger-core
  `ModelConverter`, which springdoc registers, so it applies to your controllers' classes too. Declare the
  bean's type as `OpenApiBridge`.
- Response headers: `header<T>(name) { }` in a response's block, or `responseHeader<T>` at top level to
  share them with `headers(...)`. The type becomes the schema, a nullable type makes the header optional,
  and the example has the header's type.
- Security requirements. Schemes are defined once with `bearerScheme`, `basicScheme`, `apiKeyScheme`,
  `oauth2Scheme` and `openIdConnectScheme`. A route requires them in `documents { }` with `security(...)`,
  OAuth2 and OpenID Connect ones with `withScopes(...)`, or needs none with `noSecurity()`. A default for
  the whole document goes in `OpenApiFactory.bridge(mapper) { security(...) }`. The schemes in use are
  added to `components/securitySchemes`.
- Parameters: `pathParameter<T>`, `queryParameter<T>`, `headerParameter<T>` and `cookieParameter<T>`, in
  `documents { }`, or at top level to share them with `parameters(...)`. The type becomes the schema, a
  nullable type makes the parameter optional, and the example has the parameter's type. Every variable in a
  documented route's path is listed as a path parameter, declared or not.
- Documented routes can use all of Spring's router DSL: `nest`, request predicates such as `accept(...)`,
  `HEAD`, `OPTIONS`, `method(...)` and filters. A route in a nest is listed under its full path.

### Changed

- The library no longer brings Jackson 3 or its Kotlin module, which Spring Boot then added to the
  application's own mapper: the application provides them, as it does Spring and springdoc. Add
  `tools.jackson.module:jackson-module-kotlin` if your application doesn't have it, so that examples of
  Kotlin types such as `UInt` and value classes are written correctly.
- `OpenApiFactory.bridge(mapper)` requires the mapper: pass your application's `JsonMapper`.
- In `requestBody { }`, `addContent(body)` is renamed `content(body)`, as in a response's block.
- Only the DSL creates specs: the constructors and `copy()` of `OperationSpec`, `ParameterSpec`,
  `HeaderSpec`, `RequestBodySpec`, `ResponseSpec`, `MediaTypeSpec`, `ExampleSpec`, and the security
  scheme and requirement classes are internal, so the DSL's checks always apply. Build specs with
  `operation { }`, `body<T> { }` and the other DSL functions.
- `OpenApiBridge` is created with `OpenApiFactory.bridge(mapper)` only; its constructor is internal.
  `RouterOperationBridge`, `MappingUtils`, the builders' `build()` functions and the constructors of
  `OperationDsl` and `RequestBodyDsl` are internal too: they were public by accident.
- `requestExample<T> { }` and `responseExample<T> { }` are replaced by `body<T> { }`, since both built the
  same thing, a body with its examples, for a request or a response alike. Its block is optional:
  `body<Order>()`.
- An example's `value` has the body's type, `T?` instead of `Any?`, so the compiler rejects an example
  that doesn't match the body's schema. `ExampleBuilder` gets the body's type as a type parameter.
- Routes are documented in Spring's own `router { }` and `coRouter { }`: call `documents { }` on the line
  after the route instead of `GET(...) documents { }`, and `documents(spec)` instead of
  `GET(...).documents(spec)`. Import Spring's `router` or `coRouter` and
  `io.github.andyrub18.openapi.webflux.documents`. The library's `router`, `coRouter`,
  `DocumentedRouterDsl`, `DocumentedCoRouterDsl`, `RouteHandle`, `RouteDocStore` and `RouteKey` are
  removed.
- The document lists the documented routes of the application's `RouterFunction` beans, instead of every
  route documented anywhere in the JVM.
- A `documents { }` that doesn't follow a route, or a second one for the same route, fails the
  application's startup.
- Applications register one bean, `OpenApiFactory.bridge(mapper)`, which now adds examples too.
  `SchemaRegistrar`, `OpenApiFactory.schemaRegistrar()` and `ExampleRegistry` are removed: delete the
  `schemaRegistrar` bean.
- Examples are collected from the documented routes when the document is built. An example no route uses
  is no longer in the document, and examples with the same name on different bodies each keep their own
  value instead of overwriting each other.
- Two examples with the same name in one body fail with `IllegalArgumentException` when the body is
  defined.

[Unreleased]: https://github.com/andyrub18/spring-webflux-openapi-kotlin-dsl/commits/main
