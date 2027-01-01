"""Gama-chan's ID card, 1320 x 1700. The app shows as much of it as it needs, from the top, and writes on it. His
picture comes from the app too: he moves. The app has the place of the window in mascot/IdCard.kt."""
import numpy as np

from draw import Sheet, arc, both, box, disc, join, linear, step

SILVER = "#DCE5E1"
WINDOW = (64, 210, 408, 470, 46)


def rosette(s, x, y, reach):
    """Fine lines that weave through each other, as on paper money."""
    dx, dy = s.p[0] - x, s.p[1] - y
    far, turn = np.hypot(dx, dy), np.arctan2(dy, dx)
    d = None
    for i in range(15):
        r = reach * (0.16 + 0.062 * i)
        for side in (0, np.pi):
            bend = r * 0.085 + 9
            at = r + bend * np.cos(12 * turn + side + i * 0.42)
            # Across the line, and not only outwards, or the steep parts would be thicker.
            steep = bend * 12 * np.sin(12 * turn + side + i * 0.42) / np.maximum(far, 1)
            one = np.abs(far - at) / np.sqrt(1 + steep * steep) - 0.95
            d = one if d is None else np.minimum(d, one)
    return d, np.clip(1 - far / (reach * 1.16), 0, 1)


def clasp(s, x, y, size):
    """His purse seen from the front: the round cloth, the frame and its two balls."""
    q = (s.p[0] - x) / size, (s.p[1] - y) / size
    body = both(disc(q, 0, 0.10, 0.46), 0.045 - q[1]) * size
    frame = arc(q, 0, 0.10, 0.40, 0.10, 186, 354, True) * size
    bar = box(q, -0.47, -0.035, 0.94, 0.09, 0.045) * size
    balls = join(disc(q, -0.085, -0.40, 0.095), disc(q, 0.085, -0.40, 0.095)) * size
    return body, join(frame, bar, balls)


def gama(kind, w, h, tall):
    s = Sheet(w, h, "#0A543D", 0.40)
    x, y = s.p
    # Lighter where he is, deeper on the way down. Plain at the bottom, as the app may have to go on from there.
    s.glow("#117052", 0.75 * np.exp(-(((x - 300) / 820) ** 2 + ((y - 330) / 560) ** 2)))
    s.glow("#07402E", 0.85 * step(420, 1560, y))
    lines, near = rosette(s, 1010, 420, 860)
    fade = near ** 0.8 * (1 - step(900, 1420, y))
    s.paint(lines, "#2E8F6C", 0.42 * fade)

    window = box(s.p, *WINDOW)
    s.paint(window - 16, "#04261B", 0.55, soft=12)           # the frame's shadow
    s.paint(window - 9, SILVER)
    s.surface(window - 9, rough=0.34, metal=0.55)
    s.flatten(window - 9)
    edge = np.clip(-(window - 9) / 9, 0, 1)
    s.high += 5.0 * np.sqrt(np.clip(4 * edge * (1 - edge), 0, 1))
    left, top, wide, high, _ = WINDOW
    u, v = (x - left - wide / 2) / wide, (y - top - high * 0.46) / high
    light = np.clip(1 - 1.5 * (u * u + v * v), 0, 1)[..., None]
    s.paint(window, linear("#8CC7A8") * (1 - light) + linear("#E2F3E8") * light)
    s.surface(window, rough=0.5, metal=0.0)
    # He stands on something, and the frame throws a soft shadow in.
    s.paint(both(window, top + high - 62 - y), "#7FBC9C", 0.55, soft=9)
    s.paint(both(window, -14 - window), "#0B3B2B", 0.16, soft=10)

    body, metal = clasp(s, 1204, 108, 96)
    s.paint(body, "#2F9A74")
    s.lift(body, 2.4, 12)
    s.paint(metal - 2, "#04261B", 0.4, soft=4)
    s.paint(metal, SILVER)
    s.surface(metal, rough=0.34, metal=0.55)
    s.flatten(metal)
    s.lift(metal, 3.0, 6)
    return s
