# Generates the mana anvil (fase 25b) for GeckoLib:
#   geo/block/mana_anvil.geo.json, textures/block/mana_anvil(_glowmask).png,
#   animations/block/mana_anvil.animation.json (idle, upgrade),
#   blockstates/mana_anvil.json + models/block/mana_anvil.json (only the break particles; GeckoLib draws the block).
# Usage (from the project root):  python tools/generate_mana_anvil.py
#
# The anvil (front = -z = north, turned by the block's FACING; the horn points to +x):
#   - a dark stone stump with iron bands and a band of glowing mana runes;
#   - a dark iron anvil: wide foot, narrow waist, heavy face with a pointed horn and a square heel;
#   - glowing cyan mana veins along the sides of the face and a mana core set in the front of the waist;
#   - two mana crystals growing from the stump;
#   - a floating rune hammer (iron head with a glowing rune, wooden haft) and four runes turning around.
# idle: the hammer floats and sways, the runes turn slowly, the veins and the core pulse.
# upgrade: the hammer strikes the face twice a second, the anvil shakes, the runes rise and spin fast.
# Shares palette, painters and helpers with tools/generate_mana_forge.py.
import math

import generate_mana_forge as f

ROOT = f.ROOT
GEO = f"{ROOT}/geo/block/mana_anvil.geo.json"
TEX = f"{ROOT}/textures/block/mana_anvil.png"
GLOW = f"{ROOT}/textures/block/mana_anvil_glowmask.png"
ANIM = f"{ROOT}/animations/block/mana_anvil.animation.json"
BLOCKSTATE = f"{ROOT}/blockstates/mana_anvil.json"
BLOCK_MODEL = f"{ROOT}/models/block/mana_anvil.json"

C = f.C
MANA = f.MANA
rng = f.rng


def iron_face(face, x, y, w, hh):
    """Top of the anvil: polished, worn iron with hammer marks."""
    if face == "up":
        i = 5 if rng.random() < 0.15 else 4
        return f.n(f.IRON[i], 0.03)
    return f.iron(face, x, y, w, hh)


def veined(face, x, y, w, hh):
    """Side of the face with a glowing mana vein running along it."""
    if face in ("north", "south") and y == hh // 2 and (x + y) % 5 != 0:
        return (MANA[4] if x % 3 else MANA[6], True)
    return f.iron(face, x, y, w, hh)


def core(face, x, y, w, hh):
    return (MANA[6] if (x, y) == (0, 0) else MANA[4], True)


def stump(face, x, y, w, hh):
    if face not in ("up", "down") and y in (1, hh - 2):
        return f.iron(face, x, y, w, hh, f.IRON_D)                          # iron bands
    return f.stone(face, x, y, w, hh)


def hammer_head(face, x, y, w, hh):
    if face in ("north", "south") and 0 < x < w - 1 and 0 < y < hh - 1:
        return (MANA[5], True)                                              # rune on the head
    return f.iron(face, x, y, w, hh)


def ring_runes(n=4, radius=7.5, height=15.0):
    out = []
    for k in range(n):
        a = 2 * math.pi * k / n + math.pi / 4
        cx, cz = radius * math.sin(a), -radius * math.cos(a)
        out.append(C([cx - 0.5, height, cz - 0.5], [1, 2, 1], f.rune, [0, -math.degrees(a), 0], [cx, height + 1, cz]))
    return out


# (name, parent, pivot, cubes)
bones = [
    ("root", None, [0, 0, 0], []),
    ("stump", "root", [0, 0, 0], [
        C([-7, 0, -7], [14, 1.5, 14], f.stone),                            # plinth
        C([-6, 1.5, -6], [12, 3, 12], stump),                              # stump
        C([-6.5, 4.5, -6.5], [13, 1, 13], f.rune_band),                    # rune slab
    ]),
    ("crystals", "root", [0, 5.5, 0], [
        C([-6.2, 5.5, 4.2], [1.5, 3, 1.5], f.crystal, [0, 45, 0], [-5.5, 5.5, 5]),
        C([-5.2, 5.5, 5.2], [0.8, 2, 0.8], f.crystal, [0, 0, 20], [-4.8, 5.5, 5.6]),
        C([4.8, 5.5, -6.0], [1.4, 2.6, 1.4], f.crystal, [0, 30, 0], [5.5, 5.5, -5.3]),
    ]),
    ("anvil", "root", [0, 5.5, 0], [
        C([-5, 5.5, -3.5], [10, 2, 7], f.iron_d),                          # foot
        C([-3.5, 7.5, -2.5], [7, 1, 5], f.iron_d),                         # foot step
        C([-2, 8.5, -1.75], [4, 2.5, 3.5], f.iron_d),                      # waist
        C([-6, 11, -2.5], [11, 3, 5], veined),                           # face block
        C([-6, 14, -2.5], [11, 0.6, 5], iron_face),                      # polished top
        C([-7, 11.6, -2], [1, 2.8, 4], f.iron),                          # heel
        C([5, 11.6, -2], [2, 2.6, 4], f.iron),                         # horn (base)
        C([6.8, 12.2, -1.3], [1.8, 1.8, 2.6], f.iron, [0, 0, -8], [6.8, 13, 0]),   # horn (middle)
        C([8.2, 12.9, -0.7], [1.4, 1, 1.4], f.iron, [0, 0, -16], [8.2, 13.4, 0]),  # horn (tip)
    ]),
    ("core", "anvil", [0, 9.75, -1.75], [C([-1, 9, -2.1], [2, 1.5, 0.6], core)]),
    ("hammer", "root", [-3, 19, 0], [
        C([-3.5, 17.5, -0.5], [1, 7, 1], f.wood),                          # haft
        C([-5.5, 16, -1.25], [5, 2.5, 2.5], hammer_head),                  # head with a rune
        C([-3.75, 24.5, -0.75], [1.5, 0.8, 1.5], f.iron_d),                # pommel
    ]),
    ("runes", "root", [0, 16, 0], ring_runes()),
]


# ---------------------------------------------------------------- animations
TAU = 2 * math.pi
sampled = f.sampled


def idle():
    L, S = 3.0, 24
    s = lambda p, k=1, ph=0.0: math.sin(TAU * k * p + ph)
    return {"loop": True, "animation_length": L, "bones": {
        "hammer": {"position": sampled(L, S, lambda p: [0, 0.6 * s(p), 0]),
                   "rotation": sampled(L, S, lambda p: [0, 8 * s(p), 6 * s(p, 1, 1.0)])},
        "runes": {"rotation": sampled(L, S, lambda p: [0, 90 * p, 0]),     # 4 runes: 90 degrees loop seamlessly
                  "position": sampled(L, S, lambda p: [0, 0.4 * s(p, 2), 0])},
        "core": {"scale": sampled(L, S, lambda p: [1 + 0.12 * (0.5 + 0.5 * s(p, 2))] * 3)},
        "crystals": {"scale": sampled(L, S, lambda p: [1 + 0.04 * s(p)] * 3)},
    }}


def upgrade():
    L, S = 0.5, 20
    s = lambda p, k=1, ph=0.0: math.sin(TAU * k * p + ph)

    def strike(p):
        # raise slowly (0..0.7), fall fast (0.7..0.85) onto the face, short bounce
        if p < 0.7:
            t = p / 0.7
            return [0, 0, -55 * (0.5 - 0.5 * math.cos(math.pi * t))]
        if p < 0.85:
            t = (p - 0.7) / 0.15
            return [0, 0, -55 * (1 - t) + 10 * t]
        t = (p - 0.85) / 0.15
        return [0, 0, 10 * (1 - t)]

    def lift(p):
        return [3.5, -3.5, 0] if p < 0.7 else [3.5 - 1.5 * ((p - 0.7) / 0.3), -3.5 - 1.5 * ((p - 0.7) / 0.3), 0]

    return {"loop": True, "animation_length": L, "bones": {
        "hammer": {"rotation": sampled(L, S, strike), "position": sampled(L, S, lift)},
        "anvil": {"position": sampled(L, S, lambda p: [0, -0.15 if 0.82 < p < 0.92 else 0, 0])},
        "core": {"scale": sampled(L, S, lambda p: [1.25 + 0.2 * s(p)] * 3)},
        "runes": {"rotation": sampled(L, S, lambda p: [0, 360 * p, 0]),
                  "position": sampled(L, S, lambda p: [0, 2.5 + 0.4 * s(p), 0]),
                  "scale": sampled(L, S, lambda p: [1.3, 1.3 + 0.2 * s(p), 1.3])},
        "crystals": {"scale": sampled(L, S, lambda p: [1.1 + 0.1 * s(p)] * 3)},
    }}


# ---------------------------------------------------------------- output
def build(size=64):
    cubes = [c for b in bones for c in b[3]]
    while True:
        try:
            f.pack(cubes, size)
            break
        except RuntimeError:
            size *= 2
    tex, glw = [f.CLEAR] * size * size, [f.CLEAR] * size * size
    for c in cubes:
        w, hh, d = f.dims(c)
        for face, (x0, y0, fw, fh) in f.faces(*c["uv"], w, hh, d).items():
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
        if cs:
            b["cubes"] = []
            for c in cs:
                jc = {"origin": [round(v, 3) for v in c["o"]], "size": [round(v, 3) for v in c["s"]], "uv": c["uv"]}
                if c["rot"]:
                    jc["pivot"] = [round(v, 3) for v in c["piv"]]
                    jc["rotation"] = [round(v, 3) for v in c["rot"]]
                b["cubes"].append(jc)
        out.append(b)
    geo = {"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": "geometry.mana_anvil", "texture_width": size, "texture_height": size,
                        "visible_bounds_width": 2.5, "visible_bounds_height": 2.5, "visible_bounds_offset": [0, 0.75, 0]},
        "bones": out}]}
    f.write_json(GEO, geo)
    f.png(TEX, tex, size, size)
    f.png(GLOW, glw, size, size)
    print(f"geometry.mana_anvil: {len(out)} bones, {len(cubes)} cubes, texture {size}x{size}")


def main():
    build()
    f.write_json(ANIM, {"format_version": "1.8.0", "animations": {"idle": idle(), "upgrade": upgrade()}})
    f.write_json(BLOCKSTATE, {"variants": {f"facing={d}": {"model": "dungeonmanager:block/mana_anvil"}
                                           for d in ("north", "south", "east", "west")}})
    f.write_json(BLOCK_MODEL, {"textures": {"particle": "minecraft:block/anvil"}})


if __name__ == "__main__":
    main()
