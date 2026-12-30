# 0024. Which spots are in the forecast is the phone's choice, and the Spots tab edits again

- Status: Accepted; replaces "The Spots tab shows, it does not edit" in [0023](0023-a-spot-in-three-steps-and-sharing-as-text.md) and "every spot counts on Today" in [0022](0022-own-spots-only.md)
- Date: 2026-12-29

## Context

After [ADR 0022](0022-own-spots-only.md) every spot of the rider got an answer on Today and in the notifications. A rider who keeps a spot for a trip or for another season then reads about it every day, and the only way out was to delete it. After [ADR 0023](0023-a-spot-in-three-steps-and-sharing-as-text.md) a card of the Spots tab only showed the spot, and changing the drive took a form.

The owner tried the app on a phone and asked for two lists, the spots in the forecast and all of them, a switch between the two on each card, a small map with the spot's pin on the card, the route and sharing there in one tap, and the drive changed in place again. The refresh button had to go.

## Decision

**A spot is in the daily forecast unless the rider takes it out.** The choice is a set of spot ids in `LocalSettings` (`spotsLeftOut`), beside "I rent kites" ([ADR 0021](0021-rental-kites-are-a-device-setting.md)), and `SpotRepository.forecastChoice` gives the spots together with it. What is kept is the spots left out and not the ones chosen, so a new spot is in the forecast at once and a choice nobody made needs no record. It applies without a connection and is dropped with the account, with a change of user and when the spot is deleted on this phone. The id of one deleted elsewhere stays in the set and means nothing: ids are never used twice.

**Today and the notifications count only the spots in the forecast,** and only their forecasts are fetched. The spot's own screen and the map have all of them. When every spot is left out, Today says so and leads to the Spots tab. A spot taken back in is fetched as Today shows again when its cached forecast is as old as any other the screen would refresh.

**The Spots tab has two lists,** "In forecast" and "All spots", with the same card. It opens on the first, or on the second while no spot is in the forecast. The card has a small map with the pin (a tap opens the spot), the switch into the forecast and out of it, the route, "Share", a menu with "Change the spot" and "Delete the spot", the drive in steps saved at once, and the link to the hourly forecast. Deleting asks first, and "Undo" stays. The list is the one kept on the phone, read as the app starts, so the tab opens with it; it is fetched on a pull, and by the tab itself only when it never was; screen readers have a "Refresh" action on the title.

**The small map is the app's own live map in its preview mode,** the same drawing the spot's screen has: it takes no touches and shows one place. In the dark theme it uses the base map's dark style. Without a connection a plain strip with the pin stands in its place, and everything on the card works. The map library's credits cover most of a map this small, so they are off there. The larger maps keep them: they can be read on the spot's screen, which a tap on the small map opens, and their links work on the full map. We take the small map for a thumbnail, which the [attribution guidelines](https://osmfoundation.org/wiki/Licence/Attribution_Guidelines) of OpenStreetMap free from a credit; the [licence of OpenMapTiles](https://github.com/openmaptiles/openmaptiles/blob/master/LICENSE.md) knows no such exception and asks a product to credit it visibly, which the larger maps do.

**Changed on 2026-12-30, after the owner used it on a phone:** a tap on the small map changed the spot, as did a "Change" chip on it, and each map had its own credits. Now the map opens the spot, changing is in the menu, and the small map has no credits. A line with them under the list was tried the same day and taken out at the owner's word. The tab used to fetch the list each time it opened, with the pull-to-refresh indicator on top; the rider alone changes the spots and Today fetches them with the forecasts, so that is gone too.

## Alternatives considered

- **A field of the spot on the server** — the choice would survive a new phone, at the price of a change to the contract and the server for something one rider decides in one tap. Can be added later: an optional field is not a breaking change.
- **Keep the ids of the chosen spots** — a new spot would need a second write to get its first answer, and a lost write would hide it.
- **One list with a filter** — the rider asked for two lists by name, and a filter hides that the second one exists.
- **A still picture of the map (`MapSnapshotter`)** — cheaper to scroll, but one more platform API on each side, not yet tried here. Worth another look if a long list stutters on a phone.

## Consequences

- After the app is installed again, or on a second phone, every spot is in the forecast. Taking one out again is one tap.
- `SpotsViewModel` has its edits laid over the cache and "Saving…" back, which 0023 had removed.
- Each card on the screen draws a map of its own. The list builds only the cards in sight.
- Not run on a phone or a simulator when this was written: how the small maps scroll and look has to be seen there.
