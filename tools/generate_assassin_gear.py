# Generates the GeckoLib models of the assassin set of floors 1-5 ("Cave Shadow", fase 27):
#   worn armor:   geo/item/armor/assassin_t1.geo.json, textures/item/armor/assassin_t1(_glowmask).png,
#                 animations/item/armor/assassin_t1.animation.json (idle: the mana veins pulse, the cloak sways)
#   twin blades:  geo/item/assassin_t1_twin_blades.geo.json, textures/item/assassin_t1_twin_blades(_glowmask).png,
#                 animations/item/assassin_t1_twin_blades.animation.json (idle: the spine veins and the grip gem pulse),
#                 models/item/assassin_t1_twin_blades.json (builtin/entity, hand transforms) and
#                 models/item/assassin_t1_twin_blades_icon.json (item/generated, the 32x32 icon drawn by
#                 tools/generate_item_sprites.py into textures/item/assassin_t1_twin_blades_icon.png).
# Usage (from the project root):  python tools/generate_assassin_gear.py
#
# Reuses the geometry, texture packing and painters of tools/generate_warrior_gear.py (same GeoArmorRenderer bones
# and vanilla biped coordinates, front is -z).
# Look: tight dark leather, a hood with a cloth mask, straps carrying knives, scraps of dyed goblin cloth, fang
# details and faint violet-cyan mana veins. The twin blades (Better Combat "twin_blade") are one weapon with a
# curved dark blade at each end of a leather grip, fang guards and a mana gem in the middle of the grip.
import math, os, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import generate_warrior_gear as W  # noqa: E402
from generate_warrior_gear import C, CLEAR, SLIT, h, mirror, n, ramp, shade, side, ivory, ivory_down  # noqa: E402

ROOT = W.ROOT
GEO = f"{ROOT}/geo/item/armor/assassin_t1.geo.json"
TEX = f"{ROOT}/textures/item/armor/assassin_t1.png"
GLOW = f"{ROOT}/textures/item/armor/assassin_t1_glowmask.png"
ANIM = f"{ROOT}/animations/item/armor/assassin_t1.animation.json"
BLADES = "assassin_t1_twin_blades"
BLADES_GEO = f"{ROOT}/geo/item/{BLADES}.geo.json"
BLADES_TEX = f"{ROOT}/textures/item/{BLADES}.png"
BLADES_GLOW = f"{ROOT}/textures/item/{BLADES}_glowmask.png"
BLADES_ANIM = f"{ROOT}/animations/item/{BLADES}.animation.json"
BLADES_MODEL = f"{ROOT}/models/item/{BLADES}.json"
BLADES_ICON_MODEL = f"{ROOT}/models/item/{BLADES}_icon.json"

W.rng.seed(2727)

HIDE = ramp("#4C4358")           # dark tight leather
HIDE_D = ramp("#2F2836")
CLOTH = ramp("#5C4A7A")          # dyed goblin cloth (dusky violet)
CLOTH_D = ramp("#3B2F52")
MASK = ramp("#24202A")
STITCH = h("#8C7A9E")
BUCKLE = h("#9AA0A8")
KSTEEL = ramp("#7A8291")         # dark knife steel
VIOLET = ramp("#8E7BF2")         # mana: violet core ...
CYANV = ramp("#5FD8EA")          # ... with cyan highlights


# ---------------------------------------------------------------- painters
def hide(face, x, y, w, hh, r=HIDE):
    """Tight leather: stitched seams on the top and bottom rows of the sides, soft creases."""
    if side(face) and hh >= 3 and y in (0, hh - 1) and x % 2 == 1:
        return STITCH
    k = r.index(shade(r, face, x, y, w, hh, rim=False))
    if side(face) and (x * 3 + y) % 7 == 0:
        k -= 1
    return n(r[max(0, min(6, k))], 0.05)


def hide_dark(face, x, y, w, hh):
    return hide(face, x, y, w, hh, HIDE_D)


def cloth(face, x, y, w, hh, r=CLOTH):
    """Dyed cloth: woven texture, ragged see-through bottom row on the sides."""
    if side(face) and hh >= 3 and y == hh - 1 and (x * 5 + w) % 3 == 0:
        return CLEAR
    k = r.index(shade(r, face, x, y, w, hh, rim=False))
    k += 1 if (x + 2 * y) % 5 == 0 else 0
    if (x * 7 + y * 3) % 13 == 0:
        k -= 1                                                             # patch / darker scrap
    return n(r[max(0, min(6, k))], 0.05)


def cloth_dark(face, x, y, w, hh):
    return cloth(face, x, y, w, hh, CLOTH_D)


def strap(face, x, y, w, hh):
    """Dark strap with a steel buckle in the middle."""
    if side(face) and abs(x - w // 2) <= 0 and hh >= 1:
        return BUCKLE
    return n(shade(W.LEATHER_D, face, x, y, w, hh, rim=False), 0.04)


def mask_cloth(face, x, y, w, hh):
    if face == "north" and y == 0:
        return n(MASK[4], 0.03)                                            # lit upper hem
    return n(shade(MASK, face, x, y, w, hh, rim=False), 0.05)


def hood(face, x, y, w, hh):
    """Hood: dark cloth, face opening on the front (see-through), deeper shadow round it."""
    if face == "north" and 1 < x < w - 2 and 1 < y:
        return CLEAR
    if face == "north" and y >= 1 and x in (1, w - 2):
        return n(CLOTH_D[0], 0.03)
    return cloth(face, x, y, w, hh, CLOTH_D)


def knife(face, x, y, w, hh):
    """Knife handle in a sheath: steel pommel on top, leather wraps below."""
    if y == 0:
        return n(KSTEEL[5], 0.03)
    return n(HIDE[1 if y % 2 else 3], 0.04)


def vein(face, x, y, w, hh):
    i = 4 if (x + y) % 3 else 5
    return (n((CYANV if (x + y) % 4 == 0 else VIOLET)[6 if face == "up" else i], 0.03), True)


def vein_hide(face, x, y, w, hh):
    """Leather with a thin violet vein down the middle of the front."""
    if face == "north" and x == w // 2 and 0 < y < hh - 1:
        return (VIOLET[4] if y % 2 else CYANV[4], True)
    return hide(face, x, y, w, hh)


def gem(face, x, y, w, hh):
    if face in ("north", "south"):
        cx, cy = (w - 1) / 2, (hh - 1) / 2
        d = abs(x - cx) + abs(y - cy)
        return (CYANV[6] if d < 1 else VIOLET[5] if d < 2 else VIOLET[3], True)
    return (VIOLET[4 if face == "up" else 3], True)


# ================================================================ worn armor
helmet_cubes = [
    C([-4.6, 23.4, -4.6], [9.2, 8.8, 9.2], hood),                          # hood (open face)
    C([-1.4, 31.4, -3.2], [2.8, 1.2, 3.6], cloth_dark, [-18, 0, 0], [0, 31.6, -1.4]),   # hood peak
    C([-4.3, 23.5, -5], [8.6, 3.2, 0.7], mask_cloth),                       # cloth mask over mouth and nose
    C([-4.5, 22.4, -1.2], [9, 1.4, 5.8], cloth_dark),                       # hood drape on the neck
    C([3.6, 23.2, -5.2], [1, 2.2, 0.8], ivory_down),                        # fang tied to the mask
]
helm_vein_cubes = [
    C([-4.7, 28.8, -4.8], [9.4, 0.5, 0.5], vein),                           # faint vein along the hood brim
]

body_cubes = [
    C([-4.3, 12, -2.3], [8.6, 12, 4.6], hide),                              # tight leather jerkin
    C([-4.9, 22.2, -2.9], [9.8, 2, 5.8], cloth),                            # scarf round the neck
    C([-5.4, 17, -2.9], [10.8, 1.4, 0.6], strap, [0, 0, 38], [0, 17.7, -2.6]),    # bandolier (front)
    C([-5.4, 17, 2.3], [10.8, 1.4, 0.6], strap, [0, 0, -38], [0, 17.7, 2.6]),     # bandolier (back)
    C([-2.6, 18.4, -3.6], [1, 2.4, 0.8], knife, [0, 0, 38], [-2.1, 18.4, -3.2]),  # throwing knives on the strap
    C([0.4, 16, -3.6], [1, 2.4, 0.8], knife, [0, 0, 38], [0.9, 16, -3.2]),
    C([-4.7, 11.6, -2.8], [9.4, 1.6, 5.6], hide_dark),                      # belt
    C([3.6, 8.2, -1], [1.2, 4, 2], hide_dark),                              # sheathed knife on the left hip
    C([3.8, 12, -0.6], [0.8, 1.6, 1.2], knife),
    C([-1.9, 7.4, -2.8], [3.8, 4.4, 0.6], cloth, [5, 0, 0], [0, 11.8, -2.6]),     # cloth flap
    C([-4, 10.2, -3.1], [1, 2.2, 0.6], ivory_down),                         # fang on the belt
]
chest_gem_cubes = [
    C([-0.8, 21.4, -3.3], [1.6, 1.6, 0.6], gem),                            # scarf clasp
    C([-0.5, 13.2, -2.55], [1, 7, 0.3], vein),                              # vein down the jerkin
]
cape_cubes = [
    C([-4, 12.6, 2.4], [8, 10.4, 0.7], cloth_dark, [5, 0, 0], [0, 23, 2.6]),      # short tattered cloak
]

right_arm_cubes = [
    C([-8.8, 20.8, -2.6], [4.6, 2.2, 5.2], hide_dark, [0, 0, 8], [-5, 22, 0]),    # leather shoulder pad
    C([-8.2, 14.8, -2.2], [4.4, 6, 4.4], cloth),                            # wrapped sleeve
    C([-8.4, 11.8, -2.4], [4.8, 3.6, 4.8], vein_hide),                      # bracer
    C([-9.1, 12.4, -0.5], [1, 2, 1], ivory, [0, 0, 20], [-8.4, 13.4, 0]),   # fang spike on the bracer
    C([-8.5, 15.6, -2.5], [5, 0.8, 5], strap),                              # arm strap
]
left_arm_cubes = mirror(right_arm_cubes)

right_leg_cubes = [
    C([-4.2, 4.6, -2.2], [4.6, 7.4, 4.6], hide),                            # leather trousers
    C([-4.4, 8.6, -2.5], [5, 1, 5], strap),                                 # thigh strap
    C([-4.9, 5.8, -0.8], [0.8, 3.6, 1.6], hide_dark),                       # thigh sheath
    C([-4.9, 9.4, -0.6], [0.8, 1.4, 1.2], knife),
    C([-3.9, 4.2, -2.8], [4, 2, 0.8], vein_hide),                           # knee pad
]
left_leg_cubes = mirror(right_leg_cubes)

right_boot_cubes = [
    C([-4.2, 0, -2.3], [4.6, 4, 4.6], cloth_dark),                          # soft wrapped boot
    C([-4.4, 2.4, -2.5], [5, 0.6, 5], strap),                               # ankle strap
    C([-4.2, 0, -3.2], [4.6, 1.6, 1], hide),                                # leather toe
    C([-4.4, -0.3, -3.4], [5, 0.7, 5.8], hide_dark),                        # thin sole
    C([-3.4, 1.4, -2.75], [0.5, 2.6, 0.4], vein),                           # vein on the shin wrap
]
left_boot_cubes = mirror(right_boot_cubes)

armor_bones = [
    ("armorHead", None, [0, 24, 0], helmet_cubes),
    ("helmVein", "armorHead", [0, 29, -4.5], helm_vein_cubes),
    ("armorBody", None, [0, 24, 0], body_cubes),
    ("chestGem", "armorBody", [0, 22.2, -3], chest_gem_cubes),
    ("cape", "armorBody", [0, 23, 2.6], cape_cubes),
    ("armorRightArm", None, [-5, 22, 0], right_arm_cubes),
    ("armorLeftArm", None, [5, 22, 0], left_arm_cubes),
    ("armorRightLeg", None, [-1.9, 12, 0], right_leg_cubes),
    ("armorLeftLeg", None, [1.9, 12, 0], left_leg_cubes),
    ("armorRightBoot", None, [-1.9, 12, 0], right_boot_cubes),
    ("armorLeftBoot", None, [1.9, 12, 0], left_boot_cubes),
]


# ================================================================ twin blades (grip at the origin, blades up and down)
def dark_blade(face, x, y, w, hh):
    """Dark steel with a bright honed edge on one side and a darker spine on the other."""
    if face in ("north", "south"):
        if x == w - 1:
            i = 6 if face == "north" else 5                                # honed edge
        elif x == 0:
            i = 1                                                          # spine
        else:
            i = 3 if face == "north" else 2
        return n(KSTEEL[i], 0.02)
    return n(KSTEEL[6 if face in ("up", "east") else 2], 0.02)


def wraps(face, x, y, w, hh):
    """Leather grip wraps with a violet cord every few rows."""
    if side(face) and y % 3 == 0:
        return n(CLOTH[4], 0.04)
    return n(HIDE[2 if (x + y) % 2 else 4], 0.04)


def blade_half(sign):
    """One curved blade: straight body, then two segments bending towards the edge. sign=-1 mirrors it (x,y -> -x,-y)."""
    # (origin, size, rotation z, pivot) for the upper blade; the lower one is the point reflection.
    parts = [
        ([-0.9, 3.6, -0.35], [1.8, 6.4, 0.7], 0, None),
        ([-0.8, 9.6, -0.35], [1.7, 3.2, 0.7], -12, [0.05, 9.8, 0]),
        ([-0.6, 12.4, -0.3], [1.3, 2.6, 0.6], -28, [0.7, 12.6, 0]),
    ]
    out = []
    for o, s, rz, piv in parts:
        if sign < 0:
            o = [-(o[0] + s[0]), -(o[1] + s[1]), o[2]]
            piv = [-piv[0], -piv[1], piv[2]] if piv else None
        out.append(C(o, s, dark_blade, [0, 0, rz] if rz else None, piv))
    return out


blade_cubes = [
    C([-0.8, -3, -0.8], [1.6, 6, 1.6], wraps),                              # leather grip
    C([-2.2, 3, -0.9], [4.4, 0.8, 1.8], ivory),                             # fang guard (upper)
    C([-2.2, -3.8, -0.9], [4.4, 0.8, 1.8], ivory),                          # fang guard (lower)
    C([-3.2, 3.2, -0.6], [1.2, 1.6, 1.2], ivory, [0, 0, 30], [-2.2, 3.4, 0]),   # fang tips curling out
    C([2, -4.8, -0.6], [1.2, 1.6, 1.2], ivory, [0, 0, 30], [2.2, -3.4, 0]),
] + blade_half(1) + blade_half(-1)
spine_vein_cubes = [
    C([-0.95, 4, -0.4], [0.3, 5.6, 0.8], vein),                             # veins along the spines
    C([0.65, -9.6, -0.4], [0.3, 5.6, 0.8], vein),
]
grip_gem_cubes = [
    C([-1.1, -0.6, -1.1], [2.2, 1.2, 2.2], gem, [0, 45, 0], [0, 0, 0]),     # mana gem in the middle of the grip
]
blade_bones = [
    ("blade", None, [0, 0, 0], blade_cubes),
    ("vein", "blade", [0, 0, 0], spine_vein_cubes),
    ("crystal", "blade", [0, 0, 0], grip_gem_cubes),
]


# ================================================================ animations and item models
def write_armor_animations():
    W.write_json(ANIM, {"format_version": "1.8.0", "animations": {"idle": {"loop": True, "animation_length": W.L,
        "bones": {
            "helmVein": {"scale": W.keys(lambda p: [W.pulse(p, 0.06), W.pulse(p, 0.4), W.pulse(p, 0.4)])},
            "chestGem": {"scale": W.keys(lambda p: [W.pulse(p, 0.12)] * 3)},
            "cape": {"rotation": W.keys(lambda p: [3 * math.sin(2 * math.pi * p), 0, 0])},
        }}}})


def write_blade_animations():
    W.write_json(BLADES_ANIM, {"format_version": "1.8.0", "animations": {"idle": {"loop": True,
        "animation_length": W.L, "bones": {
            "vein": {"scale": W.keys(lambda p: [W.pulse(p, 0.3), 1, W.pulse(p, 0.3)])},
            "crystal": {"scale": W.keys(lambda p: [W.pulse((p + 0.5) % 1, 0.2)] * 3)},
        }}}})


def write_blade_models():
    # Same scheme as the greatsword (see tools/generate_warrior_gear.py): DungeonWeaponRenderer draws the GeckoLib
    # model in the hands and the icon model in the GUI, on the ground and in item frames.
    W.write_json(BLADES_MODEL, {
        "parent": "builtin/entity",
        "gui_light": "front",
        "textures": {"particle": f"dungeonmanager:item/{BLADES}_icon"},
        "display": {
            "thirdperson_righthand": {"rotation": [0, -90, 10], "translation": [0, 1, 0.5], "scale": [0.75, 0.75, 0.75]},
            "thirdperson_lefthand": {"rotation": [0, 90, -10], "translation": [0, 1, 0.5], "scale": [0.75, 0.75, 0.75]},
            "firstperson_righthand": {"rotation": [0, -90, -20], "translation": [1.13, 3.2, 0],
                                      "scale": [0.6, 0.6, 0.6]},
            "firstperson_lefthand": {"rotation": [0, 90, 20], "translation": [1.13, 3.2, 0],
                                     "scale": [0.6, 0.6, 0.6]},
            **{m: {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]}
               for m in ("gui", "ground", "fixed")},
        },
    }, indent=2)
    W.write_json(BLADES_ICON_MODEL, {"parent": "minecraft:item/generated",
                                     "textures": {"layer0": f"dungeonmanager:item/{BLADES}_icon"}}, indent=2)


if __name__ == "__main__":
    W.build(armor_bones, "assassin_t1", GEO, TEX, GLOW, (3, 3.5, [0, 1.25, 0]))
    write_armor_animations()
    W.build(blade_bones, BLADES, BLADES_GEO, BLADES_TEX, BLADES_GLOW, (3, 3, [0, 0, 0]))
    write_blade_animations()
    write_blade_models()
