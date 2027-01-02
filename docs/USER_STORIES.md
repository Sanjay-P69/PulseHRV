# PulseHRV user stories

**Based on:** branch `claude/project-thread-24ljn1` (PR #3). Paths are relative to the repo root. Finding codes such as C1 or U3 refer to `docs/CODE_REVIEW.md`.

Status marks:
- **OK**: implemented and looks correct from the code.
- **PARTIAL**: works, but with a known gap.
- **BUGGY**: does not work as described.
- **DEAD**: shown in the UI but has no effect.

**Status update 2026-12-09:** C1, C2, C3, C9 and the SDNN finding are fixed on branch
`claude/project-thread-24ljn1` (PR #8). The marks below say "FIXED on PR #8" with the commit id;
they become plain OK once the owner has checked them on the watch and phone
(steps in `docs/LEDGER.md`, 2026-12-09 entry).

The main user is the owner: a person who wears a Galaxy Watch, wants regular HRV readings without effort, and reads the results on an Android phone.

---

## 1. Feature inventory

| # | Feature | Main files | Status |
|---|---|---|---|
| F1 | Manual 3-minute reading started on the watch | `wear/.../WearMainActivity.kt`, `wear/.../PulseSensorService.kt` | OK (delivery C1: FIXED on PR #8, `4e0f435`) |
| F2 | Manual reading started from the phone | `app/.../mobile/BottomNav.kt:106`, `TelemetryRepository.kt:294-320`, `wear/.../WatchWearableListenerService.kt:20-33` | OK — refused reason C9 FIXED on PR #8 (`4e0f435`) |
| F3 | Charging / off-wrist check before and during a reading | `PulseSensorService.kt:242-285, 506-515, 849-886` | PARTIAL (charging mid-reading missed, C8) |
| F4 | Real beat-to-beat intervals from Samsung Health Sensor SDK | `wear/.../SamsungIbiTracker.kt` | OK |
| F5 | Beat filter + quality gate; adjustable filter (20/25/30%, optional cap) | `shared/hrv/.../IbiArtifactFilter.kt`, `wear/.../BeatFilterSettings.kt`, `SettingsView.kt:238-290` | OK (gate still strict for short readings; morning reading lengthened instead, C3 FIXED on PR #8, `6600bc4`) |
| F6 | HRV metrics: RMSSD, SDNN, pNN50, mean HR, Baevsky stress, LF/HF, coherence, breathing rate, Energy | `wear/.../HrvEngine.kt`, `shared/hrv/.../BreathingRateEstimator.kt` | PARTIAL (LF/HF not standard; SDNN FIXED on PR #8, `27e0251`) |
| F7 | Automatic readings every 30 min / 1 h / 2 h / nights only | `wear/.../HourlyMeasurementReceiver.kt`, `SettingsView.kt:200-215` | OK (watch must have received the setting, A7) |
| F8 | Auto readings skipped below 15% battery | `HourlyMeasurementReceiver.kt:29-39` | OK |
| F9 | Auto readings on/off from the watch | `PulseSensorService.kt:217-226`, `WearMainActivity.kt` | OK |
| F10 | Morning reading (2 min, once a day in a time window) | `wear/.../MorningReading.kt`, `PulseSensorService.kt:178-181, 862-871`, `SettingsView.kt:292-330` | FIXED on PR #8 (`6600bc4`, 120 s; C3) |
| F11 | Exercise mode: 30 s segments + 1-minute cool-down, HR recovery | `PulseSensorService.kt:718-795`, `app/.../ExerciseSummary.kt` | PARTIAL (no live data on phone during exercise) |
| F12 | Watch → phone transfer of readings and live data | `PulseSensorService.kt:926-941`, `app/.../MobileWearableListenerService.kt` | FIXED on PR #8 (C1 `4e0f435`, C2 `96771dd`) |
| F13 | "Disconnect from phone" battery saver on the watch | `PulseSensorService.kt:199-213` | PARTIAL (readings now kept until the phone has them, C1 FIXED on PR #8 `4e0f435`; still reset on app open, U3) |
| F14 | Phone live screen and countdown during a reading | `AppChrome.kt:120+`, `MainScreen.kt`, `MobileSessionNotificationService.kt` | PARTIAL (notification hidden on Android 13+, C12) |
| F15 | Today: one result, last 7 mornings, readings list, day charts | `ui/today/`, `insights/TodaySummary.kt`, `ReadingInsights.kt` | OK |
| F16 | Tachogram + "Recalculate with current filter" for a stored reading | `BeatDetail.kt`, `ReadingRecalc.kt`, `PulseDatabase.kt` (`session_ibis`) | OK |
| F17 | Tags (coffee, alcohol, stress, …) and "what raises / lowers your HRV" | `Tags.kt`, `TelemetryRepository.kt:47-62` | OK |
| F18 | Activity prompt for manual readings (rest, after walk, night rest, …) | `MainScreen.kt:400-430` | OK |
| F19 | Data Insight: date picker, Day/Night switch, chart vs personal band, daily briefing | `InsightView.kt`, `ReadingInsights.kt` | OK |
| F20 | Trends: 7/30-day medians of RMSSD, HR, stress with sleep and exercise overlays | `TrendsView.kt` | OK |
| F21 | Personal baseline (7-day median, or morning readings) | `ReadingInsights.kt:30-70` | FIXED on PR #8 (morning path can now activate: C3, `6600bc4`) |
| F22 | Delete one / several readings | `MainScreen.kt:338`, `FeedView.kt:264`, `InsightView.kt:279` | OK (Health Connect copy not deleted) |
| F23 | PDF report (single reading, full day) | `PdfReportGenerator.kt` | PARTIAL (saved to public Downloads, C6; UI freeze, U7) |
| F24 | Local JSON backup / import | `MeasurementHistoryRepository.kt:105-243`, `SettingsView.kt` | PARTIAL (public folder, fails on Android 8–9, C6) |
| F25 | Google Drive backup / restore (auto-sync) | `GoogleDriveBackupManager.kt`, `SettingsView.kt` | PARTIAL (new file every change, C7) |
| F26 | Health Connect: write RMSSD; read sleep, exercise, weight, height | `HealthConnectRepository.kt`, `UserProfile.kt` | OK |
| F27 | Phone home-screen widget (Energy + today's RMSSD) | `PulseWidget.kt` | OK |
| F28 | Watch tile and complication (latest Energy, tap to measure) | `wear/.../EnergyTileService.kt`, `EnergyComplicationService.kt`, `LatestScore.kt` | OK |
| F29 | Watch face (WFF) with configurable colour and complications | `watchface/src/main/res/raw/watchface.xml` | PARTIAL (three options do nothing, U10) |
| F30 | Readability / accessibility (contrast test, shapes + colour) | `Theme.kt`, `app/src/test/.../PaletteContrastTest.kt` | OK |
| F31 | "Hourly trigger source" setting | `SettingsView.kt:333-390`, `WatchWearableListenerService.kt:34-43` | DEAD (U2) |
| F32 | Direct Wi-Fi (TCP) connection to the watch | `TelemetryRepository.kt:236-290` | DEAD and harmful (C4) |

---

## 2. User stories by journey

### Journey A: Setup and pairing

**A1. Install and grant watch permissions** (OK, with a gap)
As the owner, I want the watch app to ask for the permissions it needs the first time I open it, so that readings work afterwards.
- The first launch asks for body sensors and notifications.
- After I allow them, the app shows the home screen without needing a restart.
- *Gap:* background body-sensor access is never requested (C10). Auto readings while the app is closed may get no beats on some firmware.
- *Gap:* the permission dialog is requested again on every launch (U6).

**A2. Phone and watch find each other** (PARTIAL)
As the owner, I want the phone app to show whether the watch is connected, so that I know a reading will arrive.
- The phone shows "Connected" when the watch is reachable over Bluetooth.
- It shows "Disconnected" within about 15 s of losing the watch.
- *Bug:* the phone keeps trying a hard-coded Wi-Fi address and pings the watch every 4 s while idle (C4), which wastes battery.

**A3. Allow phone notifications** (BUGGY)
As the owner, I want a notification on my phone while a reading runs, so that I can see the countdown with the app closed.
- The app asks for notification permission on Android 13+.
- *Bug:* it never asks, so the notification is hidden (C12).

**A4. Connect Health Connect** (OK)
As the owner, I want to connect Health Connect, so that my sleep, exercise, weight and height inform the insights, and my HRV is saved there.
- Tapping Connect shows the system permission screen.
- Weight, height and HRV-write are optional.
- After connecting, last night's sleep appears in the Night recovery section.

---

### Journey B: Measurement on the watch

**B1. Start a 3-minute reading from the watch** (OK)
As the owner, I want to tap one button on the watch and sit still for 3 minutes, so that I get an HRV reading.
- Tapping Start shows a countdown with live heart rate and a Stop button.
- The watch vibrates twice when the reading is done.
- The result appears on the watch ("recent reading").
- A notification with Stop is shown during the reading.

**B2. Start a reading from the tile or complication** (OK)
As the owner, I want to tap the PulseHRV tile or watch-face complication, so that a reading starts without opening the app.
- A tap opens the app and starts the reading at once.
- The tile shows the latest Energy score and a word (Calm / Balanced / Busy / …), or "--" if there is no reading.

**B3. Refuse to measure when it can't work** (PARTIAL)
As the owner, I want the watch to refuse to start when it is charging or not on my wrist, and tell me why, so that I don't get a meaningless reading.
- Charging or plugged in → "Watch charging, Unplug to measure" for 3 s, then the home screen.
- Off-wrist (2-second check) → "Not on wrist, Wear the watch snugly".
- Taking the watch off during a reading stops it with the same message.
- *Bug:* plugging in a charger during a reading is not noticed unless the off-wrist sensor also fires (C8).
- *Annoyance:* a one-second sensor blip stops the reading (U4).

**B4. Warn me when the signal is weak** (OK)
As the owner, I want a hint when many beats are being rejected, so that I can tighten the strap and keep still.
- After 20 s, if more than 20% of beats are rejected, the countdown shows a "signal weak" hint.

**B5. Every reading reaches my phone** (FIXED on PR #8)
As the owner, I want every reading to end up on my phone even if the phone was away or the app was closed, so that my history is complete.
- A reading taken with the phone out of range appears on the phone when it is back in range.
- A reading taken while the phone app is closed appears when I open it.
- *Fixed on PR #8:* the watch keeps each reading in the Data Layer until the phone has it (C1, `4e0f435`); the phone saves readings with the app closed (C2, `96771dd`). Owner to check on device.

**B6. Exercise mode** (PARTIAL)
As the owner, I want to start "exercise" on the watch, so that my heart rate during a workout and my 1-minute heart-rate recovery are recorded.
- Start shows elapsed minutes and heart rate in the notification.
- A segment is saved every 30 s.
- On Stop, a 1-minute cool-down is recorded.
- The phone shows one exercise entry with HR recovery.
- Charging or taking the watch off ends the session.
- *Gap:* the phone shows no live data during exercise; telemetry is only sent at start and end.
- *Note:* 30 s segments are always "low quality" for HRV (C3). That's acceptable if only heart rate is used from them.

**B7. Battery-saver disconnect** (PARTIAL)
As the owner, I want to stop the watch talking to the phone to save battery, so that measurements still happen and sync later.
- Toggling "disconnect" stops live data to the phone.
- Readings are kept and sent when I reconnect.
- *Fixed on PR #8 (C1, `4e0f435`):* readings taken while disconnected are stored and delivered on reconnect. Owner to check on device.
- *Bug:* opening the watch app turns the connection back on (U3).

---

### Journey C: Automatic readings

**C1. Readings on a schedule** (OK)
As the owner, I want the watch to take a reading on its own every 30 min, 1 h or 2 h, or only at night, so that I see how my HRV changes through the day without thinking about it.
- Readings start on the clock boundary (e.g. :00 and :30).
- "Nights only" runs from 23:00 to 05:00.
- Auto readings are labelled "Auto · 1 hr" etc. on the phone.
- Auto readings do not bring the app to the front.

**C2. Don't drain a low battery** (OK)
As the owner, I want auto readings skipped when the watch battery is below 15%, so that the watch lasts the day.
- Below 15% and not charging: the reading is skipped and the next one is scheduled.

**C3. Survive a reboot** (OK)
As the owner, I want the schedule to continue after the watch restarts.
- After boot, the next alarm is scheduled.
- *Side effect fixed on PR #8 (`c0bbd2b`):* a reboot only re-arms the alarm; it no longer starts a reading.

**C4. Change the interval from the phone** (PARTIAL)
As the owner, I want to choose the interval in phone Settings, so that I don't have to fiddle with the watch.
- The new interval applies from the next reading.
- *Gap:* if the watch is not connected at the moment I change it, the watch never gets the change (A7).

**C5. Morning reading** (FIXED on PR #8)
As the owner, I want one short reading each morning when I put the watch on (or at the first auto reading in my morning window), so that I have a comparable daily value.
- I can turn it on and choose the window (default 06:00–09:00).
- Only one morning reading per day.
- It is labelled "Morning".
- After 3 mornings, the baseline uses morning readings.
- *Fixed on PR #8 (C3, `6600bc4`):* the reading is now 2 minutes, enough for 100 clean beats at a resting heart rate, so it is no longer flagged low quality. Owner to check on device.
- *Gap:* "on wrist-on" only works if the watch service happens to be running (A9); in practice it falls back to the first auto reading in the window.

---

### Journey D: Viewing results on the phone

**D1. Latest score at a glance** (OK)
As the owner, I want to see my latest Energy score and how it compares with my normal, so that I know how I'm doing today.
- Today shows one word (Recovered, Balanced, Busy or Strained), one short sentence and my HRV on my normal range.
- The result is this morning's reading, or today's latest clear reading when there is no morning one.
- A morning reading is compared with my mornings; the text names the range used and the days behind it while it is under 30.
- With too few readings, it says the typical adult range is used.
- The last 7 mornings are shown under it.
- When my latest clear reading today is below normal, one breathing exercise is suggested.

**D2. Today's readings in plain language** (OK)
As the owner, I want each reading explained in a sentence, with the numbers underneath, so that I understand it without knowing HRV jargon.
- Today lists the readings newest first: time, word, signal, HRV on my range. A tap opens the full reading.
- A low-quality reading says "Not clear" and gets no word and no number.
- *Gap:* the card doesn't say why it is low quality (U8).

**D3. Live heart rate during a reading** (PARTIAL)
As the owner, I want to see the countdown and heart rate on the phone while the watch measures.
- Full-screen progress with live HR and Cancel.
- Cancel on the phone stops the watch.
- *Fixed on PR #8 (C9, `4e0f435`):* the phone now receives the watch's "charging / not on wrist" refusal. Owner to check on device.

**D4. Tag a reading** (OK)
As the owner, I want to tag readings (coffee, alcohol, stress, meditation, poor sleep, or my own words), so that I learn what affects my HRV.
- Tags chosen before a manual reading are applied to that reading. Auto and morning readings are not tagged.
- Tags can be edited afterwards.
- Once there are enough tagged readings, a "what raises / lowers your HRV" summary appears.

**D5. See the beats and recalculate** (OK)
As the owner, I want to see the beat-to-beat chart of a reading and recalculate it with a different filter, so that I can check suspicious values.
- "Read more" shows the tachogram of the real beats.
- "Recalculate" re-runs the filter with the current setting and shows before → after values.
- Readings taken before beats were stored show a short note instead.

**D6. Delete readings** (OK)
As the owner, I want to delete one reading or several at once, so that bad readings don't spoil my averages.
- Selected readings disappear from the list, charts and backup.
- *Gap:* the copy in Health Connect is not deleted.

---

### Journey E: History and trends

**E1. Look back at any day** (OK)
As the owner, I want to pick a date and switch between Day (06–22) and Night (22–06), so that I can see a day or a night in detail.
- A chart of the chosen metric against my normal band.
- A daily briefing and night-recovery paragraph, using sleep from Health Connect when available.

**E2. Trends** (OK)
As the owner, I want 7- and 30-day trends of RMSSD, heart rate and stress, with sleep and exercise shown, so that I can see whether I'm improving.
- Daily medians against the baseline.
- Low-quality and exercise readings are excluded.

**E3. Home-screen widget** (OK)
As the owner, I want a phone widget with my latest Energy and today's RMSSD vs normal, so that I don't have to open the app.
- The widget updates after each new reading.
- *Depends on* C2: it only updates if the reading was saved.

---

**E4. Redesigned History** (OK in tests, device check open)
- I can switch between Day, Week, Month and Night, and the headline says in words how I did against my normal.
- Week and Month use one morning reading a day. If I have none, all readings are used and the page says so.

### Journey E2: Breathing practice
- I can read the benefits, steps, research and cautions of every exercise, and the benefits, steps and cautions of every mudra.
- I can do Sudarshan Kriya with my own breaths and rounds, with music and a one-word voice, and add a cycle while I practise.
- After a practice I see my heart rate before and after, and can take a 3-minute reading.

### Journey E3: Fitify workouts (from 2026-12-18)
- I tap Import from Fitify at the end of Today and get my latest workouts with every exercise, its sets and time.
- I tap "All workouts since 2023", leave the phone charging, and every older workout comes in with its exercises and sets. If I stop it, the next start goes on from there.
- The number of exercises equals the number Fitify shows. A workout that was cut short is read again at the next import.

### Journey F: PDF report

**F1. Share a report** (PARTIAL)
As the owner, I want a PDF of a reading or of a whole day, so that I can share it with my doctor or keep it.
- The report shows the score ring, metrics against my baseline, charts and a session log with quality marks.
- Low-quality readings are greyed out and not averaged.
- A share sheet opens after saving.
- *Gaps:*
  - The PDF is also copied to public `Downloads/PulseHRV` (C6).
  - The "Saved" message appears before saving has finished (U7).
  - Saving fails on Android 8–9.

---

### Journey G: Backup and restore

**G1. Automatic Google Drive backup** (PARTIAL)
As the owner, I want my history backed up to my Google Drive automatically, so that I don't lose it if I change phones.
- I sign in once; auto-sync can be turned on and off.
- "Last synced" shows the time and the number of readings.
- Backups are stored in the hidden app folder, not in my visible Drive files.
- *Bug:* a new full-history file is created after every reading or deletion (C7).
- The extra `drive.file` permission is requested but not needed.

**G2. Restore from Drive** (PARTIAL)
As the owner, I want to pick a Drive backup and restore it (merge or replace), so that I get my history back.
- A list of backups with date, device and number of readings.
- Merge keeps existing readings; replace swaps them.
- *Limit:* `GoogleDriveBackupManager.listBackups` asks for only the 25 newest files (`pageSize=25`) and never fetches the next page, so older backups can't be picked once there are more than 25 (made worse by C7, a new file per change).

**G3. Local backup file** (PARTIAL)
As the owner, I want to export and import a JSON backup file.
- Export writes a file and confirms where.
- Import lets me choose the file.
- *Gaps:*
  - The export is also copied to public `Documents/PulseHRV`.
  - Import picks the newest local backup automatically when one exists, so an older or external file cannot be chosen (U12).
  - It fails on Android 8–9 (C6).

---

### Journey H: Watch face, tile and complication

**H1. Watch face** (PARTIAL)
As the owner, I want a PulseHRV watch face with an accent colour and complications.
- The colour choice changes the accent.
- Complication slots accept the PulseHRV Energy complication.
- *Dead:* "bezel style", "dial theme" and "hand style" appear in the editor but change nothing (U10).
- Requires Wear OS 5, although it installs on Wear OS 4 (B6).

**H2. Energy complication** (OK)
As the owner, I want my latest Energy as a complication on any watch face, so that I see it at a glance.
- It shows the number, or "--" when there is no reading.
- A tap starts a reading.
- It updates after each good reading.

---

### Journey I: Settings

**I1. Beat filter** (OK)
As the owner, I want to choose how strict the beat filter is (20/25/30%, optional cap), so that I can trade data quantity for cleanliness.
- The setting is sent to the watch and applies to the next reading.
- Old readings can be recalculated with it (D5).
- *Gap:* lost if the watch is not connected at the moment of change (A7).

**I2. Auto-reading interval and morning window** — see C4 and C5.

**I3. Hourly trigger source** (REMOVED 2026-12-19)
As the owner, I'd expect "trigger source" to change who schedules readings. In fact it does nothing (U2). Remove it.

**I4. Profile** (OK)
As the owner, I want to enter my age and sex once (weight and height come from Health Connect), so that the insights can use them.

---

## 3. Open questions for the owner

1. **Morning reading length:** a 1-minute reading can't pass the 100-beat quality check. Would you prefer a 2-minute morning reading, or a lower bar for the morning reading only?
2. **Night readings:** do your auto readings between midnight and 06:00 usually show up on the phone? If gaps are common, C1/C2 are the cause and should be fixed first.
3. **Wi-Fi (TCP) connection:** was the direct Wi-Fi link (`192.168.137.122`) an experiment? Can it be deleted? It no longer works and costs battery.
4. **Hourly trigger source:** can the "trigger source" setting be removed? The watch always schedules its own readings.
5. **Energy and Stress scores:** are you happy to call them "PulseHRV Energy/Stress index" (app-specific) instead of implying they match Welltory? Should "SDNN" become a real SDNN?
6. **Where should exports go?** Is it important that PDFs and backups appear in Downloads/Documents automatically? Or is "share / choose a folder each time" fine (safer for health data)?
7. **Android cloud backup:** should the phone's own Google backup include the health database (`allowBackup=true`), or only your Drive backup?
8. **Drive history:** do you need many backup copies, or is "one current file + one per day for 30 days" enough?
9. **Health Connect deletions:** when you delete a reading in PulseHRV, should its copy in Health Connect be deleted too?
10. **Exercise:** do you want live heart rate on the phone during exercise, or is the summary afterwards enough?
11. **Slow breathing:** do you practise breathing slower than 6 breaths per minute (e.g. pranayama)? The breathing-rate estimate can't detect that today.
12. **Watch face options:** should bezel/dial/hand styles be implemented, or removed from the editor?
13. **Publishing:** is this app only for you (sideloaded), or might it go on Google Play? Several items (exact-alarm permission, version codes, signing, privacy policy for Health Connect) only matter for Play.
14. **Merge:** may PR #3 (`claude/project-thread-24ljn1`) be merged into `main`, so that `main` builds again and reviews start from one branch?

## Breathing with HRV (23 December)
As Sanjay, I want to set up a breathing practice on one screen and see my HRV while I breathe, so that I can tell what the practice does without it changing my daily figures.
- The settings screen fits without scrolling; the mudra is chosen after Start.
- With the watch worn, a curve appears after about a minute and is shown again after the practice.
- The watch face shows a marker while it runs; tapping it offers Reading and Breathing.

## History in cards (23 December)
As Sanjay, I want History to show the day in short cards, most useful first, so that I see it without long scrolling.
- Day/Week/Month, with All, Sleep, HRV, Breathing or Exercise from one drop-down.
- The day note shows five events until "Show more".
- Card order changes at 3 pm and 5 pm.

## Today: night and breathing (24 December)

As Dad, I want last night's graph and today's breathing on Today, so that I see the whole day in one place.
- Last night shows heart rate, night readings and sleep stages from 10 PM to 6 AM.
- Each practice today shows its time, length and, if measured, HRV during it.
- The workout report opens with every block closed.

## Suggestions, a simple watch and an introduction (24 December)

As Dad, I want the breathing suggestion to fit how I am now, the watch to be two buttons, and a short how-to, so that I don't have to work things out.
- "For you now" says why; with high pressure or stress, or a reading off my usual, it never holds the breath.
- Watch home: New reading and Last readings; it says when the phone is not connected.
- Automatic readings are switched off on the phone; the morning reading keeps its own switch.
- Four "How to use PulseHRV" cards show at first start and from Settings.

## Ready for exercise, effort and notes (25 December)

As Dad, I want to know each morning how hard to exercise, how hard a workout was, and which habits help, so that I train without overdoing it.
- After 14 mornings Today says Easy, Normal or Hard with the reason; feeling unwell always gives Easy.
- One tap records what was different yesterday; falling asleep late is filled in from the sleep record.
- The workout report shows effort, the week, how long HRV took to come back and the first-minute pulse drop, or says why not.
- After 30 mornings, What helps you compares mornings with and without each habit.

## Advice from the whole night (26 December)

As Dad, I want the day's advice to come from my whole night and never from one reading, and to read how the app decides, so that I can trust it.
- The same Easy, Normal or Hard shows on Today and This morning; a single reading gives no advice for the day.
- Three good awake readings can move it one step, and the card says so.
- Settings, How PulseHRV works, shows every rule with my own numbers and whether it is research or our choice.
- Heart rate shows from the moment I fall asleep, or the graph says "No heart data".

## Crisp Today, mudra and steps (27 December)

As Dad, I want Today to open with my latest reading and show only what already has a result, so that I see the day at a glance.
- The morning questions stand on top only until answered, 5 AM to noon; then they are at the bottom.
- Nothing says "learning" or "not enough data yet" on a screen; a card appears once it has a result.
- After an exercise, Breathe shows that exercise first under Recent.
- A tap on the mudra during breathing shows it large with how to hold it, a second tap makes it small.
- Each exercise's settings show its normal ratio, and mine beside it when they differ, and why Slow down or Build up is missing.
- History opens on today. The heart rate graph names gaps (Charging, Off wrist, No heart data) and marks walks.
- Steps and floors show on Today and in History once I allow them.

## Reading button when the strap is off (28 December)

As Dad, I want to see what the reading button is doing when my strap is not there, so that I know a reading is coming.
- A 10 second count while it looks for the strap, then "Strap not found" and a second 10 second count, then the watch starts.
- Cancel records nothing. Start now skips the count.

## The strap leads, the watch beside it (29 December)

As Dad, I want the strap figure to count and the watch figure shown next to it, so that I can compare without mixing them.
- No filter buttons; each reading is stamped Strap, Watch or Camera.
- A paired watch reading shows in lists and graphs but changes no average.
- A night with the strap on leads Sleep's night HRV and lowest heart rate.
- "Measure HRV" can be turned off on the breathing exercise page before Start.

## Exercise on Today, one button, one watch screen (29 December)

As Dad, I want my exercise report on top of Today, all ways of measuring under one button and one watch screen for every reading, so that I don't have to hunt.
- After a workout reaches the phone, its report is under the latest reading and "Ready for exercise?" is gone for the day.
- The round button lists Reading, Exercise, ECG and Camera.
- Tapping New reading, 3 minutes on the watch shows the reading screen at once.
- "Measure HRV" off on a recent card starts that breathing exercise without HRV.

## Make Today my own (30 Dec 2026)
As Dad, I want to choose which cards Today shows at each time of day, and which average lines the graphs carry, so that the page is clean.
- A card dragged or hidden in Settings shows that way on Today and stays until changed.
- An average line switched off for Today still shows in History if it is on there.
