"""Checks the finished pictures in export/. Run it inside Blender, see README.md.

Every picture is there, has its size, weighs 120 kB at most and has clear corners. And wherever the app writes, white
letters have a contrast of 4.5 to 1 or more on it, the fainter ones too.
"""
import os
import sys

import numpy as np
import OpenImageIO as oiio

HERE = os.path.dirname(os.path.abspath(__file__))
EXPORT = os.path.join(HERE, "export", "drawable-nodpi")
BANKS = "gcash", "gotyme", "maribank", "maya", "unionbank"
FAINT = 0.88            # the faintest white the app writes with on a card

# The places of the letters, as left, top, right, bottom. The app keeps them 16 dp or more away from the edge.
PLACES = {
    "card": (1320, 832, [(56, 36, 1264, 176), (56, 640, 1264, 790)]),
    "card_tall": (1320, 1040, [(56, 36, 1264, 176), (56, 176, 640, 250), (56, 670, 1264, 1000)]),
    "page": (1320, 555, [(56, 50, 822, 510)]),
    "page_tall": (1320, 888, [(56, 50, 822, 840)]),
    "purse": (1320, 1040, [(0, 0, 1320, 1040)]),
    "id": (1320, 1700, [(64, 60, 1100, 190), (510, 200, 1270, 690), (50, 700, 1270, 1690)]),
}


def light(c):
    c = np.where(c <= 0.04045, c / 12.92, ((c + 0.055) / 1.055) ** 2.4)
    return c @ np.array([0.2126, 0.7152, 0.0722])


def contrast(area):
    """Of the worst spot as large as the line of a letter, so that one pixel of noise is not one."""
    h, w = area.shape[0] // 6 * 6, area.shape[1] // 6 * 6
    spots = area[:h, :w].reshape(h // 6, 6, w // 6, 6, 3).mean((1, 3))
    ink = FAINT + (1 - FAINT) * spots
    return ((light(ink) + 0.05) / (light(spots) + 0.05)).min()


bad = 0
for name, kind in [("%s_%s%s" % (k.split("_")[0], b, k[len(k.split("_")[0]):]), k)
                   for b in BANKS for k in PLACES if k != "id"] + [("id_gama", "id")]:
    path = os.path.join(EXPORT, name + ".webp")
    picture = oiio.ImageInput.open(path) if os.path.exists(path) else None
    if not picture:
        print("MISSING", name)
        bad += 1
        continue
    a = picture.read_image("float").reshape(picture.spec().height, picture.spec().width, -1)
    w, h, places = PLACES[kind]
    worst = min(contrast(a[y0:y1, x0:x1, :3]) for x0, y0, x1, y1 in places)
    size = os.path.getsize(path)
    round_ = kind != "purse"
    corners = [a[y, x, 3] if a.shape[2] > 3 else 1.0 for y in (0, -1) for x in (0, -1)]
    wrong = [text for text, is_ in (
        ("size %dx%d" % (a.shape[1], a.shape[0]), a.shape[:2] != (h, w)),
        ("corners", round_ and max(corners) > 0.01),
        ("weight", size > 120_000),
        ("contrast", worst < 4.5),
    ) if is_]
    bad += bool(wrong)
    print("%-5s %-22s %4d kB  contrast %.1f  %s" % ("BAD" if wrong else "ok", name, size // 1000, worst, ", ".join(wrong)))
print("ALL GOOD" if not bad else "%d TO FIX" % bad)
sys.exit(1 if bad else 0)
