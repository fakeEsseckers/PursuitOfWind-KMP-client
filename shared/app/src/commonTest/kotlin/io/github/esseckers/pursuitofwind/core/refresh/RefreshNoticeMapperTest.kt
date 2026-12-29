package io.github.esseckers.pursuitofwind.core.refresh

import io.github.esseckers.pursuitofwind.data.model.AppError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class RefreshNoticeMapperTest {
    @Test
    fun `a connection problem says offline and any other failure says it could not update`() {
        assertEquals(RefreshNotice.OFFLINE, RefreshNoticeMapper.notice(AppError.Network))
        assertEquals(RefreshNotice.REFRESH_FAILED, RefreshNoticeMapper.notice(AppError.Server(503)))
        assertNull(RefreshNoticeMapper.notice(null))
    }

    @Test
    fun `data older than three hours is getting old unless a refresh failed`() {
        assertNull(RefreshNoticeMapper.notice(null, age = 3.hours))
        assertEquals(RefreshNotice.STALE, RefreshNoticeMapper.notice(null, age = 3.hours + 1.minutes))
        assertEquals(RefreshNotice.OFFLINE, RefreshNoticeMapper.notice(AppError.Network, age = 5.hours))
    }

    @Test
    fun `while a refresh runs getting old is not said and how the last one failed still is`() {
        val worked = RefreshStatus(finished = true)
        val offline = RefreshStatus(finished = true, error = AppError.Network)
        val failed = RefreshStatus(finished = true, error = AppError.Server(503))

        assertNull(RefreshNoticeMapper.notice(RefreshStatus(refreshing = true), age = 5.hours, caughtUp = true))
        assertNull(RefreshNoticeMapper.notice(worked.started(), age = 5.hours, caughtUp = true))
        assertEquals(RefreshNotice.OFFLINE, RefreshNoticeMapper.notice(offline.started(), age = 5.hours, caughtUp = true))
        assertEquals(RefreshNotice.REFRESH_FAILED, RefreshNoticeMapper.notice(failed.started(), age = null, caughtUp = true))
        // With no refresh running it is the notice of how the last one ended, or of the age.
        assertEquals(RefreshNotice.OFFLINE, RefreshNoticeMapper.notice(offline, age = null, caughtUp = true))
        assertEquals(RefreshNotice.STALE, RefreshNoticeMapper.notice(worked, age = 5.hours, caughtUp = true))
        assertNull(RefreshNoticeMapper.notice(worked, age = 1.hours, caughtUp = true))
    }

    @Test
    fun `until the cache shows what a refresh fetched getting old is not said and a failure is`() {
        val worked = RefreshStatus(finished = true)
        val offline = RefreshStatus(finished = true, error = AppError.Network)

        assertNull(RefreshNoticeMapper.notice(worked, age = 5.hours, caughtUp = false))
        assertEquals(RefreshNotice.OFFLINE, RefreshNoticeMapper.notice(offline, age = 5.hours, caughtUp = false))
    }
}
