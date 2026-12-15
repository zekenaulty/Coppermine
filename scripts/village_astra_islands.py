"""One bounded Astra design pass for six island profiles. No calls in the game."""
import hashlib
import json
import os
import urllib.request
from pathlib import Path
from village_astra import MODEL, DOC, BASE, NoRedirect, ENDPOINT, TEXT, enum, record, write_json

OUT=DOC.parent/"islands"
KINDS=["sky","ocean"]
FORMS=["ridge","crescent","fingers"]
KEYS=[f"{kind}_{form}" for kind in KINDS for form in FORMS]
PROFILE=record(dict(name=TEXT,crest=enum("spire","steps","saddle"),trees=enum("spruce","birch","oak","cherry"),
    strata=enum("chalk","basalt","tuff","granite"),flowers=enum("gold","blue","pink"),
    marker=enum("cairn","lantern","arch"),shoulder=enum("broad","swept","broken"),
    scale=enum("wide","grand","vast"),story=TEXT))
BRIEF="""You are revisiting the terrain around Copperline's approved timber, copper and stone villages.
Design six distinct large island landscapes for Minecraft. Sky has suspended crags, Ocean has safe south
moorings and submerged beaches. Each setting has ridge, scooped crescent and rock finger silhouettes.
Choose the signature of each. Vary crest, tree, planted wildflower, layered rock, shoulders and a wayfinding
landmark (stone arch, cairn, beacon lantern). Make a recognizable family per world with varied skylines.
Scale controls open island radius (wide 38, grand 43, vast 48, plus 9 per size tier).
Settled variants must protect an unbroken ground plane up to 157 blocks across with graded fringe and
four approaches. Compact village streets are joined by 46x46 workshops, houses and civic estates.
Mention an actual village trade and the island's visual approach in a single short story sentence.
Use the revised town design decisions below as continuity. No changes to starter homesteads or caves."""


def main():
    OUT.mkdir(exist_ok=True)
    result=OUT/"islands.json"
    receipt=OUT/"islands.receipt.json"
    prior=json.loads((DOC.parent/"revision-2/08_networks.json").read_text())
    body=dict(model=MODEL,store=False,input=BRIEF+"\n"+json.dumps(prior),reasoning=dict(effort="xhigh"),
              max_output_tokens=9000,text={"format":dict(type="json_schema",name="islands",strict=True,
              schema=record({key:PROFILE for key in KEYS}))})
    data=json.dumps(body).encode()
    digest=hashlib.sha256(data).hexdigest()
    if receipt.exists() or result.exists():
        saved=json.loads(receipt.read_text())
        if saved["request"]!=digest or saved["status"]!="completed" or not result.exists():
            raise ValueError("Reconcile previous island submission")
    else:
        req=urllib.request.Request(ENDPOINT,data,{"Content-Type":"application/json",
            "Authorization":"Bearer "+os.environ["OPENAI_API_KEY"]})
        info=dict(model=MODEL,reasoning="xhigh",request=digest,status="submitted",limit=9000)
        write_json(receipt,info)
        with urllib.request.build_opener(NoRedirect).open(req,timeout=1300) as response:
            reply=json.load(response)
        info.update(status=reply["status"],model=reply["model"],usage=reply["usage"])
        write_json(receipt,info)
        if info["status"]!="completed" or info["model"]!=MODEL:
            raise ValueError(info)
        raw,=[p["text"] for o in reply["output"] if o["type"]=="message" for p in o["content"] if p["type"]=="output_text"]
        write_json(result,json.loads(raw))
    designs=json.loads(result.read_text())
    if set(designs)!=set(KEYS): raise ValueError("Incomplete islands")
    write_json(BASE.parent.parent/"copperline/astra_islands.json",designs)
    print([v["name"] for v in designs.values()])


if __name__=="__main__": main()
