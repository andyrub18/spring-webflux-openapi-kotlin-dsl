package io.github.andyrub18.openapi.springdoc

import io.github.andyrub18.openapi.model.ApiKeyLocation
import io.github.andyrub18.openapi.model.ApiKeySecurityScheme
import io.github.andyrub18.openapi.model.HttpSecurityScheme
import io.github.andyrub18.openapi.model.OAuth2FlowType
import io.github.andyrub18.openapi.model.OAuth2SecurityScheme
import io.github.andyrub18.openapi.model.OpenIdConnectSecurityScheme
import io.github.andyrub18.openapi.model.SecurityRequirementSpec
import io.github.andyrub18.openapi.model.SecuritySchemeSpec
import io.swagger.v3.oas.models.Components
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.security.OAuthFlow
import io.swagger.v3.oas.models.security.OAuthFlows
import io.swagger.v3.oas.models.security.Scopes
import io.swagger.v3.oas.models.security.SecurityRequirement
import io.swagger.v3.oas.models.security.SecurityScheme

/**
 * [spec] as an OpenAPI security requirement, which refers to schemes by name. Each scheme it names is added
 * to `components/securitySchemes` under its name, unless the document already has a scheme under that name,
 * written by the application or springdoc, which is kept.
 */
internal fun securityRequirement(spec: SecurityRequirementSpec, openApi: OpenAPI): SecurityRequirement {
    val components = openApi.components ?: Components().also { openApi.components = it }
    return SecurityRequirement().apply {
        spec.schemes.forEach { (scheme, scopes) ->
            if (components.securitySchemes?.containsKey(scheme.name) != true) {
                components.addSecuritySchemes(scheme.name, securityScheme(scheme))
            }
            addList(scheme.name, scopes.toMutableList())
        }
    }
}

private fun securityScheme(spec: SecuritySchemeSpec): SecurityScheme {
    val scheme = when (spec) {
        is HttpSecurityScheme ->
            SecurityScheme().type(SecurityScheme.Type.HTTP).scheme(spec.scheme).bearerFormat(spec.bearerFormat)
        is ApiKeySecurityScheme ->
            SecurityScheme().type(SecurityScheme.Type.APIKEY).`in`(spec.location.openApiIn).name(spec.parameterName)
        is OAuth2SecurityScheme -> SecurityScheme().type(SecurityScheme.Type.OAUTH2).flows(oAuthFlows(spec))
        is OpenIdConnectSecurityScheme ->
            SecurityScheme().type(SecurityScheme.Type.OPENIDCONNECT).openIdConnectUrl(spec.url)
    }
    return scheme.description(spec.description)
}

private fun oAuthFlows(spec: OAuth2SecurityScheme): OAuthFlows =
    OAuthFlows().apply {
        spec.flows.forEach { flowSpec ->
            val flow = OAuthFlow()
                .authorizationUrl(flowSpec.authorizationUrl)
                .tokenUrl(flowSpec.tokenUrl)
                .refreshUrl(flowSpec.refreshUrl)
                // OpenAPI requires scopes, even none
                .scopes(Scopes().apply { putAll(flowSpec.scopes) })
            when (flowSpec.type) {
                OAuth2FlowType.IMPLICIT -> implicit = flow
                OAuth2FlowType.PASSWORD -> password = flow
                OAuth2FlowType.CLIENT_CREDENTIALS -> clientCredentials = flow
                OAuth2FlowType.AUTHORIZATION_CODE -> authorizationCode = flow
            }
        }
    }

private val ApiKeyLocation.openApiIn: SecurityScheme.In
    get() = when (this) {
        ApiKeyLocation.QUERY -> SecurityScheme.In.QUERY
        ApiKeyLocation.HEADER -> SecurityScheme.In.HEADER
        ApiKeyLocation.COOKIE -> SecurityScheme.In.COOKIE
    }
