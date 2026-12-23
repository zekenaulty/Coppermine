"""#504: sort every block and item texture of the game, Create and Coppermine into what makes it.

python scripts/art/catalog.py [--out art-and-assets/copper-canvas/plans/full] [--report CSV]

Every texture ends up in exactly one place:
  object    painted from a description: the block or item named after it owns it, or (no such owner) the texture is
            its own object. One plan entry per object; its description says each face's kind.
  recolor   a colour or material variant of another texture with the same cut-out and pattern (wool, concrete,
            stained glass, planks across woods, Create's stone palettes, copper as it weathers). Rebuilt at pack
            time from the painted base.
  derive    a texture a mod composes from pieces of another (Create's *_connected sheets). Rebuilt at pack time.
  animated  frames with an .mcmeta: waits for the animation profile, left to the game until then.
Writes one plan per namespace and folder (minecraft-block.json, ...) and prints the counts. Plans hold object
entries only, so sheets and layouts are chosen afterwards, once each object's description gives its kind.
"""
from __future__ import annotations

import argparse
import csv
import json
import re
import sys
from collections import Counter, defaultdict
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import copper_canvas  # noqa: E402
from art_descriptions import faces_of  # noqa: E402

NAMESPACES = ("minecraft", "create", "coppermine")
FOLDERS = ("block", "item")
DYES = ["white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray", "light_gray", "cyan", "purple",
        "blue", "brown", "green", "red", "black"]
WOODS = ["oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak", "bamboo",
         "crimson", "warped"]
STONES = ["andesite", "asurine", "calcite", "crimsite", "deepslate", "diorite", "dripstone", "granite", "limestone",
          "ochrum", "scorchia", "scoria", "tuff", "veridium"]
OXIDATION = ["exposed", "weathered", "oxidized"]
# Variant words, base first. Stone types only inside Create's palettes: the game's own stones differ in pattern.
GROUPS = [("dye", DYES, None), ("wood", WOODS, None), ("stone", STONES, "palettes/stone_types/")]
ALWAYS = {"#_planks"}  # boards differ in grain from wood to wood but share a layout: recolouring reads right
DERIVED = re.compile(r"_connected$")


def all_textures(sources):
    found = []
    for name in sources.index:
        parts = name.split("/")
        if len(parts) > 3 and parts[0] == "assets" and parts[1] in NAMESPACES and parts[2] == "textures" \
                and parts[3] in FOLDERS and name.endswith(".png"):
            found.append(f"{parts[1]}:{'/'.join(parts[3:])[:-4]}")
    return sorted(found)


def variant(texture):
    """(group, key, word) when a texture's name holds a variant word; key is the name with that word as #."""
    namespace, path = texture.split(":", 1)
    parent, stem = path.rsplit("/", 1)
    tokens = stem.split("_")
    for group, words, where in GROUPS:
        if where and where not in path:
            continue
        for word in sorted(words, key=len, reverse=True):  # light_blue before blue, dark_oak before oak
            w = word.split("_")
            for i in range(len(tokens) - len(w) + 1):
                if tokens[i:i + len(w)] == w:
                    return group, f"{namespace}:{parent}/" + "_".join(tokens[:i] + ["#"] + tokens[i + len(w):]), word
    for word in OXIDATION:
        if word in tokens:
            rest = [t for t in tokens if t != word]
            return "copper", f"{namespace}:{parent}/" + "_".join(rest), word
    return None


def similar(sources, base, member, key):
    """Same size and cut-out, and the same pattern of light and dark (or a layout recolouring is known to suit)."""
    a, b = sources.image(base).convert("RGBA"), sources.image(member).convert("RGBA")
    if a.size != b.size:
        return False
    pa, pb = np.asarray(a, dtype=np.float64), np.asarray(b, dtype=np.float64)
    if ((pa[..., 3] >= 128) == (pb[..., 3] >= 128)).mean() < 0.97:
        return False
    if key.split("/")[-1] in ALWAYS:
        return True
    solid = (pa[..., 3] >= 128) & (pb[..., 3] >= 128)
    la, lb = pa[..., :3].mean(axis=-1)[solid], pb[..., :3].mean(axis=-1)[solid]
    if la.size < 8 or la.std() < 1 or lb.std() < 1:
        return la.size >= 8  # a flat texture (concrete) has no pattern to disagree with
    return float(np.corrcoef(la, lb)[0, 1]) >= 0.6


def recolors(sources, textures, animated):
    """{member: base} for variant families with a base and at least two other members that match it."""
    families = defaultdict(dict)
    for texture in textures:
        found = variant(texture)
        if found and texture not in animated and not DERIVED.search(texture):  # connected sheets are derived
            group, key, word = found
            families[(group, key)][word] = texture
    result = {}
    for (group, key), members in families.items():
        if group == "copper":
            plain = key.replace("_#", "").replace("#_", "").replace("#", "")
            base = next((t for t in (plain, plain + "_block") if t in textures and t not in animated), None)
        else:
            first = {"dye": "white", "wood": "oak", "stone": "andesite"}[group]
            base = members.get(first)
        others = {word: t for word, t in members.items() if t != base}
        if base is None or len(others) < 2:
            continue
        for texture in others.values():
            if similar(sources, base, texture, key):
                result[texture] = base
    return result


def derived(textures, animated):
    found = {}
    for texture in textures:
        if DERIVED.search(texture) and texture not in animated:
            base = DERIVED.sub("", texture)
            if base in textures:
                found[texture] = base
    return found


def assets(sources, namespace):
    """Block assets (from blockstates), then items (from item models), as namespace:block/NAME and :item/NAME."""
    blocks, items = [], []
    for name in sources.index:
        for prefix, into, kind in ((f"assets/{namespace}/blockstates/", blocks, "block"),
                                   (f"assets/{namespace}/models/item/", items, "item")):
            if name.startswith(prefix) and name.endswith(".json"):
                into.append(f"{namespace}:{kind}/{name[len(prefix):-5]}")
    return sorted(blocks) + sorted(items)


def catalogue(sources):
    textures = all_textures(sources)
    known = set(textures)
    animated = {t for t in textures if copper_canvas.animated(t, sources)}
    recolored = recolors(sources, known, animated)
    composed = derived(known, animated)
    taken = set(animated) | set(recolored) | set(composed)
    owner, objects = {}, defaultdict(list)
    for namespace in NAMESPACES:
        for asset in assets(sources, namespace):
            own, _ = faces_of(sources, asset)
            mine = [t for t in own if t in known and t not in taken and t not in owner]
            for texture in mine:
                owner[texture] = asset
            if mine:
                objects[asset] = mine
    for texture in textures:  # nothing is named after these: each is its own object
        if texture not in taken and texture not in owner:
            owner[texture] = texture
            objects[texture] = [texture]
    return {"textures": textures, "animated": animated, "recolor": recolored, "derive": composed,
            "owner": owner, "objects": objects}


def write_plans(found, out):
    out = Path(out)
    out.mkdir(parents=True, exist_ok=True)
    plans = defaultdict(list)
    for asset in sorted(found["objects"]):
        namespace, path = asset.split(":", 1)
        plans[f"{namespace}-{path.split('/')[0]}"].append({"object": asset})
    for kind in ("recolor", "derive"):
        for target, base in sorted(found[kind].items()):
            namespace, path = target.split(":", 1)
            plans[f"{namespace}-{path.split('/')[0]}"].append({"target": target, "kind": kind, "from": base})
    for name, jobs in sorted(plans.items()):
        about = (f"Every {name.replace('-', ' ')} texture (#504 full pack), written by scripts/art/catalog.py. "
                 "Object entries are painted from their descriptions; recolor and derive entries are rebuilt at "
                 "pack time.")
        (out / f"{name}.json").write_text(json.dumps({"about": about, "jobs": jobs}, indent=1) + "\n",
                                          encoding="utf-8")
    return sorted(plans)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--out", default="art-and-assets/copper-canvas/plans/full")
    parser.add_argument("--report", help="CSV of every texture and what makes it")
    args = parser.parse_args()
    found = catalogue(copper_canvas.Sources())
    names = write_plans(found, args.out)
    counts = Counter()
    rows = []
    for texture in found["textures"]:
        namespace, path = texture.split(":", 1)
        where = f"{namespace}:{path.split('/')[0]}"
        if texture in found["animated"]:
            what, by = "animated", ""
        elif texture in found["recolor"]:
            what, by = "recolor", found["recolor"][texture]
        elif texture in found["derive"]:
            what, by = "derive", found["derive"][texture]
        else:
            what, by = "object", found["owner"][texture]
        counts[(where, what)] += 1
        rows.append([texture, what, by])
    if args.report:
        with open(args.report, "w", newline="", encoding="utf-8") as handle:
            csv.writer(handle).writerows([["texture", "made by", "from"]] + rows)
    for where in sorted({w for w, _ in counts}):
        print(f"{where:18s} " + "  ".join(f"{what} {counts[(where, what)]}"
                                           for what in ("object", "recolor", "derive", "animated")))
    print(f"{len(found['objects'])} objects to describe; plans: {', '.join(names)}")


if __name__ == "__main__":
    main()
