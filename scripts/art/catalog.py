"""#504: sort every block and item texture of the game, Create and Coppermine into what makes it.

python scripts/art/catalog.py [--out art-and-assets/copper-canvas/plans/full] [--report CSV]

Every texture ends up in exactly one place:
  object    painted from a description: the block or item named after it owns it, or (no such owner) the texture is
            its own object. One plan entry per object; its description says each face's kind.
  recolor   a colour or material variant of another texture with the same cut-out and pattern (wool, concrete,
            stained glass, planks across woods, Create's stone palettes, copper as it weathers). Rebuilt at pack
            time from the painted base.
  derive    a texture a mod composes from pieces of another (Create's *_connected sheets). Rebuilt at pack time.
  animated  frames with an .mcmeta that no method covers yet (notes/animation-plan.md): left to the game until then.
            Fixed-light and frame-sheet textures are objects (painted from their first frame, or frame by frame on
            sheets); rolled machine faces are derived.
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
from art import entity_uv, facesheet  # noqa: E402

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
    # A fixed-light texture (copper_canvas.LIGHT_FRAMES) is painted from its first frame like a still one; a running
    # machine's drum (copper_canvas.ROLL_FRAMES) is built at pack time from its idle face's painting.
    rolled = {t: base for t, base in {**copper_canvas.ROLL_FRAMES, **copper_canvas.LIT_FROM}.items()
              if t in known and base in known}
    animated = {t for t in textures if copper_canvas.animated(t, sources) and t not in rolled
                and t not in copper_canvas.LIGHT_FRAMES and t not in copper_canvas.FRAME_SHEETS}
    recolored = recolors(sources, known, animated)
    composed = {**derived(known, animated), **rolled}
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
    standalone = set()
    for texture in textures:  # nothing is named after these: each is its own object
        if texture not in taken and texture not in owner:
            owner[texture] = texture
            objects[texture] = [texture]
            standalone.add(texture)
    return {"textures": textures, "animated": animated, "recolor": recolored, "derive": composed,
            "owner": owner, "objects": objects, "standalone": standalone}


def write_plans(found, out):
    out = Path(out)
    out.mkdir(parents=True, exist_ok=True)
    plans = defaultdict(list)
    for asset in sorted(found["objects"]):
        namespace, path = asset.split(":", 1)
        # A standalone object is a texture no block or item is named after: no block of its name can be placed.
        plans[f"{namespace}-{path.split('/')[0]}"].append(
            {"object": asset, "standalone": True} if asset in found.get("standalone", ()) else {"object": asset})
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


# The layout comparison on #504 (docs/evidence/canvas-layouts): these paint alone, everything else on 3x3 sheets.
INDIVIDUAL_FAMILIES = {"architecture.planks", "architecture.masonry", "architecture.doors", "terrain.ore", "flora.wood",
                       "terrain.rock", "terrain.soil", "terrain.loose"}
INDIVIDUAL_KINDS = {"door", "layout", "overlay", "panorama", "face"}
SHEET_LAYOUT = {"grid": "3x3", "canvas": "2048x2048"}
# Cut-out sprites seen in the world, painted on a transparent ground and cut to their own outline (#504: wheat
# showed its painted ground as a blur inside the game's blocky cut-out).
SPRITE_FAMILIES = ("flora.plants",)
# A sprite is a cut-out drawn whole on a flat card (a cross, a crop, an icon). A texture a model maps in small pieces
# (cocoa pods, turtle eggs, small dripleaf, potted azalea) is a layout, and a shape that nearly fills its box (the
# azalea and cactus sides, the sunflower's head, a lily pad) is a face: painted as one free subject, both moved off
# the game's shape in the full plant run.
SPRITE_FILL = 0.8
NOT_SPRITES = {
    "minecraft:block/potted_azalea_bush_plant",  # the bush above its pot: as a sprite it painted its own pot
    "minecraft:block/potted_flowering_azalea_bush_plant",
}


def sprite_shaped(target, source, sources):
    """Whether TARGET, of family flora.plants and kind silhouette, paints as a sprite (see SPRITE_FILL)."""
    if target in NOT_SPRITES:
        return False
    for _, _, uv in sources.uses(target.split(":", 1)[0]).get(target, []):
        if abs(uv[2] - uv[0]) < 16 and abs(uv[3] - uv[1]) < 16:
            return False
    solid = np.asarray(source.convert("RGBA"))[: source.width, :, 3] >= 128
    if not solid.any():
        return False
    ys, xs = np.nonzero(solid)
    return solid.sum() / ((ys.max() - ys.min() + 1) * (xs.max() - xs.min() + 1)) < SPRITE_FILL


def model_drawn(sources):
    """Item textures that model parts draw with explicit UVs (Create's wrench, the spyglass model, package skins):
    texture sheets folded around a 3D model, so they paint guided from their own layout, never as an icon."""
    found = set()
    for namespace in sorted({name.split("/")[1] for name in sources.index if name.startswith("assets/")}):
        found |= {t for t in sources.uses(namespace) if ":item/" in t}
    return found


def production(plans, out, art, sources):
    """Paint plans from catalogue plans and descriptions: one entry per texture, individual or on a sheet of nine
    textures that share a family and kind. Undescribed objects are listed and left out. Recolor and derive entries
    are carried over. Returns {plan name: (individual, on sheets, undescribed)}."""
    out = Path(out)
    out.mkdir(parents=True, exist_ok=True)
    summary = {}
    drawn = model_drawn(sources)
    rigs = None
    twins = copper_canvas.twins()
    for path in sorted(Path(p) for p in plans):
        jobs = json.loads(path.read_text(encoding="utf-8"))["jobs"]
        alone, grouped, missing, carried, twinned = [], defaultdict(list), [], [], []
        for job in jobs:
            if "object" not in job:
                carried.append(job)
                continue
            record = art.record(job["object"])
            if record is None:
                missing.append(job["object"])
                continue
            for entry in art.entries(job["object"]):
                if entry["target"] in twins:  # painted as its pixel-identical twin (twins.json)
                    twinned.append(entry["target"])
                    continue
                if entry["kind"] == "silhouette" and entry["target"] in drawn:
                    entry = dict(entry, kind="guided")  # a 3D model's texture sheet, not an inventory icon
                source = sources.image(entry["target"])
                if entity_uv.is_entity(entry["target"]):
                    # An entity skin: its face legend comes from the game's traced model, and a layer (a villager's
                    # biome clothes, profession, badge) takes its base skin's painting as style anchor.
                    rigs = rigs if rigs is not None else entity_uv.load()
                    extras = entity_uv.plan_extras(entry["target"], source.convert("RGBA"), rigs)
                    if extras and not extras.get("boxes"):
                        # No model face lands on a painted pixel: an empty legend (or face sheet) paints nothing, so
                        # the texture is painted whole as a guided face, keeping only its anchors.
                        extras = {k: v for k, v in extras.items() if k != "boxes"}
                    entry = dict(entry, kind="guided", **(extras or {}))
                    faces = facesheet.faces(extras["boxes"], source) if extras and extras.get("boxes") else []
                    covered = sum((f[1][2] - f[1][0]) * (f[1][3] - f[1][1]) for f in faces) / (source.width * source.height)
                    if faces and len(faces) <= FACESHEET_FACES and covered < FACESHEET_COVER:
                        entry["facesheet"] = True
                if (entry["kind"] == "silhouette" and record["family"] in SPRITE_FAMILIES
                        and sprite_shaped(entry["target"], source, sources)):
                    entry["sprite"] = True
                # A sprite is asked for alone: on a sheet with a transparent ground the model composed its own sheet
                # and moved the subjects off their cells (the wheat pilot, #504).
                if (record["family"] in INDIVIDUAL_FAMILIES or entry["kind"] in INDIVIDUAL_KINDS or entry.get("individual")
                        or entry.get("sprite")
                        or entry.get("regions") or entry.get("boxes") or entry.get("anchors")
                        or entity_uv.is_entity(entry["target"])  # a skin is never cut from a shared sheet
                        or source.width != source.height):
                    alone.append(entry)
                else:
                    grouped[(record["family"], entry["kind"])].append(entry)
        sheets = []
        for (family, kind), entries in sorted(grouped.items()):
            entries.sort(key=lambda e: e["target"])
            for start in range(0, len(entries), 9):
                name = f"{path.stem}-{family}-{kind}-{start // 9 + 1:03d}"
                sheets += [dict(e, sheet=name, **SHEET_LAYOUT) for e in entries[start:start + 9]]
        about = (f"Paint plan for {path.stem} (#504 full pack), written by scripts/art/catalog.py --paint from "
                 f"{path.name} and the descriptions: {len(alone)} individual, {len(sheets)} on 3x3 sheets of 2048, "
                 f"{len(missing)} objects not yet described. Rerun it after description changes; sheet cells whose "
                 f"words and guide are unchanged stay painted whatever sheet they move to.")
        listing = {"about": about, "undescribed": missing}
        if twinned:
            listing["twins"] = {target: twins[target] for target in sorted(twinned)}
        (out / path.name).write_text(json.dumps(dict(listing, jobs=alone + sheets + carried), indent=1) + "\n",
                                     encoding="utf-8")
        summary[path.stem] = (len(alone), len(sheets), len(missing))
    return summary


# Entity textures with a full plan so far (#504, entity phase): villagers and their kin first.
# A layer painting this few faces (a villager's level badge) is painted from a Skin Lab-style face-work sheet, which
# gives its few pixels about three times the room. Layers that wrap the body (robes, aprons, whole skins) stay in place,
# where the model sees how a garment runs from face to face: the #504 A/B lost a desert sash's front on the sheet.
FACESHEET_FACES = 2
# ... and only while those faces cover less than this share of the texture: a face that fills its texture (a pottery
# pattern) is painted in place, since on the sheet's dark ground its own background came back black.
FACESHEET_COVER = 0.5
ENTITY_SCOPE = ("entity/villager/", "entity/zombie_villager/", "entity/wandering_trader",
                # the common mobs (#504, Dec 23); creeper_armor, the charged creeper's scrolling energy, stays the game's
                "entity/cow/", "entity/pig/", "entity/sheep/", "entity/chicken", "entity/zombie/", "entity/skeleton/",
                "entity/creeper/creeper.", "entity/spider/", "entity/spider_eyes",
                # block entities (#504, Dec 23)
                "entity/chest/", "entity/signs/", "entity/bed/", "entity/bell/", "entity/shulker/shulker",
                "entity/decorated_pot/", "entity/conduit/", "entity/banner_base",
                # every other mob and the bosses (#504, Dec 25)
                "entity/horse/", "entity/wolf/", "entity/llama/", "entity/cat/", "entity/rabbit/", "entity/panda/",
                "entity/parrot/", "entity/bee/", "entity/axolotl/", "entity/fox/", "entity/frog/", "entity/tadpole/",
                "entity/turtle/", "entity/goat/", "entity/camel/", "entity/sniffer/", "entity/armadillo.",
                "entity/bear/", "entity/allay/", "entity/dolphin.", "entity/squid/", "entity/fish/", "entity/bat.",
                "entity/strider/", "entity/illager/", "entity/witch.", "entity/enderman/", "entity/slime/",
                "entity/ghast/", "entity/blaze.", "entity/guardian.", "entity/guardian_elder.", "entity/phantom.",
                "entity/phantom_eyes.", "entity/silverfish.", "entity/endermite.", "entity/piglin/", "entity/hoglin/",
                "entity/breeze/", "entity/warden/", "entity/snow_golem.", "entity/iron_golem/iron_golem_crackiness",
                "entity/enderdragon/", "entity/wither/", "entity/end_crystal/")
# Entity textures outside textures/entity/ (or outside the scope) that a vanilla model draws: Lootr's loot chests,
# shulker and pot (entity_uv.DRAWN_AS). The "old" look Lootr offers as an option is left as it is.
ENTITY_EXTRA = tuple(entity_uv.DRAWN_AS)
# Inside the scope but not painted: the conduit's break particle (a particle) and its wind (an animated strip); the
# scrolling energy of the wither's armour and the breeze's wind, the end crystal's beam and the dragon's death
# dissolve (effect textures the game scrolls or masks); the bee's stinger and the dragon's fireball (billboards).
ENTITY_SKIP = ("entity/conduit/break_particle", "entity/conduit/wind", "entity/wither/wither_armor",
               "entity/breeze/breeze_wind", "entity/end_crystal/end_crystal_beam", "entity/enderdragon/dragon_exploding",
               "entity/bee/bee_stinger", "entity/enderdragon/dragon_fireball")
# Colour and wood variants of a block entity built from one painting by a recolour (as the pack's planks are from
# oak): only the base is painted. Beds and shulker boxes recolour only what the dye changes (guides.recolor masked),
# and so do a llama's carpets.
ENTITY_RECOLOR = ("minecraft:entity/bed/#", "minecraft:entity/shulker/shulker_#", "minecraft:entity/signs/#",
                  "minecraft:entity/signs/hanging/#", "minecraft:entity/llama/decor/#")
# The trapped chest is the plain chest with a red trim (14 to 28 texels differ): a dye of it, so the two match and the
# latch stays the plain chest's (painted on its own, the trapped chest's latch came out black). The wither's
# invulnerable glow and the cold strider are the same skins in other colours.
ENTITY_RECOLOR_EXTRA = {"minecraft:entity/shulker/shulker": "minecraft:entity/shulker/shulker_white",
                        "minecraft:entity/chest/trapped": "minecraft:entity/chest/normal",
                        "minecraft:entity/chest/trapped_left": "minecraft:entity/chest/normal_left",
                        "minecraft:entity/chest/trapped_right": "minecraft:entity/chest/normal_right",
                        "minecraft:entity/wither/wither_invulnerable": "minecraft:entity/wither/wither",
                        "minecraft:entity/strider/strider_cold": "minecraft:entity/strider/strider"}

# A mob's states that change only a few of its skin's texels (tame and angry eyes, a sleeping fox, a panda's moods,
# a bee's anger and pollen, a ghast's open mouth): built from the base's painting by guides.state_variant, which
# moves the painting's colour only where the game's texels change, so the states match exactly and cost nothing.
WOLF_COATS = ("wolf", "wolf_ashen", "wolf_black", "wolf_chestnut", "wolf_rusty", "wolf_snowy", "wolf_spotted",
              "wolf_striped", "wolf_woods")
ENTITY_STATE = {f"minecraft:entity/wolf/{coat}_{state}": f"minecraft:entity/wolf/{coat}"
                for coat in WOLF_COATS for state in ("tame", "angry")}
ENTITY_STATE.update({
    "minecraft:entity/fox/fox_sleep": "minecraft:entity/fox/fox",
    "minecraft:entity/fox/snow_fox_sleep": "minecraft:entity/fox/snow_fox",
    **{f"minecraft:entity/panda/{mood}_panda": "minecraft:entity/panda/panda"
       for mood in ("lazy", "worried", "aggressive", "playful", "weak")},
    "minecraft:entity/bee/bee_angry": "minecraft:entity/bee/bee",
    "minecraft:entity/bee/bee_nectar": "minecraft:entity/bee/bee",
    "minecraft:entity/bee/bee_angry_nectar": "minecraft:entity/bee/bee",
    "minecraft:entity/ghast/ghast_shooting": "minecraft:entity/ghast/ghast",
    "minecraft:entity/illager/vex_charging": "minecraft:entity/illager/vex",
    "minecraft:entity/rabbit/caerbannog": "minecraft:entity/rabbit/white"})


# Rebuilt texel by texel from another painting with the same palette (guides.derive) instead of painted: the miner
# pottery pattern came back six times as a lone pickaxe on black, whatever its words or anchor; every pattern shares
# one palette, and the shelter's arch on a stem is nearly its shape.
ENTITY_DERIVE = {"minecraft:entity/decorated_pot/miner_pottery_pattern":
                 "minecraft:entity/decorated_pot/shelter_pottery_pattern"}


def entity_plans(sources, out, scope=ENTITY_SCOPE):
    """Write {namespace}-entity.json full plans: one object entry per entity texture in SCOPE (path prefixes under
    textures/). Each texture is its own object: a skin, a clothing layer or a badge. Returns the plan names."""
    found = defaultdict(list)
    for name in sorted(sources.index):
        parts = name.split("/")
        if not name.endswith(".png") or len(parts) < 4 or parts[0] != "assets" or parts[2] != "textures":
            continue
        namespace, path = name[len("assets/"):-len(".png")].split("/textures/", 1)
        if not path.startswith("entity/") and f"{namespace}:{path}" not in ENTITY_EXTRA:
            continue
        if ((path.startswith(scope) or (path + ".").startswith(scope)) and not path.startswith(ENTITY_SKIP)) \
                or f"{namespace}:{path}" in ENTITY_EXTRA:
            found[namespace].append({"object": f"{namespace}:{path}"})
    for namespace, jobs in found.items():
        names = {job["object"] for job in jobs}
        recolors = {}
        for texture in sorted(names):
            hit = variant(texture) if "/" in texture.split(":", 1)[1] else None
            if hit and hit[1] in ENTITY_RECOLOR:
                base = hit[1].replace("#", {"dye": "white", "wood": "oak"}[hit[0]])
                if base != texture and base in names:
                    recolors[texture] = base
        recolors.update({t: b for t, b in ENTITY_RECOLOR_EXTRA.items() if t in names and b in names})
        derives = {t: b for t, b in ENTITY_DERIVE.items() if t in names and b in names}
        states = {t: b for t, b in ENTITY_STATE.items() if t in names and b in names}
        jobs[:] = [job for job in jobs if job["object"] not in recolors and job["object"] not in derives
                   and job["object"] not in states]
        jobs += [{"target": t, "kind": "recolor", "from": b} for t, b in sorted(recolors.items())]
        jobs += [{"target": t, "kind": "derive", "from": b} for t, b in sorted(derives.items())]
        jobs += [{"target": t, "kind": "state", "from": b} for t, b in sorted(states.items())]
    for namespace, jobs in sorted(found.items()):
        about = (f"Entity textures of {namespace} in the #504 entity phase so far ({', '.join(s.rstrip('.') for s in scope)}), written by "
                 "scripts/art/catalog.py --entities. Each is painted from its description with the face legend of the "
                 "game model that draws it (entity_uv.py).")
        (Path(out) / f"{namespace}-entity.json").write_text(json.dumps({"about": about, "jobs": jobs}, indent=1) + "\n",
                                                           encoding="utf-8")
    return [f"{n}-entity" for n in sorted(found)]


def alternate_plan(out, art, spec_path=None):
    """The paint plan for the weighted alternatives in alternates.json: each paints its texture's guide again with
    the texture's present painting as style anchor and its own variant words, saved under its own name. Returns the
    number of jobs, or 0 (and writes nothing) when alternates.json is absent."""
    spec_path = Path(spec_path or copper_canvas.ALTERNATES)
    if not spec_path.is_file():
        return 0
    jobs = []
    for texture, entry in json.loads(spec_path.read_text(encoding="utf-8")).items():
        if texture.startswith("_"):
            continue
        base = next(e for e in art.entries(texture) if e["target"] == texture)
        jobs += [dict(base, variant=alt["variant"], save_as=alt["name"], anchors=[texture], individual=True)
                 for alt in entry["alternates"]]
    about = ("Weighted alternatives from alternates.json (#504 pilot), written by catalog.py --paint: each paints the "
             "texture's guide again with its present painting as style anchor and its own words, saved under its own name.")
    Path(out).mkdir(parents=True, exist_ok=True)
    (Path(out) / "alternates.json").write_text(json.dumps({"about": about, "jobs": jobs}, indent=1) + "\n", encoding="utf-8")
    return len(jobs)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--out", default="art-and-assets/copper-canvas/plans/full")
    parser.add_argument("--report", help="CSV of every texture and what makes it")
    parser.add_argument("--entities", action="store_true", help="instead: write the entity full plans for "
                        "ENTITY_SCOPE into --out")
    parser.add_argument("--paint", metavar="DIR", help="instead: write paint plans to DIR from the catalogue plans in "
                        "--out and the descriptions (individual or on 3x3 sheets, by family)")
    args = parser.parse_args()
    if args.entities:
        print("wrote", ", ".join(entity_plans(copper_canvas.Sources(), args.out)))
        return
    if args.paint:
        from art.descriptions import Art
        art = Art(copper_canvas.ART)
        summary = production(sorted(Path(args.out).glob("*.json")), args.paint, art, copper_canvas.Sources())
        for name, (alone, sheet, missing) in summary.items():
            print(f"{name:18s} individual {alone:4d}  on sheets {sheet:4d} ({-(-sheet // 9)} requests)  "
                  f"undescribed {missing}")
        print(f"{'alternates':18s} individual {alternate_plan(args.paint, art):4d}")
        return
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
