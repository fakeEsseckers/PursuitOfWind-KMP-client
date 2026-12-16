---
name: kmp-module-conventions
description: Module layout, source sets, dependency rules and platform-code policy for the Pursuit Of Wind Kotlin Multiplatform project. Use before creating or moving files, adding a Gradle module or dependency, writing androidMain/iosMain code, or deciding between expect/actual and an interface.
---

# KMP module conventions

## Modules and what lives where

| Module | Targets | Contains | Must not contain |
| --- | --- | --- | --- |
| `:shared:windengine` | android, ios (arm64, simulatorArm64), jvm | engine types and pure functions | any I/O, DI, serialization, platform API |
| `:shared:contract` | android, ios, jvm | `@Serializable` DTOs mirroring `api/openapi.yaml`, error body, enums | business logic, mapping to domain |
| `:shared:data` | android, ios, jvm (tests only) | Ktor client, `FakePursuitOfWindServer`, Room 3 (KSP), DataStore, repositories, `AppError`, DTO↔domain mappers, platform service interfaces, `dataModule(environment)` | Compose, ViewModels |
| `:shared:app` | android, ios, jvm (tests only) | screens as `feature.<name>` packages with MVI ViewModels and Compose UI, `core` (MVI base, design system), navigation, DI graph (`appModules`, started by `startPursuitOfWind` on Android and `startPursuitOfWindIos` on iOS); Android implementations of platform services (`androidMain`: notifier, permission, WorkManager scheduler and worker); exports iOS framework `PursuitOfWindKit` | Ktor or Room types in public APIs |
| `:androidApp` | android | `Application`, `MainActivity` (hands `pursuitofwind://` links to `openLink`), manifest (the `POST_NOTIFICATIONS` permission, the link intent filter); signing later | shared business logic |
| `iosApp/` | — | Xcode project, SwiftUI `App`, `Info.plist`, BG task registration | business logic |
| `:testing:openapi` | jvm (plain Kotlin/JVM) | `OpenApiSpec`: loads `api/openapi.yaml`, validates JSON against its schemas, checks recorded requests and responses | anything production code needs |

Allowed dependency direction: `contract` and `windengine` are independent leaves and do not depend on each other. `data → windengine, contract`. `app → data, windengine, contract`. `androidApp → app`. Nothing depends on `app` except entry points. The rules live in `moduleGraph { }` in the root `build.gradle.kts`; `checkModuleGraph` (part of `check`) fails on any other project dependency. A new module needs a line there. Test-support modules are declared with `testSupport(":testing:x")`: any module may use them from its test source sets, none from production code. `:testing:openapi` is plain JVM, so it goes into `jvmTest`.

## Gradle rules

- All versions live in `gradle/libs.versions.toml`. Never hard-code a version in a build file.
- Shared build logic goes into convention plugins in `build-logic/`, not copy-pasted blocks:
  - `pursuitofwind.kmp.library` — KMP + `com.android.kotlin.multiplatform.library`, iOS arm64 + simulatorArm64, JDK 21 toolchain, compileSdk/minSdk from the catalog, Android host tests, warnings as errors, `kotlin-test` in `commonTest`. Modules add `jvm()` themselves when they need it.
  - `pursuitofwind.compose.multiplatform` — the above plus Compose Multiplatform and the Compose compiler.
  - `pursuitofwind.quality` — ktlint and detekt (applied by the KMP plugin and by `:androidApp`).
  - `pursuitofwind.root` — `moduleGraph { }` and `checkModuleGraph` (root project only).
- A module build file states only what is specific to it: `kotlin { android { namespace = appNamespace("engine") } }`, `explicitApi()`, `jvm()`, dependencies. `appNamespace()`, `androidCompileSdk` and friends come from `io.github.esseckers.pursuitofwind.buildlogic`.
- Android targets of KMP library modules use `com.android.kotlin.multiplatform.library` with the `kotlin { android { } }` block (`androidLibrary { }` is deprecated in AGP 9.3). Only `:androidApp` applies `com.android.application`; AGP 9 compiles its Kotlin without the Kotlin Android plugin.
- Namespace root is defined once as `pursuitofwind.namespace=io.github.esseckers.pursuitofwind` in `gradle.properties`, so it can be changed in one place. The Android `applicationId` uses the same value.
- Turn on configuration cache, build cache and parallel builds. Keep `org.gradle.jvmargs` sized for 16 GB machines (Codespaces 4-core).
- `explicitApi()` in `windengine` and `contract`.

## Platform code policy

1. **Interface + DI first.** Platform services are interfaces in `commonMain` of `:shared:data` (or `:shared:app` if UI-only), implemented in `androidMain` / `iosMain`, bound in Koin platform modules:
   - `LocalNotifier` — shows a local notification (`:shared:app` `core/platform`; `AndroidLocalNotifier` in `androidMain` with one channel; bound in `startPursuitOfWind`)
   - `NotificationPermission` — whether notifications show, the system's dialog, the system's settings (`AndroidNotificationPermission` asks through `VisibleActivity`)
   - `BackgroundRefreshScheduler` — schedules the hourly check for new windows and says whether the device runs it (`available`). `WorkManagerRefreshScheduler` and `WindowAlertsWorker` in `:shared:app` `androidMain`; on iOS `IosBackgroundRefreshScheduler` on `BGTaskScheduler` (an app refresh task, best effort), with `IosLocalNotifier` and `IosNotificationPermission` on `UNUserNotificationCenter`, bound in `startPursuitOfWindIos` (`iosMain` `app/IosStart.kt`). Tests bind `RecordingLocalNotifier`, `RecordingNotificationPermission` and `RecordingBackgroundRefreshScheduler` (`RecordingNotifications.kt`)
   - `SecureTokenStore` — Keystore AES-GCM + DataStore on Android, Keychain on iOS
   - `ShareLauncher` — the system share sheet for an invitation (`:shared:app` `core/platform`, bound in `startPursuitOfWind` and `startPursuitOfWindIos`)
   - `LinkLauncher` — opens a web link outside the app, such as the route to a spot in Google Maps (`:shared:app` `core/platform`, bound in the same places; says whether anything opened it, which iOS cannot tell; `RecordingLinkLauncher` in tests)
   - `AppLocale` — the app's language for resources (`:shared:app` `app/language`, bound in the same places; `RecordingAppLocale` in tests)
   - `TextClipboard` — copies text such as a spot's coordinates (`:shared:app` `core/platform`, bound in the same places; says whether the system showed what was copied, as Android 13+ does, so the app shows a snackbar only where it did not; `RecordingTextClipboard` in tests)
   - `SpotMap` — the map of spots (`:shared:app` `core/map`). `MapLibreSpotMap` draws it from common code and is bound in the same places; MapLibre's JVM artifact cannot run in JVM tests, so `testGraph` binds a `ScriptedSpotMap`

   - `PushTokenSource` — the device's push token for the server (`:shared:app` `core/platform`). No push service is wired yet, so every platform binds `NoPushToken`; `PushTokenRegistrar` (`app`) sends a token to the server at start when there is one
2. **expect/actual only for small factories**: Room database builder, Ktor engine, DataStore path, platform name. No `expect class` with logic.
3. Never put Android or iOS types in `commonMain` signatures.
4. iOS-specific Kotlin lives in `iosMain` and calls platform frameworks directly (today `platform.Security` for the Keychain, `platform.UIKit` for the share sheet and clipboard). Swift code in `iosApp` stays thin: the app entry hosting `MainViewController()`, an app delegate that calls `startPursuitOfWindIos()` at launch (the graph, the notification delegate and the background task's handler are Kotlin), and `.onOpenURL` handing a link to `openLink`.

## Package layout inside a module

Library modules (`windengine`, `contract`, `data`):

```text
io.github.esseckers.pursuitofwind.<module>/
  model/        # types
  internal/     # implementation details, `internal` visibility
  di/           # Koin modules
```

`:shared:app` is organised by screen (`docs/adr/0008-mvi-presentation-in-feature-packages.md`):

```text
io.github.esseckers.pursuitofwind/
  app/                      # App(), di/appModules(), navigation/ (Navigation 3), language/ (AppLocale), platform entry points
  core/
    Extensions.kt           # CollectEffects, launchFinishing, Clock.ticks: helpers every screen uses
    mvi/                    # MviViewModel, Reducer
    domain/                 # rules several features share (RideRulesMapper) and their *Entity types
    refresh/                # a screen's refresh status and the notice above its content
    designsystem/           # theme/, component/, icon/
    platform/               # platform UI services: ShareLauncher, TextClipboard, LinkLauncher
    link/                   # links the app hands to other apps: routeLink (Google Maps), the forecast source's site, and what opens them
    map/                    # SpotMap and its MapLibre implementation
    ui/                     # formatting and labels shared by screens
    resources/              # generated Res (packageOfResClass)
  feature/<screen>/         # welcome, today, spotdetail, profile, spots, spotpicker, spotmap, crew, rideoffer, alerts (no screen)
    domain/entity/          # the feature's domain types, named *Entity
    domain/mapper/          # pure rules over those types that one layer uses (`RefreshErrorMapper`, `TodayEvaluationMapper`), with tests
    domain/repository/      # the repository interface the feature needs
    data/repository/        # its implementation over the :shared:data repositories
    presentation/model/     # State, Intent, Effect, UI models
    presentation/mapper/    # state mappers (called by the reducer only) and their pure helpers
    presentation/viewmodel/ # ViewModel, Result, Reducer
    presentation/navigation/ # Route: state and effects to the Screen, navigation lambdas out
    presentation/view/      # Screen and its parts
    presentation/preview/   # @Preview functions and the sample states they and UI tests use
    di/                     # the feature's Koin module
```

`alerts` is a feature without a screen: `domain` (the rule, `NewWindowsMapper`), `data`, `presentation` (`WindowAlertsCheck` and `AlertsSchedule` instead of a ViewModel) and `di`. Its entry point for a platform scheduler is `app/WindowAlerts.kt`.

Packages are not Gradle modules: a feature must not import another feature, and nothing enforces it at compile time, so reviewers check it. Test source sets mirror the same packages; shared fixtures of a feature sit at `feature/<screen>/` in `commonTest`.

Prefer `internal` for anything not used by another module.

## Class layout

Inside a class or object: properties and `init` blocks first, then public functions, then private ones, and the companion object last. detekt's `ClassOrdering` checks what it can (properties before functions, the companion object last); public before private is kept by hand.

## Checklist before adding a dependency

1. Is it multiplatform for every target the module has? Check Context7 or the library docs.
2. Is it the latest stable version? Add it to the version catalog with an alias.
3. Is there an existing dependency that already does the job?
4. Does it pull Android or iOS types into `commonMain`? If yes, it belongs in a platform source set.
5. Mention the new dependency and why in the PR description.

## Same code, different runtimes

Common code runs on three runtimes, and host tests only cover one of them: Android host tests run on the desktop JVM, not on Android's runtime. Known differences that compile and pass on the JVM but fail on a device:

- `Regex` on Android uses ICU, which rejects patterns the JVM accepts, such as an unescaped `}`. Prefer simple string parsing in common code; when a pattern is needed, escape every brace (`\{`, `\}`) and run the app on an emulator before the PR.
- Anything in `androidMain` (Keystore, file paths, `Context`) only runs on a device or emulator. Say so in the PR when it was not run.

