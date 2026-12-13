---
name: fake-server
description: How Pursuit Of Wind's fake backend, which automated tests use as their server (an in-process Ktor engine; the app never runs on it), works and behaves like a live server — adding fake routes, seeds, forecast model runs, the controllable clock and network simulation. Use when touching FakePursuitOfWindServer, Seed, ForecastProfile, Environment or ControllableClock.
---

# Fake server

The fake backend is how tests get a server. The app does not run on it: since ADR 0018 `Environment.of(baseUrl)` fails on a missing address and no entry point can choose `Environment.Fake`. Its code is still compiled into the app, unreachable.

## Why the fake sits at the HTTP layer

The whole data layer — serialization, headers, token refresh, error mapping, retries — runs for real against `FakePursuitOfWindServer`. The real backend is the same data layer with another `Environment` (base URL + Ktor engine), nothing else. Do not add fake repositories that bypass HTTP.

## Building blocks (all in `:shared:data`, package `io.github.esseckers.pursuitofwind.data.fake`)

| Piece | Responsibility |
| --- | --- |
| `FakePursuitOfWindServer(clock, seed, dispatcher)` | public entry point: `engine` (`internal/FakeEngine`, keeps no request history), `BASE_URL`, `networkMode`; handles one request at a time under a `Mutex` |
| `NetworkMode` | `NORMAL`, `SLOW` (2 s on the injected dispatcher), `FLAKY` (30% `503` + `Retry-After: 1`, seeded), `OFFLINE` (throws `kotlinx.io.IOException`) |
| `ControllableClock` | a `kotlin.time.Clock` with `advanceBy(duration)` and `set(instant)`; tests give it to the fake and the app |
| `Seed`, `SeedSpot`, `SeedCrew`, `SeedMember`, `SeedRide`, `ForecastProfile`, `MemberActivity` | deterministic initial state; `Seed.default(now)` has five spots, the Weekend Crew (`WIND-4KQ7`), one ride, and members who act on their own |
| `internal/Router` | method + path → `ApiRoute` and path parameters |
| `internal/FakeApi` | one handler per `ApiRoute` (checked complete at startup), Bearer authentication, `Idempotency-Key` storage and replay |
| `internal/*Routes` | `AuthRoutes`, `ProfileRoutes`, `AccountRoutes` (`DELETE /v1/me`, which also removes the user from every crew), `SpotRoutes`, `CrewRoutes`, `RideRoutes`: the operations |
| `internal/FakeState` | users, tokens, profiles, the catalog (seeded spots, then the ones riders add), followed spots, crews with their feeds, rides, idempotency records, model runs per spot; `RideChanges.kt` holds the ride changes routes and members share |
| `internal/CrewLife` | the seeded members acting: caught up before every request, plus the race for a ride's last seat |
| `internal/ForecastGenerator` | hourly forecasts for `ecmwf`, `icon`, `gfs` as a pure function of seed, spot, hour, model and model run; `SunTimes` sets `isDaylight` |
| `internal/PlaceForecasts` | the `ForecastProfile` of a spot a rider adds, from its place (snapped to about 10 m) and the seed; warmer nearer the equator; moving the spot gives the new place's. Crew members only ride to the seeded spots (`FakeState.seededSpotIds`) |
| `internal/Validation` | the spec's field limits and cross-field rules, failing with `422 VALIDATION_FAILED` |

Rules:

- Determinism: every random source takes a seed, one stream per purpose (tokens, invite codes, the members' schedule, the last-seat race), so more draws of one kind never change another; ids are sequential per prefix (`usr_0001`, `crw_0001`, `evt_000001`). The same seed, clock and sequence of requests always produce the same responses (tests depend on it). A test about something else turns a coin flip off (`lastSeatRace = 0.0`) instead of relying on how it falls.
- Time comes only from the injected `Clock`; delays only from `delay` on the injected dispatcher. No `Clock.System`, no `Thread.sleep`.
- Errors are thrown as `ProblemException` from `problem(…)`, `notFound(…)`, `invalid(…)`, `check422(…)`; `FakeApi` turns them into `application/problem+json`. Any other exception from a handler becomes `500 INTERNAL`.
- Enforce only what `api/openapi.yaml` states (schema limits, rules in schema descriptions); a new rule goes into the spec first. Strings are stored as sent.
- `Idempotency-Key` applies to authenticated mutations only; the token endpoints ignore it.
- `Seed` validates itself (unique ids and invite codes, rides that fit their crew, seats and spot), so a broken seed fails when it is built.
- The fake validates the Bearer token and honors `Idempotency-Key` exactly as described in skill `api-contract-workflow`.
- Seeded users (Andrei, Mira, Jonas) cannot sign in; the signed-in user joins the Weekend Crew with its invite code.

## Adding or changing a fake route

1. Make sure the operation exists in the spec, the DTOs and `ApiRoute` (contract first).
2. Write the handler in the matching `*Routes` class: read path parameters with `call.pathParameter`, decode the body with `call.decode(Dto.serializer())`, validate, change `FakeState`, append feed events with `state.addEvent` when crew members should see the change, bump the ride `version` on every ride change, and return the DTO with `json(…)`.
3. Register it in the `handlers` map of `FakeApi` (startup fails if an `ApiRoute` has no handler).
4. Reach every success and error status of the operation in `Tour.kt`; `FakeServerContractTest` validates the exchanges against the spec. Test behavior beyond the schema in `commonTest` with `fakeDriver()`.

## Behaving like a live server

There is no demo mode (`docs/adr/0010-live-fake-backend-instead-of-demo-mode.md`). Tests talk to the fake as if it were the real server, so it has to feel alive, and it keeps these properties although the app no longer runs on it (ADR 0018):

- **Every forecast request is a new model run.** `SpotRoutes` counts runs per spot and stamps `generatedAt` with the request time. A run moves each hour's wind by up to `ForecastProfile.runDriftKn` and the direction by up to `runDriftDeg`, smoothly over six-hour stretches, mostly the same way for all three models. Hours under way move a quarter as much as hours three days out. `Seed.default` uses 4 kn and 15°, so a pull to refresh always shows a slightly different forecast and a verdict on the edge can flip, as with real model updates.
- Profiles in tests that need fixed numbers leave `runDriftKn` and `runDriftDeg` at zero (`steadyBreeze()` in the app's tests does); then every run is identical.
- **Crew members act on their own** (`MemberActivity`, `internal/CrewLife`; ADR 0010's update). Every one to three minutes of the clock a seeded member takes a free seat, offers a ride on a window the decision engine calls GO for them (at most three rides coming up per crew), or now and then gives up a seat for good. `FakeApi.handle` calls `CrewLife.catchUp(now)` first, so actions happen at their own times as any client sees them; after a long pause, at most three. When a rider asks for the last free seat, `contestLastSeat` lets a member who could take it get it first in `lastSeatRace` of the tries, and the rider gets `409 SEATS_FULL`.
- Tests that need a still crew use `Seed.default(now).copy(memberActivity = null)`; tests of the race set `lastSeatRace` to 1.0 or 0.0. Nothing happens while the clock stands still.

## Environments

`sealed interface Environment { data object Fake; data class Remote(val baseUrl: String) }` in `:shared:data`, entry points (`androidApp`, `iosApp`) only ever get `Remote`, through `Environment.of(baseUrl)`, which throws on a null or blank address; tests pass `Environment.Fake` (for example through `testGraph(...)`) to `dataModule(environment, clock)`. Each environment has its own `storageName`, so its database, DataStore files and secure store are separate. Tests pass a `ControllableClock` as `clock`.

## Sample data

`Seed.default(now)`: five fictional spots on the German coast and inland, added by the crew's members and with sectors drawn by hand, among them `Nordstrand Bay` (rideable 180–300°, danger 60–150°, water 240°), `Salt Lagoon` and `Lake Weiss`, and Andrei's "Weekend Crew" (Andrei, Mira, Jonas; invite code `WIND-4KQ7`) with one ride two days after `now`. App previews and tests use the sample rider "Alex", 80 kg, INTERMEDIATE, kites 7 / 9 / 12 m².
