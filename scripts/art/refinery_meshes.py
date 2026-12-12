"""Draw the two quarry screen trays, their inventory parts and the recovered minerals."""
from project_table import Pixels
from processing_machines import box, json_file

def screen(kind):
    copper=kind in ("copper","brass")
    rim,light,shadow=("a9613d","f0b97d","593b31") if copper else ("997348","dec18b","514433")
    line,shine=("b4744e","dba477") if copper else ("ad9e75","e0d0a1")
    if kind=="brass":
        rim,light,shadow="9c7937","f0d98c","59492e"
        line,shine="b8a550","f5df98"
    if kind=="iron":
        # A square-woven iron screen: greys on a rust-dark frame.
        copper=True
        rim,light,shadow="7b7f80","d5d8d6","3f4244"
        line,shine="a4a8a6","e2e5e1"
    def weave(world):
        p=Pixels(16,16,"343c38" if world else "00000000")
        for y in range(3,13):
            for x in range(3,13):
                if copper:
                    if (x%3==0 or y%3==0) if kind=="copper" else (x%2==0 and y%2==0 or (x+y)%4==1) if kind=="iron" else ((x+y)%4==0 or (x-y)%4==0):
                        p.dot(x,y,shine if (x+y)%4==0 else line)
                    if (x,y) in ((4,5),(10,8),(7,11)):p.dot(x,y,"60998c")
                elif (x+y)%6==0 or (x-y)%6==0:
                    p.dot(x,y,line if (x%3) else shine)
        for x in range(1,15):
            p.dot(x,1,light);p.dot(x,2,rim);p.dot(x,13,rim);p.dot(x,14,shadow)
        p.box(1,2,2,13,rim);p.box(13,2,14,13,shadow)
        for x,y in ((2,2),(13,2),(2,13),(13,13)):
            p.dot(x,y,"c4a16b" if not copper else "becbc1")
        return p
    weave(False).save("item/"+kind+"_mesh.png")
    weave(True).save("block/refinery_"+kind+"_weave.png")
    tex={"weave":"mycraft:block/refinery_"+kind+"_weave","rim":"mycraft:block/quarry_band","particle":"#weave"}
    tray=box("removable sorting tray",[2.05,14.05,2.05],[13.95,14.68,13.95],"rim",up="weave")
    tray["faces"]["up"]["uv"]=[0,0,16,16]
    window=box("sample of fitted weave",[2.5,5.6,0.35],[13.5,8.1,1.2],"rim",north="weave")
    window["faces"]["north"]["uv"]=[0,0,16,16]
    grip=box("drawer pull",[6.45,7.85,.1],[9.55,8.55,.7],"rim")
    json_file("models/block/refinery_"+kind+"_screen.json",dict(parent="minecraft:block/block",textures=tex,elements=[tray,window,grip]))

def mineral_icons():
    p=Pixels(16,16)
    for x,y,w,h in ((2,8,5,5),(6,3,4,7),(10,6,4,5),(7,11,4,3)):
        p.box(x,y+1,x+w-1,y+h-1,"716369");p.box(x+1,y,x+w-2,y+h-2,"d0bab1")
        p.box(x+1,y+1,x+1,y+h-2,"fff5df");p.dot(x+w-2,y+1,"ebd6cd")
    p.save("item/quartz_chips.png")
    g=Pixels(16,16)
    for x,y in ((2,10),(4,7),(8,9),(10,5),(6,4),(12,10),(6,12),(9,12),(2,13)):
        g.box(x,y,x+2,y+1,"704633");g.box(x,y,x+1,y,"dd9748");g.dot(x+1,y-1,"ffe49b")
    g.save("item/luminous_grit.png")
    lapis=Pixels(16,16)
    for x,y in ((2,9),(5,6),(7,10),(9,5),(10,9),(5,12),(11,12)):
        lapis.box(x,y,x+2,y+2,"243356");lapis.box(x,y,x+1,y+1,"3b5993");lapis.dot(x,y,"86a8c2")
    lapis.dot(11,6,"dac171");lapis.save("item/lapis_concentrate.png")
    for fired in (False,True):
        q=Pixels(16,16)
        q.box(3,6,12,11,"393537");q.box(5,4,10,13,"353438");q.box(4,5,11,12,"50484a")
        for y in range(6,12):
            for x in range(5,11):
                if (x+2*y)%5==0:q.dot(x,y,"ac8265" if fired else "6b6764")
        q.box(5,4,9,4,"b0a194" if fired else "87827a");q.box(4,5,4,8,"908486" if fired else "696462")
        q.save("item/"+("fired_carbon_pellet" if fired else "carbon_pellet")+".png")

def generate_models(base):
    mineral_icons()
    for mesh in ("fiber","copper","brass","iron"):screen(mesh)
    turns=dict(north=0,east=90,south=180,west=270)
    parts=[]
    for facing,y in turns.items():
        def apply(model):return {"model":model,**({"y":y} if y else {})}
        for active,model in base.items():
            parts.append({"when":{"facing":facing,"active":str(active).lower()},"apply":apply(model)})
        for mesh in ("fiber","copper","brass","iron"):
            parts.append({"when":{"facing":facing,"mesh":mesh},"apply":apply("mycraft:block/refinery_"+mesh+"_screen")})
    json_file("blockstates/quarry_refinery.json",{"multipart":parts})
