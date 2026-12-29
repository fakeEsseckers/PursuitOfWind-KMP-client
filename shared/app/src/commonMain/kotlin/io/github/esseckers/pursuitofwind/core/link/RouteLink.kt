package io.github.esseckers.pursuitofwind.core.link

import io.github.esseckers.pursuitofwind.data.model.GeoPoint

/**
 * The link that shows the way to [destination] in Google Maps (the Maps URLs, `api=1`). It carries the destination and
 * nothing else: no travel mode (Google Maps picks one), no start (Maps uses the device's own position, which the app never
 * reads for this) and no `dir_action` (the route is shown, not started). [destination] must be finite, as every spot's place is.
 */
internal fun routeLink(destination: GeoPoint): String = "https://www.google.com/maps/dir/?api=1&destination=${linkPlace(destination)}"
