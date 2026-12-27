# Ready for exercise, effort, workout effect, notes, what helps you

Drawings approved by the owner on 25 Dec 2026 (canvas "PulseHRV updated screens", page "New features, 25 Dec").

**Why.** The app measures HRV, sleep and workouts but does not say what to do with them in the morning, nor how hard a
workout was, nor which habits go with better mornings.

**Decided by the owner:** the card starts after 14 mornings; unwell with a good HRV says "your HRV is good, but you feel
unwell, keep the workout easy"; "Fell asleep late" is a note and fills in by itself.

## Rules
- **Ready** (`insights/ReadyCheck`): Easy when HRV is below the usual, or both other checks are off, or Unwell today. Hard only
  when every check is known and fine. Else Normal; also Normal when HRV is over the usual by more than the width of the usual.
  Sleep is off at more than 30 min under the median of 30 nights (7 needed). Effort is off above the usual workout day.
  Watch and camera readings are never mixed. A reading within 3 h after exercise does not stand for the morning.
- **Effort** (`workout/Effort`): zone minutes x 1..5 (Edwards 1993). Unknown when heart rate covers under half the exercise.
- **Effect** (`workout/WorkoutEffect`): first clear reading back inside the daytime usual. Pulse drop: last 15 s against 45-75 s
  after the end recorded by the watch, only when the end was in the vigorous zone or above.
- **Late sleep** (`insights/LateSleep`): asleep more than 45 min after the median of the 14 nights before (5 needed).
- **What helps** (`insights/HelpsYou`): 30 mornings within 60 days, 7 days with and 7 without, and a gap over two standard errors.

## Not done, on purpose
Fat burn in grams, a stress percentage, Welltory's artwork, any watch change.

## Approaches
Kept in the existing daily record (`DailyLog`, so it is in the backup) rather than a new database: one record a day is small and
already restored correctly. Results are worked out on opening, never stored, so corrected sleep or workouts correct them too.
