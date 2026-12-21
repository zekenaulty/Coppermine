"""Copperline fortified districts. Only 'generate' makes a single paid design request."""
import argparse
from functools import lru_cache
import gzip
import hashlib
import json
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED

import nbtlib as n
from village_landmarks import Site, OPTIONS, record, respond, write_json
from village_studio import encode, changes

FAMILIES = ("keep","townhall","barracks","mayor","stables","farm","tower")
STYLES = ("highland","river","crown")
TITLES = {
    "keep": ["Great chamber","Upper court","Paired turrets","Four corners","Crowned donjon"],
    "townhall": ["Council chamber","Public arcade","Records wing","Bell tower","Market square"],
    "barracks": ["Bunk hall","Second company","Quartermaster","Watch post","Enclosed drill yard"],
    "mayor": ["Town house","Garden terrace","Private library","Garden tower","Formal grounds"],
    "stables": ["Two stalls","Four stalls","Tack room","Hay loft","Paddock"],
    "farm": ["Farmstead","Seed beds","Granary","Orchard","Irrigated estate"],
    "tower": ["Lookout","Wall walk","Signal floor","Upper gallery","Beacon crown"],
}
CHOICES = {k:OPTIONS[k] for k in ("roof","stone","banner","frame","plaster")}
CHOICES.update(shape=["round","square","octagon"],cap=["merlons","spire","lantern"],
               ridge=["broad_eaves","street_gable"],crop=["wheat","carrots","potatoes"],
               frontage=["terrace","arcade","garden"])
BRIEF = """Design three visually distinct architectural traditions for a medieval Minecraft settlement.
For Highland use dark stone and square towers. River uses pale plaster, red tile and round turrets.
Crown uses clipped octagons, gilded details and blue-green roofing. Use a different tower cap, garden
frontage and staple crop for each. Pick coordinated materials. Give each of keep, townhall, barracks,
mayor's residence, stables, farm, and watchtower an individual evocative place name per tradition.
The builder will preserve a north entrance through five upgrades. Towers integrate with walkable
curtain walls, stepped corner circuits and gates. Keep the silhouettes visible above the battlements."""
def propose(out):
    fields = {k:dict(type="string",enum=v) for k,v in CHOICES.items()}
    fields["names"] = record({k:dict(type="string") for k in FAMILIES})
    out.mkdir(parents=True)
    (out/"brief.txt").write_text(BRIEF)
    result=respond("terra",BRIEF,name="citadel",schema=record({k:record(fields) for k in STYLES}))
    write_json(out/"receipt.json",{k:result.get(k) for k in ("id","status","model","usage")})
    if result["status"]!="completed":
        raise ValueError("Incomplete response")
    raw,=[p["text"] for i in result["output"] if i["type"]=="message"
          for p in i["content"] if p["type"]=="output_text"]
    write_json(out/"citadel.json",json.loads(raw))

DIR = {"n":(0,-1),"e":(1,0),"s":(0,1),"w":(-1,0)}
FACE = dict(n="north",e="east",s="south",w="west")
OPPOSITE = dict(n="s",s="n",e="w",w="e")


@lru_cache(None)
def material(name, props):
    state=n.Compound(Name=n.String(name if ":" in name else "minecraft:"+name))
    if props:
        state["Properties"]=n.Compound({k:n.String(str(v)) for k,v in props})
    return state


class Lot(Site):
    def put(self,x,y,z,block,tag=None,**props):
        if block:
            self.blocks[x,y,z]=material(block,tuple(props.items())),tag
        else:
            self.blocks.pop((x,y,z),None)

    def socket(self,x,y,z,d,style=None):
        name="coppermine:curtain" if style else "minecraft:building_entrance"
        fields=dict(id="minecraft:jigsaw",pool="coppermine:citadel/"+style if style else "minecraft:empty",
                    name=name,target=name,final_state="minecraft:stone_bricks",joint="aligned")
        self.put(x,y,z,"jigsaw",n.Compound({k:n.String(v) for k,v in fields.items()}),
                 orientation=FACE[d]+"_up")

    def turret(self,x,z,r,h,cap=None,base=0,door=True):
        p,f=self.put,self.fill
        shape=self.plan["shape"]
        def inside(i,j,r):
            if shape=="round":
                return i*i+j*j <= (r+.32)**2
            return max(abs(i),abs(j))<=r and (shape=="square" or abs(i)+abs(j)<=r+r//2)
        for i in range(-r-1,r+2):
            for j in range(-r-1,r+2):
                a,b=x+i,z+j
                if inside(i,j,r):
                    outer=not inside(i,j,r-1)
                    for y in range(base,h):
                        block=None
                        if outer:
                            block=self.stone
                            if y%6==0:
                                block="chiseled_stone_bricks"
                            elif y%6 in (2,3,4) and (not i or not j):
                                block="iron_bars" if self.kind in ("keep","tower","wall") else "light_blue_stained_glass"
                            elif y>=h-5 and self.kind not in ("keep","tower","wall"):
                                block=self.log if i*j else "glass"
                        elif (y-base)%6==0:
                            block=self.wood
                        p(a,y,b,block)
                if inside(i,j,r+1):
                    edge=not inside(i,j,r)
                    if edge and (i+j)%2==0:
                        p(a,h-1,b,"polished_andesite")
                    p(a,h,b,"stone_bricks")
                    if edge:
                        p(a,h+1,b,self.stone)
                        if (i+j)%2==0:
                            p(a,h+2,b,self.stone)
        if door:
            f(x-1,base+1,z-r,x+1,base+3,z-r+1,None)
        for y in range(base+1,h+1):
            p(x+1,y,z+r-1,self.log)
            p(x+1,y,z+r-2,"ladder",facing="north")
        for y in range(base+1,h,6):
            p(x-1,y,z+1,"lantern")
        if cap=="spire":
            for y in range(r+4):
                radius=max(0,r+1-y)
                for i in range(-radius,radius+1):
                    for j in range(-radius,radius+1):
                        if inside(i,j,radius) and not (radius>0 and inside(i,j,radius-1)):
                            p(x+i,h+4+y,z+j,"waxed_cut_copper" if i*j==0 else "dark_prismarine")
            for i in (-2,2):
                for j in (-2,2):
                    f(x+i,h+1,z+j,x+i,h+4,z+j,self.log)
            # Tie the pavilion posts into the overhanging eave ring.
            for j in (-2,2):
                f(x-r-1,h+4,z+j,x+r+1,h+4,z+j,self.log,axis="x")
            p(x,h+r+8,z,"lightning_rod")
        elif cap=="lantern":
            for i in (-2,2):
                for j in (-2,2):
                    f(x+i,h+1,z+j,x+i,h+5,z+j,self.log)
            f(x-3,h+5,z-3,x+3,h+5,z+3,"waxed_oxidized_cut_copper_slab")
            f(x-2,h+6,z-2,x+2,h+6,z+2,"waxed_cut_copper")
            f(x-1,h+7,z-1,x+1,h+7,z+1,"waxed_cut_copper")
            p(x,h+4,z,"ochre_froglight")
            p(x,h+8,z,"lightning_rod")
        elif cap=="merlons":
            f(x,h+1,z,x,h+7,z,"dark_oak_fence")
            f(x+1,h+5,z,x+4,h+7,z,self.color)
            p(x+2,h+6,z,"yellow_wool")

    def park(self,x,z):
        f=self.fill
        f(x,1,z,x,5,z,"oak_log")
        f(x-2,4,z-2,x+2,5,z+2,"flowering_azalea_leaves",persistent="true")
        f(x-1,6,z-1,x+1,6,z+1,"oak_leaves",persistent="true")

    def castle(self,stage):
        p,f=self.put,self.fill
        if stage<=2:
            y=(stage-1)*6
            f(13,y,13,31,y,29,"stone_bricks")
            for i in range(13,32):
                for j in range(13,30):
                    if i not in (13,31) and j not in (13,29):
                        continue
                    f(i,y+1,j,i,y+5,j,self.stone)
                    if (i+j)%4==0:
                        f(i,y+2,j,i,y+4,j,"iron_bars")
                    p(i,y+7,j,self.stone)
                    p(i,y+8,j,self.stone if (i+j)%2 else None)
            f(13,y+6,13,31,y+6,29,"stone_bricks")
            for a in (16,28):
                for b in (17,25):
                    f(a,y+1,b,a,y+5,b,"polished_basalt")
                    p(a,y+4,b-1,"lantern",hanging="true")
                    p(a,y+5,b-1,self.log)
            for j in range(6):
                f(20+y,y+1+j,26-j,21+y,y+1+j,26-j,"stone_brick_stairs",facing="north")
                f(20+y,y+2+j,26-j,21+y,y+8,26-j,None)
            self.arch(22,13,2,5)
            self.stops["throne"]=(22,0,19)
            f(23,1,24,25,1,24,self.trim,facing="south")
            f(23,2,25,25,3,25,self.color)
            for a in (18,26):
                f(a,2,12,a,y+5,12,self.color)
                p(a,4,12,"yellow_wool")
                p(a,y+6,12,self.log)
            if stage==2:
                for j in range(6):
                    f(20,2+j,26-j,21,7,26-j,None)
                    f(20,j+1,26-j,21,j+1,26-j,"stone_brick_stairs",facing="north")
                for i in (18,22,26):
                    f(i,8,13,i,10,13,"orange_stained_glass")
                self.stops["court"]=(22,6,19)
        if stage in (3,4):
            z=13 if stage==3 else 29
            for i in (13,31):
                self.turret(i,z,4,18 if stage==3 else 24)
                f(i+(-4 if i>22 else 2),1,z,i+(-2 if i>22 else 4),3,z,None)
                f(i,1,z-5,i,3,z-3,None)
        if stage==5:
            self.turret(23,22,5,30,self.plan["cap"],12)
            for j in range(6):
                f(26,8+j,26-j,27,15,26-j,None)
                f(26,7+j,26-j,27,7+j,26-j,"stone_brick_stairs",facing="north")
            for i in (17,27):
                self.turret(i,7,3,12)
            f(19,6,6,25,7,8,self.stone)
            self.arch(22,7,2,5)
            for i in range(19,26,2):
                p(i,8,6,self.stone)

    def stalls(self,stage):
        p,f=self.put,self.fill
        if stage<=2:
            x=11 if stage==1 else 25
            f(x,0,14,x+8,0,26,"coarse_dirt")
            for i in (x,x+4,x+8):
                f(i,1,14,i,5,14,self.log)
                f(i,1,26,i,5,26,self.log)
                f(i,1,14,i,2,26,"oak_fence")
            f(x,1,26,x+8,4,26,self.wood)
            for i in (x+2,x+6):
                p(i,1,23,"water_cauldron",level=3)
                p(i,1,25,"hay_block")
                p(i,4,14,"lantern",hanging="true")
                p(i-1,1,14,"oak_fence_gate",facing="north",open="true")
                self.stops[f"stall{i}"]=(i,0,18)
            f(x,5,14,x+8,5,26,self.wood)
            self.gable(x,14,x+8,26,5,self.plan["ridge"]=="broad_eaves")
        elif stage==3:
            f(19,0,22,25,0,28,"stone_bricks")
            f(19,1,27,25,3,27,self.wood)
            f(19,4,22,25,4,28,self.wood)
            for i in (19,25):
                f(i,1,22,i,4,22,self.log)
                f(i,1,23,i,3,27,self.wood)
            f(20,1,26,24,1,26,"barrel",facing="north")
            self.stops["tack"]=(22,0,24)
        elif stage==4:
            f(18,5,16,26,5,24,self.wood)
            f(18,6,16,26,6,16,"oak_fence")
            f(20,6,21,24,7,23,"hay_block")
            f(20,1,17,20,5,17,self.log)
            f(21,1,17,21,5,17,"ladder",facing="east")
            for i in (18,26):
                f(i,6,17,i,10,17,self.log)
            self.gable(18,16,26,24,10,False)
        else:
            for i in (5,39):
                f(i,1,4,i,1,30,"oak_fence")
            for z in (4,30):
                f(5,1,z,39,1,z,"oak_fence")
                f(20,1,z,24,1,z,None)
            for i in (8,36):
                self.park(i,8)
                f(i,1,18,i,1,22,"water_cauldron",level=3)

    def civic(self,stage):
        k=self.kind
        p,f=self.put,self.fill
        if stage==1:
            use=dict(townhall="council",mayor="inn",barracks="bunkhouse",farm="farm")[k]
            self.hall(14,16,30,28,use,self.plan["ridge"]=="broad_eaves")
            if k=="townhall":
                for i in (17,27):
                    for j in (19,21,23):
                        f(i,1,j,i+1,1,j,self.trim,facing="south")
                p(22,1,25,"lectern")
                p(22,2,26,"target")
                p(22,1,26,self.log)
            if k=="farm":
                for i in (16,18,26):
                    p(i,1,18,"composter")
                    p(i,1,19,"barrel",facing="north")
                p(24,1,20,"crafting_table")
            if k=="barracks":
                for j in range(19,26,2):
                    p(15,1,j,"red_bed",part="head",facing="west")
                    p(16,1,j,"red_bed",part="foot",facing="west")
            return
        if k=="farm" and stage in (2,5):
            for x in ((10,34) if stage==2 else (4,40)):
                for z in range(3,13):
                    for a in range(x-2,x+3):
                        if a==x and 3<z<12:
                            p(a,0,z,"water")
                        else:
                            p(a,0,z,"farmland",moisture=7)
                            p(a,1,z,self.plan["crop"] if stage==2 else "wheat",age=7)
            if stage==5:
                f(17,1,12,17,1,14,"composter")
                p(26,1,14,"coppermine:project_table")
                p(27,1,14,"create:depot")
            return
        if stage==2:
            if k=="barracks":
                self.hall(3,14,11,26,"second",False)
                for z in range(16,24,2):
                    p(4,1,z,"blue_bed",part="head",facing="west")
                    p(5,1,z,"blue_bed",part="foot",facing="west")
                self.join(11,14,20)
            else:
                edge=9 if k=="townhall" else 11
                f(13,5,edge,31,5,15,self.wood)
                for i in (14,18,26,30):
                    f(i,1,edge,i,5,edge,self.log)
                    for dx in (-1,1):
                        p(i+dx,4,edge,self.trim,half="top",facing="west" if dx<0 else "east")
                    p(i,6,edge,"lantern")
                f(14,6,edge+1,30,6,edge+1,"spruce_fence")
                f(21,6,edge+1,23,6,15,self.wood)
                f(21,7,15,23,9,15,None)
        if stage==3:
            if k=="barracks":
                f(15,1,26,18,2,26,"barrel",facing="north")
                f(15,1,25,18,1,25,"create:depot")
                p(19,1,25,"coppermine:project_table")
                f(19,1,9,19,3,9,self.log)
                f(25,1,9,25,3,9,self.log)
                f(18,4,9,26,4,9,self.log,axis="x")
                f(20,1,9,20,3,9,self.color)
                f(24,1,9,24,3,9,self.color)
            else:
                z=13 if self.plan["frontage"]=="arcade" else 17
                self.hall(3,z,11,z+12,"library" if k!="farm" else "guild_store",k=="townhall")
                self.join(11,14,20)
                if k=="farm":
                    f(5,1,23,7,3,26,"hay_block")
        if stage==4:
            if k=="farm":
                for z in (16,23,30):
                    self.park(37,z)
                f(34,1,14,40,1,14,"oak_fence")
            else:
                self.turret(37,20,5,24 if k=="townhall" else 18,self.plan["cap"])
                self.join(30,32,20)
                if k=="townhall":
                    f(36,18,14,38,20,14,"gold_block")
                    p(37,19,14,"target")
                    p(37,1,17,"bell",attachment="floor",facing="north")
        if stage==5:
            if k=="townhall":
                self.yard()
            if k=="mayor":
                for i in (9,34):
                    self.park(i,6)
                    for a in (i-4,i+4):
                        f(a,1,2,a,1,10,"oak_leaves",persistent="true")
                    for z in (2,10):
                        f(i-4,1,z,i+4,1,z,"oak_leaves",persistent="true")
                    f(i-1,1,2,i+1,1,2,None)
                f(19,0,5,25,0,7,"polished_andesite")
            if k=="barracks":
                for i in (3,41):
                    f(i,1,3,i,2,12,self.stone)
                for i in (3,25):
                    f(i,1,3,i+16,2,3,self.stone)
                for i in (8,12,32,36):
                    f(i,1,8,i,2,8,self.log)
                    p(i,3,8,"target")

    def phase(self,step):
        if step==1:
            self.fill(20,0,0,24,0,21,"stone_bricks")
            self.socket(22,0,0,"n")
        if self.kind=="keep":
            self.castle(step)
        elif self.kind=="stables":
            self.stalls(step)
        elif self.kind=="tower":
            r=5
            h=(6,12,18,24,30)[step-1]
            self.turret(22,19,r,h,self.plan["cap"] if step==5 else None)
            self.stops["guard"]=(22,0,19)
            if step>=2:
                for sign in (-1,1):
                    x=22+sign*r
                    self.fill(x,7,18,x,10,20,None)
                    for i in range(6,18):
                        a=22+sign*i
                        self.fill(a,0,17,a,6,21,self.stone)
                        for z in (17,21):
                            self.fill(a,7,z,a,7+i%2,z,self.stone)
                    self.fill(22+sign*17,7,17,22+sign*17,7,21,"oak_fence")
            if step>=3:
                for i in (19,25):
                    self.fill(i,8,13,i,14,13,self.color)
                    self.put(i,11,13,"yellow_wool")
            if step>=4:
                for i in (9,35):
                    self.turret(i,19,3,12)
                    self.fill(i-3,7,18,i+3,9,20,None)
            if step==5:
                for i in (15,29):
                    self.fill(i,1,10,i,3,10,self.stone)
                    self.put(i,4,10,"campfire")
        else:
            self.civic(step)


# The boundary ring is an exact tiling. Vanilla jigsaw growth uses the same ports
# for open-ended runs, while the closed circuit resolves both ends of every seam.
MODULES = {"plain":"ew","arcade":"ew","gate":"ew","buttress":"ew","gallery":"ew",
           "corner":"es","junction":"esw","cross":"nesw","end":"w",
           "guard":"ew","bastion":"es","citadel":"nesw","fork":"esw","beacon":"w"}


def module(style,plan,key):
    lot=Lot("wall",plan)
    p,f=lot.put,lot.fill
    ports=MODULES[key]
    tower=key in ("guard","bastion","citadel","fork","beacon")
    if tower:
        lot.turret(6,6,4,18 if key in ("guard","citadel","beacon") else 12,
                   plan["cap"] if key!="bastion" else None)
    for direction in ports:
        dx,dz=DIR[direction]
        for i in range(4 if tower else 0,7):
            for offset in range(-2,3):
                x,z=6+i*dx+offset*dz,6+i*dz-offset*dx
                if not tower or i>4:
                    f(x,0,z,x,6,z,lot.stone)
                    if abs(offset)==2:
                        f(x,7,z,x,7+i%2,z,lot.stone)
                        p(x,5,z,"chiseled_stone_bricks")
                if abs(offset)<=1:
                    f(x,7,z,x,10,z,None)
                    p(x,6,z,"stone_bricks")
        lot.socket(6+dx*6,6,6+dz*6,direction,style)
    if tower:
        # The central crossing must stay clear even in a four-way tower.
        f(5,7,5,7,10,7,None)
    else:
        f(4,0,4,8,6,8,lot.stone)
        f(5,7,5,7,9,7,None)
        for direction,(dx,dz) in DIR.items():
            for j in (-1,0,1):
                x,z=6+2*dx+j*dz,6+2*dz+j*dx
                if direction in ports:
                    f(x,7,z,x,9,z,None)
                else:
                    f(x,7,z,x,7+abs(j),z,lot.stone)
    if key in ("gate","arcade"):
        for center in ([6] if key=="gate" else [3,9]):
            for z in range(4,9):
                lot.arch(center,z,2 if key=="gate" else 1,5)
        if key=="gate":
            for x in (2,10):
                f(x,1,3,x,9,3,"chiseled_stone_bricks")
                p(x,10,3,"lantern")
                f(x,3,2,x,7,2,lot.color)
            f(2,10,3,10,10,3,lot.log,axis="x")
    if key in ("gallery","buttress"):
        for x in (1,6,11):
            for z in (3,9):
                f(x,1,z,x,5,z,"stone_bricks")
                p(x,6,z,"lantern")
                if key=="gallery":
                    f(x,6,z,x,10,z,lot.log)
        if key=="gallery":
            for z in range(2,11):
                f(0,14-abs(z-6),z,12,14-abs(z-6),z,lot.roof,facing="south" if z<6 else "north")
    return lot.blocks


# Every branch preserves socket positions and the deck datum. Gates stay open
# throughout their upgrade, so a road never turns into a solid wall.
WALL_PATHS = {
    "plain": ("buttress","gallery","guard"),
    "corner": ("bastion",), "junction": ("fork",), "cross": ("citadel",),
    "end": ("beacon",), "gate": (), "arcade": (),
}


def timber(blocks, design):
    result = {}
    for (x,y,z), (state,tag) in blocks.items():
        if not tag and state["Name"] in ("minecraft:stone_bricks","minecraft:chiseled_stone_bricks",
                                         "minecraft:"+design["stone"]):
            post = y!=6 and (x%3==0 or z%3==0)
            state = material(design["frame"]+("_log" if post else "_planks"),())
        result[x,y,z] = state,tag
    return result


def wall_upgrades(pack,out,style,design,parts):
    for base,branches in WALL_PATHS.items():
        first = "timber_"+base
        parts[first] = timber(parts[base],design)
        pack.writestr(f"data/coppermine/structure/wards/{style}/wall/{first}.nbt",structure(parts[first],13,13))
        for before,after in [(first,base)]+[(base,b) for b in branches]:
            a,b = parts[before],parts[after]
            def digest(blocks):
                return hashlib.sha256(gzip.decompress(structure(blocks,13,13))).hexdigest()
            write_json(out/f"{style}_wall_{before}_to_{after}.json",
                       dict(source=digest(a),target=digest(b),**changes(a,b)))


def rotate(blocks,turn):
    result={}
    faces=list(FACE.values())
    for (x,y,z),(state,tag) in blocks.items():
        for _ in range(turn):
            x,z=12-z,x
        props=dict(state.get("Properties",{}))
        if "facing" in props and props["facing"] in faces:
            props["facing"]=faces[(faces.index(props["facing"])+turn)%4]
        if "orientation" in props:
            i=faces.index(props["orientation"].split("_")[0])
            props["orientation"]=faces[(i+turn)%4]+"_up"
        if turn%2 and props.get("axis") in ("x","z"):
            props["axis"]="z" if props["axis"]=="x" else "x"
        result[x,y,z]=material(str(state["Name"]),tuple(props.items())),tag
    return result


def circuit(style,parts,keep):
    corners={"highland":[(0,0),(6,0),(6,6),(0,6)],
             "river":[(0,0),(6,0),(6,5),(0,5)],
             "crown":[(1,0),(5,0),(5,1),(6,1),(6,5),(5,5),(5,6),(1,6),(1,5),(0,5),(0,1),(1,1)]}[style]
    path=[]
    for (x,z),(X,Z) in zip(corners,corners[1:]+corners[:1]):
        while (x,z)!=(X,Z):
            path.append((x,z))
            x+=(X>x)-(X<x)
            z+=(Z>z)-(Z<z)
    out,layout={},[]
    for i,(x,z) in enumerate(path):
        sides={(a-x,b-z) for a,b in (path[i-1],path[(i+1)%len(path)])}
        if (x,z)==(3,0):
            key="gate"
        elif (x,z) in corners:
            key="bastion" if x in (0,6) or z in (0,6) else "corner"
        else:
            key=["buttress","plain","guard","gallery","arcade"][i%5]
        turn=next(t for t in range(4) if {list(DIR.values())[(list(DIR).index(d)+t)%4] for d in MODULES[key]}==sides)
        layout.append(dict(piece=key,turns=turn,origin=[13*x,0,13*z]))
        for (a,y,b),cell in rotate(parts[key],turn).items():
            out[13*x+a,y,13*z+b]=cell
    seams=0
    for (x,y,z),(state,tag) in list(out.items()):
        if not tag or tag.get("name")!="coppermine:curtain":
            continue
        d=state["Properties"]["orientation"].split("_")[0][0]
        dx,dz=DIR[d]
        other,peer=out[x+dx,y,z+dz]
        if peer["name"]!=tag["target"] or other["Properties"]["orientation"]!=FACE[OPPOSITE[d]]+"_up":
            raise ValueError("Open curtain seam")
        seams+=1
    if seams!=2*len(path):
        raise ValueError("Missing connectors")
    for (x,y,z),cell in keep.items():
        pos=(x+23,y,z+20)
        if pos in out:
            raise ValueError(f"Keep overlaps wall {pos}")
        out[pos]=cell
    for z in range(20):
        for x in range(44,47):
            out[x,0,z]=material("minecraft:stone_bricks",()),None
    return out,layout


def structure(blocks,w,d):
    h=max(y for x,y,z in blocks)+1
    for x,y,z in blocks:
        if not (0<=x<w and 0<=z<d and 0<=y<48):
            raise ValueError(f"Outside lot: {x,y,z}")
    return encode(n.File({"DataVersion":n.Int(3955),"entities":n.List[n.Compound]()}),blocks,(w,h,d))


def build(plan,out):
    out.mkdir(parents=True)
    write_json(out/"plan.json",plan)
    with ZipFile(out/"citadel.zip","w",ZIP_DEFLATED) as pack:
        pack.writestr("pack.mcmeta",json.dumps({"pack":{"pack_format":48,"description":"Copperline | The Wards"}}))
        for style in STYLES:
            design=dict(plan[style],forecourt="market")
            if any(design[k] not in choices for k,choices in CHOICES.items()):
                raise ValueError(style)
            for kind in FAMILIES:
                lot=Lot(kind,design)
                previous,old=None,{}
                for step,label in enumerate(TITLES[kind],1):
                    key=f"{style}/{kind}_{step}"
                    lot.phase(step)
                    stops=lot.audit()
                    data=structure(lot.blocks,45,39)
                    pack.writestr(f"data/coppermine/structure/wards/{key}.nbt",data)
                    target=hashlib.sha256(gzip.decompress(data)).hexdigest()
                    write_json(out/(key.replace("/","_")+".json"),dict(stage=label,source=previous,
                            target=target,stops=stops,**changes(old,lot.blocks)))
                    old,previous=lot.blocks.copy(),target
                if kind=="keep":
                    keep=old
                print(style,kind,len(old),flush=True)
            parts={k:module(style,design,k) for k in MODULES}
            entries=[]
            for key,blocks in parts.items():
                location=f"wards/{style}/wall/{key}"
                pack.writestr(f"data/coppermine/structure/{location}.nbt",structure(blocks,13,13))
                entries.append(dict(weight=3 if key in ("plain","buttress","gallery") else 1,
                    element=dict(element_type="minecraft:single_pool_element",location="coppermine:"+location,
                                 projection="rigid",processors="minecraft:empty")))
            pack.writestr(f"data/coppermine/worldgen/template_pool/citadel/{style}.json",
                          json.dumps(dict(fallback="minecraft:empty",elements=entries)))
            wall_upgrades(pack,out,style,design,parts)
            blocks,layout=circuit(style,parts,keep)
            write_json(out/(style+"_circuit.json"),layout)
            pack.writestr(f"data/coppermine/structure/wards/{style}/circuit.nbt",structure(blocks,91,91))


if __name__=="__main__":
    cmd=argparse.ArgumentParser(description=__doc__)
    sub=cmd.add_subparsers(dest="action",required=True)
    sub.add_parser("generate").add_argument("out",type=Path)
    offline=sub.add_parser("build")
    offline.add_argument("plan",type=Path)
    offline.add_argument("out",type=Path)
    args=cmd.parse_args()
    if args.action=="generate":
        propose(args.out)
    else:
        build(json.loads(args.plan.read_text()),args.out)
