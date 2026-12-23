# Drako - procedural stylized red Eastern dragon mascot (Blender bpy, headless)
import bpy, bmesh, math, os
import numpy as np
from mathutils import Vector, Matrix, Quaternion

import os
BASE = os.environ.get('DRAKO_OUT', os.path.dirname(os.path.abspath(__file__)))
TEX = BASE + '/tex'

# ----------------------------------------------------------------- utils
def lin(h, a=1.0):
    h = h.lstrip('#'); c = [int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)]
    f = lambda x: x / 12.92 if x <= 0.04045 else ((x + 0.055) / 1.055) ** 2.4
    return (f(c[0]), f(c[1]), f(c[2]), a)

def nrm(v):
    n = np.linalg.norm(v, axis=-1, keepdims=True); return v / np.maximum(n, 1e-9)

def smooth(x): x = np.clip(x, 0, 1); return x * x * (3 - 2 * x)

def catmull(P, per=24):
    P = np.asarray(P, float)
    P = np.vstack([2 * P[0] - P[1], P, 2 * P[-1] - P[-2]])
    out = []
    for i in range(1, len(P) - 2):
        p0, p1, p2, p3 = P[i - 1], P[i], P[i + 1], P[i + 2]
        t = np.linspace(0, 1, per, endpoint=False)[:, None]
        out.append(0.5 * ((2 * p1) + (-p0 + p2) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t ** 2 + (-p0 + 3 * p1 - 3 * p2 + p3) * t ** 3))
    out.append(P[-2][None])
    return np.vstack(out)

def resample(D, N):
    seg = np.linalg.norm(np.diff(D, axis=0), axis=1)
    cum = np.concatenate([[0], np.cumsum(seg)])
    s = np.linspace(0, cum[-1], N)
    return np.stack([np.interp(s, cum, D[:, k]) for k in range(3)], 1), cum[-1]

def frames(C, d0, twist=None):
    T = np.gradient(C, axis=0); T = nrm(T)
    Dv = np.zeros_like(C); d = np.asarray(d0, float)
    for i in range(len(C)):
        d = d - np.dot(d, T[i]) * T[i]; d /= np.linalg.norm(d); Dv[i] = d
    if twist is not None:
        Lv = np.cross(T, Dv)
        Dv = Dv * np.cos(twist)[:, None] + Lv * np.sin(twist)[:, None]
    Lv = np.cross(T, Dv)
    return T, Dv, Lv

def mat_axes(o, x, y, z, s=(1, 1, 1)):
    x = Vector(x).normalized(); z = Vector(z).normalized(); y = z.cross(x).normalized(); x = y.cross(z)
    M = Matrix.Identity(4)
    for r in range(3):
        M[r][0] = x[r] * s[0]; M[r][1] = y[r] * s[1]; M[r][2] = z[r] * s[2]; M[r][3] = o[r]
    return M

def link(o, coll=None):
    (coll or bpy.context.scene.collection).objects.link(o); return o

def mesh_obj(name, verts, faces, mat=None, uv=None, smooth_=True):
    me = bpy.data.meshes.new(name); me.from_pydata([tuple(v) for v in verts], [], faces); me.update()
    if uv is not None:
        ul = me.uv_layers.new(name='UVMap')
        loops = np.array([l.vertex_index for l in me.loops])
        ul.data.foreach_set('uv', np.asarray(uv, np.float32)[loops].ravel())
    if smooth_: me.shade_smooth()
    o = bpy.data.objects.new(name, me); link(o)
    if mat: o.data.materials.append(mat)
    return o

def uv_sphere(name, r=1.0, seg=32, rings=16, mat=None):
    bm = bmesh.new(); bmesh.ops.create_uvsphere(bm, u_segments=seg, v_segments=rings, radius=r)
    me = bpy.data.meshes.new(name); bm.to_mesh(me); bm.free(); me.shade_smooth()
    o = bpy.data.objects.new(name, me); link(o)
    if mat: me.materials.append(mat)
    return o

# ----------------------------------------------------------------- tube mesh with fixed topology
class Tube:
    def __init__(self, name, n, sides, mat, caps=True):
        self.n, self.sides = n, sides
        V = n * sides + (2 if caps else 0)
        F = []
        for i in range(n - 1):
            for j in range(sides):
                a = i * sides + j; b = i * sides + (j + 1) % sides
                F.append((a, b, b + sides, a + sides))
        if caps:
            s0, s1 = n * sides, n * sides + 1
            for j in range(sides):
                F.append((s0, (j + 1) % sides, j))
                F.append((s1, (n - 1) * sides + j, (n - 1) * sides + (j + 1) % sides))
        self.caps = caps
        self.obj = mesh_obj(name, np.zeros((V, 3)), F, mat)

    def update(self, P, R, up=(0, 0, 1), flat=1.0):
        P = np.asarray(P, float); R = np.asarray(R, float)
        T = nrm(np.gradient(P, axis=0))
        u = np.asarray(up, float)
        if abs(np.dot(u, T[0])) > 0.95: u = np.array([1.0, 0, 0])
        T_, Dv, Lv = frames(P, u)
        th = np.linspace(0, 2 * np.pi, self.sides, endpoint=False)
        V = P[:, None, :] + R[:, None, None] * (np.cos(th)[None, :, None] * Dv[:, None, :] * flat + np.sin(th)[None, :, None] * Lv[:, None, :])
        V = V.reshape(-1, 3)
        if self.caps:
            V = np.vstack([V, P[0] - T[0] * R[0] * 0.5, P[-1] + T[-1] * R[-1] * 0.5])
        me = self.obj.data
        me.vertices.foreach_set('co', V.astype(np.float32).ravel()); me.update()

# ----------------------------------------------------------------- leaf / flame tuft meshes (unit size)
def leaf_mesh(name, bend_x=0.6, bend_y=0.0, thick=0.32, n=18, sides=12, curl=0.0):
    verts, uvs = [], []
    for i in range(n):
        t = i / (n - 1)
        w = max(np.sin(np.pi * (0.06 + 0.94 * t ** 0.8)), 0.0) ** 0.65 * 0.5
        cx = bend_x * t * t + curl * np.sin(np.pi * t) * 0.3
        cy = bend_y * t * t
        for j in range(sides):
            a = 2 * np.pi * j / sides
            verts.append((cx + w * np.cos(a), cy + w * thick * np.sin(a), t)); uvs.append((j / sides, t))
    F = []
    for i in range(n - 1):
        for j in range(sides):
            a = i * sides + j; b = i * sides + (j + 1) % sides
            F.append((a, b, b + sides, a + sides))
    verts.append((0, 0, -0.02)); uvs.append((0, 0)); c = len(verts) - 1
    for j in range(sides): F.append((c, (j + 1) % sides, j))
    me = bpy.data.meshes.new(name); me.from_pydata(verts, [], F); me.update()
    ul = me.uv_layers.new(name='UVMap'); loops = np.array([l.vertex_index for l in me.loops])
    ul.data.foreach_set('uv', np.asarray(uvs, np.float32)[loops].ravel()); me.shade_smooth()
    return me

# ----------------------------------------------------------------- materials
def principled(name, col, rough=0.5, sss=0.0, metal=0.0, coat=0.0, spec=0.5):
    m = bpy.data.materials.new(name); m.use_nodes = True
    b = m.node_tree.nodes['Principled BSDF']
    b.inputs['Base Color'].default_value = col if len(col) == 4 else lin(col)
    b.inputs['Roughness'].default_value = rough
    b.inputs['Metallic'].default_value = metal
    b.inputs['Subsurface Weight'].default_value = sss
    b.inputs['Subsurface Radius'].default_value = (1.0, 0.25, 0.12)
    b.inputs['Subsurface Scale'].default_value = 0.04
    b.inputs['Coat Weight'].default_value = coat
    b.inputs['Coat Roughness'].default_value = 0.08
    return m, b

def build_materials():
    M = {}
    nt_new = lambda m: (m.node_tree.nodes, m.node_tree.links)
    # body with scale texture
    m, b = principled('Body', '#D9483B', 0.48, sss=0.12)
    N, Lk = nt_new(m)
    tc = N.new('ShaderNodeTexCoord')
    ic = N.new('ShaderNodeTexImage'); ic.image = bpy.data.images.load(TEX + '/body_col.png'); ic.interpolation = 'Cubic'
    ih = N.new('ShaderNodeTexImage'); ih.image = bpy.data.images.load(TEX + '/body_h.png'); ih.image.colorspace_settings.name = 'Non-Color'; ih.interpolation = 'Cubic'
    Lk.new(tc.outputs['UV'], ic.inputs['Vector']); Lk.new(tc.outputs['UV'], ih.inputs['Vector'])
    Lk.new(ic.outputs['Color'], b.inputs['Base Color'])
    bump = N.new('ShaderNodeBump'); bump.inputs['Strength'].default_value = 0.55; bump.inputs['Distance'].default_value = 0.02
    Lk.new(ih.outputs['Color'], bump.inputs['Height']); Lk.new(bump.outputs['Normal'], b.inputs['Normal'])
    M['body'] = m
    # head skin (vertex color attribute)
    m, b = principled('Skin', '#C8382D', 0.5, sss=0.2)
    N, Lk = nt_new(m)
    at = N.new('ShaderNodeAttribute'); at.attribute_name = 'Col'
    Lk.new(at.outputs['Color'], b.inputs['Base Color'])
    vor = N.new('ShaderNodeTexVoronoi'); vor.inputs['Scale'].default_value = 28
    bump = N.new('ShaderNodeBump'); bump.inputs['Strength'].default_value = 0.06
    Lk.new(vor.outputs['Distance'], bump.inputs['Height']); Lk.new(bump.outputs['Normal'], b.inputs['Normal'])
    M['skin'] = m
    # limbs: red with small scale bump
    m, b = principled('Limb', '#C83A2E', 0.5, sss=0.18)
    N, Lk = nt_new(m)
    vor = N.new('ShaderNodeTexVoronoi'); vor.inputs['Scale'].default_value = 22
    bump = N.new('ShaderNodeBump'); bump.inputs['Strength'].default_value = 0.25
    Lk.new(vor.outputs['Distance'], bump.inputs['Height']); Lk.new(bump.outputs['Normal'], b.inputs['Normal'])
    M['limb'] = m
    # fins / mane: gradient base->tip
    m, b = principled('Fin', '#D9483B', 0.5, sss=0.2)
    N, Lk = nt_new(m)
    tc = N.new('ShaderNodeTexCoord'); sep = N.new('ShaderNodeSeparateXYZ'); ramp = N.new('ShaderNodeValToRGB')
    Lk.new(tc.outputs['UV'], sep.inputs[0]); Lk.new(sep.outputs['Y'], ramp.inputs['Fac'])
    ramp.color_ramp.elements[0].color = lin('#B02C23'); ramp.color_ramp.elements[1].color = lin('#DE5840')
    Lk.new(ramp.outputs['Color'], b.inputs['Base Color'])
    M['fin'] = m
    M['gold'] = principled('Gold', '#C9A35A', 0.32, metal=0.75)[0]
    M['claw'] = principled('Claw', '#EBD7A6', 0.35, sss=0.1)[0]
    M['dark'] = principled('Dark', '#4A1410', 0.45)[0]
    M['mouth'] = principled('MouthIn', '#5E1716', 0.6)[0]
    M['tongue'] = principled('Tongue', '#E86F6F', 0.4, sss=0.2)[0]
    M['inner_ear'] = principled('InnerEar', '#EE8A78', 0.5, sss=0.2)[0]
    # eye: sclera / iris / pupil from object-space angle to pole (+Z local)
    m, b = principled('Eye', '#FFFFFF', 0.15, coat=1.0, spec=0.5)
    N, Lk = nt_new(m)
    tc = N.new('ShaderNodeTexCoord'); vn = N.new('ShaderNodeVectorMath'); vn.operation = 'NORMALIZE'
    sep = N.new('ShaderNodeSeparateXYZ'); ramp = N.new('ShaderNodeValToRGB')
    Lk.new(tc.outputs['Object'], vn.inputs[0]); Lk.new(vn.outputs['Vector'], sep.inputs[0]); Lk.new(sep.outputs['Z'], ramp.inputs['Fac'])
    cr = ramp.color_ramp; cr.interpolation = 'LINEAR'
    stops = [(0.0, '#F4F1EC'), (0.62, '#F4F1EC'), (0.635, '#2A140A'), (0.67, '#5A3014'), (0.76, '#9A5E26'), (0.84, '#C08540'), (0.855, '#0B0605'), (1.0, '#050303')]
    cr.elements[0].position, cr.elements[0].color = stops[0][0], lin(stops[0][1])
    cr.elements[1].position, cr.elements[1].color = stops[-1][0], lin(stops[-1][1])
    for p, c in stops[1:-1]:
        e = cr.elements.new(p); e.color = lin(c)
    Lk.new(ramp.outputs['Color'], b.inputs['Base Color'])
    M['eye'] = m
    m = bpy.data.materials.new('Catch'); m.use_nodes = True
    N, Lk = nt_new(m); N.remove(N['Principled BSDF'])
    em = N.new('ShaderNodeEmission'); em.inputs['Strength'].default_value = 2.5
    Lk.new(em.outputs[0], N['Material Output'].inputs['Surface'])
    M['catch'] = m
    return M

# ----------------------------------------------------------------- body radius / UV
NS, NV = 220, 40
def body_radius(s):
    ks = [0.0, 0.05, 0.12, 0.22, 0.34, 0.48, 0.62, 0.76, 0.88, 0.96, 1.0]
    kr = [0.27, 0.28, 0.33, 0.38, 0.385, 0.35, 0.29, 0.21, 0.14, 0.085, 0.04]
    r = np.interp(s, ks, kr)
    k = np.exp(-np.linspace(-2, 2, 9) ** 2); k /= k.sum()
    return np.convolve(np.pad(r, 4, mode='edge'), k, mode='valid') if np.ndim(s) else r

class Body:
    def __init__(self, mat, L_rest=9.0):
        s = np.linspace(0, 1, NS); self.s = s; self.r = body_radius(s)
        ds = L_rest / (NS - 1)
        # along coordinate keeps scales roughly square while radius tapers
        along = np.concatenate([[0], np.cumsum(14 / (26 * 0.55 * 2 * np.pi * self.r[:-1]) * ds)])
        self.along = along
        F, UV = [], []
        W = NV + 1
        for i in range(NS - 1):
            for j in range(NV):
                a = i * W + j; F.append((a, a + 1, a + 1 + W, a + W))
        tip = NS * W
        for j in range(NV):
            a = (NS - 1) * W + j; F.append((a, a + 1, tip))
        for i in range(NS):
            for j in range(W): UV.append((j / NV, along[i]))
        UV.append((0.5, along[-1] + 0.05))
        self.obj = mesh_obj('Body', np.zeros((NS * W + 1, 3)), F, mat, uv=UV)

    def update(self, C, T, Dv, Lv, breath=0.0):
        th = np.linspace(0, 2 * np.pi, NV + 1)
        r = self.r * (1 + breath * np.exp(-((self.s - 0.3) / 0.18) ** 2))
        # slightly flatter belly
        cs = np.cos(th); sn = np.sin(th)
        rad = r[:, None] * (1 - 0.06 * np.clip(-cs, 0, 1)[None, :] ** 2)
        V = C[:, None, :] + rad[..., None] * (cs[None, :, None] * Dv[:, None, :] + sn[None, :, None] * Lv[:, None, :])
        V = np.vstack([V.reshape(-1, 3), C[-1] + T[-1] * r[-1] * 1.5])
        me = self.obj.data; me.vertices.foreach_set('co', V.astype(np.float32).ravel()); me.update()

# ----------------------------------------------------------------- head
def mbe(mb, co, semi, stiff=2.0, neg=False):
    e = mb.elements.new(type='ELLIPSOID'); e.co = co; e.radius = 1.0; e.stiffness = stiff
    e.size_x, e.size_y, e.size_z = [a / 0.575 for a in semi]
    e.use_negative = neg
    return e

def head_metaball():
    mb = bpy.data.metaballs.new('HeadMB'); mb.resolution = 0.018; mb.render_resolution = 0.018; mb.threshold = 0.6
    mbe(mb, (0, 0.04, 0.10), (0.40, 0.38, 0.37))          # cranium
    for sx in (-1, 1):
        mbe(mb, (sx * 0.21, -0.12, -0.12), (0.20, 0.19, 0.17))   # cheeks
        mbe(mb, (sx * 0.19, -0.22, 0.30), (0.12, 0.07, 0.04), stiff=1.2)  # brow ridge
    mbe(mb, (0, -0.36, -0.13), (0.24, 0.22, 0.155))       # snout
    mbe(mb, (0, -0.52, -0.06), (0.17, 0.09, 0.10), stiff=1.8)  # nose pad
    mbe(mb, (0, -0.30, -0.26), (0.18, 0.18, 0.09))        # chin
    mbe(mb, (0, 0.18, -0.22), (0.22, 0.24, 0.2))          # back of jaw/neck socket
    o = bpy.data.objects.new('HeadMB', mb); link(o)
    dg = bpy.context.evaluated_depsgraph_get()
    me = bpy.data.meshes.new_from_object(o.evaluated_get(dg)); me.name = 'HeadMesh'
    bpy.data.objects.remove(o)
    return me

def color_head(me):
    co = np.array([v.co[:] for v in me.vertices])
    x, y, z = co.T
    base = np.array(lin('#C93A2E')[:3]); snout = np.array(lin('#DB5E4C')[:3]); under = np.array(lin('#EBA27C')[:3])
    ws = smooth((-y - 0.25) / 0.2) * smooth((0.12 - z) / 0.15)
    wu = smooth((-0.17 - z) / 0.08) * smooth((0.1 - y) / 0.2)
    c = base[None] * (1 - ws[:, None]) + snout[None] * ws[:, None]
    c = c * (1 - wu[:, None]) + under[None] * wu[:, None]
    a = me.color_attributes.new('Col', 'FLOAT_COLOR', 'POINT')
    a.data.foreach_set('color', np.hstack([c, np.ones((len(c), 1))]).astype(np.float32).ravel())

def ray(obj, o, d):
    ok, loc, n, _ = obj.ray_cast(Vector(o), Vector(d).normalized())
    return (Vector(loc), Vector(n)) if ok else (None, None)

class Head:
    """All parts built in head-local space: face looks -Y, up +Z."""
    def __init__(self, M, leaves):
        self.M = M
        self.root = bpy.data.objects.new('HeadRoot', None); link(self.root)
        me = head_metaball(); color_head(me); me.materials.append(M['skin']); me.shade_smooth()
        self.head = bpy.data.objects.new('Head', me); link(self.head)
        bpy.context.view_layer.update()
        self.me_closed = me
        self.me_open = self.make_open_mouth(me)
        self.parts = [self.head]
        H = self.head
        # eyes
        self.eyes, self.lids = [], []
        er = 0.175
        for sx in (-1, 1):
            e = uv_sphere('Eye', er, 48, 24, M['eye'])
            # pole looks forward, a bit outward
            look = Vector((sx * 0.2 - 0.12, -1, 0.06)).normalized()
            e.matrix_world = self._eye_mat(Vector((sx * 0.18, -0.315, 0.05)), look)
            self.parts.append(e); self.eyes.append(e)
            lid = self.make_lid(er * 1.045); lid.parent = e; lid.matrix_parent_inverse = Matrix.Identity(4)
            self.lids.append(lid)
            ph = np.radians(np.linspace(-80, 80, 24)); Rr = er * 1.07
            arc = np.stack([Rr * np.sin(ph) * sx * -1, np.full_like(ph, -0.004), Rr * np.cos(ph)], 1)
            lash = Tube('Lash', 24, 8, M['dark']); tt = np.linspace(0, 1, 24)
            lash.update(arc, 0.017 * np.sin(np.pi * (0.08 + 0.84 * tt)) ** 0.6, up=(0, 1, 0))
            lash.obj.parent = lid; lash.obj.matrix_parent_inverse = Matrix.Identity(4)
            self.lashes = getattr(self, 'lashes', []) + [lash.obj]
            for k, (dx, dy, sz) in enumerate([(-0.30, 0.40, 0.22), (0.30, -0.32, 0.10)]):
                c = uv_sphere('Catch', 1, 16, 8, M['catch'])
                d = Vector((dx, dy, 1)).normalized()
                c.parent = e; c.matrix_parent_inverse = Matrix.Identity(4)
                c.matrix_basis = mat_axes(d * er * 0.975, (1, 0, 0), None, d, (er * sz, er * sz, er * 0.05))
                self.catches = getattr(self, 'catches', []) + [c]
        # nostrils
        for sx in (-1, 1):
            p, n = ray(H, (sx * 0.075, -1.5, -0.01), (0, 1, -0.1))
            if p is not None:
                o = uv_sphere('Nostril', 1, 16, 8, M['dark'])
                o.matrix_world = mat_axes(p - n * 0.008, (1, 0, 0), None, n, (0.032, 0.022, 0.018))
                self.parts.append(o)
        # smile line
        pts = []
        for x in np.linspace(-0.2, 0.2, 11):
            z = -0.185 + 0.07 * (x / 0.2) ** 2
            p, n = ray(H, (x, -1.5, z), (0, 1, 0))
            pts.append(np.array(p - n * 0.004))
        pts = catmull(pts, 6)
        self.smile = Tube('Smile', len(pts), 8, M['dark'])
        rr = 0.013 * np.sin(np.linspace(0.15, np.pi - 0.15, len(pts))) ** 0.5
        self.smile.update(pts, rr, up=(0, -1, 0))
        self.parts.append(self.smile.obj)
        # tongue (only visible with open mouth)
        self.tongue = uv_sphere('Tongue', 1, 24, 12, M['tongue'])
        self.tongue.matrix_world = mat_axes(Vector((0, -0.47, -0.25)), (1, 0, 0), None, (0, 0, 1), (0.11, 0.08, 0.05))
        self.parts.append(self.tongue)
        # horns
        self.horns = []
        for sx in (-1, 1):
            main = [(sx * 0.15, 0.08, 0.32), (sx * 0.2, 0.16, 0.50), (sx * 0.25, 0.32, 0.64), (sx * 0.27, 0.50, 0.70), (sx * 0.27, 0.62, 0.76)]
            P = catmull(main, 10); n = len(P); t = np.linspace(0, 1, n)
            R = (0.06 * (1 - t) + 0.014) * (1 + 0.07 * np.sin(t * 46) * (1 - t))
            h = Tube('Horn', n, 14, M['gold']); h.update(P, R, up=(0, 1, 0)); self.parts.append(h.obj)
            tine = [(sx * 0.21, 0.2, 0.55), (sx * 0.25, 0.16, 0.64), (sx * 0.3, 0.16, 0.73)]
            P = catmull(tine, 8); n = len(P); t = np.linspace(0, 1, n)
            h = Tube('Tine', n, 12, M['gold']); h.update(P, 0.035 * (1 - t) + 0.008, up=(0, 1, 0)); self.parts.append(h.obj)
        # ears
        for sx in (-1, 1):
            p, n = ray(H, (0, 0.05, 0.1), (sx * 0.9, 0.25, 0.42))
            z = Vector((sx * 1.0, 0.45, 0.55)).normalized()
            x = z.cross(Vector((0, -1, 0))).normalized()
            for nm, sc, off in (('ear', (0.24, 0.24, 0.44), 0.0), ('ear_in', (0.15, 0.12, 0.32), 0.03)):
                o = bpy.data.objects.new(nm, leaves[nm]); link(o)
                o.matrix_world = mat_axes(p - n * 0.04 + Vector((0, -off, 0.0)), x * sx, None, z, sc)
                self.parts.append(o)
        # mane tufts around the face rim
        rng = np.random.default_rng(7)
        mane = []
        for a in np.linspace(-150, 150, 15):
            ar = math.radians(a)
            d = Vector((math.sin(ar) * 0.95, 0.55, math.cos(ar) * 0.9)).normalized()
            p, n = ray(H, (0, 0.05, 0.0), d)
            if p is None: continue
            z = (d + Vector((0, 0.35, 0))).normalized()
            x = z.cross(Vector((0, -1, 0)))
            if x.length < 1e-3: x = Vector((1, 0, 0))
            L = 0.26 + 0.10 * math.sin(ar) ** 2 + 0.05 * rng.random()
            o = bpy.data.objects.new('Mane', leaves['tuft%d' % (len(mane) % 3)]); link(o)
            o.matrix_world = mat_axes(p - n * 0.05, x * (1 if a > 0 else -1), None, z, (L * 0.42, L * 0.42, L))
            mane.append(o); self.parts.append(o)
        # extra layer behind (back of head)
        for a in np.linspace(-120, 120, 9):
            ar = math.radians(a)
            d = Vector((math.sin(ar) * 0.8, 1.0, math.cos(ar) * 0.75)).normalized()
            p, n = ray(H, (0, 0.05, 0.0), d)
            if p is None: continue
            z = (d + Vector((0, 0.5, 0))).normalized(); x = z.cross(Vector((0, -1, 0)))
            if x.length < 1e-3: x = Vector((1, 0, 0))
            L = 0.32
            o = bpy.data.objects.new('ManeB', leaves['tuft1']); link(o)
            o.matrix_world = mat_axes(p - n * 0.05, x * (1 if a > 0 else -1), None, z, (L * 0.45, L * 0.45, L))
            self.parts.append(o)
        # whiskers (animated)
        self.whiskers = [Tube('Whisker', 40, 8, M['skin']) for _ in range(2)]
        for w in self.whiskers:
            w.obj.data.materials.clear(); w.obj.data.materials.append(M['limb'])
        for o in self.parts:
            o.parent = self.root; o.matrix_parent_inverse = Matrix.Identity(4)
        self.set_mouth(False); self.set_lid(-80)

    def _eye_mat(self, c, look):
        z = look; x = Vector((1, 0, 0)); x = (x - z * x.dot(z)).normalized(); y = z.cross(x)
        M = Matrix.Identity(4)
        for r in range(3): M[r][0], M[r][1], M[r][2], M[r][3] = x[r], y[r], z[r], c[r]
        return M

    def make_lid(self, r):
        bm = bmesh.new(); bmesh.ops.create_uvsphere(bm, u_segments=48, v_segments=24, radius=r)
        bmesh.ops.delete(bm, geom=[v for v in bm.verts if v.co.y < -1e-4], context='VERTS')
        bmesh.ops.solidify(bm, geom=bm.faces[:], thickness=0.012)
        me = bpy.data.meshes.new('Lid'); bm.to_mesh(me); bm.free(); me.shade_smooth()
        me.materials.append(self.M['limb'])
        o = bpy.data.objects.new('Lid', me); link(o); return o

    def make_open_mouth(self, me):
        tmp = bpy.data.objects.new('tmpHead', me.copy()); link(tmp)
        cut = uv_sphere('Cutter', 1, 48, 24, self.M['mouth'])
        for v in cut.data.vertices:
            if v.co.z > 0.25: v.co.z = 0.25 + (v.co.z - 0.25) * 0.15
        cut.matrix_world = mat_axes(Vector((0, -0.53, -0.20)), (1, 0, 0), None, (0, 0, 1), (0.17, 0.16, 0.13))
        tmp.data.materials.append(self.M['mouth'])
        mod = tmp.modifiers.new('b', 'BOOLEAN'); mod.operation = 'DIFFERENCE'; mod.object = cut; mod.solver = 'EXACT'
        try: mod.material_mode = 'TRANSFER'
        except Exception: pass
        bpy.context.view_layer.update()
        dg = bpy.context.evaluated_depsgraph_get()
        out = bpy.data.meshes.new_from_object(tmp.evaluated_get(dg)); out.name = 'HeadOpen'
        bpy.data.objects.remove(tmp); bpy.data.objects.remove(cut)
        out.shade_smooth()
        return out

    def set_mouth(self, open_):
        self.head.data = self.me_open if open_ else self.me_closed
        self.smile.obj.hide_render = open_
        self.tongue.hide_render = not open_

    def set_lid(self, ang):
        for lid in self.lids:
            lid.matrix_basis = Matrix.Rotation(math.radians(ang), 4, 'X')
        for l in self.lashes: l.hide_render = ang < 15
        for c in self.catches: c.hide_render = ang > 40

    def update_whiskers(self, HM, ph, amp=1.0):
        for k, sx in enumerate((-1, 1)):
            t = np.linspace(0, 1, 6)
            base = np.array([(sx * 0.17, -0.50, -0.09), (sx * 0.42, -0.47, -0.17), (sx * 0.62, -0.38, -0.22),
                             (sx * 0.78, -0.28, -0.17), (sx * 0.86, -0.2, -0.07), (sx * 0.86, -0.15, 0.02)])
            base[:, 2] += amp * 0.06 * np.sin(ph + t * 2.5 + k) * t
            base[:, 1] += amp * 0.05 * np.sin(ph * 1.0 + 1.3 + t * 2 + k) * t
            P = catmull(base, 8)
            P = resample(P, 40)[0]
            W = np.array([np.array(HM @ Vector(p)) for p in P])
            tt = np.linspace(0, 1, 40)
            self.whiskers[k].update(W, 0.02 * (1 - tt) + 0.006, up=(0, 0, 1))

# ----------------------------------------------------------------- legs
class Leg:
    def __init__(self, name, M, front):
        self.tube = Tube(name, 30, 12, M['limb'])
        self.paw = uv_sphere(name + 'Paw', 1, 24, 12, M['limb'])
        self.claws = []
        cone = bpy.data.meshes.new('claw')
        bm = bmesh.new(); bmesh.ops.create_cone(bm, cap_ends=True, segments=10, radius1=1, radius2=0.05, depth=1)
        bmesh.ops.translate(bm, verts=bm.verts, vec=(0, 0, 0.5)); bm.to_mesh(cone); bm.free(); cone.shade_smooth()
        cone.materials.append(M['claw'])
        for i in range(3):
            o = bpy.data.objects.new(name + 'Claw', cone); link(o); self.claws.append(o)
        self.front = front

    def update(self, hip, elbow, wrist, paw_dir, side_vec, r0=0.11):
        P = catmull([hip, elbow, wrist], 12); P = resample(P, 30)[0]
        t = np.linspace(0, 1, 30)
        R = r0 * (1 - 0.45 * t) + r0 * 0.25 * np.exp(-((t - 0.1) / 0.18) ** 2)
        self.tube.update(P, R, up=tuple(side_vec))
        pd = Vector(paw_dir).normalized(); w = Vector(wrist)
        sv = Vector(side_vec); sv = (sv - pd * sv.dot(pd)).normalized()
        pr = r0 * 0.95
        c = w + pd * pr * 0.45
        self.paw.matrix_world = mat_axes(c, sv, None, pd, (pr * 0.95, pr * 0.75, pr * 1.1))
        up = pd.cross(sv).normalized()
        for i, o in enumerate(self.claws):
            a = (i - 1) * 0.55
            d = (pd * 1.0 + sv * a * 0.6 - up * 0.35).normalized()
            base = c + pd * pr * 0.75 + sv * a * pr * 0.9 - up * pr * 0.15
            o.matrix_world = mat_axes(base, sv, None, d, (pr * 0.24, pr * 0.24, pr * 0.85))

    def hide(self, h):
        for o in [self.tube.obj, self.paw] + self.claws: o.hide_render = h

# ----------------------------------------------------------------- whole character
class Drako:
    def __init__(self):
        self.M = build_materials()
        lv = {}
        lv['tuft0'] = leaf_mesh('tuft0', bend_x=0.5, bend_y=0.25, curl=0.4)
        lv['tuft1'] = leaf_mesh('tuft1', bend_x=-0.4, bend_y=0.3, curl=-0.3)
        lv['tuft2'] = leaf_mesh('tuft2', bend_x=0.8, bend_y=0.1, curl=0.6)
        lv['ear'] = leaf_mesh('ear', bend_x=0.1, bend_y=0.35, thick=0.25)
        lv['ear_in'] = leaf_mesh('ear_in', bend_x=0.1, bend_y=0.35, thick=0.25)
        lv['fin'] = leaf_mesh('fin', bend_x=0.9, bend_y=0.0, thick=0.28, curl=0.3)
        lv['tailfin'] = leaf_mesh('tailfin', bend_x=0.7, bend_y=0.0, thick=0.22, curl=0.5)
        for k in ('tuft0', 'tuft1', 'tuft2', 'ear', 'fin', 'tailfin'): lv[k].materials.append(self.M['fin'])
        lv['ear_in'].materials.append(self.M['inner_ear'])
        self.leaves = lv
        self.body = Body(self.M['body'])
        self.headobj = Head(self.M, lv)
        self.spikes = []
        self.spike_s = np.linspace(0.05, 0.93, 30)
        for i, s in enumerate(self.spike_s):
            o = bpy.data.objects.new('Spike', lv['fin']); link(o); self.spikes.append(o)
        self.tailfins = []
        for i in range(5):
            o = bpy.data.objects.new('TailFin', lv['tailfin']); link(o); self.tailfins.append(o)
        self.legs = {k: Leg(k, self.M, k.startswith('F')) for k in ('FL', 'FR', 'BL', 'BR')}

    def spine(self, pose):
        HM = pose['head']
        P0 = HM @ Vector((0, 0.12, -0.10)); P1 = HM @ Vector((0, 0.16, -0.50))
        pts = np.vstack([np.array(P0), np.array(P1), np.asarray(pose['body'], float)])
        dense = catmull(pts, 30)
        C, L = resample(dense, NS)
        d0 = np.array(HM.to_3x3() @ Vector((0, 1, 0.3)))
        tw = np.interp(np.linspace(0, 1, NS), *pose.get('twist', ([0, 1], [0, 0])))
        T, Dv, Lv = frames(C, d0, tw)
        self.last = dict(C=C, d0=d0, tw=tw)
        return C, T, Dv, Lv, L

    def apply(self, pose):
        HM = pose['head']
        h = self.headobj
        h.root.matrix_world = HM
        h.set_mouth(pose.get('mouth', False)); h.set_lid(pose.get('lid', -38))
        h.update_whiskers(HM, pose.get('wph', 0.0), pose.get('wamp', 1.0))
        if 'C' in pose:
            C = pose['C']; T, Dv, Lv = frames(C, pose['d0'], pose.get('tw'))
        else:
            C, T, Dv, Lv, L = self.spine(pose)
        self.C, self.T, self.Dv, self.Lv = C, T, Dv, Lv
        self.body.update(C, T, Dv, Lv, pose.get('breath', 0.0))
        r = self.body.r; S = self.body.s
        idx = lambda s: int(round(s * (NS - 1)))
        for o, s in zip(self.spikes, self.spike_s):
            i = idx(s); ri = r[i]
            z = Dv[i] + 0.5 * T[i]
            ln = 0.07 + 0.85 * ri
            o.matrix_world = mat_axes(Vector(C[i] + Dv[i] * ri * 0.72), Vector(T[i]), None, Vector(z), (ln * 0.55, ln * 0.55, ln))
        i = NS - 3
        for k, (a, ln) in enumerate(zip([-55, -25, 5, 35, 65], [0.45, 0.62, 0.72, 0.6, 0.44])):
            ar = math.radians(a)
            d = T[i] * math.cos(ar) + Dv[i] * math.sin(ar)
            x = np.cross(Lv[i], d)
            o = self.tailfins[k]
            o.matrix_world = mat_axes(Vector(C[i] - T[i] * 0.05), Vector(x), None, Vector(d), (ln * 0.42, ln * 0.42, ln))
        # legs
        for name, leg in self.legs.items():
            cfg = pose['legs'][name]
            side = -1 if name.endswith('L') else 1   # dragon's left is +X when facing -Y
            side = 1 if name.endswith('L') else -1
            s0 = pose.get('fs', 0.16) if name.startswith('F') else pose.get('rs', 0.65)
            i = idx(s0); ri = r[i]
            # lateral vector consistent with world side: L axis sign picked so it points to dragon-left/right
            lat = Lv[i] * side
            hip = C[i] + ri * (0.55 * lat - 0.45 * Dv[i])
            if cfg[0] == 'body':
                _, e, w, pdv = cfg
                fr = lambda v: C[i] + v[0] * T[i] + v[1] * Dv[i] + v[2] * lat
                elbow = hip + (fr(e) - C[i]); wrist = hip + (fr(w) - C[i])
                pdw = pdv[0] * T[i] + pdv[1] * Dv[i] + pdv[2] * lat
            elif cfg[0] == 'world':  # offsets from hip in a yaw frame (x=dragon-left mirrored, y=back, z=up)
                _, e, w, pdv = cfg[:4]
                yaw = cfg[4] if len(cfg) > 4 else 0.0
                Rz = Matrix.Rotation(math.radians(yaw), 3, 'Z')
                mir = lambda v: np.array(Rz @ Vector((v[0] * side, v[1], v[2])))
                elbow = hip + mir(e); wrist = hip + mir(w); pdw = mir(pdv)
                hip = hip + mir((0.0, 0, 0))
            else:  # head-relative targets
                _, e, w, pdv = cfg
                mir = lambda v: Vector((v[0] * side, v[1], v[2]))
                elbow = np.array(HM @ mir(e)); wrist = np.array(HM @ mir(w))
                pdw = np.array(HM.to_3x3() @ mir(pdv))
            leg.update(hip, elbow, wrist, pdw, lat, 0.13 if name.startswith('F') else 0.15)

# ----------------------------------------------------------------- scene / camera / lights / render
def setup_scene(res=512, samples=32):
    sc = bpy.context.scene
    sc.render.engine = 'CYCLES'; sc.cycles.device = 'CPU'
    sc.cycles.samples = samples; sc.cycles.use_adaptive_sampling = True; sc.cycles.adaptive_threshold = 0.02
    sc.cycles.use_denoising = True; sc.cycles.denoiser = 'OPENIMAGEDENOISE'
    sc.cycles.max_bounces = 6; sc.cycles.diffuse_bounces = 2; sc.cycles.glossy_bounces = 2; sc.cycles.transmission_bounces = 2
    sc.render.film_transparent = True
    sc.render.resolution_x = sc.render.resolution_y = res; sc.render.resolution_percentage = 100
    sc.render.image_settings.file_format = 'PNG'; sc.render.image_settings.color_mode = 'RGBA'
    sc.view_settings.view_transform = 'Standard'
    try: sc.view_settings.look = 'None'
    except Exception: pass
    w = bpy.data.worlds.new('W'); sc.world = w; w.use_nodes = True
    bg = w.node_tree.nodes['Background']; bg.inputs['Color'].default_value = (0.85, 0.72, 0.62, 1); bg.inputs['Strength'].default_value = 0.22
    cam = bpy.data.objects.new('Cam', bpy.data.cameras.new('Cam')); link(cam); sc.camera = cam
    cam.data.type = 'ORTHO'
    return sc, cam

CAM_YAW, CAM_EL = 28.0, 9.0
def cam_basis():
    y = math.radians(CAM_YAW); e = math.radians(CAM_EL)
    fwd = Vector((math.sin(y) * math.cos(e), math.cos(y) * math.cos(e), -math.sin(e)))  # camera looks along fwd
    right = fwd.cross(Vector((0, 0, 1))).normalized()
    up = right.cross(fwd).normalized()
    return fwd, right, up

def place_lights(center):
    fwd, right, up = cam_basis()
    def area(name, pos, power, size, color=(1, 1, 1)):
        l = bpy.data.lights.new(name, 'AREA'); l.energy = power; l.size = size; l.color = color
        o = bpy.data.objects.new(name, l); link(o)
        o.location = pos; d = (Vector(center) - pos).normalized()
        o.rotation_euler = d.to_track_quat('-Z', 'Y').to_euler()
        return o
    c = Vector(center)
    area('Key', c - fwd * 9 - right * 7 + up * 8, 1500, 6, (1.0, 0.96, 0.9))
    area('Fill', c - fwd * 9 + right * 8 + up * 1, 450, 8, (1.0, 0.9, 0.82))
    area('Rim', c + fwd * 8 + right * 4 + up * 6, 1300, 5, (1.0, 0.92, 0.85))
    area('Top', c + up * 10, 200, 8)

def all_points(objs):
    dg = bpy.context.evaluated_depsgraph_get(); out = []
    for o in objs:
        if o.type != 'MESH' or o.hide_render: continue
        oe = o.evaluated_get(dg); me = oe.to_mesh()
        co = np.empty(len(me.vertices) * 3, np.float32); me.vertices.foreach_get('co', co)
        co = co.reshape(-1, 3)
        Mw = np.array(oe.matrix_world)
        out.append(co @ Mw[:3, :3].T + Mw[:3, 3]); oe.to_mesh_clear()
    return np.vstack(out)

def frame_bounds(objs):
    fwd, right, up = cam_basis()
    P = all_points(objs)
    x = P @ np.array(right); y = P @ np.array(up)
    return x.min(), x.max(), y.min(), y.max()

def set_camera(cam, b, margin=0.08):
    fwd, right, up = cam_basis()
    x0, x1, y0, y1 = b
    cx, cy = (x0 + x1) / 2, (y0 + y1) / 2
    size = max(x1 - x0, y1 - y0) * (1 + 2 * margin)
    center = Vector(right) * cx + Vector(up) * cy
    cam.location = center - fwd * 30
    cam.rotation_euler = fwd.to_track_quat('-Z', 'Y').to_euler()
    cam.data.ortho_scale = size; cam.data.clip_end = 100
    return center
