"""Read-only context for a future Copperline writer. Only approved authoring files are read."""
import argparse
import hashlib
import json
import sys
from pathlib import Path

import quests


def context(around=None):
    chapters = quests.approved(quests.CHAPTERS)
    quests.compile_book(chapters)
    nodes = {c["id"]+"."+q["id"]: {**q, "chapter": c["id"]} for c in chapters for q in c["quests"]}
    facts = sorted("coppermine:"+p.relative_to(quests.RES/"coppermine/advancement").with_suffix("").as_posix()
                   for p in (quests.RES/"coppermine/advancement").rglob("*.json"))
    rewards = quests.load(quests.REWARDS)
    if around and around not in nodes:
        raise ValueError("Unknown quest ID " + around)
    for nid, node in nodes.items():
        node["opens"] = sorted(k for k, v in nodes.items() if nid in v.get("requires", []))
    selected = {around, *nodes[around].get("requires", []), *nodes[around]["opens"]} if around else nodes.keys()
    approved = {"chapters":chapters, "facts":facts, "rewards":rewards, "schema":quests.load(quests.SCHEMA)}
    fingerprint = hashlib.sha256(json.dumps(approved, ensure_ascii=False, sort_keys=True,
                                             separators=(",",":")).encode()).hexdigest()
    return {
        "format": "copperline.author-context.v1",
        "approved_sha256": fingerprint,
        "scope": "Approved pack content only. No player saves, individual journal notes, or drafts.",
        "focus": around,
        "chapters": [{"id":c["id"], "title":c["title"], "premise":c.get("description","")} for c in chapters],
        "known_quest_ids": sorted(nodes),
        "available_advancements": facts,
        "reward_catalog": rewards,
        "nodes": {k: nodes[k] for k in sorted(selected)},
        "authoring": {
            "schema": "coppermine/schema/chapter.schema.json",
            "candidate_example": "coppermine/schema/examples/terra-draft.json",
            "review": "py -3 scripts/quests.py review-draft <candidate.json>",
            "team_progress": "requires and opens describe quest links. Each task states what the team presents or acknowledges.",
            "workshop_rewards": "Use approved reward_catalog keys. Say what the crew can build next, which parts the claim pays for and what the player still supplies. A team may collect each physical reward once. Personal machine mastery is earned separately.",
            "personal_journal": "facts lists the personal advancements required for this card's native journal text. A checkmark records a player's report.",
            "publication": "Review has no side effects. An author can place an accepted card in coppermine/content/chapters and rebuild."
        }
    }


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--around", help="Return the focus card, its prerequisites and the cards it opens")
    parser.add_argument("--out", type=Path, help="Write a UTF-8 JSON file instead of printing")
    args=parser.parse_args()
    text=json.dumps(context(args.around), ensure_ascii=False, indent=2)+"\n"
    if args.out:
        args.out.parent.mkdir(parents=True, exist_ok=True)
        args.out.write_bytes(text.encode())
        print(args.out)
    else:
        sys.stdout.buffer.write(text.encode())


if __name__ == "__main__":
    try:
        main()
    except (ValueError, OSError, quests.Invalid) as e:
        raise SystemExit(str(e)) from e

