# Generates the goblin pyromancer (fase 21b) for GeckoLib:
#   geo/entity/goblin_pyromancer.geo.json + textures/entity/goblin_pyromancer(_glowmask).png
# Usage (from the project root):  python tools/generate_goblin_pyromancer.py
# Reference: goblin_pyromancer.webp (reference image in the Obsidian vault, Adjuntos/). Pointed brown hood, glowing red eyes, a ragged grey tunic with a
# golden cord at the waist, bare green arms and a living flame in each hand (no staff). Same proportions as the other
# goblins. Bones: root, body, head, nose, hood, hood_tip, left_ear, right_ear, right_arm, left_arm, right_flame,
# left_flame, right_leg, left_leg. The flames are counter-rotated in the animations so they always burn upwards.
# Also the fireball (geo/entity/pyromancer_fireball.geo.json + texture): a white-hot core inside a broken shell of fire;
# its animation spins it and makes it pulse.
import json, math, os, random, struct, zlib

ROOT = "src/main/resources/assets/dungeonmanager"
GEO = f"{ROOT}/geo/entity/goblin_pyromancer.geo.json"
TEX = f"{ROOT}/textures/entity/goblin_pyromancer.png"
GLOW = f"{ROOT}/textures/entity/goblin_pyromancer_glowmask.png"
FIREBALL_GEO = f"{ROOT}/geo/entity/pyromancer_fireball.geo.json"
FIREBALL_TEX = f"{ROOT}/textures/entity/pyromancer_fireball.png"

rng = random.Random(2121)


def h(c):
    return tuple(int(c[i:i + 2], 16) for i in (1, 3, 5)) + (255,)


def sh(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c[:3]) + (255,)


def n(c, a=0.05):
    return sh(c, rng.uniform(1 - a, 1 + a))


CLEAR = (0, 0, 0, 0)
SKIN, SKIN_D, SKIN_DD, SKIN_L = h("#6FB043"), h("#548A31"), h("#3C6522"), h("#8CC85A")
EAR_IN = h("#C08A5E")
EYE, EYE_C = h("#FF2A1A"), h("#FFB0A0")
MOUTH, TOOTH = h("#2A1A12"), h("#E8E0C8")
HOOD, HOOD_D, HOOD_L = h("#7A4E2C"), h("#55351E"), h("#94613A")
TUNIC, TUNIC_D, TUNIC_L = h("#77736C"), h("#55524D"), h("#8E8A82")
CORD, CORD_D = h("#D9A93A"), h("#9C7424")
FOOT = h("#4E8A30")
FLAME_O, FLAME_R, FLAME_Y, FLAME_W = h("#FF6A14"), h("#E03A10"), h("#FFC23A"), h("#FFF4C0")


# ---------------------------------------------------------------- painters: (face, x, y, w, h) -> colour | (colour, glow)
def head(face, x, y, w, hh):
    if face == "up":
        return n(SKIN_D)
    if face != "north":
        return n(SKIN_D if y == 0 else SKIN, 0.06)
    # front: angry brows, glowing red eyes, wide grin
    if y == 2 and x in (1, 2, 5, 6):
        return n(SKIN_DD)
    if y == 3 and x in (1, 2, 5, 6):
        return (EYE_C if x in (2, 5) else EYE), True
    if y == 5 and 1 <= x <= 6:
        return TOOTH if x in (2, 5) else MOUTH
    if y == 4 and x in (1, 6):
        return n(SKIN_D)
    return n(SKIN_L if 3 <= x <= 4 and y in (3, 4) else SKIN, 0.05)


def nose(face, x, y, w, hh):
    return n(SKIN_L if face == "up" else SKIN, 0.05)


def ear(face, x, y, w, hh):
    if face == "north" and 0 < x < w - 1:
        return n(EAR_IN, 0.05)
    return n(SKIN, 0.06)


def hood(face, x, y, w, hh):
    if face == "down":
        return CLEAR
    if face == "north":  # open front: only the brim and the edges
        if y == 0 or x in (0, w - 1):
            return n(HOOD_D)
        return CLEAR
    if y == hh - 1:
        return n(HOOD_D)
    return n(HOOD_L if face == "up" else HOOD, 0.07)


def hood_cone(face, x, y, w, hh):
    if face == "down":
        return n(HOOD_D)
    if face == "south" and x == w // 2:
        return n(HOOD_D)  # seam down the back
    return n(HOOD_L if face == "up" else HOOD, 0.07)


def cape(face, x, y, w, hh):
    if face in ("up", "down"):
        return n(HOOD_D)
    if y == hh - 1 and rng.random() < 0.4:
        return CLEAR
    return n(HOOD_D if y == hh - 1 else HOOD, 0.07)


def torso(face, x, y, w, hh):
    if face == "up":
        return n(SKIN_D)
    if face == "down":
        return n(TUNIC_D)
    if face == "north" and y == 0 and 2 <= x <= 3:
        return n(SKIN)  # neckline
    if (x + 2 * y) % 5 == 0:
        return n(TUNIC_D)  # patches and folds
    return n(TUNIC, 0.08)


def cord(face, x, y, w, hh):
    if face in ("up", "down"):
        return CLEAR
    return n(CORD_D if x % 2 else CORD, 0.05)


def knot(face, x, y, w, hh):
    return n(CORD if (x + y) % 2 else CORD_D, 0.05)


def robe(face, x, y, w, hh):
    if face in ("up", "down"):
        return CLEAR
    if y >= hh - 2 and rng.random() < (0.55 if y == hh - 1 else 0.2):
        return CLEAR  # torn hem
    if face == "north" and x == w // 2:
        return n(TUNIC_D)
    return n(TUNIC_L if y == 0 else TUNIC_D if x % 3 == 0 else TUNIC, 0.08)


def arm(face, x, y, w, hh):
    if face == "up":
        return n(TUNIC)
    if face == "down":
        return n(SKIN_D)
    if y <= 1:
        return n(TUNIC, 0.06)  # short sleeve
    if y == 2 and rng.random() < 0.5:
        return n(TUNIC_D)  # frayed edge
    if y == hh - 1:
        return n(SKIN_D)
    return n(SKIN, 0.06)


def leg(face, x, y, w, hh):
    if face == "up":
        return n(TUNIC_D)
    if face == "down":
        return n(SKIN_DD)
    if y == 0:
        return n(TUNIC_D)
    if face == "north" and y == hh - 1 and x % 2 == 0:
        return n(SKIN_DD)  # toes
    return n(FOOT, 0.07)


def flame(core):
    def paint(face, x, y, w, hh):
        if face == "down":
            return CLEAR
        t = y / max(1, hh - 1)  # 0 = top
        if core:
            return (FLAME_W if t < 0.5 else FLAME_Y), True
        if face == "up":
            return FLAME_Y, True
        c = FLAME_R if t > 0.75 and (x + y) % 2 else FLAME_O if t > 0.3 else FLAME_Y
        if t < 0.3 and x in (0, w - 1):
            return CLEAR  # tapering tip
        return c, True
    return paint


def C(o, s, p, inf=0):
    return {"o": o, "s": s, "p": p, "inf": inf}


def flame_cubes(cx):
    return [
        # in front of the palm (-z), so the upright flame clears the forearm
        C([cx - 1.5, 2.5, -4], [3, 3, 3], flame(False)),
        C([cx - 1, 5, -3.5], [2, 2, 2], flame(False)),
        C([cx - 0.5, 3, -3], [1, 3, 1], flame(True), 0.25),
        C([cx - 0.5, 7, -3], [1, 1, 1], flame(False)),
    ]


bones = [
    ("root", None, [0, 0, 0], None, []),
    ("body", "root", [0, 5, 0], None, [
        C([-3, 5, -2], [6, 6, 4], torso),
        C([-3.5, 5, -2.5], [7, 1, 5], cord),
        C([1.5, 3, -2.75], [1, 2, 1], knot),
        C([2.5, 2.5, -2.75], [1, 2, 1], knot),
        C([-3.5, 1, -2.5], [7, 4, 5], robe),
    ]),
    ("head", "body", [0, 11, 0], None, [C([-4, 11, -4], [8, 7, 7], head)]),
    ("nose", "head", [0, 13, -4], None, [C([-1, 12, -6], [2, 3, 2], nose)]),
    ("hood", "head", [0, 11, 0], None, [
        C([-4.5, 12.5, -4.5], [9, 6, 8], hood),
        C([-4, 9, 3], [8, 4, 1], cape),
    ]),
    ("hood_tip", "hood", [0, 18.5, 0], [-18, 0, 0], [
        C([-3.5, 18.5, -3], [7, 2, 6], hood_cone),
        C([-2.5, 20.5, -2], [5, 2, 4], hood_cone),
        C([-1.5, 22.5, -1], [3, 2, 3], hood_cone),
        C([-0.5, 24.5, 0], [1, 2, 1], hood_cone),
    ]),
    ("left_ear", "head", [4, 15, -0.5], [0, 15, -20], [C([4, 14, -1], [4, 2, 1], ear)]),
    ("right_ear", "head", [-4, 15, -0.5], [0, -15, 20], [C([-8, 14, -1], [4, 2, 1], ear)]),
    ("right_arm", "body", [-4, 10.5, 0], None, [C([-5, 3, -1], [2, 8, 2], arm)]),
    ("right_flame", "right_arm", [-4, 3, 0], None, flame_cubes(-4)),
    ("left_arm", "body", [4, 10.5, 0], None, [C([3, 3, -1], [2, 8, 2], arm)]),
    ("left_flame", "left_arm", [4, 3, 0], None, flame_cubes(4)),
    ("right_leg", "root", [-1.5, 5, 0], None, [C([-3, 0, -1.5], [3, 5, 3], leg)]),
    ("left_leg", "root", [1.5, 5, 0], None, [C([0, 0, -1.5], [3, 5, 3], leg)]),
]


# ---------------------------------------------------------------- fireball
def fb_core(face, x, y, w, hh):
    return FLAME_W if (x + y) % 3 else FLAME_Y


def fb_shell(face, x, y, w, hh):
    if rng.random() < 0.3:
        return CLEAR  # holes: the white-hot core shows through
    t = y / max(1, hh - 1)
    if face == "up":
        return FLAME_Y if rng.random() < 0.6 else FLAME_O
    if face == "down":
        return FLAME_R
    return FLAME_Y if t < 0.3 else FLAME_O if t < 0.75 else FLAME_R


fireball_bones = [
    ("fireball", None, [0, 4, 0], None, [
        C([-2.5, 1.5, -2.5], [5, 5, 5], fb_core),
        C([-3.5, 0.5, -3.5], [7, 7, 7], fb_shell),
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


def png(path, px, w, hh):
    raw = b"".join(b"\x00" + b"".join(bytes(px[y * w + x]) for x in range(w)) for y in range(hh))
    ch = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xFFFFFFFF)
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n" + ch(b"IHDR", struct.pack(">IIBBBBB", w, hh, 8, 6, 0, 0, 0))
                + ch(b"IDAT", zlib.compress(raw, 9)) + ch(b"IEND", b""))


def build(bone_list, ident, geo_path, tex_path, glow_path, size, bounds):
    cubes = [c for b in bone_list for c in b[4]]
    try:
        pack(cubes, size)
    except RuntimeError:
        size *= 2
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
    for name, parent, pivot, rot, cs in bone_list:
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
        "description": {"identifier": ident, "texture_width": size, "texture_height": size,
                        "visible_bounds_width": bounds[0], "visible_bounds_height": bounds[1],
                        "visible_bounds_offset": [0, bounds[2], 0]},
        "bones": out}]}
    with open(geo_path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(geo, f, indent="\t")
        f.write("\n")
    png(tex_path, tex, size, size)
    if glow_path:
        png(glow_path, glw, size, size)
    print(f"{ident}: {len(out)} bones, {len(cubes)} cubes, texture {size}x{size}")


def main():
    build(bones, "geometry.goblin_pyromancer", GEO, TEX, GLOW, 64, (3, 3, 1.2))
    # The fireball is drawn full-bright by its renderer: no glow mask needed.
    build(fireball_bones, "geometry.pyromancer_fireball", FIREBALL_GEO, FIREBALL_TEX, None, 64, (1.5, 1.5, 0.25))


if __name__ == "__main__":
    main()
