# Generates the goblin camp props (fase 32): totem, stool, table, cot, stew pot, skull pike, banner, loot sack and
# bone pile. Each prop is designed as voxel art at 32 voxels per block (the shapes below), then meshed into plain
# JSON block models (greedy boxes, coordinates in half pixels) with one texture atlas per prop (1 texel = 1 voxel).
#   blockstates/<id>.json                       4 facings (and lower/upper halves for the 2-block props)
#   models/block/goblin_props/<id>[_lower|_upper].json
#   models/item/<id>.json                       the whole prop, with inventory/hand transforms
#   textures/block/goblin_props/<id>.png        texture atlas
# The designs face south (+z); the models face north like the spiked barricade, so they are turned 180 degrees
# (except the cot, whose pillow is already at the north: a bed points its head to FACING).
# Usage (from the project root):
#   python tools/generate_goblin_props.py

import random, math

def h(c):
    c=c.lstrip('#'); return tuple(int(c[i:i+2],16) for i in (0,2,4))
def hsh(*a):
    v=0
    for t in a: v=(v*1000003 ^ (t*2654435761 & 0xffffffff)) & 0xffffffff
    v ^= v>>13; v=(v*1274126177)&0xffffffff; v^=v>>16
    return v/0xffffffff

class Scene:
    def __init__(s, seed=1):
        s.v={}; s.emit=set(); s.rng=random.Random(seed)
    def col(s, pal, j, p):
        if callable(pal): c=pal(*p)
        elif isinstance(pal,list): c=s.rng.choice(pal)
        else: c=pal
        d=s.rng.randint(-j,j) if j else 0
        return tuple(max(0,min(255,a+d)) for a in c)
    def set(s,p,pal,j=4,emit=False):
        s.v[p]=s.col(pal,j,p)
        if emit: s.emit.add(p)
        else: s.emit.discard(p)
    def box(s,x0,y0,z0,x1,y1,z1,pal,j=4,emit=False):
        for x in range(x0,x1):
            for y in range(y0,y1):
                for z in range(z0,z1): s.set((x,y,z),pal,j,emit)
    def px(s,x,y,z,pal,j=3,emit=False): s.set((x,y,z),pal,j,emit)
    def clear(s,x0,y0,z0,x1,y1,z1):
        for x in range(x0,x1):
            for y in range(y0,y1):
                for z in range(z0,z1): s.v.pop((x,y,z),None); s.emit.discard((x,y,z))
    def rm(s,p): s.v.pop(p,None); s.emit.discard(p)
    def cyl(s,cx,cz,r,y0,y1,pal,j=4,emit=False,rfn=None):
        for y in range(y0,y1):
            rr=rfn(y) if rfn else r
            for x in range(int(cx-rr-1),int(cx+rr+2)):
                for z in range(int(cz-rr-1),int(cz+rr+2)):
                    if (x+.5-cx)**2+(z+.5-cz)**2<=rr*rr: s.set((x,y,z),pal,j,emit)
    def ell(s,cx,cy,cz,rx,ry,rz,pal,j=4,emit=False):
        for x in range(int(cx-rx-1),int(cx+rx+2)):
            for y in range(int(cy-ry-1),int(cy+ry+2)):
                for z in range(int(cz-rz-1),int(cz+rz+2)):
                    if ((x+.5-cx)/rx)**2+((y+.5-cy)/ry)**2+((z+.5-cz)/rz)**2<=1: s.set((x,y,z),pal,j,emit)
    def line(s,a,b,t,pal,j=4,emit=False,t2=None):
        # thick line from a to b, thickness t (tapers to t2)
        n=int(max(abs(b[i]-a[i]) for i in range(3))*2)+1
        t2=t if t2 is None else t2
        for i in range(n+1):
            f=i/n; c=[a[k]+(b[k]-a[k])*f for k in range(3)]; tt=t+(t2-t)*f
            r=tt/2
            for x in range(int(c[0]-r),int(c[0]+r)+1):
                for y in range(int(c[1]-r),int(c[1]+r)+1):
                    for z in range(int(c[2]-r),int(c[2]+r)+1):
                        if (x+.5-c[0])**2+(y+.5-c[1])**2+(z+.5-c[2])**2<=max(r,0.6)**2: s.set((x,y,z),pal,j,emit)
    def paint(s,pts,pal,j=3,emit=False):
        for p in pts:
            if p in s.v: s.set(p,pal,j,emit)
    def surface(s, cond, pal, j=3, emit=False):
        """recolor exposed voxels satisfying cond(x,y,z)"""
        pts=[p for p in s.v if cond(*p) and any((p[0]+dx,p[1]+dy,p[2]+dz) not in s.v for dx,dy,dz in ((1,0,0),(-1,0,0),(0,1,0),(0,0,1),(0,0,-1)))]
        s.paint(pts,pal,j,emit)
    def merge(s,o,ox=0,oy=0,oz=0,k=1):
        for (x,y,z),c in o.v.items():
            for a in range(k):
                for b in range(k):
                    for cc in range(k):
                        p=(x*k+a+ox,y*k+b+oy,z*k+cc+oz); s.v[p]=c
                        if (x,y,z) in o.emit: s.emit.add(p)



def mix(a,b,t): return tuple(int(a[i]+(b[i]-a[i])*t) for i in range(3))
def grain(base, dark, axis='y', scale=1.0, knot=0.0):
    # wood grain: stripes along axis
    def f(x,y,z):
        if axis=='y': u,v,w=x,z,y
        elif axis=='x': u,v,w=y,z,x
        else: u,v,w=x,y,z
        t=hsh(u,v)*0.7 + 0.3*hsh(u,v,w//5)
        c=mix(base,dark,t*0.75)
        if knot and hsh(u//3,v//3,w//4,7)<knot: c=mix(c,(20,12,8),0.5)
        return c
    return f
def noisy(cols):
    def f(x,y,z): return cols[int(hsh(x,y,z)*len(cols))%len(cols)]
    return f

BARK=grain(h('#5A3424'),h('#2A170F'),'y',knot=0.03)
BARKX=grain(h('#5A3424'),h('#2A170F'),'x',knot=0.03)
BARKZ=grain(h('#5A3424'),h('#2A170F'),'z',knot=0.03)
PLANKX=grain(h('#80593A'),h('#4E3322'),'x')
PLANKZ=grain(h('#80593A'),h('#4E3322'),'z')
PALE=grain(h('#EADBB8'),h('#BFA680'),'y')
ROPE=noisy([h('#D9CCA8'),h('#C8B993'),h('#B5A57E'),h('#E2D6B4')])
BONE=noisy([h('#ECE3CC'),h('#E0D5BA'),h('#F3ECDA'),h('#D4C7A8')])
BONED=h('#20160F')
RED=noisy([h('#A2301F'),h('#8C2619'),h('#B53A24'),h('#7E2216')])
MINT=noisy([h('#7FF5C4'),h('#5EE3AE'),h('#A8FFDC'),h('#4FD39E')])
MINTD=h('#1E6B52')
STONE=noisy([h('#5F5E5A'),h('#6C6A64'),h('#53524E'),h('#7A776F'),h('#4A4946')])
MOSS=noisy([h('#4E6B2E'),h('#5A7A34'),h('#3F5A26')])
HIDE=noisy([h('#8A6644'),h('#7A5A3A'),h('#96724C'),h('#6C4E32')])
HIDED=h('#4A3420')
FUR=noisy([h('#6E5A44'),h('#5E4C38'),h('#7E6850'),h('#4E3E2E')])
STRAW=noisy([h('#D6B85E'),h('#C9A94E'),h('#B8963F'),h('#E2C76E'),h('#A88A3A')])
OLIVE=noisy([h('#5E6B3A'),h('#55613A'),h('#68753F'),h('#4C5730')])
DRED=noisy([h('#6A2420'),h('#5E1E1A'),h('#781F1A'),h('#4E1814')])
IRON=noisy([h('#3E3E42'),h('#323236'),h('#4A4A4E'),h('#2A2A2E')])
RUSTI=noisy([h('#5A3E2E'),h('#3E3E42'),h('#4A4A4E')])
GOLD=noisy([h('#F0C848'),h('#E3B53A'),h('#C99A2A'),h('#FFE070')])
SILVER=noisy([h('#C8C8D0'),h('#AEB0B8'),h('#E0E0E8')])
STEW=noisy([h('#6E7A3A'),h('#7C8A40'),h('#5E6A30'),h('#8A9848')])
EMBER=noisy([h('#FF9A2E'),h('#E86A1E'),h('#FFC24A'),h('#C8441A')])
CLAY=noisy([h('#9A5A3A'),h('#8A4E30'),h('#A86844')])
SKIN=noisy([h('#6E8B3D'),h('#66833A'),h('#759443')])
DIRT=noisy([h('#3E3326'),h('#463A2A'),h('#352B20')])
WAX=noisy([h('#E8E0C0'),h('#D8CFA8')])
FEATH=noisy([h('#2A2A30'),h('#3A3A44')])

def skull(s,cx,by,cz,w=12,glow=True,face=1):
    # skull facing +z ; w = width
    r=w/2
    s.ell(cx,by+r*0.9,cz,r,r*0.85,r*0.95,BONE)
    s.box(int(cx-r*0.6),by,int(cz),int(cx+r*0.6),int(by+r*0.5),int(cz+r*0.95),BONE)  # jaw
    zf=int(cz+r*0.95)
    for sx in (-1,1):
        ex=int(cx+sx*r*0.38)
        for dx in (-1,0):
            for dy in (0,1):
                p=(ex+dx if sx<0 else ex+dx+1, int(by+r*0.85)+dy, zf-1)
                s.rm((p[0],p[1],p[2]+1)); s.rm((p[0],p[1],p[2]+2))
                s.px(p[0],p[1],p[2],MINT if glow else BONED,0,glow)
    s.rm((int(cx),int(by+r*0.55),zf)); s.px(int(cx),int(by+r*0.55),zf-1,BONED,0)
    for x in range(int(cx-r*0.5),int(cx+r*0.5)+1):
        if x%2==0: s.px(x,by,zf,BONED,0)
        s.px(x,by+1,zf,BONE)

def totem():
    s=Scene(31); C=16
    # stone platform
    for (x,z,r,hh) in ((C,C,14,3),):
        s.cyl(x,z,r,0,hh,STONE,6)
    rnd=random.Random(2)
    for i in range(14):
        a=i/14*2*math.pi; x=C+math.cos(a)*13; z=C+math.sin(a)*13
        s.ell(x,3,z,2.6+rnd.random(),2+rnd.random()*1.5,2.6+rnd.random(),STONE,6)
    s.surface(lambda x,y,z: y>=4 and hsh(x,y,z,9)<0.35, MOSS)
    # trunk
    s.cyl(C,C,8.5,3,52,BARK,0,rfn=lambda y: 8.5 if y>6 else 9.5)
    # ---- maw (front +z), y 9-23
    for y in range(9,24):
        for x in range(9,24):
            z=int(C+math.sqrt(max(0,8.5**2-(x+.5-C)**2)))
            if (x+.5-C)**2/36+(y-16)**2/30<1:
                for dz in range(0,4): s.rm((x,y,z-dz))
                s.px(x,y,z-4,BONED,0)
    s.surface(lambda x,y,z: z>=C+4 and 1<((x+.5-C)**2/36+(y-16)**2/30)<1.6, RED)
    for x in range(11,22,2):
        top=21-(abs(x+.5-C)>3)
        s.line((x,top,22),(x+.5,top-4,21),2.2,BONE,t2=0.8)
    for x in range(12,21,3):
        s.line((x,11,22),(x+.5,14,21),2,BONE,t2=0.8)
    s.box(13,12,19,20,13,22,DRED)  # tongue
    # rope bands with teeth
    for yb in (26,49):
        s.cyl(C,C,9.2,yb,yb+2,ROPE)
    for a in range(0,360,30):
        x=C+math.cos(math.radians(a))*9.6; z=C+math.sin(math.radians(a))*9.6
        s.line((x,26,z),(x,23,z),1.4,BONE,t2=0.6)
    # ---- the eye y29-41
    for y in range(29,42):
        for x in range(8,25):
            if (x+.5-C)**2/49+(y-35)**2/(14 if y>=35 else 22)<1:
                z=int(C+math.sqrt(max(0,8.5**2-(x+.5-C)**2)))
                s.rm((x,y,z)); s.px(x,y,z-1,PALE,0)
    for y in range(31,40):
        for x in range(12,21):
            if (x+.5-C)**2/12+(y-35.5)**2/16<1:
                s.px(x,y,24,MINT,0,True); s.px(x,y,25,MINT,0,True) if (x+.5-C)**2/6+(y-35.5)**2/9<1 else None
    for y in range(33,39): s.px(C,y,26,BONED,0)
    s.surface(lambda x,y,z: z>=C+5 and (y in (28,29,42,43)) and abs(x+.5-C)<8, RED)
    for x in (9,12,16,20,23):  # painted rays below eye
        for y in range(27,29): s.paint([(x,y,zz) for zz in range(20,27)],RED)
    # spiral painted on both sides
    def spiral(u,v):
        r=math.hypot(u,v); t=math.atan2(v,u)
        k=(r-1.1*(t+math.pi))/(1.1*2*math.pi)
        return r<9 and abs(k-round(k))<0.18
    s.surface(lambda x,y,z: (x>=C+6 or x<=C-7) and spiral(z+.5-C,y-36) and 26<y<47, RED)
    s.surface(lambda x,y,z: z<=C-6 and spiral(x+.5-C,y-14) and 6<y<24, RED)
    # crossbar with fetishes
    s.box(0,44,14,32,47,18,BARKX,0)
    s.box(-1,44,14,0,47,18,PALE); s.box(32,44,14,33,47,18,PALE)
    hangs=[(1,'skull'),(5,'ear'),(9,'rag'),(23,'rag'),(27,'ear'),(31,'skull')]
    for x,kind in hangs:
        ln=4 if kind!='rag' else 1
        s.box(x,44-ln,16,x+1,44,17,ROPE)
        if kind=='skull': skull(s,x+.5,34,16,6,glow=False)
        if kind=='ear':
            s.box(x-1,37,16,x+2,40,17,SKIN); s.box(x,35,16,x+1,37,17,SKIN); s.px(x,34,16,SKIN)
        if kind=='rag':
            for dx in range(-1,3):
                ln2=5+int(hsh(x,dx)*6)
                s.box(x+dx,44-ln2,18,x+dx+1,44,19,DRED)
    # feathers on crossbar ends
    for x in (3,29):
        s.line((x,47,16),(x+(2 if x<16 else -2),55,16),1.6,FEATH,t2=0.6)
    # ---- head: carved cap, big skull, ram horns, crystal cluster
    s.cyl(C,C,9.5,52,54,BARK)
    s.box(10,52,24,23,54,26,RED)
    skull(s,C,54,C+1,14,glow=True)
    for side in (-1,1):
        pts=[]
        for i in range(26):
            t=i/25*1.75*math.pi
            r=5.5-2.6*i/25
            pts.append((C+side*(6+r*math.sin(t)*0.9+i*0.25), 61+r*math.cos(t)-1, C+1+r*math.sin(t)*0.35))
        for i in range(len(pts)-1):
            s.line(pts[i],pts[i+1],3.6-2.4*i/25,PALE,j=3)
        for i in range(0,len(pts)-1,4): s.paint([tuple(int(v) for v in pts[i])],h('#A68C66'))
    # crystals
    for (bx,bz,ht,dx,dz) in ((16,15,7,0,0),(13,17,4,-2,1),(19,16,5,2,-1)):
        s.line((bx,64,bz),(bx+dx,64+ht,bz+dz),3.6,MINT,emit=True,t2=0.8)
    # offerings at the base: candles and a bowl of ears
    for (x,z) in ((6,25),(26,24)):
        s.box(x,4,z,x+2,9,z+2,WAX); s.px(x,9,z,MINT,0,True); s.px(x,10,z,MINT,0,True); s.px(x+1,4,z+2,WAX)
    s.cyl(16,28.5,3.5,4,6,CLAY); s.cyl(16,28.5,2.5,5,6,SKIN)
    s.px(15,6,28,SKIN); s.px(17,6,29,SKIN)
    return s

def stool():
    s=Scene(7); C=16
    legs=[(8,9),(24,11),(14,25)]
    for (x,z) in legs:
        s.line((x,0,z),(C+(x-C)*0.45,13,C+(z-C)*0.45),3,BARK)
    # rope lashing ring
    for i in range(3):
        a=legs[i]; b=legs[(i+1)%3]
        s.line((a[0]*0.75+C*0.25,5,a[1]*0.75+C*0.25),(b[0]*0.75+C*0.25,5,b[1]*0.75+C*0.25),1.3,ROPE)
    # log slice
    s.cyl(C,C,9,12,16,BARK,0)
    for y in (15,):
        for x in range(6,27):
            for z in range(6,27):
                r=math.hypot(x+.5-C,z+.5-C)
                if r<8.2:
                    t=(r%2.2)/2.2
                    s.px(x,y,z,mix(h('#D2BC92'),h('#9C8258'),0.6 if t<0.3 else 0.1),4)
    s.px(C,15,C,h('#6E5034')); s.line((C,16,C),(C+7,16,C+3),0.8,h('#4A3420'))  # crack
    # fur pelt over 2/3 of the seat, with tufts hanging over the front
    for x in range(7,26):
        for z in range(10,27):
            if math.hypot(x+.5-C,z+.5-C)<9.4 and z+x*0.5<24:
                s.px(x,16,z,FUR); 
                if hsh(x,z)<0.3: s.px(x,17,z,FUR)
    for z in range(9,20):
        x=int(C-math.sqrt(max(0,9.4**2-(z+.5-C)**2)))
        ln=2+int(hsh(z,3)*5)
        for y in range(16-ln,16): s.px(x,y,z,FUR)
    for x in range(8,22):
        z=int(C-math.sqrt(max(0,9.4**2-(x+.5-C)**2)))
        ln=2+int(hsh(x,4)*5)
        for y in range(16-ln,16): s.px(x,y,z,FUR)
    return s

def table():
    s=Scene(11)
    for (x,z) in ((4,4),(26,5),(5,26),(27,26)):
        s.line((x+(1 if x<16 else -1)*1.5,0,z),(x,19,z),3,BARK)
    s.line((5,6,5),(27,12,26),1.3,ROPE); s.line((27,6,5),(5,12,26),1.3,ROPE)
    for (x,z) in ((4,4),(26,5),(5,26),(27,26)): s.box(x-2,17,z-2,x+3,19,z+3,ROPE) if False else None
    # top planks
    planks=[(1,9),(10,19),(20,31)]
    for i,(z0,z1) in enumerate(planks):
        s.box(1-i,19,z0,31+(i==1)*2,22,z1,PLANKX,3)
        s.box(1-i,19,z1-1,31,20,z1,h('#3A2618'))
    s.clear(26,19,20,31,22,26); s.clear(29,19,26,31,22,31)   # broken corner
    for x in (3,29):
        for z0,z1 in planks:
            s.px(x,22,(z0+z1)//2,IRON,0)
    # tankard with grog
    s.cyl(7,7,3,22,30,PLANKZ,0); s.cyl(7,7,3.2,23,24,IRON); s.cyl(7,7,3.2,28,29,IRON)
    s.cyl(7,7,2,29,30,STEW); s.px(7,30,7,h('#C8D890')); s.px(8,30,6,h('#C8D890'))
    s.line((10.5,23,7),(11.5,26,7),1.4,PLANKZ); s.line((11.5,26,7),(10.5,28,7),1.4,PLANKZ)
    # bowl of stew with bone
    s.cyl(19,15,5,22,25,CLAY); s.cyl(19,15,4,24,25,STEW)
    s.line((16,25,13),(25,27,18),2,BONE); s.ell(15.5,25,12.5,1.5,1.5,1.5,BONE); s.ell(25.5,27,18.5,1.6,1.5,1.6,BONE)
    # dagger stuck in the table
    s.line((10,22,22),(10,30,22),1.4,SILVER,t2=1.0); s.box(8,30,21,13,31,23,IRON); s.box(9,31,21,11,36,23,HIDED); s.box(9,36,21,11,37,23,IRON)
    # candle stub
    s.box(25,22,9,28,26,12,WAX); s.box(28,22,10,29,24,11,WAX); s.px(26,26,10,h('#FFD060'),0,True); s.px(26,27,10,h('#FFF0A0'),0,True)
    # bone dice
    s.box(13,22,26,15,24,28,BONE); s.px(14,24,27,BONED,0); s.box(16,22,27,18,24,29,BONE)
    # drumstick
    s.ell(5,23,17,2.4,1.6,3,h('#8A4E2A')); s.line((5,23,20),(5,23,23),1,BONE)
    return s

def bed():
    s=Scene(13)
    # frame of branches tied at corners
    s.line((1,1.5,1),(1,1.5,31),2.6,BARK); s.line((30,1.5,1),(30,1.5,31),2.6,BARK)
    s.line((0,3,2),(31,3,2),2.4,BARKX); s.line((0,3,29),(31,3,29),2.4,BARKX)
    for (x,z) in ((1,2),(30,2),(1,29),(30,29)): s.box(x-1,2,z-1,x+2,5,z+2,ROPE)
    # straw mattress
    for x in range(2,30):
        for z in range(3,29):
            ht=4+int(hsh(x,z)*2)+(1 if 6<x<26 and 6<z<26 else 0)
            for y in range(1,ht): s.px(x,y,z,STRAW,6)
    rnd=random.Random(5)
    for i in range(40):  # loose straws
        x=rnd.randint(0,31); z=rnd.choice([rnd.randint(0,31)]); 
        if 3<x<29 and 3<z<29: continue
        a=rnd.random()*math.pi
        s.line((x,1,z),(x+math.cos(a)*4,1,z+math.sin(a)*4),0.8,STRAW)
    # ragged blanket
    for x in range(3,30):
        for z in range(10,30):
            edge = z>=28 and hsh(x,1)<0.5
            if edge: continue
            c=OLIVE
            if 4<=x<=13 and 18<=z<=27: c=DRED
            if 18<=x<=27 and 11<=z<=17: c=HIDE
            s.px(x,7+(1 if 8<x<24 else 0),z,c)
            if x in (3,29): 
                for y in range(4,8): s.px(x,y,z,OLIVE)
    for x in range(3,30): 
        if hsh(x,9)<0.6:
            for y in range(4,8): s.px(x,y,29,OLIVE)
    # stitches around patches
    for x in range(4,14,2): s.px(x,9,17,ROPE); s.px(x,9,28,ROPE)
    for z in range(18,28,2): s.px(14,9,z,ROPE); s.px(3,8,z,ROPE)
    for x in range(18,28,2): s.px(x,9,10,ROPE); s.px(x,9,18,ROPE)
    s.box(7,8,12,9,9,14,BONED,0)   # hole
    # sack pillow
    s.ell(16,9,6,9,3.2,4,HIDE)
    for x in range(8,25,3): s.px(x,10,9,HIDED,0)
    s.box(6,7,5,8,11,8,ROPE); s.box(24,7,5,26,11,8,ROPE)
    # rag doll
    s.ell(24,10,20,2,1.4,3,DRED); s.ell(24,10.5,24,1.6,1.6,1.6,h('#C8B993'))
    s.px(23,11,25,BONED,0); s.px(25,11,25,BONED,0); s.line((22,10,19),(20,9,18),1,DRED); s.line((26,10,19),(28,9,18),1,DRED)
    # gnawed bone on floor
    s.line((26,1,31),(31,1,33),1.6,BONE); s.ell(31.5,1,33.5,1.3,1.2,1.3,BONE)
    return s

def pot():
    s=Scene(17); C=16
    # stone ring + logs + flames
    for i in range(10):
        a=i/10*2*math.pi; s.ell(C+math.cos(a)*11,1.5,C+math.sin(a)*11,2.6,2,2.6,STONE)
    s.cyl(C,C,9,0,1,h('#2A2420'),6)
    s.line((9,2,13),(23,3,19),3,BARKX); s.line((10,2,21),(22,3,11),3,BARKZ)
    s.surface(lambda x,y,z: y<=4 and abs(x-C)<5 and abs(z-C)<5, EMBER, emit=True)
    for (x,z,ht) in ((14,15,6),(17,16,8),(16,18,5),(19,14,5)):
        s.line((x,3,z),(x,3+ht,z),2.4,EMBER,emit=True,t2=0.6)
    # tripod
    top=(C,40,C)
    for (x,z) in ((1,4),(31,6),(15,31)):
        s.line((x,0,z),top,2.4,BARK)
    s.box(14,37,14,19,40,19,ROPE)
    for y in range(26,37): s.px(C,y,C,IRON if y%2 else RUSTI,0)
    # pot (bulging)
    s.cyl(C,C,0,9,25,IRON,0,rfn=lambda y: 9.2-((y-16)**2)/28)
    s.cyl(C,C,8.4,24,26,IRON,0); s.cyl(C,C,7,24,26,STEW,0)
    s.line((C-8,26,C),(C,29,C),1,IRON); s.line((C+8,26,C),(C,29,C),1,IRON)
    for (x,z) in ((13,14),(19,18),(15,19)): s.px(x,26,z,h('#A8B860')); 
    s.ell(17,25.5,14,1.5,1,1.5,h('#A8B860'))
    s.line((12,25,17),(9,33,20),1.8,BONE); s.ell(8.7,33.5,20.3,1.4,1.4,1.4,BONE)
    s.line((20,25,13),(25,34,9),1.4,PLANKZ); s.ell(19.5,25,13.5,2,1,2,PLANKZ)  # ladle
    for y in (12,18): s.cyl(C,C,9.4-((y-16)**2)/28,y,y+1,RUSTI,0)
    return s

def skullpike():
    s=Scene(19); C=16
    s.ell(C,0,C,7,3,7,DIRT); 
    for i in range(6):
        a=i/6*2*math.pi; s.ell(C+math.cos(a)*6,1,C+math.sin(a)*6,2,1.6,2,STONE)
    s.line((C,0,C),(C,50,C),3.2,BARK)
    s.line((C,50,C),(C,58,C),3.2,PALE,t2=0.6)
    skull(s,C,38,C,14,glow=True)
    # stake goes through: re-show stake above skull
    s.line((C,50,C),(C,52,C),3.2,PALE)
    # red hand print + stripes on skull
    for (x,y) in ((11,47),(12,47),(11,48),(12,48),(10,49),(12,49),(13,49),(11,49)):
        s.paint([(x,y,zz) for zz in range(18,25)],RED)
    s.surface(lambda x,y,z: x>=21 and y in (46,47), RED)
    # small horns
    for side in (-1,1):
        s.line((C+side*5,48,C),(C+side*8,52,C),2.4,PALE,t2=1); s.line((C+side*8,52,C),(C+side*8,55,C-1),1,PALE)
    # ragged cloth strip wrapped below
    s.cyl(C,C,2.4,32,36,DRED)
    for k in range(5):
        x=C+2+k; ln=6+int(hsh(k,2)*8)
        s.box(x,36-ln,C+1,x+1,35,C+2,DRED)
    # string of ears
    s.line((C-2,34,C+2),(C-6,26,C+3),0.8,ROPE)
    for (x,y) in ((C-3,32),(C-5,28)):
        s.box(x-1,y-1,C+3,x+2,y+1,C+4,SKIN); s.px(x+2,y+1,C+3,SKIN)
    # feathers
    s.line((C+2,37,C-2),(C+7,44,C-4),1.6,FEATH,t2=0.6); s.line((C+1,37,C-2),(C+4,45,C-5),1.4,FEATH,t2=0.6)
    return s

def banner():
    s=Scene(23); C=16
    for i in range(6):
        a=i/6*2*math.pi; s.ell(C+math.cos(a)*5,1,C+math.sin(a)*5,2,1.6,2,STONE)
    s.line((C,0,C),(C,60,C),3.2,BARK)
    s.line((1,56,C),(31,56,C),2.8,BARKX)
    s.box(C-2,54,C-2,C+3,59,C+3,ROPE)
    skull(s,C,60,C,9,glow=True)
    # cloth: x 3..29, y 18..55 hanging in front, waving in z
    for x in range(3,30):
        bottom=18+int(hsh(x,4)*6)+(3 if x%7==3 else 0)
        for y in range(bottom,55):
            z=C+2+int(round(math.sin(x/4.0)*1.0))
            if hsh(x,y,3)<0.03 and y<50: continue  # holes
            s.px(x,y,z,DRED)
    def cloth(x,y): return (x,y,C+2+int(round(math.sin(x/4.0)*1.0)))
    # fang row at top
    for x in range(4,29,3):
        for dy in range(4): 
            for dx in range(-1+dy//2, 2-dy//2) if dy<3 else [0]:
                p=cloth(x+dx,52-dy); s.paint([p],BONE)
    # eye
    for y in range(36,48):
        for x in range(6,27):
            e=(x+.5-C)**2/90+(y-42)**2/(16 if y>=42 else 22)
            if e<1: s.paint([cloth(x,y)],BONE)
            if (x+.5-C)**2/10+(y-42)**2/12<1: s.paint([cloth(x,y)],MINT,emit=True)
            if x==C and abs(y-42)<3: s.paint([cloth(x,y)],BONED)
    # spiral
    for y in range(20,35):
        for x in range(6,27):
            u=x+.5-C; v=y-27.5; r=math.hypot(u,v); t=math.atan2(v,u)
            k=(r-1.0*(t+math.pi))/(1.0*2*math.pi)
            if r<7 and abs(k-round(k))<0.2: s.paint([cloth(x,y)],BONE)
    # teeth on the crossbar
    for x in range(2,31,3):
        s.line((x,55,C),(x,52,C+1),1.2,BONE,t2=0.6)
    return s

def sack():
    s=Scene(29); C=16
    s.ell(C,9,C,11,9.5,10,HIDE)
    s.clear(0,0,0,32,1,32)
    s.ell(C,19,C,5,3,5,HIDE)
    s.cyl(C,C,4,19,21,ROPE); s.ell(C,23,C,3,3,3,HIDE); s.ell(C+1,26,C,2,2,2,HIDE)
    s.line((C+3,20,C+4),(C+7,15,C+9),1,ROPE)
    # stitching seams
    s.surface(lambda x,y,z: x in (C,C+1) and z>C and y%3==0, ROPE)
    s.surface(lambda x,y,z: x in (C,C+1) and z>C and y%3!=0, HIDED)
    # patch
    s.surface(lambda x,y,z: 20<=x<=25 and 5<=y<=11 and z>C, OLIVE)
    # spilled coins, chalice, ring, gem
    rnd=random.Random(3)
    for i in range(26):
        x=rnd.randint(2,30); z=rnd.randint(22,34)
        s.box(x,0,z,x+2,1,z+2,GOLD)
        if rnd.random()<0.3: s.box(x,1,z,x+2,2,z+2,GOLD)
    s.cyl(28,24,3,0,1,SILVER); s.cyl(28,24,1,1,5,SILVER); s.cyl(28,24,3.4,5,10,SILVER,rfn=lambda y: 1.5+(y-5)*0.5)
    s.px(28,7,27,h('#C83A3A'),0)
    s.cyl(5,30,1.6,0,1,GOLD); s.px(5,1,30,h('#4AC8E8'),0,True)
    s.ell(9,1,26,1.5,1.5,1.5,h('#3A8AE8'),emit=True)
    return s

def bones():
    s=Scene(37); C=16
    for x in range(1,31):
        for z in range(1,31):
            if math.hypot(x-C,z-C)<14-hsh(x,z)*3: s.px(x,0,z,DIRT)
    # ribcage
    s.line((6,2,10),(18,2,10),2,BONE)
    for x in range(7,18,3):
        s.line((x,2,10),(x+1,6,14),1.4,BONE); s.line((x+1,6,14),(x+1,2,17),1.4,BONE)
    # femurs
    for (a,b) in (((4,1,22),(14,1,27)),((20,1,6),(28,2,12)),((22,1,26),(30,1,22))):
        s.line(a,b,2,BONE)
        for p in (a,b): s.ell(p[0],p[1]+.5,p[2],1.8,1.4,1.8,BONE)
    skull(s,22,1,15,10,glow=False)
    skull(s,9,1,24,7,glow=False)
    # goblin ear and a candle
    s.box(26,1,27,29,2,30,SKIN)
    s.box(3,1,4,5,6,6,WAX); s.px(3,6,4,MINT,0,True); s.px(3,7,4,MINT,0,True)
    return s



# ---------------------------------------------------------------------------------------------------------------
# Fitting: the designs are drawn at 32 voxels per block. Tall props must fit in 2 blocks (64 voxels).

def squash(s, y0, n):
    """Remove the horizontal slab y0..y0+n-1 and move everything above it down by n."""
    nv = {}
    ne = set()
    for (x, y, z), c in s.v.items():
        if y0 <= y < y0 + n:
            continue
        p = (x, y - n if y >= y0 + n else y, z)
        nv[p] = c
        if (x, y, z) in s.emit:
            ne.add(p)
    s.v, s.emit = nv, ne
    return s


def clip(s, ymax):
    s.v = {p: c for p, c in s.v.items() if 0 <= p[0] < 32 and 0 <= p[2] < 32 and 0 <= p[1] < ymax}
    return s


def rotate180(s):
    s.v = {(31 - x, y, 31 - z): c for (x, y, z), c in s.v.items()}
    return s


# id, design, number of block cells it occupies vertically, rotate (designs face south; models face north)
PROPS = [
    ("goblin_totem", lambda: squash(squash(totem(), 50, 2), 47, 2), 2, True),
    ("goblin_stool", stool, 1, True),
    ("goblin_table", table, 1, True),
    ("goblin_cot", bed, 1, False),          # pillow already at the north (the head of a bed points to FACING)
    ("goblin_stew_pot", pot, 1, True),
    ("goblin_skull_pike", skullpike, 2, True),
    ("goblin_banner", lambda: squash(banner(), 8, 4), 2, True),
    ("goblin_loot_sack", sack, 1, True),
    ("goblin_bone_pile", bones, 1, True),
]


# ---------------------------------------------------------------------------------------------------------------
# Meshing: greedy boxes over the occupied voxels, one texture atlas per prop (1 texel = 1 voxel = 1/32 block).

def greedy(occ):
    done = set()
    boxes = []
    for p in sorted(occ, key=lambda p: (p[1], p[2], p[0])):
        if p in done:
            continue
        x0, y0, z0 = p
        x1 = x0 + 1
        while (x1, y0, z0) in occ and (x1, y0, z0) not in done:
            x1 += 1
        z1 = z0 + 1
        while all((x, y0, z1) in occ and (x, y0, z1) not in done for x in range(x0, x1)):
            z1 += 1
        y1 = y0 + 1
        while all((x, y1, z) in occ and (x, y1, z) not in done for x in range(x0, x1) for z in range(z0, z1)):
            y1 += 1
        for x in range(x0, x1):
            for y in range(y0, y1):
                for z in range(z0, z1):
                    done.add((x, y, z))
        boxes.append((x0, y0, z0, x1, y1, z1))
    return boxes


def box_faces(b, occ):
    """Visible faces of a box: name -> (w, h, cell(u, v) -> voxel, any exposed)."""
    x0, y0, z0, x1, y1, z1 = b
    F = {
        "north": (x1 - x0, y1 - y0, lambda u, v: (x1 - 1 - u, y1 - 1 - v, z0), (0, 0, -1)),
        "south": (x1 - x0, y1 - y0, lambda u, v: (x0 + u, y1 - 1 - v, z1 - 1), (0, 0, 1)),
        "east": (z1 - z0, y1 - y0, lambda u, v: (x1 - 1, y1 - 1 - v, z1 - 1 - u), (1, 0, 0)),
        "west": (z1 - z0, y1 - y0, lambda u, v: (x0, y1 - 1 - v, z0 + u), (-1, 0, 0)),
        "up": (x1 - x0, z1 - z0, lambda u, v: (x0 + u, y1 - 1, z0 + v), (0, 1, 0)),
        "down": (x1 - x0, z1 - z0, lambda u, v: (x0 + u, y0, z1 - 1 - v), (0, -1, 0)),
    }
    out = {}
    for name, (w, hh, cell, d) in F.items():
        exposed = any(
            tuple(cell(u, v)[i] + d[i] for i in range(3)) not in occ for u in range(w) for v in range(hh))
        if exposed:
            out[name] = (w, hh, cell)
    return out


def pack(rects):
    """Shelf packing; rects = list of (key, w, h). Returns (size, {key: (x, y)})."""
    order = sorted(rects, key=lambda r: (-r[2], -r[1]))
    for size in (64, 128, 256, 512, 1024):
        x = y = shelf = 0
        pos = {}
        ok = True
        for key, w, hh in order:
            if x + w > size:
                x, y, shelf = 0, y + shelf, 0
            if y + hh > size:
                ok = False
                break
            pos[key] = (x, y)
            x += w
            shelf = max(shelf, hh)
        if ok:
            return size, pos
    raise ValueError("atlas too big")


def build(name, design, cells, rot):
    s = design()
    clip(s, 32 * cells if cells > 1 else 48)
    if rot:
        rotate180(s)
    parts = {"": s.v} if cells == 1 else {
        "_lower": {p: c for p, c in s.v.items() if p[1] < 32},
        "_upper": {(x, y - 32, z): c for (x, y, z), c in s.v.items() if y >= 32},
    }
    meshes = {}
    rects = []
    for part, vox in parts.items():
        occ = set(vox)
        boxes = greedy(occ)
        faces = []
        for i, b in enumerate(boxes):
            for fname, (w, hh, cell) in box_faces(b, occ).items():
                key = (part, i, fname)
                faces.append((key, b, fname, w, hh, cell))
                rects.append((key, w, hh))
        meshes[part] = (vox, boxes, faces)
    size, pos = pack(rects)
    tex = [[(0, 0, 0, 0)] * size for _ in range(size)]
    models = {}
    k = 16.0 / size
    for part, (vox, boxes, faces) in meshes.items():
        elements = {}
        for key, b, fname, w, hh, cell in faces:
            px, py = pos[key]
            for u in range(w):
                for v in range(hh):
                    tex[py + v][px + u] = vox[cell(u, v)] + (255,)
            face = {"uv": [round(px * k, 4), round(py * k, 4), round((px + w) * k, 4), round((py + hh) * k, 4)],
                    "texture": "#all"}
            if fname == "down" and b[1] == 0:
                face["cullface"] = "down"
            elements.setdefault(key[1], {})[fname] = face
        els = []
        for i, b in enumerate(boxes):
            if i not in elements:
                continue
            els.append({"from": [b[0] / 2, b[1] / 2, b[2] / 2], "to": [b[3] / 2, b[4] / 2, b[5] / 2],
                        "faces": elements[i]})
        models[part] = els
    return size, tex, models, {part: mesh[0] for part, mesh in meshes.items()}


def bounds(vox):
    xs = [p[0] for p in vox]
    ys = [p[1] for p in vox]
    zs = [p[2] for p in vox]
    return [min(xs) / 2, min(ys) / 2, min(zs) / 2, (max(xs) + 1) / 2, (max(ys) + 1) / 2, (max(zs) + 1) / 2]


# ---------------------------------------------------------------------------------------------------------------
# Output

import json, os, struct, zlib

ROOT = "src/main/resources/assets/dungeonmanager"
NS = "dungeonmanager"


def png(path, px, w, hh):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    raw = b"".join(b"\x00" + b"".join(struct.pack("BBBB", *px[y][x]) for x in range(w)) for y in range(hh))

    def chunk(t, d):
        return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xFFFFFFFF)

    data = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, hh, 8, 6, 0, 0, 0)) \
        + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b"")
    with open(path, "wb") as f:
        f.write(data)


def write_json(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, separators=(",", ":"))
        f.write("\n")


def block_model(name, elements):
    return {"parent": "block/block", "ambientocclusion": False,
            "textures": {"particle": f"{NS}:block/goblin_props/{name}", "all": f"{NS}:block/goblin_props/{name}"},
            "elements": elements}


def item_model(name, elements, tall):
    s = 0.3 if tall else 0.625
    return {
        "parent": "block/block", "ambientocclusion": False,
        "textures": {"particle": f"{NS}:block/goblin_props/{name}", "all": f"{NS}:block/goblin_props/{name}"},
        "elements": elements,
        "display": {
            "gui": {"rotation": [30, 225, 0], "translation": [0, -3 if tall else 0, 0], "scale": [s, s, s]},
            "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.25, 0.25, 0.25]},
            "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [s * 0.8, s * 0.8, s * 0.8]},
            "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0],
                                      "scale": [0.375 * s / 0.625] * 3},
            "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 0, 0], "scale": [0.4 * s / 0.625] * 3},
            "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 0, 0], "scale": [0.4 * s / 0.625] * 3},
        },
    }


def blockstate(name, tall):
    rot = {"north": 0, "east": 90, "south": 180, "west": 270}
    variants = {}
    for facing, y in rot.items():
        halves = (("lower", "_lower"), ("upper", "_upper")) if tall else (("", ""),)
        for half, suffix in halves:
            v = {"model": f"{NS}:block/goblin_props/{name}{suffix}"}
            if y:
                v["y"] = y
            key = f"facing={facing}" + (f",half={half}" if half else "")
            variants[key] = v
    return {"variants": variants}


if __name__ == "__main__":
    for name, design, cells, rot in PROPS:
        size, tex, models, vox = build(name, design, cells, rot)
        tall = cells > 1
        png(f"{ROOT}/textures/block/goblin_props/{name}.png", tex, size, size)
        all_elements = []
        for part, els in models.items():
            write_json(f"{ROOT}/models/block/goblin_props/{name}{part}.json", block_model(name, els))
            shift = 16 if part == "_upper" else 0
            for e in els:
                e2 = json.loads(json.dumps(e))
                e2["from"][1] += shift
                e2["to"][1] += shift
                all_elements.append(e2)
        write_json(f"{ROOT}/models/item/{name}.json", item_model(name, all_elements, tall))
        write_json(f"{ROOT}/blockstates/{name}.json", blockstate(name, tall))
        info = ", ".join(f"{part or 'model'}: {len(els)} elements, bounds {bounds(vox[part])}" for part, els in models.items())
        print(f"{name}: texture {size}x{size}; {info}")
