# Exercise on Today, reading button, watch reading screen, breathing HRV switch

**Status:** agreed by the owner after mock-ups ("Build all of it", 29 Dec 2026). Built; not yet tried on the devices.
Owner reports that on 28 Dec auto, strap, night and exercise readings worked.

**Story:** As Dad, after exercising I want its report at the top of Today, one button with all
ways of measuring, and one watch screen for every reading, so that I don't have to hunt.

## Phone
1. **Exercise report on Today.** Once today has a workout: show it (open) just above "Recovery
   and sleep", for the rest of the day; "Ready for exercise?" is not shown anywhere until next
   morning; workout cards leave "More". Today they all sit under More (`TodayScreen.kt`, `foot`,
   `StrapExerciseCard`).
2. **Any watch.** Source is Fitify, strap recordings and Health Connect workouts from the chosen
   apps, so no brand-specific code. The layout changes when the data reaches the phone: re-read on
   return to the app and about once a minute while Today is open. Watch apps can sync late.
3. **Last-received line** at the bottom of Today: source and time, one per source that sent data
   today ("Watch 7:42 pm · Strap 6:10 pm · Samsung Health 7:55 pm"). Not a pop-up.
4. **One button.** Remove "More". The round button opens: Reading (watch or strap), Exercise with
   the strap, ECG from the strap, Reading with the camera. Camera moves to the top when neither
   watch nor strap is connected (owner said "watch not connected"; strap case is our suggestion).
   The separate chest-strap choice goes. "Polar data" moves to Settings (suggestion).
   Trade-off: a reading takes two taps instead of one.
5. **Breathing recent cards:** a "Measure HRV" switch on each card, remembered per exercise.
   Today Start uses the saved choice, on by default, with no way to change it there.

## Watch
6. **New reading** goes straight to the reading screen, without the old screen flashing.
   Cause not yet confirmed (likely the screen waits for the sensor service before switching).
7. **One reading screen** for automatic, manual, strap and breathing: outer progress ring, time
   remaining, heart rate, HRV line(s), weak-signal note, clock time. With breathing, a second ring
   in another colour for breathing time left, plus the breathe in/out cue and Pause; this replaces
   the two-screen chooser. Readings during breathing stay marked and left out of averages.
   Automatic readings do not wake the screen (sleep, battery): the screen shows when looked at.

## Build order
Phone (1-5), then watch (6-7). Unit tests for the "which box, which order" rules.
On-device checks: exercise appears after sync; watch screens.

## Agreed, not yet built (29 Dec 2026)
- A "Measure HRV" switch above Start on the exercise page (ExerciseInfoScreen), the same remembered setting as the Recent card and the settings page. Owner: add it, do not build yet.
