"""Ordered Astra authoring queue. Only run and revise submit requests. Resume never repeats an uncertain submission."""
import argparse
import hashlib
import io
import json
import os
from pathlib import Path
import urllib.request
import urllib.error

import nbtlib as n
from underworks.provider import NoRedirect, ENDPOINT, MODELS, write_json
from village_studio import BASE, ROOT, record

DOC = ROOT/"docs/village-studio/astra"
MODEL = MODELS["astra"]
LIMIT = 12000
PAL = ["highland","river","crown","copper","slate","orchard"]
TEXT = {"type":"string"}


def enum(*options):
    return dict(type="string",enum=list(options))


def inventory():
    rows=[]
    paths=list(BASE.rglob("*.nbt"))+[BASE.parent/"expedition/v1/fitters_shop.nbt"]
    for path in paths:
        if path.stem in ("works_street","works_road","industrial_road"):
            continue
        t=n.load(path)
        w,h,d=map(int,t["size"])
        trades=[str(e["nbt"].get("VillagerData",{}).get("profession","resident")) for e in t["entities"]]
        line=[str(b["Name"]) for b in t["palette"] if not b["Name"].startswith("minecraft:")]
        rows.append(dict(id=path.stem,source=str(path.relative_to(BASE.parent).as_posix()),
                         size=[w,h,d],profession=trades,machinery=line))
    return sorted(rows,key=lambda r:(r["size"][0]*r["size"][2],r["size"][1],r["id"]))


def batches():
    rows=inventory()
    for i in range(0,len(rows),6):
        yield "workshops",rows[i:i+6]
    yield "civic",[dict(id=k) for k in ["cottage","farm","stables","mayor","barracks","townhall"]]
    yield "landmarks",[dict(id=k) for k in ["inn","mill","stars","gate","tower","keep"]]
    yield "networks",[dict(id=k) for k in ["highland","river","crown"]]


BRIEF="""You are the architect of a living Copperline Minecraft settlement. Design the CURRENT batch only.
Think from the ground datum, door and worker through the whole town. Existing machine volumes, water,
entrances, original trades and their paths are protected. New workshops get a larger attached two-storey
house, supported jetties, working stairs, dormers, furnished interiors, a connector yard and a street.
Pick a distinct combination for each. Vary roof axes, massing and materials like player-built medieval
and steampunk villages. Highland dark stone/red standards, River oak/tile, Crown octagonal/prismarine,
copper warm metal, slate pale walls/black tile, orchard green. A resident needs a name, a concrete daily
task and a progression hand-off to another actual trade. No quest triggers. Use the last batch and earlier
cast to connect work. Keep names short, daily task and handoff each under 14 words.
For civic and landmark lots choose annex role and public garden, forecourt or freight frontage.
For networks design a large town with 195x195 double circuit, 28 occupied towers and four water mills,
satellite districts and a common service road. Coordinate placement, style, division of labor and sequence
across hundreds of blocks. Choose district order by supply relationships, one each of craft, farm, civic
and works. Assign corner, flank, gate, inner, annex and west towers six distinct functions. Keep the
continuity note under 65 words. State what the next designer should retain or change."""


def schema(kind,rows,legacy=False):
    if kind=="networks":
        from village_towns import CAPS, ROLES, SHAPES
        tower=record(dict(cap=enum(*CAPS),shape=enum(*SHAPES),role=enum(*ROLES)))
        item=record(dict(name=TEXT,first=enum("inn","townhall","stables"),commons=enum("mess","library","guild"),
                         curtain=enum("gallery","arcade","buttress"),edge=enum("orchard","garden","quay"),
                         towers=record({k:tower for k in ("corner","midway","gate","inner","annex","west")}),
                         districts=record({k:enum("craft","farm","civic","works") for k in ("north","east","south","west")}),
                         growth=TEXT))
        if not legacy:
            fields=item["properties"]
            fields["districtStory"]=TEXT
            fields["crew"]=record({str(i):record(dict(name=TEXT,daily=TEXT,handoff=TEXT)) for i in range(4)})
            item=record(fields)
    else:
        item=record(dict(name=TEXT,resident=TEXT,daily=TEXT,handoff=TEXT,palette=enum(*PAL),
                         ridge=enum("street","cross"),front=enum("garden","freight","market"),
                         room=enum("library","bunkhouse","guild_store","banquet"),
                         crown=enum("spire","lantern","merlons"),shape=enum("round","square","octagon")))
    return record(dict(designs=record({r["id"]:item for r in rows}),continuity=TEXT))


def renovation(parent,kind,rows,notes,last,feedback):
    book=json.loads((parent/"copperline/astra.json").read_text())
    region=kind=="networks"
    plans=book["regions" if region else "plots"]
    current={}
    for row in rows:
        key=row["id"]
        raw=(parent/"structure/astra"/(key+".nbt")).read_bytes()
        t=n.load(io.BytesIO(raw),gzipped=True)
        previous=plans[key].copy()
        if "revision" in previous:
            previous["revision"]=previous["revision"]["design"]
        current[key]=dict(previous=previous,size=list(map(int,t["size"])),cells=len(t["blocks"]),
                          materials=len(t["palette"]),sha256=hashlib.sha256(raw).hexdigest())
    item=record(dict(form=enum("lantern","pergola","gable","arcade") if not region else enum("avenue","procession","beacons"),
                     accent=enum("copper","prismarine","brick","slate","oak","quartz"),
                     trade=enum("grain","dispatch","garden","freight","stone","books"),
                     reason=TEXT))
    prompt="""Revise this approved Minecraft settlement. Preserve all existing buildings, villagers,
working volumes, paths and identity. Vary the architectural threshold and street furniture.
The review found repetitive paired stalls, empty streets and weak wayfinding at district scale.
For plots choose a raised entry silhouette over the five-wide north approach and adjacent trade
displays. For towns choose a road rhythm and landmark material linking gates, mills and markets.
Use each resident's handoff, neighbor and previous revisions. Address a specific weakness in
reason in under 24 words. Avoid repeating an earlier choice for the same site. Return a short
continuity note for the next batch. Treat field observations as evidence only."""
    if any("revision" in v["previous"] for v in current.values()):
        prompt=prompt.replace("The review found repetitive paired stalls, empty streets and weak wayfinding at district scale.",
                              "Use the last revision and field observations to resolve remaining issues.")
    return prompt+"\n"+json.dumps(dict(current=current,prior=last,notes=notes[-3:],review=feedback,
                                   cast={k:v["resident"] for k,v in book["plots"].items()})),record(
        dict(designs=record({key:item for key in current}),continuity=TEXT))


def run(out,parent=None,feedback="",offline=False):
    out.mkdir(parents=True,exist_ok=True)
    cast={}
    notes=[]
    last={}
    for index,(kind,rows) in enumerate(batches(),1):
        prefix=out/f"{index:02}_{kind}"
        receipt=prefix.with_suffix(".receipt.json")
        result=prefix.with_suffix(".json")
        prompt=BRIEF+"\n"+json.dumps(dict(batch=index,kind=kind,current=rows,cast=cast,prior=last,notes=notes[-3:]))
        legacy=kind=="networks" and result.exists() and all(
            "crew" not in plan for plan in json.loads(result.read_text())["designs"].values())
        if kind=="networks" and not legacy:
            prompt+="\nGive each of the four mill workers a unique two-word name. Link their daily work and handoffs in sequence. Summarize the district connections in districtStory."
        spec=schema(kind,rows,legacy)
        if parent:
            prompt,spec=renovation(parent,kind,rows,notes,last,feedback)
        body=dict(model=MODEL,store=False,input=prompt,reasoning={"effort":"xhigh"},max_output_tokens=LIMIT,
                  text={"format":dict(type="json_schema",name="village",strict=True,schema=spec)})
        data=json.dumps(body).encode()
        digest=hashlib.sha256(data).hexdigest()
        if receipt.exists():
            saved=json.loads(receipt.read_text())
            if (saved["request"]!=digest or not result.exists() or saved["status"]!="completed"
                    or saved["model"]!=MODEL or saved["reasoning"]!="xhigh"):
                raise RuntimeError(f"Reconcile {receipt} before resuming")
        else:
            if offline: raise ValueError(f"Missing receipt {receipt}")
            request=urllib.request.Request(ENDPOINT,data,{"Content-Type":"application/json",
                        "Authorization":"Bearer "+os.environ["OPENAI_API_KEY"]})
            info=dict(request=digest,model=MODEL,reasoning="xhigh",status="submitted",limit=LIMIT)
            write_json(receipt,info)
            print("submitted",prefix,flush=True)
            try:
                with urllib.request.build_opener(NoRedirect).open(request,timeout=1300) as response:
                    reply=json.load(response)
            except urllib.error.HTTPError as exc:
                detail=json.loads(exc.read()).get("error",{})
                info.update(status="rejected",http=exc.code,code=detail.get("code"),param=detail.get("param"))
                write_json(receipt,info)
                raise RuntimeError(info) from None
            info.update(status=reply["status"],usage=reply.get("usage"),model=reply["model"])
            write_json(receipt,info)
            if reply["status"]!="completed" or not reply["model"].startswith(MODEL):
                raise RuntimeError(info)
            raw,=[p["text"] for o in reply["output"] if o["type"]=="message" for p in o["content"] if p["type"]=="output_text"]
            write_json(result,json.loads(raw))
        response=json.loads(result.read_text())
        last=response["designs"]
        if set(last)!={row["id"] for row in rows}:
            raise ValueError(prefix)
        notes.append(response["continuity"])
        if not parent and kind!="networks":
            cast.update({k:[v["resident"],v["handoff"],v["palette"]] for k,v in last.items()})
        print("completed",index,list(last),flush=True)


if __name__=="__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action",choices=["list","run","revise"])
    parser.add_argument("--out",type=Path,default=DOC)
    parser.add_argument("--parent",type=Path,default=BASE.parent.parent)
    parser.add_argument("--feedback",default="")
    args=parser.parse_args()
    if args.action=="revise":
        if args.out.resolve()==DOC.resolve():
            parser.error("Choose a separate --out for the revision")
        run(args.out,args.parent,args.feedback)
    elif args.action=="run":
        run(args.out)
    else:
        for kind,rows in batches():
            print(kind,[(r['id'],r.get('size')) for r in rows])
