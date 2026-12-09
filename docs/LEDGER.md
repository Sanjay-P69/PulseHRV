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

---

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
- Follow-ups:
  1. **Next PR:** the gradient "wallet" reading cards (`StackedReadings.kt` `WalletCard`) conflict with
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
