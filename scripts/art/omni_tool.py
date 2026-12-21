"""Copperline's persistent Omni-Tool: authored sprites and fitted hammer geometry.

Run with stock Python 3. The 32px inventory drawing is deliberately composed for
the hotbar; the matching held model has a deep head and exposed gearing. These are model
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

ASSETS = Path(__file__).resolve().parents[2] / "coppermine/src/main/resources/assets/coppermine"
# Each active head uses the same upright profile for the icon and both sides of the held tool.
# (horizontal bounds, vertical bounds, tilt, finish)
HEADS = {
    "strip": [(-6,-3,14,18,0,"steel"),(-7,-5.9,13,19,0,"metal")],
    "path": [(-2,2,17,20,0,"steel"),(-1,1,20,21,0,"metal")],
    "till": [(-5,0,18,19,0,"brass"),(-6,-5,15,19,0,"metal"),(-4,-3,16,18,0,"metal")],
    "shear": [(-1.8,-.8,15,21,22.5,"metal"),(.8,1.8,15,21,-22.5,"steel")],
    "link": [(-3,3,17,18,0,"brass"),(-3,-2,18,20,0,"teal"),(2,3,18,20,0,"teal")],
    "survey_cord": [(-4,4,17,18,0,"brass")]+[(i,i+.55,18,19+(i%2),0,"wood") for i in range(-4,4)],
    "survey_compass": [(-.45,.45,14,21,-22.5,"teal")],
    "wrench": [(-3,-1.7,17,20,22.5,"steel"),(1.7,3,17,20,-22.5,"steel")]
}
PARTS = tuple(f"base_{g}" for g in range(5)) + (
    "engineering", "drive", "honed_1", "honed_2", "impact_1", "impact_2",
    "counterweight", "saw", "tilling", "shearing", "broken") + tuple("mode_"+key for key in HEADS)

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

    # Twin striking faces bracket the open inspection panel of the gearbox.
    # Only the striking metal takes the core tint, so the bearing stays readable.
    d.plate(-5.6,12.8,5.4,17.65,STEEL)
    d.face(((-5.6,17.65),(-4.8,18.35),(4.8,18.35),(5.4,17.65)),"b2c8c7")
    d.face(((-5.6,12.8),(5.4,12.8),(4.85,12.2),(-4.85,12.2)),"34494e")
    d.plate(-1.25,11.5,1.25,12.85,BRASS_DARK)
    d.plate(-1.1,11.8,1.1,12.4,BRASS)
    d.plate(-3.3,13.35,3.25,17.3,INK)
    d.stroke(((-3,16.95),(2.95,16.95)),BRASS_LIGHT)
    d.stroke(((-2.95,13.5),(2.95,13.5)),BRASS_DARK)
    for direction in (-1,1):
        d.face(tuple((direction*u,v) for u,v in
              ((3.85,12.55),(5.25,12.55),(6.05,13.3),(6.05,17.15),
               (5.25,18),(3.85,18))),"bbbbbb",True)
        d.stroke(((direction*4.1,17.85),(direction*5.25,17.85),(direction*5.9,17.15)),"f5f5f5",True)
        d.plate(min(direction*3.85,direction*3.25),13.1,max(direction*3.85,direction*3.25),17.75,BRASS)
        d.stroke(((direction*3.5,13.5),(direction*3.5,17.45)),BRASS_LIGHT)
        d.plate(min(direction*2.9,direction*2.15),14, max(direction*2.9,direction*2.15),15.9,TEAL)
        d.stroke(((direction*2.55,14.2),(direction*2.55,15.8)),TEAL_LIGHT)
    d.ring(0,15.3,1.62,BRASS,TEAL_LIGHT,teeth=True)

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
        d.stroke(((-4.9,17.8),(-2.7,17.8)),BRASS_LIGHT)
    if grade >= 3:
        d.face(((-1.4,5.9),(-2.1,8.5),(-1.7,10),(-1,9.6),(-1.3,8.5),(-.7,6)),STEEL)
        d.stroke(((-1.6,6.7),(-1.9,8.6),(-1.5,9.7)),BRASS)
        d.plate(-1.3,2.5,1.3,3.2,BRASS)
        d.stroke(((-.4,7.4),(-.4,9.3)),TEAL_LIGHT)
    if grade >= 4:
        d.face(((.9,8.6),(1.6,8.3),(2,11.8),(1.3,12.2)),BRASS)
        d.stroke(((1.65,9),(1.95,11.6)),BRASS_LIGHT)
        d.ring(0,2.2,1.2,BRASS_LIGHT,TEAL)
        d.stroke(((2.7,17.8),(4.9,17.8)),BRASS_LIGHT)
    return d.outline()


def fitting(name, frame=0):
    d=Drawing()
    if name.startswith("mode_"):
        key=name[5:]
        if key=="survey_compass": d.ring(0,17,3.2,TEAL,BRASS_LIGHT)
        for left,right,bottom,top,angle,finish in HEADS[key]:
            cx,cy=(left+right)/2,(bottom+top)/2
            a=math.radians(angle)
            points=[(cx+x*math.cos(a)-y*math.sin(a),cy+x*math.sin(a)+y*math.cos(a))
                    for x,y in ((left-cx,bottom-cy),(right-cx,bottom-cy),(right-cx,top-cy),(left-cx,top-cy))]
            d.face(points,{"brass":BRASS_LIGHT,"steel":STEEL_LIGHT,"metal":"daf0ee","teal":TEAL_LIGHT,"wood":BRASS_DARK}[finish])
            d.stroke(points[2:],BRASS_LIGHT)
        if key=="wrench": d.ring(0,15.6,3.6,BRASS,TEAL_LIGHT,teeth=True)
    elif name=="engineering":
        d.ring(0,15.3,1.84,BRASS,TEAL_LIGHT,teeth=True)
        d.plate(-.9,12.1,.9,12.7,BRASS_DARK)
        d.stroke(((-.8,12.7),(.75,12.7)),BRASS_LIGHT)
        d.stroke(((-2.85,16.1),(-2.4,16.55)),STEEL_LIGHT)
        d.stroke(((1.8,17.2),(2.5,17.2)),BRASS_LIGHT)
    elif name=="drive":
        d.plate(-1.4,9.5,-.9,13.3,BRASS)
        d.stroke(((-1.4,10),(-1.4,13.3)),BRASS_LIGHT)
        d.ring(.2,11.95,1.22,BRASS,teeth=True)
        d.ring(0,15.3,1.6,BRASS_LIGHT,TEAL_LIGHT,teeth=True)
        # The spokes rotate slowly. No blinking or emissive pulse in the hotbar.
        for u,v,r,a in ((.2,11.95,.85,frame*math.pi/8),(0,15.3,1.2,-frame*math.pi/8)):
            d.stroke(((u-math.cos(a)*r,v-math.sin(a)*r),(u+math.cos(a)*r,v+math.sin(a)*r)),BRASS_DARK)
    elif name.startswith("honed"):
        extra=1 if name=="honed_2" else 0
        d.face(((-3.55,12.6),(-4.85,12.05),(-6.8-extra*.3,12.25),
                (-6.0,13.15),(-4.8,13.25)),"dedede",True)
        d.stroke(((-6.65-extra*.3,12.25),(-5.2,12.12),(-3.65,12.65)),"f4f7ef")
        if extra:
            d.stroke(((-5.9,12.8),(-4.9,12.85)),"b6d5d5")
    elif name.startswith("impact"):
        wide=.35 if name=="impact_2" else 0
        d.face(((5.1,13),(6.55+wide,13.6),(6.55+wide,16.9),(5.1,17.55),(5.25,15.3)),STEEL)
        d.stroke(((5.2,17.35),(6.4+wide,16.8),(6.4+wide,13.8)),STEEL_LIGHT)
        d.stroke(((5.65,14.05),(5.65,16.5)),BRASS_DARK)
        if wide:
            d.stroke(((6,14.05),(6,16.5)),BRASS_LIGHT)
    elif name=="counterweight":
        d.face(((-1.6,.6),(.8,.2),(1.8,1.3),(1.4,2.4),(-1.3,2.5)),STEEL)
        d.stroke(((-1.3,2.4),(1.3,2.4)),BRASS_LIGHT)
        d.plate(-.7,.6,.7,1.5,BRASS)
    elif name=="saw":
        d.face(((-3.5,11.45),(-3.6,12.9),(-2.9,14.05),(-1.6,14.1),(-1,12.9),(-2,11.6)),STEEL)
        for u,v in ((-3.35,11.6),(-3.5,12.55),(-2.9,13.7)):
            d.stroke(((u-.5,v),(u+.2,v+.4)),"dce2da")
        d.ring(-2.4,12.85,.85,BRASS)
    elif name=="tilling":
        d.face(((-1.9,9.8),(-2.6,11.5),(-2.7,12.6),(-2,12.7),(-1.4,10)),"b0b0b0",True)
        d.stroke(((-2.8,11.5),(-2.7,12.6)),STEEL_LIGHT)
    elif name=="shearing":
        d.face(((1.8,8.8),(2.5,11.8),(1.6,13.3),(1.1,12.2),(1.6,11.7),(1.2,9)),"bdbdbd",True)
        d.stroke(((2.4,11.8),(1.8,12.8)),"e1e9e7")
        d.ring(1.6,9.3,.7,BRASS)
    elif name=="broken":
        d.stroke(((-4.85,18),(-4.2,16.65),(-4.75,16),(-4.25,14.95),(-4.65,14.2)),"1b2427")
        d.stroke(((5.5,16.8),(4.4,16.1),(4.95,15.1),(4.25,14.4)),"1b2427")
        d.stroke(((-.6,16.4),(.65,15.6),(-.3,14.4)),"1b2427")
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
    hammer=Pixels(16,16)
    bands=(("283b42","52676d","394f57","1c2b31"),
           ("477e7c","aadbc7","68b6ac","315a5d"),
           ("8ea6aa","e2e8dd","becfd1","566d76"))
    for row,colors in enumerate(bands):
        for i,col in enumerate(colors):
            hammer.box(0,row*4+i,15,row*4+i,col)
    hammer.save("item/omni/hammer.png")
    # Eight phases advance ten teeth by one pitch. Five spokes need two pitches to loop.
    cog=Pixels(32,32*16)
    for frame in range(16):
        for y in range(32):
            for x in range(32):
                dx,dy=x-15.5,y-15.5
                r=math.hypot(dx,dy)
                angle=math.atan2(dy,dx)-math.tau*frame/80
                tooth=math.cos(angle*10)>.05
                if r>12.6 and (not tooth or r>15.8): continue
                color=INK
                if r<3: color=TEAL_LIGHT if r<2 else STEEL
                elif r>9.6 or abs(math.sin(angle*2.5))*r<1.5:
                    color=BRASS_LIGHT if dx+dy<0 else BRASS
                cog.dot(x,y+frame*32,color)
    cog.save("item/omni/wrench_cog.png")
    (ASSETS/"textures/item/omni/wrench_cog.png.mcmeta").write_text('{"animation":{"frametime":1}}\n')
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
    chassis={"steel":0,"brass":1,"wood":2,"metal":3}
    if material in chassis:
        texture,band="#chassis",chassis[material]*4
    else:
        texture,band="#hammer",{"dark":0,"teal":1,"edge":2}[material]*4
    faces={}
    for side in ("north","south","east","west","up","down"):
        uv=[0,band,16,band+4]
        faces[side]={"uv":uv,"texture":texture}
        if material=="metal": faces[side]["tintindex"]=1
    element={"from":[round(x0,3),round(y0,3),round(z-depth/2,3)],
             "to":[round(x1,3),round(y1,3),round(z+depth/2,3)],"faces":faces}
    if angle:
        element["rotation"]={"origin":[round((x0+x1)/2,3),round((y0+y1)/2,3),z],
                             "axis":"z","angle":angle,"rescale":False}
    return element


def wheel(u,v,r=1.25,depth=.3,z=7.25,animated=False,toothed=False):
    # Meeting edges keep the shoulders of the gear on one plane without overlapping faces.
    span=r*.56
    parts=[box(u-r,v-span,u+r,v+span,depth,"brass",z),
           box(u-span,v-r,u+span,v-span,depth,"brass",z),
           box(u-span,v+span,u+span,v+r,depth,"brass",z)]
    if toothed:
        for du,dv,angle in ((-1,-1,-45),(1,1,-45),(-1,1,45),(1,-1,45)):
            x,y=u+du*r*.67,v+dv*r*.67
            parts.append(box(x-r*.21,y-r*.3,x+r*.21,y+r*.3,depth-.06,"brass",z,angle))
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


def hammer_head():
    """Deep rectangular anvil ends, exposed straps and a two-sided gear inspection panel."""
    parts=[box(-4.75,12.55,4.75,17.8,2.8,"dark"),
           box(-4.85,17.65,4.85,18.3,2.65,"edge"),
           box(-4.7,12.1,4.7,12.65,2.5),
           box(-1.15,11.35,1.15,13.3,1.88,"brass")]
    for sign in (-1,1):
        def half(u0,v0,u1,v1,depth,material,z=8):
            low,high=sorted((u0*sign,u1*sign))
            return box(low,v0,high,v1,depth,material,z)

        parts += [half(3.35,12.62,4.03,17.95,3.8,"brass"),
                  half(4.0,12.75,5.55,17.8,3.95,"metal"),
                  half(5.2,13.15,6.1,17.42,4.55,"metal"),
                  half(4.02,17.68,5.38,18.06,3.45,"edge")]
        for side in (6.45,9.55):
            parts += [half(2.33,14.05,2.95,16.13,.3,"teal",side),
                      half(2.21,13.78,3.05,14.12,.38,"brass",side),
                      half(2.21,16.06,3.05,16.4,.38,"brass",side)]
    parts += wheel(0,15.25,1.24,.35,6.36,toothed=True)
    for side in (6.1,9.9):
        parts.append(box(-.34,14.92,.34,15.58,.24,"teal",side))
    return parts


def geometry(name):
    p=[]
    if name.startswith("base_"):
        g=int(name[-1])
        p += [box(-.65,1.3,.65,12.5,.85,"wood"),
              box(-.7,11.5,.7,13.7,1.1),
              box(-.9,1,1,2,.95,"brass"),
              box(-.95,10.4,.95,11.5,1.15,"brass")]
        p += hammer_head()
        if g>=1:
            p += [box(-.9,6.7,.9,10.2,1.05),box(-1,6,1,6.6,1.1,"brass")]
        if g>=2:
            p += [box(-1.5,10.5,-1,13.3,.65,"brass"),
                  box(.95,10.7,1.45,13.6,.65,"brass",angle=22.5),
                  box(-4.9,18.22,-2.65,18.9,2.47,"brass")]
        if g>=3:
            p += [box(-1.6,6.8,-1.2,9.6,.7,"brass",angle=-22.5),
                  box(-1.1,2.5,1.1,3.2,1.05,"brass")]
        if g>=4:
            p += [box(1.3,8.6,1.7,12,.6,"brass",angle=-22.5),
                  box(2.65,18.22,4.9,18.9,2.47,"brass")]
            p += wheel(0,2,.85,.3,7.4)
    elif name.startswith("mode_"):
        key=name[5:]
        for z in (5.3,10.7):
            for left,right,bottom,top,angle,finish in HEADS[key]:
                p.append(box(left,bottom,right,top,.36,finish,z,angle))
        if key=="survey_compass": p+=wheel(0,17,2.9,.3,5.65)
        if key=="wrench":
            # Raised dial outside all installed fittings, on both faces.
            for z,side in ((4.94,"north"),(11.06,"south")):
                face=box(-3.8,11.6,3.8,19.2,.22,"dark",z)
                face["faces"]={side:{"texture":"#cog","uv":[0,0,16,16]}}
                p.append(face)
    elif name=="engineering":
        p += wheel(0,15.25,1.56,.37,6.1,toothed=True)
        p += [box(-.85,12.1,.85,12.7,2.15,"brass"),
              box(1.95,17.2,2.65,17.55,.3,"brass",6.49),
              box(1.95,17.2,2.65,17.55,.3,"brass",9.51)]
    elif name=="drive":
        for side in (6.26,9.74):
            p += [box(-1.45,9.6,-1.05,13.8,.48,"brass",side)]
        p += wheel(0,15.25,1.44,.43,5.78,True,True)+wheel(.2,11.95,1,.4,6.72,True,True)
    elif name.startswith("honed"):
        big=name=="honed_2"
        p += [box(-5.7,12.2,-3.4,12.8,2.25,"metal",angle=22.5),
              box(-6.55-(.35 if big else 0),11.9,-4.85,12.37,1.65,"edge",angle=-22.5)]
    elif name.startswith("impact"):
        end=6.65 if name=="impact_2" else 6.4
        p += [box(5.65,13.35,end,17.22,4.66,"steel"),
              box(end-.12,13.63,end+.23,16.94,4.28,"edge")]
        if name=="impact_2":
            p += [box(5.63,13.45,5.94,17.12,4.78,"brass")]
    elif name=="counterweight":
        p += [box(-1.2,.35,1.35,1.75,1.5),box(-.7,.5,.7,1.55,1.65,"brass")]
    elif name=="saw":
        p += wheel(-2.35,12.75,1.34,.37,6.15,toothed=True)
        for v in (11.8,12.56,13.42):
            for side in (6.15,9.85): p += [box(-3.82,v,-2.8,v+.34,.4,"metal",side,angle=-22.5)]
    elif name=="tilling":
        p += [box(-2.7,10.3,-.7,10.75,.7,"brass"),
              box(-2.5,10.6,-1.9,12.7,.55,"metal",angle=-22.5)]
    elif name=="shearing":
        p += [box(1.7,9,2.2,12.4,.4,"metal",angle=22.5),
              box(1.6,11.8,2,13.1,.5,"metal",angle=-22.5)]
    elif name=="broken":
        for side in (5.66,10.34):
            p += [box(-5.28,14.75,-5.03,16.61,.075,"dark",side,angle=22.5),
                  box(-5.5,14.1,-5.25,15.05,.075,"dark",side,angle=-45)]
        p += [box(-.65,10.65,.65,11.05,.12,"wood",7.38)]
    else:
        raise ValueError(name)
    return p


def models():
    root={"parent":"minecraft:item/handheld","loader":"coppermine:omni_tool","gui_light":"front",
          "textures":{"particle":"coppermine:item/omni/base_0_fixed"},
          "display":{
              "gui":{"rotation":[0,0,0],"translation":[0,0,0],"scale":[1,1,1]},
              "firstperson_righthand":{"rotation":[0,-66,24],"translation":[.5,3,.5],"scale":[.73,.73,.73]},
              "firstperson_lefthand":{"rotation":[0,66,-24],"translation":[.5,3,.5],"scale":[.73,.73,.73]},
              "thirdperson_righthand":{"rotation":[70,0,0],"translation":[0,1,3],"scale":[.85,.85,.85]},
              "thirdperson_lefthand":{"rotation":[70,0,0],"translation":[0,1,3],"scale":[.85,.85,.85]},
              "ground":{"rotation":[0,0,0],"translation":[0,2,0],"scale":[.65,.65,.65]},
              "fixed":{"rotation":[0,180,-35],"translation":[0,0,0],"scale":[.9,.9,.9]}}}
    yield ASSETS/"models/item/omni_tool.json",root
    # Keep the former resource path as an alias for resource packs, not an item.
    yield ASSETS/"models/item/omni_tool_broken.json",{"parent":"coppermine:item/omni_tool"}
    for name in PARTS:
        yield ASSETS/f"models/item/omni/{name}_gui.json",{
            "parent":"minecraft:item/generated","gui_light":"front",
            "textures":{"layer0":f"coppermine:item/omni/{name}_fixed",
                        "layer1":f"coppermine:item/omni/{name}_metal"}}
        elements=geometry(name)
        textures={"particle":"coppermine:item/omni/chassis","chassis":"coppermine:item/omni/chassis",
                  "bearing":"coppermine:item/omni/drive_bearing"}
        if name=="mode_wrench": textures["cog"]="coppermine:item/omni/wrench_cog"
        if any(face["texture"]=="#hammer" for element in elements for face in element["faces"].values()):
            textures["hammer"]="coppermine:item/omni/hammer"
        yield ASSETS/f"models/item/omni/{name}_held.json",{"textures":textures,"elements":elements}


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
