# Generates the crystals of the Goblin Devourer's phase 2 (fase 30b), for GeckoLib:
#   crystal pillar (dungeonmanager:crystal_pillar): geo/entity/crystal_pillar.geo.json,
#     textures/entity/crystal_pillar.png + crystal_pillar_glowmask.png (128x128),
#     animations/entity/crystal_pillar.animation.json ("emerge", "idle")
#   devourer crystal (dungeonmanager:devourer_crystal), the spikes of the crystal row and the crystals falling from
#     the ceiling: geo/entity/devourer_crystal.geo.json, textures/entity/devourer_crystal.png + _glowmask (64x64),
#     animations/entity/devourer_crystal.animation.json ("emerge", "fall")
# Same ice white with a cyan core as the crystals that grow on the boss (tools/generate_goblin_devourer.py) and the
# mana crystal ore.
# Usage (from the project root):  python tools/generate_devourer_crystals.py
import json, math, random, struct, zlib

ROOT = "src/main/resources/assets/dungeonmanager"

rng = random.Random(3031)


def h(c):
    return tuple(int(c[i:i + 2], 16) for i in (1, 3, 5)) + (255,)


def sh(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c[:3]) + (255,)


def n(c, a=0.05):
    return sh(c, rng.uniform(1 - a, 1 + a))


CLEAR = (0, 0, 0, 0)
CRYSTAL, CRYSTAL_D, CRYSTAL_L = h("#C8E6F4"), h("#8CB8D0"), h("#F4FCFF")
CYAN, CYAN_C = h("#3CEFFF"), h("#D0FCFF")
STONE, STONE_D, STONE_L = h("#4A4A52"), h("#34343A"), h("#62626A")


# ---------------------------------------------------------------- painters: (face, x, y, w, h) -> colour | (colour, glow)
def crystal(face, x, y, w, hh):
    if face == "up" or y == 0:
        return CRYSTAL_L, True
    if face in ("north", "south") and x == w // 2:
        return CYAN, True                              # cyan core seen through the ice
    if face in ("east", "west") and x == w // 2 and y % 2 == 0:
        return CYAN_C, True
    if x == 0 or x == w - 1:
        return n(CRYSTAL_D, 0.04)
    return n(CRYSTAL, 0.04)


def big_crystal(face, x, y, w, hh):
    if face == "up" or y == 0:
        return CRYSTAL_L, True
    mid = w // 2
    if face in ("north", "south", "east", "west") and abs(x - mid) <= 0 and y % 3 != 2:
        return CYAN, True
    if face in ("north", "south", "east", "west") and abs(x - mid) == 1 and y % 4 == 1:
        return CYAN_C, True
    if x == 0 or x == w - 1:
        return n(CRYSTAL_D, 0.04)
    return n(CRYSTAL, 0.05)


def rubble(face, x, y, w, hh):
    if face == "up" and (x * 7 + y * 3) % 11 == 0:
        return CYAN, True                              # mana leaking through the cracks
    if face == "up":
        return n(STONE_L, 0.08)
    return n(STONE_D if y == hh - 1 else STONE, 0.08)


# ---------------------------------------------------------------- geometry helpers (as the boss's script)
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


def faces(u, v, w, hh, d):
    return {"up": (u + d, v, w, d), "down": (u + d + w, v, w, d), "east": (u, v + d, d, hh),
            "north": (u + d, v + d, w, hh), "west": (u + d + w, v + d, d, hh), "south": (u + 2 * d + w, v + d, w, hh)}


def pack(cubes, size):
    x = y = row = 0
    for c in sorted(cubes, key=lambda c: -(math.floor(c["s"][2]) + math.floor(c["s"][1]))):
        w, hh, d = (max(1, math.floor(v)) for v in c["s"])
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
    for name, parent, pivot, cs in bone_list:
        b = {"name": name}
        if parent:
            b["parent"] = parent
        b["pivot"] = pivot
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


def build(name, size, bounds, bone_list):
    cubes = [c for b in bone_list for c in b[3]]
    pack(cubes, size)
    tex, glw = [CLEAR] * size * size, [CLEAR] * size * size
    for c in cubes:
        w, hh, d = (max(1, math.floor(v)) for v in c["s"])
        for face, (x0, y0, fw, fh) in faces(*c["uv"], w, hh, d).items():
            for x in range(fw):
                for y in range(fh):
                    r = c["p"](face, x, y, fw, fh)
                    col, lit = r if isinstance(r, tuple) and len(r) == 2 else (r, False)
                    i = (y0 + y) * size + x0 + x
                    tex[i] = col
                    if lit:
                        glw[i] = col
    geo = {"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": f"geometry.{name}", "texture_width": size, "texture_height": size,
                        "visible_bounds_width": bounds[0], "visible_bounds_height": bounds[1],
                        "visible_bounds_offset": [0, bounds[2], 0]},
        "bones": geo_bones(bone_list)}]}
    with open(f"{ROOT}/geo/entity/{name}.geo.json", "w", encoding="utf-8", newline="\n") as f:
        json.dump(geo, f, indent="\t")
        f.write("\n")
    png(f"{ROOT}/textures/entity/{name}.png", tex, size, size)
    png(f"{ROOT}/textures/entity/{name}_glowmask.png", glw, size, size)
    print(f"geometry.{name}: {len(bone_list)} bones, {len(cubes)} cubes, texture {size}x{size}")


# ---------------------------------------------------------------- crystal pillar (~1.2 x 2.8 blocks)
pillar_bones = [
    ("root", None, [0, 0, 0], []),
    ("base", "root", [0, 0, 0], [
        C([-9, 0, -8], [18, 3, 16], rubble),
        C([-6, 2, -10], [9, 2, 5], rubble),
        C([3, 2, 4], [7, 2, 6], rubble),
    ]),
    ("crystals", "root", [0, 0, 0], [
        rod([0, 1, 0], [0.5, 40, -0.5], 7, big_crystal),            # main spire
        rod([0.5, 39.5, -0.5], [0.75, 45, -0.75], 4, crystal),        # its tip
        rod([3, 1, 2], [9, 26, 5], 5, crystal),                       # side crystals
        rod([-3, 1, 2], [-8.5, 23, 4], 4.5, crystal),
        rod([-2, 1, -3], [-6, 18, -9], 4, crystal),
        rod([3, 1, -3], [8, 14, -8], 3.5, crystal),
        rod([0, 1, 4], [1, 12, 10], 3, crystal),
        rod([-7, 2, -2], [-11, 7, -3], 2, crystal),
        rod([7, 2, -1], [11.5, 6, 0], 2, crystal),
    ]),
]

# ---------------------------------------------------------------- devourer crystal (~1 x 1.6 blocks)
spike_bones = [
    ("root", None, [0, 0, 0], []),
    ("crystal", "root", [0, 0, 0], [
        rod([0, -2, 0], [0.5, 22, 0], 5, big_crystal),
        rod([1.5, -2, 1], [6, 13, 3.5], 3, crystal),
        rod([-1.5, -2, 1], [-5.5, 11, 3], 3, crystal),
        rod([0, -2, -1.5], [-1, 10, -6], 2.5, crystal),
        rod([1, -2, -1], [4.5, 8, -4.5], 2, crystal),
    ]),
]


# ---------------------------------------------------------------- animations
def r(v):
    return round(v, 3)


def keyed(pairs):
    return {str(t): [r(v) for v in xyz] for t, xyz in pairs}


def pillar_animations():
    emerge = {"loop": False, "animation_length": 0.6, "bones": {
        "crystals": {"position": keyed([(0.0, [0, -44, 0]), (0.35, [0, 3, 0]), (0.5, [0, -1, 0]), (0.6, [0, 0, 0])]),
                     "scale": keyed([(0.0, [0.6, 0.6, 0.6]), (0.35, [1.08, 1.08, 1.08]), (0.6, [1, 1, 1])])},
        "base": {"scale": keyed([(0.0, [0.3, 1, 0.3]), (0.2, [1.1, 1, 1.1]), (0.4, [1, 1, 1])])},
    }}
    # Slow hum: the crystals swell a little.
    steps, length = 12, 2.0
    pulse = {}
    for i in range(steps + 1):
        p = i / steps
        k = 1.0 + 0.025 * math.sin(2 * math.pi * p)
        pulse[str(r(length * p))] = [r(k), r(1.0 + 0.015 * math.sin(2 * math.pi * p)), r(k)]
    idle = {"loop": True, "animation_length": length, "bones": {"crystals": {"scale": pulse}}}
    return {"emerge": emerge, "idle": idle}


def spike_animations():
    # Crystal row: bursts out of the ground, holds and sinks back (1.5 s, the entity lives as long).
    emerge = {"loop": False, "animation_length": 1.5, "bones": {
        "crystal": {"position": keyed([(0.0, [0, -24, 0]), (0.1, [0, 2, 0]), (0.2, [0, 0, 0]), (1.1, [0, 0, 0]),
                                       (1.5, [0, -24, 0])]),
                    "scale": keyed([(0.0, [0.7, 0.7, 0.7]), (0.1, [1.15, 1.15, 1.15]), (0.25, [1, 1, 1])])},
    }}
    # Falling from the ceiling, tip down, spinning slowly (the renderer moves it down).
    fall = {"loop": True, "animation_length": 1.0, "bones": {
        "crystal": {"rotation": keyed([(0.0, [180, 0, 0]), (0.5, [180, 180, 0]), (1.0, [180, 360, 0])]),
                    "position": keyed([(0.0, [0, 22, 0]), (1.0, [0, 22, 0])])},
    }}
    # Crystal hook of the Goblin Devourer's phase 2 (hotfix 1.49.0): lying with the tip forward (-z), towards the
    # player it was thrown at, with a slight wobble while it flies and drags.
    hook = {"loop": True, "animation_length": 0.5, "bones": {
        "crystal": {"rotation": keyed([(0.0, [90, 0, 0]), (0.25, [90, 0, 8]), (0.5, [90, 0, 0])]),
                    "scale": keyed([(0.0, [0.8, 0.8, 0.8]), (0.5, [0.8, 0.8, 0.8])])},
    }}
    return {"emerge": emerge, "fall": fall, "hook": hook}


def write_anim(name, animations):
    with open(f"{ROOT}/animations/entity/{name}.animation.json", "w", encoding="utf-8", newline="\n") as f:
        json.dump({"format_version": "1.8.0", "animations": animations}, f, indent="\t")
        f.write("\n")
    print(f"{name}: {', '.join(animations)}")


def main():
    build("crystal_pillar", 128, (2, 3.5, 1.5), pillar_bones)
    build("devourer_crystal", 64, (1.5, 2, 0.5), spike_bones)
    write_anim("crystal_pillar", pillar_animations())
    write_anim("devourer_crystal", spike_animations())


if __name__ == "__main__":
    main()
