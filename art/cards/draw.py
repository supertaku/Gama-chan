"""A sheet to draw a card on: its colours, how high each part stands, how rough it is, and what is metal.

Everything is drawn from measured shapes, never from a picture. A shape is a distance: below zero is inside, and
the edge is at zero. All places are in pixels of the finished picture, from the upper left corner.
"""
import os

import numpy as np

S = int(os.environ.get("CARD_DETAIL", 2))       # drawn this much larger, so that edges are smooth


def linear(c):
    """'#RRGGBB' as light, which is what Blender counts in."""
    v = np.array([int(c[i:i + 2], 16) for i in (1, 3, 5)], np.float32) / 255
    return np.where(v <= 0.04045, v / 12.92, ((v + 0.055) / 1.055) ** 2.4).astype(np.float32)


def screen(v):
    v = np.clip(v, 0, 1)
    return np.where(v <= 0.0031308, v * 12.92, 1.055 * v ** (1 / 2.4) - 0.055)


def bright(v):
    return v[..., 0] * 0.2126 + v[..., 1] * 0.7152 + v[..., 2] * 0.0722


def step(a, b, v):
    """0 before a, 1 after b, and an even bend between."""
    t = np.clip((v - a) / (b - a), 0, 1)        # also downwards, with a above b
    return t * t * (3 - 2 * t)


# ---------------------------------------------------------------- shapes. p is (x, y)

def at(p, x, y, size=1.0, turn=0.0):
    """The same place seen from (x, y), in units of [size] and turned by degrees. Multiply the distance by size."""
    u, v = p[0] - x, p[1] - y
    if turn:
        a = np.radians(turn)
        u, v = u * np.cos(a) + v * np.sin(a), v * np.cos(a) - u * np.sin(a)
    return u / size, v / size


def join(*d):
    return np.minimum.reduce(d)


def both(*d):
    return np.maximum.reduce(d)


def box(p, x, y, w, h, r=0.0):
    """From its upper left corner."""
    qx, qy = np.abs(p[0] - x - w / 2) - w / 2 + r, np.abs(p[1] - y - h / 2) - h / 2 + r
    return np.hypot(np.maximum(qx, 0), np.maximum(qy, 0)) + np.minimum(np.maximum(qx, qy), 0) - r


def disc(p, x, y, r):
    return np.hypot(p[0] - x, p[1] - y) - r


def ring(p, x, y, r, w):
    """[r] is to the middle of the line, [w] how wide it is."""
    return np.abs(np.hypot(p[0] - x, p[1] - y) - r) - w / 2


def line(p, x0, y0, x1, y1, w, round_ends=False, r=0.0):
    dx, dy = x1 - x0, y1 - y0
    n = np.hypot(dx, dy)
    u = ((p[0] - x0) * dx + (p[1] - y0) * dy) / n
    v = ((p[1] - y0) * dx - (p[0] - x0) * dy) / n
    if round_ends:
        return np.hypot(u - np.clip(u, 0, n), v) - w / 2
    return box((u, v), 0, -w / 2, n, w, r)


def arc(p, x, y, r, w, a, b, round_ends=False):
    """Clockwise from [a] to [b] degrees. 0 is to the right and 90 is down."""
    dx, dy = p[0] - x, p[1] - y
    far = np.hypot(dx, dy)
    mid, half = np.radians((a + b) / 2), np.radians((b - a) / 2)
    off = np.abs((np.arctan2(dy, dx) - mid + np.pi) % (2 * np.pi) - np.pi)
    side = np.abs(far - r) - w / 2
    if not round_ends:
        return np.maximum(side, (off - half) * far)
    ends = [np.hypot(dx - r * np.cos(np.radians(t)), dy - r * np.sin(np.radians(t))) - w / 2 for t in (a, b)]
    return np.where(off <= half, side, np.minimum(*ends))


def arch(p, x, y, r, w, left, right=None):
    """A half circle over two straight legs, in one piece. [left] and [right] are how far down the legs go."""
    u, v = p[0] - x, p[1] - y
    d = np.abs(np.where(v < 0, np.hypot(u, v), np.abs(u)) - r) - w / 2
    return np.maximum(d, np.where(u < 0, p[1] - left, p[1] - (left if right is None else right)))


def poly(p, *points):
    """Any shape with straight sides."""
    d, sign = None, np.ones_like(p[0])
    for (ax, ay), (bx, by) in zip(points, points[1:] + points[:1]):
        ex, ey = bx - ax, by - ay
        wx, wy = p[0] - ax, p[1] - ay
        t = np.clip((wx * ex + wy * ey) / (ex * ex + ey * ey), 0, 1)
        q = np.hypot(wx - ex * t, wy - ey * t)
        d = q if d is None else np.minimum(d, q)
        c1, c2, c3 = p[1] >= ay, p[1] < by, ex * wy > ey * wx
        sign = np.where((c1 & c2 & c3) | (~c1 & ~c2 & ~c3), -sign, sign)
    return d * sign


def blur(a, r):
    """Each point as the middle of those around it, twice over, which is soft enough."""
    n = max(1, int(round(r * 0.75)))
    k = 2 * n + 1
    for axis in (0, 1, 0, 1):
        wide = [(0, 0), (0, 0)]
        wide[axis] = (n + 1, n)
        c = np.cumsum(np.pad(a, wide, "edge"), axis=axis, dtype=np.float32 if a.shape[axis] < 600 else np.float64)
        a = ((c[k:] - c[:-k] if axis == 0 else c[:, k:] - c[:, :-k]) / k).astype(np.float32)
    return a


# ---------------------------------------------------------------- the sheet

class Sheet:
    def __init__(self, w, h, base, rough=0.42):
        self.w, self.h = w, h
        y, x = np.mgrid[0:h * S, 0:w * S].astype(np.float32)
        self.p = self.whole = (x + 0.5) / S, (y + 0.5) / S
        self.color = np.empty((h * S, w * S, 3), np.float32)
        self.color[:] = linear(base)
        self.rough = np.full((h * S, w * S), rough, np.float32)
        self.metal = np.zeros_like(self.rough)
        self.high = np.zeros_like(self.rough)

    def cover(self, d, soft=0.0):
        """How much of each point is inside."""
        return np.clip(0.5 - d * S, 0, 1) if not soft else 1 - step(-soft, soft, d)

    def paint(self, d, color, much=1.0, soft=0.0):
        """[color] is '#RRGGBB', or light for each point."""
        m = (self.cover(d, soft) * much)[..., None]
        self.color = self.color * (1 - m) + (linear(color) if isinstance(color, str) else color) * m

    def glow(self, color, much):
        """Mixes in [color] by [much] at each point."""
        m = np.clip(much, 0, 1)[..., None]
        self.color = self.color * (1 - m) + linear(color) * m

    def light(self, d, color, much, soft):
        """Adds light, which is soft at the edge."""
        self.color = self.color + (self.cover(d, soft) * much)[..., None] * linear(color)

    def surface(self, d, rough=None, metal=None):
        m = self.cover(d)
        if rough is not None:
            self.rough = self.rough * (1 - m) + rough * m
        if metal is not None:
            self.metal = self.metal * (1 - m) + metal * m

    def lift(self, d, by, over):
        """Raises the inside by [by] pixels, or sinks it, with an edge that is round over [over] pixels."""
        m = self.cover(d)
        rows, cols = np.flatnonzero(m.any(1)), np.flatnonzero(m.any(0))
        if not len(rows):
            return
        room = int(over * S) + 4            # only where there is something
        part = (slice(max(rows[0] - room, 0), rows[-1] + room), slice(max(cols[0] - room, 0), cols[-1] + room))
        self.high[part] += by * blur(m[part], over * S / 2)

    def flatten(self, d):
        """Nothing from below is felt here any more."""
        self.high = self.high * (1 - self.cover(d))

    def tone(self, full, deep, calm):
        """The colour [full], and [deep] in its place where [calm] is 1: there the app writes."""
        # Mixed as the eye sees it, or the bright one would seem to end at an edge.
        c = np.clip(calm, 0, 1)[..., None]
        return (linear(full) ** 0.45 * (1 - c) + linear(deep) ** 0.45 * c) ** (1 / 0.45)

    def normals(self):
        gy, gx = np.gradient(self.high, 1 / S)
        n = np.stack([-gx, gy, np.ones_like(gx)], -1)
        return n / np.linalg.norm(n, axis=-1, keepdims=True)


# ---------------------------------------------------------------- what every card has

def rim(s, corner, color, far):
    """The edge of a card catches the light, and its upper edge shows the second colour of the bank."""
    p, edge = s.p, box(s.p, 0, 0, s.w, s.h, corner)
    s.glow(color, 0.62 * step(3.8, 2.2, -edge) * (1 - step(far * 0.1, far, p[1])))
    t = np.clip(-edge / 7, 0, 1)
    s.high += 3.4 * (1 - (1 - t) ** 2)


def chip(s, x, y, tone, w=164, h=122):
    """The metal contacts, with the grooves between them."""
    p = s.p
    body = box(p, x, y, w, h, 20)
    s.paint(body - 2.2, "#050606", 0.55, soft=2.5)           # sits in the card
    s.paint(body, tone)
    s.surface(body, rough=0.27, metal=1.0)
    s.flatten(body)
    t = np.clip(-body / 8, 0, 1)
    s.high += 3.0 * (1 - (1 - t) ** 2)
    # Hardly domed, so that the light moves over it.
    u, v = (p[0] - x - w / 2) / (w / 2), (p[1] - y - h / 2) / (h / 2)
    s.high += step(0, 12, -body) * 5.0 * (1 - (u * u + v * v) / 2)
    cx, cy = x + w / 2, y + h / 2
    a, b = w * 0.17, h * 0.17
    eye = box(p, cx - a, cy - h * 0.31, 2 * a, h * 0.62, a * 0.82)
    lines = [np.abs(eye) - 1.1]
    for sx in (-1, 1):
        for sy in (-1, 1):
            lines.append(line(p, cx + sx * a * 0.94, cy + sy * b, cx + sx * w / 2, cy + sy * b, 2.2))
    lines.append(line(p, cx, y, cx, cy - h * 0.31, 2.2))
    lines.append(line(p, cx, cy + h * 0.31, cx, y + h, 2.2))
    cut = both(join(*lines), body + 1)
    s.paint(cut, "#1B1A17", 0.72)
    s.lift(cut, -1.7, 2)


def waves(s, x, y, tone, size=1.0, much=0.95):
    """The four lines for paying by tapping. [x], [y] is the middle of their left side."""
    p = at(s.p, x, y, size)
    d = join(*[arc(p, -26, 0, r, 6.6, -a, a, True) for r, a in ((34, 27), (49, 30), (64, 32), (79, 33.5))]) * size
    s.paint(d, tone, much)
    s.flatten(d)
    s.lift(d, 0.6, 2)
