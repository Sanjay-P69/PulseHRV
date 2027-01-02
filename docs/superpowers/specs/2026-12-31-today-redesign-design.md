# Today tab redesign: design note (proposal, not built)

Date: 2026-12-31. Source: owner's three screen recordings and his request: clear, crisp,
presentable, to the standard of leading Play Store health apps.

## Story

As Dad, I want Today to answer "how am I and what should I do" at a glance, so that I don't
have to scroll through every figure to find it.

Acceptance checks:
1. Without scrolling: the latest HRV, its word (Balanced, Strained), sleep, exercise,
   breathing and one next step.
2. Each figure appears once on the screen.
3. Nothing shown today is lost; it is at most one tap away.
4. Text stays readable for older eyes; every tap target is at least 48 dp.

## What is wrong now (seen in the recordings)

- One very long scroll mixing summary and detail (workout graph, zones, full tables).
- Nearly every block is the same dark card, so nothing leads.
- Figures repeat (exercise totals, strap and breathing lines).
- Explanations take up screen space.
- Fitness graph: "44" is printed over "26 Dec".

## Screen order

| # | Block | Shows | Tap opens |
|---|---|---|---|
| 1 | Top bar | Date, watch and strap status, settings | Status, settings |
| 2 | Hero | HRV ring, word, one sentence, energy, chosen average, source and time | Reading details |
| 3 | Three tiles | Sleep score, active minutes, breathing minutes | Sleep report, exercise, breathing |
| 4 | Next for you | One suggestion, with the reason | The action |
| 5 | Your day | One graph; HRV / Heart / More | Full graphs |
| 6 | Rows | Last night, 7 mornings, fitness, readings, how you felt | Each detail |
| 7 | Footer | Steps, last updated | |

## Look

- One accent (teal) for "good"; amber and red only for warnings. Zone colours only on the
  exercise screen, always with the zone word.
- One large number per screen. Section titles 16 sp, body 14 sp or larger.
- Theme tokens and one spacing scale (8, 12, 16, 24 dp). No gradients or glows.
- A ring is new: it shows where the reading sits in the usual range, not a score.

## Rules already agreed, to keep

- Breathing suggestion follows the agreed reading and time-of-day rules.
- Before and after exercise order: the "Next for you" card carries the exercise suggestion,
  then the result.
- Customise Today (drag to reorder, hide) applies to blocks 3 to 6.
- Strap / watch / camera labels and the chosen 3 / 7 / 30 day averages stay.

## Architecture

- `ui/today/TodayScreen.kt`: order of blocks only.
- `ui/today/TodayUiState.kt` + `TodayViewModel.kt`: one state object with every figure,
  built once, so blocks cannot disagree.
- `ui/today/components/`: `HeroReading`, `SummaryTiles`, `NextStepCard`, `DayGraphCard`,
  `SummaryRow`.
- Detail screens reuse today's cards (exercise, sleep, readings, fitness); no data or
  storage change.

## Build order

1. Hero, tiles and next step. 2. Rows and detail screens. 3. Day graph. Each slice builds and
installs on its own.

## Checks

Unit tests for the next-step and state rules; screenshot tests for Today; the rest on the
phone by the owner.

## References

- Oura Today tab redesign: https://9to5google.com/2025/10/20/oura-app-redesign/
- WHOOP home screen: https://www.whoop.com/thelocker/the-all-new-whoop-home-screen
- Google Health tabs: https://support.google.com/googlehealth/answer/17068213?hl=en
