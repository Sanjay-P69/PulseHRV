"""The line drawing in motion: an open hand bends into the mudra, turns a little each way, and opens again.

    python tools/mudra3d/animate.py OUTDIR [id]

Writes <id>_light.webp and <id>_dark.webp (the animation alone) and <id>_preview.gif (next to today's picture).
"""
import sys
from multiprocessing import Pool
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

import render as r
import shankh

SIZE = 440
MS = 80                                    # one frame
CLOSE, TURN, TURN_DEG = 24, 48, 25.0
OPEN_SWING = 32.0                          # the open hand is seen more from the palm side
OPEN_THUMB = np.array((48.0, 16, 0, 6, 6))
VIEWS = {"gyan": (65, 22, 54)}             # leaning like the current drawing
RES = Path(__file__).resolve().parents[2] / "app/src/main/res"
THEMES = (("light", "drawable-nodpi", (0, 121, 107), (245, 250, 248), (25, 30, 29)),
          ("dark", "drawable-night-nodpi", (142, 240, 226), (16, 20, 20), (225, 232, 230)))


def ease(t):
    return t * t * (3 - 2 * t)


def joints(p):
    """Finger bends and thumb angles of the solved pose, read back through pose()."""
    seen = {}
    real_finger, real_thumb = r.finger, r.thumb

    def finger(name, flex, spread=None):
        seen[name] = np.array(flex if spread is None else (*flex, spread), float)
        return real_finger(name, flex, spread)

    def thumb(x):
        seen["thumb"] = np.array(x, float)
        return real_thumb(x)

    r.finger, r.thumb = finger, thumb
    try:
        r.pose(p)
    finally:
        r.finger, r.thumb = real_finger, real_thumb
    return seen


def hand(solved, t):
    fingers = {}
    for k in r.FINGERS:
        bent = solved[k]
        spread = (1 - t) * r.FINGERS[k][3] + t * bent[3] if len(bent) == 4 else None
        fingers[k] = r.finger(k, (1 - t) * np.array((2.0, 3, 2)) + t * bent[:3], spread)
    return fingers, r.thumb((1 - t) * OPEN_THUMB + t * solved["thumb"])


def scene(mid, solved, t):
    """Cones, nails, creases, each hand's placing, the points to keep in the picture, and the point turned about."""
    if mid == "shankh":
        return (*shankh.scene(solved, t), shankh.PIVOT)
    fingers, th = hand(solved, t)
    prims = r.build(fingers, th)
    nails, creases = r.nails_and_creases(fingers, th)
    shown = [(p, rad) for a, b, ra, rb, _, _ in prims for p, rad in ((a, ra), (b, rb)) if p[1] > -0.5]
    return prims, nails, creases, ((np.eye(3), np.zeros(3)),), shown, np.array((0.0, 6.0, 1.0))


def camera(mid, view, t, yaw):
    swing = 0.0 if mid == "shankh" else r.MUDRAS[mid].get("swing", OPEN_SWING)
    return r.camera(view[0] + yaw - swing * (1 - t), view[1], view[2])


def bounds(job):
    """How far a frame reaches, measured from the middle of the palm."""
    mid, solved, view, t, yaw = job
    right, up, _ = camera(mid, view, t, yaw)
    *_, shown, pivot = scene(mid, solved, t)
    out = []
    for p, rad in shown:
        u, v = (p - pivot) @ right, (p - pivot) @ up
        out.append((u - rad, u + rad, v - rad, v + rad))
    out = np.array(out)
    return out[:, 0].min(), out[:, 1].max(), out[:, 2].min(), out[:, 3].max()


def draw(job):
    mid, solved, view, t, yaw, box = job
    cam = camera(mid, view, t, yaw)
    du, dv, span = box
    prims, nails, creases, hands, _, pivot = scene(mid, solved, t)
    mask = r.render(prims, nails, creases, cam, SIZE, r.PALETTES["drawable-nodpi"][1], pivot, lines=True,
                    frame=(pivot @ cam[0] + du, pivot @ cam[1] + dv, span), hands=hands)
    # a mirrored picture is the other hand, for drawings that show a left hand
    return mask.transpose(Image.FLIP_LEFT_RIGHT) if r.MUDRAS.get(mid, {}).get("mirror") else mask


def font(size):
    return ImageFont.truetype("C:/Windows/Fonts/segoeuib.ttf", size)


def main():
    out = Path(sys.argv[1])
    mid = sys.argv[2] if len(sys.argv) > 2 else "gyan"
    out.mkdir(parents=True, exist_ok=True)
    if mid == "shankh":
        view, solved = shankh.VIEW, shankh.solve()
    else:
        view, solved = VIEWS.get(mid, r.MUDRAS[mid]["view"]), joints(r.MUDRAS[mid])
    turn_deg = 18.0 if mid == "shankh" else TURN_DEG

    closing = [(round(float(ease(i / CLOSE)), 4), 0.0) for i in range(CLOSE + 1)]
    turning = [(1.0, round(float(turn_deg * np.sin(2 * np.pi * i / TURN)), 2)) for i in range(TURN + 1)]
    # (pose, how long it stays): open, close, hold, turn, hold, open again
    timeline = ([(closing[0], 800)] + [(k, MS) for k in closing[1:]] + [(closing[-1], 700)]
                + [(k, MS) for k in turning[1:]] + [(closing[-1], 900)] + [(k, 50) for k in closing[-2:0:-2]])
    keys = list(dict.fromkeys(k for k, _ in timeline))
    with Pool() as pool:
        b = np.array(pool.map(bounds, [(mid, solved, view, *k) for k in keys]))
        lo_u, hi_u, lo_v, hi_v = b[:, 0].min(), b[:, 1].max(), b[:, 2].min(), b[:, 3].max()
        box = ((lo_u + hi_u) / 2, (lo_v + hi_v) / 2, max(hi_u - lo_u, hi_v - lo_v) * 1.06)
        masks = dict(zip(keys, pool.map(draw, [(mid, solved, view, *k, box) for k in keys])))

    times = [ms for _, ms in timeline]
    cells = {}
    for theme, folder, line, bg, text in THEMES:
        frames = []
        for k, _ in timeline:
            im = Image.new("RGBA", (SIZE, SIZE), line + (0,))
            im.putalpha(masks[k])
            frames.append(im)
        frames[0].save(out / f"{mid}_{theme}.webp", save_all=True, append_images=frames[1:], duration=times, loop=0,
                       quality=85, method=4)
        now = Image.open(RES / folder / f"mudra_{mid}.webp").convert("RGBA").resize((SIZE, SIZE), Image.LANCZOS)
        row = []
        for f in frames:
            cell = Image.new("RGBA", (SIZE * 2, SIZE + 50), bg + (255,))
            cell.alpha_composite(now, (0, 50))
            cell.alpha_composite(f, (SIZE, 50))
            d = ImageDraw.Draw(cell)
            d.text((SIZE / 2, 28), "Now", text, font(26), "mm")
            d.text((SIZE * 1.5, 28), "New: moving", text, font(26), "mm")
            row.append(cell)
        cells[theme] = row

    sheets = []
    for a, b in zip(cells["light"], cells["dark"]):
        s = Image.new("RGB", (a.width, a.height * 2))
        s.paste(a, (0, 0))
        s.paste(b, (0, a.height))
        sheets.append(s)
    sheets[0].save(out / f"{mid}_preview.gif", save_all=True, append_images=sheets[1:], duration=times, loop=0)
    # a still strip of key moments, to check the frames
    pick = [closing[0], closing[CLOSE // 2], closing[-1], turning[TURN // 4], turning[3 * TURN // 4]]
    strip = Image.new("RGB", (SIZE * len(pick), SIZE), (255, 255, 255))
    for i, k in enumerate(pick):
        strip.paste((0, 121, 107), (i * SIZE, 0, (i + 1) * SIZE, SIZE), masks[k])
    strip.save(out / f"{mid}_strip.png")
    print(len(keys), "drawings,", len(timeline), "frames,", sum(times) / 1000, "s")


if __name__ == "__main__":
    main()
