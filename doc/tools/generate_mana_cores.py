# Generates the mana cores (fase 20a) for GeckoLib:
#   geo/item/mana_core_<size>.geo.json, animations/item/mana_core_<size>.animation.json (empty, no animations),
#   textures/item/mana_core_<size>(_glowmask).png (grey: the renderer tints them with the colour of the grade),
#   models/item/mana_core_<size>_<grade>.json (builtin/entity, so the inventory icon is the 3D model)
#   and the names in lang/es_es.json + lang/en_us.json (added or updated, existing keys untouched).
# Usage (from the project root):  python doc/tools/generate_mana_cores.py
# The model is a rhombus (stepped octahedron) of cubes, turned 45 degrees so it faces the viewer as a diamond.
# Medium adds a tilted ring around it; large adds the ring and four small crystals floating around.
# The files can be retouched in Blockbench (GeckoLib plugin, "Bedrock/GeckoLib item" format).
import json, os, random, struct, zlib
from collections import OrderedDict

ROOT = "src/main/resources/assets/dungeonmanager"
SIZES = ["tiny", "small", "medium", "large"]
GRADES = [  # id, es, en
    ("murky", "turbio", "Murky"), ("dull", "opaco", "Dull"), ("clear", "claro", "Clear"),
    ("pure", "puro", "Pure"), ("bright", "brillante", "Bright"), ("radiant", "radiante", "Radiant"),
    ("prismatic", "prismático", "Prismatic"), ("astral", "astral", "Astral"),
    ("arcane", "arcano", "Arcane"), ("primordial", "primordial", "Primordial"),
]
SIZE_NAMES = {"tiny": ("diminuto", "Tiny"), "small": ("pequeño", "Small"),
              "medium": ("mediano", "Medium"), "large": ("grande", "Large")}
# half-width in layers (R) and height per layer (k) of the rhombus
SHAPE = {"tiny": (2, 1.25), "small": (3, 1.25), "medium": (4, 1.2), "large": (5, 1.2)}
TEX = 32
# GeoItemRenderer already moves the model origin to the centre of the item block (0.5, 0.51, 0.5),
# so the core is centred on y = 0.
CENTER_Y = 0.0

# Texture regions (u, v, w, h): crystal facets, ring metal, floating shards
CORE_REGION = (0, 0, 16, 16)
RING_REGION = (16, 0, 16, 16)
SHARD_REGION = (0, 16, 16, 16)


def face_uv(rng, region, w, h):
    """Per-face UV inside a region, at a random offset so the faces do not all look the same."""
    u0, v0, rw, rh = region
    w, h = max(1, round(w)), max(1, round(h))
    du = rng.randint(0, max(0, rw - w))
    dv = rng.randint(0, max(0, rh - h))
    return {"uv": [u0 + du, v0 + dv], "uv_size": [min(w, rw), min(h, rh)]}


def cube(rng, region, origin, size):
    sx, sy, sz = size
    faces = {"north": (sx, sy), "south": (sx, sy), "east": (sz, sy), "west": (sz, sy),
             "up": (sx, sz), "down": (sx, sz)}
    return {"origin": [round(c, 3) for c in origin], "size": [round(c, 3) for c in size],
            "uv": {f: face_uv(rng, region, w, h) for f, (w, h) in faces.items()}}


def rhombus(rng, R, k, cy, region):
    """Stepped octahedron: layers from -R to R, width 2*(R-|i|)+1, centred on (0, cy, 0)."""
    cubes = []
    for i in range(-R, R + 1):
        w = 2 * (R - abs(i)) + 1
        y = cy + i * k - k / 2
        cubes.append(cube(rng, region, (-w / 2, y, -w / 2), (w, k, w)))
    return cubes


def ring(rng, r, cy):
    """Square ring of four 1x1 bars, of outer half-size r, at height cy."""
    t = 1.0
    return [
        cube(rng, RING_REGION, (-r, cy - t / 2, -r), (2 * r, t, t)),
        cube(rng, RING_REGION, (-r, cy - t / 2, r - t), (2 * r, t, t)),
        cube(rng, RING_REGION, (-r, cy - t / 2, -r + t), (t, t, 2 * r - 2 * t)),
        cube(rng, RING_REGION, (r - t, cy - t / 2, -r + t), (t, t, 2 * r - 2 * t)),
    ]


def build_geo(size):
    rng = random.Random(SIZES.index(size) * 31 + 5)
    R, k = SHAPE[size]
    bones = [{"name": "root", "pivot": [0, CENTER_Y, 0]},
             {"name": "core", "parent": "root", "pivot": [0, CENTER_Y, 0], "rotation": [0, 45, 0],
              "cubes": rhombus(rng, R, k, CENTER_Y, CORE_REGION)}]
    extent = max((2 * R + 1) * k, (2 * R + 1) * 1.414)
    if size in ("medium", "large"):
        r = R + 2.0
        bones.append({"name": "ring", "parent": "root", "pivot": [0, CENTER_Y, 0], "rotation": [15, 45, 10],
                      "cubes": ring(rng, r, CENTER_Y)})
        extent = max(extent, 2 * r * 1.3)
    if size == "large":
        shards = []
        d = R + 3.0
        for n, (x, z, dy) in enumerate([(d, 0, 2.5), (-d, 0, -2.5), (0, d, -1.0), (0, -d, 1.0)]):
            # each shard is a tiny rhombus: 1x1, 3x1.5, 1x1 stacked
            y = CENTER_Y + dy
            shards.append(cube(rng, SHARD_REGION, (x - 0.5, y - 2.25, z - 0.5), (1, 1, 1)))
            shards.append(cube(rng, SHARD_REGION, (x - 1, y - 1.25, z - 1), (2, 2.5, 2)))
            shards.append(cube(rng, SHARD_REGION, (x - 0.5, y + 1.25, z - 0.5), (1, 1, 1)))
        bones.append({"name": "shards", "parent": "root", "pivot": [0, CENTER_Y, 0], "rotation": [0, 45, 0],
                      "cubes": shards})
        extent = max(extent, 2 * d + 2)
    geo = {"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": "geometry.mana_core_" + size, "texture_width": TEX, "texture_height": TEX,
                        "visible_bounds_width": 2, "visible_bounds_height": 2,
                        "visible_bounds_offset": [0, 0.5, 0]},
        "bones": bones}]}
    return geo, extent


def textures(size):
    rng = random.Random(100 + SIZES.index(size))
    base = [[(0, 0, 0, 0)] * TEX for _ in range(TEX)]
    glow = [[(0, 0, 0, 0)] * TEX for _ in range(TEX)]
    for y in range(TEX):
        for x in range(TEX):
            if y < 16 and x < 16:  # crystal facets: see-through glass, light streaks, more solid edges
                streak = 18 if (x + y) % 7 == 0 else 0
                g = min(255, rng.randint(185, 230) + streak)
                a = rng.randint(120, 160) + streak * 2
                gl = rng.randint(60, 110) + streak * 2
                if rng.random() < 0.05:
                    gl = 255
                if x in (0, 15) or y in (0, 15):
                    g, a, gl = min(255, g + 20), 215, gl // 2
            elif y < 16:  # ring: darker opaque metal, almost no glow
                g, a = rng.randint(95, 130), 255
                gl = 200 if (x + y * 3) % 11 == 0 else 0
            else:  # floating shards: bright glass, glowing
                g, a = rng.randint(210, 250), rng.randint(170, 210)
                gl = rng.randint(150, 220)
            base[y][x] = (g, g, g, a)
            glow[y][x] = (gl, gl, gl, 255) if gl > 0 else (0, 0, 0, 0)
    return base, glow


def png(path, px):
    raw = b"".join(b"\x00" + bytes(c for p in row for c in p) for row in px)
    ch = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xFFFFFFFF)
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n" + ch(b"IHDR", struct.pack(">IIBBBBB", len(px[0]), len(px), 8, 6, 0, 0, 0))
                + ch(b"IDAT", zlib.compress(raw, 9)) + ch(b"IEND", b""))


def item_model(extent):
    gui = round(min(1.0, 13.0 / extent), 3)
    return {"parent": "builtin/entity", "gui_light": "front", "display": {
        "gui": {"rotation": [25, 225, 0], "translation": [0, 0, 0], "scale": [gui, gui, gui]},
        "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.4, 0.4, 0.4]},
        "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [gui * 0.8] * 3},
        "head": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.8, 0.8, 0.8]},
        "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.35] * 3},
        "thirdperson_lefthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.35] * 3},
        "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 2, 0], "scale": [0.4] * 3},
        "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 2, 0], "scale": [0.4] * 3}}}


def write_json(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, indent=2, ensure_ascii=False)
        f.write("\n")


def update_lang(path, entries):
    with open(path, encoding="utf-8") as f:
        data = json.load(f, object_pairs_hook=OrderedDict)
    data.update(entries)
    write_json(path, data)


def main():
    es, en = OrderedDict(), OrderedDict()
    for size in SIZES:
        geo, extent = build_geo(size)
        write_json(f"{ROOT}/geo/item/mana_core_{size}.geo.json", geo)
        write_json(f"{ROOT}/animations/item/mana_core_{size}.animation.json",
                   {"format_version": "1.8.0", "animations": {}})
        base, glow = textures(size)
        os.makedirs(f"{ROOT}/textures/item", exist_ok=True)
        png(f"{ROOT}/textures/item/mana_core_{size}.png", base)
        png(f"{ROOT}/textures/item/mana_core_{size}_glowmask.png", glow)
        model = item_model(extent)
        for gid, ges, gen in GRADES:
            write_json(f"{ROOT}/models/item/mana_core_{size}_{gid}.json", model)
            ses, sen = SIZE_NAMES[size]
            es[f"item.dungeonmanager.mana_core_{size}_{gid}"] = f"Núcleo de maná {ses} {ges}"
            en[f"item.dungeonmanager.mana_core_{size}_{gid}"] = f"{gen} {sen} Mana Core"
    for gid, ges, gen in GRADES:
        es[f"mana_core_grade.dungeonmanager.{gid}"] = ges.capitalize()
        en[f"mana_core_grade.dungeonmanager.{gid}"] = gen
    es["item.dungeonmanager.mana_core.grade"] = "Grado: %s · pisos %s–%s"
    en["item.dungeonmanager.mana_core.grade"] = "Grade: %s · floors %s–%s"
    es["item.dungeonmanager.mana_core.lore"] = "Maná condensado que quedó al disolverse un monstruo de la dungeon."
    en["item.dungeonmanager.mana_core.lore"] = "Condensed mana left behind when a dungeon monster dissolved."
    update_lang(f"{ROOT}/lang/es_es.json", es)
    update_lang(f"{ROOT}/lang/en_us.json", en)


if __name__ == "__main__":
    main()
