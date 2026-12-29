# Pursuit Of Wind

**Know when to go. Know who's driving.**

Kitesurfers who live hours from the water lose whole days to forecasts that looked fine on paper. Pursuit Of Wind turns the raw forecast into one answer — *go or no-go, when, where, with which kite and when to leave* — and shows who from your crew is driving with free seats.

> **Status:** client phase. The decision engine, the API contract, the data layer, a server that implements it (separate repository), onboarding with the profile and the spot picker, the app language, the Today screen, the Spots tab and the Crew tab (hidden for now), the spot's hourly wind chart and notifications about new session windows are done on Android; the iOS half of the notifications and of links into the app is written and built for the simulator in CI, and the app has not yet been run with it on a simulator or a device. See the [roadmap](#roadmap).

## What is in this repository

A Kotlin Multiplatform client for Android and iOS with a shared Compose Multiplatform UI. The backend is a separate project, [`PursuitOfWind-backend`](https://github.com/fakeEsseckers/PursuitOfWind-backend) (Ktor on PostgreSQL), which implements the same API contract and uses the engine and the contract from here as Maven artifacts. Every build of the app talks to a server; the address is given to the build and is not in this repository ([ADR 0018](docs/adr/0018-every-build-talks-to-a-server.md)). An in-app fake backend remains for automated tests.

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

[`api/openapi.yaml`](api/openapi.yaml) (OpenAPI 3.1) is the single source of truth for the client, the server and the fake backend the tests use: anonymous auth, rider profile and deleting the account, spots, hourly forecasts per weather model, crews, rides with seats, and a crew event feed. Errors are `application/problem+json` with a machine-readable code; mutations accept an `Idempotency-Key`.

Contract tests in `:shared:contract` parse the spec, check its conventions (operation ids, `401` on authenticated calls, `Idempotency-Key` on mutations, problem bodies for every error), validate every example against its schema, and require each schema and its DTO to have exactly the same fields, required fields and types. The shared route table `ApiRoute` is checked against the spec too. Changes are logged in [`api/CHANGELOG.md`](api/CHANGELOG.md).

## Fake backend (tests only)

The app never runs on it: `Environment.of(baseUrl)` throws on a missing address, and no entry point can choose `Environment.Fake` ([ADR 0018](docs/adr/0018-every-build-talks-to-a-server.md)). Its code is still compiled into the app, but nothing turns it on. About 1,700 tests stand on it (the data layer, the ViewModels and screens through `testGraph(...)`, the contract tests), with no fake repositories.

`FakePursuitOfWindServer` is an in-process Ktor engine that implements every operation of the contract with in-memory state — anonymous sign-in with rotating refresh tokens, profiles, a spot catalog with cursor paging that riders add spots to, generated forecasts for three weather models at any place, crews with invite codes, rides with seat counting and versions, a crew feed with paging and `410 FEED_RESET`, and `Idempotency-Key` replay. The app's real HTTP client runs against it in tests, so the real backend is a different engine and base URL ([ADR 0005](docs/adr/0005-contract-first-api-with-in-app-fake-backend.md)).

It behaves like a live server: every forecast request is a new model run that moves the wind a little — less for the next hours, more three days out — so tests meet data that changes under them. There is no demo mode ([ADR 0010](docs/adr/0010-live-fake-backend-instead-of-demo-mode.md)).

The Weekend Crew's members act on their own, as people in a crew do. Every one to three minutes of the server's clock one of them may take a free seat, offer a ride to a spot where the decision engine finds a GO window for them, or now and then give up a seat (`MemberActivity`). When a rider goes for the last free seat of a car, a member sometimes gets it first, so the app meets the `409 SEATS_FULL` race it is built to handle.

Everything is still deterministic for a seed, a clock and a sequence of requests: ids, tokens, forecasts (synoptic swings, an afternoon sea breeze, model spread, model runs and a daylight flag from the sunrise equation) and simulated network trouble — `SLOW`, `FLAKY` (`503` with `Retry-After`) and `OFFLINE`. A tour test calls every route with its success and error cases. On the JVM every recorded request (parameters and body) and response is validated against the spec, and the build fails if a documented status or crew event type is never reached, or if the fake accepts a request the spec rejects. The fake enforces no rule that is not in the spec.

## Data and offline

Screens read from a local cache and never wait for the network: repositories expose Room `Flow`s together with the time of the last fetch ("updated 2 h ago"), and `refresh` calls update the cache in the background. Forecasts, spots and the profile come out as the decision engine's own types, so screens and background checks pass them to `DecisionEngine` unchanged.

- **Session:** the app signs in anonymously with an installation id on first use, refreshes the access token on `401` (one refresh for all parallel requests), and signs in again with the same installation id if a refresh is refused. The installation id is made once and kept with the tokens, which are encrypted with an AES-GCM key from the Android Keystore, or kept in the iOS Keychain. On Android the id is derived from the phone's app-scoped `ANDROID_ID` by a one-way hash (the raw value is never stored or sent), so after a reinstall on the same phone the profile comes back; on iOS it is random, and the Keychain outlives a reinstall. A factory reset is a new user. See [ADR 0017](docs/adr/0017-the-profile-belongs-to-the-device.md).
- **Errors:** every failure reaches the UI as one `AppError` (`Network`, `Unauthorized`, `Conflict(code)`, `Rejected(status, code)`, `Server(status)`, `Storage`, `Unknown`); exceptions are mapped in one place, and a failure of the device's own storage is never mistaken for the network.
- **Retries:** reads, and writes that carry an `Idempotency-Key`, are retried with exponential back-off that honors `Retry-After`; every user action gets its own key, so a retry is never applied twice.
- **Crew updates:** rides carry a server `version`, and the cache only moves a ride forward. The crew feed is replayed from the last applied event; when the server resets it (`410 FEED_RESET`) the crew is loaded again.
- **Optimistic seats:** taking or releasing a seat shows the result at once and is rolled back, with the server's state, if the server says no (for example `409 SEATS_FULL`).
- **Isolation:** each environment (real server, and the fake backend in tests) has its own database, settings and secure store. A build made before ADR 0018 on the fake backend kept its data under another name; it stays unused, so remove that app once before installing a new build.

Platform services (notifications, the location permission, the background check, share sheet, clipboard) are interfaces in `:shared:app`; the Android implementations sit in its `androidMain`, the iOS ones in `iosMain`, and both are bound in Koin. Links into the app (`pursuitofwind://invite/…`, `pursuitofwind://spot/…`) are read by common code; `:androidApp` only hands them over from its activity, and the iOS app from `.onOpenURL` (the scheme is in its `Info.plist`).

Choices and trade-offs: [ADR 0006](docs/adr/0006-room-3-as-the-offline-cache.md) (Room 3) and [ADR 0007](docs/adr/0007-koin-for-dependency-injection.md) (Koin).

## Onboarding and profile

A new rider starts at a welcome screen that says what the app answers, then sets it up in two steps:

- **About you:** name, weight, level, the kites they own (chips, up to ten) and the unit for wind. "More settings" holds the riding hours (9:00 to 21:00 unless the rider changes them), the shortest session worth the drive, the longest drive and a personal wind range; the defaults suit most riders. Fields are checked against the limits in the API contract, and errors appear under their fields once the rider tries to continue.
- **Your spots:** the spot catalog, each spot with a checkbox, its coordinates with a button that copies them (to work out the drive to an unfamiliar spot in a navigation app) and, once chosen, the drive from home in 15-minute steps (a newly chosen spot starts at one hour, never more than the longest drive in the profile; the same on the map where a spot is added). "Map | List" shows the catalog on a map first, opened where every spot is in sight, the chosen ones standing out, or as the list; a tap on a spot brings up its row under the map, as in the list. "Done" floats at the bottom centre over the list and the map and follows the chosen spots as favorites. It appears once the rider has done something in this visit (chosen a spot, dropped one, set a drive, added a spot on the map) and a spot is chosen; as the last step of onboarding it is there whenever a spot is chosen. There is no way on without a spot: a rider who has a profile but follows no spot starts the app on the picker, also on a first launch without a connection, where it stays with its "Retry" until the catalog arrives (system back still returns to the previous step).

A rider without their own kites, at a resort for example, turns on "I rent kites" under "Your kites". While it is on, the app counts the common sizes from 5 to 17 m² (twelve of them) as available and recommends the one to take; the rider's own kites are kept, hidden, and come back when it is turned off. It applies at once, is kept on the phone only and is never sent to the server, which always has the rider's own kites ([ADR 0021](docs/adr/0021-rental-kites-are-a-device-setting.md)).

The app speaks English and Russian. It follows the phone, and the profile has a language choice (each language by its own name) that applies at once and stays on the device. Strings come from Compose Multiplatform resources, which read the platform's locale, so a new language composes the screens again; the back stack and every screen's ViewModel live above that, and the rider stays where they were, with what they typed.

After that the app opens on Today, with Today, Spots and Profile as tabs (the Crew tab is hidden for now, see [Crew](#crew)). The Profile tab is the same form, saved in place: "Save" appears once something changed, and a failed save says why and keeps what was typed. The form's button ("Continue" in onboarding, "Save" in the tab) stands under the form and over the keyboard, so it is in reach wherever the form is scrolled to; only a window too short for that (a phone on its side with the keyboard up) keeps it at the end of the form. Today's empty states lead to the profile or the spot picker.

The profile also has the switch for [notifications](#notifications), off until the rider turns it on. There is no separate Settings screen: units, language and the alerts switch are in the profile.

At the bottom of the Profile tab a quiet "Delete account" button removes the account for good. A dialog says what goes (the profile, the list of the rider's spots and the notification settings) and that the spots the rider added to the catalog stay. The request runs in the dialog; when it succeeds the phone forgets the user (tokens, installation id, settings, cached data; the language and the position question stay) and the app starts over at the welcome screen. The next sign-in from the same phone is a new, empty user. The server implements its half after the next client release. Until then the button is switched off in the app (`AppFeatures.accountDeletion`), so no build offers an action that can only fail; the code and its tests stay ([ADR 0019](docs/adr/0019-deleting-an-account.md)).

Text fields keep their own text and cursor while the form lives in the ViewModel's state, so typing never waits for the state to come back; a form filled or rewritten from outside (the saved profile arriving, wind limits converted to a new unit) resets them.

## Spots

The Spots tab opens on a map of the whole catalog, the spots the rider follows in another colour; a tap on any spot opens its screen. A rider who follows no spot gets the same map (every spot a tap away, where "Add to mine" is) and a list that says so. "Map | List" switches to the list of the followed spots, which is what shows by itself when the base map cannot load (no connection). Each card says whether its wind sectors are checked, and has a favorite switch (favorites get an answer on Today every day), the drive from home in 15-minute steps, a link to the hourly forecast and "Remove". "Add spots" opens the spot picker, which returns to the tab. In the picker, a line under "Map | List" says to pick from the existing spots, and a button at the bottom right ("Create a new spot") opens the map where a missing spot is added.

- **Saved as you go:** there is no "Save" button. A change shows at once with "Saving…" until its save ends, so the card never jumps back to an older value; the save ends with the cache read after it, so nothing stays behind when the tab was hidden meanwhile. A spot gets one request at a time: taps made while one runs are sent together when it is done.
- **Writes finish:** a write the rider asked for completes even if they leave the tab meanwhile. The writes of one spot (saves, a removal, its undo) run in the order they were made. "Undo" leaves a spot alone that was followed again meanwhile, from the picker for example.
- **Failures:** a write that fails puts the spot back as it was and says why in a snackbar. "Remove" hides the spot at once, with "Undo" in the snackbar to follow it again with the same drive and favorite flag.
- **Refresh:** the tab refreshes when it opens and on pull-to-refresh. `SpotRepository` runs refreshes and writes of the followed spots one at a time, from any screen, so a refresh never brings back the list from before a change.

## Map and location

Every map of spots has the app's own controls in one column at the middle of its end edge: zoom in, zoom out and, under them, "My location" (the map's own compass stays at its top end): on the map where a spot is added or changed, on the spot picker's map and on the Spots tab's map. The column stays where it is when a panel or a notice appears or grows, and moves only as far as needed to stay clear of what the screen covers. Where the part of the map the screen does not cover is too short for the whole column (a phone on its side under a panel), the zoom buttons are left out, since a pinch still zooms, and "My location" stays alone. Tapping "My location" asks the system for the position where the app may not read it yet, shows the rider's position on the map and moves the camera there. If the rider refuses, a short notice says that location is turned off for the app, with a button to the app's settings; if the phone has no position (location services off, no fix), the notice says so and nothing moves.

- **When a map opens:** a map that was not opened for a particular spot goes to the rider once their position is known when the permission is granted. A rider who was never asked is asked once, ever (the app remembers that it asked, as a device setting); after a refusal the map opens as it did before, on the rider's spots or the world. A map opened on a spot opens on that spot and asks nothing.
- **Privacy:** the position is read on the phone, drawn on the map and used to move the camera. It is not sent to the server, not stored and not logged ([ADR 0016](docs/adr/0016-the-riders-position-on-the-map.md)).
- **Privacy, identifier:** on Android the account is named by an id derived from the phone's `ANDROID_ID` with a one-way hash; the raw value is not stored, logged or sent, and the server keeps only a hash of the derived id ([ADR 0017](docs/adr/0017-the-profile-belongs-to-the-device.md)).
- **Permissions:** Android asks for the approximate and the precise location together and either is enough (`ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION`); iOS asks "when in use" (`NSLocationWhenInUseUsageDescription`). The rules are plain Kotlin in `core/location`, tested without a device with a scripted permission; the map's drawing of the position and the system dialogs are checked on a device.

## Crew

> **Hidden for now.** The crew features are switched off (`AppFeatures.crew`, bound in Koin, off in the app): no Crew tab, an invitation link opens nothing, Today shows no "I'm going" and no rides and does not fetch them, and Welcome does not mention the crew. The code and its tests stay, and the text below describes what comes back with the switch.

The Crew tab shows one of the rider's crews, with chips to switch when there are several: its invite code with "Invite friends" (the system share sheet), its rides by day, and its members. A rider without a crew creates one or joins with a code. The shared invitation carries the code and a link, `pursuitofwind://invite/CODE`: opened on a phone with the app, it shows the Crew tab with the code already in the join dialog, and the rider confirms; a new rider sets up first and meets the dialog right after ([ADR 0015](docs/adr/0015-links-into-the-app-with-a-custom-scheme.md)). To see a live crew in this build, join the Weekend Crew with the code `WIND-4KQ7`.

- **Rides:** each card has the spot, who drives and when they leave, the window at the spot, where to meet, who rides along and the free seats, and a link to the spot's forecast. A cancelled ride stays, crossed out, until its window ends.
- **One action per ride:** "Take a seat" shows the seat at once. If someone else got the last seat first, the car shows full again and a snackbar says so. A passenger can leave; the driver can cancel, after confirming. These finish even if the rider leaves the tab.
- **Live:** while the tab is shown it fetches the crew's feed every 30 seconds, so the members' rides and seats appear as they happen. Offline, the saved crew stays with a notice.
- **"I'm going":** a GO card on Today has "I'm going" when the rider has a crew and is not in a car that day yet. It opens a short form: the crew, the free seats and where to meet. The ride covers the riding window and leaves at the time to leave, or at the next quarter hour once that has passed. Today and the Crew tab then show "You drive".

## Today

The first screen answers "go?" for today and the next two days, across the rider's favorite spots.

- **GO** names the spot, the window in the spot's local time, the wind range in the rider's unit, the kite, when to leave (or "leave now"), how much the weather models agree, and who from the crew is driving there that day with how many free seats. The other spots with a window that day follow as chips with the spot's name only, each opening that spot; the rides come under them and "Route" is the last thing on the card.
- **Route:** every GO card has a "Route" button, the last thing on the card. It opens Google Maps with the way to the spot (the Maps app when it is installed, otherwise the browser; the same link on iOS). Only the spot's coordinates go into the link: the app does not read or send the rider's position for it, and it passes no travel mode, so Maps chooses. When nothing can open the link, a short message says so on Android; iOS gives the app no answer, so there is none there ([ADR 0020](docs/adr/0020-route-to-a-spot-with-a-web-link.md)).
- **NO-GO** gives the main reason in plain words and the next good day; with several spots, each is a chip with its name that opens that spot's forecast.
- Every state is designed: placeholders while the first answer loads, a prompt when the profile or a favorite spot is missing, an error with retry when there is nothing cached, and cached answers with a notice when the device is offline, the forecast is getting old or the crew's rides could not be updated.
- The screen refreshes when it opens, when it comes back after half an hour or after a failed refresh, as soon as a new favorite spot is chosen, and on pull-to-refresh. Decisions are recomputed every minute, so "leave by" stays true while the screen is open; once the time to leave has passed, the card shows only the riding time that is left.
- **The forecast's source is named where a forecast is shown.** Under the disclaimer, on Today and on a spot's screen, one quiet underlined line reads "Weather data by Open-Meteo.com" and opens that site: the licence of the data (CC BY 4.0) asks for a link next to them. When nothing can open the link, a short message says so.
- Verdicts are an icon, a word and a color, never color alone. Each day reads as one heading item to screen readers, which also get a "Refresh" action instead of the pull gesture. Light and dark themes, English and Russian, and a test that no text is cut off at twice the font size.

Each screen is a feature package with `domain`, `data`, `presentation` and `di` layers, and its ViewModel follows MVI: intents and incoming data become results, a pure reducer folds them into the state the view renders ([ADR 0008](docs/adr/0008-mvi-presentation-in-feature-packages.md)).

The screen is tested on the desktop JVM without an emulator: its ViewModel against the real data layer (the fake backend, Room, DataStore), and the UI with Compose UI tests.

## Spot detail

A spot's screen shows one day: the day that was opened (a tap on tomorrow's card on Today opens tomorrow), otherwise today from the current hour on, with no past hours. A day in the past or one the forecast does not cover shows today; nothing on the screen switches days, and the way to another day is back to Today.

- **A map above the chart**, as tall as the chart: the base map with the spot's pin and an arrow towards its water. It takes no gestures and has no buttons; the whole picture is one tap that opens the app's map on this spot, chosen, with the camera on it and no question about the rider's location ([ADR 0016](docs/adr/0016-the-riders-position-on-the-map.md)); back returns to the spot's screen. Without a base map (no connection) a quiet placeholder of the same height takes its place and nothing else changes.
- The wind chart is drawn on a canvas, without a chart library. Each hour gets a bar of mean wind in the color of its verdict, a tick at the gusts, and an arrow for the direction. A band shows how far apart the weather models are, and night is tinted. **A session window is highlighted on the chart itself**: a stronger tint in the GO color with a stripe along its top, muted when the window is too short for the rider after the drive; there is no list of windows. The time axis uses the spot's time zone; the day of a clock change keeps both hours apart. The chart scrolls sideways only when the day does not fit, and the first hour chosen is the start of the first window worth riding, otherwise the first hour.
- **The chosen hour is one line under the chart**: its time, the verdict, the wind with its gusts and direction, the kite size when there is one, the temperature and, for an hour that is not a GO, its most severe reason in words. It wraps at a large font.
- The drawing is for the eye only. On top of it, one invisible cell per hour is read by screen readers ("Saturday 13:00: 20 kn, gusts 25 kn, wind from the west, GO, in your session") and takes taps, so the chart works without seeing it. Back is a button in the top bar, not only a gesture. Refresh is the pull gesture, with no button for it; screen readers get a "Refresh" action on the title instead. Time runs left to right in right-to-left languages too.
- **A spot that is not one of the rider's** (any spot of the catalog, for instance from the Spots tab's map) shows its forecast all the same, judged with the usual one-hour drive (never more than the rider's longest drive) and without a drive time in the header, plus **"Add to mine"**, floating at the bottom centre. It follows the spot as a favorite with that same drive; while it runs the button is busy, and on success the button goes and the header shows the drive. A failure says why above the button, which stays. A spot that is in neither list shows "Spot not found" after one look at the catalog.
- The map's tap target is a transparent box over the map, because on a device the map is a platform view that takes the touches that reach it; the map beneath gets none, its credits stay visible. On Android the preview's map is drawn into a texture, not a surface, so that rounded corners and scrolling work. How the preview takes touches, clips and scrolls was not run here: it is for the owner's emulator and simulator.
- **"Route"** at the bottom of the screen, for any spot whose place is known (under "Add to mine" when that shows), opens Google Maps with the way to the spot, as on Today: only the spot's coordinates go into the link, not the rider's position ([ADR 0020](docs/adr/0020-route-to-a-spot-with-a-web-link.md)).
- The states are the same as on Today: loading, an error with retry, cached data with a notice, and a message when the spot is not known.

Screens are connected with Navigation 3 in one place, `app.navigation`. The back stack is a list of serializable destinations, each with its own ViewModel; Today asks for a spot through an MVI effect and does not know the spot screen ([ADR 0009](docs/adr/0009-navigation-3.md)); the spot's screen opens the map on that spot with `SpotMap(showing = …)`. There is one back stack: Today is its root once the rider is set up, other tabs sit on top of it, so back from a tab returns to Today, and the tabs show only while a tab is on top: a bar on a phone, a rail along the side on a tablet or a wide window. On a tablet a spot opened from Spots shows beside the list, and Today shows its days side by side. Where the app starts depends on whether a profile is cached.

## Notifications

The app can tell the rider about a new session window while it is closed. The server does not send pushes yet, so the phone checks by itself.

- **What the rider sees:** one notification per GO day. The title names the day and the spot. The text gives the riding time in the spot's local time, the kite, and the time to leave in the rider's time zone, as the Today card does. It is in the language picked for the app. Tapping it opens that spot's forecast at that day.
- **Switch:** in the profile, off by default. The system asks for notification permission only when the rider turns the switch on. The switch shows what the rider wants and can always be turned off again; if the system does not show the app's notifications, the profile says so and offers the system's settings, and the choice is stored once notifications are allowed.
- **How it works:** the check is common code. It fetches the forecasts of the favorite spots, decides today and the next two days with the same rule as Today, and announces each GO day that is news. A window counts as the announced one when spot, local date and time overlap, and a day is news only when none of its windows was announced, so a forecast that moves the start by an hour, or ranks another favorite first, announces nothing again. A favorite whose forecast cannot be fetched is left out of that check; for a lost connection or a 5xx the check also asks the scheduler to try again.
- **Android:** WorkManager runs the check once an hour, only with a network connection, with exponential backoff. The schedule follows the stored choice and is put right every time the app's process starts. Turning off the app's notifications, or just their category, in the system's settings shows in the profile as blocked.
- **iOS** (written and compiled, not yet run on a device): the same check runs as a background app refresh task (`BGTaskScheduler`). Each run asks for the next one, an hour ahead at the earliest, and iOS decides when it really runs: later, less often, or not at all with Background App Refresh off, in Low Power Mode, or after the rider swipes the app away. So an alert can come hours later than on Android, or not come. There is no retry of its own: a failed run is followed by the next one asked for. Notifications go through `UNUserNotificationCenter`; a tap opens the notification's link, and one that arrives while the app is in front is shown as a banner. The Swift side is an app delegate that calls one Kotlin function at launch, which starts the shared code also when iOS starts the app in the background with no screen.
- **Limits:** local notifications only. A check runs at best once an hour; Doze and battery optimisation decide when it really runs. A notification is not withdrawn when a later forecast changes its mind. Nothing is announced while notifications are blocked. On iOS a check is best effort, as said above. When the server sends pushes, whether the local check stays as a fallback is undecided ([ADR 0011](docs/adr/0011-local-notifications-until-the-server-exists.md)).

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

Debug builds alone allow plain HTTP, and only to the developer's machine (`10.0.2.2`, `localhost`); everything else is HTTPS. On iOS the address is `API_BASE_URL` in the git-ignored `iosApp/Configuration/Config.local.xcconfig` (written as `https:/$()/api.example.com`, because `//` starts a comment there); `setup.sh` copies it there from `local.properties`, and the app reads it from `Info.plist`. A first Run Script phase in the Xcode project stops the build with an error while it is empty, and the app's start fails the same way as a backstop. That half was written without Xcode and has not been built or run yet. The server will send pushes; the app's seam for the device's token is `PushTokenSource`, which no platform fills yet.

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

## Roadmap

1. Bootstrap: build, modules, CI — done
2. Decision engine: verdicts, windows, kite sizing — done
3. API contract and a fake backend for tests — done
4. Data layer: network, cache, offline — done
5. Design system and the Today screen — done
6. Spot detail with the hourly wind chart, and navigation — done
7. Screens: onboarding, Profile with the app language, Spots, Crew with "I'm going" — done (its former Settings contents live in the profile)
8. Background evaluation, local notifications and links into the app — Android done; iOS written and built for the simulator in CI, the app not yet run on a simulator or a device
9. Ready for a server: a build takes its address, the engine and the contract are published for it, release builds with R8 — done; store listings and push are with the server phase
10. Every build talks to a server; the fake backend is for tests only — done (the iOS half is built only in CI, which gives the address on the command line; `Config.local.xcconfig` is not yet tried on a Mac)
11. Deleting an account: the contract (`DELETE /v1/me`, version 1.1.0), the data layer, the Profile action and the tests are done, and the action is switched off in the app until the server has its half, which is next, after a client release
12. Server phase, in its [own repository](https://github.com/fakeEsseckers/PursuitOfWind-backend): the API and a staging are running; push, store listings, guided tours and spotlight hints are still to come

## Disclaimer

Pursuit Of Wind supports a decision; it does not replace judging conditions on the spot and is not safety advice.

## License

[Apache License 2.0](LICENSE). The `iosApp` Xcode project scaffolding is adapted from JetBrains' [KMP-App-Template](https://github.com/Kotlin/KMP-App-Template) (Apache 2.0).
