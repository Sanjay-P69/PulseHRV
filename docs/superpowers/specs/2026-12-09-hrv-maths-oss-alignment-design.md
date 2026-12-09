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

## Decisions (as built, 2026-12-10)

1. **Beat cleaning:** stage 1 (HR gate) → **stage 2 Lipponen & Tarvainen detection**
   (`EctopicBeatDetector`, ported from NeuroKit2, MIT) → stage 3 the existing median rule with the
   user's tolerance as a safety net. Flagged beats are removed and break adjacency, as before. The
   Beat filter setting keeps working unchanged (no Settings change needed).
2. **Spectrum:** 4 Hz natural cubic spline on the true beat times (gaps filled with the median
   beat), linear detrend, Hann Welch (50 s segments, 50 % overlap, nfft ×2), trapezoid
   integration, ms². "n/a" (0) instead of the silent 1.0 ratio. Under 50 s: no LF/HF.
3. **Energy:** coefficient 0.05 → 0.41 so a typical reading keeps its score (power was ~67× too
   big). Energy is an app index with no standard, so "keep the owner's history comparable" won over
   "lower everyone by ~12 points". Readings under 50 s use typical power 0.85·RMSSD².
4. **Breathing:** HF-band (0.15–0.40 Hz) peak, parabolic refinement. The Schäfer–Kratky
   prominence rule was tested and **rejected**: real breathing wanders, its peak is broad, and the
   rule blanked most realistic readings. Instead (code review 2026-12-10): no value when the band
   maximum is not a local peak (stopped −0.8 and 258/min outputs on noise), and no value when the
   LF peak is >50× the HF peak (slow paced breathing; caught 24/24 synthetic cases, blanks only very
   weak breathing beside a very strong blood-pressure wave). Under 9/min can't be measured.
5. **Stress:** MxDMn from the 2.5–97.5 percentile spread; Stress % map divides SI by 1.16 (median
   robust/old ratio) so the scale is kept.
6. **Old readings:** every reading stores `mathsVersion`. The phone recomputes any reading below
   `HrvMaths.VERSION` that has stored beats: at start, after a backup restore/import, and when a
   reading arrives from a watch on older maths. Readings from before beats were stored keep their
   values (breathing 6.0 may remain on those).
7. **Baseline (ln RMSSD, ±0.5 SD):** not in this PR (not in the owner's comparison table); next.
8. **Golden tests:** `HrvSpectrumTest`, `BeatCleaningAndStressTest` (values from the Python twins
   in `tools/hrv-reference/`). Real recordings still to be checked against NeuroKit2.

## Delivery

The owner asked (2026-12-10) for every row of the comparison table in one PR: beat cleaning,
breathing, Energy and Stress together, with old readings recomputed. Baseline follows separately.
