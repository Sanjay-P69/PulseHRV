# Breathing setup: Card A (owner approved, 24 Dec 2026)

## Outcome
As Dad, I set my own seconds once, and every screen shows the time the exercise will really run.

## Approaches
A: every part visible with - and + (chosen by the owner). B: tap a box, then change it (less crowded, two taps).

## Design
- Setup screen: Easy/Standard/Deep, In/Hold/Out/Hold out rows, How long, HRV switch, "Get slower as you go", More settings.
  Exercises with stages: one row per stage (tap for a sheet), then Sets.
- Every change saves at once. No Advanced tab, no naming box. Already named versions stay under More settings.
- One function (PracticeStats.configFor) turns saved settings into the session, for every screen and the pacer.
- Pressing Start saves; when breathing begins it is in Recent and Today's breathing shows it as running.
  Sessions stopped early are listed there too.
- "Get slower as you go" (off by default): every 5 breaths each part grows 5% of its start, at most 20%.
  A hold never grows past 10 s. Not for stages or the growing-pause exercises. Replaces "Increase slowly"
  (which raised the saved time across sessions and could undo the owner's own change).
- The 5%/5 breaths figures are a cautious choice, not from a study; the owner may change them after trying.
- Safety stays: warning for holds over 10 s, consent for advanced practices, Sudarshan Kriya seconds fixed.

## Plan
1. Pure logic with tests: growth, How long search, configFor, Recent includes started.
2. ViewModel saves on each change; reopens from storage.
3. Screen; Today and Breathe lists. Build, screen review, code review.
