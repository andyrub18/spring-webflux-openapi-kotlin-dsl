package io.github.andyrub18.openapi.fixtures.billing

import io.github.andyrub18.openapi.webflux.documents
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.web.reactive.function.server.ServerResponse
import org.springframework.web.reactive.function.server.router

/** Routes declared in a package of their own, for the springdoc groups that select routes by package. */
@Configuration(proxyBeanMethods = false)
class BillingRoutes {
    @Bean
    fun billingRoutes() = router {
        GET("/invoices") { ServerResponse.ok().build() }
        documents { operationId = "listInvoices" }
        GET("/payments") { ServerResponse.ok().build() }
        documents { operationId = "listPayments" }
    }
}
