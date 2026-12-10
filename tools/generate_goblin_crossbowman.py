# Generates the goblin crossbowman (fase 21a) for GeckoLib:
#   geo/entity/goblin_crossbowman.geo.json + textures/entity/goblin_crossbowman(_glowmask).png
#   textures/entity/goblin_bolt.png (bolt drawn by GoblinBoltRenderer, vanilla arrow layout: side strip + back cross)
# Usage (from the project root):  python tools/generate_goblin_crossbowman.py
# Reference: goblin_crossbowman.webp (reference image in the Obsidian vault, Adjuntos/). Dark leather hood with a black tuft of hair, gold earrings,
# glowing yellow eyes, leather bracers and straps, a belt with pouches, a quiver of bolts at the hip, a ragged skirt,
# leather boots and a wooden crossbow with glowing green runes. Same proportions as the goblin archer.
# Bones: root, body, head, nose, hood, tuft, left_ear, right_ear, right_arm, left_arm, right_leg, left_leg,
# quiver, pouches, crossbow. The crossbow sits in its aiming pose; idle/walk lower it (see the animation file).
import json, math, os, random, struct, zlib

ROOT = "src/main/resources/assets/dungeonmanager"
GEO = f"{ROOT}/geo/entity/goblin_crossbowman.geo.json"
TEX = f"{ROOT}/textures/entity/goblin_crossbowman.png"
GLOW = f"{ROOT}/textures/entity/goblin_crossbowman_glowmask.png"
BOLT = f"{ROOT}/textures/entity/goblin_bolt.png"

rng = random.Random(21)


def h(c):
    return tuple(int(c[i:i + 2], 16) for i in (1, 3, 5)) + (255,)


def sh(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c[:3]) + (255,)


def n(c, a=0.05):
    return sh(c, rng.uniform(1 - a, 1 + a))


CLEAR = (0, 0, 0, 0)
SKIN, SKIN_D, SKIN_DD, SKIN_L = h("#6E9B3A"), h("#557A2C"), h("#3E5C20"), h("#86B14C")
EAR_IN = h("#C08A5E")
EYE, EYE_C = h("#FFD23A"), h("#FFF6A8")
MOUTH, FANG = h("#2A1E14"), h("#E8E0C8")
HOOD, HOOD_D, HOOD_L = h("#4A3426"), h("#33241A"), h("#5C4231")
HAIR, HAIR_L = h("#18181E"), h("#2E3038")
LEATHER, LEATHER_D, LEATHER_L = h("#6B4A2E"), h("#4A3320"), h("#86603D")
TUNIC, TUNIC_D = h("#3E3229"), h("#2C231C")
CLOTH, CLOTH_D = h("#5A4A3A"), h("#433628")
IRON, IRON_D, IRON_L = h("#7C8087"), h("#55595F"), h("#A8ADB4")
GOLD, GOLD_D = h("#E3B03A"), h("#A9832A")
WOOD, WOOD_D, WOOD_L = h("#8A5A32"), h("#5E3B1F"), h("#A06C3E")
PROD, PROD_D = h("#4E3420"), h("#38251A")
RUNE, RUNE_C = h("#4DFF9A"), h("#C8FFE0")
STRING = h("#D9CFB0")


# ---------------------------------------------------------------- painters: (face, x, y, w, h) -> colour | (colour, glow)
def skin(face, x, y, w, hh):
    return n(SKIN_D if face == "down" else SKIN, 0.06)


def head(face, x, y, w, hh):
    if face == "up":
        return n(SKIN_D)
    if face != "north":
        return n(SKIN_D if y == 0 else SKIN, 0.06)
    # front: frowning brows, glowing yellow eyes, wide mouth with two fangs
    if y == 2 and x in (1, 2, 5, 6):
        return n(SKIN_DD)
    if y == 3 and x in (1, 2, 5, 6):
        return (EYE_C if x in (2, 5) else EYE), True
    if y == 4 and x in (1, 2, 5, 6):
        return n(SKIN_D)
    if y == 5 and 2 <= x <= 5:
        return MOUTH
    if y == 6 and x in (2, 5):
        return FANG
    if y == 6:
        return n(SKIN_D)
    return n(SKIN_L if 3 <= x <= 4 and y in (3, 4) else SKIN, 0.05)


def nose(face, x, y, w, hh):
    if face == "north" and y == hh - 1:
        return n(SKIN_D)
    return n(SKIN_L if face == "up" else SKIN, 0.05)


def hood(face, x, y, w, hh):
    if face == "down":
        return CLEAR
    if face == "north":  # open front: only the brim and the edges
        if y == 0:
            return n(HOOD_D)
        if x in (0, w - 1):
            return n(HOOD_D)
        return CLEAR
    if face == "up":
        return n(HOOD_D if x == w // 2 else HOOD_L if y < 2 else HOOD, 0.06)  # seam on top
    if y == hh - 1:
        return n(HOOD_D)
    if face == "south" and x == w // 2:
        return n(HOOD_D)
    return n(HOOD, 0.07)


def hood_tail(face, x, y, w, hh):
    return n(HOOD_D if y == hh - 1 else HOOD, 0.07)


def hair(face, x, y, w, hh):
    return n(HAIR_L if (x + y) % 3 == 0 else HAIR, 0.1)


def ear(face, x, y, w, hh):
    if face == "north" and 0 < x < w - 1:
        return n(EAR_IN, 0.05)
    return n(SKIN, 0.06)


def gold(face, x, y, w, hh):
    return n(GOLD_D if face == "down" else GOLD, 0.05)


def torso(face, x, y, w, hh):
    if face == "up":
        return n(SKIN_D)
    if face == "down":
        return n(TUNIC_D)
    if face == "north":  # strap from the right shoulder to the left hip, iron buckle on the chest
        if x == y or x == y + 1:
            return n(IRON_L) if (x, y) == (3, 2) else n(LEATHER_L if x == y else LEATHER)
        if y == 0:
            return n(SKIN)  # neckline
    if face == "south" and (w - 1 - x == y or w - x == y):
        return n(LEATHER)
    return n(TUNIC_D if y == hh - 1 else TUNIC, 0.07)


def belt(face, x, y, w, hh):
    if face in ("up", "down"):
        return CLEAR
    if face == "north" and x in (w // 2 - 1, w // 2):
        return n(IRON_L if x == w // 2 - 1 else IRON)
    return n(LEATHER_D, 0.06)


def skirt(face, x, y, w, hh):
    if face in ("up", "down"):
        return CLEAR
    if y == hh - 1 and rng.random() < 0.45:
        return CLEAR  # ragged hem
    if face == "north" and x == w // 2 and y > 0:
        return n(CLOTH_D)  # split at the front
    return n(CLOTH_D if y == hh - 1 or x % 3 == 1 else CLOTH, 0.07)


def arm(face, x, y, w, hh):
    if face == "down":
        return n(SKIN_D)
    if y == hh - 1:
        return n(SKIN_D)  # hand
    return n(SKIN, 0.06)


def bracer(face, x, y, w, hh):
    if face in ("up", "down"):
        return CLEAR
    if y == 1:
        return n(LEATHER_D)  # lacing
    return n(LEATHER_L if y == 0 else LEATHER, 0.06)


def pauldron(face, x, y, w, hh):
    if face == "down":
        return CLEAR
    if face == "up" and (x, y) in ((0, 0), (w - 1, 0), (0, hh - 1), (w - 1, hh - 1)):
        return n(IRON_L)  # rivets
    return n(LEATHER_D if y == hh - 1 else LEATHER, 0.06)


def leg(face, x, y, w, hh):
    if face == "up":
        return n(TUNIC_D)
    if face == "down":
        return n(LEATHER_D)  # sole
    if y <= 1:
        return n(TUNIC, 0.06)  # breeches
    if face == "north" and y == hh - 1:
        return n(LEATHER_D)
    return n(LEATHER, 0.07)  # boot


def cuff(face, x, y, w, hh):
    if face in ("up", "down"):
        return CLEAR
    return n(LEATHER_L, 0.06)


def quiver(face, x, y, w, hh):
    if face == "up":
        return n(WOOD_D)  # bolt shafts inside
    if y == 0 or y == hh - 1:
        return n(IRON_D)
    return n(LEATHER_D if x % 2 else LEATHER, 0.06)


def bolt_tip(face, x, y, w, hh):
    if face == "up" or y == 0:
        return n(IRON_L)
    return n(LEATHER_L)  # fletching


def pouch(face, x, y, w, hh):
    if face == "north" and y == 0:
        return n(LEATHER_D)  # flap
    if face == "north" and (x, y) == (w // 2, 1):
        return n(IRON_L)
    return n(LEATHER, 0.06)


def stock(face, x, y, w, hh):
    # long sides: runes every other pixel (glowing), rest wood grain
    if face in ("east", "west") and 1 <= x <= w - 2:
        if x % 2 == 0:
            return (RUNE_C if x % 4 == 0 else RUNE), True
    return n(WOOD_L if face == "up" else WOOD_D if face == "down" else WOOD, 0.08)


def butt(face, x, y, w, hh):
    return n(WOOD_D, 0.08)


def grip(face, x, y, w, hh):
    return n(LEATHER_D if y % 2 else LEATHER, 0.05)


def prod(face, x, y, w, hh):
    if face in ("north", "south") and x in (1, 3, w - 4, w - 2):
        return RUNE, True
    return n(PROD_D if face == "down" else PROD, 0.08)


def iron(face, x, y, w, hh):
    return n(IRON_L if face == "up" else IRON, 0.05)


def string(face, x, y, w, hh):
    # V from both limb tips (front row) back to the latch; the down face is the same V seen from below
    if face not in ("up", "down"):
        return CLEAR
    row = y if face == "up" else hh - 1 - y
    t = row / max(1, hh - 1)
    left = round(t * (w / 2 - 1))
    right = w - 1 - left
    return STRING if x in (left, right) else CLEAR


def C(o, s, p, inf=0):
    return {"o": o, "s": s, "p": p, "inf": inf}


bones = [
    ("root", None, [0, 0, 0], None, []),
    ("body", "root", [0, 5, 0], None, [
        C([-3, 5, -2], [6, 6, 4], torso),
        C([-3.5, 5, -2.5], [7, 1, 5], belt),
        C([-3.5, 2, -2.5], [7, 3, 5], skirt),
    ]),
    ("head", "body", [0, 11, 0], None, [C([-4, 11, -4], [8, 7, 7], head)]),
    ("nose", "head", [0, 13, -4], None, [C([-1, 12, -6], [2, 3, 2], nose)]),
    ("hood", "head", [0, 11, 0], None, [
        C([-4.5, 12.5, -4.5], [9, 6, 8], hood),
        C([-1.5, 9.5, 3.5], [3, 3, 1], hood_tail),
    ]),
    ("tuft", "hood", [0, 18.5, 1], [-25, 0, 0], [
        C([-1, 18.5, 0.5], [2, 3, 1], hair),
        C([-0.5, 21.5, 0.5], [1, 2, 1], hair),
    ]),
    ("left_ear", "head", [4, 15, -0.5], [0, 15, -20], [
        C([4, 14, -1], [4, 2, 1], ear),
        C([6, 13, -1], [1, 1, 1], gold),
    ]),
    ("right_ear", "head", [-4, 15, -0.5], [0, -15, 20], [
        C([-8, 14, -1], [4, 2, 1], ear),
        C([-7, 13, -1], [1, 1, 1], gold),
    ]),
    ("right_arm", "body", [-4, 10.5, 0], None, [
        C([-5, 3, -1], [2, 8, 2], arm),
        C([-5, 4.5, -1], [2, 3, 2], bracer, 0.25),
        C([-5.5, 9.5, -1.5], [3, 2, 3], pauldron),
    ]),
    ("left_arm", "body", [4, 10.5, 0], None, [
        C([3, 3, -1], [2, 8, 2], arm),
        C([3, 4.5, -1], [2, 3, 2], bracer, 0.25),
    ]),
    ("right_leg", "root", [-1.5, 5, 0], None, [
        C([-3, 0, -1.5], [3, 5, 3], leg),
        C([-3, 2, -1.5], [3, 1, 3], cuff, 0.25),
    ]),
    ("left_leg", "root", [1.5, 5, 0], None, [
        C([0, 0, -1.5], [3, 5, 3], leg),
        C([0, 2, -1.5], [3, 1, 3], cuff, 0.25),
    ]),
    ("quiver", "body", [-2.5, 6, 3], [15, 0, -15], [
        C([-3.5, 3.5, 2], [2, 5, 2], quiver),
        C([-3.25, 8.5, 2.25], [1, 2, 1], bolt_tip),
        C([-2.25, 8, 2.75], [1, 2, 1], bolt_tip),
    ]),
    ("pouches", "body", [0, 5, 0], None, [
        C([0.5, 3.5, -3], [2, 2, 1], pouch),
        C([3, 3.5, -1], [1, 2, 2], pouch),
    ]),
    ("crossbow", "body", [0, 9, -2], None, [
        C([-0.5, 8.5, -11], [1, 1, 9], stock),
        C([-1, 7.5, -4], [2, 2, 2], butt),
        C([-0.5, 6.5, -6], [1, 2, 1], grip),
        C([-4.5, 9.5, -10.5], [9, 1, 1], prod),
        C([-5.5, 9.5, -10], [1, 1, 1], iron),
        C([4.5, 9.5, -10], [1, 1, 1], iron),
        C([-1, 8, -11.5], [2, 2, 1], iron),
        C([-5, 10, -10], [10, 0, 4], string),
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


def bolt_texture():
    """32x32 in the vanilla arrow layout: side strip (rows 0-4, x 0-15, tip on the right) and back cross (5-9)."""
    px = [CLEAR] * 32 * 32

    def put(x, y, c):
        px[y * 32 + x] = c
    for x in range(3, 13):
        put(x, 2, n(WOOD_D if x % 3 else WOOD, 0.05))              # shaft
    for x in (3, 4):                                                 # short stiff vanes
        for y in (1, 3):
            put(x, y, n(LEATHER_L))
    put(2, 2, n(LEATHER_D))
    for x in (8,):                                                   # one glowing rune notch
        put(x, 2, RUNE)
    for y in (1, 2, 3):                                              # heavy iron head
        put(13, y, n(IRON))
    put(14, 2, IRON_L)
    put(15, 2, IRON_L)
    put(14, 1, IRON_D)
    put(14, 3, IRON_D)
    for i in range(5):                                               # back cross
        put(2, 5 + i, n(LEATHER_L))
        put(i, 7, n(LEATHER_L))
    put(2, 7, n(WOOD_D))
    return px


def main():
    cubes = [c for b in bones for c in b[4]]
    size = 64
    try:
        pack(cubes, size)
    except RuntimeError:
        size = 128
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
        "description": {"identifier": "geometry.goblin_crossbowman", "texture_width": size, "texture_height": size,
                        "visible_bounds_width": 3, "visible_bounds_height": 2.5, "visible_bounds_offset": [0, 1, 0]},
        "bones": out}]}
    with open(GEO, "w", encoding="utf-8", newline="\n") as f:
        json.dump(geo, f, indent="\t")
        f.write("\n")
    png(TEX, tex, size, size)
    png(GLOW, glw, size, size)
    png(BOLT, bolt_texture(), 32, 32)
    print(f"goblin_crossbowman: {len(out)} bones, {len(cubes)} cubes, texture {size}x{size}")


if __name__ == "__main__":
    main()
