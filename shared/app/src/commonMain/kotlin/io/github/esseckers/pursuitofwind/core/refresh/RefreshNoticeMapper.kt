package io.github.esseckers.pursuitofwind.core.refresh

import io.github.esseckers.pursuitofwind.core.ui.Freshness
import io.github.esseckers.pursuitofwind.data.model.AppError
import kotlin.time.Duration

/** Which [RefreshNotice] a screen shows. */
internal object RefreshNoticeMapper {
    /**
     * The notice of a screen whose refresh is where [refresh] says, for what it shows at that [age]. "Getting old" is
     * said only of what a refresh left behind: not while one runs, which is the answer to it, and not in the moment
     * after one worked and before the cache shows what it fetched ([caughtUp] false), or the notice would come up with
     * its button just to go away. How the last refresh failed stays up until the running one ends, so the screen
     * under the notice does not move twice; the screen hides the notice's button meanwhile (`RefreshNoticeBanner`).
     */
    fun notice(
        refresh: RefreshStatus,
        age: Duration?,
        caughtUp: Boolean,
    ): RefreshNotice? = notice(refresh.error, age.takeIf { caughtUp && !refresh.refreshing })

    /**
     * The notice for a refresh that ended with [error]: offline for a connection problem, failed for any other one. With
     * no error, stale once what was fetched is older than [Freshness.STALE_AFTER] ([age], for screens that show it).
     */
    fun notice(
        error: AppError?,
        age: Duration? = null,
    ): RefreshNotice? =
        when {
            error == AppError.Network -> RefreshNotice.OFFLINE
            error != null -> RefreshNotice.REFRESH_FAILED
            age != null && age > Freshness.STALE_AFTER -> RefreshNotice.STALE
            else -> null
        }
}
