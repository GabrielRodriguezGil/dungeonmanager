# Generates the cave farm of the goblin floors 1-5 (fase 40): textures, models, blockstates, icons, entity models
# and animations, loot tables, recipes, tags and the lang entries.
# Usage (from the project root):  python tools/generate_cave_farm.py
# No dependencies (writes the PNGs by hand). Based on the approved design: block textures of 16 px in Minecraft style
# (the "mc" palettes), livestock box models (the "beasts" v3) and 16 px vanilla-style food icons, saved doubled to
# 32x32 like the rest of the mod's items.
import json, math, os, struct, zlib

ROOT = "src/main/resources/assets/dungeonmanager"
DATA = "src/main/resources/data"
NS = "dungeonmanager"


# ================================================================ helpers
def h(c):
    c = c.lstrip("#")
    return tuple(int(c[i:i + 2], 16) for i in (0, 2, 4))


def hsh(*a):
    v = 0
    for t in a:
        v = (v * 1000003 ^ (int(t) * 2654435761 & 0xffffffff)) & 0xffffffff
    v ^= v >> 13
    v = (v * 1274126177) & 0xffffffff
    v ^= v >> 16
    return v / 0xffffffff


def mix(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))


def sh(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c[:3])


def pal(*cs):
    return [h(c) for c in cs]


def pick(cols, *k):
    return cols[int(hsh(*k) * len(cols)) % len(cols)]


CLEAR = (0, 0, 0, 0)


def rgba(c):
    return tuple(c[:3]) + (255,) if c is not None else CLEAR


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
        json.dump(data, f, indent=2, ensure_ascii=False)
        f.write("\n")


def tex16(path, fn):
    """fn(u, v) -> rgb or None (transparent)."""
    png(path, [rgba(fn(u, v)) for v in range(16) for u in range(16)], 16, 16)


# ================================================================ block textures (palettes of the approved "mc" design)
def tex_log_side(bark, dark, stripe=None, seed=0):
    def f(u, v):
        c = pick(bark, u, v // 2, seed)
        if hsh(u, seed, 3) < 0.18:
            c = mix(c, dark, 0.5)
        if stripe:
            s = stripe(u, v)
            if s:
                c = s
        return c
    return f


def tex_log_top(bark, ring, ringd, seed=0):
    def f(u, v):
        d = max(abs(u - 7.5), abs(v - 7.5))
        if d > 6.5:
            return pick(bark, u, v, seed + 1)
        return ringd if int(d) % 3 == 0 else ring
    return f


def tex_stripped_side(base, dark, seed=0):
    def f(u, v):
        c = mix(base, dark, hsh(u, seed, 7) * 0.35)
        if hsh(u, v // 4, seed, 9) < 0.08:
            c = mix(c, dark, 0.5)
        return c
    return f


def tex_leaves(cols, dark, sparkle=None, seed=0):
    def f(u, v):
        k = hsh(u, v, seed, 11)
        if k < 0.16:
            return dark
        if sparkle and k > 0.965:
            return sparkle
        return pick(cols, u, v, seed, 9)
    return f


def tex_planks(base, dark, seed=0):
    def f(u, v):
        row = v // 4
        c = mix(base, dark, hsh(row, (u + row * 5) // 8, 2 + seed) * 0.45 + hsh(u, v, 1 + seed) * 0.12)
        if v % 4 == 3 or (u + row * 5) % 8 == 0:
            c = mix(c, dark, 0.6)
        return c
    return f


MINT = h("#7FF5C4")
MINT_D = h("#4FD39E")
BONE = pal("#ECE3CC", "#E0D5BA", "#F3ECDA", "#D4C7A8")

OS_BARK = pal("#E2D8C2", "#D6CBB2", "#EAE2CE", "#CFC3A8")
SB_BARK = pal("#C89A6A", "#BC8E60", "#D2A676", "#B48656")
LL_BARK = pal("#3A2A26", "#33241F", "#42302A", "#2C201C")
CAPC = pal("#A8442A", "#963A24", "#B5502F", "#9E3E26")


def sb_stripe(u, v):
    return h("#8A3A22") if (u + v) % 12 < 2 else None


def somb_cap(u, v):
    sp = hsh(u // 3, v // 3, 5)
    if sp < 0.14 and u % 3 and v % 3:
        return pick(pal("#ECE3CC", "#E0D5BA"), u, v)
    return pick(CAPC, u, v, 2)


def somb_gills(u, v):
    if u % 3 == 0:
        return h("#2E8A68")
    return MINT if (u + v) % 4 else MINT_D


def soil(top):
    def f(u, v):
        if top:
            c = pick(pal("#4A3A2C", "#3F3126", "#52402F", "#2F261E"), u, v)
            if v % 4 == 1:
                c = sh(c, 0.75)  # furrows
            if hsh(u, v, 5) < 0.09:
                c = h("#5E8E52") if hsh(u, v, 6) < 0.6 else MINT_D  # moss and mana specks
            return c
        c = pick(pal("#3A2E24", "#33281F", "#41342A", "#2E241C"), u, v, 4)
        if v == 0:
            c = pick(pal("#4A3A2C", "#52402F"), u, 1)
        if hsh(u, v, 8) < 0.05:
            c = MINT_D
        return c
    return f


def sprite(rows, colors):
    """rows: 16 strings of 16 chars; '.' is transparent."""
    def f(u, v):
        ch = rows[v][u]
        return None if ch == "." else colors[ch]
    return f


SPR = {"w": h("#E2D8C2"), "W": h("#B8AC90"), "g": h("#7F8E6A"), "G": h("#5E6C4E"), "m": MINT, "b": h("#ECE3CC"),
       "r": h("#A8442A"), "R": h("#7A2E1C"), "s": h("#D2A676"), "k": h("#3A2A26"), "p": h("#463860"),
       "t": h("#2E4A48")}

SAP_OSARIO = ["................", "......g.g.......", ".....gGgggg.....", "....gggmgGgg....", ".....gGggg......",
              "......gwgg..b...", "...b...w...bb...", "..bb...w..W.....", ".......wwW......", ".......w........",
              "......Ww........", ".......w........", ".......w........", "......ww........", ".....w.ww.......",
              "....w..w.w......"]
SAP_SOMB = ["................", "................", "................", "................", "................",
            "................", ".....rrrrrr.....", "....rrbrrrbr....", "...rrrrrrbrrr...", "...rRRRRRRRRr...",
            "....b.ss..b.....", ".......ss.......", ".......ss.......", "......sss.......", "......ss........",
            ".....s..s......."]
SAP_LLORON = ["....k..k..k.....", ".....k.kk.k.....", "......kkk.......", ".......k........", "......tpp.......",
              ".....pptpp......", "....p.pt.p......", "....p..t..p.....", "....t..p..t.....", "....p..t..p.....",
              "....m..p..m.....", ".......t........", ".......m........", "................", "................",
              "................"]


class Canvas:
    """16x16 sprite drawn with points, lines and ellipses (bottom row = ground for the crops)."""

    def __init__(self):
        self.p = {}

    def put(self, x, y, c):
        if 0 <= x < 16 and 0 <= y < 16 and c is not None:
            self.p[(int(x), int(y))] = c

    def line(self, a, b, c, w=0):
        n = int(max(abs(b[0] - a[0]), abs(b[1] - a[1])) * 2) + 1
        for i in range(n + 1):
            t = i / n
            x, y = a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t
            for dx in range(-w, w + 1):
                self.put(round(x) + dx, round(y), c(x, y) if callable(c) else c)

    def ell(self, cx, cy, rx, ry, c):
        for x in range(16):
            for y in range(16):
                if ((x + .5 - cx) / rx) ** 2 + ((y + .5 - cy) / ry) ** 2 <= 1:
                    self.put(x, y, c(x, y) if callable(c) else c)

    def fn(self):
        return lambda u, v: self.p.get((u, v))


# ---- crops (4 stages each)
PL = pal("#E8E4D4", "#D6D2BE", "#C4C6AE", "#F2EEE0")      # pale potato leaves
PLD = h("#9EA48A")
TUB = pal("#E6D8B4", "#D8C8A0")


def potato(stage):
    c = Canvas()
    stems = [(3, 0), (7, 0), (11, 0), (5, 0), (9, 0), (13, 0)][: 2 + stage]
    hgt = [3, 6, 9, 10][stage]
    for i, (x, _) in enumerate(stems):
        top = 15 - hgt + (i % 2)
        c.line((x, 15), (x + (1 if i % 2 else -1), top), PLD)
        if stage >= 1:
            for k in range(stage + 1):
                y = top + k * 2
                c.ell(x + (2 if k % 2 else -1), y + 1, 1.8, 1.1, lambda u, v: pick(PL, u, v))
        else:
            c.put(x - 1, top, PL[0])
            c.put(x + 1, top, PL[1])
    if stage == 3:
        for x in (2, 6, 10, 13):
            c.ell(x + 0.5, 14.5, 1.6, 1.2, lambda u, v: pick(TUB, u, v))
            c.put(x, 14, MINT)  # glowing mana eyes
    return c.fn()


FCAP = pal("#A8442A", "#963A24", "#B5502F")


def mushroom(c, x, base, height, r):
    c.line((x, 15 - base), (x, 15 - base - height), lambda u, v: pick(BONE, u, v))
    top = 15 - base - height
    c.ell(x + 0.5, top, r + 0.6, 1.6 + r * 0.25, lambda u, v: pick(FCAP, u, v) if hsh(u, v, 3) > 0.15 else BONE[0])
    for dx in range(-int(r), int(r) + 1):
        c.put(x + dx, top + 1, MINT if abs(dx) < r else BONE[2])  # mint gills and bone fangs on the rim
    if r >= 2:
        c.put(x - int(r) - 1, top + 2, BONE[0])
        c.put(x + int(r) + 1, top + 2, BONE[0])


def fangcap(stage):
    c = Canvas()
    if stage == 0:
        for x in (5, 9, 11):
            c.put(x, 15, FCAP[0])
            c.put(x, 14, FCAP[2])
        return c.fn()
    sets = [[(7, 0, 3, 1)], [(5, 0, 4, 1.5), (10, 0, 2, 1)], [(4, 0, 6, 2.5), (10, 0, 4, 2), (13, 0, 2, 1)]]
    for x, b, hgt, r in sets[stage - 1]:
        mushroom(c, x, b, hgt, r)
    return c.fn()


STRAW = pal("#D8CFB0", "#C8BC98", "#E6DEC2", "#B8AC88")


def wheat(stage):
    c = Canvas()
    hgt = [4, 8, 12, 15][stage]
    for i, x in enumerate((2, 5, 8, 11, 14)):
        top = 15 - hgt + (i % 3)
        for y in range(15, top - 1, -1):
            sway = round(math.sin((15 - y) * 0.7 + i) * 0.8)  # stalks rising in a spiral
            c.put(x + sway, y, pick(STRAW, x, y))
        if stage == 3:
            for y in range(top, top + 4):
                sway = round(math.sin((15 - y) * 0.7 + i) * 0.8)
                c.put(x + sway - 1 + (y % 2) * 2, y, MINT if y % 2 else MINT_D)
                c.put(x + sway, y, h("#A8FFDC"))
        elif stage == 2:
            c.put(x, top, h("#BFD8B8"))
    return c.fn()


VINE = pal("#1E3A34", "#2E4A48", "#24443A")
FRUIT = pal("#B8F060", "#9EE04A", "#D0FF88")


def lantern(stage):
    c = Canvas()
    stake = [3, 8, 13, 15][stage]
    c.line((8, 15), (8, 16 - stake), lambda u, v: pick(BONE, u, v))  # bone stake
    if stage >= 1:
        for y in range(15, 15 - stake + 1, -1):
            x = 8 + round(math.sin(y * 0.9) * 2)
            c.put(x, y, pick(VINE, x, y))
            if y % 3 == 0:
                c.put(x + (1 if x < 8 else -1), y, VINE[1])
    else:
        c.put(7, 15, VINE[0])
        c.put(9, 14, VINE[1])
    if stage == 2:
        for (x, y) in ((5, 7), (11, 10)):
            c.ell(x + .5, y + .5, 1.2, 1.2, h("#6E9E3A"))
    if stage == 3:
        for (x, y) in ((4, 4), (11, 7), (5, 10), (12, 12)):
            c.ell(x + .5, y + .5, 1.8, 1.8, lambda u, v: pick(FRUIT, u, v))
            c.put(x, y - 1, h("#F0FFC8"))
    return c.fn()


def bone_berry_pod(stage):
    c = Canvas()
    c.line((8, 0), (8, 3), h("#5E6C4E"))
    r = [1.2, 2.2, 3.0][stage]
    cy = [5, 7, 9][stage]
    c.ell(8, cy, r + 0.6, r + 1, lambda u, v: pick(BONE, u, v) if stage == 2 else h("#C8D0B0"))
    if stage == 2:
        for (x, y) in ((6, 8), (9, 10), (8, 6)):
            c.put(x, y, h("#B8AC90"))
    return c.fn()


def lloron_vine(tip, tear):
    def f(u, v):
        if tip and v > 11:
            return None
        if tear and v >= 9 and u in (3, 7, 12):
            return MINT if v < 11 else h("#A8FFDC")
        if u in (3, 7, 12) and (v + u) % 5 != 0:
            return pick(pal("#463860", "#2E4A48", "#3E3050"), u, v)
        if u in (5, 10) and v % 3 != 1:
            return pick(pal("#2E4A48", "#34525A"), u, v)
        return None
    return f


def write_block_textures():
    b = f"{ROOT}/textures/block/cave_farm"
    tex16(f"{b}/cave_farmland_top.png", soil(True))
    tex16(f"{b}/cave_farmland_side.png", soil(False))
    trees = {
        "osario": (OS_BARK, h("#8E826A"), h("#EFE6D0"), h("#C9BC9C"), None, h("#E8DFC8"), h("#B8AC8C"),
                   tex_leaves(pal("#7F8E6A", "#6E7D5C", "#8E9C78", "#76866A"), h("#3E4A34"), MINT, 1),
                   tex_planks(h("#DCCFB2"), h("#A89878"))),
        "sombreron": (SB_BARK, h("#8A5E3A"), h("#E8D0A8"), h("#C8A070"), sb_stripe, h("#E2B886"), h("#A87A4C"), None,
                      tex_planks(h("#B8805A"), h("#7A4E30"), 1)),
        "lloron": (LL_BARK, h("#120C0A"), h("#5A3E3A"), h("#3A2826"), None, h("#5A403A"), h("#2A1C18"),
                   tex_leaves(pal("#3E3050", "#2E4A48", "#463860", "#34525A"), h("#1A1626"), None, 2),
                   tex_planks(h("#4A3430"), h("#24181A"), 2)),
    }
    for name, (bark, dark, ring, ringd, stripe, sbase, sdark, leaves, planks) in trees.items():
        log = "stem" if name == "sombreron" else "log"
        tex16(f"{b}/{name}_{log}.png", tex_log_side(bark, dark, stripe, len(name)))
        tex16(f"{b}/{name}_{log}_top.png", tex_log_top(bark, ring, ringd, len(name)))
        tex16(f"{b}/stripped_{name}_{log}.png", tex_stripped_side(sbase, sdark, len(name)))
        tex16(f"{b}/stripped_{name}_{log}_top.png", tex_log_top([sbase], ring, ringd, len(name)))
        tex16(f"{b}/{name}_planks.png", planks)
        if leaves:
            tex16(f"{b}/{name}_leaves.png", leaves)
    tex16(f"{b}/sombreron_cap.png", somb_cap)
    tex16(f"{b}/sombreron_gills.png", somb_gills)
    tex16(f"{b}/osario_sapling.png", sprite(SAP_OSARIO, SPR))
    tex16(f"{b}/sombreron_spore.png", sprite(SAP_SOMB, SPR))
    tex16(f"{b}/lloron_sapling.png", sprite(SAP_LLORON, SPR))
    for crop, fn in (("blind_potato", potato), ("fangcap", fangcap), ("pale_wheat", wheat), ("lantern_vine", lantern)):
        for s in range(4):
            tex16(f"{b}/{crop}_stage{s}.png", fn(s))
    for s in range(3):
        tex16(f"{b}/bone_berry_pod_stage{s}.png", bone_berry_pod(s))
    tex16(f"{b}/lloron_vine.png", lloron_vine(False, False))
    tex16(f"{b}/lloron_vine_tip.png", lloron_vine(True, False))
    tex16(f"{b}/lloron_vine_tip_tear.png", lloron_vine(True, True))


# ================================================================ block models, blockstates and block items
def bm(name, data):
    write_json(f"{ROOT}/models/block/cave_farm/{name}.json", data)


def bs(name, data):
    write_json(f"{ROOT}/blockstates/{name}.json", data)


def im(name, data):
    write_json(f"{ROOT}/models/item/{name}.json", data)


def t(name):
    return f"{NS}:block/cave_farm/{name}"


def m(name):
    return f"{NS}:block/cave_farm/{name}"


def write_block_models():
    bm("cave_farmland", {"parent": "minecraft:block/template_farmland",
                         "textures": {"dirt": t("cave_farmland_side"), "top": t("cave_farmland_top")}})
    bs("cave_farmland", {"variants": {"": {"model": m("cave_farmland")}}})
    im("cave_farmland", {"parent": m("cave_farmland")})
    for name, log in (("osario", "log"), ("sombreron", "stem"), ("lloron", "log")):
        for prefix in ("", "stripped_"):
            n = f"{prefix}{name}_{log}"
            textures = {"end": t(n + "_top"), "side": t(n)}
            bm(n, {"parent": "minecraft:block/cube_column", "textures": textures})
            bm(n + "_horizontal", {"parent": "minecraft:block/cube_column_horizontal", "textures": textures})
            bs(n, {"variants": {"axis=y": {"model": m(n)},
                                "axis=z": {"model": m(n + "_horizontal"), "x": 90},
                                "axis=x": {"model": m(n + "_horizontal"), "x": 90, "y": 90}}})
            im(n, {"parent": m(n)})
        for n in (f"{name}_planks",) + ((f"{name}_leaves",) if name != "sombreron" else ("sombreron_cap", "sombreron_gills")):
            bm(n, {"parent": "minecraft:block/cube_all", "textures": {"all": t(n)}})
            bs(n, {"variants": {"": {"model": m(n)}}})
            im(n, {"parent": m(n)})
    for n in ("osario_sapling", "sombreron_spore", "lloron_sapling"):
        bm(n, {"parent": "minecraft:block/cross", "textures": {"cross": t(n)}})
        bs(n, {"variants": {f"stage={s}": {"model": m(n)} for s in range(2)}})
        im(n, {"parent": "minecraft:item/generated", "textures": {"layer0": t(n)}})
    for crop in ("blind_potato", "fangcap", "pale_wheat", "lantern_vine"):
        parent, key = ("minecraft:block/cross", "cross") if crop == "fangcap" else ("minecraft:block/crop", "crop")
        for s in range(4):
            bm(f"{crop}_stage{s}", {"parent": parent, "textures": {key: t(f"{crop}_stage{s}")}})
        bs(f"{crop}_crop", {"variants": {f"age={s}": {"model": m(f"{crop}_stage{s}")} for s in range(4)}})
    for s in range(3):
        bm(f"bone_berry_pod_stage{s}", {"parent": "minecraft:block/cross", "textures": {"cross": t(f"bone_berry_pod_stage{s}")}})
    bs("bone_berry_pod", {"variants": {f"age={s}": {"model": m(f"bone_berry_pod_stage{s}")} for s in range(3)}})
    for n in ("lloron_vine", "lloron_vine_tip", "lloron_vine_tip_tear"):
        bm(n, {"parent": "minecraft:block/cross", "textures": {"cross": t(n)}})
    variants = {}
    for tip in ("false", "true"):
        for tear in ("false", "true"):
            model = "lloron_vine" if tip == "false" else ("lloron_vine_tip_tear" if tear == "true" else "lloron_vine_tip")
            variants[f"tear={tear},tip={tip}"] = {"model": m(model)}
    bs("lloron_vine", {"variants": variants})


# ================================================================ item icons (16 px vanilla style, saved doubled to 32x32)
# ramps: outline, dark, mid, light, highlight
RAMPS = {
    "raw": ["#4A1418", "#9E2C36", "#C8424C", "#DE6870", "#F29AA0"],
    "rawp": ["#4A1A1E", "#C26A70", "#E08890", "#F0A8AC", "#FFD0D2"],
    "fat": ["#5A3A30", "#D2B8A0", "#EADAC6", "#F6EEE2", "#FFFFFF"],
    "bone": ["#4A4034", "#B8AA8C", "#DDD2B8", "#EEE6D2", "#FFFFFF"],
    "cook": ["#2E1408", "#6E3618", "#924C24", "#B46C38", "#D08C52"],
    "cookf": ["#3E2414", "#B07E46", "#D4A264", "#E6C084", "#F4DCA8"],
    "crisp": ["#2A1206", "#4E260E", "#6A3414", "#82441C", "#9A5626"],
    "wool": ["#5A5048", "#C2B494", "#E2D8C0", "#F0EADA", "#FFFFFF"],
    "wooll": ["#5A5048", "#A89878", "#BFAF8E", "#D2C4A4", "#E2D8C0"],
    "tip": ["#1E1A16", "#2E261F", "#3E3428", "#52463A", "#665848"],
    "mint": ["#1E6B52", "#3FC08E", "#6EE6B6", "#9AF5D2", "#D0FFEE"],
    "hide": ["#2E140A", "#6A3418", "#8A4A2A", "#A4603A", "#BC784C"],
    "cream": ["#5A4A30", "#CCB894", "#E2D2B2", "#F0E4CA", "#FFF6E2"],
    "egg": ["#5A4830", "#C8AE7E", "#E2CCA0", "#F2E2BE", "#FFF8E4"],
    "feath": ["#121A12", "#2A3428", "#3E4A3A", "#56644E", "#6E7E64"],
    "gold": ["#5A4010", "#B88A20", "#E2B43A", "#F2D060", "#FFF0A0"],
    "quill": ["#4A3A28", "#A8946A", "#C8B080", "#DCC89A", "#F0E0B8"],
    # new for the crops, trees and dishes
    "potato": ["#4A4030", "#B8AE8C", "#D8D0B0", "#ECE6D0", "#FAF6EA"],
    "baked": ["#3A2410", "#A0702E", "#C49048", "#DCAE64", "#F0CC88"],
    "cap": ["#3A120A", "#7A2E1C", "#A8442A", "#C25A38", "#DE7A54"],
    "straw": ["#4A4030", "#B8AC88", "#D8CFB0", "#E6DEC2", "#F4EEDC"],
    "flour": ["#6A6458", "#CFCBBE", "#E6E3D8", "#F4F2EA", "#FFFFFF"],
    "lime": ["#2E4A10", "#7EC030", "#9EE04A", "#B8F060", "#E0FFB0"],
    "leaf": ["#0E1E1A", "#1E3A34", "#2E4A48", "#3E6058", "#56786A"],
    "stew": ["#2A160A", "#5E3418", "#7A4622", "#965A2E", "#B07040"],
    "wood": ["#2A1A0E", "#5A3A1E", "#7A5230", "#966A40", "#B08458"],
    "eggw": ["#6A6458", "#DCD8CC", "#F0EEE6", "#FAF8F2", "#FFFFFF"],
}
RAMPS = {k: [h(c) for c in v] for k, v in RAMPS.items()}


class Icon:
    def __init__(self):
        self.m = {}
        self.tone = {}

    def put(self, x, y, mat, tone=None):
        x, y = int(x), int(y)
        if mat is not None and 0 <= x < 16 and 0 <= y < 16:
            self.m[(x, y)] = mat
            if tone is not None:
                self.tone[(x, y)] = tone
            else:
                self.tone.pop((x, y), None)

    def ell(self, cx, cy, rx, ry, mat, ang=0.0, fn=None):
        ca, sa = math.cos(ang), math.sin(ang)
        for x in range(16):
            for y in range(16):
                dx, dy = x + .5 - cx, y + .5 - cy
                u, v = dx * ca + dy * sa, -dx * sa + dy * ca
                d = (u / rx) ** 2 + (v / ry) ** 2
                if d <= 1:
                    self.put(x, y, fn(x, y, d, u, v) if fn else mat)

    def line(self, a, b, w, mat, tone=None):
        n = int(max(abs(b[0] - a[0]), abs(b[1] - a[1])) * 3) + 1
        for i in range(n + 1):
            tt = i / n
            x = a[0] + (b[0] - a[0]) * tt
            y = a[1] + (b[1] - a[1]) * tt
            ww = w(tt) if callable(w) else w
            for px in range(int(x - ww), int(x + ww) + 1):
                for py in range(int(y - ww), int(y + ww) + 1):
                    if (px + .5 - x) ** 2 + (py + .5 - y) ** 2 <= ww * ww:
                        self.put(px, py, mat, tone)

    def pixels(self):
        m = self.m
        xs = [p[0] for p in m]
        ys = [p[1] for p in m]
        cx, cy = (min(xs) + max(xs) + 1) / 2, (min(ys) + max(ys) + 1) / 2
        span = max(max(xs) - min(xs), max(ys) - min(ys)) + 1
        col = {}
        for (x, y), mat in m.items():
            if (x, y) in self.tone:
                tt = self.tone[(x, y)]
            else:
                lit = ((cx - x - .5) + (cy - y - .5)) / span * 2.2
                tt = 2
                if lit > 0.35:
                    tt = 3
                if lit < -0.45:
                    tt = 1
                if (x + 1, y) not in m or (x, y + 1) not in m:
                    tt = min(tt, 1)
                elif ((x - 1, y) not in m or (x, y - 1) not in m) and tt >= 2:
                    tt = 3
                if tt == 2 and hsh(x, y, 4) < 0.12:
                    tt = 1
            col[(x, y)] = RAMPS[mat][tt]
        for x in range(16):
            for y in range(16):
                if (x, y) in m:
                    continue
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    if (x + dx, y + dy) in m:
                        col[(x, y)] = RAMPS[m[(x + dx, y + dy)]][0]
                        break
        return col

    def save32(self, path):
        col = self.pixels()
        px = [rgba(col.get((x // 2, y // 2))) for y in range(32) for x in range(32)]
        png(path, px, 32, 32)


def bone_knob(I, x, y):
    for (a, b) in ((0, 0), (1, 0), (0, 1), (1, 1), (-1, 0), (0, -1)):
        I.put(x + a, y + b, "bone")


# ---- livestock loot (the approved icons)
def chop(cooked):
    I = Icon()
    M, F = ("cook", "cookf") if cooked else ("raw", "fat")
    I.line((9.5, 7.5), (12.5, 3.5), 1.0, "bone")
    bone_knob(I, 13, 2)
    I.ell(6.5, 9.5, 5.6, 4.8, M, -0.3, lambda x, y, d, u, v: F if (u > 3.6 or d > 0.82 and v < -1) else M)
    for (x, y) in ((4, 9), (5, 10), (6, 10), (7, 11)) if not cooked else ((4, 8), (6, 11)):
        I.put(x, y, F)
    if cooked:
        for (x, y) in ((3, 10), (5, 12), (8, 8)):
            I.put(x, y, "crisp")
    I.put(9, 8, "bone", 3)
    I.put(10, 7, "bone", 3)
    return I


def steak(cooked):
    I = Icon()
    M, F = ("cook", "cookf") if cooked else ("raw", "fat")
    I.ell(8, 8.2, 7.2, 5.6, M, -0.25, lambda x, y, d, u, v: F if d > 0.7 and (v < 0 or u < -4) else M)
    I.line((8.5, 6), (8.5, 11), 0.6, "bone")
    I.line((5.5, 8.5), (11.5, 8.5), 0.6, "bone")
    for (x, y) in ((4, 6), (5, 6), (11, 11), (12, 10)):
        I.put(x, y, F)
    if cooked:
        for i in range(3, 13, 3):
            I.line((i, 11), (i + 2, 5), 0.5, "crisp")
    return I


def loin(cooked):
    I = Icon()
    M, F = ("cook", "cookf") if cooked else ("rawp", "fat")
    for x in range(1, 15):
        top = 4 + (1 if x in (1, 14) else 0)
        bot = 12 - (1 if x in (1, 14) else 0)
        for y in range(top, bot + 1):
            I.put(x, y, F if y in (top, top + 3, bot - 2) else M)
    for (x, y) in ((5, 6), (6, 6), (10, 9), (11, 9), (3, 10)):
        I.put(x, y, F)
    if cooked:
        for (x, y) in ((2, 6), (8, 10), (12, 6), (13, 9)):
            I.put(x, y, "crisp")
    return I


def drum(cooked):
    I = Icon()
    M = "cook" if cooked else "rawp"
    I.line((8.5, 8.5), (12.5, 12.5), 0.9, "bone")
    bone_knob(I, 13, 13)
    I.put(12, 14, "bone")
    I.put(14, 12, "bone")
    I.ell(6.2, 6.2, 5.2, 4.2, M, 0.78)
    if cooked:
        for (x, y) in ((4, 4), (6, 7), (3, 7), (8, 5)):
            I.put(x, y, "crisp" if (x + y) % 2 else "cookf")
    else:
        for (x, y) in ((4, 4), (5, 4)):
            I.put(x, y, "rawp", 4)
    return I


def woolball():
    I = Icon()
    I.ell(8, 8, 6.6, 6.6, "wool")
    for i in range(60):
        a = i * 0.22
        r = 0.6 + i * 0.09
        x, y = int(8 + math.cos(a) * r), int(8 + math.sin(a) * r)
        if (x, y) in I.m:
            I.put(x, y, "wooll", 1 if i % 3 else 2)
    I.line((12.5, 12.5), (15, 14.5), 0.5, "wooll", 2)
    return I


def spiralhorn():
    I = Icon()
    for i in range(80):
        a = i * 0.11
        r = 6.4 - i * 0.065
        x, y = 7.5 + math.cos(a + 2.3) * r, 8 + math.sin(a + 2.3) * r
        I.line((x, y), (x, y), max(0.6, 1.7 - i * 0.017), "tip" if i > 72 else "bone")
    for i in range(0, 60, 9):
        a = i * 0.11
        r = 6.4 - i * 0.065
        x, y = int(7.5 + math.cos(a + 2.3) * r), int(8 + math.sin(a + 2.3) * r)
        if (x, y) in I.m:
            I.put(x, y, "bone", 1)
    return I


def horn():
    I = Icon()
    for i in range(50):
        tt = i / 49
        x = 2.5 + tt * 11
        y = 13.5 - tt * 11 + math.sin(tt * math.pi) * -1.8
        I.line((x, y), (x, y), 1.9 * (1 - tt) + 0.5, "tip" if tt > 0.82 else ("mint" if 0.22 < tt < 0.3 else "bone"))
    return I


def hide():
    I = Icon()
    I.ell(8, 8, 5.6, 5.0, "hide")
    for (a, b) in ((2, 3), (13, 3), (2, 13), (13, 13)):
        I.line((8 + (a - 8) * 0.55, 8 + (b - 8) * 0.55), (a, b), 1.0, "hide")
    I.line((8, 2.5), (8, 1.5), 0.8, "hide")
    for (x, y, r) in ((6, 6, 1.4), (10, 10, 1.2), (10, 5, 0.9)):
        I.ell(x + .5, y + .5, r, r * 0.8, "cream")
    return I


def egg():
    I = Icon()
    I.ell(8, 8.5, 5.0, 6.4, "egg")
    for (x, y) in ((6, 5), (9, 8), (5, 10), (10, 12), (8, 11), (11, 6)):
        I.put(x, y, "mint", 2)
    I.put(9, 7, "mint", 3)
    return I


def feather():
    I = Icon()
    for i in range(40):
        tt = i / 39
        x = 2 + tt * 11.5
        y = 14 - tt * 12
        w = 2.4 * math.sin(math.pi * min(1, tt * 1.1)) + 0.3
        if tt > 0.12:
            I.line((x - 0.6, y - 0.6), (x - 0.6, y - 0.6), w, "feath")
    I.line((1.5, 14.5), (12.5, 2.5), 0.45, "quill")
    I.ell(10.2, 5.2, 1.9, 1.6, "gold")
    I.ell(10.2, 5.2, 1.1, 0.9, "mint")
    return I


# ---- crops, trees and dishes (same style)
def potato_icon(baked):
    I = Icon()
    M = "baked" if baked else "potato"
    I.ell(8, 8.5, 6.2, 4.6, M, -0.5)
    if baked:
        for (x, y) in ((5, 7), (9, 10), (11, 6)):
            I.put(x, y, "cook")
        I.line((6, 9), (10, 7), 0.5, "cookf", 4)
    else:
        for (x, y) in ((5, 8), (9, 6), (10, 10)):
            I.put(x, y, "mint", 3)  # mana eyes
    return I


def fangcap_icon():
    I = Icon()
    I.line((8, 14), (8, 8), 1.2, "bone")
    I.ell(8, 6.5, 6.6, 4.2, "cap", 0, lambda x, y, d, u, v: "bone" if hsh(x, y, 7) < 0.14 and d < 0.7 else "cap")
    for x in range(3, 14):
        I.put(x, 9, "mint", 2 if x % 2 else 3)
    for x in (3, 6, 10, 13):
        I.put(x, 10, "bone", 3)  # fangs on the rim
    return I


def spores_icon():
    I = Icon()
    for (x, y, r, mat) in ((5, 10, 1.8, "cap"), (10, 11, 1.6, "cap"), (8, 6, 1.5, "cap"), (12, 6, 1.0, "mint"),
                           (4, 5, 1.0, "mint"), (8, 13, 0.9, "mint")):
        I.ell(x + .5, y + .5, r, r, mat)
    return I


def pale_wheat_icon():
    I = Icon()
    for k, (dx, top) in enumerate(((-3, 3), (0, 1), (3, 3))):
        I.line((8 + dx * 0.3, 15), (8 + dx, top + 4), 0.5, "straw")
        for i in range(4):
            I.put(8 + dx + (1 if i % 2 else -1), top + 1 + i, "mint")
            I.put(8 + dx, top + i, "mint", 3)
    I.line((5, 11), (11, 11), 0.6, "wood")
    return I


def grain_icon():
    I = Icon()
    for (x, y, a) in ((4, 5, 0.6), (10, 4, -0.4), (5, 11, -0.8), (11, 10, 0.3), (8, 7.5, 1.2)):
        I.ell(x + .5, y + .5, 1.8, 1.0, "mint", a)
    return I


def flour_icon():
    I = Icon()
    I.ell(8, 12, 7, 4.5, "flour")
    I.ell(8, 9, 4.6, 3.2, "flour")
    I.put(7, 7, "flour", 4)
    I.put(5, 11, "mint", 2)
    return I


def bread_icon():
    I = Icon()
    I.ell(8, 9, 7.2, 4.4, "cookf", -0.15)
    for i in range(3):
        I.line((4 + i * 3, 10), (6 + i * 3, 6.5), 0.5, "baked", 1)  # spiral scoring
    return I


def lantern_fruit_icon():
    I = Icon()
    I.ell(8, 9.5, 5.4, 5.4, "lime")
    I.put(6, 7, "lime", 4)
    I.put(7, 6, "lime", 4)
    I.line((8, 4.5), (9, 2), 0.5, "wood")
    I.ell(11, 3.5, 2.2, 1.2, "leaf", -0.4)
    return I


def bone_berries_icon():
    I = Icon()
    I.line((8, 1.5), (8, 4), 0.5, "leaf")
    I.line((8, 4), (5, 6), 0.5, "leaf")
    I.line((8, 4), (11, 6), 0.5, "leaf")
    for (x, y, r) in ((4.5, 8.5, 2.3), (11.5, 8.5, 2.3), (8, 12.5, 2.4)):
        I.ell(x, y, r, r, "bone")
    return I


def tear_icon():
    I = Icon()
    I.ell(8, 10.5, 4.2, 4.2, "mint")
    I.line((8, 2), (8, 7), lambda tt: 0.5 + tt * 2.6, "mint")
    I.put(6, 9, "mint", 4)
    I.put(6, 10, "mint", 4)
    return I


def fried_egg_icon():
    I = Icon()
    I.ell(8, 8.5, 7, 5.6, "eggw", 0.3, lambda x, y, d, u, v: "eggw")
    I.ell(9, 8, 2.6, 2.4, "gold")
    I.put(8, 7, "gold", 4)
    for (x, y) in ((4, 6), (12, 11)):
        I.put(x, y, "mint", 2)
    return I


def stew_icon():
    I = Icon()
    I.ell(8, 8, 7.4, 6.4, "wood", 0, lambda x, y, d, u, v: "wood" if v > -0.5 else None)
    I.ell(8, 8, 6.6, 2.4, "stew")
    for (x, y, mat) in ((4, 8, "rawp"), (8, 7, "potato"), (11, 8, "cap"), (6, 7, "mint")):
        I.put(x, y, mat, 3)
        I.put(x + 1, y, mat, 2)
    return I


def skewer_icon():
    I = Icon()
    I.line((2, 14), (14, 2), 0.5, "quill")
    for k, mat in enumerate(("cook", "lime", "cook", "lime", "cook")):
        cx, cy = 4.5 + k * 2.1, 11.5 - k * 2.1
        I.ell(cx, cy, 1.9, 1.9, mat)
    return I


ICONS = {
    "spiral_ram_chop": lambda: chop(False), "cooked_spiral_ram_chop": lambda: chop(True),
    "aurochs_steak": lambda: steak(False), "cooked_aurochs_steak": lambda: steak(True),
    "mossmaw_loin": lambda: loin(False), "cooked_mossmaw_loin": lambda: loin(True),
    "peafowl_drumstick": lambda: drum(False), "cooked_peafowl_drumstick": lambda: drum(True),
    "spiral_wool": woolball, "spiral_horn": spiralhorn, "aurochs_horn": horn, "aurochs_hide": hide,
    "peafowl_egg": egg, "eye_feather": feather, "cooked_peafowl_egg": fried_egg_icon,
    "blind_potato": lambda: potato_icon(False), "baked_blind_potato": lambda: potato_icon(True),
    "fangcap": fangcap_icon, "fangcap_spores": spores_icon, "pale_wheat": pale_wheat_icon, "pale_grain": grain_icon,
    "pale_flour": flour_icon, "pale_bread": bread_icon, "lantern_fruit": lantern_fruit_icon,
    "bone_berries": bone_berries_icon, "mana_tear": tear_icon, "goblin_stew": stew_icon, "aurochs_skewer": skewer_icon,
}


def write_items():
    for name, fn in ICONS.items():
        fn().save32(f"{ROOT}/textures/item/cave_farm/{name}.png")
        im(name, {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:item/cave_farm/{name}"}})
    if "aurochs_skewer" in ICONS:
        im("aurochs_skewer", {"parent": "minecraft:item/handheld", "textures": {"layer0": f"{NS}:item/cave_farm/aurochs_skewer"}})
    for mob in ("spiral_ram", "horned_aurochs", "mossmaw", "mana_peafowl"):
        im(f"{mob}_spawn_egg", {"parent": "minecraft:item/template_spawn_egg"})


# ================================================================ livestock (GeckoLib box models, facing north = -z)
FACE_ID = {"up": 1, "down": 2, "north": 3, "south": 4, "east": 5, "west": 6}


def paint(cols, glow=False, detail=None, seed=0):
    """Painter (face, x, y, w, h) -> (rgba, glow): noisy palette, darker underneath, optional details."""
    def f(face, x, y, w, hh):
        if detail:
            r = detail(face, x, y, w, hh)
            if r is not None:
                return (rgba(r[0]), r[1]) if isinstance(r, tuple) and len(r) == 2 and isinstance(r[1], bool) \
                    else (rgba(r), False)
        c = pick(cols, x, y, FACE_ID[face], seed)
        if face == "down":
            c = sh(c, 0.72)
        elif face == "up":
            c = sh(c, 1.06)
        elif face in ("east", "west") and y > hh * 0.75:
            c = sh(c, 0.88)
        return rgba(c), glow
    return f


def C(o, s, p, inf=0):
    return {"o": o, "s": s, "p": p, "inf": inf}


def faces(u, v, w, hh, d):
    return {"up": (u + d, v, w, d), "down": (u + d + w, v, w, d), "east": (u, v + d, d, hh),
            "north": (u + d, v + d, w, hh), "west": (u + d + w, v + d, d, hh), "south": (u + 2 * d + w, v + d, w, hh)}


def pack(cubes, size):
    x = y = row = 0
    for c in sorted(cubes, key=lambda c: -(math.ceil(c["s"][2]) + math.ceil(c["s"][1]))):
        w, hh, d = (math.ceil(v) for v in c["s"])
        fw, fh = 2 * (d + w), d + hh
        if x + fw > size:
            x, y, row = 0, y + row, 0
        if y + fh > size:
            raise RuntimeError("texture too small")
        c["uv"] = [x, y]
        x, row = x + fw, max(row, fh)


def build(name, bones, size, bounds, glow):
    cubes = [c for b in bones for c in b[3]]
    while True:
        try:
            pack(cubes, size)
            break
        except RuntimeError:
            size *= 2
    tex, glw = [CLEAR] * size * size, [CLEAR] * size * size
    for c in cubes:
        w, hh, d = (math.ceil(v) for v in c["s"])
        for face, (x0, y0, fw, fh) in faces(*c["uv"], w, hh, d).items():
            for x in range(fw):
                for y in range(fh):
                    col, lit = c["p"](face, x, y, fw, fh)
                    tex[(y0 + y) * size + x0 + x] = col
                    if lit:
                        glw[(y0 + y) * size + x0 + x] = col
    out = []
    for bname, parent, pivot, cs in bones:
        b = {"name": bname}
        if parent:
            b["parent"] = parent
        b["pivot"] = pivot
        if cs:
            b["cubes"] = []
            for c in cs:
                jc = {"origin": c["o"], "size": c["s"], "uv": c["uv"]}
                if c["inf"]:
                    jc["inflate"] = c["inf"]
                b["cubes"].append(jc)
        out.append(b)
    geo = {"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": f"geometry.{name}", "texture_width": size, "texture_height": size,
                        "visible_bounds_width": bounds[0], "visible_bounds_height": bounds[1],
                        "visible_bounds_offset": [0, bounds[2], 0]},
        "bones": out}]}
    write_json(f"{ROOT}/geo/entity/{name}.geo.json", geo)
    png(f"{ROOT}/textures/entity/{name}.png", tex, size, size)
    if glow:
        png(f"{ROOT}/textures/entity/{name}_glowmask.png", glw, size, size)


HOOF = h("#2A2420")
BONEH = pal("#ECE3CC", "#E0D5BA", "#D8CCB0")
HORN_RING = pal("#CFC2A4", "#C4B696")
HORNTIP = h("#3A3028")


def leg_paint(cols, hoof_rows=2, hoof=HOOF):
    return paint(cols, detail=lambda f, x, y, w, hh: hoof if (f == "down" or (f not in ("up",) and y >= hh - hoof_rows)) else None)


def eye_detail(eye_row, eye, pupil=h("#1A1414"), front=None):
    """Eyes on the sides (east/west faces), near the front edge; front(face,x,y,w,h) paints the north face."""
    def f(face, x, y, w, hh):
        if face in ("east", "west"):
            ex = 1 if face == "east" else w - 2
            if y == eye_row and x == ex:
                return eye
            if y == eye_row and x == ex + (1 if face == "east" else -1):
                return pupil
        if face == "north" and front:
            return front(face, x, y, w, hh)
        return None
    return f


def horn_paint(face, x, y, w, hh):
    return rgba(pick(BONEH if (x + y) // 2 % 2 == 0 else HORN_RING, x, y)), False


def tip_paint(face, x, y, w, hh):
    return rgba(HORNTIP), False


def spiral_ram():
    face = pal("#3A3330", "#332C29", "#423A36")
    wool = pal("#EDE4CF", "#E2D8C0", "#F3ECDB", "#D9CEB4")
    skin = pal("#B8A8A0", "#AC9C94", "#C4B4AC")

    def wool_detail(f, x, y, w, hh):
        return h("#CFC3A6") if hsh(x, y, FACE_ID[f], 21) < 0.1 else None

    def muzzle(f, x, y, w, hh):
        if f == "north" and y == 1 and x in (1, w - 2):
            return h("#1A1414")
        return None

    legs = []
    for nm, cx, cz in (("leg_fl", -4, -5), ("leg_fr", 4, -5), ("leg_bl", -4, 5), ("leg_br", 4, 5)):
        legs.append((nm, "root", [cx, 9, cz], [C([cx - 1.5, 0, cz - 1.5], [3, 9, 3], leg_paint(face))]))
    horns = []
    for side in (-1, 1):
        x0 = 4 if side > 0 else -7
        horns += [C([x0, 17, -15], [3, 3, 4], horn_paint), C([x0, 13, -12], [3, 6, 2], horn_paint),
                  C([x0, 12, -16], [3, 2, 4], horn_paint), C([x0 + (0 if side > 0 else 1), 13.5, -17], [2, 3, 2], tip_paint)]
    return [
        ("root", None, [0, 0, 0], []),
        ("body", "root", [0, 13, 0], [C([-5, 9, -7], [10, 8, 14], paint(skin))]),
        ("wool", "body", [0, 13, 0], [C([-7, 8, -9], [14, 11, 18], paint(wool, detail=wool_detail))]),
        ("tail", "body", [0, 17, 9], [C([-1.5, 14, 8.5], [3, 4, 2], paint(wool))]),
        ("head", "body", [0, 15, -10], [
            C([-4, 12, -17], [8, 7, 7], paint(face, detail=eye_detail(3, h("#E8B23A")))),
            C([-3, 18.5, -16], [6, 2, 5], paint(wool)),
            C([-3, 11.5, -20], [6, 4, 3], paint(pal("#4A403B", "#433A35"), detail=muzzle)),
        ] + horns),
    ] + legs


def horned_aurochs():
    hide_c = pal("#8A4A2A", "#7E4226", "#965232", "#743C22")
    shag = pal("#5A3020", "#4E2A1C", "#66381F")
    cream = pal("#E8D8B8", "#DCCBA8")

    def spots(f, x, y, w, hh):
        if f in ("east", "west", "up") and hsh(x // 4, y // 3, FACE_ID[f], 31) < 0.22:
            return pick(cream, x, y)
        return None

    def muzzle(f, x, y, w, hh):
        if f == "north" and y == 2 and x in (1, w - 2):
            return h("#2A1A1A")
        return None

    legs = []
    for nm, cx, cz in (("leg_fl", -5.5, -8.5), ("leg_fr", 5.5, -8.5), ("leg_bl", -5.5, 8.5), ("leg_br", 5.5, 8.5)):
        legs.append((nm, "root", [cx, 12, cz], [C([cx - 2.5, 0, cz - 2.5], [5, 12, 5], leg_paint(hide_c)),
                                                 C([cx - 3, 2, cz - 3], [6, 3, 6], paint(shag))]))
    horns = []
    for side in (-1, 1):
        def X(a, w):
            return a if side > 0 else -a - w
        horns += [C([X(6.5, 4), 22, -18], [4, 4, 4], horn_paint),
                  C([X(10.5, 2), 22.5, -17.5], [2, 3, 3], paint([MINT], glow=True)),
                  C([X(12.5, 3), 23, -17.5], [3, 3, 3], horn_paint),
                  C([X(14.5, 2.5), 25, -17], [2.5, 4, 2.5], horn_paint),
                  C([X(15, 1.5), 29, -16.5], [1.5, 3, 1.5], tip_paint)]
    return [
        ("root", None, [0, 0, 0], []),
        ("body", "root", [0, 18, 0], [C([-8.5, 12, -12], [17, 12, 24], paint(hide_c, detail=spots)),
                                      C([-9.5, 15, -13], [19, 11, 10], paint(shag))]),
        ("tail", "body", [0, 22, 12], [C([-1, 14, 12], [2, 8, 2], paint(hide_c)), C([-2, 11, 11.5], [4, 3, 3], paint(shag))]),
        ("head", "body", [0, 20, -12], [
            C([-6.5, 13, -21], [13, 12, 9], paint(hide_c, detail=eye_detail(6, h("#141014")))),
            C([-7, 22, -21.5], [14, 4, 7], paint(shag)),
            C([-4.5, 12, -24], [9, 6, 3], paint(pal("#C8968A", "#BC8A7E"), detail=muzzle)),
            C([-1.5, 11, -24.5], [3, 1, 1], paint(pal("#E8C23A", "#D8B030"))),
        ] + horns),
    ] + legs


def mossmaw():
    slate = pal("#5C6066", "#52565C", "#666A70", "#585C62")
    moss = pal("#4E6B2E", "#5A7A34", "#3F5A26", "#557530")

    def plates(f, x, y, w, hh):
        if f in ("east", "west", "up") and (x % 5 == 0 or y % 4 == 0):
            return sh(pick(slate, x, y), 0.8)
        return None

    def mouth(f, x, y, w, hh):
        if f == "north" and y == 3:
            return h("#B87A7A")
        return None

    legs = []
    for nm, cx, cz in (("leg_fl", -5.5, -8), ("leg_fr", 5.5, -8), ("leg_bl", -5.5, 8), ("leg_br", 5.5, 8)):
        legs.append((nm, "root", [cx, 6, cz], [C([cx - 2.5, 0, cz - 2.5], [5, 6, 5], leg_paint(slate, 1, h("#2E2A26")))]))
    shrooms = []
    for (x, z) in ((-4, -5), (2, -2), (-2, 3), (4, 6)):
        shrooms += [C([x, 18, z], [1, 2, 1], paint(BONEH)),
                    C([x - 1, 20, z - 1], [3, 1, 3], paint(pal("#A8442A", "#963A24"),
                                                          detail=lambda f, x_, y_, w, hh: BONEH[0] if f == "up" and x_ == 1 and y_ == 1 else None))]
    return [
        ("root", None, [0, 0, 0], []),
        ("body", "root", [0, 11, 0], [C([-8, 6, -11], [16, 10, 22], paint(slate, detail=plates)),
                                      C([-7, 16, -9], [14, 2, 17], paint(moss))] + shrooms),
        ("tail", "body", [0, 12, 11], [C([-1, 10, 11], [2, 2, 2], paint(slate))]),
        ("head", "body", [0, 11, -11], [
            C([-7, 6, -18], [14, 9, 7], paint(pal("#6E6A66", "#64605C", "#76726C"))),
            C([-7.5, 5, -22], [15, 6, 4], paint(pal("#6E6A66", "#64605C"), detail=mouth)),
            C([-6, 11, -22.6], [1, 3, 1], paint(BONEH)), C([5, 11, -22.6], [1, 3, 1], paint(BONEH)),
            C([-6, 15, -16], [2, 1.5, 2], paint(slate, detail=lambda f, x, y, w, hh: h("#1A1414") if f == "north" else None)),
            C([4, 15, -16], [2, 1.5, 2], paint(slate, detail=lambda f, x, y, w, hh: h("#1A1414") if f == "north" else None)),
        ]),
    ] + legs


def mana_peafowl():
    bronze = pal("#7A4A2A", "#6A3E22", "#86522E", "#5E3820")
    breast = pal("#9A6A3A", "#8E5E32", "#A87442")
    fan = pal("#3E4A3A", "#344032", "#46523E")
    orange = pal("#C8642E", "#B85A28")

    def feathers(f, x, y, w, hh):
        if f in ("east", "west", "up", "north") and (x + y * 2) % 5 == 0:
            return sh(pick(bronze, x, y), 0.78)
        return None

    def eyes(f, x, y, w, hh):
        if f in ("north", "south"):
            gx, gy = x % 4, y % 5
            if gx in (1, 2) and gy in (1, 2) and y >= 2:
                return MINT, True
            if (gx in (0, 3) and gy in (1, 2) or gy in (0, 3) and gx in (1, 2)) and y >= 1:
                return h("#E8C23A")
        return None

    fan_cubes = [C([-2.5, 12, 7.5], [5, 18, 1], paint(fan, detail=eyes)),
                 C([-6.5, 12, 7.7], [4, 15, 1], paint(fan, detail=eyes)), C([2.5, 12, 7.7], [4, 15, 1], paint(fan, detail=eyes)),
                 C([-10.5, 12, 7.9], [4, 11, 1], paint(fan, detail=eyes)), C([6.5, 12, 7.9], [4, 11, 1], paint(fan, detail=eyes))]
    return [
        ("root", None, [0, 0, 0], []),
        ("leg_l", "root", [-2.5, 6, 0], [C([-3.5, 1, -1], [2, 5, 2], paint(orange)), C([-4.5, 0, -2], [4, 1, 4], paint(orange))]),
        ("leg_r", "root", [2.5, 6, 0], [C([1.5, 1, -1], [2, 5, 2], paint(orange)), C([0.5, 0, -2], [4, 1, 4], paint(orange))]),
        ("body", "root", [0, 12, 0], [C([-6.5, 6, -7], [13, 11, 14], paint(bronze, detail=feathers)),
                                      C([-5.5, 7, -8], [11, 9, 1], paint(breast)),
                                      C([-7.5, 9, -5], [1, 6, 9], paint(pal("#4A3020", "#3E2818"))),
                                      C([6.5, 9, -5], [1, 6, 9], paint(pal("#4A3020", "#3E2818")))]),
        ("fan", "body", [0, 12, 7.5], fan_cubes),
        ("head", "body", [0, 17, -5], [
            C([-2.5, 16, -8], [5, 6, 4], paint(bronze)),
            C([-3.5, 21, -10], [7, 6, 6], paint(pal("#5A7A8A", "#4E6E7E"), detail=eye_detail(2, h("#141014")))),
            C([-1.5, 21, -13], [3, 2, 3], paint(pal("#E8C23A", "#D8B030"))),
            C([-0.5, 17, -12], [1, 4, 1], paint(pal("#B5302A", "#A02820"))),
            C([-1.5, 27, -8], [3, 2, 1], paint(pal("#B5302A"))),
        ]),
    ]


# ---- animations (idle and walk)
TAU = 2 * math.pi


def r3(v):
    return round(v, 3)


def sampled(length, steps, fn):
    keys = {}
    for i in range(steps + 1):
        p = i / steps
        keys[str(r3(length * p))] = [r3(v) for v in fn(p % 1.0 if i < steps else 0.0)]
    return keys


def quad_anims(walk_len, swing, extra_idle=None, extra_walk=None, legs=("leg_fl", "leg_fr", "leg_bl", "leg_br")):
    s = lambda p, k=1, ph=0.0: math.sin(TAU * k * p + ph)
    idle = {"loop": True, "animation_length": 3.0, "bones": {
        "head": {"rotation": sampled(3.0, 12, lambda p: [3 * s(p), 2 * s(p, 1, 1.3), 0])},
        "body": {"position": sampled(3.0, 12, lambda p: [0, 0.15 * s(p, 2), 0])},
    }}
    fl, fr, bl, br = legs
    walk = {"loop": True, "animation_length": walk_len, "bones": {
        fl: {"rotation": sampled(walk_len, 12, lambda p: [swing * s(p), 0, 0])},
        br: {"rotation": sampled(walk_len, 12, lambda p: [swing * s(p), 0, 0])},
        fr: {"rotation": sampled(walk_len, 12, lambda p: [-swing * s(p), 0, 0])},
        bl: {"rotation": sampled(walk_len, 12, lambda p: [-swing * s(p), 0, 0])},
        "head": {"rotation": sampled(walk_len, 12, lambda p: [4 * s(p, 2), 0, 0])},
        "body": {"position": sampled(walk_len, 12, lambda p: [0, 0.4 * s(p, 2, 1.57), 0])},
    }}
    for anim, extra in ((idle, extra_idle), (walk, extra_walk)):
        if extra:
            anim["bones"].update(extra(anim["animation_length"]))
    return idle, walk


def tail_sway(amp):
    return lambda L: {"tail": {"rotation": sampled(L, 12, lambda p: [5, 0, amp * math.sin(TAU * p)])}}


def peafowl_anims():
    s = lambda p, k=1, ph=0.0: math.sin(TAU * k * p + ph)
    idle = {"loop": True, "animation_length": 2.0, "bones": {
        "head": {"rotation": sampled(2.0, 12, lambda p: [6 * max(0.0, s(p, 1)), 0, 0])},    # pecks the ground
        "fan": {"rotation": sampled(2.0, 12, lambda p: [-12, 3 * s(p, 2), 0])},
        "body": {"position": sampled(2.0, 12, lambda p: [0, 0.15 * s(p, 2), 0])},
    }}
    L = 0.6
    walk = {"loop": True, "animation_length": L, "bones": {
        "leg_l": {"rotation": sampled(L, 12, lambda p: [35 * s(p), 0, 0])},
        "leg_r": {"rotation": sampled(L, 12, lambda p: [-35 * s(p), 0, 0])},
        "head": {"rotation": sampled(L, 12, lambda p: [-8 * s(p, 2), 0, 0]),
                 "position": sampled(L, 12, lambda p: [0, 0, -0.6 * s(p, 2)])},
        "body": {"position": sampled(L, 12, lambda p: [0, 0.5 * abs(s(p)), 0]),
                 "rotation": sampled(L, 12, lambda p: [0, 0, 4 * s(p)])},
        "fan": {"rotation": sampled(L, 12, lambda p: [-12 + 3 * s(p, 2), 0, 0])},
    }}
    return idle, walk


def write_livestock():
    models = [("spiral_ram", spiral_ram(), (2, 2, 0.75), False, quad_anims(1.0, 30, tail_sway(8), tail_sway(12))),
              ("horned_aurochs", horned_aurochs(), (3, 2.5, 1), True, quad_anims(1.2, 26, tail_sway(10), tail_sway(14))),
              ("mossmaw", mossmaw(), (2.5, 2, 0.75), False, quad_anims(1.4, 22)),
              ("mana_peafowl", mana_peafowl(), (2, 2.5, 1), True, peafowl_anims())]
    for name, bones, bounds, glow, (idle, walk) in models:
        build(name, bones, 128, bounds, glow)
        write_json(f"{ROOT}/animations/entity/{name}.animation.json",
                   {"format_version": "1.8.0", "animations": {"idle": idle, "walk": walk}})


# ================================================================ loot tables
def item_entry(name, lo=1, hi=1, extra=None):
    e = {"type": "minecraft:item", "name": f"{NS}:{name}"}
    funcs = []
    if (lo, hi) != (1, 1):
        funcs.append({"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": lo, "max": hi},
                      "add": False})
    if extra:
        funcs += extra
    if funcs:
        e["functions"] = funcs
    return e


def age_cond(block, age):
    return {"condition": "minecraft:block_state_property", "block": f"{NS}:{block}", "properties": {"age": str(age)}}


def block_loot(name, pools):
    write_json(f"{DATA}/{NS}/loot_tables/blocks/{name}.json", {"type": "minecraft:block", "pools": pools,
                                                              "random_sequence": f"{NS}:blocks/{name}"})


def self_drop(name):
    block_loot(name, [{"rolls": 1, "entries": [item_entry(name)], "conditions": [{"condition": "minecraft:survives_explosion"}]}])


SHEARS_OR_SILK = {"condition": "minecraft:any_of", "terms": [
    {"condition": "minecraft:match_tool", "predicate": {"items": ["minecraft:shears"]}},
    {"condition": "minecraft:match_tool", "predicate": {"enchantments": [{"enchantment": "minecraft:silk_touch",
                                                                         "levels": {"min": 1}}]}}]}


def leaves_loot(name, sapling, chance):
    entries = [{"type": "minecraft:alternatives", "children": [
        dict(item_entry(name), conditions=[SHEARS_OR_SILK])]}]
    if sapling:
        entries[0]["children"].append({"type": "minecraft:item", "name": f"{NS}:{sapling}", "conditions": [
            {"condition": "minecraft:survives_explosion"},
            {"condition": "minecraft:table_bonus", "enchantment": "minecraft:fortune",
             "chances": [chance, chance * 1.25, chance * 1.66, chance * 2.5]}]})
    block_loot(name, [{"rolls": 1, "entries": entries}])


def write_block_loot():
    self_drop("cave_farmland")
    for name in ("osario_log", "stripped_osario_log", "osario_planks", "osario_sapling", "sombreron_stem",
                 "stripped_sombreron_stem", "sombreron_planks", "sombreron_spore", "lloron_log", "stripped_lloron_log",
                 "lloron_planks", "lloron_sapling"):
        self_drop(name)
    leaves_loot("osario_leaves", "osario_sapling", 0.05)
    leaves_loot("sombreron_cap", "sombreron_spore", 0.05)
    leaves_loot("sombreron_gills", None, 0)
    leaves_loot("lloron_leaves", "lloron_sapling", 0.05)
    fortune = [{"function": "minecraft:apply_bonus", "enchantment": "minecraft:fortune",
                "formula": "minecraft:binomial_with_bonus_count", "parameters": {"extra": 2, "probability": 0.5714286}}]
    # crop: (block, harvest, harvest count, seed item or None)
    crops = (("blind_potato_crop", "blind_potato", (2, 4), None),
             ("fangcap_crop", "fangcap", (1, 3), "fangcap_spores"),
             ("pale_wheat_crop", "pale_wheat", (1, 1), "pale_grain"),
             ("lantern_vine_crop", "lantern_fruit", (1, 3), None))
    for block, harvest, (lo, hi), seed in crops:
        mature = age_cond(block, 3)
        pools = []
        if seed:
            pools.append({"rolls": 1, "entries": [{"type": "minecraft:alternatives", "children": [
                dict(item_entry(harvest, lo, hi), conditions=[mature]), item_entry(seed)]}]})
            pools.append({"rolls": 1, "entries": [item_entry(seed, extra=fortune)], "conditions": [mature]})
        else:
            pools.append({"rolls": 1, "entries": [item_entry(harvest)]})  # the planted item comes back
            pools.append({"rolls": 1, "entries": [item_entry(harvest, lo - 1, hi - 1, extra=fortune)], "conditions": [mature]})
        block_loot(block, [dict(p, functions=[{"function": "minecraft:explosion_decay"}]) for p in pools])
    block_loot("bone_berry_pod", [{"rolls": 1, "entries": [item_entry("bone_berries", 1, 3)],
                                   "conditions": [age_cond("bone_berry_pod", 2)]}])
    block_loot("lloron_vine", [{"rolls": 1, "entries": [item_entry("mana_tear")], "conditions": [
        {"condition": "minecraft:block_state_property", "block": f"{NS}:lloron_vine", "properties": {"tear": "true"}}]}])


ON_FIRE = [{"function": "minecraft:furnace_smelt", "conditions": [{"condition": "minecraft:entity_properties",
                                                                   "entity": "this", "predicate": {"flags": {"is_on_fire": True}}}]}]


def looting(lo=0, hi=1):
    return [{"function": "minecraft:looting_enchant", "count": {"type": "minecraft:uniform", "min": lo, "max": hi}}]


def rare(name, chance):
    return {"rolls": 1, "entries": [item_entry(name)], "conditions": [
        {"condition": "minecraft:killed_by_player"},
        {"condition": "minecraft:random_chance_with_looting", "chance": chance, "looting_multiplier": chance / 5}]}


def entity_loot(name, pools):
    write_json(f"{DATA}/{NS}/loot_tables/entities/{name}.json", {"type": "minecraft:entity", "pools": pools,
                                                                "random_sequence": f"{NS}:entities/{name}"})


def write_entity_loot():
    def meat(item, lo, hi):
        return {"rolls": 1, "entries": [item_entry(item, lo, hi, ON_FIRE + looting())]}

    def mat(item, lo, hi):
        return {"rolls": 1, "entries": [item_entry(item, lo, hi, looting())]}

    entity_loot("spiral_ram", [meat("spiral_ram_chop", 1, 2), mat("spiral_wool", 0, 1), rare("spiral_horn", 0.10)])
    entity_loot("horned_aurochs", [meat("aurochs_steak", 1, 3), mat("aurochs_hide", 0, 2), rare("aurochs_horn", 0.05)])
    entity_loot("mossmaw", [meat("mossmaw_loin", 2, 3), mat("fangcap", 0, 1)])
    entity_loot("mana_peafowl", [meat("peafowl_drumstick", 1, 2), mat("eye_feather", 0, 2)])


# ================================================================ recipes and tags
def recipe(name, data):
    write_json(f"{DATA}/{NS}/recipes/{name}.json", data)


def it(name):
    return {"item": name if ":" in name else f"{NS}:{name}"}


def write_recipes():
    recipe("cave_farmland", {"type": "minecraft:crafting_shaped", "category": "building",
                             "pattern": [" D ", "DSD", " D "], "key": {"D": it("minecraft:dirt"), "S": it("mana_shard")},
                             "result": {"item": f"{NS}:cave_farmland", "count": 4}})
    for name, log in (("osario", "log"), ("sombreron", "stem"), ("lloron", "log")):
        recipe(f"{name}_planks", {"type": "minecraft:crafting_shapeless", "category": "building", "group": "planks",
                                  "ingredients": [{"tag": f"{NS}:{name}_logs"}],
                                  "result": {"item": f"{NS}:{name}_planks", "count": 4}})
    recipe("pale_flour", {"type": "minecraft:crafting_shapeless", "category": "misc",
                          "ingredients": [it("pale_wheat")], "result": {"item": f"{NS}:pale_flour"}})
    recipe("pale_bread", {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": ["FFF"],
                          "key": {"F": it("pale_flour")}, "result": {"item": f"{NS}:pale_bread"}})
    recipe("goblin_stew", {"type": "minecraft:crafting_shapeless", "category": "misc",
                           "ingredients": [it("cooked_mossmaw_loin"), it("fangcap"), it("baked_blind_potato"),
                                           it("minecraft:bowl")], "result": {"item": f"{NS}:goblin_stew"}})
    recipe("aurochs_skewer", {"type": "minecraft:crafting_shapeless", "category": "misc",
                              "ingredients": [it("cooked_aurochs_steak"), it("lantern_fruit"), it("minecraft:stick")],
                              "result": {"item": f"{NS}:aurochs_skewer"}})
    cook = (("spiral_ram_chop", "cooked_spiral_ram_chop", 0.35), ("aurochs_steak", "cooked_aurochs_steak", 0.35),
            ("mossmaw_loin", "cooked_mossmaw_loin", 0.35), ("peafowl_drumstick", "cooked_peafowl_drumstick", 0.35),
            ("peafowl_egg", "cooked_peafowl_egg", 0.35), ("blind_potato", "baked_blind_potato", 0.35))
    for raw, done, xp in cook:
        for kind, time in (("smelting", 200), ("smoking", 100), ("campfire_cooking", 600)):
            suffix = "" if kind == "smelting" else "_from_" + kind
            recipe(f"{done}{suffix}", {"type": f"minecraft:{kind}", "category": "food", "ingredient": it(raw),
                                       "result": f"{NS}:{done}", "experience": xp, "cookingtime": time})


def tag(kind, ns, name, values):
    write_json(f"{DATA}/{ns}/tags/{kind}/{name}.json", {"replace": False, "values": values})


def write_tags():
    logs = []
    for name, log in (("osario", "log"), ("sombreron", "stem"), ("lloron", "log")):
        own = [f"{NS}:{name}_{log}", f"{NS}:stripped_{name}_{log}"]
        tag("blocks", NS, f"{name}_logs", own)
        tag("items", NS, f"{name}_logs", own)
        logs += [f"#{NS}:{name}_logs"]
    planks = [f"{NS}:{n}_planks" for n in ("osario", "sombreron", "lloron")]
    leaves = [f"{NS}:{n}" for n in ("osario_leaves", "sombreron_cap", "sombreron_gills", "lloron_leaves")]
    saplings = [f"{NS}:{n}" for n in ("osario_sapling", "sombreron_spore", "lloron_sapling")]
    for kind in ("blocks", "items"):
        tag(kind, "minecraft", "logs_that_burn", logs)
        tag(kind, "minecraft", "planks", planks)
        tag(kind, "minecraft", "leaves", leaves)
        tag(kind, "minecraft", "saplings", saplings)
    tag("blocks", "minecraft", "mineable/axe", logs + planks)
    tag("blocks", "minecraft", "mineable/hoe", leaves)
    tag("blocks", "minecraft", "mineable/shovel", [f"{NS}:cave_farmland"])
    tag("blocks", "minecraft", "climbable", [f"{NS}:lloron_vine"])


# ================================================================ lang
LANG = {
    # key: (en, es, lore_en, lore_es)
    "block.cave_farmland": ("Cave Farmland", "Tierra abonada de cueva", None, None),
    "block.blind_potato_crop": ("Blind Potatoes", "Papas ciegas", None, None),
    "block.fangcap_crop": ("Fangcaps", "Colmilleras", None, None),
    "block.pale_wheat_crop": ("Pale Wheat", "Espiga pálida", None, None),
    "block.lantern_vine_crop": ("Lantern Vine", "Farolillo", None, None),
    "block.osario_log": ("Osario Log", "Tronco de osario", None, None),
    "block.stripped_osario_log": ("Stripped Osario Log", "Tronco de osario descortezado", None, None),
    "block.osario_planks": ("Osario Planks", "Tablones de osario", None, None),
    "block.osario_leaves": ("Osario Leaves", "Hojas de osario", None, None),
    "block.osario_sapling": ("Osario Sapling", "Brote de osario", None, None),
    "block.bone_berry_pod": ("Bone Berry Cluster", "Racimo de bayas hueso", None, None),
    "block.sombreron_stem": ("Sombreron Stem", "Tallo de sombrerón", None, None),
    "block.stripped_sombreron_stem": ("Stripped Sombreron Stem", "Tallo de sombrerón descortezado", None, None),
    "block.sombreron_planks": ("Sombreron Planks", "Tablones de sombrerón", None, None),
    "block.sombreron_cap": ("Sombreron Cap", "Sombrero de sombrerón", None, None),
    "block.sombreron_gills": ("Sombreron Gills", "Láminas de sombrerón", None, None),
    "block.sombreron_spore": ("Sombreron Spore", "Espora de sombrerón", None, None),
    "block.lloron_log": ("Weeping Lloron Log", "Tronco de llorón", None, None),
    "block.stripped_lloron_log": ("Stripped Weeping Lloron Log", "Tronco de llorón descortezado", None, None),
    "block.lloron_planks": ("Weeping Lloron Planks", "Tablones de llorón", None, None),
    "block.lloron_leaves": ("Weeping Lloron Leaves", "Hojas de llorón", None, None),
    "block.lloron_sapling": ("Weeping Lloron Sapling", "Brote de llorón", None, None),
    "block.lloron_vine": ("Weeping Lloron Strand", "Hebra de llorón", None, None),
    "item.blind_potato": ("Blind Potato", "Papa ciega", "Plant it on cave farmland.", "Se planta en tierra abonada de cueva."),
    "item.baked_blind_potato": ("Baked Blind Potato", "Papa ciega asada", None, None),
    "item.fangcap": ("Fangcap", "Colmillera", "Goes into the goblin stew. Mossmaws love it.",
                     "Va al guiso goblin. A los tragamusgos les encanta."),
    "item.fangcap_spores": ("Fangcap Spores", "Esporas de colmillera", "Plant them on cave farmland.",
                            "Se plantan en tierra abonada de cueva."),
    "item.pale_wheat": ("Pale Wheat", "Espiga pálida", "Ground into flour. Rams and aurochs eat it.",
                        "Se muele en harina. La comen los carneros y los uros."),
    "item.pale_grain": ("Pale Grain", "Grano pálido", "Plant it on cave farmland. Peafowls peck it.",
                        "Se planta en tierra abonada de cueva. Los pavones lo picotean."),
    "item.pale_flour": ("Pale Flour", "Harina pálida", None, None),
    "item.pale_bread": ("Pale Bread", "Pan pálido", None, None),
    "item.lantern_fruit": ("Lantern Fruit", "Fruto de farolillo", "Juicy and faintly glowing. Plant it on cave farmland.",
                           "Jugoso y con un brillo suave. Se planta en tierra abonada de cueva."),
    "item.bone_berries": ("Bone Berries", "Bayas hueso", "They hang under the osario leaves.",
                          "Cuelgan bajo las hojas del osario."),
    "item.mana_tear": ("Mana Tear", "Lágrima de maná", "Wept by the lloron strands.", "La lloran las hebras del llorón."),
    "item.spiral_ram_chop": ("Spiral Ram Chop", "Chuleta de carnero", None, None),
    "item.cooked_spiral_ram_chop": ("Cooked Spiral Ram Chop", "Chuleta de carnero asada", None, None),
    "item.aurochs_steak": ("Aurochs Steak", "Filete de uro", None, None),
    "item.cooked_aurochs_steak": ("Cooked Aurochs Steak", "Filete de uro asado", None, None),
    "item.mossmaw_loin": ("Mossmaw Loin", "Lomo de tragamusgo", None, None),
    "item.cooked_mossmaw_loin": ("Cooked Mossmaw Loin", "Lomo de tragamusgo asado", None, None),
    "item.peafowl_drumstick": ("Peafowl Drumstick", "Muslo de pavón", None, None),
    "item.cooked_peafowl_drumstick": ("Cooked Peafowl Drumstick", "Muslo de pavón asado", None, None),
    "item.peafowl_egg": ("Peafowl Egg", "Huevo de pavón", "Only for cooking.", "Solo sirve para cocinar."),
    "item.cooked_peafowl_egg": ("Fried Peafowl Egg", "Huevo de pavón frito", None, None),
    "item.spiral_wool": ("Spiral Wool", "Lana espiral", "Thick, cream-coloured fleece of a spiral ram.",
                         "Vellón grueso y color crema de un carnero espiral."),
    "item.spiral_horn": ("Spiral Horn", "Cuerno espiral", "The Spiral that goes down, in bone.",
                         "La Espiral que baja, hecha hueso."),
    "item.aurochs_hide": ("Aurochs Hide", "Cuero de uro", None, None),
    "item.aurochs_horn": ("Aurochs Horn", "Asta de uro", "Its mana band still glows faintly.",
                          "Su anilla de maná aún brilla un poco."),
    "item.eye_feather": ("Eye Feather", "Pluma de ojo", "The green Eye watches from every tail.",
                         "El Ojo verde mira desde cada cola."),
    "item.goblin_stew": ("Goblin Stew", "Guiso goblin", "Mossmaw loin, fangcap and blind potato.",
                         "Lomo de tragamusgo, colmillera y papa ciega."),
    "item.aurochs_skewer": ("Aurochs Skewer", "Brocheta de uro", None, None),
    "entity.spiral_ram": ("Spiral Ram", "Carnero espiral", None, None),
    "entity.horned_aurochs": ("Horned Aurochs", "Uro cornudo", None, None),
    "entity.mossmaw": ("Mossmaw", "Tragamusgo", None, None),
    "entity.mana_peafowl": ("Mana Peafowl", "Pavón de maná", None, None),
    "item.spiral_ram_spawn_egg": ("Spiral Ram Spawn Egg", "Huevo generador de carnero espiral", None, None),
    "item.horned_aurochs_spawn_egg": ("Horned Aurochs Spawn Egg", "Huevo generador de uro cornudo", None, None),
    "item.mossmaw_spawn_egg": ("Mossmaw Spawn Egg", "Huevo generador de tragamusgo", None, None),
    "item.mana_peafowl_spawn_egg": ("Mana Peafowl Spawn Egg", "Huevo generador de pavón de maná", None, None),
}


def write_lang():
    for lang, idx in (("en_us", 0), ("es_es", 1)):
        path = f"{ROOT}/lang/{lang}.json"
        with open(path, encoding="utf-8") as f:
            text = f.read()
        existing = json.loads(text)
        lines = []
        for key, vals in LANG.items():
            kind, name = key.split(".", 1)
            full = f"{kind}.{NS}.{name}"
            entries = [(full, vals[idx])]
            if vals[2 + idx]:
                entries.append((f"item.{NS}.{name}.lore" if kind == "item" else f"{full}.lore", vals[2 + idx]))
            for k, v in entries:
                if k not in existing:
                    lines.append(f"  {json.dumps(k, ensure_ascii=False)}: {json.dumps(v, ensure_ascii=False)}")
        if lines:
            body = text.rstrip()
            assert body.endswith("}")
            body = body[:-1].rstrip() + ",\n" + ",\n".join(lines) + "\n}\n"
            with open(path, "w", encoding="utf-8", newline="\n") as f:
                f.write(body)
        print(f"{lang}: {len(lines)} new keys")


def main():
    write_block_textures()
    write_block_models()
    write_items()
    write_livestock()
    write_block_loot()
    write_entity_loot()
    write_recipes()
    write_tags()
    write_lang()
    print("cave farm generated")


if __name__ == "__main__":
    main()
