"""What the app's own cards are made of: leather that the app gives its colour, the rim and the clasp of the safe to
spend card, and the gold coin. Every size is in pixels of the finished picture, 1320 of them for 371 dp, except for
the clasp and the coin, which are drawn larger."""
import numpy as np

import leather
from draw import S, Sheet, arc, blur, both, box, disc, join, line, step


def plain(w=1320, h=1040):
    """Leather without a colour. The app multiplies it with one, so its middle is light."""
    s = Sheet(w, h, "#C2C2C2", 0.46)
    x, y = s.p
    # A little light from the upper left, and deeper toward the lower right.
    s.color *= (1.07 - 0.20 * step(0, 1.5, x / w * 0.55 + y / h * 0.95))[..., None]
    leather.grain(s, 1.3)
    return s


def rim():
    """The silver of the safe to spend card: thicker and rounder than on a purse."""
    return leather.rim(w=420, h=136, corner=107, thick=33, puff=6.5)


def ball():
    """One ball of the clasp, 28 dp wide with the room around it, 10 pixels for each dp."""
    k, w = 10.0, 320
    s = Sheet(w, w, "#DDE6E2", 0.30)
    x, y = s.p
    r = 12.2 * k
    d = disc(s.p, w / 2, w / 2, r)
    far = np.clip(np.hypot(x - w / 2, y - w / 2) / r, 0, 1)
    s.high = 0.94 * r * np.sqrt(np.clip(1 - 0.86 * far * far, 0, 1))
    s.metal[:] = 0.22
    # Darker toward its edge, as round things are.
    s.color *= (1 - 0.42 * step(0.62, 1.0, far))[..., None]
    shade = 0.50 * (1 - step(0, 3.4 * k, disc(s.p, w / 2 + 0.3 * k, w / 2 + 1.5 * k, r - 0.8 * k)))
    return s, s.cover(d), shade


def peso(p, x, y, size):
    """The sign, [size] high."""
    k = size / 100
    stem = line(p, x - 17 * k, y - 46 * k, x - 17 * k, y + 48 * k, 15 * k)
    bowl = join(
        arc(p, x + 6 * k, y - 19 * k, 20 * k, 14 * k, -90, 90),
        line(p, x - 20 * k, y - 39 * k, x + 7 * k, y - 39 * k, 14 * k),
        line(p, x - 20 * k, y + 1 * k, x + 7 * k, y + 1 * k, 14 * k),
    )
    bars = join(
        line(p, x - 40 * k, y - 26 * k, x + 42 * k, y - 26 * k, 8 * k),
        line(p, x - 40 * k, y - 11 * k, x + 42 * k, y - 11 * k, 8 * k),
    )
    return join(stem, bowl, bars)


def coin():
    """The gold peso, 256 pixels wide. Small as it is shown, everything on it is large and plain."""
    w = 256
    s = Sheet(w, w, "#E6BC58", 0.30)
    x, y = s.p
    c, r = w / 2, 122.0
    d = disc(s.p, c, c, r)
    far = np.hypot(x - c, y - c)
    s.metal[:] = 0.55
    field = far - 97
    s.color *= (1 - 0.13 * s.cover(field))[..., None]
    # The raised edge, then a ring of beads, then the sign.
    edge = np.clip(1 - np.abs(far - 109.5) / 13.5, 0, 1)
    s.high += 9 * np.sqrt(np.clip(1 - (1 - edge) ** 2, 0, 1))
    turn = np.arctan2(y - c, x - c)
    step_ = 2 * np.pi / 40
    near = (turn + step_ / 2) % step_ - step_ / 2
    beads = np.hypot(near * 89, far - 89) - 3.4
    s.lift(beads, 2.4, 3)
    sign = peso(s.p, c + 1, c, 124)
    s.flatten(sign - 3)
    s.paint(sign, "#6E4A0C")
    s.surface(sign, rough=0.5, metal=0.0)
    s.lift(sign, -5, 5)
    return s, s.cover(d), 0.0 * d
