"""Copperline's persistent Omni-Tool: authored sprites and slim, fitted geometry.

Run with stock Python 3. The 32px inventory drawing is deliberately composed for
the hotbar; the matching held model has real depth and open jaws. These are model
parts of ONE item, never crafting ingredients or registry entries.
"""
from __future__ import annotations

import argparse
import copy
import json
import math
import tempfile
from pathlib import Path

import project_table
from project_table import Pixels

ASSETS = Path(__file__).resolve().parents[2] / "demo/src/main/resources/assets/mycraft"
PARTS = tuple(f"base_{g}" for g in range(5)) + (
    "engineering", "drive", "honed_1", "honed_2", "impact_1", "impact_2",
    "counterweight", "saw", "tilling", "shearing", "broken")

# Light comes from the upper left. Hard edges and quiet dark grip are intentional:
# 32px gives metal bevels room without changing the inventory slot's dimensions.
INK = "202a2e"
STEEL = "586c72"
STEEL_LIGHT = "a7c4c5"
BRASS = "be9053"
BRASS_LIGHT = "f4d391"
BRASS_DARK = "6f4c30"
TEAL = "4b9a94"
TEAL_LIGHT = "a7e0cb"


def project(u, v):
    return 3 + 1.15 * v + u, 29 - 1.15 * v + u


def polygon(p, points, color):
    """Small deterministic scan converter; no antialiasing or raster dependency."""
    for y in range(p.h):
        for x in range(p.w):
            inside = False
            j = len(points) - 1
            for i, (px, py) in enumerate(points):
                qx, qy = points[j]
                if ((py > y + .5) != (qy > y + .5)
                        and x + .5 < (qx - px) * (y + .5 - py) / (qy - py) + px):
                    inside = not inside
                j = i
            if inside:
                p.dot(x, y, color)


def line(p, points, color, width=1):
    for (x0, y0), (x1, y1) in zip(points, points[1:]):
        steps = max(1, math.ceil(max(abs(x1-x0), abs(y1-y0)) * 2))
        for i in range(steps + 1):
            x, y = round(x0+(x1-x0)*i/steps), round(y0+(y1-y0)*i/steps)
            for dx in range(-(width//2), (width+1)//2):
                for dy in range(-(width//2), (width+1)//2):
                    if 0 <= x+dx < p.w and 0 <= y+dy < p.h:
                        p.dot(x+dx, y+dy, color)


class Drawing:
    def __init__(self):
        self.fixed, self.metal = Pixels(32, 32), Pixels(32, 32)

    def face(self, points, color, metal=False):
        polygon(self.metal if metal else self.fixed, [project(*q) for q in points], color)

    def stroke(self, points, color, metal=False, width=1):
        line(self.metal if metal else self.fixed, [project(*q) for q in points], color, width)

    def plate(self, u0, v0, u1, v1, color, metal=False):
        self.face(((u0,v0),(u1,v0),(u1,v1),(u0,v1)), color, metal)

    def ring(self, u, v, radius, color, center=INK, teeth=False, phase=0):
        # Keep the toothed silhouette and small dark axle readable at normal size.
        n = 16 if teeth else 12
        points = []
        for i in range(n):
            a = i*math.tau/n + phase
            r = radius * (.8 if teeth and i % 2 else 1)
            points.append((u+math.cos(a)*r, v+math.sin(a)*r))
        self.face(points, INK)
        self.face([(u+(x-u)*.72,v+(y-v)*.72) for x,y in points], color)
        self.plate(u-.45,v-.45,u+.45,v+.45,center)
        self.stroke(((u-radius*.36,v+radius*.36),(u,v+radius*.5)), BRASS_LIGHT)

    def outline(self):
        # One dark pixel only at the outside of the complete part, beneath the
        # material mask. This survives a dark core and a bright GUI background.
        occupied = set()
        for p in (self.fixed,self.metal):
            for y, row in enumerate(p.rows):
                for x in range(32):
                    if row[x*4+3]: occupied.add((x,y))
        for x,y in occupied:
            for xx,yy in ((x-1,y),(x+1,y),(x,y-1),(x,y+1)):
                if 0 <= xx < 32 and 0 <= yy < 32 and (xx,yy) not in occupied:
                    self.fixed.dot(xx,yy,INK)
        return self


def base(grade):
    d=Drawing()
    # A slim dark timber grip, inset steel spine, and small honest copper rivets.
    d.plate(-.8,1.4,.8,13.8,"574337")
    d.plate(-.75,1.8,-.15,10.9,"a17c51")
    d.plate(.35,1.5,.8,13.8,"343b3e")
    d.stroke(((-.45,3),(-.45,9.5)),"c3a478")
    for v in (3.4,5,6.6,8.2):
        d.stroke(((-.85,v),(.75,v+.35)),"3d4243")
    d.plate(-1.1,1,-.1,2.3,BRASS)
    d.plate(-.1,1,1.05,2.3,BRASS_DARK)
    d.stroke(((-.9,2.4),(.8,2.4)),BRASS_LIGHT)
    d.plate(-1.05,10.4,1.05,11.6,BRASS)
    d.stroke(((-1,11.7),(.8,11.7)),BRASS_LIGHT)
    d.plate(-.65,11.8,.65,14.4,STEEL)
    d.stroke(((-.65,12.2),(-.65,14.4)),STEEL_LIGHT)

    # The head is a swept adze/pick with an open two-jaw socket above its axle.
    # It stays narrow: the light crescent, dark opening and beak do the describing.
    d.face(((-1.4,13.2),(-1.9,15.5),(-3.5,16),(-5.3,15.6),(-6.4,14.3),
            (-4.7,14.9),(-2.9,14.8),(-1.3,12.8)),"aaaaaa",True)
    d.stroke(((-6,14.6),(-4.8,15.7),(-3.3,16.1),(-2,15.8)),"f5f5f5",True)
    d.face(((-1.5,13),(1.1,12.7),(2.4,14.1),(2.5,15.7),(1.4,17.1),
            (1.2,18.8),(.2,19.1),(.25,16.8),(1.15,15.3),(.8,14.5),
            (-.8,14.5),(-1.5,15.4),(-1.2,16.7),(-2.1,17.6),
            (-2.6,16.5),(-2.7,14.7)),"b8b8b8",True)
    d.stroke(((1.2,13.4),(2,14.2),(2,15.4),(1,16.8),(1,18.5)),"eeeeee",True)
    d.stroke(((-2.3,15.8),(-2.1,17)),"f3f3f3",True)
    d.ring(0,14.4,1.2,BRASS)

    # Grade follows learned mastery, independent of the material's tint. Each
    # successive sleeve/collar changes contour without turning it into a mace.
    if grade >= 1:
        d.plate(-1,6.7,1,10.3,STEEL)
        d.stroke(((-1,6.9),(-1,10.1)),STEEL_LIGHT)
        d.plate(-.35,7.3,.35,9.6,"304b4f")
        d.plate(-1.15,5.9,1.15,6.6,BRASS)
    if grade >= 2:
        d.face(((-1.6,10.4),(-1.4,13.3),(-.7,13.5),(-.7,10.5)),STEEL)
        d.stroke(((-1.6,10.5),(-1.5,12.8)),BRASS_LIGHT)
        d.face(((.65,10.6),(.85,13.7),(1.6,13.7),(1.4,11)),BRASS)
        d.stroke(((1,11),(1.4,13)),BRASS_LIGHT)
        d.plate(-.35,7.4,.35,9.4,TEAL)
    if grade >= 3:
        d.face(((-1.4,5.9),(-2.1,8.5),(-1.7,10),(-1,9.6),(-1.3,8.5),(-.7,6)),STEEL)
        d.stroke(((-1.6,6.7),(-1.9,8.6),(-1.5,9.7)),BRASS)
        d.plate(-1.3,2.5,1.3,3.2,BRASS)
        d.stroke(((-.4,7.4),(-.4,9.3)),TEAL_LIGHT)
    if grade >= 4:
        d.face(((.9,8.6),(1.6,8.3),(2,11.8),(1.3,12.2)),BRASS)
        d.stroke(((1.65,9),(1.95,11.6)),BRASS_LIGHT)
        d.ring(0,2.2,1.2,BRASS_LIGHT,TEAL)
        d.stroke(((-1.2,13.3),(-1.7,14.6)),"f4e3b2")
    return d.outline()


def fitting(name, frame=0):
    d=Drawing()
    if name=="engineering":
        d.ring(0,14.4,1.65,BRASS,teeth=True)
        d.plate(-.9,12.1,.9,12.7,BRASS_DARK)
        d.stroke(((-.8,12.7),(.75,12.7)),BRASS_LIGHT)
        d.stroke(((-1.8,16.3),(-1.35,16)),STEEL_LIGHT)
        d.stroke(((.7,17.4),(1.4,17.4)),BRASS_LIGHT)
    elif name=="drive":
        d.plate(-1.4,9.5,-.9,13.8,BRASS)
        d.stroke(((-1.4,10),(-1.4,13.6)),BRASS_LIGHT)
        d.ring(.2,12,1.3,BRASS,teeth=True)
        d.ring(0,14.5,1.4,BRASS_LIGHT,teeth=True)
        # The spokes rotate slowly. No blinking or emissive pulse in the hotbar.
        for u,v,r,a in ((.2,12,.8,frame*math.pi/8),(0,14.5,.9,-frame*math.pi/8)):
            d.stroke(((u-math.cos(a)*r,v-math.sin(a)*r),(u+math.cos(a)*r,v+math.sin(a)*r)),BRASS_DARK)
    elif name.startswith("honed"):
        extra=1 if name=="honed_2" else 0
        d.face(((-2.6,15.1),(-4.6,15.2),(-6.9-extra*.3,14),
                (-5.4-extra*.2,16),(-3.5,16.7+extra*.3),(-2.7,16.1)),"dedede",True)
        d.stroke(((-6.7-extra*.3,14.4),(-5.3,16),(-3.5,16.7+extra*.3)),"f4f7ef")
        if extra:
            d.stroke(((-5.1,15.1),(-3.6,15.9)),"b6d5d5")
    elif name.startswith("impact"):
        wide=.3 if name=="impact_2" else 0
        d.face(((1.7,12.8),(3.1+wide,13.1),(3.5+wide,14.7),(2.4,15.3),(1.8,14.4)),STEEL)
        d.stroke(((2.2,13.2),(3.1+wide,13.5),(3.3+wide,14.5)),"c9d5d4")
        d.stroke(((2.6,13.8),(3,14.6)),BRASS_DARK)
        if wide:
            d.stroke(((2.2,13),(3.1,13.4)),BRASS_LIGHT)
    elif name=="counterweight":
        d.face(((-1.6,.6),(.8,.2),(1.8,1.3),(1.4,2.4),(-1.3,2.5)),STEEL)
        d.stroke(((-1.3,2.4),(1.3,2.4)),BRASS_LIGHT)
        d.plate(-.7,.6,.7,1.5,BRASS)
    elif name=="saw":
        d.face(((-3.5,12.3),(-3.6,14),(-2.9,15.2),(-1.6,15.3),(-1,14),(-2,12.6)),STEEL)
        for u,v in ((-3.4,12.5),(-3.5,13.7),(-2.9,14.8)):
            d.stroke(((u-.5,v),(u+.2,v+.4)),"dce2da")
        d.ring(-2.4,13.8,.8,BRASS)
    elif name=="tilling":
        d.face(((-1.9,9.8),(-2.6,11.5),(-2.7,12.6),(-2,12.7),(-1.4,10)),"b0b0b0",True)
        d.stroke(((-2.8,11.5),(-2.7,12.6)),STEEL_LIGHT)
    elif name=="shearing":
        d.face(((1.8,8.8),(2.5,11.8),(1.6,13.3),(1.1,12.2),(1.6,11.7),(1.2,9)),"bdbdbd",True)
        d.stroke(((2.4,11.8),(1.8,12.8)),"e1e9e7")
        d.ring(1.6,9.3,.7,BRASS)
    elif name=="broken":
        d.stroke(((-3.6,15.9),(-3.1,15.2),(-3.8,14.9)),"1b2427")
        d.stroke(((1.6,15.8),(.9,15.2),(1.3,14.6)),"1b2427")
        d.stroke(((-.2,13.5),(.5,14),(-.1,14.7)),"1b2427")
        d.plate(-.55,10.5,.65,11.4,"552c27")
        d.stroke(((-.5,11.4),(.5,11.4)),"e5a180")
    else:
        raise ValueError(name)
    return d if name=="broken" else d.outline()


def textures():
    for name in PARTS:
        d=base(int(name[-1])) if name.startswith("base_") else fitting(name)
        d.fixed.save(f"item/omni/{name}_fixed.png")
        d.metal.save(f"item/omni/{name}_metal.png")
    # Four subtle mechanical phases, five ticks apiece. Only the fitted drive
    # part animates; the silhouette, metal, grip and highlights stay still.
    frames=Pixels(32,128)
    footprint=fitting("drive",0).fixed
    for i in range(4):
        phase=fitting("drive",i).fixed
        for y in range(32):
            for x in range(32):
                at=x*4
                if not footprint.rows[y][at+3]:
                    phase.rows[y][at:at+4]=b"\0\0\0\0"
                elif not phase.rows[y][at+3]:
                    phase.rows[y][at:at+4]=footprint.rows[y][at:at+4]
        frames.rows[i*32:(i+1)*32]=phase.rows
    frames.save("item/omni/drive_fixed.png")
    meta={"animation":{"frametime":5,"interpolate":False}}
    (ASSETS/"textures/item/omni/drive_fixed.png.mcmeta").write_text(json.dumps(meta,indent=2)+"\n")

    # A small shared face atlas for real cuboids. Rows are light→dark within each
    # material; the thin highlights are deliberately visible on oblique faces.
    atlas=Pixels(16,16)
    bands=( ("536a70","a4babe","74898c","35494e"),
            ("b38a51","f4d59a","d4ad6a","795737"),
            ("8e7151","c4a276","a1835d","524538"),
            ("bbbbbb","ffffff","dedede","878787") )
    for row,colors in enumerate(bands):
        for i,col in enumerate(colors):
            atlas.box(0,row*4+i,15,row*4+i,col)
    atlas.save("item/omni/chassis.png")
    bearing=Pixels(16,64)
    for frame in range(4):
        face=Pixels(16,16,"34464b")
        for y in range(16):
            for x in range(16):
                dx,dy=x-7.5,y-7.5
                r=math.hypot(dx,dy)
                a=math.atan2(dy,dx)+frame*math.pi/8
                if 5<r<7 or (r<=5 and abs(math.sin(a*2))<.35): face.dot(x,y,BRASS)
                if r<1.5: face.dot(x,y,INK)
        bearing.rows[frame*16:(frame+1)*16]=face.rows
    bearing.save("item/omni/drive_bearing.png")
    (ASSETS/"textures/item/omni/drive_bearing.png.mcmeta").write_text(json.dumps(meta,indent=2)+"\n")


def box(u0,v0,u1,v1,depth=.7,material="steel",z=8,angle=0):
    """Geometry uses the same upright design coordinates as the GUI drawing."""
    x0,x1=8+u0*.67,8+u1*.67
    y0,y1=1+v0*.67,1+v1*.67
    band={"steel":0,"brass":1,"wood":2,"metal":3}[material]*4
    faces={}
    for side in ("north","south","east","west","up","down"):
        uv=[0,band,16,band+4]
        faces[side]={"uv":uv,"texture":"#chassis"}
        if material=="metal": faces[side]["tintindex"]=1
    element={"from":[round(x0,3),round(y0,3),round(z-depth/2,3)],
             "to":[round(x1,3),round(y1,3),round(z+depth/2,3)],"faces":faces}
    if angle:
        element["rotation"]={"origin":[round((x0+x1)/2,3),round((y0+y1)/2,3),z],
                             "axis":"z","angle":angle,"rescale":False}
    return element


def wheel(u,v,r=1.25,depth=.3,z=7.25,animated=False):
    parts=[box(u-r,v-r*.65,u+r,v+r*.65,depth,"brass",z),
           box(u-r*.65,v-r,u+r*.65,v+r,depth,"brass",z)]
    if animated:
        # The axle and teeth retain actual depth; the inset spokes turn through
        # a resource animation, with no block-entity renderer or ticking item.
        face=box(u-r*.68,v-r*.68,u+r*.68,v+r*.68,depth+.025,"brass",z)
        for side in ("north","south"):
            face["faces"][side]={"uv":[0,0,16,16],"texture":"#bearing"}
        parts.append(face)
    parts.append(box(u-.35,v-.35,u+.35,v+.35,depth+.08,"steel",z))
    # Through-axle fittings have finished faces on both sides, so either hand
    # and a worker carrying the tool can show its mechanism.
    mirrored=[]
    for piece in parts:
        back=copy.deepcopy(piece)
        back["from"][2],back["to"][2]=round(16-piece["to"][2],3),round(16-piece["from"][2],3)
        mirrored.append(back)
    parts+=mirrored
    return parts


def geometry(name):
    p=[]
    if name.startswith("base_"):
        g=int(name[-1])
        p += [box(-.65,1.3,.65,12.5,.85,"wood"),
              box(-.7,11.5,.7,14.5,.7),
              box(-.9,1,1,2,.95,"brass"),
              box(-.95,10.4,.95,11.5,1.05,"brass"),
              box(-1.6,13,-.9,16.2,.85,"metal",angle=22.5),
              box(-1.1,13,1.9,14.35,.95,"metal"),
              box(1.05,14,1.85,16.7,.8,"metal",angle=22.5),
              box(.7,16.5,1.45,18.8,.7,"metal"),
              box(-2.2,16,-1.4,17.5,.7,"metal",angle=22.5),
              box(-4.5,15,-1.3,15.75,.7,"metal",angle=-22.5),
              box(-6.2,14.9,-4.2,15.5,.5,"metal",angle=22.5)]
        p += wheel(0,14.2,.8,.22,7.42)
        if g>=1:
            p += [box(-.9,6.7,.9,10.2,1.05),box(-1,6,1,6.6,1.1,"brass")]
        if g>=2:
            p += [box(-1.5,10.5,-1,13.3,.65,"brass"),
                  box(.95,10.7,1.45,13.6,.65,"brass",angle=22.5)]
        if g>=3:
            p += [box(-1.6,6.8,-1.2,9.6,.7,"brass",angle=-22.5),
                  box(-1.1,2.5,1.1,3.2,1.05,"brass")]
        if g>=4:
            p += [box(1.3,8.6,1.7,12,.6,"brass",angle=-22.5)]
            p += wheel(0,2,.85,.3,7.4)
    elif name=="engineering":
        p += wheel(0,14.2,1.3,.4,7.15)
        p += [box(-.85,12.1,.85,12.7,1.1,"brass"),
              box(.55,17.3,1,17.7,.85,"brass")]
    elif name=="drive":
        p += [box(-1.45,9.6,-1.05,13.8,.55,"brass",7.25)]
        p += wheel(0,14.2,1.05,.4,6.8,True)+wheel(.2,12,1,.4,7.05,True)
    elif name.startswith("honed"):
        big=name=="honed_2"
        p += [box(-4.9,15.5,-2.8,16.15+( .25 if big else 0),.55,"metal",angle=-22.5),
              box(-6.8-(.25 if big else 0),15.25,-4.6,15.65,.35,"metal",angle=22.5)]
    elif name.startswith("impact"):
        p += [box(1.8,13,3.2+( .3 if name=="impact_2" else 0),14.8,1.35),
              box(3.05,13.1,3.45,14.7,1.5,"brass")]
    elif name=="counterweight":
        p += [box(-1.2,.35,1.35,1.75,1.5),box(-.7,.5,.7,1.55,1.65,"brass")]
    elif name=="saw":
        p += wheel(-2.2,13.8,1.4,.4,7.3)
        for v in (12.7,13.6,14.5): p += [box(-3.6,v,-2.8,v+.35,.4,"metal",angle=-22.5)]
    elif name=="tilling":
        p += [box(-2.7,10.3,-.7,10.75,.7,"brass"),
              box(-2.5,10.6,-1.9,12.7,.55,"metal",angle=-22.5)]
    elif name=="shearing":
        p += [box(1.7,9,2.2,12.4,.4,"metal",angle=22.5),
              box(1.6,11.8,2,13.1,.5,"metal",angle=-22.5)]
    elif name=="broken":
        p += [box(-.65,10.65,.65,11.05,.12,"wood",7.38),
              box(-3.6,15,-3.4,15.8,.09,"steel",7.55,22.5)]
    else:
        raise ValueError(name)
    return p


def models():
    root={"parent":"minecraft:item/handheld","loader":"mycraft:omni_tool","gui_light":"front",
          "textures":{"particle":"mycraft:item/omni/base_0_fixed"},
          "display":{
              "gui":{"rotation":[0,0,0],"translation":[0,0,0],"scale":[1,1,1]},
              "firstperson_righthand":{"rotation":[0,-90,24],"translation":[.5,3,.5],"scale":[.82,.82,.82]},
              "firstperson_lefthand":{"rotation":[0,90,-24],"translation":[.5,3,.5],"scale":[.82,.82,.82]},
              "thirdperson_righthand":{"rotation":[70,0,0],"translation":[0,1,3],"scale":[.85,.85,.85]},
              "thirdperson_lefthand":{"rotation":[70,0,0],"translation":[0,1,3],"scale":[.85,.85,.85]},
              "ground":{"rotation":[0,0,0],"translation":[0,2,0],"scale":[.65,.65,.65]},
              "fixed":{"rotation":[0,180,-35],"translation":[0,0,0],"scale":[.9,.9,.9]}}}
    yield ASSETS/"models/item/omni_tool.json",root
    # Keep the former resource path as an alias for resource packs, not an item.
    yield ASSETS/"models/item/omni_tool_broken.json",{"parent":"mycraft:item/omni_tool"}
    for name in PARTS:
        yield ASSETS/f"models/item/omni/{name}_gui.json",{
            "parent":"minecraft:item/generated","gui_light":"front",
            "textures":{"layer0":f"mycraft:item/omni/{name}_fixed",
                        "layer1":f"mycraft:item/omni/{name}_metal"}}
        yield ASSETS/f"models/item/omni/{name}_held.json",{
            "textures":{"particle":"mycraft:item/omni/chassis","chassis":"mycraft:item/omni/chassis",
                        "bearing":"mycraft:item/omni/drive_bearing"},
            "elements":geometry(name)}


def write_models(check=False):
    stale=[]
    for path,payload in models():
        text=json.dumps(payload,indent=2)+"\n"
        if not path.exists() or path.read_text()!=text:
            stale.append(str(path.relative_to(ASSETS)))
            if not check:
                path.parent.mkdir(parents=True,exist_ok=True)
                path.write_text(text)
    return stale


def check_textures():
    """Rebuild into a disposable directory, comparing bytes without editing assets."""
    global ASSETS
    actual,old_pixels_root=ASSETS,project_table.ASSETS
    with tempfile.TemporaryDirectory(prefix="copperline-omni-art-") as temporary:
        try:
            ASSETS=Path(temporary)
            project_table.ASSETS=ASSETS/"textures"
            textures()
            return [str(p.relative_to(ASSETS)) for p in (ASSETS/"textures").rglob("*")
                    if p.is_file() and (not (actual/p.relative_to(ASSETS)).exists()
                    or p.read_bytes()!=(actual/p.relative_to(ASSETS)).read_bytes())]
        finally:
            ASSETS,project_table.ASSETS=actual,old_pixels_root


if __name__=="__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check",action="store_true")
    args=parser.parse_args()
    if not args.check: textures()
    stale=write_models(args.check)
    if args.check: stale+=check_textures()
    if args.check and stale:
        raise SystemExit("Outdated Omni-Tool models: "+", ".join(stale))
    print(f"Omni-Tool: {len(PARTS)} reusable presentation parts, one registered item.")
