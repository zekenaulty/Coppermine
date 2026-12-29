"""Verify the saved Astra queue offline. Use author_content.py for new proposals."""
import argparse
import hashlib
import io
import json
from functools import lru_cache
from pathlib import Path

import nbtlib as n
from authoring_io import accepted, load, validate
from underworks.provider import write_json
from village_parents import PARENTS, check_sources
from village_studio import BASE, ROOT, record

STAIRS = load(Path(__file__).with_name("village_stair_parents.json"))
DOC = ROOT/"docs/village-studio/astra"
MODEL = "gpt-6.3-astra"  # Recorded wire identity, independent of the current model registry.
LIMIT = 12000
PAL = ["highland","river","crown","copper","slate","orchard"]
TEXT = {"type":"string"}


def enum(*options):
    return dict(type="string",enum=list(options))


def workshop_paths():
    paths=list(BASE.rglob("*.nbt"))+[BASE.parent/"expedition/v1/fitters_shop.nbt"]
    return {path.relative_to(BASE.parent).as_posix(): path for path in paths
            if path.stem not in ("works_street","works_road","industrial_road")}


def inventory():
    rows=[]
    for source, path in workshop_paths().items():
        t=n.load(path)
        w,h,d=map(int,t["size"])
        trades=[str(e["nbt"].get("VillagerData",{}).get("profession","resident")) for e in t["entities"]]
        line=[str(b["Name"]) for b in t["palette"] if not b["Name"].startswith("minecraft:")]
        rows.append(dict(id=path.stem,source=source,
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


@lru_cache(maxsize=48)
def measurements(raw):
    # Cache only the small measurements. The full decoded towns are large.
    t = n.load(io.BytesIO(raw), gzipped=True)
    return list(map(int, t["size"])), len(t["blocks"]), len(t["palette"])


def renovation(parent,book,kind,rows,notes,last,feedback,*,historical):
    region=kind=="networks"
    plans=book["regions" if region else "plots"]
    current={}
    for row in rows:
        key=row["id"]
        raw=(parent/"structure/astra"/(key+".nbt")).read_bytes()
        size, count, materials = measurements(raw)
        # The stair and forge repairs changed cell/palette counts, never the plot bounds.
        # Only the historical request needs the original measurements. New
        # briefs measure the actual verified parent, including its gzip bytes.
        if historical and key in STAIRS:
            count, materials = STAIRS[key]["cells"], STAIRS[key]["materials"]
        if historical and key == "blast_house":
            pins = PARENTS["astra"][key]
            count, materials = pins["request_cells"], pins["request_materials"]
        digest = (PARENTS["astra"][key]["request_gzip"] if historical
                  else hashlib.sha256(raw).hexdigest())
        previous=plans[key].copy()
        if "revision" in previous:
            previous["revision"]=previous["revision"]["design"]
        current[key]=dict(previous=previous,size=size,cells=count,materials=materials,sha256=digest)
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


def reviewed_parent(parent, *, sealed=None):
    """Check the complete base including copied greens and the placement/identity ledger."""
    paths = {p.stem: p for p in (parent/"structure/astra").glob("*.nbt")}
    edition = check_sources(paths, PARENTS["astra"], stairs=STAIRS)
    if sealed is not None and sealed != (edition == "sealed"):
        raise ValueError("Mixed blast_house editions in workshop and Astra parents")
    return accepted(parent/"copperline/astra.json",
                    reference=ROOT/"coppermine/src/main/resources/data/coppermine/copperline/astra.json")


def _request(index, batch, previous, parent, book, feedback, *, historical):
    kind, rows = batch
    notes = [response["continuity"] for response in previous]
    last = previous[-1]["designs"] if previous else {}
    if parent is not None:
        return renovation(parent, book, kind, rows, notes, last, feedback, historical=historical)
    if historical and kind == "workshops":
        # Restore the original registry namespace and pre-retrofit equipment
        # list for receipt verification. New briefs use the actual machinery.
        rows = [dict(row, **{field: [name.replace("coppermine:", "mycraft:") for name in row[field]]
                             for field in ("profession", "machinery")}) for row in rows]
        for row in rows:
            if row["id"] == "blast_house" and "mycraft:blast_grate" in row["machinery"]:
                row["machinery"].remove("mycraft:blast_grate")
    cast = {key: [d["resident"], d["handoff"], d["palette"]]
            for response in previous for key, d in response["designs"].items()}
    prompt=BRIEF+"\n"+json.dumps(dict(batch=index,kind=kind,current=rows,cast=cast,prior=last,notes=notes[-3:]))
    if kind=="networks" and not historical:
        prompt+="\nGive each of the four mill workers a unique two-word name. Link their daily work and handoffs in sequence. Summarize the district connections in districtStory."
    return prompt, schema(kind, rows, legacy=historical)


def _original_digest(prompt, spec):
    """The original wire encoding is part of the receipt, including JSON order and spaces."""
    body=dict(model=MODEL,store=False,input=prompt,reasoning={"effort":"xhigh"},max_output_tokens=LIMIT,
              text={"format":dict(type="json_schema",name="village",strict=True,schema=spec)})
    return hashlib.sha256(json.dumps(body).encode()).hexdigest()


def _reviewed_queue(plans, parent, feedback):
    workshop_edition = check_sources(workshop_paths(), PARENTS["workshops"])
    queue = list(batches())
    if parent is None and feedback:
        raise ValueError("Feedback applies to revision batches only")
    book = reviewed_parent(parent, sealed=workshop_edition == "sealed") if parent is not None else None
    edition = DOC.parent/"revision-2" if parent is not None else DOC
    expected = {f"{i:02}_{kind}{suffix}" for i, (kind, _) in enumerate(queue, 1)
                for suffix in (".json", ".receipt.json")}
    actual = {p.name for p in plans.glob("[0-9][0-9]_*.json")}
    if actual != expected:
        raise ValueError(f"Missing or unexpected Astra decisions or receipts: {sorted(expected ^ actual)}")
    responses = []
    for index, batch in enumerate(queue, 1):
        prefix = f"{index:02}_{batch[0]}"
        receipt = prefix + ".receipt.json"
        result = prefix + ".json"
        saved = accepted(plans/receipt, reference=edition/receipt)
        response = accepted(plans/result, reference=edition/result)
        prompt, spec = _request(index, batch, responses, parent, book, feedback, historical=True)
        if (saved["request"] != _original_digest(prompt, spec) or saved["status"] != "completed"
                or saved["model"] != MODEL or saved["reasoning"] != "xhigh" or saved["limit"] != LIMIT):
            raise ValueError(f"Reconcile {receipt} against its original request")
        validate(spec, response)
        responses.append(response)
    return queue, book, responses


def run(out, parent=None, feedback="", offline=True):
    """Verify all decisions, including the final batch which has no successor to witness it."""
    if not offline:
        raise ValueError("This queue is replay-only. Use author_content.py for new proposals.")
    return _reviewed_queue(out, parent, feedback)[2]


def ordered_request(index, plans=DOC, parent=None, feedback="", *, legacy=False):
    """One-based candidate request with prior context. Use legacy for the original request."""
    queue, book, responses = _reviewed_queue(plans, parent, "")
    if type(index) is not int or not 1 <= index <= len(queue):
        raise ValueError(f"Expected an Astra batch from 1 to {len(queue)}")
    if parent is None and feedback:
        raise ValueError("Feedback applies to revision batches only")
    return _request(index, queue[index-1], responses[:index-1], parent, book, feedback,
                    historical=legacy)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action", choices=["list", "run", "revise"])
    parser.add_argument("--out", type=Path, help="Directory with reviewed decisions and receipts")
    parser.add_argument("--parent", type=Path, default=BASE.parent.parent)
    parser.add_argument("--feedback", default="")
    args = parser.parse_args()
    if args.action == "list":
        for kind, rows in batches():
            print(kind, [(r["id"], r.get("size")) for r in rows])
    else:
        revise = args.action == "revise"
        plans = args.out or (DOC.parent/"revision-2" if revise else DOC)
        results = run(plans, args.parent if revise else None, args.feedback)
        print(len(results), "batches verified offline")
