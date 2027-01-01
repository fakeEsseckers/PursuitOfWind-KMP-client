# 0017. The profile belongs to the device

- Status: Accepted
- Date: 2026-12-13

## Context

The app has no sign-in screen. A user is an installation: `AuthSession` makes a random UUID once, keeps it in the `SecureTokenStore` and sends it to `POST /v1/auth/anonymous`; the server stores only its hash and returns the same user for the same id. On Android the store lives in the app's private data (`AndroidKeystoreTokenStore`, `allowBackup=false`, nothing transferred), so an uninstall loses the id, and with it the profile and the rider's spots. On iOS the Keychain outlives a reinstall, so the profile came back there already.

E-mail sign-in is cancelled for now. The owner's product choice: the profile belongs to the device, so after a reinstall on the same phone it comes back.

## Decision

- Where a **new** installation id comes from is a platform service, `InstallationIdSource` (`:shared:data`, `data.auth`), bound in `platformDataModule`. `AuthSession` asks it only when the store has no id and writes the answer to the store like any other id. **An id already stored is kept as it is**, on every platform: nothing migrates, and a later change of the derivation changes no existing user.
- **Android** (`DeviceInstallationIdSource`, common, with the `Settings.Secure` read bound in `platformDataModule`): the id is derived from `Settings.Secure.ANDROID_ID`. With minSdk 26 that value is unique per combination of app-signing key, user and device, does not change on uninstall or reinstall while the signing key is the same, and changes on a factory reset. The derivation (`InstallationId.derive`, common code) is the first 16 bytes of SHA-256 over a fixed, app-specific prefix and the value, with the version (8) and variant bits set, so the result is a well-formed UUID and `format: uuid` in the contract holds. It uses okio's `ByteString.sha256()`, which `:shared:data` already has, so the function is pure and tested in `commonTest`. The raw value is never stored, logged or sent. A missing, blank, constant or all-zero value, or a failing read, falls back to a random UUID (see Consequences).
- **iOS and the JVM** (tests): `RandomInstallationIdSource`, a random UUID as before. The Keychain code is unchanged.
- The contract's shape is unchanged; the description of `installationId` and the KDoc of `AnonymousSignInRequestDto` say what the id is now. `api/CHANGELOG.md` records it as a wording change, and `info.version` stays.

## Alternatives considered

- **A random id per installation** (what there was). It is what Android's guidance recommends and the simplest, but a reinstall is a new user. Not what the owner wants.
- **Google's Block Store.** The platform's mechanism for restoring a credential after a reinstall and on a new phone. It needs Google Play services, a dependency and a second code path for phones without them. It may be worth it later.
- **Auto Backup of the id.** Restores only through a cloud backup of the same Google account, not on every reinstall, and the app turns backup off on purpose (tokens are bound to the device's Keystore).
- **A real sign-in** (e-mail or a provider). Would carry the account between phones, too. Cancelled by the owner for now.

## Consequences

- Positive: a reinstall on the same phone returns the profile, the spots and the crew membership; the server and the contract need no change.
- Negative: Android's own guidance recommends an install-scoped id and advises against an id that persists through reinstalls, because a user may want to reset by reinstalling. This is the owner's choice. **The app has no way to reset the account:** there is no "delete my account or data" action (`AccountRepository` can sign in and register a push token, and the Profile screen has none), and clearing the app's storage in the system settings gives the same user back. The only ways to a new user are a factory reset or an app signed with another key. A deletion action, on the server too, is the thing to build if this matters.
- Negative: the id depends on the signing key. A debug build signed with another machine's debug key, a sideloaded release and a Play-signed release are different users on the same phone.
- Negative: a factory reset is a new user. A phone passed on without a reset carries the account to its next owner.
- Negative: existing installs keep their random id and get the device-bound one only after a reinstall, which is one last new user.
- Negative: the store listing's data-safety form has to declare a device identifier used for app functionality and account management. The app's texts and the README say it; there is no privacy policy in the repository, and none was written here.
- Negative: the credential is now the device id's 64 bits, not a random UUID's 122. The derivation is public (open repository), so what protects an account is that nobody else can read this app's `ANDROID_ID`. Guessing online stays out of reach, but the server keeps an unsalted SHA-256 of the id, so someone holding a copy of its database could test all 2^64 candidates against every row at once (about 2^64 / N hashes for N users). A recovered id is a permanent login: it cannot be rotated and there is no delete action. A follow-up for the server repository, which the owner decides: keep installation ids under an HMAC keyed by a secret from the environment instead of a bare hash.
- Negative: any code running inside the app's process can recompute the credential, as the setting is readable in-process and the prefix is public. No analytics or crash SDK is linked today; adding one has to weigh this.
- Negative: a guard keeps two phones from sharing one account: a blank value, the old shared constant `9774d56d682e549c` (still returned by some emulator images) and a value of zeros only (what spoofing modules on rooted phones return) count as no device id. The length is not checked, as legacy values can be shorter. A phone with such a value gets a random id and loses the profile on reinstall, as before.
- Not verified here: nothing ran on a device or emulator. The one line that reads the setting, in the Android `platformDataModule`, was checked by reading only: `:shared:data` has no Android host-test source set, and none was added. The derivation, the fallback source and `AuthSession`'s use of the source are tested in `commonTest`. Whether a reinstall on a real phone returns the same id is for the owner's device.
- Revisit when: the app gets a sign-in, a server-side account deletion, or a Play-signed release that makes the key question matter in practice.

## Update: deleting the account

`DELETE /v1/me` and `AccountRepository.deleteAccount()` now exist, so the first Negative consequence ("the app has no way to reset the account") no longer holds: the Profile tab has a "Delete account" button ([ADR 0019](0019-deleting-an-account.md)). The server's half is not built yet, and until it is the button is switched off in the app (`AppFeatures.accountDeletion`). After the server confirmed, `AuthSession.forget()` drops the installation id together with the tokens, so the id is **not** kept as it is above: nothing on the device or the server links to the deleted user any more. The next sign-in asks `InstallationIdSource` for an id again. On Android that derives the same id from the device, and the server, having removed its link, creates a new empty user (`201`); on iOS and the JVM a new random id is made. The deleted account therefore cannot come back by a reinstall, and a new one starts from nothing.

## Update: the server keeps the id under a key

The follow-up named above is in the server's repository since 2026-12-14 (its ADR 0009): the server keeps installation ids under an HMAC keyed by a secret from its environment, not as a bare SHA-256. A migration makes room for it, and the first start with the key puts the existing riders under it, as the same users. A copy of the database made after that cannot be searched for an id without the secret; copies from before the key still can. Nothing changed in the contract or in the app, and the rest of the consequence stands: a recovered id is a permanent login.

## Update: what comes back after a reinstall (2026-12-29)

The profile and the rider's own spots. There is no crew membership any more, and deleting the account erases the spots too ([ADR 0022](0022-own-spots-only.md)).

## Update: the privacy policy (2026-12-31)

The repository has one now, in [English](../privacy-policy.md) and [Russian](../privacy-policy.ru.md): it names the device-bound id and how to have the account deleted, also when the app is gone from the phone. The Profile tab and the welcome screen open it.
