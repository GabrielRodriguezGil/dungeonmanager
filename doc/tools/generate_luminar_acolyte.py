# Generates the Luminar acolyte ("Acólito de la Luz", normal mob of the Luminar small dungeon) for GeckoLib:
#   geo/entity/luminar/luminar_acolyte.geo.json + textures/entity/luminar/luminar_acolyte(_glowmask).png
# Usage (from the project root):  python doc/tools/generate_luminar_acolyte.py
# White hooded robe with gold trims, shadowed (black) face, capelet, gold necklace with a cross, gold belt,
# open robe front showing the black under-robe, wide sleeves and a gold sceptre with a glowing budded cross.
# Bones: root, body, head, hood, right_arm, left_arm, right_leg, left_leg, staff.
import json, math, os, random, struct, zlib

GEO = "src/main/resources/assets/dungeonmanager/geo/entity/luminar/luminar_acolyte.geo.json"
TEX = "src/main/resources/assets/dungeonmanager/textures/entity/luminar/luminar_acolyte.png"
GLOW = "src/main/resources/assets/dungeonmanager/textures/entity/luminar/luminar_acolyte_glowmask.png"

rng = random.Random(7)


def h(c):
    return tuple(int(c[i:i + 2], 16) for i in (1, 3, 5)) + (255,)


def sh(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c[:3]) + (255,)


WHITE, WHITE_S, WHITE_D = h("#ECE6F0"), h("#D2CADB"), h("#A99FB8")
BLACK, BLACK_L = h("#141018"), h("#2A2232")
GOLD, GOLD_D, GOLD_L = h("#DDAA3C"), h("#9C7224"), h("#F2CF6A")
LIGHT, LIGHT_C = h("#FFD86A"), h("#FFF6D0")
VOID = h("#07050A")
CLEAR = (0, 0, 0, 0)


def n(c, a=0.05):
    return sh(c, rng.uniform(1 - a, 1 + a))


# ---------------------------------------------------------------- painters: (face, x, y, w, h) -> colour | (colour, glow)
def cloth(face, x, y, w, hh):
    if face == "down":
        return n(WHITE_D)
    if face == "up":
        return n(WHITE)
    c = WHITE_S if x % 3 == 2 else WHITE  # vertical folds
    if y == hh - 1:
        c = WHITE_D
    return n(c, 0.03)


def gold(face, x, y, w, hh):
    edge = x in (0, w - 1) or y in (0, hh - 1)
    return n(GOLD_D if edge and min(w, hh) > 2 else GOLD, 0.04)


def head(face, x, y, w, hh):  # face hidden in shadow
    return n(VOID if face == "north" else BLACK, 0.1)


def hood(face, x, y, w, hh):
    if face == "north":
        if 0 < x < w - 1 and y > 0:
            return CLEAR
        return n(WHITE)
    if face == "south" and x in (w // 2 - 1, w // 2):
        return n(GOLD)  # gold seam down the back of the hood
    return cloth(face, x, y, w, hh)


def hood_peak(face, x, y, w, hh):
    return cloth(face, x, y, w, hh)


def capelet(face, x, y, w, hh):
    if face in ("up", "down"):
        return cloth(face, x, y, w, hh)
    if y == hh - 1:
        return n(GOLD)
    if y == hh - 2:
        return n(GOLD_D)
    return cloth(face, x, y, w, hh)


def torso(face, x, y, w, hh):
    if face == "north" and x in (w // 2 - 1, w // 2):
        return n(GOLD_D if y % 3 == 0 else GOLD)  # gold placket
    return cloth(face, x, y, w, hh)


def belt(face, x, y, w, hh):
    if face == "north" and x in (w // 2 - 1, w // 2):
        return n(BLACK)  # dark buckle
    return n(GOLD_D if y == hh - 1 else GOLD, 0.04)


def skirt(face, x, y, w, hh):
    if face in ("up", "down"):
        return n(BLACK) if face == "down" else cloth(face, x, y, w, hh)
    if y >= hh - 2:  # gold hem
        return n(GOLD if y == hh - 2 else GOLD_D)
    if face == "north":
        mid = w // 2
        if abs(x - mid + 0.5) < 1.6:  # open front: black under-robe with a small gold cross
            if x in (mid - 1, mid) and 2 <= y <= 6 or y == 3 and abs(x - mid + 0.5) < 1.6:
                return n(GOLD)
            return n(BLACK_L if y % 4 == 0 else BLACK)
        if abs(x - mid + 0.5) < 2.6:
            return n(GOLD)  # gold edge of the front panels
    if face == "south" and x in (w // 2 - 1, w // 2):
        return n(GOLD_D)
    return cloth(face, x, y, w, hh)


def arm(face, x, y, w, hh):
    if y >= hh - 2:
        return n(BLACK)  # gloved hands below the sleeve
    return cloth(face, x, y, w, hh)


def sleeve(face, x, y, w, hh):
    if face in ("up", "down"):
        return n(BLACK) if face == "down" and 0 < x < w - 1 and 0 < y < hh - 1 else cloth(face, x, y, w, hh)
    if y >= hh - 2:
        return n(GOLD if y == hh - 2 else GOLD_D)
    return cloth(face, x, y, w, hh)


def leg(face, x, y, w, hh):
    return n(BLACK if y < hh - 2 else BLACK_L, 0.08)


def glow(face, x, y, w, hh):
    edge = x in (0, w - 1) or y in (0, hh - 1)
    c = LIGHT if edge and min(w, hh) > 1 else LIGHT_C
    return (n(c, 0.03), True)


def glow_core(face, x, y, w, hh):
    return (LIGHT_C, True)


# ---------------------------------------------------------------- geometry
def C(o, s, p, inf=None):
    return dict(o=o, s=s, p=p, inf=inf)


SX = -6  # staff axis (right hand, -x)
SZ = -3.5
bones = [
    ("root", None, [0, 0, 0], None, []),
    ("body", "root", [0, 24, 0], None, [
        C([-4, 12, -2], [8, 12, 4], torso),
        C([-4.5, 0, -2.5], [9, 12, 5], skirt, 0.25),          # long robe down to the floor
        C([-4, 12, -2], [8, 2, 4], belt, 0.55),               # gold belt
        C([-5, 20, -3], [10, 4, 6], capelet, 0.2),            # hood capelet over the shoulders
        C([-1.5, 20.4, -3.6], [3, 1, 1], gold),               # necklace front
        C([-0.5, 17, -3.5], [1, 4, 1], gold),                 # cross pendant
        C([-1.5, 18.5, -3.5], [3, 1, 1], gold),
    ]),
    ("head", "body", [0, 24, 0], None, [C([-4, 24, -4], [8, 8, 8], head)]),
    ("hood", "head", [0, 24, 0], None, [
        C([-4, 24, -4], [8, 8, 8], hood, 0.6),
        C([-2.5, 32, -2], [5, 1, 6], hood_peak, 0.3),         # slightly pointed top
        C([-3, 22, 3.5], [6, 4, 1], hood_peak, 0.2),          # hood fabric falling on the back
    ]),
    ("right_arm", "body", [-5, 22, 0], None, [
        C([-8, 12, -2], [4, 12, 4], arm),
        C([-8.5, 14, -2.5], [5, 6, 5], sleeve),               # wide sleeve
    ]),
    ("left_arm", "body", [5, 22, 0], None, [
        C([4, 12, -2], [4, 12, 4], arm),
        C([3.5, 14, -2.5], [5, 6, 5], sleeve),
    ]),
    ("right_leg", "root", [-2, 12, 0], None, [C([-4, 0, -2], [4, 12, 4], leg)]),
    ("left_leg", "root", [2, 12, 0], None, [C([0, 0, -2], [4, 12, 4], leg)]),
    ("staff", "right_arm", [SX, 12, SZ], None, [
        C([SX - 0.5, 0, SZ - 0.5], [1, 33, 1], gold),             # shaft
        C([SX - 1, 0, SZ - 1], [2, 1, 2], gold),                  # ferrule
        C([SX - 1, 11, SZ - 1], [2, 1, 2], gold),                 # grip rings
        C([SX - 1, 14, SZ - 1], [2, 1, 2], gold),
        C([SX - 1, 32, SZ - 1], [2, 2, 2], gold),                 # collar under the cross
        C([SX - 0.5, 34, SZ - 0.5], [1, 9, 1], glow),             # cross: vertical
        C([SX - 3.5, 38, SZ - 0.5], [7, 1, 1], glow),             # cross: horizontal
        C([SX - 1, 43, SZ - 1], [2, 2, 2], glow),                 # budded tips
        C([SX - 5, 37.5, SZ - 1], [2, 2, 2], glow),
        C([SX + 3, 37.5, SZ - 1], [2, 2, 2], glow),
        C([SX - 1, 37.5, SZ - 1], [2, 2, 2], glow_core),          # bright centre
        C([SX - 2.5, 35.5, SZ - 0.5], [1, 1, 1], glow),           # small rays between the arms
        C([SX + 1.5, 35.5, SZ - 0.5], [1, 1, 1], glow),
        C([SX - 2.5, 40.5, SZ - 0.5], [1, 1, 1], glow),
        C([SX + 1.5, 40.5, SZ - 0.5], [1, 1, 1], glow),
    ]),
]


# ---------------------------------------------------------------- uv packing, painting, output
def faces(u, v, w, hh, d):
    return {"up": (u + d, v, w, d), "down": (u + d + w, v, w, d), "east": (u, v + d, d, hh),
            "north": (u + d, v + d, w, hh), "west": (u + d + w, v + d, d, hh), "south": (u + 2 * d + w, v + d, w, hh)}


def pack(cubes, size):
    x = y = row = 0
    for c in sorted(cubes, key=lambda c: -(math.ceil(c["s"][2]) + math.ceil(c["s"][1]))):
        w, hh, d = (math.ceil(v) for v in c["s"])
        fw, fh = 2 * (d + w), d + hh
        if x + fw > size:
            x, y, row = 0, y + row, 0
        if y + fh > size:
            raise RuntimeError("texture too small")
        c["uv"] = [x, y]
        x, row = x + fw, max(row, fh)


def png(path, px, size):
    raw = b"".join(b"\x00" + b"".join(bytes(px[y * size + x]) for x in range(size)) for y in range(size))
    ch = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xFFFFFFFF)
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n" + ch(b"IHDR", struct.pack(">IIBBBBB", size, size, 8, 6, 0, 0, 0))
                + ch(b"IDAT", zlib.compress(raw, 9)) + ch(b"IEND", b""))


def main():
    size = 128
    cubes = [c for b in bones for c in b[4]]
    pack(cubes, size)
    tex, glw = [CLEAR] * size * size, [CLEAR] * size * size
    for c in cubes:
        w, hh, d = (math.ceil(v) for v in c["s"])
        for face, (x0, y0, fw, fh) in faces(*c["uv"], w, hh, d).items():
            for x in range(fw):
                for y in range(fh):
                    r = c["p"](face, x, y, fw, fh)
                    col, lit = r if isinstance(r, tuple) and len(r) == 2 else (r, False)
                    tex[(y0 + y) * size + x0 + x] = col
                    if lit:
                        glw[(y0 + y) * size + x0 + x] = col
    out = []
    for name, parent, pivot, rot, cs in bones:
        b = {"name": name}
        if parent:
            b["parent"] = parent
        b["pivot"] = pivot
        if rot:
            b["rotation"] = rot
        if cs:
            b["cubes"] = []
            for c in cs:
                jc = {"origin": c["o"], "size": c["s"], "uv": c["uv"]}
                if c["inf"]:
                    jc["inflate"] = c["inf"]
                b["cubes"].append(jc)
        out.append(b)
    geo = {"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": "geometry.luminar_acolyte", "texture_width": size, "texture_height": size,
                        "visible_bounds_width": 3, "visible_bounds_height": 4, "visible_bounds_offset": [0, 1.5, 0]},
        "bones": out}]}
    os.makedirs(os.path.dirname(GEO), exist_ok=True)
    os.makedirs(os.path.dirname(TEX), exist_ok=True)
    with open(GEO, "w", encoding="utf-8") as f:
        json.dump(geo, f, indent="\t")
    png(TEX, tex, size)
    png(GLOW, glw, size)
    print(f"luminar_acolyte: {len(out)} bones, {len(cubes)} cubes, texture {size}x{size}")


if __name__ == "__main__":
    main()
