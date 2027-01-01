"""Makes everything. Run it inside Blender, see README.md.

preview OUT.png PX size clip[:from-to] ...   contact sheet, one row for each clip. Size "all" has a row for each size
palette                                      works out the shared colours
render [clip ...]                            finished clips and stills in export/
render missing                               only the ones that are not there yet
stills [clip ...]                            only the still pictures
"""
import ctypes
import json
import os
import sys
import time

sys.dont_write_bytecode = True
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
try:  # stay out of the way of other programs
    ctypes.windll.kernel32.SetPriorityClass(ctypes.c_void_p(-1), 0x4000)
except AttributeError:
    pass

import bpy
import numpy as np

import clips
import model
import webp

WORK, EXPORT = os.path.join(HERE, "work"), os.path.join(HERE, "export")
TMP = os.path.join(WORK, "_frame%d" % os.getpid())


def start(res, samples=16):
    os.makedirs(WORK, exist_ok=True)
    os.makedirs(EXPORT, exist_ok=True)
    sc = model.studio(res, samples)
    i = sc.render.image_settings
    i.file_format, i.color_mode, i.compression = "PNG", "RGBA", 0
    g = model.Gama()
    g.apply(model.pose())
    bpy.ops.render.render()          # warm-up; the first picture can differ slightly
    return sc, g


def shot(sc, g, p=None):
    if p is not None:
        g.apply(p)
    sc.render.filepath = TMP + ".png"
    bpy.ops.render.render(write_still=True)
    return webp.pixels(TMP + ".png")


def preview(out, px, size, names):
    import sheet
    sc, g = start(px, 8)
    n = 12
    each = list(model.SIZES) if size == "all" else [size]
    names = [(spec, z) for spec in names for z in each if z in clips.sizes(spec.partition(":")[0])]
    H = px + 4
    C = np.ones((len(names) * H, n * px, 3), np.float32) * 0.5
    for r, (spec, size) in enumerate(names):
        name, _, span = spec.partition(":")
        dur = clips.CLIPS[name][1]
        a, b = (float(v) for v in span.split("-")) if span else (0.0, dur)
        bg = sheet.DARK if r % 2 else sheet.LIGHT
        for k in range(n):
            t = a + (b - a) * k / n
            im = shot(sc, g, clips.at(name, t, model.SIZES[size])).astype(np.float32) / 255
            C[r * H:r * H + px, k * px:(k + 1) * px] = sheet.over(im, bg)
    sheet.save(os.path.abspath(out), C)


SIDE = 448                 # pixels. He is shown at 152 dp, which is less on nearly every phone


def palette(k=56):
    sc, g = start(SIDE)
    S = []
    for name, t, z in (("goal_reached", 0.60, "round"), ("one_coin", 2.20, "slim"), ("careful", 0.95, "slim"), ("moth", 1.30, "slim"),
                       ("hum", 1.3, "normal"), ("dizzy", 1.0, "normal"), ("sigh", 1.4, "slim"), ("idle", 0, "round"), ("jingle", 0.9, "round")):
        S.append(shot(sc, g, clips.at(name, t, model.SIZES[z])))
    for name, t in (("idle", 0), ("poked", 0.18), ("poked", 0.95), ("entry_logged", 0.46), ("payday", 0.9),
                    ("payday", 2.2), ("big_purchase", 0.42), ("bill_due", 1.0), ("goal_reached", 1.24),
                    ("coin_count", 1.22), ("quiet", 1.5), ("careful", 0.8)):
        S.append(shot(sc, g, clips.at(name, t, model.NORMAL)))
    pal = webp.make_palette(S, k)
    with open(webp.PALETTE, "w", newline="\n") as f:
        json.dump(["%02X%02X%02X%02X" % tuple(int(v) for v in c) for c in pal], f, indent=0)
        f.write("\n")
    print("DONE palette", len(pal))


PIXEL = 2.86 / SIDE        # size of one pixel at his distance


def record(sc, g, name, size):
    """The frames of one clip. Where he hardly moves, a frame simply stays longer."""
    loop = clips.CLIPS[name][2]
    small, longest = (0.35, 200) if loop else (0.8, 100)
    plan, out, held = clips.times(name), [], None
    for i, (t, ms) in enumerate(plan):
        g.apply(clips.at(name, t, size))
        # What is hidden counts as well: a cloud that is gone has not moved.
        now = [np.append(p.P.ravel(), 99.0 * p.ob.hide_render) for p in g.parts.values()]
        far = 99.0 if held is None else max(float(np.abs(a - b).max()) for a, b in zip(now, held)) / PIXEL
        last = i == len(plan) - 1 and not loop
        if far == 0 or (far < small and not last and out[-1][1] + ms <= longest):
            out[-1][1] += ms
            continue
        out.append([webp.flatten(shot(sc, g)), ms])
        held = now
    return out


def render(names, only_stills=False):
    sc, g = start(SIDE)
    t0, rest = time.time(), {}
    for file, name, size in clips.jobs():
        if names == ["missing"]:
            if os.path.exists(os.path.join(EXPORT, file + "_still.webp")):
                continue
        elif names and name not in names and file not in names:
            continue
        pic = webp.still(webp.flatten(shot(sc, g, clips.at(name, clips.CLIPS[name][3], size))), TMP + ".webp")
        if only_stills:
            with open(os.path.join(EXPORT, file + "_still.webp"), "wb") as f:
                f.write(pic)
            print("DONE", file, "still", flush=True)
            continue
        frames = record(sc, g, name, size)
        data = webp.animate(frames, clips.CLIPS[name][2], TMP + ".webp")
        for tail, d in ((".webp", data), ("_still.webp", pic)):
            with open(os.path.join(EXPORT, file + tail), "wb") as f:
                f.write(d)
        print("DONE %s frames %d kB %d (%.0f a frame) still %d kB, %.0f s so far" % (
            file, len(frames), len(data) / 1000, len(data) / len(frames), len(pic) / 1000, time.time() - t0),
            flush=True)


a = sys.argv[sys.argv.index("--") + 1:]
try:
    if a[0] == "preview":
        preview(a[1], int(a[2]), a[3], a[4:])
    elif a[0] == "palette":
        palette(*(int(v) for v in a[1:]))
    elif a[0] == "render":
        render(a[1:])
    elif a[0] == "stills":
        render(a[1:], True)
finally:
    for ext in (".png", ".webp"):
        if os.path.exists(TMP + ext):
            os.remove(TMP + ext)
