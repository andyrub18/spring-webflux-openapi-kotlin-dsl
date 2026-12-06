package io.github.andyrub18.openapi.model

/** Where an API key is in a request. */
public enum class ApiKeyLocation { QUERY, HEADER, COOKIE }

/**
 * What `security(...)` accepts: a [SecuritySchemeSpec], required without scopes, or a [ScopedScheme], which
 * `withScopes(...)` gives for an OAuth2 or OpenID Connect scheme.
 */
public sealed interface SchemeRequirement

/**
 * How clients authenticate. It's added to `components/securitySchemes` under its [name] when a documented
 * route, or the document's default, requires it.
 */
public sealed class SecuritySchemeSpec : SchemeRequirement {
    /** The scheme's key in `components/securitySchemes`, by which security requirements refer to it. */
    public abstract val name: String
    public abstract val description: String?
}

/** HTTP authentication, with the `Authorization` header: [scheme] is `bearer` or `basic`. */
@ConsistentCopyVisibility
public data class HttpSecurityScheme internal constructor(
    override val name: String,
    val scheme: String,
    val bearerFormat: String? = null,
    override val description: String? = null,
) : SecuritySchemeSpec()

/** An API key, sent as the [location] parameter named [parameterName]. */
@ConsistentCopyVisibility
public data class ApiKeySecurityScheme internal constructor(
    override val name: String,
    val location: ApiKeyLocation,
    val parameterName: String,
    override val description: String? = null,
) : SecuritySchemeSpec()

/** OAuth2, with the [flows] by which clients get a token. */
@ConsistentCopyVisibility
public data class OAuth2SecurityScheme internal constructor(
    override val name: String,
    val flows: List<OAuth2FlowSpec>,
    override val description: String? = null,
) : SecuritySchemeSpec() {

    /**
     * This scheme, requiring [scopes].
     *
     * @throws IllegalArgumentException if one of the scheme's flows doesn't define a scope
     */
    public fun withScopes(vararg scopes: String): ScopedScheme {
        scopes.forEach { scope ->
            require(flows.any { scope in it.scopes }) {
                "Scope \"$scope\" isn't defined by any flow of OAuth2 scheme \"$name\""
            }
        }
        return ScopedScheme(this, scopes.toList())
    }
}

/** OpenID Connect, whose provider describes itself at [url]. */
@ConsistentCopyVisibility
public data class OpenIdConnectSecurityScheme internal constructor(
    override val name: String,
    val url: String,
    override val description: String? = null,
) : SecuritySchemeSpec() {

    /** This scheme, requiring [scopes]. The provider defines its scopes, so they aren't checked. */
    public fun withScopes(vararg scopes: String): ScopedScheme = ScopedScheme(this, scopes.toList())
}

/** The ways an OAuth2 client can get a token. */
public enum class OAuth2FlowType { IMPLICIT, PASSWORD, CLIENT_CREDENTIALS, AUTHORIZATION_CODE }

/** An OAuth2 flow, with the URLs it uses and its [scopes], each name with its description. */
@ConsistentCopyVisibility
public data class OAuth2FlowSpec internal constructor(
    val type: OAuth2FlowType,
    val authorizationUrl: String? = null,
    val tokenUrl: String? = null,
    val refreshUrl: String? = null,
    val scopes: Map<String, String> = emptyMap(),
)

/** A [scheme] required with [scopes]. */
@ConsistentCopyVisibility
public data class ScopedScheme internal constructor(
    val scheme: SecuritySchemeSpec,
    val scopes: List<String>,
) : SchemeRequirement

/**
 * One way to meet an operation's security: every scheme in [schemes], each with the scopes it needs, none for
 * a scheme without scopes.
 */
@ConsistentCopyVisibility
public data class SecurityRequirementSpec internal constructor(val schemes: Map<SecuritySchemeSpec, List<String>>)

/** What applies to the whole document: the [security] an operation needs unless it declares its own. */
@ConsistentCopyVisibility
public data class DocumentSpec internal constructor(val security: List<SecurityRequirementSpec> = emptyList())
