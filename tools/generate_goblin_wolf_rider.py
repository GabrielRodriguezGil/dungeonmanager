# Generates the goblin wolf rider (fase 23a) for GeckoLib:
#   geo/entity/goblin_wolf_rider.geo.json, textures/entity/goblin_wolf_rider(_glowmask).png
#   animations/entity/goblin_wolf_rider.animation.json (idle, walk, attack, pierce, charge_windup, charge, stunned,
#   howl) and the Pack Fury effect icon (textures/mob_effect/pack_fury.png).
# Usage (from the project root):  python tools/generate_goblin_wolf_rider.py
# Reference: goblin_wolf_rider.webp (reference image in the Obsidian vault, Adjuntos/). A goblin with a spear (red streamers), a spiked shoulder pad, a
# ragged red cape and a black topknot, riding a big grey wolf with shaggy shoulders and an open, toothy mouth.
# One single model (wolf + rider), facing north (-z) like the other goblins.
# Bones:
#   root > wolf_body > (wolf_neck > wolf_head > wolf_jaw), (wolf_tail > wolf_tail_tip), rider
#   root > wolf_leg_fl/fr/bl/br > wolf_leg_*_lower (knees and hocks bend in the trot)
#   rider > head (+ left_ear, right_ear), right_arm > spear, left_arm > shoulder_pad, cape, right_leg, left_leg
# Rotation convention (GeckoLib flips X and Y): a positive X lowers the front of a bone and raises its back; a hanging
# limb swings forward with a negative X. The "head" bone is the goblin's (it follows the look direction).
import json, math, os, random, struct, zlib

ROOT = "src/main/resources/assets/dungeonmanager"
GEO = f"{ROOT}/geo/entity/goblin_wolf_rider.geo.json"
TEX = f"{ROOT}/textures/entity/goblin_wolf_rider.png"
GLOW = f"{ROOT}/textures/entity/goblin_wolf_rider_glowmask.png"
ANIM = f"{ROOT}/animations/entity/goblin_wolf_rider.animation.json"
FURY_ICON = f"{ROOT}/textures/mob_effect/pack_fury.png"

rng = random.Random(2323)


def h(c):
    return tuple(int(c[i:i + 2], 16) for i in (1, 3, 5)) + (255,)


def sh(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c[:3]) + (255,)


def n(c, a=0.05):
    return sh(c, rng.uniform(1 - a, 1 + a))


CLEAR = (0, 0, 0, 0)
# goblin
SKIN, SKIN_D, SKIN_DD, SKIN_L = h("#7DB83F"), h("#5E9130"), h("#416A20"), h("#9AD05A")
EAR_IN = h("#C08A5E")
EYE, EYE_C = h("#E8C03A"), h("#FFF0A0")
MOUTH, TOOTH = h("#2A1A12"), h("#E8E0C8")
HAIR, HAIR_L = h("#1C1A1E"), h("#34303A")
LEATHER, LEATHER_D, LEATHER_L = h("#6B4A2E"), h("#4A311E"), h("#87603C")
IRON, IRON_D, IRON_L = h("#9A9A9C"), h("#5E5E62"), h("#CDCDCF")
CAPE, CAPE_D, CAPE_L = h("#8E1E1E"), h("#5E1212"), h("#AE3030")
WOOD, WOOD_D = h("#6A4526"), h("#4A2F18")
# wolf
FUR, FUR_D, FUR_DD, FUR_L = h("#8C8B87"), h("#6A6965"), h("#4A4946"), h("#B4B2AC")
FUR_DDD, BELLY = h("#34332F"), h("#D6D2C8")
FUR_RAMP = [FUR_DDD, FUR_DD, FUR_D, FUR, FUR_L, BELLY]
BLANKET, BLANKET_D = h("#7A2A1E"), h("#4E1A12")
CLAW, NOSE = h("#2B2826"), h("#1A1818")
GUM, TONGUE, FANG = h("#6E1E22"), h("#C24E58"), h("#F0EADA")
WEYE, WPUPIL = h("#F4F2E4"), h("#3A3A30")


# ---------------------------------------------------------------- painters: (face, x, y, w, h) -> colour | (colour, glow)
def strand(x, y):
    """Fixed fur pattern: -1 dark strand, +1 light strand, 0 plain (locks of fur two pixels long)."""
    k = (x * 7 + (y // 2) * 13 + (x // 3) * 5) % 9
    return -1 if k in (0, 4) else 1 if k == 2 else 0


def tone(level, x, y, a=0.05):
    return n(FUR_RAMP[max(0, min(len(FUR_RAMP) - 1, level + strand(x, y)))], a)


def fur_shade(dark):
    """Body fur: darker saddle on the back, grey flanks, pale underside."""
    def paint(face, x, y, w, hh):
        if face == "up":
            return tone(1 + dark, x, y)
        if face == "down":
            return tone(4, x, y)
        t = y / max(1, hh - 1)
        return tone((1 if t < 0.25 else 2 if t < 0.5 else 3 if t < 0.8 else 4) + dark, x, y)
    return paint


fur = fur_shade(0)
fur_dark = fur_shade(-1)


def tuft(face, x, y, w, hh):
    if face == "down":
        return tone(2, x, y)
    if face == "up":
        return tone(3 if (x + y) % 3 else 4, x, y, 0.08)
    if y == 0 and x % 2 == 0 or y == 1 and x % 4 == 0:
        return CLEAR  # spiky locks
    return tone(2 if y < hh // 2 else 3, x, y, 0.08)


def shaggy(face, x, y, w, hh):
    if face in ("up", "down"):
        return tone(4, x, y)
    if y == hh - 1 and x % 2 or y == hh - 2 and x % 4 == 1:
        return CLEAR  # hanging fringe
    return tone(4 if y < hh - 2 else 3, x, y, 0.06)


def tail_tip(face, x, y, w, hh):
    if face == "up":
        return tone(2, x, y)
    if face == "south" and (x + y) % 2:
        return CLEAR  # brush tip
    return tone(4 if face != "down" else 3, x, y)


def leg(face, x, y, w, hh):
    if face == "up":
        return tone(2, x, y)
    if face == "down":
        return n(CLAW)
    if face == "north" and x == w // 2 and y < hh - 1:
        return tone(1, x, y)  # dark line down the front
    return tone(2 if y < 2 else 3, x, y)


def paw(face, x, y, w, hh):
    if face == "down":
        return n(CLAW)
    if face == "up":
        return tone(4, x, y)
    if face == "north":
        if y == hh - 1:
            return CLAW if x % 2 == 0 else n(FUR_DD)  # claws
        if x % 2 == 1:
            return n(FUR_D)  # gaps between the toes
    return tone(3, x, y)


def wolf_head(face, x, y, w, hh):
    if face == "up":
        return tone(1, x, y)
    if face == "down":
        return tone(4, x, y)
    if face == "south":
        return tone(2, x, y)
    if face != "north":  # sides: dark line from the eye back, pale cheeks
        if y == 2 and x < w - 1:
            return n(FUR_DD)
        return tone(1 if y < 2 else 2 if y < 4 else 4, x, y)
    mid = abs(x - (w - 1) / 2) <= 0.5 + (w % 2 == 1) * 0.5
    if y == 2 and x in (1, w - 2):
        return WEYE, True
    if y == 2 and x in (2, w - 3):
        return WPUPIL, True
    if y == 1 and not mid:
        return n(FUR_DDD)  # angry brow
    if y <= 1 and mid:
        return n(FUR_DD)  # widow's peak
    if y == 3 and x in (1, 2, w - 3, w - 2):
        return n(FUR_DD)  # tear marks under the eyes
    return tone(4 if y >= 4 else 2, x, y)


def brow(face, x, y, w, hh):
    if face == "down":
        return n(FUR_DDD)
    return tone(1, x, y)


def snout(face, x, y, w, hh):
    if face == "down":
        return n(GUM)
    if face == "up":
        return tone(2 if x == w // 2 else 3, x, y)  # darker bridge
    if y == hh - 1:
        return n(NOSE)  # black lips
    if face in ("east", "west") and y == hh - 2 and x % 2:
        return n(FUR_DD)  # whisker spots
    return tone(4, x, y)


def nose(face, x, y, w, hh):
    if face == "up" and x == 1:
        return n(h("#5A5654"))  # wet highlight
    if face == "north" and y == hh - 1 and x in (0, w - 1):
        return n(h("#050505"))  # nostrils
    return n(NOSE, 0.05)


def teeth(face, x, y, w, hh):
    if face == "up":
        return CLEAR
    if face == "down":
        return FANG if (x + y) % 2 == 0 else CLEAR
    return FANG if x % 2 == 0 else CLEAR


def fang(face, x, y, w, hh):
    return n(FANG if y < hh - 1 or face in ("up", "down") else h("#FFFFFF"), 0.03)


def jaw(face, x, y, w, hh):
    if face == "up":  # inside of the open mouth, between two rows of teeth
        if x in (0, w - 1):
            return FANG if y % 2 == 0 else n(GUM)
        return n(GUM, 0.08)
    if face == "down":
        return tone(4, x, y)
    if y == 0:
        return FANG if x % 2 == 0 else n(NOSE)
    return tone(4, x, y)


def tongue(face, x, y, w, hh):
    if face == "up" and x == w // 2:
        return n(h("#9A3440"))  # centre crease
    return n(TONGUE, 0.06)


def wolf_ear(face, x, y, w, hh):
    if face == "north":
        if x in (0, w - 1) or y == 0:
            return tone(2, x, y)
        return n(GUM if y > 1 else FUR_DD, 0.08)  # inner ear
    return tone(1, x, y)


def blanket(face, x, y, w, hh):
    if face == "up":
        return CLEAR
    if face == "down":
        return n(BLANKET_D)
    if y == hh - 1 and (x * 5) % 3 == 0:
        return CLEAR  # frayed edge
    if y == hh - 2 or (x % 4 == 0 and y < hh - 2):
        return n(BLANKET_D, 0.06)  # stripes
    return n(BLANKET, 0.08)


def collar(face, x, y, w, hh):
    if face in ("north", "south"):
        return CLEAR
    if y == hh // 2 and x % 3 == 1:
        return IRON_L  # studs
    return n(LEATHER_D if y in (0, hh - 1) else LEATHER, 0.07)


def leather(face, x, y, w, hh):
    if face in ("east", "west", "north", "south") and y in (0, hh - 1):
        return n(LEATHER_D)
    if (x * 7 + y * 3) % 11 == 0:
        return n(LEATHER_L)  # wear
    return n(LEATHER, 0.07)


def girth(face, x, y, w, hh):
    if face in ("north", "south"):
        return CLEAR
    if face in ("east", "west") and y == hh - 3 and x == w // 2:
        return IRON_L  # buckle
    return n(LEATHER_D, 0.07)


def gob_head(face, x, y, w, hh):
    if face == "up":
        return n(HAIR, 0.1)
    if face == "down":
        return n(SKIN_D)
    if face == "south":
        return n(HAIR if y < 4 else SKIN_D, 0.08)
    if face != "north":
        return n(HAIR if y == 0 else SKIN_D if y == 1 else SKIN, 0.06)
    if y == 0:
        return n(HAIR)
    if y == 2 and x in (1, 2, 5, 6):
        return n(SKIN_DD)  # brows
    if y == 3 and x in (1, 2, 5, 6):
        return EYE_C if x in (2, 5) else EYE
    if y == 5 and 1 <= x <= 6:
        return TOOTH if x in (2, 5) else MOUTH  # snarl
    return n(SKIN_L if 3 <= x <= 4 and y in (3, 4) else SKIN, 0.05)


def gob_nose(face, x, y, w, hh):
    return n(SKIN_L if face == "up" else SKIN, 0.05)


def hair(face, x, y, w, hh):
    return n(HAIR_L if (x + y) % 3 == 0 else HAIR, 0.1)


def gob_ear(face, x, y, w, hh):
    if face == "north" and 0 < x < w - 1:
        return n(EAR_IN, 0.05)
    return n(SKIN, 0.06)


def vest(face, x, y, w, hh):
    if face == "up":
        return n(SKIN_D)
    if face == "down":
        return n(LEATHER_D)
    if face == "north" and y == 0 and 2 <= x <= 3:
        return n(SKIN)  # neckline
    if face == "north" and x == w // 2 and y % 2:
        return IRON  # lacing rings
    return leather(face, x, y, w, hh)


def belt(face, x, y, w, hh):
    if face in ("up", "down"):
        return CLEAR
    if face == "north" and w // 2 - 1 <= x <= w // 2:
        return IRON_L if y == 0 else IRON
    return n(LEATHER_D, 0.06)


def gob_arm(face, x, y, w, hh):
    if face == "up":
        return n(SKIN_D)
    if face == "down":
        return n(SKIN_DD)
    if hh - 4 <= y <= hh - 2:
        return n(LEATHER if y != hh - 3 else LEATHER_D, 0.06)  # bracer
    return n(SKIN, 0.06)


def thigh(face, x, y, w, hh):
    return n(LEATHER_D if face == "down" else LEATHER, 0.08)


def boot(face, x, y, w, hh):
    if face == "north" and y == hh - 1:
        return n(SKIN_DD)
    return n(LEATHER_D if y < 1 else h("#3A2616"), 0.08)


def pauldron(face, x, y, w, hh):
    if face == "down":
        return n(LEATHER_D)
    if (x + y) % 4 == 0:
        return IRON_L
    return n(IRON if face == "up" else IRON_D, 0.08)


def spike(face, x, y, w, hh):
    return n(IRON_L if face == "up" or y == 0 else IRON, 0.05)


def cape(face, x, y, w, hh):
    if face in ("up", "down"):
        return n(CAPE_D)
    if y >= hh - 3 and rng.random() < (0.6 if y == hh - 1 else 0.25):
        return CLEAR  # torn hem
    if face == "south" and (x + 2 * y) % 7 == 0:
        return n(CAPE_L)
    return n(CAPE_D if x in (0, w - 1) else CAPE, 0.08)


def shaft(face, x, y, w, hh):
    return n(WOOD_D if (x + y) % 5 == 0 else WOOD, 0.07)


def spearhead(face, x, y, w, hh):
    if face in ("up", "east", "west"):
        return n(IRON_L if (x + y) % 3 == 0 else IRON, 0.05)
    return n(IRON_D, 0.05)


def binding(face, x, y, w, hh):
    return n(CAPE_D if (x + y) % 2 else LEATHER_D, 0.05)


def banner(face, x, y, w, hh):
    if face in ("up", "down", "north", "south"):
        return n(CAPE_D)
    if y >= hh - 2 and rng.random() < 0.45:
        return CLEAR  # tattered streamer
    return n(CAPE_L if y == 0 else CAPE, 0.1)


def C(o, s, p, inf=0, rot=None, piv=None):
    return {"o": o, "s": s, "p": p, "inf": inf, "rot": rot, "piv": piv}


def leg_bones(side, cx):
    """Two bones per leg (upper + lower) so the trot can bend the knees and hocks."""
    f, b = f"wolf_leg_f{side}", f"wolf_leg_b{side}"
    out = 1 if cx > 0 else 0  # fluff on the outer side
    return [
        (f, "root", [cx, 12, -6], None, [
            C([cx - 2, 6, -8.5], [4, 7, 4], fur),                                      # shoulder / forearm
            C([cx - 2 + 3 * out, 7, -6], [1, 4, 2], tuft),                             # elbow fluff
        ]),
        (f + "_lower", f, [cx, 6.5, -6.5], None, [
            C([cx - 1.5, 2, -7.75], [3, 5, 3], leg),
            C([cx - 1.75, 0, -9], [3.5, 2, 4], paw),
        ]),
        (b, "root", [cx, 13, 5], None, [
            C([cx - 2.25, 6.5, 2.5], [4.5, 7.5, 6], fur),                              # haunch
            C([cx - 2.25 + 3.5 * out, 6, 4], [1, 3, 4], tuft),                         # breeches
        ]),
        (b + "_lower", b, [cx, 7, 7], None, [
            C([cx - 1.5, 2, 6], [3, 5.5, 3], leg),
            C([cx - 1.75, 0, 5], [3.5, 2, 4], paw),
        ]),
    ]


bones = [
    ("root", None, [0, 0, 0], None, []),
    # ------------------------------------------------------------------ wolf
    ("wolf_body", "root", [0, 13, 0], None, [
        C([-4.5, 9, -3], [9, 9, 12], fur),                     # back half
        C([-5, 8, -10], [10, 11, 8], fur),                     # deep chest
        C([-4, 6.5, -11], [8, 7, 2], shaggy),                  # chest ruff
        C([-4.5, 18, -10], [9, 3, 4], tuft, rot=[-35, 0, 0], piv=[0, 18, -8]),      # shoulder mane, in layers
        C([-4, 18.5, -7], [8, 3, 4], tuft, rot=[-30, 0, 0], piv=[0, 18.5, -5]),
        C([-3, 18, -4], [6, 2, 3], tuft, rot=[-25, 0, 0], piv=[0, 18, -2.5]),
        C([-6.5, 11, -10], [2, 7, 7], tuft, rot=[0, 0, 12], piv=[-5, 18, -6.5]),   # shaggy shoulders
        C([4.5, 11, -10], [2, 7, 7], tuft, rot=[0, 0, -12], piv=[5, 18, -6.5]),
        C([-2, 18, 5.5], [4, 2, 3], tuft, rot=[-20, 0, 0], piv=[0, 18, 7]),        # ridge behind the saddle
        C([-5, 12, 5], [1, 5, 4], tuft),                       # hip fur
        C([4, 12, 5], [1, 5, 4], tuft),
        C([-4, 7, -9], [8, 1, 8], shaggy),                     # belly fringe
        C([-3.5, 8, -1], [7, 1, 6], shaggy),
        C([-5.5, 15, -2.5], [11, 3, 8], blanket, 0.05),        # saddle blanket
        C([-5, 17, -2], [10, 2, 7], leather, 0.1),             # saddle
        C([-3, 19, 4], [6, 2, 1], leather),                    # cantle
        C([-1, 19, -2], [2, 2, 1], leather),                   # horn
        C([-4.5, 9, 0], [9, 9, 2], girth, 0.25),               # girth strap
    ]),
    ("wolf_neck", "wolf_body", [0, 15, -9], [-18, 0, 0], [
        C([-3.5, 11, -14], [7, 8, 6], fur),
        C([-4, 9.5, -13.5], [8, 4, 4], shaggy),                # throat ruff
        C([-3.5, 18, -14], [7, 3, 5], tuft, rot=[-35, 0, 0], piv=[0, 18, -11.5]),
        C([-4.5, 12, -13.5], [1, 6, 4], tuft),
        C([3.5, 12, -13.5], [1, 6, 4], tuft),
        C([-3.5, 12, -12], [7, 7, 1], collar, 0.35),
        C([-4.5, 15, -12], [1, 1, 1], spike),                  # collar studs
        C([3.5, 15, -12], [1, 1, 1], spike),
        C([-0.5, 19, -12], [1, 1, 1], spike),
    ]),
    ("wolf_head", "wolf_neck", [0, 16, -13], [12, 0, 0], [
        C([-4.5, 13, -19], [9, 8, 7], wolf_head),
        C([-5, 19, -19.75], [10, 1.5, 1.5], brow),             # heavy brow over the eyes
        C([-3, 13, -25], [6, 3.5, 6], snout),
        C([-2.5, 16.5, -24], [5, 1, 5], fur_dark),             # nose bridge
        C([-1.5, 15.5, -26], [3, 2, 1.5], nose),
        C([-2.5, 12, -24.5], [5, 1, 5], teeth),
        C([-2.75, 11, -24.75], [1, 2, 1], fang),               # upper canines
        C([1.75, 11, -24.75], [1, 2, 1], fang),
        C([-5.5, 12, -18], [1.5, 6, 5], tuft, rot=[0, 0, 15], piv=[-4.5, 18, -15.5]),    # cheek ruffs
        C([4, 12, -18], [1.5, 6, 5], tuft, rot=[0, 0, -15], piv=[4.5, 18, -15.5]),
        C([1.25, 20.5, -16.5], [3, 3, 1.5], wolf_ear, rot=[-10, 0, 12], piv=[2.75, 21, -15.75]),
        C([1.75, 23.5, -16.25], [2, 2, 1], wolf_ear, rot=[-10, 0, 12], piv=[2.75, 21, -15.75]),
        C([-4.25, 20.5, -16.5], [3, 3, 1.5], wolf_ear, rot=[-10, 0, -12], piv=[-2.75, 21, -15.75]),
        C([-3.75, 23.5, -16.25], [2, 2, 1], wolf_ear, rot=[-10, 0, -12], piv=[-2.75, 21, -15.75]),
    ]),
    ("wolf_jaw", "wolf_head", [0, 13, -18.5], [18, 0, 0], [
        C([-2.5, 11, -24.5], [5, 2, 6], jaw),
        C([-1.5, 12.5, -24], [3, 1, 5.5], tongue),
        C([-2.25, 13, -24.25], [1, 1.5, 1], fang),             # lower canines
        C([1.25, 13, -24.25], [1, 1.5, 1], fang),
        C([-3, 10, -21.5], [6, 1.5, 3.5], shaggy),             # chin fur
    ]),
    ("wolf_tail", "wolf_body", [0, 16, 9], [-15, 0, 0], [
        C([-2, 13.5, 9], [4, 4, 5], fur_dark),
        C([-1.5, 17, 9.5], [3, 1, 4], tuft),
    ]),
    ("wolf_tail_tip", "wolf_tail", [0, 15.5, 13.5], [-10, 0, 0], [
        C([-2.25, 13.25, 13.5], [4.5, 4.5, 4], tuft),
        C([-1.5, 14, 17.5], [3, 3, 3], tail_tip),
        C([-0.75, 14.75, 20.5], [1.5, 1.5, 1.5], tail_tip),
    ]),
    *leg_bones("l", 3),
    *leg_bones("r", -3),
    # ------------------------------------------------------------------ goblin
    ("rider", "wolf_body", [0, 19, 1], None, [
        C([-3, 19, -1], [6, 6, 4], vest),
        C([-3.5, 19, -1.5], [7, 2, 5], belt),
    ]),
    ("head", "rider", [0, 25, 1], None, [
        C([-4, 25, -2], [8, 7, 7], gob_head),
        C([-1, 26, -4], [2, 3, 2], gob_nose),
        C([-1.5, 32, 0], [3, 2, 3], hair),                     # topknot
        C([-1, 28, 5], [2, 4, 1], hair),                       # pony tail
    ]),
    ("left_ear", "head", [4, 29, 1], [0, 15, -15], [C([4, 28, 0.5], [6, 2, 1], gob_ear)]),
    ("right_ear", "head", [-4, 29, 1], [0, -15, 15], [C([-10, 28, 0.5], [6, 2, 1], gob_ear)]),
    ("right_arm", "rider", [-4, 24.5, 1], None, [C([-5, 16.5, 0], [2, 8, 2], gob_arm)]),
    ("spear", "right_arm", [-4, 17, 1], None, [
        C([-4.5, 16.5, -17], [1, 1, 28], shaft),
        C([-5, 16, -22], [2, 2, 5], spearhead),
        C([-4.5, 16.5, -24], [1, 1, 2], spearhead),
        C([-4.75, 16.25, -17.5], [1.5, 1.5, 1], binding),
        C([-4.5, 13, -16.5], [1, 3.5, 3], banner),
        C([-4.5, 12, -13], [1, 4.5, 2], banner),
    ]),
    ("left_arm", "rider", [4, 24.5, 1], None, [C([3, 16.5, 0], [2, 8, 2], gob_arm)]),
    ("shoulder_pad", "left_arm", [4, 24.5, 1], None, [
        C([2.5, 22.5, -0.5], [4, 2, 3], pauldron, 0.2),
        C([4, 24.5, 0], [1, 2, 1], spike),
        C([4.5, 24.5, 2], [1, 1.5, 1], spike),
        C([6.5, 23, 0.5], [1, 1, 1], spike),
    ]),
    ("cape", "rider", [0, 25, 3], [20, 0, 0], [C([-3.5, 14, 3], [7, 11, 1], cape)]),
    ("right_leg", "rider", [-3, 19.5, 1], None, [
        C([-7.5, 18, -1], [4, 3, 4], thigh),
        C([-7.5, 12, -2], [3, 6, 3], thigh),
        C([-7.5, 11, -3], [3, 2, 4], boot),
    ]),
    ("left_leg", "rider", [3, 19.5, 1], None, [
        C([3.5, 18, -1], [4, 3, 4], thigh),
        C([4.5, 12, -2], [3, 6, 3], thigh),
        C([4.5, 11, -3], [3, 2, 4], boot),
    ]),
]


# ---------------------------------------------------------------- uv packing, painting, output (as the pyromancer's)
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


def build(bone_list, ident, geo_path, tex_path, glow_path, size, bounds):
    cubes = [c for b in bone_list for c in b[4]]
    while True:
        try:
            pack(cubes, size)
            break
        except RuntimeError:
            size *= 2
    tex, glw = [CLEAR] * size * size, [CLEAR] * size * size
    for c in cubes:
        w, hh, d = (math.floor(v) for v in c["s"])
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
                if c["rot"]:
                    jc["pivot"] = c["piv"]
                    jc["rotation"] = c["rot"]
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


def idle():
    L, S = 2.0, 16
    s = lambda p, k=1, ph=0.0: math.sin(TAU * k * p + ph)
    return {"loop": True, "animation_length": L, "bones": {
        "wolf_body": {"position": sampled(L, S, lambda p: [0, 0.3 * s(p), 0])},
        "wolf_neck": {"rotation": sampled(L, S, lambda p: [2 * s(p, 1, 0.5), 0, 0])},
        "wolf_jaw": {"rotation": sampled(L, S, lambda p: [4 + 4 * s(p, 2), 0, 0])},        # panting
        "wolf_tail": {"rotation": sampled(L, S, lambda p: [2 * s(p), 10 * s(p), 0])},
        "wolf_tail_tip": {"rotation": sampled(L, S, lambda p: [2 * s(p, 1, -0.6), 10 * s(p, 1, -0.9), 0])},
        "rider": {"position": sampled(L, S, lambda p: [0, 0.2 * s(p, 1, 1.0), 0]),
                  "rotation": sampled(L, S, lambda p: [3 + 1.5 * s(p), 0, 0])},
        "right_arm": {"rotation": sampled(L, S, lambda p: [-35 + 2 * s(p, 1, 0.8), 0, 10])},
        "spear": {"rotation": sampled(L, S, lambda p: [15, 0, 0])},
        "left_arm": {"rotation": sampled(L, S, lambda p: [-55 + 2 * s(p, 1, 1.2), 0, -8])},
        "cape": {"rotation": sampled(L, S, lambda p: [4 + 4 * s(p, 1, 2.0), 0, 0])},
        "left_ear": {"rotation": sampled(L, S, lambda p: [0, 0, -3 * s(p, 1, 1.5)])},
        "right_ear": {"rotation": sampled(L, S, lambda p: [0, 0, 3 * s(p, 1, 1.5)])},
    }}


def walk():
    # Trot: diagonal leg pairs (front left + back right), the body bobs twice per stride and the rider bounces a
    # little after it.
    L, S = 0.6, 12
    s = lambda p, k=1, ph=0.0: math.sin(TAU * k * p + ph)
    c = lambda p: math.cos(TAU * p)
    swing = 34
    return {"loop": True, "animation_length": L, "bones": {
        "wolf_leg_fl": {"rotation": sampled(L, S, lambda p: [swing * s(p), 0, 0])},
        "wolf_leg_br": {"rotation": sampled(L, S, lambda p: [swing * s(p), 0, 0])},
        "wolf_leg_fr": {"rotation": sampled(L, S, lambda p: [-swing * s(p), 0, 0])},
        "wolf_leg_bl": {"rotation": sampled(L, S, lambda p: [-swing * s(p), 0, 0])},
        # the lower leg folds back while its leg swings forward (lifted) and is straight on the ground
        "wolf_leg_fl_lower": {"rotation": sampled(L, S, lambda p: [40 * max(0.0, -c(p)), 0, 0])},
        "wolf_leg_br_lower": {"rotation": sampled(L, S, lambda p: [30 * max(0.0, -c(p)), 0, 0])},
        "wolf_leg_fr_lower": {"rotation": sampled(L, S, lambda p: [40 * max(0.0, c(p)), 0, 0])},
        "wolf_leg_bl_lower": {"rotation": sampled(L, S, lambda p: [30 * max(0.0, c(p)), 0, 0])},
        "wolf_body": {"position": sampled(L, S, lambda p: [0, 0.7 * s(p, 2, 1.57), 0]),
                      "rotation": sampled(L, S, lambda p: [2.5 * s(p), 0, 0])},
        "wolf_neck": {"rotation": sampled(L, S, lambda p: [5 * s(p, 2, 0.5), 0, 0])},
        "wolf_head": {"rotation": sampled(L, S, lambda p: [-3 * s(p, 2, 0.5), 0, 0])},
        "wolf_jaw": {"rotation": sampled(L, S, lambda p: [6 + 5 * s(p, 2), 0, 0])},
        "wolf_tail": {"rotation": sampled(L, S, lambda p: [8 * s(p, 2), 12 * s(p), 0])},
        "wolf_tail_tip": {"rotation": sampled(L, S, lambda p: [6 * s(p, 2, -0.6), 12 * s(p, 1, -0.9), 0])},
        "rider": {"position": sampled(L, S, lambda p: [0, 0.9 * s(p, 2, 0.6), 0]),
                  "rotation": sampled(L, S, lambda p: [8 + 3 * s(p, 2, 0.6), 0, 0])},
        "right_arm": {"rotation": sampled(L, S, lambda p: [-35 + 4 * s(p, 2, 0.4), 0, 10])},
        "spear": {"rotation": sampled(L, S, lambda p: [15 - 3 * s(p, 2, 0.4), 0, 0])},
        "left_arm": {"rotation": sampled(L, S, lambda p: [-55 + 3 * s(p, 2, 0.4), 0, -8])},
        "cape": {"rotation": sampled(L, S, lambda p: [18 + 10 * (0.5 + 0.5 * s(p, 2, 0.0)), 0, 0])},
        "right_leg": {"rotation": sampled(L, S, lambda p: [3 * s(p, 2, 0.6), 0, 0])},
        "left_leg": {"rotation": sampled(L, S, lambda p: [3 * s(p, 2, 0.6), 0, 0])},
        "left_ear": {"rotation": sampled(L, S, lambda p: [0, 0, -6 * s(p, 2, 0.2)])},
        "right_ear": {"rotation": sampled(L, S, lambda p: [0, 0, 6 * s(p, 2, 0.2)])},
    }}


def attack():
    # Normal spear thrust: pull back, thrust forward with the spear level (spear X = -arm X keeps it horizontal),
    # recover. The wolf snaps its jaws at the same time. The spear tilts up by -(arm X + spear X) degrees.
    return {"loop": False, "animation_length": 0.5, "bones": {
        "right_arm": {"rotation": keyed([(0.0, [-35, 0, 10]), (0.12, [-15, 0, 12]), (0.25, [-95, 0, 6]),
                                         (0.4, [-90, 0, 6]), (0.5, [-35, 0, 10])])},
        "spear": {"rotation": keyed([(0.0, [15, 0, 0]), (0.12, [20, 0, 0]), (0.25, [90, 0, 0]),
                                     (0.4, [88, 0, 0]), (0.5, [15, 0, 0])]),
                  "position": keyed([(0.0, [0, 0, 0]), (0.25, [0, 0, -3]), (0.4, [0, 0, -2]), (0.5, [0, 0, 0])])},
        "rider": {"rotation": keyed([(0.0, [8, 0, 0]), (0.12, [2, 0, 0]), (0.25, [16, 0, 0]), (0.5, [8, 0, 0])])},
        "wolf_neck": {"rotation": keyed([(0.0, [0, 0, 0]), (0.15, [-8, 0, 0]), (0.3, [6, 0, 0]), (0.5, [0, 0, 0])])},
        "wolf_jaw": {"rotation": keyed([(0.0, [6, 0, 0]), (0.2, [25, 0, 0]), (0.32, [-15, 0, 0]),
                                        (0.5, [6, 0, 0])])},
    }}


def pierce():
    # Piercing thrust (0.6 s, the hit lands at 0.4 s): the rider leans back and pulls the spear far behind, then
    # lunges with the whole body and the spear level.
    return {"loop": False, "animation_length": 0.6, "bones": {
        "right_arm": {"rotation": keyed([(0.0, [-35, 0, 10]), (0.3, [-5, 0, 16]), (0.4, [-100, 0, 4]),
                                         (0.55, [-95, 0, 4]), (0.6, [-60, 0, 8])])},
        "spear": {"rotation": keyed([(0.0, [15, 0, 0]), (0.3, [30, 0, 0]), (0.4, [100, 0, 0]),
                                     (0.55, [95, 0, 0]), (0.6, [60, 0, 0])]),
                  "position": keyed([(0.0, [0, 0, 0]), (0.3, [0, 0, 4]), (0.4, [0, 0, -5]), (0.55, [0, 0, -4]),
                                     (0.6, [0, 0, -1])])},
        "rider": {"rotation": keyed([(0.0, [8, 0, 0]), (0.3, [-6, 0, 0]), (0.4, [22, 0, 0]), (0.6, [10, 0, 0])])},
        "left_arm": {"rotation": keyed([(0.0, [-55, 0, -8]), (0.3, [-40, 0, -20]), (0.4, [-60, 0, -5]),
                                        (0.6, [-55, 0, -8])])},
        "wolf_neck": {"rotation": keyed([(0.0, [0, 0, 0]), (0.3, [-6, 0, 0]), (0.45, [4, 0, 0]), (0.6, [0, 0, 0])])},
        "wolf_jaw": {"rotation": keyed([(0.0, [6, 0, 0]), (0.3, [20, 0, 0]), (0.45, [8, 0, 0]), (0.6, [6, 0, 0])])},
    }}


def charge_windup():
    # Crouch before the charge (0.8 s, held): the wolf sinks with its head low and snarls, legs bent to spring; the
    # rider leans in with the spear couched level.
    crouch = {
        "wolf_body": {"position": [0, -2.5, 0], "rotation": [6, 0, 0]},
        "wolf_leg_fl": {"rotation": [-20, 0, 0]}, "wolf_leg_fr": {"rotation": [-20, 0, 0]},
        "wolf_leg_fl_lower": {"rotation": [35, 0, 0]}, "wolf_leg_fr_lower": {"rotation": [35, 0, 0]},
        "wolf_leg_bl": {"rotation": [-15, 0, 0]}, "wolf_leg_br": {"rotation": [-15, 0, 0]},
        "wolf_leg_bl_lower": {"rotation": [30, 0, 0]}, "wolf_leg_br_lower": {"rotation": [30, 0, 0]},
        "wolf_neck": {"rotation": [25, 0, 0]}, "wolf_head": {"rotation": [-15, 0, 0]},
        "wolf_jaw": {"rotation": [25, 0, 0]}, "wolf_tail": {"rotation": [15, 0, 0]},
        "rider": {"rotation": [25, 0, 0]},
        "right_arm": {"rotation": [-80, 0, 10]}, "spear": {"rotation": [80, 0, 0]},
        "left_arm": {"rotation": [-70, 0, -8]}, "cape": {"rotation": [10, 0, 0]},
    }
    rest = {"wolf_body": {"rotation": [0, 0, 0], "position": [0, 0, 0]}, "wolf_jaw": {"rotation": [6, 0, 0]},
            "rider": {"rotation": [8, 0, 0]}, "right_arm": {"rotation": [-35, 0, 10]},
            "spear": {"rotation": [15, 0, 0]}, "left_arm": {"rotation": [-55, 0, -8]}}
    bones = {}
    for bone, channels in crouch.items():
        bones[bone] = {}
        for channel, value in channels.items():
            start = rest.get(bone, {}).get(channel, [0, 0, 0])
            tremble = [value[0] + (1.5 if channel == "rotation" else 0), value[1], value[2]]
            bones[bone][channel] = keyed([(0.0, start), (0.35, value), (0.55, tremble), (0.8, value)])
    return {"loop": "hold_on_last_frame", "animation_length": 0.8, "bones": bones}


def charge():
    # Gallop (0.4 s loop): front legs together, hind legs together, the body rocks and leaves the ground once per
    # stride. The rider leans in with the spear couched and the cape streams behind.
    L, S = 0.4, 12
    s = lambda p, k=1, ph=0.0: math.sin(TAU * k * p + ph)
    c = lambda p: math.cos(TAU * p)
    return {"loop": True, "animation_length": L, "bones": {
        "wolf_leg_fl": {"rotation": sampled(L, S, lambda p: [48 * s(p), 0, 0])},
        "wolf_leg_fr": {"rotation": sampled(L, S, lambda p: [48 * s(p, 1, -0.3), 0, 0])},
        "wolf_leg_fl_lower": {"rotation": sampled(L, S, lambda p: [45 * max(0.0, -c(p)), 0, 0])},
        "wolf_leg_fr_lower": {"rotation": sampled(L, S, lambda p: [45 * max(0.0, -math.cos(TAU * p - 0.3)), 0, 0])},
        "wolf_leg_bl": {"rotation": sampled(L, S, lambda p: [-45 * s(p, 1, 0.5), 0, 0])},
        "wolf_leg_br": {"rotation": sampled(L, S, lambda p: [-45 * s(p, 1, 0.8), 0, 0])},
        "wolf_leg_bl_lower": {"rotation": sampled(L, S, lambda p: [35 * max(0.0, math.cos(TAU * p + 0.5)), 0, 0])},
        "wolf_leg_br_lower": {"rotation": sampled(L, S, lambda p: [35 * max(0.0, math.cos(TAU * p + 0.8)), 0, 0])},
        "wolf_body": {"position": sampled(L, S, lambda p: [0, 1.4 * max(0.0, s(p, 1, 0.6)) - 0.4, 0]),
                      "rotation": sampled(L, S, lambda p: [-7 * s(p, 1, 0.2), 0, 0])},
        "wolf_neck": {"rotation": sampled(L, S, lambda p: [12 + 8 * s(p, 1, 1.0), 0, 0])},
        "wolf_head": {"rotation": sampled(L, S, lambda p: [-6 - 5 * s(p, 1, 1.0), 0, 0])},
        "wolf_jaw": {"rotation": sampled(L, S, lambda p: [18 + 6 * s(p, 2), 0, 0])},
        "wolf_tail": {"rotation": sampled(L, S, lambda p: [22 + 6 * s(p, 1, 1.5), 0, 0])},
        "wolf_tail_tip": {"rotation": sampled(L, S, lambda p: [10 * s(p, 1, 0.5), 0, 0])},
        "rider": {"position": sampled(L, S, lambda p: [0, -0.6 * s(p, 1, 0.6), 0]),
                  "rotation": sampled(L, S, lambda p: [22 + 4 * s(p, 1, 1.6), 0, 0])},
        "right_arm": {"rotation": sampled(L, S, lambda p: [-80 + 3 * s(p, 1, 1.6), 0, 10])},
        "spear": {"rotation": sampled(L, S, lambda p: [80 - 3 * s(p, 1, 1.6), 0, 0])},
        "left_arm": {"rotation": sampled(L, S, lambda p: [-70 + 3 * s(p, 1, 1.6), 0, -8])},
        "cape": {"rotation": sampled(L, S, lambda p: [30 + 8 * s(p, 2), 0, 0])},
        "left_ear": {"rotation": sampled(L, S, lambda p: [0, 25, -10 * s(p, 2)])},
        "right_ear": {"rotation": sampled(L, S, lambda p: [0, -25, 10 * s(p, 2)])},
    }}


def stunned():
    # Dizzy after running into a wall (1 s loop): the wolf hangs and sways its head, the rider wobbles in the saddle
    # with the spear lowered.
    L, S = 1.0, 16
    s = lambda p, k=1, ph=0.0: math.sin(TAU * k * p + ph)
    return {"loop": True, "animation_length": L, "bones": {
        "wolf_body": {"rotation": sampled(L, S, lambda p: [3, 0, 4 * s(p)])},
        "wolf_neck": {"rotation": sampled(L, S, lambda p: [18, 8 * s(p, 1, 0.6), 0])},
        "wolf_head": {"rotation": sampled(L, S, lambda p: [0, 0, 18 * s(p, 1, 1.0)])},
        "wolf_jaw": {"rotation": sampled(L, S, lambda p: [10 + 4 * s(p, 2), 0, 0])},
        "wolf_tail": {"rotation": sampled(L, S, lambda p: [-30, 6 * s(p), 0])},
        "rider": {"rotation": sampled(L, S, lambda p: [-4, 0, 10 * s(p, 1, 1.2)])},
        "right_arm": {"rotation": sampled(L, S, lambda p: [-20, 0, 14 + 4 * s(p, 1, 1.5)])},
        "spear": {"rotation": sampled(L, S, lambda p: [5, 0, 0])},
        "left_arm": {"rotation": sampled(L, S, lambda p: [-30 + 10 * s(p, 1, 2.0), 0, -22])},
        "cape": {"rotation": sampled(L, S, lambda p: [6 + 4 * s(p, 1, 1.4), 0, 0])},
    }}


def howl():
    # Pack howl (1.5 s): the wolf rears its muzzle up with the jaw wide open; the goblin sits up and raises the spear.
    T = [0.0, 0.3, 1.2, 1.5]

    def k(*values):
        return keyed(list(zip(T, values)))
    return {"loop": False, "animation_length": 1.5, "bones": {
        "wolf_body": {"rotation": k([0, 0, 0], [-8, 0, 0], [-8, 0, 0], [0, 0, 0])},
        "wolf_leg_bl": {"rotation": k([0, 0, 0], [10, 0, 0], [10, 0, 0], [0, 0, 0])},
        "wolf_leg_br": {"rotation": k([0, 0, 0], [10, 0, 0], [10, 0, 0], [0, 0, 0])},
        "wolf_neck": {"rotation": k([0, 0, 0], [-28, 0, 0], [-30, 0, 0], [0, 0, 0])},
        "wolf_head": {"rotation": k([0, 0, 0], [-14, 0, 0], [-14, 0, 0], [0, 0, 0])},
        "wolf_jaw": {"rotation": k([6, 0, 0], [35, 0, 0], [32, 0, 0], [6, 0, 0])},
        "wolf_tail": {"rotation": k([0, 0, 0], [15, 0, 0], [15, 0, 0], [0, 0, 0])},
        "rider": {"rotation": k([8, 0, 0], [-10, 0, 0], [-10, 0, 0], [8, 0, 0])},
        "right_arm": {"rotation": k([-35, 0, 10], [-160, 0, 15], [-160, 0, 15], [-35, 0, 10])},
        "spear": {"rotation": k([15, 0, 0], [100, 0, 0], [100, 0, 0], [15, 0, 0])},
        "left_arm": {"rotation": k([-55, 0, -8], [-40, 0, -30], [-40, 0, -30], [-55, 0, -8])},
        "cape": {"rotation": k([4, 0, 0], [20, 0, 0], [20, 0, 0], [4, 0, 0])},
    }}


def write_animations():
    animations = {"idle": idle(), "walk": walk(), "attack": attack(), "pierce": pierce(),
                  "charge_windup": charge_windup(), "charge": charge(), "stunned": stunned(), "howl": howl()}
    data = {"format_version": "1.8.0", "animations": animations}
    with open(ANIM, "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, indent="\t")
        f.write("\n")
    print(f"{ANIM}: {', '.join(animations)}")


def write_fury_icon():
    """18x18 icon of Pack Fury: three red claw marks over a dark wolf fang."""
    size = 18
    px = [CLEAR] * size * size
    red, red_l, red_d, outline = h("#D8342A"), h("#FF6A4A"), h("#8A1A14"), h("#2A0A08")
    for i, x0 in enumerate((4, 8, 12)):
        for t in range(12):
            x, y = x0 + t // 3 - 1, 3 + t
            for dx, col in ((-1, outline), (0, red_l if t < 3 else red), (1, red_d), (2, outline)):
                xx = x + dx
                if 0 <= xx < size and 0 <= y < size and (px[y * size + xx] == CLEAR or col != outline):
                    px[y * size + xx] = col
    os.makedirs(os.path.dirname(FURY_ICON), exist_ok=True)
    png(FURY_ICON, px, size, size)


def main():
    build(bones, "geometry.goblin_wolf_rider", GEO, TEX, GLOW, 128, (4, 3.5, 1.5))
    write_animations()
    write_fury_icon()


if __name__ == "__main__":
    main()
