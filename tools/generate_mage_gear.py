# Generates the GeckoLib models of the mage set of floors 1-5 ("Cluster Sorcerer", fase 29):
#   worn armor:  geo/item/armor/mage_t1.geo.json, textures/item/armor/mage_t1(_glowmask).png,
#                animations/item/armor/mage_t1.animation.json (idle: the runes and crystals pulse, the robe sways)
#   staff:       geo/item/mage_t1_staff.geo.json, textures/item/mage_t1_staff(_glowmask).png,
#                animations/item/mage_t1_staff.animation.json (idle: the crystal floats and turns among the roots),
#                models/item/mage_t1_staff.json (builtin/entity, hand transforms) and
#                models/item/mage_t1_staff_icon.json (item/generated, the 32x32 icon drawn by
#                tools/generate_item_sprites.py into textures/item/mage_t1_staff_icon.png).
#   mana orb:    geo/entity/mana_orb.geo.json, textures/entity/mana_orb.png, animations/entity/mana_orb.animation.json
#                (spin), the projectile of the staff (always drawn full-bright, no glowmask).
# Usage (from the project root):  python tools/generate_mage_gear.py
#
# Reuses the geometry, texture packing and painters of tools/generate_warrior_gear.py (same GeoArmorRenderer bones
# and vanilla biped coordinates, front is -z).
# Look: a long night-blue and violet robe embroidered with cyan runes, a pointed hood, mana crystal pauldrons, a sash
# with vials, and a twisted wooden staff with a mana crystal floating among its roots.
import math, os, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import generate_warrior_gear as W  # noqa: E402
from generate_warrior_gear import C, CLEAR, h, mirror, n, ramp, shade, side  # noqa: E402

ROOT = W.ROOT
GEO = f"{ROOT}/geo/item/armor/mage_t1.geo.json"
TEX = f"{ROOT}/textures/item/armor/mage_t1.png"
GLOW = f"{ROOT}/textures/item/armor/mage_t1_glowmask.png"
ANIM = f"{ROOT}/animations/item/armor/mage_t1.animation.json"
STAFF = "mage_t1_staff"
STAFF_GEO = f"{ROOT}/geo/item/{STAFF}.geo.json"
STAFF_TEX = f"{ROOT}/textures/item/{STAFF}.png"
STAFF_GLOW = f"{ROOT}/textures/item/{STAFF}_glowmask.png"
STAFF_ANIM = f"{ROOT}/animations/item/{STAFF}.animation.json"
STAFF_MODEL = f"{ROOT}/models/item/{STAFF}.json"
STAFF_ICON_MODEL = f"{ROOT}/models/item/{STAFF}_icon.json"
ORB_GEO = f"{ROOT}/geo/entity/mana_orb.geo.json"
ORB_TEX = f"{ROOT}/textures/entity/mana_orb.png"
ORB_ANIM = f"{ROOT}/animations/entity/mana_orb.animation.json"

W.rng.seed(2929)

NIGHT = ramp("#2B3470")          # night-blue robe
NIGHT_D = ramp("#1B2148")
VIOLET = ramp("#5C3D96")         # violet cloth
VIOLET_D = ramp("#3E2868")
RUNE = ramp("#6FE8F0")           # cyan runes
CRYSTAL = ramp("#8FD8FF")        # mana crystal
GLASS = ramp("#9FB8C8")
POTION = ramp("#5FD8EA")
WOOD = ramp("#5E4128")           # twisted cave wood
WOOD_L = ramp("#7A5636")
BRASS = ramp("#C79A3E")
SOLE = h("#1A1426")


# ---------------------------------------------------------------- painters
def cloth(face, x, y, w, hh, r=NIGHT, hem=False):
    """Woven robe cloth; with hem=True, a row of glowing runes just above the bottom edge of the sides."""
    if hem and side(face) and hh >= 4 and y == hh - 2 and x % 3 == 1:
        return (n(RUNE[5], 0.03), True)
    k = r.index(shade(r, face, x, y, w, hh, rim=False))
    k += 1 if (x + 2 * y) % 5 == 0 else 0
    if (x * 7 + y * 3) % 13 == 0:
        k -= 1
    return n(r[max(0, min(6, k))], 0.05)


def night(face, x, y, w, hh):
    return cloth(face, x, y, w, hh, NIGHT)


def night_hem(face, x, y, w, hh):
    return cloth(face, x, y, w, hh, NIGHT, hem=True)


def night_dark(face, x, y, w, hh):
    return cloth(face, x, y, w, hh, NIGHT_D)


def violet(face, x, y, w, hh):
    return cloth(face, x, y, w, hh, VIOLET)


def violet_hem(face, x, y, w, hh):
    return cloth(face, x, y, w, hh, VIOLET, hem=True)


def violet_dark(face, x, y, w, hh):
    return cloth(face, x, y, w, hh, VIOLET_D)


def hood(face, x, y, w, hh):
    """Hood: night cloth with the face opening on the front (see-through), deeper shadow round it."""
    if face == "north" and 1 < x < w - 2 and 2 < y:
        return CLEAR
    if face == "north" and y >= 2 and x in (1, w - 2):
        return n(NIGHT_D[0], 0.03)
    return cloth(face, x, y, w, hh, NIGHT)


def panel(face, x, y, w, hh):
    """Violet front panel of the robe with a gold trim on its edges."""
    if face == "north" and x in (0, w - 1):
        return n(BRASS[3], 0.04)
    return cloth(face, x, y, w, hh, VIOLET)


def sash(face, x, y, w, hh):
    """Violet sash with a brass buckle in the middle of the front."""
    if face == "north" and abs(x - w // 2) <= 1:
        return n(BRASS[5 if y == 0 else 3], 0.03)
    return n(shade(VIOLET_D, face, x, y, w, hh, rim=False), 0.04)


def runes(face, x, y, w, hh):
    """Embroidered cyan runes: a broken glowing line."""
    if (x + y) % 4 == 3:
        return n(NIGHT_D[2], 0.03)
    return (n(RUNE[6 if face == "up" else 5 if (x + y) % 2 else 4], 0.03), True)


def crystal(face, x, y, w, hh):
    """Mana crystal: bright core, darker facets."""
    if face in ("north", "south", "east", "west"):
        cx, cy = (w - 1) / 2, (hh - 1) / 2
        d = abs(x - cx) + abs(y - cy)
        return (CRYSTAL[6] if d < 1 else CRYSTAL[5] if d < 2 else CRYSTAL[3], True)
    return (CRYSTAL[6 if face == "up" else 3], True)


def vial(face, x, y, w, hh):
    """Small glass vial: brass cork on top, glowing potion in the lower half."""
    if face == "up" or y == 0:
        return n(BRASS[4], 0.03)
    if y >= hh / 2:
        return (n(POTION[4 if x % 2 else 5], 0.03), True)
    return n(GLASS[4 if face == "north" else 3], 0.03)


def brass(face, x, y, w, hh):
    return n(shade(BRASS, face, x, y, w, hh), 0.03)


def sole(face, x, y, w, hh):
    return n(SOLE, 0.03)


# ================================================================ worn armor
helmet_cubes = [
    C([-4.6, 23.4, -4.6], [9.2, 8.8, 9.2], hood),                             # hood (open face)
    C([-3.3, 32.2, -2.9], [6.6, 2.3, 6.6], night),                            # pointed crown, leaning back
    C([-2.3, 34.5, -1.4], [4.6, 2.1, 4.6], night),
    C([-1.3, 36.6, 0.2], [2.6, 1.9, 2.6], night_dark),
    C([-0.6, 38.5, 1.2], [1.2, 1.2, 1.2], violet_dark),
    C([-5.0, 30.8, -5.0], [10.0, 1.0, 10.0], violet),                         # violet brim band
    C([-5.2, 22.2, -3.2], [10.4, 2.2, 7.6], violet_dark),                     # collar round the neck
]
helm_rune_cubes = [
    C([-5.05, 31.05, -5.1], [10.1, 0.5, 0.5], runes),                         # runes along the brim
]
helm_crystal_cubes = [
    C([-0.7, 39.8, 1.1], [1.4, 1.8, 1.4], crystal, [0, 45, 0], [0, 40.7, 1.8]),  # crystal floating over the tip
]

body_cubes = [
    C([-4.3, 12, -2.3], [8.6, 12, 4.6], night),                               # robe
    C([-1.6, 12, -2.6], [3.2, 12, 0.4], panel),                               # violet front panel
    C([-4.7, 15.4, -2.8], [9.4, 1.6, 5.6], sash),                             # sash
    C([-1.9, 5.4, -2.8], [3.8, 6.6, 0.6], violet_hem, [5, 0, 0], [0, 11.8, -2.6]),  # front flap of the robe
    C([-3.9, 13.0, -3.4], [1.2, 2.2, 1.2], vial),                             # vials hanging from the sash
    C([2.7, 13.0, -3.4], [1.2, 2.2, 1.2], vial),
]
chest_rune_cubes = [
    C([-0.5, 17.6, -2.75], [1, 6, 0.2], runes),                               # runes down the panel
    C([-0.5, 12.4, -2.75], [1, 2.6, 0.2], runes),
]
skirt_cubes = [
    C([-4.4, 4.8, 1.6], [8.8, 7.4, 0.9], night_hem, [6, 0, 0], [0, 12, 2]),   # back of the long robe
]

right_arm_cubes = [
    C([-8.4, 14.2, -2.4], [4.8, 7.6, 4.8], night),                            # wide sleeve
    C([-8.9, 11.4, -2.9], [5.8, 2.8, 5.8], violet_hem),                       # bell cuff with runes
    C([-9.0, 21.2, -2.8], [5.0, 1.6, 5.6], violet_dark, [0, 0, 10], [-5, 22, 0]),  # pauldron
]
right_pauldron_crystals = [
    C([-8.3, 22.6, -0.8], [1.6, 2.8, 1.6], crystal, [0, 45, 10], [-7.5, 24, 0]),
    C([-7.0, 22.4, -2.3], [1.0, 1.8, 1.0], crystal, [0, 45, 10], [-6.5, 23.3, -1.8]),
    C([-7.0, 22.4, 1.3], [1.0, 1.6, 1.0], crystal, [0, 45, 10], [-6.5, 23.2, 1.8]),
]
left_arm_cubes = mirror(right_arm_cubes)
left_pauldron_crystals = mirror(right_pauldron_crystals)

right_leg_cubes = [
    C([-4.3, 2.4, -2.4], [4.8, 9.6, 4.8], night_hem),                         # long robe skirt
    C([-4.5, 10.2, -2.6], [5.2, 1.4, 5.2], violet_dark),                      # sash end at the hip
]
left_leg_cubes = mirror(right_leg_cubes)

right_boot_cubes = [
    C([-4.2, 0, -2.3], [4.6, 3.6, 4.6], violet_dark),                         # soft cloth boot
    C([-4.5, 2.6, -2.6], [5.2, 1.2, 5.2], night),                             # night-blue cuff
    C([-3.4, 0, -3.6], [3.0, 1.4, 1.4], violet_dark),                         # pointed toe
    C([-2.7, 0.7, -4.6], [1.6, 1.3, 1.2], violet_dark),                       # curled tip
    C([-4.4, -0.3, -3.0], [5.0, 0.6, 5.4], sole),                             # thin sole
    C([-3.4, 1.0, -2.75], [0.5, 1.6, 0.4], runes),                            # rune on the shin
]
left_boot_cubes = mirror(right_boot_cubes)

armor_bones = [
    ("armorHead", None, [0, 24, 0], helmet_cubes),
    ("helmRunes", "armorHead", [0, 31.3, -4.8], helm_rune_cubes),
    ("helmCrystal", "armorHead", [0, 40.7, 1.8], helm_crystal_cubes),
    ("armorBody", None, [0, 24, 0], body_cubes),
    ("chestRunes", "armorBody", [0, 18, -2.7], chest_rune_cubes),
    ("skirt", "armorBody", [0, 12, 2], skirt_cubes),
    ("armorRightArm", None, [-5, 22, 0], right_arm_cubes),
    ("crystalsRight", "armorRightArm", [-7, 23, 0], right_pauldron_crystals),
    ("armorLeftArm", None, [5, 22, 0], left_arm_cubes),
    ("crystalsLeft", "armorLeftArm", [7, 23, 0], left_pauldron_crystals),
    ("armorRightLeg", None, [-1.9, 12, 0], right_leg_cubes),
    ("armorLeftLeg", None, [1.9, 12, 0], left_leg_cubes),
    ("armorRightBoot", None, [-1.9, 12, 0], right_boot_cubes),
    ("armorLeftBoot", None, [1.9, 12, 0], left_boot_cubes),
]


# ================================================================ staff (grip at the origin, crystal up)
def wood(face, x, y, w, hh, r=WOOD):
    """Twisted wood: grain spiralling round the shaft, knots."""
    k = r.index(shade(r, face, x, y, w, hh, rim=False))
    if (y + x * 2) % 5 == 0:
        k -= 1
    if W.rng.random() < 0.06:
        k -= 1
    return n(r[max(0, min(6, k))], 0.05)


def wood_light(face, x, y, w, hh):
    return wood(face, x, y, w, hh, WOOD_L)


def grip(face, x, y, w, hh):
    """Violet cloth wrapped round the grip."""
    if side(face) and y % 2 == 0:
        return n(VIOLET_D[2], 0.04)
    return n(VIOLET[4 if (x + y) % 2 else 3], 0.04)


def root(cx, cz, rx, rz):
    """One root rising from the head of the shaft and curling in over the crystal."""
    return [
        C([cx * 0.9 - 0.4, 14.6, cz * 0.9 - 0.4], [0.8, 2.6, 0.8], wood_light),
        C([cx * 1.6 - 0.35, 17.0, cz * 1.6 - 0.35], [0.7, 3.0, 0.7], wood_light),
        C([cx * 1.3 - 0.3, 19.8, cz * 1.3 - 0.3], [0.6, 1.6, 0.6], wood),
        C([rx - 0.25, 21.2, rz - 0.25], [0.5, 1.0, 0.5], wood),
    ]


staff_cubes = [
    C([-1.0, -15.2, -1.0], [2.0, 1.2, 2.0], brass),                           # brass foot cap
    C([-0.8, -14.0, -0.8], [1.6, 6.0, 1.6], wood),                            # twisted shaft
    C([-0.8, -8.2, -0.8], [1.6, 6.0, 1.6], wood, [0, 0, 4], [0, -8.2, 0]),
    C([-0.95, -2.6, -0.95], [1.9, 6.6, 1.9], grip),                           # cloth-wrapped grip
    C([-0.8, 4.0, -0.8], [1.6, 6.0, 1.6], wood, [0, 0, -4], [0, 4.0, 0]),
    C([-0.85, 9.8, -0.85], [1.7, 5.2, 1.7], wood),
    C([-1.2, 13.6, -1.2], [2.4, 1.4, 2.4], wood_light),                       # knotted head of the shaft
]
for a in (0, 120, 240):                                                       # roots in a cage
    ca, sa = math.cos(math.radians(a)), math.sin(math.radians(a))
    staff_cubes += root(ca, sa, ca * 0.8, sa * 0.8)
staff_rune_cubes = [
    C([-1.0, 6.2, -1.0], [2.0, 0.6, 2.0], runes),                             # rune bands on the shaft
    C([-1.0, -6.4, -1.0], [2.0, 0.6, 2.0], runes),
]
staff_crystal_cubes = [
    C([-1.1, 17.4, -1.1], [2.2, 3.0, 2.2], crystal, [0, 45, 0], [0, 18.9, 0]),   # floating mana crystal
    C([-0.6, 20.4, -0.6], [1.2, 0.9, 1.2], crystal),
    C([-0.6, 16.5, -0.6], [1.2, 0.9, 1.2], crystal),
]
staff_bones = [
    ("staff", None, [0, 0, 0], staff_cubes),
    ("runes", "staff", [0, 0, 0], staff_rune_cubes),
    ("crystal", "staff", [0, 18.9, 0], staff_crystal_cubes),
]


# ================================================================ mana orb (entity, 0.5 x 0.5 box)
def shell(face, x, y, w, hh):
    """Open lattice of mana around the core (cut-out: the gaps are see-through)."""
    if (x + y) % 2:
        return CLEAR
    return n(RUNE[5 if (x * y) % 3 else 6], 0.03)


orb_cubes = [
    C([-1.5, 2.5, -1.5], [3, 3, 3], crystal),                                 # bright core
    C([-2.5, 1.5, -2.5], [5, 5, 5], shell),                                   # lattice shell
    C([-3.5, 3.75, -0.25], [7, 0.5, 0.5], runes),                             # sparkle cross
    C([-0.25, 3.75, -3.5], [0.5, 0.5, 7], runes),
    C([-0.25, 0.5, -0.25], [0.5, 7, 0.5], runes),
]
orb_bones = [
    ("orb", None, [0, 4, 0], orb_cubes),
]


# ================================================================ animations and item models
def write_armor_animations():
    W.write_json(ANIM, {"format_version": "1.8.0", "animations": {"idle": {"loop": True, "animation_length": W.L,
        "bones": {
            "helmRunes": {"scale": W.keys(lambda p: [W.pulse(p, 0.04), W.pulse(p, 0.4), W.pulse(p, 0.4)])},
            "helmCrystal": {"scale": W.keys(lambda p: [W.pulse(p, 0.2)] * 3),
                            "position": W.keys(lambda p: [0, 0.4 * math.sin(2 * math.pi * p), 0])},
            "chestRunes": {"scale": W.keys(lambda p: [W.pulse(p, 0.3), 1, W.pulse(p, 0.3)])},
            "crystalsRight": {"scale": W.keys(lambda p: [W.pulse(p, 0.12)] * 3)},
            "crystalsLeft": {"scale": W.keys(lambda p: [W.pulse((p + 0.5) % 1, 0.12)] * 3)},
            "skirt": {"rotation": W.keys(lambda p: [3 * math.sin(2 * math.pi * p), 0, 0])},
        }}}})


def write_staff_animations():
    W.write_json(STAFF_ANIM, {"format_version": "1.8.0", "animations": {"idle": {"loop": True,
        "animation_length": W.L, "bones": {
            "crystal": {"rotation": W.keys(lambda p: [0, 360 * p, 0]),
                        "position": W.keys(lambda p: [0, 0.6 * math.sin(2 * math.pi * p), 0]),
                        "scale": W.keys(lambda p: [W.pulse(p, 0.1)] * 3)},
            "runes": {"scale": W.keys(lambda p: [W.pulse((p + 0.5) % 1, 0.15), 1, W.pulse((p + 0.5) % 1, 0.15)])},
        }}}})


def write_orb_animations():
    W.write_json(ORB_ANIM, {"format_version": "1.8.0", "animations": {"spin": {"loop": True,
        "animation_length": 1.0, "bones": {
            "orb": {"rotation": {"0.0": [0, 0, 0], "0.5": [90, 180, 0], "1.0": [180, 360, 0]}},
        }}}})


def write_staff_models():
    # builtin/entity: DungeonWeaponRenderer draws the GeckoLib model in the hands and the icon model in the GUI,
    # on the ground and in item frames. The geo model is vertical and centred on the grip, as the greatsword, so the
    # hand transforms are the greatsword's.
    W.write_json(STAFF_MODEL, {
        "parent": "builtin/entity",
        "gui_light": "front",
        "textures": {"particle": f"dungeonmanager:item/{STAFF}_icon"},
        "display": {
            "thirdperson_righthand": {"rotation": [0, -90, 10], "translation": [0, 1, 0.5], "scale": [0.7, 0.7, 0.7]},
            "thirdperson_lefthand": {"rotation": [0, 90, -10], "translation": [0, 1, 0.5], "scale": [0.7, 0.7, 0.7]},
            "firstperson_righthand": {"rotation": [0, -90, -20], "translation": [1.13, 3.2, 0],
                                      "scale": [0.55, 0.55, 0.55]},
            "firstperson_lefthand": {"rotation": [0, 90, 20], "translation": [1.13, 3.2, 0],
                                     "scale": [0.55, 0.55, 0.55]},
            **{m: {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]}
               for m in ("gui", "ground", "fixed")},
        },
    }, indent=2)
    W.write_json(STAFF_ICON_MODEL, {"parent": "minecraft:item/generated",
                                    "textures": {"layer0": f"dungeonmanager:item/{STAFF}_icon"}}, indent=2)


if __name__ == "__main__":
    W.build(armor_bones, "mage_t1", GEO, TEX, GLOW, (3, 3.5, [0, 1.5, 0]))
    write_armor_animations()
    W.build(staff_bones, STAFF, STAFF_GEO, STAFF_TEX, STAFF_GLOW, (3, 3.5, [0, 0.5, 0]))
    write_staff_animations()
    write_staff_models()
    # The orb is drawn full-bright (ManaOrbRenderer): its glowmask is not needed.
    orb_glow = f"{ROOT}/textures/entity/mana_orb_glowmask.png"
    W.build(orb_bones, "mana_orb", ORB_GEO, ORB_TEX, orb_glow, (1, 1, [0, 0.25, 0]), size=32)
    os.remove(orb_glow)
    write_orb_animations()
