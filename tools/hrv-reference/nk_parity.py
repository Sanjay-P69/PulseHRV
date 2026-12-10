"""Parity check: our beat-cleaning twin (beat_filter_v2.py, = shared/hrv EctopicBeatDetector.kt)
against the REAL NeuroKit2 `_find_artifacts` (MIT), on clean, stand-up, PVC, bigeminy, AF, short,
first/last-beat and slow-breathing scenarios. "ours-nk" / "nk-ours" must be 0.
Get NeuroKit2's file first (no install needed):
  gh api -H "Accept: application/vnd.github.raw" repos/neuropsychology/NeuroKit/contents/neurokit2/signal/signal_fixpeaks.py > signal_fixpeaks.py
Run: python tools/hrv-reference/nk_parity.py <repo path> <path to signal_fixpeaks.py>
Written by the code reviewer, 2026-12-10."""
import sys, re, numpy as np, pandas as pd
repo, nkfile = sys.argv[1], sys.argv[2]
sys.path.insert(0, repo + "/tools/hrv-reference")
import beat_filter_v2 as B
src = open(nkfile, encoding="utf-8").read()
ns = {"np": np, "pd": pd}
for name in ("_find_artifacts", "_compute_threshold"):
    m = re.search(r"^def %s\(.*?(?=^def |\Z)" % name, src, re.S | re.M)
    exec(m.group(0), ns)
def nk_flags(r):
    peaks = np.concatenate([[0], np.cumsum(r)]).astype(int)
    a, _ = ns["_find_artifacts"](peaks, sampling_rate=1000)
    s = set()
    for k in ("ectopic", "missed", "extra", "longshort"): s |= {i - 1 for i in a[k]}
    return s
rng = np.random.default_rng(1)
def scen(name, r, hr=None):
    r = [int(x) for x in r]
    ours = B.lt_flags(r); nk = nk_flags(r)
    hr = hr or round(60000/np.mean(r))
    kept = B.filter_v2(r, hr)
    pr = B.pairs_of(kept)
    rm = B.pulse_rmssd(pr) if pr else float('nan')
    print(f"{name:34s} n={len(r):3d} ours={len(ours):3d} nk={len(nk):3d} ours-nk={len(ours-nk):2d} nk-ours={len(nk-ours):2d} kept={len(kept):3d} ({len(kept)/len(r)*100:.0f}%) rmssd={rm:.1f}")
    return ours, nk, kept
# clean
for k in range(3):
    c = B.synth(); scen("clean", c)
# standing up: HR ramp 60->95 over 15 s mid recording
c = list(B.synth(mean_rr=1000, dur_s=180)); n=len(c)
ramp = np.concatenate([np.ones(n//2), np.linspace(1, 0.63, 15), 0.63*np.ones(n - n//2 - 15)])
scen("stand-up ramp (60->95 in 15 beats)", np.array(c)*ramp, hr=None)
ramp2 = np.concatenate([np.ones(n//2), np.linspace(1, 0.63, 4), 0.63*np.ones(n - n//2 - 4)])
scen("stand-up abrupt (4 beats)", np.array(c)*ramp2)
# PVC 5% and 15%
for frac in (0.05, 0.15):
    c = list(B.synth()); truth = B.ref_time(c)["rmssd"]
    for i in range(5, len(c)-5):
        if rng.random() < frac: c[i] = int(c[i]*0.65); c[i+1] = int(c[i+1]*1.35)
    o, nk, kept = scen(f"PVC {int(frac*100)}% (35% early)", c)
    print("    truth rmssd", round(truth,1))
# bigeminy
c = list(B.synth())
for i in range(1, len(c)-1, 2): c[i] = int(c[i]*0.7); c[i+1] = int(c[i+1]*1.3)
scen("bigeminy", c)
# AF: iid irregular
for k in range(2):
    af = rng.normal(700, 130, 250).clip(350, 1400); scen("AF (sd 130)", af, hr=86)
# short readings
for L in (30, 45, 60):
    c = list(B.synth(dur_s=180))[:L]; c[L//2] = int(c[L//2]*0.85); c[L//2+1]=int(c[L//2+1]*1.15)
    o, nk, kept = scen(f"short {L} beats + 1 ectopic", c)
    print("    flagged ours", sorted(o), "nk", sorted(nk))
# ectopic at the start / end
c = list(B.synth()); c[0]=int(c[0]*.8); c[1]=int(c[1]*1.2); c[-3]=int(c[-3]*.8); c[-2]=int(c[-2]*1.2)
o, nk, kept = scen("ectopic first & last", c); print("    flagged", sorted(o), "nk", sorted(nk), "len", len(c))
# deep slow breathing
c = B.synth(rsa_amp=120, rsa_hz=.1, lf_amp=0); scen("slow deep breathing", c)
c = B.synth(rsa_amp=150, rsa_hz=.08, lf_amp=0, mean_rr=1050); scen("very slow deep breathing", c)
# integer-quantised very regular (low HRV elderly)
c = B.synth(rsa_amp=4, lf_amp=3, noise=2, mean_rr=850); scen("low HRV (rmssd~5)", c)
