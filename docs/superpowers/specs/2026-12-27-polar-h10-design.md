# Polar H10 chest strap: design (awaiting the owner's approval)

## Why
The strap times beats closer to an ECG than the wrist does (PMC9459793). The owner wants it used when available, and
wants to see how far the watch differs from it.

## Owner's choices (27 Dec)
1A strap to phone · 2A timed reading first · 3B one "normal", strap preferred and named, Samsung also kept to compare ·
4A strap during breathing, watch too · 5 both may take the morning reading · 6B ECG trace wanted.

## Approaches
- **Phone reads the strap itself (chosen).** Standard Bluetooth Heart Rate service (0x180D; R-R in 1/1024 s). No new
  library, no watch install.
- Polar's SDK: ready-made ECG and movement, but licence terms and a possibly higher minimum Android.
- Strap to watch: needs a PC install and more watch battery.

## Rules
- Beats go through `shared/hrv`, like camera readings; `sensorSource` = "Polar H10", shown on every reading.
- **Same moment** = strap and watch readings starting within 4 minutes. The strap one counts for Today, normal,
  averages, History and reports. The watch one is kept, shown beside it as the comparison, and counted nowhere else.
- A watch reading with no strap reading near it counts as now. Nothing already recorded changes.
- Weak strap readings (same quality gate) never replace a good watch one.
- After 10 pairs, show the typical difference in words. If it is large, propose separate normals; do not switch by itself.
- Breathing: strap for live heart rate and HRV when worn, watch also recorded; if the strap drops, carry on with the watch.
- Morning reading: either; the strap one wins when both exist.
- Data stays on the phone and the owner's Drive. No raw beats in Logcat in release builds.
- Permissions: Nearby devices (Android 12+); location on older Android, asked only when connecting.

## Stages (one pull request each)
1. Connect, live heart rate and contact, timed reading, comparison with the watch.
2. Breathing exercises: live HRV, heart rhythm score, best-pace test.
3. ECG trace, using Polar's published measurement-data service directly (130 Hz), on screen only at first.
   Labelled "not a medical ECG"; no diagnosis or rhythm warnings.
4. Exercise recording and heart-rate recovery.

## Left to the builder
Screen layout, reconnect timing, how ECG is drawn, whether a short ECG strip is saved.

## Only provable on the owner's phone and strap
Finding and reconnecting, signal quality, dropouts, battery, ECG stream.
