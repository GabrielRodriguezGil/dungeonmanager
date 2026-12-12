# Generates the chitine (fase 42) for GeckoLib:
#   geo/entity/chitine.geo.json, textures/entity/chitine(_glowmask).png
#   animations/entity/chitine.animation.json (idle, walk, attack, silk_spit, leap, flurry, throw)
#   and the dagger it throws: geo/entity/chitine_dagger.geo.json, textures/entity/chitine_dagger.png,
#   animations/entity/chitine_dagger.animation.json (spin).
# Usage (from the project root):  python tools/generate_chitine.py
# Concept: a thin, hunched humanoid of dark grey skin with FOUR long clawed arms (the two lower hands hold daggers), long
# legs with clawed feet, four glowing yellowish-white eyes, an open mouth full of fangs, spiky black hair, pointed ears
# and a frayed brown loincloth. Facing north (-z).
# Bones:
#   root > body > torso > neck > head > jaw, left_ear, right_ear
#   body > cloth_front, cloth_back
#   torso > arm_ur/ul (upper pair) > fore_ur/ul;  torso > arm_lr/ll (lower pair) > fore_lr/ll > dagger_r/l
#   root > leg_r/l > shin_r/l > foot_r/l
# The limbs are drawn hanging straight down and bent by the rest rotation of their bones; the animations add to it.
# Rotation convention (GeckoLib flips X and Y): a positive X lowers the front of a bone; a hanging limb swings forward
# with a negative X. Left is +x: a left arm opens outwards with a negative Z, a right one with a positive Z.
# The "head" bone has no rest rotation because the look direction replaces it ("neck" has the bend).
# The box packing, the painting and the output are the wolf rider's (generate_goblin_wolf_rider.py).
import json, math, random

import generate_goblin_wolf_rider as kit
from generate_goblin_wolf_rider import C, CLEAR, build, h, keyed, sampled, sh

ROOT = kit.ROOT
GEO, TEX = f"{ROOT}/geo/entity/chitine.geo.json", f"{ROOT}/textures/entity/chitine.png"
GLOW = f"{ROOT}/textures/entity/chitine_glowmask.png"
ANIM = f"{ROOT}/animations/entity/chitine.animation.json"
DAGGER_GEO, DAGGER_TEX = f"{ROOT}/geo/entity/chitine_dagger.geo.json", f"{ROOT}/textures/entity/chitine_dagger.png"
DAGGER_ANIM = f"{ROOT}/animations/entity/chitine_dagger.animation.json"

rng = random.Random(4242)


def n(c, a=0.06):
    return sh(c, rng.uniform(1 - a, 1 + a))


SKIN_L, SKIN, SKIN_D, SKIN_DD = h("#6A6A70"), h("#4E4E55"), h("#3A3A41"), h("#28282E")
EYE, EYE_C = h("#EDE6A8"), h("#FFFDE6")
MOUTH, GUM, FANG = h("#14090B"), h("#5A1E26"), h("#EDE6D2")
HAIR, HAIR_L = h("#131217"), h("#2C2A33")
CLAW, CLAW_L = h("#1B191D"), h("#8C867A")
CLOTH, CLOTH_D, CLOTH_L = h("#6A4A30"), h("#46301F"), h("#84603F")
STEEL, STEEL_D, STEEL_L = h("#8E949C"), h("#5C6169"), h("#C9CED4")
WRAP, WRAP_D = h("#3C2A20"), h("#271A14")


# ---------------------------------------------------------------- painters: (face, x, y, w, h) -> colour | (colour, glow)
def skin(face, x, y, w, hh):
    if face == "up":
        return n(SKIN_L)
    if face == "down":
        return n(SKIN_DD)
    if face == "south":
        return n(SKIN_D if (x + y) % 4 else SKIN_DD)
    k = (x * 5 + y * 3 + (y // 2) * 7) % 11  # fixed mottling
    return n(SKIN_D if k in (0, 5) else SKIN_L if k == 2 else SKIN)


def limb(face, x, y, w, hh):
    """Arms and thighs: a lit edge down the front, dark joints at both ends."""
    if face in ("up", "down"):
        return n(SKIN_D)
    if y == 0 or y == hh - 1:
        return n(SKIN_D)
    if face == "south" or (face != "north" and x == 0):
        return n(SKIN_D)
    if face == "north" and x == 0 or y % 4 == 2 and x == w - 1:
        return n(SKIN_L)
    return n(SKIN)


def joint(face, x, y, w, hh):
    return n(SKIN_DD if face in ("down", "south") else SKIN_D)


def chest(face, x, y, w, hh):
    if face == "north":
        mid = (w - 1) / 2
        if abs(x - mid) < 1 and y < hh - 1:
            return n(SKIN_DD)  # breastbone
        if y in (2, 4) and 0 < x < w - 1:
            return n(SKIN_DD)  # ribs
        return n(SKIN_L if y in (1, 3) else SKIN)
    if face in ("east", "west") and y in (2, 4):
        return n(SKIN_DD)
    return skin(face, x, y, w, hh)


def belly(face, x, y, w, hh):
    if face == "north" and x == w // 2:
        return n(SKIN_DD)
    if face == "north" and y % 2:
        return n(SKIN_D)
    return skin(face, x, y, w, hh)


def spine(face, x, y, w, hh):
    return n(SKIN_L if face in ("up", "south") else SKIN_D)


def head(face, x, y, w, hh):
    if face == "up" or face == "south" and y < 4:
        return n(HAIR, 0.12)
    if face == "down":
        return n(MOUTH)
    if face == "south":
        return n(SKIN_D)
    if face != "north":
        if y == 0 or y == 1 and (x + (face == "east")) % 2:
            return n(HAIR, 0.12)
        return n(SKIN_D if y > 3 else SKIN)
    if y == 0:
        return n(HAIR if x % 2 == 0 else SKIN_D)  # jagged hairline
    if y == 1 and x in (1, 5):
        return EYE, True  # small upper eyes
    if y == 3 and x in (1, 5):
        return EYE_C, True  # big lower eyes
    if y == 3 and x in (2, 4):
        return EYE, True
    if y == 2 and x != 3 or y == 4 and x in (1, 2, 4, 5):
        return n(SKIN_DD)  # sunken sockets
    if y == 5:
        return n(MOUTH)
    return n(SKIN_L if x == 3 else SKIN)


def teeth(face, x, y, w, hh):
    if face in ("up", "down"):
        return CLEAR
    return n(FANG, 0.04) if x % 2 == 0 else CLEAR


def fang(face, x, y, w, hh):
    return n(FANG, 0.04)


def jaw(face, x, y, w, hh):
    if face == "up":
        return n(FANG, 0.04) if (x in (0, w - 1) or y == hh - 1) and (x + y) % 2 == 0 else n(GUM)
    return n(SKIN_D if face != "north" else SKIN)


def hair(face, x, y, w, hh):
    if face not in ("up", "down") and y == 0 and x % 2:
        return CLEAR  # split tips
    return n(HAIR_L if (x + y) % 4 == 0 else HAIR, 0.1)


def ear(face, x, y, w, hh):
    return n(SKIN_DD if face == "north" and 0 < x < w - 1 else SKIN)


def claw(face, x, y, w, hh):
    return n(CLAW_L if face != "up" and y == hh - 1 and hh > 1 else CLAW)


def belt(face, x, y, w, hh):
    return n(CLOTH_D if (x + y) % 3 == 0 else WRAP)


def cloth(face, x, y, w, hh):
    if face == "down":
        return CLEAR
    if face == "up":
        return n(CLOTH_D)
    if y >= hh - 3 and (x * 7 + y * 5) % 4 < y - (hh - 3) + 1 or y == hh - 1 and x % 2:
        return CLEAR  # frayed hem
    return n(CLOTH_D if x in (0, w - 1) or (x * 3 + y) % 7 == 0 else CLOTH_L if (x + y) % 5 == 0 else CLOTH, 0.08)


def grip(face, x, y, w, hh):
    return n(WRAP if y % 2 else WRAP_D)


def guard(face, x, y, w, hh):
    return n(STEEL_D)


def blade(face, x, y, w, hh):
    if face in ("north", "south"):
        return n(STEEL_L)  # cutting edges
    return n(STEEL_D if x == w // 2 and y > 1 else STEEL, 0.07)


# ---------------------------------------------------------------- model
def dagger_cubes(x, y, z):
    """Dagger gripped at (x, y, z), pointing forward (-z): blade 8 long."""
    return [
        C([x - 0.5, y - 0.5, z - 1.5], [1, 1, 4], grip),
        C([x - 0.5, y - 1.5, z - 2.5], [1, 3, 1], guard),
        C([x - 0.5, y - 1, z - 7.3], [1, 2, 5], blade, -0.15),
        C([x - 0.5, y - 0.5, z - 9], [1, 1, 2], blade, -0.15),
    ]


def hand(x, y, z, armed):
    cubes = [C([x - 1, y - 2, z - 1], [2, 2, 2], joint, 0.1)]
    if not armed:
        for dx, dz in ((-1.1, -1.2), (0.1, -1.2), (-0.5, 0.4)):  # long claws
            cubes.append(C([x + dx, y - 5, z + dz], [1, 3, 1], claw, -0.15))
    return cubes


def arm(side, upper):
    """Upper arm + forearm of one arm. side: 'r' (-x) or 'l' (+x)."""
    s = -1 if side == "r" else 1
    name = f"{'u' if upper else 'l'}{side}"
    if upper:
        x, y, a, b = 5 * s, 26, 7, 7
        rest, bend = [-30, 0, -52 * s], [-82, 0, 14 * s]
    else:
        x, y, a, b = 3.75 * s, 21.5, 5, 6
        rest, bend = [-16, 0, -22 * s], [-74, 0, 4 * s]
    out = [
        (f"arm_{name}", "torso", [x, y, 0], rest, [
            C([x - 1, y - a, -1], [2, a + 1, 2], limb),
        ]),
        (f"fore_{name}", f"arm_{name}", [x, y - a, 0], bend, [
            C([x - 1, y - a - b, -1], [2, b, 2], limb, -0.1),
            C([x - 0.5, y - a - 0.5, 0.75], [1, 2, 1], claw),  # elbow spur
            *hand(x, y - a - b + 0.5, 0, not upper),
        ]),
    ]
    if not upper:
        hy = y - a - b - 0.5
        out.append((f"dagger_{side}", f"fore_{name}", [x, hy, 0], [52, 0, 0], dagger_cubes(x, hy, 0)))
    return out


def leg(side):
    x = -2 if side == "r" else 2
    z = -4 if side == "r" else 4
    return [
        (f"leg_{side}", "root", [x, 14, 1], [-25, 0, -z], [
            C([x - 1.5, 7, -0.5], [3, 7, 3], limb),
        ]),
        (f"shin_{side}", f"leg_{side}", [x, 7, 1], [45, 0, 0], [
            C([x - 1, 1, 0], [2, 6, 2], limb),
            C([x - 1, 6, -0.6], [2, 2, 1], joint),  # bony knee
        ]),
        (f"foot_{side}", f"shin_{side}", [x, 1, 1], [-20, 0, z], [
            C([x - 1.5, -1, -2.5], [3, 2, 4], joint),
            C([x - 1.6, -1, -4.5], [1, 1, 2], claw),
            C([x - 0.5, -1, -5], [1, 1, 3], claw),
            C([x + 0.6, -1, -4.5], [1, 1, 2], claw),
            C([x - 0.5, -1, 1.5], [1, 1, 1], claw),
        ]),
    ]


def spike(x, y, z, s, rx, rz):
    """Lock of hair standing on the skull at (x, y, z)."""
    return C([x - s[0] / 2, y, z - s[2] / 2], s, hair, rot=[rx, 0, rz], piv=[x, y, z])


bones = [
    ("root", None, [0, 0, 0], None, []),
    ("body", "root", [0, 14, 1], None, [
        C([-3, 13, -1], [6, 3, 4], skin),
        C([-3, 13.5, -1], [6, 2, 4], belt, 0.3),
    ]),
    ("cloth_front", "body", [0, 14.5, -1.2], [-8, 0, 0], [C([-2.5, 6.5, -1.7], [5, 8, 1], cloth)]),
    ("cloth_back", "body", [0, 14.5, 3.2], [8, 0, 0], [C([-2.5, 7.5, 2.7], [5, 7, 1], cloth)]),
    ("torso", "body", [0, 15.5, 1], [26, 0, 0], [
        C([-2.5, 15, -0.5], [5, 5, 3], belly),
        C([-4, 20, -1.5], [8, 7, 5], chest),
        *[C([-0.5, y, z], [1, 1, 1], spine) for y, z in ((16.5, 2.3), (18.5, 2.3), (20.5, 3.2), (22.5, 3.2), (24.5, 3.2))],
    ]),
    ("neck", "torso", [0, 26.5, 0], [-18, 0, 0], [C([-1.5, 25.5, -1.5], [3, 4, 3], joint)]),
    ("head", "neck", [0, 28.5, -0.5], None, [
        C([-3.5, 28.5, -5], [7, 6, 7], head),
        C([-2.5, 27.6, -5.1], [5, 1, 3], teeth),
        C([-2.6, 27, -5.2], [1, 2, 1], fang, -0.15),
        C([1.6, 27, -5.2], [1, 2, 1], fang, -0.15),
        C([-0.5, 30, -5.6], [1, 1, 1], skin),                                     # flat nose
        spike(-2.6, 33.6, -3.8, [1, 4, 1], 22, -38), spike(-0.9, 34, -4, [1, 5, 1], 20, -10),
        spike(0.9, 33.8, -4, [1, 4, 1], 26, 14), spike(2.6, 33.6, -3.8, [1, 5, 1], 18, 36),
        spike(-2.4, 33.5, -1.8, [2, 5, 2], -8, -34), spike(0, 33.5, -1.8, [2, 6, 2], -6, 4),
        spike(2.4, 33.5, -1.8, [2, 5, 2], -10, 32), spike(-1.5, 33.2, 0.6, [2, 6, 2], -42, -18),
        spike(1.5, 33.2, 0.6, [2, 6, 2], -38, 20), spike(-2.6, 32.4, 1.2, [2, 4, 2], -70, -34),
        spike(2.6, 32.4, 1.2, [2, 4, 2], -70, 34), spike(0, 31.6, 1.6, [2, 5, 2], -85, 0),
        spike(-1.8, 30.4, 1.6, [2, 3, 2], -120, -12), spike(1.8, 30.4, 1.6, [2, 3, 2], -120, 12),
    ]),
    ("jaw", "head", [0, 28.5, -1], [24, 0, 0], [
        C([-2.5, 26.8, -4.8], [5, 1, 5], jaw),
        C([-2.4, 27.5, -4.8], [1, 1.5, 1], fang, -0.15),
        C([1.4, 27.5, -4.8], [1, 1.5, 1], fang, -0.15),
    ]),
    ("left_ear", "head", [3.3, 31, -1.5], [0, 25, -28], [
        C([3, 30, -2], [3, 2, 1], ear), C([6, 30.5, -2], [2, 1, 1], ear, -0.1)]),
    ("right_ear", "head", [-3.3, 31, -1.5], [0, -25, 28], [
        C([-6, 30, -2], [3, 2, 1], ear), C([-8, 30.5, -2], [2, 1, 1], ear, -0.1)]),
    *arm("r", True), *arm("l", True), *arm("r", False), *arm("l", False),
    *leg("r"), *leg("l"),
]


# ---------------------------------------------------------------- animations (added to the rest pose)
TAU = 2 * math.pi


def s(p, k=1, ph=0.0):
    return math.sin(TAU * k * p + ph)


def idle():
    L, S = 2.4, 16
    rot = lambda fn: {"rotation": sampled(L, S, fn)}
    return {"loop": True, "animation_length": L, "bones": {
        "torso": rot(lambda p: [2.5 * s(p), 0, 0]),
        "neck": rot(lambda p: [-2 * s(p, 1, 0.5), 0, 2.5 * s(p, 1, 1.0)]),
        "jaw": rot(lambda p: [4 * s(p, 2), 0, 0]),
        "left_ear": rot(lambda p: [0, 0, -5 * max(0.0, s(p, 3))]),
        "right_ear": rot(lambda p: [0, 0, 5 * max(0.0, s(p, 3, 1.5))]),
        "arm_ur": rot(lambda p: [3 * s(p, 1, 0.8), 0, 2 * s(p)]),
        "arm_ul": rot(lambda p: [3 * s(p, 1, 1.4), 0, -2 * s(p)]),
        "fore_ur": rot(lambda p: [-5 * s(p, 1, 1.6), 0, 0]),
        "fore_ul": rot(lambda p: [-5 * s(p, 1, 2.2), 0, 0]),
        "arm_lr": rot(lambda p: [4 * s(p, 1, 2.4), 0, 0]),
        "arm_ll": rot(lambda p: [4 * s(p, 1, 3.0), 0, 0]),
        "dagger_r": rot(lambda p: [6 * s(p, 2), 0, 0]),
        "dagger_l": rot(lambda p: [6 * s(p, 2, 2.0), 0, 0]),
        "cloth_front": rot(lambda p: [-2 * s(p), 0, 0]),
        "cloth_back": rot(lambda p: [2 * s(p), 0, 0]),
    }}


def walk():
    # Quick prowl: long strides with the torso low, the two pairs of arms swinging against each other.
    L, S = 0.6, 12
    rot = lambda fn: {"rotation": sampled(L, S, fn)}
    c = lambda p: math.cos(TAU * p)
    return {"loop": True, "animation_length": L, "bones": {
        "body": {"position": sampled(L, S, lambda p: [0, 0.6 * s(p, 2, 1.57), 0])},
        "leg_r": rot(lambda p: [34 * s(p), 0, 0]),
        "leg_l": rot(lambda p: [-34 * s(p), 0, 0]),
        "shin_r": rot(lambda p: [30 * max(0.0, -c(p)), 0, 0]),
        "shin_l": rot(lambda p: [30 * max(0.0, c(p)), 0, 0]),
        "foot_r": rot(lambda p: [-20 * s(p), 0, 0]),
        "foot_l": rot(lambda p: [20 * s(p), 0, 0]),
        "torso": rot(lambda p: [8 + 2 * s(p, 2), 6 * s(p), 0]),
        "neck": rot(lambda p: [-8 - 2 * s(p, 2), -6 * s(p), 0]),
        "jaw": rot(lambda p: [4 * s(p, 2), 0, 0]),
        "arm_ur": rot(lambda p: [-22 * s(p), 0, 0]),
        "arm_ul": rot(lambda p: [22 * s(p), 0, 0]),
        "fore_ur": rot(lambda p: [-8 - 8 * s(p), 0, 0]),
        "fore_ul": rot(lambda p: [-8 + 8 * s(p), 0, 0]),
        "arm_lr": rot(lambda p: [14 * s(p), 0, 0]),
        "arm_ll": rot(lambda p: [-14 * s(p), 0, 0]),
        "cloth_front": rot(lambda p: [-10 - 8 * s(p, 2), 0, 0]),
        "cloth_back": rot(lambda p: [12 + 8 * s(p, 2), 0, 0]),
    }}


def poses(length, loop, times, table):
    """{bone: [value per time]} -> animation; a value is an [x, y, z] rotation."""
    return {"loop": loop, "animation_length": length, "bones": {
        bone: {"rotation": keyed(list(zip(times, values)))} for bone, values in table.items()}}


O = [0, 0, 0]


def attack():
    # Normal slash (0.3 s: the swing lasts 6 ticks): the right dagger goes up and cuts down across.
    return poses(0.3, False, (0.0, 0.08, 0.18, 0.3), {
        "torso": [O, [-4, -14, 0], [12, 20, 0], O],
        "neck": [O, [4, 14, 0], [-12, -20, 0], O],
        "arm_lr": [O, [-85, 0, 25], [-35, 0, -20], O],
        "fore_lr": [O, [-10, 0, 0], [55, 0, 0], O],
        "dagger_r": [O, [-10, 0, 0], [30, 0, 0], O],
        "arm_ur": [O, [15, 0, 10], [-20, 0, 0], O],
        "arm_ul": [O, [-15, 0, 0], [20, 0, -8], O],
        "jaw": [O, [12, 0, 0], [-8, 0, 0], O],
    })


def silk_spit():
    # 0.4 s until the spit (tick 8), held: rears back with the arms open, then whips the head forward, mouth wide open.
    return poses(0.45, "hold_on_last_frame", (0.0, 0.25, 0.38, 0.45), {
        "torso": [O, [-28, 0, 0], [14, 0, 0], [12, 0, 0]],
        "neck": [O, [-16, 0, 0], [4, 0, 0], [2, 0, 0]],
        "jaw": [O, [-18, 0, 0], [28, 0, 0], [26, 0, 0]],
        "arm_ur": [O, [10, 0, 40], [45, 0, 30], [42, 0, 30]],
        "arm_ul": [O, [10, 0, -40], [45, 0, -30], [42, 0, -30]],
        "arm_lr": [O, [10, 0, 20], [30, 0, 15], [28, 0, 15]],
        "arm_ll": [O, [10, 0, -20], [30, 0, -15], [28, 0, -15]],
        "cloth_front": [O, [-8, 0, 0], O, O],
    })


def leap():
    # Held in the air: legs tucked, the four arms raised over the head ready to cut.
    return poses(0.3, "hold_on_last_frame", (0.0, 0.15, 0.3), {
        "torso": [[12, 0, 0], [4, 0, 0], [10, 0, 0]],
        "neck": [O, [-10, 0, 0], [-14, 0, 0]],
        "jaw": [[26, 0, 0], [18, 0, 0], [22, 0, 0]],
        "arm_ur": [[42, 0, 30], [-95, 0, 12], [-115, 0, 12]],
        "arm_ul": [[42, 0, -30], [-95, 0, -12], [-115, 0, -12]],
        "arm_lr": [[28, 0, 15], [-55, 0, 20], [-70, 0, 20]],
        "arm_ll": [[28, 0, -15], [-55, 0, -20], [-70, 0, -20]],
        "leg_r": [O, [-45, 0, 0], [-35, 0, 0]], "leg_l": [O, [-20, 0, 0], [-10, 0, 0]],
        "shin_r": [O, [50, 0, 0], [35, 0, 0]], "shin_l": [O, [55, 0, 0], [40, 0, 0]],
        "foot_r": [O, [20, 0, 0], [15, 0, 0]], "foot_l": [O, [20, 0, 0], [15, 0, 0]],
        "cloth_front": [O, [-30, 0, 0], [20, 0, 0]], "cloth_back": [O, [35, 0, 0], [50, 0, 0]],
    })


def flurry():
    # Four-armed flurry: the cuts land at 0.1, 0.6 and 1.1 s (ticks 2, 12 and 22). First the claws, then the daggers
    # crossing, last the four arms at once.
    T = (0.0, 0.1, 0.25, 0.45, 0.6, 0.75, 0.95, 1.1, 1.25, 1.4)
    up_r, up_l, down_r, down_l = [-110, 0, 12], [-110, 0, -12], [-20, 0, -30], [-20, 0, 30]
    lo_r, lo_l, cut_r, cut_l = [-20, 0, 60], [-20, 0, -60], [-55, 0, -30], [-55, 0, 30]
    return poses(1.4, False, T, {
        "torso": [[8, 0, 0], [26, 0, 0], [20, 0, 0], [-4, -18, 0], [18, 14, 0], [14, 10, 0], [-14, 0, 0], [30, 0, 0],
                  [24, 0, 0], O],
        "neck": [[-12, 0, 0], [-24, 0, 0], [-18, 0, 0], [4, 18, 0], [-18, -14, 0], [-14, -10, 0], [8, 0, 0], [-28, 0, 0],
                 [-22, 0, 0], O],
        "jaw": [[22, 0, 0], [-6, 0, 0], O, [18, 0, 0], [-6, 0, 0], O, [26, 0, 0], [-10, 0, 0], O, O],
        "arm_ur": [up_r, down_r, [-10, 0, -10], O, [20, 0, 10], [10, 0, 10], up_r, down_r, down_r, O],
        "arm_ul": [up_l, down_l, [-10, 0, 10], O, [20, 0, -10], [10, 0, -10], up_l, down_l, down_l, O],
        "fore_ur": [O, [20, 0, 0], [10, 0, 0], O, O, O, [-15, 0, 0], [25, 0, 0], [20, 0, 0], O],
        "fore_ul": [O, [20, 0, 0], [10, 0, 0], O, O, O, [-15, 0, 0], [25, 0, 0], [20, 0, 0], O],
        "arm_lr": [[-60, 0, 20], [-10, 0, 10], O, lo_r, cut_r, cut_r, lo_r, cut_r, cut_r, O],
        "arm_ll": [[-60, 0, -20], [-10, 0, -10], O, lo_l, cut_l, cut_l, lo_l, cut_l, cut_l, O],
        "fore_lr": [O, O, O, [10, 0, 0], [45, 0, 0], [40, 0, 0], [10, 0, 0], [50, 0, 0], [45, 0, 0], O],
        "fore_ll": [O, O, O, [10, 0, 0], [45, 0, 0], [40, 0, 0], [10, 0, 0], [50, 0, 0], [45, 0, 0], O],
    })


def throw():
    # 0.4 s wind-up (tick 8): the right dagger goes behind the head and flies; the hand is empty until the end, when it
    # draws another one.
    anim = poses(0.65, False, (0.0, 0.28, 0.4, 0.5, 0.65), {
        "torso": [O, [-12, -26, 0], [14, 22, 0], [12, 16, 0], O],
        "neck": [O, [12, 26, 0], [-14, -22, 0], [-12, -16, 0], O],
        "arm_lr": [O, [-125, 0, 25], [-60, 0, -15], [-25, 0, -15], O],
        "fore_lr": [O, [-20, 0, 0], [65, 0, 0], [55, 0, 0], O],
        "dagger_r": [O, [-30, 0, 0], [20, 0, 0], [20, 0, 0], O],
        "arm_ll": [O, [-30, 0, 0], [25, 0, -15], [20, 0, -10], O],
        "arm_ul": [O, [-30, 0, 0], [20, 0, -10], [15, 0, 0], O],
        "arm_ur": [O, [25, 0, 15], [-10, 0, 0], O, O],
        "jaw": [O, [10, 0, 0], [-8, 0, 0], O, O],
    })
    anim["bones"]["dagger_r"]["scale"] = keyed([(0.0, [1, 1, 1]), (0.39, [1, 1, 1]), (0.4, [0, 0, 0]), (0.6, [0, 0, 0]),
                                                (0.65, [1, 1, 1])])
    return anim


def write(path, animations):
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump({"format_version": "1.8.0", "animations": animations}, f, indent="\t")
        f.write("\n")
    print(f"{path}: {', '.join(animations)}")


def main():
    build(bones, "geometry.chitine", GEO, TEX, GLOW, 64, (4, 3.5, 1.25))
    write(ANIM, {"idle": idle(), "walk": walk(), "attack": attack(), "silk_spit": silk_spit(), "leap": leap(),
                 "flurry": flurry(), "throw": throw()})
    # The thrown dagger, the same as the ones in its hands, centred on the entity (z from -4.5 to 4.5 around the pivot).
    centre = dagger_cubes(0, 0, 3.5)
    build([("dagger", None, [0, 0, 0], None, centre)], "geometry.chitine_dagger", DAGGER_GEO, DAGGER_TEX, None, 32,
          (1.5, 1.5, 0))
    write(DAGGER_ANIM, {"spin": {"loop": True, "animation_length": 0.4, "bones": {"dagger": {
        "rotation": keyed([(0.0, O), (0.1, [90, 0, 0]), (0.2, [180, 0, 0]), (0.3, [270, 0, 0]), (0.4, [360, 0, 0])])}}}})


if __name__ == "__main__":
    main()
