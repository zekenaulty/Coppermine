"""Generate the paired stones and rolls of Copperline's single-block Quarry Refinery."""
from processing_machines import box, frame, json_file
from project_table import Pixels


def draw(active):
    suffix = "_active" if active else ""
    badge = Pixels(16, 16, "30433e")
    frame(badge, (0, 0, 15, 15), "c49c6c", "53493b")
    for y in (3, 6):
        badge.box(3, y, 12, y, "e0c58c")
        badge.box(4, y + 1, 11, y + 1, "8e977e")
    for x in (5, 10):
        badge.box(x-2, 10, x+1, 12, "b78b59")
        badge.box(x-1, 9, x, 13, "cdb482")
        badge.dot(x, 11, "465a50")
    badge.dot(13, 2, "bcf4a1" if active else "728671")
    badge.save("block/refinery_badge" + suffix + ".png")
    tex = {k: "mycraft:block/"+v for k, v in dict(shell="quarry_iron", band="quarry_band",
            grate="quarry_grate", socket="crusher_drive_socket", stone="quarry_millstone"+suffix,
            plate="refinery_badge"+suffix, left="crusher_flutes_west"+suffix,
            right="crusher_flutes_east"+suffix, boss="crusher_drum_end").items()}
    tex["particle"] = "#shell"
    parts = []
    def add(name, a, b, t, **faces):
        p = box(name, a, b, t, **faces)
        for face in faces:
            p["faces"][face]["uv"] = [0,0,16,16]
        parts.append(p)

    add("discharge collar", [3.5,0,3.5], [12.5,1.6,12.5], "band", down="grate")
    add("discharge shoulder", [1,1.6,1], [15,3.15,15], "shell")
    for x in (.3,14.5):
        for z in (.45,14.4):
            add("corner stay", [x,2,z], [x+1.2,15.8,z+1.15], "band")
    add("rear gear case", [1.4,3.15,11.8], [14.6,13.2,14.6],"shell")
    for x,t in ((4.9,"left"),(11.1,"right")):
        add("fluted rolling drum", [x-2.75,3.2,2], [x+2.75,6.6,12],t,north="boss",up=t)
        add("roll crown", [x-2.05,6.6,2.4], [x+2.05,7.35,12],t)
        add("roll journal", [x-.85,4.05,1.45], [x+.85,5.8,2],"band",north="boss")
    for y in (8,11.1):
        # Stepped octagonal disks with a narrow visible separation between the stones.
        add("millstone front and back flats",[3.3,y,1.5],[12.7,y+2,14.5],"stone",north="stone")
        for x in (1.65,12.7):
            add("millstone cheeks",[x,y,3.4],[x+1.65,y+2,12.6],"stone")
        add("stone bed",[1.55,y-.5,2.6],[14.45,y,13.4],"shell")
    for x in (0,14.6):
        add("input bearing",[x,5.4,5.4],[x+1.4,10.6,10.6],"band",west="socket",east="socket")
    for a,b in (([.3,13.65,.5],[15.7,15.8,2]),([.3,13.65,14],[15.7,15.8,15.5]),
                ([.3,13.65,2],[2,15.8,14]),([14,13.65,2],[15.7,15.8,14])):
        add("open feed rim",a,b,"band")
    add("feed grate",[2,13.22,2],[14,13.52,14],"shell",up="grate")
    add("maker plate",[6.35,1.15,.25],[9.65,4.3,1.05],"band",north="plate")
    name="quarry_refinery"+suffix
    json_file("models/block/"+name+".json",dict(parent="minecraft:block/block",textures=tex,elements=parts))
    return "mycraft:block/"+name


def main():
    from refinery_meshes import generate_models
    generate_models({active:draw(active) for active in (False,True)})
    json_file("models/item/quarry_refinery.json",{"parent":"mycraft:block/quarry_refinery"})

if __name__=="__main__":main()
