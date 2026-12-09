# Generates the Goblin Devourer, boss of floor 5 (fase 30a), for GeckoLib:
#   geo/entity/goblin_devourer.geo.json, textures/entity/goblin_devourer.png (128x128)
#   textures/entity/goblin_devourer_glowmask.png (phase 1: green eyes and magic)
#   textures/entity/goblin_devourer_mutated_glowmask.png (phase 2: the same in cyan, plus the crystals' cores)
#   animations/entity/goblin_devourer.animation.json (idle, walk, attack, cast_circle, cast_brambles, slam,
#   throw_skull, devour, idle_mutated, walk_mutated; and the phase 2 ones of fase 30b: claw, beam, crystal_line,
#   stunned)
#   geo/entity/wandering_skull.geo.json + animations/entity/wandering_skull.animation.json ("fly"): the skull it
#   throws, with the same UVs as the skulls on its back, so it is drawn with the boss's own texture.
# Usage (from the project root):  python tools/generate_goblin_devourer.py
# Reference: goblin_devourer.png (reference image in the Obsidian vault, Adjuntos/). An old goblin shaman, crouched with
# the legs wide open: a headdress of horns and bone spikes, a red mask with black stripes, glowing green eyes, fang and
# bone necklaces, rags in dark red, black and olive green. The left hand is a claw with a spiked bracer; the right one
# holds a tall staff topped with twisted horns and a skull. Four skulls with crests sit on curved sticks on its back.
# Facing north (-z) like the other goblins.
# Bones:
#   root > left_leg > left_shin, right_leg > right_shin
#   root > body > loincloth, head, back > skull_1..4 + crystal_back, right_arm > staff + crystal_shoulder_r,
#   left_arm > claw > core + crystal_arm, left_arm > crystal_shoulder_l
# skull_N are hidden while that skull flies; crystal_* until it mutates; core outside the "devour" animation (which
# also scales it from 0 to 1 and back). The "head" bone follows the look direction.
# Rotation convention (GeckoLib flips X and Y): a positive X lowers the front of a bone and raises its back; a hanging
# limb swings forward with a negative X; a positive Z tilts a bone clockwise as seen from the front (the outer end of
# a +x part goes down). Animations add to the rest rotations below.
import copy, json, math, os, random, struct, zlib

ROOT = "src/main/resources/assets/dungeonmanager"
GEO = f"{ROOT}/geo/entity/goblin_devourer.geo.json"
TEX = f"{ROOT}/textures/entity/goblin_devourer.png"
GLOW = f"{ROOT}/textures/entity/goblin_devourer_glowmask.png"
GLOW_MUTATED = f"{ROOT}/textures/entity/goblin_devourer_mutated_glowmask.png"
ANIM = f"{ROOT}/animations/entity/goblin_devourer.animation.json"
SKULL_GEO = f"{ROOT}/geo/entity/wandering_skull.geo.json"
SKULL_ANIM = f"{ROOT}/animations/entity/wandering_skull.animation.json"

rng = random.Random(3030)


def h(c):
    return tuple(int(c[i:i + 2], 16) for i in (1, 3, 5)) + (255,)


def sh(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c[:3]) + (255,)


def n(c, a=0.05):
    return sh(c, rng.uniform(1 - a, 1 + a))


CLEAR = (0, 0, 0, 0)
SKIN, SKIN_D, SKIN_DD, SKIN_L = h("#6A8C38"), h("#4F6E2A"), h("#36501C"), h("#86A84C")
RED, RED_D, RED_DD, RED_L = h("#8E1E1A"), h("#601410"), h("#3E0C0A"), h("#B0322A")
OLIVE, OLIVE_D = h("#5E6630"), h("#424A20")
BLACK, BLACK_L = h("#1E1A18"), h("#34302C")
BONE, BONE_D, BONE_DD, BONE_L = h("#D6CDAE"), h("#A89C7C"), h("#776C52"), h("#EEE8D2")
LEATHER, LEATHER_D = h("#5A3C24"), h("#3C2816")
METAL, METAL_D, METAL_L = h("#6E6A64"), h("#4A4744"), h("#9A958C")
WOOD, WOOD_D, WOOD_L = h("#4E3622"), h("#342315"), h("#6A4A2E")
TALON = h("#26201C")
CREST, CREST_D = h("#A8341E"), h("#6E1E12")
SOCKET = h("#16100C")
# Magic: green in phase 1 (base texture and glowmask), cyan in phase 2 (mutated glowmask only).
GREEN, GREEN_C = h("#6CFF4A"), h("#D8FFB8")
CYAN, CYAN_C = h("#3CEFFF"), h("#D0FCFF")
CRYSTAL, CRYSTAL_D, CRYSTAL_L = h("#C8E6F4"), h("#8CB8D0"), h("#F4FCFF")


def to_cyan(c):
    """Phase 2 colour of a green glowing pixel: same brightness, hue moved to cyan."""
    r, g, b = c[:3]
    return (min(255, int(r * 0.5)), g, max(b, g), 255)


# ---------------------------------------------------------------- painters: (face, x, y, w, h) -> colour | (colour, glow)
# glow: "magic" (green, cyan when mutated), "both" (same colour in both glowmasks), "crystal" (mutated glowmask only)
def skin(face, x, y, w, hh):
    if face == "down":
        return n(SKIN_DD)
    return n(SKIN_D if (x * 3 + y * 5) % 7 == 0 else SKIN, 0.07)


def head(face, x, y, w, hh):
    if face == "up":
        return n(RED_D, 0.08)
    if face == "down":
        return n(SKIN_DD)
    if face == "south":
        return n(RED_D if y < 4 else SKIN_D, 0.08)
    if face != "north":
        if y < 2:
            return n(RED, 0.08)                      # hood
        if y >= 4:
            return n(BLACK if (x + y) % 3 == 0 else RED, 0.08)  # mask wraps round the jaw
        return n(SKIN, 0.06)
    # front: hood, brows, green glowing eyes, red mask with black stripes over the lower face
    if y == 0:
        return n(RED_D)
    if y == 1:
        return n(BLACK if x % 3 == 1 else RED, 0.06)
    if y == 2:
        return n(SKIN_DD if x in (1, 2, w - 3, w - 2) else SKIN_D)
    if y == 3:
        if x in (1, w - 2):
            return GREEN, "magic"
        if x in (2, w - 3):
            return GREEN_C, "magic"
        return n(SKIN_DD if x in (0, w - 1) else SKIN, 0.05)
    if (x + y) % 3 == 0:
        return n(BLACK, 0.05)                        # diagonal stripes of the mask
    if y == hh - 1 and x in (2, w - 3):
        return BONE_L                                # tusks poking out
    return n(RED, 0.07)


def nose(face, x, y, w, hh):
    return n(SKIN_L if face == "up" else SKIN, 0.06)


def hood(face, x, y, w, hh):
    if face == "down":
        return n(RED_DD)
    if (x * 5 + y * 3) % 9 == 0:
        return n(BLACK, 0.06)
    return n(RED_D if y == hh - 1 else RED, 0.08)


def drape(face, x, y, w, hh):
    if face in ("up", "down"):
        return n(RED_DD)
    if y >= hh - 2 and (x * 7) % 3 == 0:
        return CLEAR
    return n(RED_D if x % 3 == 0 else RED, 0.08)


def ear(face, x, y, w, hh):
    if face == "north" and 0 < y < hh - 1 and x < w - 1:
        return n(h("#9A6A4A"), 0.06)                # inner ear
    if x == w - 1 and face in ("north", "south"):
        return n(SKIN_D)
    return n(SKIN, 0.06)


def horn(face, x, y, w, hh):
    if y % 3 == 0:
        return n(BONE_DD, 0.06)                     # growth rings
    return n(BONE_L if face == "up" else BONE if face in ("north", "east") else BONE_D, 0.05)


def bone(face, x, y, w, hh):
    return n(BONE_L if face == "up" else BONE if (x + y) % 4 else BONE_D, 0.05)


def spike(face, x, y, w, hh):
    return n(METAL_L if face == "up" or y == 0 else METAL, 0.06)


def cloth(face, x, y, w, hh):
    if face == "down":
        return n(BLACK)
    if face == "up":
        return n(BLACK_L)
    return n(BLACK if (x + 2 * y) % 5 else OLIVE_D, 0.08)


def belt(face, x, y, w, hh):
    if face in ("up", "down"):
        return n(LEATHER_D)
    if y == 0 or y == hh - 1:
        return n(LEATHER_D)
    if x % 4 == 1:
        return METAL_L                              # rivets
    return n(LEATHER, 0.07)


def skull_face(face, x, y, w, hh):
    if face != "north":
        return n(BONE_D if face == "down" else BONE, 0.05)
    if y == 1 and x in (0, w - 1):
        return n(SOCKET)
    if y == hh - 1 and x % 2 == 0:
        return n(BONE_L)
    return n(BONE, 0.04)


def tunic(face, x, y, w, hh):
    if face == "up":
        return n(RED_D)
    if face == "down":
        return n(BLACK)
    if face == "north":
        if x in (w // 2 - 1, w // 2) and y > 1:
            return n(BONE_D, 0.04)                  # breastbone
        if y % 2 == 0 and 1 <= x <= w - 2 and y > 1:
            return n(BONE, 0.05)                    # ribs of the bone armour
        return n(RED_DD if y > 1 else RED_D, 0.08)
    if face == "south":
        return n(RED_D if (x + y) % 4 else BLACK, 0.08)
    return n(RED if y < hh // 2 else OLIVE_D, 0.08)


def scarf(face, x, y, w, hh):
    if face == "down":
        return n(RED_DD)
    if (x + y) % 4 == 0:
        return n(RED_L, 0.06)
    return n(RED, 0.08)


def necklace(face, x, y, w, hh):
    if face != "north":
        return CLEAR
    if y == 0:
        return n(LEATHER_D)                         # cord
    if y == 1 and x % 2 == 0:
        return n(BONE_L)
    if y == 2 and x % 2 == 0 and x not in (0, w - 1):
        return n(BONE)
    if y == 3 and x % 4 == 2:
        return n(BONE_D)
    return CLEAR


def fang(face, x, y, w, hh):
    return n(BONE_L if y < hh - 1 or face in ("up", "down") else BONE, 0.04)


def tabard(face, x, y, w, hh):
    if face in ("up", "down"):
        return n(RED_DD)
    if y >= hh - 2 and (x * 3 + y) % 4 == 0:
        return CLEAR                                # torn hem
    if y >= hh - 1 and x % 2:
        return CLEAR
    band = (y // 2) % 3
    if face in ("north", "south") and band == 1:
        return n(BLACK if x % 2 else OLIVE, 0.08)   # woven stripes
    if face in ("north", "south") and y == 3 and x == w // 2:
        return n(BONE_L)                            # bone charm
    return n(RED_D if band == 2 else RED, 0.08)


def rags(face, x, y, w, hh):
    if face in ("up", "down"):
        return CLEAR
    if y >= hh - 3 and rng.random() < (0.65 if y == hh - 1 else 0.3):
        return CLEAR                                # tattered hem
    k = (x // 2 + face.__len__()) % 3
    return n((OLIVE, BLACK, RED_D)[k], 0.1)


def wraps(face, x, y, w, hh):
    if face in ("up", "down"):
        return n(BLACK)
    if (y + x) % 3 == 0:
        return n(LEATHER_D, 0.06)                   # crossed strips
    return n(OLIVE_D if y % 2 else BLACK_L, 0.08)


def shoe(face, x, y, w, hh):
    if face == "down":
        return n(BLACK)
    if face == "up":
        return n(METAL_D if (x + y) % 3 else METAL, 0.06)
    if y == 0:
        return n(METAL_L, 0.05)                     # metal trim
    return n(METAL_D if (x + y) % 2 else LEATHER_D, 0.06)


def sleeve(face, x, y, w, hh):
    if face == "down":
        return n(SKIN_D)
    if y >= hh - 2:
        return n(BLACK, 0.06)                       # rolled cuff
    return n(RED_D if (x + y) % 5 == 0 else RED, 0.08)


def bracer(face, x, y, w, hh):
    if face in ("up", "down"):
        return n(METAL_D)
    if y % 3 == 0:
        return n(LEATHER_D, 0.05)                   # straps between the plates
    return n(METAL_L if x == 0 else METAL, 0.06)


def pauldron(face, x, y, w, hh):
    if face == "down":
        return n(LEATHER_D)
    if (x + y) % 3 == 0:
        return n(BONE_D, 0.05)
    return n(BONE if face == "up" else LEATHER, 0.07)


def hand(face, x, y, w, hh):
    if face == "down":
        return n(SKIN_DD)
    return n(SKIN_D, 0.07)


def talon(face, x, y, w, hh):
    return n(BLACK_L if face == "up" else TALON, 0.06)


def wood(face, x, y, w, hh):
    if (x + y) % 6 == 0:
        return n(WOOD_L, 0.06)
    return n(WOOD_D if (x * 3 + y) % 7 == 0 else WOOD, 0.07)


def binding(face, x, y, w, hh):
    return n(RED_D if (x + y) % 2 else LEATHER_D, 0.06)


def staff_skull(face, x, y, w, hh):
    if face == "north":
        if y == 1 and x in (0, w - 1):
            return GREEN, "magic"                   # glowing eye sockets
        if y == 1 and x in (1, w - 2):
            return n(SOCKET)
        if y == hh - 1 and x % 2:
            return n(SOCKET)
    return n(BONE_D if face == "down" else BONE, 0.05)


def skull(face, x, y, w, hh):
    """Skulls on the sticks: dark sockets with a faint green glow (they burst into green fire when thrown)."""
    if face == "north":
        if y == 1 and x in (0, w - 1):
            return h("#3E8A2A"), "magic"
        if y == 2 and 1 <= x <= w - 2 and x != w // 2 - (w % 2 == 0):
            return n(SOCKET)
    if face == "up" and (x + y) % 3 == 0:
        return n(BONE_D)                             # cracks
    return n(BONE_D if face in ("down", "south") else BONE, 0.05)


def jaw(face, x, y, w, hh):
    if face == "north" and y == 0:
        return n(BONE_L) if x % 2 == 0 else n(SOCKET)   # teeth
    if face == "up":
        return n(SOCKET)
    return n(BONE_D, 0.05)


def crest(face, x, y, w, hh):
    if face in ("east", "west"):
        if y == 0 and x % 2 == 1:
            return CLEAR                             # spiky top
        return n(CREST_D if y > hh - 2 else CREST, 0.1)
    if face == "up":
        return n(CREST, 0.1)
    return n(CREST_D, 0.08)


def crystal(face, x, y, w, hh):
    if face == "up" or y == 0:
        return CRYSTAL_L, "crystal"
    if face in ("north", "south") and x == w // 2:
        return CYAN, "crystal"                       # cyan core seen through the ice
    if face in ("east", "west") and x == w // 2 and y % 2 == 0:
        return CYAN_C, "crystal"
    return n(CRYSTAL_D if x == 0 else CRYSTAL, 0.04)


def core(face, x, y, w, hh):
    if face == "up" or (x + y) % 2 == 0:
        return CRYSTAL_L, "both"
    return CYAN, "both"


# ---------------------------------------------------------------- geometry helpers
def C(o, s, p, inf=0, rot=None, piv=None):
    return {"o": o, "s": s, "p": p, "inf": inf, "rot": rot, "piv": piv}


def rod(a, b, t, p, inf=0):
    """Cube of t x t section from point a to point b (rotated so its +y axis points from a to b)."""
    d = [b[i] - a[i] for i in range(3)]
    length = math.sqrt(sum(v * v for v in d))
    dx, dy, dz = (v / length for v in d)
    rx = -math.degrees(math.asin(max(-1.0, min(1.0, dz))))
    rz = math.degrees(math.atan2(dx, dy))
    return C([round(a[0] - t / 2, 3), round(a[1], 3), round(a[2] - t / 2, 3)], [t, round(length, 3), t], p, inf,
             [round(rx, 2), 0, round(rz, 2)], [round(v, 3) for v in a])


def curve(points, thickness, p):
    """Bent stick: one rod per segment, each one thinner (thickness: list, one per segment)."""
    return [rod(points[i], points[i + 1], thickness[i], p) for i in range(len(points) - 1)]


def mirror_cube(c):
    m = dict(c)
    m["o"] = [round(-(c["o"][0] + c["s"][0]), 3), c["o"][1], c["o"][2]]
    if c["rot"]:
        m["rot"] = [c["rot"][0], -c["rot"][1], -c["rot"][2]]
        m["piv"] = [-c["piv"][0], c["piv"][1], c["piv"][2]]
    return m


def mirror(cubes):
    return [mirror_cube(c) for c in cubes]


def mx(points):
    return [[-p[0], p[1], p[2]] for p in points]


# ---------------------------------------------------------------- model
left_leg_cubes = [
    rod([3.5, 13, 0], [9.5, 8.5, -1], 4.5, cloth),                       # thigh, out to the side (wide crouch)
]
left_shin_cubes = [
    rod([9.5, 9, -1], [9.5, 1.5, -1.5], 3.5, wraps),                      # wrapped shin
    C([7, 0, -5.5], [5, 2.5, 6.5], shoe),                                 # metal-shod shoe
    C([8.5, 0.5, -7.5], [2, 1.75, 2], shoe),                              # pointed toe
    rod([9.5, 1.75, -7.25], [9.5, 3.25, -8.25], 1, spike),                # curled tip
    rod([12, 1.5, -2], [13.25, 2.5, -2.5], 0.75, spike),                  # side spike
]

# Skulls on the back: (top of the stick, stick bends, big crest?)
SKULLS = [
    ([-8.5, 37.5, 4.5], [[-2, 20, 3.5], [-5.5, 27, 5.5], [-8, 33.5, 5.25]], True),
    ([-13, 30.5, 4.5], [[-3, 19.5, 3.5], [-8.5, 23.5, 5], [-12.25, 27.5, 5]], False),
    ([6.5, 39.5, 5], [[2, 20, 3.5], [4.75, 28, 6], [6.25, 35, 5.5]], True),
    ([12.5, 30, 4.5], [[3, 19.5, 3.5], [8.5, 23, 5], [12, 27, 5]], False),
]


def skull_cubes(top, big):
    x, y, z = top
    cubes = [
        C([x - 2, y, z - 2.5], [4, 4, 4], skull),
        C([x - 1.5, y - 1.25, z - 2.75], [3, 1.5, 3], jaw),
    ]
    if big:
        cubes.append(C([x - 0.5, y + 3.5, z - 2.25], [1, 3.5, 4.5], crest))
    else:
        cubes.append(C([x - 0.5, y + 3.5, z - 1.75], [1, 2, 3.5], crest))
        cubes.append(rod([x, y + 3.75, z - 0.5], [x, y + 6, z + 0.25], 0.75, spike))
    return cubes


back_cubes = []
for top, bends, _big in SKULLS:
    back_cubes += curve(bends + [[top[0], top[1] - 1.25, top[2] - 0.5]], [1.25, 1, 1], wood)

right_arm_shoulder = [
    C([-9, 21, -3], [4.5, 2.5, 5], pauldron, 0.1),
    *curve([[-8, 23, -1], [-10.5, 25.5, 0], [-11, 29, 2]], [1.5, 1], bone),   # curved tusk on the shoulder
]
right_arm_cubes = right_arm_shoulder + [
    C([-8, 15, -2], [3, 7, 3], sleeve),
    C([-8.25, 11, -2.25], [3.5, 4, 3.5], bracer),
    C([-8, 8.5, -2], [3, 2.5, 3], hand),
]

STAFF_X, STAFF_Z = -6.5, -0.5
staff_cubes = [
    C([STAFF_X - 0.75, 0, STAFF_Z - 0.75], [1.5, 34, 1.5], wood),                        # shaft
    rod([STAFF_X, 0, STAFF_Z], [STAFF_X, -3.5, STAFF_Z], 1, spike),                       # iron foot
    C([STAFF_X - 1, 13, STAFF_Z - 1], [2, 1.5, 2], binding),
    C([STAFF_X - 1, 24, STAFF_Z - 1], [2, 2, 2], binding),
    C([STAFF_X - 1, 5, STAFF_Z - 1], [2, 1.5, 2], binding),
    # fork of prongs a third of the way up
    *curve([[STAFF_X, 2.5, STAFF_Z], [STAFF_X - 2.5, 0.5, STAFF_Z], [STAFF_X - 2.75, -3, STAFF_Z]], [1, 0.75], bone),
    *curve([[STAFF_X, 2.5, STAFF_Z], [STAFF_X + 2.5, 0.5, STAFF_Z], [STAFF_X + 2.75, -3, STAFF_Z]], [1, 0.75], bone),
    # skull and twisted horns on top
    C([STAFF_X - 2, 32.5, STAFF_Z - 2], [4, 3.5, 4], staff_skull),
    C([STAFF_X - 1.5, 31.5, STAFF_Z - 2.25], [3, 1.25, 3], jaw),
    *curve([[STAFF_X - 1.5, 35, STAFF_Z], [STAFF_X - 4, 38, STAFF_Z + 0.5], [STAFF_X - 4.5, 42, STAFF_Z],
            [STAFF_X - 3, 45.5, STAFF_Z - 0.5], [STAFF_X - 3.75, 47.5, STAFF_Z]], [1.5, 1.25, 1, 0.75], horn),
    *curve([[STAFF_X + 1.5, 35, STAFF_Z], [STAFF_X + 4, 38, STAFF_Z + 0.5], [STAFF_X + 4.5, 42, STAFF_Z],
            [STAFF_X + 3, 45.5, STAFF_Z - 0.5], [STAFF_X + 3.75, 47.5, STAFF_Z]], [1.5, 1.25, 1, 0.75], horn),
    # comb of bone spikes under the skull
    rod([STAFF_X + 0.5, 31, STAFF_Z], [STAFF_X + 4.5, 32.5, STAFF_Z], 0.75, bone),
    rod([STAFF_X + 0.5, 30.25, STAFF_Z], [STAFF_X + 4.25, 30.5, STAFF_Z], 0.75, bone),
    rod([STAFF_X + 0.5, 29.5, STAFF_Z], [STAFF_X + 3.75, 28.5, STAFF_Z], 0.75, bone),
    rod([STAFF_X - 0.5, 30.25, STAFF_Z], [STAFF_X - 3.75, 30.5, STAFF_Z], 0.75, bone),
]

left_arm_cubes = mirror(right_arm_shoulder) + [C([5, 15, -2], [3, 7, 3], sleeve)]
claw_cubes = [
    C([4.75, 9, -2.25], [3.5, 6.5, 3.5], bracer, 0.1),
    rod([8.25, 14, -0.5], [10.75, 15.5, -0.5], 0.75, spike),          # spikes on the bracer
    rod([8.25, 12, -0.5], [10.75, 12.75, -0.5], 0.75, spike),
    rod([8.25, 10, -0.5], [10.25, 10.25, -0.5], 0.75, spike),
    rod([6.5, 15, 1.25], [7, 17, 2.75], 0.75, spike),
    C([4.5, 6.5, -2.5], [4, 2.5, 4], hand),
    *curve([[5, 6.75, -2.25], [4.25, 4, -3.75], [4.5, 2.25, -5]], [0.75, 0.5], talon),      # talons
    *curve([[6, 6.75, -2.25], [5.75, 3.5, -4.25], [6, 1.75, -5.5]], [0.75, 0.5], talon),
    *curve([[7.25, 6.75, -2.25], [7.5, 3.5, -4.25], [7.25, 1.75, -5.5]], [0.75, 0.5], talon),
    *curve([[8.25, 6.75, -2], [9.25, 4, -3.5], [9, 2.25, -4.75]], [0.75, 0.5], talon),
    *curve([[5, 7.5, -0.25], [3.5, 5.5, -1.25], [3.25, 4, -2.5]], [0.75, 0.5], talon),      # thumb
]
core_cubes = [
    C([5.75, 2.5, -4.75], [1.5, 3.5, 1.5], core),
    rod([6.25, 3, -4.25], [5, 5, -4.5], 1, core),
    rod([7, 3, -4.25], [8.25, 4.75, -4], 1, core),
]

crystal_back_cubes = [
    rod([-2, 21, 4], [-5, 31, 8.5], 3, crystal),
    rod([1.5, 21, 4], [4, 33, 9], 3, crystal),
    rod([0, 19.5, 4], [0, 28, 9.5], 2.5, crystal),
    rod([-5, 25, 5], [-9.5, 31, 9], 2, crystal),
    rod([5, 24.5, 5], [9.5, 32, 9], 2, crystal),
    rod([-9.5, 24, 5], [-12.5, 27.5, 8], 1.5, crystal),
    rod([10, 24, 5], [13, 27, 7.5], 1.5, crystal),
]
crystal_shoulder_l_cubes = [
    rod([6.5, 23, -1], [9, 30, -2.5], 2.5, crystal),
    rod([8, 22.5, 0], [13, 26.5, 0.5], 2, crystal),
    rod([6.5, 23, 1.5], [7.5, 28.5, 4], 1.5, crystal),
]
crystal_arm_cubes = [
    rod([8, 13, -1], [11.5, 16.5, -1.5], 1.5, crystal),
    rod([8, 11, 0.5], [11.75, 11.75, 1], 1.5, crystal),
    rod([6, 14.5, 1.25], [6.75, 17.5, 3.25], 1.25, crystal),
    rod([5, 11, 1.25], [4.25, 13.5, 3.75], 1, crystal),
]

bones = [
    ("root", None, [0, 0, 0], None, []),
    ("left_leg", "root", [3.5, 13, 0], None, left_leg_cubes),
    ("left_shin", "left_leg", [9.5, 9, -1], None, left_shin_cubes),
    ("right_leg", "root", [-3.5, 13, 0], None, mirror(left_leg_cubes)),
    ("right_shin", "right_leg", [-9.5, 9, -1], None, mirror(left_shin_cubes)),
    ("body", "root", [0, 13, 0], [22, 0, 0], [
        C([-4.5, 11, -3], [9, 4, 6], cloth),                                  # pelvis
        C([-5, 13.5, -3.5], [10, 2, 7], belt, 0.1),
        C([-1.5, 12.5, -4.75], [3, 3, 1.5], skull_face),                      # skull buckle
        C([-6, 15, -3.5], [12, 9, 7], tunic),                                 # torso with bone ribs
        C([-5.5, 18.5, 3], [11, 5, 2.5], tunic),                             # hunched back
        C([-6.5, 22, -4], [13, 3, 8], scarf, 0.2),                        # red scarf round the neck
        C([-5, 17.5, -4.25], [10, 4, 0.5], necklace),                        # bone necklace
        C([-3.25, 15.75, -4.5], [0.75, 1.75, 0.75], fang),                      # fang necklace
        C([-1.75, 15.25, -4.5], [0.75, 1.75, 0.75], fang),
        C([1, 15.25, -4.5], [0.75, 1.75, 0.75], fang),
        C([2.5, 15.75, -4.5], [0.75, 1.75, 0.75], fang),
        C([-0.75, 14.5, -4.75], [1.5, 2, 1], bone),                           # pendant
    ]),
    ("loincloth", "body", [0, 13, 0], [-22, 0, 0], [
        C([-3.5, 3.5, -4.25], [7, 9.5, 0.75], tabard),                        # front tabard
        C([-3, 4.5, 3.5], [6, 8, 0.75], tabard),                              # back flap
        C([-5.5, 7, -3.5], [11, 6, 7.5], rags),                               # tattered skirt
    ]),
    ("head", "body", [0, 24, -1], [-18, 0, 0], [
        C([-4.5, 24, -5.5], [9, 8, 8], head),
        C([-1, 26, -7.5], [2, 2.5, 2], nose),
        C([-5, 31, -6], [10, 2, 9], hood, 0.2),                            # hood band
        C([-4.5, 22.5, 2], [9, 8.5, 1.5], drape),                             # hood drape on the neck
        C([4.5, 28, -2.5], [7, 2.5, 1], ear, rot=[0, 20, -15], piv=[4.5, 29, -2]),
        mirror_cube(C([4.5, 28, -2.5], [7, 2.5, 1], ear, rot=[0, 20, -15], piv=[4.5, 29, -2])),
        # crest of bone spikes
        rod([0, 32.5, -3.5], [0, 41.5, -2.5], 1.25, horn),
        rod([-1, 32.5, -2.5], [-3.25, 40, -1], 1, horn),
        rod([1, 32.5, -2.5], [3.25, 40, -1], 1, horn),
        rod([-0.5, 32.5, 0], [-1.5, 38, 2.5], 1, horn),
        rod([0.5, 32.5, 0], [1.5, 38, 2.5], 1, horn),
        # two big curved horns
        *curve([[4, 32, -1.5], [6.5, 35, -0.5], [7.75, 39, 0.5], [6.75, 42.5, 1.75], [5.25, 44, 2.25]],
               [2.5, 2, 1.5, 1], horn),
        *curve(mx([[4, 32, -1.5], [6.5, 35, -0.5], [7.75, 39, 0.5], [6.75, 42.5, 1.75], [5.25, 44, 2.25]]),
               [2.5, 2, 1.5, 1], horn),
    ]),
    ("back", "body", [0, 21, 3], [-22, 0, 0], back_cubes),
    *[(f"skull_{i + 1}", "back", [top[0], top[1], top[2] - 0.5], None, skull_cubes(top, big))
      for i, (top, _bends, big) in enumerate(SKULLS)],
    ("crystal_back", "back", [0, 21, 4], None, crystal_back_cubes),
    ("right_arm", "body", [-6, 22.5, -0.5], [-35, 0, 35], right_arm_cubes),
    ("staff", "right_arm", [STAFF_X, 10, STAFF_Z], [13, 0, -35], staff_cubes),
    ("crystal_shoulder_r", "right_arm", [-6.5, 23, 0], None, mirror(crystal_shoulder_l_cubes)),
    ("left_arm", "body", [6, 22.5, -0.5], [-30, 0, -60], left_arm_cubes),
    ("crystal_shoulder_l", "left_arm", [6.5, 23, 0], None, crystal_shoulder_l_cubes),
    ("claw", "left_arm", [6.5, 15.5, -0.5], [-45, 0, 10], claw_cubes),
    ("core", "claw", [6.5, 4, -4], None, core_cubes),
    ("crystal_arm", "claw", [6.5, 12, 0], None, crystal_arm_cubes),
]


# ---------------------------------------------------------------- uv packing, painting, output (as the wolf rider's)
def faces(u, v, w, hh, d):
    return {"up": (u + d, v, w, d), "down": (u + d + w, v, w, d), "east": (u, v + d, d, hh),
            "north": (u + d, v + d, w, hh), "west": (u + d + w, v + d, d, hh), "south": (u + 2 * d + w, v + d, w, hh)}


def pack(cubes, size):
    x = y = row = 0
    for c in sorted(cubes, key=lambda c: -(math.floor(c["s"][2]) + math.floor(c["s"][1]))):
        w, hh, d = (math.floor(v) for v in c["s"])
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


def geo_bones(bone_list):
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
                if c["rot"]:
                    jc["pivot"] = c["piv"]
                    jc["rotation"] = c["rot"]
                b["cubes"].append(jc)
        out.append(b)
    return out


def write_geo(path, ident, size, bounds, bone_list):
    geo = {"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": ident, "texture_width": size, "texture_height": size,
                        "visible_bounds_width": bounds[0], "visible_bounds_height": bounds[1],
                        "visible_bounds_offset": [0, bounds[2], 0]},
        "bones": geo_bones(bone_list)}]}
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(geo, f, indent="\t")
        f.write("\n")


def build(size):
    cubes = [c for b in bones for c in b[4]]
    pack(cubes, size)  # 128x128 is part of the design: fail instead of growing the texture
    tex, glw, glw2 = [CLEAR] * size * size, [CLEAR] * size * size, [CLEAR] * size * size
    for c in cubes:
        w, hh, d = (math.floor(v) for v in c["s"])
        for face, (x0, y0, fw, fh) in faces(*c["uv"], w, hh, d).items():
            for x in range(fw):
                for y in range(fh):
                    r = c["p"](face, x, y, fw, fh)
                    col, lit = r if isinstance(r, tuple) and len(r) == 2 else (r, None)
                    i = (y0 + y) * size + x0 + x
                    tex[i] = col
                    if lit == "magic":
                        glw[i], glw2[i] = col, to_cyan(col)
                    elif lit == "both":
                        glw[i] = glw2[i] = col
                    elif lit == "crystal":
                        glw2[i] = col
    write_geo(GEO, "geometry.goblin_devourer", size, (5, 4.5, 1.75), bones)
    png(TEX, tex, size, size)
    png(GLOW, glw, size, size)
    png(GLOW_MUTATED, glw2, size, size)
    print(f"geometry.goblin_devourer: {len(bones)} bones, {len(cubes)} cubes, texture {size}x{size}")
    write_skull_geo(size)


def write_skull_geo(size):
    """The thrown skull: skull_1's cubes (same UVs) moved to the origin, with the jaw in its own bone."""
    top = SKULLS[0][0]
    dx, dy, dz = -top[0], 3 - top[1], -(top[2] - 0.5)
    moved = []
    for c in copy.deepcopy(bones[[b[0] for b in bones].index("skull_1")][4]):
        c["o"] = [round(c["o"][0] + dx, 3), round(c["o"][1] + dy, 3), round(c["o"][2] + dz, 3)]
        if c["rot"]:
            c["piv"] = [round(c["piv"][0] + dx, 3), round(c["piv"][1] + dy, 3), round(c["piv"][2] + dz, 3)]
        c["p"] = None
        moved.append(c)
    jaw_cube = [c for c in moved if c["s"] == [3, 1.5, 3]]
    head_cubes = [c for c in moved if c not in jaw_cube]
    skull_bones = [
        ("root", None, [0, 0, 0], None, []),
        ("skull", "root", [0, 4, 0], None, head_cubes),
        ("jaw", "skull", [0, 3, 0.5], None, jaw_cube),
    ]
    write_geo(SKULL_GEO, "geometry.wandering_skull", size, (1, 1, 0.25), skull_bones)


# ---------------------------------------------------------------- animations
TAU = 2 * math.pi


def r(v):
    return round(v, 3)


def sampled(length, steps, fn):
    """Keyframes of fn(p) (p = 0..1 over the loop) -> [x, y, z], sampled `steps` times plus the closing key."""
    keys = {}
    for i in range(steps + 1):
        p = i / steps
        keys[str(r(length * p))] = [r(v) for v in fn(p % 1.0 if i < steps else 0.0)]
    return keys


def keyed(pairs):
    return {str(t): [r(v) for v in xyz] for t, xyz in pairs}


def s(p, k=1, ph=0.0):
    return math.sin(TAU * k * p + ph)


SKULL_PHASE = {"skull_1": 0.0, "skull_2": 1.6, "skull_3": 3.1, "skull_4": 4.4}


def idle_like(lean, arm_out, amp, length):
    L, S = length, 16
    bones_ = {
        "body": {"rotation": sampled(L, S, lambda p: [lean + amp * s(p), 0, 0]),
                 "position": sampled(L, S, lambda p: [0, -0.25 * amp * (1 + s(p)), 0])},
        "head": {"rotation": sampled(L, S, lambda p: [-lean * 0.6 - amp * s(p, 1, 0.5), 6 * s(p, 1, 1.0), 0])},
        "right_arm": {"rotation": sampled(L, S, lambda p: [amp * s(p, 1, 0.7), 0, arm_out])},
        "staff": {"rotation": sampled(L, S, lambda p: [-amp * s(p, 1, 0.7), 0, -arm_out])},
        "left_arm": {"rotation": sampled(L, S, lambda p: [2 * amp * s(p, 1, 0.3), 0, -arm_out + amp * s(p, 1, 1.3)])},
        "claw": {"rotation": sampled(L, S, lambda p: [-3 + 4 * s(p, 2, 0.4), 0, 0])},
        "loincloth": {"rotation": sampled(L, S, lambda p: [-lean + 2 * s(p, 1, 1.5), 0, 0])},
        "back": {"rotation": sampled(L, S, lambda p: [-lean, 0, 0])},
    }
    for bone_name, ph in SKULL_PHASE.items():
        bones_[bone_name] = {"rotation": sampled(L, S, lambda p, ph=ph: [3 * s(p, 1, ph), 0, 5 * s(p, 1, ph + 1)])}
    return {"loop": True, "animation_length": L, "bones": bones_}


def walk_like(lean, arm_out, amp, length):
    # Wide-legged waddle: one knee lifts outwards at a time, the body rocks from side to side and the staff is used
    # as a walking stick.
    L, S = length, 16
    c = lambda p: math.cos(TAU * p)
    bones_ = {
        "left_leg": {"rotation": sampled(L, S, lambda p: [-14 * amp * s(p), 0, -14 * amp * max(0.0, s(p))])},
        "right_leg": {"rotation": sampled(L, S, lambda p: [14 * amp * s(p), 0, 14 * amp * max(0.0, -s(p))])},
        "left_shin": {"rotation": sampled(L, S, lambda p: [12 * amp * s(p), 0, 12 * amp * max(0.0, s(p))])},
        "right_shin": {"rotation": sampled(L, S, lambda p: [-12 * amp * s(p), 0, -12 * amp * max(0.0, -s(p))])},
        "body": {"rotation": sampled(L, S, lambda p: [lean + 3 * s(p, 2), 8 * amp * s(p), 6 * amp * s(p)]),
                 "position": sampled(L, S, lambda p: [0, 0.8 * amp * s(p, 2, 1.57), 0])},
        "head": {"rotation": sampled(L, S, lambda p: [-lean * 0.6, -6 * amp * s(p), -5 * amp * s(p)])},
        "right_arm": {"rotation": sampled(L, S, lambda p: [-18 * amp * s(p), 0, arm_out])},
        "staff": {"rotation": sampled(L, S, lambda p: [14 * amp * s(p), 0, -arm_out])},
        "left_arm": {"rotation": sampled(L, S, lambda p: [16 * amp * s(p), 0, -arm_out + 4 * c(p)])},
        "claw": {"rotation": sampled(L, S, lambda p: [-6 * s(p, 1, 0.5), 0, 0])},
        "loincloth": {"rotation": sampled(L, S, lambda p: [-lean + 6 * s(p, 2, 0.8), 0, -6 * amp * s(p)])},
        "back": {"rotation": sampled(L, S, lambda p: [-lean, 0, 0])},
    }
    for bone_name, ph in SKULL_PHASE.items():
        bones_[bone_name] = {"rotation": sampled(L, S, lambda p, ph=ph: [6 * s(p, 2, ph), 0, 9 * s(p, 1, ph)])}
    return {"loop": True, "animation_length": L, "bones": bones_}


def track(times, bone_keys):
    """bone -> channel -> list of values (one per time) -> GeckoLib bones."""
    out = {}
    for bone_name, channels in bone_keys.items():
        out[bone_name] = {ch: keyed(list(zip(times, values))) for ch, values in channels.items()}
    return out


Z = [0, 0, 0]


def attack():
    # Claw swipe (0.7 s): raises the claw back and out for 0.4 s (the warning), sweeps it across at 0.4 s.
    T = [0.0, 0.3, 0.4, 0.5, 0.7]
    return {"loop": False, "animation_length": 0.7, "bones": track(T, {
        "left_arm": {"rotation": [Z, [-75, -20, -35], [-30, 25, 15], [-20, 30, 20], Z]},
        "claw": {"rotation": [Z, [-35, 0, 0], [25, 0, 0], [20, 0, 0], Z]},
        "body": {"rotation": [Z, [-6, -18, 0], [10, 20, 0], [8, 18, 0], Z]},
        "head": {"rotation": [Z, [4, 10, 0], [-6, -12, 0], [-4, -10, 0], Z]},
    })}


def cast_circle():
    # Eruption chant (1.5 s): lifts the staff high and shakes it, the claw spread, then points the staff down.
    T = [0.0, 0.35, 0.6, 0.85, 1.1, 1.5]
    up, shake = [-75, 0, 5], [-80, 0, 0]
    return {"loop": False, "animation_length": 1.5, "bones": track(T, {
        "right_arm": {"rotation": [Z, up, shake, up, [-35, 0, 0], Z]},
        "staff": {"rotation": [Z, [55, 0, 0], [60, 0, 0], [55, 0, 0], [20, 0, 0], Z]},
        "left_arm": {"rotation": [Z, [-25, 0, -30], [-30, 0, -35], [-25, 0, -30], [-10, 0, -10], Z]},
        "claw": {"rotation": [Z, [-30, 0, 0], [-35, 0, 0], [-30, 0, 0], Z, Z]},
        "body": {"rotation": [Z, [-10, 0, 0], [-12, 0, 0], [-10, 0, 0], [6, 0, 0], Z]},
        "head": {"rotation": [Z, [-18, 0, 0], [-20, 0, 0], [-18, 0, 0], [5, 0, 0], Z]},
    })}


def cast_brambles():
    # Brambles (1.5 s): crouches low, digs the claw into the ground in front and rips it back towards itself.
    T = [0.0, 0.4, 0.6, 0.8, 1.1, 1.5]
    return {"loop": False, "animation_length": 1.5, "bones": track(T, {
        "body": {"rotation": [Z, [18, 0, 0], [22, 0, 0], [8, 0, 0], [5, 0, 0], Z],
                 "position": [Z, [0, -1.5, 0], [0, -2, 0], [0, -1, 0], [0, -0.5, 0], Z]},
        "left_arm": {"rotation": [Z, [-55, 0, -5], [-60, 0, 0], [15, 0, -25], [10, 0, -20], Z]},
        "claw": {"rotation": [Z, [25, 0, 0], [35, 0, 0], [-25, 0, 0], [-20, 0, 0], Z]},
        "head": {"rotation": [Z, [-15, 0, 0], [-18, 0, 0], [-8, 0, 0], [-5, 0, 0], Z]},
        "right_arm": {"rotation": [Z, [-10, 0, 0], [-12, 0, 0], [5, 0, 0], Z, Z]},
    })}


def slam():
    # Tremor (1.7 s): lifts the staff in both hands over its head for 1.2 s and drives it into the ground at 1.2 s.
    T = [0.0, 0.5, 0.9, 1.1, 1.2, 1.45, 1.7]
    return {"loop": False, "animation_length": 1.7, "bones": track(T, {
        "right_arm": {"rotation": [Z, [-140, 0, -35], [-150, 0, -35], [-90, 0, -25], [-45, 0, -15], [-40, 0, -15], Z]},
        "staff": {"rotation": [Z, [-10, 0, 35], [-10, 0, 35], [10, 0, 25], [25, 0, 15], [22, 0, 15], Z]},
        "left_arm": {"rotation": [Z, [-110, 0, 25], [-120, 0, 30], [-80, 0, 10], [-40, 0, -5], [-35, 0, -10], Z]},
        "body": {"rotation": [Z, [-16, 0, 0], [-18, 0, 0], [5, 0, 0], [22, 0, 0], [18, 0, 0], Z],
                 "position": [Z, [0, 1, 0], [0, 1.25, 0], [0, 0, 0], [0, -2, 0], [0, -1.5, 0], Z]},
        "head": {"rotation": [Z, [-20, 0, 0], [-22, 0, 0], [0, 0, 0], [10, 0, 0], [8, 0, 0], Z]},
        "loincloth": {"rotation": [Z, [6, 0, 0], [6, 0, 0], Z, [-12, 0, 0], [-8, 0, 0], Z]},
    })}


def tremor():
    # Tremor (hotfix 1.49.0, 1.3 s): the slam with the staff driven into the ground at 0.8 s instead of 1.2 s, so it
    # matches the shorter warning. "slam" itself stays for the pillars (impact at 1.2 s).
    T = [0.0, 0.35, 0.6, 0.73, 0.8, 1.05, 1.3]
    anim = slam()
    anim["animation_length"] = 1.3
    anim["bones"] = track(T, {
        "right_arm": {"rotation": [Z, [-140, 0, -35], [-150, 0, -35], [-90, 0, -25], [-45, 0, -15], [-40, 0, -15], Z]},
        "staff": {"rotation": [Z, [-10, 0, 35], [-10, 0, 35], [10, 0, 25], [25, 0, 15], [22, 0, 15], Z]},
        "left_arm": {"rotation": [Z, [-110, 0, 25], [-120, 0, 30], [-80, 0, 10], [-40, 0, -5], [-35, 0, -10], Z]},
        "body": {"rotation": [Z, [-16, 0, 0], [-18, 0, 0], [5, 0, 0], [22, 0, 0], [18, 0, 0], Z],
                 "position": [Z, [0, 1, 0], [0, 1.25, 0], [0, 0, 0], [0, -2, 0], [0, -1.5, 0], Z]},
        "head": {"rotation": [Z, [-20, 0, 0], [-22, 0, 0], [0, 0, 0], [10, 0, 0], [8, 0, 0], Z]},
        "loincloth": {"rotation": [Z, [6, 0, 0], [6, 0, 0], Z, [-12, 0, 0], [-8, 0, 0], Z]},
    })
    return anim


def hook():
    # Crystal hook (hotfix 1.49.0, 2.0 s): pulls the claw back for 0.6 s (the warning), throws it forward at 0.6 s,
    # holds it out while it drags the player in, and slams it down on them at ~1.4 s.
    T = [0.0, 0.5, 0.6, 0.75, 1.3, 1.45, 1.6, 2.0]
    return {"loop": False, "animation_length": 2.0, "bones": track(T, {
        "body": {"rotation": [Z, [-10, -20, 0], [-12, -25, 0], [8, 15, 0], [6, 10, 0], [-14, 0, 0], [20, 0, 0], Z]},
        "left_arm": {"rotation": [Z, [-30, 0, 70], [-35, 0, 75], [-95, 0, 5], [-90, 0, 5], [-165, 0, 10],
                                  [-40, 0, 0], Z]},
        "claw": {"rotation": [Z, [-20, 0, 0], [-25, 0, 0], [-35, 0, 0], [-30, 0, 0], [-50, 0, 0], [35, 0, 0], Z]},
        "right_arm": {"rotation": [Z, [10, 0, 10], [12, 0, 12], [-10, 0, 5], [-10, 0, 5], [-20, 0, 0], [5, 0, 0], Z]},
        "head": {"rotation": [Z, [-10, 0, 0], [-12, 0, 0], [5, 0, 0], [5, 0, 0], [-15, 0, 0], [12, 0, 0], Z]},
    })}


def throw_skull():
    # Skull throw (1.0 s): reaches over its shoulder to the sticks on its back and hurls the skull at 0.6 s.
    T = [0.0, 0.3, 0.45, 0.6, 0.75, 1.0]
    return {"loop": False, "animation_length": 1.0, "bones": track(T, {
        "left_arm": {"rotation": [Z, [-165, 0, 15], [-175, 0, 20], [-70, 0, -10], [-55, 0, -15], Z]},
        "claw": {"rotation": [Z, [-40, 0, 0], [-45, 0, 0], [20, 0, 0], [10, 0, 0], Z]},
        "body": {"rotation": [Z, [-8, 15, 0], [-10, 18, 0], [12, -15, 0], [8, -10, 0], Z]},
        "head": {"rotation": [Z, [0, -10, 0], [0, -12, 0], [-5, 10, 0], [-4, 8, 0], Z]},
    })}


def devour():
    # Transition (3.0 s): drives the claw into the ground, pulls out the mana core (the "core" bone grows from 0),
    # brings it to its mouth and swallows it (scale back to 0 at 1.9 s), shudders and roars at 2.25 s.
    T = [0.0, 0.5, 0.8, 1.2, 1.5, 1.8, 1.95, 2.1, 2.25, 2.7, 3.0]
    bones_ = track(T, {
        "body": {"rotation": [Z, [24, 0, 0], [26, 0, 3], [10, 0, 0], [0, 0, 0], [-6, 0, 0], [2, 0, 6], [2, 0, -6],
                              [-22, 0, 0], [-18, 0, 0], Z],
                 "position": [Z, [0, -2, 0], [0, -2, 0], [0, -1, 0], Z, Z, Z, Z, [0, 1, 0], [0, 1, 0], Z]},
        "left_arm": {"rotation": [Z, [-55, 0, -5], [-58, 0, -5], [-45, 0, -30], [-100, 25, 15], [-115, 30, 25],
                                  [-110, 30, 25], [-40, 0, -30], [-30, 0, -60], [-30, 0, -55], Z]},
        "claw": {"rotation": [Z, [30, 0, 0], [35, 0, 0], [-10, 0, 0], [-50, 0, 0], [-60, 0, 0], [-55, 0, 0],
                              [-10, 0, 0], [-20, 0, 0], [-20, 0, 0], Z]},
        "head": {"rotation": [Z, [-10, 0, 0], [-12, 0, 0], [-5, 0, 0], [-15, -15, 0], [-25, -20, 0], [12, 0, 0],
                              [5, 0, 8], [-35, 0, 0], [-30, 0, 0], Z]},
        "right_arm": {"rotation": [Z, [-10, 0, 0], [-10, 0, 0], [-5, 0, 0], Z, Z, Z, Z, [-30, 0, 50],
                                   [-28, 0, 45], Z]},
        "staff": {"rotation": [Z, Z, Z, Z, Z, Z, Z, Z, [20, 0, -40], [18, 0, -35], Z]},
        "left_leg": {"rotation": [Z, [0, 0, 8], [0, 0, 8], [0, 0, 4], Z, Z, Z, Z, [0, 0, -6], [0, 0, -5], Z]},
        "right_leg": {"rotation": [Z, [0, 0, -8], [0, 0, -8], [0, 0, -4], Z, Z, Z, Z, [0, 0, 6], [0, 0, 5], Z]},
    })
    bones_["core"] = {"scale": keyed([(0.0, [0, 0, 0]), (0.85, [0, 0, 0]), (1.05, [1.3, 1.3, 1.3]),
                                      (1.2, [1, 1, 1]), (1.8, [1, 1, 1]), (1.9, [0, 0, 0]), (3.0, [0, 0, 0])])}
    return {"loop": False, "animation_length": 3.0, "bones": bones_}


def claw():
    # Crystal claw (0.8 s): rears back with the claw high for 0.5 s (the warning) and rakes it across at 0.5 s.
    T = [0.0, 0.35, 0.5, 0.6, 0.8]
    return {"loop": False, "animation_length": 0.8, "bones": track(T, {
        "left_arm": {"rotation": [Z, [-110, -25, -45], [-20, 30, 25], [-10, 35, 25], Z]},
        "claw": {"rotation": [Z, [-45, 0, 0], [35, 0, 0], [30, 0, 0], Z]},
        "body": {"rotation": [Z, [-10, -25, 0], [16, 25, 0], [14, 22, 0], Z]},
        "head": {"rotation": [Z, [6, 12, 0], [-8, -14, 0], [-6, -12, 0], Z]},
        "right_arm": {"rotation": [Z, [-15, 0, 10], [10, 0, -5], [8, 0, -5], Z]},
    })}


def beam():
    # Mana beam (3.5 s): throws its head back and spreads its arms for 1 s (the warning), then leans forward and
    # holds the pose while the beam sweeps (the entity itself turns), and recovers.
    # Hotfix 1.49.0: the warning is 0.7 s (was 1 s), so the whole animation is 0.3 s shorter.
    T = [0.0, 0.35, 0.7, 2.7, 3.2]
    return {"loop": False, "animation_length": 3.2, "bones": track(T, {
        "body": {"rotation": [Z, [-15, 0, 0], [-6, 0, 0], [-6, 0, 0], Z]},
        "head": {"rotation": [Z, [-30, 0, 0], [12, 0, 0], [12, 0, 0], Z]},
        "left_arm": {"rotation": [Z, [-60, 0, -70], [-80, 0, -50], [-80, 0, -50], Z]},
        "right_arm": {"rotation": [Z, [-60, 0, 70], [-80, 0, 50], [-80, 0, 50], Z]},
        "claw": {"rotation": [Z, [-30, 0, 0], [-20, 0, 0], [-20, 0, 0], Z]},
    })}


def crystal_line():
    # Crystal row (1.5 s): raises claw and staff over its head and drives them into the ground at 0.55 s.
    T = [0.0, 0.4, 0.55, 0.7, 1.1, 1.5]
    return {"loop": False, "animation_length": 1.5, "bones": track(T, {
        "body": {"rotation": [Z, [-12, 0, 0], [25, 0, 0], [22, 0, 0], [10, 0, 0], Z],
                 "position": [Z, [0, 1, 0], [0, -2.5, 0], [0, -2, 0], [0, -1, 0], Z]},
        "left_arm": {"rotation": [Z, [-150, 0, 10], [-50, 0, -5], [-45, 0, -5], [-20, 0, -10], Z]},
        "claw": {"rotation": [Z, [-40, 0, 0], [40, 0, 0], [35, 0, 0], [10, 0, 0], Z]},
        "right_arm": {"rotation": [Z, [-140, 0, -10], [-50, 0, 0], [-45, 0, 0], [-20, 0, 0], Z]},
        "head": {"rotation": [Z, [-20, 0, 0], [-10, 0, 0], [-8, 0, 0], [-4, 0, 0], Z]},
    })}


def stunned():
    # Stunned (1.2 s loop): slumped forward, head and arms hanging, swaying.
    L, S = 1.2, 12
    return {"loop": True, "animation_length": L, "bones": {
        "body": {"rotation": sampled(L, S, lambda p: [28 + 3 * s(p), 0, 6 * s(p)]),
                 "position": sampled(L, S, lambda p: [0, -2 + 0.3 * s(p, 2), 0])},
        "head": {"rotation": sampled(L, S, lambda p: [25 + 4 * s(p, 1, 0.5), 0, 8 * s(p)])},
        "left_arm": {"rotation": sampled(L, S, lambda p: [25 + 5 * s(p), 0, 25])},
        "right_arm": {"rotation": sampled(L, S, lambda p: [25 + 5 * s(p, 1, 1), 0, -25])},
        "claw": {"rotation": sampled(L, S, lambda p: [15, 0, 0])},
    }}


def skull_fly():
    # Thrown skull (0.5 s loop): chattering jaw and a little wobble.
    L, S = 0.5, 10
    return {"loop": True, "animation_length": L, "bones": {
        "jaw": {"rotation": sampled(L, S, lambda p: [12 + 12 * s(p), 0, 0])},
        "skull": {"rotation": sampled(L, S, lambda p: [4 * s(p, 1, 0.5), 0, 8 * s(p, 1, 1.2)]),
                  "position": sampled(L, S, lambda p: [0, 0.3 * s(p), 0])},
    }}


def write_animations():
    animations = {
        "idle": idle_like(0, 0, 1.5, 3.0),
        "walk": walk_like(0, 0, 1.0, 1.2),
        "attack": attack(),
        "cast_circle": cast_circle(),
        "cast_brambles": cast_brambles(),
        "slam": slam(),
        "tremor": tremor(),
        "throw_skull": throw_skull(),
        "devour": devour(),
        # Mutated (phase 2): more hunched, arms wider, heavier breath.
        "idle_mutated": idle_like(8, 12, 2.5, 2.6),
        "walk_mutated": walk_like(10, 12, 1.25, 1.4),
        "claw": claw(),
        "beam": beam(),
        "crystal_line": crystal_line(),
        "hook": hook(),
        "stunned": stunned(),
    }
    with open(ANIM, "w", encoding="utf-8", newline="\n") as f:
        json.dump({"format_version": "1.8.0", "animations": animations}, f, indent="\t")
        f.write("\n")
    print(f"{ANIM}: {', '.join(animations)}")
    with open(SKULL_ANIM, "w", encoding="utf-8", newline="\n") as f:
        json.dump({"format_version": "1.8.0", "animations": {"fly": skull_fly()}}, f, indent="\t")
        f.write("\n")


def main():
    build(128)
    write_animations()


if __name__ == "__main__":
    main()
