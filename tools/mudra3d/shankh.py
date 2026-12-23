"""Shankh mudra: two 3D hands close into the shape of the app's drawing, which then takes their place.

    python tools/mudra3d/shankh.py OUTDIR

The hands are fitted to points read off the app's picture, so that the fade does not jump. That picture shows the
wrapping hand on the left of the screen, so the 3D scene (wrapping hand on the right) is mirrored to match it.
"""
import sys
from multiprocessing import Pool
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

import render as r

LEFT = r.rot((0, 1, 0), 90) @ np.diag((-1.0, 1, 1))  # the second hand is mirrored, palm towards +x, fingers up
RIGHT0 = np.array(((0.0, -1, 0), (1, 0, 0), (0, 0, 1)))  # fingers towards -x, thumb up, palm to the viewer
NAMES = list(r.FINGERS)
YAW, PITCH = 6.0, 6.0

# x = wrapping hand turn (3), place (3), thumb (5), fingers (4 x 3); held hand thumb (5), fingers (3); picture roll
START = np.array([0, 0, -50,  8.0, 5, -0.5,  20, 30, 0, 20, 20,  *[65, 85, 40] * 4,  15, 25, 0, 10, 10,  18, 22, 15,  25], float)
LO = np.array([-60, -60, -95,  0, -3, -6,  *r.THUMB_LO,  *[20, 30, 10] * 4,  -30, 0, -70, 0, 0,  0, 0, 0,  5], float)
HI = np.array([60, 60, 10,  16, 14, 6,  *r.THUMB_HI,  *[92, 108, 75] * 4,  60, 55, 70, 60, 60,  60, 60, 45,  45], float)
# points read off drawable-nodpi/mudra_shankh.webp (768 px), already mirrored: where each part should land
PEAK = (363, 108)
HELD_WRIST, HELD_ARM = (215, 450), (160, 640)
WRAP_WRIST, WRAP_ARM = (530, 475), (522, 665)
WRAP_SIDE, HELD_SIDE = (600, 385), (235, 320)  # the widest points on either side
TIPS = {"index": (328, 352), "middle": (312, 425), "ring": (354, 462)}

SIZE, MS, CLOSE, FADE = 512, 80, 24, 12
RES = Path(__file__).resolve().parents[2] / "app/src/main/res"
THEMES = (("light", "drawable-nodpi", (245, 250, 248), (25, 30, 29)),
          ("dark", "drawable-night-nodpi", (16, 20, 20), (225, 232, 230)))


def parts(x):
    turn = r.rot((0, 0, 1), x[2]) @ r.rot((0, 1, 0), x[1]) @ r.rot((1, 0, 0), x[0]) @ RIGHT0
    wrap = (turn, x[3:6], {n: r.finger(n, x[11 + 3 * i:14 + 3 * i]) for i, n in enumerate(NAMES)}, r.thumb(x[6:11]))
    held = (LEFT, np.zeros(3), {n: r.finger(n, x[28:31] * s) for n, s in zip(NAMES, (1.0, 1.0, 1.05, 1.1))},
            r.thumb(x[23:28]))
    return held, wrap


def at(hand, p):
    return hand[0] @ p + hand[1]


def balls(hand):
    """Spheres that fill a hand, to keep the two hands out of each other."""
    out = []
    for n, (pts, _) in hand[2].items():
        out += r.seg_samples(pts, r.FINGERS[n][2])
        b = np.array(r.FINGERS[n][0], float)
        out += r.seg_samples([np.array((b[0] * 0.45, 2.2, -0.15)), b - (0, 0.5, 0.1)], (1.3, 0.95))
    out += r.seg_samples(hand[3][0], r.THUMB_R)
    return np.array([at(hand, p) for p, _ in out]), np.array([rad for _, rad in out])


def tip(hand, name):
    pts, normals = hand[2][name]
    return at(hand, pts[3] - r.unit(pts[3] - pts[2]) * 0.3 + normals[2] * r.FINGERS[name][2][3] * 0.8)


def peak(held, wrap):
    """The two points that must meet: the wrapping hand's thumb tip and the held hand's middle fingertip."""
    pts, normals = wrap[3]
    a = at(wrap, pts[3] - r.unit(pts[3] - pts[2]) * 0.3 + normals[2] * r.THUMB_R[3] * 0.8)
    return a, tip(held, "middle")


def framing(x):
    """Scale and shift that lay the posed hands best over the drawing: picture = scale * (u, -v) + shift."""
    held, wrap = parts(x)
    right, up, _ = r.camera(YAW, PITCH, x[31])
    a, b = peak(held, wrap)
    pairs = [((a + b) / 2, PEAK, 2.0),
             (at(held, np.array((0.0, 1, 0))), HELD_WRIST, 0.8), (at(held, np.array((0.0, -6, 0))), HELD_ARM, 0.8),
             (at(wrap, np.array((0.0, 1, 0))), WRAP_WRIST, 0.8), (at(wrap, np.array((0.0, -6, 0))), WRAP_ARM, 0.8)]
    pairs += [(tip(wrap, n), k, 0.7) for n, k in TIPS.items()]
    pairs += [(at(wrap, wrap[3][0][1]), WRAP_SIDE, 1.2), (at(held, held[2]["index"][0][0]), HELD_SIDE, 1.2)]
    q = np.array([(p @ right, -(p @ up)) for p, _, _ in pairs])
    k = np.array([k for _, k, _ in pairs], float)
    w = np.array([w for _, _, w in pairs])[:, None]
    qm, km = (q * w).sum(0) / w.sum(), (k * w).sum(0) / w.sum()
    scale = (w * (q - qm) * (k - km)).sum() / (w * (q - qm) ** 2).sum()
    shift = km - scale * qm
    return scale, shift, ((scale * q + shift - k) * w).ravel(), (held, wrap)


def residual(x):
    _, _, off, (held, wrap) = framing(x)
    a, b = peak(held, wrap)
    res = list(off / 45) + list((a - b) * 1.5)
    axis = [at(held, p) for p in held[3][0]]  # the held thumb, which the other fingers go round
    for n, (pts, _) in wrap[2].items():
        point = at(wrap, (pts[2] + pts[3]) / 2)
        best = 1e9
        for i in (1, 2):
            s, e = axis[i], axis[i + 1]
            t = np.clip((point - s) @ (e - s) / ((e - s) @ (e - s)), 0, 1)
            best = min(best, np.linalg.norm(point - s - t * (e - s)) - (r.FINGERS[n][2][2] + r.THUMB_R[i] - 0.2))
        res.append(best * 0.25)
    (lp, lr), (rp, rr) = balls(held), balls(wrap)
    over = np.maximum(lr[:, None] + rr[None, :] - 0.15 - np.linalg.norm(lp[:, None] - rp[None, :], axis=2), 0)
    res += list(np.sort(over.ravel())[-30:] * 1.2)
    res += list((x - START) * np.where(np.arange(len(x)) < 6, 0.008, 0.005))
    return np.array(res)


def solve(tries=10):
    rng = np.random.default_rng(5)
    best, cost = None, np.inf
    for attempt in range(tries):
        x = np.clip(START + (rng.standard_normal(len(START)) * (HI - LO) * 0.18 if attempt else 0), LO, HI)
        lam, res = 1.0, residual(x)
        for _ in range(60):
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
        print("  try %d cost %.1f" % (attempt, res @ res), flush=True)
        if res @ res < cost:
            best, cost = x, res @ res
    return best


def ease(v):
    v = np.clip(v, 0, 1)
    return v * v * (3 - 2 * v)


def draw(job):
    """The hands at time t (0 open and apart, 1 closed) as a line mask laid over the drawing's framing."""
    x, t = job
    scale, shift, _, _ = framing(x)
    come, close = ease(t / 0.75), ease((t - 0.3) / 0.7)
    y = x.copy()
    for i in range(4):
        y[11 + 3 * i:14 + 3 * i] = (1 - close) * np.array((8.0, 12, 8)) + close * x[11 + 3 * i:14 + 3 * i]
    y[6:11] = (1 - close) * np.array((45.0, 20, 0, 8, 8)) + close * x[6:11]
    y[28:31] = (1 - close) * np.array((14.0, 22, 14)) + close * x[28:31]
    right, up, back = r.camera(YAW, PITCH, x[31])
    apart = (1 - come) * (right * 2.6 + back * 1.0)  # each hand starts this far out to its own side
    y[3:6] = x[3:6] + apart
    prims, nails = [], []
    for h, hand in enumerate(parts(y)):
        cones = r.build(hand[2], hand[3])
        cones[0] = (np.array((0.2, -15.0, -0.3)), *cones[0][1:])  # a long forearm that runs out of the picture
        if h == 0:
            hand = (hand[0], hand[1] - apart, hand[2], hand[3])
        prims += [(at(hand, a), at(hand, b), ra, rb, 10 * h + g, k) for a, b, ra, rb, g, k in cones]
        nails += [(at(hand, c), hand[0] @ d, hand[0] @ n, rad) for c, d, n, rad in r.nails_and_creases(hand[2], hand[3])[0]]
    frame = ((384 - shift[0]) / scale, (shift[1] - 384) / scale, 768 / scale)
    mask = r.render(prims, nails, [], (right, up, back), SIZE, r.PALETTES["drawable-nodpi"][1], np.zeros(3),
                    lines=True, frame=frame, hands=(), seams=True)
    m = np.array(mask, float)[:, ::-1]  # mirrored to match the drawing
    m *= np.clip((0.91 * SIZE - np.arange(SIZE)) / (0.08 * SIZE), 0, 1)[:, None]  # arms end where the drawing's do
    return Image.fromarray(m.astype(np.uint8), "L")


def box(mask):
    return np.array(mask.point(lambda v: 255 if v > 90 else 0).getbbox(), float)


def fitted(masks, closed):
    """Stretches every frame alike so that the closed hands fill the same rectangle as the drawing."""
    art = Image.open(RES / "drawable-nodpi/mudra_shankh.webp").convert("RGBA").resize((SIZE, SIZE), Image.LANCZOS)
    (a0, b0, a1, b1), (m0, n0, m1, n1) = box(art.getchannel("A")), box(closed)
    sx, sy = (m1 - m0) / (a1 - a0), (n1 - n0) / (b1 - b0)
    # PIL wants the way back: for each new pixel, where it came from
    back = (sx, 0, m0 - a0 * sx, 0, sy, n0 - b0 * sy)
    print("  stretch across %.2f, down %.2f" % (1 / sx, 1 / sy))
    return [m.transform(m.size, Image.AFFINE, back, Image.BICUBIC) for m in masks]


def main():
    out = Path(sys.argv[1])
    out.mkdir(parents=True, exist_ok=True)
    x = solve()
    steps = [round(i / CLOSE, 4) for i in range(CLOSE + 1)]
    with Pool() as pool:
        masks = pool.map(draw, [(x, t) for t in steps])
    masks = fitted(masks, masks[CLOSE])

    # each frame: (step of the movement, share of the drawing, how long)
    timeline = ([(0, 0.0, 800)] + [(i, 0.0, MS) for i in range(1, CLOSE + 1)]
                + [(CLOSE, round(float(ease(i / FADE)), 3), MS) for i in range(1, FADE)]
                + [(CLOSE, 1.0, 3000)]
                + [(i, round(float((i - CLOSE * 0.6) / (CLOSE * 0.4)), 3), 60) for i in range(CLOSE - 1, int(CLOSE * 0.6), -2)]
                + [(i, 0.0, 60) for i in range(int(CLOSE * 0.6), 0, -2)])
    times = [ms for *_, ms in timeline]
    rows, strips = {}, []
    for theme, folder, bg, text in THEMES:
        art = Image.open(RES / folder / "mudra_shankh.webp").convert("RGBA").resize((SIZE, SIZE), Image.LANCZOS)
        a = np.array(art)
        line = tuple(int(v) for v in np.median(a[a[..., 3] > 180][:, :3], axis=0))
        frames = []
        for step, share, _ in timeline:
            hands = Image.new("RGBA", (SIZE, SIZE), line + (0,))
            hands.putalpha(masks[step].point(lambda v, s=share: int(v * (1 - s) ** 2)))
            top = art.copy()
            top.putalpha(art.getchannel("A").point(lambda v, s=share: int(v * s ** 2)))
            hands.alpha_composite(top)
            frames.append(art if share == 1.0 else hands)  # the held picture is the app's own, untouched
        frames[0].save(out / f"shankh_{theme}.webp", save_all=True, append_images=frames[1:], duration=times, loop=0,
                       quality=90, method=4)
        row = []
        for f in frames:
            cell = Image.new("RGBA", (SIZE * 2, SIZE + 50), bg + (255,))
            cell.alpha_composite(art, (0, 50))
            cell.alpha_composite(f, (SIZE, 50))
            d = ImageDraw.Draw(cell)
            font = ImageFont.truetype("C:/Windows/Fonts/segoeuib.ttf", 28)
            d.text((SIZE / 2, 28), "Now", text, font, "mm")
            d.text((SIZE * 1.5, 28), "New: moving", text, font, "mm")
            row.append(cell)
        rows[theme] = row
        picks = [0, CLOSE // 3, 2 * CLOSE // 3, CLOSE, CLOSE + FADE // 2, CLOSE + FADE]
        strip = Image.new("RGB", (SIZE * len(picks), SIZE), bg)
        for i, p in enumerate(picks):
            strip.paste(frames[p], (i * SIZE, 0), frames[p])
        strips.append(strip)
    sheets = []
    for a, b in zip(rows["light"], rows["dark"]):
        s = Image.new("RGB", (a.width, a.height * 2))
        s.paste(a, (0, 0))
        s.paste(b, (0, a.height))
        sheets.append(s)
    sheets[0].save(out / "shankh_preview.gif", save_all=True, append_images=sheets[1:], duration=times, loop=0)
    both = Image.new("RGB", (strips[0].width, SIZE * 2))
    both.paste(strips[0], (0, 0))
    both.paste(strips[1], (0, SIZE))
    both.save(out / "shankh_strip.png")
    last = Image.new("RGBA", (SIZE * 2, SIZE), (255, 255, 255, 255))  # the closed 3D hands, and laid over the drawing
    art = Image.open(RES / "drawable-nodpi/mudra_shankh.webp").convert("RGBA").resize((SIZE, SIZE), Image.LANCZOS)
    last.paste((200, 30, 30), (0, 0, SIZE, SIZE), masks[CLOSE])
    last.alpha_composite(art, (SIZE, 0))
    last.paste((200, 30, 30), (SIZE, 0, SIZE * 2, SIZE), masks[CLOSE])
    last.save(out / "shankh_fit.png")


if __name__ == "__main__":
    main()
