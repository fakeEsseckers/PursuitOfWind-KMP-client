package io.github.esseckers.pursuitofwind.feature.spots.domain.entity

import io.github.esseckers.pursuitofwind.data.model.Cached
import io.github.esseckers.pursuitofwind.data.model.MySpot
import io.github.esseckers.pursuitofwind.data.model.Spot

/**
 * What the Spots tab shows, as cached right now: the followed [spots], and the signed-in rider ([riderId], null before
 * the first sign-in), who may change the spots they added; and the whole [catalog] of spots, which the map shows with
 * the followed ones standing out.
 */
internal data class SpotsSnapshotEntity(
    val spots: Cached<List<MySpot>>,
    val riderId: String?,
    val catalog: Cached<List<Spot>>,
)
