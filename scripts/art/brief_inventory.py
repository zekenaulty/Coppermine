"""Join the live provider inventory, editable briefs, producer mappings and a built edition (#506).

Run python scripts/art/brief_inventory.py --pack PATH.zip --out NEW.csv. Read-only apart from
the new CSV. No discovery, purchases, image generation, approval changes or readiness decisions.
"""
import argparse
from collections import Counter, defaultdict
import csv
import hashlib
import json
from pathlib import Path
import sys
from zipfile import ZipFile

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import copper_canvas as cc  # noqa: E402
from art import canvas, coverage, review_ledger  # noqa: E402
from canvas_build import CLIENT_SHA256  # noqa: E402

# Keep the kit bounded. A new sprite in the station folder is a gap until it joins the producer.
# The parity test imports the drawing tool so the report can read names without drawing the kit.
STATION = frozenset("""
    frame panel slot slot_disabled ghost_slot progress_background progress_fill
    button button_highlighted button_disabled button_primary button_primary_highlighted
    button_selected button_selected_highlighted button_selected_disabled button_danger button_danger_highlighted
    paper wash well rule cover board tile tile_on scroll_track scroll_track_highlighted scroll_grip
    scroll_grip_disabled scroll_thumb scroll_thumb_highlighted scroll_thumb_pressed scroll_thumb_disabled
""".split())


def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def check_inputs(client, cache, lock, library):
    """Don't silently lose a namespace because this checkout lacks its JARs or artwork."""
    if digest(client) != CLIENT_SHA256:
        raise ValueError("Expected the locked Minecraft client")
    mods = json.loads(lock.read_bytes())["mods"]
    expected = {row["filename"]: row["sha256"] for row in mods}
    if not expected or len(expected) != len(mods) or expected != {p.name: digest(p) for p in cache.glob("*.jar")}:
        raise ValueError("Mod cache must match the lock, including the exact set of JARs")
    if not (library.root / "masters").is_dir():
        raise ValueError("Expected the artwork library in COPPER_CANVAS")
    for name in ("derived.json", "recolored.json", "states.json"):
        if not isinstance(json.loads((library.root / name).read_bytes()), dict):
            raise ValueError(f"Invalid mapping in {name}")


def atlas_sources(client, cache, resources):
    """Atlas files with matching paths contribute across providers. Read each before the index collapses them."""
    for jar in [client, *sorted(cache.glob("*.jar"))]:
        with ZipFile(jar) as archive:
            for path in archive.namelist():
                if path.startswith("assets/") and path.split("/")[2:3] == ["atlases"] and path.endswith(".json"):
                    yield from json.loads(archive.read(path).decode("utf-8-sig"))["sources"]
    for path in (resources / "assets").glob("*/atlases/**/*.json"):
        yield from json.loads(path.read_text(encoding="utf-8-sig"))["sources"]


def sprite_inputs(atlas):
    """Known recipe inputs only. A whole-directory atlas entry is not a model reference."""
    def canonical(name):
        return name if ":" in name else "minecraft:" + name

    found = defaultdict(set)
    for rule in atlas:
        kind = rule["type"].split(":")[-1]
        if kind == "single" and "sprite" in rule:
            found[canonical(rule["sprite"])].add(canonical(rule["resource"]))
        if kind == "paletted_permutations":
            for name in map(canonical, rule["textures"]):
                for suffix, dye in rule["permutations"].items():
                    sprite = name + rule.get("separator", "_") + suffix
                    found[sprite].update((name, canonical(rule["palette_key"]), canonical(dye)))
    return found


def model_users(sources, atlas):
    """Conservative model references, including parent slots and element faces. No runtime inference."""
    direct, indirect = defaultdict(set), defaultdict(set)
    aliases = sprite_inputs(atlas)
    for path in sorted(sources.index):
        parts = path.split("/", 3)
        if len(parts) == 4 and parts[2] == "models" and path.endswith(".json"):
            model = f"{parts[1]}:{parts[3][:-5]}"
            for sprite in sources.sprites_of_model(model):
                if sources.has(sprite):
                    direct[sprite].add(model)
                for texture in aliases.get(sprite, ()):
                    if sprite != texture:
                        indirect[texture].add(model)
    return direct, indirect


def particle_users(sources):
    """A particle definition may reuse another namespace's sequence."""
    users = defaultdict(set)
    for path in sources.index:
        parts = path.split("/", 3)
        if len(parts) == 4 and parts[2] == "particles" and path.endswith(".json"):
            definition = f"{parts[1]}:{parts[3][:-5]}"
            for texture in sources.json(definition, "particles").get("textures", []):
                namespace, _, name = texture.rpartition(":")
                users[f"{namespace or 'minecraft'}:particle/{name}"].add(definition)
    return users


def brief_users(art):
    shared, links, keeps = defaultdict(set), {}, set()
    for record, _ in art.records():
        for texture in record.get("shared", []):
            shared[texture].add(record["asset"])
        for texture, face in record["faces"].items():
            if face.get("linked"):
                links[texture] = face["linked"]
            if face.get("keep_original"):
                keeps.add(texture)
    return shared, links, keeps


def font_users(game, pack):
    """Each bitmap's referring definitions. Resource packs can add providers ahead of the original ones."""
    found = defaultdict(set)
    for tree in (game, pack):
        for path in tree.files:
            if path.split("/")[2] != "font" or not path.endswith(".json"):
                continue
            for provider in json.loads(tree.read(path).decode("utf-8-sig"))["providers"]:
                if provider["type"].split(":")[-1] == "bitmap":
                    name = provider["file"].removesuffix(".png")
                    found[name if ":" in name else "minecraft:" + name].add(coverage.resource(path))
    return found


def inheritance(library, root, sources):
    """Possible bases for a full build. Respect direct-master precedence only where the producer does."""
    bases = review_ledger.inheritance(library, root)
    fire, potion = cc.fire_family, cc.potion_fluid
    conditional = {**fire.SOUL_FROM, fire.CAMPFIRE: fire.FIRE, fire.SOUL_CAMPFIRE: fire.CAMPFIRE,
                   potion.POTION: potion.WATER}
    bases.update(conditional)
    conditional.update(cc.twins(root / "twins.json"))
    for filename in ("recolored.json", "states.json"):
        path = library.root / filename
        if path.is_file():
            conditional.update(json.loads(path.read_bytes()))
    for name, (body, light) in cc.GRAFTS.items():
        conditional[name] = bases[name] = body + " " + light
    for name, base in conditional.items():
        if ":" in name and bases.get(name) == base and library.master_path(name).is_file():
            del bases[name]
    for member, (base, _) in cc.variant_bases(library, sources).items():
        bases[member] = base
    return bases


def families(sources):
    """Declared producer routes, independent of brief ownership and ZIP membership."""
    routes = defaultdict(set)

    def add(label, *groups):
        for group in groups:
            for texture in group:
                routes[texture].add(label)

    add("boat_planks", cc.boat_planks.textures())
    entities = cc.material_entities
    add("material_entities", entities.ENTITIES, entities.RELIEF, entities.GRAIN)
    creatures = cc.creature_materials
    add("creature_materials", (t for t in creatures.REVIEWED
                               if sources.has(t) and creatures.reviewed(t, sources.read(t))))
    cloth = cc.banner_cloth
    for prefix in (cloth.PREFIX, cloth.SHIELD_PREFIX):
        add("banner_cloth", cloth.names(sources, prefix))
    add("screens", cc.INTERFACE_SCREENS, cc.INTERFACE_HALVES, cc.INTERFACE_PROGRESS,
        cc.PANORAMA_TWINS, cc.WIDGET_STATES)
    add("hud", cc.INTERFACE_VARIANTS, cc.MENU_VEILS, cc.MENU_SEPARATORS)
    for part in ("background", "progress"):
        add("hud", (cc._BOSS + f"{color}_{part}" for color in cc.BOSS_COLOURS),
            (cc._BOSS + f"notched_{n}_{part}" for n in cc.BOSS_NOTCHES))
    add("hud", (cc._H + "jump_bar_" + part for part in ("background", "cooldown", "progress")))
    add("hanging_signs", ("minecraft:gui/hanging_signs/" + wood for wood in cc.HANGING_SIGN_WOODS))
    add("gui_sprites", (r for r in cc.INTERFACE_SPRITES if not cc.animated(r, sources)))
    add("station", (cc.canvas_station.NAMESPACE + name for name in STATION))
    mods = cc.canvas_mods
    add("mod_interface", mods.SPRITES, mods.FTB_BUTTONS, mods.CREATE_SHEETS, mods.CREATE_TWINS)
    return routes


def resolution(owners, routes, master, base, status, reason):
    """What explains this path? None of these labels authorizes a new job."""
    if len(owners) > 1 or len(routes) > 1:
        return "ambiguous"
    if owners:
        return "brief"
    if base:
        return "inherited"
    if master:
        return "master"
    if routes:
        return "family"
    if status in ("kept", "redirected", "copy") or (status == "fallback" and reason != "catalogued"):
        return status
    return "gap"


def joined(values):
    return " ".join(sorted(values))


def inventory(sources, game, pack, art, library, atlas=()):
    owners = art.owners()
    shared, links, keeps = brief_users(art)
    users, indirect = model_users(sources, atlas)
    particles = particle_users(sources)
    routes = families(sources)
    fonts = font_users(game, pack)
    inherits = inheritance(library, art.root, sources)
    layers = cc.layer_graph()
    # Use only accepted records from this root. A pending *.proposed.json cannot change the census.
    plans = art.root / "plans/full"
    fallbacks = {job["target"]: "catalogued" for path in plans.glob("*.json")
                 for job in json.loads(path.read_bytes()).get("jobs", ()) if job.get("target")}
    fallbacks.update({name: "kept original" if name in keeps else "catalogued" for name in owners})
    audit = coverage.audit(game, {"pack": pack}, fallbacks,
                           keeps=coverage.load_keeps(art.root / "coverage/keeps.json"))
    core = {r["path"]: r for r in audit if "extra" not in r}
    textures = {p for p in sources.index if p.endswith(".png") and p.split("/", 3)[2:3] == ["textures"]}
    for path in sorted(textures | core.keys()):
        info = core.get(path, {})
        name = coverage.resource(path)
        png = path in textures
        if not png and path.endswith(".png"):
            raise ValueError(f"Core file missing from provider index: {path}")
        supplied = path in pack.files
        status = info.get("pack", "outside")
        reason = info.get("pack_reason", "")
        # The generic keep rationale assumes a full-size pack with its own lettering.
        if status == "kept" and path.startswith("assets/minecraft/font/") and cc.FONT_INCLUDE not in pack.files:
            reason = "game definition retained, no pack font/include/default.json"
        own = owners.get(name, [])
        base = inherits.get(name, "")
        _, record = review_ledger.master_state(library, name) if png else (None, None)
        master = ""
        if record:
            master = "frames" if "frames" in record else record.get("kind", "present")
        route = routes.get(name, set())
        source_animation = png and cc.animated(name, sources)
        result = resolution(own, route, master, base, status, reason) if png else "font_definition"
        yield dict(path=path, resource=name, scope="core" if info else "other", pack=status, supplied=int(supplied),
                   reason=reason, animated=int(source_animation), pack_animation=int(coverage.animated(pack, path)),
                   resolution=result, owners=joined(own), shared_by=joined(shared.get(name, ())),
                   model_references=joined(users.get(name, ())), indirect_models=joined(indirect.get(name, ())),
                   font_references=joined(fonts.get(name, ())),
                   particle_references=joined(particles.get(name, ())),
                   linked=links.get(name, ""), keep_original=int(name in keeps),
                   master=master, frames=len((record or {}).get("frames", ())),
                   inherits=base, layer_base=layers.get(name, {}).get("base", ""), family=joined(route))


def write(path, rows):
    with path.open("x", newline="", encoding="utf-8") as stream:
        writer = csv.DictWriter(stream, fieldnames=list(rows[0]), lineterminator="\n")
        writer.writeheader()
        writer.writerows(rows)


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--pack", type=Path, required=True)
    parser.add_argument("--out", type=Path, required=True)
    args = parser.parse_args(argv)
    library = canvas.Library()
    check_inputs(cc.CLIENT_JAR, cc.MOD_CACHE, cc.ROOT / "coppermine/mods.lock.json", library)
    sources = cc.Sources()
    pack = coverage.Tree()
    pack.add_pack(args.pack)
    atlas = atlas_sources(cc.CLIENT_JAR, cc.MOD_CACHE, cc.COPPERMINE)
    rows = list(inventory(sources, coverage.game_tree(), pack, cc.Art(), library, atlas))
    write(args.out, rows)
    print("Pack SHA-256", digest(args.pack))
    print("Inventory SHA-256", digest(args.out))
    for scope in ("core", "other"):
        subset = [r for r in rows if r["scope"] == scope]
        print(scope, len(subset), dict(sorted(Counter(r["resolution"] for r in subset).items())))
        print("pack", dict(sorted(Counter(r["pack"] for r in subset).items())))
        print("supplied gaps", sum(r["supplied"] for r in subset if r["resolution"] == "gap"))


if __name__ == "__main__":
    main()
