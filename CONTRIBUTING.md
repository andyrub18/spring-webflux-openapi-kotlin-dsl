# Contributing

This guide covers building and testing the library, how it works inside, the rules the code relies
on, and how changes are made. For what the library does and how to use it, see the
[README](README.md).

## Setup

- **JDK**: Gradle runs on JDK 17 or later. The library compiles with a Java 21 toolchain, which Gradle
  downloads if you don't have one installed.
- **Proxy**: if your network needs one, put the `systemProp.http.*` and `systemProp.https.*` settings in
  `~/.gradle/gradle.properties`, never in this repository's `gradle.properties`.

## Commands

| Command | What it does |
| --- | --- |
| `./gradlew test` | Run all tests |
| `./gradlew test --tests 'io.github.andyrub18.openapi.dsl.OperationDslTest'` | Run one test class |
| `./gradlew build` | Compile, test, check the public API against `api/` and package |
| `./gradlew updateKotlinAbi` | Record the public API in `api/spring-webflux-openapi-kotlin-dsl.api` after changing it |
| `./gradlew publishToMavenLocal` | Install into `~/.m2` to try the library from another project |
| `./gradlew dokkaGeneratePublicationHtml` | Generate the API reference, which the javadoc jar holds, into `build/dokka/html` |

## Layout

| File | What's in it |
| --- | --- |
| `src/main/kotlin/dsl/OperationDsl.kt` | `operation { }` and the builder behind `documents { }`: the operation's fields, parameters, request body, responses and security requirements |
| `src/main/kotlin/dsl/RequestBodyDsl.kt` | The `requestBody { }` block and its `json<T> { }` |
| `src/main/kotlin/dsl/ResponseDsl.kt` | The `response(...) { }` block, with its headers, and top-level `response(...)` functions that build reusable responses |
| `src/main/kotlin/dsl/HeaderDsl.kt` | `responseHeader<T>`, which builds reusable response headers, and the builder behind `header<T> { }` in a response's block; captures the header's Kotlin type with `typeOf<T>()`, required unless nullable |
| `src/main/kotlin/dsl/ParameterDsl.kt` | `pathParameter<T>`, `queryParameter<T>`, `headerParameter<T>` and `cookieParameter<T>`, which build reusable parameters; captures the parameter's Kotlin type with `typeOf<T>()`, required unless nullable |
| `src/main/kotlin/dsl/BodyDsl.kt` | `body<T> { }`, which builds a request or response body, and its `example(name) { }`, whose `value` has the body's type; captures the body's Kotlin type with `typeOf<T>()` |
| `src/main/kotlin/dsl/SecurityDsl.kt` | `bearerScheme`, `basicScheme`, `apiKeyScheme`, `oauth2Scheme` and `openIdConnectScheme`, which build reusable security schemes, and the checks `security(...)` makes on a requirement |
| `src/main/kotlin/dsl/DocumentDsl.kt` | The block of `OpenApiFactory.bridge(mapper) { }`: what applies to the whole document, its default security |
| `src/main/kotlin/dsl/ApiDsl.kt` | The `@DslMarker` that keeps a nested block from calling the enclosing block's functions |
| `src/main/kotlin/model/` | The immutable specs the DSL produces: `OperationSpec`, `ParameterSpec`, `RequestBodySpec`, `ResponseSpec`, `HeaderSpec`, `MediaTypeSpec`, `ExampleSpec`, the security schemes (`SecuritySchemeSpec` and its subclasses), `SecurityRequirementSpec`, `DocumentSpec` |
| `src/main/kotlin/webflux/Documents.kt` | `documents { }` for Spring's `router { }` and `coRouter { }`: builds the route's `OperationSpec` and stores it on the route as a Spring route attribute |
| `src/main/kotlin/webflux/DocumentedRoutes.kt` | Reads the documented routes of a `RouterFunction` with Spring's visitors: each route's method, its full path through its nests, the media types its `accept(...)` and `contentType(...)` predicates list, and its `OperationSpec` |
| `src/main/kotlin/springdoc/OpenApiBridge.kt` | springdoc `OpenApiCustomizer`, registered by `OpenApiDslAutoConfiguration` unless the application declares its own: reads the application's router beans and writes each documented route the document selects into `paths`, on top of any operation springdoc already has for it, and adds the document's default security, in the default document and, through a customizer of its own for each, in the documents of `GroupedOpenApi` groups; checks at startup that each `documents { }` follows a route and that no two different security schemes have the same name. Also a swagger-core `ModelConverter`, which springdoc registers, that hands each type to `KotlinIntegerSchemas` |
| `src/main/kotlin/springdoc/RouteSelection.kt` | Which documented routes a document lists: springdoc's path, package and media type criteria, from the application's `springdoc.*` properties and a group's own, each property that is set replacing the group's, as in springdoc |
| `src/main/kotlin/springdoc/RouterBeans.kt` | Reads the application's router beans in the order Spring matches them, each with the package of the class that declares it, from its bean definition |
| `src/main/kotlin/springdoc/RouterOperationBridge.kt` | Converts specs into swagger-core model objects (`Operation`, `RequestBody`, `ApiResponse`, `Header`, `MediaType`), with the schemas of bodies, parameters and headers resolved by springdoc and examples added to `components/examples` |
| `src/main/kotlin/springdoc/KotlinIntegerSchemas.kt` | Documents Kotlin's unsigned integers and `Byte` as integers in their own range, rather than as the JVM types they compile to: a model converter step that corrects a Kotlin class's properties and an unsigned type itself, and the correction `RouterOperationBridge` applies to the types the DSL declares |
| `src/main/kotlin/springdoc/SecurityBridge.kt` | Converts security schemes and requirements into swagger-core's `SecurityScheme` and `SecurityRequirement`, adding the schemes in use to `components/securitySchemes` |
| `src/main/kotlin/springdoc/OpenApiFactory.kt` | Creates `OpenApiBridge`, with what its block sets for the whole document, for the auto-configuration and for applications that declare their own |
| `src/main/kotlin/autoconfigure/OpenApiDslAutoConfiguration.kt` | Spring Boot auto-configuration, listed in `src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`: registers `OpenApiBridge` with the application's `JsonMapper`, in a reactive web application with springdoc on, unless the application declares one, and `GroupedOpenApiCustomizers` |
| `src/main/kotlin/autoconfigure/GroupedOpenApiCustomizers.kt` | A `BeanPostProcessor` that adds a customizer from each bridge to each `GroupedOpenApi` group, just before springdoc's `MultipleOpenApiResource` builds the groups' documents from their customizers |
| `src/main/kotlin/internal/MappingUtils.kt` | Builds `$ref` strings to examples, turns Spring path patterns (`{id:\d+}`) into OpenAPI path templates (`{id}`), and lists a pattern's variables |
| `api/spring-webflux-openapi-kotlin-dsl.api` | The public API as the JVM sees it, which `./gradlew check` compares with the code |
| `src/test/kotlin/dsl/OperationDslTest.kt` | What each DSL function produces; no Spring needed |
| `src/test/kotlin/webflux/DocumentedRoutesTest.kt` | Which routes are read from a router, under which method and path, and how a misplaced `documents { }` fails; no Spring context needed |
| `src/test/kotlin/springdoc/OpenApiBridgeTest.kt` | What `OpenApiBridge` writes into an `OpenAPI` object; no Spring needed |
| `src/test/kotlin/springdoc/OpenApiJson.kt` | Helpers for reading a document's JSON: a body's schema, what a `$ref` points to, `$ref`s that point nowhere, path variables without a path parameter, and comparing JSON whatever the order of its fields |
| `src/test/kotlin/springdoc/OpenApiIntegrationTest.kt` | Starts an application wired as the README says, on Netty, and reads the `/v3/api-docs` springdoc serves; starts others without a bridge of their own for the auto-configuration, and one with groups, whose documents it reads at `/v3/api-docs/{group}` |
| `src/test/kotlin/fixtures/TestDtos.kt` | Request and response classes the tests use |
| `src/test/kotlin/fixtures/orders/`, `src/test/kotlin/fixtures/billing/` | Router configurations in packages of their own, for the groups that select routes by package |
| `src/test/kotlin/KotlinCompatibilityTest.kt` | That applications on Kotlin 2.2 can compile against the library: the metadata version of its classes, and the standard library the tests run on |

`RouterOperationBidgeTest` and `scalarIntegrationTest` are empty placeholders.

Source directories follow the package structure without the common root `io.github.andyrub18.openapi`,
as the Kotlin coding conventions recommend.

## How a documented route becomes OpenAPI

1. When Spring creates a router bean, Spring's own `router { }` or `coRouter { }` registers each route.
   `documents { }`, on the line after a route, runs its block right away, producing an immutable
   `OperationSpec`, and stores it on that route with Spring's `withAttributes`, which applies to the last
   route declared. Bodies built with `body<T> { }` and `json<T> { }` carry their Kotlin type and
   their examples.
2. Spring Boot's auto-configuration registers `OpenApiBridge`, with the application's `JsonMapper`, unless
   the application declares its own. Once the application's singletons are created, the bridge, a
   `SmartInitializingSingleton`, reads
   the routes, so that a `documents { }` that follows something other than a route, or declares a path
   parameter its route's path doesn't have, fails the startup, as do two different security schemes with
   the same name. If the application has `GroupedOpenApi` groups, the auto-configuration's
   `GroupedOpenApiCustomizers` adds to each group a customizer from each bridge, just before springdoc's
   `MultipleOpenApiResource` builds the groups' documents from their customizers.
3. springdoc builds the document when `/v3/api-docs` is first requested, then caches it. It lists no
   functional route of ours itself; at the end it runs the `OpenApiCustomizer` beans, among them this
   library's `OpenApiBridge`. A group's document, at `/v3/api-docs/{group}`, is built the same way, and
   runs the group's customizers, among them the bridge's for that group. The bridge adds the document's
   default security to the top-level `security`, after any requirement already there, then walks the
   application's `RouterFunction` beans with Spring's `RouterFunctions.Visitor`, as springdoc does for the
   functional routes it lists. Spring calls `attributes(...)` just before the route or nest they belong to,
   so each spec is matched to its route, whose method and path come from its `RequestPredicate` and those
   of its nests. Its Spring path pattern is converted into an OpenAPI path template, and the route is kept
   if the document's criteria select it: those of the application's `springdoc.*` properties and, in a
   group's document, the group's own, which select by path, by the package of the class that declares
   the router bean, and by the media types of the route's `accept(...)` and `contentType(...)`
   predicates. Each route kept is written into `paths`. If springdoc already has an operation for that
   method and path, the spec is applied on top of it.
   `RouterOperationBridge` turns the spec into an `Operation`:
   - Each body's schema comes from springdoc's `SpringDocAnnotationsUtils.extractSchema`, which also adds
     to `components` the schemas it refers to.
   - Kotlin's unsigned integers and `Byte` are corrected into integers in their own range: in a class's
     properties by the bridge, as one of the model converters `extractSchema` runs, and in the types the DSL
     declares by `RouterOperationBridge`, from their `KType`.
   - A response without a description gets springdoc's default, from
     `GenericResponseService.setDescription`: the status's reason phrase.
   - Each variable of the route's path gets a path parameter: the declared one, else the one springdoc
     already has, else a required string. They come first, in the path's order, then the parameters
     springdoc already has, then the other declared ones, each replacing one springdoc has with the same
     name and location. A parameter's schema comes from `extractSchema` too, and its example goes through
     the application's mapper.
   - A response's headers come before its content. Each header's schema comes from `extractSchema`, and
     its example goes through the application's mapper, as for parameters.
   - Each example is added to `components/examples` under its name, or `name_2`, `name_3`... if a
     different example already has that key; an equal example already there is reused. The media type
     lists it under its name, with a `$ref` to that key. Its value goes through the application's mapper
     (`convertValue`) into the plain maps, lists, strings and numbers of its JSON, which swagger-core
     writes as they are.
   - A route's `security(...)` or `noSecurity()` replaces the operation's security. Each scheme a
     requirement names, there or in the document's default, is added to `components/securitySchemes`
     under its name, unless the document already has a scheme under that name, which is kept.

## Rules the code relies on

- **Spring, Spring Boot, springdoc and Jackson 3 are provided by the application.** `spring-webflux`,
  `spring-boot-autoconfigure`, `springdoc-openapi-starter-common`, `springdoc-openapi-starter-webflux-api`
  and `jackson-databind` (Jackson 3) are `compileOnly`, at the versions Spring Boot 4.0.1 uses. Don't make
  them `implementation` or `api`, and don't depend on a springdoc UI starter outside the tests. Only
  `GroupedOpenApiCustomizers` uses the WebFlux module's classes, and the auto-configuration registers it
  only when they're on the classpath (`@ConditionalOnClass` by name). The library doesn't bring Jackson's Kotlin
  modules either: Spring Boot adds the modules on the classpath to the application's mapper, so a
  dependency of the library would change how the application reads and writes its own JSON.
- **Routes reach the document through `OpenApiCustomizer`s.** springdoc lists a functional route only
  when its router bean carries springdoc's `@RouterOperation` annotations or the route has springdoc's
  operation attribute, and calls a `RouterOperationCustomizer` only for routes with a handler bean and
  method, so neither reaches routes documented with this DSL. springdoc runs `OpenApiCustomizer`s after it
  has built its paths and removed broken `$ref`s, and caches the result, so what they add is served as it
  is. A plain `OpenApiCustomizer` bean runs for the default document only.
- **Each group gets a customizer of its own, added before springdoc copies them.** A `GroupedOpenApi`
  group's document runs the group's customizers and the `GlobalOpenApiCustomizer`s, which aren't told
  which group they're building, so the bridge gives each group its own. springdoc's
  `MultipleOpenApiResource.afterPropertiesSet` builds each group's document resource from the group's
  customizers as they are then, and `GroupedOpenApi.addAllOpenApiCustomizer` replaces the group's set rather
  than adding to it, so a customizer added later is ignored: `GroupedOpenApiCustomizers` adds them in that
  bean's `postProcessBeforeInitialization`. It reads the groups from the bean factory rather than
  post-processing `GroupedOpenApi` beans, since springdoc registers the groups of `springdoc.group-configs`
  as singletons already created, which no post-processor sees. As a post-processor, its bean method is
  static, in the auto-configuration's companion object.
- **Documents select routes as springdoc selects controllers.** Paths are matched with `AntPathMatcher`
  against the OpenAPI path template, as springdoc matches a controller's after `PathUtils.parsePath`, and
  packages against the package of the class that declares the router bean, as springdoc matches a
  controller's class (`AbstractOpenApiResource.isPathToMatch` and `isPackageToScan`). For each criterion,
  the application's `springdoc.*` property, when set, replaces the group's, as there. Media types are
  matched as in `isConditionToMatch`: when a criterion is set, the route's media types must be exactly its
  own. springdoc reads a functional route's media types from the `Visitor.header` calls Spring makes for
  `accept(...)` and `contentType(...)` predicates, in `AbstractRouterFunctionVisitor`; `DocumentedRoutes`
  reads the same calls, but a nest's media types apply only inside it, a route's own replace its nest's, and
  a negated predicate gives none, where springdoc keeps a nest's for every route after it and ignores
  negation. Spring makes no such call for other header predicates, which reach `Visitor.unknown`, so
  springdoc has no headers for a functional route, and a document that selects by headers lists none of
  its functional routes and no documented route.
- **No global state.** A route's description lives on the route, as a Spring route attribute, and
  `OpenApiBridge` reads the routes from the application's router beans. So each application's document
  lists the routes it serves, and nothing needs clearing between applications or tests. Don't add
  registries or `object`s that hold routes, specs or examples.
- **Use Spring's router DSL, don't wrap it.** `documents { }` is an extension of Spring's
  `RouterFunctionDsl` and `CoRouterFunctionDsl`, so everything Spring offers works around it. Read what
  routes match through Spring's visitors (`RouterFunctions.Visitor`, `RequestPredicates.Visitor`), not
  through Spring's internal classes or reflection.
- **The DSL doesn't know about springdoc.** `dsl/` and `model/` produce plain specs and must not import
  swagger-core or springdoc types; only `springdoc/` converts specs into OpenAPI objects. That keeps the
  DSL testable without Spring, and lets the springdoc side change without touching the API users write.
- **swagger-core runs on Jackson 2; this library and Spring Boot 4 on Jackson 3.** springdoc 3.0.1 uses
  swagger-core 2.2.41, built on `com.fasterxml.jackson`, and writes the document with swagger-core's
  `Json.mapper()` (`Json31.mapper()` for OpenAPI 3.1). Never hand it `tools.jackson` objects: a
  `tools.jackson` `JavaType` makes `ModelConverters` throw `Unrecognized Type`, and a `tools.jackson`
  `JsonNode` used as an example value is written out as the node's internal properties. Pass a
  `java.lang.reflect.Type` (`KType.javaType`) and plain values (maps, lists, strings, numbers). springdoc
  registers Jackson 2's `jackson-module-kotlin` in that mapper only when it's on the classpath
  (`SpringDocJacksonKotlinModuleConfiguration`); without it, swagger-core marks no Kotlin property as
  `required`, and a value class property such as a `UInt` gets a mangled name. The tests have it as
  `testImplementation`, since `OpenApiBridgeTest` registers it as springdoc does, and the README asks
  applications to add it. Likewise
  for Jackson 3's Kotlin module, which the application's mapper needs to write Kotlin types such as `UInt`
  and value classes in examples: the tests have it as `testImplementation`.
- **Applications may be on Kotlin 2.2.** The library compiles with the latest Kotlin, but with
  `languageVersion` and `apiVersion` 2.2 and `coreLibrariesVersion` 2.2.21, the version Spring Boot 4.0
  manages. A Kotlin compiler reads the metadata of its own version or the next one only, and the library
  must run on the application's standard library, which the tests run on too. Kotlin 2.5 deprecates 2.2, so
  `-Xsuppress-version-warnings` silences that warning. Raise all three together, and only when the library
  drops the Spring Boot versions that manage the older Kotlin. `KotlinCompatibilityTest` checks this.
- **Every path variable has a path parameter.** OpenAPI requires one for each `{…}` in a path, and
  springdoc adds none for functional routes, so `RouterOperationBridge` adds those the route doesn't
  declare. `OpenApiIntegrationTest` checks the served document for missing ones.
- **Body, parameter and header schemas come from springdoc.** Resolve a body's, parameter's or header's
  type with `SpringDocAnnotationsUtils.extractSchema`, passing the document's `components` and
  `specVersion`, as springdoc does for the operations it adds itself (Spring Data REST, Spring Cloud
  Function). That gives the schemas springdoc would build for a controller, with the model converters the
  application registered, in the OpenAPI version being served, and adds what a `$ref` points to in the
  same call. Don't name schemas or build `$ref`s to them in this library.
- **Kotlin integers are documented as Jackson writes them.** swagger-core documents `UByte`, `UShort`,
  `UInt`, `ULong` and `Byte` as the JVM types they compile to: a class's `UInt` property as an `int32`,
  since its getter returns `int`, and a `UByte` or `Byte` as a base64 string. springdoc's
  `KotlinInlineClassUnwrappingConverter` documents a `UInt` itself as the `Int` it wraps. So `OpenApiBridge`
  is a `ModelConverter`, which springdoc adds to swagger-core's converters in bean order, and swagger-core
  runs the converter added last first. Whether the bridge runs before or after springdoc's Kotlin converter
  depends on where its bean is declared, so it handles both. It corrects a Kotlin class's properties once
  swagger-core has built its schema, as springdoc's `KotlinDeprecatedPropertyCustomizer` does, matching
  them by the names Jackson's introspection gives, and resolving the class's type parameters through
  Jackson's bindings.
  `RouterOperationBridge` corrects the types the DSL declares from their `KType`. Both correct a schema only
  while it's the one swagger-core gives the JVM type, so annotations win. Don't add converters to
  swagger-core's `ModelConverters` from the library: springdoc registers `ModelConverter` beans, and
  replaces one of the same class that an earlier application left there. The bridge's converter step holds
  nothing of the application, so one left behind does no harm.
- **Examples are typed.** An example's value has the type of its body, parameter or header, `T?`, so the
  compiler checks it against the schema. Don't widen it to `Any?`.
- **Examples live in their bodies.** Defining an example registers nothing; `OpenApiBridge` collects the
  examples of the documented routes while it builds each document, and picks their keys in
  `components/examples` then. So only examples a route uses appear, and nothing global decides between
  two examples with the same name.
- **Security schemes live in the requirements that use them.** Defining a scheme registers nothing;
  `OpenApiBridge` adds the schemes the documented routes and the document's default use while it builds
  each document. A scheme the application or springdoc already put under the same name is kept, and two
  different schemes with the same name fail the startup check rather than one silently replacing the other.
- **Builders are mutable, specs are not.** Each DSL block fills a new builder and returns a `*Spec` data
  class holding copies of its lists, so one spec can be shared by many routes.
- **Mark every DSL builder with `@ApiDsl`.**
- **Public API is explicit.** The build uses Kotlin's explicit API mode, so every public declaration says
  `public`. Public is what users write or read: the DSL functions, the builders their blocks run on,
  `documents`, `OpenApiFactory`, `OpenApiBridge` as a type, `OpenApiDslAutoConfiguration`, which
  applications may exclude, and the specs' properties. The rest is
  `internal`: builders' constructors and `build()`, `OpenApiBridge`'s constructors, the classes behind it,
  and the specs' constructors and `copy()` (`@ConsistentCopyVisibility`). So the DSL is the only way to make
  a spec, its checks always apply, and a spec can gain a property without breaking compiled code. What a
  public `inline` function calls is `@PublishedApi internal`. `api/spring-webflux-openapi-kotlin-dsl.api`
  records the public API: after changing it, run `./gradlew updateKotlinAbi` and commit the file, so the
  change shows in the pull request. Until then `check`, and so `build`, fails.
- **Functions that capture a body's, parameter's or header's type stay `inline` with a `reified` type
  parameter**, so that `typeOf<T>()` keeps generic arguments: `List<Order>`, not just `List`.

## Tests

- Test what the DSL produces by calling `operation { }`, `body<T> { }` and the other builders
  directly, in `OperationDslTest`.
- Test which routes are read from a router, and under which method and path, in `DocumentedRoutesTest`,
  on routers built with Spring's `router { }` and `coRouter { }`.
- Test the springdoc side by running `OpenApiBridge` on a swagger-core `OpenAPI` object and checking the
  JSON that `Json.mapper()` writes from it, since that's what springdoc serves. Its internal constructor
  takes the routers an application would have as beans, and what applies to the whole document, so no
  Spring context is needed;
  `OpenApiBridgeTest` does this. As springdoc does in an application, it adds the bridge to swagger-core's
  model converters, behind springdoc's Kotlin converter, and Jackson 2's Kotlin module to swagger-core's
  mappers. Compare schemas with `assertJsonEquals`, since swagger-core orders a schema's fields
  differently in OpenAPI 3.0 and 3.1.
- Check schemas in both OpenAPI versions, `@EnumSource(SpecVersion::class)`, writing 3.1 documents with
  `Json31.mapper()` as springdoc does. springdoc caches resolved schemas per thread and clears the cache
  after each document, so tests that resolve schemas outside springdoc call
  `SpringDocAnnotationsUtils.clearCache(null)` first.
- When the behavior depends on springdoc itself (which hooks it calls, in what order, what it does with
  the result) or on Spring Boot (the auto-configuration's conditions), add a case to
  `OpenApiIntegrationTest`, which reads the document a running application serves. It starts one
  application for the whole class, so add routes to its `DocumentedApp`. A case that needs another
  application, such as one that must fail to start or one without a bridge of its own, starts its own and
  closes it. Read an application's documents while nothing else has closed, as `@BeforeAll` does for
  `DocumentedApp` and the groups of `GroupedApp`: closing an application stops the Reactor Netty threads
  that all the servers in the JVM share, so one started earlier stops answering.
- A bug fix comes with a test that fails without the fix.

## Making changes

- Work on a branch named after the kind of change (`fix/...`, `feat/...`, `deps/...`, `perf/...`,
  `cleanup/...`, `docs/...`) and open a pull request against `main`.
- Keep each commit to one change, with a message that says what changed and why.
- Follow the Kotlin official code style (`kotlin.code.style=official`, which IntelliJ's formatter applies):
  lines of at most 120 characters. Leave no compiler or IDE warnings behind.
- When user-visible behavior changes, update the README. Until 0.1.0 is released, `CHANGELOG.md` records
  additions and changes to the API under **Unreleased**; fixing something that was never released only
  updates the README's Status.

## Releasing

Releases are published to Maven Central from the maintainer's machine by the `com.vanniktech.maven.publish`
plugin, which uploads them through Sonatype's Central Portal. The POM comes from the `POM_*` properties in
`gradle.properties`, and the javadoc jar holds the API reference Dokka generates. Central requires every file
to be signed: the build signs only when a key is configured, so that `publishToMavenLocal` works without one,
and `checkSigningKey` stops an upload without one.

### One-time setup

1. Sign in to [central.sonatype.com](https://central.sonatype.com) with the `andyrub18` GitHub account, which
   verifies the `io.github.andyrub18` namespace, and
   [generate a user token](https://central.sonatype.org/publish/generate-portal-token/).
2. Create a GPG key and publish its public key, which Central checks the signatures against:
   ```shell
   gpg --quick-gen-key 'Your Name <you@example.com>' rsa3072 sign never
   gpg --keyserver keyserver.ubuntu.com --send-keys <key id>
   ```
3. Put the token and the key in `~/.gradle/gradle.properties`, never in this repository. The key goes on one
   line, without its armor, as
   `gpg --export-secret-keys --armor <key id> | grep -v '\-\-' | grep -v '^=.' | tr -d '\n'` prints it:
   ```properties
   mavenCentralUsername=<the token's username>
   mavenCentralPassword=<the token's password>
   signingInMemoryKey=<the key, on one line>
   signingInMemoryKeyPassword=<its passphrase>
   ```
   Add `signingInMemoryKeyId` only to sign with a subkey.

### Each release

1. Open a pull request that sets `version` in `build.gradle.kts`, moves the CHANGELOG's **Unreleased**
   entries under the version and its date, and points the README's Installation at Maven Central. Merge it.
2. Tag the merge commit `v<version>` and push the tag.
3. From a clean checkout of the tag, run `./gradlew clean build publishToMavenCentral`. The plugin uploads the
   deployment at the end of the build, only if every task passed, and waits until Central has validated it.
4. On [central.sonatype.com](https://central.sonatype.com), check the deployment's files, then publish it, or
   drop it to start again. A published version can't be changed or deleted.
