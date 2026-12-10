"""Prototype the OSS approaches against our current maths, on synthetic data with known truth."""
import numpy as np, pandas as pd, itertools
from scipy.signal import welch, butter, filtfilt, find_peaks
from scipy.interpolate import CubicSpline
import importlib.util, sys
spec = importlib.util.spec_from_file_location("cmp", __file__.replace("proto.py", "compare.py"))
# reuse synth + our port without running compare's experiments
src = open(__file__.replace("proto.py", "compare.py"), encoding="utf-8").read().split("# ---------------- experiments")[0]
exec(src)

# ---------- 1. Lipponen & Tarvainen 2019 detection (as in NeuroKit2 signal_fixpeaks, MIT) ----------
def thr(sig, alpha=5.2, w=91):
    s = pd.Series(np.abs(sig))
    q1 = s.rolling(w, center=True, min_periods=1).quantile(.25).values
    q3 = s.rolling(w, center=True, min_periods=1).quantile(.75).values
    return alpha * (q3 - q1) / 2

def lt_flags(rr_ms, c1=0.13, c2=0.17):
    rr = np.array(rr_ms, float) / 1000
    drrs = np.ediff1d(rr, to_begin=0); drrs[0] = drrs[1:].mean()
    th1 = thr(drrs); drrs = np.divide(drrs, th1, out=np.zeros_like(drrs), where=th1 != 0)
    p = np.pad(drrs, 2, "reflect"); n = len(drrs)
    s12 = np.array([max(p[d-1], p[d+1]) if p[d] > 0 else (min(p[d-1], p[d+1]) if p[d] < 0 else 0) for d in range(2, n+2)])
    s22 = np.array([min(p[d+1], p[d+2]) if p[d] >= 0 else max(p[d+1], p[d+2]) for d in range(2, n+2)])
    medrr = pd.Series(rr).rolling(11, center=True, min_periods=1).median().values
    mrrs = rr - medrr; mrrs[mrrs < 0] *= 2
    th2 = thr(mrrs); mrrs = np.divide(mrrs, th2, out=np.zeros_like(mrrs), where=th2 != 0)
    bad = set(); i = 0
    while i < n - 2:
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

def lt_filter(rr, sensor_hr):
    """Our gate (stage 1) + L&T detection in place of the median stage. Keeps original seq."""
    anchor = 60000/sensor_hr; lo, hi = np.clip(anchor*.7, 350, 1500), np.clip(anchor*1.3, 350, 1500)
    s1 = [(i, v) for i, v in enumerate(rr) if lo <= v <= hi]
    bad = lt_flags([v for _, v in s1])
    s2 = [x for k, x in enumerate(s1) if k not in bad]
    pairs = [(s2[k-1][1], s2[k][1]) for k in range(1, len(s2)) if s2[k][0] == s2[k-1][0]+1]
    return [v for _, v in s2], pairs, s2

# ---------- 2. Kubios/NeuroKit spectral: 4 Hz cubic resample on the REAL time axis, Welch ----------
def std_spectral(kept, all_rr):
    """kept: [(seq, ms)] ; time axis from ALL beats so removed beats leave a gap that is interpolated."""
    t_all = np.cumsum(all_rr)/1000.0
    t = np.array([t_all[s] for s, _ in kept]); v = np.array([x for _, x in kept], float)
    tt = np.arange(t[0], t[-1], .25); x = CubicSpline(t, v)(tt)
    x -= np.polyval(np.polyfit(tt, x, 1), tt)
    f, p = welch(x, fs=4, nperseg=min(len(x), 512), window="hann")
    band = lambda a, b: np.trapezoid(p[(f >= a) & (f < b)], f[(f >= a) & (f < b)])
    lf, hf = band(.04, .15), band(.15, .40)
    return lf, hf, lf/hf

# ---------- 3. breathing ----------
def resample(ibis, fs=4.0):
    t = np.cumsum(ibis)/1000.0; tt = np.arange(t[0], t[-1], 1/fs)
    return CubicSpline(t, ibis)(tt)

def br_hf_peak(ibis, lo=0.15, hi=0.40):     # Kubios-style: peak of HF band (Welch)
    x = resample(ibis); x -= x.mean()
    f, p = welch(x, fs=4, nperseg=min(len(x), 256)); m = (f >= lo) & (f <= hi)
    return f[m][np.argmax(p[m])]*60

def br_count_adv(ibis, lo=0.1, hi=0.5, fs=4.0):  # Schäfer & Kratky 2008 Count-adv (MIT port by Moncada-Torres)
    sig = resample(ibis, fs); b, a = butter(6, [lo, hi], btype="bandpass", fs=fs)
    y = filtfilt(b, a, sig)
    mx, _ = find_peaks(y); mn, _ = find_peaks(-y)
    ext = sorted([(i, y[i], 1) for i in mx] + [(i, y[i], -1) for i in mn])
    q3 = np.quantile(np.abs(np.diff([e[1] for e in ext])), .75); th = q3*0.1
    changed = True
    while changed and len(ext) > 2:
        changed = False
        for k in range(len(ext)-1):
            if abs(ext[k][1]-ext[k+1][1]) < th:
                del ext[k:k+2]; changed = True; break
    peaks = [e[0] for e in ext if e[2] == 1]
    if len(peaks) < 3: return float("nan")
    return 60/(np.mean(np.diff(peaks))/fs)

def show(t, rows):
    print(f"\n=== {t} ==="); [print("  "+r) for r in rows]

# ======== A. artifact filter: mild premature beats (the case ours misses) ========
rows = []
for prem in (0.80, 0.85, 0.90):
    errs_o, errs_n, keep_n = [], [], []
    for rep in range(10):
        clean = synth(); hr = round(60000/np.mean(clean)); truth = ref_time(clean)["rmssd"]
        d2 = list(clean)
        for i in range(20, len(d2)-5, 40): d2[i] = int(clean[i]*prem); d2[i+1] = int(clean[i+1]*(2-prem))
        _, p = pulse_filter(d2, hr); errs_o.append(pulse_rmssd(p)/truth-1)
        k, p2, _ = lt_filter(d2, hr); errs_n.append(pulse_rmssd(p2)/truth-1); keep_n.append(len(k)/len(d2))
    rows.append(f"beat {int(round((1-prem)*100))}% early, every 40 beats: RMSSD error ours {np.mean(errs_o)*100:+.0f}%  | Kubios/NeuroKit method {np.mean(errs_n)*100:+.0f}% (keeps {np.mean(keep_n)*100:.0f}% of beats)")
# false alarms on clean data & big artifacts
fa, big_o, big_n = [], [], []
for rep in range(10):
    clean = synth(); hr = round(60000/np.mean(clean)); truth = ref_time(clean)["rmssd"]
    k, p2, _ = lt_filter(clean, hr); fa.append(1-len(k)/len(clean))
    d = add_artifacts(clean, 3, 2)
    big_o.append(pulse_rmssd(pulse_filter(d, hr)[1])/truth-1); big_n.append(pulse_rmssd(lt_filter(d, hr)[1])/truth-1)
rows.append(f"clean data: beats wrongly removed by new method {np.mean(fa)*100:.1f}%")
rows.append(f"big artifacts (3 ectopic + 2 missed): error ours {np.mean(big_o)*100:+.1f}% | new {np.mean(big_n)*100:+.1f}%")
# high natural variability (deep slow breathing, RSA amp 120 ms) - does a filter eat real beats?
hv_o, hv_n = [], []
for rep in range(10):
    s = synth(rsa_amp=120, rsa_hz=0.1, lf_amp=0); hr = round(60000/np.mean(s)); truth = ref_time(s)["rmssd"]
    hv_o.append(pulse_rmssd(pulse_filter(s, hr)[1])/truth-1); hv_n.append(pulse_rmssd(lt_filter(s, hr)[1])/truth-1)
rows.append(f"slow deep breathing (huge real variation): error ours {np.mean(hv_o)*100:+.1f}% | new {np.mean(hv_n)*100:+.1f}%")
show("A. Beat cleaning (10 recordings each)", rows)

# ======== B. spectral ========
rows = []
s = synth(); hr = round(60000/np.mean(s))
k, _, kept = lt_filter(s, hr)
rows.append("truth: LF≈450 ms², HF≈800 ms², LF/HF≈0.56")
o = pulse_spectral(k); n = std_spectral(kept, s)
rows.append(f"clean   ours LF {o[0]:.0f} HF {o[1]:.0f} ratio {o[2]:.2f} | new LF {n[0]:.0f} HF {n[1]:.0f} ratio {n[2]:.2f}")
d = add_artifacts(s, 6, 4)
k, _, kept = lt_filter(d, hr); ko, = [pulse_filter(d, hr)[0]]
o = pulse_spectral(ko); n = std_spectral(kept, d)
rows.append(f"10 bad beats ours LF {o[0]:.0f} HF {o[1]:.0f} ratio {o[2]:.2f} | new LF {n[0]:.0f} HF {n[1]:.0f} ratio {n[2]:.2f}")
e_old = 35 + 0.5*40 + np.sqrt(o[0]+o[1])*0.05; e_new = 35 + 0.5*40 + np.sqrt(n[0]+n[1])*0.05
rows.append(f"Energy score for RMSSD 40: with today's power {e_old:.0f} | with power in ms² {e_new:.0f}")
show("B. LF/HF power", rows)

# ======== C. breathing ========
rows = []
for br in (6, 9, 12, 15, 18, 22):
    r = {"ours": [], "hf": [], "cnt": []}
    for lf in (0, 30, 50):
        for rep in range(3):
            s = synth(rsa_hz=br/60, rsa_amp=25, lf_amp=lf)
            r["ours"].append(pulse_breathing(s)); r["hf"].append(br_hf_peak(s)); r["cnt"].append(br_count_adv(s))
    f = lambda a: f"{np.nanmedian(a):4.1f} (worst {max(abs(np.array(a)-br)):4.1f} off)"
    rows.append(f"true {br:2d}/min | ours {f(r['ours'])} | HF-peak {f(r['hf'])} | count-adv {f(r['cnt'])}")
show("C. Breathing rate, with normal 0.1 Hz blood-pressure wave (0/30/50 ms), 3 repeats", rows)

# ======== D. Baevsky robustness ========
def si(ibis, lo_pct=None):
    a = np.array(ibis)
    mx = (np.percentile(a, 100-lo_pct)-np.percentile(a, lo_pct)) if lo_pct else a.max()-a.min()
    mx = max(80, mx)/1000
    bins = np.bincount(a//50); mo = (np.argmax(bins)*50+25)
    amo = max(10, np.mean(np.abs(a-mo) <= 25)*100)
    return amo/(2*max(.4, mo/1000)*mx)
rows = []
s = lt_filter(synth(), 66)[0]; bad = list(s); bad[50] = int(bad[50]*1.24)
for dur in (60, 120, 180):
    ss = lt_filter(synth(dur_s=dur), 66)[0]
    rows.append(f"{dur}s reading: SI min-max {si(ss):.0f} | 2.5-97.5 pct {si(ss, 2.5):.0f}")
rows.append(f"clean {si(s):.0f} -> 1 stray beat {si(bad):.0f} (min-max)  |  {si(s,2.5):.0f} -> {si(bad,2.5):.0f} (2.5-97.5 pct)")
show("D. Stress index", rows)
