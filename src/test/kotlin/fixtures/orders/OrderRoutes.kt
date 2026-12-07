package io.github.andyrub18.openapi.fixtures.orders

import io.github.andyrub18.openapi.webflux.documents
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.web.reactive.function.server.ServerResponse
import org.springframework.web.reactive.function.server.router

/** Routes declared in a package of their own, for the springdoc groups that select routes by package. */
@Configuration(proxyBeanMethods = false)
class OrderRoutes {
    @Bean
    fun orderRoutes() = router {
        GET("/orders") { ServerResponse.ok().build() }
        documents { operationId = "listOrders" }
        GET("/orders/{id}") { ServerResponse.ok().build() }
        documents {
            operationId = "getOrder"
            pathParameter<UInt>("id")
        }
    }
}
