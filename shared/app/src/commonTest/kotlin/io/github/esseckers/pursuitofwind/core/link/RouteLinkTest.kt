package io.github.esseckers.pursuitofwind.core.link

import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class RouteLinkTest {
    private val base = "https://www.google.com/maps/dir/?api=1&destination="

    @Test
    fun theLinkCarriesTheDestinationAndNothingElse() {
        val cases =
            listOf(
                Triple(54.5, 8.25, "54.5%2C8.25"),
                // Not exact in binary: 8.8131 is stored a hair below, and still comes out as written.
                Triple(54.4936, 8.8131, "54.4936%2C8.8131"),
                Triple(90.0, -180.0, "90%2C-180"),
                Triple(-33.8688, 151.2093, "-33.8688%2C151.2093"),
                Triple(35.123456, -120.654321, "35.123456%2C-120.654321"),
                Triple(-0.5, -179.999999, "-0.5%2C-179.999999"),
                Triple(0.0, 0.0, "0%2C0"),
                Triple(54.0, -8.0, "54%2C-8"),
                // Close to zero: Double.toString() would write 1.0E-5 here.
                Triple(0.00001, -0.000001, "0.00001%2C-0.000001"),
                Triple(0.0000001, -0.0000004, "0%2C0"),
                // More than six decimals round to six; a half, as far as a Double holds one, rounds away from zero.
                Triple(54.12345649, 8.1234565, "54.123456%2C8.123457"),
                Triple(-54.9999996, 179.9999996, "-55%2C180"),
            )
        for ((latitude, longitude, destination) in cases) {
            assertEquals(base + destination, routeLink(GeoPoint(latitude, longitude)), "$latitude, $longitude")
        }
    }

    @Test
    fun aPlaceThatIsNotFiniteHasNoLink() {
        assertFailsWith<IllegalArgumentException> { routeLink(GeoPoint(Double.NaN, 0.0)) }
        assertFailsWith<IllegalArgumentException> { routeLink(GeoPoint(0.0, Double.POSITIVE_INFINITY)) }
    }
}
