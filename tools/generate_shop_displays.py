"""Block models, blockstates, item models and loot tables of the five shop displays (phase 34c).

The models are plain JSON block models built from boxes with vanilla wood/iron textures; the items on display are drawn
by ShopDisplayRenderer. Models face north (front = -z), like the other props of the mod.
Run from the project root: python tools/generate_shop_displays.py
"""
import json
import os

ROOT = "src/main/resources"
NS = "dungeonmanager"

OAK = "minecraft:block/oak_planks"
SPRUCE = "minecraft:block/spruce_planks"
DARK = "minecraft:block/dark_oak_planks"
LOG = "minecraft:block/stripped_spruce_log"
IRON = "minecraft:block/iron_block"
WOOL = "minecraft:block/brown_wool"


def box(frm, to, tex, rot=None):
    faces = {}
    for face in ("north", "south", "east", "west", "up", "down"):
        if face in ("north", "south"):
            uv = [frm[0], 16 - min(16, to[1] % 17), to[0], 16 - min(16, frm[1] % 17)]
        elif face in ("east", "west"):
            uv = [frm[2], 16 - min(16, to[1] % 17), to[2], 16 - min(16, frm[1] % 17)]
        else:
            uv = [frm[0], frm[2], to[0], to[2]]
        uv = [max(0, min(16, v)) for v in uv]
        if uv[0] == uv[2]:
            uv[2] = min(16, uv[0] + 1)
        if uv[1] == uv[3]:
            uv[3] = min(16, uv[1] + 1)
        faces[face] = {"uv": uv, "texture": "#" + tex}
    e = {"from": frm, "to": to, "faces": faces}
    if rot:
        e["rotation"] = rot
    return e


def mannequin():
    # Round base, post and a cross bar for the shoulders; the armour is worn by an invisible armour stand above it.
    return {"textures": {"particle": OAK, "w": OAK, "d": DARK, "i": IRON}, "elements": [
        box([2, 0, 2], [14, 2, 14], "d"),
        box([4, 2, 4], [12, 3, 12], "w"),
        box([7, 3, 7], [9, 28, 9], "w"),
        box([3, 22, 7], [13, 24, 9], "w"),
        box([6, 12, 7], [10, 14, 9], "i"),
    ]}


def sword_rack():
    # Katanakake: two uprights with three pairs of hooks; the weapons lie across.
    els = [box([1, 0, 4], [15, 1, 12], "d"), box([2, 1, 7], [4, 16, 9], "w"), box([12, 1, 7], [14, 16, 9], "w")]
    for i in range(3):
        y = 3 + i * 4.5
        els.append(box([1.5, y, 6], [4.5, y + 1, 7], "d"))
        els.append(box([11.5, y, 6], [14.5, y + 1, 7], "d"))
    return {"textures": {"particle": DARK, "w": SPRUCE, "d": DARK}, "elements": els}


def wall_rack():
    # Board on the wall (south side) with three iron hooks.
    els = [box([0, 1, 14], [16, 15, 16], "w"), box([0, 1, 13.5], [16, 2, 14], "d"), box([0, 14, 13.5], [16, 15, 14], "d")]
    for i in range(3):
        x = 2.5 + i * 5
        els.append(box([x, 11, 12], [x + 1, 12, 14], "i"))
        els.append(box([x, 4, 12], [x + 1, 5, 14], "i"))
    return {"textures": {"particle": SPRUCE, "w": SPRUCE, "d": DARK, "i": IRON}, "elements": els}


def shelf():
    els = [box([0, 0, 15], [16, 16, 16], "w"), box([0, 0, 4], [1, 16, 15], "d"), box([15, 0, 4], [16, 16, 15], "d")]
    for y in (0, 5, 10, 15):
        els.append(box([1, y, 4], [15, y + 1, 15], "w"))
    return {"textures": {"particle": OAK, "w": OAK, "d": DARK}, "elements": els}


def bottle_rack():
    # Like the shelf, with a lip on each board so the bottles do not roll and dividers between them.
    els = [box([0, 0, 15], [16, 16, 16], "w"), box([0, 0, 4], [1, 16, 15], "d"), box([15, 0, 4], [16, 16, 15], "d")]
    for y in (0, 5, 10, 15):
        els.append(box([1, y, 4], [15, y + 1, 15], "w"))
        if y < 15:
            els.append(box([1, y + 1, 4], [15, y + 2, 5], "d"))
            els.append(box([5.5, y + 1, 5], [6, y + 4, 15], "d"))
            els.append(box([10.5, y + 1, 5], [11, y + 4, 15], "d"))
    return {"textures": {"particle": DARK, "w": SPRUCE, "d": DARK}, "elements": els}


MODELS = {"mannequin": mannequin, "sword_rack": sword_rack, "wall_rack": wall_rack, "shelf": shelf, "bottle_rack": bottle_rack}


def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, indent=2)
        f.write("\n")


def main():
    for kind, fn in MODELS.items():
        name = "shop_" + kind
        model = fn()
        model["parent"] = "minecraft:block/block"
        write(f"{ROOT}/assets/{NS}/models/block/{name}.json", model)
        rot = {"north": 0, "east": 90, "south": 180, "west": 270}
        write(f"{ROOT}/assets/{NS}/blockstates/{name}.json", {"variants": {
            f"facing={d}": ({"model": f"{NS}:block/{name}", "y": r} if r else {"model": f"{NS}:block/{name}"}) for d, r in rot.items()}})
        write(f"{ROOT}/assets/{NS}/models/item/{name}.json", {"parent": f"{NS}:block/{name}"})
        write(f"{ROOT}/data/{NS}/loot_tables/blocks/{name}.json", {"type": "minecraft:block", "pools": [{
            "rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{NS}:{name}"}],
            "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    print("shop displays written")


if __name__ == "__main__":
    main()
