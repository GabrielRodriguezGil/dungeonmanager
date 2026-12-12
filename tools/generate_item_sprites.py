# Generates the pixel-art sprites (32x32) of the dungeon loot: the 40 mana cores (4 sizes x 10 grades) and the
# items of fase 20b (and the later mobs) (body parts, mob weapons, chest treasures), the dungeon gear and the mana forge
# item (fase 25a), the warrior set and greatsword icons (fase 26), the assassin set and twin blades (fase 27), the
# ranger set and longbow (fase 28), the mage set and staff (fase 29), the tank hammer and shield (fase 39), plus their
# item models and lang entries.
#   textures/item/<id>.png (+ .png.mcmeta for the animated Prismatic cores), models/item/<id>.json,
#   names and lore in lang/es_es.json + lang/en_us.json (added or updated, other keys untouched).
# Usage (from the project root):  python tools/generate_item_sprites.py
#
# A small pixel-art kit: every part of a sprite is a pixel mask filled with a colour ramp (hue-shifted shades),
# shaded with the light from the top-left (lit edges one shade up, shaded edges one down, specular corners), with
# optional surface detail (rust, grain, bands, sparkle). A selective outline (a darker shade of the neighbour) goes
# around the whole sprite at the end. The sprites can be retouched by hand in any pixel editor.
import json, math, os, random, struct, zlib
from collections import OrderedDict

ROOT = "src/main/resources/assets/dungeonmanager"
N = 32


# ------------------------------------------------------------------------------------------------- colours
def hexc(s):
    return (int(s[1:3], 16), int(s[3:5], 16), int(s[5:7], 16))


def mix(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3))


SHADOW_TINT = (34, 20, 64)     # shadows drift to purple-blue
LIGHT_TINT = (255, 246, 214)   # lights drift to warm white


def ramp(base):
    """Seven shades, 0 (darkest) .. 6 (highlight); 3 is the base colour."""
    b = hexc(base) if isinstance(base, str) else base
    return [mix(b, SHADOW_TINT, 0.72), mix(b, SHADOW_TINT, 0.5), mix(b, SHADOW_TINT, 0.25), b,
            mix(b, LIGHT_TINT, 0.25), mix(b, LIGHT_TINT, 0.5), mix(b, LIGHT_TINT, 0.78)]


def hsv(h, s, v):
    i = int(h * 6) % 6
    f = h * 6 - int(h * 6)
    p, q, t = v * (1 - s), v * (1 - f * s), v * (1 - (1 - f) * s)
    r, g, b = [(v, t, p), (q, v, p), (p, v, t), (p, q, v), (t, p, v), (v, p, q)][i]
    return (int(r * 255), int(g * 255), int(b * 255))


# ------------------------------------------------------------------------------------------------- masks
def poly(points):
    """Pixels whose centre is inside the polygon."""
    out = set()
    for y in range(N):
        for x in range(N):
            px, py = x + 0.5, y + 0.5
            inside = False
            j = len(points) - 1
            for i in range(len(points)):
                xi, yi = points[i]
                xj, yj = points[j]
                if (yi > py) != (yj > py) and px < (xj - xi) * (py - yi) / (yj - yi) + xi:
                    inside = not inside
                j = i
            if inside:
                out.add((x, y))
    return out


def ellipse(cx, cy, rx, ry):
    return {(x, y) for y in range(N) for x in range(N)
            if ((x + 0.5 - cx) / rx) ** 2 + ((y + 0.5 - cy) / ry) ** 2 <= 1.0}


def seg(p0, p1, w0, w1=None):
    """Quad along p0 -> p1, w0 wide at p0 and w1 at p1 (w1 = 0 makes a point)."""
    w1 = w0 if w1 is None else w1
    dx, dy = p1[0] - p0[0], p1[1] - p0[1]
    ln = math.hypot(dx, dy)
    nx, ny = -dy / ln, dx / ln
    return poly([(p0[0] + nx * w0 / 2, p0[1] + ny * w0 / 2), (p1[0] + nx * w1 / 2, p1[1] + ny * w1 / 2),
                 (p1[0] - nx * w1 / 2, p1[1] - ny * w1 / 2), (p0[0] - nx * w0 / 2, p0[1] - ny * w0 / 2)])


def curve(points, width, steps=60):
    """Thick quadratic/cubic Bezier through control points."""
    out = set()
    n = len(points) - 1
    for k in range(steps + 1):
        t = k / steps
        x = sum(math.comb(n, i) * (1 - t) ** (n - i) * t ** i * points[i][0] for i in range(n + 1))
        y = sum(math.comb(n, i) * (1 - t) ** (n - i) * t ** i * points[i][1] for i in range(n + 1))
        w = width(t) if callable(width) else width
        out |= ellipse(x, y, w / 2, w / 2) if w > 1.2 else {(int(x), int(y))}
    return out


def rect(x0, y0, x1, y1):
    return {(x, y) for y in range(y0, y1 + 1) for x in range(x0, x1 + 1)}


def along(p0, p1, x, y):
    """Position of pixel (x, y) along p0 -> p1 (0..1) and its signed distance across."""
    dx, dy = p1[0] - p0[0], p1[1] - p0[1]
    ln2 = dx * dx + dy * dy
    t = ((x + 0.5 - p0[0]) * dx + (y + 0.5 - p0[1]) * dy) / ln2
    d = ((x + 0.5 - p0[0]) * -dy + (y + 0.5 - p0[1]) * dx) / math.sqrt(ln2)
    return t, d


# ------------------------------------------------------------------------------------------------- canvas
class Sprite:
    def __init__(self, seed):
        self.px = [[None] * N for _ in range(N)]
        self.rng = random.Random(seed)

    def part(self, mask, base, light=1.0, edges=True, spec=True, detail=None, alpha=255, shade_bias=0):
        """Fill a mask with a shaded ramp. detail(x, y, idx, rng) -> idx (or a colour tuple) adds surface detail."""
        if not mask:
            return
        r = ramp(base)
        xs = [p[0] for p in mask]
        ys = [p[1] for p in mask]
        cx, cy = (min(xs) + max(xs) + 1) / 2, (min(ys) + max(ys) + 1) / 2
        rad = max(max(xs) - min(xs) + 1, max(ys) - min(ys) + 1, 2) / 2
        for (x, y) in mask:
            g = -((x + 0.5 - cx) + (y + 0.5 - cy)) / (rad * 1.414)  # +1 towards the top-left light
            idx = 3 + shade_bias + round(g * 1.6 * light)
            if edges:
                if (x - 1, y) not in mask or (x, y - 1) not in mask:
                    idx += 1
                if (x + 1, y) not in mask or (x, y + 1) not in mask:
                    idx -= 1
                if spec and (x - 1, y) not in mask and (x, y - 1) not in mask:
                    idx += 1
            idx = max(0, min(6, idx))
            col = r[idx]
            if detail:
                d = detail(x, y, idx, self.rng)
                if isinstance(d, tuple):
                    col = d
                elif d is not None:
                    col = r[max(0, min(6, d))]
            self.px[y][x] = col + (alpha,)

    def dot(self, x, y, col, alpha=255):
        if 0 <= x < N and 0 <= y < N:
            c = hexc(col) if isinstance(col, str) else col
            self.px[y][x] = tuple(c[:3]) + (alpha,)

    def outline(self, factor=0.35):
        """Selective outline: every empty pixel next to the sprite gets a dark shade of its neighbour."""
        add = {}
        for y in range(N):
            for x in range(N):
                if self.px[y][x] is not None:
                    continue
                for dx, dy in ((0, 1), (1, 0), (0, -1), (-1, 0)):
                    nx, ny = x + dx, y + dy
                    if 0 <= nx < N and 0 <= ny < N and self.px[ny][nx] is not None and self.px[ny][nx][3] == 255:
                        c = self.px[ny][nx]
                        add[(x, y)] = mix(c[:3], (18, 10, 24), 1 - factor) + (255,)
                        break
        for (x, y), c in add.items():
            self.px[y][x] = c

    def halo(self, col, alpha=90, radius=1):
        """Soft glow around the sprite (translucent pixels; items render translucent)."""
        add = {}
        c = hexc(col) if isinstance(col, str) else col
        for y in range(N):
            for x in range(N):
                if self.px[y][x] is not None:
                    continue
                best = None
                for dy in range(-radius, radius + 1):
                    for dx in range(-radius, radius + 1):
                        dist = math.hypot(dx, dy)
                        nx, ny = x + dx, y + dy
                        if dist <= radius + 0.25 and 0 <= nx < N and 0 <= ny < N and self.px[ny][nx] is not None \
                                and self.px[ny][nx][3] == 255:
                            best = dist if best is None else min(best, dist)
                if best is not None:  # fades with the distance to the sprite
                    add[(x, y)] = c + (int(alpha * (1 - (best - 1) / (radius + 0.5))),)
        for (x, y), v in add.items():
            self.px[y][x] = v

    def rows(self):
        return [[p if p is not None else (0, 0, 0, 0) for p in row] for row in self.px]


# ------------------------------------------------------------------------------------------------- details
def noise(amount=1, chance=0.18):
    return lambda x, y, i, rng: i + rng.choice((-amount, amount)) if rng.random() < chance else i


def rust(chance=0.22):
    rr = ramp("#9A4E22")

    def f(x, y, i, rng):
        if rng.random() < chance:
            return rr[max(1, min(5, i))]
        return i
    return f


def bands(p0, p1, period=2, dark=-2):
    def f(x, y, i, rng):
        t, _ = along(p0, p1, x, y)
        return i + dark if int(t * math.hypot(p1[0] - p0[0], p1[1] - p0[1])) % (period + 1) == 0 else i
    return f


def grain(p0, p1, period=3):
    def f(x, y, i, rng):
        _, d = along(p0, p1, x, y)
        k = int(math.floor(d + 20)) % period
        return i - 1 if k == 0 and rng.random() < 0.8 else (i + 1 if rng.random() < 0.06 else i)
    return f


def sparkle(chance=0.06):
    return lambda x, y, i, rng: 6 if rng.random() < chance else i


def combine(*fs):
    def f(x, y, i, rng):
        for g in fs:
            r = g(x, y, i, rng)
            if isinstance(r, tuple):
                return r
            i = r
        return i
    return f


# ------------------------------------------------------------------------------------------------- palette
SKIN, SKIN_IN, CUT = "#6E9C3A", "#B27A62", "#7A2E24"
IVORY, IVORY_D = "#E6D9B8", "#BFA77A"
BONE, SOCKET = "#DCD0AE", "#2B2023"
WOOD, WOOD_D = "#8A5A32", "#5E3B21"
IRON, IRON_D, STEEL = "#8D949B", "#5A5F66", "#C3CAD1"
BANDAGE, LEATHER, STRING = "#CDBA8E", "#734628", "#E8E2D0"
BRASS, FLAME = "#C79A3E", "#FFD45A"
GOLD, SILVER, BRONZE = "#E3B03A", "#C4C9D0", "#C8873E"
RUBY, AMETHYST, MINT, CYAN = "#D63148", "#8A4BD6", "#5FD69A", "#4FD3E6"
STONE = "#6E6A66"
CLOTH_RED, CLOTH_RED_D = "#B02828", "#7A1A1A"


# ------------------------------------------------------------------------------------------------- weapons
def rusty_dagger(s):
    tip, base = (27, 4), (12.5, 18.5)
    s.part(seg(base, tip, 7, 0.6), IRON, detail=combine(rust(0.2), noise()))
    s.part(seg((14, 17), (25, 6), 1.2, 0.4), IRON_D, edges=False, shade_bias=-1)       # fuller
    s.part(seg((7.5, 14.5), (16.5, 23.5), 3), IRON_D, detail=noise())                 # crossguard
    s.dot(8, 15, STEEL)
    s.part(seg((11.5, 19.5), (5.5, 25.5), 3.6), BANDAGE, detail=bands((11.5, 19.5), (5.5, 25.5), 1, -2))
    s.part(ellipse(4.6, 26.6, 2.4, 2.4), IRON_D)
    s.dot(4, 26, STEEL)
    for p in [(25, 6), (24, 7), (23, 8)]:
        s.dot(*p, STEEL)


def broken_bow(s):
    p0, p1, p2 = (5, 5), (2, 30), (27, 28)

    def at(t):
        return ((1 - t) ** 2 * p0[0] + 2 * (1 - t) * t * p1[0] + t * t * p2[0],
                (1 - t) ** 2 * p0[1] + 2 * (1 - t) * t * p1[1] + t * t * p2[1])
    limb = set()
    for k in range(80):
        t = 0.2 + 0.8 * k / 79                     # the top 20 % of the upper limb is snapped off
        x, y = at(t)
        w = 3.6 - 2.2 * abs(t - 0.5) * 2
        limb |= ellipse(x, y, w / 2, w / 2)
    s.part(limb, WOOD, detail=grain(p0, p2))
    grip = set()
    for k in range(20):
        x, y = at(0.42 + 0.16 * k / 19)
        grip |= ellipse(x, y, 2.2, 2.2)
    s.part(grip, LEATHER, detail=noise(1, 0.3))
    bx, by = at(0.2)
    for d in [(0, -1), (1, -2), (-1, -1), (1, 0)]:                                    # splinters
        s.dot(int(bx) + d[0], int(by) + d[1], "#C99E6A")
    s.part(ellipse(27, 28, 1.6, 1.6), BONE)                                           # tip nock
    s.part(seg((26, 27), (16, 17), 1), STRING, edges=False)                           # string, taut...
    s.part(curve([(16, 17), (12, 14), (11, 19), (14, 21)], 1), STRING, edges=False, shade_bias=-1)  # ...loose


def goblin_crossbow(s):
    butt, front = (5, 27), (24, 8)
    s.part(seg((14.5, 15.5), (14.5, 5), 1) | seg((14.5, 15.5), (26, 17.5), 1), STRING, edges=False)   # drawn string
    s.part(seg(butt, front, 4.2, 3), WOOD, detail=grain(butt, front))                  # stock
    s.part(seg((5, 27), (9, 23), 4.6), WOOD_D, detail=noise())                          # butt plate
    s.part(seg((10.5, 21.5), (13.5, 18.5), 3.8), LEATHER, detail=bands((10.5, 21.5), (13.5, 18.5), 1))  # grip
    s.part(seg((12, 22), (14, 26), 1.4), IRON_D)                                        # trigger
    prod = [(13.5, 4), (18, 5), (22.5, 8.5), (26, 13), (27, 17.5)]
    s.part(curve(prod, lambda t: 3.4 - 1.8 * abs(t - 0.5) * 2), "#7A4E2C", detail=noise())  # prod
    s.part(seg((23, 9), (27, 5), 2.6, 1.6), IRON, detail=noise())                       # stirrup
    s.dot(26, 5, STEEL)
    for p in [(13, 4), (14, 4), (27, 18), (27, 17)]:                                    # iron limb tips
        s.dot(*p, STEEL)
    for p in [(9, 22), (11, 20), (16, 15), (18, 13), (20, 11), (17, 5), (25, 12), (26, 15)]:  # glowing runes
        s.dot(*p, "#4DFF9A")
    s.dot(21, 7, "#C8FFE0")
    s.halo("#4DFF9A", alpha=55)


def goblin_spear(s):
    butt, tip = (3, 29), (25, 7)
    s.part(seg(butt, tip, 2.2), WOOD, detail=grain(butt, tip))                          # shaft
    s.part(seg((21, 11), (24, 8), 3.2), LEATHER, detail=bands((21, 11), (24, 8), 1))     # binding
    s.part(poly([(22, 8), (26, 2), (30, 1), (29, 5), (24, 10)]), IRON, detail=combine(rust(0.12), noise()))  # head
    s.part(seg((24, 7), (29, 2), 1), STEEL, edges=False)                                 # edge
    s.part(poly([(19, 12), (21, 14), (17, 22), (14, 20)]), CLOTH_RED, detail=noise(1, 0.2))     # streamers
    s.part(poly([(17, 14), (19, 16), (12, 23), (11, 20)]), CLOTH_RED_D, detail=noise(1, 0.2))
    for p in [(15, 22), (12, 22)]:                                                      # torn ends
        s.px[p[1]][p[0]] = None
    s.part(ellipse(3.5, 28.5, 1.6, 1.6), IRON_D)                                        # butt cap


def chipped_pickaxe(s):
    s.part(seg((5, 27), (21, 11), 3), WOOD, detail=grain((5, 27), (21, 11)))
    s.part(seg((5, 27), (8, 24), 3.6), LEATHER, detail=bands((5, 27), (8, 24), 1))
    head_l = curve([(20.5, 11.5), (16, 5), (9, 3)], lambda t: 4.2 - 3.4 * t)          # long point
    head_r = curve([(21.5, 10.5), (26, 13), (27, 18)], lambda t: 4.2 - 1.6 * t)       # chipped side
    s.part(head_l | head_r, IRON, detail=combine(rust(0.12), noise()))
    for p in [(27, 18), (26, 19), (28, 17)]:                                          # broken jagged end
        s.px[p[1]][p[0]] = None
    s.dot(27, 17, STEEL)
    s.dot(26, 18, IRON_D)
    s.part(ellipse(21, 11, 2.6, 2.6), IRON_D)
    s.dot(20, 10, STEEL)


def goblin_club(s):
    s.part(seg((5, 27), (14, 18), 3), WOOD_D, detail=grain((5, 27), (14, 18)))
    s.part(seg((5, 27), (10, 22), 3.6), LEATHER, detail=bands((5, 27), (10, 22), 1))
    head = seg((13, 19), (24, 8), 5, 8.5) | ellipse(24.5, 7.5, 4.4, 4.4)
    s.part(head, WOOD, detail=grain((13, 19), (25, 7)))
    for (x, y, dx, dy) in [(20, 8, -1, -1), (26, 13, 1, 1), (18, 15, -1, 1), (23, 3, 0, -1),
                           (28, 8, 1, 0), (15, 11, -1, -1)]:
        s.part({(x, y), (x + dx, y + dy)}, IRON, edges=False, shade_bias=1)
        s.dot(x + dx, y + dy, STEEL)
    for p in [(22, 11), (19, 13), (25, 6)]:                                           # nails
        s.dot(*p, IRON_D)


def drill_bit(s):
    s.part(rect(13, 1, 18, 6), IRON_D, detail=noise())                               # shank
    s.part(rect(14, 1, 14, 6), "#7E848B", edges=False)
    s.part(rect(9, 7, 22, 9), STEEL)                                                  # collar
    cone = poly([(9, 10), (22, 10), (16.5, 31), (15.5, 31)])

    def spiral(x, y, i, rng):
        k = int((y + (x - 16) * 0.7) // 2) % 2
        return i + 2 if k == 0 else i - 1
    s.part(cone, IRON, detail=spiral)
    for y in range(11, 29, 4):                                                        # spiral edge glints
        s.dot(10 + (y - 10) // 4, y, STEEL)


def berserker_axe(s):
    s.part(seg((4, 28), (23, 9), 3), WOOD_D, detail=grain((4, 28), (23, 9)))
    s.part(seg((4, 28), (10, 22), 3.8), LEATHER, detail=bands((4, 28), (10, 22), 1))
    s.part(ellipse(4, 28, 1.8, 1.8), IRON_D)
    c, u = (20.5, 11.5), (0.707, -0.707)
    blood = ramp("#6E1A16")
    pts = [(2.6, 1.5), (6.5, 6.5), (4, 8.8), (0, 9.6), (-4, 8.8), (-6.5, 6.5), (-2.6, 1.5)]

    def edge_blood(x, y, i, rng):
        return blood[3 if rng.random() < 0.5 else 2] if rng.random() < 0.1 else i
    for side in (1, -1):  # two crescent bits across the haft
        n = (-0.707 * side, -0.707 * side)
        place = lambda a, b: (c[0] + u[0] * a + n[0] * b, c[1] + u[1] * a + n[1] * b)
        s.part(poly([place(a, b) for a, b in pts]), IRON, detail=combine(edge_blood, noise()))
        s.part(curve([place(a, b) for a, b in pts[1:6]], 1.3), STEEL, edges=False, shade_bias=1 if side == 1 else 0)
    s.part(ellipse(c[0], c[1], 2.6, 2.6), IRON_D)
    s.part(seg((22, 10), (27, 5), 2.2, 0.4), STEEL)                                   # top spike
    s.dot(19, 11, STEEL)


def devourer_staff(s):
    """Staff of the Goblin Devourer (fase 30c): gnarled wood, little skulls tied on, green mana crystal on top."""
    shaft = curve([(4, 30), (9, 23), (12, 19), (17, 12)], 2.6)
    s.part(shaft, WOOD_D, detail=grain((4, 30), (17, 12)))
    s.part(seg((5.5, 28.5), (9, 24), 3.4), LEATHER, detail=bands((5.5, 28.5), (9, 24), 1))   # grip
    claws = curve([(16, 13), (15, 8), (18, 4)], 1.6) | curve([(18, 13), (23, 12), (26, 8)], 1.6)
    s.part(claws, WOOD, detail=grain((15, 13), (25, 5)))                              # forked head
    crystal = poly([(21, 3), (24, 5), (23, 10), (20, 11), (18, 8)])

    def facets(x, y, i, rng):
        return ramp("#7DFFB0")[min(6, i + 1)] if x + y < 27 else ramp(MINT)[max(0, i - 1)]
    s.part(crystal, MINT, detail=facets)
    s.dot(20, 5, "#FFFFFF")
    s.dot(21, 4, "#E8FFF0")
    skull(s, 11.5, 15.5, 0.55)                                                        # skulls tied to the shaft
    s.part(curve([(9, 20), (7.5, 22.5), (8.5, 25)], 1), STRING, edges=False)
    skull(s, 6.5, 25, 0.45)
    for p in [(13, 12), (25, 14), (16, 2)]:                                           # mana motes
        s.dot(*p, "#7DFFB0")
    s.halo("#5FD69A", alpha=55)


def corrupted_mana_heart(s):
    """Boss material of the Goblin Devourer (fase 30c): a heart of cyan mana crystal veined with violet corruption."""
    heart = ellipse(11, 12, 6.2, 6) | ellipse(21, 12, 6.2, 6) | poly([(5, 14), (27, 14), (16, 29)])
    cx, cy = 16, 16

    def veins(x, y, i, rng):
        a = math.atan2(y + 0.5 - cy, x + 0.5 - cx)
        r = math.hypot(x + 0.5 - cx, y + 0.5 - cy)
        wave = math.sin(a * 5 + r * 0.55)
        if abs(wave) < 0.16 and r > 3:                                                # violet corruption veins
            return ramp(AMETHYST)[max(0, min(6, i - 2))]
        if abs(wave) < 0.3 and r > 3:
            return ramp("#3A2456")[max(1, i)]
        if r < 4.2:                                                                   # bright core
            return ramp("#BFF8FF")[min(6, i + 1)]
        return ramp(CYAN)[i] if x < cx or y < 13 else ramp("#2F8FB0")[i]
    s.part(heart, CYAN, detail=combine(veins, sparkle(0.03)))
    s.part(curve([(12, 6.5), (9, 4), (8.5, 1.5)], 1.4), "#2F8FB0")                     # severed vessels
    s.part(curve([(20, 6.5), (22, 3.5), (25, 2)], 1.4), "#5A3A8A")
    for p in [(9, 9), (10, 8), (8, 10)]:                                              # glint
        s.dot(*p, "#FFFFFF")
    s.dot(16, 16, "#FFFFFF")
    s.halo("#7FE8FF", alpha=80, radius=1)


# ------------------------------------------------------------------------------------------------- props
def shaman_gem(s):
    s.part(curve([(11, 9), (11, 3), (21, 3), (21, 9)], 1.6), LEATHER, edges=False)     # cord loop
    s.part(ellipse(16, 19, 8, 8.5), BONE, detail=noise())                             # claw setting
    for (x0, y0, x1, y1) in [(9, 13, 12, 16), (23, 13, 20, 16), (9, 25, 12, 22), (23, 25, 20, 22)]:
        s.part(seg((x0, y0), (x1, y1), 2.2, 1), "#C9BC97")
    gem = poly([(16, 11), (22, 15), (22, 23), (16, 27), (10, 23), (10, 15)])

    def facets(x, y, i, rng):
        if y < 15 and abs(x - 15.5) < (y - 10):
            return hsv(0.76, 0.55, 0.95)
        if x < 16 and y >= 15:
            return ramp(AMETHYST)[i]
        return ramp(MINT)[max(0, i - 1)]
    s.part(gem, AMETHYST, detail=facets)
    s.part(ellipse(16, 19, 2.2, 2.4), "#E8FFF0", edges=False)
    s.dot(13, 15, "#FFFFFF")
    s.dot(12, 16, "#F0E0FF")
    s.halo("#9AF0C0", alpha=70)


def miner_lamp(s):
    s.part(curve([(12, 8), (11, 1.5), (21, 1.5), (20, 8)], 1.4), "#8E6A22")          # handle loop
    s.part(poly([(9, 10), (23, 10), (20, 6), (12, 6)]), BRASS, detail=noise())        # cap
    s.part(rect(14, 4, 18, 6), "#9A7428")                                             # chimney
    glass = rect(12, 11, 20, 23)

    def glow(x, y, i, rng):
        d = math.hypot(x - 15.5, (y - 18) * 0.75)
        return mix(hexc("#FFF8DC"), hexc("#D9A040"), min(1, d / 6.5))
    s.part(glass, "#F2D27A", detail=glow, edges=False)
    s.part(ellipse(16, 18.5, 1.8, 3.4), "#FFFFFF", edges=False)                       # flame
    s.part(ellipse(16, 20, 1.2, 1.6), FLAME, edges=False)
    s.part(rect(16, 21, 16, 23), "#7A5A2A", edges=False)                              # wick
    for x in (11, 21):
        s.part(rect(x, 10, x, 24), BRASS)
    s.part(rect(12, 16, 13, 16), "#9A7428", edges=False)                              # frame cross-bar
    s.part(rect(19, 16, 20, 16), "#9A7428", edges=False)
    s.part(poly([(10, 24), (22, 24), (24, 29), (8, 29)]), BRASS, detail=noise())      # base
    s.part(rect(8, 29, 24, 30), "#7E5E20")
    s.dot(13, 12, "#FFFFFF")
    s.dot(13, 13, "#FFF6D0")
    s.halo("#FFE08A", alpha=60)


def eternal_ember(s):
    rock = poly([(10, 9), (17, 6), (24, 10), (26, 18), (22, 25), (13, 26), (7, 20), (7, 13)])
    cracks = [((12, 11), (15, 15)), ((15, 15), (17, 18)), ((17, 18), (22, 14)), ((17, 18), (16, 23)),
              ((10, 19), (14, 21)), ((19, 21), (23, 20)), ((21, 9), (20, 11))]

    def glow(x, y, i, rng):
        best = min(abs(along(a, b, x, y)[1]) if 0 <= along(a, b, x, y)[0] <= 1 else 9 for a, b in cracks)
        if best < 0.7:
            return hexc("#FFE27A") if best < 0.35 else hexc("#FF9A2E")
        if best < 1.4:
            return hexc("#C8461C")
        d = math.hypot(x - 16.5, y - 17)
        return max(0, i - 2) if d > 6 else i - 1
    s.part(rock, "#4A3630", detail=glow)
    s.dot(16, 17, "#FFF6D0")
    s.dot(15, 16, "#FFF6D0")
    for p in [(18, 4), (21, 3), (14, 3)]:                                            # rising sparks
        s.dot(*p, "#FFB040")
    s.halo("#FF7A2A", alpha=70)


def goblin_ear(s):
    ear = poly([(4, 23), (6, 17), (11, 12), (18, 7), (29, 2), (25, 9), (21, 15), (15, 21), (10, 26), (6, 28)])
    s.part(ear | ellipse(8, 23.5, 4.6, 4.8), SKIN, detail=noise(1, 0.12))
    inner = poly([(7, 23), (10, 17), (15, 13), (24, 6), (20, 12), (15, 18), (10, 23)]) | ellipse(9, 22, 2.4, 2.8)
    s.part(inner, SKIN_IN, edges=False, shade_bias=-1, detail=noise(1, 0.15))
    s.part(curve([(9, 21), (13, 16), (19, 11)], 1), "#7A4E3E", edges=False)           # inner fold
    for p in [(22, 12), (23, 11), (22, 11)]:                                          # torn notch
        s.px[p[1]][p[0]] = None
    s.part(seg((4, 25), (9, 29), 2.4), CUT)                                           # cut base
    s.part(curve([(14, 22), (16, 25), (14, 27), (12, 25)], 1.2), GOLD, edges=False)     # earring
    s.dot(15, 24, "#FFF0A0")


def great_goblin_fang(s):
    fang = curve([(9, 27), (8, 17), (14, 8), (25, 4)], lambda t: 8.5 * (1 - t) + 0.8)
    s.part(fang, IVORY, detail=noise(1, 0.1))
    s.part(ellipse(9.5, 26.5, 4.2, 3), IVORY_D)                                       # root
    s.part(ellipse(9.5, 28, 3.6, 1.6), "#8A3A30", edges=False)                        # gum
    for p in [(12, 15), (13, 14), (13, 13), (16, 11)]:                                # cracks
        s.dot(*p, "#9C8660")
    s.dot(23, 5, "#FFFFFF")


def wolf_fang(s):
    fang = curve([(8, 28), (7, 19), (11, 11), (19, 5)], lambda t: 6.5 * (1 - t) + 0.7)
    s.part(fang, IVORY, detail=noise(1, 0.1))
    s.part(ellipse(8.5, 27, 3.4, 2.6), IVORY_D)                                         # root
    s.part(ellipse(8.5, 28.5, 3, 1.4), "#8A3A30", edges=False)                         # gum
    for p in [(10, 16), (11, 15), (13, 12)]:                                           # cracks
        s.dot(*p, "#9C8660")
    s.dot(18, 6, "#FFFFFF")


def chitine_silk(s):
    """A hank of bone-white silk, twisted and tied in the middle, with a loose thread."""
    silk, silk_d = "#DEDACC", "#B4AE9E"
    for cx, cy in ((20.5, 9.5), (11.5, 21.5)):
        s.part(ellipse(cx, cy, 8.5, 6.5), silk)
        for k in (0.78, 0.5):                                                         # wound strands
            s.part(ellipse(cx, cy, 8.5 * k, 6.5 * k) - ellipse(cx, cy, 8.5 * k - 1.1, 6.5 * k - 1.1), silk_d,
                   edges=False, spec=False)
        s.part(ellipse(cx, cy, 2.2, 1.4), "#5E5A58", edges=False)                     # hole of the loop
    s.part(seg((12.5, 12), (19.5, 19), 5), "#4A4850", detail=bands((12.5, 12), (19.5, 19), 2, 1))  # chitin tie
    s.part(curve([(19, 23), (25, 23), (24, 28), (29, 28)], 1), silk, edges=False)     # loose thread
    for p in [(16, 6), (15, 7), (7, 18), (6, 19)]:                                    # sheen
        s.dot(*p, "#FFFFFF")


def skull(s, cx, cy, sc=1.0):
    s.part(ellipse(cx, cy, 5 * sc, 4.4 * sc), "#E4D9BC", detail=noise(1, 0.1))
    s.part(rect(int(cx - 3 * sc), int(cy + 3 * sc), int(cx + 2 * sc), int(cy + 5 * sc)), BONE)
    for ex in (-2, 1):
        s.part(ellipse(cx + ex * sc + 0.5, cy + 0.6 * sc, 1.3 * sc, 1.4 * sc), SOCKET, edges=False)
    s.dot(int(cx), int(cy + 2.6 * sc), SOCKET)
    for tx in range(int(cx - 2 * sc), int(cx + 2 * sc), 2):
        s.dot(tx, int(cy + 4.2 * sc), "#8E8266")


def skull_trophy(s):
    s.part(rect(15, 1, 17, 31), WOOD_D, detail=grain((16, 0), (16, 31)))
    skull(s, 16.5, 8, 1.0)
    skull(s, 16, 20.5, 0.85)
    for y0 in (14, 26):
        s.part(rect(14, y0, 18, y0 + 1), STRING, detail=bands((0, y0), (31, y0), 1, -1))
    s.part(curve([(18, 26), (22, 28), (21, 31)], 1.2), STRING, edges=False)
    s.part(seg((14, 2), (8, 5), 2, 0.6), "#B33A2A")                                   # feathers
    s.part(seg((18, 2), (24, 4), 2, 0.6), "#3A6EB3")


def coin_side(s, cx, cy, rx, ry):
    s.part(ellipse(cx, cy + 1, rx, ry), "#8A5426")                                    # edge
    for x in range(int(cx - rx) + 1, int(cx + rx), 2):
        s.dot(x, int(cy + ry), "#6A3E1C")
    s.part(ellipse(cx, cy, rx, ry), BRONZE, detail=noise(1, 0.15))                    # top face


def goblin_coin(s):
    for y in (27, 24, 21, 18):
        coin_side(s, 11.5 + (y % 2) * 0.5, y, 7.5, 2.6)
    s.part(ellipse(21.5, 12.5, 7.6, 7.6), BRONZE, detail=noise(1, 0.12))
    s.part(ellipse(21.5, 12.5, 6, 6), "#9A5E2A", edges=False)                         # rim groove
    s.part(ellipse(21.5, 12.5, 5.2, 5.2), BRONZE, edges=False, detail=sparkle(0.03))
    # embossed goblin head: round head with two pointy ears
    head = ellipse(21.5, 13.5, 2.6, 2.6) | poly([(19.5, 13.5), (16, 9), (20.5, 11.5)]) | \
        poly([(23.5, 13.5), (27, 9), (22.5, 11.5)])
    s.part(head, "#7E4A20", spec=False)                                               # stamped relief
    for (x, y) in head:                                                               # lit rim of the relief
        if (x - 1, y) not in head or (x, y - 1) not in head:
            s.dot(x, y, "#F2C27A")
    s.dot(20, 13, "#F2C27A")
    s.dot(23, 13, "#F2C27A")
    s.dot(17, 8, "#FFE8C0")
    s.dot(16, 9, "#F0C080")


def stolen_ring(s):
    band = ellipse(15, 19, 10, 8) - ellipse(15, 19, 7.2, 5.4)
    s.part(band, GOLD, detail=sparkle(0.05))
    s.part(rect(12, 8, 18, 11), "#B8862A")                                            # setting
    gem = poly([(15, 2), (19.5, 5.5), (19.5, 8.5), (15, 11), (10.5, 8.5), (10.5, 5.5)])
    s.part(gem, RUBY)
    s.part(poly([(15, 3), (18, 5.5), (15, 7), (12, 5.5)]), "#FF7088", edges=False)
    s.dot(13, 5, "#FFFFFF")
    s.dot(8, 15, "#FFF8D0")
    s.dot(7, 16, "#FFF0B0")


def dented_chalice(s):
    s.part(ellipse(16, 28, 7, 2), SILVER)                                             # foot
    s.part(rect(14, 19, 17, 27), SILVER, detail=noise())                              # stem
    s.part(ellipse(15.5, 21, 3.2, 1.4), "#9CA2AB")                                    # knot
    cup = poly([(6, 4), (26, 4), (25, 10), (21, 16), (16, 18), (11, 16), (7, 10)])
    s.part(cup, SILVER, detail=sparkle(0.03))
    s.part(ellipse(16, 4.5, 10, 1.8), "#DDE2E8")                                      # rim
    s.part(ellipse(16, 4.6, 8.5, 1.0), "#5E636B", edges=False)                        # inside
    s.part(ellipse(20, 10, 2.6, 2.2), "#8D939B", edges=False, shade_bias=-1)           # the dent
    s.dot(19, 9, "#5E636B")
    s.dot(21, 11, "#E8ECF0")
    s.part(ellipse(12, 10, 1.4, 1.4), RUBY)                                           # inlays
    s.part(ellipse(16, 13, 1.2, 1.2), "#3A7AD6")
    s.dot(9, 6, "#FFFFFF")


def rough_gem(s):
    s.part(poly([(3, 30), (5, 23), (12, 20), (22, 21), (29, 25), (29, 30)]), STONE, detail=noise(1, 0.25))
    crystals = [((16, 22), (16, 4), 7), ((10, 24), (5, 11), 5), ((22, 23), (27, 12), 5), ((13, 25), (12, 17), 4)]
    for (b, t, w) in crystals:
        s.part(seg(b, t, w, 0.6) | seg(b, (t[0], t[1] + 2), w), CYAN, detail=sparkle(0.05))
        s.part(seg(b, t, 1.2, 0.3), "#C8FAFF", edges=False)
    s.dot(14, 8, "#FFFFFF")
    s.halo("#8FEFFF", alpha=55)


def golden_goblin_idol(s):
    s.part(rect(6, 27, 25, 30), STONE, detail=noise(1, 0.2))                          # pedestal
    s.part(rect(8, 25, 23, 26), "#58544F")
    body = ellipse(15.5, 20, 7, 6)
    s.part(body, GOLD, detail=sparkle(0.04))
    for x in (11, 18):
        s.part(rect(x, 24, x + 2, 25), "#B8862A")                                     # feet
    s.part(ellipse(10, 19, 2, 3), "#C99A30")                                          # arms on belly
    s.part(ellipse(21, 19, 2, 3), "#C99A30")
    s.part(ellipse(15.5, 10, 6, 5.4), GOLD, detail=sparkle(0.04))                     # head
    s.part(poly([(10, 10), (2, 5), (4, 9), (10, 13)]), GOLD)                          # ears
    s.part(poly([(21, 10), (29, 5), (27, 9), (21, 13)]), GOLD)
    s.part(ellipse(13.3, 9.6, 1.3, 1.2), RUBY)                                        # ruby eyes
    s.part(ellipse(17.7, 9.6, 1.3, 1.2), RUBY)
    s.dot(13, 9, "#FFB0B8")
    s.dot(17, 9, "#FFB0B8")
    s.part(rect(15, 11, 16, 13), "#B8862A")                                           # nose
    s.part(rect(13, 14, 18, 14), "#8E6A1E", edges=False)                              # grin
    s.dot(14, 15, "#FFF0B0")
    s.dot(17, 15, "#FFF0B0")


# ------------------------------------------------------------------------------------------------- mana cores
SIZES = ["tiny", "small", "medium", "large"]
GRADES = [  # id, es, en, base colour, glow strength 0..1
    ("murky", "turbio", "Murky", "#8A7E6A", 0.0), ("dull", "opaco", "Dull", "#7F93A8", 0.1),
    ("clear", "claro", "Clear", "#4F8EF0", 0.25), ("pure", "puro", "Pure", "#3CD8EE", 0.35),
    ("bright", "brillante", "Bright", "#48E8AC", 0.45), ("radiant", "radiante", "Radiant", "#FFC23A", 0.6),
    ("prismatic", "prismático", "Prismatic", None, 0.7), ("astral", "astral", "Astral", "#9A66FF", 0.8),
    ("arcane", "arcano", "Arcane", "#E640D8", 0.9), ("primordial", "primordial", "Primordial", "#FFF2D2", 1.0),
]
SIZE_NAMES = {"tiny": ("diminuto", "Tiny"), "small": ("pequeño", "Small"),
              "medium": ("mediano", "Medium"), "large": ("grande", "Large")}
# half height and half width of the rhombus
CORE_SHAPE = {"tiny": (7.5, 5), "small": (9, 6), "medium": (10.5, 7), "large": (12.5, 8.5)}


def mana_core(s, size, grade, base):
    hh, hw = CORE_SHAPE[size]
    cx, cy = 16, 16
    gid, glow = grade[0], grade[4]
    if size in ("medium", "large"):  # ring behind
        ring = ellipse(cx, cy + 1, hw + 5, 3.2) - ellipse(cx, cy + 1, hw + 3.6, 1.9)
        s.part({p for p in ring if p[1] <= cy}, "#7A6A52" if gid != "primordial" else "#D9B060", shade_bias=-1)
    top, right, bottom, left = (cx, cy - hh), (cx + hw, cy), (cx, cy + hh), (cx - hw, cy)
    body = poly([top, right, bottom, left])
    upper_left = poly([top, (cx, cy), left])
    upper_right = poly([top, right, (cx, cy)])
    lower_left = poly([left, (cx, cy), bottom])
    murky = gid in ("murky", "dull")

    def cloud(x, y, i, rng):
        if murky and rng.random() < (0.28 if gid == "murky" else 0.14):
            return i - 2
        if rng.random() < 0.02 + glow * 0.08:
            return 6
        return i
    s.part(body, base, detail=cloud, shade_bias=-1)
    s.part(upper_left - {(int(cx) - 1, y) for y in range(N)}, base, detail=cloud, shade_bias=1, edges=False)
    s.part(upper_right, base, detail=cloud, shade_bias=0, edges=False)
    s.part(lower_left, base, detail=cloud, shade_bias=-1, edges=False)
    # inner heart: brighter the deeper the grade
    heart = ellipse(cx, cy, max(1.2, hw * 0.35), max(1.6, hh * 0.32))
    s.part(heart, mix(hexc(base), (255, 255, 255), 0.35 + glow * 0.5), edges=False, shade_bias=1)
    s.dot(int(cx) - 1, int(cy - hh * 0.55), "#FFFFFF")
    s.dot(int(cx - hw * 0.45), int(cy - 1), mix(hexc(base), (255, 255, 255), 0.7))
    if size in ("medium", "large"):  # ring in front
        ring = ellipse(cx, cy + 1, hw + 5, 3.2) - ellipse(cx, cy + 1, hw + 3.6, 1.9)
        s.part({p for p in ring if p[1] > cy}, "#9C8A6A" if gid != "primordial" else "#F0C870")
    if size == "large":  # floating shards
        for (x, y) in ((5, 7), (27, 9), (6, 25), (26, 24)):
            s.part(poly([(x, y - 3), (x + 1.8, y), (x, y + 3), (x - 1.8, y)]), base, shade_bias=1)
    if gid == "primordial":
        for p in [(16, 16 - int(hh)), (16 + int(hw), 16), (16, 16 + int(hh) - 1), (16 - int(hw), 16)]:
            s.dot(*p, "#FFD860")
    s.outline()
    if glow > 0:
        s.halo(mix(hexc(base), (255, 255, 255), 0.4), alpha=int(40 + glow * 80), radius=1 if glow < 0.6 else 2)


# ------------------------------------------------------------------------------------------------- items list
# id: (draw, model parent, es name, en name, es lore, en lore)
# ------------------------------------------------------------------------------------------------- gear (fase 25a)
# Tank set of floors 1-5, "Goblin Bulwark": dark riveted iron plates, leather straps, goblin trophies (great goblin
# fangs) and cyan mana veins. Same palette as the worn armor (tools/generate_mana_forge.py).
PLATE, PLATE_D, RIVET = "#4C5260", "#363A46", "#AEB6C0"
VEIN = "#4FD3E6"


def rivets(s, points):
    for p in points:
        s.dot(*p, RIVET)


def tank_t1_helmet(s):
    dome = {(x, y) for (x, y) in ellipse(16, 14, 10.5, 10.5) if y <= 15}
    face = poly([(5.5, 13), (26.5, 13), (25.5, 25), (20, 28.5), (12, 28.5), (6.5, 25)])
    s.part(dome | face, PLATE, detail=combine(noise(1, 0.12), rust(0.04)))
    for side in (1, -1):                                                              # great goblin fang horns
        x0 = 16 - side * 10
        s.part(curve([(x0, 12), (x0 - side * 3.5, 8), (x0 - side * 2.5, 2)], lambda t: 3.4 * (1 - t) + 0.8),
               IVORY, detail=noise(1, 0.1))
    s.part(rect(8, 16, 23, 17), "#15121A", edges=False)                               # visor slit
    s.part(rect(15, 14, 16, 25), PLATE_D)                                             # nose guard
    s.part(seg((16, 4), (16, 13), 2.2), VEIN, edges=False)                            # mana crest
    s.dot(16, 5, "#E8FFFF")
    s.part(rect(9, 26, 23, 27), LEATHER, edges=False)                                 # chin strap
    rivets(s, [(9, 21), (22, 21), (11, 24), (20, 24), (8, 14), (23, 14)])


def tank_t1_chestplate(s):
    torso = poly([(8, 6), (13, 8), (19, 8), (24, 6), (26, 12), (24.5, 28.5), (7.5, 28.5), (6, 12)])
    torso -= ellipse(16, 6, 4, 3.2)
    s.part(torso, PLATE, detail=combine(bands((16, 8), (16, 28), 4, -1), noise(1, 0.1)))
    for cx in (6, 26):                                                                # pauldrons
        s.part(ellipse(cx, 9.5, 5, 4.5), PLATE_D, detail=noise(1, 0.12))
    for x0, side in ((2.5, 1), (29.5, -1)):                                           # trophy fangs on the pauldrons
        s.part(curve([(x0, 11), (x0 - side * 0.5, 14.5), (x0 + side * 1, 18)], lambda t: 2.4 * (1 - t) + 0.6), IVORY)
    s.part(curve([(16, 18), (13, 22), (11, 27)], 1), VEIN, edges=False)              # mana veins
    s.part(curve([(16, 18), (19, 22), (21, 27)], 1), VEIN, edges=False)
    s.part(ellipse(16, 15, 2.8, 3.2), VEIN)                                           # mana core
    s.dot(15, 14, "#E8FFFF")
    s.part(rect(8, 25, 24, 27), LEATHER, edges=False)                                 # belt
    s.part(rect(14, 25, 18, 27), BRASS)
    rivets(s, [(6, 8), (26, 8), (10, 12), (22, 12), (9, 21), (23, 21)])


def tank_t1_leggings(s):
    s.part(rect(7, 3, 25, 7), LEATHER, detail=noise(1, 0.12))                        # belt
    s.part(rect(14, 3, 18, 7), BRASS)
    left = poly([(7, 8), (16, 8), (15, 28.5), (8, 28.5)])
    right = poly([(16.5, 8), (25, 8), (24, 28.5), (17.5, 28.5)])
    s.part(left, PLATE, detail=noise(1, 0.12))
    s.part(right, PLATE, detail=noise(1, 0.12))
    for cx in (11.5, 21):                                                             # knee plates
        s.part(ellipse(cx, 18, 3.6, 3.2), PLATE_D)
        s.dot(int(cx), 18, VEIN)
    s.part(seg((11.5, 9), (11.5, 14), 1), VEIN, edges=False)
    s.part(seg((21, 9), (21, 14), 1), VEIN, edges=False)
    rivets(s, [(8, 10), (15, 10), (17, 10), (24, 10), (9, 26), (22, 26)])


def boot(s, dx, dy):
    shape = poly([(4 + dx, 9 + dy), (12 + dx, 9 + dy), (12 + dx, 20 + dy), (16 + dx, 22 + dy), (16 + dx, 27 + dy),
                  (3.5 + dx, 27 + dy)])
    s.part(shape, PLATE, detail=noise(1, 0.12))
    s.part(rect(3 + dx, 8 + dy, 12 + dx, 11 + dy), LEATHER, edges=False)            # leather cuff
    s.part(rect(3 + dx, 26 + dy, 16 + dx, 27 + dy), "#26222C", edges=False)          # sole
    s.part(seg((7 + dx, 13 + dy), (13 + dx, 23 + dy), 1), VEIN, edges=False)         # mana vein
    rivets(s, [(5 + dx, 14 + dy), (5 + dx, 20 + dy), (14 + dx, 24 + dy)])


def tank_t1_boots(s):
    boot(s, 13, -3)
    boot(s, 0, 2)


# Tank weapons (fase 39): a one-handed war hammer and a shield, same dark iron, fangs and mana veins as the set. The
# GeckoLib models come from tools/generate_tank_weapons.py.
def tank_t1_hammer(s):
    s.part(seg((4, 28), (19, 13), 2.6), WOOD_D, detail=grain((4, 28), (19, 13)))     # haft
    s.part(seg((4, 28), (10, 22), 3.4), LEATHER, detail=bands((4, 28), (10, 22), 1))  # leather grip
    s.part(seg((15, 17), (18, 14), 3.4), PLATE_D)                                     # iron collar
    head = poly([(14.5, 9.5), (22.5, 1.5), (30.5, 9.5), (22.5, 17.5)])                # square head, diagonal
    s.part(head, PLATE, detail=combine(noise(1, 0.12), rust(0.03)))
    s.part(poly([(13, 11), (16.5, 7.5), (19, 10), (15.5, 13.5)]), PLATE_D)            # flat striking face
    s.part(curve([(27, 5), (29.5, 2.5), (30.5, 0.5)], lambda t: 2.6 * (1 - t) + 0.6), IVORY)   # fang spike
    s.part(curve([(26, 14), (29, 16), (31, 15)], lambda t: 2.2 * (1 - t) + 0.6), IVORY)
    s.part(seg((18, 13), (27, 4), 1), VEIN, edges=False)                              # mana vein across the head
    s.dot(22, 9, "#E8FFFF")
    s.part(poly([(2.5, 26.5), (5, 29), (2.5, 31.5), (0, 29)]), VEIN)                  # pommel crystal
    s.dot(2, 28, "#E8FFFF")
    rivets(s, [(20, 5), (25, 10), (19, 12)])


def tank_t1_shield(s):
    plate = poly([(5, 3), (27, 3), (28, 6), (27.5, 18), (23, 26), (16, 30.5), (9, 26), (4.5, 18), (4, 6)])
    s.part(plate, PLATE_D, detail=noise(1, 0.1))                                      # dark iron rim
    inner = poly([(7, 5.5), (25, 5.5), (25.5, 8), (25, 17.5), (21, 24), (16, 27.5), (11, 24), (7, 17.5), (6.5, 8)])
    s.part(inner, PLATE, detail=combine(bands((16, 5), (16, 28), 5, -1), noise(1, 0.1), rust(0.03)))
    s.part(rect(7, 12, 25, 13), LEATHER, edges=False)                                 # leather band
    for side in (1, -1):                                                              # great goblin fangs on the top
        x0 = 16 - side * 9
        s.part(curve([(x0, 6), (x0 - side * 3, 3), (x0 - side * 3.5, 0)], lambda t: 3.2 * (1 - t) + 0.7),
               IVORY, detail=noise(1, 0.1))
    s.part(curve([(16, 16), (12, 20), (11, 23)], 1), VEIN, edges=False)              # mana veins from the boss
    s.part(curve([(16, 16), (20, 20), (21, 23)], 1), VEIN, edges=False)
    s.part(seg((16, 7), (16, 12), 1), VEIN, edges=False)
    s.part(ellipse(16, 15.5, 3.6, 3.6), PLATE_D)                                      # iron boss
    s.part(ellipse(16, 15.5, 2.2, 2.2), VEIN)                                         # mana core
    s.dot(15, 14, "#E8FFFF")
    rivets(s, [(6, 5), (26, 5), (5, 11), (27, 11), (6, 18), (26, 18), (10, 24), (22, 24), (16, 29)])


# Warrior set of floors 1-5, "Goblin Hunter" (fase 26): mail under bright steel plates, grey wolf pelts, goblin ear
# and fang trophies and cyan mana veins. Same palette as the worn armor (tools/generate_warrior_gear.py).
W_STEEL, W_STEEL_D, MAIL = "#A7AFB9", "#7D8590", "#6B717A"
FUR, FUR_D = "#8E8C86", "#5E5D5A"


def mail(x, y, i, rng):
    """Riveted rings: lit rings on even rows, dark gaps on odd rows, offset row by row."""
    if y % 2 == 0:
        return i + 1 if x % 2 == 0 else i
    return i - 1 if x % 2 == 1 else i


def tufts(x, y, i, rng):
    """Pelt: vertical tufts with lit tips."""
    k = i + (1 if (x * 3) % 5 == 1 else -1 if (x * 5 + y) % 4 == 0 else 0)
    return k + rng.choice((-1, 1)) if rng.random() < 0.12 else k


def ribs(x, y, i, rng):
    """Spangenhelm: darker rib down the middle of the cap."""
    return i - 2 if x in (15, 16) else i


def goblin_ear_trophy(s, tip, root, w=3.6):
    s.part(seg(root, tip, w, 0.6), SKIN, detail=noise(1, 0.1))
    s.part(seg(root, ((root[0] * 2 + tip[0]) / 3, (root[1] * 2 + tip[1]) / 3), 1.2, 0.6), SKIN_IN, edges=False)
    s.part(rect(int(root[0]) - 1, int(root[1]) - 1, int(root[0]), int(root[1])), LEATHER, edges=False)   # cord


def warrior_t1_helmet(s):
    s.part(poly([(5.5, 13), (26.5, 13), (26, 24), (22, 28.5), (10, 28.5), (6, 24)]), MAIL, detail=mail)  # mail coif
    s.part(poly([(10.5, 15), (21.5, 15), (21, 24.5), (11, 24.5)]), SOCKET, edges=False)                   # open face
    dome = {(x, y) for (x, y) in ellipse(16, 13.5, 10, 10) if y <= 13}
    s.part(dome, W_STEEL, detail=combine(ribs, noise(1, 0.08)))                       # steel cap
    s.part(rect(5, 12, 26, 14), W_STEEL_D, detail=noise(1, 0.1))                      # brow band
    s.part(rect(15, 15, 16, 21), W_STEEL)                                             # nasal guard
    s.part(seg((16, 4.5), (16, 11), 1), VEIN, edges=False)                            # mana vein along the rib
    s.part(ellipse(16, 13, 1.7, 1.5), VEIN)                                           # brow crystal
    s.dot(15, 12, "#E8FFFF")
    goblin_ear_trophy(s, (1, 27), (5.5, 16), 4.6)                                          # ear trophy on the right
    s.part(curve([(26.5, 14), (28.5, 17), (28, 21.5)], lambda t: 2.2 * (1 - t) + 0.6), IVORY)  # fang on the left
    rivets(s, [(7, 13), (11, 13), (20, 13), (24, 13)])


def warrior_t1_chestplate(s):
    torso = poly([(8, 7), (24, 7), (25, 28.5), (7, 28.5)])
    s.part(torso, MAIL, detail=mail)                                                  # mail shirt
    s.part(poly([(9, 9), (23, 9), (23.5, 18.5), (20, 21.5), (12, 21.5), (8.5, 18.5)]), W_STEEL,
           detail=noise(1, 0.08))                                                     # breastplate
    mantle = (ellipse(16, 7.5, 12.5, 4.2) | ellipse(4.5, 10, 4.5, 5) | ellipse(27.5, 10, 4.5, 5)) \
        - ellipse(16, 5, 4.5, 2.8)
    mantle = {(x, y) for (x, y) in mantle if not (y >= 13 and (x * 7) % 3 == 0)}      # ragged pelt edge
    s.part(mantle, FUR, detail=tufts)                                                 # wolf pelt mantle
    for x0, side in ((2, 1), (30, -1)):                                               # fangs hanging from the pelts
        s.part(curve([(x0, 14), (x0 + side * 0.5, 17), (x0 + side * 1.5, 19.5)], lambda t: 2.2 * (1 - t) + 0.6),
               IVORY)
    s.part(curve([(16, 15), (13.5, 18), (12, 20.5)], 1), VEIN, edges=False)           # mana veins
    s.part(curve([(16, 15), (18.5, 18), (20, 20.5)], 1), VEIN, edges=False)
    s.part(ellipse(16, 13.5, 2.2, 2.4), VEIN)                                          # chest crystal
    s.dot(15, 12, "#E8FFFF")
    s.part(rect(8, 22, 24, 24), LEATHER, edges=False)                                 # belt
    s.part(rect(14, 22, 18, 24), W_STEEL_D)
    goblin_ear_trophy(s, (8, 31), (11, 24.5), 4.2)                                 # belt trophies
    s.part(curve([(21.5, 25), (22, 27.5), (21, 29.5)], lambda t: 2 * (1 - t) + 0.5), IVORY)
    rivets(s, [(10, 10), (22, 10), (10, 18), (22, 18)])


def warrior_t1_leggings(s):
    s.part(rect(7, 3, 25, 6), LEATHER, detail=noise(1, 0.12))                        # belt
    s.part(rect(14, 3, 18, 6), W_STEEL_D)
    left = poly([(7, 7), (16, 7), (15, 28.5), (8, 28.5)])
    right = poly([(16.5, 7), (25, 7), (24, 28.5), (17.5, 28.5)])
    s.part(left, MAIL, detail=mail)                                                   # mail chausses
    s.part(right, MAIL, detail=mail)
    s.part(poly([(7.5, 8), (15.5, 8), (15.2, 14), (8, 14)]), W_STEEL, detail=noise(1, 0.08))   # thigh plates
    s.part(poly([(17, 8), (24.5, 8), (24.2, 14), (17.6, 14)]), W_STEEL, detail=noise(1, 0.08))
    for cx in (11.5, 21):                                                             # knee cops
        s.part(ellipse(cx, 18.5, 3.4, 2.8), W_STEEL_D)
        s.dot(int(cx), 18, VEIN)
    s.part(seg((11.5, 9), (11.5, 13), 1), VEIN, edges=False)                          # mana veins
    s.part(seg((21, 9), (21, 13), 1), VEIN, edges=False)
    s.part(rect(8, 25, 15, 27), LEATHER, edges=False)                                 # leather wraps
    s.part(rect(17, 25, 24, 27), LEATHER, edges=False)
    rivets(s, [(9, 9), (14, 9), (18, 9), (23, 9)])


def warrior_boot(s, dx, dy):
    shape = poly([(4 + dx, 10 + dy), (12 + dx, 10 + dy), (12 + dx, 20 + dy), (16 + dx, 22 + dy), (16 + dx, 27 + dy),
                  (3.5 + dx, 27 + dy)])
    s.part(shape, LEATHER, detail=noise(1, 0.12))                                     # leather boot
    cuff = {(x, y) for (x, y) in rect(2 + dx, 7 + dy, 13 + dx, 11 + dy) if not (y == 11 + dy and x % 3 == 0)}
    s.part(cuff, FUR, detail=tufts)                                                   # pelt cuff
    s.part(poly([(11 + dx, 21 + dy), (16 + dx, 23 + dy), (16 + dx, 26 + dy), (11 + dx, 26 + dy)]), W_STEEL)  # toe cap
    s.part(rect(5 + dx, 13 + dy, 9 + dx, 19 + dy), W_STEEL, detail=noise(1, 0.08))   # shin plate
    s.part(seg((7 + dx, 14 + dy), (7 + dx, 18 + dy), 1), VEIN, edges=False)          # mana vein
    s.part(rect(3 + dx, 26 + dy, 16 + dx, 27 + dy), "#26222C", edges=False)          # sole


def warrior_t1_boots(s):
    warrior_boot(s, 13, -3)
    warrior_boot(s, 0, 2)


def warrior_t1_greatsword(s):
    base, tip = (11, 21), (26, 6)

    def bevel(x, y, i, rng):                                                          # lit edge, shaded edge
        _, d = along(base, tip, x, y)
        return i + 2 if d < -1.3 else i - 1 if d > 1.3 else i
    s.part(seg(base, tip, 5, 4.2), W_STEEL, detail=bevel)                             # broad blade
    s.part(seg(tip, (29.8, 2.2), 4.2, 0.4), W_STEEL, detail=bevel)                    # point
    s.part(seg((13, 19), (26.5, 5.5), 1), VEIN, edges=False)                          # mana vein along the fuller
    s.dot(20, 12, "#E8FFFF")
    s.part(seg((3.5, 28.5), (9.5, 22.5), 2.6), BANDAGE, detail=bands((3.5, 28.5), (9.5, 22.5), 1))  # bandaged grip
    for end in ((4.5, 15.5), (17, 28)):                                               # great goblin fang guard
        s.part(curve([(10, 22), ((10 + end[0]) / 2 - 1.5, (22 + end[1]) / 2 - 1.5), end],
                     lambda t: 3.2 * (1 - t) + 0.8), IVORY, detail=noise(1, 0.1))
    s.part(ellipse(10, 22, 2.3, 2.3), W_STEEL_D)                                      # guard block
    s.dot(9, 21, LEATHER)
    s.dot(11, 23, LEATHER)
    s.part(poly([(2.5, 26.5), (5, 29), (2.5, 31.5), (0, 29)]), VEIN)                  # pommel crystal
    s.dot(2, 28, "#E8FFFF")


# Assassin set of floors 1-5, "Cave Shadow" (fase 27): tight dark leather, a hood with a cloth mask, straps with
# knives, dyed goblin cloth, fangs and faint violet-cyan mana veins (tools/generate_assassin_gear.py).
A_HIDE, A_HIDE_D, A_CLOTH, A_CLOTH_D, A_MASK = "#4C4358", "#2F2836", "#5C4A7A", "#3B2F52", "#24202A"
A_STEEL, A_VIOLET = "#646B78", "#8E7BF2"


def weave(x, y, i, rng):
    k = i + (1 if (x + 2 * y) % 5 == 0 else 0)
    return k - 1 if (x * 7 + y * 3) % 13 == 0 else k


def a_knife(s, x, y):
    """A knife handle sticking out of a strap: steel pommel and wrapped grip."""
    s.part(rect(x, y, x + 1, y + 3), LEATHER, detail=bands((x, y), (x, y + 4), 1), edges=False)
    s.part(rect(x, y - 1, x + 1, y - 1), STEEL, edges=False)


def assassin_t1_helmet(s):
    s.part(poly([(16, 2), (25, 8), (27, 18), (26, 28.5), (6, 28.5), (5, 18), (7, 8)]), A_CLOTH_D, detail=weave)  # hood
    s.part(ellipse(16, 17.5, 6.5, 7), SOCKET, edges=False)                           # shadowed face
    s.part(poly([(9.5, 19), (22.5, 19), (21.5, 25.5), (10.5, 25.5)]), A_MASK, detail=noise(1, 0.1))  # mask
    s.dot(13, 16, "#C9B8FF")                                                         # eye glints
    s.dot(19, 16, "#C9B8FF")
    s.part(curve([(7, 11), (16, 8.5), (25, 11)], 1), A_VIOLET, edges=False)          # vein along the brim
    s.part(curve([(23, 20), (23.5, 23), (22.5, 26)], lambda t: 1.8 * (1 - t) + 0.5), IVORY)  # fang on the mask


def assassin_t1_chestplate(s):
    s.part(poly([(8, 7), (24, 7), (24.5, 28.5), (7.5, 28.5)]), A_HIDE, detail=noise(1, 0.12))   # jerkin
    s.part(ellipse(4.5, 10, 4, 4.5) | ellipse(27.5, 10, 4, 4.5), A_HIDE_D)          # shoulder pads
    s.part(ellipse(16, 7.5, 9.5, 3.4) - ellipse(16, 5.5, 4, 2.4), A_CLOTH, detail=weave)  # scarf
    s.part(seg((7.5, 24), (24, 10), 2.6), WOOD_D, detail=noise(1, 0.1))              # bandolier
    for x, y in ((11, 18), (15, 14), (19, 11)):
        a_knife(s, x, y)
    s.part(seg((16, 12), (16, 22), 1), A_VIOLET, edges=False)                        # vein down the jerkin
    s.part(ellipse(16, 9.5, 1.6, 1.6), A_VIOLET)                                     # scarf clasp
    s.dot(15, 9, "#E8FFFF")
    s.part(rect(8, 24, 24, 26), A_HIDE_D, edges=False)                               # belt
    s.part(rect(15, 24, 17, 26), IRON)
    s.part(curve([(10, 26.5), (10.5, 29), (9.5, 31)], lambda t: 1.8 * (1 - t) + 0.5), IVORY)  # belt fang


def assassin_t1_leggings(s):
    s.part(rect(7, 3, 25, 5), A_HIDE_D, edges=False)                                # belt
    s.part(poly([(7, 6), (16, 6), (15, 28.5), (8.5, 28.5)]), A_HIDE, detail=noise(1, 0.12))
    s.part(poly([(16.5, 6), (25, 6), (23.5, 28.5), (17.5, 28.5)]), A_HIDE, detail=noise(1, 0.12))
    s.part(poly([(13, 6), (19.5, 6), (18.5, 14), (14, 14)]), A_CLOTH, detail=weave)  # cloth flap
    s.part(rect(7, 12, 15, 13), A_HIDE_D, edges=False)                              # thigh straps
    s.part(rect(17, 12, 24, 13), A_HIDE_D, edges=False)
    a_knife(s, 8, 9)
    for cx in (11.5, 20.5):                                                          # knee pads with veins
        s.part(ellipse(cx, 19, 2.8, 2.4), A_HIDE_D)
        s.dot(int(cx), 19, A_VIOLET)


def assassin_boot(s, dx, dy):
    shape = poly([(4 + dx, 9 + dy), (12 + dx, 9 + dy), (12 + dx, 20 + dy), (16 + dx, 22 + dy), (16 + dx, 27 + dy),
                  (3.5 + dx, 27 + dy)])
    s.part(shape, A_CLOTH_D, detail=bands((4 + dx, 9 + dy), (4 + dx, 27 + dy), 2, -1))   # wrapped boot
    s.part(rect(3 + dx, 15 + dy, 12 + dx, 16 + dy), A_HIDE_D, edges=False)           # ankle strap
    s.part(poly([(11 + dx, 21 + dy), (16 + dx, 23 + dy), (16 + dx, 26 + dy), (11 + dx, 26 + dy)]), A_HIDE)  # toe
    s.part(seg((6 + dx, 10 + dy), (6 + dx, 14 + dy), 1), A_VIOLET, edges=False)      # vein
    s.part(rect(3 + dx, 26 + dy, 16 + dx, 27 + dy), "#1C1820", edges=False)          # sole


def assassin_t1_boots(s):
    assassin_boot(s, 13, -3)
    assassin_boot(s, 0, 2)


def assassin_t1_twin_blades(s):
    a, b = (12.5, 19.5), (19.5, 12.5)                                                # grip (diagonal)

    def edge(p0, p1):
        def f(x, y, i, rng):
            _, d = along(p0, p1, x, y)
            return i + 2 if d < -0.8 else i - 1 if d > 0.8 else i
        return f
    s.part(curve([(20.5, 11.5), (24, 9), (27.5, 5.5), (30.5, 1)], lambda t: 4.4 * (1 - t) + 0.8), "#7A8291",
           detail=edge((20.5, 11.5), (30.5, 1)))                                     # upper curved blade
    s.part(curve([(11.5, 20.5), (8, 23), (4.5, 26.5), (1.5, 31)], lambda t: 4.4 * (1 - t) + 0.8), "#7A8291",
           detail=edge((11.5, 20.5), (1.5, 31)))                                     # lower curved blade
    s.part(seg((21.5, 11), (26.5, 6), 1), A_VIOLET, edges=False)                     # spine veins
    s.part(seg((10.5, 21), (5.5, 26), 1), A_VIOLET, edges=False)
    s.part(seg(a, b, 2.8), LEATHER, detail=bands(a, b, 1))                           # leather grip
    for c in ((20, 12), (12, 20)):                                                   # fang guards
        s.part(seg((c[0] - 3, c[1] - 3), (c[0] + 3, c[1] + 3), 1.6), IVORY, detail=noise(1, 0.1))
    s.part(ellipse(16, 16, 1.8, 1.8), A_VIOLET)                                      # grip gem
    s.dot(15, 15, "#E8FFFF")


# Ranger set of floors 1-5, "Thicket Stalker" (fase 28): moss-green and brown leather, a short hooded cape, a quiver
# on the back, an archer's bracer, feathers, wolf fangs and green-cyan mana veins (tools/generate_ranger_gear.py).
R_MOSS, R_MOSS_D, R_HIDE, R_HIDE_D = "#4F6B3A", "#34472A", "#6B4F35", "#4A3624"
R_FEATHER, R_GREEN = "#D8D2BC", "#5FE39A"


def r_feather(s, x0, y0, x1, y1, col=R_FEATHER):
    s.part(seg((x0, y0), (x1, y1), 1.6), col, detail=noise(1, 0.2))
    s.dot(int(x1), int(y1), "#3A3A30")                                               # dark tip


def ranger_t1_helmet(s):
    s.part(poly([(16, 2), (25, 8), (27.5, 19), (29, 29), (3, 29), (4.5, 19), (7, 8)]), R_MOSS_D, detail=weave)  # hood
    s.part(ellipse(16, 17.5, 6.5, 7), SOCKET, edges=False)                           # shadowed face
    s.dot(13, 17, "#B8FFD8")                                                         # eye glints
    s.dot(19, 17, "#B8FFD8")
    s.part(poly([(4, 24), (28, 24), (29, 29), (3, 29)]), R_MOSS, detail=weave)       # short cape over the shoulders
    s.part(curve([(7, 11), (16, 8.5), (25, 11)], 1), R_GREEN, edges=False)           # vein along the brim
    r_feather(s, 23, 9, 28, 2)                                                       # feather tucked in the hood
    s.part(curve([(9, 24.5), (9.5, 27), (8.5, 29.5)], lambda t: 1.8 * (1 - t) + 0.5), IVORY)  # wolf fang


def ranger_t1_chestplate(s):
    s.part(seg((24, 3), (27, 13), 3.4), R_HIDE_D, detail=noise(1, 0.1))              # quiver behind the shoulder
    for x, y, col in ((23, 2, R_FEATHER), (25.5, 1.5, R_FEATHER), (28, 3, R_MOSS)):
        r_feather(s, x + 0.5, y + 2.5, x, y, col)                                    # fletchings
    s.part(poly([(8, 7), (24, 7), (24.5, 28.5), (7.5, 28.5)]), R_MOSS, detail=noise(1, 0.12))   # jerkin
    s.part(ellipse(4.5, 10, 4, 4.5) | ellipse(27.5, 10, 4, 4.5), R_HIDE)            # leather shoulders
    s.part(ellipse(16, 7.5, 9.5, 3.4) - ellipse(16, 5.5, 4, 2.4), R_MOSS_D, detail=weave)  # hood drape
    s.part(seg((8, 10), (24.5, 25), 2.4), R_HIDE_D, detail=noise(1, 0.1))            # quiver strap
    s.part(seg((16, 12), (16, 22), 1), R_GREEN, edges=False)                         # vein down the jerkin
    s.part(ellipse(16, 9.5, 1.6, 1.6), R_GREEN)                                      # cape clasp
    s.dot(15, 9, "#E8FFFF")
    s.part(rect(8, 24, 24, 26), R_HIDE_D, edges=False)                               # belt
    s.part(rect(15, 24, 17, 26), BRASS)
    s.part(curve([(10, 26.5), (10.5, 29), (9.5, 31)], lambda t: 1.8 * (1 - t) + 0.5), IVORY)  # belt fang


def ranger_t1_leggings(s):
    s.part(rect(7, 3, 25, 5), R_HIDE_D, edges=False)                                # belt
    s.part(poly([(7, 6), (16, 6), (15, 28.5), (8.5, 28.5)]), R_HIDE, detail=noise(1, 0.12))
    s.part(poly([(16.5, 6), (25, 6), (23.5, 28.5), (17.5, 28.5)]), R_HIDE, detail=noise(1, 0.12))
    s.part(poly([(12.5, 6), (20, 6), (19, 15), (13.5, 15)]), R_MOSS, detail=weave)   # moss cloth flap
    s.part(rect(7, 12, 15, 13), R_HIDE_D, edges=False)                              # thigh straps
    s.part(rect(17, 12, 24, 13), R_HIDE_D, edges=False)
    for cx in (11.5, 20.5):                                                          # knee pads with veins
        s.part(ellipse(cx, 19, 2.8, 2.4), R_MOSS_D)
        s.dot(int(cx), 19, R_GREEN)


def ranger_boot(s, dx, dy):
    shape = poly([(4 + dx, 9 + dy), (12 + dx, 9 + dy), (12 + dx, 20 + dy), (16 + dx, 22 + dy), (16 + dx, 27 + dy),
                  (3.5 + dx, 27 + dy)])
    s.part(shape, R_HIDE, detail=noise(1, 0.12))                                     # soft leather boot
    s.part(rect(3 + dx, 9 + dy, 12 + dx, 11 + dy), R_MOSS_D, edges=False)            # folded moss cuff
    s.part(rect(3 + dx, 16 + dy, 12 + dx, 17 + dy), R_HIDE_D, edges=False)           # ankle strap
    s.part(seg((6 + dx, 12 + dy), (6 + dx, 15 + dy), 1), R_GREEN, edges=False)       # vein
    s.part(rect(3 + dx, 26 + dy, 16 + dx, 27 + dy), "#2A2018", edges=False)          # sole


def ranger_t1_boots(s):
    ranger_boot(s, 13, -3)
    ranger_boot(s, 0, 2)


def ranger_t1_longbow(s):
    # As the vanilla bow: the bow on the diagonal from bottom-left to top-right, belly to the top-left, string on
    # the other side.
    p0, p1, p2 = (3, 29), (2, 2), (29, 3)

    def at(t):
        return ((1 - t) ** 2 * p0[0] + 2 * (1 - t) * t * p1[0] + t * t * p2[0],
                (1 - t) ** 2 * p0[1] + 2 * (1 - t) * t * p1[1] + t * t * p2[1])
    limb = set()
    for k in range(100):
        t = k / 99
        x, y = at(t)
        w = 3.4 - 2.0 * abs(t - 0.5) * 2
        limb |= ellipse(x, y, w / 2, w / 2)
    s.part(limb, WOOD_D, detail=grain(p0, p2))
    s.part(seg((28, 4), (4, 28), 1), STRING, edges=False)                             # string
    for t0 in (0.18, 0.82):                                                          # green veins on the limbs
        a, b = at(t0 - 0.07), at(t0 + 0.07)
        s.part(seg(a, b, 1), R_GREEN, edges=False)
    grip = set()
    for k in range(20):
        x, y = at(0.43 + 0.14 * k / 19)
        grip |= ellipse(x, y, 2.2, 2.2)
    s.part(grip, R_MOSS, detail=bands(at(0.43), at(0.57), 1))                       # moss-wrapped grip
    gx, gy = at(0.5)
    s.part(ellipse(gx + 0.5, gy + 0.5, 1.2, 1.2), R_GREEN)                           # mana gem on the grip
    s.dot(int(gx), int(gy), "#E8FFFF")
    for t in (0.0, 1.0):                                                             # fang nocks at the tips
        x, y = at(t)
        s.part(ellipse(x, y, 1.6, 1.6), IVORY)
    r_feather(s, gx + 2, gy + 3, gx + 5, gy + 8)                                     # feather hanging from the grip

# Mage set of floors 1-5, "Cluster Sorcerer" (fase 29): a long night-blue and violet robe embroidered with cyan
# runes, a pointed hood, mana crystal pauldrons, a sash with vials and a twisted wooden staff with a floating mana
# crystal among its roots (tools/generate_mage_gear.py).
M_NIGHT, M_NIGHT_D, M_VIOLET, M_VIOLET_D = "#2B3470", "#1B2148", "#5C3D96", "#3E2868"
M_RUNE, M_CRYSTAL = "#6FE8F0", "#B06CF5"     # violet arcane crystal since 1.55.0 (it was "#8FD8FF")


def m_crystal(s, cx, cy, rx, ry):
    s.part(poly([(cx, cy - ry), (cx + rx, cy), (cx, cy + ry), (cx - rx, cy)]), M_CRYSTAL)
    s.dot(int(cx - 0.5), int(cy - ry / 2), "#F0FFFF")


def mage_t1_helmet(s):
    s.part(poly([(19, 1), (24, 9), (27, 20), (29, 29), (3, 29), (5, 20), (9, 10), (15, 5)]), M_NIGHT, detail=weave)
    s.part(ellipse(16, 19, 6.5, 7), SOCKET, edges=False)                             # shadowed face
    s.dot(13, 19, M_RUNE)                                                            # eye glints
    s.dot(19, 19, M_RUNE)
    s.part(curve([(6, 15), (16, 11), (26, 15)], 2), M_VIOLET, detail=noise(1, 0.1))  # violet brim
    for x in (9, 13, 19, 23):                                                        # runes on the brim
        s.dot(x, 13 if x in (13, 19) else 14, M_RUNE)
    s.part(poly([(4, 25), (28, 25), (29, 29), (3, 29)]), M_VIOLET_D, detail=weave)    # collar
    m_crystal(s, 19.5, 3, 1.6, 2.4)                                                  # crystal on the tip


def mage_t1_chestplate(s):
    s.part(poly([(8, 6), (24, 6), (26, 30), (6, 30)]), M_NIGHT, detail=noise(1, 0.12))     # long robe
    s.part(poly([(14, 6), (18, 6), (19, 30), (13, 30)]), M_VIOLET, detail=weave)            # violet front panel
    for y in range(10, 29, 4):                                                       # rune embroidery
        s.dot(16, y, M_RUNE)
    s.part(ellipse(16, 7, 6, 2.6) - ellipse(16, 5.5, 3, 1.8), M_VIOLET_D, detail=weave)     # collar
    for cx in (4.5, 27.5):                                                           # crystal pauldrons
        s.part(ellipse(cx, 9, 4, 3.6), M_NIGHT_D)
        m_crystal(s, cx, 8, 2, 3)
    s.part(rect(7, 17, 25, 19), M_VIOLET_D, edges=False)                             # sash
    s.part(rect(15, 17, 17, 19), BRASS)
    for x in (9, 22):                                                                # vials on the sash
        s.part(rect(x, 19, x + 2, 23), "#9FE6F5")
        s.dot(x, 19, BRASS)


def mage_t1_leggings(s):
    s.part(rect(7, 3, 25, 5), M_VIOLET_D, edges=False)                               # sash
    s.part(poly([(7, 6), (16, 6), (15, 29), (6, 29)]), M_NIGHT, detail=noise(1, 0.12))   # robe skirts
    s.part(poly([(16.5, 6), (25, 6), (26, 29), (17.5, 29)]), M_NIGHT, detail=noise(1, 0.12))
    s.part(poly([(13, 6), (19.5, 6), (19, 20), (13.5, 20)]), M_VIOLET, detail=weave)     # front flap
    for y in (9, 13, 17):
        s.dot(16, y, M_RUNE)
    s.part(rect(6, 27, 15, 28), M_RUNE, edges=False)                                 # rune hems
    s.part(rect(18, 27, 26, 28), M_RUNE, edges=False)


def mage_boot(s, dx, dy):
    shape = poly([(4 + dx, 9 + dy), (12 + dx, 9 + dy), (12 + dx, 20 + dy), (16 + dx, 22 + dy), (16 + dx, 27 + dy),
                  (3.5 + dx, 27 + dy)])
    s.part(shape, M_VIOLET_D, detail=noise(1, 0.12))                                 # soft cloth boot
    s.part(rect(3 + dx, 9 + dy, 12 + dx, 11 + dy), M_NIGHT, edges=False)             # night-blue cuff
    s.dot(7 + dx, 14 + dy, M_RUNE)                                                   # rune
    s.part(curve([(14 + dx, 22 + dy), (17 + dx, 21 + dy), (17.5 + dx, 19 + dy)], 1.4), M_VIOLET_D)  # curled toe
    s.part(rect(3 + dx, 26 + dy, 16 + dx, 27 + dy), "#1A1426", edges=False)          # sole


def mage_t1_boots(s):
    mage_boot(s, 13, -3)
    mage_boot(s, 0, 2)


def mage_t1_staff(s):
    # On the diagonal like a vanilla tool: the foot bottom-left, the crystal top-right.
    a, b = (4, 28), (22, 10)
    s.part(curve([a, (10, 23), (14, 19), (18, 13), b], 2.6), WOOD_D, detail=grain(a, b))   # twisted shaft
    s.part(curve([(8, 24), (12, 21.5)], 1), M_RUNE, edges=False)                     # rune band
    for tip in ((20, 5), (27, 12), (25, 4.5)):                                       # roots around the crystal
        s.part(curve([b, ((b[0] + tip[0]) / 2 + 1, (b[1] + tip[1]) / 2 + 1), tip], lambda t: 1.6 * (1 - t) + 0.6),
               WOOD)
    m_crystal(s, 24, 8, 2.6, 3.8)                                                    # floating mana crystal
    s.dot(21, 7, M_RUNE)
    s.dot(27, 9, M_RUNE)
    s.dot(24, 3, M_RUNE)


# Frost and fire mage sets of floors 1-5 (1.55.0): the arcane pieces with the palette of their school
# (tools/generate_mage_gear.py SCHOOLS), and a staff head of their own.
MAGE_SCHOOLS = {
    "frost": dict(M_NIGHT="#3E5F86", M_NIGHT_D="#273E5C", M_VIOLET="#DCE8F2", M_VIOLET_D="#9FB6CC",
                  M_CRYSTAL="#8FD8FF", BRASS="#B8C4D0"),
    "fire": dict(M_NIGHT="#5A1E1C", M_NIGHT_D="#3A1414", M_VIOLET="#2E2624", M_VIOLET_D="#1E1918",
                 M_CRYSTAL="#FF8A2A", BRASS="#C77A2E"),
}


def in_school(school, draw):
    """draw(s) with the mage palette of a school (module colours swapped for the call)."""
    def f(s):
        old = {k: globals()[k] for k in MAGE_SCHOOLS[school]}
        globals().update(MAGE_SCHOOLS[school])
        try:
            draw(s)
        finally:
            globals().update(old)
    return f


def mage_t1_frost_staff(s):
    # Frozen shaft, three ice spikes and a floating ice shard.
    a, b = (4, 28), (22, 10)
    s.part(curve([a, (10, 23), (14, 19), (18, 13), b], 2.6), "#5E6B7A", detail=grain(a, b))
    s.part(curve([(8, 24), (12, 21.5)], 1), "#BFF2FF", edges=False)
    for p in ((8, 23), (13, 18), (17, 14)):                                          # rime
        s.dot(*p, "#E8FAFF")
    for tip, w in (((19, 3), 2.4), ((29, 13), 2.4), ((28, 3), 2.0)):                  # ice spikes
        s.part(seg(b, tip, w, 0), "#A9DDF5")
    s.part(poly([(24, 3), (26.5, 8), (24, 13), (21.5, 8)]), "#8FD8FF")              # ice shard
    s.dot(23, 6, "#FFFFFF")


def mage_t1_fire_staff(s):
    # Charred shaft with embers, two charred horns and a floating live ember.
    a, b = (4, 28), (22, 10)
    s.part(curve([a, (10, 23), (14, 19), (18, 13), b], 2.6), "#3E2C28", detail=grain(a, b))
    s.part(curve([(8, 24), (12, 21.5)], 1), "#FF8A2A", edges=False)
    for p in ((10, 22), (14, 18), (18, 14)):                                         # ember cracks
        s.dot(*p, "#FF8A2A")
    for tip in ((19, 4), (28, 13)):                                                  # charred horns
        mid = ((b[0] + tip[0]) / 2 + (-2 if tip[0] < 22 else 2), (b[1] + tip[1]) / 2 + (0 if tip[0] < 22 else 1))
        s.part(curve([b, mid, tip], lambda t: 1.8 * (1 - t) + 0.8), "#3E2C28")
        s.dot(*tip, "#FFC24A")
    s.part(poly([(24, 1), (27, 5), (28, 9), (25, 12), (22, 11), (20.5, 8), (22, 5)]), "#FF8A2A")  # live ember
    s.part(ellipse(24.2, 8.6, 1.8, 2.3), "#FFD25A", edges=False)


def mana_forge(s):
    s.part(poly([(4, 28.5), (28, 28.5), (26, 17), (6, 17)]), STONE, detail=combine(noise(1, 0.2), rust(0.03)))
    s.part(rect(12, 21, 20, 26), "#2A1A12", edges=False)                              # fire mouth
    for p in [(13, 25), (15, 24), (17, 25), (19, 24), (14, 23), (18, 23)]:            # embers
        s.dot(*p, FLAME)
    s.dot(16, 25, "#FF8A2A")
    s.part(poly([(11, 13), (21, 13), (19, 2), (13, 2)]), PLATE_D, detail=noise(1, 0.1))  # hood
    s.part(ellipse(16, 15, 10, 4), PLATE, detail=noise(1, 0.1))                       # crucible
    s.part(ellipse(16, 14.5, 7, 2.2), VEIN, edges=False)                              # molten mana
    s.dot(13, 14, "#E8FFFF")
    s.dot(19, 15, "#E8FFFF")
    for p in [(7, 20), (8, 24), (24, 20), (23, 24)]:                                  # runes
        s.dot(*p, VEIN)
    rivets(s, [(14, 5), (18, 5), (14, 9), (18, 9)])



def mana_anvil(s):
    s.part(poly([(5, 29.5), (27, 29.5), (25.5, 24), (6.5, 24)]), STONE, detail=combine(noise(1, 0.2), rust(0.03)))
    for p in [(9, 27), (16, 27), (23, 27)]:                                           # runes on the stump
        s.dot(*p, VEIN)
    s.part(poly([(9, 23.5), (23, 23.5), (21, 20), (11, 20)]), PLATE_D, detail=noise(1, 0.1))   # foot
    s.part(rect(13, 15, 19, 20), PLATE_D)                                             # waist
    s.part(ellipse(16, 17.5, 1.3, 1.1), VEIN, edges=False)                            # mana core
    face = poly([(4, 10), (24, 10), (30.5, 11.5), (24, 14.5), (23, 15), (6, 15), (4, 13.5)])
    s.part(face, PLATE, detail=noise(1, 0.1))                                         # face and horn
    s.part(rect(5, 10, 23, 10), "#C3CAD1", edges=False)                               # polished top edge
    s.part(seg((6, 13), (22, 13), 1), VEIN, edges=False)                              # mana vein
    s.part(seg((11, 2), (17, 8), 1.4), WOOD, detail=noise(1, 0.1))                    # floating hammer: haft
    s.part(poly([(16, 6), (21, 1.5), (24, 4.5), (19, 9)]), PLATE, detail=noise(1, 0.1))   # head
    s.dot(20, 5, VEIN)
    s.dot(9, 9, "#E8FFFF")
    s.dot(26, 8, "#E8FFFF")
    rivets(s, [(7, 12), (21, 12)])


ITEMS = OrderedDict([
    ("goblin_ear", (goblin_ear, "generated", "Oreja de goblin", "Goblin Ear",
                    "Prueba de que un goblin no volverá a escuchar.", "Proof that a goblin will listen no more.")),
    ("great_goblin_fang", (great_goblin_fang, "generated", "Colmillo de gran goblin", "Great Goblin Fang",
                           "Marfil amarillento, arrancado de una mandíbula enorme.", "Yellowed ivory torn from a huge jaw.")),
    ("wolf_fang", (wolf_fang, "generated", "Colmillo de lobo", "Wolf Fang",
                   "Arrancado del lobo gris de un jinete goblin.",
                   "Torn from a goblin rider's grey wolf.")),
    ("chitine_silk", (chitine_silk, "generated", "Seda de chitine", "Chitine Silk",
                      "Fina como un cabello. Quien la sintió en el tobillo ya no llegó a correr.",
                      "Thin as a hair. Whoever felt it around an ankle never got to run.")),
    ("skull_trophy", (skull_trophy, "handheld", "Trofeo de calaveras", "Skull Trophy",
                      "El Berserker colgaba aquí a sus rivales.", "The Berserker hung its rivals here.")),
    ("rusty_dagger", (rusty_dagger, "handheld", "Daga oxidada", "Rusty Dagger",
                      "El óxido no le quitó las ganas de cortar.", "The rust never dulled its will to cut.")),
    ("broken_bow", (broken_bow, "handheld", "Arco roto", "Broken Bow",
                    "Se partió en su último disparo.", "It snapped on its last shot.")),
    ("goblin_crossbow", (goblin_crossbow, "handheld", "Ballesta goblin", "Goblin Crossbow",
                         "Sus runas verdes aún guían el virote.", "Its green runes still guide the bolt.")),
    ("eternal_ember", (eternal_ember, "generated", "Brasa eterna", "Eternal Ember",
                       "Arde sin consumirse. El piromante sacaba de ella sus llamas.",
                       "It burns without wasting away. The pyromancer drew its flames from it.")),
    ("goblin_spear", (goblin_spear, "handheld", "Lanza goblin", "Goblin Spear",
                      "Sus banderolas rojas anunciaban al jinete antes que el aullido.",
                      "Its red streamers heralded the rider before the howl did.")),
    ("chipped_pickaxe", (chipped_pickaxe, "handheld", "Pico mellado", "Chipped Pickaxe",
                         "Picó demasiado cristal de maná.", "It mined too much mana crystal.")),
    ("shaman_gem", (shaman_gem, "generated", "Gema del chamán", "Shaman Gem",
                    "Aún late con la magia del chamán.", "It still throbs with the shaman's magic.")),
    ("goblin_club", (goblin_club, "handheld", "Garrote goblin", "Goblin Club",
                     "Madera, clavos y mala intención.", "Wood, nails and ill intent.")),
    ("miner_lamp", (miner_lamp, "generated", "Lámpara de minero", "Miner Lamp",
                    "Su llama no se apaga ni bajo tierra.", "Its flame never dies, even underground.")),
    ("drill_bit", (drill_bit, "generated", "Broca de taladro", "Drill Bit",
                   "Arrancada del taladro de un gran minero.", "Torn from a great miner's drill.")),
    ("berserker_axe", (berserker_axe, "handheld", "Hacha del Berserker", "Berserker Axe",
                       "Pesa como una condena.", "Heavy as a sentence.")),
    ("devourer_staff", (devourer_staff, "handheld", "Bastón del devorador", "Devourer's Staff",
                        "Cada calavera atada fue un chamán que se atrevió a desafiarlo.",
                        "Every skull tied to it was a shaman who dared to challenge it.")),
    ("corrupted_mana_heart", (corrupted_mana_heart, "generated", "Corazón de maná corrupto", "Corrupted Mana Heart",
                              "Aún late con el núcleo que devoró. Los herreros lo piden para templar el equipo.",
                              "It still beats with the core it devoured. Blacksmiths ask for it to temper gear.")),
    ("goblin_coin", (goblin_coin, "generated", "Moneda goblin", "Goblin Coin",
                     "Acuñada a golpes por los goblins. En el gremio vale algo.",
                     "Hammered out by goblins. Worth something at the guild.")),
    ("stolen_ring", (stolen_ring, "generated", "Anillo robado", "Stolen Ring",
                     "Alguien lo echará de menos.", "Someone is missing it.")),
    ("dented_chalice", (dented_chalice, "generated", "Cáliz abollado", "Dented Chalice",
                        "Abollado, pero de plata buena.", "Dented, but good silver.")),
    ("rough_gem", (rough_gem, "generated", "Gema en bruto", "Rough Gem",
                   "Una piedra sin tallar que guarda luz.", "An uncut stone that holds light.")),
    ("golden_goblin_idol", (golden_goblin_idol, "generated", "Ídolo goblin de oro", "Golden Goblin Idol",
                            "El tesoro más preciado de una tribu goblin.", "The most prized treasure of a goblin tribe.")),
    ("tank_t1_helmet", (tank_t1_helmet, "generated", "Yelmo del Baluarte Goblin", "Goblin Bulwark Helm",
                        "Colmillos de gran goblin templados en maná.", "Great goblin fangs tempered in mana.")),
    ("tank_t1_chestplate", (tank_t1_chestplate, "generated", "Coraza del Baluarte Goblin", "Goblin Bulwark Cuirass",
                            "El núcleo del pecho late y cierra las heridas.",
                            "The core on the chest throbs and closes the wounds.")),
    ("tank_t1_leggings", (tank_t1_leggings, "generated", "Grebas del Baluarte Goblin", "Goblin Bulwark Greaves",
                          "Placas remachadas sobre cuero de lobo.", "Riveted plates over wolf leather.")),
    ("tank_t1_boots", (tank_t1_boots, "generated", "Botas del Baluarte Goblin", "Goblin Bulwark Boots",
                       "No retroceden aunque empujen cinco goblins.", "They do not budge, even with five goblins pushing.")),
    # GeckoLib weapons (model parent None), as the greatsword below: the item models come from
    # tools/generate_tank_weapons.py.
    ("tank_t1_hammer", (tank_t1_hammer, None, "Martillo del Baluarte Goblin", "Goblin Bulwark Hammer",
                        "No está hecho para matar, sino para que te miren a ti.",
                        "Not made to kill, but to make them look at you.")),
    ("tank_t1_shield", (tank_t1_shield, None, "Escudo del Baluarte Goblin", "Goblin Bulwark Shield",
                        "Un golpe contra el borde y toda la tribu se vuelve hacia ti.",
                        "One blow on the rim and the whole tribe turns to you.")),
    ("warrior_t1_helmet", (warrior_t1_helmet, "generated", "Yelmo del Cazador de goblins", "Goblin Hunter Helm",
                           "Acero claro y una oreja de trofeo por cada campamento.",
                           "Bright steel and one trophy ear for every camp.")),
    ("warrior_t1_chestplate", (warrior_t1_chestplate, "generated", "Coraza del Cazador de goblins",
                               "Goblin Hunter Cuirass", "Malla bajo placas y una piel de lobo al hombro.",
                               "Mail under plates and a wolf pelt on the shoulder.")),
    ("warrior_t1_leggings", (warrior_t1_leggings, "generated", "Grebas del Cazador de goblins", "Goblin Hunter Greaves",
                             "Ligeras para cargar, firmes para aguantar.",
                             "Light enough to charge, firm enough to stand.")),
    ("warrior_t1_boots", (warrior_t1_boots, "generated", "Botas del Cazador de goblins", "Goblin Hunter Boots",
                          "Han pisado el rastro de cada jinete de lobo.",
                          "They have walked the trail of every wolf rider.")),
    # GeckoLib weapon (model parent None): textures/item/<id>.png is the GeckoLib texture, so the icon goes to
    # textures/item/<id>_icon.png; both item models (builtin/entity and <id>_icon) come from
    # tools/generate_warrior_gear.py, so no item model is written here.
    ("warrior_t1_greatsword", (warrior_t1_greatsword, None, "Espadón del Cazador de goblins",
                               "Goblin Hunter Greatsword",
                               "Forjado con el hacha del Berserker. Un tajo, tres goblins.",
                               "Forged from the Berserker's axe. One swing, three goblins.")),
    ("assassin_t1_helmet", (assassin_t1_helmet, "generated", "Capucha de la Sombra de la cueva", "Cave Shadow Hood",
                            "Solo se le ven los ojos, y casi nunca.", "Only the eyes show, and hardly ever.")),
    ("assassin_t1_chestplate", (assassin_t1_chestplate, "generated", "Jubón de la Sombra de la cueva",
                                "Cave Shadow Jerkin", "Cuero ajustado y un cuchillo para cada goblin.",
                                "Tight leather and a knife for every goblin.")),
    ("assassin_t1_leggings", (assassin_t1_leggings, "generated", "Calzas de la Sombra de la cueva",
                              "Cave Shadow Leggings", "No crujen, no tintinean, no avisan.",
                              "They do not creak, clink or warn.")),
    ("assassin_t1_boots", (assassin_t1_boots, "generated", "Botas de la Sombra de la cueva", "Cave Shadow Boots",
                           "Envueltas en tela para no dejar eco en la roca.",
                           "Wrapped in cloth to leave no echo on the rock.")),
    ("assassin_t1_twin_blades", (assassin_t1_twin_blades, None, "Dagas gemelas de la Sombra de la cueva",
                                 "Cave Shadow Twin Blades",
                                 "Dos hojas, una empuñadura y ningún momento de calma.",
                                 "Two blades, one grip and no moment of rest.")),
    ("ranger_t1_helmet", (ranger_t1_helmet, "generated", "Capucha del Acechador de la espesura",
                          "Thicket Stalker Hood", "Bajo el musgo, nadie ve de dónde vino la flecha.",
                          "Under the moss, no one sees where the arrow came from.")),
    ("ranger_t1_chestplate", (ranger_t1_chestplate, "generated", "Jubón del Acechador de la espesura",
                              "Thicket Stalker Jerkin", "Un carcaj a la espalda y un goblin menos en cada aliento.",
                              "A quiver on the back and one goblin fewer with every breath.")),
    ("ranger_t1_leggings", (ranger_t1_leggings, "generated", "Calzas del Acechador de la espesura",
                            "Thicket Stalker Leggings", "Hechas para esperar quieto entre helechos.",
                            "Made for waiting still among the ferns.")),
    ("ranger_t1_boots", (ranger_t1_boots, "generated", "Botas del Acechador de la espesura", "Thicket Stalker Boots",
                         "Pisan hojas secas sin que crujan.", "They tread dry leaves without a crackle.")),
    ("ranger_t1_longbow", (ranger_t1_longbow, None, "Arco largo del Acechador de la espesura",
                           "Thicket Stalker Longbow",
                           "Tejo, cuerda de tendón y colmillos de lobo en las puntas.",
                           "Yew, sinew string and wolf fangs on the tips.")),
    ("mage_t1_helmet", (mage_t1_helmet, "generated", "Capucha del Hechicero del cúmulo", "Cluster Sorcerer Hood",
                        "Su cristal oye el maná antes que su dueño.", "Its crystal hears the mana before its wearer does.")),
    ("mage_t1_chestplate", (mage_t1_chestplate, "generated", "Túnica del Hechicero del cúmulo",
                            "Cluster Sorcerer Robe", "Cada runa bordada guarda un estallido.",
                            "Every embroidered rune holds a burst.")),
    ("mage_t1_leggings", (mage_t1_leggings, "generated", "Faldones del Hechicero del cúmulo",
                          "Cluster Sorcerer Skirts", "Ligeros como el polvo de maná que levantan.",
                          "As light as the mana dust they stir.")),
    ("mage_t1_boots", (mage_t1_boots, "generated", "Botas del Hechicero del cúmulo", "Cluster Sorcerer Boots",
                       "Para quien no piensa quedarse cerca del goblin.",
                       "For those who do not mean to stay near the goblin.")),
    ("mage_t1_staff", (mage_t1_staff, None, "Bastón del Hechicero del cúmulo", "Cluster Sorcerer Staff",
                       "Raíces de la cueva abrazan un cristal que nunca toca la madera.",
                       "Cave roots cradle a crystal that never touches the wood.")),
    ("mage_t1_frost_helmet", (in_school("frost", mage_t1_helmet), "generated", "Capucha del Hechicero de escarcha",
                              "Rime Sorcerer Hood", "La escarcha del borde nunca se derrite del todo.",
                              "The rime on its brim never quite melts.")),
    ("mage_t1_frost_chestplate", (in_school("frost", mage_t1_chestplate), "generated",
                                  "Túnica del Hechicero de escarcha", "Rime Sorcerer Robe",
                                  "Tejida en la parte más fría de la cueva.", "Woven in the coldest reach of the cave.")),
    ("mage_t1_frost_leggings", (in_school("frost", mage_t1_leggings), "generated",
                                "Faldones del Hechicero de escarcha", "Rime Sorcerer Skirts",
                                "Crujen como nieve recién pisada.", "They crunch like fresh snow underfoot.")),
    ("mage_t1_frost_boots", (in_school("frost", mage_t1_boots), "generated", "Botas del Hechicero de escarcha",
                             "Rime Sorcerer Boots", "Dejan huellas de escarcha en la piedra.",
                             "They leave frosty prints on the stone.")),
    ("mage_t1_frost_staff", (mage_t1_frost_staff, None, "Bastón del Hechicero de escarcha", "Rime Sorcerer Staff",
                             "El maná se hiela entre sus púas antes de salir disparado.",
                             "The mana freezes among its spikes before it flies.")),
    ("mage_t1_fire_helmet", (in_school("fire", mage_t1_helmet), "generated", "Capucha del Hechicero de brasas",
                             "Ember Sorcerer Hood", "Huele a humo y a goblin chamuscado.",
                             "It smells of smoke and singed goblin.")),
    ("mage_t1_fire_chestplate", (in_school("fire", mage_t1_chestplate), "generated",
                                 "Túnica del Hechicero de brasas", "Ember Sorcerer Robe",
                                 "Sus runas arden sin consumir la tela.", "Its runes burn without consuming the cloth.")),
    ("mage_t1_fire_leggings", (in_school("fire", mage_t1_leggings), "generated", "Faldones del Hechicero de brasas",
                               "Ember Sorcerer Skirts", "El bajo sigue echando chispas.",
                               "The hem still throws sparks.")),
    ("mage_t1_fire_boots", (in_school("fire", mage_t1_boots), "generated", "Botas del Hechicero de brasas",
                            "Ember Sorcerer Boots", "Calientes incluso en las galerías heladas.",
                            "Warm even in the frozen galleries.")),
    ("mage_t1_fire_staff", (mage_t1_fire_staff, None, "Bastón del Hechicero de brasas", "Ember Sorcerer Staff",
                            "Una brasa del pozo del piromante late entre sus cuernos.",
                            "An ember from the pyromancer's pit throbs between its horns.")),
    ("mana_forge", (mana_forge, "generated", "Forja de maná", "Mana Forge",
                    "Solo los herreros saben despertar su crisol.", "Only blacksmiths know how to wake its crucible.")),
    ("mana_anvil", (mana_anvil, "generated", "Yunque de maná", "Mana Anvil",
                    "Cada golpe de su martillo despierta un poco más el maná de la pieza.",
                    "Every blow of its hammer wakes a little more of the mana in the piece.")),
])
PRISMATIC_FRAMES = 8


# ------------------------------------------------------------------------------------------------- output
def png(path, rows):
    raw = b"".join(b"\x00" + bytes(ch for p in row for ch in p) for row in rows)
    chunk = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xFFFFFFFF)
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", len(rows[0]), len(rows), 8, 6, 0, 0, 0))
                + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def write_json(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, indent=2, ensure_ascii=False)
        f.write("\n")


def update_lang(path, entries):
    with open(path, encoding="utf-8") as f:
        data = json.load(f, object_pairs_hook=OrderedDict)
    data.update(entries)
    write_json(path, data)


def draw_item(item_id):
    s = Sprite(sum(map(ord, item_id)))
    ITEMS[item_id][0](s)
    if item_id not in ("shaman_gem", "miner_lamp", "rough_gem", "goblin_crossbow", "eternal_ember", "devourer_staff",
                       "corrupted_mana_heart"):
        s.outline()
    else:
        # outline under the halo: redo with the halo removed first
        halo = {(x, y): s.px[y][x] for y in range(N) for x in range(N) if s.px[y][x] and s.px[y][x][3] < 255}
        for (x, y) in halo:
            s.px[y][x] = None
        s.outline()
        for (x, y), v in halo.items():
            if s.px[y][x] is None:
                s.px[y][x] = v
    return s.rows()


def draw_core(size, grade, frame=0):
    base = grade[3]
    if base is None:  # Prismatic: the hue turns frame by frame
        base = "#%02X%02X%02X" % hsv(frame / PRISMATIC_FRAMES, 0.5, 1.0)
    s = Sprite(SIZES.index(size) * 100 + GRADES.index(grade))
    mana_core(s, size, grade, base)
    return s.rows()


def all_sprites():
    """(id, rows, animated?) of every sprite, for the generator and for previews."""
    out = []
    for size in SIZES:
        for grade in GRADES:
            gid = f"mana_core_{size}_{grade[0]}"
            if grade[3] is None:
                rows = []
                for f in range(PRISMATIC_FRAMES):
                    rows += draw_core(size, grade, f)
                out.append((gid, rows, True))
            else:
                out.append((gid, draw_core(size, grade), False))
    for item_id in ITEMS:
        out.append((item_id, draw_item(item_id), False))
    return out


def main():
    os.makedirs(f"{ROOT}/textures/item", exist_ok=True)
    es, en = OrderedDict(), OrderedDict()
    for sid, rows, animated in all_sprites():
        if sid in ITEMS and ITEMS[sid][1] is None:  # GeckoLib item: icon texture apart, model written elsewhere
            png(f"{ROOT}/textures/item/{sid}_icon.png", rows)
            continue
        png(f"{ROOT}/textures/item/{sid}.png", rows)
        mcmeta = f"{ROOT}/textures/item/{sid}.png.mcmeta"
        if animated:
            write_json(mcmeta, {"animation": {"frametime": 4, "interpolate": True}})
        elif os.path.exists(mcmeta):
            os.remove(mcmeta)
        parent = ITEMS[sid][1] if sid in ITEMS else "generated"
        write_json(f"{ROOT}/models/item/{sid}.json",
                   {"parent": f"minecraft:item/{parent}", "textures": {"layer0": f"dungeonmanager:item/{sid}"}})
    for size in SIZES:
        for gid, ges, gen, _, _ in GRADES:
            ses, sen = SIZE_NAMES[size]
            es[f"item.dungeonmanager.mana_core_{size}_{gid}"] = f"Núcleo de maná {ses} {ges}"
            en[f"item.dungeonmanager.mana_core_{size}_{gid}"] = f"{gen} {sen} Mana Core"
    for gid, ges, gen, _, _ in GRADES:
        es[f"mana_core_grade.dungeonmanager.{gid}"] = ges.capitalize()
        en[f"mana_core_grade.dungeonmanager.{gid}"] = gen
    es["item.dungeonmanager.mana_core.grade"] = "Grado: %s · pisos %s–%s"
    en["item.dungeonmanager.mana_core.grade"] = "Grade: %s · floors %s–%s"
    es["item.dungeonmanager.mana_core.lore"] = "Maná condensado que quedó al disolverse un monstruo de la dungeon."
    en["item.dungeonmanager.mana_core.lore"] = "Condensed mana left behind when a dungeon monster dissolved."
    for item_id, (_, _, name_es, name_en, lore_es, lore_en) in ITEMS.items():
        es[f"item.dungeonmanager.{item_id}"], en[f"item.dungeonmanager.{item_id}"] = name_es, name_en
        es[f"item.dungeonmanager.{item_id}.lore"], en[f"item.dungeonmanager.{item_id}.lore"] = lore_es, lore_en
    update_lang(f"{ROOT}/lang/es_es.json", es)
    update_lang(f"{ROOT}/lang/en_us.json", en)


if __name__ == "__main__":
    main()
