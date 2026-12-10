# Generates the GeckoLib models of the warrior set of floors 1-5 ("Goblin Hunter", fase 26):
#   worn armor:  geo/item/armor/warrior_t1.geo.json, textures/item/armor/warrior_t1(_glowmask).png,
#                animations/item/armor/warrior_t1.animation.json (idle: the mana veins and gems pulse, the cape sways)
#   greatsword:  geo/item/warrior_t1_greatsword.geo.json, textures/item/warrior_t1_greatsword(_glowmask).png,
#                animations/item/warrior_t1_greatsword.animation.json (idle: the fuller vein and the pommel crystal pulse),
#                models/item/warrior_t1_greatsword.json (builtin/entity, hand transforms) and
#                models/item/warrior_t1_greatsword_icon.json (item/generated, the 32x32 icon used in the GUI, on the
#                ground and in frames: textures/item/warrior_t1_greatsword_icon.png, drawn by
#                tools/generate_item_sprites.py; textures/item/warrior_t1_greatsword.png is the GeckoLib texture).
# Usage (from the project root):  python tools/generate_warrior_gear.py
#
# Built on tools/generate_tank_armor.py: same GeoArmorRenderer bones (armorHead, armorBody, armorRightArm/LeftArm,
# armorRightLeg/LeftLeg, armorRightBoot/LeftBoot), same vanilla biped coordinates (front is -z), same palette ramps
# and the same cyan mana veins on the glowmask.
# Look: mail under bright steel plates, grey wolf pelts on the shoulders and a short pelt cape, goblin ear and fang
# trophies, cyan mana veins. Lighter than the tank: open nasal helm, thinner plates, more mail and leather.
# The greatsword is centred on its grip (geo origin = item centre in GeckoLib) and points up (+y).
import json, math, os, random, struct, zlib

ROOT = "src/main/resources/assets/dungeonmanager"
GEO = f"{ROOT}/geo/item/armor/warrior_t1.geo.json"
TEX = f"{ROOT}/textures/item/armor/warrior_t1.png"
GLOW = f"{ROOT}/textures/item/armor/warrior_t1_glowmask.png"
ANIM = f"{ROOT}/animations/item/armor/warrior_t1.animation.json"
SWORD = "warrior_t1_greatsword"
SWORD_GEO = f"{ROOT}/geo/item/{SWORD}.geo.json"
SWORD_TEX = f"{ROOT}/textures/item/{SWORD}.png"
SWORD_GLOW = f"{ROOT}/textures/item/{SWORD}_glowmask.png"
SWORD_ANIM = f"{ROOT}/animations/item/{SWORD}.animation.json"
SWORD_MODEL = f"{ROOT}/models/item/{SWORD}.json"
SWORD_ICON_MODEL = f"{ROOT}/models/item/{SWORD}_icon.json"

rng = random.Random(2626)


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


STEEL = ramp("#A7AFB9")          # bright steel plates
STEEL_D = ramp("#7D8590")
MAIL = ramp("#6B717A")           # chainmail
RIVET, RIVET_D = h("#E2E7EC"), h("#5A5F66")
FUR = ramp("#8E8C86")            # grey wolf pelt
FUR_D = ramp("#5E5D5A")
LEATHER = ramp("#734628")
LEATHER_D = ramp("#4E2F1C")
STITCH = h("#C9A77A")
BANDAGE = ramp("#CDBA8E")
IVORY = ramp("#E6D9B8")
EAR = ramp("#6E9C3A")            # goblin skin
EAR_IN = h("#B27A62")
MANA = ramp("#4FD3E6")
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


def side(face):
    return face not in ("up", "down")


def steel(face, x, y, w, hh, dark=False):
    r = STEEL_D if dark else STEEL
    if side(face) and w >= 4 and hh >= 3 and x in (1, w - 2) and y in (1, hh - 2):
        return RIVET if (x + y) % 2 else RIVET_D
    return n(shade(r, face, x, y, w, hh), 0.03)


def steel_dark(face, x, y, w, hh):
    return steel(face, x, y, w, hh, True)


def vein_steel(face, x, y, w, hh):
    """Steel plate with a cyan mana vein down the middle of the front."""
    if face == "north" and x == w // 2 and 0 < y < hh - 1:
        return (MANA[4], True)
    return steel(face, x, y, w, hh)


def mail(face, x, y, w, hh):
    """Riveted rings: a bright ring every other pixel, offset row by row, dark gaps between them."""
    base = {"up": 4, "down": 1, "north": 3, "south": 2, "east": 3, "west": 2}[face]
    if side(face) and y == hh - 1:
        base -= 1
    i = base + 1 if (x + y) % 2 == 0 else base - 2
    if rng.random() < 0.05:
        i += 1
    return n(MAIL[max(0, min(6, i))], 0.03)


def fur(face, x, y, w, hh, r=FUR):
    """Pelt: vertical tufts with light tips; the bottom row of the sides is ragged (some pixels see-through)."""
    if side(face) and y == hh - 1 and (x * 7 + w) % 3 == 0:
        return CLEAR
    i = shade(r, face, x, y, w, hh, rim=False)
    k = r.index(i)
    if (x * 5 + y * 3) % 4 == 0:
        k -= 1
    if side(face) and (x * 3) % 5 == 1 and y < hh - 1:
        k += 1
    if rng.random() < 0.12:
        k += rng.choice((-1, 1))
    return n(r[max(0, min(6, k))], 0.04)


def fur_dark(face, x, y, w, hh):
    return fur(face, x, y, w, hh, FUR_D)


def cape(face, x, y, w, hh):
    """Short pelt cape: dark grey fur outside, leather lining inside (north face = towards the back of the player)."""
    if face == "north":
        return n(shade(LEATHER_D, face, x, y, w, hh, rim=False), 0.05)
    return fur(face, x, y, w, hh, FUR_D)


def leather(face, x, y, w, hh, r=LEATHER):
    if side(face) and y in (0, hh - 1) and x % 2 == 0 and hh >= 2:
        return STITCH
    return n(shade(r, face, x, y, w, hh, rim=False), 0.07)


def leather_dark(face, x, y, w, hh):
    return leather(face, x, y, w, hh, LEATHER_D)


def bandage(face, x, y, w, hh):
    """Diagonal wraps."""
    i = 4 if face == "up" else 3
    if (x + y) % 3 == 0:
        i -= 2
    elif (x + y) % 3 == 1:
        i += 1
    if face in ("west", "south"):
        i -= 1
    return n(BANDAGE[max(0, min(6, i))], 0.04)


def ivory(face, x, y, w, hh):
    # The tips (top rows of a fang) are lighter, the roots darker and cracked.
    i = 5 if y < hh / 2 else 3
    if face in ("west", "south"):
        i -= 1
    if rng.random() < 0.08:
        i -= 2
    return n(IVORY[max(0, i)], 0.03)


def ivory_down(face, x, y, w, hh):
    """A fang hanging with its tip down."""
    i = 3 if y < hh / 2 else 5
    if face in ("west", "south"):
        i -= 1
    return n(IVORY[max(0, i)], 0.03)


def ear(face, x, y, w, hh):
    """Goblin ear trophy: green skin, pink inner ear on the front, a dark notch."""
    if face == "north" and 0 < y < hh - 1 and w >= 2 and x == w // 2:
        return EAR_IN
    if side(face) and y == hh - 1 and x == 0:
        return SLIT
    return n(shade(EAR, face, x, y, w, hh, rim=False), 0.06)


def mana(face, x, y, w, hh):
    i = 5 if (x + y) % 3 == 0 else 4
    if face == "up":
        i = 6
    return (n(MANA[i], 0.03), True)


def mana_gem(face, x, y, w, hh):
    if face == "north":
        cx, cy = (w - 1) / 2, (hh - 1) / 2
        d = abs(x - cx) + abs(y - cy)
        return (MANA[6] if d < 1 else MANA[5] if d < 2 else MANA[3], True)
    return (MANA[4 if face == "up" else 3], True)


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


# ================================================================ worn armor
# ---------------------------------------------------------------- helmet: open nasal helm over a mail coif
def coif(face, x, y, w, hh):
    """Mail coif with the face left open (see-through on the front)."""
    if face == "north" and 1 < x < w - 2 and y < hh - 1:
        return CLEAR
    return mail(face, x, y, w, hh)


def helm_cap(face, x, y, w, hh):
    """Spangenhelm: four bright steel segments joined by darker ribs."""
    if face == "up":
        if x == w // 2 or y == hh // 2:
            return n(STEEL_D[3], 0.03)
        return n(STEEL[5 if (x < w // 2) == (y < hh // 2) else 4], 0.03)
    if x == w // 2:
        return n(STEEL_D[3], 0.03)
    return steel(face, x, y, w, hh)


def ear_trophies():
    """Goblin ears tied to the right side of the helmet, hanging down and out."""
    return [
        C([-5.6, 25.6, -2.2], [1, 3.4, 1.6], ear, [0, 0, -18], [-4.8, 28.6, -1.4]),
        C([-5.4, 25.2, 0.4], [1, 3, 1.4], ear, [0, 0, -10], [-4.8, 28, 1]),
    ]


helmet_cubes = [
    C([-4.5, 27.4, -4.5], [9, 5, 9], helm_cap),                            # steel cap
    C([-4.6, 23.3, -4.6], [9.2, 4.3, 9.2], coif),                           # mail coif (open face)
    C([-4.8, 27, -4.8], [9.6, 1.2, 9.6], steel_dark),                       # brow band
    C([-0.5, 24.8, -5.3], [1, 3.2, 0.7], steel),                            # nasal guard
    C([-4.4, 22.4, -3.6], [8.8, 1.2, 7.6], mail),                           # mail drape over the neck
] + ear_trophies() + [
    C([3.8, 27.4, -1.5], [1.4, 2.6, 1.2], ivory, [0, 0, 20], [4.4, 28.6, -1]),  # fang on the left temple
]
helm_vein_cubes = [
    C([-0.5, 32.2, -4], [1, 0.6, 8], mana),                                # mana vein along the crest rib
    C([-0.75, 27.3, -5.2], [1.5, 1.5, 0.6], mana_gem),                      # brow crystal
]

# ---------------------------------------------------------------- cuirass: mail shirt, breastplate, pelt mantle, cape
def breastplate(face, x, y, w, hh):
    """Bright breastplate with two veins running down and out from the chest gem."""
    if face == "north" and 1 <= y < hh - 1:
        cx = (w - 1) / 2
        off = 1 + y * 0.45
        if abs(abs(x - cx) - off) < 0.5 and y > 1:
            return (MANA[4], True)
    return steel(face, x, y, w, hh)


body_cubes = [
    C([-4.4, 12, -2.4], [8.8, 12, 4.8], mail),                              # mail shirt
    C([-4.1, 16.6, -3.2], [8.2, 6.6, 1], breastplate),                      # breastplate
    C([-3.6, 13.4, -3], [7.2, 3.2, 0.8], steel),                            # plackart
    C([-3.6, 15.8, 2.2], [7.2, 6, 0.8], steel_dark),                        # back plate (under the cape)
    C([-5, 22.4, -3], [10, 2.4, 6], fur),                                   # pelt mantle round the neck
    C([-4.8, 11.6, -2.9], [9.6, 1.8, 5.8], leather),                        # belt
    C([-3.8, 9.4, -3.3], [1, 2.6, 0.6], ear),                               # belt trophies: two ears and a fang
    C([-2.5, 9.6, -3.3], [1, 2.4, 0.6], ear),
    C([2.4, 9.2, -3.3], [1, 2.8, 0.6], ivory_down),
    C([-4.2, 9, -2.9], [3.9, 3, 0.8], mail, [8, 0, 0], [-2.3, 12, -2.6]),   # mail tassets
    C([0.3, 9, -2.9], [3.9, 3, 0.8], mail, [8, 0, 0], [2.3, 12, -2.6]),
    C([-4.2, 9, 2.1], [8.4, 3, 0.8], mail, [-8, 0, 0], [0, 12, 2.6]),
]
chest_gem_cubes = [
    C([-1, 19.8, -3.9], [2, 2, 0.8], mana_gem),                             # chest gem
]
cape_cubes = [
    C([-4.3, 13.2, 3], [8.6, 10.6, 0.9], cape, [6, 0, 0], [0, 23.8, 3]),   # short pelt cape
]

# ---------------------------------------------------------------- pauldrons and vambraces (right; left mirrored)
right_arm_cubes = [
    C([-9.4, 21, -3], [5.8, 3.2, 6], fur, [0, 0, 10], [-5, 22, 0]),         # wolf pelt over the shoulder
    C([-9, 19.2, -2.6], [5, 2.2, 5.2], steel, [0, 0, 10], [-5, 22, 0]),     # light spaulder
    C([-9.9, 18.4, -1.8], [1, 2.4, 1], ivory_down, [0, 0, 12], [-9.4, 20.6, -1.3]),   # hanging fangs
    C([-9.7, 18.8, 0.6], [1, 2, 1], ivory_down, [0, 0, 12], [-9.2, 20.6, 1.1]),
    C([-8.3, 15, -2.3], [4.6, 4.4, 4.6], mail),                             # mail sleeve
    C([-8.6, 14.8, -2.6], [5.2, 0.8, 5.2], leather),                        # leather wrap
    C([-8.5, 11.8, -2.5], [5, 3.6, 5], vein_steel),                         # vambrace
]
left_arm_cubes = mirror(right_arm_cubes)

# ---------------------------------------------------------------- greaves (right; left mirrored)
right_leg_cubes = [
    C([-4.3, 6.4, -2.4], [4.8, 5.6, 4.8], mail),                            # mail chausses
    C([-4.1, 7.2, -2.9], [4.4, 3.6, 0.6], vein_steel),                      # thigh plate
    C([-4, 4.2, -3.1], [4.2, 2.4, 1.2], steel),                             # knee cop
    C([-4.2, 2.8, -2.3], [4.6, 1.6, 4.6], leather),                         # shin wrap above the boot
]
left_leg_cubes = mirror(right_leg_cubes)

# ---------------------------------------------------------------- boots (right; left mirrored)
right_boot_cubes = [
    C([-4.3, 0, -2.4], [4.8, 4, 4.8], leather),                             # boot shaft
    C([-4.6, 3.4, -2.7], [5.4, 1.4, 5.4], fur),                             # pelt cuff
    C([-4.3, 0, -3.5], [4.8, 1.8, 1.3], steel),                             # steel toe cap
    C([-3.6, 1.6, -2.8], [3.4, 1.8, 0.5], vein_steel),                      # shin plate
    C([-4.5, -0.4, -3.7], [5.2, 0.8, 6.4], leather_dark),                   # sole
]
left_boot_cubes = mirror(right_boot_cubes)

# (name, parent, pivot, cubes)
armor_bones = [
    ("armorHead", None, [0, 24, 0], helmet_cubes),
    ("helmVein", "armorHead", [0, 30, -4.5], helm_vein_cubes),
    ("armorBody", None, [0, 24, 0], body_cubes),
    ("chestGem", "armorBody", [0, 20.8, -3.6], chest_gem_cubes),
    ("cape", "armorBody", [0, 23.8, 3], cape_cubes),
    ("armorRightArm", None, [-5, 22, 0], right_arm_cubes),
    ("armorLeftArm", None, [5, 22, 0], left_arm_cubes),
    ("armorRightLeg", None, [-1.9, 12, 0], right_leg_cubes),
    ("armorLeftLeg", None, [1.9, 12, 0], left_leg_cubes),
    ("armorRightBoot", None, [-1.9, 12, 0], right_boot_cubes),
    ("armorLeftBoot", None, [1.9, 12, 0], left_boot_cubes),
]


# ================================================================ greatsword (grip at the origin, tip up)
def blade(face, x, y, w, hh):
    """Bright steel: polished edges, a darker fuller down the middle."""
    if face in ("north", "south"):
        if x in (0, w - 1):
            i = 6 if face == "north" else 5
        elif abs(x - (w - 1) / 2) < 1:
            i = 1                                                          # fuller (the vein sits on top)
        else:
            i = 3 if face == "north" else 2                                # bevel
        if rng.random() < 0.04:
            i -= 1
        return n(STEEL[max(0, i)], 0.02)
    return n(STEEL[6 if face == "up" else 5 if face == "east" else 4], 0.02)  # edges


def guard_core(face, x, y, w, hh):
    """Dark steel guard block with a small goblin skull carved on the front."""
    if face in ("north", "south") and hh >= 2:
        if y == 0 and x in (1, w - 2):
            return SLIT
        if y == hh - 1 and x == w // 2:
            return SLIT
    return steel(face, x, y, w, hh, True)


sword_cubes = [
    C([-1, -5.2, -1], [2, 7, 2], bandage),                                  # bandaged grip
    C([-1.2, 1.2, -1.2], [2.4, 0.8, 2.4], leather),                         # leather collar under the guard
    C([-1.5, -6.4, -1.5], [3, 1.2, 3], steel_dark),                         # pommel cap
    C([-2.5, 2, -1.5], [5, 2, 3], guard_core),                              # guard block
    C([-6.6, 2.2, -1], [4.2, 1.6, 2], ivory),                               # great goblin fangs (right)
    C([-8.8, 2.6, -0.75], [2.6, 1.2, 1.5], ivory, [0, 0, -22], [-6.6, 3.2, 0]),
    C([-9.6, 3.4, -0.5], [1.4, 1, 1], ivory, [0, 0, -45], [-8.6, 3.6, 0]),
    C([2.4, 2.2, -1], [4.2, 1.6, 2], ivory),                                # (left)
    C([6.2, 2.6, -0.75], [2.6, 1.2, 1.5], ivory, [0, 0, 22], [6.6, 3.2, 0]),
    C([8.2, 3.4, -0.5], [1.4, 1, 1], ivory, [0, 0, 45], [8.6, 3.6, 0]),
    C([-2.7, 1.8, -1.7], [1, 2.4, 3.4], leather),                           # leather bindings round the fangs
    C([1.7, 1.8, -1.7], [1, 2.4, 3.4], leather),
    C([-1.75, 4, -0.75], [3.5, 2.6, 1.5], steel),                           # ricasso
    C([-2.5, 6.6, -0.5], [5, 20.2, 1], blade),                              # blade (claymore length)
    C([-1.768, 25.032, -0.5], [3.536, 3.536, 1], blade, [0, 0, 45], [0, 26.8, 0]),   # point
]
sword_vein_cubes = [
    C([-0.5, 6.4, -0.6], [1, 19.6, 1.2], mana),                             # mana vein along the fuller
]
sword_crystal_cubes = [
    C([-1.1, -9.4, -1.1], [2.2, 3, 2.2], mana_gem, [0, 45, 0], [0, -7.9, 0]),   # pommel crystal
    C([-0.6, -10.2, -0.6], [1.2, 0.8, 1.2], mana),                          # crystal tip
]
sword_bones = [
    ("blade", None, [0, 0, 0], sword_cubes),
    ("vein", "blade", [0, 16, 0], sword_vein_cubes),
    ("crystal", "blade", [0, -7.9, 0], sword_crystal_cubes),
]


# ================================================================ geometry and texture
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


def write_json(path, data, indent="\t"):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, indent=indent)
        f.write("\n")


def build(bones, ident, geo_path, tex_path, glow_path, bounds, size=64):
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
    bw, bh, bo = bounds
    geo = {"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": f"geometry.{ident}", "texture_width": size, "texture_height": size,
                        "visible_bounds_width": bw, "visible_bounds_height": bh, "visible_bounds_offset": bo},
        "bones": out}]}
    write_json(geo_path, geo)
    png(tex_path, tex, size, size)
    png(glow_path, glw, size, size)
    print(f"geometry.{ident}: {len(out)} bones, {len(cubes)} cubes, texture {size}x{size}")


L, S = 3.0, 12


def keys(fn):
    return {str(round(L * i / S, 3)): [round(v, 3) for v in fn(i / S if i < S else 0.0)] for i in range(S + 1)}


def pulse(p, amp):
    return 1 + amp * (0.5 - 0.5 * math.cos(2 * math.pi * p))


def write_armor_animations():
    write_json(ANIM, {"format_version": "1.8.0", "animations": {"idle": {"loop": True, "animation_length": L, "bones": {
        "helmVein": {"scale": keys(lambda p: [pulse(p, 0.1)] * 3)},
        "chestGem": {"scale": keys(lambda p: [pulse(p, 0.15)] * 3)},
        "cape": {"rotation": keys(lambda p: [2.5 * math.sin(2 * math.pi * p), 0, 0])},
    }}}})


def write_sword_animations():
    write_json(SWORD_ANIM, {"format_version": "1.8.0", "animations": {"idle": {"loop": True, "animation_length": L,
        "bones": {
            "vein": {"scale": keys(lambda p: [pulse(p, 0.25), 1, pulse(p, 0.25)])},
            "crystal": {"scale": keys(lambda p: [pulse((p + 0.5) % 1, 0.15)] * 3)},
        }}}})


def write_sword_models():
    # builtin/entity: DungeonWeaponRenderer draws the GeckoLib model in the hands and the icon model in the GUI,
    # on the ground and in item frames, so only the hand transforms are set here (the rest stay identity).
    # The geo model is vertical and centred on the grip; the rotations are the vanilla handheld ones minus 45 deg
    # on z (the vanilla sword texture is diagonal).
    write_json(SWORD_MODEL, {
        "parent": "builtin/entity",
        "gui_light": "front",
        "textures": {"particle": f"dungeonmanager:item/{SWORD}_icon"},
        "display": {
            "thirdperson_righthand": {"rotation": [0, -90, 10], "translation": [0, 1, 0.5], "scale": [0.7, 0.7, 0.7]},
            "thirdperson_lefthand": {"rotation": [0, 90, -10], "translation": [0, 1, 0.5], "scale": [0.7, 0.7, 0.7]},
            "firstperson_righthand": {"rotation": [0, -90, -20], "translation": [1.13, 3.2, 0],
                                      "scale": [0.55, 0.55, 0.55]},
            "firstperson_lefthand": {"rotation": [0, 90, 20], "translation": [1.13, 3.2, 0],
                                     "scale": [0.55, 0.55, 0.55]},
            # identity: DungeonWeaponRenderer draws the icon model here with its own transforms
            **{m: {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]}
               for m in ("gui", "ground", "fixed")},
        },
    }, indent=2)
    write_json(SWORD_ICON_MODEL, {"parent": "minecraft:item/generated",
                                  "textures": {"layer0": f"dungeonmanager:item/{SWORD}_icon"}}, indent=2)


if __name__ == "__main__":
    build(armor_bones, "warrior_t1", GEO, TEX, GLOW, (3, 3.5, [0, 1.25, 0]))
    write_armor_animations()
    build(sword_bones, SWORD, SWORD_GEO, SWORD_TEX, SWORD_GLOW, (3, 3, [0, 0.5, 0]))
    write_sword_animations()
    write_sword_models()
