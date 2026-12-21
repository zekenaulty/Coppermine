"""Read back a compiled fort pack, including the sparse renovation templates."""
import gzip
import hashlib
import io
import json
from pathlib import Path
import sys
from zipfile import ZipFile

import nbtlib as n
from village_towns import STYLES, verify


def read(data):
    file=n.File.parse(io.BytesIO(gzip.decompress(data)))
    palette=file["palette"]
    return {tuple(map(int,b["pos"])):(palette[int(b["state"])],b.get("nbt")) for b in file["blocks"]}


def check(out):
    with ZipFile(out/"towns.zip") as pack:
        for style in STYLES:
            root=f"data/coppermine/structure/towns/{style}/"
            pool=json.loads(pack.read(f"data/coppermine/worldgen/template_pool/towns/{style}.json"))
            for entry in pool["elements"]:
                tile=entry["element"]["location"].split("/")[-1]
                part=read(pack.read(root+"wall/"+tile+".nbt"))
                assert all(not tag or tag["pool"]=="coppermine:towns/"+style for _,tag in part.values())
            old={}
            previous=None
            for age in range(1,5):
                plan=json.loads((out/f"{style}_{age}.json").read_text())
                raw=pack.read(root+str(age)+".nbt")
                assert previous==plan["source"]
                previous=hashlib.sha256(gzip.decompress(raw)).hexdigest()
                assert previous==plan["target"]
                actual=read(raw)
                layout=plan["layout"]
                assert sum(k.startswith("wall_") for k in layout)==(0,16,80,80)[age-1]
                verify(actual,layout)
                if age>1:
                    edits=read(pack.read(root+f"upgrade_{age}.nbt"))
                    assert len(edits)==plan["changed"]
                    assert set(edits)=={p for p in old.keys()|actual.keys() if old.get(p)!=actual.get(p)}
                    for pos,cell in edits.items():
                        if pos in actual:
                            assert cell==actual[pos]
                        else:
                            assert cell[0]["Name"]==("minecraft:grass_block" if pos[1]==0 else "minecraft:air")
                    assert not any(cell[0]["Name"]=="create:millstone" and pos in edits for pos,cell in old.items())
                    del edits
                if age==4:
                    assert sum(cell[0]["Name"]=="create:millstone" for cell in actual.values())==4
                old=actual
                print(style,age,"verified",flush=True)


if __name__=="__main__":
    check(Path(sys.argv[1]))
