# Changelog

Notable changes to this library, newest first. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and versions follow
[Semantic Versioning](https://semver.org/). Before 1.0, a minor version may include breaking changes;
they are listed under **Changed**.

## [Unreleased]

Nothing has been released yet; the first version will be 0.1.0. These are the changes for anyone who
installed a build from this repository.

### Changed

- Applications register one bean, `OpenApiFactory.bridge(mapper)`, which now adds examples too.
  `SchemaRegistrar`, `OpenApiFactory.schemaRegistrar()` and `ExampleRegistry` are removed: delete the
  `schemaRegistrar` bean.
- Examples are collected from the documented routes when the document is built. An example no route uses
  is no longer in the document, and examples with the same name on different bodies each keep their own
  value instead of overwriting each other.
- Two examples with the same name in one body fail with `IllegalArgumentException` when the body is
  defined.

[Unreleased]: https://github.com/andyrub18/spring-webflux-openapi-kotlin-dsl/commits/main
