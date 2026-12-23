"""Original 3D mudra hands: a jointed hand built from rounded cones, posed by solving for the finger contacts,
and ray-marched with numpy. No external model or artwork. Needs numpy and Pillow.

    python tools/mudra3d/render.py OUTDIR [id ...]

Units are centimetres. A right hand: fingers up (+y), palm towards +z, thumb on +x.
"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image

FINGERS = {  # knuckle position, phalanx lengths, radii at knuckle, two joints and tip, resting sideways angle
    "index":  ((2.35, 8.9, 0.0), (4.0, 2.5, 2.1), (1.02, 0.90, 0.80, 0.68), 7.0),
    "middle": ((0.45, 9.3, 0.0), (4.4, 2.9, 2.2), (1.04, 0.92, 0.81, 0.69), 0.5),
    "ring":   ((-1.45, 8.9, 0.0), (4.1, 2.7, 2.2), (0.99, 0.87, 0.77, 0.66), -5.5),
    "little": ((-3.15, 8.0, -0.1), (3.3, 2.0, 2.0), (0.87, 0.76, 0.68, 0.59), -13.0),
}
THUMB_BASE = np.array((1.9, 2.3, 0.3))
THUMB_LEN = (4.5, 3.1, 2.6)
THUMB_R = (1.55, 1.18, 0.98, 0.80)
TIP_BACK, TIP_PAD = 0.15, 0.8  # where a fingertip touches: cm back from the end, and share of the radius towards the pad


def unit(v):
    return v / np.linalg.norm(v)


def rot(axis, deg):
    a = np.radians(deg)
    x, y, z = unit(np.asarray(axis, float))
    k = np.array(((0, -z, y), (z, 0, -x), (-y, x, 0)))
    return np.eye(3) + np.sin(a) * k + (1 - np.cos(a)) * k @ k


def finger(name, flex, spread=None):
    """Joint points and palmar directions of a finger bent by (knuckle, middle, tip) degrees."""
    base, lengths, _, rest = FINGERS[name]
    r = rot((0, 0, 1), -(rest if spread is None else spread))
    d, n = r @ np.array((0.0, 1, 0)), np.array((0.0, 0, 1))
    side = unit(np.cross(d, n))
    pts, normals, total = [np.array(base, float)], [], 0.0
    for length, f in zip(lengths, flex):
        total += f
        m = rot(side, -total if np.dot(np.cross(side, d), n) < 0 else total)
        dd = m @ d
        if dd @ n < 0 and total < 90:  # always bend towards the palm
            m = rot(side, -total)
            dd = m @ d
        normals.append(m @ n)
        pts.append(pts[-1] + dd * length)
    return pts, normals


def thumb(p):
    """p = azimuth, lift, roll, knuckle bend, tip bend (degrees)."""
    az, el, roll, f1, f2 = p
    a, e = np.radians(az), np.radians(el)
    d = np.array((np.sin(a) * np.cos(e), np.cos(a) * np.cos(e), np.sin(e)))
    ref = unit(np.array((-1.0, 0.25, 0.45)))  # the thumb bends across the palm
    n = unit(ref - d * (ref @ d))
    n = rot(d, roll) @ n
    side = unit(np.cross(d, n))
    pts, normals = [THUMB_BASE, THUMB_BASE + d * THUMB_LEN[0]], [n]
    total = 0.0
    for length, f in zip(THUMB_LEN[1:], (f1, f2)):
        total += f
        m = rot(side, total)
        if (m @ d) @ n < 0 and 0 < total < 90:
            m = rot(side, -total)
        pts.append(pts[-1] + (m @ d) * length)
        normals.append(m @ n)
    return pts, normals


THUMB_REST = np.array((30.0, 28, 10, 28, 30))
THUMB_OVER = np.array((35.0, 50, -30, 30, 55))  # starting guess for a thumb lying across a folded finger
THUMB_LO = np.array((-45.0, -10, -90, 0, 0))
THUMB_HI = np.array((70.0, 55, 90, 75, 85))


def seg_samples(pts, radii, first=0):
    out = []
    for i in range(first, len(pts) - 1):
        for t in (0.0, 0.25, 0.5, 0.75, 1.0):
            out.append((pts[i] * (1 - t) + pts[i + 1] * t, radii[i] * (1 - t) + radii[i + 1] * t))
    return out


def solve(residual, start, lo, hi, tries=14):
    """Small bounded Levenberg-Marquardt with a few random restarts."""
    rng = np.random.default_rng(3)
    best, best_cost = None, np.inf
    for attempt in range(tries):
        x = start.copy() if attempt == 0 else lo + rng.random(len(lo)) * (hi - lo)
        lam = 1.0
        r = residual(x)
        for _ in range(60):
            j = np.stack([(residual(x + np.eye(len(x))[i] * 0.05) - r) / 0.05 for i in range(len(x))], 1)
            step = np.linalg.solve(j.T @ j + lam * 1e-2 * np.eye(len(x)), -j.T @ r)
            nx = np.clip(x + step, lo, hi)
            nr = residual(nx)
            if nr @ nr < r @ r:
                x, r, lam = nx, nr, lam * 0.4
            else:
                lam *= 4
        if r @ r < best_cost:
            best, best_cost = x, r @ r
    return best


def pose(spec):
    """Finger bends are given; the thumb (and the touching finger) are solved so that they really meet."""
    relaxed = {"index": (4, 8, 5), "middle": (4, 8, 5), "ring": (10, 12, 8), "little": (16, 16, 10)}
    flex = {k: spec.get("flex", {}).get(k, relaxed[k]) for k in FINGERS}
    touch, fold = spec.get("touch"), spec.get("fold")
    name = touch or fold
    bend0 = np.array((45.0, 55, 25) if touch else (85.0, 98, 45))
    blo = np.array((10.0, 15, 5) if touch else (60.0, 75, 25))
    bhi = np.array((85.0, 100, 60) if touch else (92.0, 108, 75))
    start = np.concatenate((THUMB_REST if touch else THUMB_OVER, bend0))
    lo, hi = np.concatenate((THUMB_LO, blo)), np.concatenate((THUMB_HI, bhi))
    radii = FINGERS[name][2]

    def pads(tp, tn, fp, fn):  # the two points that must meet, just inside each fingertip
        t_pad = tp[3] - unit(tp[3] - tp[2]) * TIP_BACK + tn[2] * THUMB_R[3] * TIP_PAD
        f_pad = fp[3] - unit(fp[3] - fp[2]) * TIP_BACK + fn[2] * radii[3] * TIP_PAD
        return t_pad, f_pad

    def residual(x):
        tp, tn = thumb(x[:5])
        fp, fn = finger(name, x[5:])
        res = []
        if touch:  # tip against tip, the two arching towards each other into a ring
            t_pad, f_pad = pads(tp, tn, fp, fn)
            res += list((t_pad - f_pad) * 4)
            res.append((unit(tp[3] - tp[2]) @ unit(fp[3] - fp[2]) + 0.25) * 1.2)
        else:  # tip on the ball of the thumb, thumb pad pressing on the back of the folded finger
            back = (fp[1] * 0.5 + fp[2] * 0.5) - fn[1] * (radii[1] + THUMB_R[3] * 0.8)
            t_pad = tp[3] - unit(tp[3] - tp[2]) * 0.7
            res += list((t_pad - back) * 1.5)
            res += list((unit(tp[3] - tp[2]) - unit(np.array((-0.8, 0.55, 0.0)))) * 2)  # thumb lies across the finger
            res += list((fp[3][:2] - np.array((1.7, 5.2))) * 0.6)
        for other in FINGERS:  # the thumb and the moving finger may not pass through the rest
            if other == name:
                continue
            op, _ = finger(other, flex[other])
            samples = seg_samples(op, FINGERS[other][2])
            worst_t = max(0.0, *[r1 + r2 - 0.1 - np.linalg.norm(a - b)
                                 for a, r1 in seg_samples(tp, THUMB_R, 1) for b, r2 in samples])
            res.append(worst_t * 2)
        if fold:  # the thumb lies on top of the folded finger, not through it
            worst = max(0.0, *[r1 + r2 - 0.35 - np.linalg.norm(a - b)
                               for a, r1 in seg_samples(tp, THUMB_R, 1) for b, r2 in seg_samples(fp, radii)])
            res.append(worst * 3)
        res += list((x[:5] - (THUMB_REST if touch else THUMB_OVER)) * 0.004)
        res += list((x[5:] - bend0) * 0.006)
        return np.array(res)

    x = solve(residual, start, lo, hi)
    flex[name] = tuple(x[5:])
    fingers = {k: finger(k, flex[k]) for k in FINGERS}
    tp, tn = thumb(x[:5])
    fp, fn = fingers[name]
    if touch:
        a, b = pads(tp, tn, fp, fn)
        meet = (a + b) / 2
        gap = np.linalg.norm(a - b)
    else:
        meet = tp[3] - unit(tp[3] - tp[2]) * 0.7
        gap = np.linalg.norm(meet - ((fp[1] * 0.5 + fp[2] * 0.5) - fn[1] * (radii[1] + THUMB_R[3] * 0.8)))
    print("  thumb", np.round(x[:5]), name, np.round(x[5:]), "gap %.2f" % gap, "tip", np.round(fp[3], 1))
    return fingers, (tp, tn), meet


# ---------------------------------------------------------------- geometry to primitives

def build(fingers, th):
    """Rounded cones: (a, b, ra, rb, group, blend). Group 0 is the palm; each finger blends only with the palm."""
    prims = []

    def cone(a, b, ra, rb, group, k):
        prims.append((np.array(a, float), np.array(b, float), ra, rb, group, k))

    cone((0.1, -7.0, -0.2), (0.0, 0.6, -0.1), 3.0, 2.55, 0, 1.4)            # forearm
    cone((0.0, 0.6, -0.1), (0.0, 2.6, -0.1), 2.55, 2.5, 0, 1.4)              # wrist
    for name, (base, _, radii, _) in FINGERS.items():                         # palm bones
        b = np.array(base, float)
        cone((b[0] * 0.45, 2.2, -0.15), b - (0, 0.45, 0.1), 1.45, radii[0] * 1.02, 0, 1.0)
    cone((-2.2, 2.3, 0.25), (-3.0, 6.6, 0.05), 1.25, 0.8, 0, 1.0)             # heel on the little-finger side
    cone((-2.6, 7.6, -0.1), (2.0, 8.4, -0.1), 0.85, 0.9, 0, 0.9)              # pad under the knuckles
    tp, tn = th
    cone(THUMB_BASE - (0.3, 0.3, 0.0), tp[1], THUMB_R[0] * 1.08, THUMB_R[1] * 0.98, 0, 1.8)  # ball of the thumb
    cone(tp[1], (1.9, 7.2, -0.3), 0.75, 0.55, 0, 1.3)                         # web between thumb and index
    for g, name in enumerate(FINGERS, 1):
        pts, _ = fingers[name]
        radii = FINGERS[name][2]
        for i in range(3):
            cone(pts[i], pts[i + 1], radii[i], radii[i + 1], g, 0.3)
    for i in (1, 2):
        cone(tp[i], tp[i + 1], THUMB_R[i], THUMB_R[i + 1], 5, 0.3)
    return prims


def nails_and_creases(fingers, th):
    nails, creases = [], []
    for name, (pts, ns) in fingers.items():
        radii = FINGERS[name][2]
        d = unit(pts[3] - pts[2])
        n = unit(ns[2] - d * (ns[2] @ d))
        nails.append((pts[2] * 0.22 + pts[3] * 0.78, d, n, radii[3]))
        for i in range(3):
            axis = unit(unit(pts[i + 1] - pts[i]) + (unit(pts[i] - pts[i - 1]) if i else unit(pts[1] - pts[0])))
            where = pts[i] if i else pts[0] + unit(pts[1] - pts[0]) * 0.95
            creases.append((where, axis, ns[i], radii[i] * 1.5))
    tp, tn = th
    d = unit(tp[3] - tp[2])
    n = unit(tn[2] - d * (tn[2] @ d))
    nails.append((tp[2] * 0.22 + tp[3] * 0.78, d, n, THUMB_R[3] * 1.05))
    for i in (1, 2):
        axis = unit(unit(tp[i + 1] - tp[i]) + unit(tp[i] - tp[i - 1]))
        creases.append((tp[i], axis, tn[i], THUMB_R[i] * 1.45))
    return nails, creases


PALM_LINES = [  # heart, head and life line, and the wrist crease, drawn on the palm (x, y)
    [(-3.6, 6.7), (-2.0, 7.0), (-0.3, 7.3), (1.0, 7.8), (1.5, 8.3)],
    [(2.9, 7.2), (1.4, 6.6), (-0.4, 6.0), (-2.0, 5.2)],
    [(2.9, 7.1), (1.3, 6.0), (0.3, 4.4), (0.0, 2.9), (0.2, 1.8)],
    [(-2.0, 1.1), (-0.3, 0.8), (1.5, 1.1)],
]


def line_distance(p, line):
    best = np.full(len(p), 1e9)
    for a, b in zip(line, line[1:]):
        a, b = np.array(a), np.array(b)
        t = np.clip((p[:, :2] - a) @ (b - a) / ((b - a) @ (b - a)), 0, 1)
        best = np.minimum(best, np.linalg.norm(p[:, :2] - a - t[:, None] * (b - a), axis=1))
    return best


# ---------------------------------------------------------------- distance field and rendering

def round_cone(p, a, b, ra, rb):
    """Distance to a capsule with different end radii (Inigo Quilez's formula)."""
    ba = b - a
    l2 = ba @ ba
    pa = p - a
    if l2 < 1e-9:
        return np.sqrt(np.einsum("ij,ij->i", pa, pa)) - ra
    rr = ra - rb
    a2 = l2 - rr * rr
    il2 = 1.0 / l2
    y = pa @ ba
    z = y - l2
    q = pa * l2 - ba * y[:, None]
    x2 = np.einsum("ij,ij->i", q, q)
    y2 = y * y * l2
    z2 = z * z * l2
    k = np.sign(rr) * rr * rr * x2
    d = (np.sqrt(np.maximum(x2 * a2 * il2, 0)) + y * rr) * il2 - ra
    d = np.where(np.sign(z) * a2 * z2 > k, np.sqrt(x2 + z2) * il2 - rb, d)
    return np.where(np.sign(y) * a2 * y2 < k, np.sqrt(x2 + y2) * il2 - ra, d)


def smin(a, b, k):
    h = np.clip(0.5 + 0.5 * (b - a) / k, 0, 1)
    return b + (a - b) * h - k * h * (1 - h)


def field(p, prims, with_group=False):
    """Groups are 10 * hand + part (0 = palm, 1-4 fingers, 5 thumb); parts blend only with their own palm."""
    groups = {}
    for a, b, ra, rb, g, k in prims:
        d = round_cone(p, a, b, ra, rb)
        groups[g] = d if g not in groups else smin(groups[g], d, k)
    out = np.full(len(p), 1e3)
    gid = np.zeros(len(p), int)
    for g, d in groups.items():
        palm = groups.get(g - g % 10)
        if g % 10 and palm is not None:
            d = smin(palm, d, 0.75 if g % 10 == 5 else 0.5)
        if with_group:
            own = groups[g] + (0.0 if g % 10 else 0.02)
            d_cmp = np.where(own < 0.12, d - 0.001, d)
            gid = np.where(d_cmp < out, g, gid)
        out = np.minimum(out, d)
    return (out, gid) if with_group else out


def render(prims, nails, creases, view, size, palette, meet, lines=False, frame=None, hands=((np.eye(3), np.zeros(3)),), seams=False):
    """lines=True gives the line drawing only, as a coverage mask; frame=(centre u, centre v, width) fixes the framing."""
    ss = 2
    n = size * ss
    right, up, back = view  # camera axes in hand space
    # frame the hand: everything above the wrist, with the forearm running out of the picture
    pts = np.array([p for a, b, ra, rb, g, _ in prims for p in (a, b) if p[1] > -0.5])
    rad = np.array([r for a, b, ra, rb, g, _ in prims for p, r in ((a, ra), (b, rb)) if p[1] > -0.5])
    u, v = pts @ right, pts @ up
    lo_u, hi_u = (u - rad).min(), (u + rad).max()
    lo_v, hi_v = (v - rad).min(), (v + rad).max()
    span = max(hi_u - lo_u, hi_v - lo_v) * 1.07
    cu, cv = (lo_u + hi_u) / 2, (lo_v + hi_v) / 2
    if frame:
        cu, cv, span = frame
    px = span / n
    us = cu - span / 2 + (np.arange(n) + 0.5) * px
    vs = cv + span / 2 - (np.arange(n) + 0.5) * px

    depth = np.full((n, n), np.nan)
    normal = np.zeros((n, n, 3))
    shade_in = np.zeros((n, n, 3))  # ambient occlusion, shadow, ink line
    nail = np.zeros((n, n))
    group = np.full((n, n), -1)
    light = unit(right * -0.45 + up * 0.65 + back * 0.62)
    tile = 48
    boxes = [(min(a @ right - ra, b @ right - rb) - 1.0, max(a @ right + ra, b @ right + rb) + 1.0,
              min(a @ up - ra, b @ up - rb) - 1.0, max(a @ up + ra, b @ up + rb) + 1.0) for a, b, ra, rb, _, _ in prims]
    for ty in range(0, n, tile):
        for tx in range(0, n, tile):
            tu, tv = us[tx:tx + tile], vs[ty:ty + tile]
            local = [p for p, bx in zip(prims, boxes)
                     if bx[1] >= tu[0] and bx[0] <= tu[-1] and bx[3] >= tv[-1] and bx[2] <= tv[0]]
            if not local:
                continue
            gu, gv = np.meshgrid(tu, tv)
            origin = gu.ravel()[:, None] * right + gv.ravel()[:, None] * up + 30 * back
            t = np.zeros(len(origin))
            hit = np.zeros(len(origin), bool)
            active = np.arange(len(origin))
            for _ in range(160):
                d = field(origin[active] - t[active, None] * back, local)
                done = d < 0.004
                hit[active[done]] = True
                t[active[~done]] += d[~done] * 0.9
                active = active[~done & (t[active] < 60)]
                if not len(active):
                    break
            idx = np.flatnonzero(hit)
            if not len(idx):
                continue
            p = origin[idx] - t[idx, None] * back
            e = 0.01
            nr = np.stack([field(p + np.eye(3)[i] * e, local) - field(p - np.eye(3)[i] * e, local) for i in range(3)], 1)
            nr /= np.linalg.norm(nr, axis=1)[:, None] + 1e-12
            _, gid = field(p, local, True)
            ao = np.zeros(len(p))
            for i, h in enumerate(() if lines else (0.2, 0.5, 1.0, 1.6)):
                ao += np.maximum(h - field(p + nr * h, prims), 0) * (0.5 ** i)
            ao = np.clip(1 - ao * 0.75, 0, 1)
            sh = np.ones(len(p))
            s = np.full(len(p), 0.15)
            for _ in range(0 if lines else 24):
                d = field(p + nr * 0.05 + light * s[:, None], prims)
                sh = np.minimum(sh, np.clip(5 * d / s, 0, 1))
                s += np.clip(d, 0.12, 0.8)
            ink = np.zeros(len(p))
            for where, axis, pn, reach in creases:
                q = p - where
                along = q @ axis
                near = (np.linalg.norm(q - along[:, None] * axis, axis=1) < reach) & (nr @ pn > 0.35)
                ink = np.maximum(ink, near * np.clip(1 - np.abs(along) / 0.085, 0, 1))
            for h, (turned, moved) in enumerate(hands):  # palm lines, in each hand's own coordinates
                lp, ln = (p - moved) @ turned, nr @ turned
                palm_face = (ln[:, 2] > 0.2) & (lp[:, 2] > 0.0) & ((gid == 10 * h) | (gid == 10 * h + 5) & (lp[:, 1] < 4.5))
                for line in PALM_LINES:
                    ink = np.maximum(ink, palm_face * np.clip(1 - line_distance(lp, line) / 0.09, 0, 1) * 0.75)
            nl = np.zeros(len(p))
            for c, d, pn, r in nails:
                q = p - c
                a, side = q @ d, q @ np.cross(d, pn)
                m = np.sqrt((a / (r * (1.05 if lines else 1.3))) ** 2 + (side / (r * (0.55 if lines else 0.68))) ** 2)
                inside = (q @ pn < -r * 0.3) & (np.linalg.norm(q, axis=1) < r * 1.9) & (nr @ pn < -0.2)
                nl = np.maximum(nl, inside * (m < 1))
                ink = np.maximum(ink, inside * np.clip(1 - np.abs(m - 1) / 0.11, 0, 1) * 0.7)
            yy, xx = np.unravel_index(idx, (len(tv), len(tu)))
            depth[ty + yy, tx + xx] = t[idx]
            normal[ty + yy, tx + xx] = nr
            shade_in[ty + yy, tx + xx] = np.stack((ao, sh, ink), 1)
            nail[ty + yy, tx + xx] = nl
            group[ty + yy, tx + xx] = gid

    solid = ~np.isnan(depth)
    diffuse = np.clip(normal @ light, 0, 1)
    ao, sh, ink = shade_in[..., 0], shade_in[..., 1], shade_in[..., 2]
    tone = (0.30 + 0.20 * np.clip(normal @ up * 0.5 + 0.5, 0, 1) + 0.62 * diffuse * (0.45 + 0.55 * sh)) * (0.45 + 0.55 * ao)
    tone = np.clip(tone, 0, 1)
    dark, mid, lit, line = (np.array(c, float) for c in palette)
    colour = np.where(tone[..., None] < 0.55, dark + (mid - dark) * (tone / 0.55)[..., None],
                      mid + (lit - mid) * ((tone - 0.55) / 0.45)[..., None])
    colour += (nail * 0.45)[..., None] * (lit - colour)

    # outline: the silhouette, and wherever one part passes in front of another
    z = np.where(solid, depth, 1e3)
    edge = np.zeros((n, n), bool)
    for dy, dx in ((0, 1), (1, 0), (1, 1), (1, -1)):
        other = np.roll(z, (dy, dx), (0, 1))
        jump = np.abs(z - other)
        edge |= (jump > 0.45) & (solid | np.roll(solid, (dy, dx), (0, 1)))
    if seams:  # also a line wherever the two hands meet
        for dy, dx in ((0, 1), (1, 0)):
            other = np.roll(group, (dy, dx), (0, 1))
            apart = (group != other) & (group >= 0) & (other >= 0)
            edge |= apart & (group // 10 != other // 10)
    edge[:3], edge[-3:], edge[:, :3], edge[:, -3:] = False, False, False, False
    grown = edge.copy()
    for _ in range((3 if seams else 2) if lines else max(1, round(n / 650))):
        grown |= np.roll(grown, 1, 0) | np.roll(grown, -1, 0) | np.roll(grown, 1, 1) | np.roll(grown, -1, 1)
    stroke = np.maximum(grown * 1.0, ink * 0.8)
    colour = colour + stroke[..., None] * (line - colour)
    alpha = (solid | grown).astype(float)
    alpha *= np.clip((n - 1 - np.arange(n)) / (n * 0.09), 0, 1)[:, None]  # the forearm fades out at the bottom
    if lines:
        cover = stroke * np.clip((n - 1 - np.arange(n)) / (n * 0.09), 0, 1)[:, None]
        cover = cover.reshape(size, ss, size, ss).mean((1, 3))
        return Image.fromarray(np.clip(cover * 255 * 1.15, 0, 255).astype(np.uint8), "L")

    rgba = np.dstack((colour, alpha * 255))
    rgba[..., :3] *= alpha[..., None]
    small = rgba.reshape(size, ss, size, ss, 4).mean((1, 3))
    small[..., :3] /= np.maximum(small[..., 3:4] / 255, 1e-6)
    touch = ((meet @ right - cu) / span + 0.5, 0.5 - (meet @ up - cv) / span)
    return Image.fromarray(np.clip(small, 0, 255).astype(np.uint8), "RGBA"), touch


def camera(yaw, pitch, roll):
    """yaw > 0 looks from the thumb side, pitch > 0 from the fingertips' side, roll > 0 leans the hand to the right."""
    m = rot((0, 1, 0), yaw) @ rot((1, 0, 0), -pitch) @ rot((0, 0, 1), roll)
    return m[:, 0], m[:, 1], m[:, 2]


# Palettes: shadow, middle, highlight, outline. Light theme deep teal lines; dark theme light teal.
PALETTES = {
    "drawable-nodpi": (768, ((20, 98, 90), (116, 190, 178), (222, 246, 241), (0, 72, 65))),
    "drawable-night-nodpi": (512, ((8, 62, 57), (58, 140, 128), (178, 234, 222), (158, 242, 228))),
}

MUDRAS = {
    "gyan": dict(touch="index", view=(65, 22, 42)),
    "vayu": dict(fold="index", view=(-28, 4, 16)),
    "shunya": dict(fold="middle", view=(-28, 4, 16)),
    "prithvi": dict(touch="ring", view=(55, 24, 40)),
    "varun": dict(touch="little", view=(60, 24, 42)),
}


def main():
    out = Path(sys.argv[1])
    for mid in sys.argv[2:] or MUDRAS:
        spec = MUDRAS[mid]
        print(mid)
        fingers, th, meet = pose(spec)
        prims = build(fingers, th)
        nails, creases = nails_and_creases(fingers, th)
        for folder, (size, palette) in PALETTES.items():
            img, touch = render(prims, nails, creases, camera(*spec["view"]), size, palette, meet)
            (out / folder).mkdir(parents=True, exist_ok=True)
            img.save(out / folder / f"mudra_{mid}.webp", quality=90, method=6)
        print("  touch %.2ff to %.2ff" % touch)


if __name__ == "__main__":
    main()
