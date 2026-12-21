"""Astra district study. Only the explicit generate command uses the provider."""
import argparse
import json
import hashlib
import gzip
import nbtlib as n
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED

from village_citadel import (Lot, Site, DIR, FACE, OPPOSITE, STYLES, MODULES, material,
                             module, rotate, structure, timber, record, respond, write_json)

DOCS = Path(__file__).resolve().parents[1]/"docs/village-studio"
ROLES = ("bakehouse","granary","dormitory","archive","workshop","infirmary")
CAPS = ("spire","lantern","merlons")
SHAPES = ("round","octagon","square")
BRIEF = """Design three coherent four-age fortified towns for Copperline Minecraft. Use Highland
(dark square stone), River (round river towers and red tile) and Crown (prismarine and octagons)
as starting traditions. Layer in different forms from the other towns. The keep, a farm, the guard
lodgings and a Create twin-wheel mill grow into an inhabited double circuit with public services.
Pick distinct silhouettes, cap and function combinations. Use all six roles ONCE per town across
the corner, midway, gate-side, inner, barracks annex and west court towers. Differentiate the
barracks commons, inner wall and waterside edge. Choose which public amenity arrives first,
then the others. Give each town and each of its four stages a short vivid original name."""

def generate(out):
    def choice(values):
        return dict(type="string",enum=list(values))
    tower=record(dict(shape=choice(SHAPES),cap=choice(CAPS),role=choice(ROLES)))
    style=record(dict(name=dict(type="string"),ages=record({k:dict(type="string") for k in "abcd"}),
                      towers=record({k:tower for k in ("corner","midway","gate","inner","annex","west")}),
                      commons=choice(("mess","library","guild")), curtain=choice(("gallery","arcade","buttress")),
                      edge=choice(("quay","garden","orchard")),first=choice(("inn","stables","townhall"))))
    out.mkdir(parents=True)
    (out/"brief.txt").write_text(BRIEF)
    write_json(out/"receipt.json",dict(model="gpt-6.3-astra",status="submitted"))
    result=respond("astra",BRIEF,name="wards",schema=record({s:style for s in STYLES}))
    write_json(out/"receipt.json",{k:result.get(k) for k in ("id","model","status","usage")})
    if result["status"]!="completed":
        raise ValueError("Incomplete response")
    raw,=[part["text"] for item in result["output"] if item["type"]=="message"
          for part in item["content"] if part["type"]=="output_text"]
    write_json(out/"towns.json",json.loads(raw))

def tower(style,plan,spec,key):
    local=dict(plan,**spec)
    lot=Lot("wall",local)
    lot.blocks=module(style,local,key)
    # Refit the lower chamber without obstructing the deck or the ladder.
    p,f=lot.put,lot.fill
    role=spec["role"]
    if key=="fork":
        # The fork's north side is free. Do not tunnel along the three solid legs.
        f(5,1,2,7,3,4,None)
    if key=="bastion":
        # A courtyard-side entrance clear of the adjoining wall legs.
        f(4,1,2,5,3,4,None)
    if role in ("dormitory","infirmary"):
        for x in (4,8):
            for z,part in [(6,"foot"),(7,"head")]:
                p(x,1,z,"white_bed" if role=="infirmary" else "red_bed",part=part,facing="south")
        p(8,1,5,"brewing_stand" if role=="infirmary" else "barrel")
    elif role=="archive":
        f(4,1,5,4,3,7,"bookshelf")
        p(8,1,6,"lectern",facing="west")
        p(8,1,7,"cartography_table")
    elif role=="granary":
        f(4,1,5,4,3,7,"hay_block")
        f(8,1,5,8,2,7,"barrel",facing="west")
        p(6,1,8,"composter")
    elif role=="workshop":
        p(4,1,6,"coppermine:project_table")
        p(4,1,7,"create:depot")
        p(8,1,6,"stonecutter")
        p(8,1,7,"crafting_table")
    else:
        f(4,1,5,4,1,7,"smoker",facing="east")
        p(8,1,6,"crafting_table")
        p(8,1,7,"barrel",facing="west")
        f(4,2,5,4,2,7,"bricks")
    # A glazed service floor above the rampart.
    if key=="guard":
        for x in (4,8):
            f(x,13,5,x,13,7,lot.wood)
            p(x,14,6,"lantern")
        for i in (-1,1):
            f(5,14,6+4*i,7,15,6+4*i,"light_blue_stained_glass")
    return lot.blocks


def mill_span(style,plan):
    # The same vertical chute and gearbox train tested in the Twinwheel Mill.
    lot=Lot("wall",plan)
    lot.blocks=module(style,plan,"plain")
    p,f=lot.put,lot.fill
    f(3,1,4,9,5,8,None)
    f(3,0,1,9,1,3,"stone_bricks")
    for i in range(5):
        p(i+4,1,2,"water",level=i)
    p(6,3,2,"create:large_water_wheel",axis="z")
    f(6,3,3,6,3,5,"create:shaft",axis="z")
    p(6,3,6,"create:gearbox",axis="x")
    p(6,4,6,"create:cogwheel",axis="y")
    p(6,4,7,"create:millstone")
    f(6,2,7,6,3,7,"create:chute",facing="down")
    p(6,1,7,"barrel",facing="south")
    for x in (3,9):
        f(x,1,8,x,5,8,lot.log)
        f(x,1,3,x,5,3,lot.log)
        p(x,6,3,"lantern")
        p(x,6,8,lot.stone)
    f(3,5,8,9,5,8,lot.log,axis="x")
    f(3,5,3,9,5,3,lot.log,axis="x")
    f(3,6,2,9,6,3,lot.wood)
    p(4,1,7,"create:depot")
    p(8,1,7,"coppermine:project_table")
    return lot.blocks


def catalog(style,plan,design):
    parts={k:module(style,plan,k) for k in ("plain","buttress","arcade","gallery","gate","corner","junction")}
    # Climb from either side before the town has towers. Leave the deck itself unbroken.
    gate=Lot("wall",plan)
    gate.blocks=parts["gate"]
    for x,z,back,face in ((3,9,8,"south"),(9,3,4,"north")):
        gate.fill(x,1,z,x,6,z,"ladder",facing=face)
        gate.fill(x,7,back,x,8,back,None)
    for k in ("plain","gate","corner","junction"):
        parts["wood_"+k]=timber(parts[k],plan)
    for name,spec in design["towers"].items():
        key={"corner":"bastion","inner":"bastion","west":"fork","annex":"guard"}.get(name,"guard")
        parts[name+"_tower"]=tower(style,plan,spec,key)
    parts["watermill"]=mill_span(style,plan)
    for part in parts.values():
        for _,tag in part.values():
            if tag:
                tag["pool"]=n.String("coppermine:towns/"+style)
    return parts


def network(age,design):
    # A graph, including two elevated links over the market streets.
    nodes=set()
    def square(a,b):
        for i in range(a,b+1):
            nodes.update(((i,a),(i,b),(a,i),(b,i)))
    if age>=2:
        square(5,9)
    if age>=3:
        square(0,14)
        nodes.update((x,5) for x in (*range(1,5),*range(10,14)))
    for x,z in sorted(nodes):
        ports={d for d,(dx,dz) in DIR.items() if (x+dx,z+dz) in nodes}
        inner=5<=x<=9 and 5<=z<=9
        key="plain"
        if len(ports)==3:
            key="west_tower" if age==4 else "junction"
        elif ports not in (set("ew"),set("ns")):
            key=("inner_tower" if inner else "corner_tower") if age==4 else "corner"
        elif (x==7 or z==7) or (z==5 and x in (4,10,12,2)):
            key="gate"
        elif age==4 and z==5 and x in (1,3,11,13):
            key="annex_tower" if x>7 else "watermill"
        elif age==4 and (x in (6,8) or z in (6,8)) and not inner:
            key="gate_tower"
        elif age==4 and (x in (3,11) or z in (3,11)):
            key="midway_tower"
        elif (age>=3 and inner) or age==4:
            key=design["curtain"] if inner or (x+z)%2 else "buttress"
        if age==2 or (age==3 and not inner):
            key="wood_"+key
        base={"corner_tower":"bastion","inner_tower":"bastion","west_tower":"fork",
              "gate_tower":"guard","midway_tower":"guard","annex_tower":"guard","watermill":"plain"}.get(key,key.removeprefix("wood_"))
        # Face the chamber doors towards town, mill barrels towards the farm.
        prefer=0 if key=="watermill" else (2 if z<7 else 0) if "e" in ports else (1 if x<7 else 3)
        turns=next(t for t in (prefer,0,1,2,3) if
                   {"nesw"[("nesw".index(d)+t)%4] for d in MODULES[base]}==ports)
        yield x,z,key,turns


def plots(age,design):
    yield "keep",75,78,(1,2,4,5)[age-1]
    yield "farm",16,78,(2,3,4,5)[age-1]
    yield "barracks",134,78,(1,2,3,5)[age-1]
    if age>=2:
        yield "mill",16,19,(1,2,4)[age-2]
    order=["stables","inn","townhall"]
    i=order.index(design["first"])
    for j,kind in enumerate(order[i:]+order[:i]):
        if age>=j+2:
            x,z=[(134,19),(75,137),(134,137)][j]
            yield kind,x,z,min(4 if kind=="inn" else 5,2*(age-j-1)+1)
    if age>=3:
        yield "mayor",75,19,3 if age==3 else 5
    if age==4:
        yield "stars",16,137,4


def house(kind,level,plan,design):
    if kind in ("mill","stars","inn"):
        values=json.loads((DOCS/"landmarks.json").read_text())[kind]
        site=Site(kind,dict(values,**{k:plan[k] for k in ("frame","stone","banner","plaster")}))
        for step in range(1,level+1):
            site.stage(step)
    else:
        site=Lot(kind,plan)
        for step in range(1,level+1):
            site.phase(step)
        if kind=="barracks" and level>=3:
            kit={"mess":("smoker","crafting_table","barrel"),"library":("bookshelf","lectern","cartography_table"),
                 "guild":("create:depot","stonecutter","coppermine:project_table")}[design["commons"]]
            for x,block in enumerate(kit,24):
                site.put(x,1,24,block)
            site.fill(24,1,21,26,1,21,site.wood)
            site.fill(24,1,20,26,1,20,site.trim,facing="north")
    site.audit()
    return site.blocks


def town(style,age,plan,design,parts,*,builder=house):
    land=Lot("streets",plan)
    f,p=land.fill,land.put
    north=(75,15,15,15)[age-1]
    south=(117,133,181,181)[age-1]
    # Roads occupy reserved bands, including the strips under the raised links.
    for z in (75,15,61,133,181):
        if north<=z<=south:
            f(14,0,z-1,180,0,z+1,"stone_bricks")
    for x in (14,58,136,180):
        f(x-1,0,north,x+1,0,south,"stone_bricks")
    if age>=2:
        for x in (38,97,156):
            f(x-1,0,15,x+1,0,19,"stone_bricks")
        f(96,0,61,98,0,78,"stone_bricks")
    for x in (38,97,156):
        f(x-1,0,75,x+1,0,78,"stone_bricks")
        if age>=3:
            f(x-1,0,133,x+1,0,137,"stone_bricks")
    if age>=3:
        for z in (0,181):
            f(96,0,z,98,0,z+15 if z==0 else 194,"stone_bricks")
        for x in (0,180):
            f(x,0,96,x+14,0,98,"stone_bricks")
        for x in (16,48,144,176):
            for z in (63,130):
                if design["edge"]=="orchard":
                    land.park(x,z)
                elif design["edge"]=="garden":
                    f(x-2,1,z,x+2,1,z,"flowering_azalea_leaves",persistent="true")
                    p(x,1,z,"ochre_froglight")
                else:
                    f(x-3,0,z-1,x+3,0,z+1,"spruce_planks")
                    for a in (-3,3):
                        p(x+a,1,z,"barrel")
                        p(x+a,2,z,"lantern")
    # Small shared gardens line the retained roads. Each row has a gap at the
    # crosswalks and sits outside all building reservations.
    for z in (104,113):
        for x in (63,131):
            land.park(x,z)
    if age>=2:
        for x in (23,53,81,113,141,171):
            for z in ([13,59,179] if age>=3 else [13,59]):
                land.park(x,z)
        for x in (30,46,149,165):
            f(x-2,1,57,x+2,1,57,"oak_leaves",persistent="true")
            p(x,2,57,"lantern")
    if age==4:
        for x in (20,46,148,174):
            f(x-1,0,72,x+1,0,75,"spruce_planks")
        for x in (12,60,134,182):
            for z in (28,50,84,110,148,172):
                f(x,1,z,x,3,z,"spruce_fence")
                p(x,4,z,"lantern")
    blocks=land.blocks
    layout={}
    def stamp(name,key,x,z,part,turns=0):
        layout[name]=dict(template=key,origin=[x,0,z],turns=turns)
        for (a,y,b),cell in part.items():
            pos=x+a,y,z+b
            if pos in blocks and y>0:
                raise ValueError((name,pos,cell[0]["Name"],blocks[pos][0]["Name"]))
            if not (0<=pos[0]<195 and 0<=pos[2]<195):
                raise ValueError(pos)
            blocks[pos]=cell
    for kind,x,z,level in plots(age,design):
        stamp(kind,kind+"_"+str(level),x,z,builder(kind,level,plan,design))
    for x,z,key,turns in network(age,design):
        stamp(f"wall_{x}_{z}",key,13*x,13*z,rotate(parts[key],turns),turns)
    verify(blocks,layout)
    return blocks,layout


def verify(blocks,layout):
    from collections import deque
    decks=set()
    def reach(start,h):
        q=deque([start])
        seen={start}
        while q:
            x,z=q.popleft()
            for a,b in DIR.values():
                i,j=x+a,z+b
                if (i,j) in seen or (i,h,j) not in blocks:
                    continue
                if any((i,h+y,j) in blocks for y in (1,2)):
                    continue
                seen.add((i,j))
                q.append((i,j))
        return seen
    streets=reach((38,75),0)
    for name,row in layout.items():
        x,_,z=row["origin"]
        if name.startswith("wall_"):
            decks.add((x+6,z+6))
        elif (x+22,z) not in streets:
            raise ValueError(f"No road to {name}")
    if decks and not decks<=reach((97,71),6):
        raise ValueError(f"Broken deck {decks-reach((97,71),6)}")
    for (x,y,z),(state,tag) in blocks.items():
        if tag and tag.get("name")=="coppermine:curtain":
            d=state["Properties"]["orientation"][0]
            a,b=DIR[d]
            other,peer=blocks[x+a,y,z+b]
            if peer["name"]!=tag["target"] or other["Properties"]["orientation"]!=FACE[OPPOSITE[d]]+"_up":
                raise ValueError("Unmatched wall terminal")


def build(out,designs):
    out.mkdir(parents=True)
    palette=json.loads((DOCS/"citadel.json").read_text())
    with ZipFile(out/"towns.zip","w",ZIP_DEFLATED) as pack:
        pack.writestr("pack.mcmeta",json.dumps(dict(pack=dict(pack_format=48,description="Copperline | Fort towns"))))
        for style in STYLES:
            design=designs[style]
            if {v["role"] for v in design["towers"].values()}!=set(ROLES):
                raise ValueError("Each town needs all six services")
            plan=dict(palette[style],forecourt="market")
            parts=catalog(style,plan,design)
            for key,part in parts.items():
                pack.writestr(f"data/coppermine/structure/towns/{style}/wall/{key}.nbt",structure(part,13,13))
            entries=[dict(weight=3 if key in ("plain",design["curtain"]) else 1,
                      element=dict(element_type="minecraft:single_pool_element",location=f"coppermine:towns/{style}/wall/{key}",
                                   projection="rigid",processors="minecraft:empty"))
                     for key in parts if not key.startswith("wood_")]
            pack.writestr(f"data/coppermine/worldgen/template_pool/towns/{style}.json",
                          json.dumps(dict(fallback="minecraft:empty",elements=entries)))
            previous={}
            old={}
            source=None
            for age in range(1,5):
                blocks,layout=town(style,age,plan,design,parts)
                print(style,age,len(blocks),flush=True)
                data=structure(blocks,195,195)
                pack.writestr(f"data/coppermine/structure/towns/{style}/{age}.nbt",data)
                digest=hashlib.sha256(gzip.decompress(data)).hexdigest()
                patch={pos:cell for pos,cell in blocks.items() if old.get(pos)!=cell}
                removed=old.keys()-blocks.keys()
                if old:
                    # Retire only cells owned by the previous blueprint. Restore the common ground datum.
                    for pos in removed:
                        patch[pos]=material("grass_block" if pos[1]==0 else "air",()),None
                    pack.writestr(f"data/coppermine/structure/towns/{style}/upgrade_{age}.nbt",structure(patch,195,195))
                write_json(out/f"{style}_{age}.json",dict(source=source,target=digest,
                           changed=len(patch),removed=len(removed),preserved=len(old.keys()-patch.keys()),
                           name=design["name"],age=design["ages"]["abcd"[age-1]].split(" — ")[0],
                           layout=layout,retained=[k for k in previous if previous[k]==layout[k]],
                           revised=[k for k in previous if previous[k]!=layout[k]],added=sorted(layout.keys()-previous.keys())))
                previous,source,old=layout,digest,blocks


if __name__=="__main__":
    cli=argparse.ArgumentParser(description=__doc__)
    cli.add_argument("action",choices=["build","generate"])
    cli.add_argument("out",type=Path)
    args=cli.parse_args()
    if args.action=="generate":
        generate(args.out)
    else:
        build(args.out,json.loads((DOCS/"towns.json").read_text()))
