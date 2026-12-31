package id.esseckers.pursuitofwind.data.repository

import id.esseckers.pursuitofwind.contract.WindAnswerDto
import id.esseckers.pursuitofwind.contract.WindReportDto
import id.esseckers.pursuitofwind.data.fake.NetworkMode
import id.esseckers.pursuitofwind.data.model.WindAnswer
import id.esseckers.pursuitofwind.engine.model.SpotId
import io.ktor.client.engine.mock.toByteArray
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days

/** The answers about the wind on their way to the server, also without a connection. */
class WindReportSendingTest {
    @Test
    fun `an answer reaches the server once and the rider is not asked again`() =
        runTest {
            val sent = mutableListOf<WindReportDto>()
            world {
                val alex = device(recording(this@runTest, sent))
                val session = sandbank.copy(spotId = alex.addSpot().id)
                alex.reports.plan(session).value()
                clock.set(session.askAt)

                alex.reports
                    .answer(
                        alex.reports
                            .due()
                            .value()
                            .single(),
                        WindAnswer.WEAKER,
                    ).value()
                alex.reports.sendAnswers().value()

                assertEquals(emptyList(), alex.reports.due().value())
                assertEquals(listOf(WindReportDto(session.start, session.end, 8.23, 10.81, WindAnswerDto.WEAKER)), sent)
            }
        }

    @Test
    fun `an answer given offline is kept and sent when the server is there again`() =
        runTest {
            val sent = mutableListOf<WindReportDto>()
            world {
                val alex = device(recording(this@runTest, sent))
                val session = sandbank.copy(spotId = alex.addSpot().id)
                val nextDay = session.copy(start = session.start + 1.days, end = session.end + 1.days)
                server.networkMode = NetworkMode.OFFLINE

                alex.reports.answer(session, WindAnswer.STRONGER).value()
                alex.reports.answer(nextDay, WindAnswer.DID_NOT_RIDE).value()
                assertEquals(emptyList(), sent)
                server.networkMode = NetworkMode.NORMAL
                alex.reports.sendAnswers().value()

                assertEquals(listOf(WindAnswerDto.STRONGER, WindAnswerDto.DID_NOT_RIDE), sent.map { it.answer })
                alex.reports.sendAnswers().value()
                assertEquals(2, sent.size)
            }
        }

    @Test
    fun `an answer about a spot the server no longer has is dropped and the next one is sent`() =
        runTest {
            val sent = mutableListOf<WindReportDto>()
            world {
                val alex = device(recording(this@runTest, sent))
                val spot = alex.addSpot()
                server.networkMode = NetworkMode.OFFLINE
                alex.reports.answer(sandbank.copy(spotId = SpotId("spt_gone")), WindAnswer.WEAKER).value()
                alex.reports.answer(sandbank.copy(spotId = spot.id), WindAnswer.AS_FORECAST).value()
                server.networkMode = NetworkMode.NORMAL

                alex.reports.sendAnswers().value()
                alex.reports.sendAnswers().value()

                assertEquals(listOf(WindAnswerDto.AS_FORECAST), sent.map { it.answer })
            }
        }

    @Test
    fun `an answer the server fails on does not hold up the others and is sent later`() =
        runTest {
            val sent = mutableListOf<WindReportDto>()
            var failing = true
            world {
                val engine =
                    recording(this@runTest, sent) { request ->
                        failing && "WEAKER" in request.body.toByteArray().decodeToString()
                    }
                val alex = device(engine)
                val session = sandbank.copy(spotId = alex.addSpot().id)
                val nextDay = session.copy(start = session.start + 1.days, end = session.end + 1.days)
                server.networkMode = NetworkMode.OFFLINE
                alex.reports.answer(session, WindAnswer.WEAKER).value()
                alex.reports.answer(nextDay, WindAnswer.STRONGER).value()
                server.networkMode = NetworkMode.NORMAL

                alex.reports.sendAnswers().value()
                assertEquals(listOf(WindAnswerDto.STRONGER), sent.map { it.answer })
                failing = false
                alex.reports.sendAnswers().value()

                assertEquals(listOf(WindAnswerDto.STRONGER, WindAnswerDto.WEAKER), sent.map { it.answer })
            }
        }

    @Test
    fun `an answer that could not be sent for a month is dropped`() =
        runTest {
            val sent = mutableListOf<WindReportDto>()
            world {
                val alex = device(recording(this@runTest, sent))
                val old = sandbank.copy(spotId = alex.addSpot().id)
                val recent = old.copy(start = old.start + 1.days, end = old.end + 1.days)
                server.networkMode = NetworkMode.OFFLINE
                alex.reports.answer(old, WindAnswer.WEAKER).value()
                alex.reports.answer(recent, WindAnswer.STRONGER).value()
                server.networkMode = NetworkMode.NORMAL

                clock.set(old.end + 30.days)
                alex.reports.sendAnswers().value()

                assertEquals(listOf(WindAnswerDto.STRONGER), sent.map { it.answer })
                assertEquals(emptyList(), alex.settings.unsentWindReports())
            }
        }
}
