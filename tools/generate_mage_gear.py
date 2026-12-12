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
# Since 1.55.0 the same set exists in three schools of magic (SCHOOLS): arcane (mage_t1, the original, its crystals now
# violet), frost (mage_t1_frost) and fire (mage_t1_fire). Same silhouette, cyan mana runes of the dungeon and hand
# transforms; each school recolours the cloth, the crystals and the metal, adds a touch on the hems (frost rime,
# glowing embers) and has its own staff head (roots, ice spikes, charred horns) and orb (mana_orb, frost_orb, fire_orb).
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
SCHOOL = "arcane"                # school being built (see SCHOOLS and use_school)
FLECK = ramp("#6FE8F0")          # rime (frost) or embers (fire) on the hems


# ---------------------------------------------------------------- painters
def cloth(face, x, y, w, hh, r=None, hem=False):
    """Woven robe cloth; with hem=True, a row of glowing runes just above the bottom edge of the sides, and the touch
    of the school on the bottom edge (rime for frost, embers for fire; nothing for arcane)."""
    r = NIGHT if r is None else r
    if hem and side(face) and hh >= 4 and y == hh - 2 and x % 3 == 1:
        return (n(RUNE[5], 0.03), True)
    if hem and side(face) and hh >= 4 and y == hh - 1:
        if SCHOOL == "frost" and (x * 5 + hh) % 3 != 0:
            return n(FLECK[5 if x % 2 else 6], 0.03)
        if SCHOOL == "fire" and (x * 7 + hh) % 4 == 0:
            return (n(FLECK[4 if x % 3 else 5], 0.04), True)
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
def armor_animations():
    return ({"format_version": "1.8.0", "animations": {"idle": {"loop": True, "animation_length": W.L,
        "bones": {
            "helmRunes": {"scale": W.keys(lambda p: [W.pulse(p, 0.04), W.pulse(p, 0.4), W.pulse(p, 0.4)])},
            "helmCrystal": {"scale": W.keys(lambda p: [W.pulse(p, 0.2)] * 3),
                            "position": W.keys(lambda p: [0, 0.4 * math.sin(2 * math.pi * p), 0])},
            "chestRunes": {"scale": W.keys(lambda p: [W.pulse(p, 0.3), 1, W.pulse(p, 0.3)])},
            "crystalsRight": {"scale": W.keys(lambda p: [W.pulse(p, 0.12)] * 3)},
            "crystalsLeft": {"scale": W.keys(lambda p: [W.pulse((p + 0.5) % 1, 0.12)] * 3)},
            "skirt": {"rotation": W.keys(lambda p: [3 * math.sin(2 * math.pi * p), 0, 0])},
        }}}})


def write_staff_animations(staff):
    W.write_json(f"{ROOT}/animations/item/{staff}.animation.json", {"format_version": "1.8.0", "animations": {"idle": {"loop": True,
        "animation_length": W.L, "bones": {
            "crystal": {"rotation": W.keys(lambda p: [0, 360 * p, 0]),
                        "position": W.keys(lambda p: [0, 0.6 * math.sin(2 * math.pi * p), 0]),
                        "scale": W.keys(lambda p: [W.pulse(p, 0.1)] * 3)},
            "runes": {"scale": W.keys(lambda p: [W.pulse((p + 0.5) % 1, 0.15), 1, W.pulse((p + 0.5) % 1, 0.15)])},
        }}}})


def write_orb_animations(orb):
    W.write_json(f"{ROOT}/animations/entity/{orb}.animation.json", {"format_version": "1.8.0", "animations": {"spin": {"loop": True,
        "animation_length": 1.0, "bones": {
            "orb": {"rotation": {"0.0": [0, 0, 0], "0.5": [90, 180, 0], "1.0": [180, 360, 0]}},
        }}}})


def write_staff_models(staff):
    # builtin/entity: DungeonWeaponRenderer draws the GeckoLib model in the hands and the icon model in the GUI,
    # on the ground and in item frames. The geo model is vertical and centred on the grip, as the greatsword, so the
    # hand transforms are the greatsword's.
    W.write_json(f"{ROOT}/models/item/{staff}.json", {
        "parent": "builtin/entity",
        "gui_light": "front",
        "textures": {"particle": f"dungeonmanager:item/{staff}_icon"},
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
    W.write_json(f"{ROOT}/models/item/{staff}_icon.json", {"parent": "minecraft:item/generated",
                                    "textures": {"layer0": f"dungeonmanager:item/{staff}_icon"}}, indent=2)


# ================================================================ schools (1.55.0)
def glow_crystal(r):
    """A crystal of another ramp, as crystal()."""
    def f(face, x, y, w, hh):
        if side(face):
            d = abs(x - (w - 1) / 2) + abs(y - (hh - 1) / 2)
            return (r[6] if d < 1 else r[5] if d < 2 else r[3], True)
        return (r[6 if face == "up" else 3], True)
    return f


def frosted(face, x, y, w, hh, r=None):
    """Frozen wood: rime on the top faces and in uneven drips down the sides."""
    r = WOOD if r is None else r
    if face == "up" or (side(face) and y < 1 + (x * 5 + w) % 3):
        return n(FLECK[5], 0.03)
    return wood(face, x, y, w, hh, r)


def frosted_light(face, x, y, w, hh):
    return frosted(face, x, y, w, hh, WOOD_L)


def charred(face, x, y, w, hh, r=None):
    """Charred wood with glowing ember cracks."""
    r = WOOD if r is None else r
    if side(face) and (y * 3 + x * 5 + y // 3) % 11 == 0:
        return (n(FLECK[4], 0.05), True)
    return wood(face, x, y, w, hh, r)


def charred_light(face, x, y, w, hh):
    return charred(face, x, y, w, hh, WOOD_L)


def ice(face, x, y, w, hh):
    """Clear ice: bright tip, bluer root."""
    return n(ICE[6 if y == 0 else 5 if y < hh / 2 else 3] if side(face) else ICE[6], 0.03)


def ice_dark(face, x, y, w, hh):
    return n(shade(ICE_D, face, x, y, w, hh), 0.03)


def ember_tip(face, x, y, w, hh):
    return (n((HOT if y == 0 else FLECK)[4], 0.04), True)


def school_staff_bones():
    """Staff of the current school: the arcane shaft and grip, and the head of the school."""
    if SCHOOL == "arcane":
        return staff_bones
    shaft_wood = frosted if SCHOOL == "frost" else charred
    head_wood = frosted_light if SCHOOL == "frost" else charred_light
    cubes = [
        C([-1.0, -15.2, -1.0], [2.0, 1.2, 2.0], brass),
        C([-0.8, -14.0, -0.8], [1.6, 6.0, 1.6], shaft_wood),
        C([-0.8, -8.2, -0.8], [1.6, 6.0, 1.6], shaft_wood, [0, 0, 4], [0, -8.2, 0]),
        C([-0.95, -2.6, -0.95], [1.9, 6.6, 1.9], grip),
        C([-0.8, 4.0, -0.8], [1.6, 6.0, 1.6], shaft_wood, [0, 0, -4], [0, 4.0, 0]),
        C([-0.85, 9.8, -0.85], [1.7, 5.2, 1.7], shaft_wood),
        C([-1.3, 13.5, -1.3], [2.6, 1.5, 2.6], head_wood),
    ]
    for a in (0, 120, 240):
        c, s = math.cos(math.radians(a)), math.sin(math.radians(a))
        if SCHOOL == "frost":                                                 # three ice spikes and an icicle
            cubes += [C([c * 1.5 - 0.5, 14.4, s * 1.5 - 0.5], [1.0, 3.6, 1.0], ice_dark),
                      C([c * 2.0 - 0.4, 17.4, s * 2.0 - 0.4], [0.8, 3.4, 0.8], ice),
                      C([c * 2.2 - 0.22, 20.6, s * 2.2 - 0.22], [0.45, 2.4, 0.45], ice),
                      C([c * 1.35 - 0.25, 11.6, s * 1.35 - 0.25], [0.5, 2.1, 0.5], ice)]
        else:                                                                 # three charred horns, lit tips
            cubes += [C([c * 1.5 - 0.5, 14.2, s * 1.5 - 0.5], [1.0, 2.6, 1.0], charred_light),
                      C([c * 2.3 - 0.45, 16.2, s * 2.3 - 0.45], [0.9, 2.8, 0.9], charred_light),
                      C([c * 2.0 - 0.35, 18.8, s * 2.0 - 0.35], [0.7, 2.2, 0.7], charred),
                      C([c * 1.5 - 0.25, 20.8, s * 1.5 - 0.25], [0.5, 1.4, 0.5], ember_tip)]
    if SCHOOL == "frost":                                                     # floating ice shard
        g = crystal
        gem = [C([-0.9, 16.6, -0.9], [1.8, 4.6, 1.8], g, [0, 45, 0], [0, 18.9, 0]),
               C([-0.5, 21.1, -0.5], [1.0, 1.5, 1.0], g), C([-0.5, 15.5, -0.5], [1.0, 1.2, 1.0], g),
               C([-2.0, 18.7, -0.3], [4.0, 0.5, 0.6], g), C([-0.3, 18.7, -2.0], [0.6, 0.5, 4.0], g)]
    else:                                                                     # floating live ember
        a, b = crystal, glow_crystal(HOT)
        gem = [C([-1.2, 16.8, -1.2], [2.4, 2.6, 2.4], a, [0, 45, 0], [0, 18.9, 0]),
               C([-0.8, 19.2, -0.8], [1.6, 1.6, 1.6], a), C([-0.5, 20.6, -0.2], [1.0, 1.5, 1.0], b),
               C([-0.2, 22.0, 0.0], [0.5, 1.1, 0.5], b), C([0.9, 20.0, -0.9], [0.5, 0.9, 0.5], b),
               C([-1.4, 19.6, 0.6], [0.5, 1.1, 0.5], a)]
    return [("staff", None, [0, 0, 0], cubes), ("runes", "staff", [0, 0, 0], staff_rune_cubes),
            ("crystal", "staff", [0, 18.9, 0], gem)]


# name, suffix of the ids, orb, palette (cloth, crystal, metal, staff wood and grip), the orb's lattice colour
SCHOOLS = [
    ("arcane", "", "mana_orb", dict(NIGHT="#2B3470", NIGHT_D="#1B2148", VIOLET="#5C3D96", VIOLET_D="#3E2868",
                                    CRYSTAL="#B06CF5", BRASS="#C79A3E", WOOD="#5E4128", WOOD_L="#7A5636"), "#6FE8F0"),
    ("frost", "_frost", "frost_orb", dict(NIGHT="#3E5F86", NIGHT_D="#273E5C", VIOLET="#DCE8F2", VIOLET_D="#9FB6CC",
                                          CRYSTAL="#8FD8FF", BRASS="#B8C4D0", WOOD="#56606E", WOOD_L="#74818F",
                                          FLECK="#E6F6FF", ICE="#BFEBFF", ICE_D="#6FB4E0"), "#DFF6FF"),
    ("fire", "_fire", "fire_orb", dict(NIGHT="#5A1E1C", NIGHT_D="#3A1414", VIOLET="#2E2624", VIOLET_D="#1E1918",
                                       CRYSTAL="#FF8A2A", BRASS="#C77A2E", WOOD="#3A2A26", WOOD_L="#54392E",
                                       FLECK="#FF8A2A", HOT="#FFC24A"), "#FF6A1A"),
]
ICE = ICE_D = HOT = ramp("#FFFFFF")


def use_school(name, palette):
    global SCHOOL
    SCHOOL = name
    for key, value in palette.items():
        globals()[key] = ramp(value)


if __name__ == "__main__":
    rune = RUNE
    for name, suffix, orb, palette, lattice in SCHOOLS:
        use_school(name, palette)
        mat, staff = f"mage_t1{suffix}", f"mage_t1{suffix}_staff"
        W.build(armor_bones, mat, f"{ROOT}/geo/item/armor/{mat}.geo.json", f"{ROOT}/textures/item/armor/{mat}.png",
                f"{ROOT}/textures/item/armor/{mat}_glowmask.png", (3, 3.5, [0, 1.5, 0]))
        W.write_json(f"{ROOT}/animations/item/armor/{mat}.animation.json", armor_animations())
        W.build(school_staff_bones(), staff, f"{ROOT}/geo/item/{staff}.geo.json", f"{ROOT}/textures/item/{staff}.png",
                f"{ROOT}/textures/item/{staff}_glowmask.png", (3, 3.5, [0, 0.5, 0]))
        write_staff_animations(staff)
        write_staff_models(staff)
        # The orb is drawn full-bright (ManaOrbRenderer): its glowmask is not needed. Its lattice takes the colour of
        # the school (the cyan mana runes of the armor stay).
        RUNE = ramp(lattice)
        orb_glow = f"{ROOT}/textures/entity/{orb}_glowmask.png"
        W.build(orb_bones, orb, f"{ROOT}/geo/entity/{orb}.geo.json", f"{ROOT}/textures/entity/{orb}.png", orb_glow,
                (1, 1, [0, 0.25, 0]), size=32)
        os.remove(orb_glow)
        RUNE = rune
        write_orb_animations(orb)
