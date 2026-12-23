# Render all Drako animation loops: python render_all.py [loop,...] [res] [samples]
import sys, os, time, math, bpy
import numpy as np
from mathutils import Vector, Matrix
import os
BASE = os.environ.get('DRAKO_OUT', os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, BASE)
bpy.ops.wm.read_factory_settings(use_empty=True)
import drako_lib as dl, poses as P

which = sys.argv[1].split(',') if len(sys.argv) > 1 else ['idle', 'cheer', 'sleep', 'fly', 'shy', 'wake', 'hero']
RES = int(sys.argv[2]) if len(sys.argv) > 2 else 512
SPP = int(sys.argv[3]) if len(sys.argv) > 3 else 32
sc, cam = dl.setup_scene(RES, SPP)
d = dl.Drako()

def blend_cfg(a, b, w):
    ya = a[4] if len(a) > 4 else 0.0; yb = b[4] if len(b) > 4 else 0.0
    mix = lambda u, v: tuple(np.array(u) * (1 - w) + np.array(v) * w)
    return ('world', mix(a[1], b[1]), mix(a[2], b[2]), mix(a[3], b[3]), ya * (1 - w) + yb * w)

OFF = {}
def shifted(p, v):
    v = np.asarray(v, float)
    p = dict(p); p['head'] = Matrix.Translation(Vector(v)) @ p['head']
    if 'C' in p: p['C'] = p['C'] + v[None]
    else: p['body'] = [tuple(np.array(q) + v) for q in p['body']]
    return p

def wake(t):
    a, b = shifted(P.sleep(0.0), OFF['sleep']), shifted(P.idle(0.0), OFF['idle'])
    d.spine(a); A = dict(d.last); d.spine(b); B = dict(d.last)
    s = np.linspace(0, 1, dl.NS)
    w = dl.smooth((t - 0.38 * s) / 0.62)
    C = A['C'] * (1 - w[:, None]) + B['C'] * w[:, None]
    wh = float(dl.smooth(t / 0.62))
    # head: lerp location, slerp rotation, little lift arc
    la, ra, sa = a['head'].decompose(); lb, rb, sb = b['head'].decompose()
    loc = la.lerp(lb, wh) + Vector((0, 0, 0.35 * math.sin(math.pi * wh)))
    rot = ra.slerp(rb, wh)
    head = Matrix.LocRotScale(loc, rot, sa)
    # move neck start onto the head so it stays attached
    d0 = A['d0'] * (1 - wh) + B['d0'] * wh
    tw = A['tw'] * (1 - w) + B['tw'] * w
    P0 = np.array(head @ Vector((0, 0.12, -0.10)))
    C = C + (P0 - C[0])[None] * np.exp(-s / 0.08)[:, None]
    s_ = s
    legs = {k: blend_cfg(a['legs'][k], b['legs'][k], float(dl.smooth((t - (0.15 if k[0] == 'F' else 0.45)) / 0.5))) for k in a['legs']}
    lid = P.CLOSED + (P.OPEN - P.CLOSED) * float(dl.smooth((t - 0.2) / 0.25))
    if t > 0.7: lid = P.blink(t * 23, 23, 19.5)
    return dict(head=head, C=C, d0=d0, tw=tw, legs=legs, lid=lid, wph=t * 2 * math.pi, wamp=0.35 + 0.65 * wh)

def idle_f(f, n): p = P.idle(f / n); p['lid'] = P.blink(f, n, 26); return p
def fly_f(f, n): p = P.fly(f / n); p['lid'] = P.blink(f, n, 14); return p
LOOPS = {
    'idle': (36, idle_f),
    'cheer': (24, lambda f, n: P.cheer(f / n)),
    'sleep': (36, lambda f, n: P.sleep(f / n)),
    'fly': (36, fly_f),
    'shy': (24, lambda f, n: P.shy(f / n)),
    'wake': (24, lambda f, n: wake(f / (n - 1))),
}
meshes = lambda: [o for o in bpy.data.objects if o.type == 'MESH']

def relight(center):
    for o in [o for o in bpy.data.objects if o.type == 'LIGHT']:
        bpy.data.objects.remove(o)
    dl.place_lights(center)

log = open(BASE + '/render_log.txt', 'a')
T0 = time.time()
fwd, right, up = dl.cam_basis()
def loop_bounds(fn, n, off=(0, 0, 0)):
    B = None
    for f in range(n):
        p = fn(f, n); d.apply(shifted(p, off) if 'body' in p or 'C' in p else p)
        b = dl.frame_bounds(meshes())
        B = b if B is None else (min(B[0], b[0]), max(B[1], b[1]), min(B[2], b[2]), max(B[3], b[3]))
    return B
# 1) per-loop offset: centre horizontally (camera right) and put lowest point on ground line (projected y = 0)
EXT = {}
for name in ['idle', 'cheer', 'sleep', 'fly', 'shy']:
    n, fn = LOOPS[name]
    x0, x1, y0, y1 = loop_bounds(fn, n)
    OFF[name] = np.array(right) * (-(x0 + x1) / 2) + np.array([0, 0, -y0 / up.z])
for name in ['idle', 'cheer', 'sleep', 'fly', 'shy', 'wake']:
    n, fn = LOOPS[name]
    EXT[name] = loop_bounds(fn, n, OFF.get(name, (0, 0, 0)))
W = max(max(abs(e[0]), abs(e[1])) for e in EXT.values()) * 2
Hh = max(e[3] for e in EXT.values())
S = max(W / 0.92, Hh / 0.93)
cx, cy = 0.0, S / 2 - 0.04 * S
print('shared ortho_scale', round(S, 4), 'extents', {k: [round(x, 3) for x in v] for k, v in EXT.items()}, file=log, flush=True)
center = Vector(right) * cx + Vector(up) * cy
cam.location = center - fwd * 30; cam.rotation_euler = fwd.to_track_quat('-Z', 'Y').to_euler()
cam.data.ortho_scale = S; cam.data.clip_end = 100
relight(center)
for name in which:
    if name == 'hero':
        sc.render.resolution_x = sc.render.resolution_y = 1024; sc.cycles.samples = 128
        d.apply(idle_f(0, 36)); c = dl.set_camera(cam, dl.frame_bounds(meshes()), 0.06)
        sc.render.filepath = BASE + '/out/hero.png'; t = time.time(); bpy.ops.render.render(write_still=True)
        print('hero', time.time() - t, file=log, flush=True)
        bpy.ops.file.pack_all()
        bpy.ops.wm.save_as_mainfile(filepath=BASE + '/drako.blend')
        continue
    n, fn = LOOPS[name]
    os.makedirs(f'{BASE}/out/{name}', exist_ok=True)
    for f_ in os.listdir(f'{BASE}/out/{name}'): os.remove(f'{BASE}/out/{name}/{f_}')
    t = time.time()
    for f in range(n):
        p = fn(f, n)
        d.apply(shifted(p, OFF[name]) if name in OFF else p)
        sc.render.filepath = f'{BASE}/out/{name}/{f:04d}.png'
        bpy.ops.render.render(write_still=True)
    print(name, n, 'frames', round(time.time() - t, 1), 's', file=log, flush=True)
print('total', round(time.time() - T0, 1), file=log, flush=True)
