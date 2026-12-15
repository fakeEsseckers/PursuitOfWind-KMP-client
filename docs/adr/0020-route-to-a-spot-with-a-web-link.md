# 0020. Route to a spot with a web link

- Status: Accepted
- Date: 2026-12-15

## Context

The rider opens the app, sees that today is worth the drive and wants to go. The owner asked for one press from there to a route in Google Maps: a "Route" button on every GO card of Today and at the bottom of a spot's screen. The app knows the spot's coordinates; it does not read the rider's position for this ([ADR 0016](0016-the-riders-position-on-the-map.md): the position never leaves the device). The owner wants the app minimal: one press, nothing to choose.

## Decision

- **A web link.** The button opens `https://www.google.com/maps/dir/?api=1&destination=<lat>%2C<lng>` (the Google Maps URLs of `developers.google.com/maps/documentation/urls`). `routeLink` in `core/link` makes it from the spot's `GeoPoint`: plain decimal numbers with a dot, at most six decimals, never scientific notation and never by locale.
- **Only the destination.** No travel mode, no origin and no `dir_action`. Google Maps chooses the mode and starts from the device's own position, and shows the route without starting navigation. The owner chose this, so the app has no transport setting to keep. The rider's position is neither read nor sent by the app for this; the spot's own coordinates are the only thing in the link.
- **A platform service for opening it.** `LinkLauncher` in `core/platform` (`open(url): Boolean`, false when nothing could open it), shaped like `ShareLauncher` and bound in each platform's Koin module. Android starts an `ACTION_VIEW` intent from the visible activity, with no chooser and no package named; Android opens the Google Maps app when it is installed and enabled, otherwise a browser. iOS calls `UIApplication.openURL`, which does the same with a universal link: Google Maps if installed, else the browser. Not Apple Maps. The manifest has no `<queries>` entry: the app asks nothing of the package manager.
- **Where it is.** Today: a button on every GO card, under the facts of the window, as an intent and an effect the Route handles (the screen talks to its ViewModel through intents only). Spot detail: a button at the bottom of the screen, under "Add to mine" when that shows, for any spot with a known place, also while its forecast loads or failed. When `open` answers false, a snackbar on that screen says no app could open the route (`rememberRouteOpener` in `core/link`).

## Alternatives considered

- **A `google.navigation:` or `geo:` intent** — Android only, needs Google Maps installed or a chooser, and has no counterpart on iOS. The web link is one string for both platforms and falls back to a browser by itself.
- **A maps SDK or the Directions API** — a key, a quota, a server or a secret in the app, to draw what Google Maps already draws better.
- **A travel mode setting, or a mode in the link** — the owner decided against it; Google Maps picks.
- **Apple Maps on iOS** — the owner asked for Google Maps, and one link for both platforms keeps one rule and one set of tests. Not looked at on an iPhone.
- **Passing the rider's position as the origin** — would have the app read the position and put it in a link; Maps already knows it.

## Consequences

- Positive: one press from "worth going" to a route; the same link and the same tests on both platforms; nothing new to configure or keep.
- Positive: the only data that leaves the app is a spot's coordinates, which are already public in the catalog.
- Negative: where Google Maps takes the rider next (mode, start) is Google's choice, and the link depends on Google keeping the documented form.
- Negative: on iOS `openURL` answers after it returns, so `LinkLauncher` says true for any valid URL; a link nothing opens shows no message there.
- Not known: none of this has run on a phone. The Android intent, the iOS call, what a phone without Google Maps does and how the buttons look in both themes on a device were not looked at. The iOS implementation compiles (`compileKotlinIosArm64` and `compileKotlinIosSimulatorArm64`) and nothing more.
