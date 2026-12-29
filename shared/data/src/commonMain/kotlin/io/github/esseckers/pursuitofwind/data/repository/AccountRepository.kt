package io.github.esseckers.pursuitofwind.data.repository

import io.github.esseckers.pursuitofwind.data.internal.local.UserCache
import io.github.esseckers.pursuitofwind.data.internal.local.cacheAnswer
import io.github.esseckers.pursuitofwind.data.internal.network.AuthSession
import io.github.esseckers.pursuitofwind.data.internal.network.HttpClients
import io.github.esseckers.pursuitofwind.data.internal.network.PursuitOfWindApi
import io.github.esseckers.pursuitofwind.data.internal.network.outcome
import io.github.esseckers.pursuitofwind.data.internal.newIdempotencyKey
import io.github.esseckers.pursuitofwind.data.model.Outcome
import kotlinx.coroutines.flow.StateFlow

/** The anonymous account of this installation. There is no sign-up: the first call signs in. */
public class AccountRepository internal constructor(
    private val session: AuthSession,
    private val api: PursuitOfWindApi,
    private val userCache: UserCache,
    private val clients: HttpClients,
) {
    /** The signed-in user, null until the first sign-in; screens use it to tell the spots "I" added from the others. */
    public val userId: StateFlow<String?> = session.userId

    /** Signs in unless a session exists and returns the user id. Other calls sign in on their own when needed. */
    public suspend fun signIn(): Outcome<String> = outcome { session.tokens().userId }

    /**
     * Deletes the account on the server and then makes this device forget the user. Fails, and changes nothing on the
     * device, when the server refuses or cannot be reached.
     *
     * Once the server confirmed, the device forgets in an order that leaves nothing able to act for the deleted user
     * if a step fails: the session and the installation id (so no token or credential is left), then the user's
     * settings (the window alerts and the rental choice go off) and the user's rows in the cache. The app's language
     * and the answer to the location question stay, as they are the phone's. A step the device's storage fails at is
     * logged and not reported: the account is gone, and "could not delete" would be false. The next call signs in as
     * a new user (`201`), and what was left of the old one is dropped then.
     *
     * If the server deleted the account but the answer was lost, the client's retry (the call carries an
     * `Idempotency-Key`) is refused with `401`, the refresh with `401` too, so the session signs in again, which makes a
     * new empty user, and the retry then deletes that one: the call ends with no account and no loop.
     */
    public suspend fun deleteAccount(): Outcome<Unit> {
        val deleted = outcome { api.deleteAccount(newIdempotencyKey()) }
        if (deleted is Outcome.Failure) return deleted
        return outcome {
            cacheAnswer { session.forget() }
            clients.forgetTokens()
            userCache.forget()
        }
    }
}
