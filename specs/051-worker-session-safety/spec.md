# 051 — Background work belongs to one kid on one server

A delayed suggestions refresh (periodic or requested) or Next Up cleanup must never use another kid's session, even if two servers assign the same UUID. A profile change or logout during I/O must prevent follow-up requests and publication to the new profile. Background work must not sign anyone into the UI.

## Clarifications

- Cold work may use only the last or sole eligible kid while no pages have started, and only for the exact saved pair. Missing, stale or inconsistent identity fails closed. An already dispatched request cannot be recalled; its client must remain pinned.
- Keep periodic names, cadence, input keys, worker classes and Next Up semantics. Old unscoped cache files cannot be attributed safely and are misses. No extra startup network probes.

## Acceptance

Exercise A → B → signed out, shared user UUID across servers, wrong restored identity, and changes inside requests. Check no cross-session results, preference writes or stale scheduling. Keep happy paths and cancellation covered.
