# Reference apps — learn from these before building

When designing a feature, look at how one of these does it (search the repo with
`gh search code --repo <owner/repo> <term>` or `gh api`). Copy the *approach*, not code
from GPL/AGPL projects. All verified active on GitHub as of 2026-12.

## Family projects (check these first — same people, same devices)
| Repo | Why look at it |
|---|---|
| [Devasy/HealthBridge](https://github.com/Devasy/HealthBridge) | Native Kotlin + Compose app using the **Samsung Health Data SDK** and Health Connect. Clean package layout (`data/`, `ui/`, `sync/` WorkManager worker, one ViewModel per feature), JVM tests for mappers/transfer engine, hash-checked `scripts/prepare-sdk.ps1`, honest `VALIDATION.md`. **Closest model for PulseHRV's phone code.** |
| [Devasy/RepForge](https://github.com/Devasy/RepForge) | Production Flutter app: CI (tests, coverage, Gitleaks, dependency review, build check), `rX.Y.Z` release branches → signed APKs/AAB → GitHub Release + Play, `CHANGELOG.md` contract, Superpowers specs/plans in `docs/superpowers/`. **Model for CI/CD and process.** |
| [sameerasw/essentials](https://github.com/sameerasw/essentials) | Kotlin, Material 3 Expressive (~4k★). The UI reference HealthBridge follows. |

## Architecture & code structure (Kotlin + Compose)
| Repo | Why look at it |
|---|---|
| [android/nowinandroid](https://github.com/android/nowinandroid) | Google's official reference app (~22k★). Modularisation (`:core:*`, `:feature:*`), ViewModel + `StateFlow` UI state, offline-first data, Gradle version catalog & convention plugins. **Primary model for our target structure.** |
| [android/compose-samples](https://github.com/android/compose-samples) | Official Compose samples (Jetnews, Jetcaster, Reply). Theming, adaptive layouts, Material 3. |
| [bitwarden/android](https://github.com/bitwarden/android) | Production Compose app (~10k★) handling sensitive data; clean feature packages, strong testing. |
| [thunderbird/thunderbird-android](https://github.com/thunderbird/thunderbird-android) | Large long-lived app migrating legacy code to modular Kotlin — how to refactor gradually. |
| [Automattic/pocket-casts-android](https://github.com/Automattic/pocket-casts-android) | Phone **+ Wear OS** app in one repo, shared modules between phone and watch, sync over Data Layer. Closest structural match to PulseHRV. |

## Wear OS specifics
| Repo | Why look at it |
|---|---|
| [android/wear-os-samples](https://github.com/android/wear-os-samples) | Official samples: Compose for Wear, tiles, complications, Data Layer, **Watch Face Format**, health services. |
| [google/horologist](https://github.com/google/horologist) | Google's Wear OS helper libraries: compose layouts, data layer, health composables, tiles. Use before inventing your own. |
| [android/health-samples](https://github.com/android/health-samples) | Health Services (exercise, passive monitoring, measure client) and Health Connect samples. |

## HRV / health domain
| Repo | Why look at it |
|---|---|
| [Hale-MTU/OpenWatch](https://github.com/Hale-MTU/OpenWatch) | Open Wear OS app measuring overnight HRV, writing to Health Connect (AGPL — ideas only). |
| [Gadgetbridge](https://codeberg.org/Freeyourgadget/Gadgetbridge) | Mature open-source wearable companion: HRV/stress charts, data storage, export (AGPL — ideas only). |
| Lens HRV (F-Droid `com.lenshrv.foss`) | Open-source HRV app computing RMSSD, SDNN and frequency-domain metrics from published research. |

HRV maths reference: *Task Force of the ESC and NASPE (1996), "Heart rate variability:
standards of measurement, physiological interpretation and clinical use"*; Shaffer &
Ginsberg (2017) "An Overview of HRV Metrics and Norms".

## AI skills used in this repo (see `.claude/settings.json`)
| Skill | Source | Purpose |
|---|---|---|
| superpowers | anthropics/claude-plugins-official | Workflow: brainstorm → plan → verify → review |
| chrisbanes-skills | [chrisbanes/skills](https://github.com/chrisbanes/skills) | Compose state, side effects, recomposition, coroutines/Flow |
| material-3 | [hamen/material-3-skill](https://github.com/hamen/material-3-skill) | Material 3 components, tokens, compliance audit (supports Compose) |
| unslop | [heydamir/unslop](https://github.com/heydamir/unslop) | Removes AI-looking UI (~27k★, web-first — principles applied to Compose) |

Antigravity users: copy `skills/unslop` from heydamir/unslop into `.agents/skills/` to get it there too.
