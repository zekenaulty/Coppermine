"""Generate short, grade-level runs for native island streets."""
from village_astra import BASE
from village_citadel import Lot, material, structure
from village_astra_build import PALETTES


def common(kind):
    lot=Lot(kind,PALETTES["river"])
    f,p=lot.fill,lot.put
    if kind=="orchard":
        for x,z in ((3,3),(9,4),(5,9)):
            lot.park(x,z)
            p(x+1,1,z,"azure_bluet")
            p(x-1,1,z,"cornflower")
        for z in range(2,11):
            p(1,1,z,"oak_leaves",persistent="true")
        p(8,1,9,"composter")
    elif kind=="allotment":
        for z in (2,8):
            for x in (2,8):
                f(x,0,z,x+2,0,z+2,"farmland",moisture=7)
                f(x,1,z,x+2,1,z+2,"wheat" if x==z else "carrots",age=7)
                p(x+1,0,z+1,"water")
                p(x+1,1,z+1,"lily_pad")
        for a in (1,5,7,11):
            for z in (2,8):
                f(a,0,z,a,0,z+2,"spruce_log",axis="z")
        f(5,1,5,7,1,5,"hay_block")
        p(6,2,5,"hay_block")
        p(6,1,7,"composter")
    elif kind=="well":
        f(3,0,3,9,0,9,"stone_bricks")
        f(4,1,4,8,1,8,"mossy_stone_bricks")
        f(5,1,5,7,1,7,"water")
        for x in (4,8):
            for z in (4,8):
                f(x,2,z,x,4,z,"spruce_fence")
        for j in range(4):
            f(3+j,5+j,3+j,9-j,5+j,9-j,"waxed_cut_copper" if j<3 else "dark_prismarine")
        p(6,4,6,"lantern",hanging="true")
        for x,z in ((2,4),(10,7)): lot.park(x,z)
    elif kind=="grove":
        for x,z,h in ((3,4,9),(9,8,7),(8,3,5)):
            for y in range(3,h+2):
                r=1 if y%2 or y>=h else 2
                for a in range(-r,r+1):
                    for b in range(-r,r+1):
                        if abs(a)+abs(b)<=r+1:
                            p(x+a,y,z+b,"spruce_leaves",persistent="true")
            f(x,1,z,x,h,z,"spruce_log")
        f(2,1,9,5,1,9,"spruce_log",axis="x")
        f(2,1,10,5,1,10,"spruce_log",axis="x")
        f(2,2,9,5,2,9,"spruce_log",axis="x")
    return structure(lot.blocks,13,13)


if __name__=="__main__":
    import argparse
    from pathlib import Path
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", type=Path, default=BASE.parent/"astra_lane")
    out = parser.parse_args().out
    out.mkdir(exist_ok=True)
    for length in (1,4,8):
        blocks={(0,0,z):(material("stone_bricks" if z%4 else "andesite",()),None) for z in range(length)}
        (out/f"path_{length}.nbt").write_bytes(structure(blocks,1,length))
    for kind in ("orchard","allotment","well","grove"):
        (out/f"{kind}.nbt").write_bytes(common(kind))
