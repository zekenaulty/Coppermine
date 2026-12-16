"""Check an offline candidate against the immutable design it revises."""
import argparse
import hashlib
import json
from pathlib import Path

import nbtlib as n
from village_astra import BASE
from village_studio import cells


def check(parent, candidate):
    def read(root):
        return json.loads((root/"copperline/astra.json").read_text())

    original, current=read(parent),read(candidate)
    changed=0
    for group in ("plots","regions"):
        assert current[group].keys()==original[group].keys()
        for key,plan in current[group].items():
            previous=original[group][key]
            assert {k:v for k,v in plan.items() if k!="revision"}=={k:v for k,v in previous.items() if k!="revision"},key
            path=Path("structure/astra")/(key+".nbt")
            before=n.load(parent/path)
            after=n.load(candidate/path)
            assert list(before["size"])==list(after["size"]) and before["entities"]==after["entities"],key
            patch=plan["revision"]
            assert hashlib.sha256((candidate/path).read_bytes()).hexdigest()==patch["output"],key
            base=cells(before)
            for pos in previous.get("revision",{}).get("added",[]):
                del base[tuple(pos)]
            built=cells(after)
            for pos in patch["added"]:
                del built[tuple(pos)]
            assert base==built,key
            changed+=int((parent/path).read_bytes()!=(candidate/path).read_bytes())
    print(changed,"revised structures. All protected cells, occupants, placements and handoffs preserved.")


if __name__=="__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--parent",type=Path,default=BASE.parent.parent)
    parser.add_argument("candidate",type=Path)
    args=parser.parse_args()
    check(args.parent,args.candidate)
