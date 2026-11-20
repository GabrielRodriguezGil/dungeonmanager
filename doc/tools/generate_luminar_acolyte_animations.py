# Generates the animations of the Luminar acolyte and the model of its light bolt:
#   animations/entity/luminar/luminar_acolyte.animation.json  (idle, walk, attack, cast)
#   geo/entity/luminar/light_bolt.geo.json + animations/entity/luminar/light_bolt.animation.json (spin)
#   textures/entity/luminar/light_bolt.png
# Usage (from the project root):  python doc/tools/generate_luminar_acolyte_animations.py
# The acolyte model itself comes from generate_luminar_acolyte.py. The staff bone hangs from the right arm, so the
# staff rotation compensates the arm one to keep the sceptre upright.
# Timings that the Java code relies on: "attack" lasts 0.3 s (the vanilla hand swing, 6 ticks); "cast" lasts 0.8 s
# (LuminarAcolyteCastGoal.CAST_TICKS) and the bolt leaves at 0.5 s (RELEASE_TICK).
import json, os, struct, zlib

BASE = "src/main/resources/assets/dungeonmanager"


def kf(*frames):
    """kf((t, [x, y, z]), ...) -> {"t": [x, y, z]}"""
    return {f"{t:g}" if t != int(t) else f"{t:.1f}": v for t, v in frames}


def loop(length, bones):
    return {"loop": True, "animation_length": length, "bones": bones}


def once(length, bones):
    return {"animation_length": length, "bones": bones}


ACOLYTE = {
    "idle": loop(2.0, {
        "body": {"rotation": kf((0, [0, 0, 0]), (1, [1.5, 0, 0]), (2, [0, 0, 0]))},
        "head": {"rotation": kf((0, [0, 0, 0]), (1, [3, -2, 0]), (2, [0, 0, 0]))},
        "hood": {"rotation": kf((0, [0, 0, 0]), (1, [-1, 0, 0]), (2, [0, 0, 0]))},
        "right_arm": {"rotation": kf((0, [-10, 0, 0]), (1, [-13, 0, 2]), (2, [-10, 0, 0]))},
        "staff": {"rotation": kf((0, [10, 0, 0]), (1, [13, 0, -2]), (2, [10, 0, 0]))},
        "left_arm": {"rotation": kf((0, [0, 0, -3]), (1, [-4, 0, -5]), (2, [0, 0, -3]))},
    }),
    "walk": loop(0.8, {
        "body": {"position": kf((0, [0, 0, 0]), (0.2, [0, 0.4, 0]), (0.4, [0, 0, 0]), (0.6, [0, 0.4, 0]), (0.8, [0, 0, 0])),
                 "rotation": kf((0, [0, 3, 0]), (0.4, [0, -3, 0]), (0.8, [0, 3, 0]))},
        "head": {"rotation": kf((0, [2, -3, 0]), (0.4, [2, 3, 0]), (0.8, [2, -3, 0]))},
        "right_leg": {"rotation": kf((0, [25, 0, 0]), (0.4, [-25, 0, 0]), (0.8, [25, 0, 0]))},
        "left_leg": {"rotation": kf((0, [-25, 0, 0]), (0.4, [25, 0, 0]), (0.8, [-25, 0, 0]))},
        "right_arm": {"rotation": kf((0, [-18, 0, 0]), (0.4, [-4, 0, 0]), (0.8, [-18, 0, 0]))},
        "staff": {"rotation": kf((0, [18, 0, 0]), (0.4, [4, 0, 0]), (0.8, [18, 0, 0]))},
        "left_arm": {"rotation": kf((0, [25, 0, -3]), (0.4, [-25, 0, -3]), (0.8, [25, 0, -3]))},
    }),
    # Staff strike: raise the sceptre over the shoulder and bring it down diagonally.
    "attack": once(0.3, {
        "body": {"rotation": kf((0, [0, 0, 0]), (0.1, [-6, -20, 0]), (0.2, [14, 25, 0]), (0.3, [0, 0, 0]))},
        "right_arm": {"rotation": kf((0, [-10, 0, 0]), (0.1, [-160, 0, 20]), (0.2, [-45, 0, -30]), (0.3, [-10, 0, 0]))},
        "staff": {"rotation": kf((0, [10, 0, 0]), (0.1, [35, 0, 0]), (0.2, [-25, 0, 0]), (0.3, [10, 0, 0]))},
        "left_arm": {"rotation": kf((0, [0, 0, -3]), (0.1, [-20, 0, -25]), (0.2, [10, 0, -12]), (0.3, [0, 0, -3]))},
    }),
    # Light bolt: lift the sceptre in front, thrust it towards the target at 0.5 s (release), recover.
    "cast": once(0.8, {
        "body": {"rotation": kf((0, [0, 0, 0]), (0.25, [-6, 0, 0]), (0.5, [8, 0, 0]), (0.65, [4, 0, 0]), (0.8, [0, 0, 0]))},
        "head": {"rotation": kf((0, [0, 0, 0]), (0.25, [-8, 0, 0]), (0.5, [4, 0, 0]), (0.8, [0, 0, 0]))},
        "right_arm": {"rotation": kf((0, [-10, 0, 0]), (0.25, [-100, 0, 12]), (0.5, [-125, 0, 6]), (0.65, [-112, 0, 6]),
                                     (0.8, [-10, 0, 0]))},
        "staff": {"rotation": kf((0, [10, 0, 0]), (0.25, [80, 0, 0]), (0.5, [100, 0, 0]), (0.65, [92, 0, 0]),
                                 (0.8, [10, 0, 0]))},
        "left_arm": {"rotation": kf((0, [0, 0, -3]), (0.25, [-60, 0, -15]), (0.5, [-85, 0, -8]), (0.65, [-70, 0, -8]),
                                    (0.8, [0, 0, -3]))},
    }),
}

BOLT_ANIM = {"spin": loop(0.5, {"bolt": {"rotation": kf((0, [0, 0, 0]), (0.5, [0, 0, 360]))}})}

# Light bolt: a small glowing budded cross around a bright core, centred 2 px above the entity position.
BOLT_GEO = {"format_version": "1.12.0", "minecraft:geometry": [{
    "description": {"identifier": "geometry.light_bolt", "texture_width": 16, "texture_height": 16,
                    "visible_bounds_width": 1, "visible_bounds_height": 1, "visible_bounds_offset": [0, 0.25, 0]},
    "bones": [{"name": "bolt", "pivot": [0, 2, 0], "cubes": [
        {"origin": [-1, 1, -1], "size": [2, 2, 2], "uv": [0, 0]},
        {"origin": [-0.5, -1.5, -0.5], "size": [1, 7, 1], "uv": [8, 0], "inflate": 0.1},
        {"origin": [-3, 1.5, -0.5], "size": [6, 1, 1], "uv": [0, 8], "inflate": 0.1},
    ]}]}]}


def png(path, px, size):
    raw = b"".join(b"\x00" + b"".join(bytes(px[y * size + x]) for x in range(size)) for y in range(size))
    ch = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xFFFFFFFF)
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n" + ch(b"IHDR", struct.pack(">IIBBBBB", size, size, 8, 6, 0, 0, 0))
                + ch(b"IDAT", zlib.compress(raw, 9)) + ch(b"IEND", b""))


def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(data, f, indent="\t")


if __name__ == "__main__":
    write(f"{BASE}/animations/entity/luminar/luminar_acolyte.animation.json",
          {"format_version": "1.8.0", "animations": ACOLYTE, "geckolib_format_version": 2})
    write(f"{BASE}/animations/entity/luminar/light_bolt.animation.json",
          {"format_version": "1.8.0", "animations": BOLT_ANIM, "geckolib_format_version": 2})
    write(f"{BASE}/geo/entity/luminar/light_bolt.geo.json", BOLT_GEO)
    # Core (uv 0,0) almost white, cross arms warm gold-light. Fully lit by the renderer.
    px = [(255, 216, 106, 255)] * 256
    for y in range(4):
        for x in range(8):
            px[y * 16 + x] = (255, 248, 222, 255)
    png(f"{BASE}/textures/entity/luminar/light_bolt.png", px, 16)
    print("luminar_acolyte animations + light_bolt model written")
