# Generates the textures of the portal between floors (fase 41).
#   textures/block/portal_frame_side.png     16x16  dark carved stone with a purple rune band
#   textures/block/portal_frame_top.png      16x16  stone top with the empty socket
#   textures/block/portal_frame_bottom.png   16x16  plain dark stone
#   textures/block/portal_frame_eye.png      16x16  the socketed item (glowing violet crystal), as vanilla's eye
#   textures/block/dungeon_portal.png        16x128 animated swirl (8 frames) + .mcmeta
# The models reuse the shape of vanilla's End portal frame (block/end_portal_frame[_filled]).
# Usage (from the project root):
#   python tools/generate_portal_textures.py

import math, os, random, struct, zlib

DIR = "src/main/resources/assets/dungeonmanager/textures/block/"

def h(c):
    c = c.lstrip('#'); return tuple(int(c[i:i + 2], 16) for i in (0, 2, 4))

STONE = [h('#2B2A33'), h('#33323C'), h('#3B3A45'), h('#24232B')]
EDGE = h('#1A1920')
LIGHT = h('#4A4956')
RUNE = h('#9B59D9')
RUNE_GLOW = h('#D7A6FF')

def write_png(path, pixels):
    height = len(pixels); width = len(pixels[0])
    raw = b''.join(b'\x00' + bytes(v for p in row for v in (p if len(p) == 4 else (*p, 255))) for row in pixels)
    def chunk(kind, data):
        return struct.pack('>I', len(data)) + kind + data + struct.pack('>I', zlib.crc32(kind + data) & 0xffffffff)
    png = b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', width, height, 8, 6, 0, 0, 0))
    png += chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b'')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'wb') as f:
        f.write(png)

def stone(seed):
    rnd = random.Random(seed)
    px = [[rnd.choice(STONE) for _ in range(16)] for _ in range(16)]
    # Brick seams: two courses.
    for x in range(16):
        px[7][x] = EDGE; px[15][x] = EDGE
    for y in range(0, 7):
        px[y][5] = EDGE
    for y in range(8, 15):
        px[y][12] = EDGE
    for x in range(16):
        if px[0][x] != EDGE: px[0][x] = LIGHT
        if px[8][x] != EDGE: px[8][x] = LIGHT
    return px

def side():
    px = stone(41)
    # 13 px tall frame: the model uses the lower part (UV 3..16). Rune band at y 8..10.
    for x in range(16):
        px[9][x] = h('#1E1D24')
    for x in range(1, 16, 3):
        px[9][x] = RUNE
        px[8][x] = RUNE if x % 2 else px[8][x]
        px[10][x] = RUNE if not x % 2 else px[10][x]
    return px

def top():
    px = stone(42)
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5)
            if d < 3.0:
                px[y][x] = h('#121117')
            elif d < 4.0:
                px[y][x] = RUNE
            elif 5.5 < d < 6.3 and (x + y) % 2 == 0:
                px[y][x] = h('#6E3FA0')
    for x in (0, 15):
        for y in range(16):
            px[y][x] = EDGE
    for y in (0, 15):
        for x in range(16):
            px[y][x] = EDGE
    return px

def eye():
    # Vanilla's eye element samples UV 4..12 (top) and 4..12 x 0..3 (sides).
    px = [[(0, 0, 0, 0)] * 16 for _ in range(16)]
    for y in range(16):
        for x in range(16):
            if 4 <= x < 12 and 4 <= y < 12:
                d = math.hypot(x - 7.5, y - 7.5)
                px[y][x] = RUNE_GLOW + (255,) if d < 1.6 else (h('#B57BEB') + (255,) if d < 3.0 else RUNE + (255,))
            elif 4 <= x < 12 and 0 <= y < 4:
                px[y][x] = (h('#B57BEB') if y < 2 else RUNE) + (255,)
    return px

def portal_frames():
    frames = []
    for f in range(8):
        px = []
        for y in range(16):
            row = []
            for x in range(16):
                dx, dy = x - 7.5, y - 7.5
                a = math.atan2(dy, dx); r = math.hypot(dx, dy)
                v = 0.5 + 0.5 * math.sin(a * 3 + r * 0.9 - f * (2 * math.pi / 8))
                v = v * 0.7 + 0.3 * (0.5 + 0.5 * math.sin(x * 1.3 + y * 0.7 + f))
                c = (int(60 + 120 * v), int(20 + 50 * v), int(110 + 140 * v), 200)
                row.append(c)
            px.append(row)
        frames.extend(px)
    return frames

write_png(DIR + "portal_frame_side.png", side())
write_png(DIR + "portal_frame_top.png", top())
write_png(DIR + "portal_frame_bottom.png", stone(43))
write_png(DIR + "portal_frame_eye.png", eye())
write_png(DIR + "dungeon_portal.png", portal_frames())
with open(DIR + "dungeon_portal.png.mcmeta", "w") as f:
    f.write('{\n  "animation": {\n    "frametime": 3,\n    "interpolate": true\n  }\n}\n')
print("ok")
