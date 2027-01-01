"""The leather of the purses: small uneven pebbles with fine creases between them."""
import numpy as np

from draw import S, Sheet, blur, both, box, join, line, linear, step


def _cells(x, y, size, seed):
    """How far each point is from the nearest pebble's middle, and from the next one."""
    rng = np.random.default_rng(seed)
    gx, gy = x / size, y / size
    ix, iy = np.floor(gx).astype(np.int32), np.floor(gy).astype(np.int32)
    n = 512
    ox, oy = rng.random((n, n), np.float32), rng.random((n, n), np.float32)
    a = np.full(x.shape, 9, np.float32)
    b = a.copy()
    for dy in (-1, 0, 1):
        for dx in (-1, 0, 1):
            cx, cy = ix + dx, iy + dy
            k = (cy % n, cx % n)
            d = np.hypot(cx + 0.15 + 0.7 * ox[k] - gx, cy + 0.15 + 0.7 * oy[k] - gy).astype(np.float32)
            b = np.minimum(b, np.maximum(a, d))
            a = np.minimum(a, d)
    return a, b


def _slow(x, y, size, seed):
    """A soft unevenness."""
    rng = np.random.default_rng(seed)
    v = 0
    for _ in range(6):
        t, f, o = rng.random() * 6.3, (0.6 + rng.random()) * 6.3 / size, rng.random() * 6.3
        v = v + np.sin((x * np.cos(t) + y * np.sin(t)) * f + o)
    return (v / 6).astype(np.float32)


def grain(s, deep=1.15):
    x, y = s.p
    # Bent a little, so that no row of pebbles is straight.
    bx = x + 4 * _slow(x, y, 60, 1)
    by = y + 4 * _slow(x, y, 60, 2)
    a, b = _cells(bx, by * 1.1, 8.6, 5)
    crease = 1 - step(0.0, 0.42, b - a)
    s.high += -deep * crease - 0.7 * a * a + 0.6 * _slow(x, y, 30, 3)
    s.color *= (1 - 0.16 * crease + 0.05 * _slow(x, y, 220, 4))[..., None]
    s.rough[:] = 0.46 + 0.1 * crease


# ---------------------------------------------------------------- the parts that every purse shares
# Both come back as a sheet, how much of each point is there, and how dark its shadow on the leather is.

def rim(w=320, h=104, corner=78, thick=19, puff=4.2):
    """The silver along the top, 90 dp wide. It is thick in the middle and thins out down the round corners. The app
    keeps both ends as they are and makes the middle as long as it has to be."""
    s = Sheet(w, h, "#A7B2AE", 0.52)
    x, y = s.p
    outer = box(s.p, 0, 0, w, 600, corner)
    # The round of the leather below it, which is a little flatter.
    u = np.maximum(np.maximum(corner - x, x - w + corner), 0) / corner
    v = np.maximum(corner - y, 0) / (corner - thick)
    inner = (np.hypot(u, v) - 1) * (corner - thick)
    d = both(outer, -inner)
    a, b = np.maximum(-outer, 0), np.maximum(inner, 0)
    t = a / np.maximum(a + b, 1e-3)
    s.high = puff * np.sqrt(np.clip(4 * t * (1 - t), 0, 1)) * step(0, 6, a + b)
    s.high = blur(s.high, 1.2 * S)
    s.metal[:] = 0.5           # only half, or its edges would mirror the dark room
    here = s.cover(d) * (y < corner - 3)           # no hair of it along the straight sides
    shade = 0.42 * np.exp(-np.maximum(-inner, 0) / 5.5) * s.cover(outer) * (1 - step(corner * 0.5, corner, y))
    return s, here, shade


def stitch():
    """One white stitch, 8 by 4 dp with the room around it. The app gives it the second colour of the bank."""
    k = 10.0                                   # pixels for each dp
    w, h = 80, 40
    s = Sheet(w, h, "#FFFFFF", 0.62)
    x, y = s.p
    thread = line(s.p, 2.3 * k, 2.12 * k, 5.7 * k, 1.88 * k, 1.95 * k, True)
    s.high = 7.0 * np.sqrt(np.clip(-thread / (0.95 * k), 0, 1))
    # Spun from three strands.
    twist = np.sin((x * 0.72 + y * 1.25) / k * 4.4)
    s.high += 1.1 * twist * s.cover(thread)
    s.high = blur(s.high, 0.9 * S)
    s.color *= (0.90 + 0.10 * twist)[..., None]
    shade = 0.55 * (1 - step(0, 0.95 * k, join(thread, line(s.p, 1.7 * k, 2.2 * k, 6.3 * k, 2.0 * k, 1.1 * k, True))))
    return s, s.cover(thread), shade
