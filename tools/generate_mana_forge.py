# Generates the mana forge (fase 25a) for GeckoLib:
#   geo/block/mana_forge.geo.json, textures/block/mana_forge(_glowmask).png,
#   animations/block/mana_forge.animation.json (idle, infuse),
#   blockstates/mana_forge.json + models/block/mana_forge.json (only the break particles; GeckoLib draws the block).
# Usage (from the project root):  python tools/generate_mana_forge.py
#
# The forge (front = -z = north, turned by the block's FACING):
#   - a dark stone-brick base on a plinth, iron-braced corners and a mana crystal set on each corner;
#   - the fire mouth at the front: embers behind an iron grate under an iron arch;
#   - leather-and-wood bellows on the right side (+x) with a nozzle into the fire;
#   - an iron ring on three legs holding the crucible (handles, rim, molten mana, bubbles);
#   - a brick and iron chimney at the back with a hood over the crucible and two chains;
#   - eight mana runes floating in a ring above.
# idle: the molten mana breathes, bubbles pop, the runes turn slowly, the crystals pulse.
# infuse: the bellows pump, the molten mana swells, the runes rise and spin fast, the crucible shakes.
# Embers, molten mana, crystals and runes glow (glowmask).
import json, math, os, random, struct, zlib

ROOT = "src/main/resources/assets/dungeonmanager"
GEO = f"{ROOT}/geo/block/mana_forge.geo.json"
TEX = f"{ROOT}/textures/block/mana_forge.png"
GLOW = f"{ROOT}/textures/block/mana_forge_glowmask.png"
ANIM = f"{ROOT}/animations/block/mana_forge.animation.json"
BLOCKSTATE = f"{ROOT}/blockstates/mana_forge.json"
BLOCK_MODEL = f"{ROOT}/models/block/mana_forge.json"

rng = random.Random(2525)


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


BRICK = ramp("#5A5660")
MORTAR = h("#2C2A30")
STONE = ramp("#6E6A66")
IRON = ramp("#4C5260")
IRON_D = ramp("#363A46")
RIVET = h("#C3CAD1")
WOOD = ramp("#7A5232")
LEATHER = ramp("#734628")
MANA = ramp("#4FD3E6")
EMBER, EMBER_L, SOOT = h("#FF8A2A"), h("#FFD45A"), h("#1C120E")


def side_index(face, x, y, w, hh):
    i = {"up": 4, "down": 1, "north": 3, "south": 2, "east": 3, "west": 2}[face]
    if face not in ("up", "down"):
        if y == 0:
            i += 1
        elif y == hh - 1:
            i -= 1
    return i


# ---------------------------------------------------------------- painters: (face, x, y, w, h) -> colour | (colour, glow)
def brick(face, x, y, w, hh):
    if face in ("up", "down"):
        return n(BRICK[side_index(face, x, y, w, hh)], 0.06)
    row = y // 2
    if y % 2 == 1 or (x + (2 if row % 2 else 0)) % 4 == 0:
        return MORTAR
    i = side_index(face, x, y, w, hh) + (1 if y % 2 == 0 and rng.random() < 0.4 else 0)
    return n(BRICK[max(0, min(6, i))], 0.07)


def stone(face, x, y, w, hh):
    return n(STONE[side_index(face, x, y, w, hh)], 0.06)


def rune_band(face, x, y, w, hh):
    """Top slab: stone with a band of glowing mana runes on the sides."""
    if face not in ("up", "down") and y == hh // 2 and x % 3 == 1:
        return (MANA[5], True)
    return stone(face, x, y, w, hh)


def iron(face, x, y, w, hh, r=IRON):
    if face not in ("up", "down") and hh >= 3 and w >= 2 and (x in (0, w - 1)) and (y in (1, hh - 2)):
        return RIVET
    return n(r[side_index(face, x, y, w, hh)], 0.04)


def iron_d(face, x, y, w, hh):
    return iron(face, x, y, w, hh, IRON_D)


def wood(face, x, y, w, hh):
    i = side_index(face, x, y, w, hh)
    if face not in ("up", "down") and (x + 3 * y) % 5 == 0:
        i -= 1
    return n(WOOD[i], 0.05)


def leather(face, x, y, w, hh):
    i = side_index(face, x, y, w, hh)
    if face not in ("up", "down") and x % 2 == 0:
        i -= 1                                                            # folds of the bellows
    return n(LEATHER[i], 0.06)


def mouth(face, x, y, w, hh):
    if face == "north":
        if y >= hh - 2:
            return (n(EMBER_L if rng.random() < 0.45 else EMBER), True)
        return (n(EMBER), True) if rng.random() < 0.25 else SOOT
    return SOOT


def crucible(face, x, y, w, hh):
    if face == "up":
        return SOOT
    if face not in ("down",) and y == 1 and x % 2 == 0:
        return (MANA[2], True)                                            # mana seeping through the seam
    return iron(face, x, y, w, hh, IRON_D)


def molten(face, x, y, w, hh):
    return (n(MANA[6] if rng.random() < 0.25 else MANA[4], 0.04), True)


def crystal(face, x, y, w, hh):
    i = 6 if y == 0 else 5 if (x + y) % 2 == 0 else 4
    return (MANA[i], True)


def rune(face, x, y, w, hh):
    return (MANA[6] if y == 0 else MANA[5], True)


def chain(face, x, y, w, hh):
    return RIVET if y % 2 == 0 else IRON[1]


def C(o, s, p, rot=None, piv=None):
    return {"o": o, "s": s, "p": p, "rot": rot, "piv": piv}


def runes():
    out = []
    for k in range(8):
        a = 2 * math.pi * k / 8
        cx, cz = 7 * math.sin(a), -7 * math.cos(a)
        out.append(C([cx - 0.5, 17, cz - 0.5], [1, 2, 1], rune, [0, -math.degrees(a), 0], [cx, 18, cz]))
    return out


def corner_crystals():
    out = []
    for sx in (-1, 1):
        for sz in (-1, 1):
            cx, cz = sx * 6.6, sz * 6.6
            out.append(C([cx - 0.75, 8.5, cz - 0.75], [1.5, 3, 1.5], crystal, [0, 45, 0], [cx, 8.5, cz]))
            out.append(C([cx - 0.4 + sx * 0.8, 8.5, cz - 0.4], [0.8, 2, 0.8], crystal, [0, 0, sx * -20],
                         [cx + sx * 0.4, 8.5, cz]))
    return out


# (name, parent, pivot, cubes)
bones = [
    ("root", None, [0, 0, 0], []),
    ("base", "root", [0, 0, 0], [
        C([-8, 0, -8], [16, 1.5, 16], stone),                              # plinth
        C([-7, 1.5, -7], [14, 5.5, 14], brick),                            # brick body
        C([-7.5, 7, -7.5], [15, 1.5, 15], rune_band),                      # top slab with runes
        C([-8, 0, -8], [2, 8.5, 2], iron_d), C([6, 0, -8], [2, 8.5, 2], iron_d),      # iron-braced corners
        C([-8, 0, 6], [2, 8.5, 2], iron_d), C([6, 0, 6], [2, 8.5, 2], iron_d),
    ]),
    ("mouth", "base", [0, 1.5, -7], [
        C([-4, 1.5, -7.4], [8, 4.5, 1], mouth),                            # fire behind the grate
        C([-4.6, 6, -7.9], [9.2, 1, 1.2], iron),                           # iron arch
        C([-4.6, 1.5, -7.9], [1, 4.5, 1.2], iron), C([3.6, 1.5, -7.9], [1, 4.5, 1.2], iron),
        C([-2.2, 1.5, -7.8], [0.6, 4.5, 0.6], iron_d), C([-0.3, 1.5, -7.8], [0.6, 4.5, 0.6], iron_d),   # grate
        C([1.6, 1.5, -7.8], [0.6, 4.5, 0.6], iron_d),
    ]),
    ("crystals", "root", [0, 8.5, 0], corner_crystals()),
    ("bellows", "root", [8, 2, 0], [
        C([7.5, 2, -3], [5, 1, 6], wood),                                  # bottom board
        C([8, 3, -2.5], [4, 2, 5], leather),                               # leather bag
        C([6.5, 3.3, -0.5], [1.5, 1, 1], iron),                            # nozzle into the fire
    ]),
    ("bellows_top", "bellows", [8, 5, 0], [
        C([7.5, 5, -3], [5, 1, 6], wood),                                  # top board (pumps)
        C([12.5, 5.2, -0.5], [3, 1, 1], wood),                             # handle
    ]),
    ("stand", "root", [0, 8.5, 0], [
        C([-5, 8.5, -4], [1, 2.5, 1], iron_d), C([4, 8.5, -4], [1, 2.5, 1], iron_d),   # three legs
        C([-0.5, 8.5, 3.5], [1, 2.5, 1], iron_d),
        C([-5.5, 10.5, -5.5], [11, 1, 11], iron),                          # ring
    ]),
    ("crucible", "root", [0, 11.5, 0], [
        C([-4.5, 11.5, -4.5], [9, 3.5, 9], crucible),                      # bowl
        C([-5, 14.5, -5], [10, 1, 10], iron),                              # rim
        C([-6.2, 13, -1], [1.2, 2, 2], iron_d), C([5, 13, -1], [1.2, 2, 2], iron_d),   # handles
    ]),
    ("molten", "crucible", [0, 14.8, 0], [C([-4, 14.6, -4], [8, 1, 8], molten)]),
    ("bubbles", "crucible", [0, 15.4, 0], [
        C([-2, 15.3, -1], [1, 1, 1], molten), C([1.5, 15.3, 1.5], [1, 1, 1], molten),
        C([0.5, 15.3, -2.5], [1, 1, 1], molten),
    ]),
    ("chimney", "root", [0, 8.5, 6], [
        C([-3.5, 8.5, 4.5], [7, 4, 3], brick),                             # brick foot
        C([-3, 12.5, 5], [6, 5, 2.5], iron),                               # iron flue
        C([-2.5, 17.5, 5.2], [5, 3, 2], iron),
        C([-3.5, 20.5, 4.6], [7, 1, 3.2], iron_d),                         # cap
        C([-4.5, 19, 0.5], [9, 1, 5], iron_d),                         # hood over the crucible
        C([-5.9, 15.5, -0.5], [0.6, 4, 0.6], chain), C([5.3, 15.5, -0.5], [0.6, 4, 0.6], chain),
    ]),
    ("runes", "root", [0, 18, 0], runes()),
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
        "description": {"identifier": "geometry.mana_forge", "texture_width": size, "texture_height": size,
                        "visible_bounds_width": 2.5, "visible_bounds_height": 2.5, "visible_bounds_offset": [0, 0.75, 0]},
        "bones": out}]}
    write_json(GEO, geo)
    png(TEX, tex, size, size)
    png(GLOW, glw, size, size)
    print(f"geometry.mana_forge: {len(out)} bones, {len(cubes)} cubes, texture {size}x{size}")


# ---------------------------------------------------------------- animations
TAU = 2 * math.pi


def r(v):
    return round(v, 3)


def sampled(length, steps, fn):
    keys = {}
    for i in range(steps + 1):
        p = i / steps
        keys[str(r(length * p))] = [r(v) for v in fn(p % 1.0 if i < steps else 0.0)]
    return keys


def idle():
    L, S = 2.0, 16
    s = lambda p, k=1, ph=0.0: math.sin(TAU * k * p + ph)
    return {"loop": True, "animation_length": L, "bones": {
        "molten": {"scale": sampled(L, S, lambda p: [1, 1 + 0.5 * (0.5 + 0.5 * s(p)), 1])},
        "bubbles": {"position": sampled(L, S, lambda p: [0, 0.8 * ((2 * p) % 1.0), 0]),
                    "scale": sampled(L, S, lambda p: [1 - 0.6 * ((2 * p) % 1.0)] * 3)},
        "runes": {"rotation": sampled(L, S, lambda p: [0, 45 * p, 0]),   # 8 runes: 45 degrees loop seamlessly
                  "position": sampled(L, S, lambda p: [0, 0.4 * s(p), 0])},
        "crystals": {"scale": sampled(L, S, lambda p: [1 + 0.04 * s(p)] * 3)},
    }}


def infuse():
    L, S = 1.0, 20
    s = lambda p, k=1, ph=0.0: math.sin(TAU * k * p + ph)
    return {"loop": True, "animation_length": L, "bones": {
        "bellows_top": {"rotation": sampled(L, S, lambda p: [0, 0, -16 * (0.5 - 0.5 * math.cos(TAU * 2 * p))])},
        "molten": {"scale": sampled(L, S, lambda p: [1.05, 2.5 + 1.2 * s(p, 2), 1.05])},
        "bubbles": {"position": sampled(L, S, lambda p: [0, 0.8 + 1.4 * ((3 * p) % 1.0), 0]),
                    "scale": sampled(L, S, lambda p: [1.2 - 0.8 * ((3 * p) % 1.0)] * 3)},
        "crucible": {"rotation": sampled(L, S, lambda p: [1.2 * s(p, 4), 0, 1.2 * s(p, 4, 1.3)])},
        "runes": {"rotation": sampled(L, S, lambda p: [0, 360 * p, 0]),
                  "position": sampled(L, S, lambda p: [0, 3 + 0.6 * s(p, 2), 0]),
                  "scale": sampled(L, S, lambda p: [1.3, 1.3 + 0.2 * s(p, 2), 1.3])},
        "crystals": {"scale": sampled(L, S, lambda p: [1.1 + 0.1 * s(p, 2)] * 3)},
    }}


def write_animations():
    write_json(ANIM, {"format_version": "1.8.0", "animations": {"idle": idle(), "infuse": infuse()}})


def write_block_files():
    write_json(BLOCKSTATE, {"variants": {f"facing={f}": {"model": "dungeonmanager:block/mana_forge"}
                                         for f in ("north", "south", "east", "west")}})
    write_json(BLOCK_MODEL, {"textures": {"particle": "minecraft:block/deepslate_bricks"}})


def main():
    build()
    write_animations()
    write_block_files()


if __name__ == "__main__":
    main()
