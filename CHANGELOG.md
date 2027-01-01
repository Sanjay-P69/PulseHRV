# Changelog

What changed in each version, written for the owner (plain language, what you'll notice).
Every PR that changes something visible adds a line under `[Unreleased]`.
- Sleep report: strap and watch figures side by side, both heart lines on one small graph; Recovery and sleep on Today opens it directly.
- Fixed: the exercise graph could name only the warm-up, stretched over the whole workout.
- Settings is one screen of seven rows; the exercise and sleep reports show the main figures and graph first, with the rest one tap down.
- Exercise heart graph: fits the screen with no sideways scrolling, shaded and named heart-rate zones, the exercise named in a box above, a bar showing warm-up, main workout and stretching, and a tap on a zone lights up your time in it.
- The second "Pulse Reading" icon is gone: PulseHRV now has one icon. Measure from inside the app.
- Night Insight: Data Insight → Night now explains how you recovered overnight, with charts, Samsung sleep and a downloadable Night PDF.
- Each reading also shows Energy, an HRV score (0–100) and a rest-vs-alert balance.
- Breathing: your Stress relief (in 9, quick out 2, rest growing 0 to 8 s) and Relaxation (in 4, out 8, rest 8) practices, a new Lung Builder, an add-cycles button during a session, background sound on by default, a smaller folding Feed card, and a clearer day view in the calendar. A long-pressed reading card now moves to the top.
- Breathing tab: the guide keeps going with the screen off, speaks each step, shows a notification with Pause/Stop on phone and watch, dims while you rest empty, and shows a large one-line tip. Background sound, heart rate from the watch, favourites, your own saved versions, a daily reminder, a suggestion after a low reading, and minutes saved to Health Connect.
- Breathing practices: a Feed card suggests a breathing exercise and three hand positions (mudras) for right now; 24 practices with a guided moving breath line, adjustable pace and length, and a button to take a reading afterwards.
When a version is installed/released, rename `[Unreleased]` to the version and date
and start a new empty `[Unreleased]`. Format adapted from Devasy/RepForge
`docs/changelog-format.md`.

Sections (use only those that apply): Features added · Fixes · Changes · Removed · Known limitations

## [Unreleased]

- Getting ready for Google Play: this version installs as a new app beside the old one. Move your history with a backup before removing the old app.
- Height is no longer read from Health Connect; nothing used it. Weight stays, for exercise calories.
- Blood pressure is no longer read. Suggested breathing exercises never include breath holds; you can still choose those yourself.
- Scheduled readings and the night recording need one permission, Allow alarms, on the phone and on the watch. The app asks for it.
- Settings, Help and about: the privacy policy.
- Backups now also hold your chest strap nights and your settings. When restoring, you can choose which backup file to use.
- "Your heart, today" now shows the whole day at once and holds still; slide a finger on it to read any time. The day's average heart rate is no longer pushed up by exercise.
- Chest strap: one connection made with Polar's own toolkit; each night is also kept inside the strap; you are told if nothing is heard for 10 minutes; a Polar Sensor Logger beat file can be brought in.
- Hand (mudra) drawings are dark and clear in the Light theme.
- No slider under the exercise and sleep graphs: swipe to move along them, tap to read a point.
- A shorter Your day card: one graph and no slider; slide a finger along the graph, or open Both graphs.
- On the watch, tap a past reading to see it in full. A skipped automatic reading is shown only until another reading is taken.
- Choose Light or Dark in Settings, whatever the phone is set to. New welcome cards. A bell for both halves of very quick breaths. Exercise is offered only with the chest strap on. The watch no longer shows an old screen before a reading starts.
- PDF reports: PulseHRV's symbol on every page, your day or week for comparison, and two new ones: sleep over 30 or 60 nights and exercise over 5 weeks (History, then Sleep or Exercise, then the PDF button).
- Today is simpler: your reading in a ring, three tiles for sleep, exercise and breathing, what to do next, and one graph. Everything else opens with one tap.
- Progress of the day says which mark is watch, strap or camera.
- The key under Your heart today takes less room.
- Today's readings and the latest reading show only the averages you switched on.
- Today's exercise shows sideways heart-rate graphs; the workout PDF now has heart and weekly effort graphs.
- Pull Today down to read the latest data again.
- Bottom bar: choose Shrink, Hide or Stay in Settings; changing tabs is livelier.
- Data is named as from your watch or Health Connect instead of Samsung.

### Make Today your own
- Settings, Customise Today: order the cards by dragging, and open, close or hide them, for four times of day.
- Settings, Average lines: choose the 3, 7 and 30-day lines for Today and for History.
- The latest reading shows three small usual figures; graphs show a smooth trend with your readings as dots.
- New Fitness card: VO2 max, how it compares for your age, and workout calories.

### Recording inside the strap
- Settings, Polar data: the H10 can keep a recording itself, to be collected later.

### Chest strap
- Recording keeps trying instead of giving up, and starts again if Android closes it.

### Today through the day
- The page order now follows the time of day and your exercise, and your evening stays until 1 am.
- Tick 3, 7 or 30 days to show those average lines on the graphs.

### Today
- Explanations are behind small marks, so the page is mostly figures. The top card skips readings taken during breathing.

### Breathing
- New thin drawings in the circle show the nose (with thumb or finger for one side) and each shape of the mouth.
- Very fast breaths ring a soft bell instead of saying words.
- On the watch, HRV shows as a white dotted line across the breath line.

### Watch: Last readings
- Shows your 6 newest readings. A skipped reading is at the top only until a newer reading is taken, then it moves to the bottom.

### Watch
- A finished breathing exercise no longer stays on the watch's reading screen.

### Workout report
- Exercise names on the heart graph now follow warm-up, main workout and stretching.
- A new "Chest strap" section, also in the PDF: heart rate for each part, and how fast it came down afterwards.

### The chest strap leads
- When strap and watch measured together, the strap figure is large and counted; the watch figure sits small beside it and is shown in graphs as a hollow circle.
- The Both / Strap / Watch buttons are gone. Every reading says Strap, Watch or Camera.
- Sleep shows the strap's night HRV and lowest heart rate when it heard at least 80% of the night.
- Deleting a strap reading also deletes the watch reading taken with it, after telling you.
- The breathing exercise page has a "Measure HRV" switch above Start.

### Exercise, reading button and watch screen
- After you exercise, its report is at the top of Today, under your latest reading, and "Ready for exercise?" waits until the next morning.
- A line at the bottom of Today says when data last came in from the watch, strap or another app.
- One round button with all the ways to measure; the camera comes first when neither watch nor strap is connected. "Polar data" is now in Settings.
- Recent breathing cards have a "Measure HRV" switch.
- On the watch, every reading uses one screen with the time left, heart rate and an HRV line. Breathing during a reading adds a purple ring for the breathing time.

### Reading button with the chest strap
- The button counts 10 seconds while it looks for the strap. If there is none, it says so, counts 10 more, and measures with the watch only. Start now and Cancel are on both.
- If the watch is not ready it says why, with Try again.

### Today and History by time of day
- Today opens with one sentence and only the boxes that matter at that hour; the rest fold to one line, or sit under "More".
- Latest reading and every recent reading are compared with your 3, 7 and 30-day average for the same time of day.
- "Last 7 mornings" shows your usual for each weekday.
- History's day view now reads like Today. Breathing, exercise, heart graph and timeline fold to one line.
- The reading button uses the watch when no strap is found.

### After your second video
- Today opens with your latest reading. The morning questions come first only until you answer them, then move to the bottom. The faces are back, with the word beside them.
- Anything still waiting for enough days is no longer shown; it appears once there is a result.
- Today's breathing: the newest three, the rest behind "Show more".
- "Busy" with a normal HRV now says it is because your stress was high.
- Breathe: Recent always starts with the exercise you did last.
- During breathing: your mudra stays when you leave and come back. Tap it to see it large with how to hold it; tap again to make it small.
- Exercise settings: the normal ratio, and yours beside it when you change the seconds. Where "Slow down" or "Build up over days" is missing, the page says why.
- History opens on today each time.
- Heart rate graph: gaps say Charging, Off wrist or No heart data, and your walks are marked.
- New: steps and floors on Today and in History. Allow it once in Settings, Health Connect.
- Known limitation: the graph knows why the watch was off, not the exact minute.

### Ready for exercise, effort and notes
- Today: "Ready for exercise?" says Easy, Normal or Hard from the average HRV of your whole night, your week, sleep and yesterday's workout. Three readings in the day can move it one step; one reading never can. It starts after 14 nights.
- Today is shorter: what the advice is based on, and "Anything different yesterday?", open with an arrow. After you answer, only your answer shows.
- "How hard was today's exercise?" comes only after a workout today and goes after 4 hours. Answers are in words, not faces.
- Settings, How PulseHRV works: every rule with your own numbers, its source, and whether it is research or our choice. The round "i" beside a word opens it.
- History: one line on top instead of three, so more of the page shows. The bottom bar gets smaller while you scroll down.
- Fixed: heart rate missing at the start of a night or workout, and sleep stages that did not add up. Your sleep time may show a little shorter than before, because time awake was counted too low.
- Today: "Anything different yesterday?" One tap for late dinner, tea, travel and more, or your own words. "Fell asleep late" fills in by itself.
- Workout report: an effort score with your week, how long your HRV took to come back, and how far your pulse fell in the first minute.
- Notes, What helps you: after 30 mornings, which habits came before your better mornings.
- Known limitation: the pulse drop needs the watch's own exercise recording, ended right after the hard part.

### After your first test
- Today's main card shows your newest clear reading, also one taken while breathing (marked, without a verdict). It says why a newer one is not used (weak signal, watch off), or that nothing newer has arrived.
- Each daily question is asked once a day; your answer becomes an emoji. Tap the emoji only if you tapped wrong. "Rest day" added.
- Under today's breathing the line now says "Controlled breathing", not "Slow breathing".

### Fixed
- The reading button now uses the watch when the chest strap is not there.
- Today starts with the latest reading, then last night on one small graph (sleep stages, heart rate, HRV).
- New: HRV around this time of day for today, 3, 7 and 30 days, and the averages under each reading.
- "Ready for exercise?" shows until 1 pm. The "This morning" box is gone.
- A night recording now says how much of the night was captured and why there are breaks (More, Polar data).
- The app no longer stops by itself after many watch readings in a day (it stopped the night strap recording at 6 am).

### Strap and watch together
- The strap symbol is green when connected and grey when not.
- One reading shows the strap and watch figures side by side.
- "Progress of the day" and History can show Both, Strap or Watch, and list strap breathing and exercise recordings.
- Night graphs of heart and HRV; night recording runs as a two-week trial.
- A second icon, "Pulse Reading", starts a reading (also by voice: "Open Pulse Reading", not yet tried).

### Fixes after your first try
- The strap symbol always shows on Today; tap it to connect the strap the first time.
- One button takes the reading: the strap if it is set up and answers, otherwise the watch.
- A reading counts as the morning one only before 9 am.

### Strap symbol, night, new Today order, ECG, notes
- A chest-strap symbol beside the watch symbol on Today.
- The strap records the night by itself at 10 pm (switch on the Polar data page).
- Today: latest reading, advice, last 7 mornings, then sleep until 1 pm (after that it moves down), exercise, breathing, readings.
- Sleep and exercise show strap figures beside the watch's, or "Waiting for watch".
- Readings say when they follow exercise (2 hours) or waking, also in the PDF.
- "ECG trace" under More (not a medical ECG).

### One tap and Polar data
- With a strap set up, one tap on Measure starts the reading; if no strap answers, the watch measures alone. Other choices are under "More".
- "Polar data" (under More): every strap session with heart and HRV figures, and the beats to share.
- Watch, during breathing: one screen with time left, heart rate and two HRV lines (needs the watch update).

### Chest strap: breathing and exercise
- Breathing exercises use the strap when you wear it (after one strap reading); the watch records alongside and both averages are shown at the end.
- Measure button, "Exercise with the strap": heart rate, zones and how fast it settles. The strap replaces the watch's heart rate for that time in workout reports.

### Automatic readings
- If the watch has been silent for over 3 hours, opening the phone app now restarts its reading timer. The cause of the stop on 27 Dec is not confirmed.

### Polar H10 chest strap (first step)
- Measure button, "With the chest strap": finds the strap, shows live heart rate, takes a 3-minute reading.
- The watch starts at the same moment. Only the strap reading counts; the watch one is shown beside it to compare.

### Breathing settings
- "Change time or speed" replaces the gear on each practice page.
- Everything is on the settings page itself, including Reset to default; no more "More settings".
- "Get slower as you go" is now called "Slow down during this session".
- New "Build up over days": after 3 full sessions the in-breath grows by 0.1 s, out in proportion, up to the longest you choose (8 s unless changed; out-breath never over 16 s). Stopping early changes nothing. Only for practices without holds. Reset asks first.

### Daily record
- A card on Today: how you feel this morning, and how hard the exercise was (1 to 5). One tap each.
- Days you open Today are recorded on the phone and in your backup. No advice from it yet.

### Breathing
- Best pace (Breathe, My practice): a 10-minute test of five slow paces that shows which one moves your heart most. Nothing changes your pace unless you save it.
- After a slow practice you see how strongly your heart kept rhythm with the guide.
- Once a month, a card on your breathing, HRV and sleep beside the month before.

### Automatic readings
- Phone and watch each show a quiet card in the notification area after an automatic reading: HRV, heart and how you are. No sound or buzz. Allow notifications if the phone asks.

### Sleep report
- Today shows last night in two lines: score, hours, heart and HRV; then Deep, REM, Light and wake-ups.
- History, Sleep, Day is a full report: one long graph you slide sideways (stages, heart rate, your HRV readings, best recovery), heart rate wave, the week's scores, hours against the normal for your age, bed times, broken sleep, morning stress and tonight.
- "How this score is worked out" shows the sums. The score is PulseHRV's own, not Samsung's.
- A "This morning" page with advice for the day, the first hours awake and your resting heart rate.
### Features added
- Today: last night's graph, the same as History's night report, with heart rate, HRV, sleep stages and a sliding line (10 PM to 6 AM).
- Today: a card for the day's breathing practices, with the HRV taken during each.
- Workout report: exercise blocks start closed.
- Breathe: the mudra row scrolls through all 31 hand positions, with names.
- Breathe: 'For you now' looks at your reading, recent exercise, heart rate, blood pressure and time of day, and says why.
- Watch: home has two buttons, New reading and Last readings; auto readings can be turned off in the phone's Settings.
- New: four 'How to use PulseHRV' cards at first start and in Settings.
- Blood pressure: read from Health Connect if you allow it, only to hold back unsuitable exercises.
- Breathe: when pressure or stress is high, or a reading is off, the suggested exercise never holds the breath.
- With automatic readings off, the morning reading still follows its own switch.
- Breathing screen: the line now stays level until the first breath begins.

### Fixes
- The night graph now starts when you fell asleep and ends when you woke, not at 10 pm.
- History's day view shows last night once, in the Sleep card, not also in the list above it.
- Watch face: two new readings to choose from, your state in one word and your HRV (needs the watch app installed).
- A reading taken while breathing shows no normal or below-normal verdict; Back now leaves Select.
- History, PDF reports and the weekly summary no longer count readings taken while you were breathing slowly; they are still listed.
- PDF reports carry the PulseHRV icon and name at the top.
- An answered call pauses your breathing exercise; after the call it counts 3 seconds and starts again from the in-breath.
- Holds longer than 12 seconds show a flashing caution while you hold.
- Today's readings and night readings can be selected and deleted.
- The chosen hand position (mudra) now shows top left while you breathe, turning slowly; tap it to see how to hold it.
- Graphs show numbers on their points, including the night's highest and lowest heart rate.
- Breathing times now match on every screen, and your own seconds are saved as you change them (no name needed).
- New breathing setup: In, Hold, Out and Hold out on one screen, and "Get slower as you go".
- Breathing suggestions on Today and in notifications now follow the same blood pressure and no-breath-hold rules as "For you".
- Fitify import says "Everything is in" only when every week was read.
- Workout heart graph: exercise times now fit the length the watch recorded.
- Breathing tips no longer contradict the step on screen.
- The reading countdown stays readable as the water rises.
- History Month: bars stay level with large text.

### Changed
- Graphs show their numbers on the points: every point on short graphs, the highest and lowest on long ones.
- Breathing: the hand position stays small in a corner during the practice and turns further to show the hand from both sides.
- History, Day: the calendar is one week in a row with arrows; "Pick date" opens any day. Today's graph stops at the present time. Readings are closed until tapped.
- Sleep report: heart rate, HRV and sleep stages are in one chart.
- Today's workout card is shorter: the body figure and muscles are in the workout report. (23 December): History
- Day, Week and Month, with Sleep in the drop-down instead of a Night tab.
- A day shows a short note (top 5), then cards in the order of the time of day. HRV readings are in one card. Breathing practices sit side by side.
- Week and Month add totals, sleep hours, and "Read more" for exercise, breathing and what moves your HRV.
- The workout report keeps its back arrow in view and names the exercise above the graph. Tabata sets are shown back to back.
### Added (23 December)
- Breathing: each exercise opens on its own page with Start, a settings wheel, and sections that open and close.
- Breathing: a simpler settings screen (how long, pace, measure HRV). The mudra is now chosen after Start, then the 5-second count begins.
- Breathing: with the watch on, HRV of the last minute shows as a curve while you breathe and is kept with that practice only. It does not change your daily HRV or trends.
- Watch: during a practice, a screen with the breath step, heart rate, HRV and Pause; a marker on the watch face leads to Reading or Breathing.
### Changed
- Watch breathing screen now matches the phone: Inhale/Hold/Exhale with seconds, a moving breath line, a ring showing overall progress, heart rate and Pause.

### Fixed (after 1.3.2)
- History: Back from the sleep report returns to the day you were on.
- After breathing with HRV (or a reading alongside), the app no longer asks to check your HRV.
- Watch: the marker on the watch face now appears for every breathing practice, also with HRV off.
- Watch: Pause and Stop now work during a practice, and the low watch battery warning now reaches the phone.
- Settings, Age and sex: "Allow weight and height" no longer stays there doing nothing after you have allowed it, and PulseHRV can now ask to read a weight or height saved more than a month ago.
- Breathing practice: the line ends with the last breath of the last set, with no flat line after it.

### Added (after 1.3.2)
- History: a drop-down to see All, HRV, Breathing or Exercise (blood pressure later). Week and Month also show your breathing and exercise minutes, with a day-by-day list.
- Four heart-rate cards, all read the same way: Day, Sleep (line coloured by sleep stage), Workout (line coloured by zone, exercise names and rounds) and Breathing. One slider under each moves along the graph, and wider graphs swipe sideways.
- Breathing practices now keep the heart line from the watch, so new practices show it on the Breathing card.
- Workout report: the heart rate graph now shows a numbered band for each exercise, repeated round by round when you have several sets; slide to see which exercise and which round. Exercise times are estimated.
- Fitify: a line under the Import buttons says how far back "All workouts since 2023" has read, and "Show past imports" lists each run: when it started and ended, why it stopped, and what it read. A run cut off by the phone says so.

### Added (1.3.2)
- Fitness (VO2 max) in the workout report and its PDF. It shows a value that a watch or app has measured and shared through Health Connect; otherwise a rough estimate from your morning pulse and age, marked "about".

### Changed (1.3.2)
- "What research shows" now appears only for exercises that were studied themselves. It is gone from 11 exercises (for example Stress Relief, Deep Calm, Lung Builder, Bright Morning). Mudras already had none.
- The workout PDF has a new look: totals with symbols, the body front and back shaded by how hard each muscle worked, heart-rate zones as a coloured bar, and a symbol for each exercise (push, legs, hips, core, back, cardio, stretch).

### Changed
- The workout card on Today (and in History): totals with symbols, a time bar of the workouts, a small body with the three muscles worked most.

### Fixed
- Automatic readings no longer come out empty when the watch's own beat list is missing; the phone no longer wakes the watch every 16 seconds; the watch app no longer stops when a reading starts as it closes.

### Features added
- First start: a short note and three questions (your watch, your workouts, your age). PulseHRV then shows only what fits: no watch screens without a supported watch, no workout cards without workouts.
- Today: the date with a watch symbol beside Settings; the latest clear reading on top, "This morning" in its own line (when the 7 am reading was missed, the next clear one stands in and says why); last 7 mornings above last night; "Readings not taken" with the time and reason of each (0 ms and poor-signal readings are never in a graph); "Soon after your workout"; the time rides on the slider; only today's workouts.
- Workout report: Fitify totals, muscles worked 1 to 5 on a body picture, heart rate and its zones from Samsung Health, every exercise with its sets, and a PDF.
- Breathe: Recent practices on top with Start that begins at once, your own length everywhere, last done and times this month.
- Practice: 5 seconds to get ready with the hand position; a new live screen (the word and seconds still, the moving cue, time done and time left, a beating heart, a tip that fills as you breathe out, one row of buttons); a soft bell and two light taps when it ends (both can be turned off).
- Adjust breath: Easy, Standard and Deep keep the proportion; Advanced sets each part on its own. Practices with sets: change any step, any number of sets, "+ 1 set" during the practice. Stress Relief: the pause grows 0, 1, 2 … 8 s, then stays at 8, 25 breaths; you set where it starts, grows and stops.
- Settings: My watch (choose your model), Watch battery (a 9 pm reminder below 40 %, both can be changed), Workout apps (Fitify, and any app that shares with Health Connect, added by its Play Store link), Background sound closed until tapped with 6 water sounds and 3 music, Send feedback.
- History: swipe between Day, Week, Month and Night; Day has a calendar where each date shows HRV, sleep, breathing and exercise, and the day told in order; earlier workouts live here.
- The reading shape fills with water as the reading goes on. Light taps on tabs, choices, steppers and Start.
- Watch: a reading and a practice running together show side by side; tap to pick one. The evening battery message, and the two taps when a practice ends.
- Mudras: only the line figure, no background, in both themes; on the mudra page and before a practice the hand turns slowly.
- "All workouts since 2023" at the end of Today reads your whole Fitify record, week by week. It starts with a 5-minute test, can be stopped at any time and goes on from there. It also notes which muscles each exercise uses (shown later).
- Swipe left or right to move between Today, Breathe and History, and between the 31 mudras.
- Today shows last night from Samsung Health: sleep and wake time, hours slept, time awake, and deep, REM and light sleep.
- Import from Fitify is at the end of Today. It now reads every exercise; workouts that were cut short are read again.
- The backup now also holds your sleep nights and Fitify workouts.
- "Show heart rate" in a practice shows only the number from the watch. No reading starts and nothing is saved.

### Changes
- Morning Wake-Up is now 2 sets of 35 breaths: 8 of 2 s, 2 boxes of 7 s, 10 of 1.5 s, 3 boxes of 9 s, 10 of 1 s, 2 boxes of 11 s.
- "All hand positions" opens the mudras, on the Breathe tab and on the practice setup screen (was "All mudras" and "All 31").
- The 31 mudra pictures are on white in the light theme and on black in the dark theme.
- Today shows your latest 5 readings; "Show more" opens the rest.
- A breathing group, such as Calm, shows only its own exercises.
- Back returns to the place you left, in every tab, list and in Settings.
- A changed length, pace, rounds or mudra is kept for next time even if you did not start the practice.

### Fixes
- Today no longer says "Watch not connected" after the app opens while the watch is connected.
- The automatic hourly reading no longer covers the phone screen. The full measuring screen opens only when you tap Measure; otherwise the time left shows on Today and in the bar.
- Month: the dates under the chart no longer run into each other.
- History charts: a number at a low point sits under its dot, so the line does not cross it.
- A reading that was not clear no longer shows words for recovery, stress, balance or Energy. The raw numbers are still under Advanced.

### Features added
- Sudarshan Kriya in Breathe: slow 15, medium 14, fast 14 breaths, two rounds, then 10 slow. You can change the breaths and rounds, and add a 5-minute rest with music.
- A page for each of the 27 breathing exercises: benefits, how to do it, what research shows with links, and who should be careful.
- All 31 mudras with their pictures, benefits, steps and cautions.
- Calm music during a practice: Ocean waves (default), Soft chords, Tanpura or Singing bowls. Listen and choose in Settings.
- The voice says one clear word: Inhale, Hold in, Exhale, Hold out. "Add cycle" beside Pause makes the practice longer.
- Silent night: automatic readings between 10 PM and 6 AM do not vibrate or light the watch, and the phone stays quiet. On by default.
- Each reading has a ⋮ menu: View PDF, Download PDF, Recalculate, Delete.

### Changes
- During a practice the line moves from right to left, and the cue moves up and down with it.
- History has four views: Day, Week, Month and Night. Week and Month use your morning readings; you can change this in Settings.
- The reading page shows Recovery, Stress and Balance first. Everything technical is under Advanced.
- Settings is one short list in groups. Details open on their own page.
- The morning reading is now 3 minutes, the same as your other readings. The charts mark the day it changed.

### Removed
- The 90-day view, the 0 to 100 summary scores and the setting for who starts automatic readings (it had no effect).

### Changes
- New Today screen: one result for the day with one short sentence, your HRV on your normal range, the last 7 mornings, today's readings as a plain list, the day's charts, and your sleep and walk. It replaces the long Feed.
- One answer everywhere: the app uses only four words (Recovered, Balanced, Busy, Strained), from one rule, on Today, in History, in the PDF and on the home-screen widget.
- Morning readings are compared with your mornings, daytime readings with your daytime and night readings with your nights. Before there are enough of one kind, all your readings are used.
- A breathing exercise is suggested on Today only after a reading below your normal. It goes away once you tap it or scroll past it.
- Three tabs in a floating bar (Today, Breathe, History) with a Measure button beside it. Settings is now the gear at the top of Today.
- Sleep shows the time you slept, not the time in bed.
- Softer colours in light and dark.

### Removed
- The exercise block and the PDF of the whole day are no longer on Today. The day PDF is still in History.

### Changes
- App icon updated to your newest design (textured red heart with "HRV"), on the phone and the watch.

### Improvements
- The Take reading button hides on Settings and slides out of the way while you scroll down.
- Times in the daily summary now read "1:03 PM", the same as everywhere else.
- The phone screen stays on during a reading.
- No more cut-off labels in Settings, Compare methods, the 7/30/90 days buttons and reading cards.
- Trend bar charts show dates underneath; the About card shows the app version.

### Features added
- Camera reading: tap the small camera button, rest a fingertip on the phone's back camera and flash, and get an HRV reading in 2 minutes. "Camera and watch together" takes both at once (3 min) and shows them side by side. Camera readings are labelled "Phone camera" and are not used for your personal normal yet.
- New "300-beat reading" on the watch (swipe down for actions). It stops when 300 clean beats are counted, and the watch and phone show the beat count as it climbs.

### Changes
- New app icon: a flat red heart with a pulse line, on a dark background. It also follows your wallpaper colours when themed icons are turned on.
- New app icon from your design: a shiny red heart with "HRV" and a pulse line. The phone shows it with the rings, and the watch shows the heart alone.

### Features added
- The watch tile now shows your last 7 days of Energy as small bars, and its button matches the app ("Take reading"). The bars fill in from your next reading.

### Changes
- Each reading card now says how trustworthy it is, e.g. "236 clean beats · 99% clean · High precision".

### Features added
- Today's Summary now shows your last 7 days as bars, with days below your normal in amber and a sentence counting your good days.

### Changes
- The Trends chart now shades your normal range for HRV and heart rate; days outside it on the worse side get a larger amber dot.

### Features added
- Each reading card now shows a shaded "your normal" band from your last 30 days, with a dot for this reading and the words within, above or below your normal. It appears once you have 7 good readings.

### Features added
- New tags: breakfast, lunch, dinner, nap, sleep, pranayam. A tagged reading now gets one plain sentence, e.g. "After pranayam, your rest-and-digest side is working well."
- The beat chart and method comparison are now under "Advanced" in a reading's details, so the summary comes first.

### Changes
- Text across the phone app now uses one set of sizes, so screens look consistent; the smallest text is a little larger and easier to read.

### Features added
- New watch look, from Devasy's design: the Energy score fills a ring round the edge with its word and
  shape, and one big "Take reading" button at the bottom. Swipe down (or turn the bezel) for Exercise,
  phone link, auto readings and the latest reading. After a reading the watch shows the result; a poor
  reading says "Try again" instead of a number; "Can't measure" now stays until you tap OK.
- A reading's "Read more" sheet now has "Compare methods": the same reading worked out three
  ways (Samsung's beats, Samsung's beats with strict cleaning, and our own beat finder on the
  raw pulse signal), with RMSSD, SDNN, heart rate and share of beats kept for each.
- Each proposed change now shows pictures of the phone screens it changes (before, after,
  and what is different), so you can see it before installing.
- The pictures now include the watch screens too.
- **Reports** on the phone: a trend card for each measure (score, HRV, heart rate, stress,
  breathing) over 7, 30 or 90 days, with a plain verdict and the change since the last period.
- Recovery, Calm and Readiness summary scores.
- The phone learns your own normal range on the phone itself (nothing is uploaded) and says
  "learning, X more days" until it has 14 days of readings.
- A PDF report for a whole period: summary page, one section per measure, and every reading.
- New watch screens: your latest state with an Energy ring, a teal "Take reading" button,
  and clear screens when a reading is refused, during exercise and for the latest reading.
- While a reading or exercise runs, the watch face shows the countdown or exercise time.

### Fixes
- Breathing rate now shows your real breathing rate. Before, it showed 6.0 breaths a minute on
  almost every reading, because a slow blood-pressure rhythm was mistaken for breathing. It shows
  "n/a" when it can't be measured (very short readings, or breathing slower than 9 a minute).
- HRV (RMSSD) is no longer pushed up by occasional slightly early heartbeats. The watch now
  spots them the way Kubios does; before, such beats could make HRV read 25–90 % too high. Now it
  is within about 2 % on average (a single reading can still be up to about 10 % off; beats less
  than about 5 % early can't be told from normal variation).
- The Stress score no longer jumps when a single odd heartbeat slips into a reading.
- All your older readings that have their heartbeats saved are recalculated with the new maths
  the first time the phone app opens, so old and new readings compare fairly. Expect small
  changes in past HRV and Stress values; a few may now show "n/a" for breathing or be marked
  low quality. Readings from before beats were saved keep their old values.
- LF and HF power are now in real ms² units, the same as Kubios. The numbers are much smaller
  than before; the LF/HF balance ratio hardly changes. Energy keeps the same scale.
- Readings taken at night or while the phone is away are no longer lost: the watch keeps
  each reading until the phone has it.
- Readings are saved even when the phone app is closed.
- The morning reading now takes 2 minutes, so it is no longer marked "low quality" and your
  morning baseline can form.
- If the watch skips an automatic reading (charging, off the wrist, low battery), the phone
  shows that it was skipped and why.
- Restarting the watch no longer starts a reading by itself.
- SDNN (heart-rhythm variation) is now calculated the standard way, so it can be compared
  with published values. Older readings keep their old value unless you open the reading's
  beat details and tap "Recalculate".

### Changes
- AI assistants now follow one shared rulebook (`AGENTS.md`), keep one change open at a
  time, and record every decision in `docs/LEDGER.md`.

### Known limitations
- An irregular heart rhythm (such as atrial fibrillation) is not detected yet: the app still shows
  numbers for it, and they are not meaningful. A warning is planned.
- Breathing slower than 9 breaths a minute (for example pranayama) can't be measured from a
  2–3 minute reading: it looks the same as the body's blood-pressure rhythm.
- The weekly summary notification is built but will not appear yet: the app never asks for
  permission to show notifications. This is the next fix.
- The Reports screen can call a reading "Low" while the home screen calls it "Balanced": it
  uses its own cut-offs and its own "normal" range. One shared set is planned.
- Making a 90-day PDF or exporting a backup can make the phone pause for a moment.
- When the phone app is closed, a reading started on the watch still shows no notification
  on the phone (the reading itself is saved).
- See `docs/CODE_REVIEW.md` for other known problems (leftover Wi-Fi code, background
  permissions).
