"""Draw one recognisable quarry screen with material fittings for every mesh tier."""
from project_table import Pixels
from processing_machines import box, json_file


# Geometry never varies with the material. The fittings, not a different weave or
# silhouette, identify each tier at inventory size and on the fitted quarry tray.
MESHES = ("fiber", "copper", "brass", "iron", "gold", "diamond", "netherite")
FITTINGS = {
    # dark edge, material, light edge, rivet
    "fiber":   ("695239", "b29665", "dfc69a", "eee0ba"),
    "copper":  ("70402f", "c47748", "f0b37b", "ffe0b6"),
    "brass":   ("645d35", "a49b54", "d4cc88", "f3e9af"),
    "iron":    ("4e5a60", "95a4ab", "d6e0e0", "f5f7eb"),
    "gold":    ("916022", "e2aa2f", "ffdb63", "fff1b2"),
    "diamond": ("246b70", "48b8b4", "98e9dc", "e3fff3"),
    # Netherite reads as the darkest fitting, a warm purple-black with a pale rivet (#430).
    "netherite": ("231d1f", "4d4246", "8a7c7f", "d2c1b6"),
}


def screen(kind):
    shadow, metal, light, rivet = FITTINGS[kind]

    def weave(world):
        p = Pixels(16, 16, "27342f" if world else "00000000")
        # Open, evenly spaced holes read as a screen rather than a solid plate.
        # Alternating bright crossings suggest interwoven strands. The neutral
        # lattice is shared, leaving the material accents clear and consistent.
        for x in (4, 7, 10):
            p.box(x, 3, x, 11, "82988d")
        for y in (4, 7, 10):
            p.box(3, y, 12, y, "b7c3ae")
            for x in (4, 7, 10):
                p.dot(x, y, "e0e5cd" if ((x+y)//3)%2 else "93a593")

        # A slim timber rim and a darker front lip give the reusable tray depth.
        p.box(2, 1, 13, 1, "4d3c30")
        p.box(1, 2, 1, 12, "4d3c30")
        p.box(14, 2, 14, 13, "332c28")
        p.box(2, 14, 13, 14, "332c28")
        p.box(2, 2, 13, 2, "bb8b58")
        p.box(2, 3, 2, 11, "a47a4d")
        p.box(13, 3, 13, 11, "725339")
        p.box(2, 12, 13, 12, "a2794d")
        p.box(2, 13, 13, 13, "735037")
        p.box(5, 2, 10, 2, "d3a66c")
        p.box(5, 12, 10, 12, "be925a")

        # Four matching L-shaped corner fittings carry the tier colour. Keep
        # their pixel positions identical, including the fibre lashings.
        for x, y, dx, dy in ((2, 2, 1, 1), (13, 2, -1, 1),
                             (2, 12, 1, -1), (13, 12, -1, -1)):
            for step in (0, 1, 2):
                p.dot(x + dx*step, y, light if y == 2 else metal)
                p.dot(x, y + dy*step, metal if x == 2 else shadow)
            p.dot(x, y, rivet)
        # The coloured lower return remains visible against pale GUI slots.
        p.box(2, 13, 4, 13, shadow)
        p.box(11, 13, 13, 13, shadow)
        return p

    weave(False).save("item/"+kind+"_mesh.png")
    weave(True).save("block/refinery_"+kind+"_weave.png")
    json_file("models/item/"+kind+"_mesh.json", {
        "parent": "minecraft:item/generated",
        "textures": {"layer0": "coppermine:item/"+kind+"_mesh"},
    })
    tex={"weave":"coppermine:block/refinery_"+kind+"_weave","rim":"coppermine:block/quarry_band","particle":"#weave"}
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

def netherite_fleck():
    """Dark scrap chips with warm edges: a find from Netherite gravel; nine craft one Ancient Debris (#430)."""
    p=Pixels(16,16)
    for x,y,w,h in ((2,9,4,3),(6,5,4,4),(10,8,4,3),(5,11,3,3),(10,3,3,3)):
        p.box(x,y,x+w-1,y+h-1,"2a1f1d");p.box(x,y,x+w-2,y+h-2,"5e463e")
        p.box(x,y,x+w-2,y,"8d6f62");p.dot(x,y,"c8ad9c")
    p.dot(8,7,"e8d5c4")
    p.save("item/netherite_fleck.png")
    json_file("models/item/netherite_fleck.json",{"parent":"minecraft:item/generated","textures":{"layer0":"coppermine:item/netherite_fleck"}})

def generate_models(base):
    mineral_icons()
    netherite_fleck()
    for mesh in MESHES:screen(mesh)
    turns=dict(north=0,east=90,south=180,west=270)
    parts=[]
    for facing,y in turns.items():
        def apply(model):return {"model":model,**({"y":y} if y else {})}
        for active,model in base.items():
            parts.append({"when":{"facing":facing,"active":str(active).lower()},"apply":apply(model)})
        for mesh in MESHES:
            parts.append({"when":{"facing":facing,"mesh":mesh},"apply":apply("coppermine:block/refinery_"+mesh+"_screen")})
    json_file("blockstates/quarry_refinery.json",{"multipart":parts})


if __name__ == "__main__":
    generate_models({False: "coppermine:block/quarry_refinery", True: "coppermine:block/quarry_refinery_active"})
