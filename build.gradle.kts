import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.KotlinJvm
import com.vanniktech.maven.publish.SourcesJar
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion

plugins {
    kotlin("jvm") version "2.5.0"
    // The API reference, published as the javadoc jar
    id("org.jetbrains.dokka") version "2.3.0"
    // Publishes to Maven Central through its Central Portal, with the POM from the POM_* properties in
    // gradle.properties
    id("com.vanniktech.maven.publish") version "0.37.0"
}

group = "io.github.andyrub18"
version = "0.1.0"

// ──────────────────────────────────────────────────────────
// Dependency versions
// ──────────────────────────────────────────────────────────
val springFrameworkVersion   = "7.0.5"
val springdocVersion         = "3.0.1"
val springBootVersion        = "4.0.1"


repositories {
    mavenCentral()
}

dependencies {
    // Expose only Spring WebFlux API types your DSL will reference
    compileOnly("org.springframework:spring-webflux:$springFrameworkVersion")

    // Compile against SpringDoc extension points without forcing starter runtime on consumers
    compileOnly("org.springdoc:springdoc-openapi-starter-common:$springdocVersion")
    // springdoc's WebFlux resource for GroupedOpenApi groups, which the auto-configuration adds the bridge's
    // customizers to: the springdoc WebFlux starters bring it
    compileOnly("org.springdoc:springdoc-openapi-starter-webflux-api:$springdocVersion")

    // The auto-configuration that registers the bridge: springdoc's starter brings Spring Boot's autoconfigure
    compileOnly("org.springframework.boot:spring-boot-autoconfigure:$springBootVersion")

    // Needed for Kotlin generic/type introspection in DSL internals
    implementation(kotlin("reflect"))

    // Jackson 3, which writes example values with the application's mapper: Spring Boot 4's WebFlux starter brings
    // jackson-databind. Compiled against Spring Boot 4.0.1's
    compileOnly("tools.jackson.core:jackson-databind:3.0.3")

    testImplementation(kotlin("test"))
    // Jackson 3's Kotlin module, which Spring Boot registers in the application's mapper, as the README asks
    // applications to add, so that examples of Kotlin types such as UInt are written right
    testImplementation("tools.jackson.module:jackson-module-kotlin:3.0.3")
    // Jackson 2's Kotlin module, which springdoc registers in swagger-core's mapper so that non-null properties
    // are required and value class properties keep their names, as the tests that run without springdoc do too;
    // the version matches the jackson-databind swagger-core brings
    testImplementation("com.fasterxml.jackson.module:jackson-module-kotlin:2.19.2")
    // Versioned by the JUnit BOM that kotlin("test") brings in, so it matches the JUnit it runs on
    testImplementation("org.junit.jupiter:junit-jupiter-params")
    testImplementation("org.springframework:spring-webflux:$springFrameworkVersion")
    testImplementation("org.springdoc:springdoc-openapi-starter-webflux-scalar:$springdocVersion")
    // A real server for the end-to-end test; same Spring Boot as springdoc 3.0.1 brings in
    testImplementation("org.springframework.boot:spring-boot-reactor-netty:$springBootVersion")
    // Same Reactor as spring-webflux 7.0.5 (reactor-core 3.8.3)
    testImplementation(platform("io.projectreactor:reactor-bom:2025.0.3"))
    testImplementation("io.projectreactor:reactor-test")
}

// Maven Central requires every file to be signed. The build signs only when a key is configured, in
// ~/.gradle/gradle.properties, so that publishToMavenLocal works without one
val signingKeyConfigured = listOf("signingInMemoryKey", "signing.keyId").any {
    !providers.gradleProperty(it).orNull.isNullOrBlank()
}

mavenPublishing {
    // Uploaded at the end of the build, and left for the maintainer to publish on central.sonatype.com once
    // Central has validated it
    publishToMavenCentral()
    if (signingKeyConfigured) signAllPublications()
    configure(KotlinJvm(JavadocJar.Dokka("dokkaGeneratePublicationHtml"), SourcesJar.Sources()))
}

// The plugin uploads at the end of the build only if no task failed, so this stops an unsigned upload
val checkSigningKey by tasks.registering {
    group = "publishing"
    description = "Fails unless a signing key is configured, as publishing to Maven Central requires"
    val configured = signingKeyConfigured
    doLast {
        check(configured) {
            "No signing key: set signingInMemoryKey and signingInMemoryKeyPassword in ~/.gradle/gradle.properties, " +
                "as CONTRIBUTING's Releasing section describes"
        }
    }
}
tasks.withType<PublishToMavenRepository>().configureEach {
    if (name.endsWith("ToMavenCentralRepository")) dependsOn(checkSigningKey)
}

kotlin {
    jvmToolchain(21)
    // Every public declaration says so, so that nothing becomes public API by accident
    explicitApi()
    // The public API is recorded in api/, which `./gradlew updateKotlinAbi` updates and `check` compares
    @OptIn(org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation::class)
    abiValidation()
    // Compiled by the latest Kotlin for applications on Kotlin 2.2, the version Spring Boot 4.0 manages: a Kotlin
    // compiler reads the metadata of one version ahead at most, and the library must run on the application's
    // standard library. Kotlin 2.5 deprecates 2.2, hence -Xsuppress-version-warnings.
    coreLibrariesVersion = "2.2.21"
    compilerOptions {
        languageVersion = KotlinVersion.KOTLIN_2_2
        apiVersion = KotlinVersion.KOTLIN_2_2
        freeCompilerArgs.addAll("-Xjsr305=strict", "-Xsuppress-version-warnings")
    }
}

tasks.test {
    useJUnitPlatform()
}