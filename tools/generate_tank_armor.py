# Generates the worn GeckoLib model of the tank set of floors 1-5 ("Goblin Bulwark", fase 25a):
#   geo/item/armor/tank_t1.geo.json, textures/item/armor/tank_t1(_glowmask).png,
#   animations/item/armor/tank_t1.animation.json (idle: the mana core and the crest pulse).
# Usage (from the project root):  python tools/generate_tank_armor.py
#
# One model for the four pieces; GeckoLib shows the bones of the equipped slot. Bones required by GeoArmorRenderer:
#   armorHead (helmet), armorBody + armorRightArm + armorLeftArm (cuirass and pauldrons), armorRightLeg + armorLeftLeg
#   (greaves), armorRightBoot + armorLeftBoot (boots). Vanilla biped coordinates (pixels): head 8x8x8 from y 24,
#   body 8x12x4 from y 12, arms 4x12x4 at x -8..-4 (right) and 4..8 (left), legs 4x12x4 at x -4..0 and 0..4.
#   The front is -z. The armor sits ~0.5-1 px off the body.
# Look: dark riveted iron plates, leather straps, great goblin fang horns and trophies, cyan mana veins; a glowing mana
# core on the chest and a mana crystal crest on the helmet (glowmask). Same palette as the item icons.
import json, math, os, random, struct, zlib

ROOT = "src/main/resources/assets/dungeonmanager"
GEO = f"{ROOT}/geo/item/armor/tank_t1.geo.json"
TEX = f"{ROOT}/textures/item/armor/tank_t1.png"
GLOW = f"{ROOT}/textures/item/armor/tank_t1_glowmask.png"
ANIM = f"{ROOT}/animations/item/armor/tank_t1.animation.json"

rng = random.Random(2526)


def h(c):
    return tuple(int(c[i:i + 2], 16) for i in (1, 3, 5)) + (255,)


def mix(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3)) + (255,)


def n(c, a=0.05):
    f = rng.uniform(1 - a, 1 + a)
    return tuple(max(0, min(255, int(v * f))) for v in c[:3]) + (255,)


CLEAR = (0, 0, 0, 0)
SHADOW, LIGHT = h("#221440"), h("#FFF6D6")


def ramp(base):
    b = h(base)
    return [mix(b, SHADOW, 0.6), mix(b, SHADOW, 0.35), mix(b, SHADOW, 0.15), b,
            mix(b, LIGHT, 0.18), mix(b, LIGHT, 0.36), mix(b, LIGHT, 0.6)]


PLATE = ramp("#4C5260")
PLATE_DARK = ramp("#363A46")
RIVET, RIVET_D = h("#C3CAD1"), h("#7A828C")
RUST = h("#8A4A24")
LEATHER = ramp("#734628")
STITCH = h("#C9A77A")
IVORY = ramp("#E6D9B8")
MANA = ramp("#4FD3E6")
BRASS = ramp("#C79A3E")
SLIT = h("#120E16")


# ---------------------------------------------------------------- painters: (face, x, y, w, h) -> colour | (colour, glow)
def shade(r, face, x, y, w, hh, rim=True):
    """Light from the top: up faces brightest, down darkest; a lit top rim and a dark bottom rim on the sides."""
    i = {"up": 4, "down": 1, "north": 3, "south": 2, "east": 3, "west": 2}[face]
    if rim and face not in ("up", "down"):
        if y == 0:
            i += 2
        elif y == hh - 1:
            i -= 1
        if x == 0 or x == w - 1:
            i -= 1
    return r[max(0, min(6, i))]


def plate(face, x, y, w, hh, dark=False):
    r = PLATE_DARK if dark else PLATE
    if face not in ("up", "down") and w >= 4 and hh >= 4 and (x in (1, w - 2)) and (y in (1, hh - 2)):
        return RIVET if (x + y) % 2 else RIVET_D
    if rng.random() < 0.008:
        return n(RUST, 0.1)
    return n(shade(r, face, x, y, w, hh), 0.04)


def plate_dark(face, x, y, w, hh):
    return plate(face, x, y, w, hh, True)


def banded(face, x, y, w, hh):
    """Overlapping horizontal plates (lames): a dark line every 3 rows."""
    if face not in ("up", "down") and y % 3 == 2:
        return n(PLATE[1], 0.03)
    if face not in ("up", "down") and y % 3 == 0:
        return n(PLATE[5], 0.03)
    return plate(face, x, y, w, hh)


def helmet_shell(face, x, y, w, hh):
    if face == "north":
        if y in (3, 4) and x not in (w // 2 - 1, w // 2):
            return SLIT                                                   # eye slits
        if y in (5, 6) and x % 2 == 1 and 1 < x < w - 2:
            return SLIT                                                   # breathing holes
    if face == "north" and x in (w // 2 - 1, w // 2) and y >= 3:
        return n(PLATE[2])                                                # nose guard
    return banded(face, x, y, w, hh) if face in ("east", "west", "south") else plate(face, x, y, w, hh)


def leather(face, x, y, w, hh):
    if face not in ("up", "down") and y in (0, hh - 1) and x % 2 == 0:
        return STITCH
    return n(shade(LEATHER, face, x, y, w, hh, rim=False), 0.07)


def ivory(face, x, y, w, hh):
    # The tips (top rows of a horn segment) are lighter, the roots darker and cracked.
    i = 5 if y < hh / 2 else 3
    if face in ("west", "south"):
        i -= 1
    if rng.random() < 0.08:
        i -= 2
    return n(IVORY[max(0, i)], 0.03)


def mana(face, x, y, w, hh):
    i = 5 if (x + y) % 3 == 0 else 4
    if face == "up":
        i = 6
    return (n(MANA[i], 0.03), True)


def mana_core(face, x, y, w, hh):
    if face == "north":
        cx, cy = (w - 1) / 2, (hh - 1) / 2
        d = abs(x - cx) + abs(y - cy)
        return (MANA[6] if d < 1 else MANA[5] if d < 2 else MANA[3], True)
    return (MANA[3], True)


def core_frame(face, x, y, w, hh):
    if face == "north" and 0 < x < w - 1 and 0 < y < hh - 1:
        return (MANA[2], True)
    return n(shade(BRASS, face, x, y, w, hh), 0.04)


def buckle(face, x, y, w, hh):
    if face == "north":                                                   # tiny goblin skull
        if y == 1 and x in (0, w - 1):
            return SLIT
        if y == hh - 1 and x == w // 2:
            return SLIT
    return ivory(face, x, y, w, hh)


def vein_plate(face, x, y, w, hh):
    """Plate with a cyan mana vein down the middle of the front."""
    if face == "north" and x == w // 2 and 1 <= y < hh - 1:
        return (MANA[4], True)
    return plate(face, x, y, w, hh)


def C(o, s, p, rot=None, piv=None, inf=0):
    return {"o": o, "s": s, "p": p, "rot": rot, "piv": piv, "inf": inf}


def mirror(cubes):
    """Left-side copy of right-side cubes (x -> -x)."""
    out = []
    for c in cubes:
        o = [-(c["o"][0] + c["s"][0]), c["o"][1], c["o"][2]]
        rot = [c["rot"][0], -c["rot"][1], -c["rot"][2]] if c["rot"] else None
        piv = [-c["piv"][0], c["piv"][1], c["piv"][2]] if c["piv"] else None
        out.append(C(o, list(c["s"]), c["p"], rot, piv, c["inf"]))
    return out


# ---------------------------------------------------------------- helmet
def horn(side):
    """Great goblin fang horn curving up and out from the side of the helmet (side -1 = right, +1 = left)."""
    cubes = [
        C([-7.5, 28.5, -1.5], [3, 3, 3], ivory),
        C([-9.5, 30, -1], [2.5, 2.5, 2], ivory, [0, 0, -25], [-8, 30.5, 0]),
        C([-10.6, 31.8, -0.75], [1.6, 3, 1.5], ivory, [0, 0, -12], [-9.6, 32, 0]),
        C([-10.4, 34.5, -0.5], [1, 2.5, 1], ivory, [0, 0, 12], [-10, 34.5, 0]),
    ]
    return cubes if side < 0 else mirror(cubes)


helmet_cubes = [
    C([-4.5, 23.5, -4.5], [9, 9, 9], helmet_shell),
    C([-3.5, 32.4, -3.5], [7, 1, 7], plate_dark),                          # dome cap
    C([-4, 24.6, -5.6], [8, 5, 1.2], helmet_shell),                        # face guard
    C([-5.2, 23.6, -3.5], [1, 6, 7], banded),                              # right cheek guard
    C([4.2, 23.6, -3.5], [1, 6, 7], banded),                               # left cheek guard
    C([-4.5, 22.6, 3.9], [9, 3, 1.2], banded),                             # neck guard
    C([-4.8, 23.2, -4.8], [9.6, 1, 9.6], leather),                         # leather rim
] + horn(-1) + horn(1)
crest_cubes = [
    C([-0.5, 32.9, -4], [1, 2, 8], mana),                                  # mana crest along the top
    C([-1, 29.6, -6], [2, 3, 1], mana),                                    # crest crystal on the brow
]

# ---------------------------------------------------------------- cuirass
body_cubes = [
    C([-4.5, 12.5, -2.5], [9, 11.5, 5], banded),                           # cuirass
    C([-4.2, 17, -3.3], [8.4, 6.2, 1], plate),                             # breastplate
    C([-4, 23.2, -3], [8, 1.5, 6], plate_dark),                            # gorget
    C([-0.5, 13.5, 2.3], [1, 9.5, 1], vein_plate),                         # spine ridge
    C([-3.8, 14, -3.1], [7.6, 1, 1], banded),                              # abdominal lames
    C([-3.8, 15.4, -3.1], [7.6, 1, 1], banded),
    C([-5, 11.8, -3], [10, 2, 6], leather),                                # belt
    C([-1.5, 11.4, -3.7], [3, 3, 1], buckle),                              # goblin skull buckle
    C([-4.3, 8.6, -3.3], [3.8, 3.4, 1], plate, [10, 0, 0], [-2.4, 12, -3]),   # front faulds
    C([0.5, 8.6, -3.3], [3.8, 3.4, 1], plate, [10, 0, 0], [2.4, 12, -3]),
    C([-4.3, 8.6, 2.3], [8.6, 3.4, 1], plate_dark, [-10, 0, 0], [0, 12, 3]),  # back fauld
    C([-1.1, 14.5, -3.4], [1, 2.6, 1], vein_plate),                        # veins under the core
]
core_cubes = [
    C([-2, 18, -4.1], [4, 4, 1], core_frame),                              # brass frame
    C([-1.5, 18.5, -4.7], [3, 3, 1], mana_core),                           # mana core
]

# ---------------------------------------------------------------- pauldrons and bracers (right; left mirrored)
right_arm_cubes = [
    C([-9.6, 19.6, -3.1], [6.2, 3, 6.2], banded, [0, 0, 12], [-5, 22, 0]),    # lower pauldron plate
    C([-9, 22.2, -2.6], [5.2, 2, 5.2], plate, [0, 0, 12], [-5, 22, 0]),       # upper pauldron plate
    C([-10.4, 23.2, -0.75], [1.5, 3, 1.5], ivory, [0, 0, 30], [-9.6, 23.2, 0]),   # trophy fangs
    C([-11.4, 21.4, -0.75], [1.5, 2.5, 1.5], ivory, [0, 0, 55], [-10.6, 21.4, 0]),
    C([-8.4, 16.8, -2.4], [4.8, 3, 4.8], leather),                         # padded upper arm
    C([-8.6, 12, -2.6], [5.2, 5, 5.2], vein_plate),                        # bracer
    C([-8.8, 11.6, -2.8], [5.6, 1, 5.6], plate_dark),                      # bracer rim
]
left_arm_cubes = mirror(right_arm_cubes)

# ---------------------------------------------------------------- greaves (right; left mirrored)
right_leg_cubes = [
    C([-4.4, 6, -2.5], [5, 6, 5], banded),                                 # thigh plates
    C([-4.1, 4.4, -3.3], [4.4, 2.6, 1.4], plate),                          # knee cop
    C([-2.4, 5, -3.9], [1, 1, 1], mana),                                   # knee crystal
    C([-4.3, 2.8, -2.3], [4.6, 2, 4.6], leather),                          # leather wrap above the boot
]
left_leg_cubes = mirror([C([c["o"][0], c["o"][1], c["o"][2]], c["s"], c["p"], c["rot"], c["piv"]) for c in right_leg_cubes])

# ---------------------------------------------------------------- boots (right; left mirrored)
right_boot_cubes = [
    C([-4.4, 0, -2.5], [5, 4.5, 5], banded),                               # boot shaft
    C([-4.4, 0, -4], [5, 2.2, 1.6], plate),                                # toe cap
    C([-4.6, -0.5, -4.3], [5.4, 1, 7], plate_dark),                        # thick sole
    C([-4.6, 4.2, -2.7], [5.4, 1, 5.4], leather),                          # cuff
    C([-2.4, 1.2, 2.4], [1, 1, 2], ivory, [-25, 0, 0], [-1.9, 1.7, 2.4]),  # fang spur
]
left_boot_cubes = mirror(right_boot_cubes)

# (name, parent, pivot, cubes)
bones = [
    ("armorHead", None, [0, 24, 0], helmet_cubes),
    ("crest", "armorHead", [0, 32, -1], crest_cubes),
    ("armorBody", None, [0, 24, 0], body_cubes),
    ("core", "armorBody", [0, 20, -4.2], core_cubes),
    ("armorRightArm", None, [-5, 22, 0], right_arm_cubes),
    ("armorLeftArm", None, [5, 22, 0], left_arm_cubes),
    ("armorRightLeg", None, [-1.9, 12, 0], right_leg_cubes),
    ("armorLeftLeg", None, [1.9, 12, 0], left_leg_cubes),
    ("armorRightBoot", None, [-1.9, 12, 0], right_boot_cubes),
    ("armorLeftBoot", None, [1.9, 12, 0], left_boot_cubes),
]


# ---------------------------------------------------------------- geometry and texture
def dims(c):
    return [max(1, math.floor(v)) for v in c["s"]]


def faces(u, v, w, hh, d):
    return {"up": (u + d, v, w, d), "down": (u + d + w, v, w, d), "east": (u, v + d, d, hh),
            "north": (u + d, v + d, w, hh), "west": (u + d + w, v + d, d, hh), "south": (u + 2 * d + w, v + d, w, hh)}


def pack(cubes, size):
    x = y = row = 0
    for c in sorted(cubes, key=lambda c: -(dims(c)[2] + dims(c)[1])):
        w, hh, d = dims(c)
        fw, fh = 2 * (d + w), d + hh
        if x + fw > size:
            x, y, row = 0, y + row, 0
        if y + fh > size:
            raise RuntimeError("texture too small")
        c["uv"] = [x, y]
        x, row = x + fw, max(row, fh)


def png(path, px, w, hh):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    raw = b"".join(b"\x00" + b"".join(bytes(px[y * w + x]) for x in range(w)) for y in range(hh))
    ch = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xFFFFFFFF)
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n" + ch(b"IHDR", struct.pack(">IIBBBBB", w, hh, 8, 6, 0, 0, 0))
                + ch(b"IDAT", zlib.compress(raw, 9)) + ch(b"IEND", b""))


def write_json(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, indent="\t")
        f.write("\n")


def build(size=128):
    cubes = [c for b in bones for c in b[3]]
    while True:
        try:
            pack(cubes, size)
            break
        except RuntimeError:
            size *= 2
    tex, glw = [CLEAR] * size * size, [CLEAR] * size * size
    for c in cubes:
        w, hh, d = dims(c)
        for face, (x0, y0, fw, fh) in faces(*c["uv"], w, hh, d).items():
            for x in range(fw):
                for y in range(fh):
                    r = c["p"](face, x, y, fw, fh)
                    col, lit = r if isinstance(r, tuple) and len(r) == 2 else (r, False)
                    tex[(y0 + y) * size + x0 + x] = col
                    if lit:
                        glw[(y0 + y) * size + x0 + x] = col
    out = []
    for name, parent, pivot, cs in bones:
        b = {"name": name}
        if parent:
            b["parent"] = parent
        b["pivot"] = pivot
        b["cubes"] = []
        for c in cs:
            jc = {"origin": [round(v, 3) for v in c["o"]], "size": [round(v, 3) for v in c["s"]], "uv": c["uv"]}
            if c["inf"]:
                jc["inflate"] = c["inf"]
            if c["rot"]:
                jc["pivot"] = c["piv"]
                jc["rotation"] = c["rot"]
            b["cubes"].append(jc)
        out.append(b)
    geo = {"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": "geometry.tank_t1", "texture_width": size, "texture_height": size,
                        "visible_bounds_width": 3, "visible_bounds_height": 3.5, "visible_bounds_offset": [0, 1.25, 0]},
        "bones": out}]}
    write_json(GEO, geo)
    png(TEX, tex, size, size)
    png(GLOW, glw, size, size)
    print(f"geometry.tank_t1: {len(out)} bones, {len(cubes)} cubes, texture {size}x{size}")


def write_animations():
    L, S = 3.0, 12
    keys = lambda fn: {str(round(L * i / S, 3)): [round(v, 3) for v in fn(i / S if i < S else 0.0)] for i in range(S + 1)}
    pulse = lambda p, amp: 1 + amp * (0.5 - 0.5 * math.cos(2 * math.pi * p))
    write_json(ANIM, {"format_version": "1.8.0", "animations": {"idle": {"loop": True, "animation_length": L, "bones": {
        "core": {"scale": keys(lambda p: [pulse(p, 0.12)] * 3)},
        "crest": {"scale": keys(lambda p: [1, pulse(p, 0.08), 1])},
    }}}})


if __name__ == "__main__":
    build()
    write_animations()
