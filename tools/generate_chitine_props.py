# Generates the chitine camp props (fase 43): idol of the Weaver, prey cocoon, egg sack, silk nest, silk loom,
# dagger rack, prey larder and wrapped remains. Same pipeline as tools/generate_goblin_props.py (voxel designs at
# 32 voxels per block, greedy meshing, one texture atlas per prop); the meshing and the voxel helpers are imported
# from there. Output:
#   blockstates/<id>.json, models/block/chitine_props/<id>[_lower|_upper].json, models/item/<id>.json,
#   textures/block/chitine_props/<id>.png
# The designs face south (+z) and are turned 180 degrees, like the goblin props.
# Usage (from the project root):
#   python tools/generate_chitine_props.py

import json, math, os, random, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import generate_goblin_props as g
from generate_goblin_props import Scene, h, hsh, noisy, grain, BONE, BONED, OLIVE, SKIN, IRON, HIDE

SILK=noisy([h('#E4E1D6'),h('#D6D3C8'),h('#ECEAE0'),h('#CFCBBF')])
SILKD=noisy([h('#B8B4A6'),h('#ABA798'),h('#C2BEB0')])
BASALT=noisy([h('#2E2C33'),h('#38353D'),h('#26252B'),h('#413E46')])
CHS=noisy([h('#4A4A52'),h('#55555C'),h('#404048'),h('#5C5C63')])
EYE=noisy([h('#F4EFA8'),h('#FFF7C0'),h('#E8DF8A')])
BLADE=noisy([h('#A4A6AE'),h('#B8BAC2'),h('#8E9098')])
HILT=noisy([h('#2A1E18'),h('#33251C')])
OLDB=noisy([h('#4E1E1A'),h('#5A231C'),h('#43191A')])
EGG=noisy([h('#E9E2C2'),h('#DED5B0'),h('#F2ECD2'),h('#D3C9A0')])
EGGV=noisy([h('#BFB386'),h('#AFA275')])
DWOOD=grain(h('#3A2C26'),h('#1E1612'),'y')
DWOODX=grain(h('#3A2C26'),h('#1E1612'),'x')
CLOTH=noisy([h('#6A6670'),h('#5C5862'),h('#77737C')])

def thread(s,a,b,pal=SILK): s.line(a,b,1,pal,2)

# ---------- 1. Capullo de presa (2 bloques)
def cocoon():
    s=Scene(11); C=16
    s.cyl(C,C,13,0,2,SILKD,3,rfn=lambda y: 13-y*3)
    rnd=random.Random(4)
    for i in range(9):
        a=i/9*2*math.pi+rnd.random()*.3
        thread(s,(C+math.cos(a)*15,0,C+math.sin(a)*15),(C+math.cos(a)*5,14,C+math.sin(a)*4))
    for y in range(4,58):
        t=(y-31)/27; r=9.5*math.sqrt(max(0,1-t*t))*(1-0.12*t)
        cx=C+math.sin(y/18)*1.5
        for x in range(int(cx-r-1),int(cx+r+2)):
            for z in range(int(C-r-1),int(C+r+2)):
                if (x+.5-cx)**2+((z+.5-C)*1.15)**2<=r*r:
                    band=(y*2+int(math.atan2(z-C,x-cx)*5))%7==0
                    s.px(x,y,z,SILKD if band else SILK,2)
    # mano goblin asomando
    s.line((C+7,30,C+3),(C+13,26,C+7),3,SKIN);
    for dz in (-1,0,1): s.line((C+13,26,C+7+dz),(C+15,23,C+8+dz*1.4),1.2,SKIN)
    # mancha vieja de sangre y cara entrevista
    for (x,y) in ((C-2,40),(C-1,41),(C,39),(C+1,40),(C-3,38),(C,42)):
        s.surface(lambda X,Y,Z,x=x,y=y: X==x and Y==y and Z>C, OLDB)
    s.surface(lambda X,Y,Z: Y in (46,47) and X in (C-3,C-2,C+2,C+3) and Z>C+4, BONED)
    for y in range(58,66): s.px(int(C+math.sin(y/18)*1.5),y,C,SILK,2)
    thread(s,(C,64,C),(C-8,64,C+3)); thread(s,(C,64,C),(C+8,64,C-4))
    return s

# ---------- 2. Saco de huevos
def eggs():
    s=Scene(12); C=16
    s.cyl(C,C,14,0,3,SILK,3,rfn=lambda y: 14-y*2)
    for (x,y,z,r,glow) in ((11,7,12,6,False),(21,7,13,5.5,False),(15,6,21,5.5,False),(22,6,21,4.5,True),(16,13,15,6,False),(9,6,20,4,False)):
        s.ell(x,y,z,r,r*1.15,r,EGG,3)
        s.surface(lambda X,Y,Z,x=x,y=y,z=z: (X+Z+Y)%6==0 and (X-x)**2+(Z-z)**2<r*r*1.3, EGGV)
        if glow:
            for X in range(int(x-2),int(x+3)):
                for Y in range(int(y+1),int(y+5)):
                    s.rm((X,Y,int(z+r)-1)); s.rm((X,Y,int(z+r)))
                    s.px(X,Y,int(z+r)-2,EYE,0,True)
            s.ell(x+3,1.5,z+5,2.5,1,2,noisy([h('#C9C08A')]),1)
    for i in range(14):
        a=i/14*2*math.pi
        thread(s,(C+math.cos(a)*14,1,C+math.sin(a)*14),(C+math.cos(a+1)*5,16-(i%3)*3,C+math.sin(a+1)*5))
    return s

# ---------- 4. Ídolo de la Tejedora (2 bloques, luz)
def idol():
    s=Scene(14); C=16
    s.cyl(C,C,14,0,3,BASALT,5)
    for i in range(10):
        a=i/10*2*math.pi; s.ell(C+math.cos(a)*12.5,3,C+math.sin(a)*12.5,2.8,2,2.8,BASALT,5)
    s.cyl(C,C,6.5,3,40,BASALT,4,rfn=lambda y: 7.5 if y<8 else 6.2)
    # cuerpo tallado: cabeza con 4 ojos
    s.ell(C,46,C+1,8,8,7.5,BASALT,4)
    for ex,ey in ((C-4,48),(C+2,48),(C-4,44),(C+2,44)):
        for dx in (0,1):
            for dy in (0,1):
                for zz in (C+8,C+9): s.rm((ex+dx,ey+dy,zz))
                s.px(ex+dx,ey+dy,C+7,EYE,0,True)
                if dx==0 and dy==1: s.px(ex+dx,ey+dy,C+8,EYE,0,True)
    s.box(C-3,40,C+6,C+4,42,C+9,h('#141217'))
    for x in (C-3,C-1,C+1,C+3): s.px(x,41,C+8,BONE,0)
    # 4 brazos de piedra abrazando la columna, con huesos de garras
    for sgn in (-1,1):
        for (y0,y1,reach) in ((36,30,13),(28,20,12)):
            p0=(C+sgn*5,y0,C+4); p1=(C+sgn*reach,y0+3,C+7); p2=(C+sgn*(reach-4),y1,C+11)
            s.line(p0,p1,3.4,BASALT,4); s.line(p1,p2,3,BASALT,4)
            for dz in (-1,0,1): s.line(p2,(p2[0]-sgn*2,p2[1]-3,p2[2]+1+dz),1,BONE)
    # vendas de seda en espiral alrededor de la columna
    for y in range(6,39):
        for a in range(0,360,3):
            if abs(((a+y*11)%120)-0)<14:
                r=6.9 if y>=8 else 8.1
                s.px(int(round(C-.5+math.cos(math.radians(a))*r)),y,int(round(C-.5+math.sin(math.radians(a))*r)),SILK if (a//3)%5 else SILKD,2)
    # hilos hasta el suelo y ofrendas: dagas clavadas y fardo
    for a in (30,150,250,330):
        thread(s,(C+math.cos(math.radians(a))*6,34,C+math.sin(math.radians(a))*6),(C+math.cos(math.radians(a))*14,3,C+math.sin(math.radians(a))*14))
    for (x,z,lean) in ((C-9,C+10,1),(C+8,C+11,-1)):
        s.line((x,3,z),(x+lean*2,10,z+1),1.4,BLADE); s.box(x+lean*2-1,10,z,x+lean*2+2,11,z+2,HILT); s.line((x+lean*2,11,z+1),(x+lean*3,14,z+1),1.2,HILT)
    s.ell(C+1,5,C+11,3.5,2.5,2.5,SILK)
    return s

# ---------- 5. Nido de seda (cama)
def nest():
    s=Scene(15); C=16
    s.ell(C,5,C,15.5,7,14,SILK,3)
    s.ell(C,9,C,12.5,6,11,SILK)
    s.clear(0,8,0,32,20,32)
    for x in range(0,32):
        for z in range(0,32):
            if ((x+.5-C)/12.5)**2+((z+.5-C)/11)**2<1:
                s.px(x,7,z,CLOTH if hsh(x//3,z//3)<0.6 else HIDE,3)
    for x in range(0,32):
        for z in range(0,32):
            d=((x+.5-C)/15.5)**2+((z+.5-C)/14)**2
            if 0.62<d<1:
                for y in range(5,10 if (x+z)%5 else 11): s.px(x,y,z,SILK if (x*3+z)%7 else SILKD,2)
    for i in range(12):
        a=i/12*2*math.pi; thread(s,(C+math.cos(a)*15,10,C+math.sin(a)*13.5),(C+math.cos(a)*18,0,C+math.sin(a)*17))
    s.line((C-6,8,C+3),(C+2,8,C+7),1.6,BONE); s.ell(C+6,9,C-4,3,2.5,3,BONE); s.px(C+5,9,C-1,BONED,0); s.px(C+7,9,C-1,BONED,0)
    s.ell(C-5,9,C-5,4,2,3,CLOTH)
    return s

# ---------- 6. Telar de seda
def loom():
    s=Scene(16)
    for x in (3,27):
        s.box(x,0,8,x+3,30,11,DWOOD); s.box(x-1,0,5,x+4,2,14,DWOOD)
    s.box(3,27,8,30,30,11,DWOODX); s.box(3,6,8,30,8,11,DWOODX)
    s.box(6,14,10,27,16,13,DWOODX)
    for x in range(6,27):
        if x%2==0: thread(s,(x,8,9),(x,27,9))
    for y in range(8,17):
        for x in range(6,27):
            s.px(x,y,10,CLOTH if (x+y)%4 else SILKD,3)
    # bobinas y ovillos
    for (x,z) in ((5,22),(12,24),(21,25)):
        s.cyl(x,z,2.6,0,6,SILK,2); s.cyl(x,z,1,6,8,DWOOD,0)
    s.ell(27,3,23,3.5,3,3.5,SILK); thread(s,(27,4,23),(22,1,29))
    s.line((14,1,18),(24,1,19),1.4,BONE)
    return s

# ---------- 7. Armero de dagas
def rack():
    s=Scene(17)
    for x in (3,26):
        s.box(x,0,12,x+3,28,15,DWOOD); s.box(x-2,0,10,x+5,2,17,DWOOD)
    s.box(2,24,12,30,27,15,DWOODX); s.box(2,12,12,30,14,15,DWOODX)
    for (x,y) in ((8,24),(12,24),(16,24),(20,24),(10,12),(18,12)):
        s.box(x-1,y-2,15,x+2,y+2,17,HILT)
        s.line((x,y-2,16),(x,y-11,16.5),1.6,BLADE,t2=1)
        s.box(x-2,y-3,15,x+3,y-2,17,IRON)
    for y in (25,13):
        for x in range(4,28,3): s.px(x,y,15,SILK,1)
    s.box(10,0,20,18,3,25,BASALT); s.ell(23,1.5,21,2.5,1.5,2,OLDB)
    return s

# ---------- 8. Colgadero de presas (2 bloques)
def larder():
    s=Scene(18)
    s.line((4,0,6),(8,60,14),3.4,DWOOD); s.line((28,0,6),(24,60,14),3.4,DWOOD)
    s.line((4,0,24),(8,60,16),3.0,DWOOD); s.line((28,0,24),(24,60,16),3.0,DWOOD)
    s.box(4,58,13,28,61,17,DWOODX)
    for (x,len_,top) in ((10,18,58),(16,24,58),(22,14,58)):
        thread(s,(x,top,15),(x,top-5,15))
        y1=top-5; y0=y1-len_
        for y in range(y0,y1):
            t=(y-(y0+y1)/2)/(len_/2); r=4.2*math.sqrt(max(0,1-t*t))
            for X in range(int(x-r-1),int(x+r+2)):
                for Z in range(int(15-r-1),int(15+r+2)):
                    if (X+.5-x)**2+(Z+.5-15)**2<=r*r: s.px(X,y,Z,SILKD if (y+X)%5==0 else SILK,2)
    s.line((16,33,19),(18,30,21),1.6,SKIN)
    s.ell(16,1,15,6,1.2,5,OLDB)
    for (x,z) in ((6,6),(26,6),(6,24),(26,24)): s.ell(x,1,z,3,1.2,3,BASALT)
    return s

# ---------- 9. Restos envueltos (suelo)
def remains():
    s=Scene(19); C=16
    s.ell(C,0,C,15,2,14,SILKD,3); s.clear(0,-3,0,32,0,32)
    s.ell(10,3,12,6,3,3.5,SILK); s.ell(22,2.5,20,4,2.5,3,SILK); s.ell(18,3,9,3,3,3,SILK)
    s.ell(12,3,22,4,3.5,4,IRON); s.box(9,1,22,16,2,27,IRON)  # casco goblin abollado
    s.line((20,2,12),(28,3,16),1.6,BONE); s.ell(27.5,3,16.5,1.4,1.4,1.4,BONE)
    s.ell(23,4,25,3.5,3.5,3.5,BONE); s.px(22,4,28,BONED,0); s.px(24,4,28,BONED,0); s.box(21,2,27,26,3,29,BONE)
    for i in range(10):
        a=i/10*2*math.pi; thread(s,(C+math.cos(a)*15,1,C+math.sin(a)*14),(C+math.cos(a+2)*6,4,C+math.sin(a+2)*6))
    return s


PROPS = [
    ("chitine_idol", idol, 2, True),
    ("chitine_cocoon", cocoon, 2, True),
    ("chitine_egg_sack", eggs, 1, True),
    ("chitine_silk_nest", nest, 1, True),
    ("chitine_loom", loom, 1, True),
    ("chitine_dagger_rack", rack, 1, True),
    ("chitine_larder", larder, 2, True),
    ("chitine_wrapped_remains", remains, 1, True),
]


def retarget(model):
    """The goblin helpers point the textures to goblin_props/: point them to chitine_props/."""
    return json.loads(json.dumps(model).replace("goblin_props/", "chitine_props/"))


if __name__ == "__main__":
    for name, design, cells, rot in PROPS:
        size, tex, models, vox = g.build(name, design, cells, rot)
        tall = cells > 1
        g.png(f"{g.ROOT}/textures/block/chitine_props/{name}.png", tex, size, size)
        all_elements = []
        for part, els in models.items():
            g.write_json(f"{g.ROOT}/models/block/chitine_props/{name}{part}.json", retarget(g.block_model(name, els)))
            shift = 16 if part == "_upper" else 0
            for e in els:
                e2 = json.loads(json.dumps(e))
                e2["from"][1] += shift
                e2["to"][1] += shift
                all_elements.append(e2)
        g.write_json(f"{g.ROOT}/models/item/{name}.json", retarget(g.item_model(name, all_elements, tall)))
        g.write_json(f"{g.ROOT}/blockstates/{name}.json", retarget(g.blockstate(name, tall)))
        info = ", ".join(f"{part or 'model'}: {len(els)} elements, bounds {g.bounds(vox[part])}" for part, els in models.items())
        print(f"{name}: texture {size}x{size}; {info}")
