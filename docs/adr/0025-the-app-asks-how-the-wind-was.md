# 0025. The app asks how the wind was

- Status: Accepted
- Date: 2026-12-30

## Context

Nothing in the app says whether its forecasts were right. Wind is measured at airports, and a rider is on the water. We checked at 29 pairs of a coastal airport in the United States and a station at the water up to 60 km from it, over 2025 and 2026: a correction learned from the airport's own measurements took 3 to 8 % off the error at the airport, depending on how strictly it was switched on, and added 5 to 9 % on the water. Within 15 km (16 pairs) the error on the water stayed about the same, from 0 to 3 % larger. So an airport cannot say how good a forecast is at a spot; the people who ride there can.

The owner asked for it before the test with riders: a question after a session, with four answers.

## Decision

**"Route" and "Share" mean the rider is going.** On Today, on a card of the Spots tab and on a spot's forecast, either one keeps the session on the phone: the spot, the recommended hours and the lowest and highest mean wind the app showed for them (`PlannedSession`). The window is worked out by the engine from the cached forecast, as on the day's card: for the day the rider was looking at, or the next recommended one from a card of the Spots tab, which has no day. Where the app recommends no window there is nothing to compare, so it does not ask.

**The question comes when the app is opened after the recommended window has ended,** as a dialog over Today and nowhere else: "How was the wind?" with "As forecast", "Weaker", "Stronger" and "I didn't ride". It never appears while the app is in use. Opened anew means started, or back after more than five seconds away. Opened on another screen, from a notification for example, the app asks once the rider is on Today, unless they delete the spot or the account first. Back or a tap outside puts it off until the app is opened again; three days after the window the app gives up. One question at a time. Whoever rode at one spot is not asked about another at the same hours.

**The answer goes to the server** with what was forecast (`POST /v1/spots/{spotId}/wind-reports`, contract 2.1.0). It is kept on the phone first and sent under one idempotency key until the server confirms it, so an answer given without a connection arrives the next time the app is opened with one. The server keeps one report for a spot and a window's start, so an answer that arrives twice, days apart, counts once. An answer that could not be sent for 30 days is dropped. Questions and unsent answers belong to the user: they go with the account and with a change of user. The answers change no forecast by themselves.

**An Android debug build asks 30 seconds after the press** (`AppFeatures.windQuestionAfter`, set by `PursuitOfWindApplication`), so the way from the press to the answer can be tried in a minute. A release and the iOS app wait for the window's end.

## Alternatives considered

- **A notification after the session** — reaches a rider who does not open the app, at the price of one more interruption and of the permission. Can come later if few answers arrive.
- **A question at any moment the window is over** — would come up while the rider is reading the next day's forecast.
- **Ask everyone who saw a GO day** — most of them did not go; the answers would be about nothing.
- **Ask for the wind in knots** — few riders carry a wind meter, and a number typed from memory looks more exact than it is.

## Consequences

- An answer says which way the forecast was off, not by how much. The hours and the wind it was about are with it, so the server can compare it with its own record.
- An answer sent before its window has ended comes from a debug build. The server knows when it arrived and can leave it out.
- The store listing's data-safety form has to name these answers as something the app collects.
- A session planned at a spot that is then deleted is not asked about, also when the deletion is undone: the spot comes back under a new id.
- Until the server has the operation it answers `404`, and the app drops the answer, as it does for a spot that is gone.
- Not run on a phone or a simulator when this was written.
