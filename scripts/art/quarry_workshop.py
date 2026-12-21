"""Original 16-pixel field crucible and quarry machine art. Run with stock Python."""
from project_table import Pixels
from processing_machines import box, frame, json_file, plate
from math import sin,cos,pi

def write_tex(name,p):p.save("block/"+name+".png");return "coppermine:block/"+name

def levels(name,frames,timing):
    f=Pixels(16,len(frames)*16);f.rows=[row for p in frames for row in p.rows]
    write_tex(name,f);json_file("textures/block/"+name+".png.mcmeta",{"animation":{"frametime":timing}})

def crusher_bearings(parts, textures, roll_centres, height):
    """Carry the roll journals out to the front gears, leaving the nip open to view."""
    textures["ironwork"] = "minecraft:block/polished_tuff"
    textures["journal"] = "coppermine:block/clockwork_bearing"
    drive = roll_centres[0]
    parts.append(box("drive pedestal", [drive-1.15,4.25,1.65], [drive+1.15,height,2.95], "ironwork"))
    for x,y in [(x,height) for x in roll_centres] + [(drive,height-5.5)]:
        housing = box("journal housing", [x-1.42,y-1.42,1.22], [x+1.42,y+1.42,2.95],
                      "ironwork", north="journal")
        housing["faces"]["north"]["uv"] = [0,0,16,16]
        parts.append(housing)
        parts.append(box("exposed axle end", [x-.45,y-.45,.12], [x+.45,y+.45,1.24], "ironwork"))

def geared_crusher(active):
    """A single casting, with two inward-turning drums and one lateral input shaft."""
    suffix="_active" if active else ""
    model="paired_roll_crusher_integrated"+suffix
    # Longitudinal ribs roll sideways across each drum towards the feed throat.
    # The two active sprites run at opposite phases; their journals stay stationary.
    metal=("454f4e","56645f","65746c","829084","c3c5a4","a1aa96","758577","52605b")
    for name,direction in (("west",1),("east",-1)):
        def ribs(phase):
            img=Pixels(16,16,"64736d")
            for z in range(16):
                for x in range(16):
                    ridge=(x-direction*phase+(z//4)%2)%8
                    color=metal[ridge]
                    if z in (1,14):
                        color=("56635b" if ridge<4 else "b29c79")
                    img.dot(x,z,color)
            return img
        path="crusher_flutes_"+name+suffix
        if active:levels(path,[ribs(i) for i in range(8)],3)
        else:write_tex(path,ribs(0))
    socket=Pixels(16,16,"454d48");frame(socket,(0,0,15,15),"95724e","493f37")
    socket.box(2,2,13,13,"574b40");socket.box(3,3,12,12,"b68b60");socket.box(4,4,11,11,"60574b")
    socket.box(5,5,10,10,"2c3634");socket.box(5,5,10,5,"d1af7b");socket.box(6,6,9,6,"394b45")
    for x,y in ((2,2),(13,2),(2,13),(13,13)):socket.dot(x,y,"dbbe88")
    write_tex("crusher_drive_socket",socket)
    badge=Pixels(16,16,"374944");frame(badge,(0,0,15,15),"b68d63","4d443c")
    # Small paired rotation indicators above the common discharge.
    for flip in (False,True):
        for x,y in ((1,7),(1,6),(2,5),(3,4),(4,4),(5,4),(6,5),(6,6),(6,7),(6,8),(5,7),(7,7)):
            badge.dot(15-x if flip else x,y,"e8bd80")
    badge.box(5,11,10,12,"293b38")
    badge.box(6,11,9,11,"b4d6a6" if active else "687a65");badge.dot(6,11,"e2ebbd" if active else "829184")
    write_tex("crusher_drive_plate"+suffix,badge)
    drum_end=Pixels(16,16,"3e4b48");frame(drum_end,(1,1,14,14),"71827a","3e4b48")
    drum_end.box(3,3,12,12,"728071");drum_end.box(5,5,10,10,"8f7458");drum_end.box(6,6,9,9,"c0a379")
    drum_end.dot(7,7,"e3c599");drum_end.dot(8,8,"645f50");write_tex("crusher_drum_end",drum_end)
    tex={"shell":"coppermine:block/quarry_iron","band":"coppermine:block/quarry_band","socket":"coppermine:block/crusher_drive_socket",
         "grate":"coppermine:block/quarry_grate","plate":"coppermine:block/crusher_drive_plate"+suffix,
         "west":"coppermine:block/crusher_flutes_west"+suffix,"east":"coppermine:block/crusher_flutes_east"+suffix,
         "boss":"coppermine:block/crusher_drum_end","particle":"#shell"}
    bodies=[]
    def add(name,lo,hi,t,**faces):
        part=box(name,lo,hi,t,**faces)
        for face in faces:part["faces"][face]["uv"]=[0,0,16,16]
        bodies.append(part)
    # The shoulders slope in steps to a four-sided outlet. The opening remains exposed below.
    add("outlet inside", [4.3,1.6,4.3],[11.7,3.1,11.7],"shell",down="grate")
    for a,b in (([3,.05,3],[13,1.8,4.3]),([3,.05,11.7],[13,1.8,13]),([3,.05,4.3],[4.3,1.8,11.7]),([11.7,.05,4.3],[13,1.8,11.7])):
        add("discharge flange",a,b,"band")
    add("tapered base",[2,2,2],[14,4.5,14],"shell")
    add("recessed gearbox",[.65,4.5,2.8],[15.35,9.85,15.2],"shell")
    add("rotation arrows",[9,4.85,2.52],[13.2,7.7,2.85],"shell",north="plate")
    crusher_bearings(bodies, tex, (4.55,11.45), 11.85)
    # Input shaft is centred on the east/west block boundary, matching a native Create shaft.
    add("west drive collar",[0,5.5,5.5],[1.15,10.5,10.5],"band",west="socket")
    add("east drive collar",[14.85,5.5,5.5],[16,10.5,10.5],"band",east="socket")
    add("rear bulkhead",[.7,9.5,14.2],[15.3,12.3,15.6],"shell")
    for side,x in (("west",4.55),("east",11.45)):
        # Broad and narrow crowns give two distinct ridged rollers at normal world distance.
        add(side+" roll core",[x-3.0,10.0,1.9],[x+3.0,13.6,14.1],side,up=side,north="boss",south="boss")
        add(side+" roll crown",[x-2.2,13.6,1.9],[x+2.2,14.55,14.1],side,up=side)
        add(side+" journal",[x-1,10.8,1.15],[x+1,12.9,2.05],"band",north="boss")
    # Open top feed. Two copper guides leave the rolls and their central nip visible.
    for x in (.12,14.45):
        add("copper feed guide",[x,9.7,.95],[x+1.43,15.4,15.05],"band")
    json_file("models/block/"+model+".json",{"parent":"minecraft:block/block","textures":tex,"elements":bodies})
    return model

def art():
    shell=Pixels(16,16,"65645c")
    for y in (0,5,10,15):
        shell.box(0,y,15,y,"423f3a")
        for x in ([3,12] if y%2 else [7]):
            shell.box(x,y,x,min(y+4,15),"43403c")
            if x<15 and y<15:shell.box(x+1,y+1,x+1,min(y+3,15),"858075")
        if y<15:shell.box(0,y+1,15,y+1,"8f897b")
    for x,y in [(1,3),(9,7),(5,12),(12,14),(11,3)]:shell.box(x,y,x+1,y,"797567")
    write_tex("crucible_stone",shell)
    sides=[]
    for phase in range(3):
        p=Pixels(16,16);p.rows=[r.copy() for r in shell.rows];b=p.box
        b(3,7,12,14,"46433b");b(4,6,11,6,"a59b87");b(2,8,3,13,"a59b87");b(12,8,13,13,"908979")
        b(4,8,11,13,"292b28");b(4,13,11,13,["554c40","fcad53","ae5e3d"][phase])
        for x,y in ((5,12),(7,11),(9,12),(10,10)):
            p.dot(x,y,["403e36","f7793c","a84f33"][phase])
            if phase==1:p.dot(x,y-1,"f8ac55")
        sides.append(write_tex("crucible_face_"+str(phase),p))
    for phase in range(3):
        floor="minecraft:block/lava_still" if phase==2 else "minecraft:block/tuff" if phase==0 else "minecraft:block/magma"
        tex={"particle":"coppermine:block/crucible_stone","shell":"coppermine:block/crucible_stone","face":sides[phase],"floor":floor}
        bodies=[box("foot",[1,0,1],[15,3,15],"shell"),box("stone body",[.5,2,.5],[15.5,11.5,15.5],"shell",north="face",east="face",south="face",west="face"),
                box("bowl",[2,11,2],[14,12.4 if phase==2 else 11.7,14],"shell",up="floor")]
        for a,b in [([0,11,0],[16,15,2]),([0,11,14],[16,15,16]),([0,11,2],[2,15,14]),([14,11,2],[16,15,14])]:bodies.append(box("rim",a,b,"shell"))
        json_file(f"models/block/stone_crucible_{phase}.json",{"parent":"minecraft:block/block","textures":tex,"elements":bodies})
    json_file("blockstates/stone_crucible.json",{"variants":{f"phase={n}":{"model":f"coppermine:block/stone_crucible_{n}"} for n in range(3)}})
    json_file("models/item/stone_crucible.json",{"parent":"coppermine:block/stone_crucible_0"})
    p=Pixels(16,16);b=p.box
    for i in range(10):
        b(2+i,11-i,4+i,12-i,"503a2a");b(2+i,10-i,3+i,11-i,"ad7950");p.dot(3+i,10-i,"d1a26c")
    for i in range(9):
        b(4+i,4+i,5+i,5+i,"583628");p.dot(4+i,4+i,"bf8050")
    for x,y in ((6,7),(7,7),(8,8),(7,9),(6,8)):p.dot(x,y,"e7bd7b")
    p.save("item/fire_starter.png");json_file("models/item/fire_starter.json",{"parent":"minecraft:item/generated","textures":{"layer0":"coppermine:item/fire_starter"}})
    metal=plate(False);write_tex("quarry_iron",metal)
    band=Pixels(16,16,"76533d")
    band.box(0,0,15,2,"cc9a63");band.box(0,3,15,3,"a87950");band.box(0,12,15,13,"604735");band.box(0,14,15,15,"4c4139")
    for x in (2,12):band.dot(x,6,"ddbd82");band.dot(x,7,"594639")
    write_tex("quarry_band",band)
    grate=Pixels(16,16,"333c39");frame(grate,(0,0,15,15),"ab9169","584c3b")
    for x in (2,5,8,11,14):grate.box(x,1,x,14,"738174")
    write_tex("quarry_grate",grate)
    for active in (False,True):
        suff="_active" if active else ""
        def grind(ph):
            p=Pixels(16,16,"6c7266");p.box(0,0,15,2,"b6ae95");p.box(0,12,15,15,"434c47")
            for x in range(16):
                if ((x+ph)%6)<2:
                    p.box(x,3,x,11,"858a78");p.dot(x,3,"cec8ad");p.dot(x,11,"5e685b")
            return p
        def roll(ph):
            p=Pixels(16,16,"596157")
            for y in range(16):
                d=(y+ph)%8
                for x in range(16):
                    v=(d+x//4)%8;p.dot(x,y,("4d564e","667365","9b9d83","c8b68f","bcae8c","757c69","525c51","414b44")[v])
            return p
        for name,fn,n in [("quarry_millstone",grind,6),("quarry_roll",roll,8)]:
            if active:levels(name+suff,[fn(i) for i in range(n)],4)
            else:write_tex(name,fn(0))
        for right in (False,True):
            p=Pixels(16,16,"394742");frame(p,(0,0,15,15),"b48c65","4b493b")
            # Amber painted arrow on the front of each housing marks required roll rotation.
            for degree in range(-220,14):
                a=degree*pi/180;x=round(7.5+5*cos(a));y=round(7+4.4*sin(a));x=15-x if right else x;p.dot(x,y,"e9bb7d")
            ax=2 if right else 13
            for dx,dy in ((0,0),(-1,-1),(1,-1),(-2,-2),(2,-2)):p.dot(ax+dx,9+dy,"e9bb7d")
            p.box(5,12,10,13,"467a71" if active else "515951");p.dot(6,12,"9fcec1" if active else "73816c")
            write_tex("roller_arrow_"+("right" if right else "left")+suff,p)
    # A small order plate and a separate byproduct flange identify the two faces even when piped.
    dial=Pixels(16,16,"344944");frame(dial,(0,0,15,15),"d0aa73","554c3c")
    for x,stop in ((4,9),(8,5),(12,8)):
        dial.box(x,3,x,12,"92a595");dial.box(x-1,stop,x+1,stop+1,"edc68a")
    write_tex("column_order_plate",dial)
    outlet=Pixels(16,16,"3e4e48");frame(outlet,(0,0,15,15),"c69863","554735")
    outlet.box(3,6,9,9,"e5b87d")
    for dx,dy in ((0,0),(1,1),(2,2),(3,3),(4,4)):
        outlet.box(8+dx,3+dy,8+dx,12-dy,"e5b87d")
    write_tex("column_outlet_plate",outlet)
    def state_model(id,p):json_file("models/block/"+id+".json",{"parent":"minecraft:block/block",**p})
    turns={"north":0,"east":90,"south":180,"west":270}
    for kind in ("milling_column","paired_roll_crusher"):
        variants={}
        for active in (False,True):
            for right in ((False,True) if kind=="paired_roll_crusher" else (False,)):
                suff="_active" if active else ""
                id=kind+("_right" if right else "_left" if kind=="paired_roll_crusher" else "")+suff
                tex={"shell":"coppermine:block/quarry_iron","band":"coppermine:block/quarry_band","grate":"coppermine:block/quarry_grate","stone":"coppermine:block/quarry_millstone"+suff,"roll":"coppermine:block/quarry_roll"+suff,
                     "arrow":"coppermine:block/roller_arrow_"+("right" if right else "left")+suff,"shaft":"create:block/axis","cap":"create:block/axis_top","particle":"#shell"}
                bodies=[]
                if kind=="milling_column":
                    tex.update(order="coppermine:block/column_order_plate",outlet="coppermine:block/column_outlet_plate")
                    control=box("order plate",[5.05,11.85,.17],[10.95,15.65,1.04],"band",north="order")
                    control["faces"]["north"]["uv"]=[0,0,16,16]
                    rear=box("rear byproduct port",[4.5,4.7,15.04],[11.5,9.3,15.92],"shell",south="outlet")
                    rear["faces"]["south"]["uv"]=[0,0,16,16]
                    bodies.extend((control,rear))
                    for y in (2,6,10):
                        bodies.extend([box("stone bed",[1,y,1],[15,y+2.7,15],"stone"),box("iron bed rail",[.8,y-.65,.8],[15.2,y+.1,15.2],"shell")])
                    bodies+=[box("foot",[0,0,0],[16,1.4,16],"shell",down="grate"),box("feed rim",[0,13.3,.4],[16,15.85,16],"band",up="grate")]
                    for x in (.2,14.5):
                        for z in (.2,14.5):bodies.append(box("frame rail",[x,1,z],[x+1.3,14.2,z+1.3],"band"))
                    for lo,hi in ((0,2),(14,16)):bodies.append(box("shaft collar",[lo,5.6,5.6],[hi,10.4,10.4],"shaft",west="cap",east="cap"))
                else:
                    # North front: x=0 is the left head's inner edge; x=16 is the right head's.
                    def head(name,lo,hi,texture,**faces):
                        if right:lo,hi=[16-hi[0],lo[1],lo[2]],[16-lo[0],hi[1],hi[2]]
                        bodies.append(box(name,lo,hi,texture,**faces))
                    head("discharge",[.3,.2,1],[15.7,4.5,15],"shell",down="grate")
                    head("recessed gear case",[1,4,2.8],[15.3,10.8,14.8],"shell")
                    head("roll long flat crown",[1,12,2.2],[8.8,14.8,13.8],"roll")
                    head("stepped roll shoulder",[.35,10.7,2.2],[9.65,13.45,13.8],"roll")
                    head("roll axle",[3.2,10.2,1],[6.8,14,15],"shaft",north="cap",south="cap")
                    head("roll direction marker",[9,4.85,2.52],[13.2,7.7,2.85],"shell",north="arrow")
                    bodies[-1]["faces"]["north"]["uv"]=[0,0,16,16]
                    crusher_bearings(bodies, tex, (11 if right else 5,), 12.1)
                    head("feed lip",[11.8,10.5,.6],[15.8,15.7,15.4],"band")
                    head("outside shaft bearing",[14,5.6,5.6],[16,10.4,10.4],"shaft",east="cap",west="cap")
                state_model(id,{"textures":tex,"elements":bodies})
                for facing,y in turns.items():
                    key=f"facing={facing},active={str(active).lower()}"+(f",right_head={str(right).lower()},integrated=false" if kind=="paired_roll_crusher" else "")
                    variants[key]={"model":"coppermine:block/"+id,**({"y":y} if y else {})}
        if kind=="paired_roll_crusher":
            for active in (False,True):
                model=geared_crusher(active)
                for facing,y in turns.items():
                    # Both right_head values resolve, even for unusual command-placed states.
                    for right in (False,True):
                        key=f"facing={facing},active={str(active).lower()},right_head={str(right).lower()},integrated=true"
                        variants[key]={"model":"coppermine:block/"+model,**({"y":y} if y else {})}
        json_file("blockstates/"+kind+".json",{"variants":variants})
        json_file("models/item/"+kind+".json",{"parent":"coppermine:block/"+kind+("_integrated" if kind=="paired_roll_crusher" else "")})
if __name__=="__main__":art()
