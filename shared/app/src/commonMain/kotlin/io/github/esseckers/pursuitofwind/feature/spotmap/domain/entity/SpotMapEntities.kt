package io.github.esseckers.pursuitofwind.feature.spotmap.domain.entity

import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.engine.model.Bearing
import kotlin.time.Duration

/**
 * What the map shows, as cached right now: the rider's [spots], and the longest drive of their profile ([maxDrive], null
 * while no profile is cached), which a new spot's default drive is capped at.
 */
internal data class SpotMapSnapshotEntity(
    val spots: List<Spot>,
    val maxDrive: Duration? = null,
)

/**
 * What the rider says about a spot, a new one or one being changed: its [name], where it is, where its [water] lies from
 * there, and the [drive] to it from home.
 */
internal data class SpotFormEntity(
    val name: String,
    val location: GeoPoint,
    val water: Bearing,
    val drive: Duration,
)
