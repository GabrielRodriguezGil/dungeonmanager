"""Item sprites and models of the villages (phase 34). Pure Python (zlib), 32x32 pixel art.

Run from the project root: python tools/generate_village_items.py
"""
import json
import os
import struct
import zlib

ROOT = "src/main/resources/assets/dungeonmanager"


def write_png(path, w, h, px):
    raw = b"".join(b"\x00" + bytes(c for p in px[y * w:(y + 1) * w] for c in p) for y in range(h))

    def chunk(t, d):
        return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xFFFFFFFF)

    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0))
                + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def hexc(s, a=255):
    s = s.lstrip("#")
    return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), a)


class Canvas:
    def __init__(self, n=32):
        self.n = n
        self.px = [(0, 0, 0, 0)] * (n * n)

    def set(self, x, y, c):
        if 0 <= x < self.n and 0 <= y < self.n:
            self.px[y * self.n + x] = c

    def get(self, x, y):
        return self.px[y * self.n + x]

    def outline(self, c):
        solid = [(x, y) for y in range(self.n) for x in range(self.n) if self.get(x, y)[3] == 0
                 and any(0 <= x + dx < self.n and 0 <= y + dy < self.n and self.get(x + dx, y + dy)[3] > 0 and self.get(x + dx, y + dy) != c
                         for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))]
        for x, y in solid:
            self.set(x, y, c)


def village_wand():
    c = Canvas()
    wood_d, wood, wood_l = hexc("5a3a1e"), hexc("8a5a2e"), hexc("b88452")
    gold_d, gold, gold_l = hexc("8c6528"), hexc("e0a84a"), hexc("ffe08a")
    green_d, green, green_l = hexc("1e6a36"), hexc("3fa45e"), hexc("8be0a2")
    # Staff: diagonal from bottom-left to the head.
    for i in range(4, 22):
        x, y = i, 31 - i
        c.set(x, y, wood)
        c.set(x + 1, y, wood_d)
        c.set(x, y - 1, wood_l)
    # Grip wraps.
    for i in (7, 9, 11):
        c.set(i, 31 - i, gold_d)
        c.set(i + 1, 31 - i, gold_d)
    # Ferrule at the bottom.
    c.set(4, 27, gold)
    c.set(5, 27, gold_d)
    c.set(4, 26, gold_l)
    # Head: a small golden bell hanging from a ring, with a green pennant (the village colour of the menu).
    ring = [(21, 9), (22, 8), (23, 8), (24, 9), (24, 10), (23, 11), (22, 11), (21, 10)]
    for x, y in ring:
        c.set(x, y, gold)
    c.set(22, 8, gold_l)
    # Bell body.
    for y, (x0, x1) in enumerate([(22, 23), (21, 24), (21, 24), (20, 25), (20, 25), (19, 26)], start=12):
        for x in range(x0, x1 + 1):
            c.set(x, y, gold if x < x1 else gold_d)
        c.set(x0, y, gold_l)
    for x in range(19, 27):
        c.set(x, 18, gold_d)
    c.set(22, 19, gold_d)
    c.set(23, 19, gold_d)
    # Pennant on the staff top.
    for y in range(2, 8):
        for x in range(13, 13 + (8 - y) + 3):
            if x < 21:
                c.set(x, y, green if (x + y) % 5 else green_l)
        c.set(13, y, green_d)
    for x in range(13, 21):
        c.set(x, 2, green_l)
    # Little sun of Luminar on the pennant.
    for x, y in ((16, 4), (15, 4), (17, 4), (16, 3), (16, 5)):
        c.set(x, y, gold_l)
    # Pole of the pennant up to the ring.
    for y in range(2, 9):
        c.set(20, y, wood_l if y % 2 else wood)
    c.outline(hexc("1a1208"))
    write_png(f"{ROOT}/textures/item/village_wand.png", 32, 32, c.px)
    model = {"parent": "minecraft:item/handheld", "textures": {"layer0": "dungeonmanager:item/village_wand"}}
    with open(f"{ROOT}/models/item/village_wand.json", "w", encoding="utf-8") as f:
        json.dump(model, f, indent=2)
        f.write("\n")


if __name__ == "__main__":
    village_wand()
    print("village items written")
