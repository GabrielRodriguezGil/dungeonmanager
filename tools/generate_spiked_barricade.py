# Generates the spiked barricade (fase 31): stakes crossed in X along a horizontal beam, lashed with rope and
# wrapped in barbed wire (reference: a classic cheval de frise, dark wood with pale sharpened tips).
#   models/block/spiked_barricade.json        3D block model (plain JSON, editable in Blockbench as "Java Block/Item")
#   models/item/spiked_barricade.json         item model (the block model, with inventory/hand transforms)
#   blockstates/spiked_barricade.json         4 horizontal facings
#   textures/block/spiked_barricade_wood.png  16x16 dark wood: stake strip (pale sharpened tips), beam, end grain, rope
#   textures/block/spiked_barricade_wire.png  16x16 rusty barbed-wire coil on a transparent background (cutout)
# The model faces north: the beam runs west-east (so barricades in a row form one continuous fence) and the stakes
# point to the front and the back.
# Usage (from the project root):
#   python tools/generate_spiked_barricade.py

import json, os, random, struct, zlib

ROOT = "src/main/resources/assets/dungeonmanager"
NS = "dungeonmanager"
rng = random.Random(3131)


def h(c, a=255):
    c = c.lstrip("#")
    return (int(c[0:2], 16), int(c[2:4], 16), int(c[4:6], 16), a)


def jitter(c, amount=10):
    d = rng.randint(-amount, amount)
    return tuple(max(0, min(255, v + d)) for v in c[:3]) + (c[3],)


def png(path, px, w, hh):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    raw = b"".join(b"\x00" + b"".join(struct.pack("BBBB", *px[y][x]) for x in range(w)) for y in range(hh))

    def chunk(t, d):
        return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xFFFFFFFF)

    data = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, hh, 8, 6, 0, 0, 0)) \
        + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b"")
    with open(path, "wb") as f:
        f.write(data)
    print("Wrote", path)


def write_json(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, indent=2)
        f.write("\n")
    print("Wrote", path)


# --- Textures -------------------------------------------------------------------------------------------------

BARK = [h("#4A2A1E"), h("#3E2218"), h("#552F21"), h("#341C14")]
BARK_DARK = h("#24170F")
TIP = [h("#E3D2B0"), h("#D6C29C"), h("#EADDBF")]  # fresh pale wood of the sharpened ends
TIP_SHADE = h("#B39C76")
BEAM = [h("#3A271B"), h("#43301F"), h("#33231A")]
RING_OUT = h("#4E3A26")
RING_IN = [h("#C9B48C"), h("#B09A74")]
ROPE = [h("#D9CCA8"), h("#C8B993")]
ROPE_DARK = h("#9C8D6B")
STEEL = [h("#5E6469"), h("#6E7479"), h("#80868B")]
STEEL_DARK = h("#33373B")
RUST = [h("#6E4A32"), h("#7E5638")]
CLEAR = (0, 0, 0, 0)


def wood_texture():
    px = [[jitter(rng.choice(BARK), 4) for _ in range(16)] for _ in range(16)]
    # Rows 0-3: stake strip, grain along x; the outer 4 px of each end are the pale sharpened tip, tapered
    # (the outermost pixels are darker on the edge rows, like the cut of a point).
    for y in range(4):
        for x in range(16):
            c = rng.choice(BARK)
            if (x * 7 + y * 3) % 5 == 0:
                c = BARK_DARK
            px[y][x] = jitter(c, 6)
        for d in range(3):
            edge = y in (0, 3) and d < 2
            for x in (d, 15 - d):
                px[y][x] = jitter(TIP_SHADE if edge else rng.choice(TIP), 4)
        for x in (3, 12):  # ragged border between bark and the carved tip
            if y in (1, 2):
                px[y][x] = jitter(TIP_SHADE, 4)
    # Rows 4-7: beam, darker, long grain lines and a couple of knots.
    for y in range(4, 8):
        for x in range(16):
            c = rng.choice(BEAM)
            if y == 5 and x % 4 != 1:
                c = BARK_DARK
            px[y][x] = jitter(c, 5)
    for kx, ky in ((4, 6), (11, 5)):
        px[ky][kx] = BARK_DARK
        px[ky][kx + 1] = jitter(RING_OUT, 4)
    # Rows 8-11, x 0-3: end grain (rings) of the beam.
    for y in range(8, 12):
        for x in range(4):
            px[y][x] = RING_OUT if x in (0, 3) or y in (8, 11) else jitter(rng.choice(RING_IN), 4)
    px[9][1] = BARK_DARK
    # Rows 12-15: pale rope lashing, diagonal turns.
    for y in range(12, 16):
        for x in range(16):
            px[y][x] = ROPE_DARK if (x + y) % 3 == 0 else jitter(rng.choice(ROPE), 5)
    return px


def wire_texture():
    """Barbed wire draped along the stakes: u runs along the beam, v along the stakes."""
    px = [[CLEAR for _ in range(16)] for _ in range(16)]

    def put(x, y, c):
        px[y % 16][x % 16] = jitter(rng.choice(c) if isinstance(c, list) else c, 6)

    # Two twisted strands along the beam (they tile across neighbouring barricades).
    for sy in (3, 11):
        for x in range(16):
            put(x, sy + (0 if x % 4 < 2 else 1), STEEL if x % 7 else RUST)
            if x % 4 == 1:
                put(x, sy + 1, STEEL_DARK)
        # Barbs: little crosses every 4 px, offset per strand.
        for bx in range((sy % 4), 16, 4):
            put(bx - 1, sy - 1, STEEL)
            put(bx + 1, sy + 2, STEEL_DARK)
            put(bx + 1, sy - 1, STEEL)
            put(bx - 1, sy + 2, STEEL_DARK)
    # A loose diagonal turn between the strands every 8 px (concertina wire).
    for cx in (2, 10):
        for d in range(1, 7):
            put(cx + d // 2, 4 + d, STEEL if d % 2 else STEEL_DARK)
    return px


# --- Model ----------------------------------------------------------------------------------------------------

STAKE_SIDE = [0, 0, 16, 4]   # stake strip, u along the stake (pale tips at both ends)
STAKE_TIP = [0, 0, 2, 2]     # pale sharpened end
BEAM_SIDE = [0, 4, 16, 7]
BEAM_END = [0, 8, 3, 11]
ROPE_SIDE = [0, 12, 4, 16]


def stake(x0, angle):
    """A 2x2 stake 20 px long along z, through the beam, tilted around the x axis (+45 / -45 make the X)."""
    return {
        "from": [x0, 7, -2],
        "to": [x0 + 2, 9, 18],
        "rotation": {"angle": angle, "axis": "x", "origin": [8, 8, 8]},
        "faces": {
            "north": {"uv": STAKE_TIP, "texture": "#wood"},
            "south": {"uv": STAKE_TIP, "texture": "#wood"},
            "east": {"uv": STAKE_SIDE, "texture": "#wood"},
            "west": {"uv": STAKE_SIDE, "texture": "#wood"},
            "up": {"uv": STAKE_SIDE, "rotation": 90, "texture": "#wood"},
            "down": {"uv": STAKE_SIDE, "rotation": 90, "texture": "#wood"},
        },
    }


def beam():
    return {
        "from": [0, 6.5, 6.5],
        "to": [16, 9.5, 9.5],
        "faces": {
            "north": {"uv": BEAM_SIDE, "texture": "#wood"},
            "south": {"uv": BEAM_SIDE, "texture": "#wood"},
            "up": {"uv": BEAM_SIDE, "texture": "#wood"},
            "down": {"uv": BEAM_SIDE, "texture": "#wood"},
            "east": {"uv": BEAM_END, "texture": "#wood"},
            "west": {"uv": BEAM_END, "texture": "#wood"},
        },
    }


def lashing(x0):
    """Rope tied around the beam where a pair of stakes crosses it."""
    return {
        "from": [x0, 6, 6],
        "to": [x0 + 3, 10, 10],
        "faces": {d: {"uv": ROPE_SIDE, "texture": "#wood"} for d in ("north", "south", "up", "down", "east", "west")},
    }


def wire_sheet(angle, y):
    """Sheet of barbed wire laid along one arm direction of the X, just over the stakes, drawn on both sides."""
    return {
        "from": [0, y, -1],
        "to": [16, y, 17],
        "rotation": {"angle": angle, "axis": "x", "origin": [8, 8, 8]},
        "shade": False,
        "faces": {
            "up": {"uv": [0, 0, 16, 16], "texture": "#wire"},
            "down": {"uv": [0, 16, 16, 0], "texture": "#wire"},
        },
    }


def block_model():
    elements = [beam()]
    for x0 in (3, 11):
        elements.append(stake(x0, 45))
        elements.append(stake(x0, -45))
        elements.append(lashing(x0 - 0.5))
    # Wire draped over both arms of the X.
    for angle in (45, -45):
        elements.append(wire_sheet(angle, 9.4))
    return {
        "parent": "block/block",
        "ambientocclusion": False,
        "textures": {
            "particle": f"{NS}:block/spiked_barricade_wood",
            "wood": f"{NS}:block/spiked_barricade_wood",
            "wire": f"{NS}:block/spiked_barricade_wire",
        },
        "elements": elements,
    }


def item_model():
    return {
        "parent": f"{NS}:block/spiked_barricade",
        "display": {
            "gui": {"rotation": [30, 45, 0], "translation": [0, 0, 0], "scale": [0.625, 0.625, 0.625]},
            "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.25, 0.25, 0.25]},
            "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.5, 0.5, 0.5]},
            "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375]},
            "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 0, 0], "scale": [0.4, 0.4, 0.4]},
            "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 0, 0], "scale": [0.4, 0.4, 0.4]},
        },
    }


def blockstate():
    rot = {"north": 0, "east": 90, "south": 180, "west": 270}
    variants = {}
    for facing, y in rot.items():
        v = {"model": f"{NS}:block/spiked_barricade"}
        if y:
            v["y"] = y
        variants[f"facing={facing}"] = v
    return {"variants": variants}


if __name__ == "__main__":
    png(f"{ROOT}/textures/block/spiked_barricade_wood.png", wood_texture(), 16, 16)
    png(f"{ROOT}/textures/block/spiked_barricade_wire.png", wire_texture(), 16, 16)
    write_json(f"{ROOT}/models/block/spiked_barricade.json", block_model())
    write_json(f"{ROOT}/models/item/spiked_barricade.json", item_model())
    write_json(f"{ROOT}/blockstates/spiked_barricade.json", blockstate())
