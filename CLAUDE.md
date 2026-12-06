# CLAUDE.md

A Kotlin DSL for documenting Spring WebFlux functional endpoints with springdoc-openapi, in place of
springdoc's annotations. Published as `io.github.andyrub18:spring-webflux-openapi-kotlin-dsl` (not
released yet).

- `README.md` is the user-facing spec: the DSL as users write it and, under **Status**, what doesn't work
  yet. Code and README must agree.
- `CONTRIBUTING.md`, imported below, has the commands, a map of the sources, how a documented route
  becomes OpenAPI, and the rules the code relies on. Treat those rules as invariants.

@CONTRIBUTING.md

## Working in this repository

- Verify changes with `./gradlew build`, which runs the tests and checks the public API against
  `api/spring-webflux-openapi-kotlin-dsl.api`. The DSL tests don't exercise the springdoc side: a change there
  is tested only once a test checks the JSON springdoc would serve. If none does, say so instead of
  calling the change tested.
- Fix a bug by first writing a test that fails because of it: in `OperationDslTest` for what the DSL
  builds, in `DocumentedRoutesTest` for which routes are read from a router, in `OpenApiBridgeTest` for
  what `OpenApiBridge` writes into an `OpenAPI` object, and in `OpenApiIntegrationTest` when it depends on
  what springdoc itself does.
- When a fix lands, remove its line from the README's **Status** in the same commit. When the API changes,
  update the README's usage and snippets, and add a line under **Unreleased** in `CHANGELOG.md`.
- Check claims about springdoc or swagger-core against their source (the `-sources.jar` on Maven Central),
  not memory. Which hooks springdoc calls for functional routes isn't what their names suggest.
- Make each change on its own branch, with a pull request, as CONTRIBUTING describes. Don't commit to
  `main` directly.
- Changes to the public API (the names and signatures users write) are the maintainer's decision.
  Propose them before making them; once agreed, `./gradlew updateKotlinAbi` records them in the `.api` file.
- Don't change `version`, create or push tags, or run any `publish` task other than
  `publishToMavenLocal`. Releases are the maintainer's decision.
- Never write credentials into the repository, proxy settings included. They live in
  `~/.gradle/gradle.properties`, outside it.
