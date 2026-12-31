# Architecture Decision Records

One decision per file, numbered in order, never renumbered. Superseded records stay and link to their replacement. How to write one: `.claude/skills/adr-writing/SKILL.md`.

| ADR | Title | Status |
| --- | --- | --- |
| [0001](0001-kotlin-multiplatform-and-compose-multiplatform.md) | Kotlin Multiplatform with Compose Multiplatform for both UIs | Accepted |
| [0002](0002-module-structure-and-dependency-rules.md) | Module structure for AGP 9 and enforced dependency rules | Accepted |
| [0003](0003-dependency-version-policy.md) | Stable dependencies inside Kotlin's tested compatibility range | Accepted |
| [0004](0004-decision-engine-as-pure-kotlin.md) | Decision engine as pure Kotlin for three runtimes | Accepted |
| [0005](0005-contract-first-api-with-in-app-fake-backend.md) | Contract-first API with an in-app fake backend at the HTTP layer | Accepted; forecast rule superseded by 0010 |
| [0006](0006-room-3-as-the-offline-cache.md) | Room 3 as the offline cache | Accepted |
| [0007](0007-koin-for-dependency-injection.md) | Koin for dependency injection | Accepted |
| [0008](0008-mvi-presentation-in-feature-packages.md) | MVI presentation in feature packages | Accepted |
| [0009](0009-navigation-3.md) | Navigation 3 for moving between screens | Accepted |
| [0010](0010-live-fake-backend-instead-of-demo-mode.md) | A live fake backend instead of a demo mode | Accepted; where it runs amended by 0018 |
| [0011](0011-local-notifications-until-the-server-exists.md) | Local notifications until the server exists | Accepted |
| [0012](0012-sharing-the-engine-and-the-contract-with-the-server.md) | Sharing the engine and the contract with the server | Accepted |
| [0013](0013-riders-add-spots-on-a-map.md) | Riders add spots on a map | Accepted; the shared catalog superseded by 0022, placing a spot by 0023 |
| [0014](0014-riding-hours-and-the-longest-window-first.md) | Riding hours, and the longest window first | Accepted |
| [0015](0015-links-into-the-app-with-a-custom-scheme.md) | Links into the app with a custom scheme | Accepted |
| [0016](0016-the-riders-position-on-the-map.md) | The rider's position on the map | Accepted |
| [0017](0017-the-profile-belongs-to-the-device.md) | The profile belongs to the device | Accepted |
| [0018](0018-every-build-talks-to-a-server.md) | Every build talks to a server | Accepted |
| [0019](0019-deleting-an-account.md) | Deleting an account | Accepted; the crew and catalog rules superseded by 0022 |
| [0020](0020-route-to-a-spot-with-a-web-link.md) | Route to a spot with a web link | Accepted |
| [0021](0021-rental-kites-are-a-device-setting.md) | Rental kites are a device setting | Accepted |
| [0022](0022-own-spots-only.md) | Own spots only: no crews, no shared catalog, no name | Accepted; which spots Today counts superseded by 0024 |
| [0023](0023-a-spot-in-three-steps-and-sharing-as-text.md) | A spot in three steps, its place as text, and sharing as a message | Accepted; what a card of the Spots tab does superseded by 0024, the kite chips while renting back to 0021 |
| [0024](0024-which-spots-are-in-the-forecast.md) | Which spots are in the forecast is the phone's choice, and the Spots tab edits again | Accepted |
| [0025](0025-the-app-asks-how-the-wind-was.md) | The app asks how the wind was | Accepted |
