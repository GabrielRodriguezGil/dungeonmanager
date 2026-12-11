# Generates the village NPCs (phase 34a) for GeckoLib:
#   geo/entity/npc/<model>.geo.json        6 base models (player proportions, with volume)
#   animations/entity/npc/villager.animation.json   idle, walk and wave (shared: every model has the same core bones)
#   textures/entity/npc/<design>.png        one 128x128 texture per design (same UV map for every design of a model)
#   npc/designs.json                        catalog read by the server and the client (models, accessories, designs)
# Usage (from the project root):  python tools/generate_npc_models.py
#
# Face naming used by the painters (Bedrock box UV, the same as a player skin):
#   front = north (-z, the face), back = south, right = the character's right side (-x), left = +x, up, down.
#   x grows to the right of the texture rectangle, y grows downwards (row 0 = top of the face).
# Accessory bones are hidden by the renderer when the design does not list them.
import json, math, os, random, struct, zlib

ROOT = "src/main/resources/assets/dungeonmanager"
GEO_DIR = ROOT + "/geo/entity/npc"
ANIM = ROOT + "/animations/entity/npc/villager.animation.json"
TEX_DIR = ROOT + "/textures/entity/npc"
CATALOG = ROOT + "/npc/designs.json"
SIZE = 128
CLEAR = (0, 0, 0, 0)


def h(c):
    return tuple(int(c[i:i + 2], 16) for i in (1, 3, 5)) + (255,)


def sh(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c[:3]) + (255,)


def mix(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3)) + (255,)


rng = random.Random(1)


def n(c, a=0.04):
    return sh(c, rng.uniform(1 - a, 1 + a))


# ---------------------------------------------------------------- deities (clergy: cord, scapular and symbol)
DEITIES = {
    "luminar": {"main": "#D9A93A", "dark": "#8E6A1E", "light": "#F6E3A0", "symbol": "sun"},
    "sundara": {"main": "#2E8C86", "dark": "#1A5652", "light": "#C9D6DA", "symbol": "hourglass"},
    "atlas":   {"main": "#4E7A34", "dark": "#2F4C1F", "light": "#B9A06A", "symbol": "scales"},
    "vacuo":   {"main": "#45588C", "dark": "#273257", "light": "#B8C4E0", "symbol": "star"},
    "vitios":  {"main": "#9A2626", "dark": "#521212", "light": "#F08A3A", "symbol": "flame"},
}

GLYPHS = {  # 5x5, drawn in the deity's light colour on the scapular
    "sun":       ["..#..", "#.#.#", ".###.", "#.#.#", "..#.."],
    "hourglass": ["#####", ".#.#.", "..#..", ".#.#.", "#####"],
    "scales":    ["..#..", "#####", "#.#.#", "#.#.#", "..#.."],
    "star":      ["..#..", ".###.", "#####", ".###.", "..#.."],
    "flame":     ["..#..", ".##..", ".###.", "#####", ".###."],
}

# ---------------------------------------------------------------- designs (34a: 9 of the pool)
# Colours: skin, hair, eyes, top (torso), top2 (second colour / chemise), trim, legs, boots, belt, ...
DESIGNS = [
    {"id": "peasant_m_01", "group": "peasant", "model": "male",
     "accessories": ["beard", "straw_hat", "belt"],
     "skin": "#E2B593", "hair": "#B38B4A", "eyes": "#3E6C9A", "hair_style": "short", "beard": "full",
     "top": "#7A5A3A", "top_style": "tunic", "trim": "#5B4128", "legs": "#6A6355", "boots": "#3F2C1E",
     "belt": "#8B7652", "hat": "#D8BE6A", "hat_band": "#7A3B2A"},
    {"id": "peasant_m_02", "group": "peasant", "model": "male",
     "accessories": ["hood", "apron", "pouch", "belt"],
     "skin": "#C99572", "hair": "#2B2420", "eyes": "#5A3D22", "hair_style": "short", "beard": "none",
     "top": "#5E6B4B", "top_style": "tunic", "trim": "#46503A", "legs": "#4E4A44", "boots": "#33261C",
     "belt": "#4A3522", "apron": "#6B4A2E", "pouch": "#7A5634", "hood": "#6C6A63"},
    {"id": "peasant_f_01", "group": "peasant", "model": "female",
     "accessories": ["kerchief", "apron", "belt", "braid"],
     "skin": "#EBC3A6", "hair": "#8E3F22", "eyes": "#4C7A3E", "hair_style": "long",
     "top": "#9A5A3C", "top_style": "bodice", "top2": "#E4DCC8", "trim": "#6E3C26", "skirt": "#8A6E4A",
     "legs": "#5E5348", "boots": "#3B2A1E", "belt": "#5A4028", "apron": "#E2D8C0", "kerchief": "#D8CDB2"},
    {"id": "middle_m_01", "group": "middle", "model": "male",
     "accessories": ["beard", "belt", "pouch", "cape"],
     "skin": "#E8BE9C", "hair": "#5B3A22", "eyes": "#4A5A6A", "hair_style": "short", "beard": "short",
     "top": "#3E5C8A", "top_style": "doublet", "trim": "#C9A54A", "legs": "#3A3A40", "boots": "#2C1E16",
     "belt": "#3A2618", "pouch": "#6E4A2C", "cape": "#2F5A3C", "cape_trim": "#C9A54A"},
    {"id": "middle_f_01", "group": "middle", "model": "female",
     "accessories": ["bun", "necklace", "pouch", "belt", "shawl"],
     "skin": "#F0CDB2", "hair": "#D9B66A", "eyes": "#3E7A8C", "hair_style": "up",
     "top": "#3F7A4E", "top_style": "bodice", "top2": "#EFE6D2", "trim": "#C9A54A", "skirt": "#356A43",
     "legs": "#4A4A44", "boots": "#3A2A1E", "belt": "#5E3E22", "pouch": "#7A5634",
     "shawl": "#2E4E7A", "metal": "#D6B24E", "gem": "#3B8FD0"},
    {"id": "noble_m_01", "group": "upper", "model": "noble_male",
     "accessories": ["beard", "cape", "chain", "beret", "belt"],
     "skin": "#E9C2A2", "hair": "#2A2A2E", "eyes": "#3B4E3A", "hair_style": "short", "beard": "trim",
     "top": "#7A1E2E", "top_style": "coat", "top2": "#E9E2D2", "trim": "#E0B54A", "legs": "#1E1E24",
     "boots": "#1C1410", "belt": "#2A1A12", "cape": "#4A0F1A", "cape_trim": "#E0B54A", "fur": "#E6E0D6",
     "metal": "#E0B54A", "beret": "#1E1E28", "feather": "#E8E8F0"},
    {"id": "noble_f_01", "group": "upper", "model": "noble_female",
     "accessories": ["long_hair", "circlet", "necklace"],
     "skin": "#F3D4BC", "hair": "#3A2418", "eyes": "#6A4A8A", "hair_style": "long",
     "top": "#3A2E7A", "top_style": "gown", "top2": "#E9E2D2", "trim": "#E0B54A", "skirt": "#3A2E7A",
     "legs": "#2A2440", "boots": "#2A1E18", "metal": "#E6C25A", "gem": "#C23A5A"},
    {"id": "monk_atlas", "group": "monk", "model": "monk", "deity": "atlas",
     "accessories": ["beard", "cowl"],
     "skin": "#D9A887", "hair": "#6A5A48", "eyes": "#4E6A3A", "hair_style": "tonsure", "beard": "full",
     "top": "#6E5A44", "top_style": "robe", "trim": "#4E3E2E", "legs": "#5E4C3A", "boots": "#6A4A2E"},
    {"id": "nun_sundara", "group": "nun", "model": "nun", "deity": "sundara",
     "accessories": [],
     "skin": "#EEC9AE", "hair": "#4A3020", "eyes": "#3A6A7A", "hair_style": "none",
     "top": "#3A3E48", "top_style": "robe", "trim": "#262930", "legs": "#2E3038", "boots": "#2A2420",
     "veil": "#1E2026", "coif": "#ECEAE4"},
]


# ---------------------------------------------------------------- 34f: rest of the pool (10/10/10/5/5) and 10 adventurers
# Procedural variations, deterministic (same seed = same textures). Each design gets its own palette, hair, accessories.
def _pool():
    import random as _r
    rnd = _r.Random(3434)
    skins = ["#F3D4BC", "#EBC3A6", "#E2B593", "#D9A887", "#C99572", "#B07A58", "#8E5C40", "#6E4430"]
    hairs = ["#2B2420", "#3A2418", "#5B3A22", "#8E3F22", "#B38B4A", "#D9B66A", "#6A6A6A", "#C8C4BC", "#1E1E24", "#A0522D"]
    eyes = ["#3E6C9A", "#5A3D22", "#4C7A3E", "#4A5A6A", "#3A6A7A", "#6A4A8A", "#2E2E2E"]
    earthy = ["#7A5A3A", "#5E6B4B", "#6B5E4A", "#8A6E4A", "#5A4A3A", "#6E5A44", "#4E5A3E", "#7A6A50", "#5C4E3E", "#6A4E3A"]
    wool = ["#3E5C8A", "#3F7A4E", "#8A3E3E", "#6A4E7A", "#2E6A6A", "#8A6A2E", "#4A6A8A", "#7A4A2E", "#3A5A3A", "#6A2E4E"]
    rich = ["#7A1E2E", "#3A2E7A", "#1E4A3A", "#4A0F1A", "#2A2A5A", "#5A1E4A", "#1E3A5A", "#6A4A0E", "#3A0E2E", "#0E3A3A"]
    golds = ["#E0B54A", "#C9A54A", "#D6B24E", "#E6C25A", "#C0C0C8"]
    gems = ["#3B8FD0", "#C23A5A", "#3AC27A", "#9A3AC2", "#E0E0F0"]

    def dark(c, f=0.7):
        v = int(c[1:], 16)
        r, g, b = (v >> 16) & 255, (v >> 8) & 255, v & 255
        return "#%02X%02X%02X" % (int(r * f), int(g * f), int(b * f))

    out = []
    counts = {"peasant": 3, "middle": 2, "upper": 2}

    def base(model):
        female = model in ("female", "noble_female", "nun")
        d = {"skin": rnd.choice(skins), "hair": rnd.choice(hairs), "eyes": rnd.choice(eyes),
             "boots": rnd.choice(["#3F2C1E", "#33261C", "#2C1E16", "#3B2A1E", "#1C1410"]),
             "legs": rnd.choice(["#6A6355", "#4E4A44", "#3A3A40", "#5E5348", "#2A2440"])}
        if female:
            d["hair_style"] = rnd.choice(["long", "up", "long"])
        else:
            d["hair_style"] = rnd.choice(["short", "short", "long"])
            d["beard"] = rnd.choice(["none", "full", "short", "trim", "none"])
        return d

    def add(group, model, d, acc):
        counts[group] = counts.get(group, 0) + 1
        prefix = {"peasant": "peasant", "middle": "middle", "upper": "noble", "adventurer": "adventurer"}[group]
        sex = "f" if model in ("female", "noble_female") else "m"
        d.update({"id": f"{prefix}_{sex}_{counts[group]:02d}", "group": group, "model": model, "accessories": acc})
        out.append(d)

    # Peasants: 7 more (4 men, 3 women).
    for i in range(7):
        model = "male" if i < 4 else "female"
        d = base(model)
        top = rnd.choice(earthy)
        d.update({"top": top, "trim": dark(top), "belt": rnd.choice(["#8B7652", "#4A3522", "#5A4028"]),
                  "apron": rnd.choice(["#E2D8C0", "#6B4A2E", "#C8BCA0"]), "pouch": "#7A5634",
                  "hat": "#D8BE6A", "hat_band": rnd.choice(["#7A3B2A", "#3A5A2A"]), "hood": rnd.choice(["#6C6A63", "#5A4A3A"])})
        if model == "male":
            d["top_style"] = "tunic"
            acc = ["belt"] + rnd.sample(["straw_hat", "hood", "apron", "pouch"], 2)
            if d["beard"] != "none":
                acc.append("beard")
            if d["hair_style"] == "long":
                acc.append("long_hair")
        else:
            d.update({"top_style": "bodice", "top2": "#E4DCC8", "skirt": rnd.choice(earthy), "kerchief": rnd.choice(["#D8CDB2", "#B8A88A"])})
            acc = ["belt"] + rnd.sample(["kerchief", "apron", "pouch"], 2) + [rnd.choice(["braid", "bun", "long_hair"])]
        add("peasant", model, d, acc)
    # Middle class: 8 more (4 and 4).
    for i in range(8):
        model = "male" if i < 4 else "female"
        d = base(model)
        top = rnd.choice(wool)
        d.update({"top": top, "trim": rnd.choice(golds + [dark(top, 0.6)]), "belt": "#3A2618", "pouch": "#6E4A2C",
                  "cape": rnd.choice(wool), "cape_trim": rnd.choice(golds), "beret": rnd.choice(["#1E1E28", "#4A1E1E", "#1E3A2A"]),
                  "feather": "#E8E8F0", "metal": rnd.choice(golds), "gem": rnd.choice(gems)})
        if model == "male":
            d["top_style"] = "doublet"
            acc = ["belt", "pouch"] + rnd.sample(["cape", "beret", "hood"], 1)
            if d["beard"] != "none":
                acc.append("beard")
        else:
            d.update({"top_style": "bodice", "top2": "#EFE6D2", "skirt": dark(top, 0.85), "shawl": rnd.choice(wool)})
            acc = ["belt"] + rnd.sample(["necklace", "shawl", "pouch"], 2) + [rnd.choice(["bun", "braid", "long_hair"])]
        add("middle", model, d, acc)
    # Upper class: 8 more (4 and 4).
    for i in range(8):
        model = "noble_male" if i < 4 else "noble_female"
        d = base(model)
        top = rnd.choice(rich)
        gold = rnd.choice(golds)
        d.update({"top": top, "trim": gold, "top2": "#E9E2D2", "belt": "#2A1A12", "cape": dark(top, 0.6), "cape_trim": gold,
                  "fur": rnd.choice(["#E6E0D6", "#6A4A2E", "#2A2A2A"]), "metal": gold, "gem": rnd.choice(gems),
                  "beret": rnd.choice(["#1E1E28", "#3A0E1A"]), "feather": rnd.choice(["#E8E8F0", "#C23A3A"])})
        if model == "noble_male":
            d["top_style"] = "coat"
            acc = ["belt", "cape"] + rnd.sample(["chain", "beret"], 2)
            if d["beard"] != "none":
                acc.append("beard")
        else:
            d.update({"top_style": "gown", "skirt": top})
            acc = rnd.sample(["circlet", "necklace"], 2) + [rnd.choice(["long_hair", "bun", "braid"])]
        add("upper", model, d, acc)
    # Clergy: one monk and one nun per god.
    for deity in ("luminar", "sundara", "vacuo", "vitios"):
        d = base("monk")
        d.update({"id": f"monk_{deity}", "group": "monk", "model": "monk", "deity": deity, "hair_style": "tonsure", "top_style": "robe",
                  "top": rnd.choice(["#6E5A44", "#5A4E40", "#4E4438", "#7A6A58"]), "trim": "#4E3E2E", "legs": "#5E4C3A",
                  "boots": "#6A4A2E", "accessories": ["cowl"] + (["beard"] if d["beard"] != "none" else [])})
        out.append(d)
    for deity in ("luminar", "atlas", "vacuo", "vitios"):
        d = base("nun")
        d.update({"id": f"nun_{deity}", "group": "nun", "model": "nun", "deity": deity, "hair_style": "none", "top_style": "robe",
                  "top": rnd.choice(["#3A3E48", "#2E2A28", "#4A4440", "#E4E0D8"]), "trim": "#262930", "legs": "#2E3038",
                  "boots": "#2A2420", "veil": rnd.choice(["#1E2026", "#2A2A3A", "#3A2E2A"]), "coif": "#ECEAE4", "accessories": []})
        out.append(d)
    # Adventurers: 10 (warriors, archers, mages, mercenaries; men and women).
    roles = [("warrior", "male"), ("warrior", "female"), ("archer", "male"), ("archer", "female"), ("mage", "male"),
             ("mage", "female"), ("mercenary", "male"), ("mercenary", "female"), ("warrior", "male"), ("archer", "female")]
    for role, model in roles:
        d = base(model)
        if role == "warrior":
            top, trim = rnd.choice(["#8A8C94", "#6E7078", "#9A9CA4"]), rnd.choice(["#7A1E1E", "#1E3A7A", "#C9A54A"])
        elif role == "archer":
            top, trim = rnd.choice(["#3E5A2E", "#4E6A3A", "#5A4A2E"]), "#3A2A1A"
        elif role == "mage":
            top, trim = rnd.choice(["#2E2E7A", "#5A1E6A", "#1E4A6A"]), rnd.choice(golds)
        else:
            top, trim = rnd.choice(["#5A3A22", "#3A2A1E", "#4A3A2A"]), "#8A8C94"
        d.update({"top": top, "trim": trim, "belt": "#3A2618", "pouch": "#6E4A2C", "cape": dark(top, 0.6), "cape_trim": trim,
                  "hood": dark(top, 0.8), "metal": "#B8BAC2", "legs": rnd.choice(["#4A3A2A", "#3A3A40", "#5A4A3A"])})
        acc = ["belt", "pouch"]
        if role in ("archer",):
            acc.append("hood")
        if role in ("warrior", "mage", "mercenary"):
            acc.append("cape")
        if model == "male":
            d["top_style"] = "doublet" if role != "mage" else "tunic"
            if d["beard"] != "none":
                acc.append("beard")
        else:
            d.update({"top_style": "bodice", "top2": dark(top, 1.2) if role != "warrior" else "#B8BAC2", "skirt": dark(top, 0.8)})
            acc.append(rnd.choice(["braid", "bun", "long_hair"]))
        add("adventurer", model, d, acc)
    return out


DESIGNS += _pool()


# ---------------------------------------------------------------- fase 35: the pool x3 (30/30/30/15/15/30)
# 100 more designs for the investors' houses. Colours and traits are dealt from shuffled decks (not drawn at random),
# so neighbours rarely share them, and they use traits the first 50 do not have: cloth patterns, contrast sleeves,
# more hair cuts and beards, and face details. The first 50 stay exactly as they were (saved residents use their ids).
def _pool_x3():
    rnd = random.Random(3535)

    class Deck:
        def __init__(self, *cards):
            self.cards, self.left = list(cards), []

        def draw(self):
            if not self.left:
                self.left = self.cards[:]
                rnd.shuffle(self.left)
            return self.left.pop()

    skins = Deck("#F3D4BC", "#EBC3A6", "#E2B593", "#D9A887", "#C99572", "#B07A58", "#8E5C40", "#6E4430", "#F0CDB2", "#54341F")
    hairs = Deck("#2B2420", "#3A2418", "#5B3A22", "#8E3F22", "#B38B4A", "#D9B66A", "#6A6A6A", "#C8C4BC", "#1E1E24", "#A0522D",
                 "#E8D8A8", "#7A2E1A", "#EDEBE6", "#4A3A34")
    eyes = Deck("#3E6C9A", "#5A3D22", "#4C7A3E", "#4A5A6A", "#3A6A7A", "#6A4A8A", "#2E2E2E", "#8A6A2E")
    earthy = Deck("#7A5A3A", "#5E6B4B", "#8A6E4A", "#5A4A3A", "#4E5A3E", "#7A6A50", "#6A4E3A", "#8A4E34", "#4A5A64", "#9A8A5E",
                  "#6A3E36", "#56604E", "#A07848", "#3E4A52")
    wool = Deck("#3E5C8A", "#3F7A4E", "#8A3E3E", "#6A4E7A", "#2E6A6A", "#8A6A2E", "#4A6A8A", "#7A4A2E", "#3A5A3A", "#6A2E4E",
                "#B0702E", "#4E4E5A", "#A89A78", "#2E3E5E", "#94506A")
    rich = Deck("#7A1E2E", "#3A2E7A", "#1E4A3A", "#4A0F1A", "#2A2A5A", "#5A1E4A", "#1E3A5A", "#6A4A0E", "#3A0E2E", "#0E3A3A",
                "#E4DCCC", "#1E1E26", "#8A3A14", "#4E6A8A", "#9A7A2E")
    golds = Deck("#E0B54A", "#C9A54A", "#D6B24E", "#E6C25A", "#C0C0C8", "#B87A4A")
    gems = Deck("#3B8FD0", "#C23A5A", "#3AC27A", "#9A3AC2", "#E0E0F0", "#E08A2E")
    linen = Deck("#E4DCC8", "#D8CDB2", "#B8A88A", "#A8B0A0", "#A8946A", "#9AA4B0")
    boots = Deck("#3F2C1E", "#33261C", "#2C1E16", "#5A3E28", "#1C1410", "#4A4038")
    legs_ = Deck("#6A6355", "#4E4A44", "#3A3A40", "#5E5348", "#2A2440", "#3E4A3A", "#6A4A38")
    hair_m = Deck("short", "long", "curly", "bald", "buzz", "short", "fringe")
    hair_f = Deck("long", "up", "fringe", "curly", "long", "fringe")
    beards = Deck("none", "full", "short", "trim", "moustache", "goatee", "none", "full")
    marks = Deck("", "freckles", "", "wrinkles", "", "scar", "")
    marks_f = Deck("", "freckles", "", "", "wrinkles", "freckles")
    patterns = {g: Deck(*c) for g, c in {
        "peasant": ("", "patches", "stripes", "", "plaid"), "middle": ("stripes", "", "plaid", "parti", "band"),
        "upper": ("diamond", "", "parti", "band", "diamond"), "adventurer": ("", "patches", "band", "studs", "")}.items()}
    out, num = [], {}

    def dark(c, f=0.7):
        return "#%02X%02X%02X" % sh(h(c), f)[:3]

    def base(group, female):
        d = {"skin": skins.draw(), "hair": hairs.draw(), "eyes": eyes.draw(), "boots": boots.draw(), "legs": legs_.draw(),
             "hair_style": (hair_f if female else hair_m).draw(), "mark": (marks_f if female else marks).draw()}
        if not female:
            d["beard"] = beards.draw()
        if group in patterns:
            d["pattern"] = patterns[group].draw()
        return d

    def add(group, model, d, acc):
        num[group] = num.get(group, 10) + 1
        prefix = "noble" if group == "upper" else group
        if d.get("beard") in ("full", "short", "trim", "goatee"):
            acc.append("beard")
        d.update({"id": f"{prefix}_{'f' if 'female' in model else 'm'}_{num[group]:02d}", "group": group, "model": model,
                  "accessories": acc})
        out.append(d)

    def hair_acc(d, covered):
        """Hair piece of a woman: a bun does not fit under a hood, kerchief or beret."""
        if d["hair_style"] == "up":
            return ["braid" if covered else "bun"]
        return [] if d["hair_style"] == "curly" else [rnd.choice(["braid", "long_hair"])]

    heads = Deck("", "straw_hat", "hood", "straw_hat", "")
    heads_f = Deck("kerchief", "", "straw_hat", "kerchief", "hood")
    extras = Deck("apron", "pouch", "", "apron", "pouch")
    for i in range(20):
        female = i % 2 == 1
        d, top, head, extra = base("peasant", female), earthy.draw(), (heads_f if female else heads).draw(), extras.draw()
        d.update({"top": top, "trim": dark(top), "pattern_c": rnd.choice([linen.draw(), earthy.draw()]), "belt": rnd.choice(["#8B7652", "#4A3522", "#5A4028"]),
                  "apron": rnd.choice([linen.draw(), "#6B4A2E"]), "pouch": rnd.choice(["#7A5634", "#4E3E2E"]),
                  "hat": rnd.choice(["#D8BE6A", "#B89A52", "#E2D08E"]), "hat_band": wool.draw(), "hood": earthy.draw()})
        acc = ["belt"] + [a for a in (head, extra) if a]
        if female:
            d.update({"top_style": "bodice", "top2": linen.draw(), "skirt": earthy.draw(), "kerchief": rnd.choice([linen.draw(), wool.draw()])})
            acc += hair_acc(d, head != "")
        else:
            d["top_style"] = "tunic"
            if i % 4 == 0:
                d["sleeve"] = linen.draw()
            if d["hair_style"] == "long":
                acc.append("long_hair")
        add("peasant", "female" if female else "male", d, acc)

    heads = Deck("beret", "", "cape", "hood", "beret", "cape")
    heads_f = Deck("shawl", "necklace", "beret", "shawl", "kerchief", "necklace")
    for i in range(20):
        female = i % 2 == 1
        d, top, head = base("middle", female), wool.draw(), (heads_f if female else heads).draw()
        d.update({"top": top, "trim": rnd.choice([golds.draw(), dark(top, 0.6)]), "pattern_c": wool.draw(), "belt": "#3A2618",
                  "pouch": "#6E4A2C", "cape": wool.draw(), "cape_trim": golds.draw(), "hood": wool.draw(),
                  "beret": rnd.choice(["#1E1E28", "#4A1E1E", "#1E3A2A", "#5A4A1E"]), "feather": rnd.choice(["#E8E8F0", "#C23A3A", "#3A8AC2"]),
                  "metal": golds.draw(), "gem": gems.draw()})
        acc = ["belt"] + ([head] if head else []) + (["pouch"] if i % 3 else [])
        if female:
            d.update({"top_style": "bodice", "top2": linen.draw(), "skirt": rnd.choice([dark(top, 0.85), wool.draw()]), "shawl": wool.draw(),
                      "kerchief": wool.draw()})
            acc += hair_acc(d, head in ("beret", "kerchief"))
        else:
            d["top_style"] = "doublet" if i % 6 else "tunic"
            if i % 4 == 0:
                d["sleeve"] = linen.draw()
            if i % 10 == 0:
                d["apron"] = rnd.choice(["#6B4A2E", "#4A4038"])  # craftsman
                acc.append("apron")
            if d["hair_style"] == "long":
                acc.append("long_hair")
        add("middle", "female" if female else "male", d, acc)

    heads = Deck("beret", "chain", "beret+chain", "", "chain")
    heads_f = Deck("circlet", "circlet+necklace", "necklace", "shawl", "circlet+shawl", "beret+necklace")
    for i in range(20):
        female = i % 2 == 1
        d, top, gold, head = base("upper", female), rich.draw(), golds.draw(), (heads_f if female else heads).draw()
        d.update({"top": top, "trim": gold, "pattern_c": rnd.choice([gold, rich.draw()]), "top2": linen.draw(), "belt": "#2A1A12",
                  "cape": rnd.choice([dark(top, 0.6), rich.draw()]), "cape_trim": gold, "fur": rnd.choice(["#E6E0D6", "#6A4A2E", "#4A4A52", "#B89A72"]),
                  "metal": gold, "gem": gems.draw(), "beret": rnd.choice(["#1E1E28", "#3A0E1A", "#1E2E4A"]),
                  "feather": rnd.choice(["#E8E8F0", "#C23A3A", "#E0B54A"])})
        acc = [a for a in head.split("+") if a]
        if female:
            d.update({"top_style": "gown", "skirt": rnd.choice([top, top, rich.draw()]), "shawl": d["cape"]})
            acc += hair_acc(d, "beret" in head)
        else:
            d["top_style"] = "coat"
            acc.append("belt")
            if i % 5:
                acc.append("cape")
            if d["hair_style"] == "long":
                acc.append("long_hair")
        add("upper", "noble_female" if female else "noble_male", d, acc)

    robes = Deck("#6E5A44", "#5A4E40", "#4E4438", "#7A6A58", "#8A7A62", "#3E3A36", "#5E4A4A", "#4A5248", "#9A8E7A", "#5A3E2E")
    habits = Deck("#3A3E48", "#2E2A28", "#4A4440", "#E4E0D8", "#4E3A34", "#2E3E3A", "#5A5A64", "#C8BEA8", "#3A2E42", "#26303E")
    veils = Deck("#1E2026", "#2A2A3A", "#3A2E2A", "#E2DED4", "#4A4440", "#22342E")
    cuts = Deck("tonsure", "tonsure", "bald", "buzz")
    for k in (2, 3):
        for deity in DEITIES:
            d, top = base("monk", False), robes.draw()
            d.update({"id": f"monk_{deity}_{k}", "group": "monk", "model": "monk", "deity": deity, "hair_style": cuts.draw(),
                      "top_style": "robe", "top": top, "trim": dark(top), "legs": "#5E4C3A", "hood": dark(top, 0.85),
                      "accessories": [rnd.choice(["cowl", "cowl", "hood"])] +
                                     (["beard"] if d["beard"] in ("full", "short", "trim", "goatee") else [])})
            out.append(d)
            d, top = base("nun", True), habits.draw()
            d.update({"id": f"nun_{deity}_{k}", "group": "nun", "model": "nun", "deity": deity, "hair_style": "none", "top_style": "robe",
                      "top": top, "trim": dark(top), "legs": "#2E3038", "veil": veils.draw(), "coif": rnd.choice(["#ECEAE4", "#DCD2BE"]),
                      "accessories": []})
            out.append(d)

    cloth = {"warrior": Deck("#8A8C94", "#6E7078", "#9A9CA4", "#5A5E6A", "#A08A5A"), "archer": Deck("#3E5A2E", "#4E6A3A", "#5A4A2E", "#6A6A3A", "#2E4A3E"),
             "mage": Deck("#2E2E7A", "#5A1E6A", "#1E4A6A", "#6A1E2E", "#D8D0C0"), "mercenary": Deck("#5A3A22", "#3A2A1E", "#4A3A2A", "#3A3A42", "#6A2A22")}
    accents = Deck("#7A1E1E", "#1E3A7A", "#C9A54A", "#2E6A4A", "#8A8C94", "#B0602E")
    marks_a = Deck("scar", "", "eyepatch", "freckles", "scar", "wrinkles", "")
    for i in range(20):
        role, female = ("warrior", "archer", "mage", "mercenary")[i % 4], (i // 4 + i) % 2 == 1
        d, top, trim = base("adventurer", female), cloth[role].draw(), golds.draw() if i % 4 == 2 else accents.draw()
        d.update({"top": top, "trim": trim, "pattern_c": accents.draw(), "belt": "#3A2618", "pouch": "#6E4A2C", "cape": rnd.choice([dark(top, 0.6), wool.draw()]),
                  "cape_trim": trim, "hood": rnd.choice([dark(top, 0.8), earthy.draw()]), "metal": "#B8BAC2", "mark": marks_a.draw()})
        acc = ["belt", "pouch"]
        hooded = role == "archer" or (role in ("mage", "mercenary") and i % 3 == 0)
        if hooded:
            acc.append("hood")
        if role != "archer" or i % 8 == 1:
            acc.append("cape" if not female else "shawl")
        if female:
            d.update({"top_style": "bodice", "top2": "#B8BAC2" if role == "warrior" else linen.draw(), "skirt": dark(top, 0.8), "shawl": d["cape"]})
            acc += hair_acc(d, hooded)
        else:
            d["top_style"] = "tunic" if role == "mage" else "doublet"
            if role == "warrior":
                d["sleeve"] = "#7A7C84"
            if d["hair_style"] == "long":
                acc.append("long_hair")
        add("adventurer", "female" if female else "male", d, acc)
    return out


DESIGNS += _pool_x3()


# ---------------------------------------------------------------- painters: (face, x, y, w, hh, D) -> colour
def folds(c, x, y, w, hh, a=0.035):
    return n(sh(c, 0.9) if x % 3 == 2 else c, a)


def pat(c, f, x, y, w, D):
    """Cloth colour with the design's pattern (only designs of the x3 pool have one)."""
    kind = D.get("pattern")
    if not kind:
        return c
    c2 = h(D["pattern_c"])
    if kind == "stripes":
        return mix(c, c2, 0.75) if x % 4 == 1 else c
    if kind == "plaid":
        a, b = x % 4 == 0, y % 4 == 1
        return mix(c, c2, 0.8) if a and b else mix(c, c2, 0.4) if a or b else c
    if kind == "parti":  # two halves of different colours
        half = x < w // 2 if f in ("front", "up") else x >= w // 2 if f == "back" else f == "right"
        return c2 if half else c
    if kind == "band":
        return c2 if y in (4, 5) else c
    if kind == "diamond":
        return mix(c, c2, 0.7) if (x + y) % 4 == 0 and (x - y) % 4 == 0 else c
    if kind == "studs":
        return mix(c, (200, 200, 205), 0.7) if x % 3 == 1 and y % 3 == 1 else c
    if kind == "patches":
        return c2 if (f == "front" and x >= w - 3 and 6 <= y <= 8) or (f in ("back", "left") and 1 <= x <= 2 and 3 <= y <= 5) else c
    return c


def cloth_faces(c, face, x, y, w, hh):
    if face == "down":
        return n(sh(c, 0.7))
    if face == "up":
        return n(sh(c, 1.05))
    return folds(c, x, y, w, hh)


def p_face(f, x, y, w, hh, D):
    skin = h(D["skin"])
    if f != "front":
        if f in ("right", "left") and 3 <= x <= 4 and 3 <= y <= 5:
            return n(sh(skin, 0.9), 0.02)  # ear
        return n(skin, 0.02)
    hair, eyes = h(D["hair"]), h(D["eyes"])
    female = D["model"] in ("female", "noble_female", "nun")
    mark = D.get("mark", "")
    if mark == "eyepatch" and ((y == 4 and x in (5, 6)) or (x, y) in ((7, 3), (4, 3), (3, 2), (2, 1))):
        return (28, 24, 24, 255)
    if mark == "scar" and x == 6 and 2 <= y <= 6 and y != 4:
        return mix(skin, (170, 70, 70), 0.55)
    if mark == "freckles" and (x, y) in ((1, 5), (2, 6), (5, 6), (6, 5), (2, 5), (5, 5)):
        return mix(skin, (130, 70, 40), 0.35)
    if mark == "wrinkles" and ((y == 2 and 2 <= x <= 5) or (y == 5 and x in (1, 6))):
        return sh(skin, 0.86)
    if D.get("beard") == "moustache" and y == 6 and 2 <= x <= 5:
        return sh(hair, 0.9)
    if y == 3 and x in (1, 2, 5, 6):
        return sh(hair, 0.7) if not female or x in (2, 5) else n(skin, 0.02)  # brows
    if y == 4:
        if x in (1, 6):
            return (240, 240, 236, 255)
        if x in (2, 5):
            return eyes
    if y == 5 and x in (3, 4):
        return sh(skin, 0.88)  # nose
    if y == 6 and x in (3, 4):
        return mix(sh(skin, 0.75), (170, 60, 60), 0.35 if female else 0.15)  # mouth
    if female and y == 5 and x in (1, 6):
        return mix(skin, (230, 120, 120), 0.25)  # blush
    return n(skin, 0.02)


def hair_px(D, x, y):
    c = h(D["hair"])
    return n(sh(c, 0.82) if (x * 7 + y * 3) % 5 == 0 else c, 0.05)


def p_hair(f, x, y, w, hh, D):
    style = D["hair_style"]
    if style == "none":
        return CLEAR
    if f == "down":
        return CLEAR
    if f == "up":
        if style == "tonsure" and 2 <= x <= 5 and 2 <= y <= 5 or style == "bald":
            return CLEAR
        return hair_px(D, x, y)
    if style == "buzz":  # very short: the skin shows through
        edge = 1 if f == "front" else 5 if f == "back" else 3
        return mix(h(D["skin"]), hair_px(D, x, y), 0.7) if y < edge else CLEAR
    if style == "tonsure":  # a ring of hair around the head
        return hair_px(D, x, y) if 1 <= y <= 3 or (f == "back" and y <= 5) else CLEAR
    if style == "bald":  # only the sides and the back
        return hair_px(D, x, y) if f != "front" and 3 <= y <= 5 and (f == "back" or (x <= 4 if f == "right" else x >= 3)) else CLEAR
    if style == "curly":  # full and uneven, down to the neck
        if f == "front":
            return hair_px(D, x, y) if y <= 1 or (y == 2 and x % 3 == 0) or (x in (0, 7) and y <= 5) else CLEAR
        edge = 3 if f != "back" and (x >= 6 if f == "right" else x <= 1) else 6 + x % 2
        return n(sh(h(D["hair"]), 0.78 if (x + y * 2) % 4 == 0 else 1.1 if (x * 3 + y) % 5 == 0 else 1), 0.05) if y <= edge else CLEAR
    if style == "fringe" and f == "front" and y <= 2 and (y < 2 or x not in (2, 5)):
        return hair_px(D, x, y)
    long_ = style in ("long", "fringe")
    if f == "front":
        if y == 0 or (y == 1 and x not in (3, 4)):
            return hair_px(D, x, y)
        if x in (0, 7) and y <= (7 if long_ else 2):
            return hair_px(D, x, y)
        return CLEAR
    if f == "back":
        return hair_px(D, x, y) if y <= (7 if long_ or style == "up" else 6) else CLEAR
    # sides: "right" face has the back of the head at low x, "left" at high x
    back = x <= 3 if f == "right" else x >= 4
    front_edge = x == 7 if f == "right" else x == 0
    if y <= 2:
        return hair_px(D, x, y)
    if long_:
        return CLEAR if front_edge is False and False else (CLEAR if (not back and 3 <= y <= 6 and not front_edge) else hair_px(D, x, y))
    return hair_px(D, x, y) if back and y <= 6 else CLEAR


def p_hair_solid(f, x, y, w, hh, D):
    return hair_px(D, x, y)


def p_beard(f, x, y, w, hh, D):
    style = D.get("beard", "none")
    if f in ("up", "down", "back"):
        return CLEAR
    c = lambda: hair_px(D, x, y)
    if f == "front":
        if style == "full":
            if y == 0:
                return c() if 1 <= x <= w - 2 and x not in (w // 2 - 1, w // 2) else CLEAR
            if y == 1:
                return CLEAR if w // 2 - 2 <= x <= w // 2 + 1 or x in (0, w - 1) else c()
            return c() if 0 < x < w - 1 or y < hh - 1 else CLEAR
        if style == "trim":
            if y == 0:
                return c() if 2 <= x <= w - 3 and x not in (w // 2 - 1, w // 2) else CLEAR
            if y == 1:
                return CLEAR if w // 2 - 2 <= x <= w // 2 + 1 or x < 2 or x > w - 3 else c()
            return c() if y <= 3 and 2 <= x <= w - 3 and not (y == 3 and x in (2, w - 3)) else CLEAR
        if style == "short":
            if y == 0:
                return c() if 1 <= x <= w - 2 and x not in (w // 2 - 1, w // 2) else CLEAR
            if y == 1:
                return CLEAR if w // 2 - 2 <= x <= w // 2 + 1 else c()
            return c() if y <= 2 else CLEAR
        if style == "goatee":
            return c() if 2 <= y <= 3 and abs(x - w // 2) <= 1 else CLEAR
        return CLEAR
    if style == "goatee":
        return CLEAR
    # sides: sideburns joining the beard, only near the face
    near_front = x >= w - 2 if f == "right" else x <= 1
    if style == "full":
        return c() if (near_front or y >= 2) and y <= hh - 2 else CLEAR
    return c() if near_front and y <= 2 else CLEAR


def p_torso(f, x, y, w, hh, D):
    top, trim, style = h(D["top"]), h(D["trim"]), D["top_style"]
    skin = h(D["skin"])
    if f in ("up", "down"):
        return n(sh(top, 1.05 if f == "up" else 0.7))
    mid = w // 2
    if style == "tunic":
        if f == "front" and y <= 1 and mid - 1 <= x <= mid:
            return n(skin, 0.02)  # neckline
        if f == "front" and 2 <= y <= 4 and x in (mid - 1, mid):
            return n(sh(trim, 0.9)) if (y + x) % 2 else n(top)  # lacing
        if y == 0:
            return n(trim)
        return folds(pat(top, f, x, y, w, D), x, y, w, hh)
    if style == "doublet":
        if y == 0:
            return n(trim if f == "front" else sh(top, 0.85))
        if f == "front" and x in (mid - 1, mid):
            if x == mid and y % 2 == 1 and y < hh - 1:
                return n(trim, 0.03)  # brass buttons
            return n(sh(top, 0.82))
        if y >= hh - 1:
            return n(sh(top, 0.8))
        return folds(pat(top, f, x, y, w, D), x, y, w, hh)
    if style in ("bodice", "gown"):
        chem = h(D.get("top2", "#E9E2D2"))
        if f == "front":
            if y <= 1 and 1 <= x <= w - 2:
                return n(chem, 0.02) if y == 1 or 2 <= x <= w - 3 else n(trim)  # square neckline
            if y == 2:
                return n(trim)
            if style == "bodice" and 3 <= y <= 9 and x in (mid - 1, mid):
                return n(chem) if (y + x) % 2 else n(sh(top, 0.6))  # laced front
            if style == "gown" and x in (mid - 1, mid) and y >= 3:
                return n(trim, 0.03) if y % 2 else n(sh(trim, 0.85))  # embroidered strip
        if f in ("right", "left", "back") and y == 0:
            return n(chem, 0.02)
        return folds(pat(top, f, x, y, w, D), x, y, w, hh)
    if style == "coat":
        if y == 0 or (f == "front" and x in (mid - 1, mid)):
            return n(trim, 0.03) if not (f == "front" and y > 0 and y % 2 == 0) else n(sh(trim, 0.8))
        if f == "front" and y in (1, 2) and x in (mid - 2, mid + 1):
            return n(h(D.get("top2", "#E9E2D2")))  # shirt collar
        return folds(pat(top, f, x, y, w, D), x, y, w, hh)
    # robe
    if f == "front" and y == 0 and mid - 1 <= x <= mid:
        return n(skin, 0.02)
    return folds(pat(top, f, x, y, w, D), x, y, w, hh)


def p_hem(f, x, y, w, hh, D):
    top, trim = h(D["top"]), h(D["trim"])
    if f == "up":
        return n(top)
    if f == "down":
        return CLEAR
    if y == hh - 1:
        return n(trim)
    if f == "front" and D["top_style"] == "tunic" and x == w // 2 and y >= hh - 3:
        return n(sh(top, 0.55))  # slit
    return folds(pat(top, f, x, y, w, D), x, y, w, hh)


def p_skirt(f, x, y, w, hh, D):
    c, trim = h(D.get("skirt", D["top"])), h(D["trim"])
    if f == "up":
        return n(c)
    if f == "down":
        return n(sh(c, 0.5))
    if D["top_style"] == "gown" and f == "front" and x in (w // 2 - 1, w // 2):
        return n(trim, 0.03) if y % 2 else n(sh(trim, 0.85))
    if y >= hh - 1:
        return n(sh(c, 0.75))
    c = pat(c, f, x, y, w, D)
    return n(sh(c, 0.88) if x % 3 == 1 else c, 0.035)


def p_flare(f, x, y, w, hh, D):
    c, trim = h(D.get("skirt", D["top"])), h(D["trim"])
    if f == "up":
        return CLEAR
    if f == "down":
        return n(sh(c, 0.5))
    if y == hh - 1:
        return n(trim if D["top_style"] == "gown" else sh(c, 0.7))
    if D["top_style"] == "gown":
        if y == hh - 3:
            return n(trim, 0.03)
        if f == "front" and x in (w // 2 - 1, w // 2):
            return n(trim, 0.03) if y % 2 else n(sh(trim, 0.85))
    c = pat(c, f, x, y, w, D)
    return n(sh(c, 0.86) if x % 3 == 1 else c, 0.035)


def p_arm(f, x, y, w, hh, D):
    skin = h(D["skin"])
    sleeve = h(D.get("sleeve", D.get("top2") if D["top_style"] in ("bodice",) else D["top"]))
    if D["top_style"] == "robe":
        sleeve = h(D["top"])
    hands = 3
    if f == "down":
        return n(skin, 0.02)
    if y >= hh - hands:
        return n(sh(skin, 0.95), 0.02)
    if y == hh - hands - 1 and D["top_style"] in ("doublet", "coat", "gown"):
        return n(h(D["trim"]))
    if f == "up":
        return n(sleeve)
    return folds(sleeve, x, y, w, hh)


def p_puff(f, x, y, w, hh, D):
    top, trim = h(D["top"]), h(D["trim"])
    if f == "down":
        return n(sh(top, 0.6))
    if f != "up" and x % 2 == 0:
        return n(trim, 0.03)  # slashed sleeves
    return n(top)


def p_bell(f, x, y, w, hh, D):
    c, trim = h(D["top"]), h(D["trim"])
    if f == "up":
        return CLEAR
    if f == "down":
        return n(sh(c, 0.45))
    if y >= hh - 1:
        return n(trim)
    return folds(c, x, y, w, hh)


def p_wide_sleeve(f, x, y, w, hh, D):
    c = h(D["top"])
    if f == "up":
        return CLEAR
    if f == "down":
        return CLEAR if 0 < x < w - 1 and 0 < y < hh - 1 else n(sh(c, 0.6))
    if y >= hh - 1:
        return n(h(D["trim"]))
    return folds(c, x, y, w, hh)


def p_leg(f, x, y, w, hh, D):
    legs, boots = h(D["legs"]), h(D["boots"])
    if D["model"] in ("monk", "nun"):  # sandals
        if y >= hh - 1 or f == "down":
            return n(sh(boots, 0.8))
        if y >= hh - 3:
            skin = h(D["skin"])
            return n(boots) if (x + y) % 3 == 0 else n(skin, 0.02)
        return n(sh(h(D["top"]), 0.8))
    boot_rows = 6 if D["model"] == "noble_male" else 4
    if f == "down":
        return n(sh(boots, 0.6))
    if y >= hh - boot_rows:
        if y == hh - 1:
            return n(sh(boots, 0.7))
        if y == hh - boot_rows:
            return n(sh(boots, 1.15))  # boot cuff
        return n(boots, 0.05)
    if f == "up":
        return n(legs)
    return n(sh(legs, 0.9) if x == 0 else legs, 0.04)


def p_belt(f, x, y, w, hh, D):
    c = h(D["belt"])
    if f in ("up", "down"):
        return CLEAR
    if f == "front" and x in (w // 2 - 1, w // 2):
        return n(h(D.get("metal", "#B8A070")), 0.03)  # buckle
    return n(sh(c, 0.85) if y == hh - 1 else c, 0.05)


def p_pouch(f, x, y, w, hh, D):
    c = h(D.get("pouch", "#7A5634"))
    if y == 0 and f != "up":
        return n(sh(c, 0.75))  # flap edge
    if f == "front" and y == 1 and x == w // 2:
        return n(h("#B8A070"))  # toggle
    return n(c, 0.06)


def p_apron(f, x, y, w, hh, D):
    c = h(D.get("apron", "#E2D8C0"))
    if f in ("up", "down", "right", "left"):
        return n(sh(c, 0.85))
    if f == "back":
        return n(sh(c, 0.8))
    if rng.random() < 0.05:
        return n(sh(c, 0.82))  # stains
    return n(sh(c, 0.92) if x % 3 == 0 else c, 0.03)


def p_mantle(f, x, y, w, hh, D, key="cape"):
    c = h(D.get(key, "#555555"))
    trim = h(D.get("cape_trim", D.get("trim")))
    if f == "down":
        return CLEAR if 0 < x < w - 1 and 0 < y < hh - 1 else n(sh(c, 0.6))
    if f == "up":
        return n(sh(c, 1.05))
    if y == hh - 1 and key == "cape":
        return n(trim)
    return folds(c, x, y, w, hh)


def p_cape(f, x, y, w, hh, D):
    c = h(D.get("cape", "#555555"))
    trim = h(D.get("cape_trim", D.get("trim")))
    if f in ("up",):
        return n(sh(c, 0.9))
    if f == "down":
        return n(trim)
    if y >= hh - 1 or (f == "back" and x in (0, w - 1)):
        return n(trim)
    return n(sh(c, 0.85) if x % 3 == 1 else c, 0.035)


def p_shawl(f, x, y, w, hh, D):
    c = h(D.get("shawl", "#555555"))
    if f == "down":
        return CLEAR if 0 < x < w - 1 and 0 < y < hh - 1 else n(sh(c, 0.6))
    if y == hh - 1 and f != "up":
        return n(sh(c, 0.7)) if x % 2 else CLEAR  # fringe
    if f != "up" and (x + y) % 4 == 0:
        return n(sh(c, 1.18))  # woven pattern
    return n(c, 0.04)


def p_fur(f, x, y, w, hh, D):
    c = h(D.get("fur", "#E6E0D6"))
    if f == "down":
        return CLEAR if 0 < x < w - 1 and 0 < y < hh - 1 else n(sh(c, 0.7))
    if (x * 5 + y * 3) % 7 == 0:
        return (30, 28, 30, 255)  # ermine tails
    return n(c, 0.07)


def p_hood(f, x, y, w, hh, D):
    c = h(D.get("hood", D["top"]))
    if f == "front":
        return n(sh(c, 0.85)) if y == 0 or x in (0, w - 1) else CLEAR
    if f == "down":
        return CLEAR
    return folds(c, x, y, w, hh)


def p_cowl(f, x, y, w, hh, D):
    c = sh(h(D["top"]), 0.92)
    if f == "down":
        return CLEAR if 0 < x < w - 1 and 0 < y < hh - 1 else n(sh(c, 0.6))
    if f == "front" and y == 0 and w // 2 - 2 <= x <= w // 2 + 1:
        return n(sh(c, 0.7))
    return folds(c, x, y, w, hh)


def p_straw(f, x, y, w, hh, D):
    c = h(D.get("hat", "#D8BE6A"))
    if (x + y) % 2 == 0:
        return n(sh(c, 0.88), 0.03)
    return n(c, 0.05)


def p_crown(f, x, y, w, hh, D):
    if f == "down":
        return CLEAR
    if f != "up" and y == hh - 1:
        return n(h(D.get("hat_band", "#7A3B2A")))
    return p_straw(f, x, y, w, hh, D)


def p_kerchief(f, x, y, w, hh, D):
    c = h(D.get("kerchief", "#D8CDB2"))
    if f == "down":
        return CLEAR
    if f == "front":
        return n(c) if y <= 1 else CLEAR
    if f in ("right", "left"):
        back = x <= 3 if f == "right" else x >= 4
        return n(c) if y <= 1 or (back and y <= 5) else CLEAR
    if f == "back":
        return n(sh(c, 0.92) if y % 2 else c) if y <= 6 else CLEAR
    return n(c)


def p_knot(f, x, y, w, hh, D):
    return n(sh(h(D.get("kerchief", "#D8CDB2")), 0.9))


def p_beret(f, x, y, w, hh, D):
    c = h(D.get("beret", "#1E1E28"))
    if f == "down":
        return n(sh(c, 0.6))
    return n(sh(c, 1.2) if f == "up" and (x + y) % 5 == 0 else c, 0.04)


def p_feather(f, x, y, w, hh, D):
    c = h(D.get("feather", "#E8E8F0"))
    return n(sh(c, 0.85) if y % 2 else c, 0.03)


def p_metal(f, x, y, w, hh, D):
    c = h(D.get("metal", "#D6B24E"))
    return n(sh(c, 1.15) if (x + y) % 3 == 0 else c, 0.04)


def p_chain(f, x, y, w, hh, D):
    c = h(D.get("metal", "#D6B24E"))
    return n(sh(c, 0.7) if x % 2 else sh(c, 1.1), 0.03)


def p_gem(f, x, y, w, hh, D):
    c = h(D.get("gem", "#C23A5A"))
    return sh(c, 1.3) if x == 0 and y == 0 else n(c, 0.03)


def p_circlet(f, x, y, w, hh, D):
    if f in ("up", "down"):
        return CLEAR
    if f == "front" and x in (3, 4):
        return h(D.get("gem", "#C23A5A"))
    return p_metal(f, x, y, w, hh, D)


def p_coif(f, x, y, w, hh, D):
    c = h(D.get("coif", "#ECEAE4"))
    if f == "down":
        return CLEAR
    if f == "front":
        return CLEAR if 1 <= x <= w - 2 and y >= 2 else n(c, 0.02)
    return n(sh(c, 0.95) if y % 3 == 2 else c, 0.02)


def p_veil(f, x, y, w, hh, D):
    c = h(D.get("veil", "#1E2026"))
    if f == "down":
        return CLEAR
    if f == "front":
        return n(c) if y == 0 or (x in (0, w - 1) and y <= 6) else CLEAR
    return n(sh(c, 1.25) if x % 3 == 0 else c, 0.04)


def p_veil_back(f, x, y, w, hh, D):
    c = h(D.get("veil", "#1E2026"))
    if f == "up":
        return n(c)
    return n(sh(c, 1.25) if x % 3 == 0 else c, 0.04)


def p_guimpe(f, x, y, w, hh, D):
    c = h(D.get("coif", "#ECEAE4"))
    if f == "down":
        return CLEAR if 0 < x < w - 1 and 0 < y < hh - 1 else n(sh(c, 0.8))
    return n(sh(c, 0.94) if y == hh - 1 else c, 0.02)


def p_cord(f, x, y, w, hh, D):
    d = DEITIES[D["deity"]]
    c = h(d["main"])
    if f in ("up", "down") and w > 2:
        return CLEAR
    return n(sh(c, 0.7) if (x + y) % 2 else c, 0.03)  # twisted rope


def p_scapular(f, x, y, w, hh, D):
    d = DEITIES[D["deity"]]
    c, dark, light = h(d["main"]), h(d["dark"]), h(d["light"])
    if f in ("up", "down", "right", "left"):
        return n(dark)
    if y == hh - 1 or x in (0, w - 1):
        return n(light) if f == "front" else n(dark)
    if f == "front":
        glyph = GLYPHS[d["symbol"]]
        gx, gy = x - (w - 5) // 2, y - 3
        if 0 <= gx < 5 and 0 <= gy < 5 and glyph[gy][gx] == "#":
            return light
    return n(c, 0.035)


def p_cord_end(f, x, y, w, hh, D):
    d = DEITIES[D["deity"]]
    if y >= hh - 1:
        return n(h(d["light"]))  # tassel
    return p_cord(f, x, y, w, hh, D)


PAINT = {k[2:]: v for k, v in globals().items() if k.startswith("p_")}


# ---------------------------------------------------------------- geometry
def C(o, s, part, inf=0.0):
    return {"o": o, "s": s, "part": part, "inf": inf}


def B(name, parent, pivot, cubes, accessory=False):
    return {"name": name, "parent": parent, "pivot": pivot, "cubes": cubes, "acc": accessory}


def head_common():
    return [
        B("head", "body", [0, 24, 0], [C([-4, 24, -4], [8, 8, 8], "face")]),
        B("hair", "head", [0, 24, 0], [C([-4, 24, -4], [8, 8, 8], "hair", 0.5)]),
        B("beard", "head", [0, 24, 0], [C([-4.25, 22.5, -4.6], [8.5, 4.5, 4.5], "beard")], True),
    ]


def arms(slim, extra=None):
    w = 3 if slim else 4
    bones = [
        B("right_arm", "body", [-5, 22, 0], [C([-4 - w, 12, -2], [w, 12, 4], "arm")]),
        B("left_arm", "body", [5, 22, 0], [C([4, 12, -2], [w, 12, 4], "arm")]),
    ]
    if extra:
        for b, cubes in zip(bones, extra(w)):
            b["cubes"] += cubes
    return bones


def legs():
    return [
        B("right_leg", "root", [-2, 12, 0], [C([-4, 0, -2], [4, 12, 4], "leg")]),
        B("left_leg", "root", [2, 12, 0], [C([0, 0, -2], [4, 12, 4], "leg")]),
    ]


def hats():
    return [
        B("straw_hat", "head", [0, 24, 0], [C([-7, 31, -7], [14, 1, 14], "straw"),
                                           C([-4.5, 31.5, -4.5], [9, 3.5, 9], "crown")], True),
        B("hood", "head", [0, 24, 0], [C([-4, 24, -4], [8, 8, 8], "hood", 0.75),
                                      C([-3.5, 21.5, 3.6], [7, 3, 1], "hood")], True),
        B("beret", "head", [0, 24, 0], [C([-4.75, 31.3, -5], [9.5, 1.5, 9.5], "beret"),
                                       C([2.8, 32, 0.5], [0.6, 5, 1], "feather")], True),
    ]


def model_male(noble=False):
    bones = [B("root", None, [0, 0, 0], []),
             B("body", "root", [0, 24, 0], [C([-4, 12, -2], [8, 12, 4], "torso")])]
    if noble:
        bones.append(B("skirt", "body", [0, 12, 0], [C([-4.6, 3, -2.6], [9.2, 9, 5.2], "hem")]))
    else:
        bones.append(B("skirt", "body", [0, 12, 0], [C([-4.25, 6, -2.25], [8.5, 6, 4.5], "hem")]))
    bones += head_common() + hats()
    bones.append(B("long_hair", "head", [0, 24, 0], [C([-4, 18, 2.6], [8, 6, 1.5], "hair_solid")], True))
    bones += [
        B("belt", "body", [0, 24, 0], [C([-4, 10.5, -2], [8, 1.5, 4], "belt", 0.35)], True),
        B("pouch", "body", [0, 24, 0], [C([2.6, 7.5, -3], [2.4, 3, 1.6], "pouch")], True),
        B("apron", "body", [0, 24, 0], [C([-3.5, 3, -3.0], [7, 9, 0.5], "apron")], True),
        B("chain", "body", [0, 24, 0], [C([-3, 19.5, -2.55], [6, 0.8, 0.5], "chain"),
                                       C([-1, 17.5, -2.6], [2, 2, 0.6], "metal")], True),
    ]
    if noble:
        bones.append(B("cape", "body", [0, 24, 0], [C([-5, 21, -2.9], [10, 3, 5.8], "fur"),
                                                    C([-5, 1.5, 2.3], [10, 22, 1], "cape")], True))
    else:
        bones.append(B("cape", "body", [0, 24, 0], [C([-4.75, 21, -2.6], [9.5, 3, 5.2], "mantle"),
                                                    C([-4.5, 7, 2.4], [9, 15, 0.8], "cape")], True))
    extra = None
    if noble:
        extra = lambda w: ([C([-8.3, 17, -2.3], [4.6, 5, 4.6], "puff")], [C([3.7, 17, -2.3], [4.6, 5, 4.6], "puff")])
    bones += arms(False, extra) + legs()
    return bones


def model_female(noble=False):
    bones = [B("root", None, [0, 0, 0], []),
             B("body", "root", [0, 24, 0], [C([-4, 12, -2], [8, 12, 4], "torso")])]
    if noble:
        bones.append(B("skirt", "body", [0, 12, 0], [C([-5, 0.5, -3], [10, 11.5, 6], "skirt"),
                                                     C([-5.6, 0, -3.6], [11.2, 5, 7.2], "flare")]))
    else:
        bones.append(B("skirt", "body", [0, 12, 0], [C([-4.5, 0.5, -2.5], [9, 11.5, 5], "skirt"),
                                                     C([-4.9, 0, -2.9], [9.8, 4, 5.8], "flare")]))
    bones += head_common() + hats()
    bones += [
        B("long_hair", "head", [0, 24, 0], [C([-4, 16, 2.6], [8, 8, 1.6], "hair_solid")], True),
        B("bun", "head", [0, 24, 0], [C([-2, 30.5, 0.5], [4, 3, 4], "hair_solid")], True),
        B("braid", "head", [0, 24, 0], [C([3.4, 15, -1.6], [1.5, 10, 1.5], "hair_solid")], True),
        B("kerchief", "head", [0, 24, 0], [C([-4, 24, -4], [8, 8, 8], "kerchief", 0.6),
                                          C([-1, 24.5, 4.4], [2, 2, 1], "knot")], True),
        B("circlet", "head", [0, 24, 0], [C([-4, 28.5, -4], [8, 1, 8], "circlet", 0.55)], True),
        B("belt", "body", [0, 24, 0], [C([-4, 11.5, -2], [8, 1, 4], "belt", 0.3)], True),
        B("pouch", "body", [0, 24, 0], [C([3.2, 8, -3.4], [2.4, 3, 1.6], "pouch")], True),
        B("apron", "body", [0, 24, 0], [C([-3.5, 1.5, -3.4], [7, 10.5, 0.5], "apron"),
                                       C([-2.5, 15, -2.5], [5, 6, 0.4], "apron")], True),
        B("necklace", "body", [0, 24, 0], [C([-2.5, 21.6, -2.4], [5, 0.6, 0.4], "chain"),
                                          C([-0.5, 20.4, -2.6], [1, 1.2, 0.6], "gem")], True),
        B("shawl", "body", [0, 24, 0], [C([-4.75, 19, -2.6], [9.5, 5, 5.2], "shawl")], True),
    ]
    extra = None
    if noble:
        extra = lambda w: ([C([-7.6, 11.5, -2.6], [4.2, 5, 5.2], "bell")], [C([3.4, 11.5, -2.6], [4.2, 5, 5.2], "bell")])
    bones += arms(True, extra) + legs()
    return bones


def model_clergy(female):
    w = 3 if female else 4
    bones = [B("root", None, [0, 0, 0], []),
             B("body", "root", [0, 24, 0], [C([-4, 12, -2], [8, 12, 4], "torso"),
                                            C([-4, 11.2, -2], [8, 1, 4], "cord", 0.35),
                                            C([1.5, 4.5, -2.9], [1, 7, 1], "cord_end"),
                                            C([-2.5, 3, -2.75], [5, 18, 0.4], "scapular"),
                                            C([-2.5, 3, 2.35], [5, 18, 0.4], "scapular")]),
             B("skirt", "body", [0, 12, 0], [C([-4.5, 0, -2.5], [9, 12, 5], "skirt")])]
    bones += [
        B("head", "body", [0, 24, 0], [C([-4, 24, -4], [8, 8, 8], "face")]),
        B("hair", "head", [0, 24, 0], [C([-4, 24, -4], [8, 8, 8], "hair", 0.5)]),
    ]
    if female:
        bones += [
            B("coif", "head", [0, 24, 0], [C([-4, 24, -4], [8, 8, 8], "coif", 0.45)]),
            B("veil", "head", [0, 24, 0], [C([-4, 24, -4], [8, 8, 8], "veil", 0.85),
                                          C([-4.5, 15, 4.3], [9, 10, 0.6], "veil_back")]),
            B("guimpe", "body", [0, 24, 0], [C([-4.4, 20.5, -2.45], [8.8, 3.5, 4.9], "guimpe")]),
        ]
    else:
        bones += [
            B("beard", "head", [0, 24, 0], [C([-4.25, 22.5, -4.6], [8.5, 4.5, 4.5], "beard")], True),
            B("hood", "head", [0, 24, 0], [C([-4, 24, -4], [8, 8, 8], "hood", 0.75),
                                          C([-3.5, 21.5, 3.6], [7, 3, 1], "hood")], True),
            B("cowl", "body", [0, 24, 0], [C([-4.75, 20, -2.75], [9.5, 4, 5.5], "cowl")], True),
        ]
    sl = 4.2 if female else 5
    extra = lambda w: ([C([-4 - w - (sl - w) / 2, 14, -2.5], [sl, 6, 5], "wide_sleeve")],
                       [C([4 - (sl - w) / 2, 14, -2.5], [sl, 6, 5], "wide_sleeve")])
    bones += arms(female, extra) + legs()
    return bones


def with_item_bones(bones):
    """Empty bones where the renderer draws the held item and the order bubble (tavern)."""
    arm = next(b for b in bones if b["name"] == "right_arm")
    x = arm["cubes"][0]["o"][0] + arm["cubes"][0]["s"][0] / 2
    bones.append(B("held_item", "right_arm", [x, 13, 0], []))
    bones.append(B("bubble", "root", [0, 37, 0], []))
    return bones


MODELS = {
    "male": model_male(False),
    "female": model_female(False),
    "noble_male": model_male(True),
    "noble_female": model_female(True),
    "monk": model_clergy(False),
    "nun": model_clergy(True),
}
MODELS = {k: with_item_bones(v) for k, v in MODELS.items()}


# ---------------------------------------------------------------- uv packing, painting, output
def dims(c):
    return tuple(max(1, math.ceil(v - 1e-6)) for v in c["s"])


def faces(u, v, w, hh, d):
    return {"up": (u + d, v, w, d), "down": (u + d + w, v, w, d), "right": (u, v + d, d, hh),
            "front": (u + d, v + d, w, hh), "left": (u + d + w, v + d, d, hh), "back": (u + 2 * d + w, v + d, w, hh)}


def pack(cubes):
    """Shelf packing; cubes sharing a part and size reuse the same rectangle (mirrored pairs look the same)."""
    x = y = row = 0
    shared = {}
    for c in sorted(cubes, key=lambda c: (-(dims(c)[2] + dims(c)[1]), -dims(c)[0])):
        key = (c["part"], dims(c))
        if key in shared:
            c["uv"] = shared[key]
            continue
        w, hh, d = dims(c)
        fw, fh = 2 * (d + w), d + hh
        if x + fw > SIZE:
            x, y, row = 0, y + row, 0
        if y + fh > SIZE:
            raise RuntimeError("texture too small")
        c["uv"] = [x, y]
        shared[key] = c["uv"]
        x, row = x + fw, max(row, fh)


def png(path, px, size):
    raw = b"".join(b"\x00" + b"".join(bytes(px[y * size + x]) for x in range(size)) for y in range(size))
    ch = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xFFFFFFFF)
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n" + ch(b"IHDR", struct.pack(">IIBBBBB", size, size, 8, 6, 0, 0, 0))
                + ch(b"IDAT", zlib.compress(raw, 9)) + ch(b"IEND", b""))


def write_geo(name, bones):
    out = []
    for b in bones:
        jb = {"name": b["name"]}
        if b["parent"]:
            jb["parent"] = b["parent"]
        jb["pivot"] = b["pivot"]
        if b["cubes"]:
            jb["cubes"] = []
            for c in b["cubes"]:
                jc = {"origin": c["o"], "size": c["s"], "uv": c["uv"]}
                if c["inf"]:
                    jc["inflate"] = c["inf"]
                jb["cubes"].append(jc)
        out.append(jb)
    geo = {"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": "geometry.npc_" + name, "texture_width": SIZE, "texture_height": SIZE,
                        "visible_bounds_width": 3, "visible_bounds_height": 4, "visible_bounds_offset": [0, 1.5, 0]},
        "bones": out}]}
    os.makedirs(GEO_DIR, exist_ok=True)
    with open(f"{GEO_DIR}/{name}.geo.json", "w", encoding="utf-8") as f:
        json.dump(geo, f, indent="\t")


DEFAULTS = {"belt": "#4A3522", "pouch": "#7A5634", "apron": "#E2D8C0", "hood": "#6C6A63", "cape": "#4A4A50",
            "skirt": None, "metal": "#C8A850", "gem": "#3B8FD0", "beard": "none", "deity": "atlas",
            "veil": "#1E2026", "coif": "#ECEAE4"}


def paint(bones, D):
    global rng
    D = {k: v for k, v in DEFAULTS.items() if v is not None} | D
    rng = random.Random(D["id"])
    tex = [CLEAR] * SIZE * SIZE
    done = set()
    for b in bones:
        for c in b["cubes"]:
            if tuple(c["uv"]) in done:
                continue
            done.add(tuple(c["uv"]))
            w, hh, d = dims(c)
            for face, (x0, y0, fw, fh) in faces(*c["uv"], w, hh, d).items():
                for x in range(fw):
                    for y in range(fh):
                        tex[(y0 + y) * SIZE + x0 + x] = PAINT[c["part"]](face, x, y, fw, fh, D)
    return tex


def kf(frames):
    return {f"{t:.2f}".rstrip("0").rstrip(".") if t % 1 else f"{t:.1f}": v for t, v in frames}


def write_animations():
    def cyc(length, amp, axis=0, phase=0.0, base=(0, 0, 0)):
        pts = []
        for i in range(5):
            t = length * i / 4
            a = amp * math.sin(2 * math.pi * (i / 4 + phase))
            v = list(base)
            v[axis] += round(a, 2)
            pts.append((round(t, 3), v))
        return {str(t): v for t, v in pts}

    walk_len, idle_len = 1.0, 3.0
    anims = {
        "idle": {"loop": True, "animation_length": idle_len, "bones": {
            "body": {"position": {"0.0": [0, 0, 0], "1.5": [0, 0.15, 0], "3.0": [0, 0, 0]}},
            "head": {"rotation": {"0.0": [0, 0, 0], "1.5": [2, 0, 0], "3.0": [0, 0, 0]}},
            "right_arm": {"rotation": {"0.0": [0, 0, 2], "1.5": [-2, 0, 3.5], "3.0": [0, 0, 2]}},
            "left_arm": {"rotation": {"0.0": [0, 0, -2], "1.5": [-2, 0, -3.5], "3.0": [0, 0, -2]}},
            "skirt": {"rotation": {"0.0": [0, 0, 0], "1.5": [1, 0, 0], "3.0": [0, 0, 0]}},
        }},
        "walk": {"loop": True, "animation_length": walk_len, "bones": {
            "right_leg": {"rotation": cyc(walk_len, 28, 0, 0.0)},
            "left_leg": {"rotation": cyc(walk_len, 28, 0, 0.5)},
            "right_arm": {"rotation": cyc(walk_len, 22, 0, 0.5)},
            "left_arm": {"rotation": cyc(walk_len, 22, 0, 0.0)},
            "skirt": {"rotation": cyc(walk_len, 3, 2, 0.25)},
            "body": {"rotation": cyc(walk_len, 2.5, 1, 0.0),
                     "position": {"0.0": [0, 0, 0], "0.25": [0, 0.35, 0], "0.5": [0, 0, 0],
                                  "0.75": [0, 0.35, 0], "1.0": [0, 0, 0]}},
            "head": {"rotation": cyc(walk_len, 2.5, 1, 0.5)},
        }},
        "wave": {"loop": False, "animation_length": 1.6, "bones": {
            "right_arm": {"rotation": {"0.0": [0, 0, 0], "0.25": [-150, 0, 12], "0.5": [-150, 0, -12],
                                       "0.75": [-150, 0, 12], "1.0": [-150, 0, -12], "1.25": [-150, 0, 8],
                                       "1.6": [0, 0, 0]}},
            "head": {"rotation": {"0.0": [0, 0, 0], "0.4": [-4, 0, 4], "1.2": [-4, 0, 4], "1.6": [0, 0, 0]}},
        }},
    }
    still = lambda bones: {"loop": True, "animation_length": 2.0, "bones": bones}
    anims["sleep"] = still({"head": {"rotation": [0, 0, 0]}})
    anims["sit"] = still({
        "root": {"position": [0, -8, 0]},
        "right_leg": {"rotation": [-85, 6, 0]}, "left_leg": {"rotation": [-85, -6, 0]},
        "skirt": {"rotation": [-25, 0, 0], "position": [0, 0, -1.5]},
        "right_arm": {"rotation": [-20, 0, 4]}, "left_arm": {"rotation": [-20, 0, -4]},
        "head": {"rotation": {"0.0": [0, 0, 0], "1.0": [3, 0, 0], "2.0": [0, 0, 0]}}})
    anims["pray"] = {"loop": True, "animation_length": 4.0, "bones": {
        "root": {"position": [0, -5, 0]},
        "right_leg": {"rotation": [-90, 0, 0], "position": [0, 0, 0]}, "left_leg": {"rotation": [-5, 0, 0]},
        "right_arm": {"rotation": {"0.0": [-55, 20, 0], "2.0": [-58, 22, 0], "4.0": [-55, 20, 0]}},
        "left_arm": {"rotation": {"0.0": [-55, -20, 0], "2.0": [-58, -22, 0], "4.0": [-55, -20, 0]}},
        "head": {"rotation": {"0.0": [18, 0, 0], "2.0": [22, 0, 0], "4.0": [18, 0, 0]}}}}
    anims["drink"] = {"loop": True, "animation_length": 2.5, "bones": {
        "right_arm": {"rotation": {"0.0": [-30, 0, 0], "0.6": [-120, -15, 0], "1.4": [-120, -15, 0], "2.0": [-30, 0, 0], "2.5": [-30, 0, 0]}},
        "head": {"rotation": {"0.0": [0, 0, 0], "0.6": [-20, 0, 0], "1.4": [-20, 0, 0], "2.0": [0, 0, 0], "2.5": [0, 0, 0]}}}}
    anims["talk"] = {"loop": True, "animation_length": 2.0, "bones": {
        "right_arm": {"rotation": {"0.0": [-20, 0, 5], "0.5": [-40, -10, 10], "1.0": [-25, 0, 5], "1.5": [-35, 10, 8], "2.0": [-20, 0, 5]}},
        "head": {"rotation": {"0.0": [0, 0, 0], "0.5": [-3, 4, 0], "1.0": [2, 0, 0], "1.5": [-3, -4, 0], "2.0": [0, 0, 0]}}}}
    carry_arms = {"right_arm": {"rotation": [-60, 0, 0]}, "left_arm": {"rotation": [-60, 0, 0]}}
    anims["carry"] = still(dict(carry_arms))
    cw = json.loads(json.dumps(anims["walk"]))
    cw["bones"].update(carry_arms)
    anims["carry_walk"] = cw
    anims["cook"] = {"loop": True, "animation_length": 1.6, "bones": {
        "right_arm": {"rotation": {"0.0": [-45, 0, 0], "0.4": [-55, 20, 0], "0.8": [-45, 0, 0], "1.2": [-55, -20, 0], "1.6": [-45, 0, 0]}},
        "left_arm": {"rotation": [-35, 0, 0]},
        "head": {"rotation": [15, 0, 0]}}}
    anims["work"] = {"loop": True, "animation_length": 1.2, "bones": {
        "right_arm": {"rotation": {"0.0": [-20, 0, 0], "0.3": [-110, 0, 0], "0.6": [-10, 0, 0], "1.2": [-20, 0, 0]}},
        "body": {"rotation": {"0.0": [0, 0, 0], "0.3": [-4, 0, 0], "0.6": [6, 0, 0], "1.2": [0, 0, 0]}},
        "head": {"rotation": [10, 0, 0]}}}
    os.makedirs(os.path.dirname(ANIM), exist_ok=True)
    with open(ANIM, "w", encoding="utf-8") as f:
        json.dump({"format_version": "1.8.0", "animations": anims}, f, indent="\t")


def main():
    for name, bones in MODELS.items():
        pack([c for b in bones for c in b["cubes"]])
        write_geo(name, bones)
    os.makedirs(TEX_DIR, exist_ok=True)
    for D in DESIGNS:
        png(f"{TEX_DIR}/{D['id']}.png", paint(MODELS[D["model"]], D), SIZE)
    write_animations()
    catalog = {
        "models": {name: {"accessories": [b["name"] for b in bones if b["acc"]]} for name, bones in MODELS.items()},
        "designs": [{k: D[k] for k in ("id", "group", "model", "accessories") } | ({"deity": D["deity"]} if "deity" in D else {})
                    for D in DESIGNS],
    }
    os.makedirs(os.path.dirname(CATALOG), exist_ok=True)
    with open(CATALOG, "w", encoding="utf-8") as f:
        json.dump(catalog, f, indent="\t", ensure_ascii=False)
    for name, bones in MODELS.items():
        print(f"{name}: {len(bones)} bones, {sum(len(b['cubes']) for b in bones)} cubes")
    print(f"{len(DESIGNS)} designs")


if __name__ == "__main__":
    main()
