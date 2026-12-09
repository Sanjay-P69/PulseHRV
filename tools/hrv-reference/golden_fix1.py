"""Expected values for app/src/test/.../HrvSpectrumTest.kt, from the Python twin (spectrum_v2.py)."""
import os, numpy as np
exec(open(os.path.join(os.path.dirname(__file__), "spectrum_v2.py"), encoding="utf-8").read().split("if __name__")[0])

def det(n=200, rsa=40.0, rsa_hz=0.25, lf=30.0):
    t, out = 0.0, []
    for _ in range(n):
        v = int(round(900 + rsa*np.sin(2*np.pi*rsa_hz*t) + lf*np.sin(2*np.pi*0.1*t + 1)))
        out.append(v); t += v/1000
    return out

rr = det(); raw = list(enumerate(rr))
print("clean   ", [round(x, 2) for x in analyze(raw, raw)])
raw_g = [r for r in raw if r[0] != 120]                   # beat 120 rejected at the sensor
kept_g = [r for r in raw_g if r[0] not in (50, 51)]       # beats 50, 51 removed by the filter
print("gaps    ", [round(x, 2) for x in analyze(kept_g, raw_g)])
rr2 = det(rsa_hz=0.3, rsa=25, lf=50); raw2 = list(enumerate(rr2))
print("18/min strong LF", [round(x, 2) for x in analyze(raw2, raw2)])
