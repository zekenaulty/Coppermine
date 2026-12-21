"""Author the Copperline flintlock's pixel icons and native cuboid model parts.

All artwork is generated from new drawing primitives. The held chamber is a
separate real gear: the client chooses its rotation from loading/firing state,
so none of these textures runs an idle animation. Run with stock Python 3.
"""
from __future__ import annotations

import argparse
import json
import math
import tempfile
from pathlib import Path

import project_table
from project_table import Pixels

ASSETS = Path(__file__).resolve().parents[2] / "coppermine/src/main/resources/assets/coppermine"
CORES = ("bronze", "iron", "steel", "diamond", "netherite")
# Draw order: trims sit under the fittings, the turning gear and hammer stay on top.
PARTS = ("body", "mastery_3", "mastery_7", *(f"core_{m}" for m in CORES), "repair",
         "barrel", "action", "sight", "loader", "magazine", "laser",
         "gear", "cock_down", "cock_up", "broken")
FITTINGS = ("flintlock_barrel", "flintlock_action", "flintlock_sight", "flintlock_repair_kit",
            "flintlock_loader", "flintlock_magazine", "flintlock_solar_focus")
ROUNDS = ("copper_cartridge", "bronze_cartridge", "steel_cartridge", "diamond_cartridge",
          "netherite_cartridge", "incendiary_cartridge", "frost_cartridge", "venom_cartridge",
          "tracer_cartridge", "blast_cartridge", "piercing_cartridge", "shock_cartridge", "solar_charge")
ITEMS = ("flintlock_cartridge", *FITTINGS, *ROUNDS)
INK = "202a2e"
STEEL = "657d86"
STEEL_LIGHT = "b8d0d0"
STEEL_DARK = "34464e"
COPPER = "bf7952"
COPPER_LIGHT = "edb37c"
BRASS = "ba995f"
BRASS_LIGHT = "efd79b"
BRASS_DARK = "725738"
WOOD = "86583d"
WOOD_LIGHT = "bd8b5b"
TEAL = "438c83"
LEATHER = ("7a5235", "a87a52", "8f6442", "4a3121")
GLOW = ("ffe27a", "fffbe0", "fff0b0", "f0a838")
LENS = ("6fd8ff", "e0f8ff", "a0e8ff", "2f88b0")
# Core trims: base, light, mid, dark. The copper core is the body's own copper.
METALS = {
    "copper": ("bf7952", "edb37c", "d49262", "71462f"),
    "bronze": ("b0814a", "dcb071", "c69a5c", "654321"),
    "iron": ("c3c9c9", "eef2f0", "d8dddb", "868f8f"),
    "steel": ("5d6f86", "9fb4c8", "7a8fa5", "34414f"),
    "diamond": ("4fd6c8", "bff7ef", "82e8dc", "2a8c84"),
    "netherite": ("4a4145", "7d7175", "5f5559", "2a2427"),
}


def polygon(p, points, color):
    for y in range(p.h):
        for x in range(p.w):
            inside = False
            previous = len(points) - 1
            for i, (px, py) in enumerate(points):
                qx, qy = points[previous]
                if ((py > y + .5) != (qy > y + .5)
                        and x + .5 < (qx-px) * (y+.5-py) / (qy-py) + px):
                    inside = not inside
                previous = i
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


def outline(p):
    occupied = {(x, y) for y in range(p.h) for x in range(p.w) if p.rows[y][x*4+3]}
    for x, y in occupied:
        for xx, yy in ((x-1,y), (x+1,y), (x,y-1), (x,y+1)):
            if 0 <= xx < p.w and 0 <= yy < p.h and (xx, yy) not in occupied:
                p.dot(xx, yy, INK)
    return p


def project(x, y):
    # The barrel climbs into the top-right corner; the swept grip anchors the
    # lower-left. The large chamber stays readable in a 16px inventory slot.
    return 1.7*x + .3*y + .2, 31 - 1.65*y - .45*x


class Drawing:
    def __init__(self):
        self.p = Pixels(32, 32)

    def face(self, points, color):
        polygon(self.p, [project(*q) for q in points], color)

    def plate(self, x0, y0, x1, y1, color):
        self.face(((x0,y0),(x1,y0),(x1,y1),(x0,y1)), color)

    def stroke(self, points, color, width=1):
        line(self.p, [project(*q) for q in points], color, width)

    def gear(self, x, y, radius, phase=0):
        points=[]
        for i in range(32):
            angle=i*math.tau/32+phase
            r=radius*(1 if i%4 in (1,2) else .79)
            points.append((x+math.cos(angle)*r,y+math.sin(angle)*r))
        self.face(points, INK)
        self.face([(x+(a-x)*.8,y+(b-y)*.8) for a,b in points], BRASS)
        for angle in (phase, phase+math.tau/3, phase+2*math.tau/3):
            self.stroke(((x+math.cos(angle)*.35,y+math.sin(angle)*.35),
                         (x+math.cos(angle)*radius*.61,y+math.sin(angle)*radius*.61)),BRASS_DARK)
        self.stroke(((x-radius*.6,y+radius*.55),(x-radius*.25,y+radius*.72)),BRASS_LIGHT)
        self.plate(x-.35,y-.35,x+.35,y+.35,INK)
        self.stroke(((x-.25,y+.2),(x+.2,y+.2)),STEEL_LIGHT)


def icon(name):
    d=Drawing()
    if name=="body":
        d.face(((2.2,1.8),(3.7,1.2),(6.0,7.5),(5.1,8.9),(3.9,7.6)),WOOD)
        d.stroke(((2.65,2),(3.8,2),(5.4,7.25),(4.5,8)),WOOD_LIGHT)
        d.stroke(((3.35,2.4),(4.55,6.8)),"5a3f30")
        for y in (3.1,4.1,5.1):
            d.stroke(((2.8+(y-3)*.3,y),(3.9+(y-3)*.3,y-.35)),BRASS_DARK)
        d.face(((2.1,1.7),(3.8,1.1),(4,1.8),(2.35,2.45)),COPPER)
        d.stroke(((2.15,1.8),(3.75,1.25)),COPPER_LIGHT)
        d.plate(4.2,7.4,10.2,8.8,WOOD)
        d.stroke(((5,8.9),(10.25,8.9)),WOOD_LIGHT)
        d.face(((6.3,9.1),(14.7,9.1),(15.3,9.5),(15.3,10.6),(14.7,11.0),(6.3,11.0)),STEEL)
        d.stroke(((6.6,10.75),(14.6,10.75),(15.05,10.45)),STEEL_LIGHT)
        d.stroke(((7.5,9.2),(14.7,9.2)),STEEL_DARK)
        for x in (8.6,13.7):
            d.plate(x,8.95,x+.45,11.1,COPPER)
            d.stroke(((x,10.9),(x+.4,10.9)),COPPER_LIGHT)
        d.face(((14.75,9.25),(15.3,9.5),(15.3,10.55),(14.75,10.85)),INK)
        d.stroke(((14.7,10.75),(15.2,10.5)),STEEL_LIGHT)
        d.stroke(((6.25,7.7),(7.9,7),(7.5,5.9),(5.65,5.85),(5.1,6.65)),BRASS)
        d.stroke(((5.75,7.7),(6.05,6.6),(5.7,6.25)),STEEL_LIGHT)
        d.plate(4.7,8.25,7.1,10.5,STEEL_DARK)
    elif name=="mastery_3":
        d.face(((2.45,2.65),(3.8,2.2),(4.1,3.1),(2.7,3.6)),BRASS)
        d.stroke(((2.5,2.75),(3.8,2.35)),BRASS_LIGHT)
        d.plate(10.2,8.6,12.9,9.0,BRASS)
    elif name=="mastery_7":
        d.stroke(((3.6,4.5),(4.0,5.7),(4.45,5.2),(4.0,4.1),(3.6,4.5)),BRASS_LIGHT)
        d.plate(6.6,8.5,8.1,8.8,BRASS_LIGHT)
        d.stroke(((10.25,10.5),(12.9,10.5)),COPPER_LIGHT)
    elif name=="barrel":
        d.plate(8.05,8.8,13.35,11.25,STEEL_DARK)
        d.stroke(((8.1,11.2),(13.3,11.2)),STEEL_LIGHT)
        for x in (8.3,12.6):
            d.plate(x,8.7,x+.5,11.35,BRASS)
            d.stroke(((x,11.2),(x+.4,11.2)),BRASS_LIGHT)
        d.stroke(((9.15,10.2),(11.95,10.2)),STEEL)
    elif name=="action":
        d.plate(4.0,6.9,6.4,8.55,STEEL_DARK)
        d.stroke(((4.0,8.5),(6.35,8.5)),BRASS_LIGHT)
        d.gear(4.55,7.35,.75)
        d.stroke(((4.45,8.1),(5.55,9.0)),BRASS)
    elif name=="sight":
        d.plate(9.4,11.0,10.0,11.7,BRASS_DARK)
        d.plate(8.6,11.7,11.6,12.55,STEEL_DARK)
        d.stroke(((8.7,12.5),(11.55,12.5)),STEEL_LIGHT)
        d.plate(11.25,11.75,11.7,12.45,TEAL)
        d.stroke(((11.4,12.35),(11.65,12.35)),"b5e3cb")
        d.plate(14.1,10.8,14.4,11.7,STEEL_DARK)
        d.stroke(((14.1,11.65),(14.4,11.65)),BRASS_LIGHT)
    elif name=="gear":
        d.gear(6.0,9.35,2.2)
    elif name in ("cock_down","cock_up"):
        if name=="cock_up":
            d.stroke(((4.9,9.8),(4.05,11.55),(4.45,12.5),(5.0,12.3)),STEEL_LIGHT,2)
            d.face(((4.6,12.2),(5.45,12.0),(5.7,12.6),(4.9,12.85)),"777d7b")
            d.stroke(((4.85,12.7),(5.6,12.45)),"d5d9ce")
        else:
            d.stroke(((4.9,9.8),(5.0,11.1),(6.15,11.55),(6.5,11.0)),STEEL_LIGHT,2)
            d.face(((6.0,11.2),(6.55,10.5),(7.0,10.9),(6.6,11.5)),"777d7b")
            d.stroke(((6.1,11.2),(6.55,11.4)),"d5d9ce")
    elif name=="broken":
        d.stroke(((9.8,11.1),(10.2,10.4),(9.8,9.9),(10.35,9.05)),INK)
        d.stroke(((4.1,7.3),(4.45,6.8),(4.05,6.0),(4.5,5.5)),"3e2b27")
    elif name.startswith("core_"):
        base,light,_,dark=METALS[name.removeprefix("core_")]
        # Butt cap, both barrel bands and a muzzle ring in the core metal.
        d.face(((2.1,1.7),(3.8,1.1),(4,1.8),(2.35,2.45)),base)
        d.stroke(((2.15,1.8),(3.75,1.25)),light)
        for x in (8.6,13.7):
            d.plate(x,8.95,x+.45,11.1,base)
            d.stroke(((x,10.9),(x+.4,10.9)),light)
        d.stroke(((14.55,9.15),(14.55,10.95)),dark)
        d.stroke(((14.62,10.6),(14.62,10.95)),light)
    elif name=="repair":
        base,light,_,dark=LEATHER
        d.face(((2.65,3.4),(4.45,3.0),(4.8,4.0),(2.95,4.45)),base)
        d.stroke(((2.75,4.3),(4.7,3.85)),light)
        d.stroke(((2.7,3.45),(4.4,3.05)),dark)
        d.plate(3.4,3.55,3.95,3.95,COPPER_LIGHT)
    elif name=="loader":
        d.plate(10.15,8.2,14.3,8.98,BRASS)
        d.stroke(((10.2,8.3),(14.25,8.3)),BRASS_DARK)
        d.stroke(((10.3,8.9),(14.2,8.9)),BRASS_LIGHT)
        for x in (11.0,12.4,13.6):
            d.plate(x,8.15,x+.25,9.0,COPPER)
    elif name=="magazine":
        d.plate(7.0,10.9,8.15,12.35,STEEL_DARK)
        d.stroke(((7.05,12.3),(8.1,12.3)),STEEL_LIGHT)
        d.plate(6.95,12.3,8.2,12.6,BRASS)
        for y in (11.2,11.7):
            d.plate(7.3,y,7.85,y+.25,COPPER_LIGHT)
    elif name=="laser":
        d.plate(9.7,11.27,12.9,11.68,GLOW[0])
        d.stroke(((9.8,11.6),(12.8,11.6)),GLOW[1])
        for x in (9.8,12.5):
            d.plate(x,11.2,x+.3,11.75,BRASS)
        d.face(((15.2,9.3),(15.6,9.45),(15.6,10.45),(15.2,10.6)),LENS[0])
        d.stroke(((15.35,9.6),(15.35,10.35)),LENS[1])
    else:
        raise ValueError(name)
    # Overlay parts receive no exterior halo: they sit on the weapon and must
    # not black out neighboring brass detail. The body provides the silhouette.
    return outline(d.p) if name=="body" else d.p


PAPER = ("484a45", "87867a", "252f32")
SHOT = (STEEL, STEEL_LIGHT, "e0e7d9", STEEL_DARK)
# Round: (shot colours, paper colours, mark). Metal rounds change the shot, specials the paper.
CARTRIDGES = {
    "flintlock_cartridge": (SHOT, PAPER, None),
    "copper_cartridge": (("bf7952","edb37c","ffd9b0","7a4a32"), PAPER, None),
    "bronze_cartridge": (("b0814a","dcb071","f3d9a6","6b4a28"), PAPER, None),
    "steel_cartridge": (("5d6f86","9fb4c8","dbe6ee","34414f"), PAPER, None),
    "diamond_cartridge": (("4fd6c8","bff7ef","ffffff","2a8c84"), ("3c4446","7a8688","1c2426"), None),
    "netherite_cartridge": (("4a4145","7d7175","b0a5a8","2a2427"), ("3c3236","6e5e60","1a1416"), None),
    "incendiary_cartridge": (SHOT, ("8c3a22","d0673a","4a1c12"), "flame"),
    "frost_cartridge": (SHOT, ("5f8fa8","b8e2f0","2f4e63"), "frost"),
    "venom_cartridge": (SHOT, ("4c6b2c","8fbf4a","263816"), "venom"),
    "tracer_cartridge": (SHOT, ("8a7a2a","f0e070","4a3f12"), "tracer"),
    "blast_cartridge": (SHOT, ("9a2f24","d0503c","3a1410"), "blast"),
    "piercing_cartridge": (SHOT, PAPER, "piercing"),
    "shock_cartridge": (SHOT, ("4a3a7a","9a86e0","241a44"), "shock"),
}


def cartridge(name):
    p=Pixels(32,32)
    shot,paper,mark=CARTRIDGES[name]
    # Shot and a compact powder charge, not a late-game metal casing.
    polygon(p,((6,18),(17,13),(25,18),(25,25),(15,29),(6,24)),paper[0])
    line(p,((7,19),(16,15),(24,19)),paper[1],2)
    line(p,((7,23),(15,27),(24,23)),paper[2],2)
    if mark=="blast":
        line(p,((7,21),(16,25),(24,21)),INK,2)
        line(p,((9,21),(15,24)),"f2e6d0")
    elif mark=="flame":
        for x,y,c in ((10,22,"ffb040"),(11,21,"ffe080"),(14,23,"ffb040"),(15,22,"ffe080"),(18,22,"ffb040"),(19,21,"ffe080")):
            p.box(x,y,x+1,y+1,c)
    elif mark=="frost":
        for x,y in ((10,21),(15,23),(20,21)):
            p.box(x,y,x,y+2,"f4fbff");p.box(x-1,y+1,x+1,y+1,"f4fbff")
    elif mark=="venom":
        polygon(p,((14,20),(16,23),(15,25),(13,25),(12,23)),"b6e86a")
        p.dot(13,23,"e6ffc0")
    elif mark=="tracer":
        for x,y in ((9,21),(13,23),(17,23),(21,21)):
            p.box(x,y,x+1,y+1,"fff6b0")
    elif mark=="shock":
        line(p,((9,20),(12,23),(14,21),(17,25),(19,22),(22,24)),"ffe75a",2)
    if mark=="piercing":
        # A pointed steel bolt instead of round shot.
        polygon(p,((8,16),(20,4),(25,7),(25,13),(13,21),(8,19)),shot[3])
        polygon(p,((9,15),(20,5),(23,8),(12,17)),shot[1])
        line(p,((10,14),(19,6)),shot[2],1)
        polygon(p,((20,4),(27,2),(25,7)),STEEL_LIGHT)
    else:
        polygon(p,((9,8),(16,5),(23,9),(25,15),(21,20),(13,21),(8,17),(7,12)),shot[0])
        polygon(p,((10,9),(16,7),(21,10),(19,14),(12,15),(9,12)),shot[1])
        line(p,((12,8),(16,7),(19,8)),shot[2],2)
        line(p,((23,13),(21,18),(15,20)),shot[3],2)
    for x,y in ((5,16),(27,21),(24,28),(8,28),(3,22)):
        p.box(x,y,x+1,y+1,"545d59" if mark!="tracer" else "e8d870")
    return outline(p)


def disc(p,cx,cy,r,color):
    for y in range(p.h):
        for x in range(p.w):
            if (x+.5-cx)**2+(y+.5-cy)**2<=r*r:
                p.dot(x,y,color)


def item_icon(name):
    if name in CARTRIDGES:
        return cartridge(name)
    p=Pixels(32,32)
    if name=="solar_charge":
        # Not carried: the beam a Solar Focus seats, shown in the chamber and in JEI.
        for i in range(8):
            a=i*math.tau/8
            line(p,((16+math.cos(a)*9,16+math.sin(a)*9),(16+math.cos(a)*13,16+math.sin(a)*13)),GLOW[3],2)
        disc(p,16,16,8.5,GLOW[3])
        disc(p,16,16,7,GLOW[0])
        disc(p,15,15,4.5,GLOW[2])
        disc(p,14,14,2.2,GLOW[1])
        return outline(p)
    elif name=="flintlock_repair_kit":
        polygon(p,((4,14),(22,6),(28,12),(28,20),(10,28),(4,22)),LEATHER[0])
        line(p,((5,14),(22,7),(27,12)),LEATHER[1],2)
        line(p,((5,22),(10,27),(27,19)),LEATHER[3],2)
        line(p,((12,11),(17,26)),LEATHER[3],2)
        polygon(p,((14,13),(22,9),(25,12),(17,16)),COPPER)
        line(p,((15,13),(22,10)),COPPER_LIGHT)
        line(p,((19,18),(25,24)),STEEL_LIGHT,2)
        p.box(24,22,26,25,STEEL_DARK)
    elif name=="flintlock_loader":
        polygon(p,((4,16),(20,6),(28,11),(28,17),(12,27),(4,22)),BRASS)
        line(p,((5,16),(20,7),(27,11)),BRASS_LIGHT,2)
        line(p,((5,22),(12,26),(27,17)),BRASS_DARK,2)
        for x in (9,14,19):
            line(p,((x,13+(19-x)//3),(x+3,21+(19-x)//3)),COPPER,2)
        points=[]
        for i in range(32):
            a=i*math.tau/32
            r=4*(1 if i%4 in (1,2) else .75)
            points.append((24+math.cos(a)*r,22+math.sin(a)*r))
        polygon(p,points,STEEL_LIGHT)
        p.box(23,21,24,22,INK)
    elif name=="flintlock_magazine":
        polygon(p,((7,8),(19,3),(26,8),(26,23),(14,29),(7,24)),STEEL_DARK)
        polygon(p,((7,8),(19,3),(26,8),(14,13)),STEEL)
        line(p,((8,8),(19,4),(25,8)),STEEL_LIGHT,2)
        for y in (15,19,23):
            p.box(10,y,13,y+1,BRASS_LIGHT)
            p.box(14,y,15,y+1,COPPER)
        line(p,((20,12),(20,24)),BRASS,2)
    elif name=="flintlock_solar_focus":
        for i in range(8):
            a=i*math.tau/8+.2
            line(p,((16+math.cos(a)*10,16+math.sin(a)*10),(16+math.cos(a)*14,16+math.sin(a)*14)),GLOW[3],2)
        disc(p,16,16,10,BRASS_DARK)
        disc(p,16,16,8.6,BRASS)
        disc(p,16,16,6.4,LENS[3])
        disc(p,16,16,5.4,LENS[0])
        disc(p,14.5,14.5,2.6,LENS[1])
        p.box(18,18,19,19,GLOW[0])
    elif name=="flintlock_barrel":
        polygon(p,((4,20),(21,5),(28,10),(11,26)),STEEL_DARK)
        polygon(p,((4,20),(21,5),(24,7),(7,23)),STEEL_LIGHT)
        polygon(p,((7,23),(24,7),(28,10),(11,26)),STEEL)
        for x,y in ((7,18),(19,7)):
            polygon(p,((x,y),(x+3,y-3),(x+9,y+2),(x+6,y+5)),BRASS)
            line(p,((x,y),(x+3,y-3),(x+8,y+1)),BRASS_LIGHT)
        polygon(p,((4,20),(11,24),(11,27),(4,23)),INK)
    elif name=="flintlock_action":
        polygon(p,((5,11),(17,4),(27,10),(27,22),(15,29),(5,23)),STEEL_DARK)
        line(p,((6,11),(17,5),(26,10)),STEEL_LIGHT,2)
        for cx,cy,r in ((14,18,7),(23,12,4)):
            points=[]
            for i in range(32):
                a=i*math.tau/32
                rr=r*(1 if i%4 in (1,2) else .77)
                points.append((cx+math.cos(a)*rr,cy+math.sin(a)*rr))
            polygon(p,points,BRASS)
            line(p,((cx-r*.55,cy-r*.45),(cx-r*.2,cy-r*.65)),BRASS_LIGHT,2)
            for a in (0,math.tau/3,2*math.tau/3):
                line(p,((cx,cy),(cx+math.cos(a)*r*.5,cy+math.sin(a)*r*.5)),BRASS_DARK,2)
            p.box(cx-1,cy-1,cx+1,cy+1,STEEL_LIGHT)
    elif name=="flintlock_sight":
        polygon(p,((7,21),(18,14),(23,18),(12,26)),BRASS_DARK)
        line(p,((8,21),(18,15),(22,18)),BRASS_LIGHT,2)
        polygon(p,((4,13),(20,5),(28,10),(28,17),(12,25),(4,20)),STEEL_DARK)
        polygon(p,((5,13),(20,6),(27,10),(11,18)),STEEL)
        line(p,((5,13),(20,6),(27,10)),STEEL_LIGHT,2)
        polygon(p,((4,14),(10,18),(10,24),(4,20)),BRASS)
        polygon(p,((20,6),(27,10),(27,16),(20,12)),TEAL)
        line(p,((21,7),(26,10)),"b4e3cf",2)
    else:
        raise ValueError(name)
    return outline(p)


def textures():
    for name in PARTS:
        icon(name).save(f"item/flintlock/{name}.png")
    for name in ITEMS:
        item_icon(name).save(f"item/{name}.png")
    atlas=Pixels(16,4*len(BANDS))
    bands=BANDS
    for row,colors in enumerate(bands):
        for i,color in enumerate(colors):
            atlas.box(0,row*4+i,15,row*4+i,color)
    atlas.save("item/flintlock/atlas.png")


# Four pixel rows per material; 16 bands fill a 16x64 atlas, one UV unit each.
BANDS=((STEEL,STEEL_LIGHT,"8ba2a7",STEEL_DARK),
       (BRASS,BRASS_LIGHT,"d2b374",BRASS_DARK),
       (WOOD,WOOD_LIGHT,"a16c49","4f392d"),
       METALS["copper"],
       (STEEL_DARK,"52676d","394f57",INK),
       (TEAL,"b4e3cf","69afa0","2e5857"),
       ("777d7b","d5d9ce","a5b2ac","4e5754"),
       ("303e43","6b8388","445b62","152329"),
       LEATHER, METALS["bronze"], METALS["iron"], METALS["steel"],
       METALS["diamond"], METALS["netherite"], GLOW, LENS)
MATERIALS=("steel","brass","wood","copper","dark","teal","flint","black",
           "leather","bronze","iron","blued","diamond","netherite","glow","lens")


def box(x0,y0,x1,y1,depth=1,material="steel",z=8,angle=0,pivot=None):
    band=MATERIALS.index(material)*16//len(BANDS)
    faces={side:{"uv":[0,band,16,band+16//len(BANDS)],"texture":"#atlas"}
           for side in ("north","south","east","west","up","down")}
    element={"from":[x0,y0,round(z-depth/2,4)],"to":[x1,y1,round(z+depth/2,4)],"faces":faces}
    # A non-null zero rotation prevents vanilla's axis-aligned winding rebuild
    # from squaring off a gear face when its whole ModelState rotates later.
    element["rotation"]={"origin":pivot or [(x0+x1)/2,(y0+y1)/2,z],
                         "axis":"z","angle":angle,"rescale":False}
    return element


def both(boxes):
    result=[]
    for p in boxes:
        result.append(p)
        q=json.loads(json.dumps(p))
        q["from"][2],q["to"][2]=round(16-p["to"][2],4),round(16-p["from"][2],4)
        q["rotation"]["origin"][2]=round(16-p["rotation"]["origin"][2],4)
        result.append(q)
    return result


def gear(cx=6.0,cy=9.35,r=1.85,z=6.7,depth=.32):
    p=[]
    # Five meeting strips form the wheel without overlapping front faces.
    for low,high,wide in ((-1,-.7,.55),(-.7,-.4,.82),(-.4,.4,1),(.4,.7,.82),(.7,1,.55)):
        p.append(box(cx-r*wide,cy+r*low,cx+r*wide,cy+r*high,depth,"brass",z))
    for dx,dy,angle in ((0,1,0),(0,-1,0),(1,0,0),(-1,0,0),
                        (1,1,45),(-1,-1,45),(-1,1,-45),(1,-1,-45)):
        if dx and dy:
            x,y=cx+dx*r*.72,cy+dy*r*.72
            p.append(box(x-.28,y-.45,x+.28,y+.45,depth-.04,"brass",z,angle))
        elif dx:
            p.append(box(cx+dx*r-.35,cy-.27,cx+dx*r+.35,cy+.27,depth-.04,"brass",z))
        else:
            p.append(box(cx-.27,cy+dy*r-.35,cx+.27,cy+dy*r+.35,depth-.04,"brass",z))
    # Three recessed-looking spokes and one copper index mark make rotation
    # perceptible even with the gear's repeated tooth pattern.
    p += [box(cx-.16,cy+.3,cx+.16,cy+1.1,.025,"dark",z-depth/2-.018),
          box(cx-.95,cy-.7,cx-.15,cy-.45,.025,"dark",z-depth/2-.018,45),
          box(cx+.2,cy-.75,cx+1.0,cy-.5,.025,"dark",z-depth/2-.018,-45),
          box(cx+.15,cy+.88,cx+.55,cy+1.15,.035,"copper",z-depth/2-.025)]
    return both(p)


def geometry(name):
    p=[]
    if name=="body":
        p += [box(3.0,1.9,4.8,8.0,1.45,"wood",angle=-22.5),
              box(2.7,1.45,5.05,2.1,1.65,"copper",angle=-22.5),
              box(4.1,7.2,10.1,8.8,1.75,"wood"),
              box(4.7,8.35,7.45,10.45,2.35,"dark"),
              box(6.7,9.25,14.75,10.65,1.6,"steel"),
              box(7.0,10.65,14.75,10.9,1.05,"steel"),
              box(7.0,9.0,14.75,9.25,1.05,"dark"),
              box(14.7,9.15,15.15,10.75,1.8,"steel"),
              box(15.151,9.48,15.18,10.42,1.0,"black"),
              box(8.5,8.95,9.0,11.0,1.95,"copper"),
              box(13.45,8.95,13.9,11.0,1.95,"copper"),
              box(6.15,5.75,7.5,6.1,.55,"brass"),
              box(7.4,5.9,7.7,7.55,.55,"brass",angle=-22.5),
              box(5.45,5.9,5.75,7.15,.55,"brass",angle=22.5),
              box(5.95,6.75,6.22,7.85,.4,"steel",angle=-22.5)]
        p += both([box(5.72,9.07,6.28,9.63,.23,"steel",6.35),
                   box(4.25,7.55,4.65,7.95,.12,"copper",7.02),
                   box(9.3,7.7,9.65,8.05,.12,"copper",7.02)])
    elif name=="mastery_3":
        p += [box(3.08,2.7,4.93,3.23,1.53,"brass",angle=-22.5),
              box(10.2,8.5,12.85,8.8,1.28,"brass")]
    elif name=="mastery_7":
        p += both([box(3.75,4.5,4.28,5.2,.09,"brass",7.15,45),
                   box(6.7,8.45,8.1,8.73,.13,"brass",7.05),
                   box(10.25,10.1,12.85,10.3,.1,"copper",7.14)])
    elif name=="barrel":
        p += [box(9.01,8.82,13.44,11.1,2.08,"dark"),
              box(9.04,10.95,13.42,11.18,1.55,"steel"),
              box(9.0,8.7,9.42,11.25,2.3,"brass"),
              box(12.95,8.7,13.43,11.25,2.3,"brass")]
    elif name=="action":
        p += both([box(4.05,6.8,5.55,8.55,.55,"dark",6.65),
                   box(4.0,8.4,5.6,8.65,.6,"brass",6.65),
                   box(5.05,7.75,5.35,9.0,.25,"brass",6.5,-22.5)])
        p += gear(4.65,7.55,.55,6.29,.18)
    elif name=="sight":
        p += [box(9.15,11.0,9.65,11.75,.7,"brass"),
              box(8.25,11.7,11.4,12.55,1.0,"dark"),
              box(8.25,12.5,11.4,12.7,.6,"steel"),
              box(11.4,11.72,11.68,12.54,1.02,"brass"),
              box(11.681,11.88,11.7,12.36,.6,"teal"),
              box(14.2,10.8,14.48,11.6,.32,"steel")]
    elif name=="gear":
        p += gear()
    elif name=="cock_up":
        p += [box(4.55,9.7,4.95,11.7,.55,"steel",angle=22.5),
              box(4.0,11.45,4.45,12.3,.55,"steel",angle=-22.5),
              box(4.3,12.0,5.2,12.42,.72,"steel",angle=-22.5),
              box(4.95,12.05,5.65,12.6,.59,"flint",angle=-22.5)]
    elif name=="cock_down":
        p += [box(4.7,9.7,5.1,11.05,.55,"steel"),
              box(4.95,10.9,6.25,11.35,.55,"steel",angle=22.5),
              box(6.05,10.6,6.55,11.25,.72,"steel",angle=22.5),
              box(6.3,10.4,6.9,11.0,.59,"flint",angle=22.5)]
    elif name=="broken":
        p += both([box(10.0,9.6,10.15,10.55,.035,"black",6.94,22.5),
                   box(10.1,9.1,10.24,9.7,.035,"black",6.94,-22.5),
                   box(4.35,5.5,4.48,6.35,.035,"black",7.22,22.5)])
    elif name.startswith("core_"):
        metal=name.removeprefix("core_")
        metal="blued" if metal=="steel" else metal
        # Slightly larger shells over the copper cap, bands and muzzle.
        p += [box(2.68,1.43,5.07,2.12,1.69,metal,angle=-22.5,pivot=[3.875,1.775,8]),
              box(8.48,8.93,9.02,11.02,1.99,metal),
              box(13.43,8.93,13.92,11.02,1.99,metal),
              box(14.66,9.12,15.13,10.78,1.84,metal)]
    elif name=="repair":
        # A leather wrap round the grip, turned with it, holding a copper tag.
        p += [box(2.85,3.35,4.95,4.35,1.6,"leather",angle=-22.5,pivot=[3.9,4.95,8])]
        p += both([box(3.55,3.55,4.25,4.05,.1,"copper",7.15,-22.5,[3.9,4.95,7.15])])
    elif name=="loader":
        p += [box(10.15,8.2,14.3,8.98,1.32,"brass")]
        p += [box(x,8.15,x+.25,9.02,1.42,"copper") for x in (11.0,12.4,13.6)]
    elif name=="magazine":
        p += [box(7.0,10.9,8.15,12.35,1.3,"dark"),
              box(6.95,12.3,8.2,12.6,1.4,"brass")]
        p += both([box(7.3,y,7.85,y+.25,.05,"copper",7.33) for y in (11.2,11.7)])
    elif name=="laser":
        p += [box(9.7,11.27,12.9,11.68,.7,"glow"),
              box(9.8,11.2,10.1,11.75,.85,"brass"),
              box(12.5,11.2,12.8,11.75,.85,"brass"),
              box(15.19,9.3,15.55,10.6,1.3,"lens"),
              box(15.551,9.7,15.58,10.2,.6,"glow")]
    else:
        raise ValueError(name)
    return p


def models():
    root={"parent":"minecraft:item/handheld","loader":"coppermine:flintlock_pistol","gui_light":"front",
          "textures":{"particle":"coppermine:item/flintlock/body"},
          "display":{
              "gui":{"rotation":[0,0,0],"translation":[0,0,0],"scale":[1,1,1]},
              "firstperson_righthand":{"rotation":[0,100,0],"translation":[-2,2.2,1.2],"scale":[.85,.85,.85]},
              "firstperson_lefthand":{"rotation":[0,-100,0],"translation":[-2,2.2,1.2],"scale":[.85,.85,.85]},
              "thirdperson_righthand":{"rotation":[0,-90,0],"translation":[0,2,1.1],"scale":[.8,.8,.8]},
              "thirdperson_lefthand":{"rotation":[0,90,0],"translation":[0,2,1.1],"scale":[.8,.8,.8]},
              "ground":{"rotation":[0,0,-20],"translation":[0,2,0],"scale":[.65,.65,.65]},
              "fixed":{"rotation":[0,180,0],"translation":[0,0,0],"scale":[.95,.95,.95]}}}
    yield ASSETS/"models/item/flintlock_pistol.json",root
    for name in PARTS:
        yield ASSETS/f"models/item/flintlock/{name}_gui.json",{
            "parent":"minecraft:item/generated","gui_light":"front",
            "textures":{"layer0":f"coppermine:item/flintlock/{name}"}}
        yield ASSETS/f"models/item/flintlock/{name}_held.json",{
            "textures":{"particle":"coppermine:item/flintlock/atlas","atlas":"coppermine:item/flintlock/atlas"},
            "elements":geometry(name)}
    for name in ITEMS:
        yield ASSETS/f"models/item/{name}.json",{
            "parent":"minecraft:item/generated","textures":{"layer0":f"coppermine:item/{name}"}}


def write_models(check=False):
    stale=[]
    for path,payload in models():
        content=json.dumps(payload,indent=2)+"\n"
        if not path.exists() or path.read_text()!=content:
            stale.append(str(path.relative_to(ASSETS)))
            if not check:
                path.parent.mkdir(parents=True,exist_ok=True)
                path.write_text(content)
    return stale


def check_textures():
    global ASSETS
    actual,old_root=ASSETS,project_table.ASSETS
    with tempfile.TemporaryDirectory(prefix="copperline-flintlock-art-") as temporary:
        try:
            ASSETS=Path(temporary)
            project_table.ASSETS=ASSETS/"textures"
            textures()
            return [str(p.relative_to(ASSETS)) for p in (ASSETS/"textures").rglob("*")
                    if p.is_file() and (not (actual/p.relative_to(ASSETS)).exists()
                    or p.read_bytes()!=(actual/p.relative_to(ASSETS)).read_bytes())]
        finally:
            ASSETS,project_table.ASSETS=actual,old_root


if __name__=="__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check",action="store_true")
    args=parser.parse_args()
    if not args.check:
        textures()
    stale=write_models(args.check)
    if args.check:
        stale+=check_textures()
    if args.check and stale:
        raise SystemExit("Outdated flintlock art: "+", ".join(stale))
    print(f"Flintlock: {len(PARTS)} native presentation parts, one pistol and {len(ITEMS)} item icons.")
