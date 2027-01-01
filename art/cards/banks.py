"""The design of each bank, laid out for each of the pictures. Drawn from measured shapes, see README.md.

card    stacked, 1320 x 832, and 1040 for large letters
page    inside an account, 1320 x 555, and 888 for large letters
purse   the leather of the grid, 1320 x 1040. The app shows its lower right part, as much as the purse is large

Every colour comes twice: as on the real card, and deeper for where the app writes in white.
"""
import numpy as np

from draw import Sheet, arc, arch, at, both, box, chip, disc, join, line, linear, poly, ring, step, waves

SILVER, GOLD, ROSE = "#C9CBCC", "#E9CD8C", "#DDB594"

# Of the edge of the card. The app has the same ones as the stitching.
SECOND = {"maya": "#30F7A1", "gcash": "#9CCBFF", "gotyme": "#5FF3F7", "maribank": "#FFC79A", "unionbank": "#FFC48A"}


def sheet(kind, w, h, tall, base, down=50):
    """The longer card is for large letters. Its design is [down] pixels lower, as the name takes more room."""
    s = Sheet(w, h, base, 0.40)
    if kind == "card" and tall:
        s.p = s.p[0], s.p[1] - down
    return s


def calm(kind, s):
    """1 where the app writes, 0 where the design can be as bright as on the real card."""
    x, y = s.whole
    if kind == "card":
        if s.h > 832:
            return np.maximum(1 - step(255, 400, y), step(520, 664, y))
        return np.maximum(1 - step(165, 345, y), step(450, 648, y))
    if kind == "page":
        return 1 - step(0.50, 0.92, x / s.w)
    return np.ones_like(x)


def contacts(s, metal, white=None):
    chip(s, 64, 330, metal)
    if white:
        waves(s, 262, 391, white)


# ---------------------------------------------------------------- Maya

def maya_m(p, x, y, size, legs, middle):
    """The large m. [legs] and [middle] are how far down its legs go, in pixels of the picture."""
    q = at(p, x, y, size)
    legs, middle = (legs - y) / size, (middle - y) / size
    return size * join(arch(q, 0.29, 0.29, 0.21, 0.16, legs, middle), arch(q, 0.71, 0.29, 0.21, 0.16, middle, legs))


def maya(kind, w, h, tall):
    s = sheet(kind, w, h, tall, "#080C0A")
    if kind == "card":
        # Its legs run off the card, as on the real one.
        m = maya_m(s.p, 64, 505, 452, h + 40, h + 40 if tall else 804)
    elif kind == "page":
        m = maya_m(s.p, 806, 196, 450, h + 40, h + 40 if tall else 524)
    else:
        m = maya_m(s.p, w - 400, h - 268, 344, h + 60, h + 60)
    s.paint(m, "#1E2523")
    if kind == "purse":
        s.lift(m, -6, 10)
        return s
    s.surface(m, rough=0.26)
    s.lift(m, 1.6, 4)
    if kind == "card":
        contacts(s, SILVER, "#F2F5F3")
    return s


# ---------------------------------------------------------------- GCash

def gcash(kind, w, h, tall):
    s = sheet(kind, w, h, tall, "#04206F", 0)
    p = s.p
    if kind == "purse":
        # Only its rings, out of the lower corner: the app presses the G itself into the leather.
        far = np.hypot(p[0] - w + 40, p[1] - h + 10)
        s.glow("#0B46C6", np.exp(-(far / 430) ** 2) * 0.85)
        for r, wide in ((120, 62), (232, 50), (334, 40), (426, 30)):
            d = np.abs(far - r) - wide / 2
            s.paint(d, "#0A3BAE", 0.9 * np.exp(-(r / 420) ** 2))
            s.lift(d, -5, 8)
        return s
    x, y, r = {"card": (905, 418, 184), "page": (1062, 318, 196)}[kind]
    far = np.hypot(p[0] - x, p[1] - y) / r
    turn = np.arctan2(p[1] - y, p[0] - x)
    s.glow("#0B46C6", np.exp(-(far / 2.5) ** 2))
    q = at(p, x, y, r)

    def layer(d, color, much, up):
        s.paint(d * r, color, much)
        s.lift(d * r, up, 5)

    # Wide and faint, one inside the other.
    for size, much in ((2.05, 0.10), (1.62, 0.16), (1.30, 0.26)):
        s.paint((disc(q, 0, 0, size)) * r, "#1573E0", much)
    bright = "#1C97F2"
    layer(ring(q, 0, 0, 1.06, 0.18), bright, 0.72, 1.4)
    layer(arc(q, 0, 0, 0.87, 0.20, 25, 312, True), "#083093", 0.9, 1.4)
    # The light goes round the disc from the left.
    lit = 0.5 - 0.5 * np.cos(turn - 0.5)
    light = linear(bright) * (0.55 + 0.45 * lit)[..., None] + linear("#0B7FE0") * (0.35 * lit)[..., None]
    s.paint(disc(q, 0, 0, 0.77) * r, light, 0.96)
    s.lift(disc(q, 0, 0, 0.77) * r, 1.4, 5)
    g = join(arc(q, 0, 0, 0.46, 0.21, 0, 312, True), line(q, 0.0, 0, 0.46, 0, 0.21, True))
    layer(g, "#07309A", 1.0, 1.8)
    if kind == "card":
        contacts(s, GOLD, "#FFFFFF")
    return s


# ---------------------------------------------------------------- GoTyme

def gotyme_name(p, x, y, size):
    """From its upper left corner. [size] is how high the G is."""
    q = at(p, x, y, size)
    o = ring(q, 1.29, 0.5, 0.395, 0.21)
    rays = [line(q, 1.29, 0.5, 1.29 + 0.6 * np.cos(a), 0.5 + 0.6 * np.sin(a), 0.03)
            for a in np.radians(np.arange(-86, 38, 9.4))]
    o = both(o, -both(join(*rays), 0.33 - np.hypot(q[0] - 1.29, q[1] - 0.5)))
    thin = 0.115
    return size * join(
        arc(q, 0.5, 0.5, 0.395, 0.21, 0, 318), line(q, 0.47, 0.5, 1.0, 0.5, 0.18), o,
        line(q, 1.98, 0.17, 1.98, 0.84, thin), arc(q, 2.10, 0.835, 0.12, thin, 80, 180), line(q, 1.84, 0.42, 2.14, 0.42, thin * 0.95),
        line(q, 2.23, 0.365, 2.475, 0.99, thin), line(q, 2.72, 0.365, 2.37, 1.27, thin),
        arch(q, 3.005, 0.55, 0.142, thin, 1.0), arch(q, 3.289, 0.55, 0.142, thin, 1.0), box(q, 2.806, 0.365, thin, 0.3),
        arc(q, 3.86, 0.685, 0.262, thin, 42, 360), line(q, 3.60, 0.685, 4.18, 0.685, thin * 0.9),
    )


def gotyme(kind, w, h, tall):
    s = sheet(kind, w, h, tall, "#282734")
    p = s.p
    c = calm(kind, s)
    if kind == "card":
        first, foot, n = 214, 470, 9
        c = np.where(p[1] > 612, 1.0, 0.0)
    elif kind == "page":
        first, foot, n = 236, 404, 7
    else:
        first, foot, n = h - 400, h - 186, 9
    # Lines that get thicker on the way down, until there is no room between them.
    step_ = (foot - first) / n
    d = [p[1] * -1 + foot]
    for i in range(n):
        thick = 2.5 + (step_ - 6) * (i / (n - 1)) ** 1.15
        top = first + i * step_
        d.append(box(p, -50, top + step_ - thick - 3, w + 100, thick))
    d = join(*d)
    if kind == "card":
        d = both(d, 4 - np.abs(p[1] - 614))         # one last line, and below it the deep colour
    s.paint(d, s.tone("#00EDEE", "#075A60" if kind != "purse" else "#0A4F56", c))
    if kind == "purse":
        s.lift(d, -3.5, 5)
        return s
    s.lift(d, 1.0, 2.5)
    s.surface(d, rough=0.34)
    size = {"card": 96, "page": 92}[kind]
    if kind == "card":
        name = gotyme_name(p, 1256 - 4.18 * size, 486, size)
        contacts(s, SILVER)
    else:
        name = gotyme_name(p, 1262 - 4.18 * size, 418, size)
    s.paint(name, "#1F1E2A")
    s.lift(name, 0.8, 2)
    return s


# ---------------------------------------------------------------- MariBank

W = 0.19


def _letters(q, word):
    """The letters it needs, one after the other. A capital is 1 high, from 0 down to 1."""
    out, x = [], 0.0
    for ch in word:
        g = q[0] - x, q[1]
        if ch == "M":
            out += [box(g, 0, 0, W, 1), box(g, 0.82, 0, W, 1),
                    poly(g, (0, 0), (0.2, 0), (0.505, 0.55), (0.81, 0), (1.01, 0), (0.60, 0.80), (0.41, 0.80))]
            x += 1.06
        elif ch == "a":
            out += [ring(g, 0.375, 0.62, 0.29, W), box(g, 0.585, 0.24, W, 0.76)]
            x += 0.90
        elif ch == "r":
            out += [both(arch(g, 0.325, 0.565, 0.23, W, 1.0, 0.6), g[0] - 0.43), box(g, 0, 0.24, W, 0.3)]
            x += 0.50
        elif ch == "i":
            out += [box(g, 0, 0.31, W, 0.69), disc(g, W / 2, 0.12, 0.122)]
            x += 0.33
        elif ch == "B":
            bowls = [box(g, -0.35, 0, 0.99, 0.545, 0.2725), box(g, -0.35, 0.455, 1.055, 0.545, 0.2725)]
            holes = [box(g, W, W * 0.88, 0.27, 0.215, 0.10), box(g, W, 0.60, 0.325, 0.235, 0.11)]
            solid = both(join(*bowls), -g[0])
            sharp = [box(g, W, W * 0.88, 0.12, 0.215), box(g, W, 0.60, 0.12, 0.235)]
            out += [both(solid, -join(*holes, *sharp))]
            x += 0.76
        elif ch == "n":
            out += [box(g, 0, 0.24, W, 0.76), arch(g, 0.345, 0.585, 0.25, W, 1.0)]
            x += 0.80
        elif ch == "k":
            out += [box(g, 0, 0, W, 1),
                    poly(g, (0.10, 0.66), (0.44, 0.24), (0.68, 0.24), (0.36, 0.60), (0.70, 1), (0.46, 1), (0.10, 0.60))]
            x += 0.72
    return join(*out), x


def brush(s, x, y, size, tone, much=0.85, sink=0.0):
    """The two strokes of a brush under the name, thin at the start."""
    q = at(s.p, x, y, size)
    out = []
    for x0, y0, x1, bend, wide in ((0, 0.42, 3.4, 0.40, 0.062), (1.05, 0.44, 3.4, 0.27, 0.07)):
        t = np.clip((q[0] - x0) / (x1 - x0), 0, 1)
        line_y = y0 - bend * np.sin(t * np.pi * 0.62)
        thick = wide * np.clip(t * 7, 0, 1) ** 0.5 * (0.62 + 0.38 * np.sin(np.clip(t * 1.2, 0, 1) * np.pi))
        d = both(np.abs(q[1] - line_y) - thick, x0 - q[0], q[0] - x1)
        out.append(d)
    d = join(*out) * size
    s.paint(d, tone, much)
    s.lift(d, sink or 0.6, 3)


def smile(s, x, y, size, tone, much=0.85, sink=0.0):
    q = at(s.p, x, y, size)
    heart = at(q, 0.04, 0.02, 0.2, -24)
    d = join(
        arc(q, 0.62, 0.12, 0.42, 0.075, 22, 150, True),
        line(q, 0.50, 0.17, 0.46, 0.34, 0.095, True), line(q, 0.82, 0.12, 0.78, 0.30, 0.095, True),
        0.2 * join(disc(heart, -0.24, 0, 0.3), disc(heart, 0.24, 0, 0.3), poly(heart, (-0.5, 0.15), (0.5, 0.15), (0, 1.0))),
    ) * size
    s.paint(d, tone, much)
    s.lift(d, sink or 0.6, 3)


def maribank(kind, w, h, tall):
    s = sheet(kind, w, h, tall, "#F2601A", 10)
    c = calm(kind, s)
    if kind == "page":
        c = 1 - step(0.585, 0.94, s.p[0] / w)          # its orange is the lightest of all
    s.color = s.tone("#F2601A", "#A84005" if kind == "page" else "#AE4306", c)
    if kind == "card":
        brush(s, 540, 508, 262, s.tone("#FFB987", "#CF6A26", step(540, 660, s.p[1])))
        smile(s, 1002, 200, 104, "#FFB987")
        d, _ = _letters(at(s.p, 282, 304, 177), "MariBank")
        d = d * 177
        contacts(s, GOLD)
    elif kind == "page":
        size = 124
        q = at(s.p, 874, 232, size)
        d = join(_letters(q, "Mari")[0], _letters((q[0], q[1] - 1.09), "Bank")[0]) * size
        brush(s, 850, 506, 138, s.tone("#FFB987", "#C4601F", c))
    else:
        # The strokes of its brush. The app presses the mark itself into the leather.
        brush(s, w - 690, h - 120, 232, "#8E3603", 0.8, sink=-5)
        return s
    s.paint(d, s.tone("#FFFFFF", "#F3DCCF", c if kind == "page" else 0 * c))
    s.lift(d, 1.2, 2.5)
    return s


# ---------------------------------------------------------------- UnionBank

def union_ub(p, x, y, size):
    """The large UB. [size] is the width of the card it is on."""
    q = at(p, x, y, size)
    u, v = q
    leg = np.where(v < 0.4795, np.abs(u - 0.1538) - 0.1538, disc(q, 0.1538, 0.4795, 0.1538))
    well = np.where(v < 0.451, np.abs(u - 0.171) - 0.0515, disc(q, 0.171, 0.451, 0.0515))
    # Both legs are cut off by the same slant, the right one further down.
    roof = np.where(u < 0.171, 0.100 + u * 0.345, 0.1817 + (u - 0.2226) * 0.345)
    letter_u = both(leg, -well, roof - v)
    # The B leans on the right side of the U. Its slanted roof runs into the round of the upper half.
    upper = both(join(disc(q, 0.352, 0.335, 0.1027), both(u - 0.3855, v - 0.36), both(u - 0.352, v - 0.437)), roof - v, 0.28 - u)
    eye = both(join(disc(q, 0.342, 0.337, 0.0415), both(u - 0.342, np.abs(v - 0.337) - 0.0415)), 0.3076 - u,
               0.295 + (u - 0.3076) * 0.27 - v)
    lower = both(join(disc(q, 0.352, 0.492, 0.1225), both(u - 0.40, np.abs(v - 0.435) - 0.035)), 0.28 - u)
    eye2 = both(join(disc(q, 0.353, 0.492, 0.0415), both(u - 0.353, np.abs(v - 0.492) - 0.0415)), 0.3076 - u)
    # Its foot is cut at a slant and does not touch the round of the U.
    foot = np.where(v > 0.5335, (0.3576 - u) - (v - 0.529) * 0.77, -1)
    letter_b = both(join(both(upper, -eye), both(lower, -eye2, -both(eye, 0.43 - v))), -eye2, foot, 0.29 - u)
    return join(letter_u, letter_b) * size


def unionbank(kind, w, h, tall):
    s = sheet(kind, w, h, tall, "#EE4E22")
    p = s.p
    c = calm(kind, s)
    if kind == "page":
        c = 1 - step(0.60, 0.94, p[0] / w)             # amber is as light as the orange of MariBank
    s.color = s.tone("#EE4E22", "#9C2E0E", c)
    size, x, y = {"card": (1320, 0, 0), "page": (990, 834, 4), "purse": (1, 0, 0)}[kind]
    q = at(p, x, y, size)
    amber = s.tone("#F98A1E", "#984207", c)
    if kind == "card":
        s.paint(poly(q, (0.105, -0.09), (1.01, -0.09), (1.01, 0.252)) * size, amber, 0.95)
        s.paint(poly(q, (0.44, 0.370), (0.86, 0.436), (0.30, 0.65)) * size, amber, 0.6)
        s.glow("#F98A1E", (1 - c) * step(0.62, 1.0, q[0]) * step(0.30, 0.45, q[1]) * 0.55)
        s.glow("#A04608", c * step(0.55, 1.0, q[0]) * step(0.40, 0.55, q[1]) * 0.8)
    elif kind == "page":
        s.paint(poly(p, (420, -9), (1329, -9), (1329, 236)), amber, 0.9)
        s.paint(poly(p, (560, h + 9), (1329, h - 210), (1329, h + 9)), amber, 0.75)
    else:
        # Its slanted fields, each pressed in a little. The app presses the letters themselves into the leather.
        upper = poly(p, (w - 1500, -40), (w + 40, -40), (w + 40, h - 210))
        lower = poly(p, (w - 560, h + 40), (w + 40, h - 190), (w + 40, h + 40))
        for d in (upper, lower):
            s.paint(d, "#9C4A05", 0.75)
            s.lift(d, -5, 8)
        return s
    d = union_ub(p, x, y, size)
    s.paint(d, s.tone("#FBA71B", "#9A4D03", c))
    s.lift(d, 1.4, 4)
    if kind == "card":
        contacts(s, ROSE, "#FFFFFF")
    return s


DESIGNS = {"maya": maya, "gcash": gcash, "gotyme": gotyme, "maribank": maribank, "unionbank": unionbank}
