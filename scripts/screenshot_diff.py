"""Compare two folders of screenshots and prepare the pictures for the PR comment.

Usage: python scripts/screenshot_diff.py <before_dir> <after_dir> <out_dir>

Writes into <out_dir>:
  <name>_compare.png  before | after | difference (changed pixels in red), for changed screens
  <name>_new.png      the picture itself, for screens that did not exist on the base branch
  manifest.json       [{"name": ..., "status": "changed"|"new"|"removed"|"unchanged", "pixels": ...}]

Uses exact pixel comparison: the screenshot tests draw from fixed sample data, and the base and
the PR are drawn in the same CI run, so unchanged screens are pixel-identical.
"""
import json
import sys
from pathlib import Path

from PIL import Image, ImageChops

GAP = 24


def composite(before: Image.Image, after: Image.Image) -> tuple[Image.Image, int]:
    w, h = max(before.width, after.width), max(before.height, after.height)
    b = Image.new("RGB", (w, h), "white"); b.paste(before, (0, 0))
    a = Image.new("RGB", (w, h), "white"); a.paste(after, (0, 0))
    # Threshold each colour channel separately: a change of 1 in one channel still counts.
    r, g, bl = (ch.point(lambda v: 255 if v else 0) for ch in ImageChops.difference(b, a).split())
    mask = ImageChops.lighter(ImageChops.lighter(r, g), bl)
    changed = sum(1 for v in mask.getdata() if v)
    if before.size != after.size:
        # A size change is a change even if the added or removed area happens to be white.
        changed = max(changed, 1)
    faded = Image.blend(a, Image.new("RGB", (w, h), "white"), 0.7)
    diff = Image.composite(Image.new("RGB", (w, h), (220, 38, 38)), faded, mask)
    out = Image.new("RGB", (w * 3 + GAP * 2, h), (230, 230, 230))
    for i, img in enumerate((b, a, diff)):
        out.paste(img, (i * (w + GAP), 0))
    return out, changed


def main(before_dir: str, after_dir: str, out_dir: str) -> None:
    before, after, out = Path(before_dir), Path(after_dir), Path(out_dir)
    out.mkdir(parents=True, exist_ok=True)
    b_names = {p.name for p in before.glob("*.png")} if before.is_dir() else set()
    a_names = {p.name for p in after.glob("*.png")}
    manifest = []
    for name in sorted(b_names | a_names):
        stem = name[:-4]
        if name not in b_names:
            Image.open(after / name).convert("RGB").save(out / f"{stem}_new.png", optimize=True)
            manifest.append({"name": stem, "status": "new"})
        elif name not in a_names:
            manifest.append({"name": stem, "status": "removed"})
        else:
            img, changed = composite(Image.open(before / name).convert("RGB"), Image.open(after / name).convert("RGB"))
            if changed:
                img.save(out / f"{stem}_compare.png", optimize=True)
                manifest.append({"name": stem, "status": "changed", "pixels": changed})
            else:
                manifest.append({"name": stem, "status": "unchanged"})
    (out / "manifest.json").write_text(json.dumps(manifest, indent=1))
    counts = {s: sum(1 for m in manifest if m["status"] == s) for s in ("changed", "new", "removed", "unchanged")}
    print(counts)


if __name__ == "__main__":
    main(*sys.argv[1:4])
