package io.github.andyrub18.openapi.autoconfigure

import io.github.andyrub18.openapi.springdoc.OpenApiBridge
import org.springdoc.core.models.GroupedOpenApi
import org.springdoc.webflux.api.MultipleOpenApiResource
import org.springframework.beans.factory.ObjectProvider
import org.springframework.beans.factory.config.BeanPostProcessor

/**
 * Adds a customizer from each [OpenApiBridge] to the customizers of each `GroupedOpenApi` group, so that the
 * group's document lists the documented routes the group selects: springdoc runs a plain `OpenApiCustomizer`
 * bean for its default document only.
 *
 * springdoc builds each group's document resource from the group's customizers in
 * [MultipleOpenApiResource.afterPropertiesSet], and a customizer added later is ignored, so they're added just
 * before. The groups include those springdoc's `springdoc.group-configs` properties define, which springdoc
 * registers as beans already created, so that no post-processor sees them.
 */
internal class GroupedOpenApiCustomizers(
    private val bridges: ObjectProvider<OpenApiBridge>,
    private val groups: ObjectProvider<GroupedOpenApi>,
) : BeanPostProcessor {

    override fun postProcessBeforeInitialization(bean: Any, beanName: String): Any {
        if (bean is MultipleOpenApiResource) {
            val bridges = bridges.orderedStream().toList()
            groups.orderedStream().forEach { group ->
                group.addAllOpenApiCustomizer(bridges.map { it.groupCustomizer(group) })
            }
        }
        return bean
    }
}
