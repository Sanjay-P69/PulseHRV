# First Google Play release: implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make the phone app ready for its first upload to Play internal testing as `com.sanjay.pulsehrv`, without losing the owner's history or stopping his scheduled readings.

**Architecture:** First complete the backup while the app still has its old name, so everything can move across. Then change the app identity and remove what Play restricts. Last, add a manual upload job that can only reach the internal testing track.

**Tech Stack:** Kotlin, Jetpack Compose, Health Connect, AlarmManager, Gradle, GitHub Actions.

**Spec:** `docs/RELEASE.md` ("Before closed testing") plus the decisions in this file. There is no separate design document.

**Written against:** `claude/keen-clarke-r42gg1` at `90df327` (PR 62). Start only after PR 62 is merged, and recheck line numbers then.

## Already done outside the code

- The Play app `com.sanjay.pulsehrv` exists as an empty entry. The name is permanent.
- The store text and contact email are saved in Play.
- The privacy policy is public: <https://devasy.github.io/pulsehrv-privacy/>
- The secrets `UPLOAD_KEYSTORE_B64`, `UPLOAD_STORE_PASSWORD`, `UPLOAD_KEY_ALIAS` and `UPLOAD_KEY_PASSWORD` are set.

## Decisions needed before the task shown

| # | Question | Recommendation | Blocks |
|---|---|---|---|
| D1 | The Fitify import reads another app's screen through Android's accessibility access. Play allows this only with its own in-app consent screen, a declaration and a video. Keep it in the Play version? | Leave the import out of the Play version. Workouts already imported stay. The GitHub version keeps it. | Task 6 |
| D2 | Phone and watch only talk when both are signed with the same key. Play signs its own copy. When does the owner move to the Play version? | He stays on the GitHub versions for both until the watch app is also in closed testing. Internal testing is tried on another phone first. | Task 9, device steps |
| D3 | Blood pressure is used today to avoid suggesting breath holds to someone whose last reading was high. What replaces that protection? | An "Avoid breath holds" switch, on by default. It stores no health value. | Task 4 |

## Global Constraints

- `applicationId` is exactly `com.sanjay.pulsehrv` in `:app` and `:wear`. Kotlin packages and `namespace` stay as they are.
- Phone: `targetSdk = 36`. Watch: `targetSdk = 35`. These are Play's minimums since 31 August 2026.
- No `USE_EXACT_ALARM` and no `READ_BLOOD_PRESSURE` in the merged manifest of a release build.
- Nothing in this plan uploads to Play without a person starting it. The only permitted track is `internal`.
- Never commit keys, passwords, the service account file or the Samsung SDK.
- Health data stays on the device or in the user's own Google Drive.
- The owner keeps the old app until he has confirmed his history in the new one.
- One open PR at a time: PR A is Task 1, PR B is Tasks 2 to 7, PR C is Task 8. Task 9 has no code.

## Review Focus

1. **Exact alarms not allowed (the default on a new install):** night recording and watch readings must start late or say why they did not, never stop silently. Tests in Task 5.
2. **A backup made before Task 1:** it must still restore. Test in Task 1.
3. **Both apps installed during the move:** they must not clash or record the same night twice. Steps in Task 9.
4. **High blood pressure, no data to tell us:** no breath-hold suggestion while the switch is on, at any hour. Test in Task 4.
5. **Health Connect asks "why does this app need this?":** the privacy policy opens, not the Today screen. Test in Task 7.

## File map

| File | Change | Task |
|---|---|---|
| `app/.../mobile/strap/StrapBeats.kt` | Export and import the strap files | 1 |
| `app/.../mobile/data/SettingsBackup.kt` (new) | Settings to and from JSON | 1 |
| `app/.../mobile/MeasurementHistoryRepository.kt` | Two new backup fields | 1 |
| `app/build.gradle.kts`, `wear/build.gradle.kts` | Name, target, version code | 2, 3 |
| `app/src/main/AndroidManifest.xml`, `app/.../mobile/PdfReportGenerator.kt` | File sharing address | 2 |
| `app/.../mobile/pranayama/ForYouNow.kt` and its callers | Blood pressure out, switch in | 4 |
| `app/.../mobile/strap/StrapNightService.kt`, `wear/.../HourlyMeasurementReceiver.kt`, both manifests | Alarms | 5 |
| `app/src/debug/AndroidManifest.xml` (new), `app/.../ui/settings/SetupPages.kt` | Fitify import only in the GitHub version | 6 |
| `app/.../mobile/PrivacyPolicyActivity.kt` (new), `SettingsList.kt` | Policy in the app | 7 |
| `.github/workflows/play-internal.yml` (new) | Manual upload | 8 |

`app/...` means `app/src/main/java/com/pulsehrv/app`, and `wear/...` means `wear/src/main/java/com/pulsehrv/app`.

---

## PR A: nothing is lost in the move

### Task 1: Complete the backup

The backup holds readings, breathing, Fitify, sleep, the daily record and strap exercise. It does **not** hold the strap's beat files (`filesDir/strap_beats`, including every recorded night), the strap's raw memory files (`filesDir/strap_memory`) or any settings. A new package name starts empty, so these would be lost.

**Files:**
- Create: `app/src/main/java/com/pulsehrv/app/mobile/data/SettingsBackup.kt`
- Modify: `app/.../mobile/strap/StrapBeats.kt`, `app/.../mobile/MeasurementHistoryRepository.kt:40-58, 173-262`
- Test: `app/src/test/java/com/pulsehrv/app/mobile/data/FullBackupTest.kt`

**Interfaces:**
- Produces: `StrapBeats.exportFiles(context: Context): Map<String, String>` and `StrapBeats.importFiles(context: Context, files: Map<String, String>, merge: Boolean)`. Keys are `strap_beats/<name>` or `strap_memory/<name>`; values are the file text.
- Produces: `SettingsBackup.export(context: Context): String` and `SettingsBackup.import(context: Context, json: String)`.
- Produces: `PulseHrvBackupSnapshot.strapFiles: Map<String, String>? = null` and `.settings: String? = null`.

- [ ] **Step 1: Write the failing tests** (Robolectric, as in `WalkThroughTest`)

```kotlin
@Test fun strapNightsSurviveBackupAndRestore()      // write strap_beats/1.json, export, clear, import: same text
@Test fun mergeKeepsTheLocalFileWhenBothExist()     // same name, different text, merge = true: local text stays
@Test fun aFileNameCannotLeaveItsFolder()           // key "strap_beats/../x.json" is ignored, no file written
@Test fun settingsKeepTheirTypes()                  // Boolean, Int, Long, Float, String, Set<String> come back equal
@Test fun trialAndInstallStateAreNotCopied()        // "strap_night_until" and "strap_memory_since" are absent
@Test fun aBackupWithoutTheNewFieldsStillRestores() // JSON without strapFiles and settings: sessions imported, no crash
```

- [ ] **Step 2:** Run `.\gradlew.bat :app:testDebugUnitTest --tests "*FullBackupTest"`. Expected: compilation fails on the new names.
- [ ] **Step 3: Implement the two exports.** `SettingsBackup` covers `pulse_prefs`, `pranayama_prefs`, `practice_pages` and `today_prefs`, and stores each value with its type name. It skips `strap_night_until`, `strap_memory_since` and `strap_memory_night`, plus any Drive sign-in or last-sync keys found in `GoogleDriveBackupManager`. It does not copy `received` or `reading_notice`, which describe this install only.
- [ ] **Step 4: Add the two fields to the snapshot** and call the exports in `createBackupSnapshotJson` and the imports in `importBackupSnapshotJson`. Keep `schemaVersion = 1`, because older backups already work by missing fields being null.
- [ ] **Step 5:** Measure a real backup's size with 30 nights. One night is about 88 KB. If the file is over 10 MB, leave `strap_memory` out of the automatic Drive copy and keep it in the local copy.
- [ ] **Step 6:** Run the tests again, then `:app:assembleDebug`. Expected: PASS and `BUILD SUCCESSFUL`.
- [ ] **Step 7:** Ledger, changelog, commit `feat(backup): strap nights and settings are in the backup`.

**Owner, before PR B is installed:** install this version over the current app, open Settings, make a Drive backup **and** a local copy.

---

## PR B: ready for Play

### Task 2: The new app name

**Files:**
- Modify: `app/build.gradle.kts:16,19`, `wear/build.gradle.kts:15,18`, `app/src/main/AndroidManifest.xml:215`, `app/.../mobile/PdfReportGenerator.kt:871,888`, `AGENTS.md` section 2
- Test: `app/src/test/java/com/pulsehrv/app/mobile/AppIdentityTest.kt`

**Interfaces:**
- Produces: file sharing authority `${applicationId}.fileprovider`, used everywhere as `"${context.packageName}.fileprovider"`.

- [ ] **Step 1: Write the failing test**

```kotlin
@Test fun theAppHasItsPlayName() = assertEquals("com.sanjay.pulsehrv", context.packageName)
@Test fun fileSharingUsesTheSameName() =
    assertNotNull(context.packageManager.resolveContentProvider("com.sanjay.pulsehrv.fileprovider", 0))
```

- [ ] **Step 2:** Run it. Expected: FAIL, `com.pulsehrv.app`.
- [ ] **Step 3:** Set both `applicationId`s. In the manifest use `android:authorities="${applicationId}.fileprovider"`. Replace the two fixed strings in `PdfReportGenerator.kt`. `PolarData.kt:119` and `StrapExtras.kt:80` already use the package name.
- [ ] **Step 4:** Set version codes that can never clash between phone and watch: phone `11`, watch `10011` (always phone number + 10000). Set both `versionName`s to `1.4.0`.
- [ ] **Step 5:** Leave the intent action strings such as `com.pulsehrv.app.STRAP_NIGHT` alone. They are private labels, and changing them gains nothing.
- [ ] **Step 6:** Update AGENTS.md: the permanent name is `com.sanjay.pulsehrv`, and phone and watch must still match in name and signing key.
- [ ] **Step 7:** Run `git grep -n "com.pulsehrv.app.fileprovider"`. Expected: no result. Run the phone and watch tests and builds. Commit `build: the app's permanent Play name`.

### Task 3: Target Android 16 on the phone, 15 on the watch

**Files:** Modify `app/build.gradle.kts:18`, `wear/build.gradle.kts:17`

- [ ] **Step 1:** Set `targetSdk = 36` in `:app` and `targetSdk = 35` in `:wear`. `compileSdk` is already 36 and 35.
- [ ] **Step 2:** Confirm `git grep -n onBackPressed -- app/src/main` finds nothing. Android 16 no longer calls it. The app uses `BackHandler`, which still works.
- [ ] **Step 3:** Run `.\gradlew.bat :app:lintDebug :wear:lintDebug`. Fix errors about the new target. List any left in the ledger with the reason.
- [ ] **Step 4:** Check the screen pictures on the PR for content under the status bar or navigation bar. Android 16 removes the option to avoid drawing there.
- [ ] **Step 5:** Keep the watch on `BODY_SENSORS`. The switch to `READ_HEART_RATE` applies only when the watch targets 36.
- [ ] **Step 6:** Commit `build: target the Android versions Play requires`.

**Needs a device:** back gesture from every main screen, rotation on a tablet or foldable if available, and one automatic watch reading with the screen off.

### Task 4: Remove blood pressure, keep its protection (D3)

**Files:**
- Modify: `app/src/main/AndroidManifest.xml:16`, `HealthConnectRepository.kt:8,74-81,112-113,167,192-193`, `ForYouNow.kt`, `BreathingNotices.kt:61-72`, `ui/pranayama/BreathingViewModel.kt:75`, `ui/today/TodayCards.kt:162-164`, `ui/settings/HealthConnectSettings.kt:24,67-75`, `SettingsScreen.kt:49,156`, `SettingsViewModel.kt:59`, `data/Refresh.kt:11`
- Test: `app/src/test/java/com/pulsehrv/app/mobile/pranayama/ForYouSuggestTest.kt`

**Interfaces:**
- Produces: `object BreathHolds { fun avoid(context: Context): Boolean; fun setAvoid(context: Context, on: Boolean) }` in `pranayama/BreathHolds.kt`, key `avoid_breath_holds` in `pranayama_prefs`, default `true`.
- Changes: `ForYouNow.suggest(...)` loses `pressure`. `noHoldOnly: Boolean` loses its default, so every caller must decide. `Now.highPressure`, `HIGH_SYSTOLIC` and `HIGH_DIASTOLIC` go.

- [ ] **Step 1: Change the tests.** Delete `highBloodPressureNeverGetsABreathHoldAtAnyHour`. Rename `withBloodPressureUnknownNothingHoldsTheBreath` to `withAvoidHoldsOnNothingHoldsTheBreath`; its loop over hours 0 to 23 stays. Add:

```kotlin
@Test fun avoidingHoldsIsOnUntilTurnedOff() = assertTrue(BreathHolds.avoid(context))
@Test fun withTheSwitchOffBedtimeMaySuggestAHold() =
    assertEquals("four_seven_eight", ForYouNow.suggest(at(22), emptyList(), emptyList(), noHoldOnly = false).practice.id)
```

- [ ] **Step 2:** Run `--tests "*ForYouSuggestTest"`. Expected: FAIL.
- [ ] **Step 3:** Remove the permission, the record reading, the two state flows and the settings text and button. All callers pass `noHoldOnly = BreathHolds.avoid(context)`.
- [ ] **Step 4:** Add the switch where the blood pressure lines were in breathing settings. Label: **Avoid breath holds**. Text: "Suggests only exercises without holding your breath. Keep this on if you have high blood pressure or heart disease, or if you are not sure."
- [ ] **Step 5:** Keep the written cautions about high blood pressure in `ExerciseInfos.kt` and `PranayamaCatalog.kt`. They are advice, not data.
- [ ] **Step 6:** Run `git grep -n -i "BloodPressureRecord\|READ_BLOOD_PRESSURE" -- app/src/main`. Expected: no result. Run the phone tests and the `ui-reviewer` agent. Commit `feat(breathing): a switch replaces blood pressure access`.

### Task 5: Alarms without the restricted permission

Play allows `USE_EXACT_ALARM` only where exact timing is core to the app, with alarm and calendar apps as its examples. `SCHEDULE_EXACT_ALARM` is allowed, but it is **off after a new install**. This matters twice: the alarm may come late, and Android lets an **exact** alarm start a recording from the background but does not list an inexact one. So without permission a recording may be refused, not just delayed.

**Files:**
- Modify: both `AndroidManifest.xml` files, `strap/StrapNightService.kt:155-215`, `ui/strap/NightControls.kt:36-40`, `wear/.../HourlyMeasurementReceiver.kt`, `wear/.../WearMainActivity.kt`
- Test: `app/src/test/.../strap/NightAlarmTest.kt`, `wear/src/test/.../HourlyAlarmTest.kt`

**Interfaces:**
- Produces: `NightAlarm.state(context: Context): NightStart` with `enum class NightStart { OFF, ON_TIME, NEEDS_PERMISSION }`.
- Produces: `HourlyMeasurementReceiver.exactAllowed(context: Context): Boolean`.

- [ ] **Step 1: Write the failing tests** (Robolectric `ShadowAlarmManager.setCanScheduleExactAlarms`)

```kotlin
@Test fun withoutPermissionTheNightSaysSo()          // state == NEEDS_PERMISSION, an inexact alarm is still set
@Test fun withPermissionTheNightIsOnTime()           // state == ON_TIME, alarm time == NightPlan.nextStart(now)
@Test fun grantingPermissionSetsTheAlarmAgain()      // receiver gets the permission-changed action: alarm is exact
@Test fun hourlyReadingsAreStillSetWithoutPermission() // watch: one alarm scheduled, none exact
```

- [ ] **Step 2:** Run them. Expected: FAIL.
- [ ] **Step 3: Manifests.** Phone: delete `USE_EXACT_ALARM` and remove `maxSdkVersion="32"` from `SCHEDULE_EXACT_ALARM`. Watch: delete `USE_EXACT_ALARM`. Add `android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED` to `StrapNightReceiver` and `HourlyMeasurementReceiver`. Both already set their alarm again for any action that is not their own.
- [ ] **Step 4: Phone.** When the night switch is turned on and the state is `NEEDS_PERMISSION`, open the system permission page at once. While it is missing, show: "Android may not let the recording start by itself. Allow it to start on time." Keep the existing "did not start" notification and `catchUp`.
- [ ] **Step 5: Watch.** Show one line with a button on the watch home screen while automatic readings are on and the permission is missing. First check on the watch that `ACTION_REQUEST_SCHEDULE_EXACT_ALARM` resolves to a screen; some watches may not have it. If it does not, hide the button and record the finding in the ledger before choosing another way.
- [ ] **Step 6:** Run phone and watch tests, builds and `ui-reviewer`. Commit `fix: scheduled readings use the alarm permission Play allows`.

**Needs the real phone and watch, each for one full night:**
1. New install, permission refused: note what starts, when, and any `START_BLOCKED` in the skip list.
2. Permission allowed: the night recording starts at 10 pm, and watch readings arrive at the chosen interval.
3. Permission allowed, then phone and watch restarted: the same result.

**Stop rule:** if readings fail with the permission allowed, do not release. Write down the result and plan again.

### Task 6: Fitify import only in the GitHub version (D1)

If D1 is "keep it", stop here and plan the consent screen, declaration and video separately.

**Files:**
- Create: `app/src/debug/AndroidManifest.xml`
- Modify: `app/src/main/AndroidManifest.xml` (Fitify service block), `app/.../ui/settings/SetupPages.kt:82`, `app/.../mobile/ui/fitify/FitifyCard.kt`

**Interfaces:**
- Produces: `fun fitifyImportAvailable(context: Context): Boolean`, true when the service is in the installed app's manifest.

- [ ] **Step 1: Write the failing test** `importButtonsAreHiddenWhenTheServiceIsMissing`: draw `FitifyCardContent` with `canImport = false`. Assert that no import button is shown and that saved workouts still are.
- [ ] **Step 2:** Move the whole `<service android:name=".fitify.FitifyImportService">` block to the debug manifest, so release builds do not have it.
- [ ] **Step 3:** Add `canImport: Boolean` to `FitifyCardContent` and hide the import buttons and accessibility explanation when it is false. Hide the setup entry too if there are no saved workouts.
- [ ] **Step 4:** Build the release app and check its merged manifest: `git grep` is not enough here. Run `.\gradlew.bat :app:processReleaseMainManifest` and search `app/build/intermediates/merged_manifests/release` for `BIND_ACCESSIBILITY_SERVICE`, `USE_EXACT_ALARM` and `BLOOD_PRESSURE`. Expected: none found.
- [ ] **Step 5:** Commit `build: the Play version has no accessibility service`.

### Task 7: The privacy policy inside the app

Health Connect requires a screen that shows the same policy as Play. Today its "why" link opens the normal Today screen.

**Files:**
- Create: `app/src/main/java/com/pulsehrv/app/mobile/PrivacyPolicyActivity.kt`, `app/src/main/res/raw/privacy_policy.txt`
- Modify: `app/src/main/AndroidManifest.xml:75-92`, `app/.../mobile/ui/settings/SettingsList.kt`
- Test: `app/src/test/java/com/pulsehrv/app/mobile/PrivacyPolicyTest.kt`

**Interfaces:**
- Produces: `const val PRIVACY_POLICY_URL = "https://devasy.github.io/pulsehrv-privacy/"`

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun healthConnectOpensThePolicy() // both the rationale action and ViewPermissionUsageActivity resolve to PrivacyPolicyActivity
@Test fun thePolicyNamesEveryHealthTypeWeRead() // text contains sleep, exercise, heart rate, VO2 max, steps, floors, weight, height
```

- [ ] **Step 2:** Copy the published policy text into `privacy_policy.txt` unchanged. Show it in a scrolling Material 3 page with an "Open on the web" button. It must work without internet.
- [ ] **Step 3:** Move the `ACTION_SHOW_PERMISSIONS_RATIONALE` filter from `MainActivity` to the new activity, and point the `ViewPermissionUsageActivity` alias at it.
- [ ] **Step 4:** Add a "Privacy policy" row to Settings.
- [ ] **Step 5:** Check the published policy against the finished code, including the Polar library added in PR 62. If anything differs, correct the web page first, then the copy.
- [ ] **Step 6:** Run tests and `ui-reviewer`. Commit `feat: privacy policy in the app and in Health Connect`.

### PR B checks before merging

- [ ] `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:bundleRelease :watchface:assembleDebug`
- [ ] `.\gradlew.bat :wear:testDebugUnitTest :wear:assembleDebug` with the Samsung SDK in place
- [ ] CI is green, including the signing step and the "Watch unit tests and debug build" step
- [ ] The watch face still shows PulseHRV's values. It is a separate app (`com.pulsehrv.watchface`), so its complication may need choosing again.

---

## PR C: the upload button

### Task 8: Manual upload to internal testing

**Files:** Create `.github/workflows/play-internal.yml`. Modify `docs/RELEASE.md`.

- [ ] **Step 1:** Create a workflow with `workflow_dispatch` only, `permissions: contents: read`, and `if: github.ref == 'refs/heads/main'`.
- [ ] **Step 2:** Build and sign `:app:bundleRelease` with the four `UPLOAD_*` secrets, in the same way as the `release` job in `build-apk.yml`. Stop with a clear message if any secret is empty.
- [ ] **Step 3:** Before uploading, fail the job unless the package is `com.sanjay.pulsehrv` and the merged release manifest has none of the three entries from Task 6, Step 4.
- [ ] **Step 4:** Upload with `r0adkll/upload-google-play`, pinned by commit SHA. Use `serviceAccountJsonPlainText: ${{ secrets.PLAY_SERVICE_ACCOUNT_JSON }}`, `packageName: com.sanjay.pulsehrv`, `track: internal` and `status: draft`. Write the track in the file; do not make it an input.
- [ ] **Step 5:** Update `docs/RELEASE.md`: new name, done items, the version code rule and how to start the upload.
- [ ] **Step 6:** Commit `build: manual upload to Play internal testing`. Do not run it until the owner or his son says the code is ready.

The service account needs access to PulseHRV only: view app information and release to testing tracks.

---

## Task 9: Moving over (no code)

**Google Cloud, before the new app is installed**
- [ ] In the **same** Google Cloud project as today's sign-in, add an Android OAuth client for `com.sanjay.pulsehrv` with the SHA-1 of the key that signs the GitHub version. A different project would not see the existing backups.
- [ ] After the first Play upload, add a second client with the SHA-1 from Play Console's app signing page. Add the upload key's SHA-1 only if a build signed with it is installed directly.

**Owner's phone and watch (GitHub versions)**
1. In the old app, make a Drive backup and a local copy. Note the number of readings and the oldest date.
2. In the old app, turn off night recording and automatic readings.
3. Install the new phone app beside the old one. Do not remove the old one.
4. Sign in, restore from Drive, and compare the number of readings, oldest date, one sleep night, one strap night, one breathing session and the settings. If Drive shows no backup, restore the local copy and report it.
5. Allow Health Connect, notifications, Bluetooth and exact alarms again. Android does not carry these over.
6. Install the new watch app and remove the old watch app, so only one takes readings.
7. Take one reading on the watch and check that it reaches the new phone app.
8. Use the new app for a week. Only then remove the old app.

**Play internal testing**
- [ ] Use a phone without the GitHub version. The two have the same name but different signatures, so they cannot be installed together.
- [ ] Check camera reading, breathing, backup sign-in and the policy screen. Watch sync is expected **not** to work with a GitHub-signed watch app (D2).

## Play Console work that depends on this plan

- Foreground service declarations for `connectedDevice` and `mediaPlayback`.
- Health apps declaration and a reason for each remaining health permission.
- Data safety, checked against the final build.
- Closed testing needs 12 testers opted in for 14 days in a row before production.
- Google's rules ask health apps to use an organization account. The release uses a personal account, so a rejection is possible.

## Not in this plan

- The watch app on Play closed testing. It needs its own release signing, the Wear OS form factor in Play Console and Samsung's approval for the new name and signing key.
- Publishing to production.
- Replacing the deprecated Google sign-in library and removing the unused `drive.file` access.

## Sources

- Target versions: <https://support.google.com/googleplay/android-developer/answer/11926878>
- Exact alarm policy: <https://support.google.com/googleplay/android-developer/answer/16558241>
- Exact alarms off by default: <https://developer.android.com/about/versions/14/changes/schedule-exact-alarms>
- Starting recordings from the background: <https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start>
- Android 16 changes: <https://developer.android.com/about/versions/16/behavior-changes-16>
- Accessibility policy: <https://support.google.com/googleplay/android-developer/answer/10964491>
- Health Connect policy screen: <https://developer.android.com/health-and-fitness/health-connect/get-started>
- Phone and watch in one listing: <https://developer.android.com/training/wearables/packaging>
- Health apps and account type: <https://support.google.com/googleplay/android-developer/answer/10788890>
