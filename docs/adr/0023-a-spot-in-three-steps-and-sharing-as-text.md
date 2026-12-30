# 0023. A spot in three steps, its place as text, and sharing as a message

- Status: Accepted, except "The Spots tab shows, it does not edit", superseded by [0024](0024-which-spots-are-in-the-forecast.md), and the kite chips while "I rent kites" is on, back to [0021](0021-rental-kites-are-a-device-setting.md); replaces how a spot is placed in [0013](0013-riders-add-spots-on-a-map.md)
- Date: 2026-12-29

## Context

With only their own spots ([ADR 0022](0022-own-spots-only.md)) a rider starts from nothing, so adding a spot decides whether the app is ever used. The map asked for a long press on the beach and then a tap on the water, a gesture nobody guesses, and offered no other way: a rider who has the place as coordinates or as a link from a friend had to find it by eye. The owner asked for three things: adding a spot has to be easy, on the map and by coordinates; sharing has to be in the app; and the app has to stay a utility that is opened, read and closed.

Sharing had an obvious obstacle. Without crews and a catalog the server knows no way from one rider to another, and it should not get one: whatever a rider writes and another reads has to be moderated.

## Decision

**Adding a spot is three steps, one question each** (`SpotStep` in `feature.spotmap`):

1. *Place.* A pin stands still in the middle of the free part of the map, and the map moves under it. "By coordinates" opens a field instead, with "Paste".
2. *Water.* The pin stays put; a tap on the water turns the arrow. Until then there is no way on.
3. *Name and drive.* Then "Save and see if it's worth going", and the app opens on Today with the answer.

Back goes one step back and keeps what was said, the system's back included; from the first step it leaves. Changing a spot opens the third step at once, with a button to its place and water: a rider changes a name or a drive far more often than a beach. Back from there goes through a move the rider has made, and out of it the spot stands where it stood.

**A place is read from any text** (`readPlace` in `core/link`): coordinates in the forms maps write them, a link that carries them, or a whole message with either. Inside a longer text only numbers with three decimals or more count, so "wind 16.5, 21.5" is not a place. **When in doubt there is no place.** A side of the world the rules cannot read (`33.8688s`, `5.6079 O`), or one said of a single number, is refused and never dropped: without it the same numbers name a beach on the other side of the equator or of Greenwich. A link to a route is read by its end only, as its start may be somebody's home. **The app opens no link.** A short one (`maps.app.goo.gl/…`) has to be followed over the network to learn where it leads, so the app says that and asks for the coordinates. The clipboard is read only when the rider presses "Paste".

**Sharing is a message, not a feature of the server.** "Share" hands plain text to the system's share sheet (`ShareLauncher`):

- from a GO card, the session: the spot, the day and hours, the wind, when the rider leaves, the coordinates and a Google Maps link. The kite is not in it: it is worked out for the rider's own weight and kites and would be wrong for anyone else;
- from a forecast or a card of the Spots tab, the spot: its name, the coordinates and the link.

A friend with the app pastes the whole message into "By coordinates" and has the place; one without it opens the link. The two are held together by a test: every message the app writes has to be read back to the same place.

**Onboarding asks for the weight, the level and the kites.** Units, language, notifications and "More settings" have working defaults and are in the Profile tab; one line says so. While "I rent kites" is on, the chips of the rider's own kites stay in sight and cannot be pressed: before, they went away and a paragraph had to say that they come back. (Taken back on 2026-12-30: the owner tried it on a phone and wants the chips hidden, as in ADR 0021.)

**The Spots tab shows, it does not edit.** A card has the name, the drive, the forecast, and "Share", "Change" and "Remove". The drive is changed where the rest of the spot is, on the map's form. That takes with it the tab's own queue of saves, edits laid over the cache and "Saving…".

## Alternatives considered

- **Keep the long press and explain it better** — a hint has to be read, and the hint was already there.
- **A search by name** — a geocoder is one more service with a key or a policy, and beaches kiters use mostly have no address. Not ruled out for later.
- **Follow short links to find the place** — a request to an address somebody else wrote, from the rider's phone, to save one step.
- **A link of the app's own (`pursuitofwind://spot?…`)** — opens nothing on a phone without the app, and most messengers do not make it a link. A web link would need a domain and a page behind it.
- **Share through the server (an invitation, a public page)** — brings back text strangers read, and with it moderation.
- **The arrow set from the coastline by itself** — needs coastline data of a quality we have not found, and a wrong arrow is a wrong verdict. One tap by a rider who knows the beach is better.
- **Keep the drive's stepper on the card** — one press fewer for a value that is set once, at the price of the most complicated code of the tab.

## Consequences

- Positive: every step has one question and one button; nothing is hidden behind a gesture.
- Positive: a spot can be passed on without the server knowing.
- Positive: a spot can be added without seeing the map: the place as text, the water as one of eight sides, which the map offers a screen reader as actions.
- Negative: a shared message has no arrow to the water, no name the app could read, and no drive. The friend answers steps two and three.
- Negative: a rider who gets a short link has to open it in their maps app and copy the coordinates from there.
- Negative: changing the drive takes two presses more than before.
- Negative: the place's text is read by rules, not by a library. A form of coordinates we did not think of reads as "no place"; the tests list the forms that work, and the ones that must not.
- Negative: what the rider has entered lives in memory. If the system stops the app while the rider copies coordinates from a maps app, the steps start over. Nothing wrong is saved; keeping the draft in saved state is the thing to do if riders meet it.
- Not known: none of this has run on a phone. How the pin feels under a finger, the share sheet and the clipboard on both platforms were not looked at; the iOS half is compiled and nothing more.
