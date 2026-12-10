"""Original compact mill workshop models and 16px inlays. Run with plain Python 3."""
import json
from pathlib import Path
from project_table import Pixels

R=Path(__file__).resolve().parents[2]/"demo/src/main/resources"
A=R/"assets/mycraft"
def put(rel,data):
    p=R/rel;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(json.dumps(data,indent=2)+"\n",encoding="utf-8")
def cuboid(name,lo,hi,mat):
    return {"name":name,"from":lo,"to":hi,"faces":{d:{"texture":"#"+(mat.get(d,mat["*"]) if isinstance(mat,dict) else mat)}
              for d in ("north","south","east","west","up","down")}}
def draw(block,heavy):
    steel="7a8d94" if heavy else "7a817e"
    edge="4b5c65" if heavy else "565a55"
    brass="bc8657" if heavy else "83aaa0"
    gold="efb67c" if heavy else "bbd5bb"
    wood="6f5143" if heavy else "906648"
    dark="39484e" if heavy else "474641"
    panel=Pixels(16,16,edge)
    panel.box(1,1,14,14,wood)
    for y in (4,9,13):
        panel.box(1,y,14,y,"473d39")
        if y<13:panel.box(3,y+1,10,y+1,"a27b57" if not heavy else "8d6651")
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
    hatch.save("block/"+block+"_lid.png")
    tex={"particle":"mycraft:block/"+block+"_plate","plate":"mycraft:block/"+block+"_plate",
        "rim":"mycraft:block/"+block+"_rim","lid":"mycraft:block/"+block+"_lid","wood":"minecraft:block/stripped_spruce_log",
        "shaft":"create:block/axis","cap":"create:block/axis_top"}
    els=[cuboid("gear case",[1,4,2],[15,14,14],{"*":"plate","up":"rim","down":"rim"}),
         cuboid("upper frame",[0,13,1],[16,15,15],"rim"),cuboid("service hatch",[3,15,3],[13,16,13],"lid")]
    for x in (1,13):
        els.append(cuboid("runner",[x,1,1],[x+2,4,15],"rim"))
    for z in (2,5,8,11):
        els.append(cuboid("flume paddle",[3,1,z],[13,4,z+2],"wood"))
    for end in (0,14):
        for name,lo,hi in (("lower",[4,4,end],[12,6,end+2]),("upper",[4,10,end],[12,12,end+2]),
                           ("left",[4,6,end],[6,10,end+2]),("right",[10,6,end],[12,10,end+2])):
            els.append(cuboid(name+" bearing",lo,hi,"rim"))
    blockmodel="assets/mycraft/models/block/"+block+".json"
    put(blockmodel,{"parent":"minecraft:block/block","textures":tex,"elements":els})
    put("assets/mycraft/models/item/"+block+".json",{"parent":"mycraft:block/"+block,
        "elements":els+[cuboid("shaft",[6,6,0],[10,10,16],{"*":"shaft","north":"cap","south":"cap"})]})
    put("assets/mycraft/blockstates/"+block+".json",{"variants":{"axis=z":{"model":"mycraft:block/"+block},
        "axis=x":{"model":"mycraft:block/"+block,"y":90}}})
    put("data/mycraft/loot_table/blocks/"+block+".json",{"type":"minecraft:block","pools":[{"rolls":1,
        "conditions":[{"condition":"minecraft:survives_explosion"}],"entries":[{"type":"minecraft:item","name":"mycraft:"+block}]}]})

def main():
    draw("compact_water_mill",False)
    draw("heavy_water_mill",True)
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
        put("assets/mycraft/models/item/"+part+".json",{"parent":"minecraft:item/generated",
            "textures":{"layer0":"mycraft:item/"+part}})
if __name__=="__main__":main()
