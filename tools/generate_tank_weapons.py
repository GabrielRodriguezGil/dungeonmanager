# Generates the GeckoLib models of the tank weapons of floors 1-5 (fase 39), to match the "Goblin Bulwark" set:
#   hammer:  geo/item/tank_t1_hammer.geo.json, textures/item/tank_t1_hammer(_glowmask).png,
#            animations/item/tank_t1_hammer.animation.json (idle: the mana band and the pommel crystal pulse),
#            models/item/tank_t1_hammer.json (builtin/entity, hand transforms) and tank_t1_hammer_icon.json.
#   shield:  geo/item/tank_t1_shield.geo.json, textures/item/tank_t1_shield(_glowmask).png,
#            animations/item/tank_t1_shield.animation.json (idle: the mana core and the veins pulse),
#            models/item/tank_t1_shield.json (+ _blocking.json, picked by the "blocking" predicate while raised) and
#            tank_t1_shield_icon.json.
#   taunt:   textures/misc/taunt_mark.png (32x32), the red shield with a "!" over taunted mobs and on the HUD.
#   preview: diseño/fase39/armas_tanque.png (icons, both models from several sides and the taunt mark; not in the mod).
# The 32x32 icons (textures/item/<id>_icon.png) are drawn by tools/generate_item_sprites.py.
# Usage (from the project root):  python tools/generate_tank_weapons.py
#
# Look: dark riveted iron, leather, great goblin fangs and cyan mana veins, as the worn armor
# (tools/generate_tank_armor.py, whose painters it reuses). The geometry/texture packer is the warrior one
# (tools/generate_warrior_gear.py).
#
# The hammer is centred on its grip (geo origin = item centre in GeckoLib) and points up (+y), like the greatsword.
# The shield is placed so that the vanilla shield transforms work unchanged: GeckoLib draws a geo point G at
# (-Gx, Gy + 0.16, Gz) / 16 + (0.5, 0.5, 0.5) of the item space, the vanilla shield model draws P at
# (Px, -Py, -Pz) / 16, so G = (8 - Px, -8 - Py, -8 - Pz): the plate is centred on (8, -8) and its front faces +z.
import math, os, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import generate_tank_armor as T      # noqa: E402  painters and palette of the tank set
import generate_warrior_gear as W    # noqa: E402  packer, writers and animation helpers
import generate_item_sprites as S    # noqa: E402  pixel-art kit (taunt mark, icons for the preview)

ROOT = "src/main/resources/assets/dungeonmanager"
HAMMER, SHIELD = "tank_t1_hammer", "tank_t1_shield"
MARK = f"{ROOT}/textures/misc/taunt_mark.png"
PREVIEW = "diseño/fase39/armas_tanque.png"

C, plate, plate_dark, leather, ivory, mana, mana_core = T.C, T.plate, T.plate_dark, T.leather, T.ivory, T.mana, T.mana_core
WOOD = T.ramp("#5E3B21")


def wood(face, x, y, w, hh):
    """Dark haft: vertical grain."""
    i = {"up": 4, "down": 1}.get(face, 3 if face in ("north", "east") else 2)
    if face not in ("up", "down") and (x + (y // 3)) % 3 == 0:
        i -= 1
    return T.n(WOOD[max(0, min(6, i))], 0.05)


def mirror_x(cubes):
    out = []
    for c in cubes:
        o = [-(c["o"][0] + c["s"][0]), c["o"][1], c["o"][2]]
        rot = [c["rot"][0], -c["rot"][1], -c["rot"][2]] if c["rot"] else None
        piv = [-c["piv"][0], c["piv"][1], c["piv"][2]] if c["piv"] else None
        out.append(C(o, list(c["s"]), c["p"], rot, piv, c["inf"]))
    return out


# ================================================================ hammer (grip at the origin, head up)
def head_plate(face, x, y, w, hh):
    """Riveted iron head with a dark rim on the long sides."""
    return plate(face, x, y, w, hh)


hammer_cubes = [
    C([-1, -5, -1], [2, 9, 2], leather),                                    # leather grip
    C([-1.5, -6.2, -1.5], [3, 1.2, 3], plate_dark),                         # pommel cap
    C([-0.75, 4, -0.75], [1.5, 8, 1.5], wood),                              # haft
    C([-0.95, 7.5, -0.95], [1.9, 1, 1.9], leather),                         # strap round the haft
    C([-1.4, 11, -1.4], [2.8, 1.6, 2.8], plate_dark),                       # iron collar
    C([-5, 12.5, -2.5], [10, 5, 5], head_plate),                            # square head
    C([-6, 13, -2], [1, 4, 4], plate_dark),                                 # flat striking face
    C([5, 13.5, -1.5], [2.5, 3, 3], plate_dark),                            # back socket
    C([7.5, 14.25, -0.75], [3, 1.5, 1.5], ivory),                           # great goblin fang spike
    C([10.5, 14.5, -0.5], [1.5, 1, 1], ivory),
    C([-0.75, 17.5, -0.75], [1.5, 1.5, 1.5], ivory),                        # top spike
    C([-0.5, 19, -0.5], [1, 1, 1], ivory),
]
hammer_band_cubes = [
    C([-0.6, 12.3, -2.7], [1.2, 5.4, 5.4], mana),                           # mana band round the head
]
hammer_crystal_cubes = [
    C([-1.1, -9.2, -1.1], [2.2, 3, 2.2], T.mana_core, [0, 45, 0], [0, -7.7, 0]),   # pommel crystal
]
hammer_bones = [
    ("hammer", None, [0, 0, 0], hammer_cubes),
    ("band", "hammer", [0, 15, 0], hammer_band_cubes),
    ("crystal", "hammer", [0, -7.7, 0], hammer_crystal_cubes),
]


# ================================================================ shield (local space: centre of the plate, front +z)
def shield_face(face, x, y, w, hh):
    """Front plate: horizontal bands and rivets along the border of the big plate; the back (north) plain dark iron."""
    if face == "north":
        return plate(face, x, y, w, hh, True)
    big = face == "south" and w >= 8 and hh >= 8
    if big and (x in (0, w - 1) or y in (0, hh - 1)) and (x + y) % 3 == 0:
        return T.RIVET
    if big and y % 5 == 4:
        return T.n(T.PLATE[1], 0.03)
    return plate(face, x, y, w, hh)


def rim(face, x, y, w, hh):
    if face == "south" and hh >= 8 and y % 4 == 1:
        return T.RIVET_D
    return plate(face, x, y, w, hh, True)


LX, LY, LZ = 8, -8, -7       # local -> geo offset (see the header)


def L(cubes):
    out = []
    for c in cubes:
        o = [c["o"][0] + LX, c["o"][1] + LY, c["o"][2] + LZ]
        piv = [c["piv"][0] + LX, c["piv"][1] + LY, c["piv"][2] + LZ] if c["piv"] else None
        out.append(C(o, c["s"], c["p"], c["rot"], piv, c["inf"]))
    return out


right_fang = [
    C([3.6, 10.6, 0.25], [1.8, 3, 1], ivory, [0, 0, -18], [4.5, 10.6, 0.75]),
    C([4.6, 13.1, 0.4], [1.1, 1.8, 0.7], ivory, [0, 0, -35], [5.1, 13.1, 0.75]),
]
shield_cubes = L([
    C([-6, -7, 0], [12, 17, 1.5], shield_face),                             # main plate
    C([-5, -9.5, 0], [10, 2.5, 1.5], shield_face),                          # tapering foot
    C([-3.5, -11, 0], [7, 1.5, 1.5], shield_face),
    C([-6.5, 9.5, -0.25], [13, 1.5, 2], rim),                               # top rim
    C([-6.75, -7, -0.25], [1, 16.5, 2], rim),                               # side rims
    C([5.75, -7, -0.25], [1, 16.5, 2], rim),
    C([-5.75, -9.75, -0.25], [1, 3, 2], rim),
    C([4.75, -9.75, -0.25], [1, 3, 2], rim),
    C([-6, 4, 1.5], [12, 1.2, 0.3], leather),                               # leather band across the front
    C([-2.2, -0.7, 1.5], [4.4, 4.4, 1.2], plate_dark),                      # iron boss
    C([-1, -3, -6], [2, 6, 1], leather),                                    # handle (back)
    C([-1, 2, -5], [2, 1, 5], plate_dark),
    C([-1, -3, -5], [2, 1, 5], plate_dark),
] + right_fang + mirror_x(right_fang))
shield_core_cubes = L([
    C([-1.2, 0.3, 2.7], [2.4, 2.4, 0.6], mana_core),                        # mana core in the boss
])
shield_vein_cubes = L([
    C([-0.4, -9.5, 1.5], [0.8, 8.8, 0.2], mana),                            # veins down and up from the boss
    C([-0.4, 3.7, 1.5], [0.8, 5.8, 0.2], mana),
    C([2.2, 1.1, 1.5], [3.5, 0.8, 0.2], mana),
    C([-5.7, 1.1, 1.5], [3.5, 0.8, 0.2], mana),
])
shield_bones = [
    ("shield", None, [LX, LY, LZ], shield_cubes),
    ("core", "shield", [LX, LY + 1.5, LZ + 3], shield_core_cubes),
    ("veins", "shield", [LX, LY, LZ + 1.6], shield_vein_cubes),
]


# ================================================================ animations and item models
def write_animations():
    W.write_json(f"{ROOT}/animations/item/{HAMMER}.animation.json", {"format_version": "1.8.0", "animations": {
        "idle": {"loop": True, "animation_length": W.L, "bones": {
            "band": {"scale": W.keys(lambda p: [1, W.pulse(p, 0.06), W.pulse(p, 0.06)])},
            "crystal": {"scale": W.keys(lambda p: [W.pulse((p + 0.5) % 1, 0.15)] * 3)},
        }}}})
    W.write_json(f"{ROOT}/animations/item/{SHIELD}.animation.json", {"format_version": "1.8.0", "animations": {
        "idle": {"loop": True, "animation_length": W.L, "bones": {
            "core": {"scale": W.keys(lambda p: [W.pulse(p, 0.2)] * 3)},
            "veins": {"scale": W.keys(lambda p: [1, 1, W.pulse((p + 0.25) % 1, 0.5)])},
        }}}})


IDENTITY = {m: {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]} for m in ("gui", "ground", "fixed")}


def item_model(item, display, overrides=None):
    model = {"parent": "builtin/entity", "gui_light": "front",
             "textures": {"particle": f"dungeonmanager:item/{item}_icon"}, "display": {**display, **IDENTITY}}
    if overrides:
        model["overrides"] = overrides
    return model


def write_models():
    # Hammer: the greatsword hand transforms (vanilla handheld minus 45 deg on z), a bit bigger since it is shorter.
    W.write_json(f"{ROOT}/models/item/{HAMMER}.json", item_model(HAMMER, {
        "thirdperson_righthand": {"rotation": [0, -90, 10], "translation": [0, 2, 0.5], "scale": [0.8, 0.8, 0.8]},
        "thirdperson_lefthand": {"rotation": [0, 90, -10], "translation": [0, 2, 0.5], "scale": [0.8, 0.8, 0.8]},
        "firstperson_righthand": {"rotation": [0, -90, -20], "translation": [1.13, 3.2, 0], "scale": [0.6, 0.6, 0.6]},
        "firstperson_lefthand": {"rotation": [0, 90, 20], "translation": [1.13, 3.2, 0], "scale": [0.6, 0.6, 0.6]},
    }), indent=2)
    # Shield: the vanilla shield and shield_blocking transforms (the geo is laid out like the vanilla model).
    W.write_json(f"{ROOT}/models/item/{SHIELD}.json", item_model(SHIELD, {
        "thirdperson_righthand": {"rotation": [0, 90, 0], "translation": [10, 6, -4], "scale": [1, 1, 1]},
        "thirdperson_lefthand": {"rotation": [0, 90, 0], "translation": [10, 6, 12], "scale": [1, 1, 1]},
        "firstperson_righthand": {"rotation": [0, 180, 5], "translation": [-10, 2, -10], "scale": [1.25, 1.25, 1.25]},
        "firstperson_lefthand": {"rotation": [0, 180, 5], "translation": [10, 0, -10], "scale": [1.25, 1.25, 1.25]},
    }, [{"predicate": {"blocking": 1}, "model": f"dungeonmanager:item/{SHIELD}_blocking"}]), indent=2)
    W.write_json(f"{ROOT}/models/item/{SHIELD}_blocking.json", item_model(SHIELD, {
        "thirdperson_righthand": {"rotation": [45, 135, 0], "translation": [3.51, 11, -2], "scale": [1, 1, 1]},
        "thirdperson_lefthand": {"rotation": [45, 135, 0], "translation": [13.51, 3, 5], "scale": [1, 1, 1]},
        "firstperson_righthand": {"rotation": [0, 180, -5], "translation": [-15, 5, -11], "scale": [1.25, 1.25, 1.25]},
        "firstperson_lefthand": {"rotation": [0, 180, -5], "translation": [5, 5, -11], "scale": [1.25, 1.25, 1.25]},
    }), indent=2)
    for item in (HAMMER, SHIELD):
        W.write_json(f"{ROOT}/models/item/{item}_icon.json", {"parent": "minecraft:item/generated",
                                                              "textures": {"layer0": f"dungeonmanager:item/{item}_icon"}},
                     indent=2)


# ================================================================ taunt mark
def taunt_mark():
    s = S.Sprite(3939)
    body = S.poly([(5, 3), (27, 3), (28, 6), (27.5, 17), (23, 25), (16, 30), (9, 25), (4.5, 17), (4, 6)])
    s.part(body, "#C8202E", detail=S.noise(1, 0.06))
    s.part(S.poly([(7.5, 5.5), (24.5, 5.5), (25, 8), (24.5, 16.5), (21, 23), (16, 26.5), (11, 23), (7.5, 16.5), (7, 8)]),
           "#E83A3A", edges=False)
    s.part(S.poly([(13.5, 7), (18.5, 7), (17.5, 18), (14.5, 18)]), "#FFF4E0", edges=False)   # "!"
    s.part(S.ellipse(16, 22, 2.2, 2.2), "#FFF4E0", edges=False)
    s.outline(0.2)
    return s.rows()


# ================================================================ preview (software render, with cube rotations)
def rot_point(p, rot, piv):
    x, y, z = (p[i] - piv[i] for i in range(3))
    rx, ry, rz = (math.radians(a) for a in rot)
    y, z = y * math.cos(rx) - z * math.sin(rx), y * math.sin(rx) + z * math.cos(rx)
    x, z = x * math.cos(ry) + z * math.sin(ry), -x * math.sin(ry) + z * math.cos(ry)
    x, y = x * math.cos(rz) - y * math.sin(rz), x * math.sin(rz) + y * math.cos(rz)
    return (x + piv[0], y + piv[1], z + piv[2])


def render_model(bones, tex, size, yaw, pitch, cw, ch, scale, centre):
    faces_of = {"up": (0, 1, 0), "down": (0, -1, 0), "east": (-1, 0, 0), "west": (1, 0, 0), "north": (0, 0, -1),
                "south": (0, 0, 1)}
    light = {"up": 1.0, "north": 0.88, "south": 0.88, "east": 0.72, "west": 0.72, "down": 0.5}
    a, p = math.radians(yaw), math.radians(pitch)
    d = (math.sin(a) * math.cos(p), -math.sin(p), math.cos(a) * math.cos(p))
    r = (math.cos(a), 0.0, -math.sin(a))
    up = (d[1] * r[2] - d[2] * r[1], d[2] * r[0] - d[0] * r[2], d[0] * r[1] - d[1] * r[0])
    if up[1] < 0:
        up = tuple(-v for v in up)
    dot = lambda u, v: u[0] * v[0] + u[1] * v[1] + u[2] * v[2]
    img, zb = [(40, 44, 52)] * (cw * ch), [1e9] * (cw * ch)
    for _, _, _, cubes in bones:
        for c in cubes:
            (x0, y0, z0), (sx, sy, sz) = c["o"], c["s"]
            x1, y1, z1 = x0 + sx, y0 + sy, z0 + sz
            w, hh, dd = W.dims(c)
            rot, piv = c["rot"] or [0, 0, 0], c["piv"] or [0, 0, 0]
            for face, (fx, fy, fw, fh) in W.faces(*c["uv"], w, hh, dd).items():
                nrm = rot_point(faces_of[face], rot, (0, 0, 0))
                if dot(nrm, d) >= 0:
                    continue
                for i in range(fw):
                    for j in range(fh):
                        col = tex[(fy + j) * size + fx + i]
                        if col[3] < 128:
                            continue
                        s0, s1, t0, t1 = i / fw, (i + 1) / fw, j / fh, (j + 1) / fh
                        lerp = lambda u, v, t: u + (v - u) * t
                        def P(s, t):
                            if face == "north":
                                return (lerp(x0, x1, s), lerp(y1, y0, t), z0)
                            if face == "south":
                                return (lerp(x1, x0, s), lerp(y1, y0, t), z1)
                            if face == "east":
                                return (x0, lerp(y1, y0, t), lerp(z1, z0, s))
                            if face == "west":
                                return (x1, lerp(y1, y0, t), lerp(z0, z1, s))
                            if face == "up":
                                return (lerp(x0, x1, s), y1, lerp(z1, z0, t))
                            return (lerp(x0, x1, s), y0, lerp(z0, z1, t))
                        pts = [rot_point(P(*st), rot, piv) for st in ((s0, t0), (s1, t0), (s1, t1), (s0, t1))]
                        pts = [(q[0] - centre[0], q[1] - centre[1], q[2] - centre[2]) for q in pts]
                        scr = [(cw / 2 + dot(q, r) * scale, ch / 2 - dot(q, up) * scale) for q in pts]
                        depth = sum(dot(q, d) for q in pts) / 4
                        k = light[face]
                        fill(img, zb, cw, ch, scr, depth, (int(col[0] * k), int(col[1] * k), int(col[2] * k)))
    return img


def fill(img, zb, cw, ch, pts, depth, c):
    ys = [q[1] for q in pts]
    for y in range(max(0, int(math.floor(min(ys)))), min(ch - 1, int(math.ceil(max(ys)))) + 1):
        yc, xs = y + 0.5, []
        for k in range(4):
            (ax, ay), (bx, by) = pts[k], pts[(k + 1) % 4]
            if (ay <= yc < by) or (by <= yc < ay):
                xs.append(ax + (yc - ay) * (bx - ax) / (by - ay))
        if len(xs) < 2:
            continue
        for x in range(max(0, int(math.ceil(min(xs) - 0.5))), min(cw - 1, int(math.floor(max(xs) - 0.5))) + 1):
            if depth < zb[y * cw + x]:
                zb[y * cw + x], img[y * cw + x] = depth, c


def read_texture(path):
    import render_npc_previews as R  # noqa: E402  (its argv defaults are harmless here)
    w, hh, rows = R.read_png(path)
    return [tuple(rows[y][x * 4:x * 4 + 4]) for y in range(hh) for x in range(w)], w


def blit(sheet, sw, img, iw, ih, ox, oy, k=1):
    for y in range(ih * k):
        for x in range(iw * k):
            sheet[(oy + y) * sw + ox + x] = img[(y // k) * iw + x // k]


def write_preview(models):
    argv, sys.argv = sys.argv, sys.argv[:1]
    try:
        import render_npc_previews as R  # noqa: E402
    finally:
        sys.argv = argv
    cw, ch, views = 220, 260, [(0, 0), (-35, 15), (90, 0), (180, 0)]
    sw, sh = cw * len(views), (ch + 20) * len(models) + 180
    sheet = [(32, 35, 42)] * (sw * sh)
    for row, (name, bones, centre, scale) in enumerate(models):
        tex, size = read_texture(f"{ROOT}/textures/item/{name}.png")
        R.text(sheet, sw, 8, row * (ch + 20) + 4, name.upper())
        for col, (yaw, pitch) in enumerate(views):
            img = render_model(bones, tex, size, yaw, pitch, cw, ch, scale, centre)
            blit(sheet, sw, img, cw, ch, col * cw, row * (ch + 20) + 20)
    y0 = (ch + 20) * len(models)
    R.text(sheet, sw, 8, y0 + 4, "ICONOS 32X32 Y MARCA DE TAUNT")
    for i, path in enumerate([f"{ROOT}/textures/item/{HAMMER}_icon.png", f"{ROOT}/textures/item/{SHIELD}_icon.png",
                              MARK]):
        tex, size = read_texture(path)
        bg = [(32, 35, 42)] * (size * size)
        img = [tuple(int(t[c] * t[3] / 255 + bg[0][c] * (1 - t[3] / 255)) for c in range(3)) for t in tex]
        blit(sheet, sw, img, size, size, 20 + i * 180, y0 + 24, 4)
    os.makedirs(os.path.dirname(PREVIEW), exist_ok=True)
    R.write_png(PREVIEW, sheet, sw, sh)
    print("wrote", PREVIEW)


if __name__ == "__main__":
    W.build(hammer_bones, HAMMER, f"{ROOT}/geo/item/{HAMMER}.geo.json", f"{ROOT}/textures/item/{HAMMER}.png",
            f"{ROOT}/textures/item/{HAMMER}_glowmask.png", (2, 2.5, [0, 0.5, 0]))
    W.build(shield_bones, SHIELD, f"{ROOT}/geo/item/{SHIELD}.geo.json", f"{ROOT}/textures/item/{SHIELD}.png",
            f"{ROOT}/textures/item/{SHIELD}_glowmask.png", (3, 3, [0.5, -0.5, 0]))
    write_animations()
    write_models()
    os.makedirs(os.path.dirname(MARK), exist_ok=True)
    S.png(MARK, taunt_mark())
    write_preview([(HAMMER, hammer_bones, (0, 6, 0), 7), (SHIELD, shield_bones, (LX, LY, LZ), 8)])
