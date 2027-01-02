# Pursuit Of Wind

**Know when to go.**

Kitesurfers who live hours from the water lose whole days to forecasts that looked fine on paper. Pursuit Of Wind turns the raw forecast into one answer — *go or no-go, when, where, with which kite and when to leave* — for the spots you ride.

> **Status:** client phase. The decision engine, the API contract, the data layer, a server (separate repository), onboarding with the profile and the first spot, the app language, the Today screen, the Spots tab, the spot's hourly wind chart and notifications about new session windows are done on Android; the iOS half of the notifications and of links into the app is written and built for the simulator in CI, and the app has not yet been run with it on a simulator or a device. See the [roadmap](#roadmap).

## What is in this repository

A Kotlin Multiplatform client for Android and iOS with a shared Compose Multiplatform UI. The backend is a separate project in a private repository (Ktor on PostgreSQL), which implements the same API contract and uses the engine and the contract from here as Maven artifacts. Every build of the app talks to a server; the address is given to the build and is not in this repository ([ADR 0018](docs/adr/0018-every-build-talks-to-a-server.md)). An in-app fake backend remains for automated tests.

```mermaid
graph LR
    androidApp --> app[":shared:app<br/>UI, presentation, DI"]
    iosApp["iosApp (Xcode)"] --> app
    app --> data[":shared:data<br/>network, storage, test fake"]
    data --> engine[":shared:windengine<br/>decision engine"]
    data --> contract[":shared:contract<br/>API DTOs"]
```

| Module | Targets | Purpose |
| --- | --- | --- |
| `:shared:windengine` | Android, iOS, JVM | Pure-Kotlin decision engine: verdicts, session windows, kite size, day decisions. Reused by the server. |
| `:shared:contract` | Android, iOS, JVM | DTOs mirroring [`api/openapi.yaml`](api/openapi.yaml). Reused by the server. |
| `:shared:data` | Android, iOS, JVM | Ktor client, offline cache (Room 3, DataStore), repositories, secure token storage. Also holds the fake backend that the tests use. |
| `:testing:openapi` | JVM, tests only | Validates requests and responses against [`api/openapi.yaml`](api/openapi.yaml). |
| `:shared:app` | Android, iOS (JVM for tests) | Compose Multiplatform UI in feature packages with MVI, the design system, navigation, DI. Exported to iOS as `PursuitOfWindKit`. |
| `:androidApp` | Android | Android entry point and manifest. |
| `iosApp/` | iOS | Xcode project hosting the shared UI. |

Allowed dependencies are enforced by `checkModuleGraph`, part of `./gradlew check` ([ADR 0002](docs/adr/0002-module-structure-and-dependency-rules.md)).

## Decision engine

For every forecast hour the engine combines the weather models, checks wind range for the rider's level, gusts, direction against the spot's rideable and dangerous sectors, thunderstorms, rain, cold and daylight, and picks a kite from the rider's quiver. Hours outside the rider's riding hours (9:00–21:00 unless they change it) do not count. Rideable hours become session windows with a leave-by time and a confidence from model agreement; the longest window across the rider's spots becomes the day's GO, the others its alternatives, otherwise a NO-GO with the main reason and the next GO day. Day boundaries follow each spot's time zone, including daylight saving changes.

The rules, thresholds and formulas are in [`docs/domain-rules.md`](docs/domain-rules.md). Each rule has a table-driven test vector; seeded property tests cover angles, sectors, kite sizing and window structure; coverage of the module is enforced at 90% ([ADR 0004](docs/adr/0004-decision-engine-as-pure-kotlin.md)).

## API contract

[`api/openapi.yaml`](api/openapi.yaml) (OpenAPI 3.1) is the single source of truth for the client, the server and the fake backend the tests use: anonymous auth, the rider's profile and deleting the account, the rider's own spots, and hourly forecasts per weather model. A rider sees nobody else's data ([ADR 0022](docs/adr/0022-own-spots-only.md)). Errors are `application/problem+json` with a machine-readable code; mutations accept an `Idempotency-Key`.

Contract tests in `:shared:contract` parse the spec, check its conventions (operation ids, `401` on authenticated calls, `Idempotency-Key` on mutations, problem bodies for every error), validate every example against its schema, and require each schema and its DTO to have exactly the same fields, required fields and types. The shared route table `ApiRoute` is checked against the spec too. Changes are logged in [`api/CHANGELOG.md`](api/CHANGELOG.md).

## Fake backend (tests only)

The app never runs on it: `Environment.of(baseUrl)` throws on a missing address, and no entry point can choose `Environment.Fake` ([ADR 0018](docs/adr/0018-every-build-talks-to-a-server.md)). Its code is still compiled into the app, but nothing turns it on. The tests of the data layer, of the ViewModels and screens (through `testGraph(...)`) and of the contract stand on it, with no fake repositories.

`FakePursuitOfWindServer` is an in-process Ktor engine that implements every operation of the contract with in-memory state — anonymous sign-in with rotating refresh tokens, profiles, each rider's own spots, generated forecasts for three weather models at any place, and `Idempotency-Key` replay. It starts empty, as a live server does for a new rider. The app's real HTTP client runs against it in tests, so the real backend is a different engine and base URL ([ADR 0005](docs/adr/0005-contract-first-api-with-in-app-fake-backend.md)).

It behaves like a live server: every forecast request is a new model run that moves the wind a little — less for the next hours, more three days out — so tests meet data that changes under them. There is no demo mode ([ADR 0010](docs/adr/0010-live-fake-backend-instead-of-demo-mode.md)).

Everything is still deterministic for a seed, a clock and a sequence of requests: ids, tokens, forecasts (synoptic swings, an afternoon sea breeze, model spread, model runs and a daylight flag from the sunrise equation) and simulated network trouble — `SLOW`, `FLAKY` (`503` with `Retry-After`) and `OFFLINE`. A tour test calls every route with its success and error cases. On the JVM every recorded request (parameters and body) and response is validated against the spec, and the build fails if a documented status is never reached, or if the fake accepts a request the spec rejects. The fake enforces no rule that is not in the spec.

## Data and offline

Screens read from a local cache and never wait for the network: repositories expose Room `Flow`s together with the time of the last fetch ("updated 2 h ago"), and `refresh` calls update the cache in the background. Forecasts, spots and the profile come out as the decision engine's own types, so screens and background checks pass them to `DecisionEngine` unchanged.

- **Session:** the app signs in anonymously with an installation id on first use, refreshes the access token on `401` (one refresh for all parallel requests), and signs in again with the same installation id if a refresh is refused. The installation id is made once and kept with the tokens, which are encrypted with an AES-GCM key from the Android Keystore, or kept in the iOS Keychain. On Android the id is derived from the phone's app-scoped `ANDROID_ID` by a one-way hash (the raw value is never stored or sent), so after a reinstall on the same phone the profile comes back; on iOS it is random, and the Keychain outlives a reinstall. A factory reset is a new user. See [ADR 0017](docs/adr/0017-the-profile-belongs-to-the-device.md).
- **Errors:** every failure reaches the UI as one `AppError` (`Network`, `Unauthorized`, `Rejected(status, code)`, `Server(status)`, `Storage`, `Unknown`); exceptions are mapped in one place, and a failure of the device's own storage is never mistaken for the network.
- **Retries:** reads, and writes that carry an `Idempotency-Key`, are retried with exponential back-off that honors `Retry-After`; every user action gets its own key, so a retry is never applied twice.
- **Changes and refreshes:** changes to the spots and refreshes of the list run one at a time, so a refresh that was answered before a change never undoes it. A change is made to the spot as the changes before it left it, so a new drive never brings an old name or place back. A spot that is deleted or moved loses its cached forecast, and a forecast answered after its spot moved is dropped and fetched again for the new place.
- **Isolation:** each environment (real server, and the fake backend in tests) has its own database, settings and secure store. A build made before ADR 0018 on the fake backend kept its data under another name; it stays unused, so remove that app once before installing a new build.

Platform services (notifications, the location permission, the background check, share sheet, links to other apps) are interfaces in `:shared:app`; the Android implementations sit in its `androidMain`, the iOS ones in `iosMain`, and both are bound in Koin. Links into the app (`pursuitofwind://spot/…`) are read by common code; `:androidApp` only hands them over from its activity, and the iOS app from `.onOpenURL` (the scheme is in its `Info.plist`).

Choices and trade-offs: [ADR 0006](docs/adr/0006-room-3-as-the-offline-cache.md) (Room 3) and [ADR 0007](docs/adr/0007-koin-for-dependency-injection.md) (Koin).

## Onboarding and profile

A new rider starts at a welcome screen that says what the app answers. Under its "Get started" one line says that going on accepts the [privacy policy](docs/privacy-policy.md), and opens it: the profile goes to the server right after. Then the rider sets the app up in two steps:

- **About you:** weight, level, and the kites they own (chips, up to ten). Units, language, notifications and "More settings" have defaults that suit most riders and are in the Profile tab, which one line says. "More settings" holds the riding hours (9:00 to 21:00 unless the rider changes them), the shortest session worth the drive, the longest drive and a personal wind range. Fields are checked against the limits in the API contract, and errors appear under their fields once the rider tries to continue.
- **Your first spot:** three steps on the map ([Adding a spot](#adding-a-spot)), and then Today with the first answer. There is no way on without a spot: a rider who has a profile and no spot starts the app on this map. A rider whose account turns out to have spots, on a new installation, goes on to Today without adding another; a list that was never fetched says nothing about the spots, so such a start opens Today, which fetches it.

A rider without their own kites, at a resort for example, turns on "I rent kites" under "Your kites". While it is on, the app counts the common sizes from 5 to 17 m² (twelve of them) as available and recommends the one to take; one line takes the place of the size chips, and the rider's own kites are kept and come back with the chips when it is turned off. It applies at once, is kept on the phone only and is never sent to the server, which always has the rider's own kites ([ADR 0021](docs/adr/0021-rental-kites-are-a-device-setting.md)).

The app speaks English and Russian. It follows the phone, and the profile has a language choice (each language by its own name) that applies at once and stays on the device. Strings come from Compose Multiplatform resources, which read the platform's locale, so a new language composes the screens again; the back stack and every screen's ViewModel live above that, and the rider stays where they were, with what they typed.

After that the app opens on Today, with Today, Spots and Profile as tabs. The Profile tab is the same form, saved in place: "Save" appears once something changed, and a failed save says why and keeps what was typed. The form's button ("Continue" in onboarding, "Save" in the tab) floats over the form and the keyboard with nothing behind it, so it is in reach wherever the form is scrolled to, and the end of the form scrolls clear of it; only a window too short for that (a phone on its side with the keyboard up) keeps it at the end of the form. Today's empty states lead to the profile, the map where a spot is added, or the Spots tab.

The profile also has the switch for [notifications](#notifications), off until the rider turns it on. There is no separate Settings screen: units, language and the alerts switch are in the profile.

Near the end of the Profile tab, "Privacy policy" opens the same page, which says what is kept, why and for how long, in the app's language ([English](docs/privacy-policy.md), [Russian](docs/privacy-policy.ru.md)). It opens from the main branch, so a change of the text needs no release; the files must keep their names, which released builds carry.

At the bottom of the Profile tab a quiet "Delete account" button removes the account for good. A dialog says what goes: the profile, the spots and the notification settings, for good. The request runs in the dialog; when it succeeds the phone forgets the user (tokens, installation id, settings, cached data; the language and the position question stay) and the app starts over at the welcome screen. The next sign-in from the same phone is a new, empty user. A rider the server no longer knows, for whatever reason, starts over the same way ([ADR 0019](docs/adr/0019-deleting-an-account.md)).

Text fields keep their own text and cursor while the form lives in the ViewModel's state, so typing never waits for the state to come back; a form filled or rewritten from outside (the saved profile arriving, wind limits converted to a new unit) resets them.

## Spots

The Spots tab lists the rider's own spots by name; nobody else sees them, and there is no catalog to pick from ([ADR 0022](docs/adr/0022-own-spots-only.md)). "In forecast" has the spots Today and the notifications count, "All spots" has every one. Each card has a small map with the spot's pin, which opens the spot, the switch into the forecast and out of it, the route in a maps app, "Share", a menu with "Change the spot" (its name, drive, place and water) and "Delete the spot", the drive from home in steps and the hourly forecast; "Add a spot" floats over the list.

- **In the forecast or not:** a new spot is in the forecast. The choice is kept on the phone and needs no connection; after a new installation every spot is in the forecast again ([ADR 0024](docs/adr/0024-which-spots-are-in-the-forecast.md)).
- **The drive** changes on the card and is saved at once. Quick taps go out as a request or two, and a save that fails puts the old value back and says why.
- **Delete and undo:** "Delete the spot" asks first and hides the spot at once, with "Undo" in the snackbar. A deleted spot is gone from the server, so "Undo" adds a new one with the same name, place, water and drive; session windows announced for the old one are not announced again. A removal that fails brings the spot back and says why, and either one finishes even if the rider leaves the tab meanwhile.
- **The wind now runs over the small maps** as streams: they go the way it blows, faster and longer the stronger it is, with its direction and speed in words in the corner. It is the hour it is now in the forecast kept on the phone, so a spot without one, or with one fetched more than 12 hours ago, shows the map alone: a card has no room to say how old its forecast is. The small maps name no sources. The larger maps name the sources: the one on the spot's screen, which a tap opens, the full map, and the one that shows a place given as text.
- **Refresh:** the tab shows the spots kept on the phone from its first frame and asks the server only on pull-to-refresh, or when they were never fetched: only the rider changes them, and Today fetches them with the forecasts. The indicator shows only for a pull. `SpotRepository` runs refreshes and writes of the spots one at a time, from any screen, so a refresh never brings back the list from before a change.

### Adding a spot

One question at a time ([ADR 0023](docs/adr/0023-a-spot-in-three-steps-and-sharing-as-text.md)); back goes one step back and keeps what was said.

1. **Place.** The pin stands still in the middle of the map, and the rider moves the map until the beach they launch from is under it. "By coordinates" takes text instead: coordinates in the forms maps write them, a link that carries them, or a whole message from a friend, with "Paste" next to the field. The app opens no links, so a short one (`maps.app.goo.gl/…`) gets a hint to copy the coordinates from the maps app. When the place is within a kilometre of a spot the rider already has, the map asks whether it is the same one.
2. **Water.** A tap on the water next to the pin turns the arrow; the app works out from it which winds are safe there.
3. **Name and drive.** The drive from home goes in 15-minute steps, from one hour to start with, never more than the longest drive in the profile.

"Change the spot" in the card's menu, or "Change" on the map of the spot's screen, opens the same form at its third step, with a button to the place and the water.

### Sharing

"Share" sends plain text through the system's share sheet; the server takes no part in it. From a GO card on Today it is the session: the spot, the day and hours, the wind, when the rider leaves, the coordinates and a Google Maps link. From a forecast or the Spots tab it is the spot: its name, the coordinates and the link. The kite and the rider's profile are never in it. A friend with the app pastes the message as it is into "By coordinates"; anyone else opens the link.

## Map and location

The map where spots are added and changed has the app's own controls in one column at the middle of its end edge: zoom in, zoom out and, under them, "My location" (the map's own compass stays at its top end). The column stays where it is when a panel or a notice appears or grows, and moves only as far as needed to stay clear of what the screen covers. Where the part of the map the screen does not cover is too short for the whole column (a phone on its side under a panel), the zoom buttons are left out, since a pinch still zooms, and "My location" stays alone. Tapping "My location" asks the system for the position where the app may not read it yet, shows the rider's position on the map and moves the camera there. If the rider refuses, a short notice says that location is turned off for the app, with a button to the app's settings; if the phone has no position (location services off, no fix), the notice says so and nothing moves.

- **When the map opens:** a map not opened for a particular spot goes to the rider once their position is known when the permission is granted. A rider who was never asked is asked once, ever (the app remembers that it asked, as a device setting); after a refusal the map opens as it did before, on the rider's spots or the world. A map opened on a spot opens on that spot and asks nothing.
- **Privacy:** the position is read on the phone, drawn on the map and used to move the camera. It is not sent to the server, not stored and not logged ([ADR 0016](docs/adr/0016-the-riders-position-on-the-map.md)).
- **Privacy, identifier:** on Android the account is named by an id derived from the phone's `ANDROID_ID` with a one-way hash; the raw value is not stored, logged or sent, and the server keeps only a hash of the derived id ([ADR 0017](docs/adr/0017-the-profile-belongs-to-the-device.md)).
- **Permissions:** Android asks for the approximate and the precise location together and either is enough (`ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION`); iOS asks "when in use" (`NSLocationWhenInUseUsageDescription`). The rules are plain Kotlin in `core/location`, tested without a device with a scripted permission; the map's drawing of the position and the system dialogs are checked on a device.

## Today

The first screen answers "go?" for today and the next two days, across the rider's spots.

- **GO** names the spot, the window in the spot's local time, the wind range in the rider's unit, the kite, when to leave (or "leave now"), and how much the weather models agree. The other spots with a window that day follow as chips with the spot's name only, each opening that spot, and "Route" and "Share" are the last thing on the card.
- **Route:** opens Google Maps with the way to the spot (the Maps app when it is installed, otherwise the browser; the same link on iOS). Only the spot's coordinates go into the link: the app does not read or send the rider's position for it, and it passes no travel mode, so Maps chooses. When nothing can open the link, a short message says so on Android; iOS gives the app no answer, so there is none there ([ADR 0020](docs/adr/0020-route-to-a-spot-with-a-web-link.md)).
- **Share:** sends the session to a friend as a message ([Sharing](#sharing)).
- **How was the wind?** After "Route" or "Share" on any screen the app keeps the recommended session, and asks about it over Today the first time it is opened once the session is over: as forecast, weaker, stronger, or "I didn't ride". The answer goes to the server with the spot, the hours and the wind that was forecast, so we learn how good the forecast is on the water; it waits on the phone while there is no connection ([ADR 0025](docs/adr/0025-the-app-asks-how-the-wind-was.md)).
- **NO-GO** names its spots, each a chip that opens that spot's forecast, with the main reason in plain words and the next good day.
- Every state is designed: placeholders while the first answer loads, a prompt when the profile or a spot is missing, an error with retry when there is nothing cached, and cached answers with a notice when the device is offline or the forecast is getting old.
- The screen refreshes when it opens, when it comes back after half an hour or after a failed refresh, as soon as a new spot is added, and on pull-to-refresh. Decisions are recomputed every minute, so "leave by" stays true while the screen is open; once the time to leave has passed, the card shows only the riding time that is left.
- **The forecast's source is named on a spot's screen,** where the forecast itself is shown: under the disclaimer one quiet underlined line reads "Weather data by Open-Meteo.com" and opens that site. The licence of the data (CC BY 4.0) asks for the credit; what the app works out of them, the answers on Today with the range of the wind in them, can be credited in one place that is easy to reach ([Open-Meteo's maintainer on placement](https://github.com/open-meteo/open-meteo/discussions/2245)). When nothing can open the link, a short message says so.
- Verdicts are an icon, a word and a color, never color alone. Each day reads as one heading item to screen readers, which also get a "Refresh" action instead of the pull gesture. Light and dark themes, English and Russian, and a test that no text is cut off at twice the font size.

Each screen is a feature package with `domain`, `data`, `presentation` and `di` layers, and its ViewModel follows MVI: intents and incoming data become results, a pure reducer folds them into the state the view renders ([ADR 0008](docs/adr/0008-mvi-presentation-in-feature-packages.md)).

The screen is tested on the desktop JVM without an emulator: its ViewModel against the real data layer (the fake backend, Room, DataStore), and the UI with Compose UI tests.

## Spot detail

A spot's screen shows one day: the day that was opened (a tap on tomorrow's card on Today opens tomorrow), otherwise today from the current hour on, with no past hours. A day in the past or one the forecast does not cover shows today; nothing on the screen switches days, and the way to another day is back to Today.

- **A map above the chart**, as tall as the chart: the base map with the spot's pin and an arrow towards its water. It takes no gestures and has no buttons; the whole picture is one tap that opens the app's map on this spot, chosen, with the camera on it and no question about the rider's location ([ADR 0016](docs/adr/0016-the-riders-position-on-the-map.md)); back returns to the spot's screen. Without a base map (no connection) a quiet placeholder of the same height takes its place and nothing else changes.
- **The wind of the chosen hour runs over that map** as streams: they go the way it blows, faster and longer the stronger it is, and turn when another hour is chosen; the corner says the hour and its wind in words. The streams are drawn by the app on top of the map, under the spot's pin and shore, at about 30 frames a second. With water in the north, the map puts the spot a little lower, so that the words do not cover its "water" label. They fade towards their tails, so they still show the direction when the phone's animations are turned off and they stand still.
- The wind chart is drawn on a canvas, without a chart library. Each hour gets a bar of mean wind in the color of its verdict, a tick at the gusts, and an arrow for the direction. A band shows how far apart the weather models are, and night is tinted. **A session window is highlighted on the chart itself**: a stronger tint in the GO color with a stripe along its top, muted when the window is too short for the rider after the drive; there is no list of windows. The time axis uses the spot's time zone; the day of a clock change keeps both hours apart. The chart scrolls sideways only when the day does not fit, and the first hour chosen is the start of the first window worth riding, otherwise the first hour.
- **The chosen hour is one line under the chart**: its time, the verdict, the wind with its gusts and direction, the kite size when there is one, the temperature and, for an hour that is not a GO, its most severe reason in words. It wraps at a large font.
- The drawing is for the eye only. On top of it, one invisible cell per hour is read by screen readers ("Saturday 13:00: 20 kn, gusts 25 kn, wind from the west, GO, in your session") and takes taps, so the chart works without seeing it. Back is a button in the top bar, not only a gesture. Refresh is the pull gesture, with no button for it; screen readers get a "Refresh" action on the title instead. Time runs left to right in right-to-left languages too.
- **A spot the rider does not have** (an old link, a spot deleted on another phone) shows "Spot not found" after one look at the server's list, and no forecast is requested for it.
- The map's tap target is a transparent box over the map, because on a device the map is a platform view that takes the touches that reach it; the map beneath gets none, its credits stay visible. On Android the preview's map is drawn into a texture, not a surface, so that rounded corners and scrolling work. How the preview takes touches, clips and scrolls was not run here: it is for the owner's emulator and simulator.
- **"Route" and "Share"** at the bottom of the screen, for any spot whose place is known. "Share" sends the spot ([Sharing](#sharing)); "Route" opens Google Maps with the way to it, as on Today: only the spot's coordinates go into the link, not the rider's position ([ADR 0020](docs/adr/0020-route-to-a-spot-with-a-web-link.md)).
- The states are the same as on Today: loading, an error with retry, cached data with a notice, and a message when the spot is not known.

Screens are connected with Navigation 3 in one place, `app.navigation`. The back stack is a list of serializable destinations, each with its own ViewModel; Today asks for a spot through an MVI effect and does not know the spot screen ([ADR 0009](docs/adr/0009-navigation-3.md)); the spot's screen opens the map on that spot with `SpotMap(showing = …)`. There is one back stack: Today is its root once the rider is set up, other tabs sit on top of it, so back from a tab returns to Today, and the tabs show only while a tab is on top: a bar on a phone, a rail along the side on a tablet or a wide window. On a tablet a spot opened from Spots shows beside the list, and Today shows its days side by side. Where the app starts depends on whether a profile and a spot are cached.

## Notifications

The app can tell the rider about a new session window while it is closed. The server sends no pushes, so the phone checks by itself.

- **What the rider sees:** one notification per GO day. The title names the day and the spot. The text gives the riding time in the spot's local time, the kite, and the time to leave in the rider's time zone, as the Today card does. It is in the language picked for the app. Tapping it opens that spot's forecast at that day.
- **Switch:** in the profile, off by default. The system asks for notification permission only when the rider turns the switch on. The switch shows what the rider wants and can always be turned off again; if the system does not show the app's notifications, the profile says so and offers the system's settings, and the choice is stored once notifications are allowed.
- **How it works:** the check is common code. It fetches the forecasts of the rider's spots, decides today and the next two days with the same rule as Today, and announces each GO day that is news. A window counts as the announced one when spot, local date and time overlap, and a day is news only when none of its windows was announced, so a forecast that moves the start by an hour, or ranks another spot first, announces nothing again. A spot whose forecast cannot be fetched is left out of that check; for a lost connection or a 5xx the check also asks the scheduler to try again.
- **Android:** WorkManager runs the check once an hour, only with a network connection, with exponential backoff. The schedule follows the stored choice and is put right every time the app's process starts. Turning off the app's notifications, or just their category, in the system's settings shows in the profile as blocked.
- **iOS** (written and compiled, not yet run on a device): the same check runs as a background app refresh task (`BGTaskScheduler`). Each run asks for the next one, an hour ahead at the earliest, and iOS decides when it really runs: later, less often, or not at all with Background App Refresh off, in Low Power Mode, or after the rider swipes the app away. So an alert can come hours later than on Android, or not come. There is no retry of its own: a failed run is followed by the next one asked for. Notifications go through `UNUserNotificationCenter`; a tap opens the notification's link, and one that arrives while the app is in front is shown as a banner. The Swift side is an app delegate that calls one Kotlin function at launch, which starts the shared code also when iOS starts the app in the background with no screen.
- **Limits:** local notifications only. A check runs at best once an hour; Doze and battery optimisation decide when it really runs. A notification is not withdrawn when a later forecast changes its mind. Nothing is announced while notifications are blocked. On iOS a check is best effort, as said above. Pushes from the server are not planned for the first release ([ADR 0011](docs/adr/0011-local-notifications-until-the-server-exists.md)).

Like the verdicts they repeat, notifications support a decision and are not safety advice.

The rule and the check are tested without a device: the rule as plain unit tests, the check on the real data layer and the test fake backend with recording doubles for the notifier, permission and scheduler.

## Build and run

Requirements: JDK 21, Android Studio with the Android SDK (API 37), and Xcode 26.4 or newer on macOS for iOS. Versions of everything else are pinned in [`gradle/libs.versions.toml`](gradle/libs.versions.toml).

Xcode builds the shared framework by running Gradle from a build phase with a minimal environment. If Xcode cannot find Java, set `JAVA_HOME` or install a JDK that `/usr/libexec/java_home` can see; the build phase also looks for SDKMAN's current JDK and Android Studio's bundled runtime.

```bash
./scripts/setup.sh                      # checks the toolchain, asks for the server address, writes local.properties
./scripts/check.sh                      # what CI runs: ktlint, detekt, Lint, tests, module rules, coverage, debug APK
./gradlew :androidApp:installDebug      # run on a connected device or emulator, against that address
open iosApp/iosApp.xcodeproj            # then Run on an iOS simulator
```

### The server address

Every build of the app needs the origin of a server that implements [`api/openapi.yaml`](api/openapi.yaml). It is an origin (`https://api.example.com`), without a path, and it is not kept in the repository. On Android the build takes the first of these:

1. `-Ppursuitofwind.apiBaseUrl=<origin>` on the Gradle command line;
2. the key `pursuitofwind.apiBaseUrl` in the git-ignored `local.properties`, which `./scripts/setup.sh` writes once (it asks, or takes `$API_BASE_URL`, and never overwrites a value);
3. the environment variable `API_BASE_URL`.

```bash
./scripts/setup.sh                                                                      # once; then installDebug needs no parameter
./gradlew :androidApp:installDebug -Ppursuitofwind.apiBaseUrl=http://10.0.2.2:8080    # a server on this machine, from an emulator
./gradlew :androidApp:installDebug -Ppursuitofwind.apiBaseUrl=https://api.example.com
```

The address is resolved when the app's `BuildConfig` is generated, so tasks that do not build the app (`./gradlew :shared:data:jvmTest`, publishing the artifacts) need none. A build of the app without one fails with a message that names the three ways, and an address that is not an origin fails the build. `./scripts/check.sh` builds the debug APK with the placeholder `https://api.example.invalid` when it finds no address, and says so; that APK is not for installing.

Debug builds alone allow plain HTTP, and only to the developer's machine (`10.0.2.2`, `localhost`); everything else is HTTPS. On iOS the address is `API_BASE_URL` in the git-ignored `iosApp/Configuration/Config.local.xcconfig` (written as `https:/$()/api.example.com`, because `//` starts a comment there); `setup.sh` copies it there from `local.properties`, and the app reads it from `Info.plist`. A first Run Script phase in the Xcode project stops the build with an error while it is empty, and the app's start fails the same way as a backstop. That half was written without Xcode and has not been built or run yet.

### Releases

A tag `vX.Y.Z` runs [`release.yml`](.github/workflows/release.yml): the full check, then the engine and the contract are published as Maven artifacts for the server ([ADR 0012](docs/adr/0012-sharing-the-engine-and-the-contract-with-the-server.md)), and a GitHub Release gets the Android APK, the App Bundle for Google Play and the `openapi.yaml` of that tag. Release builds shrink with R8. The key comes from repository secrets (for Google Play it is the upload key); without them the APK and the bundle are built unsigned. The repository secret `API_BASE_URL` is required: without it the release does not build. It is a secret and not a variable so that the logs of a public repository show it masked; the released app carries the address all the same, so the address is not a secret from anyone who has the app. CI's check reads the same secret for the debug APK it uploads. The same build runs locally with [`scripts/build-release-apk.sh`](scripts/build-release-apk.sh).

## Engineering decisions

| ADR | Decision |
| --- | --- |
| [0001](docs/adr/0001-kotlin-multiplatform-and-compose-multiplatform.md) | Kotlin Multiplatform with Compose Multiplatform for both UIs |
| [0002](docs/adr/0002-module-structure-and-dependency-rules.md) | Module structure for AGP 9 and enforced dependency rules |
| [0003](docs/adr/0003-dependency-version-policy.md) | Stable dependencies inside Kotlin's tested compatibility range |
| [0004](docs/adr/0004-decision-engine-as-pure-kotlin.md) | Decision engine as pure Kotlin for three runtimes |
| [0005](docs/adr/0005-contract-first-api-with-in-app-fake-backend.md) | Contract-first API with an in-app fake backend at the HTTP layer |
| [0006](docs/adr/0006-room-3-as-the-offline-cache.md) | Room 3 as the offline cache |
| [0007](docs/adr/0007-koin-for-dependency-injection.md) | Koin for dependency injection |
| [0008](docs/adr/0008-mvi-presentation-in-feature-packages.md) | MVI presentation in feature packages |
| [0009](docs/adr/0009-navigation-3.md) | Navigation 3 for moving between screens |
| [0010](docs/adr/0010-live-fake-backend-instead-of-demo-mode.md) | A live fake backend instead of a demo mode (for tests since 0018) |
| [0011](docs/adr/0011-local-notifications-until-the-server-exists.md) | Local notifications until the server exists |
| [0012](docs/adr/0012-sharing-the-engine-and-the-contract-with-the-server.md) | Sharing the engine and the contract with the server |
| [0013](docs/adr/0013-riders-add-spots-on-a-map.md) | Riders add spots on a map |
| [0014](docs/adr/0014-riding-hours-and-the-longest-window-first.md) | Riding hours, and the longest window first |
| [0015](docs/adr/0015-links-into-the-app-with-a-custom-scheme.md) | Links into the app with a custom scheme |
| [0016](docs/adr/0016-the-riders-position-on-the-map.md) | The rider's position on the map |
| [0017](docs/adr/0017-the-profile-belongs-to-the-device.md) | The profile belongs to the device |
| [0018](docs/adr/0018-every-build-talks-to-a-server.md) | Every build talks to a server |
| [0019](docs/adr/0019-deleting-an-account.md) | Deleting an account |
| [0020](docs/adr/0020-route-to-a-spot-with-a-web-link.md) | Route to a spot with a web link |
| [0021](docs/adr/0021-rental-kites-are-a-device-setting.md) | Rental kites are a device setting |
| [0022](docs/adr/0022-own-spots-only.md) | Own spots only: no crews, no shared catalog, no name |
| [0023](docs/adr/0023-a-spot-in-three-steps-and-sharing-as-text.md) | A spot in three steps, its place as text, and sharing as a message |
| [0024](docs/adr/0024-which-spots-are-in-the-forecast.md) | Which spots are in the forecast is the phone's choice, and the Spots tab edits again |
| [0025](docs/adr/0025-the-app-asks-how-the-wind-was.md) | The app asks how the wind was |

## Roadmap

1. Bootstrap: build, modules, CI — done
2. Decision engine: verdicts, windows, kite sizing — done
3. API contract and a fake backend for tests — done
4. Data layer: network, cache, offline — done
5. Design system and the Today screen — done
6. Spot detail with the hourly wind chart, and navigation — done
7. Screens: onboarding, Profile with the app language, Spots — done (the former Settings contents live in the profile)
8. Background evaluation, local notifications and links into the app — Android done; iOS written and built for the simulator in CI, the app not yet run on a simulator or a device
9. Ready for a server: a build takes its address, the engine and the contract are published for it, release builds with R8 — done; store listings come with the first store release
10. Every build talks to a server; the fake backend is for tests only — done (the iOS half is built only in CI, which gives the address on the command line; `Config.local.xcconfig` is not yet tried on a Mac)
11. Deleting an account: the contract (`DELETE /v1/me`), the data layer, the Profile action and the server's half — done
12. One rider, own spots: crews, the shared catalog and the rider's name are out of the contract (version 2.0.0), the data layer and the app — done ([ADR 0022](docs/adr/0022-own-spots-only.md)); a shorter first launch, a spot in three steps or by coordinates, and sharing — done, not yet run on a phone ([ADR 0023](docs/adr/0023-a-spot-in-three-steps-and-sharing-as-text.md)); choosing which spots are in the forecast, with a small map on each card — done ([ADR 0024](docs/adr/0024-which-spots-are-in-the-forecast.md)); the wind as streams over the maps of a spot — done, not yet run on a phone; asking how the wind was after a session — done in the app, not yet run on a phone, the server side is next ([ADR 0025](docs/adr/0025-the-app-asks-how-the-wind-was.md))
13. Server phase, in its own private repository: the API and a staging are running on contract 2.0.0 — done; next is trying the app on phones, then the first store release, on Android first

## Disclaimer

Pursuit Of Wind supports a decision; it does not replace judging conditions on the spot and is not safety advice.

## License

[Apache License 2.0](LICENSE). The `iosApp` Xcode project scaffolding is adapted from JetBrains' [KMP-App-Template](https://github.com/Kotlin/KMP-App-Template) (Apache 2.0).
