"""Shankh mudra: the right hand wraps the left thumb, the right thumb meets the left middle fingertip.

The left hand is a mirrored right hand. Both are placed and posed by least squares so that the parts really touch.
"""
import numpy as np

import render as r

# left hand: mirrored, turned so that its palm faces +x, fingers up
LEFT = r.rot((0, 1, 0), 90) @ np.diag((-1.0, 1, 1))
RIGHT0 = np.array(((0.0, -1, 0), (1, 0, 0), (0, 0, 1)))  # fingers towards -x, thumb up, palm to the viewer
VIEW = (6.0, 6, 11)
PIVOT = np.array((3.0, 9.0, 1.0))
NAMES = list(r.FINGERS)
TOGETHER = {"index": 3.0, "middle": 0.0, "ring": -3.0, "little": -7.0}  # sideways angle of the straight fingers

# x = right turn (3), right place (3), right thumb (5), right fingers (4 x 3), left thumb (5), left fingers (3)
START = np.array([0, 0, -20,  8.0, 6, -0.5,  20, 30, 0, 20, 20,  *[70, 90, 45] * 4,  15, 25, 0, 10, 10,  8, 8, 5], float)
LO = np.array([-50, -50, -65,  2, 0, -5,  *r.THUMB_LO,  *[30, 40, 15] * 4,  -30, 0, -70, 0, 0,  0, 0, 0], float)
HI = np.array([50, 50, 20,  16, 13, 5,  *r.THUMB_HI,  *[92, 108, 75] * 4,  60, 55, 70, 60, 60,  20, 22, 15], float)
# the open hands the movement starts from
OPEN_RIGHT_THUMB = np.array((45.0, 20, 0, 8, 8))


def parts(x):
    turn = r.rot((0, 0, 1), x[2]) @ r.rot((0, 1, 0), x[1]) @ r.rot((1, 0, 0), x[0]) @ RIGHT0
    right = (turn, x[3:6], {n: r.finger(n, x[11 + 3 * i:14 + 3 * i]) for i, n in enumerate(NAMES)}, r.thumb(x[6:11]))
    left = (LEFT, np.zeros(3), {n: r.finger(n, x[28:31], TOGETHER[n]) for n in NAMES},  # straight and side by side
            r.thumb(x[23:28]))
    return left, right


def place(hand):
    """The hand's cones, nails and creases in the shared space."""
    turn, moved, fingers, th = hand
    at = lambda p: turn @ p + moved
    cones = r.build(fingers, th)
    cones[0] = (np.array((0.2, -15.0, -0.3)), *cones[0][1:])  # a long forearm that runs out of the picture
    prims = [(at(a), at(b), ra, rb, g, k, min(a[1], b[1]) > -0.5) for a, b, ra, rb, g, k in cones]
    nails, creases = r.nails_and_creases(fingers, th)
    return (prims, [(at(c), turn @ d, turn @ n, rad) for c, d, n, rad in nails],
            [(at(w), turn @ a, turn @ n, rad) for w, a, n, rad in creases])


def balls(hand):
    """Spheres that fill a hand, to keep the two hands out of each other."""
    turn, moved, fingers, th = hand
    out = []
    for n, (pts, _) in fingers.items():
        out += r.seg_samples(pts, r.FINGERS[n][2])
        b = np.array(r.FINGERS[n][0], float)
        out += r.seg_samples([np.array((b[0] * 0.45, 2.2, -0.15)), b - (0, 0.5, 0.1)], (1.3, 0.95))
    out += r.seg_samples(th[0], r.THUMB_R)
    return np.array([turn @ p + moved for p, _ in out]), np.array([rad for _, rad in out])


def contact(x):
    """The two points that must meet: right thumb tip and left middle fingertip."""
    left, right = parts(x)
    tp, tn = right[3]
    a = right[0] @ (tp[3] - r.unit(tp[3] - tp[2]) * 0.3 + tn[2] * r.THUMB_R[3] * 0.8) + right[1]
    fp, fn = left[2]["middle"]
    b = left[0] @ (fp[3] - r.unit(fp[3] - fp[2]) * 0.3 + fn[2] * r.FINGERS["middle"][2][3] * 0.8)
    return a, b


def residual(x):
    left, right = parts(x)
    a, b = contact(x)
    res = list((a - b) * 2.5)
    axis = [left[0] @ p for p in left[3][0]]  # the left thumb, which the right fingers go round
    for n, (pts, _) in right[2].items():
        radii = r.FINGERS[n][2]
        world = [right[0] @ p + right[1] for p in pts]
        for point, rad in (((world[1] + world[2]) / 2, radii[1]), ((world[2] + world[3]) / 2, radii[2])):
            best = None
            for i in (1, 2):
                s, e = axis[i], axis[i + 1]
                t = np.clip((point - s) @ (e - s) / ((e - s) @ (e - s)), 0, 1)
                d = np.linalg.norm(point - s - t * (e - s)) - (rad + r.THUMB_R[i] - 0.25)
                best = d if best is None or abs(d) < abs(best) else best
            res.append(best * 1.0)
        middle_z = (axis[2][2] + axis[3][2]) / 2
        res.append(max(0, middle_z + 1.2 - world[3][2]) * 0.8)  # tip comes round to the front
        res.append(max(0, world[1][2] - middle_z + 0.3) * 0.6)  # knuckle stays behind
    (lp, lr), (rp, rr) = balls(left), balls(right)
    over = np.maximum(lr[:, None] + rr[None, :] - 0.4 - np.linalg.norm(lp[:, None] - rp[None, :], axis=2), 0)
    res += list(np.sort(over.ravel())[-30:] * 0.8)
    res.append((r.unit(axis[3] - axis[1])[1] - 0.95) * 4)  # left thumb upright
    tip = right[0] @ r.unit(right[3][0][3] - right[3][0][2])
    res.append((tip[1] - 0.8) * 1.2)  # right thumb points up
    res += list((x - START) * np.where(np.arange(len(x)) < 3, 0.015, np.where(np.arange(len(x)) < 6, 0.04, 0.004)))
    return np.array(res)


def solve(tries=10):
    rng = np.random.default_rng(5)
    best, cost = None, np.inf
    scale = (HI - LO) * 0.18
    for attempt in range(tries):
        x = np.clip(START + (rng.standard_normal(len(START)) * scale if attempt else 0), LO, HI)
        lam, res = 1.0, residual(x)
        for _ in range(50):
            j = np.stack([(residual(x + np.eye(len(x))[i] * 0.05) - res) / 0.05 for i in range(len(x))], 1)
            step = np.linalg.solve(j.T @ j + lam * 1e-2 * np.eye(len(x)), -j.T @ res)
            nx = np.clip(x + step, LO, HI)
            nres = residual(nx)
            if nres @ nres < res @ res:
                x, res, lam = nx, nres, lam * 0.4
            else:
                lam *= 4
                if lam > 1e8:
                    break
        print("  try", attempt, "cost %.2f" % (res @ res), "gap %.2f" % np.linalg.norm(np.subtract(*contact(x))), flush=True)
        if res @ res < cost:
            best, cost = x, res @ res
    return best


def scene(x, t):
    """Hands at time t: 0 open and apart, 1 in the mudra."""
    ease = lambda v: np.clip(v, 0, 1) ** 2 * (3 - 2 * np.clip(v, 0, 1))
    come, close = ease(t / 0.6), ease((t - 0.35) / 0.65)
    y = x.copy()
    for i in range(4):
        y[11 + 3 * i:14 + 3 * i] = (1 - close) * np.array((8.0, 12, 8)) + close * x[11 + 3 * i:14 + 3 * i]
    y[6:11] = (1 - close) * OPEN_RIGHT_THUMB + close * x[6:11]
    y[28:31] = (1 - close) * np.array((3.0, 5, 3)) + close * x[28:31]
    y[3:6] = x[3:6] + (1 - come) * np.array((10.0, -1.0, 5.0))
    hands = parts(y)
    prims, nails, creases, frames, shown = [], [], [], [], []
    for h, hand in enumerate(hands):
        p, n, c = place(hand)
        prims += [(a, b, ra, rb, 10 * h + g, k) for a, b, ra, rb, g, k, _ in p]
        shown += [(q, rad) for a, b, ra, rb, _, _, keep in p if keep for q, rad in ((a, ra), (b, rb))]
        nails += n
        creases += c
        frames.append((hand[0], hand[1]))
    return prims, nails, creases, frames, shown
