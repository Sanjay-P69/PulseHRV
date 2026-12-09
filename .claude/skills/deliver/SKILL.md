---
name: deliver
description: Use whenever committing, opening a PR, or saying a change is finished in PulseHRV. Verifies the build, reviews UI and code, updates the ledger, commits, and enforces the one-open-PR rule. Wraps the Superpowers verification, code-review and finishing-a-branch skills.
---

# Deliver a change (PulseHRV)

Announce: "Using deliver to verify, record and commit this change."
Follow every step in order. Do not skip a step because the change "is small" — the small
ones are where unverified claims slip through.

## 1. Gate: one open PR
Run `gh pr list --state open`.
- An open PR that is **not this branch** → stop. Tell the owner in plain words which PR is
  waiting and what it does; offer to finish/merge-ready it or close it first. Don't open a second.
- This branch already has the open PR → you'll push to it in step 7.

## 2. Verify (REQUIRED SUB-SKILL: superpowers:verification-before-completion)
Run and read the output — quote the final `BUILD SUCCESSFUL`/failure line:
```
./gradlew :app:testDebugUnitTest :app:assembleDebug :watchface:assembleDebug
./gradlew :wear:testDebugUnitTest :wear:assembleDebug   # only if wear/libs/*.aar exists
```
If the Samsung SDK AAR is missing, say plainly that the watch build was not checked
locally. Fix failures before going on. Never weaken a test to pass.
After pushing, check CI (`gh pr checks`) for the pushed commit; the change isn't done until
it's green. CI only builds the watch when the Samsung SDK secrets (`SAMSUNG_HEALTH_SENSOR_AAR_B64_1`/`_2`) are set:
open that run's watch job log and confirm the "Watch unit tests and debug build" step ran.
If it printed the skip message instead, report the watch tests and build as **unverified**.

## 3. Check the outcome
Re-read the user story / acceptance checks you wrote at the start. For each, state how it
is satisfied (build output, unit test, screenshot/preview, or "needs the owner to check on
the watch: <exact steps>"). Anything unmet → back to work, not forward.

## 4. Review
- UI touched (Composables, theme, colours, strings shown to user, watch face) → dispatch
  the `ui-reviewer` agent with the changed files; fix every "must fix".
- Logic/data touched and diff > ~50 lines → REQUIRED SUB-SKILL:
  superpowers:requesting-code-review. Apply superpowers:receiving-code-review to its findings.
- Always scan the diff yourself for: secrets, debug logs of health data, leftover TODOs,
  files >400 lines added, duplicated classes between `:app` and `:wear`.

## 5. Ledger
Prepend an entry to `docs/LEDGER.md` using its template (date, outcome in plain words,
what changed technically, how verified, sources consulted, follow-ups).
If the owner will notice the change, add a plain-language line under `[Unreleased]` in
`CHANGELOG.md`. In "Verified", keep automated evidence (build/tests) separate from
on-device evidence; anything only provable on the watch/phone is listed as "owner to check".

## 6. Commit
Stage only the files of this change (never `git add -A` blindly; never zips, APKs,
`local.properties`, keystores). Message:
```
type(scope): what changed for the user

Why, in 1-3 lines. Verified: <build/test result>.
```

## 7. Branch & PR (REQUIRED SUB-SKILL: superpowers:finishing-a-development-branch)
- Working on `main`? Move the commit to a branch `type/short-topic` first.
- Push and open/update the PR with `.github/pull_request_template.md`. The first section
  is plain language for the owner.
- Do **not** merge. Tell the owner: what changed for him, how it was checked, and
  "merge it when you're happy — I'll start the next thing after that".

## 8. Report
Final message, in this order: what changed (plain words) → how verified → what he needs
to do (install/test steps) → the PR link. Keep it short.
