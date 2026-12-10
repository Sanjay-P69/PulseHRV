"""Port of PulseHRV maths (HrvEngine / IbiArtifactFilter / BreathingRateEstimator) vs reference
methods (Task Force 1996 definitions, Welch PSD on 4 Hz resampled tachogram like Kubios/NeuroKit2)
on synthetic RR series with KNOWN truth."""
import numpy as np
from scipy.signal import welch
from scipy.interpolate import CubicSpline

rng = np.random.default_rng(42)

# ---------------- synthetic data ----------------
def synth(dur_s=180, mean_rr=900, rsa_amp=40, rsa_hz=0.25, lf_amp=30, lf_hz=0.1, noise=8, drift=0):
    t, rr = 0.0, []
    while t < dur_s:
        v = (mean_rr + rsa_amp * np.sin(2*np.pi*rsa_hz*t) + lf_amp*np.sin(2*np.pi*lf_hz*t + 1)
             + drift * (t/dur_s) + rng.normal(0, noise))
        rr.append(int(round(v))); t += v/1000
    return rr

def add_artifacts(rr, n_ectopic=3, n_missed=2):
    rr = list(rr); out_status = []
    idx = sorted(rng.choice(range(10, len(rr)-10), n_ectopic+n_missed, replace=False))
    ect, miss = set(idx[:n_ectopic]), set(idx[n_ectopic:])
    res = []
    i = 0
    while i < len(rr):
        if i in ect:   # premature beat: short then compensatory long
            res += [int(rr[i]*0.7), int(rr[i+1]*1.3)]; i += 2; continue
        if i in miss:  # missed beat: two intervals merged
            res += [rr[i] + rr[i+1]]; i += 2; continue
        res.append(rr[i]); i += 1
    return res

# ---------------- PulseHRV port ----------------
def pulse_filter(rr, sensor_hr, tol=0.25):
    raw = list(enumerate(rr))
    anchor = 60000/sensor_hr
    lo, hi = np.clip(anchor*0.7, 350, 1500), np.clip(anchor*1.3, 350, 1500)
    s1 = [r for r in raw if lo <= r[1] <= hi]
    s2 = []
    for i in range(len(s1)):
        w = [x[1] for x in s1[max(0, i-3):min(len(s1)-1, i+3)+1]]
        m = np.median(w)
        if abs(s1[i][1]-m)/m <= tol: s2.append(s1[i])
    pairs = [(s2[i-1][1], s2[i][1]) for i in range(1, len(s2)) if s2[i][0] == s2[i-1][0]+1]
    return [x[1] for x in s2], pairs

def pulse_rmssd(pairs): return np.sqrt(np.mean([(b-a)**2 for a, b in pairs]))
def pulse_sdnn(ibis): return np.std(ibis, ddof=1)

def pulse_spectral(ibis):
    n = len(ibis); t = np.concatenate([[0], np.cumsum(ibis)[:-1]])/1000.0
    T = max(1.0, sum(ibis)/1000.0); m = np.mean(ibis); lf = hf = coh = 0.0
    for k in range(4, 41):
        f = k*0.01; x = np.array(ibis)-m; dt = np.array(ibis)/1000.0
        re = np.sum(x*np.cos(2*np.pi*f*t)*dt); im = -np.sum(x*np.sin(2*np.pi*f*t)*dt)
        p = (re*re+im*im)/T
        if f < 0.15: lf += p
        else: hf += p
        if 0.08 <= f <= 0.12: coh += p
    return lf, hf, lf/hf if hf > 1 else 1.0

def pulse_baevsky(ibis):
    mx = max(0.08, (max(ibis)-min(ibis))/1000)
    bins = {}
    for v in ibis: k = (v//50)*50+25; bins[k] = bins.get(k, 0)+1
    mo = max(bins, key=lambda k: bins[k])
    amo = max(10, sum(1 for v in ibis if abs(v-mo) <= 25)/len(ibis)*100)
    return amo/(2*max(0.4, mo/1000)*mx)

def pulse_breathing(ibis, FS=4.0):
    times = np.cumsum(ibis)/1000.0; dur = times[-1]-times[0]
    n = int(dur*FS); tt = times[0] + np.arange(n)/FS
    s = np.interp(tt, times, ibis)
    half = int(10*FS/2); d = np.empty(n)
    for k in range(n):
        a, b = max(0, k-half), min(n, k+half+1); d[k] = s[k]-s[a:b].mean()
    best, bp = 0, 0
    for hz in np.arange(0.10, 0.5+1e-9, 0.005):
        ang = 2*np.pi*hz*np.arange(n)/FS
        p = np.sum(d*np.cos(ang))**2 + np.sum(d*np.sin(ang))**2
        if p > bp: bp, best = p, hz
    return best*60

# ---------------- references ----------------
def ref_time(rr):
    rr = np.array(rr, float); d = np.diff(rr)
    return dict(rmssd=np.sqrt(np.mean(d**2)), sdnn=np.std(rr, ddof=1), pnn50=np.mean(np.abs(d) > 50)*100)

def ref_freq(rr, fs=4.0):
    """Kubios/NeuroKit-style: cubic-spline resample at 4 Hz, detrend, Welch, integrate bands (ms^2)."""
    t = np.cumsum(rr)/1000.0
    tt = np.arange(t[0], t[-1], 1/fs); x = CubicSpline(t, rr)(tt)
    x = x - np.polyval(np.polyfit(tt, x, 1), tt)
    f, p = welch(x, fs=fs, nperseg=min(len(x), 256*int(fs/4)*2), detrend=False)
    band = lambda a, b: np.trapezoid(p[(f >= a) & (f < b)], f[(f >= a) & (f < b)])
    lf, hf = band(0.04, 0.15), band(0.15, 0.40)
    return lf, hf, lf/hf

def ref_breathing(rr, fs=4.0):
    t = np.cumsum(rr)/1000.0; tt = np.arange(t[0], t[-1], 1/fs); x = CubicSpline(t, rr)(tt)
    x -= np.polyval(np.polyfit(tt, x, 1), tt)
    f, p = welch(x, fs=fs, nperseg=min(len(x), 256))
    m = (f >= 0.15) & (f <= 0.5)  # HF band only, like resp-from-RSA in most tools
    return f[m][np.argmax(p[m])]*60

def show(title, rows):
    print(f"\n=== {title} ===")
    for r in rows: print("  " + r)

# ---------------- experiments ----------------
# A. Clean series, known RSA 15 br/min
clean = synth(); hr = round(60000/np.mean(clean))
ib, pr = pulse_filter(clean, hr)
rt = ref_time(clean)
show("A. Clean 3-min series (no artifacts)", [
    f"beats kept by our filter: {len(ib)}/{len(clean)}",
    f"RMSSD ours {pulse_rmssd(pr):.1f}  ref {rt['rmssd']:.1f}",
    f"SDNN  ours {pulse_sdnn(ib):.1f}  ref {rt['sdnn']:.1f}",
])

# B. Same with ectopics + missed beats (what Samsung PPG really gives)
dirty = add_artifacts(clean)
ib, pr = pulse_filter(dirty, hr); rd = ref_time(dirty)
show("B. Same series + 3 ectopic beats + 2 missed beats", [
    f"RMSSD truth {rt['rmssd']:.1f} | ours {pulse_rmssd(pr):.1f} | no filter {rd['rmssd']:.1f}",
    f"SDNN  truth {rt['sdnn']:.1f} | ours {pulse_sdnn(ib):.1f} | no filter {rd['sdnn']:.1f}",
])

# C. Filter tolerance sweep on mild ectopics (15% premature - common, often missed)
res = []
for prem in (0.80, 0.85, 0.90):
    d2 = list(clean)
    for i in range(20, len(d2)-5, 40): d2[i] = int(clean[i]*prem); d2[i+1] = int(clean[i+1]*(2-prem))
    for tol in (0.20, 0.25, 0.30):
        _, p = pulse_filter(d2, hr, tol)
        res.append(f"premature {int((1-prem)*100)}%  tol {int(tol*100)}%: RMSSD {pulse_rmssd(p):.1f} (truth {rt['rmssd']:.1f})")
show("C. Mild premature beats every 40 beats vs filter tolerance", res)

# D. Frequency domain
rows = []
for name, s in [("RSA 0.25Hz amp40 + LF 0.1Hz amp30", synth()),
                ("same + slow drift 60 ms over 3 min", synth(drift=60)),
                ("strong LF (amp60), weak RSA (amp15)", synth(rsa_amp=15, lf_amp=60))]:
    a = pulse_spectral(s); b = ref_freq(s)
    rows.append(f"{name}\n    ours: LF {a[0]:.0f} HF {a[1]:.0f} LF/HF {a[2]:.2f}  | ref(ms²): LF {b[0]:.0f} HF {b[1]:.0f} LF/HF {b[2]:.2f}")
# true power of a sine of amp A = A^2/2 (in ms^2) -- RSA 40 -> 800, LF 30 -> 450 (+noise)
rows.append("(true band power for sine amp A is A²/2: RSA amp40 ≈ 800 ms², LF amp30 ≈ 450 ms², LF/HF ≈ 0.56)")
# effect of removed beats on our spectral (time axis shrinks)
s = synth(); dd = add_artifacts(s, 6, 4); ib, _ = pulse_filter(dd, round(60000/np.mean(s)))
rows.append(f"after removing artifacts (10 events) ours LF/HF {pulse_spectral(ib)[2]:.2f} vs clean ours {pulse_spectral(s)[2]:.2f}, ref clean {ref_freq(s)[2]:.2f}")
show("D. LF / HF spectral power", rows)

# E. Baevsky
rows = []
for name, s in [("clean", clean), ("1 residual 25% outlier kept", None)]:
    if s is None:
        s = list(ib_c := pulse_filter(clean, hr)[0]); s[50] = int(s[50]*1.24)
    rows.append(f"{name}: SI {pulse_baevsky(s):.0f}  (Kubios shows sqrt: {np.sqrt(pulse_baevsky(s)):.1f})")
show("E. Baevsky stress index sensitivity", rows)

# F. Breathing
rows = []
for br in (6, 10, 12, 15, 18):
    out = []
    for lf in (0, 30, 50):
        s = synth(rsa_hz=br/60, rsa_amp=25, lf_amp=lf)
        out.append(f"LF{lf}: ours {pulse_breathing(s):.1f} ref {ref_breathing(s):.1f}")
    rows.append(f"true {br:2d} br/min -> " + " | ".join(out))
show("F. Breathing rate (with 0.1 Hz blood-pressure wave of different strength)", rows)

# G. Short (1-min) vs 3-min readings: frequency resolution & stability
rows = []
for dur in (60, 120, 180):
    vals = [pulse_spectral(synth(dur_s=dur))[2] for _ in range(20)]
    refs = [ref_freq(synth(dur_s=dur))[2] for _ in range(20)]
    rows.append(f"{dur:3d}s: ours LF/HF mean {np.mean(vals):.2f} sd {np.std(vals):.2f} | ref mean {np.mean(refs):.2f} sd {np.std(refs):.2f}")
show("G. LF/HF vs reading length (20 repeats; truth ≈ 0.56)", rows)
