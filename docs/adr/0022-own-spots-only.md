# 0022. Own spots only: no crews, no shared catalog, no name

- Status: Accepted, except "every spot counts on Today", superseded by [0024](0024-which-spots-are-in-the-forecast.md); supersedes the shared catalog of [0013](0013-riders-add-spots-on-a-map.md) and the crew and catalog rules of [0019](0019-deleting-an-account.md)
- Date: 2026-12-29

## Context

The first store release was planned around a crew: rides with free seats, a feed, invitations, a rider's name, and one catalog of spots that every rider sees and adds to. Two things came of that. Names and spots written by strangers have to be moderated before a store accepts them and for as long as the app lives, and there is one developer. And the crew was already hidden in the app (`AppFeatures.crew`), while its code, its contract and its half of the server still had to be kept working.

The owner's goal for the app is narrower: a utility for one rider. Open it, see whether to go, go or drop it. Nothing in that needs another rider.

## Decision

- **A rider has only the spots they added.** `GET /v1/spots` returns them all, `POST` and `PUT` take the name, the place, the water and the drive from home in one request, and `DELETE /v1/spots/{spotId}` erases the spot. Any other rider's spot is `404 NOT_FOUND` for every operation, the forecast included: the server does not say that it exists.
- **No catalog, no following, no favorites, no author.** `GET /v1/spots/catalog`, `/v1/me/spots`, `favorite`, `createdBy`, `createdAt` and `NOT_THE_CREATOR` are gone. Every spot of the rider counts on Today and in the background check.
- **No crews.** Crews, invite codes, rides, seats, the crew feed and the push token are gone from the contract, the fake backend, the data layer and the app. The code is in the history: the last commit that has it is `340a971`.
- **No name.** `RiderProfile` has no `displayName`; nobody but the rider sees the profile.
- **The server works out the time zone** of a spot from its place, and takes the one the phone sent only when it cannot. A phone whose zone data does not know that zone shows the spot in its own zone rather than not at all.
- **Deleting the account erases everything**: the profile, the spots, the sessions. Nothing of a rider is kept for the sake of others.
- **Setting up ends on the map.** After the profile the app opens the map where the first spot is added (`Destination.SpotMap`); the spot picker is gone. A rider whose account turns out to have a spot goes on without adding another.
- **Undo adds the spot again.** A deleted spot is gone from the server, so "Undo" after a removal sends `POST` with the same values, and the spot has a new id.
- **`/v1` is broken in place, once.** `info.version` is 2.0.0. No store has the app yet, and `/v2` would have the server keep crews and the catalog only for builds the testers can replace. From the first store release on the rule of [ADR 0012](0012-sharing-the-engine-and-the-contract-with-the-server.md) holds again: a breaking change needs `/v2`.

## Alternatives considered

- **Keep the catalog and moderate it** — a queue, a report button, a rule for names, and someone who answers every day. The app's answer does not get better by it.
- **Keep the catalog with coordinates only, no names from strangers** — no text to moderate, but a rider still gets duplicates and wrong arrows from people they do not know, and a wrong arrow is a wrong verdict.
- **A ready-made set of spots** — [ADR 0013](0013-riders-add-spots-on-a-map.md) found no source to take it from, and that has not changed.
- **Leave the crew hidden behind its switch** — costs a table, a migration and tests on both sides for a feature nobody can open. Bringing it back from the history is cheaper than carrying it.
- **`/v2` now** — the honest form of a breaking change, and the wrong price before the first release.
- **A deleted spot that can be restored on the server** — keeps the id across "Undo", but needs a trash, a job that empties it and a second state in the contract, for a few seconds in one snackbar.

## Consequences

- Positive: nothing a rider writes is shown to anyone else, so there is nothing to moderate, report or hide.
- Positive: the contract went from 24 operations to 10, and the data layer keeps one table of spots in place of two.
- Negative: a new rider starts with an empty map and has to know their spot. Adding one has to be easy; typing coordinates and sharing a spot or an answer with a friend came with [ADR 0023](0023-a-spot-in-three-steps-and-sharing-as-text.md).
- Negative: two riders at the same beach each add it, and each asks for its forecast. The server may share the forecast of places close to each other; the contract does not promise it.
- Negative: builds made before this change stop working when the server takes the new contract. Testers need the new build the same day, and start with no spots: the owner decided that the server's database starts empty.
- Negative: what holds the id of a spot deleted and brought back no longer finds it: a link in an old notification reads "Spot not found", and a window already announced for the spot can be announced once more.
- An app with this contract does not work with a server of the old one, and the other way round: the two go out together.
- Revisit when: riders ask to see each other's spots or cars often enough to pay for moderation. Then the crew comes back as a new decision, not as this code switched on.
