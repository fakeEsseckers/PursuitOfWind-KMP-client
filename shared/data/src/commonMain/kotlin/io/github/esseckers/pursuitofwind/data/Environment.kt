package io.github.esseckers.pursuitofwind.data

/**
 * Where the app's data comes from, chosen at the entry point (`androidApp`, `iosApp`) and passed to the Koin graph.
 * Entry points only ever get [Remote], through [of]; [Fake] is for automated tests.
 *
 * Each environment keeps its own database, settings and credentials ([storageName]), so data from the fake backend
 * never mixes with a real account.
 */
public sealed interface Environment {
    /** File-name stem of this environment's database, settings and secure store. */
    public val storageName: String

    /**
     * The in-app fake backend ([io.github.esseckers.pursuitofwind.data.fake.FakePursuitOfWindServer]); no network.
     * For automated tests only: no entry point can choose it.
     */
    public data object Fake : Environment {
        override val storageName: String = "pursuitofwind-fake"
    }

    /**
     * A real server implementing `api/openapi.yaml`. [baseUrl] is the origin only (`https://api.example.com`): request
     * paths come from the contract and start with `/v1/`, so a path in [baseUrl] would be replaced.
     */
    public data class Remote(
        val baseUrl: String,
    ) : Environment {
        override val storageName: String = "pursuitofwind"

        init {
            val origin = baseUrl.substringAfter("://", missingDelimiterValue = "")
            val schemeKnown = baseUrl.startsWith("https://") || baseUrl.startsWith("http://")
            require(schemeKnown && origin.isNotEmpty() && origin.none { it == '/' || it == '?' || it == '#' || it.isWhitespace() }) {
                "The server's base URL must be an origin such as https://api.example.com, was '$baseUrl'"
            }
        }
    }

    public companion object {
        /**
         * The environment a build runs in, from the base URL it was built with: always a real server. A null or blank
         * [baseUrl] means the build was made without a server address and fails here; there is no fallback to [Fake].
         * Entry points call this.
         *
         * @throws IllegalStateException when [baseUrl] is null or blank.
         * @throws IllegalArgumentException when [baseUrl] is not an origin (see [Remote]).
         */
        public fun of(baseUrl: String?): Environment {
            val address = baseUrl?.trim().orEmpty()
            check(address.isNotEmpty()) {
                "This build was made without a server address. Give the build one (Android: pursuitofwind.apiBaseUrl in " +
                    "local.properties, -Ppursuitofwind.apiBaseUrl or the API_BASE_URL environment variable; iOS: API_BASE_URL " +
                    "in Configuration/Config.xcconfig), an origin such as https://api.example.com."
            }
            return Remote(address)
        }
    }
}
