import math, numpy as np
from mathutils import Matrix, Vector, Euler

HS = 1.15
def HM(pos, rx=0, ry=0, rz=0):
    return Matrix.Translation(Vector(pos)) @ Euler((math.radians(rx), math.radians(ry), math.radians(rz)), 'XYZ').to_matrix().to_4x4() @ Matrix.Scale(HS, 4)

IDLE_BODY = [(0.0, 0.12, 3.45), (0.0, -0.28, 2.85), (0.1, -0.2, 2.3), (0.55, 0.12, 1.98), (0.75, 0.6, 1.8),
             (0.25, 0.98, 1.7), (-0.5, 0.88, 1.62), (-0.88, 0.25, 1.5), (-0.58, -0.42, 1.35), (0.05, -0.62, 1.2),
             (0.48, -0.42, 0.95), (0.55, -0.15, 0.6), (0.3, -0.05, 0.25), (-0.35, -0.1, 0.05), (-0.7, -0.2, -0.3),
             (-0.45, -0.3, -0.65), (0.15, -0.3, -0.72), (0.55, -0.2, -0.55)]

OPEN = -72
FRONT_HANG = ('world', (0.2, -0.12, -0.16), (0.1, -0.36, -0.32), (-0.05, -0.55, -0.85))
BACK_HANG = ('world', (0.1, -0.3, -0.1), (0.1, -0.35, -0.42), (0.0, -0.8, -0.5))

def idle(t=0.0):
    ph = 2 * math.pi * t
    bob = 0.08 * math.sin(ph)
    body = []
    for k, p in enumerate(IDLE_BODY):
        a = 0.07 * (k / len(IDLE_BODY)) ** 0.7
        body.append((p[0] + a * math.sin(ph - k * 0.6), p[1] + 0.6 * a * math.cos(ph - k * 0.6), p[2] + bob * (1 - 0.3 * k / 14)))
    head = HM((0.0, -0.22, 4.32 + bob * 1.1), rx=4 * math.sin(ph + 0.5), ry=3 * math.sin(ph), rz=-6)
    lid = OPEN
    return dict(head=head, body=body, legs=dict(FL=FRONT_HANG, FR=FRONT_HANG, BL=BACK_HANG, BR=BACK_HANG),
                lid=lid, wph=ph, twist=([0, 0.45, 0.72, 1], [0, 0, 1.3, 1.6]))

CLOSED = 56
SLEEP_TW = -1.57
def blink(f, n, at, dur=4):
    """eyelid angle with a blink centred on frame `at`"""
    x = abs(f - at) / (dur / 2)
    if x >= 1: return OPEN
    w = 1 - x
    return OPEN + (CLOSED - OPEN) * (w * w * (3 - 2 * w))

def cheer(t=0.0):
    ph = 2 * math.pi * t
    hop = 0.32 * abs(math.sin(ph))         # two hops? one hop per loop
    hop = 0.3 * max(0.0, math.sin(ph)) ** 0.8
    sq = 0.06 * max(0.0, -math.sin(ph))    # squash when landing
    body = []
    for k, p in enumerate(IDLE_BODY):
        f = k / len(IDLE_BODY)
        body.append((p[0] + 0.05 * math.sin(ph * 2 - k * 0.7) * f, p[1], p[2] * (1 - sq * (1 - f) * 0.3) + hop * (1 - 0.5 * f)))
    head = HM((0.0, -0.25, 4.3 + hop * 1.05 - sq), rx=-10 + 4 * math.sin(ph), ry=6 * math.sin(ph), rz=-8)
    wave = 0.08 * math.sin(ph * 2)
    up = ('world', (0.42, -0.12, 0.16), (0.62, -0.2, 0.55 + wave), (0.35, -0.3, 1.0))
    return dict(head=head, body=body, legs=dict(FL=up, FR=('world', (0.42, -0.12, 0.16), (0.62, -0.2, 0.55 - wave), (0.35, -0.3, 1.0)), BL=BACK_HANG, BR=BACK_HANG),
                lid=-50, mouth=True, wph=ph * 2, wamp=1.4, twist=([0, 0.45, 0.72, 1], [0, 0, 1.3, 1.6]))

def shy(t=0.0):
    ph = 2 * math.pi * t
    sw = math.sin(ph)
    body = []
    for k, p in enumerate(IDLE_BODY):
        f = k / len(IDLE_BODY)
        body.append((p[0] + 0.1 * sw * (1 - f) + 0.06 * math.sin(ph - k * 0.5) * f, p[1], p[2] + 0.03 * math.sin(ph * 2)))
    head = HM((0.1 * sw, -0.18, 4.25 + 0.03 * math.sin(ph * 2)), rx=14, ry=-7 * sw, rz=-10 + 6 * sw)
    cover = ('head', (0.50, -0.42, -0.55), (0.19, -0.56, -0.04), (0.0, -0.35, 1.0))
    return dict(head=head, body=body, legs=dict(FL=cover, FR=cover, BL=BACK_HANG, BR=BACK_HANG),
                lid=CLOSED, wph=ph, wamp=0.6, twist=([0, 0.45, 0.72, 1], [0, 0, 1.3, 1.6]))

SLEEP_BODY = [(-0.65, -0.72, 0.42), (-1.12, 0.0, 0.38), (-0.82, 0.85, 0.38), (0.0, 1.18, 0.38), (0.85, 0.82, 0.38),
              (1.18, 0.0, 0.37), (0.8, -0.82, 0.36), (0.12, -1.12, 0.34), (-0.5, -1.3, 0.28), (-1.0, -1.15, 0.22),
              (-1.25, -0.75, 0.18)]
TUCK_F = ('world', (0.2, -0.05, -0.18), (0.15, -0.32, -0.28), (0.0, -1.0, -0.2), 0.0)
TUCK_B = ('world', (0.22, 0.1, -0.15), (0.25, -0.2, -0.22), (0.0, -1.0, -0.1), 0.0)

def sleep(t=0.0):
    ph = 2 * math.pi * t
    br = math.sin(ph)
    head = HM((-0.05, -1.05, 0.98 + 0.025 * br), rx=22, ry=-14, rz=-28)
    body = [(p[0], p[1], p[2] + (0.015 * br if i < 4 else 0)) for i, p in enumerate(SLEEP_BODY)]
    return dict(head=head, body=body, legs=dict(FL=TUCK_F, FR=TUCK_F, BL=TUCK_B, BR=TUCK_B),
                lid=CLOSED, wph=ph, wamp=0.35, breath=0.035 * br, twist=([0, 0.15, 1], [0, SLEEP_TW, SLEEP_TW]))

def fly(t=0.0):
    ph = 2 * math.pi * t
    body = []
    n = 14
    for k in range(n):
        u = (k + 1) / n
        x = 1.55 - 4.1 * u
        A = 0.18 + 0.55 * u
        z = 2.0 + A * math.sin(2 * math.pi * 1.15 * u - ph)
        y = 0.22 * math.sin(2 * math.pi * 0.8 * u - ph + 1.2) * u
        body.append((x, y, z))
    hz = 2.12 + 0.10 * math.sin(-ph + 0.6)
    head = HM((2.05, -0.12, hz), rx=-6 + 5 * math.sin(-ph + 1.2), ry=4 * math.sin(-ph), rz=58)
    fl = ('world', (0.22, 0.1, -0.15), (0.16, 0.32, -0.2), (0.0, 1.0, -0.3), 90.0)
    bl = ('world', (0.22, 0.1, -0.12), (0.15, 0.42, -0.12), (0.0, 1.0, 0.0), 90.0)
    return dict(head=head, body=body, legs=dict(FL=fl, FR=fl, BL=bl, BR=bl),
                lid=OPEN, wph=ph * 2, wamp=1.6, twist=([0, 1], [0, 0]))
