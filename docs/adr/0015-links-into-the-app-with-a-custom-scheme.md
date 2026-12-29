# 0015. Links into the app with a custom scheme

- Status: Accepted
- Date: 2026-11-12

## Context

Two things need to open the app at a place: an invitation a rider sends to a friend, and a notification about a session window ([ADR 0011](0011-local-notifications-until-the-server-exists.md)). A link arrives from outside the app (a messenger, a browser, any other app on the phone), so its text cannot be trusted. Verified `https` links (Android App Links, iOS Universal Links) need a domain that serves an association file, and there is no server yet.

## Decision

- **A custom scheme, two shapes.** `pursuitofwind://invite/{code}` and `pursuitofwind://spot/{spotId}?date=2026-10-24`. `AppLink` in `:shared:app` `core/link` is the only place that writes and reads them.
- **Read strictly.** `AppLink.parse` splits the text by hand, with no pattern matching and no decoding. A code is letters, digits and `-`, up to 20 characters; a spot id is the characters `api/openapi.yaml` allows, up to 64; a spot link takes no query or the one `date`. Anything else is no link, and its text is not logged.
- **A link changes nothing by itself.** An invitation opens the Crew tab with its code in the join dialog, and the rider confirms. A spot link opens a forecast; for a spot the rider does not follow the screen says so and fetches nothing, so a link from outside cannot make the app request or cache a forecast.
- **A link waits until it can be opened.** `PendingLinks` holds one link, the latest. `AppNavigation` opens it once the rider is set up (Today is the root of the back stack), so a new rider who taps an invitation goes through onboarding first and then meets the join dialog. The waiting link is saved with the navigation, so it survives the system ending the process meanwhile. An invitation also waits while the Crew tab is sending a create or join request. `Navigator.open(link)` puts the forecast on top of Today, or selects the Crew tab.
- **One entry point per platform.** The platform hands the text to `openLink(uri)`, the only public function for it. On Android `MainActivity` is `singleTop` and reads `ACTION_VIEW` data in `onCreate` (a fresh start only, and not a task brought back from Recents, which comes with the intent that first started it) and `onNewIntent`, and nothing else of the intent. A notification's tap is the same link, addressed to this app's package. A link handed over before the app's graph exists, as can happen on iOS, is kept and passed on when the graph starts.
- **The shared invitation keeps the code.** Messengers do not make a custom scheme tappable everywhere, so the text carries the code to type in and the link.

## Alternatives considered

- **Verified `https` links** — the right answer once there is a domain; they cannot be claimed by another app and are tappable everywhere. Not possible without a server.
- **Join at once from an invitation link** — one tap less, but then any page or app could put a rider into a crew.
- **Pass navigation arguments as intent extras** — works for the app's own notifications only, and a second path to keep safe next to the links.

## Consequences

- Positive: invitations and notifications open the right screen on Android with one small, tested parser between the outside and the navigation.
- Positive: the link logic is common code; on iOS it is the URL scheme in `Info.plist` and one call to `openLink` from `.onOpenURL` (written 2026-12-15, not yet run on a device).
- Negative: any app can register the same scheme and receive a link the rider taps outside the app. The link carries an invite code and nothing else of value; notifications address this app's package, so they cannot be intercepted this way.
- Negative: the link in a shared invitation is not tappable in every messenger.
- Negative: a join dialog that an invitation opened is gone if the system ends the process while it is open; the link was used up when the dialog showed.
- Revisit when: the server has a domain. Add verified `https` links and keep the custom scheme for the app's own notifications.

## Update: invitations are dropped while the crew is hidden (2026-12-13)

While `AppFeatures.crew` is off there is no Crew tab to take an invitation, so `Navigator.open` reports the link as done without opening anything and `AppNavigation` marks it as opened. The link is not kept for later: the rider taps it again once the crew is back.

## Update: a link to any spot (2026-12-13)

A link to a spot the rider does not follow no longer ends in a message about following it. The spot's screen looks the spot up in the catalog (fetching it once when the cached catalog is stale) and shows its forecast with "Add to mine"; only an id that is in neither the rider's spots nor the catalog reads "Spot not found", and no forecast is requested for it. The link's `date` is the day shown; a date in the past or not covered shows today.

## Update: one shape, and only the rider's own spots (2026-12-29)

There are no invitations any more ([ADR 0022](0022-own-spots-only.md)): `pursuitofwind://spot/{spotId}?date=…` is the only shape, and an old `invite` link is no link. A link to a spot the rider does not have reads "Spot not found" after one look at the server's list, without a request for its forecast. In the app such links come from its own notifications.
