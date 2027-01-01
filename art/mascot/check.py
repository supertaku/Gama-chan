"""Checks the finished files in export/. Run it inside Blender, see README.md.

Reads every clip back frame by frame, the way a phone does, and looks for:
wrong rest poses, jumps, art that touches the border, lost parts, notes in the files.
"""
import getpass
import os
import re
import sys

sys.dont_write_bytecode = True
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import numpy as np

import clips
import webp

EXPORT, TMP = os.path.join(HERE, "export"), os.path.join(HERE, "work", "_check%d.webp" % os.getpid())
# the name of whoever runs this, looked up now so it is never written down here
NOTES = re.compile(rb"(?i)users[\\/]|appdata|blender|" + re.escape(getpass.getuser().encode()))
GOOD = {"VP8X", "ANIM", "ANMF", "VP8L", "ALPH", "VP8 "}


def box(a):
    m = a[..., 3] > 0
    ys, xs = np.flatnonzero(m.any(1)), np.flatnonzero(m.any(0))
    return int(xs[0]), int(ys[0]), int(xs[-1]), int(ys[-1])


def read(name):
    with open(os.path.join(EXPORT, name), "rb") as f:
        return f.read()


def step(a, b):
    """How different two pictures are: mean change over the whole picture."""
    p, q = (webp._premult(x) for x in (a, b))
    return float(np.abs(p - q).mean())


def same(p, q):
    """The same picture, but for a few pixels of an edge that another graphics card draws differently."""
    far = np.abs(np.asarray(p, dtype=float) - np.asarray(q, dtype=float)).max(-1)
    return np.count_nonzero(far) <= 20 and far.max() * (1 if far.max() > 1 else 255) <= 40


def main():
    bad, total, rows, rest = [], 0, [], {}
    todo = clips.jobs()
    for file, name, size in todo:
        for tail in (".webp", "_still.webp"):
            if not os.path.exists(os.path.join(EXPORT, file + tail)):
                bad.append(file + tail + " is missing")
    if not bad:
        for k, v in (("slim", 0.0), ("normal", 0.5), ("round", 1.0)):
            rest[v] = webp.play(read(f"gama_idle_{k}.webp"), TMP)[0][0][0]
    for file, name, size in todo:
        if bad and "missing" in bad[0]:
            break
        data, pic = read(file + ".webp"), read(file + "_still.webp")
        total += len(data) + len(pic)
        for d, kind in ((data, "clip"), (pic, "still")):
            tags = {t.decode("latin1") for t, _ in webp.chunks(d)}
            if tags - GOOD:
                bad.append(f"{file} {kind}: extra blocks {tags - GOOD}")
            if NOTES.search(d):
                bad.append(f"{file} {kind}: holds readable text about this computer")
        fr, loop = webp.play(data, TMP)
        looping = clips.CLIPS[name][2]
        ms = sum(m for _, m in fr)
        if loop != (0 if looping else 1):
            bad.append(f"{file}: wrong loop setting")
        if ms != round(clips.CLIPS[name][1] * 1000):
            bad.append(f"{file}: lasts {ms} ms")
        a, b = clips.RESIZE.get(name, (size, size))
        if name not in ("sleeping", "quiet") and not same(fr[0][0], rest[a]):
            bad.append(f"{file}: does not start at rest")
        if not looping and not same(fr[-1][0], rest[b]):
            bad.append(f"{file}: does not end at rest")
        steps = [step(p[0], q[0]) for p, q in zip(fr, fr[1:])]
        if looping and step(fr[-1][0], fr[0][0]) > 1.25 * max(steps):
            bad.append(f"{file}: jumps where it loops")
        far = fr[0][0].shape[0] - 1
        edge = min(min(x0, y0, far - x1, far - y1) for x0, y0, x1, y1 in (box(p) for p, _ in fr))
        if edge < 2:
            bad.append(f"{file}: touches the border")
        rows.append((file, len(fr), ms, len(data), len(pic), edge, max(steps)))
    for r in rows:
        print("CHECK %-34s %3d frames %5d ms %5d kB still %3d kB  border %3d px  biggest step %.1f" % (
            r[0], r[1], r[2], r[3] // 1000, r[4] // 1000, r[5], r[6]))
    print("CHECK total %.2f MB in %d files" % (total / 1e6, 2 * len(rows)))
    print("CHECK PROBLEMS:", len(bad))
    for b in bad:
        print("CHECK  -", b)
    if os.path.exists(TMP):
        os.remove(TMP)


main()
