"""#504: a per-texture coverage ledger. What has been painted, checked, reviewed, seen in game, judged by the owner,
found defective or repaired, for every texture of the game inventory.

python scripts/art/review_ledger.py record STAGE TEXTURE... --evidence WHERE [--note TEXT] [--at TIME] [--basis TEXT]
python scripts/art/review_ledger.py status [--pack ZIP] [--csv OUT] [--summary OUT.md] [--only PREFIX]

Evidence lives in art-and-assets/copper-canvas/coverage/evidence.jsonl, one event a line, appended and never
rewritten. Each event names its stage, where its evidence is (a contact sheet, a McBotty folder, an issue comment)
and, for every texture it covers, the SHA-256 of what that texture was built from at the time: its master, the
frame masters of a painted strip, or the master it inherits from. A texture that changes afterwards no longer
matches, so the event stops counting for it (it is stale, kept as history) and the texture needs looking at again.

Stages an event can record:
  visual     reviewed on a contact sheet, game beside painting
  in_game    seen in game (a McBotty shot, a play session)
  owner      judged by the owner
  defect     found faulty (an open defect while it matches)
  repair     repainted or repaired because of a defect (masked repairs also show in the master's own record)
  reverified looked at again after a repair and found right

Status is computed, never stored: generated (a painting exists, its own or one it inherits), structurally validated
(the finish's automatic checks passed), visually reviewed, inspected in game, owner reviewed, defective, repaired,
reverified, intentionally inherited (built from another texture's painting, or kept as the game's on purpose) and
unevaluated (generated with no current review of any kind). Textures still showing the game's art are counted apart.
"""
import argparse
import csv
import hashlib
import json
import sys
import time
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "scripts"))

from art import canvas, coverage  # noqa: E402

EVIDENCE = ROOT / "art-and-assets/copper-canvas/coverage/evidence.jsonl"
STAGES = ("visual", "in_game", "owner", "defect", "repair", "reverified")
LIMITS = {"magenta": 0.02, "dark_intrusion": 0.02, "grid": 3.0}


def _read(path):
    try:
        return json.loads(Path(path).read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return None


def inheritance(library, art_root=ROOT / "art-and-assets/copper-canvas"):
    """{texture: base} for every texture an edition builds from another texture's painting."""
    import copper_canvas as cc  # late: the pack tool imports this package
    found = {}
    for name in ("recolored.json", "derived.json", "states.json"):
        found.update(_read(Path(library.root) / name) or {})
    found.update(_read(art_root / "twins.json") or {})
    found.update(cc.ROLL_FRAMES)
    found.update(cc.LIT_FROM)
    found.update(cc.FLOW_FROM)
    found.update({texture: body for texture, (body, _light) in cc.GRAFTS.items()})  # body painting, light grafted
    for texture, count in cc.FRAME_SETS.items():
        found.update({f"{texture}_{n:02d}": f"{texture}_00" for n in range(1, count)})
    return found


def kept_original(art_root=ROOT / "art-and-assets/copper-canvas"):
    """Textures whose description keeps the game's own art on purpose."""
    kept = set()
    for path in (art_root / "descriptions").rglob("*.json"):
        record = _read(path) or {}
        kept |= {t for t, face in (record.get("faces") or {}).items() if face.get("keep_original")}
    return kept


def master_state(library, texture):
    """(sha, record) of a texture's own master, or of its frame masters joined, or (None, None)."""
    record = _read(library.master_path(texture).with_suffix(".json"))
    if record and library.master_path(texture).is_file():
        return record.get("sha256"), record
    frames = []
    n = 0
    while library.master_path(f"{texture}@{n:02d}").is_file():
        frames.append(_read(library.master_path(f"{texture}@{n:02d}").with_suffix(".json")) or {})
        n += 1
    if frames:
        joined = hashlib.sha256("".join(f.get("sha256", "") for f in frames).encode()).hexdigest()
        return joined, {"frames": frames, "repairs": [r for f in frames for r in f.get("repairs", [])]}
    return None, None


def structural(record):
    """Whether a master's recorded finish checks passed: no large magenta or dark refill, no drifted face, a sprite
    not thinner than the game's, no copied pixel grid. Frame masters pass when every frame passes."""
    import copper_canvas as cc
    from art import canvas_guides as guides
    if record is None:
        return None
    if "frames" in record:
        found = [structural(frame) for frame in record["frames"]]
        return all(f is not False for f in found)
    checks = record.get("checks") or {}
    if checks.get("magenta", 0) > LIMITS["magenta"] or checks.get("dark_intrusion", 0) > LIMITS["dark_intrusion"]:
        return False
    if record.get("kind") != "tile" and checks.get("grid", 0) >= LIMITS["grid"]:
        return False
    if record.get("sprite") and checks.get("cover", 1) < cc.SPRITE_THIN:
        return False
    return not any(guides.face_drifted(tuple(drift)) for drift in (checks.get("face") or {}).values())


def variants(library):
    """{member: base} for near-identical variants the edition builds from their family's painting."""
    import copper_canvas as cc
    return {member: base for member, (base, _) in cc.variant_bases(library, cc.Sources()).items()}


def subjects(library, textures, kept=frozenset(), inherits=None, shared=None):
    """{texture: (origin, base, sha, record)} with origin painted, inherited, kept or game. A variant that shares its
    family's painting counts as inherited from that painting, its own master unused by the edition."""
    inherits = inheritance(library) if inherits is None else inherits
    shared = variants(library) if shared is None else shared
    found = {}
    for texture in textures:
        if texture in shared:
            base_sha, base_record = master_state(library, shared[texture])
            if base_sha:
                found[texture] = ("inherited", shared[texture], base_sha, base_record)
                continue
        sha, record = master_state(library, texture)
        if sha:
            found[texture] = ("painted", None, sha, record)
            continue
        base = inherits.get(texture)
        if base:
            base_sha, base_record = master_state(library, base)
            if base_sha:
                found[texture] = ("inherited", base, base_sha, base_record)
                continue
        found[texture] = ("kept" if texture in kept else "game", None, None, None)
    return found


def load(path=EVIDENCE):
    path = Path(path)
    if not path.is_file():
        return []
    return [json.loads(line) for line in path.read_text(encoding="utf-8").splitlines() if line.strip()]


def append(event, path=EVIDENCE):
    path = Path(path)
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("a", encoding="utf-8", newline="\n") as out:
        out.write(json.dumps(event, sort_keys=True, ensure_ascii=False) + "\n")


def sha_at(library, texture, when):
    """The SHA-256 TEXTURE's own master had at WHEN (ISO local time), from the master and its history: the version
    live then is the earliest one replaced after WHEN, else the current master. None before its first painting."""
    import glob
    import re
    from datetime import datetime
    path = library.master_path(texture)
    masters = Path(library.root) / "masters"
    current = _read(path.with_suffix(".json")) if path.is_file() else None
    history = Path(library.root) / "history" / path.relative_to(masters).parent
    versions = []
    for version in history.glob(glob.escape(path.stem) + "-2026*.json"):
        found = re.match(r"(\d{8})-(\d{6})", version.stem[len(path.stem) + 1:])
        if found:
            replaced = datetime.strptime("".join(found.groups()), "%Y%m%d%H%M%S").strftime("%Y-%m-%dT%H:%M:%S")
            versions.append((replaced, _read(version) or {}))
    versions.sort(key=lambda v: v[0])
    known = [v for _, v in versions] + ([current] if current else [])
    if not known or min(v.get("saved", "9") for v in known) > when:
        return None
    later = [v for replaced, v in versions if replaced > when]
    chosen = later[0] if later else current
    return chosen.get("sha256") if chosen else None


def event(stage, shas, evidence, note="", at=None, basis=""):
    if stage not in STAGES:
        raise ValueError(f"unknown stage {stage!r}; one of {', '.join(STAGES)}")
    return {"stage": stage, "time": at or time.strftime("%Y-%m-%dT%H:%M:%S"), "evidence": evidence, "note": note,
            "basis": basis, "textures": shas}


def status(found, events):
    """{texture: row} with the current flags of each texture, and the counts of stale evidence."""
    rows = {}
    for texture, (origin, base, sha, record) in found.items():
        valid, stale = Counter(), Counter()
        last = {}
        for ev in events:
            if texture not in ev["textures"]:
                continue
            if sha is not None and ev["textures"][texture] == sha:
                valid[ev["stage"]] += 1
                last[ev["stage"]] = max(last.get(ev["stage"], ""), ev["time"])
            else:
                stale[ev["stage"]] += 1
        repaired_in_record = bool(record and record.get("repairs"))
        repaired = repaired_in_record or bool(valid["repair"])
        defect_open = bool(valid["defect"]) and last.get("defect", "") >= max(last.get("repair", ""),
                                                                               last.get("reverified", ""))
        # a defect found on the current painting means someone looked at it: not unevaluated
        reviewed = bool(valid["visual"] or valid["in_game"] or valid["owner"] or valid["reverified"] or valid["defect"])
        rows[texture] = {
            "texture": texture, "origin": origin, "base": base or "",
            "generated": origin in ("painted", "inherited"),
            "structurally_validated": structural(record) if origin in ("painted", "inherited") else None,
            "visually_reviewed": bool(valid["visual"]), "inspected_in_game": bool(valid["in_game"]),
            "owner_reviewed": bool(valid["owner"]), "defective": defect_open, "repaired": repaired,
            "reverified": bool(valid["reverified"]),
            "intentionally_inherited": origin in ("inherited", "kept"),
            "unevaluated": origin in ("painted", "inherited") and not reviewed,
            "stale_evidence": sum(stale.values()), "sha": sha or ""}
    return rows


# What each mob of the McBotty lineup (tools/mcbotty/scenarios/villager_lineup.py) wears, as texture paths under
# minecraft:entity/. Entries name the summoned kind and, where it matters, a fragment of its extra NBT.
_HORSE = ["white", "creamy", "chestnut", "brown", "black", "gray", "darkbrown"]
_MARKS = [None, "white", "whitefield", "whitedots", "blackdots"]
ENTITY_TEXTURES = {
    "cow": ["cow/cow"], "pig": ["pig/pig"], "chicken": ["chicken"], "sheep": ["sheep/sheep", "sheep/sheep_fur"],
    "zombie": ["zombie/zombie"], "husk": ["zombie/husk"], "drowned": ["zombie/drowned", "zombie/drowned_outer_layer"],
    "skeleton": ["skeleton/skeleton"], "stray": ["skeleton/stray", "skeleton/stray_overlay"],
    "wither_skeleton": ["skeleton/wither_skeleton"], "bogged": ["skeleton/bogged", "skeleton/bogged_overlay"],
    "creeper": ["creeper/creeper"], "spider": ["spider/spider", "spider_eyes"],
    "cave_spider": ["spider/cave_spider", "spider_eyes"], "ocelot": ["cat/ocelot"], "fox": ["fox/fox"],
    "parrot": ["parrot/parrot_red_blue"], "tadpole": ["tadpole/tadpole"], "cod": ["fish/cod"],
    "pufferfish": ["fish/pufferfish"], "tropical_fish": ["fish/tropical_b", "fish/tropical_b_pattern_2"],
    "donkey": ["horse/donkey"], "mule": ["horse/mule"], "trader_llama": ["llama/decor/trader_llama"],
    "camel": ["camel/camel"], "sniffer": ["sniffer/sniffer"], "polar_bear": ["bear/polarbear"],
    "piglin": ["piglin/piglin"], "piglin_brute": ["piglin/piglin_brute"], "zombified_piglin": ["piglin/zombified_piglin"],
    "hoglin": ["hoglin/hoglin"], "zoglin": ["hoglin/zoglin"], "strider": ["strider/strider"],
    "enderman": ["enderman/enderman", "enderman/enderman_eyes"], "witch": ["witch"], "blaze": ["blaze"],
    "slime": ["slime/slime"], "magma_cube": ["slime/magmacube"], "silverfish": ["silverfish"], "endermite": ["endermite"],
    "breeze": ["breeze/breeze", "breeze/breeze_eyes", "breeze/breeze_wind"], "pillager": ["illager/pillager"],
    "vindicator": ["illager/vindicator"], "evoker": ["illager/evoker"], "illusioner": ["illager/illusioner"],
    "vex": ["illager/vex"], "snow_golem": ["snow_golem"], "iron_golem": ["iron_golem/iron_golem"],
    "ravager": ["illager/ravager"], "goat": ["goat/goat"], "turtle": ["turtle/big_sea_turtle"], "dolphin": ["dolphin"],
    "glow_squid": ["squid/glow_squid"], "guardian": ["guardian"],
    "warden": ["warden/warden", "warden/warden_bioluminescent_layer", "warden/warden_heart",
               "warden/warden_pulsating_spots_1", "warden/warden_pulsating_spots_2"],
    "wither": ["wither/wither"], "ghast": ["ghast/ghast"], "elder_guardian": ["guardian_elder"],
    "end_crystal": ["end_crystal/end_crystal"], "phantom": ["phantom", "phantom_eyes"],
    "ender_dragon": ["enderdragon/dragon", "enderdragon/dragon_eyes"]}


def entity_textures(kind, extra=""):
    """The minecraft:entity textures a lineup mob shows, read from its kind and extra NBT."""
    import re
    kind = kind.split(":")[-1]
    variant = re.search(r'variant:"minecraft:(\w+)"', extra)
    number = re.search(r"Variant:(\d+)", extra)
    found = []
    if kind == "wolf":
        coat = f"wolf_{variant.group(1)}" if variant and variant.group(1) != "pale" else "wolf"
        state = "_tame" if "Owner" in extra else "_angry" if "AngerTime" in extra else ""
        found = [f"wolf/{coat}{state}"] + (["wolf/wolf_collar"] if "Owner" in extra else []) \
            + (["wolf/wolf_armor"] if "wolf_armor" in extra else [])
    elif kind == "cat":
        found = [f"cat/{variant.group(1)}"] + (["cat/cat_collar"] if "Owner" in extra else [])
    elif kind == "fox" and "snow" in extra:
        found = ["fox/snow_fox_sleep" if "Sleeping" in extra else "fox/snow_fox"]
    elif kind == "rabbit":
        names = {0: "brown", 1: "white", 2: "black", 3: "white_splotched", 4: "gold", 5: "salt", 99: "caerbannog"}
        found = [f"rabbit/{names[int(re.search(r'RabbitType:(\d+)', extra).group(1))]}"]
    elif kind == "bee":
        found = ["bee/bee" + ("_angry" if "Anger" in extra else "") + ("_nectar" if "Nectar" in extra else "")]
    elif kind == "axolotl":
        found = [f"axolotl/axolotl_{['lucy', 'wild', 'gold', 'cyan', 'blue'][int(number.group(1))]}"]
    elif kind == "frog":
        found = [f"frog/{variant.group(1)}_frog"]
    elif kind == "horse":
        value = int(number.group(1))
        mark = _MARKS[value >> 8 & 0xFF]
        found = [f"horse/horse_{_HORSE[value & 0xFF]}"] + ([f"horse/horse_markings_{mark}"] if mark else []) \
            + (["horse/armor/horse_armor_diamond"] if "diamond_horse_armor" in extra else [])
    elif kind == "llama":
        found = [f"llama/{['creamy', 'white', 'brown', 'gray'][int(number.group(1))]}"] \
            + (["llama/decor/red"] if "red_carpet" in extra else [])
    elif kind == "mooshroom":
        found = [f"cow/{'brown' if 'brown' in extra else 'red'}_mooshroom"]
    elif kind == "panda":
        gene = re.search(r'MainGene:"(\w+)"', extra)
        found = [f"panda/{gene.group(1)}_panda" if gene and gene.group(1) != "normal" else "panda/panda"]
    else:
        found = list(ENTITY_TEXTURES.get(kind, []))
    if kind == "pig" and "Saddle" in extra:
        found.append("pig/pig_saddle")
    if kind == "strider" and "Saddle" in extra:
        found.append("strider/strider_saddle")
    if kind == "sheep" and "Sheared" in extra:
        found = ["sheep/sheep"]
    return [f"minecraft:entity/{path}" for path in found]


def block_textures(state, tree=None):
    """The textures the game's models give a block state such as smoker[facing=south,lit=true]: each blockstate
    variant whose properties agree with the state's, and each multipart part that applies or has no condition."""
    tree = tree or coverage.game_tree()
    name, _, props = state.partition("[")
    wanted = dict(p.split("=", 1) for p in props.rstrip("]").split(",") if "=" in p)
    ns, _, block = coverage._name(name).partition(":")
    data = coverage._json(tree, f"assets/{ns}/blockstates/{block}.json") or {}

    def agrees(key):
        pairs = [p.split("=", 1) for p in key.split(",") if "=" in p]
        return all(wanted.get(k, v) == v for k, v in pairs)

    models = set()

    def take(value):
        for entry in value if isinstance(value, list) else [value]:
            if isinstance(entry, dict) and isinstance(entry.get("model"), str):
                mns, _, rest = coverage._name(entry["model"]).partition(":")
                models.add(f"assets/{mns}/models/{rest}.json")
    for key, value in (data.get("variants") or {}).items():
        if agrees(key):
            take(value)
    for part in data.get("multipart") or []:
        when = part.get("when")
        if not when or all(str(wanted.get(k, v)) in str(v).split("|") for k, v in when.items() if k not in ("OR", "AND")):
            take(part.get("apply"))
    found = set()
    for model in models:
        while model:
            found |= coverage.model_textures(tree, model)
            parent = (coverage._json(tree, model) or {}).get("parent")
            if not parent or parent.startswith("builtin/"):
                break
            pns, _, rest = coverage._name(parent).partition(":")
            model = f"assets/{pns}/models/{rest}.json"
    return found


def lineup_textures(stage):
    """Every texture a McBotty lineup stage shows: mobs by entity_textures, blocks by block_textures."""
    sys.path.insert(0, str(ROOT / "tools/mcbotty/scenarios"))
    sys.path.insert(0, str(ROOT / "tools/mcbotty"))
    import villager_lineup as lineup
    found = set()
    if stage == "bosses":
        for kind, extra, *_ in lineup.BOSSES:
            found |= set(entity_textures(kind, extra))
        return found
    rows = lineup.STAGES[stage][1]
    tree = coverage.game_tree() if stage in ("animated", "blocks") else None
    for row in rows:
        for figure in row[1]:
            if stage in ("animated", "blocks"):
                found |= block_textures(figure[1].split("{")[0], tree)
                for extra_block in figure[2]:
                    found |= block_textures(extra_block[3].split("{")[0], tree)
            elif stage in ("mobs", "beasts"):
                found |= set(entity_textures(figure[0], figure[1]))
    return found


FLAGS = ("generated", "structurally_validated", "visually_reviewed", "inspected_in_game", "owner_reviewed",
         "defective", "repaired", "reverified", "intentionally_inherited", "unevaluated")


def inventory(pack=None):
    """[(texture, category, pack status)] for every texture of the game inventory, with the pack's status from
    coverage.audit when a pack ZIP is given."""
    game = coverage.game_tree()
    packs = {}
    if pack:
        tree = coverage.Tree()
        tree.add_zip(Path(pack))
        packs["pack"] = tree
    rows = coverage.audit(game, packs)
    found = []
    for row in rows:
        if "extra" in row or not row["path"].endswith(".png") or row["path"].split("/")[2] != "textures":
            continue
        found.append((coverage.resource(row["path"]), row["category"], row.get("pack", ""), row["animated"]))
    return found


def totals(rows, inventory_rows):
    by = {t: (c, p, a) for t, c, p, a in inventory_rows}
    lines = ["| category | textures | game art | " + " | ".join(f.replace("_", " ") for f in FLAGS) + " |",
             "| --- | ---: | ---: | " + " | ".join("---:" for _ in FLAGS) + " |"]
    groups = {}
    for texture, row in rows.items():
        groups.setdefault(by.get(texture, ("?",))[0], []).append(row)
    for name in sorted(groups) + ["all"]:
        group = [r for g in groups.values() for r in g] if name == "all" else groups[name]
        counts = [sum(1 for r in group if r[f]) for f in FLAGS]
        game = sum(1 for r in group if r["origin"] == "game")
        label = f"**{name}**" if name == "all" else name
        lines.append(f"| {label} | {len(group)} | {game} | " + " | ".join(str(c) for c in counts) + " |")
    return "\n".join(lines)


def main(argv=None):
    parser = argparse.ArgumentParser(prog="review_ledger")
    sub = parser.add_subparsers(dest="cmd", required=True)
    p = sub.add_parser("record")
    p.add_argument("stage", choices=STAGES)
    p.add_argument("textures", nargs="+")
    p.add_argument("--evidence", required=True)
    p.add_argument("--note", default="")
    p.add_argument("--basis", default="")
    p.add_argument("--at")
    p = sub.add_parser("lineup", help="record a McBotty lineup run as in-game evidence for every texture it shows")
    p.add_argument("stage", choices=("mobs", "beasts", "bosses", "animated", "blocks"))
    p.add_argument("--evidence", required=True)
    p.add_argument("--note", default="")
    p.add_argument("--at")
    p = sub.add_parser("status")
    p.add_argument("--pack", help="the edition ZIP whose coverage to report")
    p.add_argument("--csv")
    p.add_argument("--summary")
    p.add_argument("--only", help="only textures starting with this")
    args = parser.parse_args(argv)
    library = canvas.Library()
    if args.cmd == "record":
        found = subjects(library, args.textures)
        missing = [t for t, (origin, *_rest) in found.items() if origin in ("game", "kept")]
        if missing and args.stage not in ("defect", "owner"):
            print(f"no painting to record for: {', '.join(missing)}")
        shas = {t: s for t, (_o, _b, s, _r) in found.items()}
        if args.at:  # evidence about the painting as it was then, not as it is now
            shas = {t: sha_at(library, base or t, args.at) or shas[t] for t, (_o, base, _s, _r) in found.items()}
        append(event(args.stage, shas, args.evidence, args.note, args.at, args.basis))
        print(f"recorded {args.stage} for {len(found)} textures")
        return 0
    if args.cmd == "lineup":
        textures = sorted(lineup_textures(args.stage))
        found = subjects(library, textures)
        append(event("in_game", {t: s for t, (_o, _b, s, _r) in found.items()}, args.evidence, args.note, args.at,
                     f"McBotty lineup, stage {args.stage}"))
        print(f"recorded in_game for {len(textures)} textures of the {args.stage} stage "
              f"({sum(1 for v in found.values() if v[2])} painted)")
        return 0
    inv = inventory(args.pack)
    if args.only:
        inv = [row for row in inv if row[0].startswith(args.only)]
    found = subjects(library, [t for t, *_ in inv], kept_original())
    rows = status(found, load())
    table = totals(rows, inv)
    print(table)
    if args.summary:
        Path(args.summary).write_text("# Copper & Canvas coverage\n\n" + table + "\n", encoding="utf-8")
    if args.csv:
        by = {t: (c, p, a) for t, c, p, a in inv}
        with open(args.csv, "w", newline="", encoding="utf-8") as out:
            fields = ["texture", "category", "pack", "animated", "origin", "base", *FLAGS, "stale_evidence", "sha"]
            writer = csv.DictWriter(out, fieldnames=fields)
            writer.writeheader()
            for texture in sorted(rows):
                category, pack, animated = by.get(texture, ("", "", False))
                writer.writerow(dict(rows[texture], category=category, pack=pack, animated=animated))
    return 0


if __name__ == "__main__":
    sys.exit(main())
