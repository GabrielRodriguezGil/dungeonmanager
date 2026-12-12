# Generates the loot tables of the goblin stretch (fase 20b): the drops of the mobs and the camp, mine camp and boss
# chests of floors 1-5. Every weight and count lives here: tweak and run again.
# Usage (from the project root):  python tools/generate_loot_tables.py
#
# Mobs: always their mana core (grade by floor, dungeonmanager:mana_core_grade), their body part and, rarely, their
# weapon (+1 % per Looting level). Chests: treasures and mob weapons; never cores or body parts. Only the mine camp
# chests give mana shards. Nothing vanilla. The experience of the mobs is not in the loot tables.
import json, os
from collections import OrderedDict

OUT = "src/main/resources/data/dungeonmanager/loot_tables"
NS = "dungeonmanager:"


def item(name, count=None, weight=None, looting=None):
    entry = {"type": "minecraft:item", "name": NS + name}
    if weight is not None:
        entry["weight"] = weight
    functions = []
    if count is not None and count != (1, 1):
        functions.append({"function": "minecraft:set_count",
                          "count": {"type": "minecraft:uniform", "min": count[0], "max": count[1]}})
    if looting:
        functions.append({"function": "minecraft:looting_enchant",
                          "count": {"type": "minecraft:uniform", "min": 0, "max": looting}})
    if functions:
        entry["functions"] = functions
    return entry


def pool(entries, rolls=1, chance=None, looting_chance=None):
    p = {"rolls": rolls if isinstance(rolls, int) else {"type": "minecraft:uniform", "min": rolls[0], "max": rolls[1]},
         "entries": entries}
    if chance is not None:
        p["conditions"] = [{"condition": "minecraft:random_chance", "chance": chance}]
    if looting_chance is not None:
        p["conditions"] = [{"condition": "minecraft:random_chance_with_looting",
                            "chance": looting_chance, "looting_multiplier": 0.01}]
    return p


def core(size):
    return pool([{"type": "minecraft:item", "name": f"{NS}mana_core_{size}_murky",
                  "functions": [{"function": "dungeonmanager:mana_core_grade"}]}])


def write(path, table):
    full = f"{OUT}/{path}.json"
    os.makedirs(os.path.dirname(full), exist_ok=True)
    with open(full, "w", encoding="utf-8", newline="\n") as f:
        json.dump(table, f, indent=2)
        f.write("\n")


# ----------------------------------------------------------------------------------------------------- mobs
EAR = pool([item("goblin_ear", looting=1)], chance=0.9)
FANG = pool([item("great_goblin_fang", (1, 2), looting=1)])
MOBS = {
    "goblin": ["tiny", EAR, ("rusty_dagger", 0.05)],
    "goblin_archer": ["tiny", EAR, ("broken_bow", 0.05)],
    "goblin_crossbowman": ["tiny", EAR, ("goblin_crossbow", 0.08)],  # floor 2+, rarer mob: weapon a bit more often
    "goblin_pyromancer": ["tiny", EAR, ("eternal_ember", 0.08)],      # floor 2+
    "goblin_wolf_rider": ["small", EAR, pool([item("wolf_fang", (1, 2), looting=1)]),  # floor 3-5 corridor elite
                          ("goblin_spear", 0.08)],
    "chitine": ["small", pool([item("chitine_silk", (1, 2), looting=1)])],  # floor 5, camps of its own
    "goblin_miner": ["tiny", EAR, ("chipped_pickaxe", 0.05)],
    "goblin_shaman": ["tiny", EAR, ("shaman_gem", 0.05)],
    "great_goblin": ["small", FANG, ("goblin_club", 0.10)],
    "great_goblin_miner": ["small", FANG, ("miner_lamp", 0.10), ("drill_bit", 0.10)],
    "goblin_berserker": ["medium", pool([item("skull_trophy")]), pool([item("goblin_ear", (2, 3), looting=1)]),
                         ("berserker_axe", 0.25)],
    # floor 5 boss (fase 30c): its heart, asked by every forge recipe of the floor 1-5 sets, always drops
    "goblin_devourer": ["large", pool([item("corrupted_mana_heart")]), ("devourer_staff", 0.25)],
    "luminar_acolyte": ["tiny"],  # church roadmap: its own parts come later
}


def mob_table(spec):
    pools = [core(spec[0])]
    for part in spec[1:]:
        if isinstance(part, tuple):
            pools.append(pool([item(part[0])], looting_chance=part[1]))
        else:
            pools.append(part)
    return {"type": "minecraft:entity", "pools": pools}


# ---------------------------------------------------------------------------------------------------- chests
def lerp(a, b, floor):
    """Value for floor 1..5 going from a (floor 1) to b (floor 5), rounded."""
    return round(a + (b - a) * (floor - 1) / 4)


def treasures(floor, idol_weight, extra_rolls=0):
    entries = [
        item("goblin_coin", (lerp(2, 6, floor), lerp(6, 16, floor)), weight=40),
        item("stolen_ring", weight=15),
        item("dented_chalice", weight=10),
        item("rough_gem", weight=lerp(3, 8, floor)),
    ]
    if idol_weight:
        entries.append(item("golden_goblin_idol", weight=idol_weight))
    return pool(entries, rolls=(lerp(2, 4, floor) + extra_rolls, lerp(3, 6, floor) + extra_rolls))


def weapons(names_weights, floor):
    rolls = 1 if floor <= 2 else (1, 2)
    return pool([item(n, weight=w) for n, w in names_weights], rolls=rolls)


CAMP_WEAPONS = [("rusty_dagger", 30), ("broken_bow", 25), ("goblin_club", 10), ("shaman_gem", 8)]
MINE_WEAPONS = [("chipped_pickaxe", 30), ("miner_lamp", 15), ("drill_bit", 12)]
BOSS_WEAPONS = CAMP_WEAPONS + [("chipped_pickaxe", 10), ("miner_lamp", 5), ("drill_bit", 5)]
# Weapons of the floor 2+ goblins (crossbowman, pyromancer): only in the chests from floor 2 on.
FLOOR2_WEAPONS = [("goblin_crossbow", 15), ("eternal_ember", 12)]
# Weapon of the floor 3+ goblins (wolf rider): only in the chests from floor 3 on.
FLOOR3_WEAPONS = [("goblin_spear", 10)]
MANA_SHARDS = {1: (1, 4), 2: (2, 6), 3: (3, 8), 4: (4, 10), 5: (5, 12)}


def camp_weapons(base, floor):
    return base + (FLOOR2_WEAPONS if floor >= 2 else []) + (FLOOR3_WEAPONS if floor >= 3 else [])


def camp(floor):
    idol = 0 if floor < 3 else 1
    return {"type": "minecraft:chest", "pools": [treasures(floor, idol), weapons(camp_weapons(CAMP_WEAPONS, floor), floor)]}


def mine_camp(floor):
    return {"type": "minecraft:chest", "pools": [
        treasures(floor, 0), weapons(MINE_WEAPONS, floor),
        pool([item("mana_shard", MANA_SHARDS[floor])])]}


def boss(floor):
    prize = pool([item("rough_gem", (1, 2), weight=lerp(10, 6, floor)),
                  item("berserker_axe", weight=lerp(4, 8, floor)),
                  item("golden_goblin_idol", weight=lerp(1, 5, floor))]
                 + ([item("devourer_staff", weight=4)] if floor == 5 else []))  # floor 5: the Devourer's staff
    return {"type": "minecraft:chest", "pools": [
        treasures(floor, lerp(1, 3, floor), extra_rolls=2), weapons(camp_weapons(BOSS_WEAPONS, floor), floor), prize]}


# Readable names of the chest tables for the Loot autocomplete of the camp form (fase 22):
# lang key loot_table.dungeonmanager.chests.<name>, (es, en) with {floor}.
CHEST_NAMES = {
    "goblin_camp_floor": ("Cofre de campamento goblin · piso {floor}", "Goblin camp chest · floor {floor}"),
    "goblin_mine_camp_floor": ("Cofre de mineros goblin · piso {floor}", "Goblin miner camp chest · floor {floor}"),
    "goblin_boss_floor": ("Cofre de boss goblin · piso {floor}", "Goblin boss chest · floor {floor}"),
}
LANG = "src/main/resources/assets/dungeonmanager/lang"


def update_lang(path, entries):
    with open(path, encoding="utf-8") as f:
        data = json.load(f, object_pairs_hook=OrderedDict)
    data.update(entries)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, indent=2, ensure_ascii=False)
        f.write("\n")


def main():
    for mob, spec in MOBS.items():
        write(f"entities/{mob}", mob_table(spec))
    es = OrderedDict([("loot_table.dungeonmanager.none", "Sin loot (cofre vacío)")])
    en = OrderedDict([("loot_table.dungeonmanager.none", "No loot (empty chest)")])
    for floor in range(1, 6):
        write(f"chests/goblin_camp_floor{floor}", camp(floor))
        write(f"chests/goblin_mine_camp_floor{floor}", mine_camp(floor))
        write(f"chests/goblin_boss_floor{floor}", boss(floor))
        for name, (name_es, name_en) in CHEST_NAMES.items():
            es[f"loot_table.dungeonmanager.chests.{name}{floor}"] = name_es.format(floor=floor)
            en[f"loot_table.dungeonmanager.chests.{name}{floor}"] = name_en.format(floor=floor)
    update_lang(f"{LANG}/es_es.json", es)
    update_lang(f"{LANG}/en_us.json", en)


if __name__ == "__main__":
    main()
