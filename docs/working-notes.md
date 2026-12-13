# Working notes

Notes of the current stretch of work, kept in the repository so that a new session, or the same one after its context was compacted, can pick the work up. They are not product documentation: that is the README and the ADRs. Updated after each step; to be removed when the stretch is merged.

Last updated: 2026-12-13.

## Architecture in brief

- **Client** (this repository): Kotlin Multiplatform, Android and iOS, Compose Multiplatform. The module map and the hard rules are in `CLAUDE.md`.
  - `:shared:windengine` and `:shared:contract` are published as artifacts (release `v0.1.0`) and used by the server.
  - Screens live in `:shared:app` as `feature.<name>` packages in MVI; navigation is Navigation 3 in `app/navigation`.
  - The map is MapLibre Compose behind `core/map/SpotMap`; tests bind `ScriptedSpotMap`.
  - A user is an installation: `AuthSession` in `:shared:data` takes a new id from `InstallationIdSource` when the secure store has none and keeps it there (Keystore-backed store on Android, Keychain on iOS). On Android the id is derived from the device's app-scoped id, so a reinstall returns the same user (ADR 0017); on iOS it is random and the Keychain keeps it.
  - A build of the app always talks to a server (ADR 0018). The address is an origin from `-Ppursuitofwind.apiBaseUrl`, else `local.properties` (`scripts/setup.sh` writes it), else `API_BASE_URL`; on iOS `API_BASE_URL` in `Config.local.xcconfig`. `Environment.of` throws without one. The fake backend (`FakePursuitOfWindServer`, `Seed`, `Environment.Fake`) is for tests and is still compiled in.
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
- Client, after the plan, on the owner's word (items 9 and 10 below), on the working branch and checked the same way:
  - the notification permission is asked through `PermissionDialog`, as the position is, so a rotation while the system's dialog is up no longer leaves the request waiting. One `PermissionDialog` serves both permissions (bound once in Koin) and shows one dialog at a time: the system answers a request made while another dialog is up with nothing granted, which would read as a refusal;
  - the Spots tab offers its switch and its map also while the rider follows no spot: the map shows the catalog, the list its empty message. Whether "Add spots" floats over the tab is `SpotsState.showsAddSpots`;
  - a newly chosen spot's default drive is capped at the rider's longest drive in the spot picker and on the map of adding a spot too (`assumedSpotDrive`). On the map the cap is applied when the profile first shows up, unless the rider has set the drive by then (`SpotMapInputs.driveChosen`).
- Client, step 0 and item 12 of the plan, on the working branch:
  - step 0: `./scripts/check.sh` no longer passes from the build cache after a failed test (`kotlin.tests.individualTaskReports=true`);
  - item 12: every build talks to a server. `Environment.of` throws on a missing address; the Android build resolves it when `BuildConfig` is generated and fails with a message naming the three ways; `setup.sh` asks for it and writes `local.properties` and `Config.local.xcconfig`; `check.sh` uses the placeholder `https://api.example.invalid` when it has none; the release script and `release.yml` require the repository variable `API_BASE_URL` and always build the App Bundle; a first Run Script phase stops the Xcode build while `API_BASE_URL` is empty. README, `CLAUDE.md`, the skills and agents, the brief and ADR 0018 are brought up to date; ADR 0010 and 0005 point to it. The iOS half was written on Linux and has not been built with Xcode.

## Open problems

- For the owner to check after item 12: `./scripts/setup.sh` asks for the address; `./gradlew :androidApp:installDebug` (or Run in Android Studio) with no parameter shows the real catalog; a build without an address stops with the message; remove the old app once before installing, because a build on the fake backend kept its data under another name, which now stays unused; the iOS build on a Mac (the new build phase and `Config.local.xcconfig`); and the repository variable `API_BASE_URL` in GitHub, without which a release does not build.
- A cloud session cannot link or run iOS, show permission dialogs, use GPS or draw the map. The owner checks those on emulators and on a Mac. What it can do for iOS is compile the Kotlin sources (`./gradlew :shared:app:compileKotlinIosArm64 :shared:app:compileKotlinIosSimulatorArm64`), which type-checks `iosMain`.
- Maven Central answers `429 Too Many Requests` now and then during a cold build: run the Gradle command again.
- For the owner to look at on an emulator after block 1: the back gesture without animation; a first launch without a connection stays on the spot picker with Retry (there is no Skip any more); on a two-pane window the list-detail panes may still animate, which comes from the adaptive library, not from the navigation.
- For the owner to look at on an emulator after block 2: the button's place under the map's own controls, also with a large font; the refusal notice and its button to the system settings, and the dot showing after the permission is allowed there; on Android, rotating the phone while the system's dialog is up (`PermissionDialog` registers the question again on the new activity; checked by reading only); the iOS half of all of this, which was only compiled.
- For the owner to look at on an emulator and a simulator after block 3: a tap on the map preview (the click target is a transparent box over the map, because a platform map view takes the touches; a desktop test cannot prove this), the preview's rounded corners and its behaviour while the screen scrolls, the placeholder without a connection, the map opening on the spot, "Add to mine".
- After block 4, for the owner to check on a phone or an emulator: set up a profile and spots, uninstall, install the same build again, and see the profile come back. A debug build from another machine is another user (another signing key).
- The profile has no reset any more: there is no "delete my account" action in the app or the API, and a reinstall now returns the same user. The owner decided to add it (next task 11). Google Play also asks for a web link through which an account can be deleted: a matter for the store release.
- The installation id on Android has the device id's 64 bits of entropy, and the server keeps a bare SHA-256 of it. A copy of the server's database would let someone recover ids by trying all values. The remedy is on the server (next task 13).
- The store listing's data-safety form has to declare a device identifier used for app functionality.
- For the owner to look at on a phone or an emulator after items 9 and 10: rotating the phone while the notification dialog is up (the app is portrait first, but Android no longer lets an app refuse a rotation on a large screen); the Spots tab without a spot (onboarding does not end without one, so remove every spot on the tab to see it): the switch, the catalog on the map and the list's empty message; a longest drive under an hour and then a new spot from the picker and from the map.
- Some navigation and screen tests fail once in many runs on a loaded machine (`AppNavigationTest`, `PlatformNavigationTest`, `SpotPickerViewModelTest`, `SpotMapViewModelTest` were each seen once; none failed twice in a row, and seven full runs in a row passed). The last one seen: in `SpotMapViewModelTest`, "a map that opens after a refusal opens as it always did and never asks again", the second view model, made right after the first was cleared, did not reach an opened map in ten seconds. The reviewer's reading: the tests wait on the wall clock (ten seconds) while Room, DataStore and Ktor work on real threads, and a test's graph is closed while such work may still be finishing. Not looked into as a whole; proposed to the owner as a task for the `test-engineer` subagent.
- A test result kept in the build cache before the correction `kotlin.tests.individualTaskReports=true` can still come back for sources that have not changed since. When in doubt, remove `~/.gradle/caches/build-cache-1` and `build/test-results`, and look for `failures` in `build/test-results` after a check.
- Known and left as it is until the owner says otherwise: in the Spots tab's add flow, unchoosing every spot hides Done; the legend under the chart still explains the models' band and the night shading (the owner may want it shorter).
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

After the plan, on the owner's word:

9. Done. The notification permission does not hang when the activity is recreated while its dialog is up.
10. Done. The Spots tab shows its map also while the rider follows no spot; a new spot's default drive is capped at the longest drive in the picker and on the map.
11. "Delete my account". Contract first: a new operation in `api/openapi.yaml` (an addition, so `/v1` stays), the fake route, contract tests, the changelog; then the data layer and an action with a confirmation on the Profile screen, after which the app starts from Welcome. Decided: the catalog spots the rider added stay, with `createdBy` naming a user that no longer exists, and nobody can change them afterwards. The server's half comes after a client release with the new contract, as a pull request in the server's repository; until then the staging answers the action with an error. The plan is shown to the owner before the work starts.
12. Done. A build of the app always talks to a server. The fake backend and its seeded spots stay in the code for tests only; an entry point never chooses it. The address comes from outside the repository (`-Ppursuitofwind.apiBaseUrl`, `local.properties` written by `scripts/setup.sh`, the `API_BASE_URL` variable in CI, `Config.local.xcconfig` for iOS), and a build of the app without one fails and says what is missing. The plan is shown to the owner before the work starts.
13. Server, not to be started without the owner's word, recommended before a store release: keep the installation id under an HMAC keyed by a secret from the environment in place of the bare SHA-256, with a migration. A pull request of its own in the server's repository.

Waiting for the owner's decision: the tests that fail once in many runs (see the open problems); contract tests of the server against `openapi.yaml` (the proposal is to publish `:testing:openapi` as a third artifact in a `v0.1.1`); the iOS half of alerts and links; the store releases; the crew features.

## Decisions

- No sign-in by e-mail: the account is the device.
- The spot picker and the Spots tab stay two screens.
- The crew is hidden, not removed.
- The rider's position never leaves the device: it is not sent to the server and not stored.
- The permission for the position is asked for once without a tap (when a map first opens); after that only the button asks. During onboarding that is over the spot picker's map, and it stays so.
- A map that goes to the rider opens at zoom 10.
- A build of the app talks to a real server always; the fake backend is for tests. The server's address is kept out of the repository. The fake backend's seeded spots and the API's examples stay as they are.
- Deleting an account leaves the catalog spots its rider added in the catalog, without an author.
- On the server: a forecast is kept per place (coordinates to a hundredth of a degree) for an hour; after a failure of Open-Meteo a place is left alone for five minutes; changes in one crew happen one at a time.

## A cloud session's set-up

- Android SDK: `ANDROID_HOME=$HOME/Android/Sdk bash .devcontainer/install-android-sdk.sh`, then `./scripts/setup.sh`. The cloud environment has this as its start-up script; it is unproven until a fresh container starts.
- The server's build needs this repository's two artifacts in the local Maven repository (`./gradlew :shared:windengine:publishToMavenLocal :shared:contract:publishToMavenLocal -Ppursuitofwind.version=0.1.0`) and a PostgreSQL the tests may create databases in; its README has the details.
