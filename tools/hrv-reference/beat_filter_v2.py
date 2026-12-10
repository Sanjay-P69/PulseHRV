"""Python twin of shared/hrv EctopicBeatDetector.kt + StressIndex.kt (beat cleaning and robust
Baevsky SI). Detection follows Lipponen & Tarvainen 2019 as implemented in NeuroKit2
(neurokit2/signal/signal_fixpeaks.py::_find_artifacts, MIT licence).
Run: python tools/hrv-reference/beat_filter_v2.py"""
import os
import numpy as np

src = open(os.path.join(os.path.dirname(__file__), "compare.py"), encoding="utf-8").read()
exec(src.split("# ---------------- experiments")[0])


def quantile(v, q):  # numpy/pandas "linear"
    s = sorted(v); pos = (len(s)-1)*q; lo = int(np.floor(pos)); hi = min(lo+1, len(s)-1)
    return s[lo] + (s[hi]-s[lo])*(pos-lo)


def threshold(sig, alpha=5.2, half=45):
    """NeuroKit2's alpha*IQR/2; when degenerate (< 5 ms) max(5 ms, 2*median) like the Kotlin."""
    a = np.abs(sig); n = len(a); out = []
    for i in range(n):
        w = a[max(0, i-half):min(n, i+half+1)]
        t = alpha*(quantile(w, .75) - quantile(w, .25))/2
        out.append(t if t >= 0.005 else max(0.005, 2*quantile(w, .5)))
    return np.array(out)


def lt_flags(rr_ms, c1=0.13, c2=0.17):
    """Mean interval in front (as NeuroKit2's rr[0]), flags shifted back to rr_ms indices."""
    if len(rr_ms) < 20: return set()  # quartile thresholds need data
    return {k-1 for k in _classify([float(np.mean(rr_ms))] + list(rr_ms), c1, c2) if k >= 1}


def _classify(rr_ms, c1, c2):
    rr = np.array(rr_ms, float)/1000; n = len(rr)
    drrs = np.zeros(n); drrs[1:] = np.diff(rr); drrs[0] = drrs[1:].mean()
    th1 = threshold(drrs); drrs = drrs/th1
    p = lambda j: drrs[-j] if j < 0 else (drrs[2*(n-1)-j] if j >= n else drrs[j])  # numpy "reflect"
    s12 = np.zeros(n); s22 = np.zeros(n)
    for d in range(n):
        if drrs[d] > 0: s12[d] = max(p(d-1), p(d+1))
        elif drrs[d] < 0: s12[d] = min(p(d-1), p(d+1))
        s22[d] = min(p(d+1), p(d+2)) if drrs[d] >= 0 else max(p(d+1), p(d+2))
    medrr = np.array([np.median(rr[max(0, i-5):min(n, i+6)]) for i in range(n)])
    mrrs = rr - medrr; mrrs[mrrs < 0] *= 2
    th2 = threshold(mrrs); mrrs = mrrs/th2
    bad = set(); i = 0
    while i < n-2:
        if abs(drrs[i]) <= 1: i += 1; continue
        if (drrs[i] > 1 and s12[i] < -c1*drrs[i]-c2) or (drrs[i] < -1 and s12[i] > -c1*drrs[i]+c2):
            bad.add(i); i += 1; continue
        if not (abs(drrs[i]) > 1 or abs(mrrs[i]) > 3): i += 1; continue
        cands = [i] + ([i+1] if abs(drrs[i+1]) < abs(drrs[i+2]) else [])
        for j in cands:
            if (drrs[j] > 1 and s22[j] < -1) or abs(mrrs[j]) > 3 or (drrs[j] < -1 and s22[j] > 1):
                bad.add(j)
        i += 1
    return bad


def filter_v2(rr, hr, tol=0.25):
    """Stage 1 HR gate -> stage 2 L&T -> stage 3 median tolerance (user setting). Returns kept (seq, ms)."""
    anchor = 60000/hr; lo, hi = np.clip(anchor*.7, 350, 1500), np.clip(anchor*1.3, 350, 1500)
    s1 = [(i, v) for i, v in enumerate(rr) if lo <= v <= hi]
    bad = lt_flags([v for _, v in s1]); s2 = [x for k, x in enumerate(s1) if k not in bad]
    s3 = []
    for i in range(len(s2)):
        w = [x[1] for x in s2[max(0, i-3):min(len(s2)-1, i+3)+1]]; m = np.median(w)
        if abs(s2[i][1]-m)/m <= tol: s3.append(s2[i])
    return s3


def pairs_of(kept): return [(kept[k-1][1], kept[k][1]) for k in range(1, len(kept)) if kept[k][0] == kept[k-1][0]+1]


def si_robust(ibis):
    a = sorted(ibis)
    mx = max(80.0, quantile(a, .975)-quantile(a, .025))/1000
    bins = {}
    for v in ibis: k = (v//50)*50+25; bins[k] = bins.get(k, 0)+1
    mo = max(bins, key=lambda k: (bins[k], -k))  # most beats; ties -> shorter bin, like Kotlin maxBy order
    amo = max(10, sum(1 for v in ibis if abs(v-mo) <= 25)/len(ibis)*100)
    return amo/(2*max(.4, mo/1000)*mx)


if __name__ == "__main__":
    def det_ectopic():
        t, out = 0.0, []
        for i in range(200):
            v = int(round(900 + 40*np.sin(2*np.pi*.25*t) + 30*np.sin(2*np.pi*.1*t+1)))
            out.append(v); t += v/1000
        for i in range(20, 195, 40): out[i] = int(out[i]*0.85); out[i+1] = int(out[i+1]*1.15)
        return out
    rr = det_ectopic(); kept = filter_v2(rr, 67)
    print("golden ectopic15: kept", len(kept), "rmssd", round(pulse_rmssd(pairs_of(kept)), 2),
          "flagged", sorted(set(range(200)) - {s for s, _ in kept}))
    print("   old filter rmssd", round(pulse_rmssd(pulse_filter(rr, 67)[1]), 2))
    clean = rr[:]  # truth from the series before ectopics
    t, c2 = 0.0, []
    for i in range(200):
        v = int(round(900 + 40*np.sin(2*np.pi*.25*t) + 30*np.sin(2*np.pi*.1*t+1))); c2.append(v); t += v/1000
    print("   truth rmssd", round(ref_time(c2)["rmssd"], 2))
    print("golden SI clean", round(si_robust(c2), 2), "| old", round(pulse_baevsky(c2), 2))
    c3 = c2[:]; c3[100] = int(c3[100]*1.24)
    print("golden SI one stray", round(si_robust(c3), 2), "| old", round(pulse_baevsky(c3), 2))

    print("\n=== stress re-anchor: robust SI / old SI over varied recordings ===")
    ratios = []
    for rep in range(80):
        kw = dict(rsa_amp=rng.uniform(10, 70), lf_amp=rng.uniform(10, 60), rsa_hz=rng.uniform(.18, .33),
                  mean_rr=rng.uniform(700, 1100), noise=rng.uniform(4, 15), dur_s=int(rng.choice([120, 180])))
        s = synth(**kw); k = [v for _, v in filter_v2(s, round(60000/np.mean(s)))]
        ratios.append(si_robust(k)/pulse_baevsky(k))
    print(f"  median {np.median(ratios):.3f} IQR {np.percentile(ratios, 25):.3f}-{np.percentile(ratios, 75):.3f}")

    print("\n=== RMSSD error, 10 recordings each ===")
    for prem in (0.80, 0.85, 0.90):
        e = []
        for rep in range(10):
            cl = synth(); hr = round(60000/np.mean(cl)); truth = ref_time(cl)["rmssd"]; d2 = list(cl)
            for i in range(20, len(d2)-5, 40): d2[i] = int(cl[i]*prem); d2[i+1] = int(cl[i+1]*(2-prem))
            e.append(pulse_rmssd(pairs_of(filter_v2(d2, hr)))/truth-1)
        print(f"  {int(round((1-prem)*100))}% early: {np.mean(e)*100:+.1f}%")
    fa = []
    for rep in range(10):
        cl = synth(rsa_amp=120, rsa_hz=.1, lf_amp=0); fa.append(1-len(filter_v2(cl, round(60000/np.mean(cl))))/len(cl))
    print(f"  slow deep breathing: beats wrongly removed {np.mean(fa)*100:.1f}%")
