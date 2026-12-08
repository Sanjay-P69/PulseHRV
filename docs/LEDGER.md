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
