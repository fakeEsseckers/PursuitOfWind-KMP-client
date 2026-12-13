package io.github.esseckers.pursuitofwind.contract

import kotlinx.serialization.Serializable
import kotlin.time.Instant

@Serializable
public enum class PlatformDto {
    ANDROID,
    IOS,
}

/**
 * `POST /v1/auth/anonymous`. [installationId] is a UUID the app keeps for its installation; the same id returns the same
 * user. On Android it is derived, by a one-way hash, from the device's app-scoped id, so a reinstall on the same phone
 * returns the same user; elsewhere it is random and kept. It is the installation's only credential, so the server
 * stores its hash and never the id.
 */
@Serializable
public data class AnonymousSignInRequestDto(
    val installationId: String,
    val platform: PlatformDto,
)

/** `POST /v1/auth/refresh`. */
@Serializable
public data class RefreshTokensRequestDto(
    val refreshToken: String,
)

@Serializable
public data class AuthTokensDto(
    val userId: String,
    val accessToken: String,
    val refreshToken: String,
    val accessTokenExpiresAt: Instant,
)
