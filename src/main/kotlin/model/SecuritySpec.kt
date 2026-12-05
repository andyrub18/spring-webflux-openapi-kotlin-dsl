package io.github.andyrub18.openapi.model

/** Where an API key is in a request. */
enum class ApiKeyLocation { QUERY, HEADER, COOKIE }

/**
 * What `security(...)` accepts: a [SecuritySchemeSpec], required without scopes, or a [ScopedScheme], which
 * `withScopes(...)` gives for an OAuth2 or OpenID Connect scheme.
 */
sealed interface SchemeRequirement

/**
 * How clients authenticate. It's added to `components/securitySchemes` under its [name] when a documented
 * route, or the document's default, requires it.
 */
sealed class SecuritySchemeSpec : SchemeRequirement {
    /** The scheme's key in `components/securitySchemes`, by which security requirements refer to it. */
    abstract val name: String
    abstract val description: String?
}

/** HTTP authentication, with the `Authorization` header: [scheme] is `bearer` or `basic`. */
data class HttpSecurityScheme(
    override val name: String,
    val scheme: String,
    val bearerFormat: String? = null,
    override val description: String? = null,
) : SecuritySchemeSpec()

/** An API key, sent as the [location] parameter named [parameterName]. */
data class ApiKeySecurityScheme(
    override val name: String,
    val location: ApiKeyLocation,
    val parameterName: String,
    override val description: String? = null,
) : SecuritySchemeSpec()

/** OAuth2, with the [flows] by which clients get a token. */
data class OAuth2SecurityScheme(
    override val name: String,
    val flows: List<OAuth2FlowSpec>,
    override val description: String? = null,
) : SecuritySchemeSpec() {

    /**
     * This scheme, requiring [scopes].
     *
     * @throws IllegalArgumentException if one of the scheme's flows doesn't define a scope
     */
    fun withScopes(vararg scopes: String): ScopedScheme {
        scopes.forEach { scope ->
            require(flows.any { scope in it.scopes }) {
                "Scope \"$scope\" isn't defined by any flow of OAuth2 scheme \"$name\""
            }
        }
        return ScopedScheme(this, scopes.toList())
    }
}

/** OpenID Connect, whose provider describes itself at [url]. */
data class OpenIdConnectSecurityScheme(
    override val name: String,
    val url: String,
    override val description: String? = null,
) : SecuritySchemeSpec() {

    /** This scheme, requiring [scopes]. The provider defines its scopes, so they aren't checked. */
    fun withScopes(vararg scopes: String): ScopedScheme = ScopedScheme(this, scopes.toList())
}

/** The ways an OAuth2 client can get a token. */
enum class OAuth2FlowType { IMPLICIT, PASSWORD, CLIENT_CREDENTIALS, AUTHORIZATION_CODE }

/** An OAuth2 flow, with the URLs it uses and its [scopes], each name with its description. */
data class OAuth2FlowSpec(
    val type: OAuth2FlowType,
    val authorizationUrl: String? = null,
    val tokenUrl: String? = null,
    val refreshUrl: String? = null,
    val scopes: Map<String, String> = emptyMap(),
)

/** A [scheme] required with [scopes]. */
data class ScopedScheme(val scheme: SecuritySchemeSpec, val scopes: List<String>) : SchemeRequirement

/**
 * One way to meet an operation's security: every scheme in [schemes], each with the scopes it needs, none for
 * a scheme without scopes.
 */
data class SecurityRequirementSpec(val schemes: Map<SecuritySchemeSpec, List<String>>)

/** What applies to the whole document: the [security] an operation needs unless it declares its own. */
data class DocumentSpec(val security: List<SecurityRequirementSpec> = emptyList())
