"""Puts rendered pictures side by side on the app's two backgrounds.

blender -b --factory-startup -P sheet.py -- out.png cell crop columns FOLDER name[=label] ...
A name can start with d: for the dark background (light is the default).
"""
import os
import sys

sys.dont_write_bytecode = True
import numpy as np
import OpenImageIO as oiio

LIGHT = np.array([0xF6, 0xF8, 0xF5], np.float32) / 255
DARK = np.array([0x0E, 0x15, 0x12], np.float32) / 255


def load(path):
    """Straight-alpha picture, values as stored (not made linear)."""
    cfg = oiio.ImageSpec(); cfg.attribute("oiio:UnassociatedAlpha", 1)
    i = oiio.ImageInput.open(path, cfg)
    a = i.read_image("float"); i.close()
    return np.asarray(a, np.float32)


def over(img, bg):
    a = img[..., 3:4]
    return img[..., :3] * a + bg * (1 - a)


def resize(img, n):
    """Clean shrink of an opaque picture."""
    if img.shape[0] == n and img.shape[1] == n:
        return img
    src = oiio.ImageBuf(np.ascontiguousarray(img))
    dst = oiio.ImageBufAlgo.resize(src, roi=oiio.ROI(0, n, 0, n, 0, 1, 0, 3))
    return np.asarray(dst.get_pixels(oiio.FLOAT)).reshape(n, n, 3)


def text(canvas, x, y, s, size, col):
    """Writes s centred on x, y with Blender's own font."""
    import blf
    import imbuf
    blf.size(0, size)
    w, h = (int(v) + 12 for v in blf.dimensions(0, s))
    ib = imbuf.new((w, h + 8))
    blf.color(0, 1, 1, 1, 1)
    blf.position(0, 6, 9, 0)
    with blf.bind_imbuf(0, ib):
        blf.draw_buffer(0, s)
    tmp = os.path.join(os.path.dirname(os.path.abspath(__file__)), "work", "_text%d.png" % os.getpid())
    ib.file_type = "PNG"
    imbuf.write(ib, filepath=tmp)
    m = load(tmp)[..., :3].max(-1, keepdims=True)
    os.remove(tmp)
    y0, x0 = int(y - m.shape[0] / 2), int(x - m.shape[1] / 2)
    spot = canvas[y0:y0 + m.shape[0], x0:x0 + m.shape[1]]
    spot[:] = spot * (1 - m) + np.asarray(col, np.float32) * m
    return canvas


def save(path, img):
    h, w, _ = img.shape
    spec = oiio.ImageSpec(w, h, 3, "uint8")
    o = oiio.ImageOutput.create(path)
    o.open(path, spec); o.write_image(np.ascontiguousarray(np.clip(img, 0, 1))); o.close()


def sheet(out, cell, crop, cols, folder, items):
    names = [i.partition("=") for i in items]
    tag = 34 if any(n[2] for n in names) else 0
    rows = -(-len(names) // cols)
    H = cell + tag
    C = np.ones((rows * H, cols * cell, 3), np.float32) * LIGHT
    todo = []
    for k, (n, _, lab) in enumerate(names):
        y, x = (k // cols) * H, (k % cols) * cell
        bg, fg = LIGHT, DARK
        if n.startswith("d:"):
            n, bg, fg = n[2:], DARK, LIGHT
        C[y:y + H, x:x + cell] = bg
        im = over(load(os.path.join(folder, n + ".png")), bg)
        if crop:
            im = im[crop:-crop, crop:-crop]
        C[y:y + cell, x:x + cell] = resize(im, cell)
        if lab:
            todo.append((x + cell / 2, y + cell + tag / 2 - 6, lab, fg))
    for x, y, lab, fg in todo:
        C = text(C, x, y, lab, 20, fg)
    save(out, C)


if __name__ == "__main__":
    a = sys.argv[sys.argv.index("--") + 1:]
    sheet(a[0], int(a[1]), int(a[2]), int(a[3]), a[4], a[5:])
