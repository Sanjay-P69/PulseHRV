# PR screenshots: implementation plan

Design: `docs/superpowers/specs/2026-12-09-pr-screenshots-design.md`.
**Start only after PR #8 is merged.** Rebase this branch (`ci/screenshot-previews`) onto
`main` first, because the screens come from PR #8.

Each step builds on its own. Verify with `./gradlew :app:testDebugUnitTest`.

## 1. Dependencies
- `gradle/libs.versions.toml`: add `roborazzi = "1.81.0"` (library: `roborazzi`,
  `roborazzi-compose`, `roborazzi-junit-rule`; plugin: `io.github.takahirom.roborazzi`),
  `robolectric = "4.18.1"`, and `androidx-compose-ui-test-junit4` / `ui-test-manifest` from the BOM.
- Apply the plugin in `:app` and `:wear`. Add these settings:
  - `testOptions.unitTests.isIncludeAndroidResources = true`
  - `roborazzi { outputDir.set(file("src/test/screenshots")) }`. **Do not** commit the
    pictures: add `**/src/test/screenshots/` to `.gitignore`. Reference pictures come from
    `main`'s CI artifact.
- Check that the root build still works: `./gradlew :app:testDebugUnitTest`.

## 2. Sample data
- Add `app/src/test/java/com/pulsehrv/app/mobile/fixtures/SampleSessions.kt` with 14 days of
  fixed `MeasurementSession`s (some low quality, some morning, some tagged, some exercise) and a
  fixed "now" (`2026-12-01T09:00`).
- Use it in every screenshot test. Never use `System.currentTimeMillis()` in a test.

## 3. Phone screenshot tests
- Add `app/src/test/java/com/pulsehrv/app/mobile/screenshots/PhoneScreensTest.kt`.
- Annotate it with `@RunWith(AndroidJUnit4::class)`,
  `@GraphicsMode(GraphicsMode.Mode.NATIVE)` and
  `@Config(qualifiers = RobolectricDeviceQualifiers.Pixel7, sdk = [34])`.
- Write one test per row of the design table and state:
  `composeRule.setContent { PulseHrvTheme { ... } }`, then
  `composeRule.onRoot().captureRoboImage()`. Name each file `phone_<screen>_<state>.png`.
- Add a 1.3× font-scale variant for Home score, Today's readings and Reports.
- Run `./gradlew :app:recordRoborazziDebug` and look at 3–4 of the pictures to make sure
  they really show content and aren't blank.
- If a Composable calls a repository or `Context` service inside it, don't change it. Leave
  it out and add a note under "Not covered yet" in the spec.

## 4. Watch screenshot tests
- Change `IdleWatchHomeScreen`, `ActiveMeasurementScreen`, `RefusedScreen` and
  `ExerciseScreen` in `WearMainActivity.kt` from `private` to `internal`. Change nothing else.
- Add `wear/src/test/java/com/pulsehrv/app/screenshots/WatchScreensTest.kt` with
  `@Config(qualifiers = RobolectricDeviceQualifiers.WearOSLargeRound)`.
- This only runs where the Samsung AAR is present (locally, and in CI once PR B lands).

## 5. Workflows (copied from the Roborazzi sample, with every action pinned by SHA)
- `.github/workflows/screenshots-store.yml`: on push to `main`, run
  `./gradlew :app:recordRoborazziDebug` (plus `:wear:recordRoborazziDebug` if
  `SAMSUNG_HEALTH_SENSOR_AAR_B64` is set) and upload the `screenshots` artifact (90 days).
- `.github/workflows/screenshots-compare.yml`: on `pull_request`, with `contents: read`:
  1. Download `main`'s `screenshots` artifact into `src/test/screenshots`.
  2. Run `compareRoborazziDebug`.
  3. Upload `screenshot-diff`, plus a `pr` artifact containing the PR number.
- `.github/workflows/screenshots-comment.yml`: on `workflow_run` of `screenshots-compare`,
  with `contents: write` and `pull-requests: write`:
  1. Push the `*_compare.png` files to orphan `companion_<branch>`.
  2. Upsert one comment that starts with `PulseHRV screen changes`. It is grouped as Phone and
     Watch and leads with one plain-language sentence for the owner.
  3. With no changes, say "No screen changes".
  4. Delete `companion_*` branches older than 14 days.
- New screens (no reference picture yet): Roborazzi saves them as `_actual.png`, so include
  those as "New screen" as well.
- The first run on `main` creates the references. Until then the comment says
  "Reference pictures will exist after this PR is merged".

## 6. Rules and docs
- AGENTS.md section 6: "If UI changed, open the PR's screenshot comment and check it before
  asking the owner to merge."
- `.claude/agents/ui-reviewer.md`: if a PR exists, read its screenshot comment images too.
- `docs/LEDGER.md` entry, plus a `CHANGELOG.md` line ("Each change now shows pictures of the
  screens it changes").

## 7. Verify (per /deliver)
- Locally: `:app:testDebugUnitTest :app:recordRoborazziDebug` passes and produces about 15
  images. Open three of them.
- On the PR itself:
  1. The comment appears with "Reference pictures will exist after merge".
  2. After merge, a throw-away test PR that changes a colour shows a before | after |
     difference image.
  3. Close that test PR without merging.
- Record the CI time added, and check it is under 5 minutes.
