# 0021. Rental kites are a device setting

- Status: Accepted. [0023](0023-a-spot-in-three-steps-and-sharing-as-text.md) kept the chips on the screen, disabled; on 2026-12-30 the owner asked for the section as described here
- Date: 2026-12-15

## Context

A rider who travels to a resort without their own kites rents there, and a rental has all the common sizes. The owner asked for a way to say so in the profile, under "Your kites", so that the app counts every size as available and recommends the one to take. The owner chose a switch, and wants the rider's own kites kept and back when the switch is turned off.

The profile form offers 12 sizes (5 to 17 m²). The API takes at most 10 kites in `quiverM2` (`maxItems: 10` in `api/openapi.yaml`, `ApiLimits.RiderProfile.QUIVER_MAX_KITES`), and the server and the fake backend reject more. Verdicts and kite sizes are worked out on the phone, by the engine, from the cached profile; the server does not size kites for this rider today.

## Decision

- **A setting of this device.** "I rent kites" is a boolean in `LocalSettings`, like the alerts choice. It is not part of the profile on the server, not part of the form's draft and not saved with "Save": it applies at once, works in onboarding before a profile exists and works offline. It survives another user's data replacing the cache (`switchOwner`) and goes off when the account is deleted (`forgetUser`).
- **One place decides what the engine gets.** `Profile` holds the rider as saved (`own`, with their own kites) and `rentalKites`; `Profile.rider`, which every place that hands the rider to the engine uses, is `own` with `Profile.RENTAL_KITES_M2` as the quiver while the switch is on. No place that sizes kites knows about the switch. The form never sees it: the profile the profile feature gets always has `rentalKites = false`, and the choice is a separate flow. `ProfileRepository.profile` combines the stored profile with the setting, so every consumer recomputes the moment the switch moves.
- **The server always gets the rider's own kites.** `Profile.toDto()` and the form read `own`, so the list of rental sizes is never sent and never shown as the rider's. `save()` returns a profile that tells the truth about the setting.
- **One list of sizes.** The rental sizes are `Profile.RENTAL_KITES_M2`; the form's common sizes (`ProfileLimits.KITE_SIZES_M2`) are that same list.
- **On the screen.** A switch row "I rent kites" in the kites section. While it is on the size chips are not shown, and one line says the common sizes from 5 to 17 m² (twelve of them) all count (the numbers come from the list) and that the rider's own kites come back when it is turned off. Today and the spot screen show nothing about rental: they show the size to take.

## Alternatives considered

- **A "select all" button.** 12 sizes do not fit the limit of 10, and it would overwrite the rider's own kites, which a trip must not do.
- **A field in the contract.** A trip is temporary and local, and nothing on the server sizes kites for this rider, so the server has no use for it. A field would also mean a contract change, a client release and a server release for a value that never leaves the device.
- **Every consumer of the profile applying the switch.** Three places hand `profile.rider` to the engine (`TodayEvaluationMapper`, `SpotEvaluationMapper` and `WindowAlertsCheck`, through `DayDecisionsMapper`); each would have to remember it, and one forgotten is a wrong kite in a notification. The other places that read the profile use only `rider.maxDrive`, which the switch does not change.

## Consequences

- Positive: one switch, nothing sent to the server, nothing lost; the three places that hand the rider to the engine, the background alerts among them, are right without a change.
- Positive: the engine, the contract and the fake backend are untouched.
- Negative: the choice does not follow the rider to another phone.
- Negative: if the server ever alerts riders itself, it would not know about rental. The contract gets the field then.
- Not known: none of this has run on a phone. How the switch row and the line look on a device, in both themes, was not looked at.
