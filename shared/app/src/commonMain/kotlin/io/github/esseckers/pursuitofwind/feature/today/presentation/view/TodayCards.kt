package io.github.esseckers.pursuitofwind.feature.today.presentation.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import io.github.esseckers.pursuitofwind.core.designsystem.component.ConfidenceChip
import io.github.esseckers.pursuitofwind.core.designsystem.component.IconLine
import io.github.esseckers.pursuitofwind.core.designsystem.component.SpotChip
import io.github.esseckers.pursuitofwind.core.designsystem.component.VerdictBadge
import io.github.esseckers.pursuitofwind.core.designsystem.component.VerdictCard
import io.github.esseckers.pursuitofwind.core.designsystem.component.verdictPalette
import io.github.esseckers.pursuitofwind.core.designsystem.icon.AppIcons
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Sizes
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Spacing
import io.github.esseckers.pursuitofwind.core.domain.entity.RideRoleEntity
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.action_route
import io.github.esseckers.pursuitofwind.core.resources.action_route_description
import io.github.esseckers.pursuitofwind.core.resources.confidence_low_hint
import io.github.esseckers.pursuitofwind.core.resources.confidence_unknown_hint
import io.github.esseckers.pursuitofwind.core.resources.decimal_separator
import io.github.esseckers.pursuitofwind.core.resources.open_spot
import io.github.esseckers.pursuitofwind.core.resources.ride_you_ride
import io.github.esseckers.pursuitofwind.core.resources.today_im_going
import io.github.esseckers.pursuitofwind.core.resources.today_im_going_description
import io.github.esseckers.pursuitofwind.core.resources.today_kite
import io.github.esseckers.pursuitofwind.core.resources.today_leave_by
import io.github.esseckers.pursuitofwind.core.resources.today_leave_now
import io.github.esseckers.pursuitofwind.core.resources.today_more_windows
import io.github.esseckers.pursuitofwind.core.resources.today_next_go
import io.github.esseckers.pursuitofwind.core.resources.today_no_next_go
import io.github.esseckers.pursuitofwind.core.resources.today_no_rides
import io.github.esseckers.pursuitofwind.core.ui.DayLabel
import io.github.esseckers.pursuitofwind.core.ui.dayLabel
import io.github.esseckers.pursuitofwind.core.ui.dayReasonLabel
import io.github.esseckers.pursuitofwind.core.ui.formatKiteSize
import io.github.esseckers.pursuitofwind.core.ui.rideDriverText
import io.github.esseckers.pursuitofwind.core.ui.rideSeatsText
import io.github.esseckers.pursuitofwind.core.ui.windRangeText
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.engine.model.Confidence
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.engine.model.Verdict
import io.github.esseckers.pursuitofwind.feature.today.presentation.model.DayUi
import io.github.esseckers.pursuitofwind.feature.today.presentation.model.RideOfferUi
import io.github.esseckers.pursuitofwind.feature.today.presentation.model.RideUi
import io.github.esseckers.pursuitofwind.feature.today.presentation.model.SpotChipUi
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The answer for one day. Screen readers read the whole card as one item, and can jump between days as headings.
 * [onOpenSpot] opens the hourly forecast of a spot: tapping a GO card opens its spot, the spots listed on a card open
 * their own. A GO card with a crew offers "I'm going" ([onOfferRide]).
 */
@Composable
internal fun DayCard(
    day: DayUi,
    onOpenSpot: (SpotId) -> Unit,
    modifier: Modifier = Modifier,
    onOfferRide: (RideOfferUi) -> Unit = {},
    onOpenRoute: (GeoPoint) -> Unit = {},
) {
    val cardModifier =
        modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { heading() }
            .testTag("today.day.${day.date}")
    when (day) {
        is DayUi.Go -> GoCard(day, onOpenSpot, onOfferRide, onOpenRoute, cardModifier)
        is DayUi.NoGo -> NoGoCard(day, onOpenSpot, cardModifier)
    }
}

@Composable
private fun GoCard(
    day: DayUi.Go,
    onOpenSpot: (SpotId) -> Unit,
    onOfferRide: (RideOfferUi) -> Unit,
    onOpenRoute: (GeoPoint) -> Unit,
    modifier: Modifier = Modifier,
) {
    VerdictCard(
        verdict = Verdict.GO,
        modifier = modifier,
        onClick = { onOpenSpot(day.spotId) },
        onClickLabel = stringResource(Res.string.open_spot, day.spotName),
    ) {
        CardHeader(verdict = Verdict.GO, label = day.label)
        Column {
            Text(text = day.spotName, style = MaterialTheme.typography.titleLarge)
            Text(text = day.window.toString(), style = MaterialTheme.typography.headlineSmall)
            if (day.moreWindows.isNotEmpty()) {
                Text(
                    text = pluralStringResource(Res.plurals.today_more_windows, day.moreWindows.size, day.moreWindows.joinToString()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.testTag("today.more_windows.${day.date}"),
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            day.wind?.let { IconLine(icon = AppIcons.Wind, text = windRangeText(it.low, it.high, it.unit)) }
            day.kiteM2?.let { size ->
                val kite = formatKiteSize(size, decimalSeparator = stringResource(Res.string.decimal_separator).single())
                IconLine(icon = AppIcons.Kite, text = stringResource(Res.string.today_kite, kite))
            }
        }
        IconLine(
            icon = AppIcons.Clock,
            text = if (day.leaveNow) stringResource(Res.string.today_leave_now) else stringResource(Res.string.today_leave_by, day.leaveBy),
            style = MaterialTheme.typography.titleMedium,
        )
        ConfidenceChip(confidence = day.confidence)
        confidenceHint(day.confidence)?.let { Text(text = it, style = MaterialTheme.typography.bodyMedium) }
        if (day.alternatives.isNotEmpty()) {
            SpotChips(
                spots = day.alternatives,
                tag = { "today.alternative.${day.date}.${it.value}" },
                onOpenSpot = onOpenSpot,
            )
        }
        if (day.rides.isNotEmpty() || day.hasCrew || day.alternatives.isNotEmpty()) {
            HorizontalDivider(
                color = LocalContentColor.current.copy(alpha = DIVIDER_ALPHA),
                modifier = Modifier.testTag("today.divider.${day.date}"),
            )
            Rides(day, onOfferRide)
        }
        // Last on the card: one press from the answer to the way there.
        RouteButton(day, onOpenRoute)
    }
}

/** "Route": the way to the spot in a maps app. Its own press, so the card does not open the forecast. */
@Composable
private fun RouteButton(
    day: DayUi.Go,
    onOpenRoute: (GeoPoint) -> Unit,
) {
    val description = stringResource(Res.string.action_route_description, day.spotName)
    FilledTonalButton(
        onClick = { onOpenRoute(day.location) },
        modifier =
            Modifier
                .heightIn(min = Sizes.touchTarget)
                .semantics { contentDescription = description }
                .testTag("today.route.${day.date}"),
    ) {
        Icon(imageVector = AppIcons.Route, contentDescription = null, modifier = Modifier.size(Sizes.icon))
        Spacer(Modifier.width(Spacing.s))
        Text(text = stringResource(Res.string.action_route), style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun confidenceHint(confidence: Confidence): String? =
    when (confidence) {
        Confidence.LOW -> stringResource(Res.string.confidence_low_hint)
        Confidence.UNKNOWN -> stringResource(Res.string.confidence_unknown_hint)
        Confidence.HIGH, Confidence.MEDIUM -> null
    }

@Composable
private fun Rides(
    day: DayUi.Go,
    onOfferRide: (RideOfferUi) -> Unit,
) {
    if (day.rides.isEmpty() && day.hasCrew) {
        IconLine(icon = AppIcons.Car, text = stringResource(Res.string.today_no_rides), style = MaterialTheme.typography.bodyMedium)
    }
    day.rides.forEach { ride -> RideLine(ride) }
    day.offer?.let { offer ->
        val description = stringResource(Res.string.today_im_going_description, day.spotName)
        FilledTonalButton(
            onClick = { onOfferRide(offer) },
            modifier = Modifier.semantics { contentDescription = description }.testTag("today.offer.${day.date}"),
        ) {
            Text(text = stringResource(Res.string.today_im_going), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun RideLine(ride: RideUi) {
    Column(modifier = Modifier.testTag("today.ride.${ride.id}")) {
        val youDrive = ride.role == RideRoleEntity.DRIVER
        val driver = rideDriverText(ride.driverName, youDrive, ride.departed, ride.departAt)
        IconLine(icon = AppIcons.Car, text = driver, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium))
        // Seats no longer matter once the car has left.
        val seats =
            when {
                ride.departed -> null
                ride.role == RideRoleEntity.PASSENGER && !ride.pending -> stringResource(Res.string.ride_you_ride)
                else -> rideSeatsText(ride.seatsFree, ride.pending)
            }
        seats?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(start = Sizes.icon + Spacing.s),
            )
        }
    }
}

/** With one favorite spot the whole card opens it; with several, each spot is a chip that opens that spot. */
@Composable
private fun NoGoCard(
    day: DayUi.NoGo,
    onOpenSpot: (SpotId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val single = day.spots.singleOrNull()
    VerdictCard(
        verdict = Verdict.NO_GO,
        modifier = modifier,
        onClick = single?.let { { onOpenSpot(it.spotId) } },
        onClickLabel = single?.let { stringResource(Res.string.open_spot, it.spotName) },
    ) {
        CardHeader(verdict = Verdict.NO_GO, label = day.label)
        Text(
            text = stringResource(dayReasonLabel(day.reason, isToday = day.label == DayLabel.Today, rentalKites = day.rentalKites)),
            style = MaterialTheme.typography.titleMedium,
        )
        // One spot is not a chip: the whole card opens it.
        if (day.spots.size > 1) {
            SpotChips(
                spots = day.spots,
                tag = { "today.spot.${day.date}.${it.value}" },
                onOpenSpot = onOpenSpot,
            )
        }
        Text(
            text =
                day.nextGoDay?.let {
                    stringResource(
                        Res.string.today_next_go,
                        dayLabel(it, inSentence = true),
                    )
                } ?: stringResource(Res.string.today_no_next_go),
            // A hint: smaller than the spot chips and regular, still in the full content color so it stays readable.
            style = MaterialTheme.typography.bodySmall,
            color = verdictPalette(Verdict.NO_GO).onContainer,
        )
    }
}

/** The spots a card offers, one chip each with the name only; a chip's press is its own, not the card's. */
@Composable
private fun SpotChips(
    spots: List<SpotChipUi>,
    tag: (SpotId) -> String,
    onOpenSpot: (SpotId) -> Unit,
) {
    // Each chip is at least a touch target tall; the rows sit flush, so the pills show about 12 dp apart.
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s), itemVerticalAlignment = Alignment.CenterVertically) {
        spots.forEach { spot ->
            SpotChip(
                name = spot.spotName,
                onClickLabel = stringResource(Res.string.open_spot, spot.spotName),
                onClick = { onOpenSpot(spot.spotId) },
                modifier = Modifier.testTag(tag(spot.spotId)),
            )
        }
    }
}

/** Verdict on the left, the day on the right; they wrap onto two lines at large font sizes. */
@Composable
private fun CardHeader(
    verdict: Verdict,
    label: DayLabel,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        VerdictBadge(verdict = verdict)
        Text(text = dayLabel(label), style = MaterialTheme.typography.titleMedium)
    }
}

private const val DIVIDER_ALPHA = 0.2f
