"""Print a commit-pinned quest inventory as JSON. No build, network or game needed.

python scripts/audit_quest_graph.py --ref HEAD > quest-graph.json
Add --preserve-from BASE to reject lost identities, altered tasks, reward or
journal conditions, and new direct or indirect gates on existing cards.
Requires/opens describe quest links only. Geometry uses straight segments between
icon centers in each chapter, independent of zoom, hidden cards and client routing.
"""
import argparse
import json
import subprocess
import sys
from graphlib import TopologicalSorter
from itertools import combinations

from quests import ROOT, dump, need, stable_id


def git(*args):
    return subprocess.check_output(["git", *args], cwd=ROOT)


def inventory(commit):
    def read(path):
        return json.loads(git("show", f"{commit}:{path}"))

    def paths(folder, extension):
        names = git("ls-tree", "--name-only", "-r", commit, folder).decode().splitlines()
        return [name for name in names if name.endswith(extension)]

    data = "coppermine/src/main/resources/data/coppermine/copperline"
    book = "coppermine/overrides/config/ftbquests/quests"
    lang = read(f"{book}/lang/en_us.snbt")
    journal = {page["id"]: page for page in read(f"{data}/journal.json")}
    sources = {}
    for path in paths("coppermine/content/chapters", ".json"):
        chapter = read(path)
        for q in chapter["quests"]:
            key = chapter["id"] + "." + q["id"]
            need(key not in sources, f"Duplicate quest {key}")
            need(("journal" in q) == (key in journal), f"Journal membership mismatch at {key}")
            if key in journal:
                need(journal[key]["requires"] == sorted(q.get("facts", [])), f"Stale journal facts at {key}")
            sources[key] = {"source": path, "requires": q.get("requires", []),
                            "reward_keys": q.get("rewards", []), "facts": q.get("facts", [])}
    shop_path = f"{data}/shop.json"
    shop = read(shop_path)
    for group, prefix in [("shelves", "supply_shelf."), ("offers", "supply_shelf.offer.")]:
        for item in shop[group]:
            key = prefix + item["id"]
            need(key not in sources, f"Duplicate shop key {key}")
            sources[key] = {"source": shop_path, "stock": item, "requires": [], "facts": []}

    # Join by the compiler's public identity function, never by title or file order.
    keys = {stable_id("quest/" + key): key for key in sources}
    nodes, chapters = {}, {}
    for path in paths(f"{book}/chapters", ".snbt"):
        output = read(path)
        cid = output["filename"]
        need(cid not in chapters and output["id"] == stable_id("chapter/" + cid), f"Bad chapter ID at {path}")
        chapters[cid] = {"id": output["id"], "cards": len(output["quests"]), "generated": path}
        positions = set()
        for q in output["quests"]:
            key = keys.get(q["id"])
            need(key and key.startswith(cid + ".") and key not in nodes, f"{path}: unexpected ID {q['id']}")
            pos = q["x"], q["y"]
            need(pos not in positions, f"Overlapping icons at {key}")
            positions.add(pos)
            source = sources[key]
            deps = [stable_id("quest/" + parent) for parent in source["requires"]]
            need(q.get("dependencies", []) == deps, f"Stale dependencies at {key}")
            nodes[key] = {**source, **q, "title": lang[f"quest.{q['id']}.title"],
                          "chapter": cid, "journal": journal.get(key), "opens": []}
    missing = sources.keys() - nodes.keys()
    need(not missing, f"Missing generated quests: {sorted(missing)}")
    return chapters, nodes


def geometry(nodes, edges):
    points = {k: (q["x"], q["y"]) for k, q in nodes.items()}

    def side(edge, key):
        (x, y), (u, v) = map(points.get, edge)
        a, b = points[key]
        return (u - x) * (b - y) - (v - y) * (a - x)

    def straddles(edge, other):
        return side(edge, other[0]) * side(edge, other[1]) < 0

    crossings = [(a, b) for a, b in combinations(edges, 2) if straddles(a, b) and straddles(b, a)]
    through = []
    for edge in edges:
        (x, y), (u, v) = map(points.get, edge)
        for key, (a, b) in points.items():
            if side(edge, key) == 0 and (a - x) * (a - u) + (b - y) * (b - v) < 0:
                through.append({"edge": edge, "node": key})
    return {"crossings": crossings, "through_nodes": through}


def audit(ref):
    commit = git("rev-parse", "--verify", "--end-of-options", ref + "^{commit}").decode().strip()
    chapters, nodes = inventory(commit)
    graph = {k: q["requires"] for k, q in nodes.items()}
    edges = [(parent, k) for k, parents in graph.items() for parent in parents]
    for parent, child in edges:
        need(parent in nodes, f"Missing prerequisite {parent} for {child}")
        nodes[parent]["opens"].append(child)
    for k in TopologicalSorter(graph).static_order():
        nodes[k]["depth"] = max((nodes[p]["depth"] + 1 for p in graph[k]), default=0)
    for cid, chapter in chapters.items():
        local = {k: q for k, q in nodes.items() if q["chapter"] == cid}
        chapter.update(geometry(local, [(a, b) for a, b in edges if a in local and b in local]))

    authored = [q for q in nodes.values() if q["chapter"] != "supply_shelf"]
    shelf = [q for q in nodes.values() if q["chapter"] == "supply_shelf"]
    stats = {"nodes": len(nodes), "edges": len(edges), "authored": len(authored),
             "tasks": sum(len(q["tasks"]) for q in nodes.values()),
             "rewards": sum(len(q.get("rewards", [])) for q in nodes.values()),
             "journal_entries": sum(q["journal"] is not None for q in nodes.values()),
             "authored_roots": sum(not q["requires"] for q in authored),
             "authored_leaves": sum(not q["opens"] for q in authored),
             "authored_optional": sum(q.get("optional", False) for q in authored),
             "max_depth": max(q["depth"] for q in authored),
             "shelf_cards": len(shelf), "invisible": sum(q.get("invisible", False) for q in shelf),
             "offers": sum(k.startswith("supply_shelf.offer.") for k in nodes),
             "crossings": sum(len(c["crossings"]) for c in chapters.values()),
             "through_nodes": sum(len(c["through_nodes"]) for c in chapters.values()),
             "cross_chapter": [(a, b) for a, b in edges if nodes[a]["chapter"] != nodes[b]["chapter"]]}
    return {"commit": commit, "stats": stats, "chapters": chapters, "nodes": nodes}


def compare(before, after):
    """Check the compatibility contract for opening routes, allowing new cards."""
    def journal_conditions(page):
        return page["requires"] if page is not None else None

    def ancestors(nodes):
        result = {}
        for key in sorted(nodes, key=lambda k: nodes[k]["depth"]):
            parents = nodes[key]["requires"]
            result[key] = set(parents).union(*(result[p] for p in parents))
        return result

    for cid, chapter in before["chapters"].items():
        need(after["chapters"].get(cid, {}).get("id") == chapter["id"], f"Lost chapter identity: {cid}")
    old, new = before["nodes"], after["nodes"]
    prior, current = ancestors(old), ancestors(new)
    changed, moved = [], []
    for key, card in old.items():
        need(key in new, f"Removed card: {key}")
        other = new[key]
        for field in ("id", "chapter", "tasks", "rewards", "reward_keys", "optional", "invisible",
                      "stock", "facts"):
            need(card.get(field) == other.get(field), f"{key}: changed {field}")
        need(journal_conditions(card["journal"]) == journal_conditions(other["journal"]),
             f"{key}: journal conditions changed")
        extra = current[key] - prior[key]
        need(not extra, f"{key}: added prerequisites {sorted(extra)}")
        if card["requires"] != other["requires"]:
            changed.append({"card": key, "before": card["requires"], "after": other["requires"]})
        if (card["x"], card["y"]) != (other["x"], other["y"]):
            moved.append(key)
    return {"base": before["commit"], "preserved": len(old), "added": sorted(new.keys() - old.keys()),
            "prerequisite_changes": changed, "moved": moved}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--ref", default="HEAD")
    parser.add_argument("--preserve-from", metavar="BASE", help="check compatibility with a prior revision")
    args = parser.parse_args()
    try:
        report = audit(args.ref)
        if args.preserve_from:
            report["comparison"] = compare(audit(args.preserve_from), report)
        sys.stdout.buffer.write(dump(report))
    except (ValueError, subprocess.CalledProcessError) as error:
        raise SystemExit(str(error)) from error
