"""Water mill 16px case textures for every tier, plus compressed-tier models derived from the refined originals. Run with plain Python 3."""
import json
from pathlib import Path
from project_table import Pixels

R=Path(__file__).resolve().parents[2]/"coppermine/src/main/resources"
A=R/"assets/coppermine"
def put(rel,data):
    p=R/rel;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(json.dumps(data,indent=2)+"\n",encoding="utf-8")
def cuboid(name,lo,hi,mat):
    return {"name":name,"from":lo,"to":hi,"faces":{d:{"texture":"#"+(mat.get(d,mat["*"]) if isinstance(mat,dict) else mat)}
              for d in ("north","south","east","west","up","down")}}
# Compressed tiers are recolors of the same case. Sealed tiers add a water-blue reservoir band on the lid.
PALETTES={
    "compact_water_mill":dict(steel="7a817e",edge="565a55",brass="83aaa0",gold="bbd5bb",wood="906648",dark="474641",batten="a27b57",sealed=False),
    "heavy_water_mill":dict(steel="7a8d94",edge="4b5c65",brass="bc8657",gold="efb67c",wood="6f5143",dark="39484e",batten="8d6651",sealed=False),
    # Brass case with precision-green fittings.
    "advanced_compact_water_mill":dict(steel="c09a5b",edge="7d6238",brass="5fae7c",gold="aee6b8",wood="8a6a3e",dark="4e4129",batten="d0b070",sealed=True),
    # Blued steel with gold fittings.
    "advanced_heavy_water_mill":dict(steel="5f6f8c",edge="363f55",brass="d6a23c",gold="ffe08a",wood="4f4058",dark="252b3a",batten="8c7aa0",sealed=True),
    # Oxidized copper with bright copper fittings.
    "industrial_compact_water_mill":dict(steel="5fa898",edge="3a6a60",brass="e0874f",gold="ffc69a",wood="3f6b5e",dark="27433d",batten="7cc4b0",sealed=True),
    # Blackened iron with molten-gold fittings.
    "industrial_heavy_water_mill":dict(steel="4a4a50",edge="26262b",brass="f2b33a",gold="fff1a8",wood="3a2f2a",dark="151518",batten="a8762c",sealed=True),
}
def draw(block):
    c=PALETTES[block]
    steel,edge,brass,gold,wood,dark=c["steel"],c["edge"],c["brass"],c["gold"],c["wood"],c["dark"]
    panel=Pixels(16,16,edge)
    panel.box(1,1,14,14,wood)
    for y in (4,9,13):
        panel.box(1,y,14,y,"473d39")
        if y<13:panel.box(3,y+1,10,y+1,c["batten"])
    # Side inspection cover and sight glass depict the four enclosed wheels.
    panel.box(3,4,12,11,"303c3f");panel.box(4,4,11,4,steel)
    for x in (4,6,8,10):panel.box(x,6,x+1,8,brass);panel.dot(x,6,gold);panel.dot(x+1,9,"755e43")
    for x,y in ((1,1),(13,1),(1,13),(13,13)):
        panel.box(x,y,x+1,y+1,edge);panel.dot(x,y,"bcc7bd")
    panel.save("block/"+block+"_plate.png")
    rim=Pixels(16,16,edge)
    for y in range(0,16,4):
        rim.box(0,y,15,y,steel);rim.box(0,y+3,15,y+3,dark)
    for x,y in ((2,1),(13,9),(6,5),(10,14)):rim.dot(x,y,"c1c3b2")
    rim.save("block/"+block+"_rim.png")
    hatch=Pixels(16,16,dark)
    hatch.box(1,1,14,14,steel);hatch.box(2,2,13,13,edge)
    hatch.box(3,3,12,12,"3b4140")
    for x in (4,7,10):
        hatch.box(x,4,x,11,brass);hatch.dot(x,4,gold)
    for x,y in ((2,2),(13,2),(2,13),(13,13)):hatch.dot(x,y,"cac4af")
    if c["sealed"]:
        # The sealed reservoir: a water band across the hatch, with a highlight ripple.
        hatch.box(3,12,12,13,"3f76e4");hatch.box(4,12,6,12,"6fa0ff");hatch.dot(10,13,"2b56b0")
    hatch.save("block/"+block+"_lid.png")

# The two original models were refined by hand after this generator first drew them. Compressed tiers
# reuse those refined models, swapping only their textures and names, so this script never writes them.
BASES={"advanced_compact_water_mill":"compact_water_mill","advanced_heavy_water_mill":"heavy_water_mill",
       "industrial_compact_water_mill":"compact_water_mill","industrial_heavy_water_mill":"heavy_water_mill"}
CARRIED=["coppermine:mill_output_rpm","coppermine:mill_reversed"]
def derive(block,base):
    for rel in ("assets/coppermine/models/block/{}.json","assets/coppermine/models/item/{}.json","assets/coppermine/blockstates/{}.json",
                "data/coppermine/loot_table/blocks/{}.json"):
        text=(R/rel.format(base)).read_text(encoding="utf-8")
        text=text.replace("coppermine:block/"+base,"coppermine:block/"+block).replace("coppermine:"+base+'"',"coppermine:"+block+'"')
        put(rel.format(block),json.loads(text))
def carry_settings(block):
    """A mined mill keeps its gear and, for sealed tiers, its direction."""
    rel="data/coppermine/loot_table/blocks/"+block+".json"
    table=json.loads((R/rel).read_text(encoding="utf-8"))
    for pool in table["pools"]:
        for entry in pool["entries"]:
            for f in entry.get("functions",[]):
                if f.get("function")=="minecraft:copy_components":f["include"]=CARRIED
    put(rel,table)

def main():
    for block in PALETTES:draw(block)
    for block in ("compact_water_mill","heavy_water_mill"):carry_settings(block)
    for block,base in BASES.items():derive(block,base)
    for part,count in (("mill_gear_stage",1),("five_stage_gear_train",5),("six_stage_gear_train",6)):
        im=Pixels(16,16)
        if count==1:
            # A small and a large wheel share an iron shaft.
            im.box(1,11,13,13,"41484a");im.box(2,11,14,11,"91a39d")
            for x,y,r in ((9,6,4),(4,10,2)):
                for j in range(-r,r+1):
                    for i in range(-r,r+1):
                        d=i*i+j*j
                        if d<=r*r or (abs(i)==abs(j) and d<=r*r+3):
                            im.dot(x+i,y+j,"ad794b" if j<=0 else "76513a")
                for i,j in ((0,-r),(-r,0),(r,0),(0,r)):
                    im.dot(x+i,y+j,"e1b078")
                im.dot(x,y,"c1c9ba");im.dot(x,y+1,"4b5352")
        else:
            im.box(0,9,15,11,"465352");im.box(0,9,15,9,"a4b1a4")
            for i in range(count):
                x=(3 if count==5 else 1)+2*i;y=6-(i%2)
                im.box(x,y,x+1,13-(i%2),"5c4838")
                im.box(x,y+1,x,11-(i%2),"bb8d5d")
                im.dot(x,y,"f0ca89");im.dot(x+1,11-(i%2),"866640")
            im.box(2,13,13,14,"465352");im.box(3,13,12,13,"85948d")
        im.save("item/"+part+".png")
        put("assets/coppermine/models/item/"+part+".json",{"parent":"minecraft:item/generated",
            "textures":{"layer0":"coppermine:item/"+part}})
if __name__=="__main__":main()
