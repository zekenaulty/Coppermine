"""Original 16-pixel assay materials. Rebuild with python scripts/art/assay.py."""
from project_table import Pixels


# Each metal has a silhouette as well as a hue: iron plates, rounded copper, zinc rods and gold flakes.
PALETTES = {
    "iron":  ("3e464c","666966","a59c86","a6a6a0","d2cec2","f9f3e0","646d75"),
    "copper":("573b34","78574a","ac8065","c67749","ef9d63","ffca8b","844a3b"),
    "zinc":  ("384345","57655e","879381","749897","aacbc1","d8ebe0","516b70"),
    "gold":  ("534731","746345","a0906b","dea03b","f7ca52","fff5a0","a57232"),
    "tin":   ("41484c","62696a","9b9a8f","9fb0b6","c9d6d9","f0f6f4","5d6b72"),
}
FINES = {
    "iron": [(1,6,0),(6,3,1),(7,8,2),(2,12,3),(12,6,3)],
    "copper":[(2,7,1),(7,3,0),(8,9,1),(1,12,3),(12,6,3)],
    "zinc": [(2,5,2),(7,3,2),(7,9,0),(1,11,3),(12,7,3)],
    "gold": [(1,7,0),(7,4,1),(8,9,2),(2,12,3),(12,5,3)],
    "tin":  [(2,6,1),(6,3,0),(8,8,2),(1,12,3),(12,7,3)],
}
# Rock fragments retain grey/tan gangue and flecks of exposed metal.
RUBBLE = [
    (".ooo","olsss","ohmhs","ohdpo",".odo"),
    ("..oo",".ohlo","ohmmp","odsdo",".odo"),
    ("..ooo",".owmso","ohmdpo","odspo",".ooo"),
    (".o","olo",".p"),
]
CLEAN = {
    "iron": [ (1,7,("...oooo","..owllmo",".owllmmo","ollmmmpo",".ommppo","..oooo")),
              (9,2,("..ooo",".owlmo","olmmpo",".oppo","..oo")), (11,10,(".oo","olmo",".po")) ],
    "copper":[ (1,7,("..oooo",".owllmo","owllmmmo","olmmmpmo",".oppppo","..oooo")),
               (9,2,(".ooo","owlmo","olmmpo",".oppo","..oo")), (10,12,("..o",".olp","..o")) ],
    "zinc": [ (2,6,(".....oo","....owmo","...olmpo","..olmpo",".olmpo","olmppo","oppo",".oo")),
              (9,2,("...oo","..olmo",".olmpo","olppo",".oo")), (9,10,("..ooo",".olmo","oppo",".oo")) ],
    "gold": [ (1,7,(".....oo","...oolmo","..owlmpo","owllmppo","ommmppo",".oppo","..oo")),
              (8,2,("...oo","..owlo",".olmmo","olppo",".ooo")), (10,11,("..ooo",".olmo","oppo",".oo")) ],
    "tin": [ (1,7,("..ooo..",".owllo.","owlmmpo","olmmmpo",".oppo..","..oo...")),
             (9,2,(".ooo.","owlmo","olmpo",".ooo.")), (10,11,(".oo.","olmo",".oo.")) ],
}


def stamp(im, x, y, rows, palette):
    for row,line in enumerate(rows):
        for col,c in enumerate(line):
            if c!=".":
                assert 0<=x+col<16 and 0<=y+row<16
                im.dot(x+col,y+row,palette[c])

def pile(metal, pal, washed):
    # Silhouette builds from a narrow crest to a full-width base. Small overlaps keep the heap
    # visually continuous after downscaling; loose materials have large transparent gaps.
    im=Pixels(16,16)
    if not washed:
        placements=[(6,2,1),(3,5,0),(8,4,2),(0,8,1),(5,7,2),
                    (10,8,1),(2,10,2),(7,10,0),(12,12,3)]
        for x,y,k in placements:
            stamp(im,x,y,RUBBLE[k],pal)
    else:
        # Use each metal's actual cleaned grain, including zinc's slender diagonal striations.
        large,medium,small=[rows for _,_,rows in CLEAN[metal]]
        placements=[(5,1,medium),(2,4,medium),(8,4,medium),(4,5,large),
                    (0,8,medium),(9,8,large),(1,9,large),(7,10,medium),(11,12,small)]
        for x,y,fragment in placements:
            stamp(im,min(x,16-max(map(len,fragment))),min(y,16-len(fragment)),fragment,pal)
    return im


def main():
    for metal,colors in PALETTES.items():
        pal=dict(zip("odshlwp",colors))
        pal["m"]=colors[3]
        fine=Pixels(16,16)
        for x,y,k in FINES[metal]:
            stamp(fine,x,y,RUBBLE[k],pal)
        fine.save(f"item/{metal}_fines.png")
        clean=Pixels(16,16)
        for x,y,rows in CLEAN[metal]:
            stamp(clean,x,y,rows,pal)
        clean.save(f"item/washed_{metal}_grain.png")
        pile(metal,pal,False).save(f"item/{metal}_fines_pile.png")
        pile(metal,pal,True).save(f"item/washed_{metal}_grain_pile.png")
    # Soot stays matte. The loose crumbs and slate edges show up on a dark belt.
    dust=Pixels(16,16)
    stamp(dust,0,3,(
        ".............d..",
        "......do........",
        "...d..ohdoo.....",
        ".....odmmsso....",
        "....oshmddmdo..d",
        "..oosmdbmbdsso..",
        "..odmsdsohmbmd..",
        ".osmddmmdbsdoso.",
        ".odmhmdssmddmd..",
        "..obmddbbddoo..d",
        "do.ooobbooo..do.",
        "....d..d........",
    ),dict(o="23242b",b="2b2c32",d="373940",s="535d65",m="41414a",h="858a91"))
    dust.save("item/coal_dust.png")
    # Veined deepslate shards, separated so the unfinished grit reads differently
    # from a heap of redstone dust. The crafted redstone uses the vanilla dust model.
    grit=Pixels(16,16)
    slate=dict(o="30292e",s="55545c",d="3e3944",l="78757a",
               r="952c37",m="c54a42",h="ee8a6b")
    stamp(grit,1,7,("...ooo","..olhso",".olsrdo","olmrdso","odsddo",".oooo"),slate)
    stamp(grit,8,2,("...oo","..olso",".ohmso","omrdso","odsdo",".ooo"),slate)
    stamp(grit,8,10,("...ooo","..omdo",".olhso","odmdo",".ooo"),slate)
    stamp(grit,2,3,(".o","om",".o"),slate)
    stamp(grit,13,8,("mo","o."),slate)
    grit.save("item/redstone_grit.png")
    # A low spill of pale blue-grey silt with a few warm flecks of dry clay.
    clay=Pixels(16,16)
    stamp(clay,0,4,(
        ".....d..........",
        "........oo...d..",
        "....oo.oshdo....",
        "...ospomssmdo...",
        "..oshssmssdsoo..",
        ".ddmmshhmpmsso..",
        "doomsmpssmmmdod.",
        ".osssmmdsshpmd..",
        "..dmmssmmsmdo.o.",
        ".d..oddommdo..d.",
        "....p..d..o.....",
    ),dict(o="535562",d="767685",m="9794a1",s="b4b2b9",h="d3cecc",p="bfab9d"))
    clay.save("item/clay_dust.png")


if __name__=="__main__":
    main()
