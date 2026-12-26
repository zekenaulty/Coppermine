"""Compile the committed Astra decisions to ordinary Minecraft structure resources."""
import argparse
import json
import nbtlib as n

from authoring_io import accepted
from village_astra import BASE, DOC, batches, run, write_json
from village_studio import cells, encode, xyz
from village_citadel import Lot, material, structure
import village_towns as towns

OUTPUT=BASE.parent/"astra"
BOOK=BASE.parent.parent/"copperline/astra.json"
PALETTES = accepted(DOC.parent / "citadel.json")
LANDMARKS = accepted(DOC.parent / "landmarks.json")
for name,base,roof,frame,plaster,banner in [
        ("copper","river","waxed_cut_copper","dark_oak","calcite","cyan"),
        ("slate","highland","deepslate_tile","spruce","white_terracotta","purple"),
        ("orchard","river","dark_prismarine","oak","packed_mud","green")]:
    PALETTES[name]=dict(PALETTES[base],roof=roof,frame=frame,plaster=plaster,banner=banner)


def style(d):
    return dict(PALETTES[d["palette"]],shape=d["shape"],cap=d["crown"],
                ridge="street_gable" if d["ridge"]=="street" else "broad_eaves",
                forecourt=dict(garden="orchard",freight="fountain",market="market")[d["front"]])


def person(name,pos):
    x,y,z=pos
    return n.Compound(pos=n.List[n.Double]([x+.5,y,z+.5]),blockPos=xyz(pos),
        nbt=n.Compound(id=n.String("minecraft:villager"),PersistenceRequired=n.Byte(1),
          CustomName=n.String(json.dumps({"text":name})),CustomNameVisible=n.Byte(1),
          VillagerData=n.Compound(type=n.String("minecraft:plains"),profession=n.String("minecraft:none"),level=n.Int(1))))


def package(blocks,d,entities,grade=0,width=45,depth=39):
    if not entities:
        entities=[person(d["resident"],(22,grade+1,3))]
    for entity in entities:
        entity["nbt"]["CustomName"]=n.String(json.dumps({"text":d["resident"]}))
        entity["nbt"]["CustomNameVisible"]=n.Byte(1)
    t=n.File(dict(DataVersion=n.Int(3955),entities=n.List[n.Compound](entities)))
    shifted={(x,y+grade,z):v for (x,y,z),v in blocks.items()}
    for x,y,z in shifted:
        if not (0<=x<width and 0<=y<50 and 0<=z<depth):
            raise ValueError((d["name"],x,y,z))
    return encode(t,shifted,(width,max(p[1] for p in shifted)+1,depth))


def forecourt(lot,front):
    f,p=lot.fill,lot.put
    for x in (9,34):
        if front=="garden":
            lot.park(x,6)
            for k in (-4,4):
                f(x+k,1,3,x+k,1,9,"oak_leaves",persistent="true")
            for a in range(x-3,x+4):
                p(a,1,3,"azure_bluet" if a%2 else "poppy")
        else:
            for a in (x-3,x+3):
                for b in (4,8):
                    f(a,1,b,a,4,b,lot.log)
                    p(a,5,b,"lantern")
            if front=="market":
                for a in range(x-4,x+5):
                    f(a,4,3,a,4,9,lot.color if a%2 else "white_wool")
                f(x-2,1,5,x+2,1,5,lot.wood)
                p(x,2,5,"potted_poppy")
            else:
                f(x-3,4,4,x+3,4,4,lot.log,axis="x")
                f(x-3,4,8,x+3,4,8,lot.log,axis="x")
                f(x,4,4,x,4,8,"create:shaft",axis="z")
                f(x-2,1,7,x-1,2,8,"barrel",facing="north")
                p(x+2,1,6,"create:depot")
    for x in (18,26):
        f(x,1,2,x,3,2,"spruce_fence")
        p(x,4,2,"lantern")


PERCH={"assay_archive","dispatch_post","watch_store","fitters_shop","dungeon_supply","power_gallery"}
GLASS={"wash_mill","wash_crusher","washhouse","gardener_yard","refinery_crew","mixer_shed"}
CRANE={"quarry_station","ore_crusher","ore_mill","freight_yard","contraption_bench","press_shed","dungeon_cache"}


def upper_range(lot,key,w,h,depth,grade):
    """An independent frame outside the entire machine bounding box."""
    p,f=lot.put,lot.fill
    east=27+w
    y=h-grade+1
    rear=14+depth
    for a in (26,east):
        for b in (14,rear-1):
            f(a,1,b,a,y,b,lot.log)
            f(a,y-2,b-1,a,y-1,b-1,lot.trim,facing="south",half="top")
    f(26,y,13,east,y,rear,lot.wood)
    for b in (14,rear-1):
        f(26,y,b,east,y,b,lot.log,axis="x")
    # A continuous, externally accessible ladder and a clear landing. No
    # support or shaft crosses the original machinery, even for tall washers.
    f(east,1,rear-2,east,y,rear-2,lot.log)
    f(east+1,1,rear-2,east+1,y,rear-2,"ladder",facing="east")
    for a in (26,east):
        f(a,y+1,13,a,y+1,rear,"spruce_fence")
    f(east,y+1,rear-2,east,y+1,rear-2,None)
    f(27,y+1,13,east-1,y+1,13,"spruce_fence")
    if key in PERCH:
        lot.turret(31,18,3,y+12,lot.plan["cap"],base=y)
        f(30,y+1,13,32,y+1,13,None)
        f(30,y+1,12,32,y+1,12,"spruce_fence")
        f(30,y,12,32,y,12,lot.wood)
        p(30,y+1,18,"cartography_table")
        p(32,y+1,17,"lectern")
    elif key in GLASS:
        for a in (27,east-1):
            f(a,y+1,14,a,y+4,rear-1,"light_blue_stained_glass")
            for b in (14,rear-1):
                f(a,y+1,b,a,y+4,b,lot.log)
        for b in (14,rear-1):
            f(28,y+1,b,east-2,y+4,b,"glass")
            f(27,y+4,b,east-1,y+4,b,lot.log,axis="x")
        f(east-1,y+1,rear-3,east-1,y+3,rear-2,None)
        for a in range(27,east):
            rise=min(a-27,east-1-a)
            for b in range(13,rear+1):
                p(a,y+5+rise,b,"waxed_cut_copper" if b in (13,rear,17) else "glass")
            for b in (14,rear-1):
                f(a,y+5,b,a,y+4+rise,b,"glass")
        for b in range(15,rear-2,2):
            p(28,y+1,b,"barrel")
            p(28,y+2,b,"potted_fern")
            p(east-2,y+1,b,"water_cauldron",level=3)
    elif key in CRANE:
        for a in (28,33):
            f(a,y+1,16,a,y+5,16,lot.log)
            f(a,y+1,21,a,y+5,21,lot.log)
        lot.gable(27,15,34,22,y+5,True)
        f(30,y+4,10,30,y+4,21,lot.log,axis="z")
        f(30,y+1,10,30,y+3,10,"chain")
        p(30,y,10,"lantern",hanging="true")
        f(28,y+1,18,29,y+2,20,"barrel",facing="east")
        p(31,y+1,19,"create:depot")
    else:
        for a in (28,east-2):
            f(a,y+1,15,a,y+4,15,lot.log)
            f(a,y+1,21,a,y+4,21,lot.log)
        lot.gable(27,14,east-1,22,y+4,True)
        f(28,y+1,19,30,y+2,20,"barrel",facing="north")
        p(32,y+1,17,"crafting_table")
        if depth>15:
            for a in range(28,east-2,3):
                f(a,y+1,25,a+1,y+2,rear-4,"hay_block" if key=="lumber_mill" else "barrel")


def workshop(row,d):
    source=n.load(BASE.parent/row["source"])
    w,h,depth=map(int,source["size"])
    original=cells(source)
    door,=[pos for pos,(_,tag) in original.items() if tag and tag.get("name")=="minecraft:building_entrance"]
    west=door[0]==0
    ox,oz=27,14
    dx,dz=ox+door[0],oz+door[2]
    lot=Lot(row["id"],style(d))
    f,p=lot.fill,lot.put
    # Use a shared datum. West-facing job houses keep their sunken machine layer.
    f(20,0,0,24,0,42,"stone_bricks")
    f(3,0,10,43,0,12,"polished_andesite")
    f(21,0,dz-1,dx,0,dz+1,"stone_bricks")
    if not west:
        f(dx-1,0,10,dx+1,0,dz,"stone_bricks")
    forecourt(lot,d["front"])
    cross=d["ridge"]=="cross"
    x=(2 if cross else 4) if w>=13 else (4 if cross else 6)
    z=15 if d["front"]!="freight" else 17
    end=min(31,z+(12 if cross else 16)+(2 if w>=13 else 0))
    lot.hall(x,z,18,end,d["room"],cross)
    cx=(x+18)//2
    f(cx-1,0,11,cx+1,0,z,"stone_bricks")
    # The first landing stays open. A separate ladder reaches a floored attic
    # between the collar beams and the dormers. Brace the gable over the street.
    f(x,12,z,18,12,end,lot.wood)
    f(cx+1,7,z+3,cx+1,12,z+3,lot.log)
    f(cx+1,7,z+4,cx+1,12,z+4,"ladder",facing="south")
    for j in (end-4,end-3):
        p(cx,13,j,"barrel",facing="north")
    p(cx-1,13,end-4,"lantern")
    for a in (cx-3,cx+3):
        f(a,1,z-2,a,5,z-2,lot.log)
        f(a,5,z-2,a,5,z,lot.log,axis="z")
    # A public gallery meets the job wing beyond the original boundary.
    f(18,5,19,26,5,23,lot.wood)
    for a in (19,25):
        for b in (19,23):
            f(a,1,b,a,5,b,lot.log)
            p(a,4,b-1,"lantern",hanging="true")
            p(a,5,b-1,lot.log)
    for j in range(18,25):
        f(19,9-abs(21-j),j,26,9-abs(21-j),j,lot.roof,facing="south" if j<21 else "north")
    # A rear stair turret, with its own access from the service lane.
    if row["id"] in PERCH:
        lot.park(12,39)
    else:
        lot.turret(12,39,4,18 if d["crown"]=="spire" else 12,d["crown"])
    f(12,0,34,22,0,34,"stone_bricks")
    f(12,0,34,12,0,36,"stone_bricks")
    if depth<=12:
        lot.park(36,34)
        f(28,1,30,32,1,30,"barrel",facing="north")
        f(27,0,28,39,0,29,"polished_andesite")
    # Respect the complete work envelope including intentional air and fluid space.
    for pos in list(lot.blocks):
        a,y,b=pos
        if ox<=a<ox+w and oz<=b<oz+depth and y>=-door[1]:
            del lot.blocks[pos]
    upper_range(lot,row["id"],w,h,depth,door[1])
    for (a,y,b),cell in original.items():
        lot.blocks[a+ox,y-door[1],b+oz]=cell
    for e in source["entities"]:
        for field,cls in (("pos",n.Double),("blockPos",n.Int)):
            e[field]=n.List[cls]([cls(v+delta) for v,delta in zip(e[field],(ox,1-door[1],oz))])
    lot.stops["workshop"]=(dx-int(west),0,dz-int(not west))
    lot.audit()
    return package(lot.blocks,d,source["entities"],1,46,46)


def civic(key,d,level=None):
    plan=style(d)
    if key=="cottage":
        lot=Lot(key,plan)
        lot.hall(14,16,30,30,d["room"],d["ridge"]=="cross")
        lot.fill(20,0,0,24,0,16,"stone_bricks")
        forecourt(lot,d["front"])
        lot.audit()
        return lot.blocks
    if key in ("mill","stars","inn","gate"):
        values = LANDMARKS[key].copy()
        values.update({k:plan[k] for k in ("frame","roof","stone","plaster","banner","ridge")})
        values.update(east_tower={"spire":"lantern_spire","lantern":"copper_dome","merlons":"battlements"}[d["crown"]],
                      forecourt=plan["forecourt"],tower_siting="forward" if d["shape"]=="square" else "setback")
        if key!="mill":
            values["west_use"]=d["room"]
        lot=Lot(key,values)
        for i in range(1,(level or 4)+1):
            lot.stage(i)
        lot.audit()
        return lot.blocks
    limit=5
    return towns.house(key,level or limit,plan,{"commons":{"garden":"library","freight":"guild","market":"mess"}[d["front"]]})


def estate(key,d):
    """An occupied rear range, reached along the east lane outside the original lot."""
    lot=Lot(key,style(d))
    lot.blocks=civic(key,d)
    f,p=lot.fill,lot.put
    f(44,0,0,46,0,41,"stone_bricks")
    f(2,0,39,46,0,41,"stone_bricks")
    f(2,0,42,42,0,47,lot.wood)
    supply={"mill":"hay_block","farm":"composter","barracks":"smoker","stables":"water_cauldron",
            "gate":"barrel","stars":"cartography_table","townhall":"lectern","inn":"smoker",
            "keep":"chiseled_bookshelf","tower":"stonecutter","mayor":"bookshelf","cottage":"loom"}[key]
    for x in (4,18,32):
        for a in (x,x+8):
            f(a,1,42,a,5,42,lot.log)
            f(a,1,46,a,5,46,lot.log)
        f(x+1,1,46,x+7,4,46,lot.plan["plaster"])
        f(x+2,2,46,x+6,3,46,"light_blue_stained_glass")
        f(x,5,42,x+8,5,42,lot.log,axis="x")
        for z in range(41,48):
            f(x-1,8-abs(z-44),z,x+9,8-abs(z-44),z,lot.roof,facing="south" if z<44 else "north")
        f(x,5,46,x+8,5,46,lot.log,axis="x")
        p(x+4,4,42,"lantern",hanging="true")
        for a in (x+2,x+6):
            p(a,1,45,supply,**({"level":3} if supply=="water_cauldron" else {}))
        p(x+4,1,45,"crafting_table" if x==4 else "barrel")
    return package(lot.blocks,d,[],width=47,depth=48)


def compile_lots(out, decisions):
    out.mkdir(parents=True,exist_ok=True)
    designs={}
    for i,(kind,rows) in enumerate(batches(),1):
        if kind == "networks":
            break
        choices = decisions[i-1]["designs"]
        for row in rows:
            key=row["id"]
            d=choices[key]
            if kind=="workshops":
                data=workshop(row,d)
            else:
                data=estate(key,d)
            (out/(key+".nbt")).write_bytes(data)
            designs[key]=dict(d,grade=int(kind=="workshops"))
    return designs



# Two bands around the old keep. Positions are relative to its foundation,
# measured in 56-block parcels. Keep the four gate approaches free.
DISTRICTS={
    "craft":"dungeon_cache dungeon_supply fitters_shop contraption_bench dispatch_post freight_yard mixer_shed press_shed pressing_house".split(),
    "farm":"cottage gardener_yard farm stables inn mill washhouse lumber_mill sand_mill".split(),
    "works":"ore_crusher ore_mill wash_crusher wash_mill dressing_works quarry_station refinery_crew blast_house crushing_house".split(),
    "civic":"assay_archive watch_store power_gallery townhall mayor stars barracks gate tower keep".split(),
}


def district_sites(order):
    plots={}
    for side,group in order.items():
        along=[(x,z) for z in (3,4) for x in (-2,-1,1,2)]
        along.extend([(-3,3),(3,4)])
        for key,(x,z) in zip(DISTRICTS[group],along):
            for _ in range(["south","west","north","east"].index(side)):
                x,z=-z,x
            if [x,z] in plots.values():
                raise ValueError("Parcel collision")
            plots[key]=[x,z]
    return plots


def green(style,edge):
    lot=Lot("green",PALETTES[style])
    p,f=lot.put,lot.fill
    for x in (8,36):
        for z in (8,36):
            lot.park(x,z)
            if edge=="orchard":
                for dx in (-5,5):
                    lot.park(x+dx,z)
            elif edge=="quay":
                f(x-5,0,z-6,x+5,0,z-4,lot.wood)
                for dx in (-4,4):
                    p(x+dx,1,z-5,"barrel")
                    p(x+dx,2,z-5,"lantern")
            else:
                for dx in (-4,4):
                    f(x+dx,1,z-4,x+dx,1,z+4,"oak_leaves",persistent="true")
                for i in range(-3,4):
                    p(x+i,1,z-3,"poppy" if i%2 else "azure_bluet")
    for x in (17,27):
        for z in (17,27):
            f(x,1,z,x,4,z,lot.log)
            p(x,5,z,"lantern")
            f(x-1,1,z+1,x+1,1,z+1,lot.trim,facing="north")
    return structure(lot.blocks,45,45)


def build(decisions, output, book, layouts):
    choices=compile_lots(output, decisions)
    if len(choices)!=37:
        raise ValueError("Incomplete lots")
    regions=decisions[-1]["designs"]
    if len({d["resident"] for d in choices.values()}) != len(choices):
        raise ValueError("Expected a different resident for each plot")
    for key,plan in regions.items():
        if {t["role"] for t in plan["towers"].values()} != set(towns.ROLES):
            raise ValueError(f"{key}: each tower must provide a different service")
        if set(plan["districts"].values())!=set(DISTRICTS):
            raise ValueError("Missing district")
        plan["plots"]=district_sites(plan["districts"])
        if set(plan["plots"])!=set(choices):
            raise ValueError("Incomplete network")
        (output/(key+"_green.nbt")).write_bytes(green(key,plan["edge"]))
        palette=dict(PALETTES[key],forecourt="market")
        parts=towns.catalog(key,palette,plan)
        def local(kind,level,base,design):
            if kind=="barracks":
                return towns.house(kind,level,style(choices[kind]),design)
            return civic(kind,choices[kind],level)
        blocks,layout=towns.town(key,4,palette,plan,parts,builder=local)
        # The assembled court has no open sockets. Bake the jigsaw final state
        # for direct template placement as well as the in-game district tour.
        for pos,(state,tag) in blocks.items():
            if tag and tag.get("id")=="minecraft:jigsaw":
                blocks[pos]=material("stone_bricks",()),None
        # Bind the four crew biographies to the tested mill approaches. Keep
        # the authors' proposed larger race coordinates as design notes only.
        if "crew" in plan:
            workers=[plan["crew"][str(i)] for i in range(4)]
            if len({w["name"] for w in workers})!=4 or any(len(w["name"].split())!=2 for w in workers):
                raise ValueError("Expected four distinct two-word mill crew names")
            plan["crew"]=[" ".join(w[k] for k in ("name","daily","handoff")) for w in workers]
        else:
            # The first published run embedded the cast in its growth brief.
            lines=plan["growth"].splitlines()
            if len(lines)<6:
                raise ValueError("Missing mill crew")
            plan["districtStory"]=lines[1]
            plan["crew"]=lines[-4:]
        people=[]
        for line,(x,z) in zip(plan["crew"],[(38,30),(38,37),(19,75),(45,75)]):
            if (x,1,z) in blocks or (x,2,z) in blocks:
                raise ValueError(f"Blocked mill crew position {x},{z}")
            people.append(person(" ".join(line.split()[:2]),(x,1,z)))
        template=n.File(dict(DataVersion=n.Int(3955),entities=n.List[n.Compound](people)))
        data=encode(template,blocks,(195,max(y for x,y,z in blocks)+1,195))
        (output/(key+".nbt")).write_bytes(data)
        write_json(layouts/(key+"_layout.json"),layout)
        print(key,plan["name"],len(blocks),flush=True)
    write_json(book,dict(plots=choices,regions=regions))


if __name__=="__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--lots-only",action="store_true")
    args = parser.parse_args()
    decisions = run(DOC)
    if args.lots_only:
        print(len(compile_lots(OUTPUT, decisions)))
    else:
        build(decisions, OUTPUT, BOOK, DOC)
