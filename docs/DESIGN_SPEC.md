# PulseHRV design spec

**Status:** proposal, 2026-12-08. Written by the `ux-designer` agent from `docs/USER_STORIES.md`,
`docs/CODE_REVIEW.md`, `AGENTS.md` section 7 and the screens on branch
`claude/project-thread-24ljn1` (PR #3). Story codes (B1, D2, ...) refer to `USER_STORIES.md`;
finding codes (C9, U8, ...) refer to `CODE_REVIEW.md`. No app code was changed.

The user: a 58-year-old civil engineer, not technical. He wants one answer —
*how stressed or recovered am I, and is it getting better?* — on a small round watch and on a phone.

---

## 1. Design principles

1. **One answer first.** Every surface leads with one word and one number ("Recovered · 72").
   The technical value (RMSSD 42 ms) sits underneath, never on top.
2. **Compare with his own normal, not with strangers.** Oura, Fitbit and Garmin all score against a
   personal baseline; we say "above / within / below your normal" and show the band.
3. **One state, computed once.** Hero, reading row, tile, complication, widget and PDF must show the
   same word for the same reading. Today they can disagree (see 2.1).
4. **Quiet frame, one bright moment.** Neutral surfaces and text; colour is spent only on the
   status and on the one chart per screen. No gradients, glows, coloured shadows or emoji.
5. **Readable at arm's length.** Body text ≥ 16 sp on phone, numbers in tabular figures, contrast
   ≥ 4.5:1, touch targets ≥ 48 dp (phone) / ≥ 52 dp (watch).
6. **Never colour alone.** Each state has a word, a shape and a colour; the scale works in greyscale.
7. **Say why, then what to do.** Low quality, refused start, stale data: one plain sentence with
   the reason and the fix ("Too few clean beats. Tighten the strap and sit still.").

---

## 2. Research summary (approach, not branding)

| App | What it does well | What we take |
|---|---|---|
| Oura Readiness | 0–100 score, four named bands (85+ Optimal, 70–84 Good, 60–69 Fair, <60 Pay attention); "contributors" list with a bar each; tells you baselines need ~2 weeks [1][2] | Named bands; a contributor list under the score; explicit "still learning your normal" state |
| Fitbit / Google Daily Readiness | Score built from HRV, sleep and resting HR **against personal baseline**; first score only after 4 days, better after 2 weeks [3][4] | Baseline-relative wording; a clear "building baseline (day 3 of 7)" state |
| Garmin Body Battery | Fuel-gauge metaphor, 0–100 in four bands (0–25 low … 76–100 very high); day graph coloured by rest vs stress, grey when too active to read [5] | A day chart whose colours each mean one thing; grey for "no valid reading" |
| Samsung Health stress | Measure → sit still → result on watch, trend on phone; green = low, red = high, dotted average line; "rest 30 min and measure again" [6][7] | Watch shows the result, phone shows the trend; dotted line for "your normal"; retry advice |
| Welltory | Stress / Energy / Health scores with a "?" next to each score; explicitly "not a medical app" [8][9] | One-tap explanation per score; a not-medical-advice line on the explainer and PDF |
| Elite HRV | Morning readiness + ANS balance gauge; reviewers complain the score is not explained [10] | Lesson: an unexplained score is worse than no score |

Wear OS guidance [11][12][13][14]: tiles get about **7 seconds** of attention, one task per tile,
show when cached data was last updated, don't put the app icon in the tile; complications are a
single glanceable unit and tap into the app; put highest-priority content in complications and
notifications, detail in tiles and the app. Material 3 Expressive for Wear [15]: the edge-hugging
**EdgeButton** for the primary action, `TransformingLazyColumn` lists, 3-slot tile `PrimaryLayout`,
dynamic colour recommended for tiles.

### 2.1 Honest review of the current branch (`claude/project-thread-24ljn1`)

What is good and must stay: the plain sentence first on each reading (D2), tone **symbols** next to
colour (`toneSymbol`), the Okabe-Ito-based status hues and `PaletteContrastTest`, the 48 dp header
chip, the single `ScoreHeroCard`, the "baseline still being built" empty state, a 4 dp spacing scale.

What conflicts with AGENTS.md §7 and the `unslop` rules:

- **Wallet cards** (`StackedReadings.kt` `WalletCard`): per-state two-stop gradients with hard-coded
  hex (`walletGradient`), a 10 dp drop shadow, a white 14 % hairline, a white pill button, and the
  state word in **UPPERCASE with letter-spacing**. The card body becomes the colour, so colour is on
  the chrome instead of on the one number that matters. This is the "glossy card" slop pattern.
- **Hidden data:** the horizontal pager shows one reading at a time and "tap card = next card" is a
  hidden gesture. A user who wants "how did today go?" must swipe through N cards. A plain list
  answers it at a glance. The pager plus "Show all" plus "Stack readings" are three modes for one list.
- **Two state systems:** the hero uses `scoreState(energy)`; the cards use `state(session, baseline)`
  (RMSSD vs baseline + stress). The same reading can be "Calm and recovered" in the hero and
  "Mildly busy" on its card. Fix before any visual work.
- **Theme outside Material:** `HealthColors` is a parallel colour system (including a violet
  `accent` = slop hue) and most `Text` calls pass raw `fontSize = 12.sp/13.sp`; bodySmall is 12.5 sp.
- **Emoji as labels** in the activity prompt (`MainScreen.kt` ~416), "⚠" in the signal hint.
- **Watch app:** every colour hard-coded (`WearMainActivity.kt`), a **red** Measure button (red reads
  as alarm), "ON/OFF" caps, "Now 3m", "BPM • SDNN … ms" jargon on the home screen; Wear Material 2
  components rather than Wear M3 (`EdgeButton`, `TransformingLazyColumn`).
- **Watch face:** three editor options that do nothing (U10) with names like "Ultra Night Stealth",
  "Tactical Titanium Slate" — marketing words, not choices.
- **Tile:** hard-coded colours, no "updated 9:40" freshness line.

Verdict: the information content of PR #3 is right; the wallet visual treatment should be replaced
by a plain list, not polished.

---

## 3. Information architecture

**Phone** (bottom navigation, 3 destinations — "Data Insights" and Trends merge into History)

| # | Screen | Reached from | Stories |
|---|---|---|---|
| P1 | **Today** (home) | tab 1 | D1, D2, D4, E2 (7-day direction) |
| P2 | Reading detail | tap a reading row | D2, D5, D6, F1 |
| P3 | Measuring (live) | Measure button, or watch started | D3, B3 |
| P4 | **History**: Day / Week / Month | tab 2 | E1, E2 |
| P5 | "How the scores work" sheet | (i) next to any score | U9 |
| P6 | **Settings** (grouped) | tab 3 | A2–A4, C4, C5, G1–G3, I1, I4 |
| P7 | Setup checklist | first launch; Settings › Setup | A1–A4 |
| P8 | Home-screen widget | launcher | E3 |

**Watch:** W1 Home · W2 Measuring · W3 Result · W4 Can't measure · W5 Exercise · W6 Watch settings.
**Tile** T1 · **Complication** K1 · **Watch face** WF1.

---

## 4. Phone screens

### P1 Today
Purpose: "how am I now, how was today, is it getting better" (D1, D2, E2). Primary element: the
latest state word + Recovery score. Secondary: comparison to normal, 7-day direction, today's list.
Action: Extended FAB "Measure" (bottom-right, 56 dp, label always visible).

```
 PulseHRV                     [● Watch connected]
 ┌──────────────────────────────────────────────┐
 │  Recovered                          (i)      │  headlineMedium, status colour + ●
 │  72                                          │  displayLarge, tabular
 │  HRV 42 ms · within your normal (35–48)      │  bodyLarge
 │  Last 7 days: steady  ─────────╮____         │  sparkline + word (better/steady/lower)
 │  Measured 9:40 · Auto                        │  bodyMedium, muted
 └──────────────────────────────────────────────┘
 Today                                   Select
 ● 9:40   Recovered      72   HRV 42   Auto     >
 ◆ 13:10  A bit busy     58   HRV 31   Manual   >
 ○ 07:05  Low quality    —    too few beats     >
 [Today's summary: 2 lines + "Read more"]
                                     ( + Measure )
```
- Reading rows: M3 `ListItem`, 72 dp, leading shape+colour, headline = time + state word, trailing
  = score. Low quality rows show the reason (U8) in muted text, no score.
- States: **empty** ("No readings yet. Put the watch on snugly and tap Measure."); **building
  baseline** ("Learning your normal: day 3 of 7" with progress, word shown without "vs normal");
  **stale** (latest > 6 h: "Last reading 7 h ago" in muted text, no warning colour); **offline**
  (existing `OfflineBanner`, keep); **loading** (skeleton of the hero only, no spinner over content).

### P2 Reading detail (full-screen, not a dialog)
Purpose: D2, D5, D6, F1. Primary: the plain sentence. Secondary: metric list, tachogram, tags.
Top app bar: back, time + trigger as title, overflow (Share PDF, Recalculate, Delete).
```
 ← 9:40 · Auto                               ⋮
 Recovered · 72
 "Calm and recovered. A good time for effort or focus."
 ─ Numbers ────────────────────────────────────
 HRV (RMSSD)          42 ms   normal 35–48  (i)
 Heart rate           61 bpm
 Stress index         28      low           (i)
 Breathing            13 /min
 Beat quality         212 of 214 beats kept
 ─ Beats ─ [tachogram, one colour + grey rejected]
 ─ Tags ─ [coffee] [poor sleep] [+ Add]
```
Delete uses a confirm dialog (existing copy is good). States: no stored beats → one-line note (keep).

### P3 Measuring
Keep the current full-screen layout (ring, mm:ss, live bpm, Cancel). Changes: show **"Starting on
your watch…"** until the first packet with `isMeasuring180s` (U1); replace "⚠" with a warning icon
+ text; refusal (C9) becomes a full-width message with the reason and fix, then returns to P1.

### P4 History
Segmented button **Day · Week · Month**. Day = today's `InsightView` chart (Day/Night switch kept)
with the personal band shaded and a date stepper (‹ Mon 7 Dec ›). Week/Month = `TrendsView` daily
medians, dotted line for "your normal", sleep bars only when Health Connect is connected. One metric
at a time via a filter chip row (Recovery · HRV · Heart rate · Stress). One chart per screen.

### P5 How the scores work (modal bottom sheet)
One paragraph per score, the bands with their words, "Built from your own last 7 days",
"PulseHRV is not a medical device." Opened by every (i).

### P6 Settings
Group with M3 list sections, each row ≥ 56 dp: **Watch** (connection, auto readings, morning
reading, beat filter) · **Health Connect** · **Backup** (Drive auto-sync, last synced, restore, export
file) · **Profile** · **About** (How scores work, version). Remove "Hourly trigger source" (U2).
Settings that must reach the watch show "Will apply when the watch connects" if offline (A7).

### P7 Setup checklist
Four rows with a tick or a button: Watch app installed and connected · Phone notifications (A3/C12)
· Health Connect (optional) · Drive backup (optional). Shown on first launch and when an item breaks.

### P8 Widget (2×1 and 2×2)
State word + score + "9:40". 2×2 adds "HRV 42 · normal 35–48". Stale > 6 h → time in muted text.
Uses dynamic colour (Glance `GlanceTheme`) with the status colour only on the ● shape.

---

## 5. Watch screens (Wear OS Material 3)

All screens: black background, content inside the round safe area, primary action as `EdgeButton`.

```
 W1 Home                W2 Measuring           W3 Result
    ╭──────────╮           ╭──────────╮           ╭──────────╮
   │ Recovered  │         │   2:14     │         │ Recovered  │
   │    72      │         │  61 bpm    │         │    72      │
   │ 9:40 · ●   │         │ Sit still  │         │ HRV 42 ms  │
   │ [Auto: 1h] │         │ ◯ progress │         │ normal     │
    ╰─[Measure]─╯          ╰──[Stop]───╯          ╰──[Done]───╯
```
- **W1 Home** (B1, C1): primary = last state word + score (display style, ≥ 40 sp) with time.
  Secondary (scroll, `TransformingLazyColumn`): Auto readings toggle chip, Exercise, Phone link.
  Measure = `EdgeButton` in `primary` (teal), not red. Empty: "No reading yet". Stale: time muted.
  Phone link shows "Phone: connected / paused to save battery" (B7) as a word, not caps.
- **W2 Measuring** (B1, B4): circular progress around the bezel, mm:ss large, bpm below, one hint
  line ("Sit still" → "Signal weak: tighten the strap" in warning colour + icon). Stop = EdgeButton.
- **W3 Result** (B1): shown after the double vibration; same word as the phone. Low quality:
  "Not enough clean beats. Try again sitting still." + Retry EdgeButton.
- **W4 Can't measure** (B3): icon + "Watch is charging" / "Not on your wrist" + one fix line; stays
  until tapped or 5 s (3 s today is too short to read).
- **W5 Exercise** (B6): elapsed time + bpm; on stop, "Cooling down 0:45" then HR recovery result.
- **W6 Watch settings**: only what must be on the wrist (auto readings on/off, phone link). All
  else lives on the phone.

**T1 Tile** — 3-slot `PrimaryLayout`: title "Recovery", main slot = score + state word,
bottom = EdgeButton "Measure". Add "Updated 9:40" line (Wear guidance). Dynamic colour; status
colour only on the word's dot. Empty: "--" + "No reading yet".
**K1 Complication** — `RANGED_VALUE` 0–100 (renders as an arc on most faces) with short text = score,
plus `SHORT_TEXT` fallback; tap starts a reading (keep). No data → "--".
**WF1 Watch face** — keep accent colour + complication slots; remove the three dead options (U10)
unless implemented; rename colours to plain names ("Orange, Teal, Blue, Red, Green").

---

## 6. Design tokens (Material 3 roles)

Replace `HealthColors` with `MaterialTheme.colorScheme` + one small extended-colour object for
status, provided via `CompositionLocal`. Static scheme (no dynamic colour on phone, so status hues
stay predictable); dark and light both supported. Hex below are starting values; `PaletteContrastTest`
must pass for every text-on-surface pair.

| Role | Dark | Light | Use |
|---|---|---|---|
| `primary` / `onPrimary` | #5EC8B8 / #00201C | #006B60 / #FFFFFF | Measure button, selection, links |
| `primaryContainer` | #00504A | #9EF2E4 | selected chip, FAB container |
| `surface` | #111416 | #F7F9F9 | screen background (neutral graphite, no tint) |
| `surfaceContainerLow/…/High` | #191C1E / #1D2022 / #272A2C | #F1F4F4 / #EBEEEE / #E5E9E9 | cards, sheets, list sections |
| `onSurface` / `onSurfaceVariant` | #E1E3E3 / #BFC8C6 | #191C1C / #3F4947 | primary / secondary text |
| `outlineVariant` | #3F4947 | #BEC9C6 | hairlines, dividers |
| `error` | #FFB4AB | #BA1A1A | only real errors (sync failed), never "stressed" |
| `tertiary` | — | — | not used; drop the violet accent |

**Status scale (extended roles, Okabe-Ito based, colour-blind safe, always with word + shape):**

| State (word) | Shape | Dark ink | Light ink | Recovery band |
|---|---|---|---|---|
| Recovered | ● filled circle | #34D399 | #0B7A5C | 75–100 |
| Normal | ● ring | #56B4E9 | #0369A1 | 55–74 |
| A bit busy | ◆ diamond | #FBBF24 | #9A5B00 | 35–54 |
| Strained | ▲ triangle | #FF8A5B | #B43C0C | 0–34 |
| No valid reading | ○ dashed | `onSurfaceVariant` | `onSurfaceVariant` | — |

Status colour appears on the shape, the state word and chart marks only — never as a card fill.
Band thresholds are placeholders; whatever they are, they live in one function (principle 3).

**Type (phone, M3 scale, system sans, `tnum` on all numbers):** displayLarge 57 sp (hero score) ·
headlineMedium 28 sp (state word) · titleLarge 22 sp (screen titles) · titleMedium 16 sp medium
(section labels, sentence case) · bodyLarge 16 sp (default body) · bodyMedium 14 sp (secondary only)
· labelLarge 14 sp medium (buttons). Nothing below 14 sp except chart axis labels (12 sp). No
caps, no letter-spacing on labels. Support font scale 200 % without clipping the hero.
**Watch:** Wear M3 typography — numeralLarge/displayLarge for the score, titleMedium for the word,
bodyMedium for the one secondary line.

**Spacing (4 dp grid):** 4 · 8 · 12 · 16 · 24 · 32. Screen edge 16; card padding 16; between list
rows 0 (dividers or 8 gap, pick one app-wide: 8); between sections 24.
**Corner radii (M3 shape scale):** extraSmall 4 (chips' inner marks) · small 8 · medium 12 (cards,
list sections) · large 16 (FAB, sheets top) · full (chips, status pill). One radius per component type.
**Elevation:** tonal only (surfaceContainer levels); no drop shadows. **Motion:** standard M3 easing
for screen changes and the score ring fill; no decorative or looping animation.

---

## 7. Copy guide

| Today | Use instead | Secondary/technical label |
|---|---|---|
| Energy (score) | **Recovery** (0–100) | "PulseHRV recovery index" in the explainer |
| RMSSD | **HRV** | "HRV (RMSSD) 42 ms" on detail screen |
| Heart Elasticity (SDNN) | **Heart-rhythm variation** | "SDNN-like spread" until it is a true SDNN |
| Stress (Baevsky %) | **Stress index**: low / medium / high | "Baevsky stress index" |
| Calm and recovered / Balanced / Mildly busy / Strained / Low recovery | **Recovered / Normal / A bit busy / Strained** (+ "Low recovery" only if kept as a separate rule) | — |
| Low quality | **Not enough clean beats** (+ "54 of 100 needed") | — |
| Watch offline / Disconnected | **Watch not connected** | — |
| Data Insights | **History** | — |
| Auto · 1 hr | **Auto** (time already shown) | interval in Settings |
| Now 3m | **Measure** | "3 minutes" under the button once |
| ON / OFF | toggle switch with the label "Auto readings" | — |

Rules: sentence case everywhere; numbers with units; compare with "your normal", never "the
average person"; verbs on buttons (Measure, Share PDF, Delete); no exclamation marks; no emoji;
advice is one short sentence ("Take 5 minutes of slow breathing.").

---

## 8. Phased delivery (one small PR each, ordered by value to him)

Prerequisite outside this spec: the data-loss fixes C1/C2 (CODE_REVIEW phase plan) — a beautiful
screen with missing readings is still wrong.

| # | PR | What he sees afterwards | Stories / findings |
|---|---|---|---|
| 1 | **One state everywhere** — single state function used by hero, rows, tile, complication, widget, PDF; new state words | The big word and each reading always agree | D1, D2, H2, principle 3 |
| 2 | **Today list replaces wallet cards** — remove `WalletCard`/pager/gradients; M3 `ListItem` rows with shape + word + score; low-quality reason | All of today's readings visible at once, no swiping; bad readings say why | D2, U8 |
| 3 | **Theme tokens + bigger text** — `HealthColors` → M3 colour scheme + status roles; type scale with 16 sp body; drop violet | Larger, calmer, consistent text and colours on every phone screen | §7 rules, U11 |
| 4 | **"Is it getting better" on the hero** — "within your normal (35–48)" + 7-day sparkline and word; baseline-building state | One glance answers "am I improving?" | D1, E2, F21 |
| 5 | **Watch home + measuring in Wear M3** — EdgeButton Measure (teal), big score + word + time, no hard-coded colours | The watch shows the same word as the phone, easier to read, calmer button | B1, B4, W1–W2 |
| 6 | Explain-in-one-tap: (i) + "How the scores work" sheet; renames per §7 | Every number has a plain explanation | U9 |
| 7 | Reading detail as a full screen (P2) with metrics list, tags, PDF/Delete in menu | Details read like a page, not a pop-up | D2, D5, D6, F1 |
| 8 | Watch result + "can't measure" screens; phone shows refusal reason (with C9) | He is told why a reading didn't start, on both devices | B3, D3, U1 |
| 9 | Tile + complication: state word, "Updated 9:40", ranged-value arc | Glanceable score with freshness on the wrist | B2, H2 |
| 10 | History tab (merge Insights + Trends, Day/Week/Month) | One place to look back | E1, E2 |
| 11 | Settings regroup, remove trigger-source card, setup checklist | Fewer, clearer settings; first-run guidance | U2, A1–A4, C12 |
| 12 | Watch face: remove dead options, plain colour names | Editor only offers options that work | H1, U10 |
| 13 | Activity prompt without emoji (icons + text), widget refresh | Cleaner tagging, widget matches app | D4, E3 |

Each PR goes through the `ui-reviewer` agent and is checked on a real phone/watch screenshot
before merge (AGENTS.md §7).

---

## 9. Sources

1. Oura, "Readiness Score" — https://support.ouraring.com/hc/en-us/articles/360025589793
2. Oura, "Readiness contributors / HRV Balance" — https://support.ouraring.com/hc/en-us/articles/360057791533 ; https://ouraring.com/blog/readiness-score/
3. Google/Fitbit Help, "Daily Readiness Score" — https://support.google.com/fitbit/answer/14236710
4. Fitbit, "Daily Readiness Score" — https://www.fitbit.com/global/us/technology/daily-readiness-score
5. Garmin manual, "Body Battery" — https://www8.garmin.com/manuals/webhelp/venu/EN-US/GUID-87E1392B-2C55-40B7-A1FF-3AB9252DA0A0.html
6. Samsung, "Measure your stress level with Samsung Health" — https://www.samsung.com/us/support/answer/ANS10001394
7. Android Authority, "How does Galaxy Watch measure stress" — https://www.androidauthority.com/how-does-galaxy-watch-measure-stress-3234828
8. Welltory Help, "How do I make sense of my measurement results" — https://help.welltory.com/en/articles/4253039-how-do-i-make-sense-of-my-measurement-results
9. Welltory Help, "Measurement details vs Stress, Energy, Productivity" — https://intercom.help/welltory/en/articles/3357906
10. Elite HRV App Store listing and reviews — https://apps.apple.com/us/app/elite-hrv/id868829970
11. Android Developers, "Tiles design principles" — https://developer.android.com/design/ui/wear/guides/surfaces/tiles-principles
12. Android Developers, "Best practices for tiles" — https://developer.android.com/design/ui/wear/guides/surfaces/tiles/bestpractices
13. Android Developers, "UX design principles for wearables" — https://developer.android.com/design/ui/wear/guides/get-started/design-for-wearables/principles
14. Android Developers, "Wear OS user interfaces" — https://developer.android.com/training/wearables/user-interfaces
15. Android Developers Blog, "Introducing Material 3 Expressive for Wear OS" (Aug 2025) — https://android-developers.googleblog.com/2025/08/introducing-material-3-expressive-for-wear-os.html
16. heydamir/unslop `SKILL.md` (CC BY 4.0) — https://github.com/heydamir/unslop ; hamen/material-3-skill — https://github.com/hamen/material-3-skill
