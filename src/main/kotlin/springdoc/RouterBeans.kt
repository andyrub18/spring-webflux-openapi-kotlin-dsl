package io.github.andyrub18.openapi.springdoc

import org.springframework.beans.factory.annotation.AnnotatedBeanDefinition
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory
import org.springframework.context.ApplicationContext
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.util.ClassUtils
import org.springframework.web.reactive.function.server.RouterFunction
import java.util.IdentityHashMap

/**
 * A `RouterFunction` bean, with the package of the class that declares it, which a springdoc document can select
 * routes by: `null` when it isn't known.
 */
internal class RouterBean(val routerFunction: RouterFunction<*>, val packageName: String?)

/** The application's router beans, in the order Spring matches them. */
internal fun ApplicationContext.routerBeans(): List<RouterBean> {
    val names = IdentityHashMap<Any, String>()
    getBeansOfType(RouterFunction::class.java).forEach { (name, bean) -> names.putIfAbsent(bean, name) }
    val beanFactory = (this as? ConfigurableApplicationContext)?.beanFactory
    return getBeanProvider(RouterFunction::class.java).orderedStream().toList().map { routerFunction ->
        RouterBean(routerFunction, names[routerFunction]?.let { beanFactory?.declaringPackage(it) })
    }
}

/**
 * The package of the class that declares bean [name]: the class of its `@Bean` method, or its own class when it's
 * a component. A bean registered in code, such as with a `BeanRegistrar`, has neither.
 */
private fun ConfigurableListableBeanFactory.declaringPackage(name: String): String? {
    if (!containsBeanDefinition(name)) return null
    val definition = getBeanDefinition(name) as? AnnotatedBeanDefinition ?: return null
    val className = definition.factoryMethodMetadata?.declaringClassName ?: definition.metadata.className
    return ClassUtils.getPackageName(className)
}
