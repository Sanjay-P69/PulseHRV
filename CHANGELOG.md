# Changelog

What changed in each version, written for the owner (plain language, what you'll notice).
Every PR that changes something visible adds a line under `[Unreleased]`.
When a version is installed/released, rename `[Unreleased]` to the version and date
and start a new empty `[Unreleased]`. Format adapted from Devasy/RepForge
`docs/changelog-format.md`.

Sections (use only those that apply): Features added · Fixes · Changes · Removed · Known limitations

## [Unreleased]

### Features added
- Each proposed change now shows pictures of the phone screens it changes (before, after,
  and what is different), so you can see it before installing.
- The pictures now include the watch screens too.
- **Reports** on the phone: a trend card for each measure (score, HRV, heart rate, stress,
  breathing) over 7, 30 or 90 days, with a plain verdict and the change since the last period.
- Recovery, Calm and Readiness summary scores.
- The phone learns your own normal range on the phone itself (nothing is uploaded) and says
  "learning, X more days" until it has 14 days of readings.
- A PDF report for a whole period: summary page, one section per measure, and every reading.
- New watch screens: your latest state with an Energy ring, a teal "Take reading" button,
  and clear screens when a reading is refused, during exercise and for the latest reading.
- While a reading or exercise runs, the watch face shows the countdown or exercise time.

### Fixes
- Readings taken at night or while the phone is away are no longer lost: the watch keeps
  each reading until the phone has it.
- Readings are saved even when the phone app is closed.
- The morning reading now takes 2 minutes, so it is no longer marked "low quality" and your
  morning baseline can form.
- If the watch skips an automatic reading (charging, off the wrist, low battery), the phone
  shows that it was skipped and why.
- Restarting the watch no longer starts a reading by itself.
- SDNN (heart-rhythm variation) is now calculated the standard way, so it can be compared
  with published values. Older readings keep their old value unless you open the reading's
  beat details and tap "Recalculate".

### Changes
- AI assistants now follow one shared rulebook (`AGENTS.md`), keep one change open at a
  time, and record every decision in `docs/LEDGER.md`.

### Known limitations
- The weekly summary notification is built but will not appear yet: the app never asks for
  permission to show notifications. This is the next fix.
- The Reports screen can call a reading "Low" while the home screen calls it "Balanced": it
  uses its own cut-offs and its own "normal" range. One shared set is planned.
- Making a 90-day PDF or exporting a backup can make the phone pause for a moment.
- When the phone app is closed, a reading started on the watch still shows no notification
  on the phone (the reading itself is saved).
- See `docs/CODE_REVIEW.md` for other known problems (leftover Wi-Fi code, background
  permissions).
