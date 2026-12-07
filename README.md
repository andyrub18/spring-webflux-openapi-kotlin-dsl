# Spring WebFlux OpenAPI Kotlin DSL

A Kotlin DSL for documenting Spring WebFlux functional endpoints with
[springdoc-openapi](https://springdoc.org). Instead of stacking `@RouterOperation`, `@Operation`,
`@ApiResponse`, `@Content` and `@Schema` annotations on a router bean, you describe each route where you
declare it, and define request and response bodies once to reuse them across routes.

> **Pre-release.** Nothing is published yet, and the API will change before 0.1.0. See
> [Status](#status).

With annotations, one functional endpoint looks like this:

```kotlin
@Bean
@RouterOperations(
    RouterOperation(
        path = "/api/orders", method = [RequestMethod.POST],
        beanClass = OrderHandler::class, beanMethod = "create",
        operation = Operation(
            operationId = "createOrder", summary = "Create an order", tags = ["Orders"],
            requestBody = RequestBody(
                required = true,
                content = [Content(
                    mediaType = "application/json",
                    schema = Schema(implementation = CreateOrder::class),
                    examples = [ExampleObject(name = "default", value = """{"item":"book","quantity":1}""")],
                )],
            ),
            responses = [
                ApiResponse(
                    responseCode = "201", description = "Created",
                    content = [Content(mediaType = "application/json", schema = Schema(implementation = Order::class))],
                ),
                ApiResponse(responseCode = "400", description = "Invalid input"),
            ],
        ),
    ),
)
fun orderRoutes(handler: OrderHandler) = router {
    POST("/api/orders", handler::create)
}
```

With the DSL:

```kotlin
val createOrderBody = body<CreateOrder> {
    example("default") { value = CreateOrder(item = "book", quantity = 1) }
}
val orderBody = body<Order>()

@Bean
fun orderRoutes(handler: OrderHandler) = router {
    POST("/api/orders", handler::create)
    documents {
        operationId = "createOrder"
        summary = "Create an order"
        tags = listOf("Orders")
        requestBody(createOrderBody)
        response(HttpStatus.CREATED, orderBody, "Created")
        response(HttpStatus.BAD_REQUEST) { description = "Invalid input" }
    }
}
```

`router { }` is Spring's own, and `documents { }` describes the route declared just before it. The example
is a real `CreateOrder`, checked by the compiler, not a JSON string, and `createOrderBody` can be reused by
every route that accepts the same body.

## Status

What works: the DSL, and routes documented in Spring's `router { }` and `coRouter { }`, nests and
predicates included, in `/v3/api-docs` and the documents of springdoc's [groups](#groups) with their
operation ID, summary, description, tags, parameters, security requirements, responses with their headers,
request and response bodies with their schemas, and named examples.

Not supported yet:

- `mutualTLS` security schemes, and optional security, which lets a route be called with or without
  credentials.

## Requirements

- Java 21 or later
- Kotlin 2.2 or later, as Spring Boot 4.0 manages
- Spring WebFlux 7 (provided by your application; built against Spring Framework 7.0.5)
- springdoc-openapi 3, which means Spring Boot 4 (provided by your application; built against 3.0.1)
- Jackson 3 (provided by your application: Spring Boot 4's WebFlux starter brings it; built against 3.0.3)

`kotlin-reflect` comes in as a dependency.

Add Jackson's two Kotlin modules, as shown below; Spring Boot 4 manages their versions.

Jackson 3's, `tools.jackson.module:jackson-module-kotlin`, is for examples of Kotlin types. The library
writes examples with your application's `JsonMapper`, to which Spring Boot adds the Jackson modules on the
classpath, unless you set `spring.jackson.find-and-add-modules=false`. With the Kotlin module, an unsigned
integer such as `5u` is written as `5`, and a value class as the value it wraps. Without it, your examples
come out wrong, as your responses would: `5u` as `{}`, and a `UInt` property under a mangled name such as
`count-pVg5ArA`.

Jackson 2's, `com.fasterxml.jackson.module:jackson-module-kotlin`, is for springdoc to mark non-null
properties as required. springdoc builds schemas with swagger-core, which runs on Jackson 2, and registers
that module only when it's on the classpath. With it, non-null properties are required, including those
with a default value, and nullable ones aren't. Without it, no property is required, and a `UInt` property
is listed under a mangled name such as `count-pVg5ArA`, in your controllers' schemas as in the bodies you
document with this library.

## Installation

The library isn't on Maven Central yet. To try it, install it into your local Maven repository from a
clone of this repository:

```shell
./gradlew publishToMavenLocal
```

Then, in your application's `build.gradle.kts`:

```kotlin
repositories {
    mavenLocal()
    mavenCentral()
}

dependencies {
    implementation("io.github.andyrub18:spring-webflux-openapi-kotlin-dsl:0.1.0")
    implementation("org.springdoc:springdoc-openapi-starter-webflux-ui:3.0.1")
    // Jackson 3's Kotlin module, for Kotlin types in your JSON and in examples: see Requirements
    implementation("tools.jackson.module:jackson-module-kotlin")
    // Jackson 2's, so that springdoc marks non-null properties as required: see Requirements
    runtimeOnly("com.fasterxml.jackson.module:jackson-module-kotlin")
}
```

## Usage

### The bridge bean

There's no bean to register. With the library on the classpath, Spring Boot's auto-configuration adds
`OpenApiBridge`, which puts your documented routes, with the schemas and examples of their bodies, in the
document springdoc serves. It does so in a reactive web application in which springdoc is on, so not when
`springdoc.api-docs.enabled` is `false`. It writes example values with your application's Jackson 3
`JsonMapper`, the one Spring Boot creates, so that examples are written as your responses are: same
property names, date format and Kotlin types.

To set what applies to the whole document, such as the [security](#security) every operation needs,
declare the bean yourself, and the auto-configuration backs off:

```kotlin
@Configuration
class OpenApiConfig {
    @Bean
    fun openApiBridge(mapper: JsonMapper): OpenApiBridge = OpenApiFactory.bridge(mapper) {
        security(bearer)
    }
}
```

Pass it your application's `JsonMapper`, and declare its type as `OpenApiBridge`, as above, rather than
`OpenApiCustomizer`: springdoc registers it as the model converter described below only if its declared
type says it is one. To turn the auto-configuration off, exclude
`io.github.andyrub18.openapi.autoconfigure.OpenApiDslAutoConfiguration`.

Kotlin's unsigned integers and `Byte` are documented as the numbers Jackson writes. swagger-core would
document them as the JVM types they compile to: a `UInt` as an `int32`, which `4000000000` doesn't fit, and
a `UByte` or `Byte` as a base64 string. Instead:

| Kotlin type | Schema |
| --- | --- |
| `UByte` | `integer` in the `uint8` format, `minimum` 0, `maximum` 255 |
| `UShort` | `integer` in the `uint16` format, `minimum` 0, `maximum` 65535 |
| `UInt` | `integer` in the `uint32` format, `minimum` 0, `maximum` 4294967295 |
| `ULong` | `integer` in the `uint64` format, `minimum` 0, `maximum` 18446744073709551615 |
| `Byte` | `integer` in the `int8` format, `minimum` -128, `maximum` 127 |

This applies to the bodies, parameters and headers you document, including nullable types and lists and
maps of them, and to the properties of every class springdoc documents, your controllers' too. The formats
are those of the [OpenAPI format registry](https://spec.openapis.org/registry/format/), and `minimum` and
`maximum` give the range to tools that don't know them. A property whose schema an annotation sets, such
as `@Schema(type = "string")`, keeps it. The bridge does this as a swagger-core model converter, which
springdoc registers with its own.

### Document routes

In Spring's `router { }` or `coRouter { }`, call `documents { }` on the line after a route:

```kotlin
import io.github.andyrub18.openapi.webflux.documents
import org.springframework.web.reactive.function.server.coRouter

@Bean
fun orderRoutes(handler: OrderHandler) = coRouter {
    "/api/orders".nest {
        GET("/{id}", handler::get)
        documents {
            operationId = "getOrder"
            summary = "Get an order"
            description = "Returns the order, or 404 if there is none with this id."
            tags = listOf("Orders")
            response(HttpStatus.OK, orderBody)
            response(HttpStatus.NOT_FOUND) { description = "No such order" }
        }
        DELETE("/{id}", handler::delete)
        documents { operationId = "deleteOrder" }
    }
}
```

`documents { }` applies to the route declared just before it, as Spring's `withAttribute` does: it stores
the description on the route, as a route attribute. Everything in Spring's DSL works around it: `nest`,
predicates such as `accept(...)`, `HEAD`, `OPTIONS`, `method(...)` and filters. A route in a nest is listed
under its full path, `/api/orders/{id}` above, and a route declared with `or`, such as
`(GET("/a") or POST("/b"))`, under each of its methods and paths. Routes without `documents { }` aren't
listed.

A `documents { }` that can't apply to a route stops the application from starting:

- before any route, or a second one after the same route, when the router is built;
- after a `nest { }` block or `resources(...)` instead of a route, after a route that matches every path
  or every HTTP method, or after a route whose method OpenAPI has no operation for, such as
  `HttpMethod.valueOf("QUERY")`, when the library checks the routes once your beans are created.

The document lists the routes of your `RouterFunction` beans, in the order Spring matches them, which
within a router is the order you declare them. A path variable with a pattern, such as
`{id:\d+}`, or a catch-all such as `{*path}`, appears as `{id}` or `{path}`. If springdoc already
documents a route, from its own annotations, what you write in `documents { }` is applied on top.

### Parameters

Every variable in a documented route's path, nest prefixes included, is listed as a required string path
parameter, as OpenAPI requires, without your declaring it. Declare a parameter to give it a type, a
description or an example:

```kotlin
GET("/{id}", handler::get)
documents {
    pathParameter<Long>("id") {
        description = "The order's id"
        example = 42
    }
    queryParameter<Boolean?>("withLines") { description = "Include the order's lines" }
    headerParameter<UUID>("X-Request-Id")
    cookieParameter<String?>("session")
    response(HttpStatus.OK, orderBody)
}
```

- The type becomes the parameter's schema, resolved by springdoc as body types are: `Long` is an integer,
  `UUID` a string in the `uuid` format, an enum a string with its values, `List<Status>` an array.
- A parameter is required unless its type is nullable: `withLines` and `session` above are optional. Path
  parameters are always required, so `pathParameter<Long?>` doesn't compile.
- The example has the parameter's type, and your mapper writes it, as it does body examples.
- A parameter is unique by name and location, header names ignoring case: declaring one twice in an
  operation fails when the router is built. So does a header parameter named `Accept`, `Content-Type` or
  `Authorization`, which OpenAPI ignores: describe `Authorization` with a [security scheme](#security).
- A `pathParameter` whose name isn't a variable of the route's path stops the application from starting.
- Path parameters come first, in the path's order, then the others in the order you declare them. If
  springdoc already documents the route, its parameters are kept, unless you declare one with the same name
  and location.

### Request bodies

Pass a reusable body, optionally with a description and whether it's required (it is by default):

```kotlin
requestBody(createOrderBody, description = "The order to create", required = true)
```

Or describe the body in place:

```kotlin
requestBody {
    description = "The order to create"
    json<CreateOrder> {
        example("default") { value = CreateOrder(item = "book", quantity = 1) }
    }
}
```

In the block, `content(body)` adds a body defined with `body<T> { }`, of any media type, as in a response's
block.

### Responses

The status is an `HttpStatus` or an `Int`. Give a body and a description directly, or use a block:

```kotlin
response(HttpStatus.OK, orderBody, "The order")
response(404) { description = "No such order" }
response(HttpStatus.OK) {
    description = "The order"
    content(orderBody)
}
```

A response without a description gets the one springdoc gives controller responses: the status's reason
phrase, such as `Not Found` for 404, or `default response` for a code without one. An operation without
any response gets `200` with the description `OK`, since OpenAPI requires at least one.

A response lists the headers it sends with `header<T>`, in its block:

```kotlin
response(HttpStatus.CREATED) {
    description = "Created"
    content(orderBody)
    header<URI>("Location") {
        description = "The new order's URL"
        example = URI("https://api.example.com/orders/42")
    }
    header<Int?>("X-Rate-Limit-Remaining")
}
```

- As with parameters, the type becomes the header's schema, and the example has the header's type.
- A header is required, meaning the response always sends it, unless its type is nullable:
  `X-Rate-Limit-Remaining` above is optional.
- A header is unique in its response, ignoring case: declaring one twice fails when the router is built. So
  does a header named `Content-Type`, which OpenAPI ignores, since the media type comes from the content.
- The one-line `response(status, body, description)` has no headers: use the block, with `content(body)`.

### Security

Define each security scheme once, then say in `documents { }` which ones a route requires:

```kotlin
val bearer = bearerScheme { bearerFormat = "JWT" }
val apiKey = apiKeyScheme(ApiKeyLocation.HEADER, "X-API-Key")
val oauth = oauth2Scheme {
    authorizationCode(
        authorizationUrl = "https://auth.example.com/authorize",
        tokenUrl = "https://auth.example.com/token",
    ) {
        scope("orders:read", "Read orders")
        scope("orders:write", "Create and change orders")
    }
}

GET("/{id}", handler::get)
documents {
    security(oauth.withScopes("orders:read"))  // OAuth2, with this scope
    security(apiKey, bearer)                   // or both the API key and a token
    response(HttpStatus.OK, orderBody)
}
GET("/{id}/status", handler::status)
documents { noSecurity() }
```

- The schemes are `bearerScheme`, `basicScheme`, `apiKeyScheme`, `oauth2Scheme`, with the flows
  `authorizationCode`, `clientCredentials`, `password` and `implicit`, and `openIdConnectScheme`. Each has a
  `description`, and an optional `name`, its key under `components/securitySchemes`, which Swagger UI shows:
  `bearerAuth`, `basicAuth`, `apiKeyAuth`, `oauth2` or `openIdConnect` unless you give another.
- Each `security(...)` call is one way to meet the route's security, and any one of them is enough. The
  schemes in one call are all required together.
- `withScopes(...)`, on OAuth2 and OpenID Connect schemes only, gives the scopes the route needs. A scope
  that none of an OAuth2 scheme's flows define, such as `oauth.withScopes("orders:reed")`, fails at once.
- `noSecurity()` marks a route that needs nothing. It's written as `"security": []`, which overrides the
  document's default.
- A route that calls neither keeps the security springdoc already has for it, if any. Otherwise the
  document's default applies to it.
- A route that calls both, or declares the same requirement twice, fails when the router is built.

To require a scheme on every operation that doesn't declare its own, your controllers' included, declare
the [bridge bean](#the-bridge-bean) yourself, with a default:

```kotlin
@Bean
fun openApiBridge(mapper: JsonMapper): OpenApiBridge = OpenApiFactory.bridge(mapper) {
    security(bearer)
}
```

The default is added to the document's top-level `security`, after any requirement your `OpenAPI` bean or
springdoc's properties declare.

The document's `components/securitySchemes` holds each scheme a route or the default uses, under its name.
If it already has a scheme under that name, from `@SecurityScheme` or your `OpenAPI` bean, that one is
kept. Two different schemes with the same name stop the application from starting.

The library documents what a route requires. It doesn't read or check your Spring Security configuration.

### Reusing bodies, examples, responses and operations

`body<T> { }` defines a body once, for a request or a response: its type, which becomes the schema, its
media type (`application/json` unless you set `mediaType`) and any number of named examples. Without
examples, `body<Order>()` is enough.

```kotlin
val orderBody = body<Order> {
    example("paid") {
        summary = "A paid order"
        value = Order(id = 1, item = "book", status = OrderStatus.PAID)
    }
    example("cancelled") {
        value = Order(id = 2, item = "pen", status = OrderStatus.CANCELLED)
    }
}
```

An example's `value` has the body's type, so the compiler rejects an example that doesn't match the
schema: in `orderBody`, `value = CreateOrder(item = "book", quantity = 1)` doesn't compile. A subtype is
fine, such as one case of a sealed type, and a `List<Order>` body takes a list of orders. An example
without a `value`, only a summary, has none in the document.

The body's type becomes its schema the way springdoc builds the schemas of controller methods, in the
OpenAPI version springdoc serves (3.1 unless you set `springdoc.api-docs.version`):

- a class is a `$ref` to its schema under `components/schemas`, which also gets the schemas of the classes
  its properties use;
- `List<Order>` is an array of `Order`, and `Map<String, Order>` an object whose values are `Order`;
- `String`, numbers and other built-in types are written inline;
- a generic class gets swagger-core's name for it: `Page<Order>` becomes `PageOrder`.

An example's name must be unique within its body; a second `example("paid")` in the same block fails
when the body is defined. Operations list each example under the name you gave it. The document holds an
example once under `components/examples`, however many operations use it, and only if a documented route
uses it. Examples on different bodies may share a name: each keeps its own value, the second being stored
as `paid_2` under `components/examples`.

The parameter functions, `response(...)` and `operation { }` also work outside a route, so shared
parameters, responses and whole operations can be defined once, and `responseHeader<T>` defines a header
to share between responses. Inside `documents { }`, the functions of the same names add to the operation
instead, so pass shared ones with `parameters(...)`, `response(...)` and, in a response's block,
`headers(...)`:

```kotlin
val orderId = pathParameter<Long>("id") { description = "The order's id" }
val rateLimit = responseHeader<Int>("X-Rate-Limit-Remaining") { description = "Requests left this hour" }
val notFound = response(HttpStatus.NOT_FOUND) {
    description = "No such order"
    headers(rateLimit)
}

val getOrder = operation {
    summary = "Get an order"
    parameters(orderId)
    response(HttpStatus.OK, orderBody)
    response(notFound)
}

coRouter {
    GET("/api/orders/{id}", handler::get)
    documents(getOrder)
}
```

### Groups

Documented routes appear in the documents of springdoc's `GroupedOpenApi` groups, whether you declare the
groups as beans or with the `springdoc.group-configs` properties:

```kotlin
@Bean
fun ordersGroup(): GroupedOpenApi = GroupedOpenApi.builder().group("orders").pathsToMatch("/orders/**").build()
```

Each group lists the documented routes it selects, as springdoc selects controllers:

- by path, with `pathsToMatch` and `pathsToExclude`, matched against the path the document lists:
  `/orders/{id}` for a route declared as `/orders/{id:\d+}`;
- by package, with `packagesToScan` and `packagesToExclude`, matched against the package of the class that
  declares the route's router bean: the class of its `@Bean` method, or the bean's own class if it's a
  component. A package includes the packages inside it. The routes of a router bean registered in code,
  such as with a `BeanRegistrar`, are listed whichever packages a group selects;
- by media type, with `producesToMatch` and `consumesToMatch`, matched against the media types the route's
  `accept(...)` and `contentType(...)` predicates list, or else those of its nests. As in springdoc, a
  route is selected only if its media types are exactly the group's: one with
  `accept(APPLICATION_JSON, APPLICATION_XML)` isn't selected by `producesToMatch("application/json")`.

```kotlin
GET("/exports", accept(MediaType.APPLICATION_JSON)) { ... }
documents { ... } // in a group with producesToMatch("application/json")
```

A group that sets `headersToMatch` lists no documented route. springdoc lists none of its own functional
routes there either, since Spring doesn't say which headers a route's predicates require.

As in springdoc, the properties that select routes for the whole application apply to the default document
too, and each one you set replaces what a group sets: `springdoc.paths-to-match`,
`springdoc.paths-to-exclude`, `springdoc.packages-to-scan`, `springdoc.packages-to-exclude`,
`springdoc.produces-to-match`, `springdoc.consumes-to-match` and `springdoc.headers-to-match`.

Each group's document gets the [default security](#security) of your bridge bean.

The auto-configuration adds the bridge to each group: if you exclude it, documented routes appear in the
default document only.

## Changes and upgrading

[CHANGELOG.md](CHANGELOG.md) lists what changed in each version and, for each, what to check when you
upgrade.

## Contributing

Building, testing and the rules the code relies on are in [CONTRIBUTING.md](CONTRIBUTING.md). Bugs and
ideas go in [GitHub issues](https://github.com/andyrub18/spring-webflux-openapi-kotlin-dsl/issues).

## License

Licensed under the [Apache License, Version 2.0](LICENSE).
