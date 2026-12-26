"""Build an isolated resource overlay. Revisions replace only the previous revision's additions."""
import argparse
import hashlib
from pathlib import Path

import nbtlib as n
from authoring_io import ROOT, validate
from village_astra import BASE, batches, ordered_request, reviewed_parent, write_json, run
from village_citadel import Lot
from village_astra_build import PALETTES
from village_studio import cells, encode

ACCENTS=dict(copper="waxed_cut_copper",prismarine="dark_prismarine",brick="bricks",
             slate="deepslate_tiles",oak="stripped_oak_wood",quartz="smooth_quartz")
GOODS=dict(grain=("hay_block","composter"),dispatch=("cartography_table","barrel"),
           garden=("moss_block","flowering_azalea"),freight=("barrel","create:depot"),
           stone=("polished_andesite","stonecutter"),books=("bookshelf","chiseled_bookshelf"))


def entry(d,grade):
    lot=Lot("threshold",PALETTES["river"])
    p,f=lot.put,lot.fill
    accent=ACCENTS[d["accent"]]
    form=d["form"]
    height={"pergola":4,"arcade":5,"lantern":6,"gable":4}[form]
    for x,sign in ((19,1),(25,-1)):
        f(x,1,1,x,height,1,"stripped_spruce_log")
        p(x,1,1,"stone_bricks")
        p(x,2,1,accent)
        p(x+sign,height-1,1,"spruce_stairs",half="top",facing="west" if sign==1 else "east")
        p(x,3,0,"spruce_fence")
        p(x,2,0,"lantern",hanging="true")
        p(x,1,2,GOODS[d["trade"]][int(sign==1)])
    f(19,height,1,25,height,1,"stripped_spruce_log",axis="x")
    if form=="pergola":
        for x in range(19,26,2):
            f(x,height+1,0,x,height+1,2,accent)
        for x in (20,22,24):
            f(x,height+1,0,x,height+1,2,"flowering_azalea_leaves",persistent="true")
    elif form=="lantern":
        for x in (19,25):
            p(x,height+1,1,"ochre_froglight")
            p(x,height+2,1,accent)
            p(x,height+3,1,"lightning_rod")
        f(20,height+1,1,24,height+1,1,accent)
        p(22,height-1,1,"chain")
        p(22,height-2,1,"lantern",hanging="true")
    elif form=="gable":
        for x in range(19,26):
            y=height+4-abs(22-x)
            f(x,y,0,x,y,2,accent)
            if y>height+1:
                f(x,height+1,1,x,y-1,1,"spruce_planks" if x==22 else "calcite")
        p(22,height+2,0,"ochre_froglight")
    else:
        f(19,height+1,0,25,height+1,2,accent)
        for x in (19,21,23,25):
            p(x,height+2,0,"stone_bricks")
        p(22,height-1,1,"ochre_froglight")
    return {(x,y+grade,z):v for (x,y,z),v in lot.blocks.items()}


def streets(d,base):
    lot=Lot("route",PALETTES["river"])
    p,f=lot.put,lot.fill
    height,spacing={"avenue":(4,12),"procession":(5,9),"beacons":(7,18)}[d["form"]]
    for x in (14,58,136,180):
        for z in range(21,180,spacing):
            for sign in (-1,1):
                a=x+sign*2
                if any((b,y,z) in base for b in (a,a-sign) for y in range(1,height+2)): continue
                if any(abs(z-b)<4 for b in (61,75,97,133,181)): continue
                p(a,1,z,"stone_bricks")
                f(a,2,z,a,height-1,z,"spruce_fence")
                p(a,height,z,ACCENTS[d["accent"]])
                p(a-sign,height,z,"spruce_fence")
                p(a-sign,height-1,z,"lantern",hanging="true")
                if height==7: p(a,height+1,z,"ochre_froglight")
                if z==21: p(a+sign,1,z,GOODS[d["trade"]][0])
    return {k:v for k,v in lot.blocks.items() if k not in base}


def build(parent,plans,out,feedback=""):
    """Replay the original revision only after checking all eight receipts."""
    _compile(parent, plans, out, run(plans, parent, feedback))


def build_candidate(parent, plans, out, index, proposal, feedback=""):
    """Preview a single replacement in context. Later choices remain frozen for review."""
    _, spec = ordered_request(index, plans, parent, feedback)
    validate(spec, proposal)
    responses = run(plans, parent)
    responses[index-1] = proposal
    _compile(parent, plans, out, responses)


def _compile(parent, plans, out, responses):
    if any(out.resolve().is_relative_to(p.resolve()) for p in (parent, plans, ROOT/"coppermine/src")):
        raise ValueError("Use a separate output directory outside the source tree")
    book = reviewed_parent(parent)
    src=parent/"structure/astra"
    dest=out/"structure/astra"
    out.mkdir(parents=True, exist_ok=False)
    dest.mkdir(parents=True)
    for (kind, _), response in zip(batches(), responses, strict=True):
        decisions=response["designs"]
        region=kind=="networks"
        for key,d in decisions.items():
            plot=book["regions" if region else "plots"][key]
            path=src/(key+".nbt")
            template=n.load(path)
            old=cells(template)
            clean=old.copy()
            prior=plot.get("revision")
            if prior:
                if hashlib.sha256(path.read_bytes()).hexdigest()!=prior["output"]:
                    raise ValueError("Modified revision "+key)
                for pos in prior["added"]:
                    clean.pop(tuple(pos))
            patch=streets(d,clean) if region else entry(d,plot["grade"])
            if not patch or patch.keys() & clean.keys():
                raise ValueError(f"{key} collision {list(patch.keys() & clean.keys())[:3]}")
            width,height,depth=map(int,template["size"])
            if any(not (0<=x<width and 0<=y<height and 0<=z<depth) for x,y,z in patch):
                raise ValueError(f"{key} additions extend beyond structure bounds")
            if not region:
                grade=plot["grade"]
                if any((x,grade+y,z) in patch for x in range(20,25) for y in (1,2) for z in range(10)):
                    raise ValueError("Blocked entrance "+key)
            result=encode(template,clean|patch,(width,height,depth))
            (dest/path.name).write_bytes(result)
            plot["revision"]=dict(design=d,output=hashlib.sha256(result).hexdigest(),added=sorted(patch))
            print(key,len(patch),"cells",flush=True)
    for path in src.glob("*_green.nbt"):
        (dest/path.name).write_bytes(path.read_bytes())
    (out/"copperline").mkdir(exist_ok=True)
    write_json(out/"copperline/astra.json",book)


if __name__=="__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--parent",type=Path,default=BASE.parent.parent)
    parser.add_argument("--plans",type=Path,required=True)
    parser.add_argument("--out",type=Path,required=True)
    parser.add_argument("--feedback",default="")
    args=parser.parse_args()
    build(args.parent,args.plans,args.out,args.feedback)
