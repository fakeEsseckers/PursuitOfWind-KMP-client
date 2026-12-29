package io.github.esseckers.pursuitofwind.core.link

import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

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
                "54.6102 North, 8.3569 East",
                "54.6102° северной широты, 8.3569° восточной долготы",
                "Latitude: 54.6102 N, Longitude: 8.3569 E",
                "Lat. N 54.6102, Lon. E 8.3569",
                "Longitude: 8.3569, Latitude: 54.6102",
                "долгота 8.3569 широта 54.6102",
                "\u0665\u0664.\u0666\u0661\u0660\u0662, \u0668.\u0663\u0665\u0666\u0669",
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
                "Latitude: 27.9202 N, Longitude: 15.5474 W" to GeoPoint(27.9202, -15.5474),
                "27.9202 North, 15.5474 West" to GeoPoint(27.9202, -15.5474),
                "33.8688 South, 151.2093 East" to GeoPoint(-33.8688, 151.2093),
                "Широта 33.8688 Ю, долгота 151.2093 В" to GeoPoint(-33.8688, 151.2093),
                "33.8688 южной широты, 151.2093 восточной долготы" to GeoPoint(-33.8688, 151.2093),
                "Beach at S33.8688 E151.2093, see you" to GeoPoint(-33.8688, 151.2093),
                // Longitude first, which only one order can be.
                "108.2772, 12.0231" to GeoPoint(12.0231, 108.2772),
                "0.001, -0.002" to GeoPoint(0.001, -0.002),
            )
        for ((text, point) in cases) assertFinds(point, text)
    }

    @Test
    fun aSideThatCannotBeReadIsNoPlaceAndNeverTheOtherSide() {
        val texts =
            listOf(
                "33.8688 S, 151.2093",
                "33.8688, 151.2093 S",
                "S 33.8688, 151.2093",
                "33.8688s, 151.2093e",
                "s33.8688, 151.2093",
                "27.9202, 15.5474 W",
                "27.9202, 15.5474 w",
                "27.9202 (N), 15.5474 (W)",
                "27.9202, 15.5474 (W)",
                "27.9202 N, 15.5474 O",
                "27.9202, 15.5474 O",
                "27.9202, 15.5474 west",
                "33.8688 ю, 151.2093 в",
                "27.9202, 15.5474 з.д.",
                "E 8.3569, 54.6102",
                "8.3569, 54.6102 N",
                "54.6102 - 8.3569",
                "33°52'08\" s 151°12'33\" e",
                "S 33°52'08\", 151°12'33\"",
                "27°55'13\", 15°32'51\" W",
                "54°75'10\" N 8°21'25\" E",
            )
        for (text in texts) assertNull((readPlace(text) as? PlaceReading.Found)?.point, text)
    }

    @Test
    fun aWordNextToThePlaceIsNotASide() {
        assertFinds(beach, "Стартуем в 54.6102, 8.3569 в 14:00")
        assertFinds(beach, "Коса 54.6102, 8.3569 с ветром")
        assertFinds(beach, "Beach 54.6102, 8.3569 east of the pier")
        assertFinds(beach, "West beach: 54.6102, 8.3569, south of the pier")
    }

    @Test
    fun aRouteLeadsToItsEndAndNeverToItsStart() {
        val links =
            listOf(
                "https://www.google.com/maps/dir/54.1000,8.1000/54.6102,8.3569/",
                "https://www.google.com/maps/dir/54.1000,8.1000/54.6102,8.3569/@54.3000,8.2000,10z/data=!3m1!4b1",
                "https://www.google.com/maps/dir//54.6102,8.3569/@54.3000,8.2000,10z",
                "https://www.google.com/maps/dir/Home/54%C2%B036'36.7%22N+8%C2%B021'24.8%22E/@54.3000,8.2000,10z",
                "https://www.google.com/maps/dir/?api=1&origin=54.1000,8.1000&destination=54.6102%2C8.3569",
                "https://maps.apple.com/?saddr=54.1000,8.1000&daddr=54.6102,8.3569",
                "https://www.openstreetmap.org/directions?engine=osrm_car&route=54.1000%2C8.1000%3B54.6102%2C8.3569#map=9/54.3000/8.2000",
                "https://www.openstreetmap.org/directions?from=54.1000%2C8.1000&to=54.6102%2C8.3569",
                "https://yandex.ru/maps/?ll=8.2000%2C54.3000&rtext=54.1000%2C8.1000~54.6102%2C8.3569&rtt=auto",
                "https://2gis.ru/city/directions/points/8.1000%2C54.1000%7C8.3569%2C54.6102%3B123?m=8.2000%2C54.3000%2F10",
                "https://2gis.ru/routeSearch/rsType/car/from/8.1000,54.1000/to/8.3569,54.6102",
            )
        for (link in links) assertFinds(beach, link)
        val named =
            listOf(
                "https://www.google.com/maps/dir/54.1000,8.1000/Sand+Spit/@54.3000,8.2000,10z",
                "https://www.google.com/maps/dir/?api=1&origin=54.1000,8.1000&destination=Sand+Spit",
                "https://yandex.ru/maps/?rtext=54.1000%2C8.1000~",
                "https://www.google.com/maps/dir/54.1000,8.1000//@54.3000,8.2000,10z",
                "https://www.google.com/maps/dir/?api=1&origin=54.1000,8.1000",
                "https://maps.apple.com/?saddr=54.1000,8.1000",
                "https://www.openstreetmap.org/directions?from=54.1000%2C8.1000",
                "https://2gis.ru/routeSearch/rsType/car/from/8.1000,54.1000",
            )
        for (link in named) assertEquals(PlaceReading.LinkWithoutPlace, readPlace(link), link)
    }

    @Test
    fun aSideOfTheWorldInAnotherLanguageIsNotReadPast() {
        for (text in listOf("27.9202, 15.5474 Oeste", "33.8688, 18.4233 sud", "Sur 33.8688, 18.4233", "15.5474, 27.9202 Norte")) {
            assertEquals(PlaceReading.NoPlace, readPlace(text), text)
        }
        assertFinds(beach, "Le spot est 54.6102, 8.3569")
    }

    @Test
    fun aHostileTextIsReadInNoTime() {
        val texts =
            listOf(
                "N5" + " ".repeat(3_000) + "x",
                "5" + " ".repeat(3_000),
                "a.".repeat(2_000),
                "5 ".repeat(2_000),
                "5.1111 ".repeat(500),
                "N5°5'".repeat(700),
                "\u03C6 ".repeat(2_000),
                "a".repeat(4_000),
                "https://" + "a.".repeat(1_900) + "/",
                "https://example.com/" + "5.1111,".repeat(500),
            )
        // Seconds, not milliseconds, so that a busy machine does not fail it; what it guards against takes minutes.
        for (text in texts) assertTrue(measureTime { readPlace(text) } < 5.seconds, text.take(20))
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
                "https://maps.google.com/?q=54.6102,8.3569.",
                "(https://maps.google.com/?q=54.6102,8.3569)",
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
        // The line of a message without its link is a place too, whatever the decimals.
        for (point in listOf(beach, GeoPoint(54.61, 8.35), GeoPoint(-12.0, 109.0))) assertFinds(point, "Spot: ${coordinatesText(point)}")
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
                "https://example.com/?m=12,5",
                "https://example.com/?to=12,5",
                "https://example.com/?text=12,5",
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
                "Up to 10,000 or 15,000 people",
                "Цена 12,500 - 13,750 руб",
                "Сезон 10.2026 - 12.2026",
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
