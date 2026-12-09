# Feature Specification: The autoplay cap really stops after N episodes

**Feature Branch**: `037-episode-cap`

**Created**: 2026-12-09

**Status**: Implemented

**Clarifies**: spec 001, User Story 5 scenario 2 and FR-017. "A cap of N consecutive episodes" counts **episodes
watched**, the first one included, not autoplays: where 001 says "when the Nth autoplayed episode ends", read "when
the Nth episode of the run ends".

**Input**: the owner's request of 2026-12-09. With autoplay set to "up to 3 episodes", four played, and any key
pressed during an episode started the count again, so the cap never held. The grown-up area says "Stops after 3
episodes" (spec 033, PR #30).

Before: the player counted autoplays, so the episode the kid started wasn't counted (cap 3 played 4), and every key
in the player (pause, seek, showing the controls, audio, subtitles, Play now) set the count back to zero. The chip
showed "3 of 3" twice.

## Behaviour

A **run** is one visit to the player: it starts when a kid plays something from the home or a series page and ends
when they leave the player. Every episode that plays in the run counts, the first one included.

| Autoplay on, cap N | What happens |
|---|---|
| An episode ends and fewer than N have played | next-up with its countdown and the chip "Episode k of N in a row", as before |
| The Nth episode ends | the end screen (watch again, home): no next episode on offer, no countdown |
| Pause, seek, controls, audio, subtitles, any key | nothing: the count stays |
| Play now on next-up, or the player's Next | the episode it starts counts like an autoplayed one |
| Previous to another episode | that episode counts too; the count never goes down |
| Watch again on the end screen | the same episode again, not counted twice; it ends on the same end screen |
| The player's Next after the Nth episode | plays one more episode, which ends on the end screen again |
| Leaving the player and playing something | a new run, from zero |

Autoplay off, a film, live TV and grown-up playback are unchanged: with autoplay off the next episode is offered
without a countdown however many were watched, and a film or the last episode of a queue ends on the end screen.

## Requirements

- **FR-001** With autoplay on and a cap of N, a run plays N episodes, the first one included, and then stops: cap 1
  plays 1, cap 3 plays 3, cap 10 plays 10.
- **FR-002** No key restarts or lowers the count. (Wholphin's pass-out protection, which the same key hook used to
  feed, was removed from Peke on 2026-10-22 with Wholphin's own autoplay; nothing else listens to that hook today.)
- **FR-003** Every episode that plays in the run counts, however it was reached: the countdown, Play now, Next,
  Previous or the queue row. The same episode played again right away (watch again) is not counted twice.
- **FR-004** When the Nth episode ends, the existing kids end screen shows in place of next-up, also when credits
  would have offered the next episode early. Watch again replays that episode and ends on the same screen.
- **FR-005** The player's Next stays usable past the cap (spec 001 FR-018): each press plays one more episode, which
  ends on the end screen. Autoplay doesn't come back in that run.
- **FR-006** The count lives with the player's view model and ends when the kid leaves the player. Leaving the app
  ends it too: after Home, standby or anything else that stops the activity, `MainActivity.onRestart` goes back from
  the player, so returning and pressing Play is a new run.
- **FR-007** The chip counts the episodes of the run: "1 of 3", "2 of 3" on next-up, never a number twice and never
  past the cap.
- **FR-008** A cap of 0 (no limit, PR #30's specs 030 and 033) never reaches the cap: the rule is still "fewer than N
  played", which `KidsAutoplayPolicy.allowNext` answers.
- **FR-009** The end screen never stays over playing video. An episode that reaches its end while the next one is
  starting (Next or Play now in its last second) shows neither the end screen nor next-up, and the end screen goes
  when playback resumes by any route: the remote's media keys, a seek from another device, watch again.
- **FR-010** The countdown asks the cap again when it fires, and choosing an episode from the queue row removes
  next-up, so a cap lowered or a count raised while next-up shows isn't autoplayed past.

## Decisions

- **D1. The run is the view model.** `PlaybackViewModel` is created once per visit to the player and starts playback
  once, so its life is the run; nothing is persisted. A kid can start a new run by going back and pressing Play, which
  takes a deliberate trip out of the player; the daily allowance and the session limit bound the total.
- **D2. Count starts, not autoplays.** The count goes up where an item starts to play, so no way of reaching an
  episode can miss it. Films in a queue count like episodes, as they did before.
- **D3. No change to the end screen.** It is the one the last episode of a queue already ends on. The chip stays on
  next-up only, so "3 of 3" isn't drawn today; putting it on the end screen is a design decision (spec 031 is open).

## Success Criteria

- `PlaybackViewModelTests` drives the real view model as a kid: caps 1, 3 and 10; keys during and between episodes;
  Play now; Next, also past the cap; Previous; watch again; leaving and starting again; autoplay off; a film; a
  grown-up's queue; the chip's sequence on next-up; credits under the cap and at it; an episode ending while the next
  starts; playback resuming under the end screen; the countdown firing after the cap was lowered; a pick from the
  queue. `KidsPlayerTest` covers the chip's numbers.
- On a TV with autoplay at 3: three episodes play, pausing and seeking on the way, and the end screen shows after the
  third.
