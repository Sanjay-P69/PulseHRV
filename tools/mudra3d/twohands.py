"""Two-hand mudras that are mirror images (one hand solved, then reflected) or two separate hands (Pushan).

    python tools/mudra3d/twohands.py OUTDIR [id ...]
"""
import sys

import numpy as np

import allhands
import animate
import render as r

MIRROR = np.diag((-1.0, 1, 1))
FACING = r.rot((0, 1, 0), -90)  # a right hand with its palm towards -x, fingers up, thumb to the viewer
NAMES = list(r.FINGERS)
RADII = [r.FINGERS[n][2][3] for n in NAMES] + [r.THUMB_R[3]]
# x = turn (3), place (3), thumb (5), four fingers x (three bends, sideways angle)
SPECS = {
    "anjali": dict(view=(24, 8, 0), meet=(), flex=(1, 2, 1), spread=(3, 0, -3, -7), palm=1.0, tilt=10, lean=0),
    "hakini": dict(view=(0, 8, 0), meet=(0, 1, 2, 3, 4), flex=(18, 30, 20), spread=(9, 1, -7, -16), palm=3.2,
                   tilt=25, lean=0),
    "padma": dict(view=(0, 14, 0), meet=(3, 4), flex=(5, 8, 5), spread=(14, 2, -10, -16), palm=1.0, tilt=-22, lean=-55),
}


def turned(x):
    return r.rot((0, 0, 1), x[2]) @ r.rot((0, 1, 0), x[1]) @ r.rot((1, 0, 0), x[0]) @ FACING


def solve(mid):
    s = SPECS[mid]
    if mid == "padma":
        flex = [s["flex"]] * 3 + [(12, 18, 10)]
    else:
        flex = [s["flex"]] * 4
    start = np.array([0, s["lean"], s["tilt"], 3.0, 0, 0, 40, 25, 0, 10, 10,
                      *[v for f, a in zip(flex, s["spread"]) for v in (*f, a)]], float)
    loose = np.array([25, 30, 25, 9, 1, 1, 45, 35, 60, 40, 40, *[30, 30, 20, 7] * 4], float)
    lo, hi = start - loose, start + loose

    def residual(x):
        turn, move = turned(x), x[3:6]
        th = r.thumb(x[6:11])
        chains = [r.finger(n, x[11 + 4 * i:14 + 4 * i], x[14 + 4 * i])[0] for i, n in enumerate(NAMES)] + [th[0]]
        res = []
        for i, pts in enumerate(chains):
            radii = r.FINGERS[NAMES[i]][2] if i < 4 else r.THUMB_R
            balls = [(turn @ p + move, rad) for p, rad in r.seg_samples(pts, radii, 1 if i == 4 else 0)]
            res.append(max(0.0, *[rad - 0.2 - p[0] for p, rad in balls]) * 3)  # nothing crosses the middle plane
            tip = turn @ pts[3] + move
            if i in s["meet"]:
                res.append((tip[0] - RADII[i] + 0.2) * 3)  # its tip touches the other hand's
            if mid == "anjali" and i < 4:
                res += [(p[0] - rad + 0.2) * 0.3 for p, rad in balls[::3]]  # flat against each other
        heel = turn @ np.array((0.0, 2.0, 0)) + move
        res.append((heel[0] - (2.0 if mid != "hakini" else s["palm"] + 1.5)) * 0.8)
        res += list((x - start) * np.where(np.arange(len(x)) < 3, 0.05, np.where(np.arange(len(x)) < 6, 0.02, 0.02)))
        return np.array(res)

    return r.solve(residual, start, lo, hi, tries=6)


def pushan():
    return [allhands.pose(dict(touch=t))[:2] for t in (("index", "middle"), ("middle", "ring"))]


def scene(mid, solved, t):
    ease = lambda v: np.clip(v, 0, 1) ** 2 * (3 - 2 * np.clip(v, 0, 1))
    come, close = ease(t / 0.7), ease((t - 0.3) / 0.7)
    hands = []
    if mid == "pushan":
        frames = []
        for side, (fingers, th) in zip((1, -1), solved):
            hands.append((side, fingers, th))
            frames.append((np.eye(3) if side == 1 else MIRROR, np.array((side * 5.5, 0, 0))))
    else:
        x = solved.copy()
        y = x.copy()
        for i, n in enumerate(NAMES):
            y[11 + 4 * i:14 + 4 * i] = (1 - close) * np.array((5.0, 8, 5)) + close * x[11 + 4 * i:14 + 4 * i]
        y[6:11] = (1 - close) * np.array((48.0, 16, 0, 6, 6)) + close * x[6:11]
        fingers = {n: r.finger(n, y[11 + 4 * i:14 + 4 * i], y[14 + 4 * i]) for i, n in enumerate(NAMES)}
        th = r.thumb(y[6:11])
        turn = turned(y)
        move = y[3:6] + (1 - come) * np.array((4.0, 0, 0))
        hands = [(1, fingers, th), (-1, fingers, th)]
        frames = [(turn, move), (MIRROR @ turn, MIRROR @ move)]
    prims, nails, creases, shown = [], [], [], []
    for h, ((_, fingers, th), (turn, move)) in enumerate(zip(hands, frames)):
        cones = r.build(fingers, th)
        cones[0] = (np.array((0.2, -13.0, -0.3)), *cones[0][1:])
        for a, b, ra, rb, g, k in cones:
            pa, pb = turn @ a + move, turn @ b + move
            prims.append((pa, pb, ra, rb, 10 * h + g, k))
            if min(a[1], b[1]) > -0.5:
                shown += [(pa, ra), (pb, rb)]
        n, c = r.nails_and_creases(fingers, th)
        nails += [(turn @ p + move, turn @ d, turn @ q, rad) for p, d, q, rad in n]
        creases += [(turn @ p + move, turn @ d, turn @ q, rad) for p, d, q, rad in c]
    pivot = np.array((0.0, 9.0, 0.0))
    return prims, nails, creases, tuple(frames), shown, pivot


def camera(mid, view, t, yaw):
    return r.camera(view[0] + yaw, view[1], view[2])


animate.scene, animate.camera = scene, camera
animate.VIEWS.clear()
animate.joints = lambda spec: pushan() if spec["two"] == "pushan" else solve(spec["two"])
for name in (*SPECS, "pushan"):
    r.MUDRAS[name] = dict(two=name, view=SPECS[name]["view"] if name in SPECS else (0, 8, 0))

if __name__ == "__main__":
    out = sys.argv[1]
    for mid in sys.argv[2:] or (*SPECS, "pushan"):
        print(mid, flush=True)
        sys.argv = ["animate", out, mid]
        animate.main()
