package io.github.esseckers.pursuitofwind.feature.today.data.repository

import io.github.esseckers.pursuitofwind.core.AppFeatures
import io.github.esseckers.pursuitofwind.data.model.Outcome
import io.github.esseckers.pursuitofwind.data.model.Ride
import io.github.esseckers.pursuitofwind.data.repository.CrewRepository
import io.github.esseckers.pursuitofwind.data.repository.RideRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * The rides of the rider's crews, for Today. While the crew is switched off ([AppFeatures.crew]) it reads and fetches
 * nothing: the rides are empty and the rider has no crew, so no card lists or offers a ride and no crew error arises.
 */
internal class CrewRidesSource(
    private val features: AppFeatures,
    private val crews: CrewRepository,
    private val rides: RideRepository,
) {
    /** The rides of all the rider's crews, from the cache. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val ofCrews: Flow<RidesOfCrews> =
        if (!features.crew) {
            flowOf(RidesOfCrews(emptyList(), hasCrew = false))
        } else {
            crews.crews
                .map { cached -> cached.value.map { it.id } }
                .distinctUntilChanged()
                .flatMapLatest { ids ->
                    if (ids.isEmpty()) {
                        flowOf(RidesOfCrews(emptyList(), hasCrew = false))
                    } else {
                        combine(ids.map { id -> rides.rides(id).map { it.value } }) { lists ->
                            RidesOfCrews(lists.flatMap { it }, hasCrew = true)
                        }
                    }
                }
        }

    /** The crew list, then each crew's feed, which brings its rides up to date. Nothing while the crew is off. */
    suspend fun refresh(): List<Outcome<Unit>> {
        if (!features.crew) return emptyList()
        val list = crews.refreshCrews()
        return if (list is Outcome.Failure) {
            listOf(list)
        } else {
            crews.crews
                .first()
                .value
                .map { crews.sync(it.id) }
        }
    }
}

/** The rides of the crews the rider belongs to, and whether there is a crew at all. */
internal data class RidesOfCrews(
    val rides: List<Ride>,
    val hasCrew: Boolean,
)
