package id.esseckers.pursuitofwind.data.repository

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import id.esseckers.pursuitofwind.contract.WindReportDto
import id.esseckers.pursuitofwind.data.fake.NetworkMode
import id.esseckers.pursuitofwind.data.model.AppError
import id.esseckers.pursuitofwind.data.model.WindAnswer
import id.esseckers.pursuitofwind.data.model.errorOrNull
import id.esseckers.pursuitofwind.engine.model.SpotId
import id.esseckers.pursuitofwind.engine.model.WindSpeed
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** The questions kept for the rider: when they are due, and when they go. */
class WindReportRepositoryTest {
    @Test
    fun `a session is due from its time on until the rider no longer remembers the wind`() =
        runTest {
            world {
                val alex = device()
                alex.reports.plan(sandbank).value()

                assertEquals(emptyList(), alex.reports.due().value())
                clock.set(sandbank.askAt - 1.minutes)
                assertEquals(emptyList(), alex.reports.due().value())
                clock.set(sandbank.askAt)
                assertEquals(listOf(sandbank), alex.reports.due().value())
                clock.set(sandbank.end + 3.days - 1.minutes)
                assertEquals(listOf(sandbank), alex.reports.due().value())
                clock.set(sandbank.end + 3.days)
                assertEquals(emptyList(), alex.reports.due().value())
            }
        }

    @Test
    fun `setting out again for the same session keeps the newer window and other sessions stay`() =
        runTest {
            world {
                val alex = device()
                val moved = sandbank.copy(start = sandbank.start + 1.hours, end = sandbank.end + 1.hours, windHigh = WindSpeed(12.0))
                val elsewhere = sandbank.copy(spotId = SpotId("spt_0002"), askAt = sandbank.askAt + 1.minutes)
                val nextDay = sandbank.copy(start = sandbank.start + 1.days, end = sandbank.end + 1.days, askAt = sandbank.askAt + 1.days)
                listOf(nextDay, elsewhere, sandbank, moved).forEach { alex.reports.plan(it).value() }

                clock.set(nextDay.askAt)

                assertEquals(listOf(moved, elsewhere, nextDay), alex.reports.due().value())
            }
        }

    @Test
    fun `who rode at one spot is not asked about another at the same time and who did not still is`() =
        runTest {
            world {
                val alex = device()
                // Signed in, as anyone with a spot is: signing in as a new user would start over without the questions.
                alex.addSpot()
                val elsewhere = sandbank.copy(spotId = SpotId("spt_0002"), start = sandbank.end - 1.hours, end = sandbank.end + 3.hours)
                val later = sandbank.copy(spotId = SpotId("spt_0003"), start = sandbank.end, end = sandbank.end + 3.hours)
                clock.set(sandbank.askAt)
                listOf(sandbank, elsewhere, later).forEach { alex.reports.plan(it).value() }

                alex.reports.answer(sandbank, WindAnswer.DID_NOT_RIDE).value()
                assertEquals(listOf(elsewhere, later), alex.reports.due().value())

                alex.reports.plan(sandbank).value()
                alex.reports.answer(sandbank, WindAnswer.AS_FORECAST).value()
                assertEquals(listOf(later), alex.reports.due().value())
            }
        }

    @Test
    fun `another user starts with no question and none of the answers`() =
        runTest {
            val sent = mutableListOf<WindReportDto>()
            world {
                val alex = device(recording(this@runTest, sent))
                val spot = alex.addSpot()
                clock.set(sandbank.askAt)
                alex.reports.plan(sandbank).value()
                server.networkMode = NetworkMode.OFFLINE
                alex.reports.answer(sandbank.copy(spotId = spot.id, start = sandbank.start - 1.days), WindAnswer.DID_NOT_RIDE).value()
                server.networkMode = NetworkMode.NORMAL

                alex.settings.switchOwner("usr_9999")
                alex.reports.sendAnswers().value()

                assertEquals(emptyList(), alex.reports.due().value())
                assertEquals(emptyList(), sent)
            }
        }

    @Test
    fun `an entry that cannot be read is left out and the others stay`() =
        runTest {
            world {
                val alex = device()
                val other = sandbank.copy(spotId = SpotId("spt_0002"))
                listOf(sandbank, other).forEach { alex.reports.plan(it).value() }
                clock.set(sandbank.askAt)
                alex.settingsFile.edit { it[PLANNED] = it[PLANNED]!!.replaceFirst("\"windLowMps\":8.23", "\"windLowMps\":\"calm\"") }
                alex.settingsFile.edit { it[UNSENT] = """[{"spotId":"spt_0001","key":"k","report":{"answer":"MAYBE"}}, 7]""" }

                assertEquals(listOf(other), alex.reports.due().value())
                alex.reports.sendAnswers().value()
                assertEquals(0, alex.network.apiSends.size)

                alex.settingsFile.edit { it[PLANNED] = "not json" }
                assertEquals(emptyList(), alex.reports.due().value())
            }
        }

    @Test
    fun `a full or unreadable disk is a storage failure and the question stays`() =
        runTest {
            world {
                val alex = device()
                alex.reports.plan(sandbank).value()
                clock.set(sandbank.askAt)
                alex.disk.full = true

                assertEquals(AppError.Storage, alex.reports.plan(sandbank).errorOrNull())
                assertEquals(AppError.Storage, alex.reports.answer(sandbank, WindAnswer.WEAKER).errorOrNull())
                assertEquals(0, alex.network.apiSends.size)
                assertEquals(listOf(sandbank), alex.reports.due().value())

                alex.disk.unreadable = true
                assertEquals(AppError.Storage, alex.reports.due().errorOrNull())
            }
        }

    private companion object {
        val PLANNED = stringPreferencesKey("planned_sessions")
        val UNSENT = stringPreferencesKey("unsent_wind_reports")
    }
}
