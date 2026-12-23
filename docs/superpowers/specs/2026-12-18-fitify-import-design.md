# Import from Fitify: design

**Outcome:** As the owner, I want my Fitify workouts in PulseHRV with every exercise, its sets and its
time, without typing or screenshots, so that my training sits next to my HRV.

Acceptance checks:
1. Tapping "Import from Fitify" on the Feed reads the latest workout day; later imports add only new workouts.
2. The number of exercises equals the number Fitify shows for that workout.
3. Sets, reps and seconds equal Fitify's Exercise History. What cannot be matched says "sets not read".
4. Stop, or leaving Fitify, ends the import; finished workouts stay saved.

## Why read the screen

Checked on the owner's phone on 2026-12-18 (Fitify 1.139.0, Android 17, no root):
- Private files: `run-as` refused (not debuggable), no backup flag, nothing in shared storage.
- Health Connect: Fitify's code writes title, type, time and calories, with an empty exercise list, and no
  Fitify entries were present on three workout days.
- Screens: exercise names and the dated sets are readable as text.

## How it works

- `fitify/FitifyParser` (pure): screen texts to data. A block counts only if it is fully visible and has one
  value per round.
- `fitify/FitifyImporter` (pure, behind `FitifyScreen`): Stats > Workouts > workout > exercise > Exercise History.
- `fitify/FitifyImportService`: Android accessibility service; reads and taps Fitify only, only after Import.
- `fitify/FitifyStore`: one JSON file on the phone, included in the Drive and local backup.
- `ui/fitify/FitifyCard`: Feed card.

## Limits

- A Fitify redesign or another app language can break it; the import then stops with a message.
- History shows the day, not the time. If the same workout was done twice in a day, blocks are matched by
  order, and only when their number agrees.
- Android's Advanced Protection mode blocks this kind of service (it is off on the owner's phone).
- Fine for a sideloaded personal app. Google Play restricts accessibility services, so revisit before publishing.
