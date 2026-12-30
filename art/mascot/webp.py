"""Animated WebP in plain Python, on top of the picture library inside Blender.

He is drawn in flat colours, so every frame uses one small shared palette and is
stored without loss. Only the part that changed since the last frame is kept.
Nothing but picture data is written: no notes, dates, names or folders.
"""
import json
import os
import struct

import numpy as np
import OpenImageIO as oiio

HERE = os.path.dirname(os.path.abspath(__file__))
PALETTE = os.path.join(HERE, "palette.json")


# ---------------------------------------------------------------- file blocks

def chunks(data):
    if data[:4] != b"RIFF" or data[8:12] != b"WEBP":
        raise ValueError("not a WebP picture")
    i = 12
    while i + 8 <= len(data):
        tag, n = data[i:i + 4], struct.unpack("<I", data[i + 4:i + 8])[0]
        yield tag, data[i + 8:i + 8 + n]
        i += 8 + n + (n & 1)


def _chunk(tag, body):
    return tag + struct.pack("<I", len(body)) + body + (b"\0" if len(body) & 1 else b"")


def _u24(n):
    return struct.pack("<I", n)[:3]


def _riff(body):
    return b"RIFF" + struct.pack("<I", len(body) + 4) + b"WEBP" + body


# ---------------------------------------------------------------- pictures

def pixels(path):
    """A rendered PNG as straight-alpha bytes."""
    c = oiio.ImageSpec()
    c.attribute("oiio:UnassociatedAlpha", 1)
    i = oiio.ImageInput.open(path, c)
    a = np.asarray(i.read_image("uint8"))
    i.close()
    return a


def _premult(rgba):
    f = rgba.astype(np.float32)
    f[..., :3] *= f[..., 3:] / 255
    return f


def make_palette(samples, k):
    """The flat colours exactly, then the best blends for soft edges."""
    packed = np.concatenate([s.reshape(-1, 4) for s in samples])
    packed = packed[packed[:, 3] > 3]
    u, n = np.unique(packed, axis=0, return_counts=True)
    order = np.argsort(-n)
    keep = []
    for i in order[:400]:
        if n[i] < len(samples) * 25 or len(keep) >= k // 2:
            break
        if all(np.abs(u[i].astype(int) - q).max() > 3 for q in keep):
            keep.append(u[i].astype(int))
    fixed = _premult(np.array(keep, np.uint8))
    pts, w = _premult(u), np.sqrt(n.astype(np.float32))
    near = ((pts[:, None] - fixed[None]) ** 2).sum(-1).min(1)
    more = []
    for _ in range(k - 1 - len(fixed)):
        i = int(np.argmax(near * np.sqrt(w)))
        more.append(pts[i])
        near = np.minimum(near, ((pts - pts[i]) ** 2).sum(1))
    more = np.array(more)
    for _ in range(12):
        cen = np.vstack([fixed, more])
        lab = ((pts[:, None] - cen[None]) ** 2).sum(-1).argmin(1) - len(fixed)
        for j in range(len(more)):
            q = lab == j
            if q.any():
                more[j] = (pts[q] * w[q, None]).sum(0) / w[q].sum()
    cen = np.vstack([np.zeros((1, 4)), fixed, more])
    a = cen[:, 3:4]
    rgb = np.where(a > 0, cen[:, :3] * 255 / np.maximum(a, 1), 0)
    out = np.clip(np.round(np.hstack([rgb, a])), 0, 255).astype(np.uint8)
    out[0] = 0
    return out


_pal = None


def flatten(rgba):
    """Every pixel -> the nearest palette colour."""
    global _pal
    if _pal is None:
        with open(PALETTE) as f:
            _pal = np.array([[int(c[i:i + 2], 16) for i in (0, 2, 4, 6)] for c in json.load(f)], np.uint8)
    u, inv = np.unique(np.ascontiguousarray(rgba).view(np.uint32), return_inverse=True)
    px = _premult(u.view(np.uint8).reshape(-1, 4))
    cen = _premult(_pal)
    lab = np.concatenate([((q[:, None] - cen[None]) ** 2).sum(-1).argmin(1)
                          for q in np.array_split(px, max(1, len(px) // 4000))])
    lab[px[:, 3] < 6] = 0
    return _pal[lab][inv].reshape(rgba.shape)


def _lossless(rgba, tmp):
    h, w, _ = rgba.shape
    s = oiio.ImageSpec(w, h, 4, "uint8")
    s.alpha_channel = 3
    s.attribute("oiio:UnassociatedAlpha", 1)
    s.attribute("Compression", "lossless")
    o = oiio.ImageOutput.create(tmp)
    if not o.open(tmp, s) or not o.write_image(np.ascontiguousarray(rgba)):
        raise RuntimeError(o.geterror())
    o.close()
    with open(tmp, "rb") as f:
        data = f.read()
    return b"".join(_chunk(t, b) for t, b in chunks(data) if t in (b"ALPH", b"VP8 ", b"VP8L"))


def still(rgba, tmp):
    h, w, _ = rgba.shape
    return _riff(_chunk(b"VP8X", bytes([0x10, 0, 0, 0]) + _u24(w - 1) + _u24(h - 1))
                 + _lossless(rgba, tmp))


def animate(frames, loop, tmp):
    """frames: list of (flattened picture, milliseconds)."""
    joined = []                             # frames that did not change last longer
    for a, ms in frames:
        if joined and np.array_equal(joined[-1][0], a):
            joined[-1][1] += ms
        else:
            joined.append([a, ms])
    h, w, _ = joined[0][0].shape
    out = [_chunk(b"VP8X", bytes([0x12, 0, 0, 0]) + _u24(w - 1) + _u24(h - 1)),
           _chunk(b"ANIM", b"\0\0\0\0" + struct.pack("<H", 0 if loop else 1))]
    last = None
    for a, ms in joined:
        x0, y0, x1, y1, over = 0, 0, w, h, False
        if last is not None:
            ch = (a != last).any(-1)
            ys, xs = np.flatnonzero(ch.any(1)), np.flatnonzero(ch.any(0))
            x0, y0, x1, y1 = xs[0] & ~1, ys[0] & ~1, xs[-1] + 1, ys[-1] + 1
        part = a[y0:y1, x0:x1]
        data = _lossless(part, tmp)
        if last is not None and (a[ch][:, 3] == 255).all():
            # only solid pixels changed: leave the others see-through
            alt = _lossless(np.where(ch[y0:y1, x0:x1, None], part, 0).astype(np.uint8), tmp)
            if len(alt) < len(data):
                data, over = alt, True
        head = (_u24(int(x0) // 2) + _u24(int(y0) // 2) + _u24(int(x1 - x0) - 1)
                + _u24(int(y1 - y0) - 1) + _u24(ms) + (b"\x00" if over else b"\x02"))
        out.append(_chunk(b"ANMF", head + data))
        last = a
    return _riff(b"".join(out))


# ---------------------------------------------------------------- reading back

def _open_still(data, tmp):
    with open(tmp, "wb") as f:
        f.write(data)
    return pixels(tmp)


def play(data, tmp):
    """Decodes a finished clip the way a phone does: list of (picture, ms), loop."""
    canvas, out, loop = None, [], None
    for t, b in chunks(data):
        if t == b"VP8X":
            w, h = (int.from_bytes(b[i:i + 3], "little") + 1 for i in (4, 7))
            canvas = np.zeros((h, w, 4), np.uint8)
        elif t == b"ANIM":
            loop = struct.unpack("<H", b[4:6])[0]
        elif t == b"ANMF":
            x, y, fw, fh, ms = (int.from_bytes(b[i:i + 3], "little") for i in (0, 3, 6, 9, 12))
            x, y, fw, fh = 2 * x, 2 * y, fw + 1, fh + 1
            pic = _open_still(_riff(_chunk(b"VP8X", bytes([0x10, 0, 0, 0]) + _u24(fw - 1) + _u24(fh - 1))
                                    + b[16:]), tmp)
            if pic.shape[2] == 3:
                pic = np.dstack([pic, np.full(pic.shape[:2], 255, np.uint8)])
            spot = canvas[y:y + fh, x:x + fw]
            spot[:] = pic if b[15] & 2 else np.where(pic[..., 3:] == 255, pic, spot)
            out.append((canvas.copy(), ms))
    return out, loop
