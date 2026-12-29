package io.github.esseckers.pursuitofwind.feature.today.presentation.mapper

import io.github.esseckers.pursuitofwind.core.link.PlaceReading
import io.github.esseckers.pursuitofwind.core.link.placeMessage
import io.github.esseckers.pursuitofwind.core.link.readPlace
import io.github.esseckers.pursuitofwind.core.ui.TimeRange
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.engine.model.Verdict.GO
import io.github.esseckers.pursuitofwind.feature.today.presentation.model.WindRange
import io.github.esseckers.pursuitofwind.feature.today.presentation.preview.TodayPreviewData
import kotlinx.coroutines.test.runTest
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** The messages "Share" sends, word by word, in both languages, and that the app reads the place back out of each. */
class SessionMessageTest {
    private val systemLocale = Locale.getDefault()
    private val day = TodayPreviewData.saturdayOn.copy(location = GeoPoint(54.6102, 8.3569))

    @BeforeTest
    fun english() {
        Locale.setDefault(Locale.ENGLISH)
    }

    @AfterTest
    fun restoreLocale() {
        Locale.setDefault(systemLocale)
    }

    private fun assertLeadsToTheSpot(message: String) = assertEquals(PlaceReading.Found(GeoPoint(54.6102, 8.3569)), readPlace(message))

    @Test
    fun `a GO day says the spot, the hours, the wind, when the rider leaves and where it is`() =
        runTest {
            val message = sessionMessage(day)

            assertEquals(
                """
                Up for a session? Nordstrand Bay, Saturday 13:00–17:00, wind 18–22 kn. I’m leaving by 10:30.

                Spot: 54.6102, 8.3569
                https://www.google.com/maps/search/?api=1&query=54.6102%2C8.3569
                """.trimIndent(),
                message,
            )
            assertLeadsToTheSpot(message)
        }

    @Test
    fun `in Russian it reads as a Russian message`() =
        runTest {
            Locale.setDefault(Locale.forLanguageTag("ru"))

            val message = sessionMessage(day)

            assertEquals(
                """
                Погнали? Nordstrand Bay, суббота 13:00–17:00, ветер 18–22 уз. Я выезжаю до 10:30.

                Место: 54.6102, 8.3569
                https://www.google.com/maps/search/?api=1&query=54.6102%2C8.3569
                """.trimIndent(),
                message,
            )
            assertLeadsToTheSpot(message)
        }

    @Test
    fun `one wind is one number, a rider who has to go says so, and without a wind the sentence does without`() =
        runTest {
            val steady = sessionMessage(day.copy(wind = day.wind?.let { WindRange(20, 20, it.unit) }, leaveNow = true))
            val unknown = sessionMessage(day.copy(wind = null))

            assertEquals("Up for a session? Nordstrand Bay, Saturday 13:00–17:00, wind 20 kn. I’m leaving now.", steady.lines().first())
            assertEquals("Up for a session? Nordstrand Bay, Saturday 13:00–17:00. I’m leaving by 10:30.", unknown.lines().first())
        }

    @Test
    fun `the kite of the rider stays out of the message, and so do the other windows and spots`() =
        runTest {
            val message = sessionMessage(day.copy(moreWindows = listOf(TimeRange("09:00", "11:00"))))

            for (own in listOf("m²", "09:00", "Lake Weiss")) assertFalse(own in message, message)
        }

    @Test
    fun `a spot without a session is its name and its place`() =
        runTest {
            val message = placeMessage("Nordstrand Bay", GeoPoint(54.6102, 8.3569))

            assertEquals(
                """
                Nordstrand Bay
                Spot: 54.6102, 8.3569
                https://www.google.com/maps/search/?api=1&query=54.6102%2C8.3569
                """.trimIndent(),
                message,
            )
            assertLeadsToTheSpot(message)
        }
}
