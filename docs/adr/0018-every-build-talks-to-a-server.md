# 0018. Every build talks to a server

- Status: Accepted; amends [0010](0010-live-fake-backend-instead-of-demo-mode.md) and [0005](0005-contract-first-api-with-in-app-fake-backend.md) on where the fake backend runs
- Date: 2026-12-13

## Context

Until now a build of the app without a server address ran on the in-app fake backend (`Environment.of(null)` returned `Environment.Fake`). A server exists now: `fakeEsseckers/PursuitOfWind-backend` (Ktor on PostgreSQL) implements `api/openapi.yaml` and runs on a staging. A build installed without `-Ppursuitofwind.apiBaseUrl` silently showed the fake backend's seeded spots in place of the real catalog. That looked like a broken server, and it cost a debugging round to see that the build had simply never been pointed at one.

The repository is public, so the address of the staging or of a production server cannot be written into it. It has to come from the developer's machine or from CI.

## Decision

- **A build of the app always talks to a server.** `Environment.of(baseUrl)` in `:shared:data` throws on a null or blank address and returns `Environment.Remote` otherwise. No entry point can choose `Environment.Fake`.
- **The address comes from outside the repository.** Android takes the first of `-Ppursuitofwind.apiBaseUrl=<origin>`, the same key in the git-ignored `local.properties`, and the environment variable `API_BASE_URL`. It is an origin (`https://api.example.com`), no path. It is resolved when `BuildConfig` is generated, so tasks that do not build the app (`:shared:data:jvmTest`, `help`, publishing the artifacts) need none. A build of the app without one fails with a message that names the three ways; an address that is not an origin fails the build too. On iOS the address is `API_BASE_URL` in `iosApp/Configuration/Config.local.xcconfig` (git-ignored), and a Run Script phase stops the Xcode build with an error while it is empty.
- **`./scripts/setup.sh` asks for the address once.** It writes it to `local.properties` (or takes `$API_BASE_URL`), never overwrites a value, and copies it to `Config.local.xcconfig`.
- **Checks and releases.** `./scripts/check.sh` builds the debug APK with the placeholder `https://api.example.invalid` when it has no address, says so, and the APK is not for installing. `scripts/build-release-apk.sh` and `release.yml` require `API_BASE_URL` and always build the App Bundle. In the workflows it is a repository secret (at first a repository variable; changed on 2026-12-16, before the first release that needed it): GitHub prints a step's variables in the log, which anyone can read in a public repository, and masks a secret there. CI's Linux job passes the same secret to the check when it is set.
- **The fake backend stays for automated tests.** `FakePursuitOfWindServer`, `Seed` and `Environment.Fake` remain in `:shared:data`, and the tests stand on them (`testGraph(...)`, `DataModuleTest`, the contract tests). It is still an in-process Ktor engine at the HTTP layer, still deterministic for a seed and a sequence of requests, and tests still use no fake repositories. The properties that ADR 0010 gave it hold in tests, not in the app.

## Alternatives considered

- **Keep the fallback to the fake backend and make it visible** (a banner, a log line) — the build would still run on data that is not real, and every screenshot or manual check would need the reader to know which backend it came from.
- **Put the staging's address in the repository as a default** — a build would work out of the box, but the address of a running server would be public.
- **Move the fake backend into a test-only module now** — this makes the rule structural, because the app could not contain the fake at all. It is a large move: the fake, its seeds and its profiles are used by `:shared:data` and `:shared:app` tests, and the module graph and the iOS framework export would change. The rider gains nothing from it today. Left for later.

## Consequences

- Positive: what a rider sees is what the server has. A build that is not pointed at a server cannot be installed by mistake.
- Positive: the repository carries no server address.
- Neutral: the address is not a secret from a rider. Every app that is handed out, and every APK attached to a release, holds it, and it can be read out of the file. Keeping it out of the repository and out of the logs keeps it away from whoever only reads the repository; what protects the server is the server itself (its limits on requests, its checks of every call), not the address being unknown.
- Negative: a fresh clone needs one step, `./scripts/setup.sh`, or one of the other two ways, before the app builds.
- Negative: the fake backend's code, its seeds and the sample catalog still ship in the binary. Nothing can turn them on, but they are there.
- Negative: an app that ran on the fake backend kept its data under another name (`Environment.Fake.storageName`). That data stays on the device unused. Remove the old app once before installing the new build.
- Negative: the iOS half is not verified. The Run Script phase, `Config.local.xcconfig` and the `API_BASE_URL` build setting were written on Linux and have not been built or run with Xcode. Later (2026-12-15): CI's macOS job builds the app for the simulator with `API_BASE_URL` given on the command line, so the build setting and the phase letting an address through are built. `Config.local.xcconfig`, the phase stopping a build without an address, and any run of the app are still untried.
- Negative: a developer without a reachable server cannot run the app. Tests, which use the fake backend, are the way to exercise the screens without one.
- When we would revisit: moving the fake into a test-only module, when the move costs less than it does now, or when the fake's presence in the binary becomes a problem (size, review, or a store question).
