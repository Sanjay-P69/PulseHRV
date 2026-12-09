# PR screenshots: design

**Status:** built 2026-12-09 (phone screens). Watch screens wait for the Samsung SDK in CI.

## Outcome
As the owner, I want every pull request to show me pictures of the phone and watch screens
it changes, so that I can see a change before installing it.

Acceptance checks:
1. Every PR that changes a covered screen gets **one** bot comment showing each changed
   screen as before | after | difference. New screens are shown on their own.
2. A PR that changes no covered screen gets no new pictures in its comment (the comment
   says "No screen changes").
3. The same comment is updated on each push. A new comment is not added each time.
4. The pictures are drawn from fixed sample readings, so the same code always gives the same
   picture.
5. CI time grows by no more than about 5 minutes.

## Approach (researched)
- **Roborazzi** ([takahirom/roborazzi](https://github.com/takahirom/roborazzi), v1.81.0,
  Dec 2026) draws Compose screens with Robolectric on the JVM. It needs no emulator and runs in
  the normal unit-test task. It supports device presets (`RobolectricDeviceQualifiers`),
  including round Wear OS screens.
- The workflow pattern comes from the author's sample
  [roborazzi-compare-on-github-comment-sample](https://github.com/takahirom/roborazzi-compare-on-github-comment-sample):
  1. `StoreScreenshot`: on push to `main`, record the reference pictures and upload them as an
     artifact.
  2. `CompareScreenshot`: on a PR, download `main`'s reference pictures, run
     `compareRoborazziDebug` and upload the results.
  3. `CompareScreenshotComment`: a `workflow_run` job pushes the `*_compare.png` files to an
     orphan `companion_<branch>` branch, then posts or updates one PR comment that shows the
     images inline.
- The comment job runs separately with `pull-requests: write`, because the PR job has
  read-only permissions. This is GitHub's recommended split for untrusted PR code.
- Every third-party action is pinned by commit SHA (AGENTS.md section 11). Companion branches
  older than 14 days are deleted, so the repo doesn't fill up with pictures.

## Change made while building
Several screens read the real clock ("today", dates in headers), so pictures recorded on `main`
on an earlier day would never match. Instead `.github/workflows/build-apk.yml` draws the
**base branch and the PR in the same run** (the phone job's test step records the PR's pictures
for free; a parallel `base-screens` job draws the base, mostly from the Gradle build cache) and `scripts/screenshot_diff.py` compares them pixel by
pixel. Nothing is stored between runs. `screenshots-comment.yml` (runs from `main` only, never
runs PR code) posts one comment and keeps the pictures on `screenshots/pr-<n>`; each run deletes the branches of closed PRs
(a separate `pull_request_target` cleanup trigger failed to start and was removed).

## Which screens (sample data, no repositories or Android services)
These Composables already take plain data as input (checked on PR #8's branch):

| Screen | Composable | Device |
|---|---|---|
| Home score | `ScoreHeroCard(lastSession)` | phone |
| Today's readings | `StoryReadingCardContent(...)` / `StackedReadings(...)` | phone |
| Daily summary | `DailySummaryProgressCard(...)` | phone |
| Reports | `ReportSection(sessions)`, `LearningCard(...)` | phone |
| Trends | `TrendsSection(sessions)` | phone |
| Reading detail | `BeatDetailSection(session)`, `AdvancedMeasures(...)` | phone |
| Skipped readings | `SkippedReadingsCard(skips)` | phone |
| Watch home / measuring / refused / exercise | `IdleWatchHomeScreen`, `ActiveMeasurementScreen`, `RefusedScreen`, `ExerciseScreen` (currently `private`, to become `internal`) | Wear large round |

Each screen is captured in a few states: normal, empty or learning, and low quality or
stale. Phone screens are drawn at 1.0× and 1.3× font size, matching the accessibility rule
in AGENTS.md section 7.

Shared sample data lives in `app/src/test/.../fixtures/SampleSessions.kt`, with fixed dates
and values. The watch has its own copy until the `:core` module exists.

## Constraint: the watch module needs the Samsung SDK
`:wear` only compiles with `wear/libs/*.aar`. Watch screenshots therefore run only when the
`SAMSUNG_HEALTH_SENSOR_AAR_B64` secret (or the private-repo delivery in the follow-up PR) is
available. Until then the comment says "Watch screens not drawn: Samsung SDK not available
in CI".

## Out of scope
- Screenshots on a real device or emulator, and of sensor or background behaviour (those stay
  on the owner's on-device checklist).
- Failing the build on a visual change. Changes are shown for review; they don't block the PR.
- Splitting large files, beyond making the four watch screens `internal`.

## Follow-ups
- PR B: deliver the Samsung SDK to CI. A secret is used if the AAR is under about 35 KB;
  otherwise a private repo plus a read-only token. All actions get pinned by SHA.
- The `ui-reviewer` agent reads the PR's screenshot comment as part of its review.
- Each future screen split adds a screenshot test for the new screen.
