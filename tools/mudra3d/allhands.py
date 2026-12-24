"""All the one-hand mudras, animated in one go.

    python tools/mudra3d/allhands.py OUTDIR [id ...]

Poses with one touching or one folded finger are solved by render.pose; the rest (several fingers on the thumb,
fingers curled into the palm, a tucked thumb) are solved here.
"""
import sys
from pathlib import Path

import numpy as np

import animate
import render as r

SIDE, TIP, FOLD, FIST = (58, 22, 50), (55, 24, 54), (-28, 4, 30), (10, 12, 25)
CURLED = (85.0, 100, 60)
# touch: fingertips on the thumb tip; fold: finger under the thumb; curl: fingers into the palm; tuck: thumb in the palm
MUDRAS = {
    "gyan": dict(touch="index", view=(65, 22, 54)), "vayu": dict(fold="index", view=FOLD),
    "shunya": dict(fold="middle", view=FOLD), "prithvi": dict(touch="ring", view=TIP),
    "varun": dict(touch="little", view=(60, 24, 54)), "surya": dict(fold="ring", view=FOLD),
    "prana": dict(touch=("ring", "little"), view=TIP), "apana": dict(touch=("middle", "ring"), view=SIDE),
    "apana_vayu": dict(touch=("middle", "ring"), fold="index", view=(30, 20, 45)),
    "kubera": dict(touch=("index", "middle"), curl=("ring", "little"), view=(-40, 15, -55), mirror=True,
                   swing=-32),
    "rudra": dict(touch=("index", "ring"), view=SIDE), "akash": dict(touch="middle", view=SIDE),
    "jalodar_nashak": dict(fold="little", view=(-20, 8, 30)), "vyana": dict(touch=("index", "middle"), view=SIDE),
    "udana": dict(touch=("index", "middle", "ring"), view=SIDE),
    "samana": dict(touch=("index", "middle", "ring", "little"), view=SIDE),
    "adi": dict(curl=("index", "middle", "ring", "little"), tuck=True, view=FIST),
    "vishnu": dict(curl=("index", "middle"), view=(20, 12, 30)),
}
_single = r.pose


def pose(spec):
    touch = spec.get("touch", ())
    touch = (touch,) if isinstance(touch, str) else touch
    curl, tuck, fold = spec.get("curl", ()), spec.get("tuck"), spec.get("fold")
    if not curl and not tuck and len(touch) + bool(fold) == 1:
        return _single(spec)
    moving = list(touch) + ([fold] if fold else [])
    relaxed = {"index": (4, 8, 5), "middle": (4, 8, 5), "ring": (10, 12, 8), "little": (16, 16, 10)}
    fixed = {k: (CURLED if k in curl else relaxed[k]) for k in r.FINGERS if k not in moving}
    start, lo, hi = list(r.THUMB_REST), list(r.THUMB_LO), list(r.THUMB_HI)
    if not moving and not tuck:  # the thumb has nothing to meet: it stays out to the side, straight
        start = [50.0, 18, 0, 6, 6]
    for name in moving:  # knuckle, middle, tip bend and sideways angle
        rest = r.FINGERS[name][3]
        start += [88, 98, 45, rest] if name == fold else [50, 62, 32, rest * 0.3]
        lo += [10, 15, 5, rest - 18]
        hi += [92, 108, 75, rest + 18]
    start, lo, hi = (np.array(v, float) for v in (start, lo, hi))
    still = {k: r.finger(k, v) for k, v in fixed.items()}

    def build(x):
        fingers = dict(still)
        for i, name in enumerate(moving):
            a = x[5 + 4 * i:9 + 4 * i]
            fingers[name] = r.finger(name, a[:3], a[3])
        return fingers, r.thumb(x[:5])

    def overlap(a, b, allow):
        return max(0.0, *[r1 + r2 - allow - np.linalg.norm(p - q) for p, r1 in a for q, r2 in b])

    def residual(x):
        fingers, (tp, tn) = build(x)
        thumb = r.seg_samples(tp, r.THUMB_R, 1)
        balls = {k: r.seg_samples(fingers[k][0], r.FINGERS[k][2]) for k in r.FINGERS}
        res = []
        for name in touch:
            tip = fingers[name][0][3]
            res.append((np.linalg.norm(tip - tp[3]) - (r.THUMB_R[3] + r.FINGERS[name][2][3] - 0.25)) * 3)
        if tuck:  # thumb tip at the base of the little finger
            res += list((tp[3] - np.array((-1.8, 6.6, 1.2))) * 1.0)
        for i, a in enumerate(r.FINGERS):
            for b in list(r.FINGERS)[i + 1:]:
                if a in moving or b in moving:
                    res.append(overlap(balls[a][5:], balls[b][5:], 0.3) * 1.5)
            if a not in touch and a != fold and not tuck:
                res.append(overlap(thumb, balls[a], 0.15) * 2)
        if fold:
            res += list((fingers[fold][0][3][:2] - np.array((1.7, 5.2))) * 0.6)
        res += list((x - start) * 0.005)
        return np.array(res)

    x = r.solve(residual, start, lo, hi)
    fingers, th = build(x)
    for name in r.FINGERS:  # call once more with the final values, which is how animate reads the pose back
        if name in moving:
            a = x[5 + 4 * moving.index(name):9 + 4 * moving.index(name)]
            fingers[name] = r.finger(name, a[:3], a[3])
        else:
            fingers[name] = r.finger(name, fixed[name])
    th = r.thumb(x[:5])
    gaps = [np.linalg.norm(fingers[n][0][3] - th[0][3]) - (r.THUMB_R[3] + r.FINGERS[n][2][3] - 0.25) for n in touch]
    print("  gaps", {n: round(float(g), 2) for n, g in zip(touch, gaps)}, flush=True)
    return fingers, th, th[0][3]


r.pose = pose
r.MUDRAS.update(MUDRAS)
animate.VIEWS.clear()

if __name__ == "__main__":
    out = sys.argv[1]
    if sys.argv[2:3] == ["--poses"]:
        for mid, spec in MUDRAS.items():
            print(mid, flush=True)
            pose(spec)
        sys.exit()
    for mid in sys.argv[2:] or MUDRAS:
        print(mid, flush=True)
        sys.argv = ["animate", out, mid]
        animate.main()
