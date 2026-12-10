# Generates the GeckoLib models of the ranger set of floors 1-5 ("Thicket Stalker", fase 28):
#   worn armor:  geo/item/armor/ranger_t1.geo.json, textures/item/armor/ranger_t1(_glowmask).png,
#                animations/item/armor/ranger_t1.animation.json (idle: the mana veins pulse, the cape sways)
#   longbow:     geo/item/ranger_t1_longbow.geo.json, textures/item/ranger_t1_longbow(_glowmask).png,
#                animations/item/ranger_t1_longbow.animation.json (idle: the grip gem pulses),
#                models/item/ranger_t1_longbow.json (builtin/entity, the vanilla bow hand transforms) and
#                models/item/ranger_t1_longbow_icon.json (item/generated, the 32x32 icon drawn by
#                tools/generate_item_sprites.py into textures/item/ranger_t1_longbow_icon.png).
# Usage (from the project root):  python tools/generate_ranger_gear.py
#
# Reuses the geometry, texture packing and painters of tools/generate_warrior_gear.py (same GeoArmorRenderer bones
# and vanilla biped coordinates, front is -z).
# Look: moss-green and brown leather, a hood with a short cape, a quiver on the back, an archer's bracer on the bow
# arm, feathers, wolf fangs and green-cyan mana veins.
#
# The longbow is posed by code (client/gear/DungeonBowRenderer): its bones must keep these names and pivots.
#   bow           root, rotated -45 deg on z so the bow lies on the diagonal of the vanilla bow sprite (belly to the
#                 top-left, string to the bottom-right) and the vanilla bow display transforms fit.
#   limb_upper /  pivot at the ends of the grip; they bend back towards the string.
#   limb_lower
#   string_upper/ children of the limbs, pivot at the tips, 13 px long down/up to the nock.
#   string_lower
#   arrow         hidden at rest; pulled back with the string.
# The bow is designed in the render frame (x towards the string) and mirrored on x for the geo file, because
# GeckoLib mirrors x when it bakes a Bedrock model.
import math, os, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import generate_warrior_gear as W  # noqa: E402
from generate_warrior_gear import C, CLEAR, h, mirror, n, ramp, shade, side, ivory, ivory_down  # noqa: E402

ROOT = W.ROOT
GEO = f"{ROOT}/geo/item/armor/ranger_t1.geo.json"
TEX = f"{ROOT}/textures/item/armor/ranger_t1.png"
GLOW = f"{ROOT}/textures/item/armor/ranger_t1_glowmask.png"
ANIM = f"{ROOT}/animations/item/armor/ranger_t1.animation.json"
BOW = "ranger_t1_longbow"
BOW_GEO = f"{ROOT}/geo/item/{BOW}.geo.json"
BOW_TEX = f"{ROOT}/textures/item/{BOW}.png"
BOW_GLOW = f"{ROOT}/textures/item/{BOW}_glowmask.png"
BOW_ANIM = f"{ROOT}/animations/item/{BOW}.animation.json"
BOW_MODEL = f"{ROOT}/models/item/{BOW}.json"
BOW_ICON_MODEL = f"{ROOT}/models/item/{BOW}_icon.json"

W.rng.seed(2828)

MOSS = ramp("#4F6B3A")           # moss-green leather and cloth
MOSS_D = ramp("#34472A")
HIDE = ramp("#6B4F35")           # brown leather
HIDE_D = ramp("#4A3624")
YEW = ramp("#6A4A2C")            # bow wood
FEATHER = ramp("#D8D2BC")
STITCH = h("#A89A72")
BUCKLE = h("#C79A3E")            # brass
ARROWHEAD = ramp("#8D949B")
GREEN = ramp("#5FE39A")          # mana: green core ...
CYANG = ramp("#5FD8EA")          # ... with cyan highlights


# ---------------------------------------------------------------- painters
def hide(face, x, y, w, hh, r=HIDE):
    """Leather: stitched seams on the top and bottom rows of the sides, soft creases."""
    if side(face) and hh >= 3 and y in (0, hh - 1) and x % 2 == 1:
        return STITCH
    k = r.index(shade(r, face, x, y, w, hh, rim=False))
    if side(face) and (x * 3 + y) % 7 == 0:
        k -= 1
    return n(r[max(0, min(6, k))], 0.05)


def hide_dark(face, x, y, w, hh):
    return hide(face, x, y, w, hh, HIDE_D)


def moss(face, x, y, w, hh, r=MOSS):
    """Moss-green cloth: woven texture, frayed see-through bottom row on the sides, darker leaf patches."""
    if side(face) and hh >= 3 and y == hh - 1 and (x * 5 + w) % 3 == 0:
        return CLEAR
    k = r.index(shade(r, face, x, y, w, hh, rim=False))
    k += 1 if (x + 2 * y) % 5 == 0 else 0
    if (x * 7 + y * 3) % 11 == 0:
        k -= 1
    return n(r[max(0, min(6, k))], 0.06)


def moss_dark(face, x, y, w, hh):
    return moss(face, x, y, w, hh, MOSS_D)


def hood(face, x, y, w, hh):
    """Hood: moss cloth with the face opening on the front (see-through), deeper shadow round it."""
    if face == "north" and 1 < x < w - 2 and 1 < y:
        return CLEAR
    if face == "north" and y >= 1 and x in (1, w - 2):
        return n(MOSS_D[0], 0.03)
    return moss(face, x, y, w, hh, MOSS_D)


def strap(face, x, y, w, hh):
    """Dark strap with a brass buckle in the middle."""
    if side(face) and abs(x - w // 2) <= 0 and hh >= 1:
        return BUCKLE
    return n(shade(HIDE_D, face, x, y, w, hh, rim=False), 0.04)


def feather(face, x, y, w, hh):
    """Fletching: pale feather with a dark tip."""
    if y == 0:
        return n(h("#3A3A30"), 0.03)
    return n(FEATHER[4 if (x + y) % 2 else 3], 0.04)


def feather_green(face, x, y, w, hh):
    if y == 0:
        return n(h("#3A3A30"), 0.03)
    return n(MOSS[5 if (x + y) % 2 else 4], 0.04)


def vein(face, x, y, w, hh):
    i = 4 if (x + y) % 3 else 5
    return (n((CYANG if (x + y) % 4 == 0 else GREEN)[6 if face == "up" else i], 0.03), True)


def vein_hide(face, x, y, w, hh):
    """Leather with a thin green vein down the middle of the front."""
    if face == "north" and x == w // 2 and 0 < y < hh - 1:
        return (GREEN[4] if y % 2 else CYANG[4], True)
    return hide(face, x, y, w, hh)


def gem(face, x, y, w, hh):
    if face in ("north", "south"):
        cx, cy = (w - 1) / 2, (hh - 1) / 2
        d = abs(x - cx) + abs(y - cy)
        return (CYANG[6] if d < 1 else GREEN[5] if d < 2 else GREEN[3], True)
    return (GREEN[4 if face == "up" else 3], True)


# ================================================================ worn armor
helmet_cubes = [
    C([-4.6, 23.4, -4.6], [9.2, 8.8, 9.2], hood),                            # hood (open face)
    C([-1.4, 31.4, -3.2], [2.8, 1.2, 3.6], moss_dark, [-18, 0, 0], [0, 31.6, -1.4]),   # hood peak
    C([-5.2, 22.2, -3.2], [10.4, 2.2, 7.6], moss),                            # short cape round the neck
    C([2.4, 30.2, 1.2], [0.6, 3.4, 1.2], feather, [0, 0, -25], [2.7, 30.2, 1.8]),  # feather tucked in the hood
    C([-4.2, 22.6, -5.0], [1, 2.2, 0.8], ivory_down),                         # wolf fang on the cape
]
helm_vein_cubes = [
    C([-4.7, 28.8, -4.8], [9.4, 0.5, 0.5], vein),                             # faint vein along the hood brim
]

body_cubes = [
    C([-4.3, 12, -2.3], [8.6, 12, 4.6], moss),                                # moss jerkin
    C([-4.6, 12.2, -2.6], [9.2, 3.6, 5.2], hide),                             # leather waist
    C([-5.4, 17, -2.9], [10.8, 1.4, 0.6], strap, [0, 0, -40], [0, 17.7, -2.6]),   # quiver strap (front)
    C([-4.7, 11.6, -2.8], [9.4, 1.6, 5.6], hide_dark),                        # belt
    C([-1.9, 7.4, -2.8], [3.8, 4.4, 0.6], moss_dark, [5, 0, 0], [0, 11.8, -2.6]),  # cloth flap
    C([3.4, 10.2, -3.1], [1, 2.2, 0.6], ivory_down),                          # fang on the belt
]
quiver_cubes = [
    C([0.6, 13.5, 2.4], [2.8, 9.5, 2.6], hide_dark, [0, 0, -22], [2, 18, 3.7]),     # quiver on the back
    C([0.4, 13.2, 2.2], [3.2, 0.8, 3.0], strap, [0, 0, -22], [2, 18, 3.7]),         # bottom rim
    C([0.4, 22.4, 2.2], [3.2, 0.8, 3.0], strap, [0, 0, -22], [2, 18, 3.7]),         # top rim
    C([0.9, 23.2, 2.8], [0.8, 2.6, 0.8], feather, [0, 0, -22], [2, 18, 3.7]),       # fletchings out of the quiver
    C([1.9, 23.2, 3.2], [0.8, 3.0, 0.8], feather_green, [0, 0, -22], [2, 18, 3.7]),
    C([2.7, 23.2, 2.7], [0.8, 2.4, 0.8], feather, [0, 0, -22], [2, 18, 3.7]),
]
chest_gem_cubes = [
    C([-0.8, 21.4, -3.6], [1.6, 1.6, 0.6], gem),                              # cape clasp
    C([-0.5, 15.8, -2.55], [1, 5, 0.3], vein),                                # vein down the jerkin
]
cape_cubes = [
    C([-4.2, 13.4, 2.4], [5.0, 9.6, 0.7], moss_dark, [5, 0, 0], [0, 23, 2.6]),    # short cape (beside the quiver)
]

right_arm_cubes = [
    C([-8.8, 20.8, -2.6], [4.6, 2.2, 5.2], hide, [0, 0, 8], [-5, 22, 0]),     # leather shoulder
    C([-8.2, 14.8, -2.2], [4.4, 6, 4.4], moss),                               # sleeve
    C([-8.4, 12.2, -2.4], [4.8, 2.8, 4.8], hide_dark),                        # glove cuff
]
left_arm_cubes = mirror(right_arm_cubes) + [
    C([3.6, 11.6, -2.6], [5.0, 4.6, 5.2], vein_hide),                         # archer's bracer on the bow arm
    C([3.4, 13.4, -2.8], [5.4, 0.8, 5.6], strap),
    C([8.4, 12.6, -0.5], [1, 2, 1], ivory, [0, 0, -20], [8.4, 13.4, 0]),      # fang on the bracer
]

right_leg_cubes = [
    C([-4.2, 4.6, -2.2], [4.6, 7.4, 4.6], hide),                              # leather trousers
    C([-4.4, 8.6, -2.5], [5, 1, 5], strap),                                   # thigh strap
    C([-3.9, 4.2, -2.8], [4, 2, 0.8], vein_hide),                             # knee pad
]
left_leg_cubes = mirror(right_leg_cubes)

right_boot_cubes = [
    C([-4.2, 0, -2.3], [4.6, 4, 4.6], hide),                                  # soft leather boot
    C([-4.5, 3.0, -2.6], [5.2, 1.4, 5.2], moss_dark),                         # folded moss cuff
    C([-4.4, 1.6, -2.5], [5, 0.6, 5], strap),                                 # ankle strap
    C([-4.2, 0, -3.2], [4.6, 1.6, 1], hide_dark),                             # toe
    C([-4.4, -0.3, -3.4], [5, 0.7, 5.8], hide_dark),                          # thin sole
    C([-3.4, 0.6, -2.75], [0.5, 2.4, 0.4], vein),                             # vein on the shin
]
left_boot_cubes = mirror(right_boot_cubes)

armor_bones = [
    ("armorHead", None, [0, 24, 0], helmet_cubes),
    ("helmVein", "armorHead", [0, 29, -4.5], helm_vein_cubes),
    ("armorBody", None, [0, 24, 0], body_cubes),
    ("quiver", "armorBody", [2, 18, 3.7], quiver_cubes),
    ("chestGem", "armorBody", [0, 22.2, -3], chest_gem_cubes),
    ("cape", "armorBody", [0, 23, 2.6], cape_cubes),
    ("armorRightArm", None, [-5, 22, 0], right_arm_cubes),
    ("armorLeftArm", None, [5, 22, 0], left_arm_cubes),
    ("armorRightLeg", None, [-1.9, 12, 0], right_leg_cubes),
    ("armorLeftLeg", None, [1.9, 12, 0], left_leg_cubes),
    ("armorRightBoot", None, [-1.9, 12, 0], right_boot_cubes),
    ("armorLeftBoot", None, [1.9, 12, 0], left_boot_cubes),
]


# ================================================================ longbow (render frame: grip at the origin, bow up
# along +y, belly at -x, string at +x)
STRING_X = 1.6      # x of the string at rest
STRING_HALF = 13    # tip to nock (DungeonBowRenderer.STRING_HALF)


def yew(face, x, y, w, hh):
    """Yew limb: grain along the length, lighter belly."""
    k = YEW.index(shade(YEW, face, x, y, w, hh, rim=False))
    if (y + x * 2) % 4 == 0:
        k -= 1
    return n(YEW[max(0, min(6, k))], 0.05)


def wraps(face, x, y, w, hh):
    """Moss cord wrapped round the grip."""
    if side(face) and y % 2 == 0:
        return n(MOSS[2], 0.04)
    return n(MOSS[4 if (x + y) % 2 else 3], 0.04)


def string(face, x, y, w, hh):
    return n(h("#E8E2D0"), 0.03)


def shaft(face, x, y, w, hh):
    return n(YEW[5 if face == "up" else 4], 0.04)


def head(face, x, y, w, hh):
    return n(ARROWHEAD[5 if face in ("up", "north") else 3], 0.03)


def R(o, s, p, rot=None, piv=None):
    """A cube given in the render frame, mirrored on x for the geo file (GeckoLib mirrors it back)."""
    go = [-(o[0] + s[0]), o[1], o[2]]
    grot = [rot[0], -rot[1], -rot[2]] if rot else None
    gpiv = [-piv[0], piv[1], piv[2]] if piv else None
    return C(go, s, p, grot, gpiv)


def flip_y(o, s):
    return [o[0], -(o[1] + s[1]), o[2]]


def limb(sign):
    """One limb from the grip to the tip, stepping back towards the string; sign=-1 is the lower one."""
    parts = [
        ([-0.8, 2.5, -0.7], [1.6, 3.5, 1.4], yew),
        ([-0.5, 6.0, -0.6], [1.4, 3.5, 1.2], yew),
        ([0.0, 9.5, -0.5], [1.2, 2.8, 1.0], yew),
        ([0.4, 12.3, -0.55], [1.4, 1.3, 1.1], ivory),                         # wolf-fang nock at the tip
        ([-0.95, 3.2, -0.2], [0.3, 5.6, 0.4], vein),                          # green vein on the belly
    ]
    return [R(o if sign > 0 else flip_y(o, s), s, p) for o, s, p in parts]


def string_half(sign):
    o, s = [STRING_X - 0.15, 0, -0.15], [0.3, STRING_HALF, 0.3]
    return [R(o if sign > 0 else flip_y(o, s), s, string)]


bow_cubes = [
    R([-1, -2.5, -1], [2, 5, 2], wraps),                                      # moss-wrapped grip
    R([-1.2, 2.2, -1.1], [2.4, 0.6, 2.2], ivory),                             # fang collars round the grip
    R([-1.2, -2.8, -1.1], [2.4, 0.6, 2.2], ivory),
    R([0.4, -4.5, -0.3], [0.6, 2.6, 0.6], feather),                           # feather hanging from the grip
]
gem_cubes = [
    R([-1.5, -0.6, -0.6], [0.6, 1.2, 1.2], gem),                              # mana gem on the front of the grip
]
arrow_cubes = [                                                               # nocked at the string at rest
    R([STRING_X - 15, -0.15, -1.45], [15, 0.3, 0.3], shaft),
    R([STRING_X - 16.4, -0.55, -1.6], [1.4, 1.1, 0.6], head),
    R([STRING_X - 2.6, -0.7, -1.4], [2.4, 1.4, 0.2], feather),
]
bow_bones = [
    ("bow", None, [0, 0, 0], bow_cubes),
    ("crystal", "bow", [1.2, 0, 0], gem_cubes),                     # geo x of the gem (mirrored)
    ("limb_upper", "bow", [0, 2.5, 0], limb(1)),
    ("string_upper", "limb_upper", [-STRING_X, STRING_HALF, 0], string_half(1)),
    ("limb_lower", "bow", [0, -2.5, 0], limb(-1)),
    ("string_lower", "limb_lower", [-STRING_X, -STRING_HALF, 0], string_half(-1)),
    ("arrow", "bow", [0, 0, 0], arrow_cubes),
]


# ================================================================ animations and item models
def write_armor_animations():
    W.write_json(ANIM, {"format_version": "1.8.0", "animations": {"idle": {"loop": True, "animation_length": W.L,
        "bones": {
            "helmVein": {"scale": W.keys(lambda p: [W.pulse(p, 0.06), W.pulse(p, 0.4), W.pulse(p, 0.4)])},
            "chestGem": {"scale": W.keys(lambda p: [W.pulse(p, 0.12)] * 3)},
            "cape": {"rotation": W.keys(lambda p: [3 * math.sin(2 * math.pi * p), 0, 0])},
        }}}})


def write_bow_animations():
    # Only the gem: the limbs, strings and arrow are posed by DungeonBowRenderer every frame.
    W.write_json(BOW_ANIM, {"format_version": "1.8.0", "animations": {"idle": {"loop": True,
        "animation_length": W.L, "bones": {
            "crystal": {"scale": W.keys(lambda p: [W.pulse(p, 0.2)] * 3)},
        }}}})


def rotate_root():
    """Lays the bow on the diagonal of the vanilla bow sprite (bone rotation, which build() does not write)."""
    with open(BOW_GEO, encoding="utf-8") as f:
        import json
        geo = json.load(f)
    for bone in geo["minecraft:geometry"][0]["bones"]:
        if bone["name"] == "bow":
            bone["rotation"] = [0, 0, -45]
    W.write_json(BOW_GEO, geo)


def write_bow_models():
    # DungeonWeaponRenderer draws the GeckoLib model in the hands and the icon model in the GUI, on the ground and in
    # item frames. The hand transforms are the vanilla bow's (the model lies on the same diagonal), scaled down
    # because the longbow is longer than the vanilla sprite.
    W.write_json(BOW_MODEL, {
        "parent": "builtin/entity",
        "gui_light": "front",
        "textures": {"particle": f"dungeonmanager:item/{BOW}_icon"},
        "display": {
            "thirdperson_righthand": {"rotation": [-80, 260, -40], "translation": [-1, -2, 2.5],
                                      "scale": [0.7, 0.7, 0.7]},
            "thirdperson_lefthand": {"rotation": [-80, -280, 40], "translation": [-1, -2, 2.5],
                                     "scale": [0.7, 0.7, 0.7]},
            "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.13, 3.2, 1.13],
                                      "scale": [0.55, 0.55, 0.55]},
            "firstperson_lefthand": {"rotation": [0, 90, -25], "translation": [1.13, 3.2, 1.13],
                                     "scale": [0.55, 0.55, 0.55]},
            **{m: {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]}
               for m in ("gui", "ground", "fixed")},
        },
    }, indent=2)
    W.write_json(BOW_ICON_MODEL, {"parent": "minecraft:item/generated",
                                  "textures": {"layer0": f"dungeonmanager:item/{BOW}_icon"}}, indent=2)


if __name__ == "__main__":
    W.build(armor_bones, "ranger_t1", GEO, TEX, GLOW, (3, 3.5, [0, 1.25, 0]))
    write_armor_animations()
    W.build(bow_bones, BOW, BOW_GEO, BOW_TEX, BOW_GLOW, (3, 3, [0, 0, 0]))
    rotate_root()
    write_bow_animations()
    write_bow_models()
