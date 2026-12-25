# Learning from paced breathing (proposal, waiting for the owner's choices)

Story: as Dad, when I breathe with the guide I want the breathing rate to be right, and the app to learn
from my own sessions what suits me.

## What the code does today
- `shared/hrv/.../HrvSpectrum.kt`: breathing rate is the 0.15-0.40 Hz peak (9-24/min). Slower paced
  breathing shows no value, because alone it cannot be told from the blood-pressure wave.
- A practice stores heart rate (`hrLine`) and live RMSSD (`hrvLine`), not beat intervals. Beats exist only
  for a watch reading that happens to run alongside.

## Proposal
1. The watch sends the practice's beat intervals to the phone when it ends.
2. Look for the heart-rhythm peak near the guide's pace. Found: show it as measured. Not found: say the
   heart did not clearly follow; never show the guide's pace as if measured. Raw data stays unchanged.
3. Keep per session: guide pace, measured pace, size of the heart swing, HRV. Plain statistics over these,
   worked out on the phone; no AI model and nothing uploaded.
4. Later: best personal pace (resonance breathing, usually about 4.5-7/min; Lehrer & Gevirtz 2014,
   https://pmc.ncbi.nlm.nih.gov/articles/PMC4104929/).

## Limits
The guide is not proof of how he breathed. Paced sessions do not test resting-rate accuracy. A mudra's own
effect cannot be shown from this data. Needs a watch app install (PC session).
