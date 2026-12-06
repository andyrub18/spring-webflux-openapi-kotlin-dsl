package io.github.andyrub18.openapi.autoconfigure

import io.github.andyrub18.openapi.springdoc.OpenApiBridge
import io.github.andyrub18.openapi.springdoc.OpenApiFactory
import org.springdoc.core.configuration.SpringDocConfiguration
import org.springdoc.core.models.GroupedOpenApi
import org.springframework.beans.factory.ObjectProvider
import org.springframework.beans.factory.config.BeanPostProcessor
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication
import org.springframework.context.annotation.Bean
import tools.jackson.databind.json.JsonMapper

/**
 * Registers the [OpenApiBridge] that adds the routes documented with `documents { }` to springdoc's document,
 * with the application's `JsonMapper`, so that an application declares no bean of its own.
 *
 * It applies, as springdoc's WebFlux support does, to a reactive web application in which springdoc is on, so
 * not when `springdoc.api-docs.enabled` is `false`, and backs off when the application declares its own
 * `OpenApiBridge`, created with [OpenApiFactory.bridge] to set what applies to the whole document.
 *
 * It also adds the bridge, the application's own included, to the documents of springdoc's `GroupedOpenApi`
 * groups: springdoc runs it for its default document only.
 */
@AutoConfiguration(
    after = [SpringDocConfiguration::class],
    afterName = ["org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration"],
)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.REACTIVE)
@ConditionalOnBean(SpringDocConfiguration::class)
public class OpenApiDslAutoConfiguration {

    /** The bridge, writing examples with [mapper], the application's, as its responses are written. */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean(JsonMapper::class)
    public fun openApiBridge(mapper: JsonMapper): OpenApiBridge = OpenApiFactory.bridge(mapper)

    public companion object {
        /**
         * Adds each [OpenApiBridge] to each of springdoc's `GroupedOpenApi` [groups], before springdoc builds
         * their documents. Static, as Spring recommends for a post-processor, so that creating it doesn't create
         * this class early.
         */
        @Bean
        @JvmStatic
        @ConditionalOnClass(name = ["org.springdoc.webflux.api.MultipleOpenApiResource"])
        public fun openApiBridgeGroups(
            bridges: ObjectProvider<OpenApiBridge>,
            groups: ObjectProvider<GroupedOpenApi>,
        ): BeanPostProcessor = GroupedOpenApiCustomizers(bridges, groups)
    }
}
