@AGENTS.md

# Claude Code specifics

The rules above (AGENTS.md) are shared with every AI tool. These lines add Claude-only wiring.

- **Session start:** read the top of `docs/LEDGER.md` and run `gh pr list --state open`
  before doing anything else. If a PR is open, tell the owner in one line and finish it first.
- **Plugins** (declared in `.claude/settings.json`, installed on first trust of the folder):
  - `superpowers` — process skills: brainstorming, writing-plans, systematic-debugging,
    verification-before-completion, requesting-code-review, finishing-a-development-branch.
    Use test-driven-development **only** for pure logic (HRV maths, filters, parsers).
  - `chrisbanes-skills` — Compose state, side effects, recomposition, coroutines/Flow.
    Use whenever writing or changing Kotlin/Compose code.
  - `material-3` — Material 3 components, theming, and the MD3 compliance audit.
  - `unslop` — finds and removes "AI-looking" UI. Applied by the `ui-reviewer` agent.
- **Project skill `/deliver`** (`.claude/skills/deliver/`) — the commit/PR checklist.
  Always use it to commit; it wraps the Superpowers verification and review skills.
- **Agents** (`.claude/agents/`):
  - `ui-reviewer` — run after every change that touches a Composable, theme, or watch face.
  - `ux-designer` — run when the owner asks for a new screen/feature or "make it look better";
    it designs from `docs/USER_STORIES.md` and updates `docs/DESIGN_SPEC.md`.
- **Research:** use WebSearch (and `gh api` to inspect OSS repos) per AGENTS.md section 4.
- **Subagents:** only for genuinely independent work (e.g. review while you build).
  Don't fan out for small tasks — it's slower and costlier for a one-person project.
