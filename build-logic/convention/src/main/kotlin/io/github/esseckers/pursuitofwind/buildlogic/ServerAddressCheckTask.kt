package io.github.esseckers.pursuitofwind.buildlogic

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/**
 * Stops a build of the app that has no server address it can use, and says in one line how to give it one.
 *
 * The address is checked by a task, not where its value is produced. Gradle reads the value of a `BuildConfig` field
 * while it stores the configuration cache, and a failure there is reported as a problem with the cache, with the reason
 * inside a stack trace. A task that fails is reported as what it is.
 */
@DisableCachingByDefault(because = "It checks one value and makes nothing")
abstract class ServerAddressCheckTask : DefaultTask() {
    /** The address the build was given; absent when it was given none. */
    @get:Input
    @get:Optional
    abstract val address: Property<String>

    /** Whether this build may talk plain HTTP. A debug build may, to reach a server on the developer's machine. */
    @get:Input
    abstract val plainHttpAllowed: Property<Boolean>

    @TaskAction
    fun check() {
        problemOf(address.orNull, plainHttpAllowed.get())?.let { throw GradleException(it) }
    }

    companion object {
        /**
         * Why a build cannot use [address], or null when it can. The rule for an origin is `Environment.Remote`'s, and
         * it also refuses `"` and `\`, which would end or escape the Java string the address becomes in `BuildConfig`.
         */
        fun problemOf(
            address: String?,
            plainHttpAllowed: Boolean,
        ): String? {
            if (address == null) {
                return "This build has no server address. Give it one of three ways: run ./scripts/setup.sh (it writes " +
                    "pursuitofwind.apiBaseUrl to local.properties), pass -Ppursuitofwind.apiBaseUrl=https://api.example.com, " +
                    "or set the API_BASE_URL environment variable. The address is an origin, without a path."
            }
            val host = address.substringAfter("://", missingDelimiterValue = "")
            val isOrigin =
                (address.startsWith("https://") || address.startsWith("http://")) &&
                    host.isNotEmpty() &&
                    host.none { it in "/?#\"\\" || it.isWhitespace() }
            return when {
                !isOrigin ->
                    "The server address '$address' is not an origin. Use http:// or https:// and a host, with no path, " +
                        "query or fragment, for example https://api.example.com."

                !plainHttpAllowed && !address.startsWith("https://") ->
                    "The server address '$address' is plain HTTP, which only a debug build may use. Give this build an " +
                        "https:// address."

                else -> null
            }
        }
    }
}
