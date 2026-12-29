package io.github.esseckers.pursuitofwind.contract

/**
 * Every operation of `api/openapi.yaml`, so the client, the in-app fake server and the future server share one route
 * table. A contract test keeps it identical to the spec.
 *
 * @property method HTTP method in upper case.
 * @property path path template with `{name}` parameters.
 */
public enum class ApiRoute(
    public val method: String,
    public val path: String,
) {
    SIGN_IN_ANONYMOUSLY("POST", "/v1/auth/anonymous"),
    REFRESH_TOKENS("POST", "/v1/auth/refresh"),
    DELETE_ACCOUNT("DELETE", "/v1/me"),
    GET_PROFILE("GET", "/v1/me/profile"),
    PUT_PROFILE("PUT", "/v1/me/profile"),
    LIST_SPOT_CATALOG("GET", "/v1/spots/catalog"),
    CREATE_SPOT("POST", "/v1/spots"),
    UPDATE_SPOT("PUT", "/v1/spots/{spotId}"),
    LIST_MY_SPOTS("GET", "/v1/me/spots"),
    PUT_MY_SPOT("PUT", "/v1/me/spots/{spotId}"),
    DELETE_MY_SPOT("DELETE", "/v1/me/spots/{spotId}"),
    GET_SPOT_FORECAST("GET", "/v1/spots/{spotId}/forecast"),
    ;

    /** The spec's `operationId`: `SIGN_IN_ANONYMOUSLY` is `signInAnonymously`. */
    public val operationId: String
        get() =
            name
                .lowercase()
                .split('_')
                .mapIndexed { index, word -> if (index == 0) word else word.replaceFirstChar(Char::uppercaseChar) }
                .joinToString("")

    /** Names of the path parameters, in order. */
    public val pathParameters: List<String>
        get() = path.split('/').mapNotNull { it.parameterName() }

    /** False only for the two auth calls that hand out tokens. */
    public val requiresAuth: Boolean
        get() = this != SIGN_IN_ANONYMOUSLY && this != REFRESH_TOKENS

    /**
     * The path with its parameters filled in order: `GET_SPOT_FORECAST.pathWith("spt_0001")` is
     * `/v1/spots/spt_0001/forecast`.
     * Values are inserted as they are; ids in path parameters are URL-safe by contract.
     */
    public fun pathWith(vararg values: String): String {
        require(values.size == pathParameters.size) { "$name needs ${pathParameters.size} path parameters, got ${values.size}" }
        val remaining = values.iterator()
        return path.split('/').joinToString("/") { segment -> if (segment.parameterName() == null) segment else remaining.next() }
    }

    private companion object {
        /**
         * `spotId` for the segment `{spotId}`, null for a literal segment. Parameters are whole segments. Templates are
         * parsed by hand: a regular expression for braces compiles on the JVM but not with Android's ICU engine, and
         * host tests run on the JVM, so only a device would notice.
         */
        fun String.parameterName(): String? = if (length > 2 && startsWith('{') && endsWith('}')) substring(1, length - 1) else null
    }
}
