# Sleep report (owner approved the second mock: 1A 2B 3A 4B 5A)

**Story:** As Dad, I want last night in two lines on Today and the whole night on one page, so that I know when I recovered and what to do today.

**Checks:** (1) Today shows score, sleep, heart, HRV; then Deep, REM, Light, wake-ups. (2) One long graph slides sideways: stages, heart line, HRV readings, best recovery marked. (3) "How this score is worked out" shows the sums. (4) Sleep normal follows age (7-9 h; 7-8 h from 65).

**Score (ours, not Samsung's), four parts of 25; a part with no history is left out and the rest rescaled:**
Length asleep/7 h. Timing: full within 30 min of usual bedtime, 0 at 2 h. Unbroken: 95% asleep of time in bed full, 75% zero. Heart: lowest at or under usual full, 3 points off per bpm above.

**Slices:** `insights/SleepScore.kt` + tests; `insights/NightShape.kt` (wake spells, usual heart curve) + tests;
`ui/sleep/` (long graph, report cards, morning page); Today gist; History Sleep/Day; remove the old night graph.

Not possible from our data, so not copied: stress/neutral split of the morning (needs steps).
