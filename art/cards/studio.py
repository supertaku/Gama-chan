"""Blender: a sheet as a real thing under one soft light from the upper left, seen straight from the front."""
import os

import bpy
import numpy as np

from draw import S

UNIT = 100.0                # pixels for one Blender unit


def _picture(name, a):
    h, w = a.shape[:2]
    full = np.ones((h, w, 4), np.float32)
    full[..., :3] = a if a.ndim == 3 else a[..., None]
    im = bpy.data.images.new(name, w, h, alpha=False, float_buffer=True)
    im.colorspace_settings.name = "Non-Color"
    im.pixels.foreach_set(full[::-1].ravel())
    im.update()
    return im


def _light(kind, name, at, look, power, size=1.0, diffuse=True, glossy=True):
    d = bpy.data.lights.new(name, kind)
    d.energy = power
    if kind == "AREA":
        d.shape, d.size = "DISK", size
    else:
        d.angle = size
    o = bpy.data.objects.new(name, d)
    bpy.context.collection.objects.link(o)
    o.location = at
    from mathutils import Vector
    o.rotation_euler = (Vector(look) - Vector(at)).to_track_quat("-Z", "Y").to_euler()
    o.visible_diffuse, o.visible_glossy = diffuse, glossy
    return o


def _world(sky):
    """Something for the metal to reflect: light above to the left, dark below to the right."""
    w = bpy.data.worlds.new("room")
    bpy.context.scene.world = w
    w.use_nodes = True
    t = w.node_tree
    t.nodes.clear()
    co, dot = t.nodes.new("ShaderNodeTexCoord"), t.nodes.new("ShaderNodeVectorMath")
    ramp, bg, out = (t.nodes.new(n) for n in ("ShaderNodeValToRGB", "ShaderNodeBackground", "ShaderNodeOutputWorld"))
    dot.operation = "DOT_PRODUCT"
    dot.inputs[1].default_value = (-0.5, 0.42, 0.5)
    e = ramp.color_ramp.elements
    e[0].position, e[0].color = 0.10, (0.05, 0.05, 0.055, 1)
    e[1].position, e[1].color = 0.80, (1, 1, 1, 1)
    m = e.new(0.50)
    m.color = (0.55, 0.55, 0.56, 1)
    bg.inputs[1].default_value = sky
    t.links.new(co.outputs["Generated"], dot.inputs[0])
    t.links.new(dot.outputs["Value"], ramp.inputs[0])
    t.links.new(ramp.outputs[0], bg.inputs[0])
    t.links.new(bg.outputs[0], out.inputs[0])
    w.cycles_visibility.diffuse = False


def render(sheet, sheen=1.0, samples=48, part=1):
    """The colours of the finished picture as light, one row after the other from the top. [part] 2 is half as large."""
    bpy.ops.wm.read_factory_settings(use_empty=True)
    sc, r = bpy.context.scene, bpy.context.scene.render
    r.engine = "CYCLES"
    _fast(sc)
    sc.cycles.samples, sc.cycles.use_adaptive_sampling, sc.cycles.use_denoising = samples, False, True
    sc.cycles.denoiser = "OPENIMAGEDENOISE"
    sc.cycles.max_bounces = 2
    sc.cycles.seed = 7
    r.resolution_x, r.resolution_y, r.resolution_percentage = sheet.w // part, sheet.h // part, 100
    sc.view_settings.view_transform = "Raw"
    w, h = sheet.w / UNIT, sheet.h / UNIT

    bpy.ops.mesh.primitive_plane_add(size=1)
    card = bpy.context.object
    card.scale = (w, h, 1)
    m = bpy.data.materials.new("card")
    m.use_nodes = True
    t = m.node_tree
    b = t.nodes["Principled BSDF"]

    def feed(name, a, socket):
        n = t.nodes.new("ShaderNodeTexImage")
        n.image, n.extension = _picture(name, a), "EXTEND"
        t.links.new(n.outputs["Color"], b.inputs[socket])

    feed("color", sheet.color, "Base Color")
    feed("rough", sheet.rough, "Roughness")
    feed("metal", sheet.metal, "Metallic")
    feed("normal", sheet.normals(), "Normal")
    b.inputs["Specular IOR Level"].default_value = 0.16      # little of the room, so that black stays black
    card.data.materials.append(m)

    # The colours come from the first light alone, and the shine from the others.
    _light("SUN", "colour", (-4, 5, 12), (0, 0, 0), 3.35, 0.5, glossy=False)
    _light("AREA", "shine", (-w * 0.62, h * 0.95, 7.5), (-w * 0.2, h * 0.2, 0), 1150 * sheen, 7, diffuse=False)
    _light("AREA", "edge", (w * 1.1, -h * 1.6, 5), (0, 0, 0), 700 * sheen, 3, diffuse=False)
    _world(0.75)

    c = bpy.data.cameras.new("front")
    c.type, c.ortho_scale = "ORTHO", max(w, h)
    o = bpy.data.objects.new("front", c)
    o.location = (0, 0, 20)
    bpy.context.collection.objects.link(o)
    sc.camera = o

    f = r.image_settings
    f.file_format, f.color_depth, f.color_mode = "OPEN_EXR", "32", "RGB"
    path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "work", "_render%d.exr" % os.getpid())
    r.filepath = path
    try:
        bpy.ops.render.render(write_still=True)
    except RuntimeError:        # a graphics card that does not get along with this Blender
        sc.cycles.device = "CPU"
        bpy.ops.render.render(write_still=True)
    im = bpy.data.images.load(path)
    a = np.empty(r.resolution_x * r.resolution_y * 4, np.float32)
    im.pixels.foreach_get(a)
    os.remove(path)
    return a.reshape(r.resolution_y, r.resolution_x, 4)[::-1, :, :3].copy()


def _fast(sc):
    """The graphics card when there is one that can."""
    try:
        p = bpy.context.preferences.addons["cycles"].preferences
        for kind in ("CUDA", "HIP", "ONEAPI"):
            try:
                p.compute_device_type = kind
            except TypeError:
                continue
            p.get_devices()
            found = [d for d in p.devices if d.type == kind]
            if found:
                for d in p.devices:
                    d.use = d.type == kind
                sc.cycles.device = "GPU"
                return
    except KeyError:
        pass
