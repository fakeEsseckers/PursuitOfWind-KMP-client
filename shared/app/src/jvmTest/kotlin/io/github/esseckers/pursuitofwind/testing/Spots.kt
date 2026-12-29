package io.github.esseckers.pursuitofwind.testing

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import io.github.esseckers.pursuitofwind.core.map.SpotMap
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.data.repository.SpotRepository
import io.github.esseckers.pursuitofwind.engine.model.Bearing
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import org.koin.core.KoinApplication
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

/**
 * Adds a spot of the rider through the app's own data layer, open to the wind of [STEADY_BREEZE]. The fake backend
 * numbers the spots it adds: the first one is `NORDSTRAND` of the fixtures, `spt_0001`.
 */
internal fun KoinApplication.addSpot(
    name: String = "Nordstrand Bay",
    drive: Duration = 2.hours,
    location: GeoPoint = GeoPoint(54.4936, 8.8131),
): Spot = runBlocking { koin.get<SpotRepository>().add(name, location, Bearing(240.0), drive, TimeZone.of("Europe/Berlin")).value() }

/** Waits until something tagged [tag] is on screen. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.waitForTag(
    tag: String,
    timeoutMillis: Long = 10_000L,
) = waitUntil(timeoutMillis = timeoutMillis) { onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }

/**
 * Adds a spot on the map that is on screen, as a rider does: the map moved until the pin stands on the beach, a tap on the
 * water, a name and "Save". The wind of [STEADY_BREEZE] is rideable there.
 */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.addSpotOnMap(
    graph: KoinApplication,
    name: String = "Sand Spit",
) {
    val map = graph.koin.get<SpotMap>() as ScriptedSpotMap
    waitForTag("map")
    runOnIdle { map.lookAt(GeoPoint(54.40, 8.60)) }
    onNodeWithTag("spotmap.here").performScrollTo().performClick()
    runOnIdle { map.tap(GeoPoint(54.40, 8.597)) }
    onNodeWithTag("spotmap.next").performScrollTo().performClick()
    onNodeWithTag("spotmap.name").performScrollTo().performTextInput(name)
    onNodeWithTag("spotmap.save").performScrollTo().performClick()
}
