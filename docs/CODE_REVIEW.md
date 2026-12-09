# PulseHRV code review

**Reviewed tree:** branch `claude/project-thread-24ljn1` (PR #3). It is 47 commits ahead of `main` and contains the other open PRs. All paths are relative to the repo root. Line numbers refer to that branch. `main` is stale; findings that only applied to `main` and are now fixed are listed in "Fixed since the initial commit" at the end.

Abbreviations:
- `PSS` = `wear/src/main/java/com/pulsehrv/app/PulseSensorService.kt`
- `TR` = `app/src/main/java/com/pulsehrv/app/mobile/TelemetryRepository.kt`
- `MHR` = `app/src/main/java/com/pulsehrv/app/mobile/MeasurementHistoryRepository.kt`

Effort: S = under 2 h, M = half a day to 2 days, L = more than 2 days.

**Status update 2026-12-09 (PR #8, branch `claude/project-thread-24ljn1`):** C1, C2, C3, C9 and
the SDNN finding are **fixed on this branch** (commit ids below, as on the branch after its
rebase onto `main`). Each is marked in place. They still need the on-device checks listed in
`docs/LEDGER.md` (2026-12-09 entry). The rest of this review is unchanged.

---

## Summary (plain language)

1. The app has improved a lot since the first commit:
   - Real beat intervals now come from the Samsung Health Sensor SDK.
   - A proper beat filter and quality gate were added.
   - Data is stored in a Room database.
   - The fake chart data is gone.
   - There is CI and a few unit tests.
2. The biggest remaining risk is **losing readings** *(fixed on the PR #8 branch, see C1 and C2)*:
   - The watch sends each reading once and never stores it.
   - The phone can only save a reading if the app's main screen has been opened since the phone process started.
3. Leftover "direct Wi-Fi" code and a 4-second ping loop still run on the phone. They wake the watch, use battery and accept unauthenticated data from the local network.
4. Two features cannot work as designed *(both fixed on the PR #8 branch, see C3 and C9)*:
   - The 60-second **morning reading** typically fails the quality gate at resting heart rates (it needs at least 100 clean beats), so in practice the morning baseline never forms.
   - The phone never receives the "watch is charging / not on wrist" message, because that path is missing from the phone manifest.
5. The HRV maths:
   - RMSSD and pNN50 are now standard.
   - "SDNN" is still not real SDNN *(fixed on the PR #8 branch in `27e0251`)*.
   - LF/HF power is not in standard units.
   - Energy and Stress are invented scores and should be labelled that way.

---

## Critical

Ordered by impact. C1–C3 can lose health data; C4–C6 waste battery or let other apps or devices act on the user's data.

### C1. The watch never stores a reading; if the send fails, the reading is gone
> **FIXED on branch `claude/project-thread-24ljn1` (PR #8), commit `4e0f435`.** Every finished
> reading is also stored as a Data Layer item `/pulse_session/<id>` (`SkipLog.storeSession`), which
> Play Services delivers when the phone is next reachable, including in battery-saver mode. The
> phone saves it once (by id) and deletes the item. Differs from the fix below: no separate file
> outbox on the watch; the Data Layer item is the stored copy. On-device check still pending.

- **Where:**
  - `PSS:682-716` (`finishMeasurementSession`), `PSS:788-795` (`dispatchSession`), `PSS:926-941` (`sendWearableMessage`).
  - `PSS:103`: `lastSession` exists only in memory.
- **What's wrong:** each finished reading is sent once with `MessageClient.sendMessage`. The result is never checked and nothing is retried. The reading is not sent at all when the user turned on the watch's "disconnect from phone" battery saver (`isMobileConnected == false`, `PSS:693`). Nothing is written to disk on the watch.
- **Why it matters:** readings are lost:
  - out of Bluetooth range,
  - while the phone is rebooting,
  - in battery-saver mode,
  - whenever Play Services drops a message.

  Night readings are the most at risk.
- **Fix:**
  1. Keep a small on-watch queue: one JSON file per reading in `filesDir/outbox/`.
  2. Send with `DataClient.putDataItem` at path `/session/<id>`, which is synced and survives disconnection.
  3. The phone deletes the data item (or sends an ack) once saved.
  4. The watch then removes the file.
  5. In battery-saver mode, queue the reading and send it on reconnect.
- **Effort:** M

### C2. On the phone, readings are dropped unless MainActivity has run in the current process
> **FIXED on branch `claude/project-thread-24ljn1` (PR #8), commit `96771dd`.**
> `MobileWearableListenerService.onCreate` calls `MeasurementHistoryRepository.init`, so readings
> that arrive while the app is closed are saved to Room. **Still open:** fix steps 1 (an
> `Application` class, so `TelemetryRepository` also gets its context and the phone notification
> works) and 2 (Flow-based repository, A6). On-device check still pending.

- **Where:**
  - `app/src/main/java/com/pulsehrv/app/mobile/MainActivity.kt:63` is the only caller of `TelemetryRepository.init`, which in turn calls `MeasurementHistoryRepository.init` at `TR:70-75`.
  - `MHR:56`: `dao()` returns `null` when `appContext` is null.
  - `MHR:64-79`, `MHR:282-284`.
  - `app/src/main/java/com/pulsehrv/app/mobile/MobileWearableListenerService.kt:27-36`.
- **What's wrong:** when the phone process is killed (normal overnight), Play Services starts `MobileWearableListenerService` in a fresh process for each incoming reading. `appContext` is null, so:
  - `addSession` only updates an in-memory list;
  - `dao()?.upsert(...)` and `saveIbis` are silent no-ops;
  - Health Connect, the widget and Drive are skipped.

  The reading disappears when the process dies again.
- **Why it matters:** this is likely the main cause of "missing night readings".
- **Second problem in the same code:** `loadSessions()` (`MHR:251-280`) replaces `_sessions.value` with the database contents. A reading that arrives while loading is saved, but it vanishes from the screen until the next restart.
- **Fix:**
  1. Add `class PulseHrvApp : Application` that calls `MeasurementHistoryRepository.init(this)` in `onCreate`, and also sets `TelemetryRepository`'s application context (split today's `TelemetryRepository.init` so the context is set without starting the Wi-Fi client/watchdog). Otherwise `TelemetryRepository.appContext` stays null: watch-started readings show no phone notification and `cancelRemote180s()` does nothing.
  2. Make the repository read from Room as a `Flow` (`@Query ... Flow<List<SessionEntity>>`) instead of holding its own list.
  3. Start the Wi-Fi client and watchdog nowhere (see C4).
- **Effort:** S (Application class); M (Flow-based repository)

### C3. Morning readings at resting heart rates fail the quality gate, so the morning baseline practically never forms
> **FIXED on branch `claude/project-thread-24ljn1` (PR #8), commit `6600bc4`.** The morning reading
> is now 120 s (`MorningReading.DURATION_SEC = 120`), the second fix option below. Not done: the
> duration-aware gate and its unit test; exercise segments stay low quality (accepted). Below ~55 bpm
> with several rejected beats, a reading can still fall under 100 beats. On-device check still pending.

- **Where:**
  - `wear/src/main/java/com/pulsehrv/app/MorningReading.kt:15` sets `DURATION_SEC = 60`.
  - `shared/hrv/com/pulsehrv/app/IbiArtifactFilter.kt:51,103` sets `MIN_VALID_IBI_COUNT = 100`.
  - `PSS:688` only updates the tile score for good readings.
  - `app/src/main/java/com/pulsehrv/app/mobile/ReadingInsights.kt:46-48,65` filters out low-quality readings before picking morning ones.
- **What's wrong:** 60 s at a resting 55–70 bpm gives 55–70 beats, below the 100-beat minimum, so at typical resting rates the reading is `isLowQuality = true`. (The countdown can run slightly past 60 s, so a clean reading near 100 bpm may just pass, but that is not a resting morning value.) As a result, for normal mornings:
  - it is excluded from the baseline, the widget, Health Connect, the PDF averages and the tile;
  - `fromMorning` (3 morning readings needed) practically never becomes true.
- **Same problem for exercise:** the 30 s segments (`PSS:96, 757`) are always low quality. That matters less, because exercise readings are already excluded.
- **Fix (pick one):**
  - Make the quality gate depend on duration: for example, at least 0.8 × expected beats, and at least 40 beats.
  - Or make the morning reading 2–3 minutes long. Clinical "orthostatic/morning" protocols generally use 1–5 min; 2 min is a good compromise.
  - Add a unit test: "a clean 60 s series at 60 bpm is not low quality".
- **Effort:** S

### C4. Leftover Wi-Fi/TCP code and a 4-second ping loop: battery drain and data injection
- **Where:**
  - Phone TCP client: `TR:236-290`, `TR:313-318`. It connects to the hard-coded `192.168.137.122:8888` every 3 s, forever.
  - Phone watchdog: `TR:203-234`. It runs every 4 s; after 15 s without data it sends `/pulse_command_connect` to the watch.
  - Watch TCP leftovers: `PSS:68-70, 945-959, 1040-1042`. The server socket is never opened, so this is dead code.
- **What's wrong:**
  1. The watch no longer runs a TCP server, so the phone loops connection attempts for as long as its process lives.
  2. While the phone app is alive and the watch is idle (no telemetry), the watchdog sends a command every 4 s. Each command makes the watch start a foreground service, broadcast its state and stop (`WatchWearableListenerService.kt:62-72` → `PSS:166-171`). That costs battery on both devices.
  3. Any device on the same Wi-Fi network that takes that IP can push `SESSION_RECORD:{...}` lines. They are saved as genuine readings and written to Health Connect (`TR:260-267`).
- **Fix:**
  - Delete the TCP client, the TCP leftovers on the watch, and the watchdog.
  - Use `CapabilityClient`/`NodeClient` only when a screen is visible, at most once per minute.
- **Effort:** S

### C5. Exported watch components let any installed app start, stop or reconfigure readings
- **Where:** `wear/src/main/AndroidManifest.xml:36-39` (`PulseSensorService`, `exported="true"`) and `:53-60` (`HourlyMeasurementReceiver`, `exported="true"` with a custom action).
- **What's wrong:**
  - Neither component needs to be reachable from other apps. Internal `Intent`s, the `PendingIntent` used for the alarm, and the tile/complication all work with `exported="false"`.
  - `BOOT_COMPLETED` is a protected broadcast, so it still reaches a non-exported receiver.
- **Why it matters:** any app on the watch can:
  - start readings, which turns on the heart-rate LEDs (battery),
  - cancel readings,
  - toggle the hourly schedule or the phone connection.
- **Fix:** set `android:exported="false"` on both. Keep exported only on the listener, tile and complication services; they are protected by system permissions.
- **Effort:** S

### C6. Health data copied to shared storage, plus an over-broad FileProvider
- **Where:**
  - JSON backup written to public `Documents/PulseHRV`: `MHR:182-222`.
  - Backups read back from there: `MHR:225-243`.
  - PDFs written to `Downloads/PulseHRV`: `app/src/main/java/com/pulsehrv/app/mobile/PdfReportGenerator.kt:631-646`.
  - FileProvider: `app/src/main/res/xml/file_paths.xml:6` (`<external-path path=".">`).
  - Backup settings: `app/src/main/AndroidManifest.xml:21` and `wear/src/main/AndroidManifest.xml:25` (`allowBackup="true"`).
- **What's wrong:**
  - Every export also drops the full health history in a public folder, which any app with storage access can read.
  - The FileProvider can share any file on external storage.
  - On Android 8–9 (`minSdk 26`), the pre-Q code paths (`MHR:213-217`, `PdfReportGenerator.kt:646`) write to public directories without `WRITE_EXTERNAL_STORAGE`. They throw, and the user sees an error.
  - On Android 11+, `listLocalBackups` cannot list files in `Documents/PulseHRV` that the app created before a reinstall.
- **Fix:**
  - Keep backups and PDFs in app-private storage and share them through the FileProvider.
  - Use the Storage Access Framework (`CreateDocument` / `OpenDocument`) when the user explicitly wants a file somewhere.
  - Restrict `file_paths.xml` to `files-path backups/` and `cache-path reports/`.
  - Decide explicitly whether Android cloud backup of the health database is wanted. If not, use `dataExtractionRules` to exclude it.
- **Effort:** M

### C7. Google Drive: an extra scope, a new file on every change, and a deprecated sign-in API
- **Where:** `app/src/main/java/com/pulsehrv/app/mobile/GoogleDriveBackupManager.kt`:
  - `:54-56` and `:100`: requests `drive.file` in addition to `drive.appdata`.
  - `:142-149`: `queueAutoSyncIfEnabled` is called after every add and delete (`MHR:78, 102`).
  - `:151-185`: each call uploads a **new** file containing the full history.
  - `:12-15, 95-102`: uses `GoogleSignIn`, which Google has deprecated.
- **Why it matters:**
  - With 24+ readings a day, appDataFolder collects thousands of growing files. That uses the user's Drive quota, and listing or restoring gets slow.
  - `drive.file` is not used (everything goes to `appDataFolder`), yet it widens the consent screen.
  - The deprecated sign-in API will eventually stop working.
- **Fix:**
  - Request `drive.appdata` only.
  - Keep one rolling file and `PATCH` it (`uploadType=multipart` on `files/{id}`), plus at most one dated snapshot per day; delete snapshots older than 30 days.
  - Run the upload as a `WorkManager` job with a network constraint.
  - Move to `Identity.getAuthorizationClient(...).authorize(...)`.
- **Effort:** M

### C8. Charging during a reading is not detected (battery receiver never registered)
- **Where:** `PSS:110-114` defines `batteryReceiver`; `PSS:1031` unregisters it; nothing ever registers it.
- **What's wrong:**
  - `isCharging` is only refreshed when a reading starts (`PSS:253`, `PSS:184`).
  - The mid-reading check `if (isCharging || ...)` at `PSS:509` and `PSS:747` therefore never fires for a charger plugged in mid-reading. The "Charging Override" block at `PSS:317-328` is effectively dead.
  - In practice, the off-body sensor usually ends the reading when the watch goes on the dock, so the impact is moderate.
- **Fix:** register `batteryReceiver` for `ACTION_POWER_CONNECTED`/`ACTION_BATTERY_CHANGED` in `startMeasurement180s` and `startExerciseMode`; unregister it in `stopServiceCleanly`.
- **Effort:** S

### C9. Phone never receives "watch is charging / not on wrist"
> **FIXED on branch `claude/project-thread-24ljn1` (PR #8), commit `4e0f435`:** the phone manifest
> now has a `/pulse_start_rejected` filter. On-device check still pending.

- **Where:**
  - The handler exists at `MobileWearableListenerService.kt:38-40`.
  - The manifest filters at `app/src/main/AndroidManifest.xml:64-98` list only `/pulse_telemetry`, `/pulse_session_record`, `/pulse_disconnect` and `/pulse_hardware_state`.
- **What's wrong:** a `WearableListenerService` only receives paths that match its intent filters. `/pulse_start_rejected` is not listed, so `TelemetryRepository.onStartRejected` is never called. The banner in `MainScreen.kt:105` never shows.
- **Fix:** add an intent filter with `pathPrefix="/pulse_start_rejected"`. Simpler: use one filter with `pathPrefix="/pulse_"`.
- **Effort:** S

### C10. Background readings may run without heart-rate access
- **Where:**
  - `wear/src/main/AndroidManifest.xml:6-7` declares `BODY_SENSORS_BACKGROUND`.
  - `wear/src/main/java/com/pulsehrv/app/WearMainActivity.kt:149-154` only requests `BODY_SENSORS` and `POST_NOTIFICATIONS`.
- **What's wrong:**
  - Auto readings start a `health` foreground service from an alarm while the app is in the background.
  - On Wear OS 4/5 (API 33/34), `BODY_SENSORS` is a while-in-use permission. Without `BODY_SENSORS_BACKGROUND`, sensor access from a background-started service can be refused.
  - Whether the Samsung SDK enforces this as well depends on the firmware. **Verify:** check a night reading's `rawIbiCount`. If auto readings often have 0 beats while manual ones are fine, this is the cause.
  - Wear OS 6 (API 36) replaces these with `health.READ_HEART_RATE` / `READ_HEALTH_DATA_IN_BACKGROUND`. They are declared already, but only take effect when `targetSdk` is raised.
- **Fix:** after `BODY_SENSORS` is granted, request `BODY_SENSORS_BACKGROUND` in a second step with an explanation screen, as Android requires.
- **Effort:** S

### C11. Unsynchronised list shared between threads (crash risk)
- **Where:** `PSS:61` (`sessionHeartRates`, a plain `ArrayList`).
- **What's wrong:** the list is written from:
  - the countdown coroutine on `Dispatchers.Default` (`PSS:528`, `PSS:752`, `PSS:768`);
  - `dispatchCurrentTelemetry` (`PSS:427-429`), which also runs on the main thread from sensor callbacks via `broadcastHardwareState`.

  It is read in `buildSessionFromEngine` (`PSS:615-617`). Other fields (`currentHeartRate`, `isCharging`, `isOnBody`, `isMeasuring180s`, `remainingSeconds`) are shared the same way without `@Volatile`.
- **Why it matters:** a `ConcurrentModificationException` in `average()` at the end of a reading kills the service and loses the reading.
- **Fix:**
  - Confine all state changes to one thread: `Dispatchers.Main.immediate`, or a single-thread dispatcher used by the sensor callbacks too.
  - Or use `Collections.synchronizedList` and `@Volatile` for the flags. Note: a synchronized list only protects single calls, not iteration. `average()`, `minOrNull()` and `maxOrNull()` (`PSS:615-617`) must run inside `synchronized(list) { ... }` or on a snapshot (`synchronized(list) { list.toList() }`).
- **Effort:** S

### C12. Phone notifications are never allowed on Android 13+
- **Where:**
  - `app/src/main/AndroidManifest.xml:16` declares `POST_NOTIFICATIONS`; there is no runtime request anywhere in `app/`.
  - `targetSdk 35` (`app/build.gradle.kts`).
  - `app/src/main/java/com/pulsehrv/app/mobile/MobileSessionNotificationService.kt:25-37` swallows all exceptions.
- **What's wrong:**
  - On Android 13+ the "reading in progress" notification is silently hidden.
  - Starting the `dataSync` foreground service while the app is in the background is blocked on Android 12+. The exception is swallowed, so nothing crashes, but nothing shows either.
- **Fix:**
  - Request the permission on first run (with Health Connect onboarding).
  - Only start the service when the app is visible; otherwise post a normal notification.
- **Effort:** S

---

## Architecture problems

| # | Finding | File:line | Why it matters | Fix | Effort |
|---|---|---|---|---|---|
| A1 | **God files remain.** `SettingsView.kt` 1083 lines, `PSS` 1048, `PdfReportGenerator.kt` 700, `FeedView.kt` 633, `WearMainActivity.kt` 630, `MainScreen.kt` 533. `MainActivity` itself is now small (75 lines). | listed files | Every change touches a huge file, and AI-assisted edits in them often break unrelated parts | Split by section. Settings: Measurement / Morning / Backup / Health Connect / About. `PSS`: `MeasurementController` (pure state machine), `SensorHub`, `TelemetrySender`, `ExerciseController`. Move code only, no logic changes. | M |
| A2 | **Duplicated model classes.** `MeasurementSession` and `TelemetryPacket` exist in both `wear/.../` and `app/.../mobile/`; the phone copy has extra fields (`tags`, `isMorning`, `isExercise`). Message path strings are copy-pasted on both sides. | `wear/src/main/java/com/pulsehrv/app/MeasurementSession.kt`, `app/src/main/java/com/pulsehrv/app/mobile/MeasurementSession.kt`; paths in `TR`, `SettingsView.kt:211,242,296,344`, `WatchWearableListenerService.kt` | A field renamed on one side silently turns into `0` on the other (Gson ignores unknown fields). C9 is this kind of bug. | Move the models and a `DataLayerPaths` object into the shared code (see the module plan). Keep JSON names identical. | M |
| A3 | **`shared/hrv` is a source folder, not a module.** Both apps add it via `sourceSets.srcDir`. Its only test, `wear/src/test/.../IbiArtifactFilterTest.kt`, runs only when the Samsung AAR secret is present in CI (`.github/workflows/build-apk.yml:49-68`). | `app/build.gradle.kts`, `wear/build.gradle.kts`, CI | The most important maths is not tested on every push | Make `:core:hrv` a plain Kotlin/JVM module and move the test there | S |
| A4 | **Global mutable settings.** `IbiArtifactFilter.medianTolerance` and `rmssdClipMs` are `@Volatile var`s on an `object`, changed from the listener service (`BeatFilterSettings.kt:20-31`). | `shared/hrv/.../IbiArtifactFilter.kt:47,50` | Hidden state: the same input gives different results depending on what ran before; tests can interfere with each other | Pass a `FilterSettings` value into `filter()` (the phone's `ReadingRecalc` already does) | S |
| A5 | **No ViewModels.** Screens read global `object` repositories directly; the watch UI polls static fields every 500 ms. | `app/.../MainScreen.kt`, `FeedView.kt`; `WearMainActivity.kt:160-175`; `PSS:99-105` (`companion object` state) | State is lost on process death; the polling loop wakes the watch CPU while the screen is on; hard to test | One `ViewModel` per screen exposing `StateFlow<UiState>`. On the watch, expose service state via a `StateFlow` in a singleton or a bound service | M |
| A6 | **Room stores each reading as a JSON blob.** Schema `version = 1`, `exportSchema = false`, no migrations, no `fallbackToDestructiveMigration`. | `app/src/main/java/com/pulsehrv/app/mobile/PulseDatabase.kt:20-24, 71-80` | Adding fields is easy (that was the intent). But you can't query by date, quality or tag in SQL, and the first real schema change will crash on start | `exportSchema = true` (commit the schema JSON); add `Flow` queries; when a migration is needed, add `Migration(1,2)` and a Room migration test | S |
| A7 | **Settings are sent with fire-and-forget messages.** Interval, beat filter and morning settings are sent with `MessageClient` only when the watch is connected at that moment. | `SettingsView.kt:207-212, 238-243, 292-297` | If the watch is out of range when you change a setting, the watch never gets it, and the phone shows a value the watch doesn't use | Put all watch settings in one `DataClient` item `/settings` (synced automatically); the watch reads it on change and at boot | S |
| A8 | **Threading and scopes.** Repositories create their own never-cancelled `CoroutineScope`s; `SamsungIbiTracker.flushAndWait` blocks a `Default` thread for up to 3 s (`SamsungIbiTracker.kt:101-115`); PDFs are built on the main thread (`PdfReportGenerator.kt:81-95, 173-210`). | as listed | UI freezes during PDF export; scopes leak; harder to test | Inject an application scope; PDF on `Dispatchers.IO` with a progress indicator; `flushAndWait` as a `suspend` function with `suspendCancellableCoroutine` | S |
| A9 | **Service lifecycle.** `PSS` uses `START_NOT_STICKY` and stops after each reading, which is good for battery. But "wrist-on starts the morning reading" (`PSS:862-871`) can only fire while the service is already running, which is almost never. The 3-hour wake lock in exercise mode (`PSS:735`) holds the CPU even when the screen is on. | `PSS` | The morning trigger mostly falls back to the next scheduled auto reading, which is fine but not what the setting text says | Either document "the morning reading runs at the first auto reading in the window", or register a low-power off-body listener only during the morning window | S |
| A10 | **Dead code.** PPG peak-detector fields `HrvEngine.kt:39-44`; TCP fields in `PSS`; `/set_hourly_trigger_source` (stored "for reference only", `WatchWearableListenerService.kt:34-43`) with its whole settings card (`SettingsView.kt:333-390`); retired second-model fields in both `MeasurementSession` files; `productivityScore` (`PSS:446`). | as listed | Confuses future edits | Delete. For the model fields, keep the JSON names readable by Gson; they can be removed after a backup format bump. | S |

---

## HRV algorithm correctness

References:
- Task Force of the ESC/NASPE (1996), *Heart rate variability: standards of measurement, physiological interpretation and clinical use*.
- Shaffer & Ginsberg (2017), *An Overview of HRV Metrics and Norms*.

Code locations:
- `wear/src/main/java/com/pulsehrv/app/HrvEngine.kt` (`HE`)
- `shared/hrv/com/pulsehrv/app/IbiArtifactFilter.kt` (`IAF`)
- `shared/hrv/com/pulsehrv/app/BreathingRateEstimator.kt` (`BRE`)

**The input data is now good:**
- Beats come only from the Samsung SDK.
- Beats with `ibiStatus != 0` are rejected, but their sequence number is kept, so RMSSD never bridges a gap (`wear/src/main/java/com/pulsehrv/app/SamsungIbiTracker.kt:58-70`, `HE:71-93`).
- The two-stage filter is sound and close to common practice:
  - stage 1: a gate of ±30% around the sensor heart rate, limited to 350–1500 ms (`IAF:58-65`);
  - stage 2: a 7-beat median filter with 25% tolerance (`IAF:68-77`).
- Kubios uses a similar median-based threshold.
- The quality gate (`IAF:103`) is sensible for 3 minutes, but wrong for 60 s and 30 s readings (C3).

| Metric | What the code does | Standard definition | Verdict / fix |
|---|---|---|---|
| **SDNN** (`HE:125-148`, duplicated in `ReadingRecalc.kt:62-76`) | Subtracts a 7-beat moving average from each beat, then RMS of the residuals (÷N) | SD of all NN intervals (÷N−1), **no detrending** | **FIXED on branch `claude/project-thread-24ljn1` (PR #8), commit `27e0251`:** plain SD (÷N−1) of the cleaned beats in `HrvEngine` and `ReadingRecalc`, with a test in `ReadingRecalcTest`; old stored readings keep their old value until recalculated. *Original finding:* **Not SDNN.** Removing a 7-beat trend strips out most of the slow variation SDNN is meant to capture, so the value is closer to RMSSD. It is shown as "Heart Elasticity (SDNN)" (`FeedView.kt:508`) and in the PDF. It's only compared with the user's own baseline, which limits the harm, but it isn't comparable to any published norm. **Fix:** compute plain SDNN on the cleaned beats; if the detrended value is useful, keep it under a different name. Effort S. |
| **RMSSD** (`HE:158-164`, `IAF:115-123`) | RMS of successive differences over pairs that were adjacent in the original stream and both survived the filter; optional cap 150/250 ms (default Off) | Same | **Correct** with the default setting. The optional cap clips instead of removing; label it "advanced". |
| **pNN50** (`HE:174-181`) | Pairs with \|Δ\| > 50 ms and ≤ cap, divided by all pairs | Share of \|ΔNN\| > 50 ms | **Correct** with cap Off. With a cap on, big differences are dropped from the count but kept in the denominator. That's inconsistent; skip those pairs entirely. |
| **Mean NN / HR** (`IAF:91-92`, `PSS:620`) | Mean of cleaned beats; HR = 60000 / mean | Same | **Correct.** Min/max HR still come from the 1 Hz sensor samples (`PSS:616-617`), which is acceptable. |
| **Baevsky SI** (`HE:191-232`) | 50 ms histogram; SI = AMo / (2·Mo·MxDMn) | Baevsky (2002) | **Formula correct.** The floors `MxDMn ≥ 0.08 s` (`HE:198`) and `Mo ≥ 0.4 s` (`HE:218`) are arbitrary and make SI saturate. It now runs on filtered beats, which fixes its main weakness (max−min sensitivity). |
| **Stress %** (`HE:246-251`) | Piecewise map of SI to 10–95 | No standard | Invented scale. Fine as an app index; label it as one. |
| **Energy** (`HE:252`) | 35 + 0.5·RMSSD + 0.05·√(total power), clamped 20–85 | No standard | Invented. The field is still named `energyWelltory`, which suggests it is Welltory's proprietary score. It isn't. Rename the field (keep the JSON key via `@SerializedName`) and present it as "PulseHRV Energy index". The phone's recalculation (`ReadingRecalc.kt:46`) only approximates it. |
| **LF / HF / LF/HF / total power** (`HE:270-328`) | Fourier sums evaluated directly on the cleaned beats at 0.01 Hz steps; beats removed by the filter are **dropped from the time axis**, so the series is compressed | Resample to 4 Hz, detrend, window, Welch; **integrate** over 0.04–0.15 and 0.15–0.40 Hz, in ms² | **Not standard.** Units are not ms². Gaps shift the frequencies. `lfHf` silently becomes 1.0 when HF is small (`HE:316`). 180 s meets the roughly 2-minute minimum for LF but not the recommended 5 minutes. **Fix:** reuse `BRE`'s 4 Hz resampling, but build the time axis from all beats including removed ones (`BRE` has the same gap problem); add a Hann window and Welch; return "not available" instead of 1.0. Effort M. |
| **Coherence** (`HE:318`) | (0.08–0.12 Hz power ÷ total) × 140 | HeartMath: peak power in 0.04–0.26 Hz ÷ (total − peak) | The ×140 factor is arbitrary. Implement the published definition or label it experimental. |
| **Breathing rate** (`BRE`) | Builds a real time axis, resamples at 4 Hz, 10 s moving-average detrend, periodogram peak in 0.10–0.50 Hz | Standard RSA approach | **Wrong at rest (found 2026-12-09).** The normal 0.1 Hz blood-pressure wave beats the breathing peak, so it reports 6.0/min for real rates of 9–22/min (`tools/hrv-reference/proto.py`). Fix in `docs/superpowers/specs/2026-12-09-hrv-maths-oss-alignment-design.md`. *Earlier verdict, now withdrawn:* Good. Returns 0 when there is too little data. Two notes: (1) 6 breaths/min sits exactly on the band edge, and slower paced breathing (4–5/min) can't be detected — lower `MIN_HZ` to 0.06 if that matters to the owner; (2) the 10 s detrend weakens frequencies below about 0.1 Hz, which is the same reason. |

**Recommended next steps for the maths** (small PRs, each with golden tests):
1. ~~Real SDNN.~~ Done in `27e0251` (PR #8).
2. Duration-aware quality gate (C3). The morning reading was lengthened to 120 s instead (`6600bc4`); a duration-aware gate is still worth doing for short readings.
3. Spectral analysis on resampled data (4 Hz + Welch), giving ms² and "n/a" instead of 1.0.
4. Golden tests: record 3–5 real IBI series (they are already stored in `session_ibis`), compute reference values with NeuroKit2 (`hrv_time`, `hrv_frequency`) or Kubios, and assert the Kotlin results match within ±1%.

---

## Build configuration

| # | Finding | File:line | Why it matters | Fix | Effort |
|---|---|---|---|---|---|
| B1 | **Launcher PNGs: fixed.** `.gitignore` no longer ignores `*.png`; mipmaps are tracked (commit `532afe2`). | `.gitignore` | A fresh clone of this branch builds the phone app | Nothing. Note that **`main` still has the bug**: merging PR #3 fixes it. | — |
| B2 | **Watch module can't build from a clean clone.** The Samsung Health Sensor AAR is (correctly) not committed (`wear/libs/README.txt`, `.gitignore`); CI skips the watch build unless the `SAMSUNG_HEALTH_SENSOR_AAR_B64` secret is set. | `wear/build.gradle.kts` (`fileTree libs/*.aar`), `.github/workflows/build-apk.yml:49-72` | Expected because of the SDK licence. The risk is that nobody notices when the watch stops compiling. | Set the secret in the GitHub repo; make the CI job fail (not skip) on pushes to `main` when it's missing | S |
| B3 | **`SamsungWatch.zip` still committed** at the repo root (about 78 MB: APKs, `.idea`, `.gradle`). | repo root | Bloats every clone; may contain the same licensed SDK | `git rm` it; consider purging it from history before the repo grows | S |
| B4 | **Same `applicationId` `com.pulsehrv.app` for phone and watch.** | `app/build.gradle.kts`, `wear/build.gradle.kts` | **Intentional and required.** The Wear Data Layer only connects apps with the same package name and the same signing key. Keep it. Both modules use `versionCode 1`: if you ever publish to Play, they need different version codes (e.g. phone 1xxxx, watch 2xxxx), and both must be signed with the same release key. | Document in the README | S |
| B5 | **SDK levels are inconsistent.** Phone: compileSdk 36 / targetSdk 35 / minSdk 26. Watch: compileSdk 35 / targetSdk 34 / minSdk 30. Watch face: targetSdk 34 / minSdk 33. | module `build.gradle.kts` files | Permission and foreground-service rules differ per device (see C10, C12) | Define the levels once in `gradle/libs.versions.toml`; raise them together and re-test permissions | S |
| B6 | **Watch face `minSdk 33` with WFF `version 2`** (unchanged from `main`). | `watchface/build.gradle.kts:11`, `watchface/src/main/AndroidManifest.xml:9` | WFF v2 needs Wear OS 5 (API 34) | `minSdk = 34` | S |
| B7 | **Minify off; `ui-tooling` as `implementation`; phone `material3` + `material-icons-extended` in the watch module.** | `app/build.gradle.kts`, `wear/build.gradle.kts` | Larger APKs, especially on the watch | `debugImplementation` for tooling; remove unused libraries from `:wear`; enable R8 with Gson keep rules once `proguard-rules.pro` exists | S |
| B8 | **`proguard-rules.pro` referenced but missing.** | `app/build.gradle.kts`, `wear/build.gradle.kts` | Breaks as soon as minify is turned on | Create it (keep the Gson model classes) | S |
| B9 | **Toolchain** AGP 9.4.1 (built-in Kotlin), Kotlin 2.2.10, Gradle 9.6.0, JDK toolchain 25 locally but **JDK 17 in CI**; Compose BOM 2026.02.01; lifecycle 2.8.7. | `gradle/libs.versions.toml`, `gradle/gradle-daemon-jvm.properties`, CI | Local and CI builds use different JDKs, which can hide errors | Use the same JDK in both (pin CI to the daemon JVM version) | S |
| B10 | **`USE_EXACT_ALARM` and `SCHEDULE_EXACT_ALARM` both declared.** | `wear/src/main/AndroidManifest.xml:19-20` | Play policy only allows `USE_EXACT_ALARM` for alarm/calendar apps; fine for sideloading | Keep `SCHEDULE_EXACT_ALARM` only if you publish | S |
| B11 | **Test coverage is thin.** 5 phone tests (trends, tags, recalc, morning baseline, palette contrast) plus the filter test in `:wear`. Nothing covers `HrvEngine`, the watch service state machine, the repository, or the message paths. | `app/src/test`, `wear/src/test` | The HRV maths and the "lose no reading" path are the most important things to protect | See the phased plan (phases 2 and 4) | M |

---

## UI/UX issues

| # | Finding | File:line | Fix | Effort |
|---|---|---|---|---|
| U1 | The phone shows no reason when the watch refuses to start (charging, off-wrist), because of C9. The phone countdown notification starts at 180 s before the watch has confirmed (`TR:294-297`). | `TR:294-320`, `MainScreen.kt:105,151` | Fix C9; show "Starting…" until the first telemetry packet with `isMeasuring180s` arrives | S |
| U2 | "Hourly trigger source" card is still shown, but the watch ignores it ("stored for reference only"). | `SettingsView.kt:333-390`, `WatchWearableListenerService.kt:34-43` | Remove the card | S |
| U3 | Opening the watch app resets your "disconnected from phone" (battery-saver) choice to connected. | `PSS:166-168` | Don't touch `isMobileConnected` on `ACTION_INIT` | S |
| U4 | A single off-body sensor blip cancels a 3-minute reading at once. A message is shown now, but no grace period. | `PSS:873-882` | Debounce about 3 s before cancelling | S |
| U5 | Watch: the last reading disappears after the service process dies ("no reading yet"), although the tile still shows the score from prefs. | `PSS:103`, `WearMainActivity.kt` (`RecentReadingDetailSheet`) | Load the last reading from the outbox/prefs (part of C1) | S |
| U6 | Watch UI requests permissions on **every** launch, even when they're already granted. | `WearMainActivity.kt:139-155` | Only request missing ones | S |
| U7 | "Saved to Downloads" toast is shown before the save result is known, and generation blocks the UI. | `PdfReportGenerator.kt:603-609` | Check the result; run on IO with a progress indicator | S |
| U8 | The low-quality flag hides readings from averages, but the user isn't told why a morning reading "doesn't count" (C3). | `ReadingInsights.kt:215`, feed cards | Show "Too few clean beats (54 of 100 needed)" on the card | S |
| U9 | Labels: "Heart Elasticity (SDNN)" for a value that isn't SDNN; "Energy" and "Stress" are app-specific indices without an "about this score" explanation. | `FeedView.kt:508`, `AppChrome.kt:76-118`, PDF | One "How scores work" sheet; rename SDNN | S |
| U10 | Watch face: the `bezel_style`, `dial_theme` and `hand_style` options appear in the editor but change nothing. `ColorConfiguration defaultValue` should be an option id. (Unchanged from `main`.) | `watchface/src/main/res/raw/watchface.xml:7-34, 114-126, 21` | Implement with `<ListConfiguration>` or remove the options; set `defaultValue="safety_orange"` | S–M |
| U11 | Accessibility has improved (shape plus colour for status, a contrast test, ticks on chips). Some screens still use fixed small `sp` sizes and many emoji in labels (`MainScreen.kt:428`). | various | Minimum 12 sp for body text; avoid emoji as the only meaning | S |
| U12 | "Import local JSON" silently loads the newest local backup whenever one exists; the file picker only opens when there are none, so an older or external file can't be chosen. | `SettingsView.kt:846-856` | Always open the file picker (`OpenDocument` is already wired at `:90-104`) | S |

---

## Proposed target module/package structure

```
PulseHRV/
├─ core/
│  ├─ model/      (pure Kotlin/JVM)  MeasurementSession, TelemetryPacket, WatchSettings,
│  │                                  DataLayerPaths (all path strings), JSON (de)serialisation
│  ├─ hrv/        (pure Kotlin/JVM)  IbiArtifactFilter (settings passed in), QualityGate
│  │                                  (duration-aware), TimeDomain (SDNN, RMSSD, pNN50),
│  │                                  Baevsky, Spectral (4 Hz + Welch), BreathingRate, Scores
│  │                                  → golden tests run in CI on every push (no Samsung AAR)
│  └─ datalayer/  (Android lib)      SessionOutbox (watch, file queue + DataClient),
│                                     SessionInbox (phone, ack), SettingsSync (/settings item)
├─ app/           Phone shell: PulseHrvApp (Application: initialises repositories),
│                 MainActivity, navigation, MobileWearableListenerService, widget
│   ├─ data/      Room (Flow queries), SessionRepository, HealthConnectRepository,
│   │             backup/ (Drive via WorkManager + AuthorizationClient, local via SAF)
│   └─ feature/   feed/, insight/, trends/, report/ (PDF), settings/ — each Screen + ViewModel
├─ wear/          MeasurementService (thin), MeasurementStateMachine (pure, unit-tested),
│                 SamsungIbiTracker, Scheduler (alarms + morning), tile, complication, UI
└─ watchface/     WFF XML (unchanged)
```

Dependency rules:
- `:core:hrv` → `:core:model` only.
- `:wear` and `:app` → `core:*`.
- Nothing depends on `:app` or `:wear`.

Feature folders can start as packages inside `:app`. Only split them into Gradle modules if build times start to hurt; for a one-person app, packages are enough.

---

## Phased refactor plan (each phase = one small PR that keeps the app working)

**Every PR:**
- Build both apps.
- Install on the phone and watch.
- Take one manual reading and wait for one auto reading.
- Check both appear on the phone with the phone app closed.
- `./gradlew test` must pass.

| Phase | PR | What changes | Done when |
|---|---|---|---|
| 0 | **Merge PR #3 and clean the repo** | Merge `claude/project-thread-24ljn1` into `main`; `git rm SamsungWatch.zip`; add the AAR secret to GitHub so CI builds the watch | `main` builds in CI, including the watch job |
| 1 | **Phone never drops a reading** (C2) — *saving fixed in `96771dd` (PR #8); `Application` class still to do* | Add `PulseHrvApp : Application` that initialises the repositories; remove init from `MainActivity` | Kill the phone app, take a reading, open the app: it is there |
| 2 | **Small safety fixes** (C5, C8, C9, C11, U3) | `exported="false"`; register the battery receiver during readings; add the `/pulse_start_rejected` filter; confine service state to one thread; keep the battery-saver choice | Plugging in the charger mid-reading stops it and the phone shows why |
| 3 | **Remove Wi-Fi/TCP and the ping loop** (C4, A10) | Delete the TCP client and server, the watchdog, the trigger-source setting and the dead PPG fields | No socket attempts in logcat; the watch is not woken every 4 s |
| 4 | **`:core:hrv` + `:core:model` as real modules** (A2, A3, A4) | Move the shared code and the duplicated models unchanged; pass filter settings as parameters; move `IbiArtifactFilterTest`; add characterization tests for `HrvEngine` using stored IBI series | Phone CI runs the HRV tests without the Samsung AAR |
| 5 | **Fix the morning reading** (C3) — *done as a 2-minute reading in `6600bc4` (PR #8)* | Duration-aware quality gate, or a 2-minute morning reading; add a unit test | Three mornings in a row produce a "personal baseline from morning readings" |
| 6 | **Reliable watch→phone delivery** (C1) — *done with Data Layer items in `4e0f435` (PR #8)* | Watch outbox + `DataClient` + phone ack; battery-saver mode queues instead of dropping | A reading taken out of Bluetooth range arrives when the phone is back |
| 7 | **Settings via DataClient** (A7) | One `/settings` data item replaces four messages | A setting changed while the watch is away applies when it reconnects |
| 8 | **HRV maths, one metric per PR** | Real SDNN → spectral analysis on resampled data → coherence definition; golden tests vs NeuroKit2 | Golden tests pass within ±1% |
| 9 | **Permissions** (C10, C12) | `BODY_SENSORS_BACKGROUND` step on the watch; `POST_NOTIFICATIONS` on the phone; phone notification only when visible | Night readings have beats; the notification shows on Android 13+ |
| 10 | **Storage and privacy** (C6) | Private storage + SAF + narrow FileProvider; decide on Android cloud backup | Nothing written to Documents/Downloads without the user choosing a place |
| 11 | **Drive rework** (C7) | `drive.appdata` only, one rolling file + daily snapshot, WorkManager, AuthorizationClient | At most one new Drive file per day |
| 12 | **Room as the single source of truth** (A6) | `Flow` queries, `exportSchema = true`, schema committed | The screen updates when a reading is saved from the background |
| 13 | **Split the big files and add ViewModels** (A1, A5) | Settings sections → `PSS` controllers → watch UI; move code only, then add ViewModels | No file above ~400 lines |
| 14 | **Polish** | Watch face options (U10), `minSdk 34`, labels and score explanations (U9), R8 + `proguard-rules.pro` | Optional |

---

## Review of PRs #7/#8 against AGENTS.md (2026-12-09)

Reviewed: the 12 app commits on `claude/project-thread-24ljn1` (`6600bc4`…`526d190`) against
AGENTS.md §3, §5, §7, §8 and `docs/DESIGN_SPEC.md`. Planned fix order: `docs/LEDGER.md`, review entry.
`MC` = `app/src/main/java/com/pulsehrv/app/mobile/`, `WA` = `wear/src/main/java/com/pulsehrv/app/`.

| # | Finding | Where | Fix | Effort |
|---|---|---|---|---|
| R1 | Weekly digest never shows on Android 13+: `POST_NOTIFICATIONS` is declared but never requested, so `maybeNotify` returns early. Same root as C12. | `MC/WeeklyDigest.kt:31-32` | Request the permission once (Settings › Setup or first launch), fix C12 with it | S |
| R2 | Reports use their own cut-offs (Energy verdict 70/50/40, summary tones 75/55) and their own "normal RMSSD" (30-day mean ± SD of daily medians), unlike `ReadingInsights.scoreState` (80/65/45) and `normalBand` used by hero, watch and tile. The screens can disagree. | `MC/PeriodReport.kt` (`verdict`, `summaryScores`), `MC/ReportSection.kt:83`, `MC/PersonalLearning.kt` (`range`) | One state + one normal-range function for every surface (DESIGN_SPEC principle 3, phase 1) | M |
| R3 | Beat data of a deleted reading is removed by a coroutine after 15 s; if the process dies first it stays forever, and `exportSnapshot` includes all IBIs, so it reaches local and Drive backups. | `MC/MeasurementHistoryRepository.kt` (`deleteSession`, `allIbis` in snapshot) | Delete beats with the reading (Undo keeps them in memory); export only IBIs whose reading exists; clean orphans at start | S |
| R4 | Main-thread work: period PDF built inside `onClick`; backup export calls `runBlocking(Dispatchers.IO)` from a Settings `onClick`. Long histories can stall or trigger ANR. | `MC/ReportSection.kt:75`, `MC/MeasurementHistoryRepository.kt:149`, `MC/SettingsView.kt:819` | Run in a coroutine on `Dispatchers.IO` with a progress state | S |
| R5 | Countdown length is guessed from the first value seen (phone overlay) or from when the screen appeared (watch cool-down), so opening mid-session shows the wrong progress. | `MC/AppChrome.kt:132-135`, `WA/WearMainActivity.kt` (`ExerciseScreen`) | Send/read the real total and start time from the service | S |
| R6 | Hard-coded colours: `WatchState` hex palette and `Color(0xFF…)` on watch screens; phone keeps the parallel `HealthColors`; wallet gradients retuned rather than removed. | `WA/WatchState.kt`, `WA/WearMainActivity.kt`, `MC/StackedReadings.kt` | Theme tokens (DESIGN_SPEC §6) | M |
| R7 | Text below 14 sp (11–13 sp across Reports, 12–13 sp on watch) and caps labels ("AVERAGE", "ON/OFF", wallet `uppercase()` + letter-spacing). | `MC/ReportSection.kt`, `WA/WearMainActivity.kt`, `MC/StackedReadings.kt` | M3 type scale; sentence case; a switch instead of ON/OFF | S |
| R8 | Emoji/glyphs as icons: ⌚ ⚡ ♥ ✓ ✕ ■. (State shapes ● ◆ ▲ are intended and fine.) | `WA/WearMainActivity.kt`, `MC/ReportSection.kt` | Material icons with content descriptions | S |
| R9 | Touch targets: period chips ≈ 38 dp (phone, needs 48); watch Take reading / Stop / Back / phone link ≈ 32–40 dp (needs 52). | `MC/ReportSection.kt` (`PeriodChip`), `WA/WearMainActivity.kt` | M3 `FilterChip`/`SegmentedButton`; Wear M3 `EdgeButton`/`Button` | S |
| R10 | Watch screens are custom `Box`/`Column` + `verticalScroll`, not Wear M3 (`EdgeButton`, `TransformingLazyColumn`) as AGENTS §7 and DESIGN_SPEC §5 require. | `WA/WearMainActivity.kt` | DESIGN_SPEC phase 5 | M |
| R11 | Structure: Reports screen in the flat package, calls repositories and the PDF generator from Composables (no ViewModel); `PdfReportGenerator.kt` grew 686 → 838 lines and `PSS`/`SettingsView.kt` (1083 lines) were edited without extraction first; SDNN implemented twice (`HrvEngine.standardSdnn`, `ReadingRecalc.detrendedSdnn`, now misnamed). | `MC/ReportSection.kt`, `MC/PdfReportGenerator.kt`, `MC/ReadingRecalc.kt:62` | `ui/report/` + `ReportViewModel`; split the PDF generator; one SDNN in `shared/hrv` | M |
| R12 | Process: PR #8 holds several outcomes (fixes, Reports, watch UI, card styling) instead of one. New dependency `wear-ongoing` had no ledger reason (now recorded). | PR #8 | One outcome per PR from now on | — |

Also checked and fine: readings arriving twice (message + Data Layer item) are stored once and
keep their tags; no raw readings logged; no new network or third-party upload; new pure logic
has unit tests (`PeriodReportTest`, `SkipLogTest`, `IbiBatchWindowTest`, `WatchStateTest`, SDNN).

---

## Fixed since the initial commit (`main`), for the record

These were problems on `main` and are resolved on `claude/project-thread-24ljn1`:

- **Data quality:**
  - Synthetic beats created from the 1 Hz heart-rate value: removed. IBIs now come only from the Samsung SDK with `ibiStatus == 0`.
  - Undocumented raw PPG sensor and peak detection: replaced.
  - Fake PDF tachogram and placeholder numbers: removed (`82c79c0`).
  - The proper artifact filter was unused: it is now applied to every metric, with a quality gate (`622cefc`).
  - Dual "Model 1 / Model 2" metrics: removed (`4eb902a`). RMSSD and pNN50 now follow the standard.
- **Watch communication:**
  - The phone's "start reading" path did not match the watch filter: fixed; the watch filter is now `pathPrefix="/"` (`6fc36b7`).
  - The auto-reading interval setting was never used: now sent to and applied by the watch (`6fc36b7`).
  - Off-body and charging stops are now explained on the watch.
- **Phone data handling:**
  - JSON-file storage with lost-update races: replaced by Room, with a one-time migration that keeps a backup of the old file (`72d221c`).
  - Bulk/day delete removed only one reading: now deletes all selected readings (`FeedView.kt:264`, `InsightView.kt:279`).
  - The Night view was unreachable: there is now a Day/Night switch (`InsightView.kt:155-166`).
  - The 3000-line `MainActivity` has been split (`0bffa1d`).
- **Build:**
  - Launcher PNGs were git-ignored: fixed (`532afe2`).
  - No CI or tests: CI and a first set of unit tests added.
