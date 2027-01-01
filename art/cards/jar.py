"""The savings jar of a goal: a glass jar with more and more gold coins in it. The coins are real things that fall into
it once, and each picture shows the lowest of them. Run it inside Blender, see README.md.

jar.py [OUT.png]          all the pictures, and a sheet of them side by side
"""
import math
import os
import sys

sys.dont_write_bytecode = True
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import bpy
import numpy as np
from mathutils import Vector

import studio

EXPORT = os.path.join(HERE, "export", "drawable-nodpi")
WIDE, HIGH, LEVELS, COINS = 330, 390, 10, 205

# From the middle of the bottom outward and up, then back down the inside.
OUTER = [(0, 0), (0.80, 0), (0.93, 0.04), (1.0, 0.16), (1.0, 1.62), (0.96, 1.80), (0.84, 1.95), (0.80, 2.04), (0.80, 2.16),
         (0.86, 2.20), (0.87, 2.27), (0.83, 2.31)]
INNER = [(0.77, 2.29), (0.74, 2.16), (0.74, 2.02), (0.79, 1.92), (0.90, 1.77), (0.94, 1.60), (0.94, 0.20), (0.87, 0.11), (0, 0.10)]


def lathe(name, profile, around=72):
    v, f = [], []
    for r, z in profile:
        v += [(r * math.cos(a * math.tau / around), r * math.sin(a * math.tau / around), z) for a in range(around)]
    for i in range(len(profile) - 1):
        for a in range(around):
            b = (a + 1) % around
            f.append((i * around + a, i * around + b, (i + 1) * around + b, (i + 1) * around + a))
    m = bpy.data.meshes.new(name)
    m.from_pydata(v, [], f)
    m.validate()
    m.shade_smooth()
    o = bpy.data.objects.new(name, m)
    bpy.context.collection.objects.link(o)
    return o


def shiny(name, color, rough, metal=0.0, glass=0.0):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    b = m.node_tree.nodes["Principled BSDF"]
    for k, v in (("Base Color", (*color, 1)), ("Roughness", rough), ("Metallic", metal), ("Transmission Weight", glass), ("IOR", 1.16 if glass else 1.5)):
        b.inputs[k].default_value = v
    return m


def coin_mesh():
    r, t = 0.265, 0.033
    o = lathe("coin", [(0, t * 0.72), (r * 0.76, t * 0.72), (r * 0.80, t), (r * 0.95, t), (r, t * 0.6), (r, -t * 0.6), (r * 0.95, -t),
                       (r * 0.80, -t), (r * 0.76, -t * 0.72), (0, -t * 0.72)], 40)
    return o.data, o


def fall(sc, mesh):
    """Drops the coins one after the other and lets them come to rest."""
    wall = lathe("wall", [(0, 0.10), (0.86, 0.11), (0.93, 0.20), (0.93, 32.0)], 40)
    bpy.ops.rigidbody.world_add()
    world = sc.rigidbody_world
    world.substeps_per_frame, world.solver_iterations = 12, 20

    def body(o, kind, shape):
        bpy.context.view_layer.objects.active = o
        o.select_set(True)
        bpy.ops.rigidbody.object_add(type=kind)
        b = o.rigid_body
        b.collision_shape, b.friction, b.restitution = shape, 0.45, 0.05
        b.use_margin, b.collision_margin = True, 0.004
        o.select_set(False)
        return b

    body(wall, "PASSIVE", "MESH")
    rng = np.random.default_rng(11)
    coins = []
    for i in range(COINS):
        o = bpy.data.objects.new("coin%d" % i, mesh)
        bpy.context.collection.objects.link(o)
        a, r = rng.random() * math.tau, 0.55 * math.sqrt(rng.random())
        o.location = (r * math.cos(a), r * math.sin(a), 0.6 + 0.13 * i)
        o.rotation_euler = (rng.normal(0, 0.5), rng.normal(0, 0.5), 0)
        b = body(o, "ACTIVE", "CONVEX_HULL")
        b.linear_damping, b.angular_damping = 0.1, 0.35
        coins.append(o)
    end = 330
    world.point_cache.frame_end = sc.frame_end = end
    for f in range(1, end + 1):
        sc.frame_set(f)
    deps = bpy.context.evaluated_depsgraph_get()
    rest = [o.evaluated_get(deps).matrix_world.copy() for o in coins]
    bpy.ops.rigidbody.world_remove()
    for o, m in zip(coins, rest):
        o.matrix_world = m
    bpy.data.objects.remove(wall)
    # One may slip through the glass. It is left out.
    inside = [o for o in coins if 0 < o.matrix_world.translation.z < 2.0]
    for o in set(coins) - set(inside):
        bpy.data.objects.remove(o)
    return sorted(inside, key=lambda o: o.matrix_world.translation.z)


def main(out=None):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    sc, r = bpy.context.scene, bpy.context.scene.render
    mesh, first = coin_mesh()
    coins = fall(sc, mesh)
    bpy.data.objects.remove(first)
    tops = [o.matrix_world.translation.z for o in coins]
    print("DONE falling, %d from %.2f to %.2f" % (len(tops), tops[0], tops[-1]), flush=True)
    golds = [shiny("gold%d" % i, c, 0.26, 1.0) for i, c in enumerate(((0.93, 0.62, 0.17), (0.88, 0.55, 0.13), (0.97, 0.70, 0.26)))]
    mesh.materials.append(golds[0])
    for i, o in enumerate(coins):
        o.material_slots[0].link = "OBJECT"
        o.material_slots[0].material = golds[i % 3]
    jar = lathe("jar", OUTER + INNER)
    jar.data.materials.append(shiny("glass", (0.90, 0.98, 0.95), 0.02, 0.0, 1.0))

    r.engine = "CYCLES"
    studio._fast(sc)
    c = sc.cycles
    c.samples, c.use_adaptive_sampling, c.use_denoising, c.denoiser = 64, False, True, "OPENIMAGEDENOISE"
    c.max_bounces, c.transmission_bounces, c.transparent_max_bounces, c.seed = 10, 8, 8, 7
    c.caustics_reflective = c.caustics_refractive = False
    c.film_transparent_glass, c.film_transparent_roughness = True, 0.1
    r.film_transparent = True
    r.resolution_x, r.resolution_y, r.resolution_percentage = WIDE, HIGH, 100
    sc.view_settings.view_transform = "Standard"
    studio._light("AREA", "window", (-4.5, -4.0, 5.0), (0, 0, 1), 520, 3.0)
    studio._light("AREA", "edge", (4.5, 1.5, 2.5), (0, 0, 1.2), 260, 1.6)
    studio._light("AREA", "front", (1.0, -7, 2.0), (0, 0, 1), 130, 4.0)
    studio._world(0.9)
    for e in sc.world.node_tree.nodes["Color Ramp"].color_ramp.elements:       # no black room in the glass
        e.color = [max(v, 0.34) for v in e.color]
    cam = bpy.data.cameras.new("front")
    cam.type, cam.ortho_scale = "ORTHO", 2.72
    o = bpy.data.objects.new("front", cam)
    at, look = Vector((0, -8, 3.0)), Vector((0, 0, 1.17))
    o.location = at
    o.rotation_euler = (look - at).to_track_quat("-Z", "Y").to_euler()
    bpy.context.collection.objects.link(o)
    sc.camera = o
    f = r.image_settings
    f.file_format, f.color_mode, f.quality = "WEBP", "RGBA", 88
    for level in range(LEVELS + 1):
        shown = round(len(coins) * level / LEVELS)
        for i, coin in enumerate(coins):
            coin.hide_render = i >= shown
        r.filepath = os.path.join(EXPORT, "jar_%02d.webp" % level)
        bpy.ops.render.render(write_still=True)
        print("DONE jar", level, os.path.getsize(r.filepath) // 1000, "kB", flush=True)


main(*sys.argv[sys.argv.index("--") + 1:])
