# Handover: 24 Dec 2026 (PC closed for about 3 days; work continues from the owner's phone)

- Work is on branch `feat/today-night-breathing`: all agreed points (stages 1 to 3) are built. NOT merged; merging
  needs the owner's OK. The phone has stage 1; the watch has the 23 Dec app until the next install.
- Plan: `docs/superpowers/specs/2026-12-24-today-breathe-watch-design.md`.
- To check on the devices: two-button watch, "Phone not connected" note, morning reading with automatic readings
  Off, blood pressure permission (Settings, Sleep and workouts), introduction cards.
- Open: the Today card and notification use the older breathing picker, which can offer the 10-second-hold
  "Bedtime Slow-Down" when stress is high.
- Downloads built by GitHub do NOT yet install over the app: the `DEBUG_KEYSTORE_B64` secret is still not right
  (run 234 failed at that step; see `docs/RELEASE.md`). Never tell the owner to uninstall: it erases the history.
- 3D mudra experiment: branch `claude/focused-rubin-05bc8d`, not for the app; advice was to keep the current drawings.

---
# Handover — 22 Dec 2026 (from the cloud chat to a Code session on the owner's PC)

Read this, then the top of `docs/LEDGER.md`. Plain-language rules for talking to the owner are in AGENTS.md section 1.
The owner writes as Sanjay; Devasy sometimes writes too and says so. Never call anyone "Dad".

## Where things stand
- Work is on branch **`claude/today-redesign`** (GitHub `Sanjay-P69/PulseHRV`). Not merged; merging needs the owner's OK.
- **Installed now:** 1.3.1 on phone and watch (confirmed 21 Dec, `Downloads\PulseHRV-check-131`).
- **Built, not installed:** 1.3.2 = new workout PDF (body figure, exercise symbols), research section only where studied,
  Fitness (VO2 max: measured from Health Connect if shared, else estimate from morning pulse). All 376 phone tests pass.
  Install it first. Health Connect will ask for the new VO2 max permission once.
- The PC folder `C:\Users\ivraj\AndroidStudioProjects\PulseHRV` is an **older copy**. First: `git status`; keep any local
  changes (stash or a side branch, never discard), then `git fetch` and switch to `claude/today-redesign`.
  The Samsung Health Sensor AAR must be in `wear/libs/` (licensed, never commit it).
- Devices: phone Pixel 8, adb serial `3A310DLJH000A9` (USB). Watch SM-L310 over wireless debugging
  (last address 192.168.137.133:34631; it changes — the owner reads it from the watch).
- Debug builds, so `adb shell run-as com.pulsehrv.app ...` reads app files (`files/fitify_histories.json`,
  `files/fitify_workouts.json`, `databases/pulsehrv.db`).

## The owner's 8 points of 22 Dec (agreed plan; draw screens 3–6 for approval before building)
1. **Fitify long import** ran ~5–6 h on the night of 21 Dec; he cannot tell what it read. First read the phone
   (files above + `logcat -s FitifyImport`) and tell him how far it got. Then build: a log of every run (start, end,
   finished/stopped and why, weeks, workouts, exercises added) and a progress line in Settings › Fitify
   ("Read back to March 2025, about 40 % of 2023 to today"). Look for speed-ups once the data is seen.
2. **Mudra turn** exists only on Get ready and each mudra's own page (±18°, `MudraArt.kt` TURN_DEG). Make it ~30° and
   use it on the practice screen (point 5).
3. **Exercise + heart rate graph** in the workout report: one HR line with a band per exercise. Timed exercises scaled so
   Fitify's total matches the Samsung/HC session; rep exercises get an estimated time from reps and rests. Dragging a
   finger shows the exercise name and bpm.
4. **Values on graph points:** on every point where a graph has up to ~14 points; on dense lines only high, low and the
   touched point. Go through every graph (HistoryCharts, TodayCards, DayProgressCard, HistoryCalendar, workout HR, etc.).
5. **Mudra always visible** during practice: small, top-left of the live practice screen, slowly turning.
6. **History selector:** drop-down at the top of History — All / HRV / Breathing / Exercise / Blood pressure (later);
   Day/Week/Month/Night follow it.
7. Answered: readings are refused for unclear beats (<100 clean or >25 % doubtful), not for movement itself; in a car
   the sensor slides. Check his car readings' `artifactRatio` in the database and tell him what happened.
8. Answered: how VO2 max is worked out (Samsung: runs with GPS; ours: Uth 15.3 × HRmax/HRrest).

## Also open
- Polar H10 chest strap and a Bluetooth blood-pressure monitor as add-ons (Settings › Devices; on Today only with readings).
  Draw screens first; waiting for the BP model he picks.
- Design canvas (screens for approval) is a claude.ai artifact, slug `6c436bb2-8ccf-4698-8117-b8113f0dd5ac`.
