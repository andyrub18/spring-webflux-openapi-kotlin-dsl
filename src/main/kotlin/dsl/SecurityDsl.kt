package io.github.andyrub18.openapi.dsl

import io.github.andyrub18.openapi.model.ApiKeyLocation
import io.github.andyrub18.openapi.model.ApiKeySecurityScheme
import io.github.andyrub18.openapi.model.HttpSecurityScheme
import io.github.andyrub18.openapi.model.OAuth2FlowSpec
import io.github.andyrub18.openapi.model.OAuth2FlowType
import io.github.andyrub18.openapi.model.OAuth2SecurityScheme
import io.github.andyrub18.openapi.model.OpenIdConnectSecurityScheme
import io.github.andyrub18.openapi.model.SchemeRequirement
import io.github.andyrub18.openapi.model.ScopedScheme
import io.github.andyrub18.openapi.model.SecurityRequirementSpec
import io.github.andyrub18.openapi.model.SecuritySchemeSpec

/** Describes a security scheme. */
@ApiDsl
public open class SecuritySchemeDsl internal constructor() {
    public var description: String? = null
}

/** Describes a bearer token scheme. */
@ApiDsl
public class BearerSchemeDsl internal constructor() : SecuritySchemeDsl() {
    /** What the token is, such as `JWT`: a hint for clients. */
    public var bearerFormat: String? = null
}

/** Describes an OAuth2 scheme: at least one flow, each defined once. */
@ApiDsl
public class OAuth2SchemeDsl internal constructor() {
    public var description: String? = null

    private val flows = mutableListOf<OAuth2FlowSpec>()

    /** The authorization code flow: users sign in at [authorizationUrl], and clients get a token at [tokenUrl]. */
    public fun authorizationCode(authorizationUrl: String, tokenUrl: String, block: OAuth2FlowDsl.() -> Unit = {}) {
        flow(OAuth2FlowType.AUTHORIZATION_CODE, authorizationUrl, tokenUrl, block)
    }

    /** The client credentials flow: clients get a token at [tokenUrl] with their own credentials. */
    public fun clientCredentials(tokenUrl: String, block: OAuth2FlowDsl.() -> Unit = {}) {
        flow(OAuth2FlowType.CLIENT_CREDENTIALS, null, tokenUrl, block)
    }

    /** The password flow: clients get a token at [tokenUrl] with the user's name and password. */
    public fun password(tokenUrl: String, block: OAuth2FlowDsl.() -> Unit = {}) {
        flow(OAuth2FlowType.PASSWORD, null, tokenUrl, block)
    }

    /** The implicit flow: users sign in at [authorizationUrl], which returns the token. */
    public fun implicit(authorizationUrl: String, block: OAuth2FlowDsl.() -> Unit = {}) {
        flow(OAuth2FlowType.IMPLICIT, authorizationUrl, null, block)
    }

    private fun flow(
        type: OAuth2FlowType,
        authorizationUrl: String?,
        tokenUrl: String?,
        block: OAuth2FlowDsl.() -> Unit,
    ) {
        require(flows.none { it.type == type }) { "The ${type.dslName} flow is defined twice in this scheme" }
        flows += OAuth2FlowDsl().apply(block).build(type, authorizationUrl, tokenUrl)
    }

    internal fun build(name: String): OAuth2SecurityScheme {
        require(flows.isNotEmpty()) {
            "OAuth2 scheme \"$name\" has no flow: define authorizationCode, clientCredentials, password or implicit"
        }
        return OAuth2SecurityScheme(name, flows.toList(), description)
    }
}

/** Describes an OAuth2 flow: its scopes, and where clients refresh a token. */
@ApiDsl
public class OAuth2FlowDsl internal constructor() {
    public var refreshUrl: String? = null

    private val scopes = linkedMapOf<String, String>()

    /** A scope clients can ask for, which a route can require with `withScopes(...)`. */
    public fun scope(name: String, description: String) {
        require(name !in scopes) { "Scope \"$name\" is defined twice in this flow" }
        scopes[name] = description
    }

    internal fun build(type: OAuth2FlowType, authorizationUrl: String?, tokenUrl: String?): OAuth2FlowSpec =
        OAuth2FlowSpec(type, authorizationUrl, tokenUrl, refreshUrl, scopes.toMap())
}

/** The flow's name in the DSL and in OpenAPI. */
private val OAuth2FlowType.dslName: String
    get() = when (this) {
        OAuth2FlowType.IMPLICIT -> "implicit"
        OAuth2FlowType.PASSWORD -> "password"
        OAuth2FlowType.CLIENT_CREDENTIALS -> "clientCredentials"
        OAuth2FlowType.AUTHORIZATION_CODE -> "authorizationCode"
    }

/**
 * A bearer token scheme, such as a JWT in `Authorization: Bearer ...`. [name] is the scheme's key in
 * `components/securitySchemes`, which Swagger UI shows.
 */
public fun bearerScheme(name: String = "bearerAuth", block: BearerSchemeDsl.() -> Unit = {}): HttpSecurityScheme {
    val dsl = BearerSchemeDsl().apply(block)
    return HttpSecurityScheme(schemeName(name), "bearer", dsl.bearerFormat, dsl.description)
}

/** HTTP basic authentication, a user name and password in `Authorization: Basic ...`. */
public fun basicScheme(name: String = "basicAuth", block: SecuritySchemeDsl.() -> Unit = {}): HttpSecurityScheme {
    val dsl = SecuritySchemeDsl().apply(block)
    return HttpSecurityScheme(schemeName(name), "basic", description = dsl.description)
}

/** An API key, sent as the header, query parameter or cookie [parameterName]. */
public fun apiKeyScheme(
    location: ApiKeyLocation,
    parameterName: String,
    name: String = "apiKeyAuth",
    block: SecuritySchemeDsl.() -> Unit = {},
): ApiKeySecurityScheme {
    require(parameterName.isNotBlank()) { "An API key's parameter name must not be blank" }
    val dsl = SecuritySchemeDsl().apply(block)
    return ApiKeySecurityScheme(schemeName(name), location, parameterName, dsl.description)
}

/** OAuth2, with at least one flow. Routes require its scopes with `withScopes(...)`. */
public fun oauth2Scheme(name: String = "oauth2", block: OAuth2SchemeDsl.() -> Unit): OAuth2SecurityScheme =
    OAuth2SchemeDsl().apply(block).build(schemeName(name))

/** OpenID Connect, whose provider describes itself at [url], its discovery document. */
public fun openIdConnectScheme(
    url: String,
    name: String = "openIdConnect",
    block: SecuritySchemeDsl.() -> Unit = {},
): OpenIdConnectSecurityScheme {
    val dsl = SecuritySchemeDsl().apply(block)
    return OpenIdConnectSecurityScheme(schemeName(name), url, dsl.description)
}

/** The characters OpenAPI allows in a key of `components`. */
private val COMPONENT_KEY = Regex("[a-zA-Z0-9._-]+")

private fun schemeName(name: String): String {
    require(COMPONENT_KEY.matches(name)) {
        "A security scheme's name, its key in components/securitySchemes, may only contain letters, digits, " +
            "'.', '-' and '_': \"$name\""
    }
    return name
}

/**
 * Adds the requirement that all of [schemes] are met together, each with its scopes.
 *
 * @throws IllegalArgumentException if [schemes] is empty or names a scheme twice, or if the requirement is
 * already in this list, whatever the order of its schemes and scopes
 */
internal fun MutableList<SecurityRequirementSpec>.addRequirement(schemes: Array<out SchemeRequirement>) {
    require(schemes.isNotEmpty()) { "security() needs a scheme: for an operation that needs none, call noSecurity()" }
    val scoped = schemes.map {
        when (it) {
            is ScopedScheme -> it
            is SecuritySchemeSpec -> ScopedScheme(it, emptyList())
        }
    }
    scoped.groupBy { it.scheme.name }.forEach { (name, same) ->
        require(same.size == 1) {
            "security(...) names scheme \"$name\" twice: list each scheme once, with all the scopes it needs"
        }
    }
    val requirement = SecurityRequirementSpec(scoped.associate { it.scheme to it.scopes })
    require(none { it.key() == requirement.key() }) {
        "The security requirement ${requirement.describe()} is declared twice"
    }
    add(requirement)
}

/** What makes two requirements the same: the names of their schemes, each with its set of scopes. */
private fun SecurityRequirementSpec.key(): Map<String, Set<String>> =
    schemes.entries.associate { (scheme, scopes) -> scheme.name to scopes.toSet() }

private fun SecurityRequirementSpec.describe(): String =
    schemes.entries.joinToString(" and ") { (scheme, scopes) ->
        if (scopes.isEmpty()) scheme.name else "${scheme.name} with ${scopes.joinToString()}"
    }
