"""Gama-chan, the frog coin pouch.

He is built from plain maths, not from a saved Blender file: every part is a
mesh whose points are worked out again for each frame from one `pose`
dictionary. The same code makes all three sizes, so nothing can drift apart.

Axes: x = right, -y = towards the camera, z = up. The floor is z = 0.
"""
import math

import bmesh
import bpy
import numpy as np

SLIM, NORMAL, ROUND = 0.0, 0.5, 1.0
SIZES = {"slim": SLIM, "normal": NORMAL, "round": ROUND}

# Colours from SPEC.md section 5, with one lit and one shaded tone each.
PINE = "#0B5C43"      # his shaded side
LIT = "#2B7551"
FROG = "#2F8449"
FROG_LIT = "#4CAB66"  # small bright accents only
PAPER = "#F6F8F5"
PAPER_SHADE = "#C9D8CC"
THREAD = "#D5EBD6"
LINING = "#8E353B"
INK = "#07211A"
SILVER = ("#8E9BA0", "#CBD4D6", "#FFFFFF")
GOLD = ("#9C7A38", "#D0AC5C", "#F2DFA6")
TAU = 2 * math.pi
LINE = 0.018       # thickness of the ink outline

BLUSH = "#D98277"
WATER = ("#8FC6DA", "#D3EEF6")
HEART = "#E0697A"

MAX_COINS = 12
MAX_BITS = 4       # of each shape at once
BASE = 0.10       # height of his underside; the feet reach the floor

REST = dict(
    size=NORMAL,
    # body
    sq=1.0,        # height scale from the floor (below 1 = squashed)
    bulge=0.0,     # belly pushed out, for breathing and puffing
    lean=0.0,      # top moves sideways
    leany=0.0,     # top moves back (+) or towards the camera (-)
    jx=0.0,        # belly wobble sideways
    jz=0.0,        # belly wobble up and down
    twist=0.0,     # degrees, top against bottom
    roll=0.0,      # degrees, tips sideways on the floor
    yaw=0.0,       # degrees, turns around
    tx=0.0, ty=0.0, tz=0.0,
    # clasp
    open=0.0,      # degrees the lid is lifted
    smile=13.0,    # degrees the clasp dips in the middle, before his mood is added
    crook=0.0,     # degrees the clasp hangs to one side
    # mood: slim is miserable, normal is calm and round is full of energy. This lifts it (+) or lowers it (-)
    cheer=0.0,
    # eyes
    look=(0.0, 0.0),
    lid=(0.0, 0.0),    # upper eyelid, left and right on screen: 0 open, 1 shut
    low=(0.0, 0.0),    # lower eyelid
    happy=0.0,         # shut eyes curve up
    squeeze=0.0,       # shut eyes become > <
    lidtilt=0.0,
    eye=1.0,
    brow=(0.0, 0.0),   # how much the brows show, and how high they are
    browtilt=0.0,      # + inner ends up, worried. - inner ends down, firm
    blush=0.0,
    dizzy=0.0,         # eyes become turning spirals
    spin=0.0,
    # feet, left and right on screen
    foot_lift=(0.0, 0.0),
    foot_swing=(0.0, 0.0),   # 0 resting, 1 hanging straight down
    foot_out=(0.0, 0.0),
    shadow=1.0,
    # props: each coin is (x, y, z, turn, tip, scale, kind 0 silver / 1 gold)
    coins=(),
    slip=None,     # (x, y, z, turn, tip, scale)
    sparkle=None,  # (scale, turn)
    bits=(),       # small flat shapes in the air: (shape, x, y, z, scale, turn)
    stuck=(),      # the same, but on him, so they move as he does
    moth=None,     # (x, y, z, flap, tip, scale)
)

# What his mood does to his face, for -1, 0 and 1.
MOOD = dict(
    smile=(-10.0, 12.0, 20.0),
    droop=(0.42, 0.0, 0.0),
    tilt=(-0.34, 0.0, 0.0),
    brow=(1.0, 0.0, 0.0),
    browtilt=(0.55, 0.0, 0.0),
    blush=(0.0, 0.0, 1.0),
    shine=(0.0, 0.45, 1.0),
    eye=(0.86, 1.0, 1.10),
    crook=(4.0, 0.0, 0.0),
)


def feeling(p):
    """The pose with his mood worked into it. Everything is drawn from this."""
    mood = min(1.0, max(-1.0, 2 * p["size"] - 1 + p["cheer"]))
    m = {k: float(np.interp(mood, (-1, 0, 1), v)) for k, v in MOOD.items()}
    q = dict(p)
    q["smile"] = p["smile"] - REST["smile"] + m["smile"]
    q["crook"] = p["crook"] + m["crook"]
    wide = 1 - min(1.0, max(0.0, (p["eye"] - 1) * 6))          # wide open eyes have no heavy lids
    q["lid"] = tuple(max(v, m["droop"] * wide) for v in p["lid"])
    q["lidtilt"] = p["lidtilt"] + m["tilt"] * (1 - p["happy"])
    q["eye"] = p["eye"] * m["eye"]
    q["brow"] = (max(p["brow"][0], m["brow"]), p["brow"][1])
    q["browtilt"] = p["browtilt"] + m["browtilt"]
    q["blush"] = max(p["blush"], m["blush"])
    q["shine"] = m["shine"]
    # an empty pouch has loose cloth, and any pouch wrinkles when it is pressed down
    q["sag"] = min(1.0, max(0.0, 1 - 2 * p["size"]) + max(0.0, 0.93 - p["sq"]) * 4)
    return q


def pose(**kw):
    p = dict(REST)
    p.update(kw)
    return p


# ---------------------------------------------------------------- small maths

def lerp(a, b, t):
    return a + (b - a) * t


def smooth(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def unit(v):
    return v / np.maximum(np.linalg.norm(v, axis=-1, keepdims=True), 1e-9)


def rot(axis, deg):
    a = math.radians(deg)
    c, s = math.cos(a), math.sin(a)
    if axis == "x":
        return np.array([[1, 0, 0], [0, c, -s], [0, s, c]])
    if axis == "y":
        return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])
    return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])


def srgb(hexcol):
    v = np.array([int(hexcol[i:i + 2], 16) for i in (1, 3, 5)]) / 255
    lin = np.where(v <= 0.04045, v / 12.92, ((v + 0.055) / 1.055) ** 2.4)
    return (*[float(x) for x in lin], 1.0)


# ---------------------------------------------------------------- body shape

def dims(size):
    """Half width, half depth, height and clasp height for a size from 0 to 1."""
    pts = [0.0, 0.5, 1.0]
    return dict(
        W=float(np.interp(size, pts, [0.60, 0.90, 1.09])),
        D=float(np.interp(size, pts, [0.49, 0.73, 0.89])),
        H=float(np.interp(size, pts, [1.54, 1.62, 1.72])),
        C=float(np.interp(size, pts, [1.02, 1.09, 1.12])),
        pear=float(np.interp(size, pts, [0.10, 0.12, 0.18])),
        pl=float(np.interp(size, pts, [2.0, 2.6, 3.0])),
        ex=float(np.interp(size, pts, [0.36, 0.54, 0.64])),
    )


def surface(d, dm):
    """Direction from the middle of the pouch -> point on the cloth."""
    dz = d[..., 2]
    rh = np.sqrt(d[..., 0] ** 2 + d[..., 1] ** 2)
    low = dz < 0
    p = np.where(low, dm["pl"], 2.45)
    t = (rh ** p + np.abs(dz) ** p) ** (-1 / p)
    tz = t * dz
    pear = 1 + dm["pear"] * np.exp(-((tz + 0.58) / 0.46) ** 2)
    x = dm["W"] * t * d[..., 0] * pear
    y = dm["D"] * t * d[..., 1] * pear
    z = dm["C"] + tz * np.where(low, dm["C"] - BASE, dm["H"] - dm["C"])
    return np.stack([x, y, z], -1)


def normal_at(P, dm):
    h = np.where(P[..., 2] < dm["C"], dm["C"] - BASE, dm["H"] - dm["C"])
    g = np.stack([P[..., 0] / dm["W"] ** 2, P[..., 1] / dm["D"] ** 2,
                  (P[..., 2] - dm["C"]) / h ** 2], -1)
    return unit(g)


def shell_dir(u, s, up, smile):
    """u: around (0 = front middle), s: 0 at the clasp, 1 at the pole."""
    smile, crook = smile if isinstance(smile, tuple) else (smile, 0.0)
    a = math.radians(smile)
    f = np.array([0, -math.cos(a), -math.sin(a)])
    n = np.array([0, -math.sin(a), math.cos(a)])
    r = np.sin(u)[..., None] * np.array([1.0, 0, 0]) + np.cos(u)[..., None] * f
    e = s * math.pi / 2
    d = np.cos(e)[..., None] * r + (1 if up else -1) * np.sin(e)[..., None] * n
    return d @ rot("y", crook).T if crook else d


def shell(u, s, up, dm, smile, off=0.0):
    """Cloth point, tucked in where the clasp holds it."""
    P = surface(shell_dir(u, s, up, smile), dm)
    N = normal_at(P, dm)
    grip = smooth(-0.30, 0.05, np.cos(u))
    tuck = -0.055 * grip * np.exp(-(s / 0.035) ** 2) + 0.020 * grip * np.exp(-((s - 0.10) / 0.07) ** 2)
    return P + N * (tuck + off)[..., None], N


def lift_lid(P, dm, deg):
    """Swing the lid back on the hinges at the two ends of the clasp."""
    if abs(deg) < 1e-6:
        return P
    y, z = P[..., 1], P[..., 2] - dm["C"]
    ang = np.arctan2(z, -y)                      # 0 front, pi/2 top, pi back
    w = 1 - smooth(0.60 * math.pi, 1.02 * math.pi, ang)
    a = np.radians(deg) * w
    c, s = np.cos(a), np.sin(a)
    return np.stack([P[..., 0], y * c + z * s, dm["C"] + (-y * s + z * c)], -1)


def drop_jaw(P, dm, deg):
    if abs(deg) < 1e-6:
        return P
    w = smooth(0.45, 1.0, P[..., 2] / dm["C"]) * smooth(0.1, -0.5, P[..., 1] / dm["D"])
    j = math.radians(deg)
    return P + np.stack([0 * w, -0.25 * j * w, -0.30 * j * w], -1)


def bend(P, p, dm):
    """Everything that squashes or moves him, for every part alike."""
    x, y, z = P[..., 0].copy(), P[..., 1].copy(), P[..., 2].copy()
    zn = z / dm["H"]
    belly = np.exp(-((zn - 0.33) / 0.26) ** 2)
    k = 1 + p["bulge"] * belly
    wide = p["sq"] ** (-0.38 + 0.18 * max(0.0, 2 * p["size"] - 1))      # the round one has no room to get wider
    x, y = x * k * wide, y * k * wide
    z = z * p["sq"] + p["jz"] * belly * smooth(0.0, 0.25, zn)
    x = x + p["jx"] * belly * smooth(0.0, 0.2, zn)
    t = np.clip(zn, 0, 2) ** 1.5
    x, y = x + p["lean"] * t, y + p["leany"] * t
    if p["twist"]:
        a = np.radians(p["twist"]) * np.clip(zn, 0, 1.2)
        x, y = x * np.cos(a) - y * np.sin(a), x * np.sin(a) + y * np.cos(a)
    Q = np.stack([x, y, z], -1)
    if p["roll"]:
        side = math.copysign(dm["W"] * 0.45, p["roll"])
        piv = np.array([side, 0, 0])
        Q = (Q - piv) @ rot("y", p["roll"]).T + piv
    return place(Q, p)


def place(Q, p):
    if p["yaw"]:
        Q = Q @ rot("z", p["yaw"]).T
    return Q + np.array([p["tx"], p["ty"], p["tz"]])


# ---------------------------------------------------------------- mesh helpers

def ring_faces(nr, nu, start=0):
    f = []
    for i in range(nr - 1):
        a, b = start + i * nu, start + (i + 1) * nu
        for j in range(nu):
            k = (j + 1) % nu
            f.append((a + j, a + k, b + k, b + j))
    return f


def fan(center, ring, nu, flip=False):
    out = []
    for j in range(nu):
        k = (j + 1) % nu
        out.append((center, ring + k, ring + j) if flip else (center, ring + j, ring + k))
    return out


def grid_faces(nu, nv):
    return [(i * nv + j, (i + 1) * nv + j, (i + 1) * nv + j + 1, i * nv + j + 1)
            for i in range(nu - 1) for j in range(nv - 1)]


class Part:
    """A mesh with fixed faces and points that change every frame."""

    ink = None        # the outline material

    def __init__(self, name, faces, mats, mat_index=None, line=0.0, closed=True):
        self.name, self.faces, self.mats, self.mi = name, faces, mats, mat_index
        self.ob = self.edge = None
        self.line, self.closed = line, closed
        self.weight = 1.0        # where the outline is thinner, point by point

    def set(self, P):
        P = self.P = np.asarray(P, dtype=np.float32).reshape(-1, 3)
        if self.ob is None:
            me = bpy.data.meshes.new(self.name)
            me.from_pydata(P.tolist(), [], self.faces)
            if self.closed:            # make every face point outwards
                bm = bmesh.new(); bm.from_mesh(me)
                bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
                bm.to_mesh(me); bm.free()
                self.faces = [tuple(q.vertices) for q in me.polygons]
            for m in self.mats:
                me.materials.append(m)
            if self.mi is not None:
                me.polygons.foreach_set("material_index", self.mi)
            me.polygons.foreach_set("use_smooth", [True] * len(me.polygons))
            at = me.attributes.new("rest", "FLOAT_VECTOR", "POINT")
            at.data.foreach_set("vector", P.ravel())
            self.ob = bpy.data.objects.new(self.name, me)
            bpy.context.scene.collection.objects.link(self.ob)
        me = self.ob.data
        me.vertices.foreach_set("co", P.ravel())
        me.update()
        if self.line:
            self._outline(P, me)

    def _outline(self, P, me):
        """A slightly larger, inside-out ink copy: only its rim can be seen."""
        n = np.empty(P.size, np.float32)
        me.vertex_normals.foreach_get("vector", n)
        Q = P + n.reshape(-1, 3) * self.line * self.weight
        if self.edge is None:
            e = bpy.data.meshes.new(self.name + "_ink")
            e.from_pydata(Q.tolist(), [], [tuple(reversed(f)) for f in self.faces])
            e.materials.append(Part.ink)
            self.edge = bpy.data.objects.new(self.name + "_ink", e)
            bpy.context.scene.collection.objects.link(self.edge)
        self.edge.data.vertices.foreach_set("co", Q.ravel())
        self.edge.data.update()

    def show(self, on):
        self.ob.hide_render = not on
        if self.edge:
            self.edge.hide_render = not on


# ---------------------------------------------------------------- materials

LIGHT_FROM = unit(np.array([-0.50, -0.62, 0.72]))


def flat(name, col, inside_out=False):
    """One plain colour, exactly as written."""
    m = bpy.data.materials.new(name)
    if not m.node_tree:
        m.use_nodes = True
    N, L = m.node_tree.nodes, m.node_tree.links
    N.clear()
    em, out = N.new("ShaderNodeEmission"), N.new("ShaderNodeOutputMaterial")
    em.inputs["Color"].default_value = srgb(col)
    L.new(em.outputs[0], out.inputs["Surface"])
    m.use_backface_culling = inside_out
    return m


def toon(name, shade, lit, shine=None, at=0.12, shine_at=0.90):
    """Two or three flat tones with a clean border, like a painted cartoon.

    The border depends only on which way the cloth faces, so there is no grain
    and no flicker from frame to frame.
    """
    m = flat(name, lit)
    N, L = m.node_tree.nodes, m.node_tree.links
    em = next(n for n in N if n.type == "EMISSION")
    geo = N.new("ShaderNodeNewGeometry")
    dot = N.new("ShaderNodeVectorMath"); dot.operation = "DOT_PRODUCT"
    dot.inputs[1].default_value = tuple(LIGHT_FROM)
    L.new(geo.outputs["Normal"], dot.inputs[0])
    prev = None
    for edge, col in ((at, lit), (shine_at, shine)):
        if col is None:
            continue
        st = N.new("ShaderNodeMapRange")
        soft = 0.012 if edge < 0.95 else 0.0025        # nearly flat there, so the same step looks far wider
        st.inputs["From Min"].default_value = edge - soft
        st.inputs["From Max"].default_value = edge + soft
        L.new(dot.outputs["Value"], st.inputs["Value"])
        mx = N.new("ShaderNodeMix"); mx.data_type = "RGBA"
        L.new(st.outputs[0], mx.inputs[0])
        if prev is None:
            mx.inputs[6].default_value = srgb(shade)
        else:
            L.new(prev.outputs[2], mx.inputs[6])
        mx.inputs[7].default_value = srgb(col)
        prev = mx
    L.new(prev.outputs[2], em.inputs["Color"])
    return m


def shadow_mat():
    m = bpy.data.materials.new("floor_shadow")
    if not m.node_tree:
        m.use_nodes = True
    nt = m.node_tree; N, L = nt.nodes, nt.links
    N.clear()
    out = N.new("ShaderNodeOutputMaterial")
    tr = N.new("ShaderNodeBsdfTransparent"); em = N.new("ShaderNodeEmission")
    em.inputs["Color"].default_value = (0.0, 0.006, 0.004, 1)
    at = N.new("ShaderNodeAttribute"); at.attribute_name = "rest"
    ln = N.new("ShaderNodeVectorMath"); ln.operation = "LENGTH"
    L.new(at.outputs["Vector"], ln.inputs[0])
    mr = N.new("ShaderNodeMapRange"); mr.interpolation_type = "SMOOTHERSTEP"
    mr.inputs["From Min"].default_value = 0.95; mr.inputs["From Max"].default_value = 1.0
    mr.inputs["To Min"].default_value = 1.0; mr.inputs["To Max"].default_value = 0.0
    L.new(ln.outputs["Value"], mr.inputs["Value"])
    st = N.new("ShaderNodeMath"); st.operation = "MULTIPLY"; st.name = "strength"
    st.inputs[1].default_value = 0.3
    L.new(mr.outputs[0], st.inputs[0])
    mx = N.new("ShaderNodeMixShader")
    L.new(st.outputs[0], mx.inputs[0]); L.new(tr.outputs[0], mx.inputs[1]); L.new(em.outputs[0], mx.inputs[2])
    L.new(mx.outputs[0], out.inputs["Surface"])
    m.surface_render_method = "BLENDED"
    return m


# ---------------------------------------------------------------- the pouch

class Gama:
    NU = 240          # points around the body
    NS = 34           # rows from the clasp to the pole
    NI = 12           # rows of lining

    def __init__(self):
        Part.ink = flat("ink", INK, inside_out=True)
        self.m = dict(
            body=toon("body", PINE, LIT, "#3F9165", shine_at=0.962),
            lidtone=flat("eyelid", LIT),
            foot=toon("foot", PINE, "#35875A", "#4FA876", at=0.18, shine_at=0.94),
            label=toon("label", PAPER_SHADE, PAPER, at=-0.22),
            lining=flat("lining", LINING),
            silver=toon("silver", *SILVER, at=0.18),
            gold=toon("gold", *GOLD, at=0.02, shine_at=0.62),
            silver_dark=flat("silver_dark", SILVER[0]),
            gold_dark=flat("gold_dark", GOLD[0]),
            thread=flat("thread", THREAD),
            thread_dark=flat("thread_dark", FROG),
            ring=flat("eye_ring", PAPER),
            black=flat("eye_black", "#0B0D0D"),
            lash=flat("lash", INK),
            glint=flat("glint", "#FFFFFF"),
            paper=flat("paper", "#FFFFFF"),
            spark=flat("sparkle", GOLD[2]),
            shadow=shadow_mat(),
            blush=flat("blush", BLUSH),
            brow=flat("brow", "#1D5A3C"),
            water=flat("water", WATER[0]),
            heart=flat("heart", HEART),
            wing=flat("wing", "#E9DFC8"),
            moth=flat("moth", "#A58A62"),
        )
        self.parts = {}
        self._topology()

    # -- fixed faces
    def _topology(self):
        P, m = self.parts, self.m
        nu, ns, ni = self.NU, self.NS, self.NI
        for name in ("belly", "lid"):
            flip = name == "lid"
            rows = ni + ns
            f = ring_faces(rows, nu)
            f += fan(rows * nu, 0, nu, True)                       # inner pole
            f += fan(rows * nu + 1, (rows - 1) * nu, nu, False)    # outer pole
            idx = [1 if i // nu < ni - 1 else 0 for i in range((rows - 1) * nu)]
            idx += [1] * nu + [0] * nu
            if flip:
                f = [tuple(reversed(q)) for q in f]
            P[name] = Part(name, f, [m["body"], m["lining"]], idx, line=LINE)
        self.RU, self.RC = 73, 12
        for name in ("rail_low", "rail_up"):
            f = [tuple(reversed(q)) for q in ring_faces(self.RU, self.RC)]
            P[name] = Part(name, f, [m["silver"]], line=LINE * 0.8)
        self.sph = self._unit_sphere(20, 28)
        for name in ("lock_low", "lock_up", "hinge_l", "hinge_r"):
            P[name] = Part(name, self.sph[1], [m["silver"]], line=LINE * 0.8)
        self.LX, self.LY = 41, 25
        P["label"] = Part("label", [tuple(reversed(q)) for q in grid_faces(self.LX, self.LY)],
                          [m["label"]], closed=False)
        P["label_ink"] = Part("label_ink", P["label"].faces, [m["lash"]], closed=False)
        self.st = self._unit_sphere(6, 8)
        self.n_label = 20
        P["st_label"] = self._stitch_part("st_label", self.n_label, m["thread_dark"])
        self.n_lid, self.n_fold = 15, 11
        P["folds"] = Part("folds", [tuple(v + i * 96 for v in q) for i in range(self.n_fold)
                                    for q in ring_faces(12, 8)], [m["lash"]])
        P["st_lid"] = self._stitch_part("st_lid", self.n_lid, m["thread"])
        P["st_foot"] = self._stitch_part("st_foot", 4, m["lash"])
        self.DR, self.DA = 14, 40
        disc = fan(0, 1, self.DA, False) + [
            tuple(reversed(q)) for q in ring_faces(self.DR, self.DA, 1)]
        self.EG = (31, 14)
        self.foot = self._foot_mesh()
        for i in (0, 1):
            P[f"mound{i}"] = Part(f"mound{i}", self.sph[1], [m["body"]], line=LINE)
            P[f"ring{i}"] = Part(f"ring{i}", disc, [m["ring"]], line=LINE * 0.8, closed=False)
            P[f"bead{i}"] = Part(f"bead{i}", disc, [m["black"]], closed=False)
            P[f"glint{i}"] = Part(f"glint{i}", disc, [m["glint"]], closed=False)
            P[f"glintb{i}"] = Part(f"glintb{i}", disc, [m["glint"]], closed=False)
            gf = grid_faces(*self.EG)
            P[f"lidu{i}"] = Part(f"lidu{i}", gf, [m["lidtone"]], closed=False)
            P[f"lidl{i}"] = Part(f"lidl{i}", [tuple(reversed(q)) for q in gf], [m["lidtone"]], closed=False)
            P[f"lash{i}"] = Part(f"lash{i}", ring_faces(25, 8), [m["lash"]])
            P[f"foot{i}"] = Part(f"foot{i}", self.foot[1], [m["foot"]], line=LINE)
        P["shadow"] = Part("shadow", disc, [m["shadow"]])
        # props
        self.coin_pts, cf = self._coin()
        row = np.arange(len(cf)) // 48
        self.coin_groove = np.isin(row, (3, 9)).astype(np.int32)
        for i in range(MAX_COINS):
            P[f"coin{i}"] = Part(f"coin{i}", cf, [m["silver"], m["gold"], m["silver_dark"], m["gold_dark"]], line=LINE * 0.8)
        P["slip"] = Part("slip", grid_faces(9, 13), [m["paper"]], closed=False)
        P["slip_ink"] = Part("slip_ink", grid_faces(9, 13), [m["lash"]], closed=False)

        for i in (0, 1):
            P[f"brow{i}"] = Part(f"brow{i}", self._capped(17, 8), [m["brow"]], line=LINE * 0.75)
            P[f"swirl{i}"] = Part(f"swirl{i}", ring_faces(48, 6), [m["lash"]])
            P[f"blush{i}"] = Part(f"blush{i}", disc, [m["blush"]], closed=False)
        self.n_sag = 6
        P["sag"] = Part("sag", [tuple(v + i * 96 for v in q) for i in range(self.n_sag)
                                for q in ring_faces(12, 8)], [m["lash"]])
        for i in range(3):
            P[f"hoard{i}"] = Part(f"hoard{i}", cf, [m["silver"], m["gold"], m["silver_dark"], m["gold_dark"]], line=LINE * 0.8)
        self.shapes = self._shapes()
        for name, (pts, mat) in self.shapes.items():
            k = len(pts) - 1
            f = [(0, i, i % k + 1) for i in range(1, k + 1)]
            for i in range(MAX_BITS):
                P[f"{name}{i}"] = Part(f"{name}{i}", f, [m[mat]], closed=False)
                P[f"{name}{i}_ink"] = Part(f"{name}{i}_ink", f, [m["lash"]], closed=False)
        for name, mat in (("wing0", "wing"), ("wing1", "wing"), ("moth", "moth")):
            P[name] = Part(name, self.sph[1], [m[mat]], line=LINE * 0.8)

        star = [(0, i, i % 8 + 1) for i in range(1, 9)]
        P["sparkle"] = Part("sparkle", star, [m["spark"]], closed=False)
        P["sparkle_ink"] = Part("sparkle_ink", star, [m["lash"]], closed=False)

    @staticmethod
    def _unit_sphere(nv, nu):
        th = np.linspace(0, math.pi, nv + 1)[1:-1]
        ph = np.linspace(0, 2 * math.pi, nu, endpoint=False)
        T, F = np.meshgrid(th, ph, indexing="ij")
        pts = np.stack([np.sin(T) * np.cos(F), np.sin(T) * np.sin(F), np.cos(T)], -1).reshape(-1, 3)
        n = len(th)
        pts = np.vstack([pts, [[0, 0, 1], [0, 0, -1]]])
        f = [tuple(reversed(q)) for q in ring_faces(n, nu)]
        f += fan(n * nu, 0, nu, False) + fan(n * nu + 1, (n - 1) * nu, nu, True)
        return pts, f

    @staticmethod
    def _capped(nr, nu):
        return ring_faces(nr, nu) + [tuple(range(nu)), tuple((nr - 1) * nu + j for j in reversed(range(nu)))]

    @staticmethod
    def _shapes():
        """Flat shapes about one unit high, the middle point first."""
        a = np.linspace(0, 2 * math.pi, 64, endpoint=False)
        xy = lambda x, z: np.vstack([[0, 0], np.stack([x, z], -1)])
        star = np.where(np.arange(8) % 2 == 0, 0.5, 0.17)
        b = np.arange(8) * math.pi / 4
        heart = xy(0.5 * np.sin(a) ** 3, (13 * np.cos(a) - 5 * np.cos(2 * a) - 2 * np.cos(3 * a) - np.cos(4 * a)) / 32 + 0.02)
        drop = xy(0.34 * np.sin(a) * (1 - 0.5 * np.cos(a)) * np.sin(a / 2), 0.5 * np.cos(a) - 0.02)
        puff = 0.36 + 0.09 * np.abs(np.sin(2.5 * a + 0.4))
        # a note: a tilted oval, its stem and its flag in one line around
        note = np.array([[-.06, -.28], [.10, -.20], [.13, -.10], [.13, .46], [.20, .36], [.36, .22], [.33, .06], [.30, .16],
                         [.19, .22], [.19, -.24], [.14, -.38], [-.02, -.48], [-.20, -.46], [-.28, -.34], [-.20, -.22]])
        return dict(
            star=(xy(star * np.sin(b), star * np.cos(b)), "spark"),
            heart=(heart, "heart"),
            drop=(drop, "water"),
            puff=(xy(1.25 * puff * np.sin(a), puff * np.cos(a)), "paper"),
            note=(np.vstack([[0.06, -0.30], note[1:], note[:1]]), "spark"),
        )

    def _stitch_part(self, name, n, mat):
        k = len(self.st[0])
        f = [tuple(v + i * k for v in q) for i in range(n) for q in self.st[1]]
        return Part(name, f, [mat])

    def _stitches(self, C, T, N, half, r):
        """Little padded thread dashes: centre, direction, outward."""
        T = unit(T - np.sum(T * N, -1, keepdims=True) * N)
        B = np.cross(N, T)
        s = self.st[0]
        return (C[:, None] + s[None, :, 2:3] * half * T[:, None]
                + s[None, :, 0:1] * r * N[:, None] + s[None, :, 1:2] * r * B[:, None])

    @staticmethod
    def _coin():
        prof = [(0.0, .020), (.60, .020), (.66, .030), (.72, .020), (.80, .022), (.86, .044),
                (.95, .044), (1.0, .030), (1.0, -.030), (.95, -.044), (.86, -.044), (.80, -.022),
                (.72, -.020), (.66, -.030), (.60, -.020), (0.0, -.020)]
        n = 48
        ph = np.linspace(0, 2 * math.pi, n, endpoint=False)
        rows = [np.stack([r * np.cos(ph), np.full(n, h * 1.6), r * np.sin(ph)], -1) for r, h in prof[1:-1]]
        pts = np.vstack(rows + [[[0, prof[0][1] * 1.6, 0], [0, prof[-1][1] * 1.6, 0]]])
        k = len(prof) - 2
        f = ring_faces(k, n)
        f += fan(k * n, 0, n, True) + fan(k * n + 1, (k - 1) * n, n, False)
        return pts, f

    # -- one frame
    def apply(self, p):
        p = feeling(p)
        dm = dims(p["size"])
        p["clasp"] = (p["smile"], p["crook"])
        P = self.parts
        jaw = p["open"] * 0.45
        low = lambda Q: bend(drop_jaw(Q, dm, jaw), p, dm)
        up = lambda Q: bend(lift_lid(Q, dm, p["open"]), p, dm)

        # cloth shells with lining
        u = np.linspace(-math.pi, math.pi, self.NU, endpoint=False)
        s_out = np.linspace(0, 1, self.NS + 1)[:-1] ** 1.25
        s_in = np.linspace(1, 0, self.NI + 1)[1:] ** 1.1
        for name, is_up, f in (("belly", False, low), ("lid", True, up)):
            U, S = np.meshgrid(u, s_in, indexing="xy")
            Q, N = shell(U, S, is_up, dm, p["clasp"])
            Qi = Q - N * (0.035 + 0.05 * smooth(0, .3, S))[..., None]
            U, S = np.meshgrid(u, s_out, indexing="xy")
            Qo, _ = shell(U, S, is_up, dm, p["clasp"])
            pole = surface(shell_dir(np.zeros(1), np.ones(1), is_up, p["clasp"]), dm)
            sgn = np.array([[0, 0, 0.085 if not is_up else -0.085]])
            pts = np.vstack([Qi.reshape(-1, 3), Qo.reshape(-1, 3), pole + sgn, pole])
            # no ink deep inside the mouth, or it would shine through the lining
            U, S = np.meshgrid(u, s_in, indexing="xy")
            w = (1 - smooth(0.10, 0.25, S)) * smooth(-0.10, 0.10, np.cos(U))
            P[name].weight = np.concatenate([w.ravel(), np.ones(Qo.size // 3), [0, 1]])[:, None]
            P[name].set(f(pts))

        self._clasp(p, dm, low, up)
        self._label(p, dm, low)
        self._seams(p, dm, low, up)
        self._eyes(p, dm, up)
        self._face(p, dm, low, up)
        self._feet(p, dm)
        self._shadow(p, dm)
        self._props(p, dm)

    def _clasp(self, p, dm, low, up):
        a = math.radians(p["smile"])
        n = rot("y", p["crook"]) @ np.array([0, -math.sin(a), math.cos(a)])
        u = np.linspace(-math.pi / 2, math.pi / 2, self.RU)
        C = surface(shell_dir(u, 0 * u, True, p["clasp"]), dm)
        N = normal_at(C, dm)
        ph = np.linspace(0, 2 * math.pi, self.RC, endpoint=False)
        thick = 0.75 + 0.25 * np.cos(u)[:, None, None] ** 0.5
        for name, sg, f in (("rail_low", -1, low), ("rail_up", 1, up)):
            mid = C + N * 0.012 + n * sg * 0.037
            ring = (mid[:, None] + N[:, None] * (np.cos(ph)[None, :, None] * 0.046) * thick
                    + n[None, None] * (np.sin(ph)[None, :, None] * 0.038) * thick)
            self.parts[name].set(f(ring))
        front = C[self.RU // 2]
        sp = self.sph[0]
        for name, sg, f in (("lock_low", -1, low), ("lock_up", 1, up)):
            c = front + np.array([sg * 0.064, -0.075, 0]) + n * sg * 0.020
            self.parts[name].set(f(sp * 0.078 + c))
        for name, k, f in (("hinge_l", 0, low), ("hinge_r", -1, low)):
            self.parts[name].set(f(sp * np.array([0.066, 0.076, 0.082]) + C[k] + N[k] * 0.012))

    def _label_xy(self, dm):
        return 0.36 + 0.09 * (dm["W"] - 0.78) / 0.23, 0.185, 0.470

    def _on_belly(self, x, z, dm, off):
        """Point on the front of the belly at screen position x, z."""
        h = dm["C"] - BASE
        dz = (z - dm["C"]) / h
        for _ in range(1):
            pear = 1 + dm["pear"] * np.exp(-((dz + 0.58) / 0.46) ** 2)
        rh = np.maximum(1 - np.abs(dz) ** dm["pl"], 1e-6) ** (1 / dm["pl"])
        sx = np.clip(x / (dm["W"] * pear * rh), -0.999, 0.999)
        y = -dm["D"] * pear * rh * np.sqrt(1 - sx ** 2)
        P = np.stack([x, y, z * np.ones_like(x)], -1)
        N = normal_at(P, dm)
        return P + N * np.asarray(off)[..., None], N

    def _label(self, p, dm, low):
        hw, hh, zc = self._label_xy(dm)
        a = np.sin(np.linspace(-1, 1, self.LX) * math.pi / 2)
        b = np.sin(np.linspace(-1, 1, self.LY) * math.pi / 2)
        A, B = np.meshgrid(a, b, indexing="ij")
        # rounded corners: pull the square in towards a superellipse
        k = (np.abs(A) ** 7 + np.abs(B) ** 7 + 1e-9) ** (-1 / 7) * np.maximum(np.abs(A), np.abs(B))
        g = LINE * 0.9
        Q, _ = self._on_belly(A * k * (hw + g), zc + B * k * (hh + g), dm, np.full_like(A, 0.014))
        self.parts["label_ink"].set(low(Q))
        X, Z = A * k * hw, zc + B * k * hh
        edge = np.maximum(np.abs(A), np.abs(B))
        off = 0.044 * (1 - smooth(0.90, 1.0, edge)) + 0.016 * smooth(0.90, 1.0, edge)
        Q, _ = self._on_belly(X, Z, dm, off)
        self.parts["label"].set(low(Q))
        # stitches just inside the edge
        t = np.linspace(0, 4, 4001)[:-1]
        side, r = np.floor(t).astype(int), (t % 1) * 2 - 1
        sx = np.choose(side, [r, np.ones_like(r), -r, -np.ones_like(r)])
        sz = np.choose(side, [np.ones_like(r), -r, -np.ones_like(r), r])
        k = (np.abs(sx) ** 7 + np.abs(sz) ** 7) ** (-1 / 7)
        lx, lz = sx * k * (hw - 0.05), sz * k * (hh - 0.05)
        seg = np.hypot(np.diff(lx, append=lx[:1]), np.diff(lz, append=lz[:1]))
        L = np.cumsum(seg) - seg[0]
        want = (np.arange(self.n_label) + 0.5) / self.n_label * L[-1]
        cx, cz = np.interp(want, L, lx), np.interp(want, L, lz)
        ex, ez = np.interp((want + 0.01) % L[-1], L, lx), np.interp((want + 0.01) % L[-1], L, lz)
        C, N = self._on_belly(cx, zc + cz, dm, np.full_like(cx, 0.046))
        E, _ = self._on_belly(ex, zc + ez, dm, np.full_like(cx, 0.046))
        self.parts["st_label"].set(low(self._stitches(C, unit(E - C), N, 0.034, 0.012)))

    def _seams(self, p, dm, low, up):
        n = self.n_lid
        u, s = np.linspace(-1, 1, n) * math.radians(80), np.full(n, 0.26)
        C, N = shell(u, s, True, dm, p["clasp"], 0.006)
        E, _ = shell(u + 0.01, s, True, dm, p["clasp"], 0.006)
        self.parts["st_lid"].set(up(self._stitches(C, unit(E - C), N, 0.058, 0.020)))
        # the gathers under the clasp: short ink strokes that thin out downwards
        rows = []
        for k, u0 in enumerate(np.linspace(-1, 1, self.n_fold) * math.radians(76)):
            t = np.linspace(0, 1, 12)
            C, N = shell(np.full(12, u0) * (1 + 0.04 * t), 0.03 + t * (0.17 if k % 2 else 0.11) * (1 + 0.9 * p["sag"]),
                         False, dm, p["clasp"], 0.004)
            T = unit(np.gradient(C, axis=0)); B = np.cross(N, T)
            w = 0.015 * (1 - t ** 1.5) + 1e-4
            ph = np.linspace(0, 2 * math.pi, 8, endpoint=False)
            rows.append(C[:, None] + N[:, None] * (np.cos(ph)[None, :, None] * w[:, None, None] * 0.5)
                        + B[:, None] * (np.sin(ph)[None, :, None] * w[:, None, None]))
        self.parts["folds"].set(low(np.concatenate(rows).reshape(-1, 3)))

    def _eyes(self, p, dm, up):
        R = 0.225
        span = math.radians(60)
        for i, sg in ((0, -1), (1, 1)):
            base = surface(unit(np.array([sg * dm["ex"] / dm["W"], -0.50, 0.74])), dm)
            c = base + np.array([0, 0.02, 0.045])
            ez = unit(np.array([sg * 0.05, -1.0, 0.10]))
            ex = unit(np.cross(np.array([0, 0, 1.0]), ez)) * 1.0
            ey = np.cross(ez, ex)

            def on(x, y, rad):
                r = np.hypot(x, y)
                th = r * span
                k = np.where(r > 1e-6, np.sin(th) / np.maximum(r, 1e-6), span)
                D = (x * k)[..., None] * ex + (y * k)[..., None] * ey + np.cos(th)[..., None] * ez
                return c + D * np.asarray(rad)[..., None] * R

            self.parts[f"mound{i}"].set(up(self.sph[0] * R + c))
            rr = np.concatenate([[0], np.repeat(np.linspace(0, 1, self.DR + 1)[1:], self.DA)])
            ang = np.concatenate([[0], np.tile(np.linspace(0, 2 * math.pi, self.DA, endpoint=False), self.DR)])
            e = p["eye"]
            # pale felt ring
            prof = 1.055 - 0.075 * smooth(0.88, 1.0, rr)
            self.parts[f"ring{i}"].set(up(on(rr * np.cos(ang), rr * np.sin(ang), prof)))
            # black bead
            gx, gy = p["look"][0] * 0.17, p["look"][1] * 0.17
            br = 0.68 * e * max(1e-3, 1 - p["dizzy"])
            bx, by = rr * br * np.cos(ang) + gx, rr * br * np.sin(ang) + gy
            self.parts[f"bead{i}"].set(up(on(bx, by, 1.05 + 0.040 * np.sqrt(np.clip(1 - rr ** 2, 0, 1)))))
            seen = 1e-3 + float(1 - smooth(0.45, 0.70, max(p["lid"][i], p["low"][i])))
            seen *= 1 - p["dizzy"]
            for nm, ox, oy, sz in (("glint", -0.22, 0.24, 0.165 + 0.055 * p["shine"]),
                                   ("glintb", 0.24, -0.24, 1e-4 + 0.105 * p["shine"])):
                dx, dy = ox * e + rr * np.cos(ang) * sz * e * seen, oy * e + rr * np.sin(ang) * sz * e * seen
                high = 1.05 + 0.040 * np.sqrt(np.clip(1 - (dx ** 2 + dy ** 2) / br ** 2, 0, 1)) + 0.010
                self.parts[f"{nm}{i}"].set(up(on(gx + dx, gy + dy, high)))
            # eyelids: cloth that slides over the eye from above and below
            shut_u, shut_l = p["lid"][i], p["low"][i]
            cr = 1.10
            a = np.linspace(-1, 1, self.EG[0]); b = np.linspace(0, 1, self.EG[1])
            A, B = np.meshgrid(np.sin(a * math.pi / 2), b, indexing="ij")
            X = A * cr
            top = np.sqrt(np.maximum(cr ** 2 - X ** 2, 0))
            hp = p["happy"]
            line = lambda x: lerp(-0.30 + 0.30 * x ** 2, 0.16 - 0.92 * x ** 2, hp) + sg * p["lidtilt"] * x
            yu = lerp(top, np.clip(line(X), -top, top), shut_u)
            yl = lerp(-top, np.clip(line(X), -top, top), shut_l)
            dome = lambda x, y: 0.985 + 0.185 * (1 - np.clip(np.hypot(x, y) / cr, 0, 1) ** 5)
            Yu, Yl = lerp(top, yu, B), lerp(-top, yl, B)
            self.parts[f"lidu{i}"].set(up(on(X, Yu, dome(X, Yu))))
            self.parts[f"lidl{i}"].set(up(on(X, Yl, dome(X, Yl) - 0.004)))
            # the dark thread line at the edge of the eyelid
            t = np.linspace(-1, 1, 25)
            lx = t * lerp(0.80, 0.68, hp)
            lt = np.sqrt(cr ** 2 - lx ** 2)
            ly = lerp(lt, line(lx), max(shut_u, 0))
            if shut_l > shut_u:
                ly = lerp(-lt, line(lx), shut_l)
            q = p["squeeze"]
            cx, cy = -sg * (0.46 - 1.02 * np.abs(t)), 0.52 * t
            lx, ly = lerp(lx, cx, q), lerp(ly, cy, q)
            M = on(lx, ly, dome(lx, ly) + 0.012)
            T = unit(np.gradient(M, axis=0)); N = unit(M - c); Bn = np.cross(T, N)
            th = 0.036 * smooth(0.10, 0.5, max(shut_u, shut_l)) * (1 - 0.75 * np.abs(t) ** 6) + 1e-5
            ph = np.linspace(0, 2 * math.pi, 8, endpoint=False)
            tube = (M[:, None] + N[:, None] * (np.cos(ph)[None, :, None] * th[:, None, None])
                    + Bn[:, None] * (np.sin(ph)[None, :, None] * th[:, None, None]))
            self.parts[f"lash{i}"].set(up(tube))

    @staticmethod
    def _tube(M, N, w, n=8, flatness=1.0):
        """A line of ink through the points M, w thick, lying on a surface that faces N."""
        T = unit(np.gradient(M, axis=0))
        B = np.cross(T, N)
        ph = np.linspace(0, 2 * math.pi, n, endpoint=False)
        return (M[:, None] + N[:, None] * (np.cos(ph)[None, :, None] * w[:, None, None] * flatness)
                + B[:, None] * (np.sin(ph)[None, :, None] * w[:, None, None]))

    def _face(self, p, dm, low, up):
        R = 0.225
        ez, ex, ey = np.array([0, -1.0, 0]), np.array([1.0, 0, 0]), np.array([0, 0, 1.0])
        for i, sg in ((0, -1), (1, 1)):
            c = surface(unit(np.array([sg * dm["ex"] / dm["W"], -0.50, 0.74])), dm) + np.array([0, 0.02, 0.045])
            # brows float just over his eyes, as they do in cartoons
            t = np.linspace(-1, 1, 17)
            x = t * 0.135
            z = R * 1.30 + 0.05 * p["brow"][1] - sg * x * p["browtilt"] + 0.030 * (1 - t ** 2)
            M = c + ez * 0.12 + x[:, None] * ex + z[:, None] * ey
            w = 0.030 * p["brow"][0] * (1 - 0.72 * np.abs(t) ** 3) + 1e-5
            self.parts[f"brow{i}"].set(up(self._tube(M, np.tile(ez, (17, 1)), w)))
            self.parts[f"brow{i}"].show(p["brow"][0] > 0.02)
            # dizzy: a spiral in place of the black of his eye
            a = np.linspace(0, 1, 48)
            an = TAU * 2.3 * a * sg + math.radians(p["spin"]) * sg
            k = 0.74 * a * p["dizzy"] * R
            M = c + ez * R * 1.10 + (k * np.cos(an))[:, None] * ex + (k * np.sin(an))[:, None] * ey
            self.parts[f"swirl{i}"].set(up(self._tube(M, np.tile(ez, (48, 1)), np.full(48, 0.016 * p["dizzy"] + 1e-5), 6)))
            self.parts[f"swirl{i}"].show(p["dizzy"] > 0.02)
            # rosy cheeks, on the cloth between his eyes and the clasp
            rr = np.concatenate([[0], np.repeat(np.linspace(0, 1, self.DR + 1)[1:], self.DA)])
            an = np.concatenate([[0], np.tile(np.linspace(0, TAU, self.DA, endpoint=False), self.DR)])
            b = 1e-3 + p["blush"]
            C, _ = shell(sg * math.radians(50) + 0.20 * b * rr * np.cos(an), 0.155 + 0.062 * b * rr * np.sin(an),
                         True, dm, p["clasp"], 0.0045)
            self.parts[f"blush{i}"].set(up(C))
            self.parts[f"blush{i}"].show(p["blush"] > 0.02)
        # loose cloth: soft folds at both sides of the label
        rows = []
        t = np.linspace(-1, 1, 12)
        for sg in (-1, 1):
            for z0, x0, half in ((0.60, 0.80, 0.15), (0.45, 0.84, 0.11), (0.28, 0.66, 0.13)):
                x = sg * (x0 * dm["W"] * 0.90 + t * half)
                x = np.clip(x, -dm["W"] * 0.93, dm["W"] * 0.93)
                C, N = self._on_belly(x, z0 * dm["C"] - 0.045 * (1 - t ** 2) + 0.05 * t, dm, np.full(12, 0.004))
                rows.append(self._tube(C, N, 0.012 * p["sag"] * (1 - t ** 2) + 1e-5, 8, 0.5))
        self.parts["sag"].set(low(np.concatenate(rows).reshape(-1, 3)))
        # so full that coins stick out over the clasp. They drop inside when he opens it
        full = float(smooth(0.62, 1.0, p["size"]) * (1 - smooth(1.0, 7.0, abs(p["open"]))))
        for i, (deg, tip, kind) in enumerate(((-31, 14, 1), (-15, -10, 0), (27, -16, 1))):
            part = self.parts[f"hoard{i}"]
            C, N = shell(np.array([math.radians(deg)]), np.array([0.02]), True, dm, p["clasp"], 0.030)
            Q = (self.coin_pts * np.array([0.155, 0.12, 0.155])) @ rot("y", tip).T @ rot("z", deg * 0.8).T
            part.set(low(Q + C + np.array([0, -0.005, -0.10 + 0.145 * full])))
            part.ob.data.polygons.foreach_set("material_index", self.coin_groove * 2 + kind)
            part.ob.data.update()
            part.show(full > 0.05)

    def _bits(self, p, dm):
        used = {}
        low = dict(p, tz=0.3 * p["tz"], yaw=0.0)           # in a jump they stay behind, and inside the picture
        for src, f in ((p["bits"], lambda Q: Q), (p["stuck"], lambda Q: bend(Q, low, dm))):
            for name, x, y, z, sc, turn in src:
                i = used.get(name, 0)
                if i >= MAX_BITS or sc <= 0.04:
                    continue
                used[name] = i + 1
                pts = self.shapes[name][0]
                edge = pts[1:]
                d = np.roll(edge, -1, 0) - np.roll(edge, 1, 0)
                out = np.stack([d[:, 1], -d[:, 0]], -1)
                out /= np.maximum(np.linalg.norm(out, axis=1, keepdims=True), 1e-9)
                if np.sum(out * (edge - pts[0])) < 0:
                    out = -out
                a = math.radians(turn)
                for tail, grow, back in (("", 0.0, 0.0), ("_ink", LINE * 1.25, 0.012)):
                    q = pts * sc
                    q[1:] += out * grow
                    q = q @ np.array([[math.cos(a), -math.sin(a)], [math.sin(a), math.cos(a)]])
                    part = self.parts[f"{name}{i}{tail}"]
                    part.set(f(np.stack([q[:, 0] + x, np.full(len(q), y + back), q[:, 1] + z], -1)))
                    part.show(True)
        for name in self.shapes:
            for i in range(used.get(name, 0), MAX_BITS):
                for tail in ("", "_ink"):
                    part = self.parts[f"{name}{i}{tail}"]
                    if part.ob is None:
                        part.set(np.zeros((len(self.shapes[name][0]), 3)))
                    part.show(False)
        x, y, z, flap, tip, sc = p["moth"] or (0, 0, 0, 0, 0, 1e-4)
        at = np.array([x, y, z])
        sp = self.sph[0]
        M = rot("y", tip)
        for i, sg in ((0, -1), (1, 1)):
            wing = (sp * np.array([0.5, 0.06, 0.40]) + np.array([0.52, 0, 0.12])) * np.array([sg, 1, 1])
            self.parts[f"wing{i}"].set(wing @ rot("z", -sg * flap).T @ M.T * 0.24 * sc + at)
        self.parts["moth"].set(sp * np.array([0.11, 0.11, 0.36]) @ M.T * 0.24 * sc + at - np.array([0, 0.03 * sc, 0]))
        for name in ("wing0", "wing1", "moth"):
            self.parts[name].show(p["moth"] is not None)

    FA, FT = 72, 15

    @staticmethod
    def _foot_edge(phi):
        """Outline of a foot from above; phi = 0 points at the camera."""
        phi = (phi + math.pi) % (2 * math.pi) - math.pi
        r = 0.158 + 0.045 * np.cos(phi)
        for k in (-0.80, 0.0, 0.80):
            r = r + 0.072 * np.exp(-((phi - k) / 0.25) ** 2)
        return r

    def _foot_mesh(self):
        ph = np.linspace(0, 2 * math.pi, self.FA, endpoint=False)
        th = np.linspace(0, math.pi, self.FT + 2)[1:-1]
        T, F = np.meshgrid(th, ph, indexing="ij")
        r = self._foot_edge(F) * np.sin(T) ** 0.75
        pts = np.stack([r * np.sin(F), -r * np.cos(F), 0.088 * np.cos(T)], -1).reshape(-1, 3)
        pts = np.vstack([pts, [[0, 0, 0.088], [0, 0, -0.088]]])
        n, k = self.FT, self.FA
        f = [tuple(reversed(q)) for q in ring_faces(n, k)]
        f += fan(n * k, 0, k, False) + fan(n * k + 1, (n - 1) * k, k, True)
        return pts, f

    def _feet(self, p, dm):
        st = []
        back = np.array([0, -0.15, 0])
        for i, sg in ((0, -1), (1, 1)):
            # two stitches between the three toes
            ph, r = np.array([-0.40, 0.40]), 0.155
            q = np.clip(r / self._foot_edge(ph), 0, 1) ** (1 / 0.75)
            C = np.stack([r * np.sin(ph), -r * np.cos(ph), 0.088 * np.sqrt(1 - q ** 2) + 0.004], -1)
            T = np.stack([np.sin(ph), -np.cos(ph), 0 * ph - 0.35], -1)
            Nn = unit(np.stack([np.sin(ph) * 0.5, -np.cos(ph) * 0.5, 0 * ph + 1], -1))
            S = self._stitches(C, T, Nn, 0.050, 0.0130)
            sw = p["foot_swing"][i]
            M = rot("z", sg * (15 + 8 * p["foot_out"][i])) @ rot("x", 27 + 48 * sw)
            piv = np.array([sg * (0.33 + 0.10 * (dm["W"] - 0.78) / 0.23), -dm["D"] * 0.62, 0.235 + p["foot_lift"][i]])
            f = lambda Q: place((Q + back) @ M.T + piv, p)
            self.parts[f"foot{i}"].set(f(self.foot[0]))
            st.append(f(S))
        self.parts["st_foot"].set(np.concatenate(st))

    def _shadow(self, p, dm):
        rr = np.concatenate([[0], np.repeat(np.linspace(0, 1, self.DR + 1)[1:], self.DA)])
        ang = np.concatenate([[0], np.tile(np.linspace(0, 2 * math.pi, self.DA, endpoint=False), self.DR)])
        k = 1 - 0.35 * smooth(0, 0.8, p["tz"])
        D = np.stack([rr * np.cos(ang), rr * np.sin(ang), 0 * rr], -1)
        part = self.parts["shadow"]
        if part.ob is None:
            part.set(D)
        wide = p["sq"] ** -0.25
        size = np.array([dm["W"] * 1.12 * wide, dm["D"] * 1.02 * wide, 1]) * [k, k, 1]
        part.set(D * size + np.array([p["tx"], p["ty"] - 0.06, 0.0]))
        self.m["shadow"].node_tree.nodes["strength"].inputs[1].default_value = (
            0.20 * p["shadow"] * (1 - 0.6 * float(smooth(0, 0.8, p["tz"]))))

    def _props(self, p, dm):
        for i in range(MAX_COINS):
            part = self.parts[f"coin{i}"]
            if i < len(p["coins"]):
                x, y, z, turn, tip, sc, kind = p["coins"][i]
                M = rot("z", turn) @ rot("x", tip)
                part.set((self.coin_pts * 0.20 * max(sc, 1e-4)) @ M.T + np.array([x, y, z]))
                part.ob.data.polygons.foreach_set("material_index", self.coin_groove * 2 + int(kind))
                part.ob.data.update()
                part.show(sc > 0.01)
            else:
                part.set(self.coin_pts * 1e-4)
                part.show(False)
        self._bits(p, dm)
        # the slip leaves his mouth almost flat, then curls up to face us
        x, y, z, turn, tip, sc = p["slip"] or (0, 0, 0, 0, 0, 1e-4)
        b = np.linspace(0, 1, 13)
        a = np.radians(lerp(82, tip, smooth(0.22, 0.72, b)))
        st = np.concatenate([[0], (b[1:] - b[:-1]) * 0.86])
        cy, cz = np.cumsum(-np.sin(a) * st), np.cumsum(np.cos(a) * st)
        ny, nz = -np.cos(a), -np.sin(a)
        M = rot("z", turn)
        for name, w, back, far in (("slip", 0.185, 0.0, 0.0), ("slip_ink", 0.185 + LINE, 0.012, LINE)):
            A = np.linspace(-1, 1, 9)[:, None] * w
            ey, ez = cy.copy(), cz.copy()
            ey[-1] -= np.sin(a[-1]) * far
            ez[-1] += np.cos(a[-1]) * far
            Q = np.stack([A + 0 * cy, 0 * A + ey - ny * back, 0 * A + ez - nz * back], -1)
            self.parts[name].set((Q * sc) @ M.T + np.array([x, y, z]))
            self.parts[name].show(p["slip"] is not None)
        sc, turn = p["sparkle"] or (1e-4, 0)
        a = np.arange(8) * math.pi / 4 + math.radians(turn)
        front = surface(shell_dir(np.zeros(1), np.zeros(1), True, p["clasp"]), dm)[0]
        for name, tip, dip, y in (("sparkle", 0.27, 0.085, -0.30), ("sparkle_ink", 0.345, 0.115, -0.29)):
            r = np.where(np.arange(8) % 2 == 0, tip, dip) * sc
            star = np.vstack([[0, 0, 0], np.stack([r * np.sin(a), 0 * a, r * np.cos(a)], -1)])
            self.parts[name].set(bend(star + front + np.array([0.05, y, 0.09]), p, dm))
            self.parts[name].show(p["sparkle"] is not None)


# ---------------------------------------------------------------- the studio

def studio(res=512, samples=24):
    """Empty scene with the one camera and the lights every picture uses."""
    bpy.ops.wm.read_factory_settings(use_empty=True)
    sc = bpy.context.scene
    r = sc.render
    r.engine = "BLENDER_EEVEE"
    r.film_transparent = True
    r.resolution_x = r.resolution_y = res
    r.resolution_percentage = 100
    r.dither_intensity = 0.0
    r.filter_size = 0.8                   # crisp edges, small files
    sc.eevee.taa_render_samples = samples
    sc.eevee.use_raytracing = False
    sc.view_settings.view_transform = "Standard"
    sc.view_settings.look = "None"
    # nothing about this computer goes into the pictures
    r.use_stamp = False
    for k in dir(r):
        if k.startswith("use_stamp_"):
            setattr(r, k, False)

    dist, tall, mid, el = 13.0, 2.86, 1.17, math.radians(8)
    cam = bpy.data.cameras.new("camera")
    cam.sensor_width = 36
    cam.lens = 36 * dist / tall
    co = bpy.data.objects.new("camera", cam)
    co.location = (0, -dist * math.cos(el), mid + dist * math.sin(el))
    co.rotation_euler = (math.pi / 2 - el, 0, 0)
    sc.collection.objects.link(co)
    sc.camera = co

    return sc
