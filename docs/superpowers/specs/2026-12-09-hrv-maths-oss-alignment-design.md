# HRV maths: align with the open-source reference engines

**Story:** As Dad, I want my HRV, breathing, stress and energy numbers to be computed the way
Kubios / NeuroKit2 compute them, so I can trust them and compare them with published norms.

**Acceptance checks**
1. On the same beats, RMSSD / SDNN / pNN50 / LF / HF agree with NeuroKit2 within ±2 % (golden tests).
2. A reading with occasional early beats no longer inflates RMSSD (today +24 % to +88 %).
3. Breathing rate at rest shows the real rate (12–20/min), not 6.0, or "—" when unclear.
4. One stray beat can't halve the Stress score.

## What the reference engines do (sources read 2026-12-09)

| Step | NeuroKit2 (MIT) / Kubios | Ours today |
|---|---|---|
| Beat cleaning | Lipponen & Tarvainen 2019: thresholds from the person's own beat-to-beat changes (rolling quartiles over 91 beats, α = 5.2), classifies ectopic / missed / extra / long-short (`neurokit2/signal/signal_fixpeaks.py::_find_artifacts`) | Fixed % gate + 7-beat median, 20–30 % tolerance |
| Spectrum | Resample at 4 Hz on the real time axis, detrend, Welch, integrate LF 0.04–0.15 / HF 0.15–0.40 Hz in ms² (`hrv_frequency.py`, `intervals_process.py`) | Direct Fourier sum on kept beats, removed beats squeezed out of time; units ~90× too big |
| Breathing | Kubios: from RSA in the RR series (validated R = 0.68 at rest, Lipponen & Tarvainen, CinC 2022). Schäfer & Kratky 2008: spectral peak or "Count-adv" (band-pass, count cycles), both with a "no clear peak → no value" rule (MIT port: arturomoncadatorres/breathing-rate-rsa) | Peak in 0.10–0.50 Hz, no validity rule |
| Stress index | Baevsky SI; Kubios shows √SI | SI from min–max range |
| Trend / normal range | AIS / Plews: ln RMSSD, 7-day rolling mean, normal band ±0.5 SD from 1–2 months | 7-day median, fixed −15 % rule |
| Data quality | OpenWatch (AGPL, ideas only): measure only after the arm was still; drop windows with movement | Movement measured, used only as a hint |

## Evidence (synthetic recordings with known truth, `tools/hrv-reference/`)

`compare.py` ports our Kotlin maths; `proto.py` runs the reference methods beside it.

| Test | Ours | Reference method |
|---|---|---|
| RMSSD, early beats 10 / 15 / 20 % every 40 beats | +24 / +54 / +88 % error | +1 / 0 / −1 % |
| RMSSD, 3 ectopic + 2 missed beats | +9.6 % | −0.6 % |
| Clean data, beats wrongly removed | 0 % | 0.1 % |
| Slow deep breathing (large real variation) | 0 % | 0 % |
| LF / HF power (truth ≈ 450 / 800 ms²) | 40 528 / 74 406 | 487 / 696 |
| Breathing 9–22/min with normal 0.1 Hz blood-pressure wave | 6.0 every time | HF peak: within 0.4/min |
| Stress SI with 1 stray beat | 161 → 85 | 2.5–97.5 % range: 188 → 185 |

Synthetic data only. Real recordings (`session_ibis`) must be checked too before release.

## Decisions

1. **Beat cleaning:** keep stage 1 (HR gate), replace the median stage with Lipponen & Tarvainen
   detection, ported from NeuroKit2 (MIT, credit in the file header). Flagged beats are removed and
   still break adjacency, as now. The Beat filter tolerance setting becomes "Standard / Strict".
2. **Spectrum:** 4 Hz cubic resampling on the true beat times (gaps interpolated), linear detrend,
   Hann-window Welch, trapezoid integration, ms². "n/a" instead of the silent 1.0 ratio.
3. **Energy:** the fix in 2 lowers Energy by about 10–15 points (69 → 57 in the test). Re-fit the
   formula's power term so a typical reading keeps its score, then recompute stored readings from
   their saved beats. The owner is told before release.
4. **Breathing:** peak of the HF band 0.15–0.40 Hz (9–24/min), Welch, with the Schäfer–Kratky
   validity rule (peak > mean + 1 SD, else "—"). Breathing slower than 9/min can't be told apart
   from the blood-pressure wave in a 2–3 min reading. Extending to 0.05 Hz during a guided slow-
   breathing session waits for the owner's answer to USER_STORIES question 11.
5. **Stress:** MxDMn from the 2.5–97.5 percentile range. Values rise ~15 %; the Stress % map is
   re-anchored so the owner's history stays comparable (recompute from saved beats).
6. **Baseline:** ln RMSSD, 7-day rolling mean, normal band ±0.5 SD of the last 60 days
   (until 14 days exist, keep today's rule). One function for every screen (CODE_REVIEW R2).
7. **Golden tests:** port `tools/hrv-reference` cases to Kotlin unit tests in `shared/hrv`; later add
   3–5 real recordings checked against NeuroKit2.

## Delivery: four small PRs, in this order

1. Breathing rate + spectrum in ms² + Energy re-fit (biggest visible error).
2. Lipponen & Tarvainen beat cleaning (biggest accuracy gain for RMSSD).
3. Robust Stress index.
4. ln RMSSD baseline and normal band.

Each PR: golden tests first, recompute old readings from saved beats, ledger + CHANGELOG line.
