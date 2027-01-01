"""The animations. Each one is a function of time that returns a pose.

Every clip that does not loop starts and ends in the resting pose of its size,
so any clip can follow any other.
"""
import math

from model import NORMAL, REST, ROUND, SIZES, SLIM, dims, pose

TAU = 2 * math.pi


# ---------------------------------------------------------------- timing tools

def _s(x):
    x = min(max(x, 0.0), 1.0)
    return x * x * (3 - 2 * x)


EASE = {
    "s": _s,                                             # soft start and stop
    "l": lambda x: x,
    "i": lambda x: x * x,                                # speeds up
    "o": lambda x: 1 - (1 - x) ** 2,                     # slows down
    "b": lambda x: 1 + 2.7 * (x - 1) ** 3 + 1.7 * (x - 1) ** 2,   # goes a bit too far
}


def key(t, *pts):
    """Value at time t from (time, value[, ease]) points."""
    if t <= pts[0][0]:
        return pts[0][1]
    for a, b in zip(pts, pts[1:]):
        if t <= b[0]:
            x = EASE[b[2] if len(b) > 2 else "s"]((t - a[0]) / (b[0] - a[0]))
            return a[1] + (b[1] - a[1]) * x
    return pts[-1][1]


def hold(t, a, b, up=0.10, down=0.12):
    """0 -> 1 at a, back to 0 at b."""
    return _s((t - a) / up) * (1 - _s((t - b) / down))


def ring(t, t0, amp, freq=3.2, fade=5.0, phase=0.0):
    """A wobble that starts at t0 and dies away."""
    if t < t0:
        return 0.0
    d = t - t0
    return amp * math.exp(-fade * d) * math.sin(TAU * freq * d + phase)


def settle(t, t0, amp, freq=3.2, fade=5.5):
    """Squash on landing: starts at full strength, then wobbles out."""
    return ring(t, t0, amp, freq, fade, math.pi / 2)


def arc(t, a, b, h):
    if not a < t < b:
        return 0.0
    x = (t - a) / (b - a)
    return 4 * h * x * (1 - x)


def blink(t, *at):
    return max([hold(t, a, a + 0.09, 0.06, 0.09) for a in at] + [0.0])


def shut(v):
    return dict(lid=(v, v), low=(v, v))


def swing(z):
    v = min(1.0, z * 3.2)
    return (v, v * 0.9)


def mouth(size):
    """Middle of the open clasp: where coins go in and come out."""
    dm = dims(size)
    return dm["D"], dm["C"]


def drop(t, t0, size, x=0.0, fall=0.36, turn=20, kind=1, top=2.30, wait=0.10):
    """A coin that pops up above him and falls into his mouth."""
    if not t0 < t < t0 + wait + fall:
        return None
    D, C = mouth(size)
    x0 = x * 1.0
    k = max(0.0, (t - t0 - wait) / fall)
    z = top - (top - (C - 0.30)) * k * k
    y = -(D + 0.32) + (0.62 * D + 0.10) * k ** 3
    sc = key(t, (t0, 0.0), (t0 + wait, 1.0, "b")) * (1 - 0.18 * k)
    return (x0 + (x * 0.35 - x0) * k ** 2, y, z, turn + 200 * k, 10 + 30 * k, sc, kind)


def mood(s):
    """-1 for slim, 0 for normal, 1 for round."""
    return 2 * s - 1


def head(s, x=0.0, up=0.0):
    """A place at his head for a shape that goes along with him: x is -1 to 1 from eye to eye."""
    dm = dims(s)
    return x * dm["ex"], -(0.62 * dm["D"] + 0.16), dm["H"] + up


def sweat(t, a, s, side=1, n=1.0):
    """One drop that forms beside his eye and runs down."""
    k = (t - a) / 0.75
    if not 0 < k < 1:
        return ()
    x, y, z = head(s)
    sc = 0.22 * n * key(k, (0, 0), (0.25, 1, "b"), (0.8, 1), (1, 0))
    return (("drop", side * (dims(s)["ex"] + 0.30), y, z + 0.10 - 0.34 * k * k, sc, -10 * side),)


def burst(t, a, s, shape="star", n=4, far=0.55, size=0.26, dur=0.75, up=0.24):
    """Shapes that fly out around his head and fade."""
    k = (t - a) / dur
    if not 0 < k < 1:
        return ()
    x, y, z = head(s)
    out = []
    for i in range(n):
        an = math.radians(-62 + 124 * i / max(1, n - 1))
        d = far * (1 - (1 - k) ** 2)
        sc = size * key(k, (0, 0), (0.25, 1, "b"), (0.6, 1), (1, 0)) * (1 if i % 2 else 0.78)
        out.append((shape, math.sin(an) * (dims(s)["ex"] + d), y, z + up + math.cos(an) * d * 0.55, sc, 40 * k * (1 if i % 2 else -1)))
    return tuple(out)


def notes(t, a, b, s, every=0.55):
    """Little music notes that drift up while he hums."""
    out, i = [], 0
    while a + i * every < b:
        k = (t - a - i * every) / 1.0
        if 0 < k < 1:
            sg = 1 if i % 2 else -1
            x, y, z = head(s)
            out.append(("note", sg * (dims(s)["ex"] + 0.24 + 0.10 * k), y, z + 0.05 + 0.50 * k,
                        0.34 * key(k, (0, 0), (0.2, 1, "b"), (0.7, 1), (1, 0)), 14 * math.sin(5 * k) * sg))
        i += 1
    return tuple(out)


def breath(t, a, s, side=1, size=0.30):
    """The little cloud of a sigh, from the corner of his mouth."""
    k = (t - a) / 0.9
    if not 0 < k < 1:
        return ()
    dm = dims(s)
    return (("puff", side * (dm["W"] * 0.62 + 0.42 * (1 - (1 - k) ** 2)), -(dm["D"] + 0.25), dm["C"] - 0.10 + 0.10 * k,
             size * key(k, (0, 0.2), (0.35, 1, "o"), (0.65, 1), (1, 0)), 0),)


def coins(*c):
    return tuple(q for q in c if q)


# ---------------------------------------------------------------- 1-4 everyday

def idle(t, s):
    m = mood(s)
    b = math.sin(TAU * t / (4.0 if m < -0.5 else 2.0))          # the slim one breathes slowly
    e = blink(t, 1.30)
    lively = max(0.0, m)
    tap = lively * max(0.0, math.sin(TAU * t)) ** 2
    left = t % 2.0 < 1.0
    return pose(size=s, sq=1 + (0.012 + 0.010 * lively) * b, bulge=(0.010 + 0.006 * lively) * b,
                jx=0.014 * math.sin(TAU * t / 4.0), foot_lift=(0.045 * tap * left, 0.045 * tap * (not left)), **shut(e))


def look_around(t, s):
    side = key(t, (0.10, 0), (0.30, -1), (0.85, -1), (1.10, 1), (1.65, 1), (1.90, 0))
    body = key(t, (0.18, 0), (0.45, -1), (0.92, -1), (1.25, 1), (1.72, 1), (2.05, 0))
    j = ring(t, 0.42, 1, 7, 6) + ring(t, 1.22, 1, 7, 6)
    e = blink(t, 0.94, 1.76)
    return pose(size=s, look=(side, 0.12 * abs(side)), twist=11 * body, lean=0.055 * body,
                open=max(0.0, 5.5 * abs(j)), jx=0.035 * j, sq=1 - 0.02 * abs(body), **shut(e))


def entry_logged(t, s):
    op = key(t, (0.10, 0), (0.32, 44, "b"), (0.76, 44), (0.86, 0, "i"))
    look = key(t, (0.02, 0), (0.18, 0.95), (0.62, 0.9), (0.82, 0))
    sq = key(t, (0.05, 1), (0.16, 0.95), (0.34, 1.05), (0.80, 1.03), (0.86, 1.0)) - settle(t, 0.86, 0.13)
    nod = hold(t, 1.24, 1.38, 0.12, 0.14) + hold(t, 1.62, 1.74, 0.12, 0.16)
    h = hold(t, 1.16, 1.90, 0.10, 0.12)
    return pose(size=s, open=op, look=(0, look), sq=sq - 0.075 * nod, leany=-0.16 * nod,
                bulge=0.6 * settle(t, 0.90, 0.07), jz=ring(t, 0.88, 0.03), happy=1.0 if t > 1.0 else 0.0,
                smile=REST["smile"] + 3 * h, coins=coins(drop(t, 0.22, s)), cheer=1.4 * hold(t, 0.15, 1.75, 0.2, 0.2),
                stuck=burst(t, 0.98, s, n=3, size=0.20), **shut(h))


def poked(t, s):
    sq = key(t, (0.03, 1), (0.15, 0.74, "o"), (0.24, 0.76), (0.36, 1.12, "o"), (0.46, 1.0)) \
        - ring(t, 0.46, 0.07, 3.4, 5)
    sqz = hold(t, 0.05, 0.27, 0.06, 0.07)
    h = hold(t, 0.62, 1.18, 0.09, 0.12)
    e = max(sqz, h)
    return pose(size=s, sq=sq, squeeze=1.0 if t < 0.5 else 0.0, happy=1.0 if t >= 0.5 else 0.0,
                bulge=0.05 * hold(t, 0.05, 0.22, 0.1, 0.1), tz=arc(t, 0.30, 0.50, 0.06),
                jx=ring(t, 0.34, 0.035, 3.6, 4.5), lean=ring(t, 0.60, 0.03, 1.8, 2.2),
                smile=REST["smile"] + 4 * h, cheer=1.5 * hold(t, 0.45, 1.15, 0.1, 0.15),
                stuck=burst(t, 0.55, s, "heart", 2, 0.35, 0.24, 0.8), **shut(e))


# ---------------------------------------------------------------- 5-8 money

def comfortable(t, s):
    z = arc(t, 0.26, 0.64, 0.33)
    sq = key(t, (0.04, 1), (0.20, 0.86), (0.30, 1.09, "o"), (0.62, 1.03), (0.64, 1.0)) \
        - settle(t, 0.64, 0.17, 3.0, 4.2)
    h = hold(t, 0.14, 1.58, 0.10, 0.14)
    return pose(size=s, tz=z, sq=sq, foot_swing=swing(z), happy=1, smile=REST["smile"] + 4 * h,
                bulge=0.35 * settle(t, 0.68, 0.10, 3.0, 3.6), jz=ring(t, 0.66, 0.05, 3.0, 3.2),
                jx=ring(t, 0.70, 0.045, 2.6, 3.0), cheer=2 * hold(t, 0.12, 1.55, 0.1, 0.15),
                stuck=burst(t, 0.34, s, n=4), **shut(h))


def careful(t, s):
    on = hold(t, 0.05, 2.35, 0.30, 0.30)
    st = (t - 0.40) / 0.45                       # four small steps
    n = int(st) if 0 <= st < 4 else -1
    up = math.sin(math.pi * (st - n)) if n >= 0 else 0.0
    left = up if n in (0, 2) else 0.0
    right = up if n in (1, 3) else 0.0
    tx = key(t, (0.40, 0), (0.85, -0.045), (1.30, -0.09), (1.75, -0.045), (2.20, 0))
    e = blink(t, 1.24)
    return pose(size=s, tx=tx, roll=2.6 * (right - left), tz=0.022 * up, sq=1 - 0.02 * on,
                foot_lift=(0.085 * left, 0.085 * right), foot_swing=(0.18 * left, 0.18 * right),
                look=(key(t, (0.1, 0), (0.45, -0.55), (1.20, -0.55), (1.40, 0.45), (2.15, 0.45), (2.45, 0)),
                      -0.15 * on),
                lidtilt=-0.16 * on, smile=REST["smile"] - 12 * on, brow=(on, 0.0), browtilt=0.5 * on,
                stuck=sweat(t, 0.55, s) + sweat(t, 1.45, s, -1),
                lid=(max(0.30 * on, e),) * 2, low=(max(0.10 * on, e),) * 2)


def _resize(a, b):
    grow = b > a

    def f(t, _):
        if grow:
            k = key(t, (0.34, 0), (0.62, 0.55, "o"), (0.72, 0.50), (0.98, 1, "o"))
            sq = key(t, (0.05, 1), (0.30, 0.93), (0.60, 1.05), (0.72, 1.0), (0.96, 1.05), (1.08, 1.0)) \
                - settle(t, 1.08, 0.07) * (t >= 1.08)
            bulge = 0.055 * (hold(t, 0.42, 0.60, 0.14, 0.14) + hold(t, 0.84, 1.00, 0.12, 0.16)) \
                + ring(t, 1.10, 0.03, 3.2, 4)
            h = hold(t, 1.12, 1.62, 0.10, 0.12)
            look = key(t, (0.04, 0), (0.22, -0.7), (0.95, -0.4), (1.12, 0))
            return pose(size=a + (b - a) * k, sq=sq, bulge=bulge, look=(0, look), happy=1,
                        jz=ring(t, 1.08, 0.03), smile=REST["smile"] + 4 * h, cheer=hold(t, 0.9, 1.5, 0.2, 0.15),
                        stuck=burst(t, 1.06, b, n=4), **shut(h))
        # the air goes out of him: a shiver, a slump and a sigh
        k = key(t, (0.42, 0), (1.00, 1))
        tw = key(t, (0.30, 0), (0.46, -9), (0.62, 9), (0.78, -6), (0.94, 0))
        sq = key(t, (0.05, 1), (0.28, 1.05), (0.62, 1.03), (1.02, 0.88), (1.30, 0.90), (1.52, 1.0))
        c = hold(t, 0.34, 0.90, 0.10, 0.12)
        low = hold(t, 0.95, 1.40, 0.15, 0.15)
        return pose(size=a + (b - a) * k, sq=sq, twist=tw, squeeze=1.0 if t < 1.0 else 0.0, look=(0, -0.55 * low),
                    bits=breath(t, 0.72, b) + breath(t, 0.82, b, -1, 0.22),
                    smile=REST["smile"] - 6 * low, **shut(c))
    return f


# ---------------------------------------------------------------- 9-13 moments

def big_purchase(t, s):
    D, C = mouth(s)
    op = key(t, (0.12, 0), (0.24, 42, "o"), (0.42, 40), (0.54, 0, "i"))
    fly = []
    if 0.20 < t < 0.66:
        k = (t - 0.20) / 0.46
        fly = [(1.12 * k, -(0.84 * D) - 0.42 * _s(k / 0.28), C - 0.15 + 1.95 * k - 0.95 * k * k, 30 + 500 * k,
                20 + 60 * k, key(t, (0.20, 0.75), (0.30, 1), (0.52, 1), (0.66, 0, "i")), 1)]
    fl = hold(t, 0.18, 1.12, 0.10, 0.20)
    shake = 0.020 * math.sin(TAU * 9 * t) * hold(t, 0.55, 0.98, 0.08, 0.15)
    peek = _s((t - 1.18) / 0.10)                     # one eye opens first
    both = _s((t - 1.62) / 0.12)
    v = hold(t, 0.19, 3, 0.07)
    l, r = v * (1 - both), v * (1 - peek)
    sq = key(t, (0.02, 1), (0.12, 0.93), (0.24, 1.10, "o"), (0.40, 0.86), (1.10, 0.87), (1.34, 1.0)) \
        - ring(t, 0.54, 0.05)
    return pose(size=s, open=op, sq=sq, lean=-0.10 * fl, jx=shake, tx=shake * 0.7,
                squeeze=1 - both, lid=(l, r), low=(l, r), smile=REST["smile"] - 4 * fl,
                look=(key(t, (1.10, 0.9), (1.60, 0.9), (1.78, 0)) if t > 0.9 else 0.0,
                      0.6 * hold(t, 1.0, 1.6, 0.1, 0.15)), coins=tuple(fly), brow=(fl, 0.6 * fl), browtilt=0.6 * fl,
                stuck=sweat(t, 0.42, s, -1, 1.2) + sweat(t, 0.95, s, 1))


def bill_due(t, s):
    D, C = mouth(s)
    out = key(t, (0.24, 0), (0.44, 1, "b"), (1.86, 1), (2.06, 0, "i"))
    op = key(t, (0.14, 0), (0.28, 21, "o"), (0.42, 15), (1.90, 15), (2.10, 0, "i"))
    slip = None
    if out > 0.01:
        # the round one has a deeper mouth, so his slip starts further out
        far = 0.62 * D + 0.10 * max(0.0, 2 * s - 1)
        slip = (0.40 * dims(s)["W"], -far, C - 0.17, 22, 6 + ring(t, 0.44, 16, 2.6, 3), out)
    pk = hold(t, 0.62, 1.72, 0.20, 0.18)
    a = hold(t, 0.30, 0.52, 0.08, 0.10)
    e = blink(t, 1.18)
    sq = 1 + 0.05 * a - 0.035 * pk - settle(t, 2.10, 0.06) * (t >= 2.10)
    return pose(size=s, open=op, sq=sq, slip=slip, look=(0.62 * pk, -0.75 * pk + 0.3 * a),
                leany=-0.05 * pk, lean=-0.05 * pk,
                lid=(max(0.18 * pk, e),) * 2, low=(e, e), brow=(hold(t, 0.35, 1.9, 0.2, 0.2), 0.4), browtilt=0.35 * pk)


def payday(t, s):
    xs = (-0.10, 0.42, -0.46, 0.20, -0.30, 0.38, 0.0)
    rain = [drop(t, 0.18 + 0.17 * i, s, x, 0.40, 20 + 50 * i, i % 3 != 1, 2.30 - 0.04 * (i % 2), 0.08)
            for i, x in enumerate(xs)]
    op = key(t, (0.08, 0), (0.28, 44, "b"), (1.62, 44), (1.72, 0, "i"))
    up = key(t, (0.02, 0), (0.18, 0.95), (1.55, 0.9), (1.70, 0))
    gulp = sum(ring(t, 0.62 + 0.17 * i, 0.022, 5, 9) for i in range(len(xs)))
    sway = 0.045 * math.sin(TAU * (t - 0.3) / 0.68) * hold(t, 0.3, 1.45, 0.15, 0.15)
    z = arc(t, 1.96, 2.44, 0.30)
    sq = key(t, (0.05, 1), (0.16, 0.95), (0.32, 1.03), (1.62, 1.03), (1.72, 0.90), (1.80, 0.95),
             (1.92, 0.85), (2.02, 1.08, "o"), (2.42, 1.03), (2.44, 1.0)) - gulp - settle(t, 2.44, 0.15, 3, 4.6)
    yaw = 360 * key(t, (1.95, 0), (2.44, 1))
    h = hold(t, 1.78, 2.98, 0.08, 0.14)
    return pose(size=s, open=op, look=(0, up), sq=sq, lean=sway, jx=0.5 * sway + ring(t, 2.46, 0.045, 2.6, 3.2),
                bulge=0.02 * hold(t, 0.7, 1.7, 0.6, 0.3) + 0.4 * settle(t, 2.48, 0.08, 3, 4),
                tz=z, yaw=yaw if yaw < 359.9 else 0.0, foot_swing=swing(z), happy=1.0 if t > 1.7 else 0.0,
                smile=REST["smile"] + 4 * h, coins=coins(*rain), cheer=2 * hold(t, 0.08, 2.9, 0.2, 0.2),
                stuck=burst(t, 2.46, s, n=4, size=0.30), **shut(h))


def money_back(t, s):
    D, C = mouth(s)
    c = []
    if 0.08 < t < 1.08:
        x = key(t, (0.08, 1.08), (0.24, 1.08), (0.52, 0.90, "l"), (1.08, 0.02, "l"))
        base = key(t, (0.24, 0.25), (0.52, 0.25), (1.08, C - 0.30, "l"))
        z = base + arc(t, 0.24, 0.52, 0.30) + arc(t, 0.52, 1.08, 1.15)
        y = key(t, (0.08, -(D + 0.22)), (0.84, -(D + 0.27)), (1.08, -(0.42 * D), "i"))
        c = [(x, y, z, 15 + 25 * math.sin(6 * t), 8, key(t, (0.08, 0), (0.22, 0.95, "b"), (0.9, 0.95), (1.08, 0.8)), 1)]
    op = key(t, (0.62, 0), (0.80, 42, "o"), (1.06, 42), (1.16, 0, "i"))
    lx = key(t, (0.10, 0), (0.24, 1), (0.62, 0.9), (0.92, 0.1), (1.05, 0))
    ly = key(t, (0.10, 0), (0.24, -0.75), (0.50, -0.6), (0.78, 0.95), (0.98, 0.7), (1.08, 0))
    h = hold(t, 1.28, 1.92, 0.09, 0.13)
    sq = key(t, (0.55, 1), (0.66, 0.94), (0.82, 1.05), (1.14, 1.02), (1.16, 1.0)) - settle(t, 1.16, 0.14)
    z = arc(t, 1.42, 1.64, 0.09)
    return pose(size=s, open=op, look=(lx, ly), twist=7 * key(t, (0.14, 0), (0.34, 1), (0.66, 1), (0.86, 0)),
                sq=sq - 0.05 * hold(t, 1.32, 1.36, 0.06, 0.06) - settle(t, 1.64, 0.05) * (t >= 1.64),
                tz=z, foot_swing=swing(z), jz=ring(t, 1.18, 0.03), happy=1.0 if t > 1.1 else 0.0,
                smile=REST["smile"] + 4 * h, coins=tuple(c), cheer=1.6 * hold(t, 0.5, 1.8, 0.4, 0.15),
                stuck=burst(t, 1.20, s, "heart", 3, 0.4, 0.24), **shut(h))


def welcome_back(t, s):
    doze = hold(t, 0.05, 0.86, 0.34, 0.14)
    yawn = hold(t, 1.16, 1.62, 0.22, 0.20)
    z = arc(t, 2.10, 2.44, 0.26)
    h = hold(t, 1.98, 2.86, 0.09, 0.13)
    one = _s((t - 0.92) / 0.10) * 0.75              # right eye opens first
    two = _s((t - 1.06) / 0.10)
    l = max(doze if t < 0.88 else 1 - two, yawn, h)
    r = max(doze if t < 0.88 else 1 - max(one, two), yawn, h)
    if t < 0.6:
        l = r = doze
    sq = 1 - 0.075 * doze + 0.15 * yawn \
        + key(t, (1.90, 0), (2.04, -0.13), (2.14, 0.08, "o"), (2.42, 0.02), (2.44, 0)) - settle(t, 2.44, 0.14, 3, 4.8)
    return pose(size=s, sq=sq, lean=0.05 * doze + 0.05 * math.sin(TAU * (t - 1.16) / 0.8) * yawn,
                roll=2.5 * doze, open=26 * yawn, tz=z, foot_swing=swing(z),
                foot_out=(yawn, yawn), happy=1.0 if t > 1.8 else 0.0, squeeze=0.0,
                jx=ring(t, 2.46, 0.03, 2.8, 4), smile=REST["smile"] + 4 * h - 3 * doze,
                lid=(l, r), low=(l, r), cheer=1.6 * hold(t, 1.85, 2.8, 0.2, 0.15), stuck=burst(t, 2.12, s, n=3))


def quiet(t, s):
    b = math.sin(TAU * t / 3.0)
    soft = _s(t / 0.9) * (1 - _s((t - 5.1) / 0.9))
    e = blink(t, 3.10)
    # calm in every size: not sad when slim, and not merry when round
    return pose(size=s, sq=1 + 0.011 * b, bulge=0.009 * b, look=(0, -0.10 * soft), lidtilt=-0.10 * soft,
                cheer=-0.9 * mood(s), lid=(max(0.20 * soft, e),) * 2, low=(max(0.10 * soft, e),) * 2)


# ---------------------------------------------------------------- 15-17 extras

def goal_reached(t, s):
    z = arc(t, 0.26, 0.70, 0.38)
    proud = hold(t, 0.92, 1.92, 0.22, 0.20)
    h = hold(t, 0.16, 1.94, 0.10, 0.14)
    sq = key(t, (0.04, 1), (0.20, 0.84), (0.30, 1.10, "o"), (0.68, 1.03), (0.70, 1.0)) \
        - settle(t, 0.70, 0.15, 3.1, 6.0) + 0.045 * proud
    sp = None
    if 0.98 < t < 1.78:
        sp = (key(t, (0.98, 0), (1.18, 1, "b"), (1.34, 0.86), (1.50, 1.0), (1.78, 0, "i")), 55 * (t - 0.98))
    return pose(size=s, tz=z, sq=sq, foot_swing=swing(z), bulge=0.03 * proud, leany=0.06 * proud, happy=1,
                smile=REST["smile"] + 5 * h, sparkle=sp, jz=ring(t, 0.72, 0.03, 3, 5), cheer=2 * hold(t, 0.1, 1.9, 0.1, 0.15),
                stuck=burst(t, 0.34, s, n=4, size=0.30) + burst(t, 1.10, s, "heart", 2, 0.4, 0.26), **shut(h))


def coin_count(t, s):
    D, C = mouth(s)
    sh = hold(t, 0.16, 0.80, 0.10, 0.10) + hold(t, 1.04, 1.44, 0.08, 0.10)
    w = math.sin(TAU * 4.5 * (t - 0.10)) * sh
    op = key(t, (0.88, 0), (1.02, 25, "o"), (1.48, 25), (1.60, 0, "i"))
    c = []
    if 0.90 < t < 1.60:
        for i, x in enumerate((-0.40, 0.02, 0.42)):
            k = abs(math.sin(TAU * 2.6 * (t - 0.9) + i * 1.1))
            c.append((x * D / 0.75, -0.60 * D, C - 0.24 + 0.17 * k, 25 * (i - 1), 14, 0.9, i != 1))
    h = hold(t, 0.14, 0.80, 0.09, 0.10) + hold(t, 1.62, 2.04, 0.08, 0.12)
    sq = 1 - 0.03 * sh - settle(t, 1.60, 0.10) * (t >= 1.60)
    return pose(size=s, tx=0.045 * w, roll=3.4 * w, jx=-0.05 * w, sq=sq, open=op, happy=1,
                look=(0, -0.8 * hold(t, 0.92, 1.46, 0.10, 0.12)), coins=tuple(c),
                smile=REST["smile"] + 3 * h, cheer=1.3 * hold(t, 0.12, 1.95, 0.15, 0.15), **shut(min(h, 1)))


def sleeping(t, s):
    b = 0.5 - 0.5 * math.cos(TAU * t / 4.0)
    return pose(size=s, sq=0.925 + 0.032 * b, bulge=0.022 + 0.016 * b, lean=0.05, roll=2.5,
                smile=REST["smile"] - 3, cheer=-0.8 * mood(s) if s < 0.5 else 0.0,
                bits=(("puff", dims(s)["ex"] + 0.44, -(dims(s)["D"] + 0.2), dims(s)["H"] + 0.10, 0.16 + 0.12 * b, 0),), **shut(1.0))


# ---------------------------------------------------------------- what he does when nothing happens, by size

def sigh(t, s):
    """Slim: fills up with air, lets it all go and sinks down."""
    sq = key(t, (0.10, 1), (0.70, 1.09), (0.95, 1.08), (1.45, 0.84), (2.25, 0.86), (2.60, 1.0))
    low = hold(t, 1.05, 2.2, 0.30, 0.25)
    e = max(hold(t, 1.0, 1.45, 0.18, 0.2), blink(t, 2.0))
    return pose(size=s, sq=sq, look=(0, 0.35 * hold(t, 0.2, 0.9, 0.3, 0.2) - 0.7 * low), leany=-0.05 * low,
                smile=REST["smile"] - 5 * low, bits=breath(t, 1.02, s, 1, 0.34) + breath(t, 1.30, s, 1, 0.22), **shut(e))


def moth(t, s):
    """Slim: opens up, and only a moth comes out."""
    D, C = mouth(s)
    op = key(t, (0.15, 0), (0.45, 40, "o"), (1.35, 36), (1.60, 0, "i"))
    k = (t - 0.50) / 2.05
    fly, lx, ly = None, 0.0, 0.0
    if 0 < k < 1:
        x = 0.16 + 0.95 * k + 0.16 * math.sin(11 * k)
        z = C + 0.02 + 1.25 * k ** 0.8 + 0.10 * math.sin(17 * k)
        fly = (x, -(0.45 * D + 0.55 * min(1, 4 * k)), z, 38 + 34 * math.sin(TAU * 7 * t), 14 * math.sin(9 * k),
               key(k, (0, 0.3), (0.10, 1), (0.86, 1), (1, 0)))
        lx, ly = 0.75 * min(1, 2.4 * k), min(0.9, 1.6 * k)
    back = 1 - _s((t - 2.35) / 0.25)
    sad = hold(t, 1.9, 2.75, 0.3, 0.2)
    return pose(size=s, open=op, look=(lx * back, ly * back - 0.5 * sad * (1 - back)), moth=fly,
                sq=key(t, (0.05, 1), (0.16, 0.95), (0.45, 1.05), (1.58, 1.02), (1.62, 0.95), (1.8, 1.0)) - 0.05 * sad,
                brow=(1.0, 0.7 * hold(t, 0.5, 2.0, 0.2, 0.3)), eye=1 + 0.12 * hold(t, 0.55, 1.9, 0.15, 0.2),
                lid=(blink(t, 2.45),) * 2, low=(blink(t, 2.45),) * 2)


def one_coin(t, s):
    """Slim: shakes himself, and one small coin hops about inside."""
    D, C = mouth(s)
    sh = hold(t, 0.12, 0.72, 0.10, 0.10)
    w = math.sin(TAU * 5 * (t - 0.1)) * sh
    op = key(t, (0.80, 0), (0.98, 30, "o"), (1.90, 30), (2.05, 0, "i"))
    c = ()
    if 0.84 < t < 2.05:
        c = ((0.02, -0.62 * D, C - 0.22 + arc(t, 1.0, 1.28, 0.34) + arc(t, 1.28, 1.44, 0.10), 200 * max(0, min(1, (t - 1.0) / 0.28)), 12, 0.72, 0),)
    hug = hold(t, 2.05, 2.5, 0.12, 0.15)
    return pose(size=s, tx=0.04 * w, roll=3 * w, open=op, coins=c, look=(0, -0.8 * hold(t, 0.95, 1.85, 0.12, 0.15)),
                sq=1 - 0.03 * sh - settle(t, 2.05, 0.08) * (t >= 2.05), brow=(1.0, 0.5), cheer=0.9 * hug,
                stuck=burst(t, 2.02, s, "heart", 1, 0.2, 0.24, 0.6), happy=1.0 if t > 1.9 else 0.0, **shut(hug))


def hum(t, s):
    """Normal: sways, taps a foot and hums."""
    on = hold(t, 0.15, 2.9, 0.3, 0.3)
    w = math.sin(TAU * (t - 0.15) / 1.1) * on
    tap = max(0.0, math.sin(TAU * (t - 0.15) / 0.55)) * on
    e = hold(t, 0.35, 2.75, 0.15, 0.15)
    return pose(size=s, lean=0.085 * w, jx=-0.03 * w, roll=1.6 * w, sq=1 + 0.018 * math.cos(TAU * (t - 0.15) / 0.55) * on - 0.018 * on,
                foot_lift=(0.0, 0.07 * tap), foot_swing=(0.0, 0.14 * tap), happy=1, smile=REST["smile"] + 4 * on,
                cheer=0.6 * on, stuck=notes(t, 0.35, 2.4, s), **shut(e))


def stretch(t, s):
    """Normal: a long stretch, a shiver and a satisfied look."""
    up = hold(t, 0.35, 1.25, 0.35, 0.16)
    shiver = 0.010 * math.sin(TAU * 11 * t) * hold(t, 0.75, 1.20, 0.1, 0.1)
    h = hold(t, 1.55, 2.05, 0.1, 0.14)
    sq = key(t, (0.05, 1), (0.28, 0.90), (0.70, 1.17), (1.25, 1.18), (1.42, 0.92, "i"), (1.60, 1.0)) - ring(t, 1.60, 0.04)
    return pose(size=s, sq=sq, tx=shiver, foot_out=(up, up), leany=0.07 * up, open=5 * up,
                squeeze=1.0 if t < 1.4 else 0.0, happy=1.0 if t >= 1.4 else 0.0,
                smile=REST["smile"] + 4 * h, cheer=0.5 * h, **shut(max(up, h)))


def bounce(t, s):
    """Round: three merry hops, higher each time."""
    z = arc(t, 0.22, 0.52, 0.14) + arc(t, 0.66, 1.02, 0.22) + arc(t, 1.18, 1.66, 0.36)
    sq = key(t, (0.05, 1), (0.18, 0.88), (0.28, 1.06, "o"), (0.52, 1.0), (0.60, 0.86), (0.72, 1.07, "o"), (1.02, 1.0),
             (1.11, 0.83), (1.25, 1.10, "o"), (1.64, 1.03), (1.66, 1.0)) - settle(t, 1.66, 0.14, 3, 4.6)
    h = hold(t, 1.16, 2.05, 0.08, 0.14)
    return pose(size=s, tz=z, sq=sq, foot_swing=swing(z), happy=1, jz=ring(t, 1.68, 0.05, 3, 3.2),
                lean=0.05 * math.sin(TAU * t / 0.96) * hold(t, 0.3, 1.5, 0.2, 0.2), smile=REST["smile"] + 4 * h,
                stuck=burst(t, 1.24, s, n=4, size=0.24), **shut(h))


def jingle(t, s):
    """Round: a wiggle that makes the coins inside jump and ring."""
    D, C = mouth(s)
    on = hold(t, 0.12, 1.95, 0.12, 0.2)
    w = math.sin(TAU * 2.2 * (t - 0.12)) * on
    op = key(t, (0.20, 0), (0.36, 27, "o"), (1.85, 27), (2.0, 0, "i"))
    c = []
    if 0.24 < t < 2.0:
        for i, x in enumerate((-0.58, -0.28, 0.04, 0.34, 0.60)):
            k = abs(math.sin(TAU * 1.1 * (t - 0.2) + i * 1.3))
            c.append((x * 0.9, -0.60 * D, C - 0.20 + 0.40 * k, 40 * (i - 2) + 60 * k, 14, 0.92, i % 2))
    h = hold(t, 0.25, 2.2, 0.12, 0.14)
    return pose(size=s, tx=0.05 * w, roll=3.6 * w, jx=-0.07 * w, sq=1 + 0.02 * abs(w) - settle(t, 2.0, 0.09) * (t >= 2.0),
                open=op, coins=tuple(c), foot_lift=(0.06 * max(0, w), 0.06 * max(0, -w)), happy=1, smile=REST["smile"] + 4 * h,
                stuck=notes(t, 0.4, 1.8, s, 0.45), **shut(h))


def strut(t, s):
    """Round: stamps his feet proudly and winks."""
    st = (t - 0.20) / 0.26
    n = int(st) if 0 <= st < 6 else -1
    up = math.sin(math.pi * (st - n)) if n >= 0 else 0.0
    l, r = (up, 0.0) if n % 2 == 0 else (0.0, up)
    wink = hold(t, 1.95, 2.30, 0.08, 0.12)
    puff = hold(t, 1.80, 2.35, 0.15, 0.2)
    return pose(size=s, roll=2.4 * (r - l), tz=0.02 * up, foot_lift=(0.11 * l, 0.11 * r), foot_swing=(0.2 * l, 0.2 * r),
                jz=-0.03 * up, sq=1 + 0.04 * puff, bulge=0.03 * puff, leany=0.05 * puff, happy=1, brow=(puff, 0.5), browtilt=-0.3 * puff,
                smile=REST["smile"] + 4 * puff, lid=(0.0, wink), low=(0.0, wink), stuck=burst(t, 2.0, s, n=1, far=0.1, size=0.34, up=0.34))


# ---------------------------------------------------------------- more that he answers to

def budget_low(t, s):
    """A budget is nearly used up: looks inside, then at you."""
    D, C = mouth(s)
    op = key(t, (0.12, 0), (0.32, 24, "o"), (1.15, 24), (1.28, 0, "i"))
    down = hold(t, 0.30, 1.10, 0.15, 0.12)
    on = hold(t, 0.20, 2.3, 0.2, 0.2)
    c = (((0.0, -0.60 * D, C - 0.26, 10, 14, 0.85, 1),) if 0.14 < t < 1.28 else ())
    shake = math.sin(TAU * 2.2 * (t - 1.35)) * hold(t, 1.38, 2.10, 0.1, 0.15)
    return pose(size=s, open=op, coins=c, look=(0.5 * shake * 0, -0.9 * down), twist=8 * shake, sq=1 - 0.04 * down,
                leany=-0.06 * down, brow=(on, 0.5 * on), browtilt=0.5 * on, smile=REST["smile"] - 13 * on,
                stuck=sweat(t, 1.15, s, 1, 1.15), lid=(blink(t, 1.30),) * 2, low=(blink(t, 1.30),) * 2)


def bill_paid(t, s):
    """A bill is done: swallows the slip whole, and is pleased."""
    D, C = mouth(s)
    op = key(t, (0.05, 0), (0.22, 34, "o"), (0.66, 34), (0.78, 0, "i"))
    k = (t - 0.12) / 0.58
    slip = None
    if 0 < k < 1:
        slip = (0.10 * (1 - k), -(D + 0.30) + 0.55 * D * k ** 2, C + 0.55 - 0.72 * k ** 2, 10 * (1 - k), 8 + 50 * k, key(k, (0, 0), (0.25, 1, "b"), (0.8, 0.9), (1, 0.4)))
    munch = math.sin(TAU * 3.4 * (t - 0.80)) * hold(t, 0.84, 1.36, 0.06, 0.1)
    h = hold(t, 0.80, 2.0, 0.10, 0.14)
    nod = hold(t, 1.50, 1.64, 0.12, 0.14)
    return pose(size=s, open=op, slip=slip, look=(0, 0.6 * hold(t, 0.05, 0.6, 0.12, 0.1)),
                sq=1 - settle(t, 0.78, 0.10) * (0.78 <= t < 0.84) + 0.045 * munch - 0.07 * nod, bulge=0.035 * abs(munch), leany=-0.14 * nod,
                happy=1.0 if t > 0.7 else 0.0, smile=REST["smile"] + 4 * h, cheer=1.5 * hold(t, 0.1, 1.95, 0.15, 0.15),
                stuck=burst(t, 1.42, s, n=3, size=0.24), **shut(h))


def loan_done(t, s):
    """A loan is paid back: a great sigh of relief, then a leap."""
    z = arc(t, 1.52, 2.04, 0.42)
    rest = hold(t, 0.55, 1.15, 0.2, 0.15)
    sq = key(t, (0.05, 1), (0.50, 1.10), (0.80, 0.86), (1.20, 0.90), (1.36, 0.82), (1.58, 1.12, "o"), (2.02, 1.03), (2.04, 1.0)) \
        - settle(t, 2.04, 0.16, 3, 4.6)
    h = hold(t, 1.34, 2.65, 0.1, 0.15)
    yaw = 360 * key(t, (1.52, 0), (2.04, 1))
    return pose(size=s, tz=z, sq=sq, foot_swing=swing(z), yaw=yaw if 0 < yaw < 359.9 else 0.0, bits=breath(t, 0.52, s, 1, 0.34),
                happy=1, smile=REST["smile"] + 4 * max(h, rest), cheer=2 * hold(t, 0.3, 2.6, 0.3, 0.2),
                stuck=burst(t, 2.04, s, n=4, size=0.32) + burst(t, 2.10, s, "heart", 3, 0.35, 0.24, 0.7, 0.15), **shut(max(h, rest)))


def dizzy(t, s):
    """Poked too often: his eyes turn round and round."""
    on = hold(t, 0.12, 2.15, 0.15, 0.2)
    a = TAU * t / 0.9
    sh = hold(t, 2.15, 2.45, 0.06, 0.1)
    x, y, z = head(s)
    ring_ = tuple(("star", (dims(s)["ex"] + 0.10) * math.cos(a + i * TAU / 3), y - 0.10 * math.sin(a + i * TAU / 3),
                   z + 0.36 + 0.10 * math.sin(a + i * TAU / 3), 0.22 * on, 30 * i) for i in range(3))
    return pose(size=s, lean=0.11 * math.cos(a) * on, leany=0.08 * math.sin(a) * on, roll=3 * math.cos(a) * on,
                dizzy=on, spin=-520 * t, sq=1 - 0.05 * on, open=7 * on, brow=(on, 0.5 * on), browtilt=0.4 * on,
                smile=REST["smile"] - 16 * on, twist=10 * math.sin(TAU * 6 * t) * sh, stuck=ring_, **shut(sh))


def squish(t, s):
    """Held down: flat as a pancake, and then up again like a spring."""
    dn = hold(t, 0.0, 0.95, 0.22, 0.07)
    # Round he would leave the picture any higher.
    z = arc(t, 1.02, 1.46, 0.34 if s < ROUND else 0.12)
    sq = key(t, (0.0, 1), (0.25, 0.64, "o"), (0.95, 0.62), (1.10, 1.20, "o"), (1.44, 1.02), (1.46, 1.0)) - settle(t, 1.46, 0.16, 3, 4)
    h = hold(t, 1.05, 2.05, 0.08, 0.14)
    return pose(size=s, sq=sq, tz=z, foot_swing=swing(z), foot_out=(dn, dn), squeeze=1.0 if t < 1.0 else 0.0,
                jx=0.012 * math.sin(TAU * 10 * t) * dn, happy=1.0 if t >= 1.0 else 0.0, jz=ring(t, 1.48, 0.05, 3, 3.2),
                smile=REST["smile"] + 4 * h, cheer=1.4 * hold(t, 1.0, 2.0, 0.1, 0.15),
                bits=breath(t, 0.06, s, 1, 0.24) + breath(t, 0.06, s, -1, 0.24), stuck=burst(t, 1.10, s, n=3), **shut(max(dn, h)))


def morning(t, s):
    """Early in the day: a big yawn, and then wide awake."""
    yawn = hold(t, 0.35, 1.15, 0.35, 0.25)
    wake = hold(t, 1.55, 2.3, 0.10, 0.2)
    sq = 1 - 0.05 * hold(t, 0.05, 0.25, 0.1, 0.1) + 0.13 * yawn + key(t, (1.42, 0), (1.54, -0.09), (1.66, 0.06, "o"), (1.80, 0))
    lid = max(0.35 * (1 - _s((t - 1.5) / 0.1)) * _s(t / 0.2), yawn, blink(t, 1.90))
    return pose(size=s, sq=sq, open=30 * yawn, leany=0.07 * yawn, foot_out=(yawn, yawn), lean=0.04 * math.sin(TAU * t / 0.9) * yawn,
                lid=(lid, lid), low=(max(yawn, blink(t, 1.90)),) * 2, eye=1 + 0.10 * wake, brow=(wake, wake), cheer=1.0 * hold(t, 1.5, 2.4, 0.1, 0.2),
                stuck=sweat(t, 0.95, s, 1, 0.8) + burst(t, 1.58, s, n=3, size=0.22))


def drowsy(t, s):
    """Late at night: nods off, catches himself, and blinks."""
    nod = key(t, (0.10, 0), (1.10, 1), (1.22, 1), (1.34, 0, "o"))
    lid = max(key(t, (0.05, 0), (1.05, 0.95), (1.24, 0.95), (1.32, 0)), 0.45 * hold(t, 1.9, 2.5, 0.35, 0.2), blink(t, 1.62))
    jolt = ring(t, 1.30, 0.06, 4, 5)
    return pose(size=s, sq=1 - 0.10 * nod + jolt, lean=0.09 * nod, roll=3 * nod, leany=-0.05 * nod, lid=(lid, lid),
                low=(max(0.3 * nod, blink(t, 1.62)),) * 2, look=(0, -0.5 * nod), eye=1 + 0.12 * hold(t, 1.34, 1.75, 0.05, 0.2),
                brow=(hold(t, 1.32, 1.8, 0.06, 0.2), 0.8), bits=breath(t, 0.45, s, 1, 0.26))


def watch(t, s):
    """Follows what you type below him with his eyes."""
    on = hold(t, 0.05, 3.5, 0.20, 0.25)
    x = key(t, (0.3, -0.5), (0.9, 0.0), (1.2, -0.1), (1.9, 0.6), (2.2, -0.5), (3.1, 0.4))
    e = blink(t, 1.05, 2.15)
    return pose(size=s, look=(x * on, -0.95 * on), lean=0.05 * x * on, leany=-0.08 * on, sq=1 - 0.02 * on,
                brow=(on, 0.5), cheer=0.5 * on, **shut(e))


# name: (motion, seconds, loops, seconds of the still picture)
CLIPS = {
    "idle": (idle, 4.0, True, 0.5),
    "look_around": (look_around, 2.2, False, 0.62),
    "entry_logged": (entry_logged, 2.1, False, 0.64),
    "poked": (poked, 1.5, False, 0.95),
    "comfortable": (comfortable, 1.9, False, 0.45),
    "careful": (careful, 2.7, False, 0.80),
    "big_purchase": (big_purchase, 2.0, False, 0.33),
    "bill_due": (bill_due, 2.5, False, 1.00),
    "payday": (payday, 3.2, False, 0.90),
    "money_back": (money_back, 2.1, False, 0.84),
    "welcome_back": (welcome_back, 3.0, False, 2.27),
    "quiet": (quiet, 6.0, True, 1.5),
    "goal_reached": (goal_reached, 2.2, False, 1.24),
    "coin_count": (coin_count, 2.2, False, 1.22),
    "sleeping": (sleeping, 4.0, True, 1.0),
    "sigh": (sigh, 2.8, False, 1.55),
    "moth": (moth, 3.1, False, 1.15),
    "one_coin": (one_coin, 2.8, False, 1.14),
    "hum": (hum, 3.5, False, 1.30),
    "stretch": (stretch, 2.3, False, 1.00),
    "bounce": (bounce, 2.5, False, 1.42),
    "jingle": (jingle, 2.5, False, 0.90),
    "strut": (strut, 2.7, False, 2.15),
    "budget_low": (budget_low, 2.7, False, 1.60),
    "bill_paid": (bill_paid, 2.3, False, 1.66),
    "loan_done": (loan_done, 3.0, False, 2.34),
    "dizzy": (dizzy, 2.8, False, 1.10),
    "squish": (squish, 2.4, False, 0.60),
    "morning": (morning, 2.7, False, 1.78),
    "drowsy": (drowsy, 3.0, False, 0.95),
    "watch": (watch, 4.0, False, 1.00),
}
RESIZE = {
    "rounder_slim_to_normal": (SLIM, NORMAL),
    "rounder_normal_to_round": (NORMAL, ROUND),
    "slimmer_round_to_normal": (ROUND, NORMAL),
    "slimmer_normal_to_slim": (NORMAL, SLIM),
}
for _n, (_a, _b) in RESIZE.items():
    CLIPS[_n] = (_resize(_a, _b), 1.8, False, 1.35)

ONLY = {
    "sigh": ("slim",), "moth": ("slim",), "one_coin": ("slim",),
    "hum": ("normal",), "stretch": ("normal",),
    "bounce": ("round",), "jingle": ("round",), "strut": ("round",),
}

STEP = 0.05                 # 20 pictures a second
SLOW = 0.10                 # 10 a second is enough for slow breathing
BLINKS = {"idle": (1.20, 1.60), "quiet": (3.00, 3.40)}


def sizes(name):
    """The sizes a clip is made for. Each size has resting moves of its own."""
    return ONLY.get(name, ("slim", "normal", "round"))


def times(name):
    """When each picture is taken and how long it stays, in milliseconds."""
    _, dur, loop, _ = CLIPS[name]
    out, ms, end = [], 0, round(dur * 1000)
    while ms < end:
        a, b = BLINKS.get(name, (9, 9))
        step = SLOW if loop and not a * 1000 <= ms < b * 1000 else STEP
        out.append((ms / 1000, round(step * 1000)))
        ms += round(step * 1000)
    return out


def at(name, t, size):
    """The pose, with a guaranteed return to rest at the end of a clip."""
    fn, dur, loop, _ = CLIPS[name]
    if name in RESIZE:
        a, b = RESIZE[name]
        end = b
        if t <= 0:
            return pose(size=a)
    else:
        end = size
        if t <= 0 and not loop:
            return pose(size=size)
    p = fn(t, size)
    if not loop:
        k = _s((t - (dur - 0.25)) / 0.20)
        if k >= 1 - 1e-9:
            return pose(size=end)
        if k > 0:
            for q, r in pose(size=end).items():
                if isinstance(r, float):
                    p[q] = p[q] + (r - p[q]) * k if q not in ("happy", "squeeze") else p[q]
                elif isinstance(r, tuple) and len(r) == 2:
                    p[q] = tuple(v + (w - v) * k for v, w in zip(p[q], r))
    return p


def jobs():
    """Every file to make: (file name, clip, size)."""
    out = []
    for n in CLIPS:
        if n in RESIZE:
            out.append((f"gama_{n}", n, None))
        else:
            out += [(f"gama_{n}_{k}", n, SIZES[k]) for k in sizes(n)]
    return out
