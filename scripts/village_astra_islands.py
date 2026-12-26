"""Replay the accepted six profiles offline. Use author_content.py for a new candidate."""
import argparse
import hashlib
import json
from authoring_io import accepted, validate
from village_astra import DOC, BASE, TEXT, enum, record, write_json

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


SCHEMA = record({key: PROFILE for key in KEYS})


def prompt():
    prior = accepted(DOC.parent / "revision-2/08_networks.json")
    return BRIEF + "\n" + json.dumps(prior)


def replay():
    # Both halves are mandatory. No transport, even if both are missing.
    receipt = accepted(OUT / "islands.receipt.json")
    designs = accepted(OUT / "islands.json")
    original = dict(model=receipt["model"], store=False, input=prompt(),
                    reasoning=dict(effort="xhigh"), max_output_tokens=9000,
                    text={"format": dict(type="json_schema", name="islands",
                                         strict=True, schema=SCHEMA)})
    if (receipt["status"] != "completed" or
            hashlib.sha256(json.dumps(original).encode()).hexdigest() != receipt["request"]):
        raise ValueError("Reconcile the reviewed island request and decisions")
    validate(SCHEMA, designs)
    return designs


def main():
    write_json(BASE.parent.parent / "copperline/astra_islands.json", replay())


if __name__ == "__main__":
    argparse.ArgumentParser(description=__doc__).parse_args()
    main()
