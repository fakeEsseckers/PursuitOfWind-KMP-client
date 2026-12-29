package io.github.esseckers.pursuitofwind.core.link

import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.test.fail

class PlaceReaderTest {
    private val beach = GeoPoint(54.6102, 8.3569)

    /** Seconds of an angle are about 30 m, so a place written in them comes back that close. */
    private val closeEnough = 0.0005

    private fun assertFinds(
        expected: GeoPoint,
        text: String,
    ) {
        val point = (readPlace(text) as? PlaceReading.Found)?.point ?: fail("Nothing found in: $text (${readPlace(text)})")
        val close = abs(point.latitude - expected.latitude) < closeEnough && abs(point.longitude - expected.longitude) < closeEnough
        assertTrue(close, "$text: expected $expected, found $point")
    }

    @Test
    fun coordinatesInEveryFormMapsWriteThem() {
        val cases =
            listOf(
                "54.6102, 8.3569",
                "54.6102,8.3569",
                "54.6102 8.3569",
                "54.6102; 8.3569",
                "54.6102\n8.3569",
                "  54.6102 , 8.3569  ",
                "54,6102, 8,3569",
                "54,6102 8,3569",
                "54,6102,8,3569",
                "+54.6102, +8.3569",
                "54.6102°, 8.3569°",
                "54.6102° N, 8.3569° E",
                "54.6102N 8.3569E",
                "N54.6102 E8.3569",
                "N 54.6102, E 8.3569",
                "8.3569E, 54.6102N",
                "54.6102° с. ш., 8.3569° в. д.",
                "54.6102 С 8.3569 В",
                "54°36'37\"N 8°21'25\"E",
                "54°36'36.7\"N 8°21'24.8\"E",
                "54°36′37″N, 8°21′25″E",
                "54° 36’ 37” N 8° 21’ 25” E",
                "N 54° 36' 37\" E 8° 21' 25\"",
                "54°36'37'' 8°21'25''",
                "54°36.612'N 8°21.414'E",
                "54°36′37″ с.ш. 8°21′25″ в.д.",
                "lat 54.6102, lon 8.3569",
                "Широта: 54.6102, долгота: 8.3569",
                "\u200E54.6102,\u00A08.3569\u200E",
            )
        for (text in cases) assertFinds(beach, text)
    }

    @Test
    fun theOtherSidesOfTheWorld() {
        val cases =
            listOf(
                "-33.8688, 151.2093" to GeoPoint(-33.8688, 151.2093),
                "\u221233.8688, 151.2093" to GeoPoint(-33.8688, 151.2093),
                "33.8688 S, 151.2093 E" to GeoPoint(-33.8688, 151.2093),
                "33.8688 Ю 151.2093 В" to GeoPoint(-33.8688, 151.2093),
                "27.9202 N 15.5474 W" to GeoPoint(27.9202, -15.5474),
                "27.9202, -15.5474" to GeoPoint(27.9202, -15.5474),
                "27°55'13\"N 15°32'51\"W" to GeoPoint(27.9202, -15.5474),
                "27.9202 с.ш. 15.5474 з.д." to GeoPoint(27.9202, -15.5474),
                // Longitude first, which only one order can be.
                "108.2772, 12.0231" to GeoPoint(12.0231, 108.2772),
                "0.001, -0.002" to GeoPoint(0.001, -0.002),
            )
        for ((text, point) in cases) assertFinds(point, text)
    }

    @Test
    fun twoNumbersAloneNeedOnlyOneDecimal() {
        assertFinds(GeoPoint(54.6, 8.3), "54.6, 8.3")
        assertFinds(GeoPoint(54.6, 8.3), "54,6 8,3")
        assertFinds(GeoPoint(54.61, 8.35), "N54.61 E8.35")
    }

    @Test
    fun linksThatCarryThePlace() {
        val cases =
            listOf(
                "https://www.google.com/maps/search/?api=1&query=54.6102%2C8.3569",
                "https://www.google.com/maps/search/?api=1&amp;query=54.6102%2C8.3569",
                "https://www.google.com/maps/dir/?api=1&destination=54.6102%2C8.3569",
                "https://maps.google.com/?q=54.6102,8.3569",
                "https://maps.google.com/maps?q=loc:54.6102+8.3569&z=14",
                "https://www.google.com/maps/@54.6102,8.3569,13z",
                // The place of the page wins over where its camera looks.
                "https://www.google.com/maps/place/Beach/@54.7000,8.4000,12z/data=!3m1!4b1!4m6!3m5!1s0x0:0x0!8m2!3d54.6102!4d8.3569!16s",
                "https://www.google.com/maps/place/54%C2%B036'36.7%22N+8%C2%B021'24.8%22E/",
                "https://maps.apple.com/?ll=54.6102,8.3569&q=Beach",
                "https://maps.apple.com/place?coordinate=54.6102,8.3569&name=Beach",
                "https://www.openstreetmap.org/?mlat=54.6102&mlon=8.3569#map=12/54.7000/8.4000",
                "https://www.openstreetmap.org/#map=14/54.6102/8.3569",
                "https://yandex.ru/maps/?ll=8.3569%2C54.6102&z=13",
                "https://yandex.com/maps/?ll=8.4000%2C54.7000&pt=8.3569,54.6102&z=13",
                "https://yandex.ru/maps/?whatshere%5Bpoint%5D=8.3569%2C54.6102&whatshere%5Bzoom%5D=14",
                "https://yandex.ru/maps/?text=54.6102%2C8.3569",
                "https://yandex.ru/maps/?rtext=55.75,9.61~54.6102,8.3569&rtt=auto",
                "https://2gis.ru/geo/8.3569%2C54.6102",
                "https://2gis.ru/firm/123?m=8.3569%2C54.6102%2F14",
                "https://waze.com/ul?ll=54.6102%2C8.3569&navigate=yes",
                "https://www.waze.com/live-map/directions?to=ll.54.6102%2C8.3569",
                "https://www.bing.com/maps?cp=54.6102~8.3569&lvl=14",
                "https://www.windy.com/54.6102/8.3569",
                "geo:54.6102,8.3569",
                "geo:0,0?q=54.6102,8.3569(Beach)",
                "google.com/maps?q=54.6102,8.3569",
            )
        for (link in cases) assertFinds(beach, link)
    }

    @Test
    fun aMessageIsReadWhole() {
        assertFinds(
            beach,
            "Погнали? Песчаная коса, сегодня 14:00–18:00, ветер 16–21 уз. Я выезжаю до 12:00.\n\n" +
                "Место: 54.6102, 8.3569\nhttps://www.google.com/maps/search/?api=1&query=54.6102%2C8.3569",
        )
        assertFinds(beach, "Wind 16.5, 21.5 today! Meet at 54.6102, 8.3569 (the north end).")
        assertFinds(beach, "Forecast: https://example.com/wind\nSpot: 54.6102, 8.3569")
        // The last line alone, as a messenger's preview copies it.
        assertFinds(beach, "Место: 54.6102, 8.3569")
    }

    @Test
    fun whatShareWritesIsReadBack() {
        val places =
            listOf(beach, GeoPoint(-33.868812, 151.209301), GeoPoint(27.5, -15.25), GeoPoint(12.0, 109.0), GeoPoint(-0.00012, 0.00034))
        for (point in places) {
            val written = readPlace(placeLink(point))
            assertEquals(PlaceReading.Found(point), written, placeLink(point))
        }
        assertEquals("54.6102, 8.3569", coordinatesText(beach))
        assertEquals("-33.86881, 151.2093", coordinatesText(GeoPoint(-33.868812, 151.209301)))
    }

    @Test
    fun aLinkThatDoesNotSayWhereItLeads() {
        val links =
            listOf(
                "https://maps.app.goo.gl/AbCdEf123456",
                "maps.app.goo.gl/AbCdEf123456",
                "https://goo.gl/maps/AbCdEf123456",
                "https://yandex.ru/maps/-/CDabcdEF",
                "https://maps.apple/p/AbCd.1234",
                "https://www.google.com/maps/search/?api=1&query=Sand+Spit",
                "geo:0,0?q=Sand+Spit",
                "Sand Spit https://maps.app.goo.gl/AbCdEf123456",
            )
        for (link in links) assertEquals(PlaceReading.LinkWithoutPlace, readPlace(link), link)
    }

    @Test
    fun theStartOfCoordinatesIsNotAMistake() {
        for (text in listOf(
            "",
            "  ",
            "5",
            "54.",
            "54.6102",
            "54.6102,",
            "54.6102, 8",
            "54.6102, -",
            "54°36'37\"N",
            "N54.6",
            "54.6102 с.ш.",
        )) {
            assertEquals(PlaceReading.Unfinished, readPlace(text), "\"$text\"")
        }
    }

    @Test
    fun textWithoutAPlace() {
        val texts =
            listOf(
                "Sand Spit",
                "Погнали завтра с 14:00 до 18:00, ветер 16–21 уз",
                "wind 16.5, 21.5 today",
                "С 14.00 В 18.00 у причала",
                // No place on Earth is there.
                "154.6102, 208.3569",
                "95.1234, 100.5678",
            )
        for (text in texts) assertIs<PlaceReading.NoPlace>(readPlace(text), text)
    }

    @Test
    fun aVeryLongTextIsReadOnlyToItsLimit() {
        val filler = "wind ".repeat(200_000)
        assertFinds(beach, "54.6102, 8.3569 $filler")
        assertEquals(PlaceReading.NoPlace, readPlace("$filler 54.6102, 8.3569"))
    }
}
