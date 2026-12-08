# Generates the texture of the block of mana crystal (fase 37): a full decorative cube of solid mana crystal, with
# no use (it drops itself). It uses the colours of the mana crystals (tools/generate_mana_crystal_textures.ps1),
# darker so that a wall of them does not look white.
#   textures/block/mana_crystal_block.png   16x16, opaque and seamless (facets of a wrap-around Voronoi)
# Every face of the cube uses it (models/block/mana_crystal_block.json is a cube_all).
# Usage (from the project root):
#   python tools/generate_mana_crystal_block.py

import os, random, struct, zlib

OUT = "src/main/resources/assets/dungeonmanager/textures/block/mana_crystal_block.png"
SIZE = 16

def h(c):
    c = c.lstrip('#'); return tuple(int(c[i:i + 2], 16) for i in (0, 2, 4))

# Facet tones, from the crystal palette: edge, shade, mid and the cyan core.
TONES = [h('#4E86B5'), h('#5A97C2'), h('#6FAAD2'), h('#82C2E3'), h('#5FC9E6'), h('#4A7DAD')]
SEAM = h('#33598A')       # dark line between facets
GLINT = h('#D9F2FF')      # lit edge of a facet (light from the top left)
SPARK = h('#F4FBFF')      # a few bright sparkles
CORE = h('#6CEBFF')       # glowing cyan specks

def write_png(path, pixels):
    raw = b''.join(b'\x00' + bytes(v for p in row for v in (*p, 255)) for row in pixels)
    def chunk(kind, data):
        return struct.pack('>I', len(data)) + kind + data + struct.pack('>I', zlib.crc32(kind + data) & 0xffffffff)
    png = b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', SIZE, SIZE, 8, 6, 0, 0, 0))
    png += chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b'')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'wb') as f:
        f.write(png)
    print('Wrote ' + path)

def jitter(c, rng, j):
    d = rng.randint(-j, j)
    return tuple(max(0, min(255, a + d)) for a in c)

def main():
    rng = random.Random(3737)
    seeds = [(rng.uniform(0, SIZE), rng.uniform(0, SIZE)) for _ in range(7)]
    tones = [rng.choice(TONES) for _ in seeds]

    def nearest(x, y):
        # Distances wrap around the tile so the facets continue on the next block.
        best = []
        for i, (sx, sy) in enumerate(seeds):
            dx = min(abs(x - sx), SIZE - abs(x - sx))
            dy = min(abs(y - sy), SIZE - abs(y - sy))
            best.append((dx * dx + dy * dy, i))
        best.sort()
        return best[0][1], best[1][0] ** 0.5 - best[0][0] ** 0.5

    cells = [[nearest(x + 0.5, y + 0.5) for x in range(SIZE)] for y in range(SIZE)]
    pixels = [[None] * SIZE for _ in range(SIZE)]
    for y in range(SIZE):
        for x in range(SIZE):
            cell, margin = cells[y][x]
            if margin < 0.9:
                pixels[y][x] = jitter(SEAM, rng, 4)
                continue
            # Lit edge: the pixel just below or right of a seam catches the light.
            up = cells[(y - 1) % SIZE][x]
            left = cells[y][(x - 1) % SIZE]
            if up[1] < 0.9 or left[1] < 0.9:
                pixels[y][x] = jitter(GLINT, rng, 6) if rng.random() < 0.55 else jitter(TONES[3], rng, 5)
                continue
            pixels[y][x] = jitter(tones[cell], rng, 6)
    for _ in range(4):
        x, y = rng.randrange(SIZE), rng.randrange(SIZE)
        if pixels[y][x] != SEAM:
            pixels[y][x] = SPARK
    for _ in range(6):
        x, y = rng.randrange(SIZE), rng.randrange(SIZE)
        if cells[y][x][1] >= 0.9:
            pixels[y][x] = jitter(CORE, rng, 8)
    write_png(OUT, pixels)

if __name__ == '__main__':
    main()
