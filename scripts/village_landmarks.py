"""Offline landmarks compiler. New proposals use author_content.py."""
import argparse
from authoring_io import ReviewZip, load, validate
import gzip
import hashlib
import json
import math
from collections import deque
from pathlib import Path
from zipfile import ZIP_DEFLATED

import nbtlib as n
from village_parents import PARENTS, check_sources
from village_studio import ROOT, cells, changes, encode, record, write_json

def mill_parent():
    key = "village/v1/ore_mill.nbt"
    path = ROOT / "coppermine/src/main/resources/data/coppermine/structure" / key
    edition = check_sources({key: path}, {key: PARENTS["workshops"][key]})
    if edition != "coppermine":
        raise ValueError("Use the reviewed Coppermine ore mill for the studio")
    return path


FAMILIES = {
    "mill": "Riverside mill. Reference 5: russet roofs, two projecting timber wings above twin exposed waterwheels, a trussed hoist balcony. Add a Copperline ore mill inside the west hall.",
    "gate": "Fortified gatehouse like references 2,3,7. Arched carriage passage, jettied bridge rooms, watchtower, banners and walled court.",
    "inn": "Country inn like references 4 and 6. High hearths, arched veranda, sleeping rooms, a secret garden and a hedge maze.",
    "stars": "An astronomical college. Library, tall glazed reading gallery, copper dome with meridian bands, instruments and a secluded cloister.",
}
OPTIONS = {
    "roof": ["brick", "deepslate_tile", "dark_prismarine", "waxed_cut_copper", "spruce"],
    "frame": ["dark_oak", "spruce", "oak", "mangrove"],
    "plaster": ["calcite", "white_terracotta", "smooth_sandstone", "packed_mud"],
    "stone": ["stone_bricks", "tuff_bricks", "polished_andesite", "deepslate_bricks"],
    "banner": ["blue", "red", "cyan", "green", "yellow", "purple"],
    "ridge": ["street_gable", "broad_eaves"],
    "west_plan": ["long_hall", "projecting_crosswing", "setback_court"],
    "west_use": ["ore_mill", "bunkhouse", "library", "banquet", "guild_store"],
    "east_tower": ["lantern_spire", "copper_dome", "battlements", "witch_cap"],
    "tower_siting": ["forward", "recessed"],
    "sequence": ["wing_first", "tower_first"],
    "forecourt": ["orchard", "fountain", "market", "hedge_maze"],
}
BRIEF = """Be the architect of four highly distinct Copperline landmarks. Each is a staged renovation:
1 inhabited core, 2 and 3 attach a west wing and east tower in your chosen order, 4 complete the courtyard.
Keep one stable north entry, the stair and equipment. Think of a timber jetty, medieval joinery, tall
broken silhouettes, steampunk copper, warm lights. Use contrasts and vary plans. Choose the actual
layout and palette, give a short English name and name each of four milestones after what is built.
Reserve ore_mill for the mill, hedge_maze for the inn and copper_dome for stars. Other choices are yours.
A long hall runs across the back, a projecting crosswing reaches into the street and a setback makes a court.
""" + "\n".join(f"{k}: {v}" for k,v in FAMILIES.items())


def design_schema():
    fields = {k: dict(type="string", enum=v) for k,v in OPTIONS.items()}
    fields.update({k: dict(type="string") for k in ("title", "foundation", "second", "third", "fourth")})
    return record({k: record(fields) for k in FAMILIES})


class Site:
    """One stable local frame per family. Attachments retain earlier block coordinates."""
    def __init__(self, kind, design):
        self.kind, self.plan = kind, design
        self.blocks, self.stops = {}, {}
        self.log = "stripped_" + design["frame"] + "_log"
        self.wood = design["frame"] + "_planks"
        self.stone = design["stone"]
        self.roof = design["roof"] + "_stairs"
        self.trim = design["frame"] + "_stairs"
        self.color = design["banner"] + "_wool"

    def put(self, x, y, z, block, tag=None, **props):
        pos = x,y,z
        if not (0 <= x < 45 and 0 <= z < 39 and 0 <= y < 44):
            raise ValueError(f"Overflow {pos}")
        if not block:
            self.blocks.pop(pos, None)
            return
        name = block if ":" in block else "minecraft:" + block
        state = n.Compound(Name=n.String(name))
        if props:
            state["Properties"] = n.Compound({k:n.String(str(v)) for k,v in props.items()})
        self.blocks[pos] = state,tag

    def fill(self, x,y,z, X,Y,Z, block, **props):
        for i in range(x,X+1):
            for j in range(y,Y+1):
                for k in range(z,Z+1):
                    self.put(i,j,k,block,**props)

    def arch(self, cx,z, width, height):
        for i in range(-width,width+1):
            h = height - int(abs(i)==width)
            self.fill(cx+i,1,z,cx+i,h,z,None)
            self.put(cx+i,h+1,z,self.log,axis="x")
            if abs(i)==width:
                self.put(cx+i,h,z,self.trim,half="top",facing="west" if i<0 else "east")

    def gable(self, x,z,X,Z, base, along_x):
        # Roof sections, perpendicular gables and paired dormer lights.
        a,b,c,d = (z,Z,x,X) if along_x else (x,X,z,Z)
        mid = (a+b)//2
        def tile(u,h,v,name,**props):
            i,k = (v,u) if along_x else (u,v)
            self.put(i,base+h,k,name,**props)
        for u in range(a-1,b+2):
            rise = min(u-a,b-u)+1
            facing = ("south" if along_x else "east") if u<=mid else ("north" if along_x else "west")
            for v in range(c-1,d+2):
                if v in (c,d):
                    for h in range(1,rise):
                        panel = self.plan["plaster"]
                        if h==1 or u==mid or abs(u-mid)==3:
                            panel = self.log
                        elif abs(u-mid)<=2 and h in (2,3):
                            panel = "light_blue_stained_glass"
                        tile(u,h,v,panel)
                tile(u,rise,v,self.trim if v in (c-1,d+1) else self.roof,facing=facing)
                if v in (c-1,d+1) and rise:
                    tile(u,rise-1,v,self.trim,facing="north" if along_x else "west",half="top")
                if u==mid:
                    tile(u,rise+1,v,"waxed_cut_copper_slab")
                    if v in (c-1,d+1):
                        tile(u,rise+1,v,"waxed_cut_copper")
                        tile(u,rise+2,v,"lightning_rod")
        for center in (c+3,d-3) if d-c>=12 else ((c+d)//2,):
            for side in (-1,1):
                for u in (mid+side*(mid-a),mid+side*(mid-a-1)):
                    for dv in range(-2,3):
                        h = 4-abs(dv)
                        for j in range(1,h):
                            tile(u,j,center+dv,self.log if abs(dv)==1 else "glass")
                        face = ("east" if along_x else "south") if dv<0 else ("west" if along_x else "north")
                        tile(u,h,center+dv,self.trim if dv else "waxed_cut_copper",
                             **({"facing":face} if dv else {}))

    def hall(self,x,z,X,Z,use,along_x):
        p,f = self.put,self.fill
        cx = (x+X)//2
        f(x,0,z,X,0,Z,"polished_andesite")
        f(x-1,6,z-1,X+1,6,Z+1,self.wood)
        for side in range(4):
            length = X-x if side<2 else Z-z
            for i in range(length+1):
                a,b = (x+i,(z,Z)[side]) if side<2 else ((x,X)[side-2],z+i)
                dx,dz = ((0,-1),(0,1),(-1,0),(1,0))[side]
                u,v = a+dx,b+dz
                post = i%4 == 0 or i==length
                for y in range(1,6):
                    p(a,y,b,self.stone if post or y not in (2,3) else "glass_pane")
                if post:
                    p(u,5,v,self.trim,half="top",facing=("south","north","east","west")[side])
                for y in range(6,13):
                    if post or y in (6,11,12):
                        p(u,y,v,self.log,axis="y" if post else "x" if side<2 else "z")
                    elif y in (8,9) or (y==10 and use=="library"):
                        p(u,y,v,"light_blue_stained_glass_pane")
                    else:
                        p(u,y,v,self.plan["plaster"])
                if side==0:
                    p(u,7,v-1,self.trim,half="top",facing="south")
                    if post:
                        p(u,11,v-1,"spruce_fence")
                        p(u,10,v-1,"lantern",hanging="true")
                    elif i%4 == 2:
                        p(u,8,v-1,"potted_poppy" if i%8==2 else "potted_azure_bluet")
                    else:
                        p(u,8,v-1,"flowering_azalea_leaves",persistent="true")
        for i in (x-1,X+1):
            for k in (z-1,Z+1):
                f(i,6,k,i,12,k,self.log)
        for i in range(x+2,X,4):
            f(i,11,z,i,11,Z,self.log,axis="z")
            p(i,10,z+3,"lantern",hanging="true")
            p(i,5,Z-2,"lantern",hanging="true")
        self.gable(x-1,z-1,X+1,Z+1,12,along_x)
        self.arch(cx,z,2 if use=="gate" else 1,5 if use=="gate" else 4)
        if use=="gate":
            self.arch(cx,Z,2,5)
        # Project the gate and reading windows into the street under a small cross roof.
        if use in ("gate","stars","inn"):
            f(cx-3,6,z-3,cx+3,6,z-1,self.wood)
            for off in (-3,3):
                f(cx+off,1,z-3,cx+off,5,z-3,self.stone)
                f(cx+off,6,z-3,cx+off,12,z-3,self.log)
                f(cx+off,11,z-3,cx+off,11,z-1,self.log,axis="z")
                p(cx+off,10,z-4,"lantern",hanging="true")
                p(cx+off,11,z-4,self.log)
            for i in range(-4,5):
                for k in range(z-4,z):
                    p(cx+i,15-abs(i),k,self.trim if k==z-4 else self.roof,facing="east" if i<0 else "west")
                if abs(i)<=3:
                    f(cx+i,12,z-3,cx+i,14-abs(i),z-3,self.plan["plaster"])
            f(cx-2,7,z-3,cx+2,7,z-3,"spruce_fence")
            f(cx-1,7,z-2,cx+1,9,z-1,None)
            p(cx,13,z-3,"ochre_froglight")
            if use=="gate":
                for i in (-2,2):
                    p(cx+i,5,z-3,self.trim,half="top",facing="west" if i<0 else "east")
                for xpost in (x,X):
                    f(xpost,1,z-1,xpost,4,z-1,"chiseled_stone_bricks")
        # In wide sleeping halls face the flight towards the bedrooms.
        # A loop via the front and rear landings loses the home path from
        # the smoker. The shorter halls already fit the resident's route.
        sleeping = use in ("inn","banquet","bunkhouse")
        reverse = sleeping and X-x >= 12
        # In a full civic hall, keep a short route on the dining side
        # of the aisle. A distant wall can leave the AI below its bed.
        # Barracks keep that space for the quartermaster. Workshop plots
        # keep the centerline clear for the attic ladder.
        inner = reverse and X-x >= 16 and self.kind in ("cottage", "mayor", "inn")
        wall = cx+1 if inner else X
        bottom,top = (Z-2,Z-9) if reverse else (Z-9,Z-2)
        for j in range(6):
            for i in (wall-3,wall-2):
                k = bottom + (-1 if reverse else 1)*(j+1)
                f(i,1,k,i,j,k,self.wood)
                p(i,j+1,k,self.trim,facing="north" if reverse else "south")
                f(i,j+2,k,i,7,k,None)
        self.stops[use+"_loft"] = (wall-2,6,top)
        self.stops[use] = (cx,0,z+2)
        for k in range(z+2,Z-1):
            p(cx,7,k,self.plan["banner"]+"_carpet")
        for i in range(x+1,X-3,3):
            p(i,7,Z-1,"barrel",facing="north")
            p(i,8,Z-1,"lantern")
        if sleeping:
            # A path to a downstairs job can shortcut through an open stairwell
            # (#617). Leave only the full two-wide landing open.
            for i in (wall-4, wall-1):
                f(i,7,min(bottom,Z-8),i,7,max(bottom,Z-3),"spruce_fence")
            f(wall-3,7,bottom,wall-2,7,bottom,"spruce_fence")
            if reverse:
                # Keep the lower flight enclosed on the dining-room side.
                f(wall-4,1,Z-8,wall-4,5,Z-3,self.wood)
                f(wall-4,2,Z-7,wall-4,4,Z-4,"glass")
            for i in (x+1,x+3):
                p(i,7,z+1,"red_bed",part="head",facing="north")
                p(i,7,z+2,"red_bed",part="foot",facing="north")
            for k in range(z+3,Z-2):
                p(x+3,1,k,"spruce_slab",type="top")
                for i in (x+2,x+4):
                    p(i,1,k,self.trim,facing="west" if i==x+2 else "east")
            f(x+1,1,Z-2,x+2,19,Z-1,"bricks")
            f(x+1,19,Z-2,x+2,19,Z-1,"stone_bricks")
            p(x+1,1,Z-3,"smoker",facing="north")
            p(x+1,20,Z-2,"campfire")
        if use in ("stars","library"):
            for k in range(z+1,Z):
                f(x+1,7,k,x+1,9,k,"bookshelf")
                p(x+2,1,k,"bookshelf")
            p(cx,1,z+4,"lectern")
            p(cx+2,7,z+3,"cartography_table")
            p(cx-2,7,z+3,"create:large_cogwheel",axis="y")
        if use in ("guild_store","gate"):
            for k in range(z+2,Z-1):
                # Gate's west bedrooms share this three-wide passage with
                # the main arch. Keep the six stores reachable above it.
                y = 3 if use == "gate" and 20 <= k <= 22 else 1
                f(x+1,y,k,x+1,y+1,k,"barrel",facing="east")
            p(cx-3,1,z+3,"create:depot")
            p(cx-3,1,z+4,"crafting_table")

    def wheels(self):
        p,f = self.put,self.fill
        for x in (17,27):
            # Open stone races under the overhanging front of the mill.
            f(x-3,0,11,x+3,1,13,"stone_bricks")
            for i in range(-2,3):
                p(x+i,1,12,"water",level=i+2)
            p(x,3,12,"create:large_water_wheel",axis="z")
            f(x,3,13,x,3,15,"create:shaft",axis="z")
            p(x,3,16,"create:gearbox",axis="x")
            p(x,4,16,"create:cogwheel",axis="y")
            p(x,4,17,"create:millstone")
            f(x,2,17,x,3,17,"create:chute",facing="down")
            p(x,1,17,"barrel",facing="south")
            f(x-2,6,11,x+2,6,13,self.wood)
            f(x-2,7,11,x+2,7,11,"spruce_fence")
            for i in (x-2,x+2):
                f(i,6,11,i,10,11,self.log)
                f(i,10,11,i,10,14,self.log,axis="z")
                p(i,9,10,"lantern",hanging="true")
                p(i,10,10,self.log,axis="z")
            f(x-2,10,11,x+2,10,11,self.log,axis="x")
            f(x,7,14,x,9,14,None)
            f(x,7,13,x,9,13,None)
            for k in range(10,14):
                for off in range(-3,4):
                    p(x+off,14-abs(off),k,self.trim if k==10 else self.roof,facing="east" if off<0 else "west")
        f(21,0,8,23,0,15,"polished_andesite")

    def ore_line(self,z):
        # Reuse the shipping plant's inventory tags, power and hopper order.
        t = n.load(mill_parent())
        for (x,y,k),cell in cells(t).items():
            if k==4 and (x==4 and 4<=y<=8 or x==5 and y in (6,8)):
                self.blocks[6+x-4,y-3,z+4] = cell
        self.put(8,1,z+4,"coppermine:project_table")

    def inn_stairs(self,cx,cz):
        # Stack two six-step flights and one short flight against the east wall.
        # The bedroom aisle links each south landing back to the north approach.
        f = self.fill
        left,right = cx+2,cx+3
        start = cz-4
        for x in (left-1,right+1):
            f(x,1,start+1,x,14,start+6,self.wood)
            for y in (2,8):
                f(x,y,cz-1,x,y+2,cz+1,"light_blue_stained_glass")
            f(x,16,start,x,16,start+3,self.wood)
            f(x,17,start,x,17,start+3,"light_blue_stained_glass")
        # The last room has a two-block ceiling. Open it over the *approach*
        # as well as the steps so a body straddling the first riser fits.
        f(left,15,start,right,15,start,None)
        f(left,16,start-1,right,16,start-1,self.wood)
        f(left,17,start-1,right,17,start-1,"light_blue_stained_glass")
        for base,rise in ((0,6),(6,6),(12,3)):
            for step in range(1,rise+1):
                z,y = start+step,base+step
                f(left,1 if not base else y-1,z,right,y-1,z,self.wood)
                f(left,y,z,right,y,z,self.trim,facing="south",half="bottom",shape="straight")
                f(left,y+1,z,right,min(y+4,base+rise+2),z,None)

    def tower(self):
        p,f = self.put,self.fill
        cx = 37
        cz = 17 if self.plan["tower_siting"]=="forward" else 24
        cap = self.plan["east_tower"]
        h = 18 if cap=="battlements" else 21
        for y in range(h+1):
            r = 5 if y<15 else 6
            for dx in range(-r,r+1):
                for dz in range(-r,r+1):
                    edge = max(abs(dx),abs(dz))
                    if abs(dx)+abs(dz)>r+3:
                        continue
                    if y in (0,6,12,15,h):
                        p(cx+dx,y,cz+dz,self.wood if edge<r else self.log)
                    elif edge==r or abs(dx)+abs(dz)==r+3:
                        window = (abs(dx)<=1 or abs(dz)<=1) and (y%6 in (2,3,4) if y<15 else 16<=y<h-1)
                        block = "light_blue_stained_glass" if window else self.stone
                        if y>=16 and not window:
                            block = self.log if edge<r or abs(dx*dz)>=12 else self.plan["plaster"]
                        p(cx+dx,y,cz+dz,block)
        for sign in (-1,1):
            for offset in range(-3,4):
                for a,b,face in ((cx+offset,cz+7*sign,"north" if sign>0 else "south"),
                                 (cx+7*sign,cz+offset,"west" if sign>0 else "east")):
                    if a<=31:
                        continue
                    p(a,15,b,self.trim,half="top",facing=face)
                    if abs(offset)==3:
                        f(a,16,b,a,h-1,b,self.log)
                        p(a,14,b,"lantern",hanging="true")
                    elif cap!="battlements":
                        p(a,h-1,b,self.trim,facing=face)
        self.arch(cx,cz-5,1,4)
        first,barrel = 1,cx+2
        if self.kind=="inn":
            self.inn_stairs(cx,cz)
            # Only an open battlement deck needs a ladder above the bedrooms.
            first = 16 if cap=="battlements" else h+1
            barrel = cx+1
        for y in range(first,h+1):
            p(cx,y,cz+3,self.log)
            p(cx,y,cz+2,"ladder",facing="north")
        self.stops["tower"]=(cx,0,cz)
        for y in (1,7,13,16):
            p(cx-2,y,cz,"lantern")
            p(barrel,y,cz,"barrel",facing="west")
            if self.kind=="inn":
                p(cx-2,y,cz-2,"green_bed",part="head",facing="north")
                p(cx-2,y,cz-1,"green_bed",part="foot",facing="north")
        for i in (-3,3):
            f(cx+i,10,cz-6,cx+i,14,cz-6,self.color)
            p(cx+i,12,cz-6,"yellow_wool")
            p(cx+i,15,cz-6,self.log)
        if cap=="battlements":
            for i in range(-5,6,2):
                for j in (-6,6):
                    if abs(i)<=3:
                        f(cx+j,h+1,cz+i,cx+j,h+2,cz+i,self.stone)
                        f(cx+i,h+1,cz+j,cx+i,h+2,cz+j,self.stone)
            f(cx,h+1,cz,cx,h+8,cz,"spruce_fence")
            f(cx+1,h+6,cz,cx+4,h+8,cz,self.color)
            return
        dome = cap=="copper_dome"
        height = 8 if dome else (16 if cap=="witch_cap" else 13)
        for j in range(height):
            r = round(7*math.sqrt(1-(j/height)**2)) if dome else round(7*(1-j/height)**1.65)
            for dx in range(-r,r+1):
                for dz in range(-r,r+1):
                    if dx*dx+dz*dz>(r+.38)**2:
                        continue
                    rib = dx==0 or dz==0 or abs(dx)==abs(dz)
                    block = "waxed_oxidized_cut_copper" if dome else "deepslate_tiles"
                    if rib or j==0:
                        block = "waxed_cut_copper" if dome or cap=="lantern_spire" else self.log
                    p(cx+dx,h+1+j,cz+dz,block)
        p(cx,h+height+1,cz,"gold_block")
        p(cx,h+height+2,cz,"lightning_rod")

    def yard(self):
        p,f = self.put,self.fill
        style = self.plan["forecourt"]
        for x in (12,32):
            for z in (2,8):
                f(x,1,z,x,3,z,"spruce_fence")
                p(x,4,z,"lantern")
        if style=="market":
            for x in (9,34):
                for i in (-3,3):
                    f(x+i,1,4,x+i,4,4,self.log)
                    f(x+i,1,7,x+i,4,7,self.log)
                for i in range(-4,5):
                    for k in range(3,9):
                        p(x+i,5-abs(k-6)//2,k,self.color if i%2 else "white_wool")
                f(x-2,1,4,x+2,1,4,"barrel",facing="north")
                p(x,2,4,"melon")
                p(x-1,2,4,"pumpkin")
                p(x+2,2,4,"create:depot")
        if style=="hedge_maze":
            for x in (2,26):
                rows = ["######## ########","#     #     #   #","# ### ##### # # #","# # #     #   # #",
                        "# # ##### ##### #","#   #   #     # #","##### # ##### # #","#     #       # #","######## ########"]
                for k,row in enumerate(rows):
                    for i,c in enumerate(row):
                        if c=="#":
                            f(x+i,1,k+1,x+i,2,k+1,"oak_leaves",persistent="true")
                p(x+7,1,6,"chest")
        if style=="fountain":
            for x in (2,42):
                f(x,1,3,x,5,33,self.stone)
                for k in range(3,34,2):
                    p(x,6,k,self.stone)
            for z in (3,33):
                for x in range(2,43):
                    if abs(x-22)<4:
                        continue
                    f(x,1,z,x,4,z,self.stone)
                    if x%2==0:
                        p(x,5,z,self.stone)
            for x in (12,32):
                f(x-2,1,7,x+2,1,11,"stone_bricks")
                f(x-1,1,8,x+1,1,10,"water")
                f(x,1,9,x,3,9,"chiseled_stone_bricks")
                p(x,4,9,"lantern")
        if style=="orchard":
            for x in (5,14,30,39):
                f(x,1,5,x,4,5,"oak_log")
                f(x-2,4,3,x+2,5,7,"flowering_azalea_leaves",persistent="true")
                f(x-1,6,4,x+1,6,6,"oak_leaves",persistent="true")
            for x in range(5,41):
                if abs(x-22)<3:
                    continue
                for z in (9,12):
                    if x%4==1:
                        f(x,1,z,x,4,z,self.log)
                f(x,5,9,x,5,12,"waxed_oxidized_cut_copper_slab")
        for x in (4,16,28,40):
            for z in (29,32):
                if (x,1,z) not in self.blocks:
                    f(x,1,z,x,4,z,"spruce_log")
                    for y,radius in ((3,2),(4,2),(5,1),(6,0)):
                        for a in range(-radius,radius+1):
                            for b in range(-radius,radius+1):
                                if abs(a)+abs(b)<=radius+1 and (x+a,y,z+b) not in self.blocks:
                                    p(x+a,y,z+b,"spruce_leaves",persistent="true")
        for x in range(2,43,3):
            for z in (1,30):
                if abs(x-22)>3 and (x,1,z) not in self.blocks:
                    p(x,1,z,"poppy" if x%2 else "azure_bluet")

    def stage(self,step):
        p,f = self.put,self.fill
        if step==1:
            f(20,0,0,24,0,36,"stone_bricks")
            f(2,0,10,42,0,11,"andesite")
            self.hall(14,15,30,27,self.kind,self.plan["ridge"]=="broad_eaves")
            if self.kind=="mill":
                self.wheels()
            if self.kind=="inn":
                f(13,5,11,31,5,14,self.wood)
                for x in (14,18,26,30):
                    f(x,1,11,x,5,11,self.log)
                    for i in (-1,1):
                        p(x+i,4,11,self.trim,half="top",facing="east" if i<0 else "west")
                    p(x,6,11,"lantern")
                f(13,6,12,31,6,12,"spruce_fence")
                f(21,6,12,23,6,15,self.wood)
                f(21,7,14,23,9,14,None)
            if self.kind=="stars":
                p(22,2,19,"create:cogwheel",axis="y")
                p(22,3,19,"end_rod")
            if self.kind=="gate":
                for x in (16,28):
                    f(x,7,12,x,11,12,self.color)
                    p(x,9,12,"gold_block")
            tag=n.Compound({k:n.String(v) for k,v in dict(id="minecraft:jigsaw",pool="minecraft:empty",
                name="minecraft:building_entrance",target="minecraft:building_entrance",
                final_state="minecraft:stone_bricks",joint="aligned").items()})
            p(22,0,0,"jigsaw",tag,orientation="north_up")
        elif step==4:
            self.yard()
        elif (step==2)==(self.plan["sequence"]=="wing_first"):
            z,Z = {"long_hall":(18,30),"setback_court":(16,28),"projecting_crosswing":(10,26)}[self.plan["west_plan"]]
            use=self.plan["west_use"]
            self.hall(3,z,11,Z,use,self.plan["west_plan"]=="long_hall")
            if use=="ore_mill":
                self.ore_line(z)
            self.join(11,14,21)
        else:
            self.tower()
            self.join(30,32,19 if self.plan["tower_siting"]=="forward" else 22)

    def join(self,left,right,z):
        self.fill(left,0,z-1,right,0,z+1,self.stone)
        self.fill(left,1,z-1,right,4,z+1,None)
        self.fill(left,5,z-1,right,5,z+1,self.log,axis="x")

    def audit(self):
        # Walkable full-block floors and stairs. Vertical ladders are separate.
        def name(pos):
            return self.blocks[pos][0]["Name"] if pos in self.blocks else ""
        def open_cell(pos):
            b = name(pos)
            return not b or b.endswith(("_carpet","poppy","azure_bluet","ladder"))
        for z in range(18):
            for y in (1,2):
                if name((22,y,z)):
                    raise ValueError(f"Obstructed north approach at {22,y,z}")
        start = (22,0,0)
        todo = deque([start])
        seen = {start}
        while todo:
            x,y,z = todo.popleft()
            for a,b in ((x+1,z),(x-1,z),(x,z+1),(x,z-1)):
                for h in (y,y-1,y+1):
                    pos=a,h,b
                    if pos in seen or not (0<=a<45 and 0<=b<39 and 0<=h<=6):
                        continue
                    if h and (not name(pos) or open_cell(pos) or name(pos).endswith(("_fence","_pane","water","lantern"))):
                        continue
                    if h>y and not name(pos).endswith("_stairs"):
                        continue
                    if all(open_cell((a,h+i,b)) for i in (1,2)):
                        seen.add(pos)
                        todo.append(pos)
        for label,pos in self.stops.items():
            if pos not in seen:
                raise ValueError(f"{self.kind}: unreachable {label} {pos}")
        return self.stops.copy()


def build_street(plan,out):
    validate(design_schema(), plan)
    if set(plan) != set(FAMILIES):
        raise ValueError("Supply one proposal for each district family")
    for kind, design in plan.items():
        if any(design.get(k) not in values for k,values in OPTIONS.items()):
            raise ValueError(f"Unknown architectural choice for {kind}")
        if (design["west_use"] == "ore_mill") != (kind == "mill"):
            raise ValueError("Only the mill has the reserved ore line")
    out.mkdir(parents=True)
    write_json(out/"street.json",plan)
    with ReviewZip(out/"landmarks.zip","w",ZIP_DEFLATED) as pack:
        pack.writestr("pack.mcmeta",json.dumps(dict(pack=dict(pack_format=48,description="Copperline | Four ages"))))
        for kind in FAMILIES:
            design=plan[kind]
            site=Site(kind,design)
            old,previous={},None
            for step in range(1,5):
                key=f"{kind}_{step}"
                site.stage(step)
                stops=site.audit()
                for pos,(state,tag) in old.items():
                    if (tag or not state["Name"].startswith("minecraft:")) and old[pos]!=site.blocks.get(pos):
                        raise ValueError(f"{key} overwrites {pos} {state}")
                t=n.File({"DataVersion":n.Int(3955),"entities":n.List[n.Compound]()})
                size=(45,max(y for x,y,z in site.blocks)+1,39)
                data=encode(t,site.blocks,size)
                pack.writestr(f"data/coppermine/structure/landmarks/{key}.nbt",data)
                target=hashlib.sha256(gzip.decompress(data)).hexdigest()
                delta=changes(old,site.blocks)
                write_json(out/(key+".json"),dict(mode="renovation" if old else "new",source=previous,
                    target=target,stops=stops,size=size,**delta))
                print(key,size,len(delta["place"]),len(delta["remove"]))
                old,previous=site.blocks.copy(),target


if __name__=="__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    sub=parser.add_subparsers(dest="action",required=True)
    offline=sub.add_parser("build")
    offline.add_argument("plan",type=Path)
    offline.add_argument("out",type=Path)
    args=parser.parse_args()
    build_street(load(args.plan), args.out)
