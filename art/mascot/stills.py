"""Renders the approval stills. See README.md for how to run it."""
import ctypes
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
import model
from model import pose

EXPR = {
    "rest": {},
    "blink": dict(lid=(1, 1), low=(1, 1)),
    "happy": dict(lid=(1, 1), low=(1, 1), happy=1, smile=16, bulge=0.03),
    "squeezed": dict(lid=(1, 1), low=(1, 1), squeeze=1, sq=0.93, smile=9),
    "careful": dict(lid=(0.30, 0.30), low=(0.10, 0.10), lidtilt=-0.16, look=(0.35, -0.15), smile=9),
    "asleep": dict(lid=(1, 1), low=(1, 1), sq=0.94, bulge=0.03, smile=10, lean=0.05, roll=2.5),
    "side": dict(look=(-1, 0.1), lean=-0.03),
    "open": dict(open=38, look=(0, 0.8), coins=((0.05, -0.25, 2.28, 20, 12, 1.0, 1),)),
}


def main():
    t0 = time.time()
    args = sys.argv[sys.argv.index("--") + 1:]
    out, res, names = os.path.abspath(args[0]), int(args[1]), args[2:]
    sc = model.studio(res)
    g = model.Gama()
    print("DONE setup %.1f" % (time.time() - t0))
    sc.render.image_settings.file_format = "PNG"
    sc.render.image_settings.color_mode = "RGBA"
    sc.render.image_settings.compression = 15
    jobs = []
    for n in names:                       # like normal.rest.0 = size.expression.turn
        size, ex, yaw = n.split(".")
        jobs.append((n, pose(size=model.SIZES[size], **{**EXPR[ex], "yaw": float(yaw)})))
    g.apply(jobs[0][1])
    bpy.ops.render.render()               # warm-up; the first picture can differ slightly
    print("DONE warm-up %.1f" % (time.time() - t0))
    for n, p in jobs:
        t = time.time()
        g.apply(p)
        t2 = time.time()
        sc.render.filepath = os.path.join(out, n + ".png")
        bpy.ops.render.render(write_still=True)
        print("DONE", n, "pose %.2f render %.2f" % (t2 - t, time.time() - t2))


main()
