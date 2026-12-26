"""#504: what a resource pack changes, and what still shows the game's own art, by namespace and category.

python scripts/art/coverage.py --pack ZIP [--compare NAME=ZIP[+ZIP...] ...] --out DIR [--plans DIR] [--keeps JSON]

The game inventory is every texture, font definition and animation of Minecraft 1.21.1 (the client JAR), Create
(its JAR in the mod cache) and Coppermine (its own resources), in those three namespaces. Each pack is read as the
game would read it at pack format 34: its root assets, then the overlay folders its pack.mcmeta enables for 34, the
later ones winning. Several ZIPs joined with + are stacked, the last one on top, as a pack list would be.

Every game file gets a status under each pack:

  custom             the pack has it and its pixels differ from the game's
  copy               the pack has it, but it is the game's texture enlarged pixel for pixel (or a blank layer)
  fallback           the pack leaves it to the game on purpose: an animated texture (until the animation profile),
                     a face kept original, or a catalogued texture the pack builder left out (only for --pack)
  redirected         the file is the game's, but a model or blockstate the pack overrides now names the pack's own
                     texture in its place (a renamed or alternative asset), so the game's art no longer shows there
  kept               the pack leaves it to the game because the owner keeps the game's art there on purpose
                     (art-and-assets/copper-canvas/coverage/keeps.json; only for --pack)
  missing            the pack leaves it to the game and nothing plans it

and every pack file with no game counterpart is an extra:

  version            the path exists in a later Minecraft (the 1.21.10 client JAR), so a 1.21.1 game ignores it
  exclusive          the pack's own addition: alternative textures for weighted models, OptiFine connected textures,
                     emissive layers and so on

An animated game texture is also marked by how the pack treats its animation: kept (the pack gives a .mcmeta),
static (the pack's PNG replaces it without one, so the animation stops) or game (not overridden).

Writes DIR/inventory.json (one row per path) and DIR/summary.md (counts by namespace, category and status).
"""
import argparse
import io
import json
import re
import sys
import zipfile
from collections import Counter, defaultdict
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
CLIENT_JAR = Path.home() / ".gradle/caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar"
LATER_JAR = Path.home() / ".gradle/caches/neoformruntime/artifacts/minecraft_1.21.10_client.jar"
MOD_CACHE = ROOT / ".local/mod-cache/coppermine"
COPPERMINE = ROOT / "coppermine/src/main/resources"
NAMESPACES = ("minecraft", "create", "coppermine")
PACK_FORMAT = 34
COPY_LEVELS = 1.0  # mean RGB difference over visible pixels, in 0-255 levels, below which a pack texture is a copy
# (an enlarged copy differs by about 0; Test 1's faithful near-flat concrete paintings differ by about 4)

CATEGORIES = [  # (category, pattern on the path under assets/NS/), first match wins
    ("typography", r"^(font/|textures/font/)"),
    ("hud", r"^textures/gui/sprites/hud/|^textures/mob_effect/|^textures/gui/sprites/(boss_bar|notification|toast)/"),
    ("menus", r"^textures/gui/(title/|sprites/widget/|sprites/world_list/|sprites/server_list/|sprites/pending_invite/|"
              r"sprites/popup/|sprites/social_interactions/|sprites/statistics/|sprites/transferable_list/|presets/|realms/|"
              r"(options_|menu_|light_dirt_|header_|footer_|inworld_)?background|demo_background|.*separator)"),
    ("gui", r"^textures/(gui|ponder)/"),
    ("entity overlays", r"^textures/entity/(villager|zombie_villager)/(profession|profession_level|type)/|"
                        r"^textures/entity/.*(_eyes|/eyes|_overlay|/overlay|/armor|_armor|saddle|harness|collar|/decor/|_glow)"),
    ("equipment", r"^textures/(models/armor|trims|entity/equipment)/|^textures/entity/(elytra|shield|shield_base|"
                  r"shield_base_nopattern|trident)"),
    ("miscellaneous", r"^textures/(painting|map|misc|effect|special)/|^textures/entity/(banner|bed|chest|signs|decorated_pot|"
                      r"shulker|conduit|bell|enchanting_table_book|lectern_book|end_portal|end_gateway|beacon_beam)"),
    ("entities", r"^textures/entity/"),
    ("environment", r"^textures/(environment|colormap)/"),
    ("particles", r"^textures/particle/"),
    ("blocks", r"^textures/block/"),
    ("fluids", r"^textures/fluid/"),
    ("optifine", r"^optifine/"),
    ("items", r"^textures/item/"),
    ("models and states", r"^(models|blockstates|items)/"),
    ("other", r""),
]


def category(path):
    """The audit category of assets/NS/<path>."""
    for name, pattern in CATEGORIES:
        if re.search(pattern, path):
            return name
    return "other"


def wanted(name):
    """Whether a file under assets/ is part of the visual inventory: textures, their animations and font files."""
    if not name.startswith("assets/") or name.endswith("/"):
        return False
    parts = name.split("/", 3)
    if len(parts) < 4:
        return False
    rest = parts[3] if len(parts) > 3 else ""
    return (parts[2] == "textures" and name.endswith((".png", ".png.mcmeta"))) or (parts[2] == "font" and name.endswith(".json")) \
        or parts[2] in ("optifine", "blockstates", "models")


class Tree:
    """Files by path (assets/NS/...) from JARs, folders or pack ZIPs, with each one's bytes on demand."""

    def __init__(self):
        self.files = {}

    def add_zip(self, path, namespaces=None, prefix=""):
        archive = zipfile.ZipFile(path)
        for name in archive.namelist():
            if not name.startswith(prefix):
                continue
            inner = name[len(prefix):]
            if wanted(inner) and (namespaces is None or inner.split("/")[1] in namespaces):
                self.files[inner] = (archive, name)
        return archive

    def add_folder(self, root, namespaces=None):
        root = Path(root)
        for path in root.glob("assets/**/*"):
            inner = path.relative_to(root).as_posix()
            if path.is_file() and wanted(inner) and (namespaces is None or inner.split("/")[1] in namespaces):
                self.files[inner] = path

    def add_pack(self, path):
        """One resource pack ZIP as the game reads it at PACK_FORMAT: root assets, then its enabled overlays."""
        archive = self.add_zip(path, prefix="")
        try:
            meta = json.loads(archive.read("pack.mcmeta").decode("utf-8-sig"))
        except (KeyError, ValueError):
            return
        for entry in (meta.get("overlays") or {}).get("entries", []):
            formats = entry.get("formats")
            if isinstance(formats, int):
                low = high = formats
            elif isinstance(formats, list):
                low, high = formats[0], formats[-1]
            elif isinstance(formats, dict):
                low, high = formats.get("min_inclusive", 0), formats.get("max_inclusive", 10 ** 6)
            else:
                continue
            if low <= PACK_FORMAT <= high:
                self.add_zip(path, prefix=entry["directory"].strip("/") + "/")

    def read(self, name):
        where = self.files[name]
        if isinstance(where, tuple):
            return where[0].read(where[1])
        return where.read_bytes()

    def image(self, name):
        return Image.open(io.BytesIO(self.read(name))).convert("RGBA")


def game_tree(client_jar=CLIENT_JAR, mod_cache=MOD_CACHE, coppermine=COPPERMINE):
    tree = Tree()
    tree.add_zip(client_jar, namespaces=("minecraft",))
    for jar in sorted(Path(mod_cache).glob("create-*.jar")):
        tree.add_zip(jar, namespaces=("create",))
    tree.add_folder(coppermine, namespaces=("coppermine",))
    return tree


def later_paths(jar=LATER_JAR):
    if not Path(jar).is_file():
        return set()
    with zipfile.ZipFile(jar) as archive:
        return {name for name in archive.namelist() if wanted(name)}


def same_art(game_image, pack_image):
    """Whether the pack's image is the game's, enlarged pixel for pixel (or unchanged). A painting whose detail only
    averages to the game's colours is not a copy. False when their shapes can't be compared."""
    gw, gh = game_image.size
    pw, ph = pack_image.size
    if pw * gh != ph * gw or pw < gw:
        return False
    big = game_image.resize((pw, ph), Image.NEAREST) if (pw, ph) != (gw, gh) else game_image
    a, b = np.asarray(big, dtype=float), np.asarray(pack_image, dtype=float)
    visible = (a[..., 3] > 0) | (b[..., 3] > 0)
    if not visible.any():
        return True  # empty in both: a blank layer
    if ((a[..., 3] > 0) != (b[..., 3] > 0)).mean() > 0.01:
        return False
    return float(np.abs(a[..., :3] - b[..., :3])[visible].mean()) < COPY_LEVELS


def planned_fallbacks(plans):
    """Textures the Copper & Canvas catalogue covers, with what it does with each one that a pack may leave out:
    kept original (a face marked keep_original) or catalogued (described, recoloured or derived)."""
    found = {}
    for plan in sorted(Path(plans).glob("*.json")):
        for job in json.loads(plan.read_text(encoding="utf-8")).get("jobs", []):
            if job.get("target"):
                found[job["target"]] = "catalogued"
    descriptions = ROOT / "art-and-assets/copper-canvas/descriptions"
    for path in descriptions.rglob("*.json"):
        try:
            record = json.loads(path.read_text(encoding="utf-8"))
        except ValueError:
            continue
        for target, face in (record.get("faces") or {}).items():
            found[target] = "kept original" if face.get("keep_original") else found.get(target, "catalogued")
    return found


def animated(tree, path):
    """Whether the texture has an animation: its .mcmeta has an "animation" section (GUI sprites' scaling and
    villager hat metadata are not animations)."""
    meta = path + ".mcmeta"
    if meta not in tree.files:
        return False
    try:
        return "animation" in json.loads(tree.read(meta).decode("utf-8-sig"))
    except (ValueError, UnicodeDecodeError):
        return True


def resource(path):
    """assets/NS/textures/x/y.png -> NS:x/y; other paths -> NS:<path under the namespace>."""
    parts = path.split("/", 3)
    ns, rest = parts[1], parts[3] if len(parts) > 3 else ""
    if parts[2] == "textures":
        return f"{ns}:{rest[:-4] if rest.endswith('.png') else rest}"
    return f"{ns}:{parts[2]}/{rest}"


def _json(tree, path):
    try:
        return json.loads(tree.read(path).decode("utf-8-sig"))
    except (KeyError, ValueError, UnicodeDecodeError):
        return None


def _name(ref, default_ns="minecraft"):
    return ref if ":" in ref else f"{default_ns}:{ref}"


def model_textures(tree, path):
    """The textures a model file names directly, as NS:path."""
    data = _json(tree, path) or {}
    textures = data.get("textures") or {}
    return {_name(v) for v in textures.values() if isinstance(v, str) and not v.startswith("#")}


def state_models(tree, path):
    """The model files a blockstate names, as assets/NS/models/....json."""
    data = _json(tree, path) or {}
    found = set()

    def take(value):
        for entry in value if isinstance(value, list) else [value]:
            if isinstance(entry, dict) and isinstance(entry.get("model"), str):
                ns, _, rest = _name(entry["model"]).partition(":")
                found.add(f"assets/{ns}/models/{rest}.json")
    for value in (data.get("variants") or {}).values():
        take(value)
    for part in data.get("multipart") or []:
        take(part.get("apply"))
    return found


def redirected(game, tree):
    """Game textures a pack replaces through its models rather than at their own path: a model or blockstate the
    pack overrides that stops naming the texture (it names the pack's own alternative instead)."""
    found = set()
    for path in tree.files:
        if path not in game.files or not path.endswith(".json"):
            continue
        kind = path.split("/")[2]
        if kind == "models":
            found |= model_textures(game, path) - model_textures(tree, path)
        elif kind == "blockstates":
            dropped = state_models(game, path) - state_models(tree, path)
            kept = set().union(*(model_textures(tree if m in tree.files else game, m) for m in state_models(tree, path))) \
                if state_models(tree, path) else set()
            for model in dropped:
                found |= model_textures(game, model) - kept
    return found


def load_keeps(path):
    """[(compiled pattern, reason)] from a keeps file, or [] when there is none."""
    path = Path(path)
    if not path.is_file():
        return []
    return [(re.compile(k["match"]), k["reason"]) for k in json.loads(path.read_text(encoding="utf-8"))["keeps"]]


def kept(path, keeps):
    """The reason PATH is kept on purpose, or None."""
    return next((reason for pattern, reason in keeps if pattern.search(path)), None)


def audit(game, packs, fallbacks=None, later=frozenset(), keeps=()):
    """Rows for every game texture and font file and every pack file without a game counterpart. KEEPS, from
    load_keeps, turns the pack's missing files the owner keeps on purpose into kept."""
    fallbacks = fallbacks or {}
    rows = []
    game_paths = sorted(p for p in game.files if p.split("/")[2] in ("textures", "font") and not p.endswith(".mcmeta"))
    swaps = {name: redirected(game, tree) for name, tree in packs.items()}
    for path in game_paths:
        ns = path.split("/")[1]
        sub = path.split("/", 2)[2]
        row = {"path": path, "namespace": ns, "category": category(sub), "animated": animated(game, path)}
        for name, tree in packs.items():
            if path not in tree.files:
                reason = None
                if name == "pack":
                    reason = "animated" if row["animated"] else fallbacks.get(resource(path))
                status = "redirected" if resource(path) in swaps[name] else "fallback" if reason else "missing"
                if status == "missing" and name == "pack" and kept(path, keeps):
                    status, reason = "kept", kept(path, keeps)
                row[name] = status
                if reason:
                    row[name + "_reason"] = reason
            elif path.endswith(".png"):
                try:
                    row[name] = "copy" if same_art(game.image(path), tree.image(path)) else "custom"
                except Exception as error:  # noqa: BLE001 - an unreadable file is reported, not fatal
                    row[name] = "unreadable"
                    row[name + "_error"] = str(error)[:120]
            else:
                row[name] = "copy" if tree.read(path) == game.read(path) else "custom"
            if row["animated"]:
                row[name + "_animation"] = ("game" if path not in tree.files else
                                            "kept" if (path + ".mcmeta") in tree.files else "static")
        rows.append(row)
    for name, tree in packs.items():
        for path in sorted(tree.files):
            if path in game.files or path.endswith(".mcmeta") and path[:-7] in game.files:
                continue
            ns = path.split("/")[1]
            if ns not in NAMESPACES:
                continue
            sub = path.split("/", 2)[2]
            rows.append({"path": path, "namespace": ns, "category": category(sub), "extra": name,
                         "status": "version" if path in later else "exclusive"})
    return rows


def summary(rows, packs):
    lines = []
    statuses = ("custom", "redirected", "copy", "fallback", "kept", "missing", "unreadable")
    for name in packs:
        lines.append(f"## {name}\n")
        lines.append("| namespace | category | game files | " + " | ".join(statuses) + " |")
        lines.append("| --- | --- | ---: | " + " | ".join("---:" for _ in statuses) + " |")
        table = defaultdict(Counter)
        for row in rows:
            if "extra" in row or not row["path"].endswith((".png", ".json")):
                continue
            table[(row["namespace"], row["category"])][row[name]] += 1
            table[(row["namespace"], row["category"])]["total"] += 1
        for (ns, cat), counts in sorted(table.items(), key=lambda item: (NAMESPACES.index(item[0][0]), item[0][1])):
            lines.append(f"| {ns} | {cat} | {counts['total']} | " + " | ".join(str(counts[s] or "") for s in statuses) + " |")
        animated = Counter(row.get(name + "_animation") for row in rows if row.get("animated"))
        lines.append(f"\nAnimated game textures: {sum(animated.values())}; animation kept {animated['kept']}, "
                     f"made static {animated['static']}, left to the game {animated['game']}.\n")
        extras = Counter((row["namespace"], row["category"], row["status"]) for row in rows if row.get("extra") == name)
        if extras:
            lines.append("| extras: namespace | category | later Minecraft | pack's own |")
            lines.append("| --- | --- | ---: | ---: |")
            for ns, cat in sorted({(n, c) for n, c, _ in extras}):
                lines.append(f"| {ns} | {cat} | {extras[(ns, cat, 'version')] or ''} | {extras[(ns, cat, 'exclusive')] or ''} |")
            lines.append("")
    others = [name for name in packs if name != "pack"]
    if others:
        lines.append("## Gaps\n")
        lines.append("Game files `pack` leaves unchanged (not custom), by whether a compared pack customizes them.\n")
        lines.append("| namespace | category | " + " | ".join(f"{o} custom" for o in others) + " | none customizes |")
        lines.append("| --- | --- | " + " | ".join("---:" for _ in others) + " | ---: |")
        gaps = defaultdict(Counter)
        for row in rows:
            if "extra" in row or row.get("pack") == "custom":
                continue
            key = (row["namespace"], row["category"])
            customized = [o for o in others if row.get(o) == "custom"]
            for o in customized:
                gaps[key][o] += 1
            if not customized:
                gaps[key]["none"] += 1
        for (ns, cat), counts in sorted(gaps.items(), key=lambda item: (NAMESPACES.index(item[0][0]), item[0][1])):
            lines.append(f"| {ns} | {cat} | " + " | ".join(str(counts[o] or "") for o in others) + f" | {counts['none'] or ''} |")
        reasons = Counter(row.get("pack_reason") for row in rows if row.get("pack") == "fallback")
        lines.append("\nFallbacks in `pack` by reason: " + ", ".join(f"{k} {v}" for k, v in reasons.most_common()) + ".\n")
    return "\n".join(lines) + "\n"


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--pack", required=True, help="the Copper & Canvas ZIP to audit")
    parser.add_argument("--compare", action="append", default=[], metavar="NAME=ZIP[+ZIP...]",
                        help="another pack, or packs stacked lowest first, to audit the same way")
    parser.add_argument("--plans", default=str(ROOT / "art-and-assets/copper-canvas/plans/full"),
                        help="catalogue plans naming the textures left to the game on purpose")
    parser.add_argument("--keeps", default=str(ROOT / "art-and-assets/copper-canvas/coverage/keeps.json"),
                        help="the owner's keeps: game art the pack leaves alone on purpose")
    parser.add_argument("--out", required=True)
    args = parser.parse_args(argv)
    game = game_tree()
    packs = {"pack": Tree()}
    packs["pack"].add_pack(args.pack)
    for spec in args.compare:
        name, _, zips = spec.partition("=")
        packs[name] = Tree()
        for path in zips.split("+"):
            packs[name].add_pack(path)
    rows = audit(game, packs, planned_fallbacks(args.plans), later_paths(), load_keeps(args.keeps))
    out = Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    (out / "inventory.json").write_text(json.dumps(rows, indent=0), encoding="utf-8")
    (out / "summary.md").write_text(summary(rows, packs), encoding="utf-8")
    print(f"{len(rows)} rows; {out / 'summary.md'}")


if __name__ == "__main__":
    sys.exit(main())
