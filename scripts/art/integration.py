"""Rebuild the original Copperline kiln, freight terminal and liner artwork with Python 3."""
import json
from pathlib import Path

from field_kit import sprite
from project_table import Pixels


A = Path(__file__).resolve().parents[2] / "coppermine/src/main/resources/assets/coppermine"


def write(path, data):
    path = A / path
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")


def kiln_shell():
    p = Pixels(16, 16, "665e53")
    b = p.box
    # Thin refractory courses, interrupted headers, and individual chipped corners.
    for y in (2, 6, 10, 14):
        b(0, y, 15, y, "463f39")
        b(1, y-1, 14, y-1, "70675a")
    for x,y in ((4,0),(11,0),(2,3),(9,3),(5,7),(13,7),(2,11),(10,11)):
        b(x,y,x,min(y+2,15),"514b43")
        if x < 14: p.dot(x+1,y,"807868")
    for x,y,end in ((1,0,3),(6,3,8),(10,4,12),(8,7,10),(3,9,4),(4,12,7),(11,12,13)):
        b(x,y,end,y,"7a7162")
    # Copper-bound crown and dark fired footing.
    b(0,0,15,0,"ac8360"); b(0,1,15,1,"775741")
    b(0,2,15,2,"4b443c"); b(0,14,15,14,"514c44"); b(0,15,15,15,"393734")
    for x in (1,14):
        p.dot(x,0,"dfb181"); p.dot(x,1,"966a4a")
    return p


def kiln():
    kiln_shell().save("block/integrated_kiln_side.png")
    for lit in (False, True):
        p = kiln_shell()
        b = p.box
        # Flush upper feed drawer and its little bent grip.
        b(3,2,12,5,"393a37"); b(4,2,11,4,"786b55")
        b(5,3,10,3,"4b4238"); b(6,3,9,3,"cf9861")
        b(2,6,13,12,"454641"); b(3,6,12,11,"827561")
        b(4,6,11,6,"a29377"); b(4,7,11,10,"312f2e")
        b(5,7,10,7,"25292a"); b(4,10,11,10,"675444")
        # The glow is confined to the throat; the drawer below stays cool and legible.
        if lit:
            b(4,9,11,9,"bf492b"); b(5,9,10,10,"df7131")
            b(5,8,6,9,"ec8c37"); p.dot(6,9,"ffd274")
            b(8,8,9,10,"f4a23d"); p.dot(9,7,"bf6132"); p.dot(8,9,"ffe38d")
            p.dot(10,9,"e57f32")
        else:
            b(5,9,10,9,"514e46"); b(5,10,10,10,"645b4e")
            p.dot(6,9,"787064"); p.dot(9,9,"665f54")
        for x in (3,12): p.dot(x,7,"ac9674"); p.dot(x,11,"615541")
        b(3,12,12,13,"47443d"); b(4,12,11,12,"6e6555"); b(6,12,9,12,"ad8059")
        p.save("block/integrated_kiln_front" + ("_lit" if lit else "") + ".png")
    p = Pixels(16,16,"5c5c54"); b=p.box
    b(0,0,15,0,"a48a6b"); b(0,15,15,15,"746755")
    b(0,1,0,14,"8d795e"); b(15,1,15,14,"655d51")
    b(2,2,13,13,"454841"); b(3,3,12,12,"816f56")
    b(4,4,11,11,"424541"); b(5,5,10,10,"292e2c")
    for x in (5,8):
        b(x,5,x,10,"64655b"); p.dot(x,5,"8c8c78")
    for x,y in ((2,2),(13,2),(2,13),(13,13)): p.dot(x,y,"cea77a")
    p.save("block/integrated_kiln_top.png")


def station_shell():
    p = Pixels(16,16,"825c3a")
    b=p.box
    for y, shade in ((0,"a07149"),(2,"785437"),(4,"8c6340"),(5,"6d4c34"),(7,"986b44"),
                     (8,"85603d"),(10,"644832"),(12,"966944"),(14,"704f35"),(15,"5b4330")):
        b(0,y,15,y,shade)
    # Green corner irons stiffen the shallow crate. Quiet grain stays horizontal.
    for x,edge in ((0,1),(14,15)):
        b(x,2,edge,14,"486055"); b(x,3,x,13,"5c7160")
        p.dot(x,4,"ca9e70"); p.dot(x,12,"af8660")
    b(3,6,6,6,"a17349"); b(6,9,11,9,"89633e"); b(2,13,5,13,"8d6540")
    return p


def station():
    p=station_shell(); b=p.box
    # Horizontal stamped strap crossing the two green corner irons.
    b(1,6,14,8,"514c3e"); b(1,6,14,6,"c19867"); b(1,7,14,7,"a47c50")
    for x in (2,13): p.dot(x,7,"dabe87")
    p.save("block/freight_station_side.png")
    p=station_shell(); b=p.box
    # Enamel dispatch face with a posted routing slip and a recessed mail slot.
    b(2,4,13,12,"353e36"); b(3,4,12,11,"506d5f"); b(3,4,12,4,"78907c")
    b(4,5,9,8,"987d58"); b(4,5,9,7,"d6c59c"); b(5,6,7,6,"93846c")
    b(10,5,11,7,"33463e"); p.dot(11,6,"dcab69")
    b(4,9,11,10,"283730"); b(4,9,11,9,"34483c"); b(4,11,11,11,"b98d5c")
    p.dot(2,5,"c99969"); p.dot(13,10,"c99969")
    p.save("block/freight_station_front.png")
    p=Pixels(16,16,"536f62"); b=p.box
    b(0,0,15,0,"a07954"); b(0,15,15,15,"76533b"); b(0,1,0,14,"be9364"); b(15,1,15,14,"916f4d")
    b(1,1,14,1,"84917a"); b(1,14,14,14,"395449")
    # A brass circuit connects the mast to the punched route card.
    b(5,2,10,5,"355045"); b(6,3,9,4,"c79b66")
    b(8,5,8,7,"ad895b"); b(5,7,8,7,"ad895b"); b(5,8,5,10,"ad895b")
    b(3,10,12,13,"374d42"); b(4,10,11,12,"c5b18a")
    b(5,11,8,11,"927d5e"); p.dot(10,11,"705d45")
    for x,y in ((1,2),(14,2),(1,13),(14,13)): p.dot(x,y,"e0b880")
    p.save("block/freight_station_top.png")


def cuboid(a,b,side,front=None,top=None,bottom=None,stretch=False):
    faces={}
    for face, axis, edge in [('north',2,0),('south',2,16),('east',0,16),('west',0,0),('up',1,16),('down',1,0)]:
        f={'texture':'#'+({'north':front or side,'up':top or side,'down':bottom or side}.get(face,side))}
        if stretch: f['uv']=[0,0,16,16]
        if (a[axis] if edge == 0 else b[axis]) == edge: f['cullface']=face
        faces[face]=f
    return {'from':a,'to':b,'faces':faces}


def models():
    def cube_model(name, textures, elements):
        write(f"models/block/{name}.json", {
            "parent":"minecraft:block/block", "textures":{"particle":"#side",**textures},"elements":elements})
        write(f"models/item/{name}.json", {"parent":f"coppermine:block/{name}"})
    def materials(basename):
        return {key:f"coppermine:block/{basename}_{key}" for key in ('side','front','top')}

    k='integrated_kiln'
    cube_model(k,materials(k),[
        cuboid([0,0,0],[16,2,16],"side"),
        cuboid([1,2,1],[15,13,15],"side","front"),
        cuboid([2,2,0],[14,10,1],"side","front"),
        cuboid([0,13,0],[16,15,16],"side","front","top"),
        cuboid([2,15,2],[14,16,14],"side",top="top")])
    write(f"models/block/{k}_lit.json",{"parent":f"coppermine:block/{k}",
          "textures":{"front":f"coppermine:block/{k}_front_lit"}})

    s='freight_station'; ts=materials(s)
    ts["copper"]="coppermine:block/project_table_copper"
    cube_model(s,ts,[
        cuboid([1,0,1],[15,2,15],"side"),
        cuboid([1,2,1],[15,10,15],"side","front","top"),
        cuboid([2,3,0],[14,10,1],"side","front"),
        cuboid([0,10,0],[16,11,16],"side","front","top"),
        cuboid([5.5,11,2],[10.5,12,6],"copper",stretch=True),
        cuboid([7.25,12,3.25],[8.75,15,4.75],"copper",stretch=True),
        cuboid([6.5,15,2.5],[9.5,16,5.5],"copper",stretch=True)])
    for block in (k,s):
        variants={}
        for i,d in enumerate(("north","east","south","west")):
            for lit in ((False,True) if block==k else (None,)):
                prop=f"facing={d}"+(",lit="+str(lit).lower() if lit is not None else "")
                variants[prop]={"model":f"coppermine:block/{block}"+("_lit" if lit else ""),**({"y":i*90} if i else {})}
        write(f"blockstates/{block}.json",{"variants":variants})


def liner():
    # Nested copper sleeves: three separate openings and copper folded over a pale lining.
    sprite("kiln_liner","x:503a30 b:7a5140 d:986447 c:b67852 h:d79865 H:eeb983 a:d0bc97 t:a49478 s:686357 k:484c45",[
        "",
        ".........xxx",
        ".......xxHahxx",
        ".....xxHaskkthx",
        "...xxHastttahcx",
        ".xxHaskkaHhdccx",
        ".xHthttaHccbbcx",
        ".xcasHhccbdccbx",
        ".xhdcbddcHhccbx",
        ".xcbdcHhccbdcbx",
        ".xhHhccbddccbxx",
        ".xccbddccbbxx",
        "..xbbbHbbxx",
        "...xxxxxx",
    ])


if __name__=="__main__":
    kiln(); station(); models(); liner()
