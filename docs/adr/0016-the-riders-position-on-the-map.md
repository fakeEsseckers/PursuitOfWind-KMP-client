# 0016. The rider's position on the map

- Status: Accepted
- Date: 2026-12-13

## Context

A rider who opens a map of spots usually wants the ones near them, and a rider who adds a spot is often standing at it. Until now every map opened where the rider's own spots are, or on the whole world, and had no way to show where the rider is. [ADR 0013](0013-riders-add-spots-on-a-map.md) planned a "my location" tap; it was never built.

Three screens draw a map: the map where a spot is added or changed, the spot picker's map view and the Spots tab's map view. They need the same rules for the same permission, and features do not import each other ([ADR 0008](0008-mvi-presentation-in-feature-packages.md)). The position is personal data: it must not leave the phone.

## Decision

- **A "My location" button on every map**, at the top end of the map under the map's own controls (its compass). A tap shows the rider's position and moves the camera there. It sits clear of everything the screens put at the bottom (notices, panels, "Done", "Add a spot", the credits).
- **The permission is a platform service**, `LocationPermission` in `core/platform`, shaped like `NotificationPermission`: whether it is granted, a request, the app's settings. Android asks for the approximate and the precise permission together and takes either; iOS asks for "when in use" through `CLLocationManager`. Tests bind a scripted one.
- **The position comes from MapLibre Compose's `location` module** (`rememberLocationState`, `LocationIndicatorLayer`, already on the classpath through `maplibre-compose`), not from code of our own. The library reads and draws the position and also has its own `LocationState.requestPermission()` with an Android requester. The app does not use it: the app owns the question (when it comes up, the one-time memory of having asked, the notice with a button to the settings), so it asks through its own `LocationPermission` and turns the position on only after the permission is granted.
- **The map carries a decision, not a position.** `SpotMapUi.position` says whether the position shows and whether the camera still has to go to it; the map answers once (`onCentered`) when it went, or when no position came within 12 seconds or the phone says there is none. The screen clears the request, so it happens once per request, and a map redrawn later does not move again. The decision is a function of its own (`centerOnRider`, tested on virtual time); the composable is a thin shell around it. Only "location services are off" ends the wait at once; any other reason for no position (no fix yet, permission still being applied) waits out the 12 seconds.
- **The rules live in `core/location`**, plain Kotlin shared by the three ViewModels: `MyLocation` (what to ask and when), `MyLocationReducer` (what the answer means for the screen) and `MyLocationDriver` (the work, ended with `launchFinishing`). Each feature only wraps the shared intent and result.
- **A map that opens asks once, ever.** A map that was not opened for a particular spot goes to the rider when the permission is granted; when the rider was never asked, it asks, and remembers that it asked as a device setting in the data layer (`PreferencesRepository.claimLocationAsk`, one atomic write, kept when another user's data replaces the cache); after a refusal it opens as it always did. The question comes up when the map is actually showing: on the Spots tab and the picker, which have a list view as well, it waits until the rider switches to the map (or the base map recovers from an error). The "asked once" claim is spent when the app decides to ask, whether or not a dialog could show; from then on only the button asks, as the platform has no way to hand the claim back. A map opened on a particular spot opens on that spot and asks nothing. This is the owner's choice: it puts the question at the moment the rider first sees a map of places, at the price of a system dialog on a screen of onboarding.
- **The button is the rider's own call.** It asks whenever the app may not read the position, as often as the system lets it. A refusal says so in a short notice with a button to the app's settings; a missing position (location services off, no fix) says so, and nothing moves.
- **Coming back from the system's settings** the screen reads the permission again (on every return to the foreground). A grant shows the rider and clears a refusal notice that is no longer true, without moving the camera; a withdrawal hides the rider.
- **The position stays on the device.** It is read by the map, drawn, and used to move the camera. It is not sent to the server, not stored, not logged, and not part of any state or contract type. The manifest and `Info.plist` say what it is for.

## Alternatives considered

- **Read the position ourselves and pass it to the map** — works on both platforms, but means two platform location APIs and our own handling of fixes, accuracy and updates, for what the library already does.
- **Ask when the rider taps the button only** — the least intrusive, and what ADR 0013 planned; the owner prefers that a map opens on the rider the first time.
- **Ask on every map open until the rider answers** — a rider who refuses would be asked on every screen.
- **Keep "asked" in the ViewModel or in memory** — it would ask again after the process ends.
- **A zoom-style control built into the map drawing** — one place for the button, but the notice, the permission and the tests could not reach it.

## Consequences

- Positive: three maps behave the same, and one set of tests covers the rules.
- Positive: the position never reaches the server, the cache or the logs.
- Negative: the first map the rider sees on a fresh install shows a system dialog over it, also during onboarding (the spot picker is its last step).
- Negative: a rider who refused once is asked again only through the button; a refusal made in the system dialog of an older Android version can only be undone in the settings, which the notice offers.
- Negative: the camera's move to the rider can race with the map's first fit to the spots; whichever finishes last wins. A request the map made on its own (opened) is dropped when the rider moves the map by hand (`CameraMoveReason.Gesture`), so the camera does not jump under their finger; a tap on the button is the rider's wish and is never dropped by a gesture.
- Android: if the activity is recreated (rotation) while the system's dialog is up, the request is registered again under the same key on the new activity (`PermissionDialog`), so the question ends and the answer is read back from the system. The notification permission asks through the same helper since 2026-12-13; before that a rotation during its dialog left the request waiting for ever. This path was checked by reading the code only: there is no Android host test set-up in `:shared:app`, and it is for the owner's emulator (rotate while the dialog is up).
- Not verified here: the iOS implementation compiles (`compileKotlinIosArm64` and `compileKotlinIosSimulatorArm64` pass; klib only, the framework is not linked and nothing was run), but it has not run on a simulator or device. Also unverified: the real map drawing the position, the system's permission dialogs, the recreation path above and a real GPS fix. The library's `LocationState` was used from its bytecode and documentation; the first run on a device and a simulator is the check.
- Revisit when: the spot's own screen gets a map preview (it opens on the spot and asks nothing, as a map for a particular spot does), or when a feature needs the position itself (nearest spot, drive time): that needs a reading of its own and a new decision about privacy.

## Update: the spot's own screen has a map preview (2026-12-13)

The "Revisit when: the spot's own screen gets a map preview" above is done. The preview is the same `SpotMap` in a preview mode (`SpotMapUi.preview`): the base map with the spot's pin and the arrow to its water, no gestures, no controls (only the map's credits stay), no position and no question about it. The screen around it makes it one tap, which opens the app's map on that spot (`SpotMap(showing = id)`); that map starts on the spot, has it chosen, and does not ask for the location on opening, as this ADR says of a map for a particular spot. The "My location" button still works there. A new decision about privacy is not needed: the preview reads nothing of the rider's.

Review follow-up (2026-12-13): the click target is a transparent box laid over the map, not a click on the map's parent, because on a device the map is a platform view that takes the touches that reach it. The map under the box gets none. On Android the preview's map is drawn into a texture (`AndroidRenderMode.Texture`, set in the Android Koin binding) and not into a surface, which would not follow the rounded corners or a scroll. How the preview takes touches, how it clips and how it scrolls were not run: they are for the owner's emulator and simulator.
