"""Draw the Copperline washing chamber and thermal exchanger from original 16 px plates."""
import json
from pathlib import Path
from project_table import Pixels

A = Path(__file__).resolve().parents[2] / "coppermine/src/main/resources/assets/coppermine"
WASH, HEAT = "hydraulic_washing_chamber", "thermal_exchanger"
COPPER, LIGHT, DARK = "a66d48", "dfa770", "674a3c"
RIM, GLINT, IRON = "475956", "a3b1a0", "313e3e"


def json_file(path, value):
    p = A / path
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(json.dumps(value, indent=2) + "\n", encoding="utf8")


def frame(p, bounds, hi, lo):
    x, y, r, b = bounds
    p.box(x, y, r, y, hi); p.box(x, y, x, b, hi)
    p.box(x, b, r, b, lo); p.box(r, y, r, b, lo)


def plate(wet):
    p = Pixels(16, 16, "65726b" if wet else "62605a")
    marks = ((2,3,3),(7,2,8),(3,6,3),(13,5,14),(8,11,10),(2,13,4),(12,14,13),(9,4,9),(5,8,5))
    for i,(x,y,r) in enumerate(marks):
        p.box(x,y,r,y,("73847a" if wet else "78746a") if i%2==0 else ("53665f" if wet else "514e49"))
    p.box(0,0,15,1,"829083" if wet else "8a8374"); p.box(0,14,15,15,IRON)
    frame(p,(0,0,15,15),RIM,IRON)
    for x in (1,14):
        for y in (1,13):
            p.dot(x,y,GLINT);p.dot(x,y+1,"404b47")
    return p


def head(p, wet):
    # A short, copper-rimmed circular pipe mouth. Octagonal pixels leave shell visible.
    x,y=7,8
    p.box(x-3,y-1,x+3,y+1,IRON);p.box(x-2,y-2,x+2,y+2,IRON)
    p.box(x-2,y-1,x+2,y+1,COPPER);p.box(x-1,y-2,x+1,y+2,COPPER)
    p.box(x-1,y-1,x+1,y+1,"203b42" if wet else "482f30")
    p.dot(x-1,y+1,"386f7b" if wet else "944b34");p.dot(x,y+1,"69aec0" if wet else "c06c43")
    p.box(x-1,y-2,x+1,y-2,LIGHT);p.dot(x-2,y-1,"efc792");p.dot(x+2,y+1,DARK)


def front(wet, active, phase=0):
    p=plate(wet);b=p.box
    if wet:
        # The shaft-driven paddles are visible through one broad, copper-edged inspection glass.
        b(1,2,14,9,DARK);frame(p,(1,2,14,9),LIGHT,"714e3c")
        b(2,3,13,8,"244047");b(3,4,12,7,"32565a")
        if active:
            b(2,6,13,7,"33868a");b(2,7,13,8,"296f75")
            for x,y in ((2,6),(3,6),(5,7),(8,6),(9,6),(12,7),(13,7)):p.dot(x,y,"98d5c6")
            for x,y in ((5,4),(10,5),(12,4)):p.dot(x,y,"6fafa8")
        else:
            b(2,7,13,8,"345b60")
        # Offset blades show up in both the idle and operating views.
        b(5,4,5,6,"9d9b77");b(6,6,7,6,"bbad83");p.dot(7,5,"516963")
        b(9,5,9,7,"9d9b77");p.dot(10,7,"c5b78d");p.dot(9,4,"d9c997")
        if active:
            # Repaint the two halves of the inspection glass each frame. Three
            # curved vanes visibly sweep around a fixed hub behind the glazing.
            rim=((0,-2),(1,-2),(2,-1),(2,0),(2,1),(1,2),(0,2),(-1,2),(-2,1),(-2,0),(-2,-1),(-1,-2))
            for cx,offset in ((4,0),(11,2)):
                b(cx-2,3,cx+2,7,"2a575b")
                b(cx-2,7,cx+2,7,"397d80")
                for i in (0,4,8):
                    dx,dy=rim[(phase+i+offset)%12]
                    px,py=rim[(phase+i+offset+1)%12]
                    p.dot(cx+dx,5+dy,"c2b58b" if i==0 else "829f90")
                    p.dot(cx+round(px/2),5+round(py/2),"a8b4a0")
                p.dot(cx,5,"e6c892")
            p.dot(2+phase%4,8,"8fd5bf");p.dot(10+phase%3,8,"63b4b0")
        b(2,3,3,3,"a3c6ba");p.dot(2,4,"699e99");p.dot(13,3,"7ba49b")
        p.dot(13,8,"76a7a6")
    else:
        # Three louver slots let the hot manifold show through from the front.
        b(1,2,14,9,"453e39");frame(p,(1,2,14,9),"bc9070","564439")
        for y in (3,5,7):
            b(2,y,13,y,"4f4c47" if not active else "b4542c")
            b(3,y,6,y,"696158" if not active else "ffc16a")
            b(7,y,10,y,"504742" if not active else "ef8b42")
            b(2,y+1,13,y+1,"363c3b");p.dot(2,y+1,"8e7661")
            if active:
                # The louver stays stationary as the impeller passes behind it.
                for x in range(3,13):
                    band=(x-phase-(y//2))%8
                    p.dot(x,y,("995033","b65b32","dc7138","f7a34c",
                               "ffce75","ffb85b","81482f","664839")[band])
        b(11,3,11,8,"4a4642");b(12,3,12,8,"8d715b")
    head(p,wet)
    # The inlet centre is the fluid pipe's actual connection point. A low sediment
    # tray or heat manifold reads separately below it when there is no attached pipe.
    if wet:
        b(2,11,13,13,"304a47");frame(p,(2,11,13,13),"96a491","33423f")
        for x in (4,7,10):b(x,12,x+1,12,"62adad" if active else "536e6c")
    else:
        b(2,11,13,13,DARK);frame(p,(2,11,13,13),"9e7c5a","4d4940")
        # Three solid amber bars mean that heat is being delivered. This is a
        # binary telltale, not a thermometer with invented temperature data.
        for x in (3,6,9):b(x,12,x+1,12,"ffc27c" if active else "645c54")
        p.dot(12,12,"f6e0a2" if active else "79786b")
    return p


def side(wet,active):
    p=plate(wet);b=p.box
    b(0,2,15,2,"6d8981" if wet else "a47151")
    b(1,11,14,12,"304546" if wet else "403b37"); b(2,11,13,11,"466b68" if wet else "7c5945")
    for x in (2,5,8,11):b(x,12,x+1,12,"73ae9f" if wet and active else "d68a50" if active else "67776d" if wet else "686058")
    # A real shaft is modeled in front of this bearing face.
    b(3,5,12,10,"414b47");b(4,4,11,11,COPPER);b(3,5,12,10,COPPER)
    b(5,5,10,10,IRON); b(5,4,10,4,LIGHT);p.dot(4,5,LIGHT)
    return p


def top(wet):
    p=plate(wet);b=p.box
    if wet:
        b(2,2,13,13,DARK);frame(p,(2,2,13,13),LIGHT,"6d5140")
        b(3,3,12,12,"314c4c");b(4,4,11,11,"243a3c")
        for y in (5,8,11): b(4,y,11,y,"556e67")
    else:
        b(1,1,14,14,"403e3b");frame(p,(1,1,14,14),"c09369",DARK)
        for x in (3,6,9,12):b(x,3,x,12,"a96942");b(x,3,x,9,LIGHT)
        b(2,4,13,4,"8e6148");b(2,10,13,10,"80573e")
    return p


def box(name, lo, hi, texture, **faces):
    return {"name":name,"from":lo,"to":hi,"faces":{
        d:{"texture":"#"+faces.get(d,texture)} for d in ("north","south","east","west","up","down")}}


def machine(id,wet):
    for active in (False,True):
        suffix="_active" if active else ""
        frontname="block/"+id+"_front"+suffix+".png"
        if active:
            count=12 if wet else 8
            strip=Pixels(16,16*count)
            strip.rows=[bytearray(row) for f in range(count) for row in front(wet,True,f).rows]
            strip.save(frontname)
            json_file("textures/"+frontname+".mcmeta",{"animation":{"frametime":2 if wet else 3,"interpolate":False}})
        else:
            front(wet,False).save(frontname)
        side(wet,active).save("block/"+id+"_side"+suffix+".png")
    top(wet).save("block/"+id+"_top.png")
    textures={"front":"coppermine:block/"+id+"_front","side":"coppermine:block/"+id+"_side",
              "top":"coppermine:block/"+id+"_top","shell":"coppermine:block/"+id+"_shell",
              "band":"coppermine:block/processing_band","bearing":"create:block/axis","cap":"create:block/axis_top","particle":"#shell"}
    plate(wet).save("block/"+id+"_shell.png")
    # Keep the front plate slightly behind the protective corner feet. Broad UV faces read at a distance.
    bodies=[box("cast body",[.6,.6,.7],[15.4,15.2,15.3],"shell",north="front",east="side",west="side",up="top",down="top" if wet else "shell"),
            box("bottom mounting rail",[0,0,0],[16,1.25,16],"band",down="top" if wet else "shell"),
            box("upper flange",[0,14.75,0],[16,16,16],"band",up="top")]
    for x in (.15,15.0):
        for z in (.18,15.0): bodies.append(box("corner guard",[x,1.25,z],[x+.82,14.75,z+.82],"band"))
    # Shaft endpoints align with a real Create shaft. The two collars are visibly distinct from the fluid inlet.
    for a,b in ((0,.7),(15.3,16)):
        bodies.append(box("shaft shoulder",[a,5.5,5.5],[b,10.5,10.5],"bearing",east="cap",west="cap"))
    # A lip around the fill coupling leaves the sapphire/amber bore on the main plate visible.
    for x0,x1,y0,y1 in ((5,5.75,6.5,9.5),(10.25,11,6.5,9.5),(5.75,10.25,5.75,6.5),(5.75,10.25,9.5,10.25)):
        bodies.append(box("fluid socket lip",[x0,y0,.05],[x1,y1,.71],"band"))
    model={"parent":"minecraft:block/block","textures":textures,"elements":bodies}
    json_file("models/block/"+id+".json",model)
    json_file("models/block/"+id+"_active.json",{"parent":"coppermine:block/"+id,"textures":{
        k:"coppermine:block/"+id+"_"+k+"_active" for k in ("front","side")}})
    json_file("models/item/"+id+".json",{"parent":"coppermine:block/"+id})
    options={}
    for active in (False,True):
        for direction,y in (("north",0),("east",90),("south",180),("west",270)):
            options[f"active={str(active).lower()},facing={direction}"]={"model":"coppermine:block/"+id+("_active" if active else ""),**({"y":y} if y else {})}
    json_file("blockstates/"+id+".json",{"variants":options})


if __name__=="__main__":
    band=Pixels(16,16,"996749")
    for y in (0,5,10,15):band.box(0,y,15,y,"b78960")
    for x,y in ((2,1),(13,1),(2,13),(13,13),(7,6)):
        band.dot(x,y,"d4a274");band.dot(x,y+1,"704e3c")
    band.save("block/processing_band.png")
    machine(WASH,True);machine(HEAT,False)
