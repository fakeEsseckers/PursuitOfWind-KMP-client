# Working notes

Notes of the current stretch of work, kept in the repository so that a new session, or the same one after its context was compacted, can pick the work up. They are not product documentation: that is the README and the ADRs. Updated after each step; to be removed when the stretch is merged.

Last updated: 2026-12-13.

## Architecture in brief

- **Client** (this repository): Kotlin Multiplatform, Android and iOS, Compose Multiplatform. The module map and the hard rules are in `CLAUDE.md`.
  - `:shared:windengine` and `:shared:contract` are published as artifacts (release `v0.1.0`) and used by the server.
  - Screens live in `:shared:app` as `feature.<name>` packages in MVI; navigation is Navigation 3 in `app/navigation`.
  - The map is MapLibre Compose behind `core/map/SpotMap`; tests bind `ScriptedSpotMap`.
  - A user is an installation: `AuthSession` in `:shared:data` takes a new id from `InstallationIdSource` when the secure store has none and keeps it there (Keystore-backed store on Android, Keychain on iOS). On Android the id is derived from the device's app-scoped id, so a reinstall returns the same user (ADR 0017); on iOS it is random and the Keychain keeps it.
  - A build talks to a server only when it is built with `-Ppursuitofwind.apiBaseUrl=<origin>`; without it the app runs on the in-app fake backend, whose seeded spots are in Europe.
- **Server**: `fakeEsseckers/PursuitOfWind-backend`, Ktor on PostgreSQL, serves every operation of the `0.1.0` contract; forecasts come from Open-Meteo. Every merge to its `main` is deployed to a staging on Railway. The staging's address is not kept in this repository.

## Done

- Server: skeleton, database, the whole API, the staging deploy and the owner's working rules are merged (its pull requests 1, 2, 5 and 6).
- The staging runs: health, anonymous sign-in, adding a spot and its forecast were checked by hand, the forecast against the real Open-Meteo.
- Seven test spots around Nha Trang are in the staging's catalog; six of them belong to a technical user whose key the owner holds.
- Client: a plan of eight steps is approved (below). The working branch `claude/intelligent-gauss-rf6hse` was started again from `main`.
- Client, block 1 of the plan (steps 1 to 3) is on the working branch, checked by `./scripts/check.sh` and an independent review: no transitions, the crew hidden behind `AppFeatures.crew`, a floating Done in the spot picker and no way past onboarding without a spot (a restart with a profile and no spot opens the picker again). Not yet checked on an emulator: that is the owner's.
- Client, block 2 of the plan (steps 4 to 6) is on the working branch, checked the same way:
  - a small floating "Add a spot" button (`AppIcons.AddSpot`) in place of the banner; it stacks above Done when the two do not fit in a row (`feature/spotpicker/presentation/view/FloatingButtons.kt`);
  - a "Map / List" switch (`core/map/CatalogViewSwitch`), the map first, in the picker and on the Spots tab. The tab's map shows the whole catalog, the rider's spots in another colour, a tap opens the spot's screen; the list shows when the base map fails. The switch is on the tab only while the rider follows a spot. The catalog is refreshed when it is older than ten minutes (`SpotRepository.refreshCatalogIfStale`);
  - "My location" on every map: `core/platform/LocationPermission` (Android through `VisibleActivity`, iOS through `CLLocationManager`), the shared logic in `core/location`, the position drawn by MapLibre's own location layer. A map that was not opened for a particular spot goes to the rider, asking for the permission once ever (`PreferencesRepository.claimLocationAsk()`). The position stays on the device. ADR 0016.
- Client, block 3 of the plan (step 7) is on the working branch, checked the same way. The spot screen shows one day at the spot (the date it was opened for, otherwise today from the current hour), the windows in colour on the chart, the chosen hour in one line and a map preview above the chart; a tap on the preview opens the app's map on the spot (`Destination.SpotMap(showing = …)`), which then asks nothing about the position. A catalog spot the rider does not follow shows its forecast, judged with the default drive capped at the rider's longest drive (`assumedSpotDrive` in `core/ui`), and a floating "Add to mine". On Android the preview draws into a texture (`AndroidRenderMode.Texture`), the full map as before.
- Client, block 4 of the plan (step 8) is on the working branch, checked the same way: the Android installation id is a UUID derived by SHA-256 from `Settings.Secure.ANDROID_ID` (`DeviceInstallationIdSource` in `:shared:data`; a blank, constant or all-zero value gives a random id), a stored id is never replaced, the contract's wording says so, ADR 0017. With this the whole plan of eight steps is on the branch; what is left is the owner's check on emulators and the merge.

## Open problems

- The owner's build did not reach the staging: it was installed without `-Ppursuitofwind.apiBaseUrl`, so it showed the fake backend's spots. To be reinstalled from the terminal with the parameter, after removing the app.
- A cloud session cannot link or run iOS, show permission dialogs, use GPS or draw the map. The owner checks those on emulators and on a Mac. What it can do for iOS is compile the Kotlin sources (`./gradlew :shared:app:compileKotlinIosArm64 :shared:app:compileKotlinIosSimulatorArm64`), which type-checks `iosMain`.
- Maven Central answers `429 Too Many Requests` now and then during a cold build: run the Gradle command again.
- For the owner to look at on an emulator after block 1: the back gesture without animation; a first launch without a connection stays on the spot picker with Retry (there is no Skip any more); on a two-pane window the list-detail panes may still animate, which comes from the adaptive library, not from the navigation.
- For the owner to look at on an emulator after block 2: the permission dialog shows over the spot picker's map during onboarding (the map opens first now); the camera goes to the rider at zoom 10; the button's place under the map's own controls, also with a large font; the refusal notice and its button to the system settings, and the dot showing after the permission is allowed there; on Android, rotating the phone while the system's dialog is up (`PermissionDialog` registers the question again on the new activity; checked by reading only); the iOS half of all of this, which was only compiled.
- For the owner to look at on an emulator and a simulator after block 3: a tap on the map preview (the click target is a transparent box over the map, because a platform map view takes the touches; a desktop test cannot prove this), the preview's rounded corners and its behaviour while the screen scrolls, the placeholder without a connection, the map opening on the spot, "Add to mine".
- The spot picker gives a new spot the default drive of 60 minutes whatever the rider's longest drive is; with a longest drive under an hour such a spot never gets a GO until the drive is corrected. The spot screen caps it (`assumedSpotDrive`); the picker was left alone and waits for the owner's word.
- After block 4, for the owner to check on a phone or an emulator: set up a profile and spots, uninstall, install the same build again, and see the profile come back. A debug build from another machine is another user (another signing key).
- The profile has no reset any more: there is no "delete my account" action in the app or the API, and a reinstall now returns the same user. The stores ask for account deletion where an account is made; it is a new operation in the contract, the client and the server, and waits for the owner's decision.
- The installation id on Android has the device id's 64 bits of entropy, and the server keeps a bare SHA-256 of it. A copy of the server's database would let someone recover ids by trying all values. The remedy is on the server (an HMAC keyed by a secret from the environment, with a migration); proposed to the owner, not done.
- The store listing's data-safety form has to declare a device identifier used for app functionality.
- `AndroidNotificationPermission` asks through `PermissionDialog` now, as `AndroidLocationPermission` does, so its request no longer needs its caller to end it when the activity is recreated while the system's dialog is up. Checked by `./scripts/check.sh` and by reading only: there is no Android host test set-up in `:shared:app`. As the code reads, the wait without an end was not reachable in `v0.1.0`: the only caller, `ProfileRoute`, asks from the composition's scope (`rememberCoroutineScope`), which is cancelled with the old activity, and the answer comes from the check the screen makes when it is resumed. That is so before and after the change, so the owner's check on an emulator (turn the alerts on in Profile, rotate while the system's dialog is up, answer it, see the switch follow the answer and still respond afterwards) cannot tell the two apart.
- `PermissionDialog` has one wait without a bound left, not reachable today. Asked for permissions that are all granted already, the activity-result registry answers by itself, in a later turn of the main thread and only on the activity that launched; if that activity is recreated before that turn, the question waits on the new one for an answer that never comes. Location never asks with a permission granted, and the profile's request is cancelled with its composition. It becomes reachable if the notification request moves to a scope that outlives the activity (the permission granted and the alerts' channel turned off is such a state); a check that nothing is left to ask, made before the launch, closes it. Waits for the owner's word.
- Known and left as it is until the owner says otherwise: in the Spots tab's add flow, unchoosing every spot hides Done; the tab's switch does not show while the rider follows no spot; the legend under the chart still explains the models' band and the night shading (the owner may want it shorter).
- On the staging most hours in the tropics come with a medium thunder risk (the CAPE threshold is reached almost always there). The rule is the server's and needs a second look with real data.

## Next tasks

The approved plan. One commit per item; before a push `./scripts/check.sh` and a review by the `code-reviewer` subagent; no pull request; `main` is not touched; the working branch is pushed after each block and the owner checks it on emulators and merges it himself.

1. Done. No transitions between screens (`app/navigation/AppNavigation.kt`).
2. Done. Hide the crew behind one flag: the tab, "I'm going" and the rides on Today, the crew lines on Welcome, invitation links.
3. Done. "Done" in place of "Skip for now" in the spot picker: a floating button, shown once a spot is chosen; onboarding does not go on without a spot; the list keeps clear of the button.
4. Done. "My location" on the map: `core/platform/LocationPermission` (Android and iOS), the permissions in the manifest and `Info.plist`, the position and the camera move with MapLibre Compose, a button under the zoom controls, and the camera going to the rider when a map opens (the permission is asked for once).
5. Done. A small "Add a spot" button at the bottom right in place of the banner and the wide button; the action stays. Its icon, on the 24-unit grid with 2-unit strokes: `M17.5 10.5c0 4.7-6.5 11-6.5 11s-6.5-6.3-6.5-11a6.5 6.5 0 0 1 8.7-6.1`, `M13 10.5a2 2 0 1 1-4 0a2 2 0 1 1 4 0`, `M18.5 3v5`, `M16 5.5h5`.
6. Done. A "Map / List" switch, the map first, in the spot picker and on the Spots tab. On the tab's map every spot shows, the rider's own in another colour, and a tap opens the spot's screen; without a connection the list shows. The two screens keep their own logic.
7. Done. The spot screen shows one day (today from the current hour), without the day chips and the list of windows: windows are coloured on the chart, the chosen hour's details are one line, and a map preview above the chart opens the map on the spot. A spot that is not the rider's gets "Add to mine".
8. Done. The profile belongs to the device: on Android the installation id is derived from `ANDROID_ID`, a stored id is kept, a random one is the fallback; iOS stays as it is; the description of `installationId` in `api/openapi.yaml` is brought up to date (it stays `format: uuid`, so the derived id is a name-based UUID, not the raw device id); ADR 0017 (0016 is the rider's position on the map).

Waiting for the owner's decision: contract tests of the server against `openapi.yaml` (the proposal is to publish `:testing:openapi` as a third artifact in a `v0.1.1`); the iOS half of alerts and links; the store releases; the crew features.

## Decisions

- No sign-in by e-mail: the account is the device.
- The spot picker and the Spots tab stay two screens.
- The crew is hidden, not removed.
- The rider's position never leaves the device: it is not sent to the server and not stored.
- The permission for the position is asked for once without a tap (when a map first opens); after that only the button asks.
- On the server: a forecast is kept per place (coordinates to a hundredth of a degree) for an hour; after a failure of Open-Meteo a place is left alone for five minutes; changes in one crew happen one at a time.

## A cloud session's set-up

- Android SDK: `ANDROID_HOME=$HOME/Android/Sdk bash .devcontainer/install-android-sdk.sh`, then `./scripts/setup.sh`. The cloud environment has this as its start-up script; it is unproven until a fresh container starts.
- The server's build needs this repository's two artifacts in the local Maven repository (`./gradlew :shared:windengine:publishToMavenLocal :shared:contract:publishToMavenLocal -Ppursuitofwind.version=0.1.0`) and a PostgreSQL the tests may create databases in; its README has the details.
