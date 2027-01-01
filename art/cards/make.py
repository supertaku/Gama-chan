"""Makes the pictures of the cards. Run it inside Blender, see README.md.

preview OUT.png bank[:kind] ...   quick, side by side
render [bank[:kind] ...]          the finished files in export/drawable-nodpi/, all of them with no names
parts [OUT.png]                   the rim and the stitch, which every purse shares
things [OUT.png]                  leather without a colour, the rim and clasp of the safe to spend card, and the coin
"""
import os
import sys
import time

sys.dont_write_bytecode = True
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import numpy as np
import OpenImageIO as oiio

import banks
import draw
import gama
import leather
import studio
import things
from draw import S

# The app takes its pictures straight from there, so the folder has the name that Android wants.
WORK, EXPORT = os.path.join(HERE, "work"), os.path.join(HERE, "export", "drawable-nodpi")
os.makedirs(WORK, exist_ok=True)
os.makedirs(EXPORT, exist_ok=True)

# name: kind, width, height, round corners, whether it runs on for large letters
SIZES = {
    "card": ("card", 1320, 832, 64, False),
    "card_tall": ("card", 1320, 1040, 64, True),
    "page": ("page", 1320, 555, 78, False),
    "page_tall": ("page", 1320, 888, 78, True),
    "purse": ("purse", 1320, 1040, 0, True),
    "id": ("id", 1320, 1700, 78, True),
}
DESIGNS = {**banks.DESIGNS, "gama": gama.gama}


def picture(bank, name, samples=24, part=1):
    """One finished picture, as colours for the screen from 0 to 1, clear outside of the card."""
    kind, w, h, corner, tall = SIZES[name]
    s = DESIGNS[bank](kind, w, h, tall)
    s.p = s.whole                # a design may have moved it
    if corner:
        edge = draw.box(s.p, 0, 0, w, h, corner)
        draw.rim(s, corner, banks.SECOND.get(bank, gama.SILVER), h * 0.55)
    else:
        leather.grain(s)
    lit = studio.render(s, sheen=1.0 if corner else 0.6, samples=samples, part=part)
    w, h, k = w // part, h // part, S * part
    out = np.ones((h, w, 4), np.float32)
    out[..., :3] = np.clip(draw.screen(lit), 0, 1)
    if corner:
        # A trace of noise, less than can be seen, so that a slow change of colour has no steps in it. Leather has none.
        noise = np.random.default_rng(3).normal(0, 0.8 / 255, (h, w, 1))
        out[..., :3] = np.clip(out[..., :3] + noise, 0, 1)
        m = np.clip(0.5 - edge * S, 0, 1)[:h * k, :w * k]
        out[..., 3] = m.reshape(h, k, w, k).mean((1, 3))
    return out


def part_of_purse(draw_it):
    """The rim or the stitch, with its shadow on the leather as black that can be seen through."""
    s, here, shade = draw_it()
    small = lambda a: a.reshape(s.h, S, s.w, S).mean((1, 3))
    lit = np.clip(draw.screen(studio.render(s, sheen=0.45, samples=64)), 0, 1)
    here, shade = small(here), small(shade)
    a = here + shade * (1 - here)
    out = np.zeros((s.h, s.w, 4), np.float32)
    out[..., :3] = lit * (here / np.maximum(a, 1e-4))[..., None]
    out[..., 3] = a
    return out


def save(path, a, quality=None):
    a = np.clip(a * 255 + 0.5, 0, 255).astype(np.uint8)
    spec = oiio.ImageSpec(a.shape[1], a.shape[0], a.shape[2], "uint8")
    spec.attribute("oiio:UnassociatedAlpha", 1)
    if quality:
        spec.attribute("Compression", "webp:%d" % quality)
    o = oiio.ImageOutput.create(path)
    if not o or not o.open(path, spec) or not o.write_image(a) or not o.close():
        raise SystemExit("could not save %s: %s" % (path, o and o.geterror()))


def wanted(names):
    for bank in DESIGNS:
        for name in SIZES:
            if (bank == "gama") != (name == "id"):
                continue
            if not names or bank in names or "%s:%s" % (bank, name) in names:
                yield bank, name


def main(a):
    began = time.time()
    if a[0] == "preview":
        row = []
        for bank, name in wanted(a[2:]):
            p = picture(bank, name, 16, 2)
            row.append(p[..., :3] * p[..., 3:] + 0.92 * (1 - p[..., 3:]))
            print("DONE", bank, name, "%.0f s" % (time.time() - began), flush=True)
        high = sum(p.shape[0] + 24 for p in row) - 24
        out, y = np.full((high, 660, 3), 0.92, np.float32), 0
        for p in row:
            out[y:y + p.shape[0], :p.shape[1]] = p
            y += p.shape[0] + 24
        save(os.path.abspath(a[1]), out)
    elif a[0] == "parts":
        for name, draw_it in (("purse_rim", leather.rim), ("purse_stitch", leather.stitch)):
            p = part_of_purse(draw_it)
            save(os.path.join(EXPORT, name + ".webp"), p, 95)
            if len(a) > 1:
                save(os.path.abspath(a[1]).replace(".png", "_" + name + ".png"), p)
            print("DONE", name, flush=True)
    elif a[0] == "things":
        out = os.path.abspath(a[1])[:-4] if len(a) > 1 else None
        if not a[2:] or "leather" in a[2:]:
            s = things.plain()
            lit = np.clip(draw.screen(studio.render(s, sheen=0.6, samples=24)), 0, 1)
            save(os.path.join(EXPORT, "leather.webp"), lit, 74)
            print("DONE leather, %.3f on average" % lit.mean(), os.path.getsize(os.path.join(EXPORT, "leather.webp")) // 1000, "kB", flush=True)
            if out:
                save(out + "_leather.png", lit)
        for name, draw_it in (("safe_rim", things.rim), ("clasp_ball", things.ball), ("coin", things.coin)):
            if a[2:] and name not in a[2:]:
                continue
            p = part_of_purse(draw_it)
            save(os.path.join(EXPORT, name + ".webp"), p, 95)
            if out:
                save(out + "_" + name + ".png", p)
            print("DONE", name, flush=True)
    elif a[0] == "render":
        for bank, name in wanted(a[1:]):
            first, _, rest = name.partition("_")
            path = os.path.join(EXPORT, "_".join(filter(None, (first, bank, rest))) + ".webp")
            p = picture(bank, name)
            for quality in (94, 90, 86, 80, 74, 68, 62):
                save(path, p, quality)
                if os.path.getsize(path) < 118_000:
                    break
            print("DONE", os.path.basename(path), quality, os.path.getsize(path) // 1000, "kB, %.0f s" % (time.time() - began), flush=True)


main(sys.argv[sys.argv.index("--") + 1:])
