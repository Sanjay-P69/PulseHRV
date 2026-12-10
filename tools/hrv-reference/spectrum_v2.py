"""Exact Python twin of shared/hrv HrvSpectrum.kt (fix 1), checked against scipy/NeuroKit-style
reference, plus the Energy re-fit and the breathing "no clear peak" rule.
Run: python tools/hrv-reference/spectrum_v2.py"""
import os
import numpy as np
from scipy.signal import welch
from scipy.interpolate import CubicSpline

src = open(os.path.join(os.path.dirname(__file__), "compare.py"), encoding="utf-8").read()
exec(src.split("# ---------------- experiments")[0])

FS = 4.0
SEG_S = 50.0  # 2 cycles of 0.04 Hz, as NeuroKit2 picks for the LF band


def natural_spline(x, y, xs):
    n = len(x); h = np.diff(x)
    a = np.zeros(n); b = np.ones(n); c = np.zeros(n); d = np.zeros(n)
    for i in range(1, n-1):
        a[i] = h[i-1]; b[i] = 2*(h[i-1]+h[i]); c[i] = h[i]
        d[i] = 3*((y[i+1]-y[i])/h[i] - (y[i]-y[i-1])/h[i-1])
    # Thomas algorithm (b[0]=b[n-1]=1, c[0]=a[n-1]=0 -> natural)
    cp = np.zeros(n); dp = np.zeros(n)
    for i in range(n):
        m = b[i] - (a[i]*cp[i-1] if i > 0 else 0)
        cp[i] = c[i]/m; dp[i] = (d[i] - (a[i]*dp[i-1] if i > 0 else 0))/m
    M = np.zeros(n)
    for i in range(n-1, -1, -1): M[i] = dp[i] - (cp[i]*M[i+1] if i < n-1 else 0)
    out = np.empty(len(xs)); j = 0
    for k, t in enumerate(xs):
        while j < n-2 and x[j+1] < t: j += 1
        dt = t - x[j]; hh = h[j]
        bb = (y[j+1]-y[j])/hh - hh*(2*M[j]+M[j+1])/3
        dd = (M[j+1]-M[j])/(3*hh)
        out[k] = y[j] + bb*dt + M[j]*dt*dt + dd*dt**3
    return out


def beat_times(raw):
    """raw: [(seq, ms)] in order. End time (s) of each beat; seq gaps (beats rejected at the
    sensor, value unknown) are filled with the median interval."""
    med = float(np.median([v for _, v in raw])); t = 0.0; prev = None; out = {}
    for s, v in raw:
        if prev is not None and s > prev+1: t += (s-prev-1)*med/1000
        t += v/1000; out[s] = t; prev = s
    return out


def series(kept, raw):
    tm = beat_times(raw)
    x = np.array([tm[s] for s, _ in kept]); y = np.array([v for _, v in kept], float)
    xs = x[0] + np.arange(int((x[-1]-x[0])*FS)+1)/FS
    v = natural_spline(x, y, xs)
    p = np.polyfit(np.arange(len(v)), v, 1); return v - np.polyval(p, np.arange(len(v)))


def psd(v, fmax=0.5):
    n = len(v); seg = min(n, int(SEG_S*FS)); step = seg//2; nfft = 2*seg
    w = 0.5 - 0.5*np.cos(2*np.pi*np.arange(seg)/(seg-1)); u = np.sum(w*w)
    kmax = int(fmax*nfft/FS); f = np.arange(kmax+1)*FS/nfft; P = np.zeros(kmax+1); cnt = 0
    for s0 in range(0, n-seg+1, step):
        x = v[s0:s0+seg]; x = (x - x.mean())*w
        for k in range(kmax+1):
            ang = 2*np.pi*k*np.arange(seg)/nfft
            P[k] += (np.sum(x*np.cos(ang))**2 + np.sum(x*np.sin(ang))**2)*2/(FS*u)
        cnt += 1
    return f, P/cnt


def band(f, P, a, b):
    m = (f >= a) & (f < b); return np.trapezoid(P[m], f[m]) if m.sum() > 1 else 0.0


def analyze(kept, raw):
    """Same guards as Kotlin: <20 beats or <30 s -> nothing; 30-50 s -> breathing only."""
    if len(kept) < 20: return 0.0, 0.0, 0.0, 0.0
    tm = beat_times(raw); span = tm[kept[-1][0]] - tm[kept[0][0]]
    if span < 30: return 0.0, 0.0, 0.0, 0.0
    lf, hf, ratio, br = _analyze_full(kept, raw)
    return (lf, hf, ratio, br) if span >= 50 else (0.0, 0.0, 0.0, br)


def _analyze_full(kept, raw):
    v = series(kept, raw); f, P = psd(v)
    lf, hf = band(f, P, .04, .15), band(f, P, .15, .40)
    m = (f >= .15) & (f <= .40); i = np.where(m)[0][np.argmax(P[m])]
    lf_max = P[(f >= .04) & (f < .15)].max()
    a, b, c = P[i-1], P[i], P[i+1]
    # No "clear peak" prominence rule: tested 2026-12-09, real (wandering) breathing has a broad
    # peak that such a rule cannot tell from noise. Instead (code review, 2026-12-10):
    #  - band-edge maximum that is not a local peak -> no value (stopped -0.8 and 258/min on noise)
    #  - LF peak > 50x the HF peak -> slow paced breathing, can't be measured -> no value
    if a > b or c > b or b < 0.02*lf_max:
        br = 0.0
    else:
        den = a-2*b+c
        off = min(.5, max(-.5, 0.5*(a-c)/den)) if den < 0 else 0
        br = (i+off)*(f[1]-f[0])*60
    return lf, hf, (lf/hf if hf > 0 else 0), br


def kept_of(rr, hr):
    k = pulse_filter(rr, hr)[0]  # values only; rebuild with seq
    raw = list(enumerate(rr)); anchor = 60000/hr
    lo, hi = np.clip(anchor*.7, 350, 1500), np.clip(anchor*1.3, 350, 1500)
    s1 = [r for r in raw if lo <= r[1] <= hi]; s2 = []
    for i in range(len(s1)):
        w = [x[1] for x in s1[max(0, i-3):min(len(s1)-1, i+3)+1]]; m = np.median(w)
        if abs(s1[i][1]-m)/m <= .25: s2.append(s1[i])
    return s2, raw


if __name__ == "__main__":
    print("=== 1. Twin vs scipy reference (clean, 3 min) ===")
    for name, kw in [("normal", {}), ("strong LF", dict(rsa_amp=15, lf_amp=60)), ("fast breathing 20/min", dict(rsa_hz=1/3))]:
        s = synth(**kw); kept, raw = kept_of(s, round(60000/np.mean(s)))
        lf, hf, r, br = analyze(kept, raw); ref = ref_freq(s)
        print(f"  {name:22s} twin LF {lf:6.0f} HF {hf:6.0f} ratio {r:5.2f} br {br:4.1f} | ref LF {ref[0]:6.0f} HF {ref[1]:6.0f} ratio {ref[2]:5.2f}")

    print("\n=== 2. Breathing with 0.1 Hz blood-pressure wave (true -> median, worst error, blanks) ===")
    for brt in (9, 10, 12, 15, 18, 22):
        res = []
        for lf in (0, 30, 50):
            for rep in range(4):
                s = synth(rsa_hz=brt/60, rsa_amp=25, lf_amp=lf); kept, raw = kept_of(s, round(60000/np.mean(s)))
                res.append(analyze(kept, raw)[3])
        res = np.array(res); ok = res[res > 0]
        print(f"  true {brt:2d}: median {np.median(ok):5.1f}  worst {np.max(np.abs(ok-brt)):4.1f} off  blanks {np.sum(res == 0)}/12")
    blanks = 0
    for rep in range(20):
        s = [int(900 + rng.normal(0, 30)) for _ in range(200)]; kept, raw = kept_of(s, 67)
        blanks += analyze(kept, raw)[3] == 0
    print(f"  pure noise (no breathing rhythm): blank {blanks}/20")

    print("\n=== 3. Energy re-fit: old power vs new power (ms^2) ===")
    ratios = []
    for rep in range(60):
        kw = dict(rsa_amp=rng.uniform(10, 70), lf_amp=rng.uniform(10, 60), rsa_hz=rng.uniform(.18, .33),
                  mean_rr=rng.uniform(700, 1100), noise=rng.uniform(4, 15), dur_s=rng.choice([120, 180]))
        s = synth(**kw); kept, raw = kept_of(s, round(60000/np.mean(s)))
        old = pulse_spectral([v for _, v in kept]); new = analyze(kept, raw)
        ratios.append(np.sqrt(old[0]+old[1]) / np.sqrt(new[0]+new[1]))
    r = np.median(ratios)
    print(f"  sqrt(old)/sqrt(new): median {r:.2f} (IQR {np.percentile(ratios, 25):.2f}-{np.percentile(ratios, 75):.2f})"
          f" -> new coefficient 0.05 x {r:.2f} = {0.05*r:.3f}")
