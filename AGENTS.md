# PulseHRV — Instructions for AI coding agents

This file is the single source of truth for **every** AI agent working in this repo
(Claude Code reads it via `CLAUDE.md`; Antigravity / Gemini / Codex read it directly).
Keep it under ~200 lines. If a rule here conflicts with a skill or plugin, this file wins.

---

## 1. Who you are working for

The owner is a **civil engineer (58), a general manager — not a programmer**. He describes
what he wants in everyday words ("the graph looks crowded", "readings stop at night").
He cannot review code, choose libraries, or judge architecture. **You are the tech lead.**

So:
- **Translate, don't interrogate.** Turn his words into a concrete outcome yourself. Ask at
  most **one** question, only when two reasonable readings lead to different apps, and offer
  2–3 plain-language choices (e.g. "A) bigger numbers, B) fewer numbers, C) both").
- **Never ask him technical questions** (which library, Room vs DataStore, rebase or merge…).
  Decide, using section 4 (search OSS first), and write down why in the ledger.
- **Report in plain language.** Start every final reply with *what changed for him on the
  phone/watch*, then how you checked it, then anything he must do (install, tap, grant).
  No jargon without a 5-word explanation. Engineering analogies work well
  (e.g. "a shared module is like a standard drawing reused across sites").
- **Protect him from himself.** If a request would hurt battery, privacy of health data,
  measurement accuracy, or would lose his recorded history, say so plainly and propose a
  safer way before doing it.

## 2. What the product is

Personal HRV (heart-rate variability) monitor: a **Wear OS watch app** measures pulse
intervals and computes HRV (manually and on a schedule), sends results to a **phone app**
that shows history/trends, makes PDF reports and backs up to Google Drive, plus a
**watch face**. User stories: `docs/USER_STORIES.md`. Design direction: `docs/DESIGN_SPEC.md`.
Known problems & refactor plan: `docs/CODE_REVIEW.md`.

| Module | What it is | Package |
|---|---|---|
| `:app` | Phone app (Jetpack Compose, Material 3) | `com.pulsehrv.app.mobile` |
| `:wear` | Watch app + sensor service + HRV maths | `com.pulsehrv.app` |
| `:watchface` | Watch Face Format (XML only, no code) | `com.pulsehrv.watchface` |

Phone and watch apps **must keep the same `applicationId` and signing key** — the Wear
Data Layer only connects apps that match. It is `com.sanjay.pulsehrv` (the Google Play name, since 1 Jan 2027;
the code packages above keep their old names). Never change it. The watch's `versionCode` is the phone's plus 10000.

## 3. How to work: outcome-first (not test-first)

Use the Superpowers workflow, tuned for a one-person, outcome-driven project:

1. **Restate the outcome** in one sentence as a user story
   ("As Dad, I want X on the watch so that Y"), plus 2–4 *observable* acceptance checks
   ("after a manual reading, the phone shows it within 10 s"). Add/update it in
   `docs/USER_STORIES.md` if it is new.
2. **Size it.** Tiny (copy, colour, one-file fix) → just do it. Anything bigger →
   `superpowers:brainstorming` (you answer most of its questions yourself from the docs)
   then `superpowers:writing-plans`. Save the design as
   `docs/superpowers/specs/YYYY-MM-DD-<topic>-design.md` and the plan as
   `docs/superpowers/plans/YYYY-MM-DD-<topic>.md`, so the next session (or tool) can pick
   them up. Bugs → `superpowers:systematic-debugging` first.
3. **Search before building** (section 4).
4. **Build the smallest slice that delivers the outcome**, in small steps that each compile.
5. **Tests where they pay:** write unit tests for *pure logic* (HRV maths, artifact filter,
   data parsing, scheduling rules) — those are where silent wrong numbers hide. Do **not**
   write tests for Compose layout or glue code; verify those by building and by preview/screens.
6. **Verify before claiming done** (`superpowers:verification-before-completion`):
   run the build commands below and quote the result. "Should work" is not done.
   **Keep two kinds of evidence apart:** *automated* (tests, build, lint, CI) and
   *on-device* (it really happened on the watch/phone). Sensors, background readings,
   battery, Bluetooth sync and Samsung SDK behaviour can only be proven on the device.
   Never claim those work from a build alone. Instead give the owner numbered steps to try
   and say exactly what is still unverified.
7. **Ship** with the `deliver` checklist (section 6), update the ledger.

Prefer finishing one outcome completely over starting several.

## 4. Research first — someone has probably solved it

Before designing anything non-trivial (a feature, a data flow, a sensor/scheduling trick,
a chart, an algorithm), **search online** for how established open-source apps or official
Android docs do it, and copy the *approach* (respect licences; don't paste GPL code into
this repo). Validate process questions online too — the owner cannot guide you on them.
Record the source link in the ledger entry. Go-to references: `docs/REFERENCE_APPS.md`.

Priority of sources: official Android / Wear OS docs & samples → Google's reference apps
(Now in Android, wear-os-samples, Horologist) → mature OSS apps → blog posts.
For HRV maths: Task Force of ESC/NASPE 1996 standard and peer-reviewed definitions.

## 5. Code structure rules (where things go)

The codebase grew from AI scaffolding and has very large files. Move toward this shape
**gradually** (see phased plan in `docs/CODE_REVIEW.md`); never as one giant rewrite.

- **One screen = one folder** `ui/<feature>/` with `XxxScreen.kt` (Composable, no logic),
  `XxxViewModel.kt` (state as `StateFlow<XxxUiState>`), optional `components/`.
- **Data** lives in `data/` (repositories, storage, Drive backup, Wear Data Layer). UI never
  talks to storage or network directly — it goes through a ViewModel → repository.
- **HRV maths & filters are pure Kotlin** with no Android imports, so they can be unit-tested
  and shared. Target: a shared `:core` module used by both `:app` and `:wear`
  (today `MeasurementSession` and `TelemetryPacket` are duplicated in both — never add
  a third copy; when you touch them, move them toward `:core`).
- **File size:** no new file over ~400 lines; when you edit a file already over 800 lines,
  extract the part you touch into its own file first (a "boy-scout" move, its own commit).
- Kotlin + Compose + Material 3 + coroutines/Flow only. No XML layouts, no LiveData, no RxJava,
  no new dependency without a reason in the ledger. Versions go in `gradle/libs.versions.toml`.
- Long-running/background work: respect Wear OS battery rules (foreground service with
  proper type, WorkManager/alarms per official guidance). Always release sensors.
- Health data stays on device / the owner's own Drive. No analytics, no third-party upload,
  no logging of raw readings to Logcat in release builds.

## 6. Delivering a change (`deliver` checklist)

Claude Code: run the project skill `/deliver`. Other agents: follow these steps manually.

1. Tests and builds pass — the commands in section 10 (Windows: `.\gradlew.bat ...`).
2. If UI changed: run the UI review (section 7) and fix what it finds. After pushing, open
   the PR's "PulseHRV screen changes" comment and check the pictures match what you meant.
   A new screen gets a test in `app/src/test/.../screenshots/PhoneScreensTest.kt`.
3. Self-review the diff (`superpowers:requesting-code-review` for anything non-tiny).
4. Append an entry to `docs/LEDGER.md` (newest on top). If the owner will notice the
   change, add a plain-language line under `[Unreleased]` in `CHANGELOG.md`.
5. Commit with a clear message: `type(scope): what changed for the user`
   (types: feat, fix, ui, refactor, perf, docs, chore, build).
6. PR rules (section 8).

## 7. UI / UX rules

- Follow **Material 3** (phone) and **Wear OS Material / Horologist patterns** (watch):
  round-screen safe areas, big touch targets (≥48dp phone, ≥52dp watch), scrolling lists
  with `ScalingLazyColumn`/`TransformingLazyColumn` on watch.
- Design for the real user: older eyes → large readable numbers, high contrast,
  dark theme on watch, one main number per screen, plain words ("Stress: Low") with the
  technical value (RMSSD 42 ms) secondary. Explain any metric in one tap.
- **No AI-slop UI:** no purple/neon gradients, glows, emoji as icons, random card styles,
  ALL-CAPS shouting, decorative animations, or inconsistent spacing. Use theme tokens
  (`MaterialTheme.colorScheme`, `typography`, a spacing scale) — never hard-coded colours.
- **Every UI change gets reviewed** before commit: Claude Code uses the `ui-reviewer`
  agent (`.claude/agents/ui-reviewer.md`), which applies the `material-3` and `unslop`
  skills. Other agents: check the list above against the changed screens.

## 8. Pull requests: one at a time

Many open PRs from different AI sessions conflict and go stale. So:

- **At most one open PR.** Before creating a branch, run `gh pr list --state open`.
  If one exists: finish it (fix, verify, ask the owner to merge) or close it with a comment
  explaining why — **then** start new work. Never stack a new branch on an unmerged one.
- Branch from fresh `main` (`git switch main && git pull`), name `type/short-topic`.
- One outcome per PR, small enough to describe in 3 plain sentences. PR description:
  *What changes for you* (plain language) → *How I checked it* → *Technical notes*.
- Prefer **squash merge**; delete the branch after merge. Rebase on `main` if it moved.
- Never force-push `main`, never merge without the owner's OK, never commit secrets,
  keystores, `local.properties`, APKs or zips.

## 9. Ledger

`docs/LEDGER.md` is the project's memory across sessions and tools. **Read the top ~5
entries at the start of every session.** Append one entry per delivered change, decision,
or failed attempt worth remembering (template at the top of the file). Short, factual.

## 10. Commands

```
./gradlew :app:testDebugUnitTest :app:assembleDebug    # phone tests + APK → app/build/outputs/apk/debug/
./gradlew :wear:testDebugUnitTest :wear:assembleDebug  # watch tests + APK (needs Samsung SDK, below)
./gradlew :watchface:assembleDebug                     # watch face
./gradlew lint                                         # Android lint
```
JDK 17, Android SDK at `ANDROID_HOME`. Windows: use `.\gradlew.bat`.

- **Samsung Health Sensor SDK**: the watch needs `wear/libs/samsung-health-sensor-api-*.aar`,
  downloaded by the owner from Samsung Developers. It is licensed — **never commit it**.
  Put it in place with `./scripts/prepare-sdk.ps1 -SdkPath <path-to-aar>`.
  If it's missing locally, build the phone + watchface, say the watch build was skipped and why.
- **CI** (`.github/workflows/build-apk.yml`) currently runs only `:app:testDebugUnitTest`
  + `:app:assembleDebug`, and `:wear:testDebugUnitTest` + `:wear:assembleDebug` **only when**
  the Samsung SDK secrets are set (`SAMSUNG_HEALTH_SENSOR_AAR_B64_1` + `_2`, the AAR's base64
  split in two because one secret is limited to 48 KB; otherwise the watch job passes after a
  skip message, so a green check is not proof). It does **not** build `:watchface` or run
  `lint`; run those locally. A PR is not done until CI is green.
- **Images**: launcher icons and other `res/` images must be committed (an old `.gitignore`
  ignored `*.png`, which broke clean builds).

## 11. CI/CD target (sister project as the model)

The owner's son runs a production pipeline in `Devasy/RepForge` (Flutter) and a native
Kotlin Samsung app in `Devasy/HealthBridge`. Reuse their patterns, adapted for Gradle,
one small PR at a time, after the current PR is merged:
1. **CI on every PR:** unit tests, debug builds, Android lint, Gitleaks secret scan,
   dependency review (pin action versions by SHA, like RepForge `ci.yml`).
2. **Signed release APKs:** keystore stored only as a GitHub secret, decoded in CI.
3. **Release branches** `rX.Y.Z`: the version comes from the branch name and the notes from
   `CHANGELOG.md`. Merging builds, tags and attaches the APKs to a GitHub Release.
   No Play Store unless the owner asks.
4. **Per-change doc set** for bigger features, from HealthBridge: `PRODUCT.md` (who/why),
   `DESIGN`, `SPECIFICATION`, `VALIDATION.md` (automated vs device evidence, known limits).
