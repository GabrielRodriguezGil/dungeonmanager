# Renders preview sheets of the village NPC designs (front, 3/4, side, back), without dependencies.
# Reads the geo models, textures and npc/designs.json written by tools/generate_npc_models.py.
# Usage (from the project root):  python tools/render_npc_previews.py [output.png] [group,group…] [designs per row]
# Default output: diseño/fase34/imagenes/npc_diseños.png (not part of the mod).
import json, math, os, struct, sys, zlib

ROOT = "src/main/resources/assets/dungeonmanager"
OUT = sys.argv[1] if len(sys.argv) > 1 else "diseño/fase34/imagenes/npc_diseños.png"
ONLY = sys.argv[2].split(",") if len(sys.argv) > 2 else None  # group names, to render only those
PER_ROW = int(sys.argv[3]) if len(sys.argv) > 3 else 1  # designs per row (with more than 1: front, 3/4 and back)
SCALE = 6  # pixels per model unit
CELL_W, CELL_H = 150, 250
VIEWS = [(0, 0), (-35, 12), (90, 0), (180, 0)]  # (yaw, pitch) in degrees
FACE_LIGHT = {"up": 1.0, "front": 0.88, "back": 0.78, "right": 0.7, "left": 0.7, "down": 0.5}
BG = (54, 58, 66)


def read_png(path):
    data = open(path, "rb").read()
    pos, chunks = 8, {}
    idat = b""
    while pos < len(data):
        ln = struct.unpack(">I", data[pos:pos + 4])[0]
        t = data[pos + 4:pos + 8]
        body = data[pos + 8:pos + 8 + ln]
        if t == b"IHDR":
            w, hh = struct.unpack(">II", body[:8])
        elif t == b"IDAT":
            idat += body
        pos += 12 + ln
    raw = zlib.decompress(idat)
    bpp, stride = 4, w * 4
    out, prev = [], bytearray(stride)
    i = 0
    for _ in range(hh):
        ft = raw[i]
        line = bytearray(raw[i + 1:i + 1 + stride])
        i += 1 + stride
        for x in range(stride):
            a = line[x - bpp] if x >= bpp else 0
            b = prev[x]
            c = prev[x - bpp] if x >= bpp else 0
            if ft == 1:
                line[x] = (line[x] + a) & 255
            elif ft == 2:
                line[x] = (line[x] + b) & 255
            elif ft == 3:
                line[x] = (line[x] + (a + b) // 2) & 255
            elif ft == 4:
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                line[x] = (line[x] + (a if pa <= pb and pa <= pc else b if pb <= pc else c)) & 255
        out.append(line)
        prev = line
    return w, hh, out


def write_png(path, px, w, hh):
    raw = b"".join(b"\x00" + bytes(bytearray(v for p in px[y * w:(y + 1) * w] for v in p)) for y in range(hh))
    ch = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xFFFFFFFF)
    os.makedirs(os.path.dirname(path) or ".", exist_ok=True)
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n" + ch(b"IHDR", struct.pack(">IIBBBBB", w, hh, 8, 2, 0, 0, 0))
                + ch(b"IDAT", zlib.compress(raw, 9)) + ch(b"IEND", b""))


FONT = {  # 3x5
    "A": "010101111101101", "B": "110101110101110", "C": "011100100100011", "D": "110101101101110",
    "E": "111100110100111", "F": "111100110100100", "G": "011100101101011", "H": "101101111101101",
    "I": "111010010010111", "J": "001001001101010", "K": "101101110101101", "L": "100100100100111",
    "M": "101111111101101", "N": "110101101101101", "O": "010101101101010", "P": "110101110100100",
    "Q": "010101101110011", "R": "110101110101101", "S": "011100010001110", "T": "111010010010010",
    "U": "101101101101111", "V": "101101101101010", "W": "101101111111101", "X": "101101010101101",
    "Y": "101101010010010", "Z": "111001010100111", "0": "111101101101111", "1": "010110010010111",
    "2": "110001010100111", "3": "110001010001110", "4": "101101111001001", "5": "111100110001110",
    "6": "011100111101111", "7": "111001010010010", "8": "111101111101111", "9": "111101111001110",
    "_": "000000000000111", " ": "000000000000000", "-": "000000111000000",
}


def text(img, w, x, y, s, col=(230, 230, 230), k=2):
    for ch in s.upper():
        g = FONT.get(ch, FONT[" "])
        for i, b in enumerate(g):
            if b == "1":
                for dx in range(k):
                    for dy in range(k):
                        img[(y + (i // 3) * k + dy) * w + x + (i % 3) * k + dx] = col
        x += 4 * k


def box_faces(u, v, w, hh, d):
    return {"up": (u + d, v, w, d), "down": (u + d + w, v, w, d), "right": (u, v + d, d, hh),
            "front": (u + d, v + d, w, hh), "left": (u + d + w, v + d, d, hh), "back": (u + 2 * d + w, v + d, w, hh)}


NORMALS = {"up": (0, 1, 0), "down": (0, -1, 0), "right": (-1, 0, 0), "left": (1, 0, 0), "front": (0, 0, -1), "back": (0, 0, 1)}


def texel_corners(face, lo, hi, s0, s1, t0, t1):
    (x0, y0, z0), (x1, y1, z1) = lo, hi
    L = lambda a, b, s: a + (b - a) * s
    def P(s, t):
        if face == "front":
            return (L(x0, x1, s), L(y1, y0, t), z0)
        if face == "back":
            return (L(x1, x0, s), L(y1, y0, t), z1)
        if face == "right":
            return (x0, L(y1, y0, t), L(z1, z0, s))
        if face == "left":
            return (x1, L(y1, y0, t), L(z0, z1, s))
        if face == "up":
            return (L(x0, x1, s), y1, L(z1, z0, t))
        return (L(x0, x1, s), y0, L(z0, z1, t))
    return [P(s0, t0), P(s1, t0), P(s1, t1), P(s0, t1)]


def render(cubes, tex, tw, yaw, pitch):
    a, p = math.radians(yaw), math.radians(pitch)
    d = (math.sin(a) * math.cos(p), -math.sin(p), math.cos(a) * math.cos(p))
    r = (math.cos(a), 0.0, -math.sin(a))
    up = (d[1] * r[2] - d[2] * r[1], d[2] * r[0] - d[0] * r[2], d[0] * r[1] - d[1] * r[0])
    if up[1] < 0:
        up = tuple(-v for v in up)
    img = [BG] * (CELL_W * CELL_H)
    zb = [1e9] * (CELL_W * CELL_H)
    cx, cy = CELL_W / 2, CELL_H - 22
    dot = lambda u, v: u[0] * v[0] + u[1] * v[1] + u[2] * v[2]
    for (lo, hi, u, v, dims) in cubes:
        w, hh, dd = dims
        for face, (fx, fy, fw, fh) in box_faces(u, v, w, hh, dd).items():
            nrm = NORMALS[face]
            if dot(nrm, d) >= 0:
                continue
            light = FACE_LIGHT[face]
            for i in range(fw):
                for j in range(fh):
                    col = tex[fy + j][(fx + i) * 4:(fx + i) * 4 + 4]
                    if col[3] < 128:
                        continue
                    pts = texel_corners(face, lo, hi, i / fw, (i + 1) / fw, j / fh, (j + 1) / fh)
                    scr = [(cx + dot(q, r) * SCALE, cy - dot(q, up) * SCALE) for q in pts]
                    depth = sum(dot(q, d) for q in pts) / 4
                    c = (int(col[0] * light), int(col[1] * light), int(col[2] * light))
                    fill(img, zb, scr, depth, c)
    return img


def fill(img, zb, pts, depth, c):
    ys = [q[1] for q in pts]
    y0, y1 = max(0, int(math.floor(min(ys)))), min(CELL_H - 1, int(math.ceil(max(ys))))
    for y in range(y0, y1 + 1):
        yc = y + 0.5
        xs = []
        for k in range(4):
            (ax, ay), (bx, by) = pts[k], pts[(k + 1) % 4]
            if (ay <= yc < by) or (by <= yc < ay):
                xs.append(ax + (yc - ay) * (bx - ax) / (by - ay))
        if len(xs) < 2:
            continue
        xa, xb = min(xs), max(xs)
        for x in range(max(0, int(math.ceil(xa - 0.5))), min(CELL_W - 1, int(math.floor(xb - 0.5))) + 1):
            k = y * CELL_W + x
            if depth < zb[k]:
                zb[k] = depth
                img[k] = c


def load_cubes(model, hidden):
    geo = json.load(open(f"{ROOT}/geo/entity/npc/{model}.geo.json", encoding="utf-8"))
    bones = geo["minecraft:geometry"][0]["bones"]
    parent = {b["name"]: b.get("parent") for b in bones}
    def visible(name):
        while name:
            if name in hidden:
                return False
            name = parent[name]
        return True
    cubes = []
    for b in bones:
        if not visible(b["name"]):
            continue
        for c in b.get("cubes", []):
            o, s, inf = c["origin"], c["size"], c.get("inflate", 0)
            lo = tuple(o[i] - inf for i in range(3))
            hi = tuple(o[i] + s[i] + inf for i in range(3))
            dims = tuple(max(1, math.ceil(v - 1e-6)) for v in s)
            cubes.append((lo, hi, c["uv"][0], c["uv"][1], dims))
    return cubes


def main():
    cat = json.load(open(f"{ROOT}/npc/designs.json", encoding="utf-8"))
    designs = [d for d in cat["designs"] if ONLY is None or d["group"] in ONLY]
    views = VIEWS if PER_ROW == 1 else [VIEWS[0], VIEWS[1], VIEWS[3]]
    block = CELL_W * len(views)
    W, H = block * PER_ROW, (CELL_H + 18) * math.ceil(len(designs) / PER_ROW)
    sheet = [BG] * (W * H)
    for i, D in enumerate(designs):
        accs = cat["models"][D["model"]]["accessories"]
        hidden = set(a for a in accs if a not in D["accessories"])
        tw, th, tex = read_png(f"{ROOT}/textures/entity/npc/{D['id']}.png")
        cubes = load_cubes(D["model"], hidden)
        ox, oy = (i % PER_ROW) * block, (i // PER_ROW) * (CELL_H + 18)
        text(sheet, W, ox + 6, oy + 4, f"{D['id']}  {D['group']}")
        for col, (yaw, pitch) in enumerate(views):
            img = render(cubes, tex, tw, yaw, pitch)
            for y in range(CELL_H):
                base = (oy + 18 + y) * W + ox + col * CELL_W
                sheet[base:base + CELL_W] = img[y * CELL_W:(y + 1) * CELL_W]
    write_png(OUT, sheet, W, H)
    print("wrote", OUT, len(designs), "designs")


if __name__ == "__main__":
    main()
