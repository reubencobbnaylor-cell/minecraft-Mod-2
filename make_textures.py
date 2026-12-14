from PIL import Image
import random, math
random.seed(13)
img = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
px = img.load()

def clamp(v): return max(0, min(255, int(v)))
def col(c, a=6, k=1.0):
    n = random.randint(-a, a)
    return (clamp(c[0]*k+n), clamp(c[1]*k+n), clamp(c[2]*k+n), 255)

def faces(u, v, w, h, d):
    return {'top': (u+d, v, w, d), 'bottom': (u+d+w, v, w, d),
            'right': (u, v+d, d, h), 'front': (u+d, v+d, w, h),
            'left': (u+d+w, v+d, d, h), 'back': (u+2*d+w, v+d, w, h)}

def paint(u, v, w, h, d, fn):
    for name, (x0, y0, fw, fh) in faces(u, v, w, h, d).items():
        for y in range(fh):
            for x in range(fw):
                px[x0+x, y0+y] = fn(name, x, y, fw, fh)

SKIN = (224, 213, 178)
PALE = (205, 196, 170)
HAIR = (26, 20, 19)
GOWN = (218, 214, 204)

# ---- head ----
def head(name, x, y, fw, fh):
    edge = min(x, fw-1-x, y, fh-1-y)
    k = 1.0 - 0.25*max(0, 3-edge)/3
    if name in ('top',): return col(HAIR, 5)
    if name == 'bottom': return col(SKIN, 5, 0.55)
    if name == 'back': return col(HAIR, 5)
    return col(SKIN, 6, k*0.86)
paint(0, 0, 14, 20, 12, head)

# face details on the front face (14x20 at 12,12)
fx, fy = 12, 12
def P(x, y, c):
    if 0 <= x < 14 and 0 <= y < 20: px[fx+x, fy+y] = c
for cx in (3.6, 10.4):
    for y in range(20):
        for x in range(14):
            r = math.hypot(x+0.5-cx, (y+0.5-6.5))
            if r < 3.1: P(x, y, col((52, 24, 16), 4))
            if r < 2.35: P(x, y, col((38, 18, 12), 3))
            if r < 1.7: P(x, y, col((152, 143, 130), 4))
            if r < 0.8: P(x, y, (8, 6, 6, 255))
# brow shadow
for x in range(14):
    for y in (2, 3):
        c = px[fx+x, fy+y]; px[fx+x, fy+y] = (int(c[0]*.85), int(c[1]*.85), int(c[2]*.85), 255)
# nose
for y in range(8, 13): P(6, y, col(SKIN, 3, 0.93)); P(7, y, col(SKIN, 3, 1.04))
for p in [(5, 12), (8, 12), (5, 13), (8, 13), (6, 13), (7, 13)]: P(p[0], p[1], col((78, 46, 36), 4))
# mouth: wide, dark red, teeth
for y in range(20):
    for x in range(14):
        e = ((x+0.5-7)/6.4)**2 + ((y+0.5-16.8)/3.1)**2
        if e < 1.0:
            P(x, y, col((92, 10, 14), 6, 1.0 - 0.45*(1-e)))
            if e > 0.2 and (x % 2 == 0) and y >= 16: P(x, y, col((226, 208, 160), 6))
            if e > 0.35 and (x % 2 == 1) and y <= 15: P(x, y, col((214, 196, 150), 6))
# cracks / grime
for _ in range(5):
    x = random.randint(1, 12); y = random.randint(1, 18)
    for i in range(random.randint(3, 6)):
        P(x, y, col((120, 108, 86), 5)); x += random.choice((-1, 0, 1)); y += 1

# ---- hair ----
def hair(name, x, y, fw, fh):
    base = 0.8 + 0.5*((x*7 + y//9) % 4)/4.0
    return col(HAIR, 7, base)
paint(60, 0, 20, 3, 15, hair)
paint(0, 40, 16, 34, 4, hair)
paint(44, 40, 3, 35, 15, hair)
paint(84, 40, 3, 35, 15, hair)

# ---- body (hidden mostly) ----
paint(130, 40, 16, 28, 8, lambda n, x, y, w, h: col((60, 56, 52), 4))

# ---- nightgown ----
def gown(name, x, y, fw, fh):
    fold = 1.0 - 0.08*(1+math.sin(x*1.15))/2
    c = GOWN
    k = fold
    if name in ('front', 'back', 'left', 'right') and y > fh-6: k *= 0.82   # grimy hem
    return col(c, 5, k)
paint(0, 130, 18, 35, 10, gown)
# stains
for _ in range(40):
    x = random.randint(0, 55); y = random.randint(130, 174)
    if px[x, y][3]:
        r0 = random.choice(((120, 30, 30), (140, 120, 90), (90, 80, 70)))
        px[x, y] = col(r0, 8)

# ---- limbs ----
def arm(name, x, y, fw, fh):
    k = 1.0
    if name in ('front', 'back', 'left', 'right') and y > fh-9: k = 1.04   # hands
    if name in ('front', 'back', 'left', 'right') and y > fh-3: k = 0.72     # nails
    return col(PALE, 5, k)
paint(60, 130, 4, 38, 4, arm); paint(80, 130, 4, 38, 4, arm)
paint(100, 130, 6, 28, 6, lambda n, x, y, w, h: col(PALE, 5, 0.9))
paint(130, 130, 6, 28, 6, lambda n, x, y, w, h: col(PALE, 5, 0.9))

import os
os.makedirs("src/main/resources/assets/hollowhost/textures/entity", exist_ok=True)
img.save("src/main/resources/assets/hollowhost/textures/entity/hollow_man.png")

# ---- doll item (16x16) ----
d = Image.new("RGBA", (16, 16), (0, 0, 0, 0)); q = d.load()
def D(x, y, c): q[x, y] = c + (255,)
for y in range(16):
    for x in range(16):
        if math.hypot(x-7.5, y-4.5) < 3.6: D(x, y, (214, 172, 124))
for y in range(8, 14):
    for x in range(5, 11): D(x, y, (150, 26, 30))
for y in range(8, 11):
    for x in (3, 4, 11, 12): D(x, y, (214, 172, 124))
for y in range(14, 16):
    for x in (5, 6, 9, 10): D(x, y, (60, 40, 40))
D(6, 3, (10, 10, 10)); D(9, 3, (10, 10, 10))
for x in range(6, 10): D(x, 6, (60, 30, 20))
for x in range(4, 12): D(x, 1, (70, 40, 25)) if x not in (4, 11) else None
d.save("src/main/resources/assets/hollowhost/textures/item/doll.png")
print("textures ok")
