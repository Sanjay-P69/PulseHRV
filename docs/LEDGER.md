# Project ledger

The shared memory of this project across sessions and AI tools. **Newest entry on top.**
Every agent reads the top ~5 entries when starting, and adds one entry per delivered
change, important decision, or failed attempt worth remembering. Keep entries short.

Template:
```
## YYYY-MM-DD — <outcome in plain words>
- Type: feat | fix | ui | refactor | decision | attempt-failed | chore
- What changed: <files/modules, 1-3 lines>
- Why: <user story or reason>
- Verified: <build/test result, or what the owner must check on device>
- Sources: <links to docs/OSS consulted, if any>
- PR: <link> | Follow-ups: <next steps, if any>
```

## 2027-01-01 - Height is no longer read; next Play version is 12
- Type: feat / build
- What changed: READ_HEIGHT and every use of height removed (it was only shown in Settings, Age and sex); policy text, its test and the upload check match. Phone versionCode 12, watch 10012, because the owner says 11 is already used on Play.
- Why: owner's request; Google may object to a health permission the app does not use.
- Verified (automated): phone and watch unit tests, debug builds, release bundle and its manifest. Nothing checked on a device; not uploaded.
- Follow-up: the public policy page and the Play health form must drop height too, before this version goes to Play.
## 2027-01-01 - The app is ready for Google Play, except what needs real devices
- Type: feat / build (Tasks 2 to 7 of docs/superpowers/plans/2027-01-01-play-release.md)
- What changed: name `com.sanjay.pulsehrv` (1.4.0; phone 11, watch 10011); targets 36 and 35; blood pressure no longer read; SCHEDULE_EXACT_ALARM only, asked for on phone and watch; Fitify import only in debug and share builds (`app/src/debug`); `PrivacyPolicyActivity`, opened by Health Connect and Settings.
- Decisions (the owner's family, for the owner): Fitify import stays in the GitHub version only; no blood pressure features.
- Differs from the plan: no "Avoid breath holds" switch; `ForYouNow` never suggests a hold, and holds stay in the list for whoever chooses them. The night switch shows why before opening Android's page. The policy copy points to the web page for the contact address instead of repeating it.
- Verified (automated): 698 phone and 70 watch unit tests, debug builds of phone, watch and watch face, release bundle, release manifest free of the three restricted entries, ui-reviewer findings applied. Lint: no new-target errors; 6 MissingPermission and 1 indentation errors were there before this work and remain.
- NOT proven: anything on a phone or watch, above all scheduled readings overnight with the permission refused, allowed, and after a restart; whether the watch has Android's permission page (the button hides if not).
- Follow-up: the release app is not shrunk. The share build's rules roughly halve the APK (41 to 22 MB), but that build has never been run on a phone.
## 2027-01-01 — The backup is complete: strap recordings and settings
- Type: feat (Task 1 of docs/superpowers/plans/2027-01-01-play-release.md, needed before the app gets its Play name)
- What changed: `data/SettingsBackup.kt`; `StrapBeats.exportFiles/importFiles`; snapshot fields `strapFiles`, `settings`; "Choose another file" when restoring (the old app's file could not be picked once the new app had saved its own).
- Differs from the plan: a full night is about 520 KB plus 125 KB raw, not 88 KB (that night was patchy). On Drive each recording is its own file, sent once; the file saved on the phone holds everything (16.5 MB for 30 made-up full nights, kept twice). Three settings files the plan missed are in (graph_lines, bottom_bar, today_layout). The breathing log is left out of the settings part because it is merged separately.
- Merge keeps choices already made on the phone; Replace never removes a night the backup lacks.
- Not in the backup: the two-week night trial, the Fitify long-import position and log, the strap diary.
- Verified (automated): app unit tests (incl. `FullBackupTest`), debug build. NOT proven: a real Drive upload and restore.
- Follow-up: a year of strap nights may be too large for the one file on the phone; it then says it could not be saved.

## 2027-01-01 — Compact sleep report: strap and watch side by side, opened straight from Today
- Type: ui
- What changed: SleepReportCards (strap/watch figures, one small graph with both heart lines; detailed graph moved into Heart overnight), MiniSleepGraph (second dashed line, HRV dots thinned to half-hourly), Today's Recovery and sleep opens the report, a night without watch sleep shows the strap graph.
- Why: owner asked for a compact report with strap and watch together.
- Verified: app unit tests, app + watch face debug builds, screenshots, ui-reviewer findings applied. Watch build, lint and CI not checked. Owner to check on the phone.
- PR: https://github.com/Sanjay-P69/PulseHRV/pull/62

## 2027-01-01 - Warm-up no longer covers the workout; seven-row Settings; folded reports
- Bug (owner, screen capture): the box said Warm Up everywhere. A long watch session matched only the warm-up when a shorter one matched the Tabata; now any session holding another workout's middle is ignored (unit test).
- Settings: seven rows opening groups. Exercise and sleep reports: figures and graph first, one-at-a-time lines (`ui/common/FoldLine.kt`). Readings table already matched the drawing.
- Verified (automated): app unit tests, app and watch face debug builds, ui-reviewer findings applied. Owner to check on the phone.

## 2027-01-01 - Exercise graph fitted to the screen with shaded zones
- Outcome: owner approved the drawing (clue from a Welltory report): no sideways scroll, no names on the graph, zones easy to find.
- Seen on his data: Warm Up, Tabata and Stretching were all saved; the other names were only dropped for lack of room.
- `ui/workout/WorkoutHeartGraph.kt` now draws its own graph (Today and exercise report); ui-reviewer must and should fixes applied.
- Verified (automated): app unit tests, screenshots viewed, app and watch face debug builds. Owner to check on the phone.
- Left: strap-only and other-app exercise (`OtherGraph`) and the PDF still use the old look.

## 2027-01-01 - One icon only
- Outcome: the owner saw two identical PulseHRV icons and asked to remove the second.
- Removed `StartReadingActivity` (the "Pulse Reading" launcher icon) and its wiring; "Open Pulse Reading" by voice goes with it.
- Also repaired: the template's code fence had swallowed every entry; the blank template is at the top again.
- Verified (automated): app unit tests, app and watch face debug builds.

## 2027-01-01 - Today's heart graph holds still

- Outcome: the owner found the sideways graph jerky (video). The whole day now fits the card and only the marker line moves, following a finger; the slider and sideways scrolling are gone from this card; only highest and lowest are numbered; HRV readings are dots; the reading box above has a fixed height.
- Fixed: "Average" counted raw samples, so densely sampled exercise read far too high. It now counts each 5 minutes once (`HeartTimeline.average`, unit tested).
- Kept: today's graph still ends at the present hour. Night, workout and breathing graphs are unchanged.
- Verified (automated): app unit tests, screenshots and debug build. Owner to check on the phone: the feel of sliding, and that the average looks right.

## 2027-01-01 - One strap connection through Polar's kit, nightly backup in the strap, logger import
- Owner: our app missed the strap for a long while; Polar Sensor Logger recorded the whole night. Approved the plan.
- Read from the phone: night began 22:00, no beats until 22:25; auto night was off afterwards (turned on again at the
  owner's request). Logger is built on the Polar BLE SDK. Cause of the silent 25 minutes is not known.
- `strap/StrapHub.kt`: one connection for every listener; Polar kit for Polar straps, else GATT (`GattStrap`).
  Night: backup recording in the H10's memory, collected in the morning; alert after 10 silent minutes; diary.
  Beat times are rebuilt from intervals (bunched arrival no longer counts as lost). `LoggerImport` for `_RR.txt`.
- Verified (automated): app unit tests (incl. `StrapReliabilityTest`), debug build, ui-reviewer findings applied.
  Installed on the phone; app opens. NOT proven: connecting, a night, streaming while the strap records, collection,
  the alert, the import. Design: docs/superpowers/specs/2027-01-01-strap-night-reliability-design.md
- Sources: https://github.com/polarofficial/polar-ble-sdk

## 2026-12-31 - Hand drawings readable in Light; smaller "share" build
- Owner: mudra drawings almost invisible in the light theme; wants the app file in the Claude app (30 MB limit).
- Cause: the forced Light choice left Android picking the night (pale) drawings on a dark phone. Now the lines are painted by the app's theme (dark ink in Light).
- New build type "share": debug key, unused library code removed (R8, no renaming or optimising), app/share-rules.pro. About 21 MB against 40.
- Verified (automated): app unit tests, share build, drawing picture viewed, same signing certificate as debug. The share build has NOT been run on a phone. UI reviewer not run (one colour change).

## 2026-12-31 - Sliders removed from exercise and sleep graphs
- Owner: remove both bars. Swipe and tap read the graph; a graph that fits reads on a finger slide. Heart-today and History keep their sliders.
- Verified (automated): app unit tests and debug build. Not seen on the phone (unplugged).

## 2026-12-31 - Short "Your day" card; status bar icons on full-screen pages
- Owner: the drawing showed the day card without a slider; the installed one had two graphs and a slider.
- Changed: Today and the "Your day" page use one graph, no slider (slide on the graph), "Both graphs" for the second; History keeps the slider card. Forced Light no longer leaves white clock/battery icons on full-screen pages.
- Verified (automated): app unit tests and debug build; reviewer should-fix items done. On the phone: installed; screenshot of the short card and dark icons seen before the review fixes (number size changed after).
- Owner to check: the larger number on the card, "Both graphs", sliding a finger along the graph.

## 2026-12-31 - Watch: past readings open; skipped auto reading shown only while current
- Owner: skipped-reading details on the watch are wrong; Last readings cards do not open.
- Changed: a tap opens one reading (HRV, energy, heart rate, SDNN, manual or auto); the watch now stores these with each reading (older ones have less). A skip shows only if no reading was taken since, says it was an auto reading, and gives the day if not today.
- Verified (automated): :wear unit tests and debug build; screen pictures viewed; reviewer "should fix" items done.
- Not known: exactly which skip detail was wrong. The watch could not be reached to read its skip record. Owner to check on the watch: tap a card, swipe back, and the skip line.

## 2026-12-31 - Watch start flash, fast-breath bells, strap-only exercise, light/dark choice, new welcome cards
- Owner: old screen flashed before a manual reading after a weak one; bell only on the fast out-breath; watch Exercise not useful, offer exercise only with the strap; redo intro cards; force light or dark.
- Flash causes: the "starting" flag was cleared a moment before the new service snapshot arrived; the chooser closed before the next screen; the last reading's weak-signal packet stayed until the first tick.
- Changed: those three; bell on both fast breaths (higher in); Exercise row removed from the watch; phone menu offers strap exercise only while beats arrive; Settings "Light or dark" (ThemeChoice); five welcome cards.
- Verified (automated): :app and :wear unit tests, debug builds incl. watchface; reviewer findings fixed. Lint not run.
- Owner to check on device: no flash after a failed reading; both bells; Exercise appears a few seconds after opening the round button with the strap on; forced Light/Dark, including the clock and battery icons.

## 2026-12-31 - PDF reports: one title and footer, new comparisons, two long reports
- Owner asked for presentable, detailed reports with PulseHRV and its symbol in the title and footer, and nothing removed.
- Changed (`report/` package): shared title band and footer; reading report is 2 pages with "Your day up to this reading"; night report adds sleep length against the 6 nights before and paginates all readings; day chart shows sleep, exercise and breathing blocks; week/month start with a verdict and a line per day, and "learned about you" has its own page; workout report adds 4 weeks and HRV before/after. New: sleep report for 30 or 60 nights and a 5-week exercise report, from History > Sleep or Exercise > PDF. Health Connect is now read 36 days back.
- Verified (automated): :app unit tests (new ReportFactsTest) and debug build, :wear and :watchface builds; page pictures from ReportPagesTest looked at; reviewer's ten findings fixed. Lint not run.
- Owner to check on the phone: each PDF opens and reads well with real data; long reports take a few seconds.
- Follow-up: PdfReportGenerator.kt is still over 800 lines; move reading/day/period into `report/`.

## 2026-12-31 - Today: compact reading card; Exercise and Fitness joined
- Owner asked: device labels left of the ring and usual 3/7/30 figures right of it (no separate boxes); one 'Exercise and fitness' box, also opened by the Exercise tile.
- Verified (automated): :app unit tests and debug build; Today screenshots looked at. Wear not rebuilt (no change).
- Owner to check on the phone.

## 2026-12-31 - Today redesigned: summary first, detail one tap deeper
- Why: owner asked for a clear, crisp Today to the standard of leading health apps (design: docs/superpowers/specs/2026-12-31-today-redesign-design.md).
- Changed: reading in a ring of the usual range; tiles (sleep, exercise, breathing); "Next for you"; one day graph ("Show ... as well" opens both); other cards are rows or small previews that open their own page (`ui/today/TodaySummaryParts.kt`). Customise Today: Open now shows the card or preview, Closed a row; Exercise advice and breathing stay under "Next for you".
- Verified (automated): :app, :wear unit tests and debug builds, :watchface build; Today screenshots looked at; ui-reviewer findings 1-3 and most should-fix items fixed. Lint not run.
- Owner to check on the phone: every row and tile opens and closes; Select and delete in Today's readings; a strap-only exercise on the tile.
- Left as before: reading explanations stay behind the info mark; Exercise and Breathing do not move when reordered.

## 2026-12-30 - Today: device key, exercise graphs, pull to refresh, bottom bar, plain source names
- Changed: device key shown on the day graphs; compact heart-card key; reading table and latest card follow the Average lines choice; ExerciseGraphs on Today; heart and week-effort graphs in the workout PDF; PullToRefreshBox (Health Connect re-read, watch reconnect); bar modes shrink/hide/stay and tab animation; 'Samsung' data labels now 'watch' / 'Health Connect'.
- Verified (automated): :app unit tests and debug build.
- Owner to check on the phone: pull down, bar modes, exercise graphs, PDF. Screenshot pictures not reviewed (run was stopped).

## 2026-12-30 - Today made the owner's own: customise, average lines, trend line, fitness
- Settings: Customise Today (four times of day; drag, Open/Closed/Hide) and Average lines (Today and History apart).
- Latest reading: tall 3/7/30 columns replaced by three small figures with the difference from now.
- Day and month graphs: a smooth trend line, readings stay as dots (`insights/Trend.kt`, from 5 readings; 8 in month).
- Fitness card: VO2 max (measured from Health Connect, else Uth 2004 estimate), class by age and sex, history, Fitify calories.
  Classes: Shvartz & Reibold 1990 as printed by Polar
  https://support.polar.com/e_manuals/vantage-v2/polar-vantage-v2-user-manual-english/fitness-test.htm
- Automated: phone tests, debug build, screenshots, review findings applied. Dragging NOT yet tried on the phone.

## 2026-12-30 - Recording inside the H10's memory (owner accepted the Polar SDK licence)
- Found: the 29-30 Dec night stopped at 00:53; the app was killed at 00:56 and was never restarted (fixed in the entry below).
- `strap/StrapMemory.kt`: start / stop-and-collect through polar-ble-sdk 9.1.0 (JitPack), RR intervals. Only our
  recordings (PHRV id) are removed, after the beats are written to the phone. Polar data page has the card and notice.
- Licence: app must stay free; not for medical use; keep Polar's copyright notice; no Polar name in advertising.
  https://github.com/polarofficial/polar-ble-sdk/blob/master/Polar_SDK_License.txt
- Companion-device permissions from the SDK are removed in the manifest.
- Automated: phone tests, debug build, review findings applied. NOT yet tried on the strap. Night does not use it by itself yet.

## 2026-12-30 - Strap recording no longer gives up or waits on a stuck link
- `StrapLink.revive`: a link off, stuck or silent for 30 s is remade (backs off to 5 min with no strap).
- Night: waits till 2 am for the first beat; silence ends it only 5-10 am (manual day starts: after 1 h); restarted if Android closes it; saved every minute.
- Exercise: restarted if closed, unless Finish was pressed. Strap screen says when a device sends heart rate only.
- Automated: phone tests and debug build; ui-reviewer findings applied. NOT proven on the phone or strap.
- Next: record in the H10's own memory (Polar BLE SDK 9.1.0 has RR; licence needs the owner's yes).
- Fitbit Air: a public lab test found no RR over Bluetooth; Google Health API (cloud, 5-minute HRV) is the other route.
  https://github.com/Tommycode3/fitbit-air-lab

## 2026-12-29 - Today: three orders through the day, tick boxes for the average lines (owner approved)
- `TodayLayout`: morning (until exercise or 10 am), day, evening (5 pm to 1 am; heart above exercise). Page day turns at 1 am.
- Exercise suggestion until 9 pm, then report. Breathing suggestion from 5 pm on a low reading, closed, gone once opened and left.
- "Heart, today" closed box; breathing done moved under More.
- `AverageTicks`: 3/7/30-day ticks (default 7d, one shared choice) on day graphs and the sleep heart wave (now reads 31 nights).
- Automated: phone tests and debug build; ui-reviewer must-fixes applied. Installed; owner to check the page at different hours.
- Not covered by test pictures: exercise done, heart box, 00:30 page. Exercise graphs have no average lines (by choice).

## 2026-12-29 - Today: figures on the page, words behind marks (owner approved the drawing)
- `ui/today/Marks.kt`: amber "!" (something happened) and grey "i" (how to read) open a sheet. Used on the latest
  reading, Progress of the day, the readings heading (not-taken row removed) and next to "Time".
- Latest reading card: newest clear reading not taken during breathing; breathing one only if there is no other.
- Automated: phone tests and debug build; ui-reviewer must-fix applied. Installed; screen was off, not seen on device.
- Left open: graph end labels can overlap at 1.3x text (older fault); "Last 7 mornings" still shows its caption.

## 2026-12-29 - Breathing: nose and mouth drawings, bell for fast breaths, HRV dots on the watch
- Cue: thin ring and thin drawings (`CueIcons.kt`), one per mouth shape, thumb or ring finger on a closed nostril. Breath line thickness unchanged (owner).
- Breaths of 1 s or less: one bell on each out-breath (`res/raw/breath_bell.wav`, made by script) instead of words.
- Watch practice screen: HRV as a white dotted line, strap first while it is arriving.
- Automated: phone and watch tests, three debug builds; ui-reviewer "ship", its three should-fixes applied. Installed on phone and watch.
- Owner to check: bell loudness, pictures at real size, watch dots during a practice with HRV on.

## 2026-12-29 - Watch "Last readings": 6 readings, old skip note goes to the bottom (owner asked)
- Skip note leads only while no reading is newer than it. 20 readings are still kept, 6 shown.
- Automated: watch tests and build. Installed on the watch; not yet seen on it.

## 2026-12-29 - Watch showed "Inhale 0" and two rings on a plain reading
- The watch kept a breathing practice whose "ended" message never arrived (phone had none running, seen with dumpsys).
  `PracticeMirror.over/current` now drops it 15 s after its end, or after 30 min paused.
- Why the message was lost is not known. Automated: watch tests and build. Installed on the watch; not yet seen on it.

## 2026-12-29 - Workout report: warm-up names covered the whole morning; strap section added
- Cause (his video, then the phone's own data): one watch session covered warm-up, main and stretch, and
  `HeartTimeline.exercises` gave it to each. A shared session now stretches none. Sets Fitify never gave us now repeat
  with the rounds beside them.
- New `insights/StrapWorkout.kt` + `ui/workout/StrapCard.kt`: average/highest/lowest, each workout apart, one-minute
  recovery, watch beside; also in the PDF. Recovery words as the watch's exercise summary.
- Still open: Fitify sets were read for only 3 of 11 strength exercises that day; two HRV figures can overlap on the
  before/after chart.
- Automated: unit tests, phone and watch builds, the card drawn from that day's recording. Installed on phone and watch.

## 2026-12-29 - Strap leads in Sleep, History and Today; Measure HRV on the exercise page (built; not tried on the phone)
- Owner: no Both/Strap/Watch filter; stamp every reading; the watch is shown beside a paired strap reading but never
  averaged; explain it once in How PulseHRV works, not on the cards.
- `ui/common/SourceStamp.kt`, `strap/StrapPairs.companions/deleteTogether` (deleting a strap reading takes its watch
  reading too, said in the dialog; proposed, not separately confirmed by the owner).
- Night: `strap/StrapNights.kt`; strap night HRV and heart lead at 80% of the night captured; stages, time, score from the
  watch; "your normal" stays watch-with-watch until 14 strap nights. "Ready for exercise?" still judges the night by watch.
- Fixed on the way: paired watch readings were counted in the 3/7/30-day hour averages.
- Automated: phone unit tests (incl. `StrapLeadTest`), debug build, screenshots. On device: nothing yet.

## 2026-12-29 · Exercise on Today, one reading button, one watch reading screen (built; not yet tried on the devices)
- Owner agreed the mocks. Spec: `docs/superpowers/specs/2026-12-29-exercise-buttons-watch-design.md`.
- Today: report under the latest reading, "Ready for exercise?" hidden once exercised, "Updated:" line (`data/Received.kt`),
  re-read once a minute while in front. Polar data moved to Settings. "Measure HRV" switch on recent breathing cards.
- Watch: `WatchReading.kt` is the only HRV reading screen; the two-screen chooser and `WatchBreathingLines.kt` are gone.
  `startingSnapshot` shows it for up to 4 s before the service reports, so no old screen flashes (cause not confirmed).
- The watch's strap line only exists while the phone sends it, which today is during breathing.
- Automated: phone and watch unit tests, debug builds, screenshots. On device: nothing yet.

## 2026-12-28 · Countdown before the watch takes over from the strap (owner agreed the flow)
- Type: fix. He reported that a manual reading from the phone did not get through; the one-tap button waited silently for
  the strap for 10 s, and Back dropped the request. Now two 10 s countdowns (`ui/strap/StrapFallback.kt`), Start now,
  Cancel, Try again. Also fixed: the watch comparison request was cancelled when the strap connected first.
- His actual cause is not confirmed. Unverified on device: all of it.

## 2026-12-28 · Today tab by time of day (built; not yet tried on the phone)
- Owner approved mocks: see `docs/superpowers/specs/2026-12-28-today-tab-design.md`. Boxes open or fold by hour, the rest
  under "More"; 3/7/30-day averages at the same hour; weekday usual on Last 7 mornings; reading button uses what is connected.
- Removed with its behaviour: `TodayPlacesTest` (the question cards now live under More; rules tested in `TodayLayoutTest`).
- Reading rows no longer show source/signal in the table; both are in the opened reading.
- Owner then approved (B) the same layout for History's Day view, in this build; sleep report, workout report and heart
  graph kept. `DayCards.order` and its test removed (order is now fixed). Week/Month unchanged, to be mocked next.
- Unverified on device: everything here.

## 2026-12-28 — Today and History: hour averages, one small night graph, one-tap reading without strap
- Type: feat/fix. Owner's choices: averages graph all day; averages under every reading; Last night under the latest
  reading until 1 pm. `insights/HourAverages.kt`: ±2 h, per-day mean, 3/7/30 days need 2/4/15 days.
- Button bug: `startWatchNow` was cleared before waiting, which restarted the effect and dropped the request.
- Night graph: strap data only when 80% captured, else watch. Unverified on the device.

## 2026-12-28 — Night log: why the first strap night was patchy
- Type: feat. First night (27/28 Dec): 176 of 471 minutes had beats, about half the beats even in those; 3-min reading
  at 21:58 was complete. Cause unknown. `strap/NightLog.kt` now notes each 2-min break as Bluetooth, skin or silent,
  shown on the Polar data page. Check after his next night.

## 2026-12-28 — App crashed at 6 am (dataSync time limit), ending the night recording
- Type: fix. Evidence from his Pixel 8 (`dumpsys activity exit-info`, logcat): ForegroundServiceStartNotAllowedException
  "Time limit already exhausted ... dataSync" in `MobileSessionNotificationService` (also 25 Dec 7 am). Type is now
  `connectedDevice`. Night file of 22:00 exists (88 KB, saved 05:55); how complete it is not yet checked.

## 2026-12-27 — Strap and watch together (owner chose 1A 2A 3A 4A 5B)
- Type: feat. Combined result; `strap/ReadingSource.kt` filter (view only; strap still counts); strap recordings;
  `ui/common/NightGraph.kt`; 14-day night trial (`strap_night_until`); `StartReadingActivity` "Pulse Reading" icon,
  because third-party Gemini actions could not be confirmed (https://developer.android.com/develop/devices/assistant/overview).
  Nothing tried with a strap. His phone still showed an older build in the 9:21 pm screenshot.

## 2026-12-27 — Owner's first try: strap symbol missing, two reading choices, morning until 9
- Type: fix. Symbol was hidden until a strap was saved on the phone; now always shown with "Connect the strap".
  Measure button is one tap with or without a strap. Morning stand-in and strap "morning" switch end at 9 am.
  Not yet known whether the strap was ever saved on his phone.

## 2026-12-27 — All remaining agreed items (owner: nothing agreed to be left out)
- Type: feat. Strap status symbol; night recording (`strap/StrapNightService.kt`, USE_EXACT_ALARM: review before any
  Play release, Google limits it to alarm/calendar apps); Today order, sleep down after 1 pm; strap beside watch;
  `insights/ReadingContext.kt` notes incl. PDF; ECG (`strap/EcgLink.kt`, PMD service). Older audit: only ECG had never
  been built. On hold by owner, not built: pace suggestions/learning. Nothing tried with a strap or on a phone.

## 2026-12-27 — One-tap strap reading, Polar data page, one watch breathing screen
- Type: feat. Owner: single button, strap taken automatically; watch shows time, heart, both HRV lines.
  `strap/StrapBeats.kt` keeps every beat (phone only, not in backup). Phone sends `/pulse_strap_live` to the watch.
- Still to do from the agreed plan: night recording at 10 pm, Today's new order (sleep moves down after 1 pm), combined
  sleep/exercise cards. Watch part needs a PC install; nothing tried with a real strap.

## 2026-12-27 — Strap in breathing and exercise (owner: both during breathing, strap only for exercise)
- Type: feat. `strap/PracticeHeart.kt` (live), `strap/StrapExercise*.kt` (connectedDevice foreground service, own file,
  in the backup as `strapExercise`). `HealthConnectRepository.heartRate` overlays strap samples. Not tried on a device.

## 2026-12-27 — Polar H10, stage 1 (owner: strap preferred, watch simultaneous for comparison only)
- Type: feat. Design `docs/superpowers/specs/2026-12-27-polar-h10-design.md`. Standard BLE Heart Rate service, no SDK
  (`strap/`, `ui/strap/`). `MeasurementHistoryRepository.sessions` now leaves out watch readings ending within 90 s of a
  good strap one; `allSessions` has everything. Not tried with a strap. Next: breathing, ECG, exercise.

## 2026-12-27 — Crisp Today, large mudra, ratios, steps and charging gaps (owner's second video, he said yes)
- Type: feat + fix. PR #52 merged first with his OK.
- Display rule from him, for the whole app: no result yet means nothing is shown. "Learning 9 of 14" and similar texts are gone from the
  screens; the count of nights stays only in How PulseHRV works. Messages about something he can put right (no heart rate in a workout) stay.
- Today's order: morning questions on top until answered (5 AM to noon), then latest reading, exercise advice, ...; answered cards go last.
  Cards get another key in each place, or LazyColumn scrolls after the card that moved.
- Emoji for the morning feeling: his explicit wish, an exception to "no emoji as icons". Word kept beside it.
- Breathe, Recent showed an old card: data was right, LazyRow with keys keeps the old first card in view. Now scrolls to the start.
- Missing mudra: reopening a running practice passes no mudra list. The chosen one is now kept with `BreathingSession`. Likely his
  case, not proven. Alternate-nostril exercises always show Vishnu mudra.
- Charging / off wrist on the graph comes from the hourly skip log (`QuietTimes.kt`), so only the reason is known, not the exact minutes.
  Exact times need the watch to log changes (`PulseSensorService.updateChargingStateFromIntent`, `isOnBody`): next watch install.
- Steps and floors through Health Connect aggregates (`Movement.kt`), so phone and watch are not counted twice. Samsung's FAQ names steps
  as shared; floors are not named there. NOT yet confirmed on the phone. Walk = 500 steps in 10 min, from PMC6029645 (100 a minute).

## 2026-12-26 — Advice from the whole night, simpler Today and History, How PulseHRV works (owner's video, plan approved)
- Type: feat + fix, on the open PR #52 because it corrects that PR's morning card. Rules: docs/superpowers/specs/2026-12-26-day-advice-design.md.
- Why: the 7:03 "morning reading" that said Easy was taken before he woke at 7:38, and one reading at 8:03 then said Recovered.
- Advice: `insights/NightHrv.kt`, `ReadyCheck.kt`, `data/DayGuide.kt`. Old one-reading rule removed. 30-day range is his choice (guideline: 60).
- Heart rate missing at the start of a night or workout: both graphs began exactly on the hour. Health Connect finds a series record by its
  start, so the block already running was skipped. Now asked for from 3 hours earlier. Affects workouts and effort too. NOT yet confirmed on the phone.
- Sleep stages 44 min short: each piece was rounded down to whole minutes. Sums first, rounds once; stored nights are corrected when read.
  Time awake was short too, so shown sleep time and score will usually drop a little.
- The rules page takes its numbers from the constants. Changing a rule means changing `HowItWorks.CHANGED` and `WHAT`.
- He wanted old and new compared before the switch. His readings are not on GitHub, so the page does it on the phone
  ("Old way and new way on your days"). Match with his own ratings is not compared yet: too few ratings.
- An average of 3 can still be pulled by one very low reading. If that shows on his days, use the middle value instead.
- Sources: AIS HRV guidelines; PMC9731465; PMC8656666; PMC5447093; PMC4434546; PMC6538885.

## 2026-12-25 — Ready for exercise, effort score, workout effect, quick notes, what helps you (owner approved the drawings)
- Type: feat. Design and rules: docs/superpowers/specs/2026-12-25-ready-effort-notes-design.md. Reverses "record only, no
  advice yet" of the daily record: he asked for advice, from measured values and his notes.
- Effort: zone minutes x 1..5 (Edwards 1993, described in arxiv.org/abs/2503.14841). First-minute pulse drop: Cole 1999,
  pubmed.ncbi.nlm.nih.gov/10536127, measured from peak effort, so it is
  shown only when the watch session ends hard. His sessions end with stretching, so it will often say "already low".
- "Unwell" is stored for the day it is tapped; other notes from Today go to yesterday. Fell asleep late is never stored unless he
  corrects it. Camera readings are judged only against camera readings.
- Automated only (tests, build, pictures). Owner to check: card in the morning, effort against his own feeling, notes, and whether
  Samsung shares heart rate for the minute after a workout.

## 2026-12-26 — Breathing settings and build-up over days (owner picked 1A, 2 0.1 s, 3A, 4A, 5 8 s selectable, 6B)
- Type: feat. `pranayama/BuildUp.kt`, on `SavedSettings.build`. Holds are never lengthened; not offered for advanced,
  staged, growing-pause or fast (<3 s in-breath) practices. Breath count unchanged, so a session runs slightly longer.
  Changing level or seconds by hand starts the steps again. Needs a phone check.

## 2026-12-26 — Breathing-time readings show on Today (owner)
- Type: fix. He expects the newest auto reading on top even when taken during breathing. Shown as "During
  breathing", no verdict; saved as before; still left out of normal, averages, History figures and PDF.

## 2026-12-26 — Owner's first test of the new build
- Type: fix. Old 10:03 reading: newer ones were left out silently; the card now says why (`insights/NewerReading.kt`).
  Daily questions collapse to faces once answered (he asked for emoji). Breathing footnote: he wanted only "Slow" changed to "Controlled" (a data-built sentence was reverted).
- Was open then: breathing setup screen, "Change time" instead of the gear, settings out of "More
  settings", and building up over sessions (does not exist yet; `autoIncrease` in settings is the in-session slow-down).

## 2026-12-26 — Daily record for the owner's own data (1A, 2B record only, 3B own rating, 4B patterns after 8 weeks)
- Type: feat. `data/DailyLog.kt`, `ui/today/DayCheck.kt`; in the backup as `daily`. No advice from it: he chose
  to record first (about 4 weeks). Look for patterns about 8 weeks after he installs (late Feb 2027).
- Values are added when Today is opened; a day the app is not opened may miss resting heart and exercise minutes.
  `restingHr` is the night's lowest heart rate; `morningHrv` may be a later stand-in (before noon).

## 2026-12-25 — Best-pace test, heart rhythm score, monthly note (owner: 2C, 3A, 4 on hold, 5A)
- Type: feat. `PaceFit.kt` fits a breathing-timed wave to the watch's 2 s heart values. Test paces and method:
  resonance breathing, Lehrer & Gevirtz 2014 (PMC4104929). Watch values are smoothed, so a first estimate only.
- On hold by the owner: any pace suggestion or automatic change. Later: corrected breathing rate from beat timing
  (spec 2026-12-25-breathing-pace-learning-design.md; needs a watch install).
- Automated only; the test has not been run with a real watch.

## 2026-12-25 — Card for each automatic reading (owner asked during the sleep report build)
- Type: feat. `ReadingNotice.kt` (phone), `ReadingCard.kt` (watch). Silent channel, one card replaced each time,
  local-only so the watch does not also mirror the phone's. Phone now asks for the notification permission.
- Watch side not compiled here (no Samsung SDK); nothing tried on a device.

## 2026-12-25 — Sleep report from the owner's video (mock approved: 1A 2B 3A 4B 5A)
- Type: feat. Plan: docs/superpowers/plans/2026-12-25-sleep-report.md. Screens in `ui/sleep/`, maths in
  `insights/SleepScore|NightShape|SleepReport|MorningAdvice.kt`. Old night card, chart and details removed.
- Score is our own: Health Connect gives no Samsung sleep score. Normal sleep by age: NSF, PubMed 29073412.
- Not copied: stress/neutral split of the morning (needs steps). Tonight's bedtime still aims from 7 h 30 plus debt.
- Automated only; nothing tried on the phone.

## 2026-12-25 — Night graph follows the sleep; sleep listed once
- Type: fix, from the owner's screenshots. `NightWindow.of` was a fixed 10 PM-6 AM by design; now sleep start to end.
- History Day (All) listed the night in the day list and again in the Sleep card; the list now skips that one night
  (naps and the HRV filter still list it). Sleep shading on the heart graphs stays.

## 2026-12-25 — Watch face state word and HRV; two review faults
- Type: feat + fix. From `feat/watch-face-slots` (12 Dec) only State and HRV complications, Energy's state shape and
  `WatchState.step`; blood oxygen and its health permissions left out (owner's choice).
- A breathing-time reading has no verdict on its page or PDF (no ring or Energy legend; table says "Not judged").
  Back leaves Select mode.
- Watch not built here; CI builds and tests it. Not on the watch until installed from the PC (owner: later).
- Owner: Fitify speed-up and car-reading check on the PC, still open.

## 2026-12-24 — History leaves breathing-time readings out; owner's choices
- Type: fix. History numbers, graphs, PDFs and the weekly summary now leave out readings taken during a practice; they
  stay listed as "During breathing" and can be opened and deleted.
- Owner's table answers: keep the PDF branding; watch install later; drop the 3D mudra drawings for now; Fitify speed-up
  and car-reading check in a PC session (still open); no extra hold warning on setup; check 9-14 Dec work.
- That check: only `feat/watch-face-slots` (12 Dec: state word, HRV, blood oxygen complications) never reached main;
  no PR was opened. Not brought in: asks for new health permissions and conflicts in 7 files. Owner to decide.
  The other old branches are merged, superseded or only hold built APKs.
- Left from review: a breathing reading's own page still shows a verdict; the day PDF button works on an empty day.

## 2026-12-24 — PulseHRV branding on the PDF reports
- Type: ui. The app icon and name on every report heading (reading, day, period, night, workout). Owner asked for it in
  the build. The 22 Dec sample lived only on the PC (app/build/samples), so this is redrawn from the current icon;
  owner to confirm or ask for changes. Checked by picture; no separate UI review.

## 2026-12-24 — Review fixes and merge of the day's work
- Type: fix + build. Selection survives a new reading; a call in the closing rest no longer repeats a breath; mudra name 16 sp.
- CI: an exact Java patch version failed to resolve (HTTP 403), so phone and release jobs use "17" from the runner. The
  bundle is still built twice and compared; the patch version is no longer pinned (docs/RELEASE.md).
- Left from review: screen readers do not announce ticks on selection rows; Back does not leave select mode.
- Owner asked for everything agreed to be merged and, when asking his consent, a table to choose or write in.

## 2026-12-24 — Call pause, long-hold caution, select and delete on Today, mudra name
- Type: feat. A call (AudioManager mode IN_CALL or IN_COMMUNICATION, no permission) pauses; after it, 3 s count, then the
  in-breath of the same breath. A manual pause stays. Needs checking on the phone, including WhatsApp calls.
- Holds over 12 s flash a caution (under 1 Hz) for as long as they last; "Get slower" may now grow a hold to 15 s (was 10).
  Owner asked; long holds are not for high blood pressure or heart trouble (told).
- Today's readings and History's night readings can be selected and deleted (History's dialog reused).
- Mudra picture: border removed, name under it (owner).

## 2026-12-24 — Brought in the 23 Dec leftovers that never reached main
- Type: fix. Cherry-picked a786eee (mudra top-left while breathing, graph numbers, workout exercise timing, Fitify message);
  graph numbers ported into ui/insight/NightChart.kt. Mudra enlarged from 56 to 92 dp: the fine lines were unreadable.
- Missed earlier because "all agreed corrections" was not checked against unmerged session branches. Check them.
- Verified: 455 phone tests, debug builds, screens checked by eye (no separate UI review this time). Owner to check on the phone.

## 2026-12-24 — Breathing setup Card A, one timing everywhere, "Get slower as you go" (cloud session)
- Type: feat. Design: docs/superpowers/specs/2026-12-24-breathing-setup-design.md. Every change saves at once; naming box and
  Advanced tab removed (named versions kept). PracticeStats.configFor feeds every screen. Recent from the start of breathing;
  Today's breathing lists running and stopped-early sessions.
- "Get slower" (+5% each 5 breaths, max 20%, holds to 10 s) replaces the across-session "Increase slowly"; a stored "on" carries over.
  Figures are a judgement call; the search found no published in-session protocol.
- Verified: 446 phone tests, phone and watch-face debug builds, drawn screens, ui-reviewer findings fixed. Owner to check on the phone.
- Follow-up (older): choosing "Deep" can take a long hold past 10 s without the warning.

## 2026-12-24 — One safety rule for every breathing suggestion (cloud session)
- Type: fix. Today's low-reading card and both notifications now use ForYouNow (blood pressure and no-hold rules). Card treats its reading
  as low however old; the daily reminder offers no-hold only when blood pressure is not loaded (memory only, so a cold alarm has none).
- Verified: 440 phone tests, phone and watch-face debug builds; watch not built (no Samsung SDK here). ui-reviewer findings fixed. Not tried on the phone.
- Downloads: the first runs after DEBUG_KEYSTORE_B64 was set failed ("base64: invalid input"); run 51625708033 (7143938) built and signed with the saved key. Owner installed it on the phone on 24 Dec: "working ok" (individual features not reported).
- Cloud build: Java 25 from apt, proxy truststore /root/.ccr/java-truststore.p12, Maven Central through maven-central.storage-download.googleapis.com (429).

## 2026-12-24 — Stages 2 and 3: suggestions, watch home, introduction, blood pressure
- Type: feat. ForYouNow (pure, tested); watch home two buttons, last 20 readings kept on the watch; phone "Off" for auto readings;
  four intro cards; BloodPressureRecord read (memory only, high = 140/90 within 7 days).
- Watch "pause phone syncing" button removed as agreed; a pause saved by an older watch version is cleared.
- After UI review: care/low-reading picks are no-hold only. Open: before_sleep (10.5 s hold) lacks hasLongHold, so the older
  PranayamaRecommender (Today card, notification) can still offer it when stressed;
  Morning Wake-Up says it has long holds. Phone re-sends the reading schedule on every open (watch has no switch now).
  Auto "Off" keeps the alarm ticking for the morning reading only; boot re-arms the battery reminder even when Off.
- Owner to check: morning reading with automatic readings Off; the watch "Phone not connected" note.
- Verified: phone and watch unit tests, debug builds, drawn screens. Owner to check on the devices.

## 2026-12-24 — One night chart for Today and History
- Type: ui. ui/insight/NightChart.kt is drawn by both; both use the 10 PM-6 AM window (NightWindow) and the same night summary.
- Verified: 429 phone tests, debug build, screenshot of Today. Owner to check the slider on the phone.

## 2026-12-24 — Mudra row scrolls; breathing line starts level
- Type: fix. The wave path had no vertex at t=0, so it slanted from the left edge to the first peak (lineCorners).
- Verified: 429 phone tests, debug build. Owner to check the start and the row on the phone.

## 2026-12-24 — Stage 1: night graph, breathing on Today, closed workout blocks
- Type: feat. Design: docs/superpowers/specs/2026-12-24-today-breathe-watch-design.md (stages 2 and 3 pending).
- Readings taken during a practice are left out of Today's HRV and baseline (PracticeReadings); History unchanged.
- Verified: phone tests, debug build, screenshots. Owner to check on the phone.
## 2026-12-23 — Agreed leftovers: hand picture, numbers on graphs, exercise timing, Fitify message
- Type: ui + fix. On session branch `claude/affectionate-faraday-5sjbsq` (no version bump, no merge, so a PC session can keep working on main).
- Hand picture (mudra) now turns ±30° and stays small top-left on the live practice screen; tap opens how to hold it (drawing 5).
- Numbers on graph points (drawing 4): pure rule `insights/GraphNumbers` (every point up to 14, else highest and lowest; unit-tested) used by History dot charts, Today day chart, heart-rate graphs (highest/lowest of the part on screen) and the night chart.
- Exercise bands fill the watch's recorded session (Health Connect start/end) when one overlaps the Fitify workout by half or more; rep sets count 3 s a rep + 20 s rest (`HeartTimeline.sessionFor`, unit-tested). Issue #39 point 3.
- Fitify import says "Everything is in" only when no week failed; otherwise "Those weeks are tried again next time" (the resume point stops at a failed week, so that is true).
- Verified: 432 phone tests, phone and watch-face debug builds, screenshots, ui-reviewer (kept the turning hand: owner-approved drawing). Watch not built here (no Samsung SDK). Not yet seen on the phone.
- Not done here (needs the phone via a PC session): Fitify speed-ups from real run logs; car-reading artifact check.

## 2026-12-23 — Issues 33, 34, 35
- Type: fix. Live tips never name a breath step; countdown has a solid backing; month bars and dates are separate rows.
- Verified: 423 phone tests, phone and watch-face debug builds, screenshots. Owner to check on the phone.
- Follow-up: issues 36, 37, 39, 40 are layout suggestions awaiting the owner; 38 is largely done.

## 2026-12-23 — Review fixes before merge
- Type: fix. Sleep report keeps its own scroll; watch reading shows "Weak signal" during a practice and keeps Breathe clear of Stop.
- Verified: 420 phone and 56 watch tests, all debug builds. Lint (not run by CI) still reports 4 MissingPermission errors in notification calls and 1 watch-face manifest error. Owner merged on request; on-device checks still open for watch Pause/Resume, the new watch breathing screen, the end-of-practice screen and History Day.

## 2026-12-23 — History Day: week row, one night card (owner-approved drawing)
- Type: ui. Month grid became a 7-day row with arrows and "Pick date"; today's heart graph ends at now; recent and night readings closed; "Heart rate yesterday"; night heart rate, HRV and stages in one chart (`NightHeartCard`). Tests and pictures checked; not yet seen on the phone.

## 2026-12-23 — Back from the sleep report returns to Day
- Type: fix. The report opened from the Day sleep card had no way back, so phone Back left History. Added Back handling and a "Back to the day" line.

## 2026-12-23 — Today workout card without body figure
- Type: ui. Owner: body figure and "Worked most" only after opening the report. History keeps them behind "Read more".

## 2026-12-23 — No HRV prompt when HRV was already taken
- Type: fix. `PracticeEffects.hrvTaken` (HRV on, curve saved, or a reading alongside) hides "Did it help?" and "Check my HRV now". Unit-tested; not yet seen on the phone.

## 2026-12-23 — Watch breathing screen matches the phone
- Type: ui. Owner picked drawing A plus a progress ring. The phone now sends line shape and total time (`WatchBreath`, unit-tested). Pictures checked; not yet seen in a live practice on the watch.

## 2026-12-23 — Watch-face marker for practices without HRV
- Type: fix. The marker came only from the heart-rate service, which runs with HRV on. `PracticeMarker` (WatchExtras) now shows one for any practice. Owner confirmed on the watch that the marker shows.

## 2026-12-23 — Watch Pause/Stop and low-battery warning never reached the phone
- Type: fix. `MobileWearableListenerService` handled `/pulse_practice_pause`, `/pulse_practice_stop` and `/pulse_battery_low`, but the manifest listed none, so Android dropped them silently. Registered, with `WatchMessagePathsTest` to keep code and manifest in step.
- With "Also measure HRV" off, the watch now shows the practice with Pause (before: only Home). No watch-face heart in that case.
- Automated: 418 phone, 56 watch tests, 0 failed. Installed on both; Pause, Stop, the HRV-off screen and the battery warning are not yet tried on the devices.
## 2026-12-23 — Breathing with live HRV checked on both devices; watch marker fix
- Type: fix + device check. Seen on Pixel 8 and Watch with one practice: live curve and HRV, watch HRV and breathing screens, watch-face marker, saved summary with the curve.
- Fixed: the marker reopened the last picked screen, because `LiveHeartService`'s tap intent had no single-top flag. Rebuilt and installed on the watch after the practice; the fix itself is not yet seen on the watch.
- Not checked: reading and practice running together, sensor hand-over, battery.
## 2026-12-23 — History rebuilt from the approved drawings
- Type: ui. Day/Week/Month only; Sleep is in the drop-down (Night tab and "Blood pressure (later)" gone). Day cards follow the hour (`insights/DayCards.kt`), HRV is one card, practices sit side by side, Tabata counts as back-to-back sets.
- Automated: phone tests and debug build pass; ui-reviewer run, its bar, count, wording and card-state findings fixed.
- On device (Pixel 8): Day, Week, Month, Sleep, Exercise, Breathing and the report seen with real data, no crash lines. Tabata order in the graph is proven by a unit test only. Watch: build installed, home screen seen; no practice run, so its breathing screens and watch-face marker are unchecked.
- Left from review: calendar date targets are under 48 dp; ring meaning is by colour only; exercise totals may wrap at large font.
- Not committed or pushed.
## 2026-12-23 — Breathing: new practice page and settings, mudra after Start, live HRV, watch screens
- Type: feat. Owner chose setup B and watch screen A from drawings; watch-face marker with two parts (Reading, Breathing).
- Live HRV is RMSSD of the last minute, saved in `PracticeRecord.hrvLine` only (never in readings, baseline or trends). Watch: `LiveHeartService` uses its own Samsung beat tracker, and lets go when a reading starts (`LiveHrv`); the phase word comes from the phone (`/pulse_practice_phase`).
- Evidence for one-minute RMSSD at the wrist is weak (smartphone PPG agrees with 5 min: https://mhealth.jmir.org/2020/7/e18761/PDF); paced breathing raises it, so the screen says it is not resting HRV.
- Automated: 411 phone and 56 watch tests, 0 failed; both debug builds; ui-reviewer's 8 findings fixed. On device: not yet checked (HRV values, sensor hand-over, watch-face marker, battery).
## 2026-12-22 — Heart cards, History drop-down and Fitify run log uploaded to GitHub
- Type: chore
- Verified (automated): 453 phone and watch tests, 0 failed; phone, watch and watch face debug builds. ui-reviewer on Fitify card, weight/height note and breathing screen: no must-fix. On device: nothing new checked.
- Follow-ups from that review: "Everything is in" shows even when weeks failed; Import dialog has no Cancel; weight/height note wording and permission check; pacer shows "..." with no watch.
- PR: not opened for this branch; open PR 31 is already contained in it.

## 2026-12-22 — The four agreed heart cards built (Day, Sleep, Workout, Breathing)
- Owner's video showed the old graphs: the drawings had been approved in their mind, not built. One shared `ui/common/HeartCard.kt` (fixed bpm scale, sideways graph, one slider in step with it, legend, totals) replaces `HeartGraph.kt`.
- Sleep keeps stage times now (`Sleep.timeline`); nights stored earlier draw in one colour. Practices keep `hrLine` (newest 100); older ones fall back to Health Connect samples.
- ui-reviewer findings fixed (light-theme contrast, text overlap, zone word and minutes, "Awake" without data, drag on graphs that fit). Left: in/out-breath colours look alike (kept as drawn), TalkBack detail, long-workout name width.
- Automated: 405 tests, 0 failed, debug build OK. On-device: installed 23 Dec 11:52 and opens without a crash; the cards themselves are not yet checked by the owner.
- 23 Dec: owner asked for live RMSSD during breathing, a new practice page and setup, mudra after Start, and watch screens. Drawn on the design canvas ("Breathing changes, 23 Dec"); nothing built until chosen.

## 2026-12-22 — Weight/height permission dead end; breathing line stops with the last set
- Type: fix
- Owner's video: "Allow weight and height" stayed after allowing, and tapping did nothing. Added `READ_HEALTH_DATA_HISTORY` (Health Connect hides data older than 30 days before first grant) and `bodyAllowed`, which swaps the button for a note when all is allowed. Whether Samsung Health shares weight and height at all is unknown.
- `BreathWave` no longer draws the flat tail past the last phase.
- Verified (automated): 401 phone tests, debug build, breath picture looked at; the profile card was not pictured; no ui-reviewer run. On device: installed 18:52 (with the rounds change), app opens without a crash; the owner has not yet tried the fixes.
- PR: none yet | PDF branding: sample picture only (`app/build/samples/`), waiting for approval.

## 2026-12-22 — History drop-down, day heart rate with HRV, exercise bands on workout heart rate
- Type: feat
- What changed: `HeartTimeline`, `HistoryActivity` (pure, unit-tested), `HeartGraph` shared by `DayHeartCard` and `WorkoutHeartGraph`, `HistoryActivityViews`; `HealthConnectRepository.heartRate` now reads every page.
- Why: owner approved drawings 3, 6 and 7 on the design canvas.
- Exercise times are estimated (sets fill the workout's length; 3 s a rep): Fitify gives only start and length.
- Verified (automated): 399 phone tests and debug build; screen pictures looked at; ui-reviewer findings fixed (all three pictures looked at again). On device: installed 16:13, new screens not yet checked by the owner.
- Same day: owner does sets as rounds (every exercise once, then again), so `HeartTimeline.exercises` now repeats bands round by round (single-set exercises such as warm-up stay in place). 400 tests, debug build, workout picture looked at. This change is not installed yet (phone not connected); no ui-reviewer run for it.
- PR: none yet | Follow-ups: check how dense Samsung's heart rate is on the phone; drawings 4 (numbers on graphs) and 5 (mudra) still to approve.

## 2026-12-22 — Fitify long import: run log and progress line (point 1), installed on the phone 15:07, not yet tried
- Type: feat
- What changed: `FitifyRuns` (new: `fitify_runs.json`, newest 30 runs, written at start and after each week), importer counts weeks, service records why a run ended, Fitify card shows the progress line and past runs. One-line fix in `ApprovedScreensTest.n_workout_pdf` (made no folder on a fresh checkout).
- Why: after ~5-6 h on 21 Dec the owner could not tell what had been read.
- Read off the phone 22 Dec: the history read has gaps and an unexplained older block; no log of why it stopped.
- Verified (automated): 387 phone and 48 watch tests, phone, watch and watch face debug builds; card picture looked at. Self-reviewed only (no ui-reviewer run). On device: nothing yet. Open-PR check failed (api.github.com unreachable).
- PR: none yet | Follow-ups: owner to install and run the 5-minute test; look into the 2025 block; points 3-6 drawings; car readings.

## 2026-12-21 — 1.3.2: research only where studied; new workout PDF
- Owner: remove "research" where no paper exists; PDF clearer, with muscle figure and exercise symbols.
- `ExerciseInfo.studiedItself`: evidence not NONE, references listed, and the text does not say this exact exercise was not studied. 16 of 27 keep the section.
- `WorkoutPdf.draw()` split from `make()` so the page can be drawn to a picture in tests (Robolectric cannot open PdfDocument). Body parts shared from BodyMap. `ExerciseKind.of(name)` picks a symbol by words in the name (unit test).
- VO2 max (owner chose C): `Vo2Max.pick(measured, estimate)`. Measured = newest Vo2MaxRecord in Health Connect (READ_VO2_MAX added). Note: a CareClinic help page says Samsung keeps VO2 max out of Health Connect, so the estimate is likely what shows. Estimate = Uth 2004, 15.3 × HRmax/HRrest, HRmax Tanaka; HRrest = middle of clean morning readings' average pulse, 30 days, at least 3. Unit tests in Vo2MaxTest.

## 2026-12-27 — #53 combined (owner: "merge all agreed"); auto readings reported not working
- Type: merge + open bug. Auto readings run on the watch; the phone's receive path is unchanged since the strap work
  apart from skipping the notice and Health Connect for strap-comparison readings. Owner: none all night, no "missed" log, manual works,
  so the watch alarm likely stopped (or auto is Off). Unconfirmed. `data/WatchSchedule.kt` restarts it after 3 h silence
  by sending a changed schedule. Confirm with a PC on the watch (`adb shell dumpsys alarm`).

## 2026-12-27 — Restored #52, removed by mistake by #54
- Type: fix. #54's branch had merged `origin/main` with `-s ours` while main held #52 (another session's work), so the
  squash merge undid it. #52 re-applied by cherry-pick. **Never use `-s ours` without first checking that
  `git diff <branch> origin/main` holds nothing but this branch's own already-squashed work.**

## 2026-12-21 — 1.3.1: automatic readings came out empty; the watch was woken every 16 s
- Type: fix
- Found on the watch (log read by a read-only .bat): the hourly alarm did fire (6 pm), but Samsung's beats were 0 for the whole
  reading and our beat finder's 203 beats were judged not usable, so it saved 0 ms and showed as "not taken". The phone's
  connection watchdog sent /pulse_command_connect every ~16 s all day (since the first commit), restarting the watch service
  ~225 times an hour; a start arriving while it was closing stopped the app (ForegroundServiceDidNotStartInTime, 1:31 pm).
- What changed: phone pings at most every 10 min (`shouldPingWatch`); watch calls startForeground on every start; when
  Samsung's beats are under 100 and ours are 100+, ours are used; the hourly timer and battery check are set again after
  an app update (MY_PACKAGE_REPLACED).
- Also: workout card on Today/History = option B (owner, 21 Dec 6:56 pm): totals with symbols, time bar, body + top 3 muscles.
- Verified: 369 phone tests, watch tests and build against stand-ins. On device: not yet; whether Samsung's beats return is unknown.

---

## 2026-12-21 — 1.3.0: the agreed list (24 items) plus the owner's 7 additions, not yet on the devices
- Type: feat
- What changed: phone: `TodaySummary` (latest on top, morning stand-in, not-taken list, after-workout), `TodayParts`, workout report (`workout/WorkoutDay`, `ui/workout/*`, HC heart rate),
  Breathe (`PracticeStats`, Recent, `GetReady`, new `LivePractice`, `SetupBreath`: levels/Advanced parts/sets/ramp; `BreathTimeline` parts, `Ramp`, `addSet`), `PracticeEndFeedback`,
  `data/AppSetup` (first start, watch model, workout apps, battery), Settings pages (`SetupPages`), `FirstStart`, History pager + `HistoryCalendar`/`DayStory`, water fill, `Haptics`, 5 water sounds.
  Watch: `WatchExtras` (battery check at the set time, taps, practice mirror), `WatchBoth` (reading + practice chooser), ongoing status shows both.
  Mudra pictures: transparent, lines only (owner, 21 Dec), slow turn (owner chose B).
- Decisions: other workout apps only through Health Connect (Play policy limits screen reading; per-app readers break when an app changes); unsupported watches = camera only (owner's rule).
  History opens at Day so a swipe right returns to Breathe. Old saved "Advanced" level opens as Deep.
- Verified: 366 phone tests (new: sets/parts/ramp, Today summary, workout day, screens); `:wear` compiled against local Samsung stand-ins. Nothing run on phone or watch yet.
- PR: none yet (branch claude/today-redesign) | Follow-ups: device check of everything; the Fitify 5-minute test is still waiting.

---

## 2026-12-20 — Whole Fitify record since 2023 (1.2.2), not yet tried on the phone
- Type: feat
- What changed: `FitifyHistoryImporter` (new) walks Fitify's Stats chart back week by week (`olderWeek` = a drawn swipe) and reads each exercise's whole
  history once, so older workouts need no further visit; progress in `fitify_histories.json`. Shared steps moved to `FitifyWalk`. `MuscleReader` reads Fitify's
  body picture (screenshot API, Android 11+; picture not kept). The history parser now accepts names such as "Total Body". Service: gestures + screenshot.
- Why: owner wants every workout since 2023; Fitify has no export that we found.
- Verified: unit tests against a pretend year (break and resume, chart that jumps back, failed week, start of the record); muscles match two real pictures.
- Check on device: the 5-minute test first. Unknown: the chart's title for older weeks, whether the chart jumps back after Back, speed.
- PR: none yet (branch claude/today-redesign) | Follow-ups: rest of 1.3.0 waits for the owner's "build".

---

## 2026-12-19 — Mudra pictures on white for the light theme (1.2.1)
- Type: ui
- What changed: owner's 31 white pictures in `res/drawable-nodpi`, the black ones moved to `res/drawable-night-nodpi`; `HealthColors.mudraCard` / `mudraRing`.
- Verified: each white picture matches its black one in place (so the fingertip rings fit); screenshots in both themes.
  1.2.0 on device: installed on phone and watch, sleep block, five readings, mudra swipe seen. Open: Fitify import, live heart rate.
- PR: none yet (branch claude/today-redesign).

---

## 2026-12-19 — 1.2.0: swipe, Back keeps the place, last night on Today, Fitify back and fixed, heart-rate-only
- Type: feat + fix
- What changed: tabs in a `HorizontalPager` and saved places (`MainScreen`, `PranayamaPages`, Settings); Today: 5 readings then "Show more",
  `LastNight` block; Breathe: a group shows only its own exercises, `MudraInfoScreen` swipes; setup kept on leaving (`rememberIfChanged`);
  `SleepStore` + `fitify` + `sleep` in the backup; `fitify/` restored from the owner's PC (branch feat/fitify-import there, never pushed) and fixed;
  `LiveHeart` (phone) + `LiveHeartService` (watch): heart rate only, nothing saved.
- Why: Sanjay's list of 19 Dec. "show heart rate" had started and saved a 3-minute reading in the middle of slow breathing.
- Fitify root cause: the exercise's own page shows its name under the same view id as the list, so `backTo` ended before the list was back and the
  workout stopped early (2 of 7, 1 of 4). Reproduced in `FitifyImporterTest` with a slow Back. Cut-short workouts are read again, up to 3 times.
- Lesson: 1.1.0 replaced an installed app that held unpushed work. Before installing over the owner's app, compare it with the branch (manifest, packages).
- Verified: phone unit tests and screenshots, `WalkThroughTest` (the whole app: swipes, Back). `:wear` tests against local stand-ins for the Samsung classes.
- Follow-ups: on device: Fitify import, heart rate during a practice, sleep block.

---

## 2026-12-19 — "Watch not connected" after opening the app, fixed (1.1.2)
- Type: fix
- What changed: `TelemetryRepository` looks up the connected watch at start and every 12 s while not connected (look only, no message to the watch);
  before, `lastPacketTimeMs == 0` meant it never looked. `WeekChart` on Today puts the number under the dot at a dip.
- Why: the owner's phone showed it 16 s after 1.1.1 was installed, with the watch connected minutes before.
- Verified: unit tests; 1.1.1 on device: installed, Month dates correct. 1.1.2 needs the phone check.

---

## 2026-12-19 — 1.1.0 installed on the Pixel 8 and the watch; small display fixes (1.1.1)
- Type: fix
- What changed: `HistoryCharts` (dates on two lines, numbers under dips), `HistoryPeriod.headline` ("Both weeks"), `NightInsight` wording,
  `ReadingDetailDialog` (an unclear reading gets no recovery / stress / balance words or Energy).
  `MeasureState.askedHere`: the measuring screen opens only for a reading asked for on the phone (an hourly one covered Today at 5:01 PM).
- Why: seen in the owner's phone pictures of 1.1.0, at his larger text size.
- Verified: phone unit tests and screenshots for 1.1.1. On device, 1.1.0: updated in place with the owner's debug key on phone and watch (SM-L310);
  owner confirms old readings, Google Drive sign-in, music, voice, a watch-started 3-minute reading and its result on the phone; no phone crash logged.
- Open: silent night (overnight), 1.1.1 not on the devices yet.

---

## 2026-12-19 — Full approved redesign: Reading, Measuring, History, Breathe, Settings, silent night (steps 2 to 7)
- Type: feat + ui
- What changed: phone `ui/reading/` (one page, ⋮ menu, Advanced), `ui/main/MeasuringScreen`, `ui/insight/` (Day, Week, Month, Night;
  `insights/HistoryPeriod` is the pure part), `ui/pranayama/` (Breathe, setup, live wave, exercises, mudras), `ui/settings/SettingsList`,
  `ui/common/Rows` + `AppIcons` (shared look), `BreathingMusic` (4 pieces, ocean waves default), Sudarshan Kriya in the catalogue.
  Watch: `SilentNight` (no end vibration 22:00 to 06:00 for automatic readings, `/set_silent_night`), morning reading 3 minutes. Version 1.1.0 (2).
- Why: the 18 screens Sanjay approved on 2026-12-18.
- Decisions: practice length keeps 1 to 30 min; Month = 4 weekly points; the 90-day view and the 0 to 100 summary scores are gone;
  the "who starts automatic readings" setting is gone because nothing read it; live tips never say nose or mouth;
  mudra pages show no research; Kriya and advanced practices are never suggested by the app; silent night also holds back the phone's suggestion.
- Verified: phone unit tests and light / dark / large-text pictures of every screen, compared with the approved ones; debug phone APK builds.
  `:wear` compiled and its tests passed against local stand-ins for the Samsung classes, NOT the real AAR. Nothing run on a phone or watch yet.
- Follow-ups: build phone + watch on the machine that has the Samsung AAR and the present signing key, install both, check over adb.

---

## 2026-12-18 — New Today screen and one rule for every verdict (redesign steps 1 and 3)
- Type: feat + ui
- What changed: `PersonalNormal` (morning / daytime / night ranges, last 30 days), `ReadingInsights.state` (the only rule,
  4 words), `insights/TodaySummary` + `NightSummary` (pure), `ui/today/`, `ui/main/FloatingNav`, `NextStepStore`, palette tokens.
  Removed `ui/feed/`, `BottomNav`, `PranayamaFeedCard`, the 0–100 morning readiness word. Built on top of PR #31's branch.
- Why: Devasy's design review; Sanjay accepted the changes and approved the screens on 2026-12-18.
- Decisions: Strained = RMSSD at or under 75 % of the range's bottom, or below range with stress 65+; Busy = below range or stress 65+;
  Recovered = above range; else Balanced. The next step shows only for today's latest clean reading when below range.
- Verified: unit tests, light / dark / large-text screenshots, debug APK build. Not run on a phone or watch yet. `:wear` not changed and not built.
- Follow-ups: phone check, then Reading page, Breathe, History, Settings, music, Sudarshan Kriya.

---

## 2026-12-17 — Breathing guide runs with screen off, speaks, shows on the watch
- Type: feat
- What changed: BreathingService (mediaPlayback foreground service, TTS, tones, wake lock, phone + bridged watch notification), AmbientSound, BreathingNotices (low-reading suggestion, daily reminder, Health Connect MindfulnessSessionRecord), pacer tips/dimming, setup guide/favourite/my versions/advanced consent.
- Why: Sanjay's stage-3 list: nothing left out.
- Verified: 15 pure tests pass locally; CI builds. Screen-off, voice, watch notification, reminder and HC minutes need the devices.
- Sources: Android docs on foreground service types (mediaPlayback), Wear "bridged notifications" (ongoing ones are not bridged), Health Connect mindfulness (experimental API, opt-in).
- PR: #31 | Follow-ups: device test, then Sanjay's OK to merge.

---

## 2026-12-22 — CI: signed downloads and a repeatable Play bundle
- Type: chore
- What changed: `build-apk.yml` (owner debug key from a secret, new `release` job that builds twice and compares), signing and `dependenciesInfo` in `app/build.gradle.kts`, `docs/RELEASE.md`.
- Why: owner wants to download builds from GitHub and is heading to Play closed testing. They allowed two open PRs this once.
- Verified (automated): two clean local release builds gave identical APK and AAB; phone tests and debug build pass. CI run and on-device install not yet checked; secrets not added yet.
- Sources: <https://f-droid.org/docs/Reproducible_Builds/>, <https://developer.android.com/google/play/requirements/target-sdk>
- PR: see GitHub | Follow-ups: target SDK 36; Samsung partnership; backup/restore check before a Play install.

## 2026-12-16 — Pranayama & Mudra: 24 breathing practices, 30 mudras, guided breath line
- Type: feat
- What changed: pure `pranayama/` (models, `PranayamaCatalog` 24, `MudraCatalog` 30, `BreathTimeline` ratio-lock /
  cycles⇄duration / L1–L4 / warm-up ramp / +0.5 s per 3 completions, `PranayamaRecommender`, `RecommendInput`),
  `PracticeStore` (prefs JSON, no Room migration). UI `ui/pranayama/`: Feed card, browse (context chips), setup,
  live pacer (`VLineGroovePacerCanvas`), summary → "Check post-practice HRV" starts the watch reading tagged `pranayam`.
- Decisions vs the Gemini spec: uses the app's 30-day "your normal" (not a new 14-day baseline); high stress = stress ≥ 65 %
  (same as the reading card's "High"); "near bedtime" = from 19:00 (assumed 22:00 bedtime, no bedtime setting yet);
  Bright Morning's stated stage times add up to 7m24s (2 × 222 s), not 10m13s — kept the stage times; 3-Speed split
  20/20/40 cycles; dropped "Estimated RMSSD boost +12 %" (invented number) and emoji icons; mudra drawings are simple schematics.
- Verified: `PranayamaTest` (10) passes with standalone kotlinc; app compile + screenshots via CI.
  On device: owner runs a session, feels buzz on phase change, takes the post-practice reading.

## 2026-12-16 — App icon: owner's textured square HRV heart (phone + watch)
- Type: ui
- What changed: all launcher PNGs in `:app`/`:wear` from `docs/brand/hrv-icon-source.png` (owner's
  2026-12-16 Gemini image made full-bleed square, label removed; 1024 px = visible 72 dp, navy
  #1A233A fill outside). Watch no longer uses the cut-out heart; same square, masked round.
- Why: owner chose today's icon over the one merged in #25.
- Verified: CI; owner checks on phone + watch.

## 2026-12-16 — Gemini follow-ups: pillars, night extras, interactive charts, HRV Lab, spectrum
- Type: feat
- What changed: reading card 3 pillars (Recovery/Stress/Balance) with 7-reading sparklines; Night Insight adds overnight HR
  vs normal + early/late dip, 7-night dot grid (length/schedule/recovery/stability), wake-ups (Health Connect stage order),
  sleep debt (target 7h30 default) and tonight's bedtime window; Feed "This morning" readiness card (until 2 PM);
  `ui/charts/ChartScrub.kt` tap/slide readout + haptic + Y grid on Trends, tachogram (time axis), HRV Lab
  (`insights/HrvGeometry.kt`: 50 ms histogram, Poincaré SD1/SD2) and spectrum card (reuses `HrvSpectrum`, new `curve()`);
  Trends "Compare with" second metric; reading PDF adds SD1/SD2.
- Decisions: kept 30-day middle-half "your normal" (not Gemini's 14-day mean±1SD); 50 ms histogram bins (match AMo50/SI,
  not 20 ms); no Night Score %, no Health/Focus; no bedtime countdown; no second spectrum calculator; LF/HF explained as a
  rough hint; breathing overlay skipped (daily breathing not in trends data yet); LF/HF ms² not in PDF (not stored).
- Verified: CI unit tests (InsightsMathTest, HrvGeometryTest). Device: owner checks charts by touch and Night with real data.

## 2026-12-16 — Welltory-style additions: Energy on card, HRV score, rest/alert, Night Insight + PDF
- Type: feat
- What changed: reading card line adds Energy; Advanced measures add HRV score (ln RMSSD on 0–100),
  rest vs alert split and "x of 5 measures in your normal" (pure `insights/ReadingScores.kt`).
  Data Insight → Night now shows `NightInsightSection` (verdict, asleep/night HRV/lowest HR, HRV-through-the-night
  chart vs normal night, Samsung sleep stages, rest/alert bar, last 7 nights) from `insights/NightInsight.kt`,
  plus a one-page Night PDF (`NightPdfReport.kt`; PdfReportGenerator helpers made internal, not grown).
- Why: owner compared with Welltory (videos 16 Dec). Decision: no Health/Focus/sleep "%" scores — Welltory's formulas
  are unpublished, so we would be inventing numbers. Rest/alert uses Kubios' PNS/SNS idea but against the user's own
  normal (population norm tables not verified). Night uses existing auto readings + Health Connect sleep: no extra battery.
- Verified: local Gradle cannot run here (JDK 25 toolchain download blocked, no Android SDK); CI runs unit tests
  (`InsightsMathTest`) and screenshots. On device: owner opens Data Insight → Night and taps the PDF icon.
- Sources: Kubios HRV user guide (PNS/SNS index); Elite HRV / M. Altini ln(RMSSD) 0–100 scale.
## 2026-12-16 — Camera reading (fingertip on phone camera + flash), paired with the watch
- Type: feat
- What changed: `:app` `camera/CameraPulse.kt` (pure: finger-on-lens check from frame Y/V means, red level,
  faint-pulse check, builds the reading), `ui/camera/` (CameraX ImageAnalysis 30 fps + torch, screen, VM,
  comparison cards). Beats found by the existing shared `PpgBeatDetector`; metrics by `ReadingRecalc.recalc`, so
  same maths as the watch. triggerType `CAMERA`, label "Phone camera". Small camera FAB above the reading FAB.
  "Camera and watch together" starts the watch's 3-min reading at the same moment; pairing = closest watch reading
  within 4 min (no schema change). Camera readings excluded from PersonalNormal and not written to Health Connect
  until the owner compares 3 paired readings and decides.
- Why: owner wants Welltory-style camera readings; decision on personal normal after 3 paired comparisons.
- Decision: CameraX 1.4.2 (official, handles torch + per-device quirks) over raw Camera2. 10 s warm-up dropped.
- Verified: unit tests in `CameraPulseTest` (synthetic 30 fps signal → intervals ±12 ms, RMSSD ±10). Built by CI only
  (no Android SDK in the session). On-device: NOT verified (finger detection thresholds, torch, frame rate).
- Sources: CameraX analyze guide (developer.android.com/media/camera/camerax/analyze); Elgendi 2013 (already used);
  smartphone PPG validation e.g. Plews et al. 2017 (camera vs ECG RMSSD agreement at rest).

## 2026-12-14 — Polish list: FAB, times, screen-on, clipping fixes, chart dates, version
- Type: ui / fix
- What changed: Take-reading button hidden on Settings and slides away while scrolling down
  (back on scroll up, always shown while measuring); list bottom padding 88 dp. All phone times use
  12-hour "1:03 PM" (Daytime/Night summary, charts, skipped list, trend tap) instead of a mix with 24-hour.
  Screen kept on during a reading (`View.keepScreenOn` tied to isMeasuring = FLAG_KEEP_SCREEN_ON).
  Interval chips equal width (3 + Night only), Compare-methods headers no wrap, 7/30/90 chips equal width,
  wallet cards wrap instead of "…", "Readings" stat auto-shrinks instead of clipping, trend bars get
  first/middle/last date labels, "Data Insights" title, version in About. Stacked on PR 24 (icon).
- Verified: no Android SDK in the cloud session; CI builds. Owner checks on phone.
- Follow-ups: optional 5-min breathing pacer not done.

## 2026-12-14 — Icon final: phone = owner's design with rings; watch = heart only, no background
- Type: ui
- What changed: `:app` icons cropped wider (centre 1030,990; 1360 px visible) so the rings show.
  `:wear` icons = heart cut out of the source (colour mask + hole fill + mirror for symmetry),
  transparent background (`ic_launcher_background` #00000000 in wear).
- Why: owner switched to option 1 and asked for a watch icon with no black background.
- Verified: preview `logo/hrv_final_icon_preview_v2.png`; CI; owner checks on devices.

## 2026-12-14 — App icon replaced with owner's 3D "HRV" heart (option 2, zoomed)
- Type: ui
- What changed: launcher PNGs in `:app`/`:wear` now come from the owner's Gemini image
  (`docs/brand/hrv-icon-source.png`, 1024 px copy). Crop: centre (1030,1000) of 2048 px source,
  1080 px = visible 72 dp; foreground = 1620 px crop (108 dp). Monochrome layer removed (a raster 3D
  picture can't make a one-colour themed icon), so Android 13 themed icons show it unthemed.
  Replaces the badge version below before it merged.
- Verified: preview `logo/hrv_final_icon_preview.png`; CI build; owner checks phone + watch.

## 2026-12-14 — "HRV" badge added to the app icon (owner chose option C)
- Type: ui
- What changed: white "HRV" pill (dark outline) on the lower right of the heart, composited onto all
  launcher PNGs in `:app` and `:wear` (foreground, legacy square/round; monochrome gets a cut-out pill).
  Kept inside the adaptive-icon safe zone. Script was one-off (PIL, DejaVu Sans Bold).
- Why: owner asked for HRV in the icon; options sheet `logo/hrv_icon_options.png` in project files.
  Warned that text is unreadable at watch size; owner still chose C.
- Verified: preview `logo/hrv_badge_icon_preview.png`; build via CI; owner checks phone + watch.

## 2026-12-11 — Owner's new app icon (ChatGPT design) on phone and watch
- Type: ui
- What changed: launcher icons in `:app` and `:wear` from the owner's 1024 px foreground
  (generated exactly from his `docs/brand/pulsehrv-icon-generator.html`: heart + pulse paths, layers Foreground/Background/Monochrome in `docs/brand/`): adaptive
  foreground, background `#10252E` (dark teal, from his file), new `<monochrome>` layer (white heart, line cut out) for
  Android 13+ themed icons, legacy square/round PNGs regenerated. Replaces the interim icon from earlier today.
- Verified: preview `logo/final_logo_preview.png` in project files; build via CI; owner checks home screen.

## 2026-12-11 — New app icon; 300-beat reading with live beat counter
- Type: feat
- Icon: phone + watch launcher icons: the same red heart (cut out of the old foreground, white disc and
  shadow removed), on the app's dark ink `#0F1519` instead of white. Decision: dark background, not a thin
  white ring, because launchers mask icons to different shapes and a ring gets clipped. Preview:
  project file `logo/new_logo_preview.png`. Heart is upscaled from a 116 px source, slightly soft at xxxhdpi;
  a vector redraw would be sharper (follow-up if the owner wants).
- 300-beat reading: watch actions list "300-beat reading" → `ACTION_START_MANUAL_BEATS`; same checks and
  trigger as a manual reading (MANUAL_180S, so result screen and phone flow unchanged), but stops when the
  filter has 300 clean beats (`beatsCounted = validIbiCount`), safety cap 7 min (wake lock 8 min). Session
  duration = real elapsed seconds. Watch measuring screen shows "142 / of 300 beats" and fills the ring by
  beats (new screenshot `measuring_beats`). `TelemetryPacket.beatTarget` (both copies) lets the phone's
  measure button show "Stop 142/300".
- Why: owner asked (Welltory-style beat-based reading); 300 beats is a common short-term HRV length.
- Verified: no Android SDK here; build/tests/screens via CI. Owner to check on device: start from the watch
  actions list, counter climbs, reading ends near 300 beats, result appears on watch and phone.

## 2026-12-11 — Step 7: watch tile shows the last 7 days
- Type: feat
- What changed: wear `WeekEnergy.kt` (pure, + 4 tests) keeps the last 8 days of Energy in prefs
  (`energy_week`); `LatestScore.save` appends, `LatestScore.week` reads. `EnergyTileService` adds a 7-bar
  strip (teal ≥65, amber 45–64, orange <45, dim stub = no reading) and its button now matches the watch app:
  teal "Take reading", 52 dp tall (was red "Measure", 40 dp).
- Why: last step of the presentation upgrade; the watch tells a short story too.
- Verified: no Android SDK here; `:wear` build/tests via CI (Samsung SDK secrets set). Tile has no screenshot
  test; owner to check the tile on the watch. Strip starts filling from the next reading (no back-fill).
- Follow-ups: complication could show a ranged value; watch face restyle.

## 2026-12-11 — Step 6: trust line on the reading card
- Type: ui
- What changed: `ReadingCard.kt` `TrustLine`: "✓ 236 clean beats · 99% clean · High precision" under the
  normal band (⚠ and amber for Fair/Low). Uses existing `ReadingInsights.quality`.
- Why: step 6 of the presentation upgrade; show the reading is trustworthy, our real strength. The full beat
  chart stays under Advanced (it needs the stored beats, loaded only when the sheet opens).
- Verified: no Android SDK here; build/screens via CI.
- Follow-ups: step 7 watch tile/complication.

## 2026-12-11 — Step 5: "Last 7 days" strip on Today's Summary
- Type: ui
- What changed: new `ui/feed/WeekStrip.kt`: one bar per day (daily median RMSSD from `ReadingTrends.daily`),
  amber when below your normal, empty slot when no reading, plus a sentence ("5 of 6 measured days were in or
  above your normal"). `DailySummaryProgressCard` takes `week` (default empty); FeedScreen passes it.
  Screenshot `week_strip`.
- Why: step 5 of the presentation upgrade: opening the app answers "how has my week been?" at a glance.
- Verified: no Android SDK here; build/tests/screens via CI.
- Follow-ups: beat chart (step 6), watch tile/complication (step 7).

## 2026-12-11 — Step 4: "your normal" band on the Trends chart
- Type: ui
- What changed: `TrendsSection.kt`: RMSSD and heart-rate charts draw `Baseline.normal` as a shaded band
  instead of the dashed baseline; days on the worse side of the band get a larger amber dot; legend and
  screen-reader text name the range. Stress keeps the dashed baseline (no personal range for it yet).
- Why: step 4 of the presentation upgrade; same tolerance-band idea as the reading card.
- Verified: no Android SDK here; build/tests/screens via CI (`phone_trends` picture).
- Follow-ups: tag effects list under the chart ("what moved it"), Today feed (step 5).

## 2026-12-11 — Step 3: "your normal" band on the reading card
- Type: feat
- What changed: new pure `PersonalNormal.kt` (+ 6 tests): 30-day interquartile range (25th–75th percentile)
  of clean readings for RMSSD and HR, null under 7 readings. `Baseline.normal` carries it (default null, so
  callers are unchanged). Reading card shows a `NormalBand` gauge: shaded band = your normal, dot = this
  reading, words "within / above / below your normal". New screenshot `reading_card_normal`.
- Why: the signature idea of the presentation upgrade (tolerance band); owner's own range means more than
  population ranges.
- Decision: IQR not mean ± SD, so one bad night does not widen the band (robust statistics).
- Verified: no Android SDK here; build/tests/screens via CI.
- Follow-ups: band on trends charts (step 4), HR band, Energy ring on reading sheet.

## 2026-12-11 — Step 2: tag sentences in the reading summary, engineering views tucked away
- Type: feat
- What changed: new pure `TagContext.kt` (+ `TagContextTest`, 8 tests): one plain sentence linking the first
  known tag (pranayam/meditation, breakfast/lunch/dinner, sleep/nap, exercise, coffee/tea, alcohol) to the
  reading's state; shown under the card headline and in the Summary. Tag presets gain breakfast, lunch, dinner,
  nap, sleep, pranayam (owner's ask). Beat chart, filter and method comparison now behind "Advanced: beats and
  methods" in the reading sheet.
- Why: owner wants tags in the story so he adapts quickly; step 2 of the presentation upgrade.
- Physiology: meals lower HRV for ~1–2 h (postprandial), slow breathing raises vagal tone.
- Verified: no Android SDK here; tests/build/screens via CI.
- Follow-ups: step 3 personal-normal band; ring and metric cards on the reading sheet.

## 2026-12-11 — Presentation upgrade step 1: one text-size scale for the phone app
- Type: ui
- What changed: `Theme.kt` gains `TypeScale` (13/15/18/20/24/32/44 sp); all 187 raw `fontSize` values in the
  phone app now use it; smallest text raised from 11–12 to 13 sp; Material label styles 12→13 sp. Hard-coded
  colours in BottomNav, BackupSettings, MeasurementSettings moved to `HealthColors` (`danger`, `selected`,
  `onPrimaryDark`). State word on reading cards no longer ALL CAPS; ellipsis on tight labels.
- Why: step 1 of the approved presentation upgrade (artifact "PulseHRV presentation upgrade"): consistency
  first, then reading story (step 2, will include owner's meal/nap/sleep/pranayam tags in the summary sentence).
- Verified: no Android SDK in this cloud session; build, tests and screenshots rely on CI. ui-reviewer run,
  must-fix items done.
- Follow-ups: StackedReadings gradient colours and PulseWidget colours still literal; step 2 next.

## 2026-12-10 — New watch look from the "PulseHRV watch app redesign" canvas
- Type: ui
- What changed: wear `WatchTheme.kt` (canvas Tokens board), `WatchComponents.kt` (bezel ring, edge button,
  state shape, row buttons), `WatchScreens.kt` (home + swipe-down actions, measuring, result, low quality,
  can't measure, exercise, cool-down, latest reading); `WearMainActivity` only routes. New result screen after
  a manual reading; "Can't measure" stays until OK.
- Review fixes (second commit): result and refusal logic moved from the screen into `WearMainViewModel`
  (`ReadingWatch`, `refusalShown`, 7 new tests); Home shows the charging / not-on-wrist reason and "Phone
  paused" also with no saved reading; actions list is a `ScalingLazyColumn` (bezel/crown scrolls it, rows
  scale at the round edge) and turning the bezel on Home opens it; Latest reading scrolls with the bezel;
  swipe right closes Latest reading and the result; weak signal keeps the ring colour (the countdown doesn't
  pause); cool-down has no "Skip" (the service's cool-down loop ignores stop requests, so it did nothing);
  Exercise row disabled when it can't start; "Every hour" wording; screenshot clock pinned to 10:42
  (`LocalNow`) so PR pictures only change when screens do.
- Decisions: built on wear compose foundation/material 1.4.1 with our own tokens, no Wear Material 3
  (no new dependency); its rotary and focus helpers (`HierarchicalFocusCoordinator`,
  `rememberActiveFocusRequester`) are marked experimental, opted in. "Phone paused" not "offline": the flag
  is the on-watch pause switch. Tile, complications and watch face restyle: next PR.
- Verified (automated): `:wear:testDebugUnitTest` 37 tests pass (18 screenshots), `:wear:assembleDebug` OK;
  pictures checked against the canvas, including largest text (1.3x).
- Owner to check on device: bezel scroll on Home and the list; swipe right from Latest reading / result
  goes back (not out of the app); a reading ends on the result; charger mid-reading shows Can't measure
  until OK.
- Follow-ups: weak-signal timer pause; cool-down skip in the service; tile/complication restyle.
## 2026-12-10 — Our beat finder is the default; steadier beat timing and a noisy-beats fallback
- Type: feat
- What changed: watch works every measure out from our PPG beats (`HrvEngine.loadBeats`), falling back to
  Samsung's when ours are poor (`HrvMethods.pulseUsable`) or much noisier (`pulseNoisy`: RMSSD > 1.5x
  Samsung + 5 ms). Beat time = steepest upslope instead of peak. Settings "How beats are found"
  (`/set_beat_source`). Readings keep `samsungIbis` + `beatSource`. Raw PPG of the last 20 readings is
  kept on the watch in files/ppg/*.csv for tuning. Strict-cleaning method removed (never differed).
- Why: owner picked our beat finder as default after Welltory pairs (RMSSD W/ours/Samsung: 29/27/22,
  33/31/27, 39/37/27, 35/63/29, 29/35/26). Pairs 4-5 showed 50-150 ms peak-timing jitter.
- Verified: unit tests + builds. Fix not yet checked on device / against Welltory.

## 2026-12-10 — Three HRV methods compared side by side on each reading
- Type: feat
- What changed: `shared/hrv/PpgBeatDetector.kt` (own beat finder on raw green PPG: 0.5–8 Hz Butterworth
  filtfilt, Elgendi 2013 two-moving-average peaks, parabolic refinement), `shared/hrv/HrvMethods.kt`
  (Samsung beats; Samsung beats at 15% tolerance = Kubios "strong"; own PPG beats). Watch records
  PPG_CONTINUOUS green alongside HEART_RATE_CONTINUOUS and sends our beats as `ppgIbis` in the reading
  JSON (no DB migration). Phone "Read more" sheet shows `MethodComparison`.
- Why: owner doubts readings (RMSSD 35 vs Welltory 30 on the same watch) and wants to pick a method.
- Decisions: Welltory's model is proprietary; Hale-MTU/OpenWatch is AGPL-3.0 with only exploratory
  raw-PPG HRV, so nothing was ported. The stored/official numbers are unchanged; choosing a default
  method is a follow-up once comparisons on real readings exist.
- Verified: unit tests (synthetic 25 Hz PPG) + phone/watch builds. On-device: not yet (that the
  watch delivers PPG together with the HR tracker, the sample rate, battery).
- Sources: Elgendi et al. 2013 PLoS ONE 8(10):e76585; Kubios artefact correction levels; RBJ biquad cookbook.

## 2026-12-10 — Feed, Insights and Trends screens now only draw; watch, readings and PDFs go through ViewModels
- Type: refactor
- What changed: commit 1 moves only (`ui/main`, `ui/feed`, `ui/insight`, `ui/trends`, `ui/reading`;
  `ReadingTrends` maths stays in the root package, `toneSymbol` in AppChrome). Commit 2 adds
  `data/ReadingsRepository` (Room history, HC sleep/workouts, skipped readings, beat filter setting),
  `data/WatchLink` (TelemetryRepository) and `data/ReportExporter` (PdfReportGenerator), each an
  interface with a real class, plus `MainViewModel` (manual-reading state machine: 15 s start timeout,
  countdown, refusals, charging/off-body notices, delete + undo), `FeedViewModel`, `InsightViewModel`
  (pure `insightDay`/`insightDates`), `ReadingDetailViewModel` (tags, beat loading with retry,
  recalc preview/save; owned by the "Read more" sheet through its own ViewModelStore, cleared on close,
  so each open re-reads the Beat filter and beats as before). `ScoreHeroCard`, `StoryReadingCardContent`,
  `StackedReadings`, `DailySummaryProgressCard`, `TrendsSection` take baseline/briefing/sleep as
  parameters; `rememberBaseline()` removed. Snackbar wording stays in the screens (as in PR #11).
- Removed (unreachable, no behaviour change): `AllParametersAndDailyRecordsDialog` (nothing opened it),
  `TodayMeasurementFeedCardContent`, and MainScreen's two endless animations whose values FeedView never used.
- Why: owner plans a UI/UX revamp and wants it unable to change saving, sync or recalculation
  (CODE_REVIEW A1/A5, plan step 13).
- Decisions: PDF actions take the screen's context per call (`ReportExporter.shareDay(screen, …)`):
  `PdfReportGenerator` needs the Activity to show its "Report ready" Open / Share dialog; with the
  application context it silently skips it. Feed state runs `WhileSubscribed(5 s)` so its minute
  "is it a new day?" check stops when the Feed isn't shown. Picked date / day-night / select mode stay as screen state (they reset when the tab is
  left, as before); only data and actions moved. VM tests run under Robolectric (main looper
  `idleFor`) because kotlinx-coroutines-test isn't a dependency and AGENTS.md forbids new ones.
- Verified (automated): `:app:testDebugUnitTest :app:assembleDebug :watchface:assembleDebug` BUILD
  SUCCESSFUL, 104 tests (22 new ViewModel tests). Roborazzi: all 15 phone pictures byte-identical
  (sha256) to `main` recorded at the same time, after commit 1 and after commit 2. Note: the Reports
  pictures change with the time of day on `main` too (10:00 run differed from 09:30), so compare
  against a fresh base run, and run with `--rerun --no-build-cache` (a cached test task replays old
  pictures). Pictures cover the cards, not whole Feed/Insight/Main screens: those were checked by code
  review (two reviews; both findings fixed). Watch module not built (no Samsung SDK; untouched).
  `TrendsSection` still has no caller in the app (only the screenshot test).
- Owner to check on device: tap the heart button, a reading starts and counts down; delete a reading
  and tap Undo; open "Read more" on a reading, change a tag, tap Recalculate then Save; Data tab
  switches days and Day/Night as before.
- Same PR, second round (owner asked to cover the follow-ups here):
  - `ReportSection` and `ExerciseSection` draw only: sleep, workouts, body profile and the period
    PDF come from `InsightViewModel` / `FeedViewModel` (`ReadingsRepository.healthProfile` +
    `userProfile()`, `ReportExporter.sharePeriod`).
  - Watch: new `WearMainViewModel` (+ `WatchServiceLink`/`ServiceLink`) does the same 0.5 s service
    check and 5 s score/skip-log check the screen used to do, and sends the service intents;
    `WearAppScreen` draws its `WearUiState` (no clock in the state, so an unchanged state doesn't
    redraw). The service itself (`PulseSensorService` static fields) is unchanged; publishing a
    StateFlow from it is a later step (CODE_REVIEW A5).
  - The Drive avatar already went through `SettingsViewModel` (PR #11): nothing to do.
- Follow-ups: `PulseSensorService` publishes a StateFlow instead of being polled; `TrendsSection` has
  no caller in the app; `SkippedReadings` object still owns its prefs access (its card draws only).
- PR: https://github.com/Sanjay-P69/PulseHRV/pull/13

## 2026-12-10 — HRV maths now match Kubios/NeuroKit2: early beats, breathing, Energy, Stress
- Type: fix
- What changed: shared/hrv `EctopicBeatDetector` (Lipponen & Tarvainen 2019, ported from NeuroKit2,
  MIT) as stage 2 of `IbiArtifactFilter`; `HrvSpectrum` (4 Hz spline, Welch, ms², HF-band breathing,
  replaces `BreathingRateEstimator`); `StressIndex` (2.5–97.5 % spread, % map /1.16); `EnergyIndex`
  (0.41·√ms², 0.85·RMSSD² when no spectrum); `HrvMaths.VERSION = 2` and `mathsVersion` per reading on
  phone and watch; phone `refreshStaleReadings` recomputes older readings with stored beats (start,
  restore/import, arrival from an older watch); `ReadingRecalc.recalc` now covers Stress and spectrum,
  `mergeMetrics` shared with `applyRecalc`; FeedView cards show "Not measured"/"n/a" and LF/HF power
  only for the live reading; SI hint 60–175. Filter tests moved from :wear to :app (run locally).
- Why: owner's comparison table (RMSSD +24–88 % with early beats, breathing always 6.0, Energy power
  units, Stress halved by one beat); owner asked for all rows in one PR.
- Decisions: Energy and Stress % re-anchored so history stays comparable (no standard scale exists).
  Schäfer–Kratky "clear peak" rule rejected (blanked most realistic readings); instead no breathing
  value for a non-peak band edge or LF peak >50× HF (slow paced breathing). Detector needs ≥20 beats.
- Verified (automated): `:app:testDebugUnitTest` 79 pass, `:app:assembleDebug`, `:watchface:assembleDebug`
  BUILD SUCCESSFUL. `tools/hrv-reference/nk_parity.py`: flags identical to real NeuroKit2
  `_find_artifacts` in 18 scenarios. Accuracy on synthetic data: RMSSD with 10–20 % early beats ~2 %
  mean error, single readings up to ~10 %; beats <5 % early not caught. Two code reviews + UI review
  applied. Watch module not built locally (no Samsung SDK): CI only.
- Owner to check on device: breathing shows 10–20/min at rest; old readings change slightly after the
  first app start; install BOTH phone and watch apps.
- Known limits: synthetic data only, real `session_ibis` not yet compared with NeuroKit2; AF not
  flagged; Health Connect keeps the watch's RMSSD for readings from an older watch; readings without
  stored beats keep old SI (scale ~1.16 lower) in baselines; stage-1 HR gate (±30 % of session average)
  can cut the slow half of a reading with a big HR change (pre-existing).
- Sources: github.com/neuropsychology/NeuroKit (signal_fixpeaks, hrv_frequency, signal_psd);
  Lipponen & Tarvainen 2019 doi 10.1080/03091902.2019.1640306; Schafer & Kratky 2008 via
  github.com/arturomoncadatorres/breathing-rate-rsa; Brain & Heart 2024 (Kubios SI = sqrt).
- Review (CodeRabbit, 8 comments, all fixed): pNN50 skips capped pairs in numerator and denominator
  (`IbiArtifactFilter.pnn50`, shared); detector threshold floor max(5 ms, 2×median) when the quartile
  spread is degenerate (NeuroKit2 flags nothing there); Health Connect gets the recalculated reading
  for an older watch; refresh writes before publishing so a failed write is retried; coherence shown
  independently of breathing; version-aware SI hints; Python twin has Kotlin's short-reading guards.
  82 phone tests pass.
- Second CodeRabbit pass: fallback Health Connect export survives a failed recalculation; readings
  with <10 clean beats get Stress details "n/a" instead of old-method values. Not fixed (won't-fix
  here): pNN50 shows 0 % instead of "n/a" when the optional beat cap leaves <4 pairs; needs an
  "unavailable" value in storage.
- Follow-ups: pNN50 "unavailable" value; irregular-rhythm (AF) warning; ln RMSSD 7-day baseline ±0.5 SD; check 3–5 real readings
  with NeuroKit2; stage-1 gate on a rolling HR instead of the session average.

## 2026-12-09 — HRV maths checked against Kubios / NeuroKit2; fix plan agreed
- Type: decision (research; no app code changed)
- What changed: `docs/superpowers/specs/2026-12-09-hrv-maths-oss-alignment-design.md` (findings, decisions,
  four-PR plan); `tools/hrv-reference/compare.py` + `proto.py` (our maths ported to Python beside the
  reference methods, on synthetic beats with known truth); CODE_REVIEW breathing verdict corrected.
- Findings: RMSSD/SDNN correct on clean data. Breathing reads 6.0/min whenever the normal 0.1 Hz
  blood-pressure wave is present. Spectral power ~90x too big (Energy +10-15 points). Early beats
  <20 % slip through the median filter: RMSSD +24 to +88 %; Lipponen & Tarvainen gets within 1 %.
  One stray beat halves Baevsky SI.
- Also: PR #11 (settings split) squash-merged on the owner's OK.
- Verified: synthetic data only; real `session_ibis` recordings still to be checked.
- Sources: github.com/neuropsychology/NeuroKit (MIT: signal_fixpeaks, hrv_frequency);
  github.com/arturomoncadatorres/breathing-rate-rsa (MIT, Schafer & Kratky 2008);
  github.com/Hale-MTU/OpenWatch (AGPL, ideas only: stillness-gated windows); AIS HRV best-practice guide;
  Brain & Heart 2024 doi 10.36922/bh.3503 (Kubios SI = sqrt).
- Follow-ups: PR 1 breathing + spectrum ms² + Energy re-fit; then beat cleaning, stress, baseline.

## 2026-12-09 — Settings screen split; its saving and watch syncing moved out of the screen
- Type: refactor
- What changed: `SettingsView.kt` (1,048 lines) → `ui/settings/` (SettingsScreen, MeasurementSettings,
  HealthConnectSettings, BackupSettings, BackupDialogs: draw only) + `SettingsViewModel` + new
  `data/SettingsRepository` (owns `pulse_prefs` for Settings and sends `/set_*` messages to the watch).
  Keys, defaults, message paths and payloads unchanged. No new dependency.
- Why: owner's goal that a UI-only change never touches the service layer (AGENTS §5, CODE_REVIEW A1/A5,
  phase 13 started early at the owner's request). First of ~4 PRs: Settings → phone screens → watch UI → Drive/PDF.
- Verified (automated): `:app:recordRoborazziDebug :app:assembleDebug` and `:watchface:assembleDebug`
  green; 47 phone tests incl. new `SettingsRepositoryTest` (8) and `SettingsTextTest` (4). New Settings
  screenshots (normal + 1.3x text) drawn on `main` before the change and after it are byte-identical,
  as are all 13 existing phone screenshots. `:wear` not touched.
- Verified (owner, on device): 1. Change the auto-reading interval on the phone; the watch uses the new
  interval. 2. Turn the morning reading on and move its window; it stays after closing and reopening the app.
  3. Back up to Drive and restore once.
- Decisions: watch settings still use fire-and-forget messages (A7 is a separate PR); the
  `/set_hourly_trigger_source` card stays until its removal PR (A10).
- PR: (to open) | Follow-ups: phone screens (Feed/Insight/Trends) ViewModels; watch UI state; Drive avatar as Bitmap.

## 2026-12-09 — PR pictures now include the watch screens
- Type: feat (CI)
- What changed: `wear/src/test/.../screenshots/WatchScreensTest.kt` (9 pictures: home normal/
  empty/charging/phone disconnected, measuring + weak signal, refused charging/off wrist,
  exercise) on a large round Wear OS screen; four watch screens in `WearMainActivity.kt` changed
  from `private` to `internal` (no other change). CI: the watch job's test step records them;
  `base-screens` restores the Samsung SDK to draw the base's watch screens.
- Why: owner sees watch changes before installing, like the phone ones.
- Decisions: animated screens are drawn with the clock frozen (first frame); reading times are
  fixed times of day, so base and PR drawn minutes apart still match.
- Verified: watch tests cannot run on this machine (no Samsung SDK here); verified only in CI
  on the PR. See the PR's own screenshot comment (first automatic one).
- Also: the PR-closed cleanup (`pull_request_target`) hit a GitHub "startup failure" with no
  details when #9 closed; replaced by a step that deletes closed PRs' picture branches on each run.
- Follow-ups: none planned.

## 2026-12-09 — Every PR now shows pictures of the phone screens it changes
- Type: feat (CI)
- What changed: Roborazzi 1.81.0 + Robolectric 4.18.1 screenshot tests
  (`app/src/test/.../screenshots/`, 13 pictures from fixed sample readings, incl. 1.3x text);
  `scripts/screenshot_diff.py`; jobs in `build-apk.yml` (phone job's test step also records the PR's
  pictures; parallel `base-screens` draws the base; `screenshots` compares) and `screenshots-comment.yml` (posts/updates one comment, picture branch `screenshots/pr-<n>`).
- Why: owner can't install every build; he sees what changed before merging.
- Decision: draw base and PR in the same run instead of storing pictures from `main`, because
  screens read the real clock (dates would differ every day). Exact pixel compare: two
  recordings locally were identical.
- Verified (automated): `:app:recordRoborazziDebug` + `:app:compareRoborazziDebug` locally,
  0 differences between runs; diff script tested with a changed/new/removed screen.
  The comment workflow only runs once it is on `main`, so the first real comment appears on
  the next PR. Watch screens not covered (watch needs the Samsung SDK in CI).
- Build reuse: Gradle build cache on (`org.gradle.caching=true`); setup-gradle saves it from
  `main` runs, PR runs and the base drawing read it. CI actions now pinned by SHA.
- Sources: github.com/takahirom/roborazzi, github.com/takahirom/roborazzi-compare-on-github-comment-sample
- Follow-ups: Samsung SDK in CI, then watch screenshots; add a test per newly split screen.

## 2026-12-09 — The watch app is now really built and tested on GitHub
- Type: build
- What changed: `build-apk.yml` watch job reads the Samsung SDK from two repository secrets
  (`SAMSUNG_HEALTH_SENSOR_AAR_B64_1`, `_2`), joins them, strips whitespace, decodes, and checks the
  AAR's SHA-256 (`893cd5d6…0680344c`, the copy used for local builds). The old single secret name
  still works. AGENTS.md §10 and the `/deliver` skill updated.
- Why: the AAR is 61,063 bytes (about 80 KB as base64), over GitHub's 48 KB secret limit, so the
  watch job had always skipped. Added to PR #8 (not a separate PR) so its watch code is proven in CI
  before merge, as the one-open-PR rule left no other way.
- Secrets: added 2026-12-09 by the owner's account through GitHub CLI (device sign-in approved from a
  phone), each part read straight from the local AAR; never shown, committed or uploaded elsewhere.
  This PC's office network blocks `api.github.com` by DNS; GitHub CLI work used the saved GSRDCLTD
  Wi-Fi instead. The office filter was not bypassed.
- Verified: see the PR #8 watch job ("Watch unit tests and debug build" step).
- Sources: GitHub Docs, "Using secrets in GitHub Actions" (48 KB limit per secret).

## 2026-12-09 — Review of PRs #7/#8 against AGENTS.md: findings and the order of the next fixes
- Type: decision (review; docs only, no app code changed)
- What changed: CHANGELOG no longer promises the weekly summary (it can't show yet) and lists the
  known limits below; findings R1–R12 added to `docs/CODE_REVIEW.md`; this entry.
- Why: the owner asked for PRs #7/#8 to be checked against AGENTS.md and the design spec. Most of
  that work was written before the rules reached this branch.
- Decision, new dependency `androidx.wear:wear-ongoing:1.0.0` (added in `acdb74b`, recorded late):
  the official Jetpack library for a Wear OS "ongoing activity". It is what puts the reading
  countdown / exercise time on the watch face and in the launcher while a session runs; there is no
  platform API for that without it. Small, Google-maintained, version in `libs.versions.toml`.
  Source: https://developer.android.com/training/wearables/ongoing-activity
- Findings (details and file locations in `docs/CODE_REVIEW.md`, section "Review of PRs #7/#8"):
  - Bugs: R1 weekly digest never shows on Android 13+ (POST_NOTIFICATIONS never requested; same
    root as C12); R2 Reports use their own verdict cut-offs and "normal" range, so they can disagree
    with the hero/watch/tile; R3 beat data of a deleted reading survives if the process dies within
    15 s and is then included in backups/Drive; R4 period PDF and backup export run on the main
    thread (`runBlocking`), can stall; R5 phone progress ring and watch cool-down countdown can
    show the wrong length when opened mid-session.
  - Rule gaps: R6 hard-coded colours, R7 text below 14 sp and caps labels, R8 emoji/glyphs as icons,
    R9 touch targets under 48 dp (phone) / 52 dp (watch), R10 watch not on Wear M3 components,
    R11 code structure (no ViewModel/feature folder for Reports, PdfReportGenerator grew past 800
    lines, SDNN in two places, `detrendedSdnn` misnamed), R12 PR #8 held several outcomes.
- Verified: docs only. Each finding was checked in the code on `526d190`; nothing tested on device.
- Samsung SDK in CI: the AAR is 61,063 bytes, about 80 KB as base64, so it does **not** fit one
  GitHub secret (48 KB limit); the CI watch job keeps skipping. Decision: split the base64 into two
  secrets (`SAMSUNG_HEALTH_SENSOR_AAR_B64_1`, `_2`, about 40 KB each) and join them in
  `build-apk.yml`. Repo is public, so the SDK is never committed, not even encrypted.
- Follow-ups, one small PR each, in this order, each starting from fresh `main` after PR #8 merges:
  0. ~~`build/ci-watch-sdk`~~ done inside PR #8 (entry above).
  1. `fix/notifications-and-stalls`: ask for notification permission (R1, C12); move PDF and backup
     work off the main thread (R4); fix the two countdowns (R5).
  2. `fix/delete-beats`: delete beat data together with the reading (undo keeps it in memory) and
     drop orphan beats from backups (R3).
  3. `refactor/one-state`: one state + "normal range" function used by hero, Reports, watch, tile,
     PDF (R2; DESIGN_SPEC phase 1). Rename `detrendedSdnn`, share one SDNN (R11).
  4. `ui/today-list`: plain M3 list replaces the gradient cards; theme colours and 14/16 sp text on
     phone screens incl. Reports; real chips; 48 dp targets (R6–R9; DESIGN_SPEC phases 2–3).
  5. `ui/watch-m3`: watch home/measuring/exercise in Wear M3 with EdgeButton, theme colours,
     52 dp targets, no emoji (R6–R10; DESIGN_SPEC phase 5).
- PR: https://github.com/Sanjay-P69/PulseHRV/pull/8

## 2026-12-09 — Night readings no longer get lost; 2-minute morning reading; standard SDNN; Reports; new watch screens (PRs #7 + #8)
- Type: fix + feat (written afterwards, when PR #8 was brought in line with AGENTS.md; no new code)
- What changed (commit ids on `claude/project-thread-24ljn1` after the 2026-12-09 rebase onto
  `main`; ids from PR #7 in brackets; all collapse into one commit when PR #8 is squash-merged):
  - **C1 lost readings, watch side** `4e0f435` (`f4cb2b6`): each finished reading is also stored as
    a Data Layer item `/pulse_session/<id>`, which Play Services delivers when the phone is next
    reachable; the phone saves it once (matched by id) and deletes the item. Skipped auto readings
    are logged with a reason (`SkipLog`, shown on the phone); the alarm chain survives a failed start.
    Also adds the missing `/pulse_start_rejected` filter on the phone (C9).
  - **C2 lost readings, phone side** `96771dd` (`da2a1dd`): `MobileWearableListenerService`
    opens the history database itself, so a reading that arrives while the phone app is closed is
    saved to Room, not only to memory. The watch uses only this reading's beats from batched data.
  - **C3 morning reading** `6600bc4` (`45cfd35`): 120 s instead of 60 s, so a resting heart rate
    gives the 100 clean beats the quality gate needs. Same commit: safe writes, atomic restore with
    beat data, watch trigger/exercise fixes, tag hand-off (CodeRabbit review of PR #3).
  - **Standard SDNN** `27e0251`: plain SD (÷N−1) of the cleaned beats (Task Force 1996), on the
    watch and in the phone's recalculation, replacing the 7-beat-detrended value.
  - **Reports** `e1ef555`: per-metric trend cards (7/30/90 days), Recovery/Calm/Readiness scores,
    on-device learning, period PDF, advanced measures, weekly digest. `abf89e9`: PDF shows pNN50 0 as 0%.
  - **Watch UI** `6b1d99b`, `47bc88e`, `acdb74b`, `c0bbd2b`: Energy ring + state home, teal
    "Take reading" button, refused/exercise/latest-reading screens, ongoing-activity indicator on the
    watch face; a reboot only re-arms the alarm instead of starting a reading.
  - **Reading cards** `94c6dcf`, `526d190`: equal-height stacked cards, single-family gradients.
- Why: user stories B5, B7, C3, C5, E1, E2, F6; CODE_REVIEW C1, C2, C3, C9 and the SDNN finding.
- Verified (automated):
  - Local (Windows, rebased branch `526d190`): `:app:testDebugUnitTest :app:assembleDebug
    :watchface:assembleDebug` → "BUILD SUCCESSFUL in 1m 10s"; `:wear:testDebugUnitTest
    :wear:assembleDebug` (Samsung SDK 1.4.1 placed by `scripts/prepare-sdk.ps1`) → "BUILD SUCCESSFUL in 22s".
  - CI on PR #8 (run #74, `526d190`): phone job green (tests + APK). Watch job "succeeded in 6s"
    only because every build step was **skipped** (`SAMSUNG_HEALTH_SENSOR_AAR_B64` secret not set),
    so CI did not build the watch; the local watch build above is the only automated watch evidence.
  - Unit tests in this work: `SkipLogTest`, `SkippedReadingsTest`, `IbiBatchWindowTest`, the SDNN case
    in `ReadingRecalcTest`, `PeriodReportTest`.
- Verified (owner to check on device) — a build cannot prove any of these:
  1. Turn the phone's Bluetooth off, wait for one auto reading on the watch, turn Bluetooth back on:
     the reading appears on the phone within a few minutes.
  2. Swipe the phone app away (close it), wait for one auto reading, open the app: the reading is there.
  3. Leave auto readings on overnight: next morning, the readings between 00:00 and 06:00 are on the phone.
  4. With the morning reading on, put the watch on in the morning window: the reading lasts 2 minutes and
     is **not** marked low quality. After 3 mornings, the baseline says it uses morning readings.
  5. Restart the watch: no reading starts by itself; the next auto reading comes at its normal time.
  6. Phone → Reports: trend cards for 7/30/90 days appear; share a period PDF and open it.
- Known limits: C2 is fixed without an `Application` class, so `TelemetryRepository` still has no
  context while the app is closed (no phone notification for a watch-started reading). A 120 s reading
  below ~55 bpm with several rejected beats can still fall under 100 beats.
- Sources: Task Force of ESC/NASPE 1996 (SDNN definition); Android Developers, "Sync data items with
  the Data Layer API" (data items are delivered when the devices reconnect).
- PR: https://github.com/Sanjay-P69/PulseHRV/pull/8 (PR #7 was merged into this branch earlier).
- Follow-ups (ordered list of next PRs: see the review entry above):
  1. The gradient "wallet" reading cards (`StackedReadings.kt` `WalletCard`) conflict with
     `docs/DESIGN_SPEC.md` (§2.1, phase 2) and AGENTS.md §7 (gradients, hard-coded colours, caps
     labels). Replace them with a plain Material 3 list of today's readings, in a separate PR. Not done
     here on purpose: this PR only brings the existing work in line with the rules.
  2. "One state everywhere" (DESIGN_SPEC phase 1), before or together with that list.
  3. Finish C2: `PulseHrvApp : Application` (CODE_REVIEW phase 1) so the phone notification works too.

## 2026-12-08 — Set up rules so AI agents work the same way every time
- Type: chore / decision
- What changed: added `AGENTS.md` (shared rules), `CLAUDE.md` (Claude wiring),
  `.claude/settings.json` (plugins: superpowers, chrisbanes-skills, material-3, unslop),
  `/deliver` skill, `ui-reviewer` and `ux-designer` agents, `docs/` (ledger, reference apps,
  code review, user stories, design spec), PR template.
- Why: owner is non-technical; agents must translate plain requests, research OSS first,
  keep one PR open at a time, and record decisions here.
- Decisions: AGENTS.md is canonical (Antigravity reads it; CLAUDE.md imports it).
  Outcome-driven workflow; unit tests only for pure logic (HRV maths/filters).
  Target structure: shared `:core` module + per-feature `ui/` folders, reached in small PRs.
- State found: `main` is only the initial commit and does not build from a clean checkout
  (`.gitignore` ignored `*.png`, so launcher icons were missing). All real work sits in
  4 open PRs that form one stack: #1 ⊂ #2 ⊂ #4 ⊂ #3. PR #3
  (`claude/project-thread-24ljn1`) contains everything. Recommended: merge #3, close
  #1/#2/#4 as included in #3. 78 MB `SamsungWatch.zip` (old build outputs) was committed
  at the repo root: removed in this PR and `*.zip` ignored. It still sits in the first
  commit's history; ~150 MB of phone APKs live on the orphan branch `claude/apk-fadf65c`.
- Verified: docs/config only, no app code changed. PR #5 CI: phone tests + build pass;
  watch job passed by skipping (Samsung SDK secret not set), so the watch build is
  unverified. Watch face and lint not run (not in CI). Nothing for the owner to check on device.
- Sources: chrisbanes/skills, hamen/material-3-skill, heydamir/unslop,
  android/nowinandroid, android/wear-os-samples, google/horologist.
  Family repos Devasy/RepForge (CI/CD, changelog, superpowers specs/plans folders) and
  Devasy/HealthBridge (Samsung SDK script, Kotlin layout, VALIDATION evidence split) →
  added `CHANGELOG.md`, `scripts/prepare-sdk.ps1`, AGENTS.md sections 3 and 11.
- PR housekeeping done 2026-12-08: PR #3 merged into its stacked base (#2's branch),
  #2 retargeted to `main` as the combined PR and **merged into `main`** (merge commit
  9331c7f) after phone CI passed; #1 and #4 closed as included. All four branches are on `main`.
