"""Copper & Canvas (#504): paint textures from a plan into a private master library and build pack editions.

python scripts/copper_canvas.py paint PLAN [--only RESOURCE ...] [--max-requests N] [--budget USD] [--dry-run]
    Make or reuse one request per job in PLAN (JSON), finish each response offline and save the master.
python scripts/copper_canvas.py finish PLAN [--only RESOURCE ...]
    Finish saved responses again (free): after a change to a finish or a guide that is not sent.
python scripts/copper_canvas.py pack OUT --size N [--only RESOURCE ...] [--name NAME]
    Write a resource pack folder at N pixels per block from the masters.
python scripts/copper_canvas.py review OUT [--only RESOURCE ...]
    A contact sheet of masters: each at 64 px, alone and repeated 2 x 2.
python scripts/copper_canvas.py textures BLOCK [BLOCK ...]
    Every texture the blocks' states, partial models and items draw, with size, animation, alpha and tint.
python scripts/copper_canvas.py log OUT.csv
    The source log: every texture's kind, where its layout came from (flagging layouts traced from game or mod
    art), its anchors and its job.
python scripts/copper_canvas.py ledger
    Paid requests and their estimated cost in the library's ledger.

The library defaults to D:\\Copperline Assets\\Copper-and-Canvas (COPPER_CANVAS overrides it). Plans and the style
text live in art-and-assets/copper-canvas. OPENAI_API_KEY is read from the environment only.
"""
import argparse
import io
import json
import math
import re
import shutil
import sys
import threading
import zipfile
from concurrent.futures import ThreadPoolExecutor, as_completed
from pathlib import Path
from tempfile import TemporaryDirectory

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

import canvas_gallery
import canvas_omni
from art import banner_cloth, boat_planks, canvas, chest_interior, creature_materials, material_entities, fire_family, campfire_logs, sheet_patches, potion_fluid, canvas_font, canvas_guides as guides, canvas_hud, canvas_mods, canvas_sprites, canvas_station, canvas_text, entity_uv, facesheet, pack_audit, repair as repairs, tiling, variety
from art import approved_icons, approved_items, approved_repairs, item_contours, model_sheets
from art.descriptions import Art, sha
from art import melon, millstone, small_cog
import canvas_portal
import canvas_item_sheet as items

ROOT = Path(__file__).resolve().parents[1]
ART = ROOT / "art-and-assets/copper-canvas"
DEFAULT_STYLE = "copper-canvas"
REQUEST_ESTIMATE = 0.07  # USD reserved per image when checking the cumulative estimated budget
CLIENT_JAR = Path.home() / ".gradle/caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar"
MOD_CACHE = ROOT / ".local/mod-cache/coppermine"
COPPERMINE = ROOT / "coppermine/src/main/resources"
WRAP = {"tile", "layout", "overlay"}
# Items the game draws as one of numbered frames by a property: composed at pack time from the painted first frame.
FRAME_SETS = {"minecraft:item/clock": 64, "minecraft:item/compass": 32, "minecraft:item/recovery_compass": 32}
# Animated textures whose shape moves (water, fire): their frames are painted together, up to twelve to a 4 x 3 sheet
# (#504, notes/animation-plan.md, method 2, after MazeQuestTileLab's temporal sheets). The first sheet establishes the
# painting; each later sheet starts from its predecessor's last two frames and the first frame, and the last closes the
# loop. Each frame is its own master, TEXTURE@NN; pack stacks them as the game's strip. The pilot pair first; fire_1
# with fire_0, since a burning block shows both and a painted one beside the game's would clash.
FRAME_SHEETS = {"minecraft:block/water_still", "minecraft:block/fire_0", "minecraft:block/fire_1",
                "minecraft:block/nether_portal", "minecraft:block/kelp"}  # the animated pilot (Dec 26)
FRAME_SHEETS |= {job["target"] for job in json.loads((Path(__file__).resolve().parents[1] / "art-and-assets/copper-canvas/plans/animated.json").read_text(encoding="utf-8"))["jobs"]}
FRAME_SHEET = {"grid": "4x3", "canvas": "1536x1024", "overlap": 2}
# Animated machine faces whose first frame is the painted idle face: a drum's flutes scroll under the face's fixed
# shading. Each frame is that painting rolled by the game's scroll, its colour then moved where the game's frame still
# differs (notes/animation-plan.md, method 3); no paint request.
ROLL_FRAMES = {f"coppermine:block/{name}_active": f"coppermine:block/{name}" for name in (
    "crusher_flutes_east", "crusher_flutes_west", "quarry_millstone", "quarry_roll")}
# The quarry roll's painting repeats at no height (its top and bottom rows differ 3.6 times as much as neighbours),
# so rolled as it is a seam slides down the face. Its drum is rebuilt to repeat every 8 texels (periodic_band): the
# painting's best stripe period, crossfaded where it wraps and stretched to 8 texels. The game rolls a texel a frame
# for 8 frames, so the loop then closes without a jump. The idle face keeps its own painting.
PERIODIC_ROLL = {"coppermine:block/quarry_roll_active": 8}
# Running machine faces that are their idle face with a window lit (the washer's churning water, the exchanger's
# glowing bars: under a tenth of the texels change much): every frame is the idle face's painting with its colour
# moved where the game's frame differs from the idle face, as a mob's state is built. No paint request.
LIT_FROM = {f"coppermine:block/{name}_active": f"coppermine:block/{name}" for name in (
    "hydraulic_washing_chamber_front", "thermal_exchanger_front")} | {
    # Lit faces whose frames keep their idle twin's alpha and change few texels (5% for the blast furnace's window,
    # 2-5% for the catalyst's bloom); a soul lantern is the lantern with a blue flame (13%, alpha the same). An
    # animated base starts from its own first frame, so the soul lantern flickers as the painted lantern does.
    "minecraft:block/blast_furnace_front_on": "minecraft:block/blast_furnace_front",
    "minecraft:block/sculk_catalyst_side_bloom": "minecraft:block/sculk_catalyst_side",
    "minecraft:block/sculk_catalyst_top_bloom": "minecraft:block/sculk_catalyst_top",
    "minecraft:block/soul_lantern": "minecraft:block/lantern",
    "minecraft:block/soul_campfire_log_lit": "minecraft:block/campfire_log_lit"}
# Flowing fluids (#504): the game's flow strips scroll their surface down the face (water_flow one texel a frame;
# Create's milk, tea, chocolate and honey flows are rolls of their first frame within 1-6 levels). Each flow frame is
# its still fluid's painted frame, tiled to the flow's size (a flow texel is a still texel on a block face), rolled by
# the scroll that best carries the game's flow frame 0 onto that frame. No paint request; built once the still
# fluid's own strip or face is in the edition.
FLOW_FROM = {"minecraft:block/water_flow": "minecraft:block/water_still",
             "minecraft:block/lava_flow": "minecraft:block/lava_still",
             **{f"create:fluid/{name}_flow": f"create:fluid/{name}_still"
                for name in ("chocolate", "honey", "milk", "tea", "potion")}}
# Animated textures whose shape stays put while light or colour moves (#504, notes/animation-plan.md, method 1, after
# MazeQuestTileLab's fixed lighting profile): frame 0 is painted like any texture, and pack composes every other frame
# from that painting, moving its colour only where the game's frame differs from frame 0 (guides.state_variant). Every
# frame keeps its own alpha; the game's .mcmeta (order, timing, interpolation) is copied unchanged. A texture whose
# frames change their alpha (the respawn anchor's top) moves its shape, and so does a drawn shape that turns (the
# sculk shrieker's swirl, which painted once would ghost where it rotates away): those need frame sheets instead.
LIGHT_FRAMES = {f"minecraft:block/{name}" for name in (
    "lantern", "sea_lantern", "prismarine", "magma", "crimson_stem", "warped_stem", "lava_still",
    "smoker_front_on", "campfire_log_lit", "sculk", "sculk_vein",
    *(f"{kind}command_block_{face}" for kind in ("", "chain_", "repeating_")
      for face in ("back", "conditional", "front", "side")), "stonecutter_saw")} | {
    "create:block/saw_reversed", "coppermine:item/omni/drive_fixed",  # a glint on a blade; a shaft's sheen
    "create:block/bell_anim", "create:block/factory_panel_connections_animated", "create:block/experience_block",
    # Create's still fluids barely move (1-2 levels a frame); not potion, whose frames change their alpha.
    "create:fluid/chocolate_still", "create:fluid/milk_still", "create:fluid/tea_still"}
# Fixed-light textures whose whole surface shimmers (fluids): their colour change is softened over a whole texel, so
# the glow breathes across the painting instead of stepping in the game's 16 x 16 squares (seen on lava, Dec 25).
SOFT_LIGHT = {"minecraft:block/lava_still", "create:fluid/chocolate_still", "create:fluid/milk_still",
              "create:fluid/tea_still"}
PACK_FORMAT = 34


class Sources:
    """Game, mod and Coppermine assets by resource name such as minecraft:block/stone.

    Textures, block models, item models and blockstates are indexed from the client JAR, the pinned mod JARs and
    Coppermine's own resources; Coppermine's files win over a JAR's.
    """

    def __init__(self, client_jar=CLIENT_JAR, mod_cache=MOD_CACHE, coppermine=COPPERMINE):
        self.index = {}
        jars = [Path(client_jar)] + sorted(Path(mod_cache).glob("*.jar"))
        for jar in jars:
            if not jar.is_file():
                continue
            with zipfile.ZipFile(jar) as archive:
                for name in archive.namelist():
                    if name.startswith("assets/") and name.endswith((".png", ".json", ".mcmeta")):
                        self.index.setdefault(name, ("jar", jar))
        for path in Path(coppermine).glob("assets/**/*"):
            if path.suffix in (".png", ".json", ".mcmeta"):
                self.index[path.relative_to(coppermine).as_posix()] = ("file", path)
        self._archives = {}
        self._json = {}
        self._uses = {}
        self._tinted = None
        self._lock = threading.Lock()

    @staticmethod
    def entry(resource, folder="textures", suffix=".png"):
        namespace, path = resource.split(":", 1)
        return f"assets/{namespace}/{folder}/{path}{suffix}"

    def raw(self, name):
        kind, where = self.index[name]
        if kind == "file":
            return where.read_bytes()
        archive = self._archives.get(where)
        if archive is None:
            archive = self._archives[where] = zipfile.ZipFile(where)
        return archive.read(name)

    def read(self, resource, suffix=""):
        name = self.entry(resource) + suffix
        return self.raw(name) if name in self.index else None

    def item_policy(self, item, *, sprite=False):
        """Classify the effective consumer, never from the plan's choice of painting kind."""
        base, _ = self.frame_of(item)
        model_name = self.entry(base, "models", ".json")
        if not self.has(item):
            raise ValueError(f"Unresolved item texture for {item}")
        if base not in items.REVIEWED:
            # An actual timeline or explicit UV consumer is affirmative layout evidence.
            if self.animation(base) is not None or (not sprite and self.uses(base.split(":")[0]).get(base)):
                return None
            data = self.json(base, "models") or {}
            slots = data.get("textures", {})
            # Vanilla layered equipment is colored and composed by the game.
            if (item.startswith("minecraft:item/") and data.get("parent") == "minecraft:item/generated"
                    and slots.get("layer0") == item and "layer1" in slots and "loader" not in data and not sprite):
                return None
            raise ValueError(f"Unresolved item renderer for {item}. Review its model, layers and tint first.")
        if model_name not in self.index or base != item:
            raise ValueError(f"Unresolved item model for {item}")
        policy = items.verified_policy(item, self.raw(model_name), self.read(item),
                                       self.read(item, ".mcmeta") is not None)
        items.check_references(self.raw, self.index, [item])
        return policy

    @staticmethod
    def frame_of(resource):
        """(texture, frame index) for one frame of an animated texture, written TEXTURE@NN; else (resource, None)."""
        base, at, number = resource.rpartition("@")
        return (base, int(number)) if at and number.isdigit() else (resource, None)

    def image(self, resource):
        """The texture; for an animated strip, the frame its timeline opens on, which is what is painted; for
        TEXTURE@NN, that frame of the strip."""
        texture, index = self.frame_of(resource)
        if index is not None:
            return self.frames(texture)[0][index]
        image = Image.open(io.BytesIO(self.read(resource))).convert("RGBA")
        found = self.animation(resource)
        if found is None:
            return image
        frames, meta = self.split(image, found)
        return frames[timeline(meta, len(frames))[0][0]]

    def animation(self, resource):
        """The .mcmeta animation section of an animated texture, or None."""
        data = self.read(resource, ".mcmeta")
        if data is None:
            return None
        try:
            found = json.loads(data.decode("utf-8-sig")).get("animation")
        except ValueError:
            return None
        return found if isinstance(found, dict) else None

    @staticmethod
    def split(image, meta):
        """An animated strip's frames in strip order (square unless the metadata gives a frame size)."""
        width = meta.get("width", image.width)
        height = meta.get("height", width if "width" in meta else image.width)
        columns = max(1, image.width // width)
        frames = [image.crop((x * width, y * height, (x + 1) * width, (y + 1) * height))
                  for y in range(image.height // height) for x in range(columns)]
        return frames, meta

    def frames(self, resource):
        """(frames in strip order, animation section) of an animated texture."""
        image = Image.open(io.BytesIO(self.read(resource))).convert("RGBA")
        return self.split(image, self.animation(resource))

    def origin(self, resource):
        kind, where = self.index[self.entry(self.frame_of(resource)[0])]
        return where.name if kind == "jar" else "coppermine"

    def has(self, resource):
        texture, index = self.frame_of(resource)
        if index is not None:
            return self.entry(texture) in self.index and self.animation(texture) is not None \
                and index < len(self.frames(texture)[0])
        return self.entry(resource) in self.index

    def json(self, resource, folder):
        """A parsed JSON resource, read once. Callers must not change what it returns."""
        name = self.entry(resource, folder, ".json")
        if name not in self._json:
            self._json[name] = json.loads(self.raw(name)) if name in self.index else None
        return self._json[name]

    def uses(self, namespace, *, with_rotation=False):
        """{texture: [(part, side, uv)]}: every element face with an explicit uv in NAMESPACE's models, by the
        texture it draws. Description facts also need the face's UV rotation, as a fourth field."""
        key = namespace, with_rotation
        with self._lock:
            if key not in self._uses:
                found = {}
                prefix = f"assets/{namespace}/models/"
                for name in self.index:
                    if not (name.startswith(prefix) and name.endswith(".json")):
                        continue
                    slots, elements = self.model_textures(f"{namespace}:{name[len(prefix):-5]}")
                    for element in elements:
                        part = (element.get("name") or "part").rstrip("0123456789") or "part"
                        for side, face in element.get("faces", {}).items():
                            value, depth = face.get("texture"), 0
                            while isinstance(value, str) and value.startswith("#") and depth < 8:
                                value, depth = slots.get(value[1:]), depth + 1
                            if isinstance(value, str) and "uv" in face:
                                texture = value if ":" in value else "minecraft:" + value
                                use = (part, side, face["uv"])
                                if with_rotation:
                                    use += (face.get("rotation", 0),)
                                found.setdefault(texture, []).append(use)
                self._uses[key] = found
            return self._uses[key]

    def tinted(self):
        """Vanilla textures a model face draws with a tintindex: the game colours them (leaves, grass, stems).
        Only Minecraft's own models count; Create sets tintindex on faces it never colours."""
        with self._lock:
            if self._tinted is None:
                found, prefix = set(), "assets/minecraft/models/"
                for name in self.index:
                    if not (name.startswith(prefix) and name.endswith(".json")):
                        continue
                    slots, elements = self.model_textures(f"minecraft:{name[len(prefix):-5]}")
                    for element in elements:
                        for face in element.get("faces", {}).values():
                            value, depth = face.get("texture"), 0
                            while isinstance(value, str) and value.startswith("#") and depth < 8:
                                value, depth = slots.get(value[1:]), depth + 1
                            if "tintindex" in face and isinstance(value, str):
                                found.add(value if ":" in value else "minecraft:" + value)
                self._tinted = found
            return self._tinted

    def model_textures(self, model, seen=None):
        """Textures a model draws, following parents across namespaces."""
        seen = set() if seen is None else seen
        if model in seen:
            return {}, []
        seen.add(model)
        data = self.json(model, "models")
        if data is None:
            return {}, []
        slots, elements = {}, []
        parent = data.get("parent")
        if parent:
            slots, elements = self.model_textures(parent if ":" in parent else "minecraft:" + parent, seen)
        slots = {**slots, **data.get("textures", {})}
        return slots, data.get("elements", elements)

    def textures_of_model(self, model):
        return {t for t in self.sprites_of_model(model) if self.has(t)}

    def sprites_of_model(self, model):
        """Names referenced by a model, including atlas sprites without a standalone PNG."""
        slots, elements = self.model_textures(model)

        def settle(value, depth=0):
            while isinstance(value, str) and value.startswith("#") and depth < 8:
                value, depth = slots.get(value[1:]), depth + 1
            return value
        values = [settle(v) for v in slots.values()]
        values += [settle(face.get("texture")) for element in elements for face in element.get("faces", {}).values()]
        found = set()
        for value in values:
            if isinstance(value, str) and not value.startswith("#"):
                found.add(value if ":" in value else "minecraft:" + value)
        return found

    def regions(self, texture, *, describe_turns=False):
        """The rectangles of a texture that its namespace's models sample, from their elements' face UVs, as
        [((x0, y0, x1, y1), "Element faces; ...")] in the texture's pixels, largest first. Faces sharing a
        rectangle are merged. Faces with no explicit uv (sampled by position) are left out."""
        namespace = texture.split(":", 1)[0]
        # UVs span 0..16 independently on each axis of one displayed frame.
        width, height = self.image(texture).size
        found = {}
        for part, side, uv, turn in self.uses(namespace, with_rotation=True).get(texture, []):
            u0, v0, u1, v1 = (round(c * size / 16) for c, size in zip(uv, (width, height, width, height), strict=True))
            rect = (min(u0, u1), min(v0, v1), max(u0, u1), max(v0, v1))
            if rect[2] > rect[0] and rect[3] > rect[1]:
                found.setdefault(rect, {}).setdefault(part, set()).add((side, turn))
        # Models that share a texture often sample the same surface a pixel apart: merge mostly-overlapping rectangles.
        area = lambda r: (r[2] - r[0]) * (r[3] - r[1])
        merged = True
        while merged:
            merged = False
            for one in list(found):
                for two in list(found):
                    if one >= two:
                        continue
                    overlap = (max(0, min(one[2], two[2]) - max(one[0], two[0]))
                               * max(0, min(one[3], two[3]) - max(one[1], two[1])))
                    if overlap >= 0.75 * min(area(one), area(two)):
                        union = (min(one[0], two[0]), min(one[1], two[1]), max(one[2], two[2]), max(one[3], two[3]))
                        parts = found.pop(one)
                        for part, sides in found.pop(two).items():
                            parts.setdefault(part, set()).update(sides)
                        for part, sides in found.pop(union, {}).items():
                            parts.setdefault(part, set()).update(sides)
                        found[union] = parts
                        merged = True
                        break
                if merged:
                    break
        order = ["up", "down", "north", "south", "east", "west"]

        def face_labels(sides):
            # Keep the old image guide wording and numbering. Describe all observed
            # turns together when multiple faces share or overlap a rectangle.
            for side in sorted({direction for direction, _ in sides}, key=order.index):
                angles = sorted(turn for direction, turn in sides if direction == side)
                if describe_turns and any(angles):
                    side += " (UV " + "/".join(f"{angle}°" for angle in angles) + ")"
                yield side

        return [(rect, "; ".join(f"{part} {', '.join(face_labels(sides))}"
                                 for part, sides in sorted(parts.items())))
                for rect, parts in sorted(found.items(), key=lambda kv: (-area(kv[0]), kv[0]))]

    def textures_of(self, block):
        """Every texture a block's states, its partial models and its item draw."""
        namespace, name = block.split(":", 1)
        models = set()
        state = self.json(block, "blockstates")
        if state is not None:
            stack = [state]
            while stack:
                node = stack.pop()
                if isinstance(node, dict):
                    for key, value in node.items():
                        if key == "model" and isinstance(value, str):
                            models.add(value if ":" in value else "minecraft:" + value)
                        else:
                            stack.append(value)
                elif isinstance(node, list):
                    stack.extend(node)
        # Partial models drawn by a block entity renderer sit beside the block's own models.
        prefix = f"assets/{namespace}/models/block/{name}/"
        models |= {f"{namespace}:block/{n[len(f'assets/{namespace}/models/'):-5].split('/', 1)[1]}"
                   for n in self.index if n.startswith(prefix) and n.endswith(".json")}
        models.add(f"{namespace}:item/{name}")
        found = set()
        for model in models:
            found |= self.textures_of_model(model)
        return found


def style(name=DEFAULT_STYLE, art=None):
    """The words for one style: its global text plus the shared technical profiles."""
    art = art or Art(ART)
    data, source = art.style(name)
    words = json.loads((art.root / "profiles.json").read_text(encoding="utf-8"))
    words.update(common=data["text"], scene=data.get("scene", data["text"]), style_id=name, style_source=source,
                 reference=data.get("reference"), reference_image=data.get("reference_image"))
    return words


def reference_image(words, library):
    """The style's reference illustration from the private library, at most 1024 wide; None when it has none."""
    if not words.get("reference_image"):
        return None
    path = library.root / words["reference_image"]
    if not path.is_file():
        # Never paint a different prompt silently: the style names a reference, so it must be there.
        raise FileNotFoundError(f"style {words['style_id']} needs its reference image at {path}")
    image = Image.open(path).convert("RGB")
    if image.width > 1024:
        image = image.resize((1024, round(image.height * 1024 / image.width)), Image.LANCZOS)
    return canvas.png(image)


def profile_key(entry):
    """The technical profile a plan entry is painted with: its kind, or for a door the guide it uses."""
    if entry.get("item_policy"):
        return "painted_item"
    if entry["kind"] == "door":
        return "door_" + entry.get("guide", "silhouette" if entry["target"].startswith("minecraft:") else "guided")
    if entry.get("facesheet"):
        return "facesheet"  # a guided entity skin painted from a Skin Lab-style face-work sheet
    return entry["kind"]


def recorded_rules(entry, words, art, on_sheet=False):
    """The rules a master is painted from, as [layer, source, hash], for stale checks."""
    if entry["kind"] == "frames":  # a frame sheet's own words (profiles.json "frames"), whatever its cells' kind
        key, profile = "frames", words["frames"]
    else:
        key = "sheet" if on_sheet else profile_key(entry)
        profile = words["sheet"] if on_sheet else words["kinds"][key]
    rules = [["style", *words["style_source"]], ["profile", f"profiles.json#{key}", sha(profile)]]
    if entry.get("object"):
        rules += [[layer, source, digest] for layer, source, digest, _ in
                  art.rules(entry["object"], entry.get("texture", entry["target"]))]
    return rules


def grey(source):
    rgb = source.convert("RGB")
    channels = rgb.split()
    return channels[0].tobytes() == channels[1].tobytes() == channels[2].tobytes()


def tints(entry, source, sources):
    """Whether the game colours this texture, so it is painted and kept grey. An exactly grey texture is; so is a
    nearly grey vanilla one a model draws with a tintindex (the game's leaves and grass carry a few levels of colour
    noise, and painting them in colour left the foliage colour multiplied over orange)."""
    if "tint" in entry:
        return entry["tint"]
    if source is None or entry["kind"] == "guided":
        return False
    if grey(source):
        return True
    if entry["target"] not in sources.tinted():
        return False
    rgba = np.asarray(source.convert("RGBA"), dtype=np.int16)
    shown = rgba[..., 3] > 0
    rgb = rgba[..., :3][shown] if shown.any() else rgba[..., :3].reshape(-1, 3)
    return int((rgb.max(axis=1) - rgb.min(axis=1)).max()) <= 4


def item_contract(entry, sources, *, grouped=False):
    """Shared by planning, request building, cached replay and native finishing."""
    target = entry["target"]
    if entry.get("save_as", target) != target and ":item/" in entry["save_as"]:
        raise ValueError("An item cannot borrow another painting's policy")
    if ":item/" not in target:
        if "item_policy" in entry:
            raise ValueError(f"Item policy on non-item {target}")
        return None
    policy = sources.item_policy(target, sprite=entry.get("sprite", False))
    if policy is None:
        if "item_policy" in entry:
            raise ValueError(f"Layout-bound item {target} cannot use an independent cutout")
        return None
    if (entry.get("item_policy") != policy or entry.get("sprite") is not True
            or entry["kind"] != "silhouette" or entry.get("tint") or entry.get("wrap")
            or entry.get("background", "transparent") != "transparent" or grouped
            or entry.get("sheet") is not None or entry.get("save_as") or entry.get("facesheet")
            or type(entry.get("padding", 0)) is not int or entry.get("padding", 0) < 0):
        raise ValueError(f"{target} needs a single transparent drawing and verified item_policy. "
                         "See docs/canvas-items.md")
    return policy


def checked_item_master(resource, path, record, sources, size, library):
    """Only the exact historical pair may predate policy. Never infer a missing record."""
    receipt = record.get("painted_item")
    if resource not in items.REVIEWED and "painted_item" not in record:
        return None
    if (resource in items.REVIEWED and "painted_item" not in record
            and (sha(path.read_bytes()), sha(path.with_suffix(".json").read_bytes())) == items.REVIEWED[resource][2:]):
        return None
    policy = sources.item_policy(resource)
    if (not policy or not isinstance(receipt, dict) or receipt.get("policy") != policy
            or record.get("sprite") is not True or record.get("kind") != "silhouette"
            or not re.fullmatch("[0-9a-f]{64}", str(receipt.get("original", "")))):
        raise ValueError(f"Missing or stale painted item policy for {resource}")
    if record.get("job"):
        original = library.raw_by_name(record["job"])
        if original is not None and sha(original) != receipt["original"]:
            raise ValueError(f"Saved original differs from painted item receipt for {resource}")
    with Image.open(path) as cell:
        if receipt.get("pixels") != sha(cell.tobytes()):
            raise ValueError(f"Changed painted item master for {resource}")
        data, _ = items.render(cell, size, resource, alpha_policy=policy["alpha_policy"])
    if receipt.get("editions", {}).get(str(size)) != sha(data):
        raise ValueError(f"Wrong painted edition for {resource} at {size}px")
    return data


def build(entry, library, sources, words, art=None):
    """The request for one plan entry: prompt and labelled images in order. An entry made from a description
    (it names its object) takes its subject from the description layers instead of a brief."""
    kind, target = entry["kind"], entry["target"]
    policy = item_contract(entry, sources)
    source = sources.image(target) if sources.has(target) else None
    tint = tints(entry, source, sources)
    parts = [words["scene"] if kind == "panorama" else words["common"], words["kinds"][kind]]
    images = []
    if policy:
        if tint:
            raise ValueError(f"Unresolved tint for {target}")
        parts[1] = words["kinds"]["painted_item"]
    elif kind == "layout":
        options = dict(entry.get("layout", {}))
        images.append(("layout guide", canvas.png(guides.layout(options.pop("name"), **options))))
    elif kind == "overlay":
        base = Image.open(library.master_path(entry["base"])).convert("RGB")
        images.append((f"approved base {entry['base']}", canvas.png(base.resize((1024, 1024), Image.LANCZOS))))
    elif kind == "guided" and entry.get("facesheet"):
        faces = facesheet.faces(entry["boxes"], source)
        images.append((f"face-work sheet of {target}", canvas.png(facesheet.sheet(faces, source))))
        columns, rows, cell, count, cells = facesheet.describe(faces)
        parts[1] = words["kinds"]["facesheet"].format(columns=columns, rows=rows, cell=cell, count=count, cells=cells)
    elif kind == "guided":
        images.append((f"layout of {target}", canvas.png(guides.enlarged(source))))
        if entry.get("boxes"):
            images.append((f"face legend of {target}", canvas.png(guides.uv_legend(source, entry["boxes"]))))
            parts.append(words["legend"])
        elif entry.get("regions"):
            # Which rectangle is which surface comes from the game's model, never from a guess.
            found = sources.regions(target)
            images.append((f"region legend of {target}", canvas.png(guides.region_legend(source, [r for r, _ in found]))))
            listing = "; ".join(f"{n} = {label} (pixels {r[0]},{r[1]} to {r[2]},{r[3]})"
                                for n, (r, label) in enumerate(found, 1))
            parts.append(words["regions"].format(n=len(images), regions=listing))
    elif kind == "screen":  # painted without its slots; the pack puts its one socket in each (interface_pass)
        images.append((f"layout of {target}", canvas.png(guides.enlarged(guides.without_slots(source)))))
    elif kind == "silhouette":
        images.append((f"silhouette of {target}", canvas.png(guides.silhouette(source))))
    elif kind == "door":
        bottom = sources.image(entry["bottom"])
        key = profile_key(entry)
        images.append((f"door layout of {target} and {entry['bottom']}", canvas.png(guides.door(source, bottom, key[5:]))))
        parts[1] = words["kinds"][key]
    reference = reference_image(words, library) if entry.get("reference", True) else None
    if reference is not None:
        images.append((f"style reference {words['reference_image']}", reference))
        parts.append(words["reference"].format(n=len(images)))
    for anchor in entry.get("anchors", []):
        with canvas.reference_painting(library, anchor) as painting:
            image = painting.convert("RGB").resize((512, 512), Image.LANCZOS)
        images.append((f"style anchor {anchor}", canvas.png(image)))
        parts.append(words["anchor"].format(n=len(images), name=anchor.split("/")[-1].replace("_", " ")))
    if tint:
        parts.append(words["tint"])
    if entry.get("object"):
        parts += [text for _, _, _, text in (art or Art(ART)).rules(entry["object"], entry["target"])]
    else:
        parts.append("Subject: " + entry["brief"])
    if entry.get("variant"):  # an alternative painting of the same texture, for weighted models (alternates.json)
        parts.append("Alternative: " + entry["variant"])
    if entry.get("sprite") and not policy:
        parts += [SPRITE, SPRITE_ONE]
    size = {"door": "1024x1536", "panorama": "1536x1024"}.get(kind, "1024x1024")
    job = canvas.Job(prompt=" ".join(parts), quality=entry.get("quality", "high"), images=images, size=size,
                     tags={"target": target, "kind": kind}, background="transparent" if entry.get("sprite") else "")
    return job, source, tint


SHEET = {"grid": "3x2", "canvas": "1536x1024", "margin": 1 / 32}
# Cut-out sprites (plants and crops) are asked for on a transparent ground and keep their own painted outline.
SPRITE = ("The finished image has a transparent background: everything Image 1 shows as magenta (the margins, and "
          "the space around and inside each shape) is left fully transparent, with no ground, glow, shadow, halo or "
          "colour of any kind. Only the subjects themselves are opaque, with crisp edges. Each subject still fills its "
          "grey shape nearly edge to edge: its stems, blades, leaves and petals are as broad and as many as the shape "
          "shows, never a few thin wisps inside it.")
# A sprite covering less of the game's shape than this was painted thinner than the game draws it (guides.sprite_cover).
SPRITE_THIN = 0.45
# A sprite asked for alone painted its whole description: every growth stage in a row, and the harvested item beside.
SPRITE_ONE = ("Image 1 holds one shape: paint one subject exactly over it, at its size and in its place, and nothing "
              "else: never several copies, a row of growth stages, or a harvested item or icon beside it.")


def sheet_layout(entry=None):
    """A sheet's grid and canvas, from its entries' "grid" and "canvas" (default 3x2 on 1536x1024): square cells
    as large as fit, each painted inside a magenta margin of 1/32 of the cell. With "bands" (an interface strip:
    buttons, bars), each row is one band across the whole canvas instead, its piece painted at its own proportions."""
    entry = entry or {}
    columns, rows = (int(v) for v in entry.get("grid", SHEET["grid"]).split("x"))
    width, height = (int(v) for v in entry.get("canvas", SHEET["canvas"]).split("x"))
    cell = min(width // columns, height // rows)
    return {"columns": columns, "rows": rows, "width": width, "height": height, "cell": cell,
            "inset": max(4, round(cell * SHEET["margin"])), "size": f"{width}x{height}",
            "bands": bool(entry.get("bands"))}


def cell_box(n, layout=None, aspect=1.0):
    """Where cell n of a sheet is painted, as (left, top, right, bottom); 480 square in a 512 cell by default. In a
    band layout, the widest box of ASPECT (width over height) that fits band n, centred in it."""
    layout = layout or sheet_layout()
    if layout.get("bands"):
        band, inset = layout["height"] // layout["rows"], layout["inset"]
        width = layout["width"] - 2 * inset
        height = round(width / aspect)
        if height > band - 2 * inset:
            height = band - 2 * inset
            width = round(height * aspect)
        x, y = (layout["width"] - width) // 2, n * band + (band - height) // 2
        return x, y, x + width, y + height
    cell, inset = layout["cell"], layout["inset"]
    row, column = divmod(n, layout["columns"])
    x, y = column * cell + inset, row * cell + inset
    return x, y, x + cell - 2 * inset, y + cell - 2 * inset


def cell_guide(entry, source):
    """A cell's own guide: the kind's usual guide, or a plain grey square for kinds painted from words alone."""
    if entry["kind"] == "guided":
        return guides.enlarged(source)
    if entry["kind"] == "silhouette":
        return guides.silhouette(source)
    if entry["kind"] == "layout":
        options = dict(entry.get("layout", {}))
        return guides.layout(options.pop("name"), **options)
    if entry["kind"] == "widget":  # enlarged at its own proportions, clear texels flat magenta
        big = source.convert("RGBA").resize((source.width * 16, source.height * 16), Image.NEAREST)
        image = Image.new("RGB", big.size, guides.MAGENTA)
        image.paste(big.convert("RGB"), mask=big.getchannel("A").point(lambda a: 255 if a > 0 else 0))
        return image
    return Image.new("RGB", (16, 16), (160, 160, 160))


def build_sheet(name, entries, library, sources, words, art=None):
    """One request that paints up to six textures, each in its own cell of a 3 by 2 sheet.

    Image 1 holds every cell's guide on magenta; the style reference follows. Material and family words shared by
    the cells are said once, then each cell's own words. Returns the job and, per cell, (source, tint, hash): the
    hash covers everything that decides that cell's painting except its position, so a cell repainted on another
    sheet, or alone, still counts as current."""
    for entry in entries:
        item_contract(entry, sources, grouped=True)
    art = art or Art(ART)
    layout = sheet_layout(entries[0])
    capacity = layout["columns"] * layout["rows"]
    if not 1 <= len(entries) <= capacity:
        raise ValueError(f"sheet {name} has {len(entries)} cells; it holds 1 to {capacity}")
    guide = Image.new("RGB", (layout["width"], layout["height"]), guides.MAGENTA)
    shared, cells, info = [], [], []
    reference = reference_image(words, library) if entries[0].get("reference", True) else None
    # The reference's own bytes, kept beside each cell's hash (not in it, so cells painted before this was recorded
    # keep their hash): replacing the image at the same path repaints the cells that used it.
    reference_sha = sha(reference) if reference is not None else None
    for n, entry in enumerate(entries):
        target, kind = entry["target"], entry["kind"]
        if kind not in words["sheet"]["cells"]:
            raise ValueError(f"{target}: a {kind} texture can't be painted on a sheet")
        source = sources.image(target) if sources.has(target) else None
        tint = tints(entry, source, sources)
        box = cell_box(n, layout, source.width / source.height if source is not None else 1.0)
        # Flat guides keep hard edges; a layout guide's greys are smooth, so it is resampled smoothly.
        resample = Image.LANCZOS if kind == "layout" else Image.NEAREST
        piece = cell_guide(entry, source).convert("RGB").resize((box[2] - box[0], box[3] - box[1]), resample)
        guide.paste(piece, box[:2])
        own = []
        if entry.get("object"):
            for layer, _, _, text in art.rules(entry["object"], target):
                if layer in ("material", "family"):
                    shared += [text] if text not in shared else []
                else:
                    own.append(text)
        else:
            own.append("Subject: " + entry["brief"])
        if tint:
            own.append(words["tint"])
        body = words["sheet"]["cells"][kind] + " " + " ".join(own)
        row, column = divmod(n, layout["columns"])
        cells.append(f"Cell {n + 1} (row {row + 1}, column {column + 1}): {body}")
        shared_here = [t for layer, _, _, t in (art.rules(entry["object"], target) if entry.get("object") else [])
                       if layer in ("material", "family")]
        hashed = {"body": body, "shared": shared_here, "guide": sha(canvas.png(piece)), "common": words["common"],
                  "sheet": words["sheet"]["text"], "reference": words.get("reference_image"),
                  "quality": entry.get("quality", "high")}
        if entry.get("sprite"):  # only when set, so every other cell keeps its hash
            hashed["sprite"] = SPRITE
        info.append((source, tint, sha(hashed), reference_sha))
    parts = [words["common"], words["sheet"]["text"].format(count=len(entries), columns=layout["columns"],
                                                             rows=layout["rows"])]
    images = [(f"sheet guide {name}", canvas.png(guide))]
    if reference is not None:
        images.append((f"style reference {words['reference_image']}", reference))
        parts.append(words["reference"].format(n=len(images)))
    if shared:
        parts.append(words["sheet"]["shared"] + " " + " ".join(shared))
    parts += cells
    if len(entries) < capacity:
        parts.append(words["sheet"]["empty"])
    sprite = entries[0].get("sprite", False)  # a sheet holds one family and kind, so its cells agree
    if sprite:
        parts.append(SPRITE)
    job = canvas.Job(prompt=" ".join(parts), quality=entries[0].get("quality", "high"), images=images,
                     size=layout["size"], tags={"sheet": name, "targets": [e["target"] for e in entries]},
                     background="transparent" if sprite else "")
    return job, info


def decode_painting(raw, entries):
    """Catch accidental loss of an illustrated item's alpha before any RGB conversion."""
    image = Image.open(io.BytesIO(raw))
    sprite = bool(entries[0].get("sprite"))
    for entry in entries:
        if ":item/" not in entry["target"] or entry["kind"] != "silhouette":
            continue
        alpha = image.convert("RGBA").getchannel("A").getextrema()
        if bool(entry.get("sprite")) != sprite or sprite != (alpha[0] < 128 <= alpha[1]):
            raise ValueError(f"Ambiguous item alpha for {entry['target']}. "
                             "Classify the model and layer in docs/canvas-items.md before conversion.")
    return image.convert("RGBA" if sprite else "RGB")


def finish_sheet(name, entries, raw, info, library, sources):
    """Cut a painted sheet into its cells and finish each as its own kind. Returns (master, record, resource,
    entry) per cell; masters keep the cell's painted size (480 by default, less after a tile's seam). Each record
    keeps the canvas size the model returned and the cell's crop, before any resizing."""
    for entry in entries:
        item_contract(entry, sources, grouped=True)
    painted = decode_painting(raw, entries)
    layout = sheet_layout(entries[0])
    returned = list(painted.size)
    if painted.size != (layout["width"], layout["height"]):
        painted = painted.resize((layout["width"], layout["height"]), Image.LANCZOS)
    done = []
    for n, (entry, (source, tint, digest, reference_sha)) in enumerate(zip(entries, info)):
        box = cell_box(n, layout, source.width / source.height if source is not None else 1.0)
        master, record = finish_one(entry, painted.crop(box), source, tint, library, size=None)
        record.update(kind=entry["kind"], anchors=[], sheet=name, cell=n + 1, cell_sha256=digest,
                      reference_sha256=reference_sha,
                      grid=f"{layout['columns']}x{layout['rows']}", canvas=layout["size"], returned=returned,
                      crop=list(box),
                      layout=layout_source(entry, entry["target"], sources))
        done.append((master, record, entry["target"], entry))
    return done


def frame_order(meta, count):
    """The distinct frames of an animation in the order it first shows them."""
    order = []
    for index, _ in timeline(meta, count):
        if index not in order:
            order.append(index)
    return order


def frame_batches(entries, sources):
    """ENTRIES with each frame-sheet texture (FRAME_SHEETS) replaced by its sheets: entries of kind "frames", each
    painting up to twelve frames. A later sheet keeps its predecessor's last two frames as retained cells and waits
    for it (its anchors); the last sheet of several also receives the first two frames to close the loop. Each is
    named after its first new frame, TEXTURE@NN."""
    layout = sheet_layout(FRAME_SHEET)
    capacity, overlap = layout["columns"] * layout["rows"], FRAME_SHEET["overlap"]
    found = []
    for entry in entries:
        texture = entry["target"]
        if texture not in FRAME_SHEETS or not sources.has(texture) or sources.animation(texture) is None:
            found.append(entry)
            continue
        frames, meta = sources.frames(texture)
        order = frame_order(meta, len(frames))
        # A plan may have put the texture's still cell on a shared sheet; its frame sheets are requests of their
        # own, so the sheet keys go, or units() would group every batch as one sheet and paint only the first.
        entry = {k: v for k, v in entry.items() if k not in ("sheet", "grid", "canvas")}
        batches, start = [], 0
        while start < len(order):
            kept = order[max(0, start - overlap):start]
            new = order[start:start + capacity - len(kept)]
            batches.append((kept, new))
            start += len(new)
        for n, (kept, new) in enumerate(batches):
            anchors = sorted({f"{texture}@{order[0]:02d}", f"{texture}@{batches[n - 1][1][0]:02d}"}) if n else []
            found.append(dict(entry, kind="frames", cell_kind=entry["kind"], texture=texture,
                              target=f"{texture}@{new[0]:02d}", frames=new, keep=kept, sheet_index=n,
                              sheets=len(batches), anchors=anchors,
                              loop=order[:overlap] if n and n == len(batches) - 1 else []))
    return found


def on_magenta(image, size):
    """IMAGE resized to SIZE over flat magenta, so a cut-out frame shows the space the game cuts away."""
    ground = Image.new("RGBA", size, guides.MAGENTA + (255,))
    ground.alpha_composite(image.convert("RGBA").resize(size, Image.LANCZOS))
    return ground.convert("RGB")


def build_frames(entry, library, sources, words, art=None):
    """One sheet of a frame-sheet texture (an entry from frame_batches): (job, finisher).

    The first sheet is the appearance pass: each cell's guide is the game's frame at that moment, as its kind guides
    it, with the style reference. A later sheet is an animation pass, as in the Tile Lab: Image 1 holds the retained
    frames already painted and, where the game's frames keep one silhouette, copies of the first painted frame to
    edit; Image 2 is the game's frames in the matching cells as motion reference; Image 3 is the first painted frame,
    the permanent master; the last sheet adds the loop's opening frames. The finisher cuts each new cell into its
    own master, TEXTURE@NN, finished as its kind against its own game frame."""
    art = art or Art(ART)
    texture, kind = entry["texture"], entry["cell_kind"]
    frames, meta = sources.frames(texture)
    order = frame_order(meta, len(frames))
    first = order[0]
    layout = sheet_layout(FRAME_SHEET)
    capacity = layout["columns"] * layout["rows"]
    cells = list(entry["keep"]) + list(entry["frames"])
    cell_entry = dict(entry, kind=kind, target=texture)
    tint = tints(cell_entry, frames[first], sources)
    still = all(f.getchannel("A").tobytes() == frames[first].getchannel("A").tobytes() for f in frames)
    animation_pass = entry["sheet_index"] > 0
    painted_frame = lambda index: Image.open(library.master_path(f"{texture}@{index:02d}"))
    master = painted_frame(first) if animation_pass else None
    guide = Image.new("RGB", (layout["width"], layout["height"]), guides.MAGENTA)
    motion = Image.new("RGB", (layout["width"], layout["height"]), guides.MAGENTA)
    lines, said = [], words["frames"]
    for n, index in enumerate(cells):
        box = cell_box(n, layout)
        size = (box[2] - box[0], box[3] - box[1])
        game = cell_guide(cell_entry, frames[index]).convert("RGB").resize(
            size, Image.LANCZOS if kind == "layout" else Image.NEAREST)
        if index in entry["keep"]:
            piece, say = on_magenta(painted_frame(index), size), said["retained"]
        elif animation_pass and still:
            piece, say = on_magenta(master, size), said["advance"]
        else:
            piece, say = game, said["first"] if index == first else said["advance"]
        guide.paste(piece, box[:2])
        motion.paste(game, box[:2])
        row, column = divmod(n, layout["columns"])
        lines.append(f"Cell {n + 1} (row {row + 1}, column {column + 1}): frame {order.index(index) + 1} of "
                     f"{len(order)}; {say}")
    parts = [words["common"], said["sheet"].format(count=len(cells), columns=layout["columns"], rows=layout["rows"])]
    images = [(f"frame sheet {entry['sheet_index'] + 1} of {entry['sheets']} for {texture}", canvas.png(guide))]
    if animation_pass:
        images.append((f"motion reference for {texture}", canvas.png(motion)))
        images.append((f"permanent master {texture}@{first:02d}", canvas.png(on_magenta(master, (1024, 1024)))))
        parts.append(said["animation"].format(motion=2, master=3))
        if still:
            parts.append(said["copies"])
        else:  # a moving silhouette (fire): fire_1's later sheets left the top of taller frames unpainted
            parts.append(said["shape"])
    else:
        parts.append(said["appearance"] + " " + words["sheet"]["cells"][kind])
        reference = reference_image(words, library) if entry.get("reference", True) else None
        if reference is not None:
            images.append((f"style reference {words['reference_image']}", reference))
            parts.append(words["reference"].format(n=len(images)))
    if entry["loop"]:
        for index in entry["loop"]:
            images.append((f"loop opening {texture}@{index:02d}", canvas.png(on_magenta(painted_frame(index),
                                                                                         (512, 512)))))
        parts.append(said["loop"].format(first=len(images) - 1, second=len(images)))
    elif entry["sheets"] == 1:
        parts.append(said["whole"])
    else:
        parts.append(said["continue"])
    if kind == "tile":
        parts.append(said["tile"])
    steps = timeline(meta, len(frames))
    parts.append(said["timing"].format(ms=steps[0][1] * 50, seconds=sum(t for _, t in steps) / 20))
    if tint:
        parts.append(words["tint"])
    if entry.get("object"):
        parts += [text for _, _, _, text in art.rules(entry["object"], texture)]
    else:
        parts.append("Subject: " + entry["brief"])
    parts += lines
    if len(cells) < capacity:
        parts.append(words["sheet"]["empty"])
    if entry.get("sprite"):
        parts.append(SPRITE)
    job = canvas.Job(prompt=" ".join(parts), quality=entry.get("quality", "high"), images=images, size=layout["size"],
                     tags={"sheet": f"{texture} frames {entry['sheet_index'] + 1}",
                           "targets": [f"{texture}@{index:02d}" for index in entry["frames"]]},
                     background="transparent" if entry.get("sprite") else "")

    def finisher(raw):
        painted = Image.open(io.BytesIO(raw)).convert("RGBA" if entry.get("sprite") else "RGB")
        returned = list(painted.size)
        if painted.size != (layout["width"], layout["height"]):
            painted = painted.resize((layout["width"], layout["height"]), Image.LANCZOS)
        done = []
        for n, index in enumerate(cells):
            box = cell_box(n, layout)
            if index in entry["keep"]:  # a retained frame stays as approved; say how far the model moved it
                kept = np.asarray(on_magenta(painted_frame(index), (64, 64)), dtype=np.int16)
                back = np.asarray(on_magenta(painted.crop(box), (64, 64)), dtype=np.int16)
                drift = float(np.abs(kept - back).mean())
                if drift > 24:
                    print(f"check {texture}: retained frame {index} came back {drift:.0f} levels off its approved "
                          f"painting; look for a sheet that restyled its anchors")
                continue
            resource = f"{texture}@{index:02d}"
            frame_master, record = finish_one(dict(cell_entry, target=resource), painted.crop(box), frames[index],
                                              tint, library, size=None)
            record.update(kind=kind, anchors=entry["anchors"], texture=texture, frame=index,
                          sheet=f"{texture} frames {entry['sheet_index'] + 1}", cell=n + 1,
                          grid=f"{layout['columns']}x{layout['rows']}", canvas=layout["size"], returned=returned,
                          crop=list(box), layout=f"frame {index} of {texture} from {sources.origin(texture)}")
            done.append((frame_master, record, resource, entry))
        return done

    return job, finisher


def units(entries):
    """Plan entries grouped into requests, in plan order: entries naming the same "sheet" paint together."""
    found, sheets = [], {}
    for entry in entries:
        name = entry.get("sheet")
        if name is None:
            found.append((None, [entry]))
        elif name in sheets:
            sheets[name].append(entry)
        else:
            sheets[name] = [entry]
            found.append((name, sheets[name]))
    return found


def intact_master(library, resource, record):
    path = library.master_path(resource)
    return (record.get("resource") == resource and path.is_file()
            and record.get("sha256") == sha(path.read_bytes()))


def current_cell(library, target, name, digest, reference_sha=None):
    """Whether a texture's master was painted from exactly these words and guide, with this style reference, on
    this sheet or any other: the hash leaves out the sheet and position, so regrouping sheets never repaints an
    unchanged cell."""
    path = library.master_path(target).with_suffix(".json")
    if not path.is_file():
        return False
    record = json.loads(path.read_text(encoding="utf-8"))
    if record.get("cell_sha256") != digest or record.get("reference_sha256") != reference_sha:
        return False
    if not intact_master(library, target, record):
        raise ValueError(f"Check the recorded master for {target} before requesting another sheet")
    return True


def prepare(name, entries, library, sources, words, art, repaint=False):
    """The request for one unit and how to finish its response: (job, finisher), or (None, None) when every cell
    of a sheet is current. A sheet that isn't saved as a whole paints only its cells that changed: several as a
    smaller sheet, one alone as an ordinary request."""
    if entries[0]["kind"] == "frames":
        return build_frames(entries[0], library, sources, words, art)
    if name is None:
        entry = entries[0]
        job, source, tint = build(entry, library, sources, words, art)
        return job, lambda raw: [d + (entry,) for d in finish(entry, raw, source, tint, library, sources)]
    job, info = build_sheet(name, entries, library, sources, words, art)
    if repaint and library.raw(job) is None:
        changed = [(e, i) for e, i in zip(entries, info)
                   if not current_cell(library, e.get("save_as", e["target"]), name, i[2], i[3])]
        if not changed:
            return None, None
        if len(changed) == 1:
            entry, (_, _, digest, reference_sha) = changed[0]
            return alone(name, entry, digest, reference_sha, library, sources, words, art)
        if len(changed) < len(entries):
            return prepare(name, [e for e, _ in changed], library, sources, words, art, repaint)
    return job, lambda raw: finish_sheet(name, entries, raw, info, library, sources)


def alone(name, entry, digest, reference_sha, library, sources, words, art):
    """One cell of sheet NAME painted as an ordinary request: its records still name the sheet and keep the cell's
    hashes, so the sheet sees it as current."""
    single, finisher = prepare(None, [entry], library, sources, words, art)
    return single, lambda raw: [(m, dict(r, sheet=name, cell_sha256=digest, reference_sha256=reference_sha), res, e)
                                for m, r, res, e in finisher(raw)]


class Painted:
    """An existing request and the master records that identify its selected cells."""

    def __init__(self, library, name, cells):
        if not isinstance(name, str) or len(name) != 64 or any(c not in "0123456789abcdef" for c in name):
            raise ValueError("Invalid saved job digest")
        self._name = name
        request = json.loads((library.root / "jobs" / name / "request.json").read_text(encoding="utf-8"))
        if canvas.digest(canvas.encode({k: request[k] for k in ("params", "images")})) != name:
            raise ValueError(f"Saved request does not match job {name[:12]}")
        self.prompt = request["params"]["prompt"]
        self.transparent = request["params"].get("background") == "transparent"
        digest = sha(self.prompt.encode("utf-8"))
        targets = (request.get("tags") or {}).get("targets")
        self.records = {}
        for entry, old in cells:
            resource = entry.get("save_as", entry["target"])
            if (old.get("resource") != resource or old.get("prompt_sha256", digest) != digest
                    or (targets and (entry["target"] not in targets or not old.get("crop")))
                    or (old.get("canvas") and old["canvas"] != request["params"]["size"])):
                raise ValueError(f"Saved painting does not match {resource} and job {name[:12]}")
            self.records[resource] = old

    def name(self):
        return self._name

    def provenance(self, library, resource):
        # Finishing changes the image and its checks. It cannot change the words that painted it or fill in
        # unrecorded history. In particular, leave missing rules absent and changed rules visibly stale.
        old = self.records.get(resource)
        path = library.master_path(resource).with_suffix(".json")
        if not old or json.loads(path.read_text(encoding="utf-8")) != old:
            raise ValueError(f"Master record changed during refinish of {resource}")
        return {k: old[k] for k in ("job", "origin", "plan", "style", "object", "target", "prompt_sha256",
                                    "resource", "rules", "anchors", "layout", "texture", "frame") if k in old}


def painted_units(name, entries, library, sources, words, art):
    """Refinish sheet NAME from the requests that actually painted its cells, read from their masters' records:
    the whole sheet, a smaller sheet of changed cells, or one cell alone. Each cell is cut from its own request's
    saved response at its recorded crop, so nothing is rebuilt from today's words. Returns
    ([(job, finisher)], notes); a cell with no master is noted."""
    by_job, notes = {}, []
    for entry in entries:
        item_contract(entry, sources, grouped=True)
        path = library.master_path(entry.get("save_as", entry["target"])).with_suffix(".json")
        record = json.loads(path.read_text(encoding="utf-8")) if path.is_file() else {}
        if not record.get("job"):
            notes.append(f"not painted: {entry['target']}")
            continue
        if "frame" in entry and (record.get("frame") != entry["frame"] or record.get("texture") != entry["texture"]):
            raise ValueError(f"Wrong frame record for {entry['target']}")
        if ("frame" in entry or "cell" in record) and not record.get("crop"):
            raise ValueError(f"Missing recorded crop for {entry['target']}")
        by_job.setdefault(record["job"], []).append((dict(entry, kind=record.get("kind", entry["kind"])), record))
    found = []
    for painted, cells in by_job.items():
        job = Painted(library, painted, cells)

        def finisher(raw, cells=cells, transparent=job.transparent):
            done = []
            image = decode_painting(raw, [dict(entry, sprite=transparent) for entry, _ in cells])
            for entry, old in cells:
                entry = dict(entry, sprite=transparent)
                source = sources.image(entry["target"])
                keep_cell = {k: old[k] for k in ("sheet", "cell", "cell_sha256", "reference_sha256", "grid", "canvas",
                                                 "returned", "crop") if k in old}
                if old.get("crop"):  # cut from a sheet, as finish_sheet did when it was painted
                    size = tuple(int(v) for v in old["canvas"].split("x")) if old.get("canvas") else image.size
                    x0, y0, x1, y1 = old["crop"]
                    if not (0 <= x0 < x1 <= size[0] and 0 <= y0 < y1 <= size[1]):
                        raise ValueError(f"Invalid recorded crop for {entry['target']}")
                    sheet = image if image.size == size else image.resize(size, Image.LANCZOS)
                    master, record = finish_one(entry, sheet.crop(tuple(old["crop"])), source, old.get("tint", False),
                                                library, size=None)
                    record.update(kind=entry["kind"], **keep_cell)
                    done.append((master, record, entry["target"], entry))
                else:  # painted alone
                    for master, record, resource, e in [d + (entry,) for d in finish(
                            entry, raw, source, old.get("tint", False), library, sources)]:
                        record.update(keep_cell)
                        done.append((master, record, resource, e))
            return done
        found.append((job, finisher))
    return found, notes


def finish(entry, raw, source, tint, library, sources):
    """Turn a response into (master, record, resource) tuples. Only keep() publishes them."""
    kind = entry["kind"]
    policy = item_contract(entry, sources)
    if policy:
        if tint:
            raise ValueError("Cannot tint an independent illustration")
        master, receipt, _ = items.painted_cell(raw, policy, entry.get("padding", 0))
        record = dict(kind=kind, anchors=entry.get("anchors", []), layout="independent transparent cell",
                      alpha=True, tint=False, wrap=False, sprite=True, painted_item=receipt)
        return [(master, record, entry["target"])]
    painted = decode_painting(raw, [entry])
    if kind == "panorama":
        wrapped = guides.wrap_horizontally(painted)
        record = {"kind": kind, "wrap": False, "tint": False, "alpha": False, "calibrate": 0.0, "anchors":
                  entry.get("anchors", []), "layout": "none"}
        prefix = entry["target"].rsplit("_", 1)[0]
        faces = [(face, dict(record), f"{prefix}_{index}")
                 for index, face in enumerate(guides.cube_faces(wrapped, 1024))]
        return faces + [(wrapped, dict(record, kind="panorama-source"), entry["target"] + "_equirectangular")]
    if kind == "door":
        top, bottom = guides.split_door(painted)
        done = [finish_one(dict(entry, kind="face"), top, source, tint) + (entry["target"],),
                finish_one(dict(entry, kind="face", target=entry["bottom"]), bottom, sources.image(entry["bottom"]),
                           tint) + (entry["bottom"],)]
    else:
        if entry.get("facesheet"):  # each face back into its UV rectangle, on magenta like an in-place guide
            painted = facesheet.pack(painted, facesheet.faces(entry["boxes"], source), source)
        done = [finish_one(entry, painted, source, tint, library) + (entry["target"],)]
    for master, record, resource in done:
        record.update(kind=kind, anchors=entry.get("anchors", []), layout=layout_source(entry, resource, sources))
    return done


def layout_source(entry, resource, sources):
    """Where a master's layout came from, for the source log."""
    kind = entry["kind"]
    if kind == "door":
        kind = entry.get("guide", "silhouette" if entry["target"].startswith("minecraft:") else "guided")
    if kind == "guided" and entry.get("facesheet"):
        return f"face-work sheet: faces of {resource} from {sources.origin(resource)}, packed back to their UVs"
    if kind == "guided":
        return f"traced: enlarged {resource} from {sources.origin(resource)}"
    if kind == "silhouette":
        return f"shape only: alpha of {resource} from {sources.origin(resource)}"
    if kind == "overlay":
        return f"own base {entry['base']}"
    if kind == "layout":
        return f"own guide {entry.get('layout', {}).get('name')}"
    return "none" 


def finish_one(entry, painted, source, tint, library=None, size=1024):
    """One painted texture to a master. size is the master's width when the source has alpha (None: as painted)."""
    if entry["target"] in items.REVIEWED:
        raise ValueError("Finish the transparent original with its item policy before resizing")
    kind = entry["kind"]
    if kind == "tile":
        master = canvas.seamless(painted)
    elif kind == "layout":
        master = guides.periodic(painted)
    elif kind == "overlay":
        base = Image.open(library.master_path(entry["base"])).convert("RGB")
        master = guides.overlay(base, painted)
    elif entry.get("wrap") == "x":  # a guided side face that repeats left to right: grass, snow or nylium over dirt
        master = canvas.seamless_x(painted)
    else:
        master = painted
    # Players know the game's and Create's colours (asurine is blue, crimsite red), so paintings of them are pulled
    # toward their own texture's colour; a tile's guide is a grey square, so nothing else carries it. Coppermine's
    # own art keeps the painted colour.
    strength = entry.get("calibrate", 0.6 if entry["target"].startswith(("minecraft:", "create:")) else 0.0)
    alpha = source is not None and source.getchannel("A").getextrema()[0] < 255
    sprite = bool(entry.get("sprite")) and alpha and painted.mode == "RGBA"
    if sprite:
        master = guides.sprite_alpha(painted, source, size)
    elif alpha and kind == "widget":  # a band keeps its own proportions; the pack cuts it (guides.gui_edition)
        master = master.convert("RGBA")
    elif alpha:
        master = guides.apply_alpha(master, source, size)
    elif master.mode == "RGBA":  # asked for as a sprite, but the game's texture is solid
        master = master.convert("RGB")
    # An entity skin is measured where its model shows it: off the model a skin may be opaque (the parrots),
    # which would skew the colour pulled toward and raise false checks. The game's alpha still makes the edition.
    seen = guides.on_model(source, entry["boxes"]) if source is not None and entry.get("boxes") else source
    found = guides.checks(master, seen)
    spilled = found["magenta"] if seen is source else guides.checks(master, source)["magenta"]
    solid_spill = (not alpha and spilled > 0 and source is not None
                   and not guides.spill_mask(np.asarray(source.convert("RGBA"))).any())
    if kind in ("guided", "silhouette", "face", "screen", "widget") and (alpha or solid_spill):  # kinds whose guide is drawn on magenta
        # Before any colour change: calibration would shift leftover magenta out of reach and skew its statistics.
        # A solid texture has no magenta in its guide, but the model sometimes invents some (the birch log); it is
        # refilled too, unless the game's own texture has magenta-hued pixels.
        master = guides.despill(master.convert("RGBA"))
        if not alpha:
            master = master.convert("RGB")
    if tint or strength:
        rgb = master.convert("RGB")
        own = np.asarray(master.getchannel("A")) >= 128 if sprite else None  # measure the subject, not clear space
        rgb = guides.neutral(rgb, seen, own) if tint else guides.calibrate(rgb, seen, strength, own)
        if sprite:
            rgb.putalpha(master.getchannel("A"))
            master = rgb
        else:
            master = guides.apply_alpha(rgb, source, size) if alpha else rgb
    if sprite:
        found["cover"] = round(guides.sprite_cover(master, source), 3)
    record = {"kind": kind, "wrap": kind in WRAP, "tint": tint, "alpha": alpha, "calibrate": strength, "checks": found}
    if sprite:
        record["sprite"] = True
        if found["cover"] < SPRITE_THIN:
            print(f"check {entry['target']}: the sprite covers {found['cover']:.0%} of the game's shape; its stems or "
                  f"strands are thinner than the game's, so look for words asking for thin, airy or sparse growth")
    if kind not in WRAP and entry.get("wrap") == "x":
        record["wrap"] = "x"
    if found["dark_intrusion"] > 0.02 or found["magenta"] > 0.02:
        # A refill hides a part painted in the wrong place, so large ones are reported for review, never trusted.
        print(f"check {entry['target']}: {found['dark_intrusion']:.1%} near-black where the game's texture is light, "
              f"{found['magenta']:.1%} guide magenta refilled; look at it before using it")
    for box in entry.get("boxes") or []:
        if "head" not in box[0] or source is None:
            continue
        drift = guides.face_drift(master, source, box)
        if drift is not None:
            found.setdefault("face", {})[box[0]] = list(drift)
        if guides.face_drifted(drift):
            print(f"check {entry['target']}: the {box[0]}'s face matches the game's best {drift[2]:+d},{drift[3]:+d} "
                  f"texels off its square ({drift[1]:.2f} against {drift[0]:.2f} in place); look for a face painted "
                  f"as one portrait across the head, or features moved")
    if found.get("grid", 0) >= 3.0 and kind != "tile":
        print(f"check {entry['target']}: grid {found['grid']:.1f}, its edges follow the game's pixel grid; look for "
              f"pixels copied as squares (straight-line designs score high too)")
    return master, record


def selected(plan, only, art=None):
    """Plan entries to paint. {"object": ASSET} expands to one entry per face of that object's description; an
    object with no description is reported and skipped, never described automatically."""
    entries = []
    for entry in plan["jobs"]:
        if entry.get("rejected"):
            print(f"rejected {entry.get('target') or entry['object']}: {entry['rejected']}")
        elif "object" in entry and "target" not in entry:
            try:
                entries += [dict(e, **{k: v for k, v in entry.items() if k != "object"})
                            for e in (art or Art(ART)).entries(entry["object"])]
            except KeyError as exc:
                print(f"missing description: {exc.args[0]}")
        elif entry["kind"] not in ("derive", "recolor", "state"):
            entries.append(entry)
    # A door has a single request and two outputs. Pick it once for either half.
    return [e for e in entries if not only or e["target"] in only or e.get("object") in only
            or (e["kind"] == "door" and e.get("bottom") in only)]


def stored_resources(entries, library):
    """Include saved frame masters even when the source strip or its timeline has since changed."""
    for target in unit_resources(entries):
        yield target
        path = library.master_path(target)
        for frame in sorted(path.parent.glob(f"{path.stem}@*.png")):
            stem, _, number = frame.stem.rpartition("@")
            if stem == path.stem and number.isascii() and number.isdigit() and number == f"{int(number):02d}":
                yield f"{target}@{number}"


def retire_rejected(plan, library, art=None, dry_run=False, plan_name=None):
    """Move the masters a plan painted from its rejected entries into history, so pack can never ship them. An
    object entry marked rejected retires every face of that object. A master painted by another plan (a repaint
    of the same texture) is the rejection's replacement and stays."""
    for entry in plan["jobs"]:
        if not entry.get("rejected"):
            continue
        entries = [entry] if "target" in entry else (art or Art(ART)).entries(entry["object"])
        for target in stored_resources(entries, library):
            record_path = library.master_path(target).with_suffix(".json")
            if not record_path.is_file():
                continue
            if json.loads(record_path.read_text(encoding="utf-8")).get("plan") != plan_name:
                continue
            if dry_run:
                if library.master_path(target).exists():
                    print(f"would retire rejected master {target} to history")
            elif library.reject(target, entry["rejected"]):
                print(f"retired rejected master {target} to history")


def register_derived(plan, library):
    """Record textures built at pack time from another texture's master: ones a mod composes from pieces of
    another (derive, in derived.json), colour variants (recolor, in recolored.json) and a mob's states that change
    a few of its skin's texels (state, in states.json)."""
    for entry in plan["jobs"]:
        if entry.get("kind") in ("derive", "recolor", "state") and not entry.get("rejected"):
            canvas.require_editable(library, entry["target"])
            canvas.require_editable(library, entry["from"])
    found = {}
    for kind, name in (("derive", "derived.json"), ("recolor", "recolored.json"), ("state", "states.json")):
        path = library.root / name
        known = json.loads(path.read_text(encoding="utf-8")) if path.is_file() else {}
        for entry in plan["jobs"]:
            if entry.get("kind") == kind and not entry.get("rejected") and entry["target"] not in ROLL_FRAMES \
                    and entry["target"] not in LIT_FROM:
                known[entry["target"]] = entry["from"]  # a rolled machine face has its own pack step
        if known:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(json.dumps(known, indent=2, sort_keys=True), encoding="utf-8")
        found[kind] = known
    return found["derive"]


def paintable(entry, library, sources, coming=()):
    """Whether an entry can be painted in this run; says why not. COMING holds the targets this run may still paint:
    an anchor among them is waited for rather than missing."""
    if entry["kind"] == "overlay" and entry["base"] not in coming and not library.master_path(entry["base"]).is_file():
        print(f"skip {entry['target']}: paint its base {entry['base']} first")
    elif any(not library.master_path(a).is_file() and a not in coming for a in entry.get("anchors", [])):
        print(f"skip {entry['target']}: an anchor has no master yet")
    elif entry["target"] in LIGHT_FRAMES and animated(entry["target"], sources) and not still_shape(entry["target"], sources):
        print(f"skip {entry['target']}: its frames change their shape, so fixed light cannot carry them")
    elif (animated(entry["target"], sources) and entry["target"] not in LIGHT_FRAMES) \
            or (entry.get("bottom") and animated(entry["bottom"], sources)):
        # One square master would freeze the game's frames; animated textures wait for an animation profile.
        print(f"skip {entry['target']}: animated (frames and .mcmeta need their own profile)")
    else:
        return True
    return False


def keep(done, job, plan_name, library, sources, words, art, verb, out=None):
    """Save a unit's finished masters with the record of what painted them; with out, into that folder (one
    sub-folder per sheet or single request) instead of the library's masters, so trials never replace a master."""
    for master, record, resource, entry in done:
        if record.get("kind") == "panorama-source" and out is None:
            library.save_master(resource, master, record)  # retain the existing sidecar format
            continue
        resource = entry.get("save_as", resource)  # an alternative painting keeps its own master beside the texture's
        if isinstance(job, Painted):
            record.pop("anchors", None)
            record.pop("layout", None)
            record.update(job.provenance(library, resource))
        else:
            record.update(job=job.name(), origin=sources.origin(entry["target"]) if sources.has(entry["target"]) else None,
                          plan=plan_name, style=words["style_id"], object=entry.get("object"), target=entry["target"],
                          prompt_sha256=sha(job.prompt.encode("utf-8")), resource=resource,
                          rules=recorded_rules(entry, words, art, on_sheet="cell" in record))
        if out is None:
            master = keep_repairs(master, record, resource, library, sources)
            path = library.save_master(resource, master, record)
        else:
            namespace, rest = resource.split(":", 1)
            path = Path(out) / (record.get("sheet") or "single") / namespace / f"{rest}.png"
            path.parent.mkdir(parents=True, exist_ok=True)
            master.save(path)
            path.with_suffix(".json").write_text(json.dumps(record, indent=2, sort_keys=True), encoding="utf-8")
        note = ""
        if record["wrap"] is True:
            note = " " + tiling.describe(tiling.seam_report(canvas.shrink(master, 64, wrap=True)))
        print(f"{verb} {resource} -> {path.name}{note}")


def keep_repairs(master, record, resource, library, sources):
    """MASTER with the masked repairs recorded on the saved master applied again, when it is finished from the same
    painting (a refinish); a new painting drops them, since they were made for the old one."""
    path = library.master_path(resource).with_suffix(".json")
    if not path.is_file():
        return master
    saved = json.loads(path.read_text(encoding="utf-8"))
    if not saved.get("repairs"):
        return master
    if saved.get("job") != record.get("job"):
        print(f"{resource}: a new painting replaces one with {len(saved['repairs'])} masked repair(s); they are dropped")
        return master
    repaired = repairs.reapply(master, saved["repairs"], sources.image(resource), library)
    record["repairs"] = saved["repairs"]
    return repaired


def plan_boxes(target, folder=None):
    """The model boxes the paint plans give TARGET (an entity skin), or None."""
    for path in sorted(Path(folder or ART / "plans/paint").glob("*.json")):
        for job in json.loads(path.read_text(encoding="utf-8")).get("jobs", []):
            if job.get("target") == target and job.get("boxes"):
                return [tuple(box) for box in job["boxes"]]
    return None


def within_budget(spent, budget, requests=1):
    return math.isfinite(budget) and spent + REQUEST_ESTIMATE * requests <= budget


def repair_record(path, target, data):
    """Check the master and its provenance together before paying for or applying a repair."""
    try:
        record = json.loads(path.with_suffix(".json").read_text(encoding="utf-8"))
    except (OSError, ValueError):
        raise SystemExit(f"{target}: missing or unreadable master record") from None
    if (not isinstance(record, dict) or record.get("resource") != target or
            record.get("sha256") != canvas.digest(data) or not isinstance(record.get("repairs", []), list) or
            any(not isinstance(r, dict) or not r.get("job") for r in record.get("repairs", []))):
        raise SystemExit(f"{target}: invalid or mismatched master record")
    return record


def repair(args):
    """Masked repair (art/repair.py): one request repaints only the selected texels of finished masters."""
    library, sources = canvas.Library(), Sources()
    spec_path = Path(args.spec)
    if not spec_path.is_file():
        spec_path = ART / "repairs" / f"{args.spec}.json"
    spec, name = repairs.load(spec_path), spec_path.stem
    resolved, records = [], {}
    for piece in spec["pieces"]:
        target = piece["target"]
        if target in items.REVIEWED:
            raise ValueError(f"Use the transparent cell workflow to replace {target}")
        if target in records:
            raise SystemExit(f"{target}: combine all repair selections for this master in one piece")
        master_path = library.master_path(target)
        if not master_path.is_file():
            raise SystemExit(f"{target} has no master to repair")
        data = master_path.read_bytes()
        records[target] = repair_record(master_path, target, data)
        canvas.require_editable(library, target)
        source = sources.image(target)
        boxes = plan_boxes(target)
        mask = repairs.selection(piece, source, boxes)
        if any(piece.get(k) for k in ("texels", "rects", "faces")) and not mask.any():
            raise SystemExit(f"{target}: the selection lies only on texels the game leaves clear")
        with Image.open(io.BytesIO(data)) as opened:
            master = opened.copy()
        if records[target].get("size") != list(master.size):
            raise SystemExit(f"{target}: master dimensions disagree with its record")
        resolved.append((piece, master, source, mask, repairs.cells(piece, source, mask, boxes)))
    work, guide = repairs.sheets(resolved)
    words = spec["words"]
    job = canvas.Job(prompt=repairs.prompt(resolved, words), images=[("work sheet", canvas.png(work)),
                                                                      ("selection guide", canvas.png(guide))],
                     tags={"repair": name, "targets": [p["target"] for p in spec["pieces"]]})
    selected = sum(int(mask.sum()) for _, _, _, mask, _ in resolved)
    cells = sum(len(c) for *_, c in resolved)
    saved = library.raw(job)
    print(f"repair {name}: {selected} texels selected over {cells} cells; job {job.name()[:12]}; "
          + ("response saved, no request needed" if saved is not None else "1 paid request needed"))
    if args.dry_run:
        print("dry run: no changes or requests")
        return 0
    review = library.root / "review" / "repairs" / name
    review.mkdir(parents=True, exist_ok=True)
    work.save(review / "work.png")
    guide.save(review / "guide.png")
    print(f"work sheet and guide in {review}")
    if args.max_requests <= 0:
        print("prepared only: no request or change to masters")
        return 0
    if saved is None:
        spent, _ = library.spent()
        if not within_budget(spent, args.budget):
            raise SystemExit("the estimated request cost exceeds the available budget")
        data, paid = library.paint(job)
    else:
        data, paid = saved, False
    raw = Image.open(io.BytesIO(data))
    raw.save(review / "result.png")
    # A long request can outlive the inputs. Recheck the whole set before changing even its first master.
    for target, record in records.items():
        path = library.master_path(target)
        if not path.is_file() or repair_record(path, target, path.read_bytes()) != record:
            raise SystemExit(f"{target}: master or record changed during repair")
    slots = iter(facesheet.layout([c for *_, piece_cells in resolved for c in piece_cells])[3])
    before_after = []
    for piece, master, source, mask, piece_cells in resolved:
        piece_slots = [next(slots) for _ in piece_cells]
        if not mask.any():
            continue
        target = piece["target"]
        record = records[target]
        made = repairs.entry(job.name(), name, words, mask, piece_cells, piece_slots, library)
        record["repairs"] = [r for r in record.get("repairs", []) if r["job"] != job.name()] + [made]
        repaired = repairs.apply(master, raw, source, mask, piece_cells, piece_slots)
        library.save_master(target, repaired, record)
        before_after.append((master, repaired))
        print(f"repaired {target}: {int(mask.sum())} texels" + ("" if paid else " (from the saved response)"))
    if before_after:
        height = 256
        strip = Image.new("RGB", (len(before_after) * 2 * (height + 8), height), (24, 27, 34))
        for n, (before, after) in enumerate(before_after):
            for k, image in enumerate((before, after)):
                shown = Image.new("RGBA", image.size, (40, 40, 48, 255))
                shown.alpha_composite(image.convert("RGBA"))
                strip.paste(shown.convert("RGB").resize((height, height), Image.LANCZOS), ((2 * n + k) * (height + 8), 0))
        strip.save(review / "before-after.png")
    return 0


def unit_resources(group):
    """Resource names a paint unit supplies, including the separate cells of a sheet or animation."""
    resources = []
    for entry in group:
        if entry.get("kind") == "frames":
            resources.extend(f"{entry['texture']}@{index:02d}" for index in entry["frames"])
        elif entry.get("kind") == "panorama":
            prefix = entry["target"].rsplit("_", 1)[0]
            resources.extend(f"{prefix}_{index}" for index in range(6))
        else:
            resources.append(entry.get("save_as", entry["target"]))
            if entry.get("bottom"):
                resources.append(entry["bottom"])
    return resources


def finished(library, group, job, *, cached=False):
    """Whether every texture of a unit already has a master finished from this very request. Paint leaves such a
    unit alone; the finish command re-applies finishing. Re-finishing some 900 unchanged masters took three hours
    a run and filed a copy of each in history (#504)."""
    resources = unit_resources(group)
    # Public checkpoints retain the master and its job hash, but omit the paid
    # response. A partial match calls for recovery, never an automatic repurchase.
    name = job.name()
    matches = complete = 0
    for resource in resources:
        path = library.master_path(resource).with_suffix(".json")
        if path.is_file():
            record = json.loads(path.read_text(encoding="utf-8"))
            if record.get("job") == name:
                matches += 1
                complete += intact_master(library, resource, record)
    if matches and complete != len(resources) and not cached:
        raise ValueError(f"Incomplete masters for {name[:12]}. Recover the matching paintings or saved response first.")
    return complete == len(resources)


def editable_units(plan, only, art, library, sources):
    """Check every output before registering derivatives, retiring jobs or requesting any paintings."""
    for job in plan["jobs"]:
        if (job.get("kind") in ("derive", "recolor", "state") and not job.get("rejected")
                and job["target"] in items.REVIEWED):
            raise ValueError(f"Cannot derive an independent painted item: {job['target']}")
    entries = selected(plan, only, art)
    groups = units(frame_batches(entries, sources))
    for _, group in groups:
        for resource in unit_resources(group):
            canvas.require_editable(library, resource)
        for entry in group:
            if entry["kind"] == "overlay":
                canvas.require_editable(library, entry["base"])
    for name, group in groups:
        for entry in group:
            item_contract(entry, sources, grouped=name is not None)
    return groups


def paint(args):
    library, sources, art = canvas.Library(), Sources(), Art(ART)
    plan = json.loads(Path(args.plan).read_text(encoding="utf-8"))
    words = style(plan.get("style", DEFAULT_STYLE), art)
    plan_name = Path(args.plan).name
    remaining = editable_units(plan, args.only, art, library, sources)
    dry_run = args.dry_run or args.max_requests <= 0
    trial = args.out is not None
    if not dry_run and not trial:
        register_derived(plan, library)
    if not trial:
        retire_rejected(plan, library, art, dry_run=dry_run, plan_name=plan_name)
    spent, count = library.spent()
    print(f"Library {library.root}: {count} paid requests so far, about ${spent:.2f}")
    # Waves: a texture whose style anchor is painted in this run waits for it, so its request shows the new painting
    # (#504: villager clothes painted beside a new base skin were anchored on the old one).
    paid, failed, sent = 0, [], 0
    unchanged = []
    failed_resources = set()

    def anchors_of(group):
        anchors = {a for e in group for a in e.get("anchors", [])}
        anchors.update(e["base"] for e in group if e["kind"] == "overlay")
        return anchors.difference(unit_resources(group))

    def outputs(units_):
        return {resource for _, group, *_ in units_ for resource in unit_resources(group)}

    def fail(label, group, reason):
        failed.append(label)
        failed_resources.update(unit_resources(group))
        print(f"failed {label}: {reason}")

    def blocked(name, group):
        # Never reuse a stale master when this run failed to replace it. Propagate the failure down the chain.
        missing = anchors_of(group) & failed_resources
        if missing:
            label = f"sheet {name}" if name else group[0]["target"]
            fail(label, group, f"its anchor {', '.join(sorted(missing))} failed in this run")
        return bool(missing)

    if trial:
        # Trial results live outside masters/. A later request would read an older master for its anchor.
        dependencies = {a for _, group in remaining for a in anchors_of(group)} & outputs(remaining)
        if dependencies:
            raise SystemExit(f"Trial --out cannot supply anchors in this run: {', '.join(sorted(dependencies))}. "
                             "Select independent jobs with --only.")

    while remaining:
        coming = outputs(remaining)
        ready, deferred = [], []
        for name, group in remaining:
            if blocked(name, group):
                continue
            group = [entry for entry in group if paintable(entry, library, sources, coming)]
            if group:
                (deferred if anchors_of(group) & coming else ready).append((name, group))

        def prepared_of(units_):
            found = []
            for name, group in units_:
                label = f"sheet {name}" if name else group[0]["target"]
                job, finisher = prepare(name, group, library, sources, words, art, repaint=args.out is None)
                if job is None:
                    print(f"current {label}: every cell is painted from its present words")
                    continue
                saved = library.raw(job)
                if finished(library, group, job, cached=saved is not None):
                    unchanged.append(label)
                    continue
                if saved is not None:
                    if dry_run:
                        print(f"saved {label} (job {job.name()[:12]})")
                    else:
                        try:
                            keep(finisher(saved), job, plan_name, library, sources, words, art, "master", args.out)
                        except Exception as exc:
                            fail(label, group, f"{type(exc).__name__}: {exc}")
                    continue
                found.append((name, group, label, job, finisher))
            return found

        prepared = prepared_of(ready)
        painting = outputs(prepared)
        # An anchor that itself waits on another (a trapped chest half on the trapped chest on the plain chest) keeps
        # its layers waiting too, one wave further.
        later = outputs(deferred)
        waiting, now = [], []
        for name, group in deferred:
            anchors = anchors_of(group)
            label = f"sheet {name}" if name else group[0]["target"]
            if blocked(name, group):  # a cached anchor's finish may have just failed
                continue
            if anchors & (painting | later):
                waiting.append((name, group))
                if dry_run:
                    print(f"would paint {label} after its anchor {', '.join(sorted(anchors & (painting | later)))}")
            elif any(not library.master_path(a).is_file() for a in anchors):
                print(f"skip {label}: an anchor has no master yet")
            else:
                now.append((name, group))  # its anchors were already current
        prepared += prepared_of(now)
        todo = []
        for name, group, label, job, finisher in prepared:
            if dry_run:
                what = f"{len(job.tags['targets'])} cells" if "sheet" in job.tags else group[0]["kind"]
                print(f"would paint {label} ({what}, {len(job.images)} images, job {job.name()[:12]})")
                continue
            todo.append((label, group, job, finisher))
        if dry_run:
            break
        if not prepared and waiting and len(waiting) == len(remaining):
            for name, group in waiting:  # every texture left waits on another left: anchors that name each other
                print(f"skip {f'sheet {name}' if name else group[0]['target']}: its anchors wait on each other")
            break
        allowed = []
        for label, group, job, finisher in todo:
            if sent + len(allowed) >= args.max_requests:
                print(f"stop: --max-requests {args.max_requests} reached before {label}")
                waiting = []
                break
            if not within_budget(spent, args.budget, len(allowed) + 1):
                print(f"stop: --budget ${args.budget:.2f} would be passed before {label}")
                waiting = []
                break
            allowed.append((label, group, job, finisher))
        sent += len(allowed)
        # Requests wait on the network, so several run side by side; masters are saved here, one at a time.
        with ThreadPoolExecutor(max_workers=max(1, args.workers)) as pool:
            futures = {pool.submit(library.paint, job): (label, group, job, finisher)
                       for label, group, job, finisher in allowed}
            for future in as_completed(futures):
                label, group, job, finisher = futures[future]
                try:
                    saved, new = future.result()
                    paid += new
                    keep(finisher(saved), job, plan_name, library, sources, words, art, "painted" if new else "master",
                         args.out)
                except Exception as exc:
                    fail(label, group, f"{type(exc).__name__}: {exc}")
        spent, _ = library.spent()
        remaining = waiting
    if unchanged:
        print(f"{len(unchanged)} unit(s) already finished from their saved requests were left alone; "
              f"the finish command re-applies finishing")
    spent, count = library.spent()
    print(f"{paid} new paid request(s); library total {count}, about ${spent:.2f}"
          + (f"; failed: {', '.join(failed)}" if failed else ""))
    return 1 if failed else 0


def refinish(args):
    library, sources, art = canvas.Library(), Sources(), Art(ART)
    plan = json.loads(Path(args.plan).read_text(encoding="utf-8"))
    words = style(plan.get("style", DEFAULT_STYLE), art)
    groups = editable_units(plan, args.only, art, library, sources)
    retire_rejected(plan, library, art, plan_name=Path(args.plan).name)
    incomplete = False

    def was_on_sheet(entry):
        path = library.master_path(entry.get("save_as", entry["target"])).with_suffix(".json")
        return path.is_file() and json.loads(path.read_text(encoding="utf-8")).get("sheet")

    for name, group in groups:
        entry = group[0]
        label = name or entry["target"]
        try:
            # Later frame jobs depend on earlier paintings. A new finish can change those anchors and therefore
            # the request hash. Use the recorded job and crop for each new frame, never its retained neighbours.
            if entry["kind"] == "frames" and any(library.master_path(r).with_suffix(".json").is_file()
                                                for r in unit_resources(group)):
                cells = [dict(entry, kind=entry["cell_kind"], frame=n, target=f"{entry['texture']}@{n:02d}")
                         for n in entry["frames"]]
                found, notes = painted_units(name, cells, library, sources, words, art)
                if notes:
                    raise ValueError(f"Incomplete frame records for {label}. Restore the matching records first.")
            elif name is not None or was_on_sheet(entry):  # a cell can change sheets or move off one entirely
                found, notes = painted_units(name, group, library, sources, words, art)
            else:  # includes rebuilding frame masters from the exact original request when no records exist
                found, notes = [prepare(name, group, library, sources, words, art)], []
        except FileNotFoundError as exc:
            print(f"missing input for {label}: {exc.filename}")
            incomplete = True
            continue
        for note in notes:
            print(note)
        for job, finisher in found:
            saved = library.raw(job)
            if saved is None:
                print(f"missing saved response for {label} ({job.name()[:12]})")
                incomplete |= isinstance(job, Painted) or entry["kind"] == "frames"
                continue
            keep(finisher(saved), job, Path(args.plan).name, library, sources, words, art, "finished")
    return int(incomplete)


def animated(resource, sources):
    """Whether the game animates this texture: its .mcmeta has an animation section. Other metadata (a villager
    profession's hat rule, a GUI sprite's scaling, a blur flag) is no animation; pack copies it (copy_meta)."""
    data = sources.read(resource, ".mcmeta") if Sources.entry(resource, suffix=".png.mcmeta") in sources.index else None
    if data is None:
        return False
    try:
        return "animation" in json.loads(data.decode("utf-8-sig"))
    except ValueError:
        return True  # unreadable metadata: leave the texture to the game rather than guess


def timeline(meta, count):
    """An animation's steps as (frame index, ticks): the .mcmeta's frames list, or every frame in order."""
    default = meta.get("frametime", 1)
    steps = []
    for step in meta.get("frames", range(count)):
        if isinstance(step, dict):
            steps.append((step["index"], step.get("time", default)))
        else:
            steps.append((step, default))
    return steps


def still_shape(resource, sources):
    """Whether every frame of an animated texture has its first frame's alpha: fixed light moves colour, never shape."""
    frames, _ = sources.frames(resource)
    first = frames[0].getchannel("A").tobytes()
    return all(frame.getchannel("A").tobytes() == first for frame in frames)


def best_roll(first, frame, reach=8):
    """The shift (dx, dy) in game texels that best carries FIRST onto FRAME when rolled, by mean colour difference;
    the smaller shift wins a tie, and (0, 0) when nothing scrolls."""
    a = np.asarray(first.convert("RGB"), dtype=np.int16)
    b = np.asarray(frame.convert("RGB"), dtype=np.int16)
    found = []
    for dy in range(-reach, reach + 1):
        for dx in range(-reach, reach + 1):
            found.append((float(np.abs(np.roll(a, (dy, dx), axis=(0, 1)) - b).mean()), abs(dx) + abs(dy), dx, dy))
    return min(found)[2:]


def rolled(image, dx, dy, still, cell):
    """IMAGE rolled by (dx, dy) game texels of CELL pixels, leaving the rows (for a sideways roll) or columns (for an
    upright one) that STILL marks as never changing in the game; a diagonal roll moves everything."""
    a = np.asarray(image)
    out = np.roll(a, (dy * cell, dx * cell), axis=(0, 1))
    rows, columns = (np.repeat(line, cell) for line in still)
    if dy == 0 and dx:
        out[rows] = a[rows]
    elif dx == 0 and dy:
        out[:, columns] = a[:, columns]
    return Image.fromarray(out)


def light_strip(resource, record, painting, sources, size, out, roll=False, painted_from=None):
    """A fixed-light texture's edition (LIGHT_FRAMES): every frame of the game's strip rebuilt from the painting of
    its first frame, its colour moved only where that frame differs from the first, its alpha the frame's own;
    stacked as the game's strip is, with the game's .mcmeta beside it (a given frame size scaled to the edition).
    With ROLL (ROLL_FRAMES), the painting is first rolled by the game's scroll for that frame (best_roll), so the
    colour moved is only the light that stays put while the surface turns. PAINTED_FROM is the game texture the
    painting was painted from when that is not the strip's first frame (LIT_FROM: the idle face)."""
    frames, meta = sources.frames(resource)
    first = painted_from if painted_from is not None else frames[timeline(meta, len(frames))[0][0]]
    width = first.width * size // 16
    base = edition(painting, record, width, first).convert("RGBA")
    height = base.height
    cell = width // first.width
    # Rows (or columns) the game barely changes are a machine's frame around its drum: they stay put when it rolls.
    # (The millstone's plain bands shift by a shade the eye never sees; their painting has features that would slide.)
    stack = np.stack([np.asarray(f.convert("RGB"), dtype=np.int16) for f in frames])
    change = np.abs(stack - stack[0]).mean(axis=(0, 3))
    still = (change.mean(axis=1) < 10, change.mean(axis=0) < 10)
    strip = Image.new("RGBA", (width, height * len(frames)))
    for n, frame in enumerate(frames):
        dx, dy = best_roll(first, frame) if roll else (0, 0)
        moved = rolled(base, dx, dy, still, cell)
        start = rolled(first, dx, dy, still, 1)
        lit = guides.state_variant(moved, start, frame, 1.0 if resource in SOFT_LIGHT else 1 / 6).convert("RGBA")
        lit.putalpha(frame.getchannel("A").resize((width, height), Image.NEAREST))
        if resource in FRINGE_FIX:  # guide pink left in the painting, cleared in every frame alike
            lit = guides.despill(lit, rounds=16, mask=guides.guide_pink)
        strip.paste(lit, (0, n * height))
    return write_strip(resource, [strip.crop((0, n * height, width, (n + 1) * height)) for n in range(len(frames))],
                       sources, out, width / first.width)


def periodic_band(image, texels, period):
    """IMAGE (a face TEXELS game texels tall) rebuilt to repeat every PERIOD texels top to bottom: the band of the
    painting whose top best matches the rows one stripe period below it (5 to 8 texels), its wrap crossfaded over half
    a texel, stretched to PERIOD texels and stacked to the full height."""
    a = np.asarray(image.convert("RGB"), dtype=np.float64)
    height = a.shape[0]
    texel = height / texels
    blend = max(2, int(texel / 2))
    best = None
    for span in range(int(5 * texel), int(8 * texel) + 1, max(1, int(texel / 8))):
        for top in range(0, height - span - blend, max(1, int(texel / 8))):
            error = float(np.abs(a[top:top + blend] - a[top + span:top + span + blend]).mean())
            if best is None or error < best[0]:
                best = (error, top, span)
    _, top, span = best
    band = a[top:top + span].copy()
    weight = np.linspace(0, 1, blend)[:, None, None]  # the band's first rows continue from its last ones
    band[:blend] = a[top:top + blend] * weight + a[top + span:top + span + blend] * (1 - weight)
    tall = round(period * texel)
    tile = Image.fromarray(np.clip(band + .5, 0, 255).astype(np.uint8)).resize((a.shape[1], tall), Image.LANCZOS)
    out = Image.new("RGB", (a.shape[1], height))
    for y in range(0, height, tall):
        out.paste(tile, (0, y))
    return out


def best_scroll(first, frame):
    """The downward roll in game texels (0 to height-1) that best carries FIRST onto FRAME, by mean colour
    difference; flows scroll straight along the face, so no sideways shift is tried."""
    a = np.asarray(first.convert("RGB"), dtype=np.int16)
    b = np.asarray(frame.convert("RGB"), dtype=np.int16)
    return min(range(a.shape[0]), key=lambda dy: (float(np.abs(np.roll(a, dy, axis=0) - b).mean()), dy))


def flow_strip(resource, still_name, still_strip, sources, out):
    """A flowing fluid's edition (FLOW_FROM) from its still fluid's edition STILL_STRIP (one frame or a stacked
    strip): flow frame n is still frame n * stills // flows, tiled to the flow's size and rolled by the game's scroll
    for frame n. The game's .mcmeta is copied as it is."""
    frames, meta = sources.frames(resource)
    still_source = sources.image(still_name)
    side = still_strip.width
    stills = [still_strip.crop((0, n * side, side, (n + 1) * side)).convert("RGBA")
              for n in range(max(1, still_strip.height // side))]
    cell = side // still_source.width  # edition pixels per game texel
    width, height = frames[0].width * cell, frames[0].height * cell
    first = frames[timeline(meta, len(frames))[0][0]]
    built = []
    for n, frame in enumerate(frames):
        still = stills[n * len(stills) // len(frames)]
        tiled = Image.new("RGBA", (width, height))
        for y in range(0, height, side):
            for x in range(0, width, side):
                tiled.paste(still, (x, y))
        rolled_image = Image.fromarray(np.roll(np.asarray(tiled), best_scroll(first, frame) * cell, axis=0))
        rolled_image.putalpha(frame.getchannel("A").resize((width, height), Image.NEAREST))
        built.append(rolled_image)
    return write_strip(resource, built, sources, out, cell)


def write_strip(resource, frames, sources, out, scale):
    """Stack edition frames and scale any explicit frame size. Preserve the game's timeline
    except for the approved gate loop. Return the same strip that was written."""
    width, height = frames[0].size
    strip = Image.new("RGBA", (width, height * len(frames)))
    for n, frame in enumerate(frames):
        strip.paste(frame, (0, n * height))
    target = out / Sources.entry(resource)
    target.parent.mkdir(parents=True, exist_ok=True)
    data = json.loads(sources.read(resource, ".mcmeta").decode("utf-8-sig"))
    for key in ("width", "height"):
        if key in data["animation"]:
            data["animation"][key] = round(data["animation"][key] * scale)
    indent = 2
    if Sources.entry(resource) == canvas_portal.TOP:
        # The approved loop depends on the exact poses after edition sharpening.
        # Keep a different painting or timeline intact until it has its own review.
        try:
            strip, data = canvas_portal.render(strip, data, "continuous")
        except canvas_portal.UnreviewedStrip as error:
            print(f"kept original {resource} animation: {error}")
        else:
            indent = None  # Match the approved add-on's metadata bytes too.
    strip.save(target)
    target.with_suffix(".png.mcmeta").write_text(json.dumps(data, indent=indent), encoding="utf-8")
    return strip


def copy_meta(resource, sources, out):
    """Copy the game's non-animation .mcmeta beside a texture the pack replaces: the game reads a texture's
    metadata only from the pack that supplies the PNG, so without it a librarian's hat would lose its rule."""
    if Sources.entry(resource, suffix=".png.mcmeta") not in sources.index or animated(resource, sources):
        return False
    target = out / (Sources.entry(resource) + ".mcmeta")
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_bytes(sources.read(resource, ".mcmeta"))
    return True


# Create 6.0.10 shifts a full face down one static sprite. Only these targets share
# the Mechanical Belt renderer (#838). The bogey, casings and source faces do not.
BELT_DYES = "white orange magenta light_blue yellow lime pink gray light_gray cyan purple blue brown green red black"
BELT_SCROLLS = {
    f"create:block/belt{dye}{slope}_scroll"
    for dye in [""] + ["/" + colour for colour in BELT_DYES.split()]
    for slope in ("", "_diagonal")
}


def write_still(resource, image, sources, out, size):
    """Finish painted and recoloured stills at the same boundary, before writing their PNG."""
    target = out / Sources.entry(resource)
    if resource in BELT_SCROLLS:
        if (sources.image(resource).size != (16, 32) or image.size != (size, size) or size % 4
                or image.mode != "RGB" or Sources.entry(resource, suffix=".png.mcmeta") in sources.index
                or target.with_suffix(".png.mcmeta").exists()):
            raise ValueError(f"Unexpected Mechanical Belt sprite layout or metadata for {resource}")
        # BeltRenderer and BeltVisual translate V by up to 1/2 (straight) or 3/8
        # (incline) of the two-high target. Repeat a complete turn at that pitch,
        # including the partial last turn, so the phase wrap has identical pixels.
        pitch = size * 3 // 4 if resource.endswith("_diagonal_scroll") else size
        turn = image if pitch == size else image.resize((size, pitch), Image.Resampling.LANCZOS)
        image = Image.new(turn.mode, (size, 2 * size))
        for y in range(0, image.height, pitch):
            image.paste(turn, (0, y))
    target.parent.mkdir(parents=True, exist_ok=True)
    image.save(target)
    copy_meta(resource, sources, out)


def masters(library, only=None):
    records = {}
    for record_path in sorted((library.root / "masters").glob("*/**/*.json")):
        if record_path.is_relative_to(library.root / approved_repairs.DIRECTORY):
            continue  # These plates supplement the painting. They are never painting inputs.
        record = json.loads(record_path.read_text(encoding="utf-8"))
        resource = record["resource"]
        if library.master_path(resource).with_suffix(".json") != record_path:
            raise ValueError(f"Wrong master location for {resource}")
        records[resource] = record
    approved_items.validate_set(records)
    approved_icons.validate(records, library.master_path)
    for resource, record in records.items():
        if (not only or resource in only) and "@" not in resource:  # pack stacks individual frames itself
            yield record, library.master_path(resource)


VARIANT_LIMIT = 0.2  # share of visible pixels two game textures may differ in and still share one painting (minecraft-lora
# uses 12%; at 20% furnace and kiln fires, gearshift, clutch and observer states still compose cleanly, Dec 23 review)
VARIANT_KINDS = ("guided", "silhouette", "face")  # kinds whose painting keeps the game texture's layout


def variant_bases(library, sources, frame_sets=FRAME_SETS):
    """{member: (base, differ mask)} for near-identical variants: textures in one folder whose names differ only by
    a state ending (level_1..5, on and off, lit, powered) and whose game textures differ in at most VARIANT_LIMIT of
    their visible pixels. The base is the plain-named member, else the first by name. Both must be painted masters
    of a kind that keeps its layout; frame sets and animated textures are left alone."""
    families = {}
    for record, _ in masters(library):
        resource = record["resource"]
        if (record.get("kind") not in VARIANT_KINDS or not sources.has(resource) or animated(resource, sources)
                or any(resource.startswith(name + "_") for name in frame_sets)):
            continue
        families.setdefault(guides.variant_stem(resource), []).append(resource)
    found = {}
    for stem, members in families.items():
        if len(members) < 2:
            continue
        members.sort()
        base = stem if stem in members else members[0]
        base_source = sources.image(base)
        for member in members:
            if member == base:
                continue
            share, differ = guides.source_difference(base_source, sources.image(member))
            if differ is not None and 0 < share <= VARIANT_LIMIT:
                found[member] = (base, differ)
    return found


def identical(one, other):
    """Whether two game textures have the same size and pixels."""
    return one.size == other.size and one.convert("RGBA").tobytes() == other.convert("RGBA").tobytes()


# Textures whose cutout the pack takes from the painting (guides.painted_cutout) instead of the game's enlarged alpha.
# Adopted by the owner after the #504 pilot (McBotty against five walls, Dec 25): the flour loses the guide-ground band
# under its pile, the skeleton horse's bones keep their painted edges. Always on.
CUTOUT_ADOPTED = {"create:item/wheat_flour", "minecraft:entity/horse/horse_skeleton"}
# Seams (#504 seam audit, notes/seams.md). A face painted on a sheet ("guided") was never made to wrap, and its crop
# often caught a sliver of the sheet's dark gutter, which drew a grid over a wall of the block. At pack time every
# opaque still block face painted on a sheet loses that sliver (canvas.trim_gutter keeps designed borders), and the
# faces seamless.json lists, which the game tiles, are quilted against themselves so they wrap (canvas.seamless). The
# masters are untouched. (Silhouettes and doors were never made to wrap either, and are treated the same.)
SEAMLESS = ART / "seamless.json"


def seamless_faces():
    """The textures seamless.json makes wrap at pack time."""
    return set(json.loads(SEAMLESS.read_text(encoding="utf-8"))["quilt"]) if SEAMLESS.is_file() else set()


def seam_fixed(resource, record, image, source, quilt):
    """IMAGE with the sheet's gutter trimmed and, for a face in QUILT, quilted so it wraps; and the record to resize
    it with. Only opaque still block faces that were not already made to wrap change (sheet paintings, silhouettes,
    doors)."""
    if (record.get("wrap") or record.get("alpha") or ":block/" not in resource or source is None
            or source.width != source.height or source.convert("RGBA").getchannel("A").getextrema()[0] < 255):
        return image, record
    image = canvas.trim_gutter(image)[0]
    if resource.split("@")[0] in quilt:
        return canvas.seamless(image), {**record, "wrap": True}
    return image, record


# Layers (#504 layer graph, notes/layers.md). The game draws many faces as another face plus a layer: an ore is stone
# plus ore, mossy bricks are bricks plus moss, a grass side is dirt plus grass, a cracked brick is the brick plus
# cracks, and one block's states (a crafter triggered, a dispenser beside a dropper) share most of their pixels. Each
# was painted on its own, so the iron ore's stone was not our stone. layers.json is the dependency graph: each face,
# its base and how its layer is found (guides.layer_over). At pack time a layered face is its base's edition with only
# its own layer on top, so a vein sits in the very stone around it; it takes its tiling from its base and is never
# quilted itself. Faces the graph found but that need a look first (a machine's front on its casing) wait under
# "review" and are left as painted.
LAYERS = ART / "layers.json"


def layer_graph():
    """{texture: {"base", "method", ...}} from layers.json."""
    return json.loads(LAYERS.read_text(encoding="utf-8"))["layers"] if LAYERS.is_file() else {}


def layer_dependents(names, graph=None):
    """NAMES and every face layered on any of them, however deep: what to rebuild when they change."""
    graph = layer_graph() if graph is None else graph
    found, grew = set(names), True
    while grew:
        more = {face for face, spec in graph.items() if spec["base"] in found} - found
        found |= more
        grew = bool(more)
    return found


def layered(resource, image, spec, library, sources, size, variants, cache, layers, under=None):
    """IMAGE (RESOURCE's edition) laid over its base's edition as SPEC says (guides.layer_over), or over UNDER when
    given (an alternative of the base, for the add-on); IMAGE as it was when the base is not painted, or either is not
    a plain opaque face of one size."""
    base = spec["base"]
    path = library.master_path(base)
    if image.mode != "RGB" or not path.is_file() or not sources.has(base) or base == resource:
        return image
    if under is None:
        record = json.loads(path.with_suffix(".json").read_text(encoding="utf-8"))
        under = still_edition(base, record, path, library, sources, size, variants, cache=cache, layers=layers)
    if under.size != image.size:
        return image
    options = {key: (tuple(value) if key == "key" else value) for key, value in spec.items()
               if key in ("key", "follows", "depth")}
    return guides.layer_over(image, under.convert("RGB"), sources.image(resource), sources.image(base),
                             method=spec["method"], **options)


# Faces the game keeps still, made to glow from their painted stills (guides.glow_frames; pack builds them into
# the main pack, --glow-addon retains the historical comparison route, #504). Nothing is painted or taken from
# another pack; the animation timeline is our own. Trial 3 (owner,
# Dec 25):
# - Glowstone keeps trial 2's rolling band of its own light (white-gold crests, deep amber between), sped to 0.75 of
#   its loop: 72 frames of 2 ticks, 7.2 s.
# - The redstone block and the ores get trial 1's subtle shimmer instead: each crystal or ore cluster pulses gently on
#   its own beat. Redstone is found by its red, not its lightness, so grey stone highlights stay still.
# - Soul sand and soul soil: a faint soul-fire glow wells up in the dark pits, softened so it fades out from them, and
#   drifts upward through the face.
# - Grass top: a gust of wind rolls across it (guides.sway_frames): the blade detail leans about a texel and gains a
#   little contrast as it passes, while the broad shading stays put, so a field seen from afar shows no stripes. It
#   stays grey, so the biome tint still colours it, and costs one texture however much grass there is.
GLOW = {
    "minecraft:block/glowstone": dict(frames=72, frametime=2, lo=45, hi=97, groups=45, min_group=12, amplitude=0.05,
                                      band=0.13, gain=0.8, spill=0.3, slant=(1, 1), wobble=0.04, hot=(255, 240, 185),
                                      dim=(214, 120, 30), dusk=0.35),
    "minecraft:block/redstone_block": dict(frames=32, frametime=2, lo=25, hi=98, groups=45, min_group=10,
                                           amplitude=0.16, hot=(255, 120, 70)),
    "minecraft:block/redstone_ore": dict(frames=24, frametime=3, key=(220, 30, 30), lo=80, hi=99, groups=85,
                                         min_group=4, amplitude=0.2, hot=(255, 130, 100)),
    "minecraft:block/deepslate_redstone_ore": dict(frames=24, frametime=3, key=(220, 30, 30), lo=80, hi=99, groups=85,
                                                   min_group=4, amplitude=0.2, hot=(255, 130, 100)),
    "minecraft:block/nether_gold_ore": dict(frames=24, frametime=3, key=(240, 180, 40), lo=85, hi=99.5, groups=88,
                                            min_group=4, amplitude=0.2, hot=(255, 240, 170)),
    "minecraft:block/nether_quartz_ore": dict(frames=24, frametime=3, lo=80, hi=99.5, groups=85, min_group=4,
                                              amplitude=0.2, hot=(255, 252, 245)),
    "minecraft:block/soul_sand": dict(frames=48, frametime=3, key="dark", lo=75, hi=99, groups=88, min_group=6,
                                      amplitude=0.22, rise=1.0, glow=(35, 145, 165), soften=0.045),
    "minecraft:block/soul_soil": dict(frames=48, frametime=3, key="dark", lo=75, hi=99, groups=88, min_group=6,
                                      amplitude=0.18, rise=1.0, glow=(35, 145, 165), soften=0.045),
    "minecraft:block/grass_block_top": dict(sway=True, frames=32, frametime=3, band=0.25, shift=1.0, lift=0.25,
                                            slant=(1, 1), wobble=0.08),
}
# Texel boxes that keep the game's alpha inside a painted cutout. The skeleton horse's muzzle box (upper_mouth, UV
# 0,25-18,35): its painting fills the side's enclosed hole with a dark recess, closed 43% (under the 50% guard; the
# mirror hole, 56%, was reverted), which showed in game as a rust patch where the game sees through (#504, Dec 25).
CUTOUT_GAME_ALPHA = {"minecraft:entity/horse/horse_skeleton": [(0, 25, 18, 35)]}
# The pilot's whole set, only with pack --cutout-pilot: fire waits for frame-locked captures, the warped trapdoor came
# out ragged (it keeps the game's alpha), the spyglass was too small in hand to judge.
CUTOUT_PILOT = {"minecraft:entity/horse/horse_skeleton", "minecraft:block/fire_0", "minecraft:block/fire_1",
                "create:item/wheat_flour", "minecraft:item/spyglass_model", "minecraft:block/warped_trapdoor"}
CUTOUT = {"on": False, "report": {}}


def edition(image, record, size, source, resource=None):
    """One master at one size. Sizes up to 128 get a light sharpening so forms read at game distance."""
    if record.get("sprite") and ":item/" in (resource or record.get("resource", "")) and image.mode != "RGBA":
        raise ValueError("Missing painted item alpha. Refusing to substitute a provider mask.")
    if record.get("sprite") and image.mode == "RGBA":  # cut to its own painted outline
        return guides.sprite_edition(image, size)
    rgb = canvas.shrink(image.convert("RGB"), size, wrap=record["wrap"])
    if size <= 128:
        rgb = rgb.filter(ImageFilter.UnsharpMask(radius=0.8 if size <= 32 else 1.0, percent=70, threshold=1))
    if not (record.get("alpha") and source is not None):
        return rgb
    shipped = guides.apply_alpha(rgb, source, size)
    base = resource.split("@")[0] if resource else None
    if base in CUTOUT_ADOPTED or (CUTOUT["on"] and base in CUTOUT_PILOT):
        report = {}
        faces = None
        if entity_uv.is_entity(resource):
            rigs = entity_uv.load()
            rig_list, *_ = entity_uv.match(resource, source.convert("RGBA"), rigs)
            sx = sy = 1.0
            faces = []
            for rig in rig_list or []:
                rw, rh = rigs[rig]["size"]
                sx, sy = source.width / rw, source.height / rh
                faces += [(round(x0 * sx), round(y0 * sy), round(x1 * sx), round(y1 * sy))
                          for _part, _cube, _face, (x0, y0, x1, y1) in rigs[rig]["faces"]]
            report["faces"] = len(faces)
        keep = CUTOUT_GAME_ALPHA.get(base)
        if keep:
            report["game_alpha_kept"] = keep
        alpha = guides.painted_cutout(image, source, report=report, faces=faces or None, keep=keep)
        cut = guides.cutout_edition(image, alpha, size)
        # Only the band round the game's edge may change (plus the resize kernel's reach): every other pixel stays
        # byte-identical to the ordinary edition.
        game = np.asarray(shipped.getchannel("A")) >= 128
        frame_width = source.width
        near = guides._box(game, int(np.ceil(size / frame_width)) + 2)
        zone = (near > 1e-9) & (near < 1 - 1e-9)
        out = np.where(zone[..., None], np.asarray(cut), np.asarray(shipped))
        report["changed_outside_band"] = int((np.asarray(shipped) != out).any(-1)[~zone].sum())
        CUTOUT["report"][resource] = report
        return Image.fromarray(out.astype(np.uint8), "RGBA")
    return shipped


def painting(resource, library, sources, recolored, depth=0):
    """A texture's full-size painting and record: its own master, else a recolour of the texture it varies, whose
    own painting may itself be a recolour (Create's asurine bricks from andesite's). None when nothing is painted."""
    master = library.master_path(resource)
    if master.is_file():
        image = Image.open(master)
        if depth == 0 and entity_uv.is_entity(resource):
            image = dark_faces(image, resource, sources)
        return image, json.loads(master.with_suffix(".json").read_text(encoding="utf-8"))
    if resource in GRAFTS and depth < 4:
        body, state = (painting(name, library, sources, recolored, depth + 1) for name in GRAFTS[resource])
        if body is not None and state is not None:
            return guides.graft_state(body[0], state[0], sources.image(GRAFTS[resource][0]),
                                      sources.image(resource)), body[1]
    base = recolored.get(resource)
    found = painting(base, library, sources, recolored, depth + 1) if base and depth < 4 else None
    if found is None:
        return None
    target = sources.image(resource)
    # An entity's colour variant (beds, shulker boxes) dyes only what the game's variant changes; so do Create's
    # partly dyed blocks (MASKED_DYES).
    dyed = resource.startswith(MASKED_DYES)
    image = guides.recolor(found[0], sources.image(base), target, masked=entity_uv.is_entity(resource) or dyed, dye=dyed)
    if found[1].get("sprite") and found[0].mode == "RGBA":  # a sprite's variant keeps its painted outline
        image = image.convert("RGB").resize(found[0].size)
        image.putalpha(found[0].getchannel("A"))
    if depth == 0 and entity_uv.is_entity(resource):
        image = dark_faces(image, resource, sources)
    return image, dict(found[1], alpha=target.getchannel("A").getextrema()[0] < 255)


# Create's dyed blocks whose game variants dye only part of the texture (a post box's frame and door, not its dark
# inside; a belt's edge stripes, not its rubber; a seat's cushion, not its wooden base): recoloured as a whole from the
# white painting, the near-colourless base's tiny colour spread was multiplied up to ten times into blotches, and the
# parts the dye leaves alone took its colour (Dec 25 coverage review). They dye only what the game's variant changes,
# as beds do, and where the game dyes the whole face (a seat's top, a sail) the gains are held down as for a dye. Copper weathering, stained glass, boats and signs stay whole recolours: their unchanged texels are the
# outline, and masking left the painting's own colour showing there.
MASKED_DYES = tuple(f"create:block/{family}/" for family in (
    "post_box", "belt", "seat", "table_cloth", "toolbox", "valve_handle", "sail"))

# Textures the game draws in pure grey and colours as it draws them, kept grey at pack time (Dec 25 coverage review):
# the block-breaking cracks, multiplied over whatever block is being mined (four of the ten paintings came back with
# pink in their cracks: the describer read the guide's magenta as their colour); the water seen through glass, tinted
# by the biome's water colour (painted lavender, it would turn purple); and redstone dust, tinted by its power.
GREY_OVERLAYS = {f"minecraft:block/destroy_stage_{n}" for n in range(10)} | {
    "minecraft:block/water_overlay", "minecraft:block/redstone_dust_dot", "minecraft:block/redstone_dust_line0",
    "minecraft:block/redstone_dust_line1"}
# Paintings whose shapes are right but whose colour came from a misread description, landed on the game texture's own
# colour at pack time (guides.recolor against the game texture itself, keeping none of the painting's own lean): the
# slime block painted muddy olive, Create's superheated blaze flame purple (the game's is blue) and the glowstone
# generator's band copper (the game's is cyan).
COLOUR_FIX = {"minecraft:block/slime_block", "create:block/blaze_burner_flame_superheated_scroll",
              "coppermine:block/power/master_glowstone_core_generator_band"}
# An item overlay part a few texels across (an armour layer, a gun's core or hammer) means its colour: 25 of Coppermine's
# came back in other colours (a cream damper black, a bronze core grey). Parts in these folders with at most SMALL_PART
# opaque texels take the game's colour texel by texel and keep the painting's shading (guides.texel_colour); so do
# the potion bottles, whose glass came back purple (the liquid is the game's tinted overlay, drawn over them).
SMALL_PART_FOLDERS = ("coppermine:item/armor/", "coppermine:item/flintlock/", "coppermine:item/shotgun/",
                      "coppermine:item/omni/")
SMALL_PART = 40
TEXEL_COLOUR = {"minecraft:item/potion", "minecraft:item/splash_potion", "minecraft:item/lingering_potion",
                "minecraft:block/glow_lichen",  # glow lichen's glow came back magenta (its words said so); the game's is teal
                # the signal lamps' flat lenses: repainted from new words, the red lens still came back salmon pink
                "create:block/signal_glow", "create:block/signal_glow_2", "create:block/signal_glow_3",
                "minecraft:block/frogspawn"}  # grey-brown eggs came back pink-violet (Test 8 recheck)
# The light block item's level digit (0 to 15, top left) came back faint grey: the game's pixel digits, gold with a
# grey shadow, are stamped back over the painting at pack time (guides.keep_marks).
MARKS = {f"minecraft:item/light_{n:02d}": ((238, 190, 70), (82, 80, 78)) for n in range(16)}
# Texels to take the game's colour by texel_colour, for paintings fine elsewhere: the potted azalea bushes' trunks,
# which came back as a terracotta pot and stayed one through two masked repairs (the trunk's stepped outline reads as
# a pot to the model). TEXTURE: rows from which the game's brown texels are taken.
TRUNKS = {"minecraft:block/potted_azalea_bush_plant": 10, "minecraft:block/potted_flowering_azalea_bush_plant": 10}
# The magenta check (#504, Dec 25): guide magenta that the game's own art does not explain (guides.stray_magenta).
# The owner saw it on the polar bear's ear tips: a sliver where the painting met the guide's ground at a cut-out's
# edge. At pack time those edge slivers are refilled from the paint beside them (guides.unmagenta). Where magenta was
# painted inside a face (the illusioner's dots, the "mall" disc's band, Create's indicators and nixie tube), its pinks
# and purples take the game's own nearest hue there, with the painting's light kept (guides.retint). Textures whose
# game art uses pinks and purples are left alone.
# `copper_canvas.py magenta PACK` reports both kinds left in a built pack. MAGENTA_KEEP opts a texture out.
MAGENTA_KEEP = set()
# Features painted across two faces of a box, moved onto the face they belong on (guides.move_face): the horses' noses
# (owner, Dec 25, "the sheep face/camel problem"). Each muzzle was painted as one portrait over its front face
# (texels 5,30 to 9,35) and its right side (9,30 to 14,35), so in game half the nose sat on the muzzle's side. The
# nostrils move into the front, and the right side takes the plain left side (0,30 to 5,35), flipped. The skeleton
# horse is left out: its muzzle is an open frame, fixed on its own (CUTOUT_GAME_ALPHA).
HORSE_MUZZLE = ((5, 30, 14, 35), (5, 30, 9, 35), ((0, 30, 5, 35), (9, 30, 14, 35)))
# The interface (#504, from Dec 25; notes/interface.md). Screens are built, not painted one by one: a painting cannot
# hold the game's layout to a pixel, and the game draws items, text and progress at fixed pixels. INTERFACE_PANEL's
# painting (a plain oak board in a riveted copper frame) gives the board and frame, INTERFACE_SOCKET's the socket, and
# each screen in INTERFACE_SCREENS is laid out from the game's own (guides.compose_screen); the screens that draw
# extra sprites over their panel (lists, tabs, bottles, trade offers) wait until those sprites are done too. Half
# hearts, hunger and armour are cut from the full ones by the game's half shapes; the furnaces' flame and arrow are
# cut from their built screen. Nine-slice
# widgets: the game draws a sprite's borders (its caps and edges) once and repeats its middle to fill any width or
# height, with the borders given in GUI pixels in its .mcmeta whatever the texture's size; NINE_SLICE gives the
# pack's own borders, and the middle is made to repeat. WIDGET_STATES makes the highlighted and disabled states from
# the plain one, so all three match.
INTERFACE_SOCKET = "minecraft:gui/sprites/container/slot"
INTERFACE_PANEL = "minecraft:gui/container/inventory"
INTERFACE_SCREENS = [f"minecraft:gui/container/{name}" for name in (
    "inventory", "furnace", "blast_furnace", "smoker", "crafting_table", "generic_54", "shulker_box", "dispenser",
    "hopper", "anvil", "beacon", "brewing_stand", "cartography_table", "crafter", "enchanting_table", "grindstone",
    "horse", "loom", "smithing", "stonecutter", "villager", "gamemode_switcher", "creative_inventory/tab_items",
    "creative_inventory/tab_inventory", "creative_inventory/tab_item_search")] + [
    "minecraft:gui/recipe_book", "minecraft:gui/advancements/window"] + [
    f"minecraft:gui/sprites/toast/{name}" for name in ("advancement", "recipe", "system", "tutorial")] + [
    "minecraft:gui/sprites/popup/background", "minecraft:gui/sprites/social_interactions/background"]
# Dark screens that are not see-through keep the full frame rather than the slim bezel of the gamemode switcher's
# (compose_screen), so every toast has the same frame.
INTERFACE_SCREEN_BEZEL = {"minecraft:gui/sprites/toast/advancement": 6.5, "minecraft:gui/sprites/toast/system": 6.5}
_H = "minecraft:gui/sprites/hud/"
HEART_KINDS = ("poisoned", "withered", "frozen", "absorbing")
_HEART_STATES = ["", "hardcore_"] + [f"{kind}_" for kind in HEART_KINDS] + [f"{kind}_hardcore_" for kind in HEART_KINDS]
INTERFACE_HALVES = {
    **{_H + f"heart/{state}half{blink}": _H + f"heart/{state}full{blink}"
       for state in _HEART_STATES for blink in ("", "_blinking")},
    _H + "heart/vehicle_half": _H + "heart/vehicle_full",
    _H + "food_half": _H + "food_full", _H + "food_half_hunger": _H + "food_full_hunger",
    _H + "armor_half": _H + "armor_full"}
# How each variant of a painted HUD sprite is made from ours (canvas_hud), in order, so a blinking heart is made from
# its own kind: recolour (the game's own pair's colours), flash (lit where the game lights it), copy (the game draws
# the same picture), cut (ours in the game's shape) and offhand (cut from our hotbar).
INTERFACE_VARIANTS = {
    **{_H + f"heart/{state}full": ("recolour", _H + "heart/full") for state in _HEART_STATES[1:] + ["vehicle_"]},
    **{_H + f"heart/{state}full_blinking": ("recolour", _H + f"heart/{state}full") for state in _HEART_STATES},
    _H + "heart/container_blinking": ("flash", _H + "heart/container"),
    _H + "heart/container_hardcore": ("copy", _H + "heart/container"),
    _H + "heart/container_hardcore_blinking": ("copy", _H + "heart/container_blinking"),
    _H + "heart/vehicle_container": ("copy", _H + "heart/container"),
    _H + "food_full_hunger": ("recolour", _H + "food_full"),
    _H + "food_empty_hunger": ("recolour", _H + "food_empty"),
    _H + "air_bursting": ("cut", _H + "air"),
    _H + "hotbar_offhand_left": ("offhand", _H + "hotbar"),
    _H + "hotbar_offhand_right": ("offhand", _H + "hotbar"),
}
_BOSS = "minecraft:gui/sprites/boss_bar/"
BOSS_COLOURS = ("pink", "blue", "red", "green", "yellow", "purple", "white")
BOSS_NOTCHES = (6, 10, 12, 20)
# The menus' see-through backgrounds (the game's are black at a fixed opacity), as walnut darkened this much.
MENU_VEILS = {"minecraft:gui/menu_background": 0.6, "minecraft:gui/inworld_menu_background": 0.6,
              "minecraft:gui/menu_list_background": 0.5, "minecraft:gui/inworld_menu_list_background": 0.5}
MENU_SEPARATORS = [f"minecraft:gui/{where}{edge}_separator" for where in ("", "inworld_") for edge in ("header", "footer")]
# Each wood's hanging sign editor background, from the painted block the game's sign is cut from.
HANGING_SIGN_WOODS = {wood: f"minecraft:block/stripped_{wood}_{kind}" for wood, kind in (
    ("acacia", "log"), ("bamboo", "block"), ("birch", "log"), ("cherry", "log"), ("crimson", "stem"),
    ("dark_oak", "log"), ("jungle", "log"), ("mangrove", "log"), ("oak", "log"), ("spruce", "log"),
    ("warped", "stem"))}
INTERFACE_PROGRESS = {f"minecraft:gui/sprites/container/{screen}/{part}": f"minecraft:gui/container/{screen}"
                      for screen in ("furnace", "blast_furnace", "smoker") for part in ("lit_progress", "burn_progress")}
INTERFACE_PROGRESS.update({f"minecraft:gui/sprites/container/brewing_stand/{part}": "minecraft:gui/container/brewing_stand"
                           for part in ("brew_progress", "bubbles")})
INTERFACE_PROGRESS.update({f"minecraft:gui/sprites/container/{sprite}": f"minecraft:gui/container/{screen}"
                           for sprite, screen in (("brewing_stand/fuel_length", "brewing_stand"),
                                                  ("anvil/error", "anvil"), ("smithing/error", "smithing"),
                                                  ("grindstone/error", "grindstone"),
                                                  ("cartography_table/error", "cartography_table"),
                                                  ("villager/out_of_stock", "villager"))})
# Where the game draws an overlay that matches nothing on its screen (BrewingStandScreen draws the fuel bar over the
# empty gauge at 60, 44); the others are found on the screen.
OVERLAY_PLACES = {"minecraft:gui/sprites/container/brewing_stand/fuel_length": (60, 44)}
# The painted button carries a rivet about 9 GUI pixels in from each end, reaching 12.5 in, so its caps are 14 wide:
# the rivets and the bevelled corners stay on the ends, drawn once, and never fall into the repeating middle.
# Each is rebuilt as one surface (guides.assemble_widget): the middle's background runs under the caps too, which keep
# only their frame and, on RIVETED widgets, their rivets; the matte painted round the cut corners is made clear.
NINE_SLICE = {"minecraft:gui/sprites/widget/button": {"left": 14, "right": 14, "top": 3, "bottom": 3},
              "minecraft:gui/sprites/widget/slider": {"left": 6, "right": 6, "top": 3, "bottom": 3}}
RIVETED = {"minecraft:gui/sprites/widget/button"}
# The game's and the mods' small interface sprites, retinted into the pack's materials (canvas_sprites.retint): each
# sprite's role says what its greys become. "lit" and "dim" states are made from their plain sprite, as the
# button's are, so a family always matches; "hint" sprites are the socket with the game's hint inlaid; "slots" are
# sockets only; "bar" cuts the HUD's bar to length. Sprites drawn over a built screen at a fixed place (the error
# crosses, the fuel bar) are cut from that screen instead (INTERFACE_PROGRESS). Dec 26: the owner asked for every
# little button and mark the game and the mods draw on our screens, Inventory Tweaks' sort buttons and Curios's
# panel and toggles among them.
_C = "minecraft:gui/sprites/container/"
_J = "jei:gui/sprites/"
_W = "minecraft:gui/sprites/widget/"
_CU = "curios:gui/curios/"
_R = "minecraft:gui/sprites/recipe_book/"
_A = "minecraft:gui/sprites/advancements/"
INTERFACE_SPRITES = {
    _C + "anvil/text_field": "field", _C + "anvil/text_field_disabled": ("dim", _C + "anvil/text_field"),
    _C + "beacon/button": "copper", _C + "beacon/button_selected": "copper",
    _C + "beacon/button_highlighted": ("lit", _C + "beacon/button"),
    _C + "beacon/button_disabled": ("dim", _C + "beacon/button"),
    _C + "beacon/cancel": "mark", _C + "beacon/confirm": "mark",
    _C + "bundle/background": "framed", _C + "bundle/slot": "hint", _C + "bundle/blocked_slot": "hint",
    _C + "cartography_table/map": "keep", _C + "cartography_table/duplicated_map": "keep",
    _C + "cartography_table/scaled_map": "keep", _C + "cartography_table/locked": "mark",
    _C + "crafter/disabled_slot": "hint", _C + "crafter/powered_redstone": "mark",
    _C + "crafter/unpowered_redstone": "mark",
    _C + "horse/armor_slot": "hint", _C + "horse/llama_armor_slot": "hint", _C + "horse/saddle_slot": "hint",
    _C + "horse/chest_slots": "slots",
    _C + "inventory/effect_background_large": "inset", _C + "inventory/effect_background_small": "inset",
    _C + "loom/banner_slot": "hint", _C + "loom/dye_slot": "hint", _C + "loom/pattern_slot": "hint",
    _C + "loom/pattern": "framed", _C + "loom/pattern_selected": "framed",
    _C + "loom/pattern_highlighted": ("lit", _C + "loom/pattern"),
    _C + "stonecutter/recipe": "copper", _C + "stonecutter/recipe_selected": "copper",
    _C + "stonecutter/recipe_highlighted": ("lit", _C + "stonecutter/recipe"),
    _C + "villager/discount_strikethrough": "mark", _C + "villager/trade_arrow": "mark",
    _C + "villager/trade_arrow_out_of_stock": "mark",
    _C + "villager/experience_bar_background": ("bar", "minecraft:gui/sprites/hud/experience_bar_background"),
    _C + "villager/experience_bar_current": ("bar", "minecraft:gui/sprites/hud/experience_bar_progress"),
    _C + "villager/experience_bar_result": ("bar", "minecraft:gui/sprites/hud/experience_bar_progress", "lift"),
    _C + "enchanting_table/enchantment_slot": "framed",
    _C + "enchanting_table/enchantment_slot_highlighted": ("lit", _C + "enchanting_table/enchantment_slot"),
    _C + "enchanting_table/enchantment_slot_disabled": ("dim", _C + "enchanting_table/enchantment_slot"),
    **{_C + f"enchanting_table/level_{n}{state}": "mark" for n in (1, 2, 3) for state in ("", "_disabled")},
    **{_C + f"{screen}/scroller": "copper" for screen in ("loom", "stonecutter", "villager", "creative_inventory")},
    **{_C + f"{screen}/scroller_disabled": ("dim", _C + f"{screen}/scroller")
       for screen in ("loom", "stonecutter", "villager", "creative_inventory")},
    **{_C + f"creative_inventory/tab_{side}_{state}_{n}": "framed"
       for side in ("top", "bottom") for state in ("selected", "unselected") for n in range(1, 8)},
    "minecraft:gui/sprites/gamemode_switcher/slot": "copper", "minecraft:gui/sprites/gamemode_switcher/selection": "mark",
    _W + "checkbox": "inset", _W + "checkbox_selected": "inset",
    _W + "checkbox_highlighted": ("lit", _W + "checkbox"),
    _W + "checkbox_selected_highlighted": ("lit", _W + "checkbox_selected"),
    _W + "cross_button": "copper", _W + "cross_button_highlighted": ("lit", _W + "cross_button"),
    **{_W + f"{lock}_button": "copper" for lock in ("locked", "unlocked")},
    **{_W + f"{lock}_button_highlighted": ("lit", _W + f"{lock}_button") for lock in ("locked", "unlocked")},
    **{_W + f"{lock}_button_disabled": ("dim", _W + f"{lock}_button") for lock in ("locked", "unlocked")},
    _W + "page_backward": "mark", _W + "page_forward": "mark",
    _W + "page_backward_highlighted": ("lit", _W + "page_backward"),
    _W + "page_forward_highlighted": ("lit", _W + "page_forward"),
    _W + "scroller": "copper", _W + "scroller_background": "inset",
    _W + "slider_handle": "copper", _W + "slider_handle_highlighted": ("lit", _W + "slider_handle"),
    _W + "slot_frame": "copper",
    _W + "tab": "inset", _W + "tab_selected": "inset", _W + "tab_highlighted": ("lit", _W + "tab"),
    _W + "tab_selected_highlighted": ("lit", _W + "tab_selected"),
    _W + "text_field": "inset", _W + "text_field_highlighted": ("lit", _W + "text_field"),
    _CU + "button": "copper", _CU + "button_small": "copper", _CU + "cosmetic_off": "copper",
    _CU + "cosmetic_on": "copper",
    **{_CU + f"{name}_highlighted": ("lit", _CU + name) for name in ("button", "button_small", "cosmetic_off", "cosmetic_on")},
    _CU + "inventory": "framed",
    "invtweaks:gui/button_sprites": "copper",
    _R + "button": "copper", _R + "button_highlighted": ("lit", _R + "button"),
    **{_R + f"{kind}_overlay": "copper" for kind in ("crafting", "furnace")},
    **{_R + f"{kind}_overlay_highlighted": ("lit", _R + f"{kind}_overlay") for kind in ("crafting", "furnace")},
    **{_R + f"{kind}_overlay_disabled": ("warn", _R + f"{kind}_overlay") for kind in ("crafting", "furnace")},
    **{_R + f"{kind}_overlay_disabled_highlighted": ("lit", _R + f"{kind}_overlay_disabled")
       for kind in ("crafting", "furnace")},
    **{_R + f"{kind}filter_{state}": "plate" for kind in ("", "furnace_") for state in ("enabled", "disabled")},
    **{_R + f"{kind}filter_{state}_highlighted": ("lit", _R + f"{kind}filter_{state}")
       for kind in ("", "furnace_") for state in ("enabled", "disabled")},
    _R + "overlay_recipe": "framed", _R + "tab": "framed", _R + "tab_selected": "framed",
    _R + "page_backward": "mark", _R + "page_forward": "mark",
    _R + "page_backward_highlighted": ("lit", _R + "page_backward"),
    _R + "page_forward_highlighted": ("lit", _R + "page_forward"),
    **{_R + f"slot_{many}{state}": "copper" for many in ("", "many_") for state in ("craftable", "uncraftable")},
    _H + "effect_background": "inset", _H + "effect_background_ambient": "inset",
    _H + "hotbar_attack_indicator_background": "mark", _H + "hotbar_attack_indicator_progress": "copper",
    **{f"minecraft:gui/sprites/toast/{name}": "copper" for name in ("mouse", "right_click", "movement_keys")},
    **{f"minecraft:gui/sprites/toast/{name}": "keep" for name in ("recipe_book", "social_interactions", "tree")},
    "minecraft:gui/sprites/toast/wooden_planks": ("block", "minecraft:block/oak_planks"),
    # Phase 4 (Dec 26): JEI's icons and its brewing stand in the inlay's walnut and brass; JEI's panels, buttons,
    # slots and tabs are built from the pack's pieces instead (canvas_mods). Lootr's toast marks likewise.
    **{_J + name: "mark" for name in (
        "icons/arrow_next_v2", "icons/arrow_previous_v2", "icons/bookmark_button_disabled",
        "icons/bookmark_button_enabled", "icons/bookmarks_first", "icons/craftable_first", "icons/config_button",
        "icons/config_button_cheat", "icons/flame", "icons/flame_empty", "icons/history_button_disabled",
        "icons/history_button_enabled", "icons/list_badge", "icons/tag_badge", "icons/recipe_bookmark",
        "icons/recipe_transfer", "icons/shapeless_icon_v2", "recipe_arrow", "recipe_arrow_filled", "recipe_plus_sign",
        "brewing_stand_arrow", "brewing_stand_bubbles", "brewing_stand_background_v2")},
    # Found by the Dec 26 audit (copper_canvas.py audit): the search's completion list and the blaze's heat bar.
    _J + "completion_overlay_background": "inset", _J + "brewing_stand_blaze_heat": "keep",
    _J + "icons/info": "keep",  # the usual white-on-blue info sign; the brass retint blurred its "i"
    "lootr:gui/sprites/toast/decay": "mark", "lootr:gui/sprites/toast/refresh": "mark",
    "jade:gui/sprites/progress": "mark", "jade:gui/sprites/progress_base": "mark", "jade:gui/sprites/energy": "mark",
    _A + "box_obtained": "keep", _A + "box_unobtained": "plate", _A + "title_box": "inset",
    **{_A + f"{kind}_frame_obtained": "keep" for kind in ("challenge", "goal", "task")},
    **{_A + f"{kind}_frame_unobtained": "copper" for kind in ("challenge", "goal", "task")},
    **{_A + f"tab_{side}_{place}{state}": "framed" for side, places in (
        ("above", ("left", "middle", "right")), ("below", ("left", "middle", "right")),
        ("left", ("top", "middle", "bottom")), ("right", ("top", "middle", "bottom")))
       for place in places for state in ("", "_selected")},
}
_GS = "minecraft:gui/sprites/"
# The menus' small icons (Dec 26): arrows and plain buttons in copper, lit when highlighted; signal bars, status
# lamps and headers in copper with their colours kept; pictures (items, heads, globes, numbers) kept, enlarged and
# grained. The game's blue highlighted arrows would keep their blue, so ours are lit from the plain ones.
_ARROWS = {"server_list": ("join", "move_down", "move_up"), "transferable_list": ("move_down", "move_up", "select", "unselect"),
           "world_list": ("join", "marked_join")}
INTERFACE_SPRITES.update({
    **{_GS + f"{folder}/{name}": "copper" for folder, names in _ARROWS.items() for name in names},
    **{_GS + f"{folder}/{name}_highlighted": ("lit", _GS + f"{folder}/{name}")
       for folder, names in _ARROWS.items() for name in names},
    **{_GS + f"spectator/scroll_{side}": "mark" for side in ("left", "right")},  # brass, to read on the hotbar walnut
    **{_GS + f"statistics/sort_{way}": "copper" for way in ("up", "down")},
    _GS + "statistics/header": "copper",
    **{_GS + f"statistics/{name}": "keep" for name in (
        "block_mined", "item_broken", "item_crafted", "item_dropped", "item_picked_up", "item_used")},
    **{_GS + f"icon/ping_{n}": "copper" for n in (1, 2, 3, 4, 5, "unknown")},
    **{_GS + f"server_list/{kind}_{n}": "copper" for kind in ("ping", "pinging") for n in range(1, 6)},
    _GS + "server_list/unreachable": "copper", _GS + "server_list/incompatible": "copper",
    **{_GS + f"world_list/{name}": "copper" for name in ("error", "warning")},
    **{_GS + f"world_list/{name}_highlighted": "keep" for name in ("error", "warning")},
    **{_GS + f"realm_status/{name}": "copper" for name in ("closed", "expired", "expires_soon", "open")},
    **{_GS + f"social_interactions/{name}": "copper" for name in ("mute_button", "unmute_button", "report_button")},
    **{_GS + f"social_interactions/{name}_highlighted": ("lit", _GS + f"social_interactions/{name}")
       for name in ("mute_button", "unmute_button", "report_button")},
    _GS + "social_interactions/report_button_disabled": ("dim", _GS + "social_interactions/report_button"),
    _GS + "icon/chat_modified": "mark",
    **{_GS + f"icon/{name}": "keep" for name in (
        "accessibility", "checkmark", "draft_report", "info", "invite", "language", "link", "link_highlighted",
        "new_realm", "news", "search", "trial_available", "unseen_notification", "video_link",
        "video_link_highlighted")},
    **{_GS + f"notification/{name}": "keep" for name in ("1", "2", "3", "4", "5", "more")},
    **{_GS + f"pending_invite/{name}": "keep" for name in ("accept", "accept_highlighted", "reject", "reject_highlighted")},
    **{_GS + f"player_list/{name}": "keep" for name in ("make_operator", "remove_operator", "remove_player")},
    **{_GS + f"spectator/{name}": "keep" for name in ("close", "teleport_to_player", "teleport_to_team")},
})
# Sheets whose slots get the pack's socket after their retint (Curios's slot column).
SOCKETED = {_CU + "inventory"}

# Create's own menu (the Create button on the title screen) draws its own cube panorama with the game's renderer;
# it takes the pack's title panorama, painted once as a 360-degree view (plans/menu-panorama.json).
PANORAMA_TWINS = {f"create:gui/title/background/panorama_{n}": f"minecraft:gui/title/background/panorama_{n}"
                  for n in range(6)}
# The advancement tabs' backgrounds are copies of block textures (checked pixel for pixel, Dec 26); they take the
# pack's painted blocks.
PANORAMA_TWINS.update({f"minecraft:gui/advancements/backgrounds/{tab}": f"minecraft:block/{block}" for tab, block in (
    ("adventure", "sandstone_top"), ("end", "end_stone"), ("husbandry", "farmland"), ("nether", "netherrack"),
    ("stone", "stone"))})
# The game's atlas stitcher silently leaves out a sprite wider than the atlas is when it next grows downward, and
# draws the missing-texture check in its place (guides.atlas_drops): the pilot's 4x hotbar met it on Dec 25. A
# clear sprite wider and taller than any other GUI sprite is stitched first, so the atlas is that wide from the start
# and every strip it grows has room; the pack reports whether every sprite fits.
ATLAS_ANCHOR = "copper_canvas:gui/sprites/atlas_anchor"
ATLAS_ANCHOR_SIZE = (1024, 512)
WIDGET_STATES = {"minecraft:gui/sprites/widget/button_highlighted": ("minecraft:gui/sprites/widget/button", "lit"),
                 "minecraft:gui/sprites/widget/button_disabled": ("minecraft:gui/sprites/widget/button", "dim"),
                 "minecraft:gui/sprites/widget/slider_highlighted": ("minecraft:gui/sprites/widget/slider", "lit")}
FACE_MOVES = {f"minecraft:entity/horse/{name}": HORSE_MUZZLE for name in (
    "horse_white", "horse_brown", "horse_black", "horse_chestnut", "horse_creamy", "horse_darkbrown", "horse_gray",
    "horse_zombie", "donkey", "mule")}
# Guide magenta left in a few textures, outside despill's hue test: the warped window's glass strokes and trapdoor's
# hole edges, the flour's underside, the spyglass's cap. Refilled from their neighbours in the edition (guide_pink).
FRINGE_FIX = {"minecraft:block/sculk_vein", "minecraft:block/warped_trapdoor", "create:block/palettes/warped_window",
              "create:block/palettes/warped_window_connected", "create:item/wheat_flour", "minecraft:item/spyglass_model"}


def colour_fixed(resource, drawn, source):
    """DRAWN with the pack-time colour corrections above, for RESOURCE whose game texture is SOURCE."""
    if resource in TRUNKS:
        game = np.asarray(source.convert("RGBA"), dtype=np.int16)
        trunk = (game[..., 3] > 0) & (game[..., 0] > game[..., 1])
        trunk[:TRUNKS[resource]] = False
        where = np.asarray(Image.fromarray(trunk.astype(np.uint8) * 255).resize(drawn.size, Image.NEAREST)) > 127
        out = np.asarray(drawn.convert("RGBA")).copy()
        out[where, :3] = np.asarray(guides.texel_colour(drawn, source))[where]
        return Image.fromarray(out, "RGBA")
    if resource in COLOUR_FIX:
        game = source.crop((0, 0, source.width, source.width)) if source.height > source.width else source
        return guides.recolor(drawn, game, game, keep=0.0)
    if resource in TEXEL_COLOUR or (resource.startswith(SMALL_PART_FOLDERS) and source.height == source.width
                                    and int((np.asarray(source.convert("RGBA"))[..., 3] >= 128).sum()) <= SMALL_PART):
        alpha = drawn.getchannel("A") if drawn.mode == "RGBA" else None
        fixed = guides.texel_colour(drawn, source)
        if alpha is not None:
            fixed.putalpha(alpha)
        return fixed
    return drawn

# Weathered copper bulbs keep the plain bulb's light: recoloured whole from the lit copper bulb, the glow turned the
# oxidised green and the power dot green too (the game keeps them orange and red). Each is its weathered body's
# painting with the texels where the game's state differs from that body taken from the plain bulb's painting of
# the same state: TARGET: (BODY, STATE).
GRAFTS = {f"minecraft:block/{age}_copper_bulb{state}": (f"minecraft:block/{age}_copper_bulb{body}",
                                                        f"minecraft:block/copper_bulb{state}")
          for age in ("exposed", "weathered", "oxidized")
          for state, body in (("_lit", ""), ("_powered", ""), ("_lit_powered", "_powered"))}

_RIGS = []


def dark_faces(image, resource, sources):
    """An entity painting with the faces the game paints near-black kept dark (see guides.keep_dark_faces)."""
    if not _RIGS:
        _RIGS.append(entity_uv.load())
    source = sources.image(resource).convert("RGBA")
    extras = entity_uv.plan_extras(resource, source, _RIGS[0])
    if not extras or not extras.get("boxes"):
        return image
    rects = [r for _, u, v, w, h, d in extras["boxes"] for _, *r in guides.box_faces(u, v, w, h, d)]
    return guides.keep_dark_faces(image, source, rects)


ALTERNATES = ART / "alternates.json"
TWINS = ART / "twins.json"  # textures that use another texture's painting: their game pixels are identical


def twins(path=TWINS):
    """{texture: the texture whose painting it uses}, from twins.json. A twin is left out of paint plans; the pack
    writes it from its partner's painting, but only while the two game textures stay pixel-identical."""
    if not Path(path).is_file():
        return {}
    return {k: v for k, v in json.loads(Path(path).read_text(encoding="utf-8")).items() if not k.startswith("_")}


def _ref(name):
    return name if ":" in name else "minecraft:" + name


def alternate_states(state, models, texture, alternates, weight):
    """A blockstate whose variants pick among a texture's painting and its alternatives by weight (#504 pilot).

    STATE is the game's blockstate, MODELS the game's model JSON by model name for every model it names, TEXTURE
    the texture the alternatives replace, ALTERNATES [(texture name, weight)], WEIGHT the original's. A variant
    whose model names TEXTURE becomes a weighted list keeping its rotation; each alternative gets a copy of that
    model naming the alternative instead. Returns (state, {model name: model JSON}); multipart states are left as
    they are."""
    new_models = {}

    def swap(entry):
        model = _ref(entry.get("model", ""))
        found = models.get(model) or {}
        if texture not in {_ref(v) for v in (found.get("textures") or {}).values() if isinstance(v, str) and not v.startswith("#")}:
            return entry
        choices = [dict(entry, weight=weight)]
        for alt, alt_weight in alternates:
            suffix = alt.split("/")[-1][len(texture.split("/")[-1]) + 1:] or alt.split("/")[-1]
            name = f"{model}_{suffix}"  # stone_bricks + stone_bricks_alt1 -> model block/stone_bricks_alt1
            new_models[name] = dict(found, textures={k: (alt if isinstance(v, str) and _ref(v) == texture else v)
                                                     for k, v in found["textures"].items()})
            choices.append(dict(entry, model=name, weight=alt_weight))
        return choices

    if "variants" not in state:
        return state, {}
    variants = {}
    for key, value in state["variants"].items():
        if isinstance(value, dict):
            variants[key] = swap(value)
        else:
            variants[key] = value  # already weighted by the game: left as it is
    return dict(state, variants=variants), new_models


def match_mean(image, like):
    """IMAGE with each colour channel scaled so its mean over opaque pixels is LIKE's: an alternative painting that
    came back a little brighter or bluer would show as lighter blocks scattered through a wall."""
    image, like = image.convert("RGBA"), like.convert("RGBA")
    bands = []
    alpha = image.getchannel("A")
    for n in range(3):
        mine = sum(v * c for v, c in enumerate(image.getchannel(n).histogram(alpha)))
        theirs = sum(v * c for v, c in enumerate(like.getchannel(n).histogram(like.getchannel("A"))))
        count_mine = max(1, sum(image.getchannel(n).histogram(alpha)))
        count_theirs = max(1, sum(like.getchannel(n).histogram(like.getchannel("A"))))
        gain = (theirs / count_theirs) / max(1e-6, mine / count_mine)
        bands.append(image.getchannel(n).point(lambda v, g=gain: min(255, round(v * g))))
    return Image.merge("RGBA", bands + [alpha])


def alternate_entries(spec):
    """alternates.json's (texture, entry) pairs in build order. An entry with 'over' is a face the layer graph draws
    over another texture (mossy cobblestone over cobblestone): it takes one alternative for each of that texture's,
    named with the same suffix and weighted alike, and comes after it, since each is its layer over that alternative."""
    plain = {texture: entry for texture, entry in spec.items() if not texture.startswith("_")}
    entries = [(texture, entry) for texture, entry in plain.items() if "over" not in entry]
    for texture, entry in plain.items():
        if "over" not in entry:
            continue
        base = plain[entry["over"]]
        alts = []
        for alt in base["alternates"]:
            if not alt["name"].startswith(entry["over"]):
                raise ValueError(f"{alt['name']} is not named after {entry['over']}")
            alts.append(dict(name=texture + alt["name"][len(entry["over"]):], weight=alt["weight"], under=alt["name"]))
        entries.append((texture, dict(entry, weight=entry.get("weight", base.get("weight", 1)), alternates=alts)))
    return entries


def alternate_names(path=ALTERNATES):
    """Every alternative texture alternates.json names, painted or not, and every other painting an alternative is
    cut from: the main pack leaves them all out."""
    path = Path(path)
    if not path.is_file():
        return set()
    names = set()
    for texture, entry in alternate_entries(json.loads(path.read_text(encoding="utf-8"))):
        for alt in entry["alternates"]:
            names.add(alt["name"])
            if alt.get("from", texture) != texture:
                names.add(alt["from"])
    return names


def write_alternates(out, size, library, sources, path=ALTERNATES, variants=None):
    """Write each alternative texture, its models and the weighted blockstate. Returns the count of alternative
    textures written and the names alternates.json gives (painted or not). An alternative with 'from' is cut from
    that painting (the texture's own, or another painting of it) rather than painted for itself; one with 'under' (an
    'over' entry, alternate_entries) is the texture's own layer laid over that alternative."""
    path = Path(path)
    if not path.is_file():
        return 0, set()
    spec = json.loads(path.read_text(encoding="utf-8"))
    written, names, cache, made = 0, set(), {}, {}
    for texture, entry in alternate_entries(spec):
        names |= {alt["name"] for alt in entry["alternates"]}
        if "over" in entry:
            master = library.master_path(texture)
            spec_layer = layer_graph().get(texture, {})
            if not master.is_file() or spec_layer.get("base") != entry["over"]:
                continue  # unpainted, or the layer graph doesn't draw it over that texture
            painted = [alt for alt in entry["alternates"] if alt["under"] in made]
        else:
            painted = [alt for alt in entry["alternates"]
                       if library.master_path(alt.get("from", alt["name"])).is_file()]
        if not painted:
            continue
        source = sources.image(texture)
        width = source.width * size // 16
        if "over" in entry:  # its own layer over each alternative of the texture beneath
            record = json.loads(master.with_suffix(".json").read_text(encoding="utf-8"))
            images = [(alt, still_edition(texture, record, master, library, sources, size, variants or {},
                                          cache=cache, under=made[alt["under"]])) for alt in painted]
        else:
            if entry.get("edges") == "shared":  # beside the very image the main pack writes, edge for edge
                master = library.master_path(texture)
                record = json.loads(master.with_suffix(".json").read_text(encoding="utf-8"))
                original = still_edition(texture, record, master, library, sources, size, variants or {}, cache=cache)
            else:
                found = painting(texture, library, sources, {})
                original = edition(found[0], found[1], width, source) if found else None
            images = []
            for alt in painted:
                if alt.get("from") == texture:
                    image = original
                else:
                    master = library.master_path(alt.get("from", alt["name"]))
                    record = json.loads(master.with_suffix(".json").read_text(encoding="utf-8"))
                    image = edition(Image.open(master), record, width, source)
                    if original is not None:  # same palette and brightness as the painting it stands beside
                        image = match_mean(image, original)
                if entry.get("edges") == "shared":
                    image = variety.alternative(original, image.convert(original.mode), alt.get("shift", (0, 0)))[0]
                images.append((alt, image))
        for alt, image in images:
            target = out / Sources.entry(alt["name"])
            target.parent.mkdir(parents=True, exist_ok=True)
            image.save(target)
            made[alt["name"]] = image
            written += 1
        namespace, block = entry["block"].split(":", 1)
        state = json.loads(sources.raw(f"assets/{namespace}/blockstates/{block}.json"))
        models = {}
        for value in (state.get("variants") or {}).values():
            for item in value if isinstance(value, list) else [value]:
                model = _ref(item["model"])
                ns, rest = model.split(":", 1)
                models[model] = json.loads(sources.raw(f"assets/{ns}/models/{rest}.json"))
        state, new_models = alternate_states(state, models, texture, [(a["name"], a["weight"]) for a in painted],
                                             entry.get("weight", 1))
        for model, data in new_models.items():
            ns, rest = model.split(":", 1)
            target = out / f"assets/{ns}/models/{rest}.json"
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_text(json.dumps(data, indent=2), encoding="utf-8")
        target = out / f"assets/{namespace}/blockstates/{block}.json"
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(json.dumps(state, indent=2), encoding="utf-8")
    return written, names


# #579: pin the finished RGB pixels, including the base and mask of a layered
# face. A new painting, changed composition or different edition needs review.
SANDSTONE_BOTTOM = "minecraft:block/sandstone_bottom"
CUT_TUFF = "create:block/palettes/stone_types/cut/tuff_cut"
EDGE_INPUTS = {
    SANDSTONE_BOTTOM: {
        16: "113f48c6b5ce689c4297e57ad850bb5579ab3be3f83b1ba9d4c135b67135d556",
        32: "45b4f669edfda9f3154df7f91b35b9c9960e205f806ed06595b6500539bedc82",
        64: "97cb38a9998a9264427f3382bf0d76978f4114b3f55fff2f798e3497a1253635",
    },
    CUT_TUFF: {
        16: "cd032e8bdba45433cdd3741bd15c71a3565b92a046a41d186568ca239e6036ec",
        32: "6934b8fbeb1db8b20afd70c96dc7e14db7d34189e9b026cdcf95231a2b1f388a",
        64: "b40a703c1a7a8b849e79bae465c6fb3fd780a0258de270e317b84031b9b48362",
    },
}


def balance_edges(resource, image):
    """Move part of each opposite edge difference into a narrow taper, without resampling the interior."""
    expected = EDGE_INPUTS.get(resource, {}).get(image.width)
    if (not expected or image.height != image.width or image.mode != "RGB"
            or canvas.digest(image.tobytes()) != expected):
        return image
    pixels = np.array(image, dtype=float)
    underside = resource == SANDSTONE_BOTTOM
    width = image.width // (8 if underside else 16)
    for axis in ((0,) if underside else (0, 1)):
        rows = pixels.swapaxes(0, axis)
        # Leave 30% of the jump as texture. Equal and opposite offsets keep each
        # column's mean and let cut tuff retain its broad horizontal bands too.
        offset = (rows[-1] - rows[0]) * 0.35
        if underside:
            # Keep the existing left/right join exactly, even at the corners.
            offset[[0, -1]] = offset[[0, -1]].mean(axis=0)
        for i in range(width):
            shift = np.rint(offset * (1 - i / width))
            # Bound the transfer before adding it so neither end clips.
            first, last = rows[i], rows[-1 - i]
            shift = np.clip(shift, np.maximum(-first, last - 255), np.minimum(255 - first, last))
            if underside:
                ends = shift[[0, -1]]
                shift[[0, -1]] = np.sign(ends) * np.abs(ends).min(axis=0)
            first += shift
            last -= shift
    return Image.fromarray(pixels.astype(np.uint8))


def still_edition(resource, record, path, library, sources, size, variants, quilt=None, cache=None, layers=None,
                  under=None):
    """A still texture's edition as the main pack writes it: its painting (or its family's, for a variant), colour
    fixes, seam fixes (QUILT: the faces to make wrap, seamless.json's by default), the edition at SIZE, the
    per-texture finishes, and for a layered face (LAYERS, layers.json's by default) its base's edition under its own
    layer. CACHE, a dict, keeps editions already made in one build, so a base under many faces is made once. UNDER,
    an image, stands in for a layered face's base edition (the add-on's alternatives); such an edition is not cached."""
    if cache is not None and under is None and (resource, size) in cache:
        return cache[resource, size]
    layers = layer_graph() if layers is None else layers
    quilt = seamless_faces() if quilt is None else quilt
    if resource in layers:
        quilt = quilt - {resource}  # a layered face takes its tiling from its base
    source = sources.image(resource)
    drawn = Image.open(path)
    if resource in variants:  # a near-identical state shares its family's painting except where it differs
        base, differ = variants[resource]
        drawn = guides.compose_variant(Image.open(library.master_path(base)), drawn, differ)
    drawn = colour_fixed(resource, drawn, source)
    drawn, record = seam_fixed(resource, record, drawn, source, quilt)
    # A texture keeps its proportion to the game's own: a 32-pixel atlas is twice an ordinary face.
    width = source.width * size // 16
    if "gui/title/background/" in resource:
        width = 512 if size <= 32 else 1024  # the title panorama is a screen backdrop, not a block face
    if interface(resource):
        image = guides.gui_edition(drawn, source, size, sprite=bool(record.get("sprite")))
    else:
        image = edition(drawn, record, width, source, resource)
    if resource in FRINGE_FIX:
        image = guides.despill(image, rounds=16, mask=guides.guide_pink)
    if resource in MARKS:
        image = guides.keep_marks(image, source, MARKS[resource])
    if resource in GREY_OVERLAYS:  # the game multiplies the cracks over the block, so they carry no colour
        alpha = image.getchannel("A") if image.mode == "RGBA" else None
        image = image.convert("L").convert("RGB")
        if alpha is not None:
            image.putalpha(alpha)
    if resource in FACE_MOVES:
        image = guides.move_face(image, source.size, *FACE_MOVES[resource])
    if resource not in MAGENTA_KEEP and resource not in GREY_OVERLAYS:
        image = guides.unmagenta(image, source)
    if resource in layers:
        image = layered(resource, image, layers[resource], library, sources, size, variants, cache, layers, under)
    if resource in EDGE_INPUTS:
        image = balance_edges(resource, image)
    # #579: the cut rock's opposite edges have different lighting. Correct the finished
    # edition, after sharpening. A replacement painting needs its own tiling review.
    if (resource == "create:block/palettes/stone_types/cut/asurine_cut"
            and size in (16, 32, 64) and image.size == (size, size) and image.mode == "RGB"
            and canvas.digest(path.read_bytes()) == "48ab157280469fc8656909955cc8a0e08b0d6ee18eade0c612b4549f6009b84f"):
        image = tiling.make_periodic(image)
    if cache is not None and under is None:
        cache[resource, size] = image
    return image


def procedural_frames(still, resource, spec):
    """Build our own motion from the final painted still; Trial 4 is the 64px reference."""
    if still.width != still.height:
        raise ValueError(f"Expected a square still for procedural animation of {resource}")
    options = {k: v for k, v in spec.items() if k not in ("frametime", "sway")}
    if "min_group" in options:
        # The reference threshold counts 64px texels, not blocks. At 16px a soul pit
        # would otherwise be smaller than the cutoff and remain completely static.
        options["min_group"] = max(1, round(options["min_group"] * (still.width / 64) ** 2))
    make = guides.sway_frames if spec.get("sway") else guides.glow_frames
    frames = make(still, resource, **options)
    if len(frames) != spec["frames"] or any(frame.size != still.size for frame in frames):
        raise ValueError(f"Unexpected procedural frames for {resource}")
    alpha = still.convert("RGBA").getchannel("A").tobytes()
    if any(frame.convert("RGBA").getchannel("A").tobytes() != alpha for frame in frames):
        raise ValueError(f"Unexpected alpha change in procedural frames for {resource}")
    return frames


def write_procedural_strip(target, still, resource, spec, source_meta=None):
    """Keep the game's non-animation metadata; own only the new animation timeline."""
    metadata = json.loads(source_meta) if source_meta is not None else {}
    if "animation" in metadata:
        raise ValueError(f"Refusing to replace native animation of {resource}")
    frames = procedural_frames(still, resource, spec)
    width, height = still.size
    strip = Image.new("RGBA", (width, height * len(frames)))
    for n, frame in enumerate(frames):
        strip.paste(frame, (0, n * height))
    metadata["animation"] = {"frametime": spec.get("frametime", 3), "interpolate": True}
    target.parent.mkdir(parents=True, exist_ok=True)
    strip.save(target)
    target.with_suffix(".png.mcmeta").write_text(json.dumps(metadata, indent=2), encoding="utf-8")


def write_glow(out, size, library, sources, variants):
    """Reproduce the historic glow trial as a standalone comparison pack. Normal packs use the final stills."""
    written, cache = 0, {}
    for resource, spec in GLOW.items():
        path = library.master_path(resource)
        if not path.is_file() or not sources.has(resource) or animated(resource, sources):
            continue
        record = json.loads(path.with_suffix(".json").read_text(encoding="utf-8"))
        still = still_edition(resource, record, path, library, sources, size, variants, cache=cache)
        source_meta = (sources.read(resource, ".mcmeta")
                       if Sources.entry(resource, suffix=".png.mcmeta") in sources.index else None)
        write_procedural_strip(out / Sources.entry(resource), still, resource, spec, source_meta)
        written += 1
    return written


def check_style_plan(plan, library, sources, out, style_sha256=None):
    """Check the complete isolated trial before pack writes anything, even with --only.

    A layer, variant or interface can read masters outside the requested outputs.
    Rebuild request identities offline. Never use the saved job as the expected one.
    """
    if out.exists() and (not out.is_dir() or any(out.iterdir())):
        raise ValueError("Use a fresh output directory for a style plan")
    art = Art(ART)
    ident = plan.get("style")
    if not ident or ident not in art.layer_ids("styles") or art.layer("styles", ident).get("id") != ident:
        raise ValueError("Style plan needs an explicit, known style ID")
    words = style(ident, art)
    if style_sha256 is not None and words["style_source"][1] != style_sha256:
        raise ValueError(f"Unexpected style SHA-256 for {ident}")
    for filename in ("derived.json", "recolored.json", "states.json"):
        if (library.root / filename).exists():
            raise ValueError(f"Unverified style mapping {filename}")
    for entry in plan["jobs"]:
        if entry.get("rejected"):
            continue
        if entry.get("kind") in ("derive", "recolor", "state"):
            raise ValueError(f"Unverified style derivation for {entry['target']}")
        if "target" not in entry:
            # selected() normally reports and skips unresolved objects during exploration.
            try:
                art.entries(entry["object"])
            except KeyError as exc:
                raise ValueError(f"Unresolved style plan object {entry.get('object')}: {exc}") from exc

    expected = set()
    for name, group in editable_units(plan, None, art, library, sources):
        entry = group[0]
        target = entry["target"]
        if name is not None or entry["kind"] in ("frames", "panorama") or entry.get("save_as"):
            raise ValueError(f"Style plan requires independent requests for {target}")
        if words.get("reference_image") and not entry.get("reference", True):
            raise ValueError(f"Missing style reference for {target}")
        if not sources.has(target) or not paintable(entry, library, sources):
            raise ValueError(f"Unresolved style plan input for {target}")
        job, _ = prepare(name, group, library, sources, words, art)
        rules = recorded_rules(entry, words, art)
        for resource in unit_resources(group):
            path = library.master_path(resource)
            sidecar = path.with_suffix(".json")
            if path in expected:
                raise ValueError(f"Duplicate style plan output {resource}")
            expected.update((path, sidecar))
            if not sidecar.is_file():
                raise ValueError(f"Missing style lineage for {resource}")
            try:
                record = json.loads(sidecar.read_text(encoding="utf-8"))
            except ValueError as exc:
                raise ValueError(f"Unreadable style lineage for {resource}") from exc
            if not isinstance(record, dict) or record.get("style") != ident:
                raise ValueError(f"Missing or foreign master style for {resource}, expected {ident}")
            if (record.get("target") != target or record.get("object") != entry.get("object")
                    or record.get("origin") != sources.origin(target) or record.get("kind") != entry["kind"]
                    or record.get("repairs")
                    or record.get("rules") != rules or record.get("job") != job.name()
                    or record.get("prompt_sha256") != sha(job.prompt.encode("utf-8"))
                    or not intact_master(library, resource, record)):
                raise ValueError(f"Stale or unverified style lineage for {resource}")
    if not expected:
        raise ValueError("No independent paintings in style plan")
    root = library.root / "masters"
    for path in root.rglob("*"):
        if path.is_symlink() or (path.is_file() and path not in expected):
            raise ValueError(f"Unclassified style input {path.relative_to(root)}")


def pack(args):
    if not any(Path(MOD_CACHE).glob("*.jar")):
        # Without the mods' jars Sources indexes no mod textures, so every mod texture would be left out with no
        # warning (the Dec 26 audit, in a worktree whose .local had no mod cache).
        raise SystemExit(f"no mod jars in {MOD_CACHE}: link or copy the mod cache before building a pack")
    library, sources = canvas.Library(), Sources()
    painted_items = {}
    expected_items = {}
    expected_icons = {}
    legacy_items = set()
    out = Path(args.out)

    scope = getattr(args, "style_plan", None)
    pin = getattr(args, "style_sha256", None)
    if scope is not None:
        check_style_plan(json.loads(Path(scope).read_text(encoding="utf-8")), library, sources, out, pin)
    elif pin is not None:
        raise ValueError("--style-sha256 requires --style-plan")

    def master_bytes(resource):
        """A resource's master painting as bytes (the misread-painting fixes key on its hash), or None."""
        path = library.master_path(resource)
        return path.read_bytes() if path.is_file() else None
    CUTOUT.update(on=bool(getattr(args, "cutout_pilot", False)), report={})
    written = 0
    skipped = []
    variants = {} if getattr(args, "no_variants", False) else variant_bases(library, sources)
    if getattr(args, "alternates_addon", False):
        # The weighted alternatives ship as their own small pack, placed just above the main one: a player who layers
        # another pack's stone bricks over ours leaves the add-on off instead of getting a patchwork (#504).
        alternates, _ = write_alternates(out, args.size, library, sources, variants=variants)
        description = f"Copper & Canvas {args.name}: varied surfaces add-on ({args.size}x), above Copper & Canvas"
        (out / "pack.mcmeta").write_text(json.dumps({"pack": {"pack_format": PACK_FORMAT, "description": description}},
                                                    indent=2), encoding="utf-8")
        print(f"{alternates} weighted alternatives at {args.size} px in {out}")
        return 0
    if getattr(args, "glow_addon", False):
        # A trial: glow for faces the game keeps still, as its own small pack above the main one, so the owner can
        # switch it off and compare (#504).
        written = write_glow(out, args.size, library, sources, variants)
        description = f"Copper & Canvas {args.name}: glow and motion trial add-on ({args.size}x), above Copper & Canvas"
        (out / "pack.mcmeta").write_text(json.dumps({"pack": {"pack_format": PACK_FORMAT, "description": description}},
                                                    indent=2), encoding="utf-8")
        print(f"{written} glowing textures at {args.size} px in {out}")
        return 0
    leave_out = alternate_names()  # they belong to the add-on
    layers, cache = layer_graph(), {}
    if args.only:  # a changed base changes every face layered on it
        args.only = sorted(layer_dependents(args.only, layers))
    # Load the approved set before filtering ordinary masters. A new fitting can
    # be a valid native-only selection with no earlier painting of its own.
    sheets = model_sheets.selected(library, sources, args.size, args.only)
    if args.only and model_sheets.WARM in sheets:
        args.only = sorted(set(args.only) | {model_sheets.PREFIX + model_sheets.WARM,
                                            model_sheets.PREFIX + model_sheets.COLD})
    gear_recipes = {small_cog.NAME: (small_cog, "small cog"), millstone.NAME: (millstone, "millstone")}
    gear_masters = {}
    fresh_stills = set()
    native = {}
    procedural = set()
    omni = canvas_omni.sprites(args.size, args.only)
    plates = approved_repairs.selected(library, sources, args.size, args.only, replacements=omni)
    for record, path in masters(library, args.only):
        resource = record["resource"]
        if Sources.entry(resource) in omni:
            continue  # This edition already has an approved native result, including its cutout.
        if resource in gear_recipes:
            recipe, _ = gear_recipes[resource]
            master = recipe.selected(record, path, sources, args.size)
            if master is not None:
                gear_masters[resource] = master
        expected = checked_item_master(resource, path, record, sources, args.size, library)
        if expected is not None:
            if (out / Sources.entry(resource, suffix=".png.mcmeta")).exists():
                raise ValueError(f"Unexpected painted item metadata for {resource}")
            if items.inherit_belt(resource, record, args.size):
                continue  # no override, including stale output checked below
            expected_items[resource] = expected
        elif resource in items.REVIEWED:
            legacy_items.add(resource)
        if record["kind"] == approved_icons.KIND:
            if sources.read(resource, ".mcmeta") is not None or (out / (Sources.entry(resource) + ".mcmeta")).exists():
                raise ValueError(f"Unexpected icon metadata for {resource}")
            with Image.open(path) as plate:
                data = approved_icons.read(resource, plate, sources.read(resource), args.size)
            if data is not None:
                native[resource] = expected_icons[resource] = data
                written += 1
            continue
        if record["kind"] == approved_items.KIND:
            meta = Sources.entry(resource, suffix=".png.mcmeta")
            if not sources.has(resource) or meta in sources.index or (out / meta).exists():
                raise ValueError(f"Expected a static game item without metadata for {resource}")
            native[resource] = approved_items.read(resource, path.read_bytes(), record, args.size)
            written += 1
            continue
        if resource in leave_out:
            continue
        if resource in LIGHT_FRAMES and sources.has(resource) and animated(resource, sources):
            light_strip(resource, record, Image.open(path), sources, args.size, out)
            written += 1
            continue
        if not sources.has(resource) or animated(resource, sources):
            # Only textures the game draws, and only still ones: an animated texture keeps the game's own frames.
            skipped.append(resource)
            continue
        if item_contours.selected(resource, record, args.size):
            with Image.open(path) as master:
                data = item_contours.edition(resource, master, sources.image(resource), args.size)
            if data is not None:
                native[resource] = data
                written += 1
                continue
        image = still_edition(resource, record, path, library, sources, args.size, variants, cache=cache,
                              layers=layers)
        if resource == "minecraft:block/melon_side":
            image = melon.accepted_melon(image, args.size, path.read_bytes())
        write_still(resource, image, sources, out, args.size)
        fresh_stills.add(resource)
        if record.get("sprite") and ":item/" in resource:
            painted_items[resource] = path, sources.image(resource).width * args.size // 16
        if resource in GLOW:
            procedural.add(resource)
        written += 1
    recolored_path, derived_path = library.root / "recolored.json", library.root / "derived.json"
    recolored = json.loads(recolored_path.read_text(encoding="utf-8")) if recolored_path.is_file() else {}
    derived = json.loads(derived_path.read_text(encoding="utf-8")) if derived_path.is_file() else {}
    for target_name, base_name in derived.items():
        found = painting(base_name, library, sources, recolored)
        if (args.only and target_name not in args.only and base_name not in args.only) or found is None:
            continue
        image = guides.derive(found[0], sources.image(base_name), sources.image(target_name),
                              sources.image(base_name).width * args.size // 16)
        if target_name in FRINGE_FIX:
            image = guides.despill(image, rounds=16, mask=guides.guide_pink)
        write_still(target_name, image, sources, out, args.size)
        written += 1
    for target_name, base_name in recolored.items():
        if (args.only and target_name not in args.only and base_name not in args.only) \
                or library.master_path(target_name).is_file() or animated(target_name, sources):
            continue  # a variant painted in its own right wins over its recolour
        found = painting(target_name, library, sources, recolored)
        if found is None:
            continue
        target_source = sources.image(target_name)
        if item_contours.selected(target_name, found[1], args.size):
            data = item_contours.edition(target_name, found[0], target_source, args.size)
            if data is not None:
                native[target_name] = data
                written += 1
                continue
        image = edition(found[0], found[1], target_source.width * args.size // 16, target_source)
        write_still(target_name, image, sources, out, args.size)
        fresh_stills.add(target_name)
        written += 1
    for texture in sorted(FRAME_SHEETS):
        if Sources.entry(texture) in omni:
            continue  # The reviewed strip includes its timing. Never assemble its old painted frames.
        if (args.only and texture not in args.only) or not sources.has(texture) or sources.animation(texture) is None:
            continue
        frames, meta = sources.frames(texture)
        order = frame_order(meta, len(frames))
        paths = {n: library.master_path(f"{texture}@{n:02d}") for n in range(len(frames))}
        missing = [n for n in order if not paths[n].is_file()]
        if missing:
            if len(missing) < len(order):
                print(f"skip {texture}: frames {', '.join(map(str, missing))} are not painted yet")
            continue
        width = frames[0].width * args.size // 16
        built = []
        for n in range(len(frames)):
            path = paths[n] if paths[n].is_file() else paths[order[0]]  # a frame the timeline never shows
            record = json.loads(path.with_suffix(".json").read_text(encoding="utf-8"))
            built.append(edition(Image.open(path), record, width, frames[n], f"{texture}@{n:02d}").convert("RGBA"))
        write_strip(texture, built, sources, out, width / frames[0].width)
        written += 1
    for target_name, base_name in ROLL_FRAMES.items():
        if (args.only and target_name not in args.only and base_name not in args.only) or not sources.has(target_name):
            continue
        found = painting(base_name, library, sources, recolored)
        frames, meta = sources.frames(target_name)
        if found is None:
            continue
        if frames[timeline(meta, len(frames))[0][0]].tobytes() != sources.image(base_name).tobytes():
            print(f"skip {target_name}: its first frame is no longer {base_name}, so that painting cannot start it")
            continue
        drawn = found[0]
        if target_name in PERIODIC_ROLL:  # a drum whose painting repeats at no height: make it repeat first
            drawn = periodic_band(drawn, sources.image(base_name).height, PERIODIC_ROLL[target_name])
        light_strip(target_name, found[1], drawn, sources, args.size, out, roll=True)
        written += 1
    for target_name, base_name in LIT_FROM.items():
        if (args.only and target_name not in args.only and base_name not in args.only) or not sources.has(target_name):
            continue
        found = painting(base_name, library, sources, recolored)
        if found is not None:
            idle = sources.image(base_name)
            if animated(base_name, sources):  # an animated base (the lantern) starts from its first frame
                base_frames, base_meta = sources.frames(base_name)
                idle = base_frames[timeline(base_meta, len(base_frames))[0][0]]
            light_strip(target_name, found[1], found[0], sources, args.size, out, painted_from=idle)
            written += 1
    if (not args.only or any("potion" in t or t == potion_fluid.WATER for t in args.only)) \
            and not library.master_path(potion_fluid.POTION).is_file():
        # Create's potion fluid: the painted water, re-levelled to the potion's greys (art/potion_fluid.py), before
        # the flows so potion_flow can follow it.
        def built_image(resource):
            path = out / Sources.entry(resource)
            return Image.open(path).convert("RGBA") if path.is_file() else None
        made = potion_fluid.potion(sources, built_image)
        if made is not None:
            strip, meta = made
            target = out / Sources.entry(potion_fluid.POTION)
            target.parent.mkdir(parents=True, exist_ok=True)
            strip.save(target)
            (out / (Sources.entry(potion_fluid.POTION) + ".mcmeta")).write_text(json.dumps(meta, indent=2),
                                                                                encoding="utf-8")
            written += 1
    for target_name, still_name in FLOW_FROM.items():
        if (args.only and target_name not in args.only and still_name not in args.only) or not sources.has(target_name):
            continue
        built = out / Sources.entry(still_name)
        if built.is_file():
            flow_strip(target_name, still_name, Image.open(built), sources, out)
            written += 1
    if not args.only or any("fire" in t for t in args.only):
        # Soul fire and the campfire flames from the painted fire (art/fire_family.py).
        def built_strip(resource):
            path = out / Sources.entry(resource)
            return Image.open(path).convert("RGBA") if path.is_file() else None
        # The campfire's logs, where their painting drew pictures in the log end and the lit bed (art/campfire_logs.py).
        for target_name, image in campfire_logs.logs(sources, built_strip, campfire_logs.rebuild(master_bytes)).items():
            image.save(out / Sources.entry(target_name))
            print(f"rebuilt {target_name}: " + ("its log end from painted oak" if target_name == campfire_logs.LOG
                                                else "its charred bark, glowing underside and coal bed from the painted bark and ash"))
        for target_name, strip in fire_family.strips(sources, built_strip).items():
            if library.master_path(target_name).is_file():
                continue  # painted in its own right wins
            width = strip.width
            frames = [strip.crop((0, n * width, width, (n + 1) * width)) for n in range(strip.height // width)]
            write_strip(target_name, frames, sources, out, width / sources.image(target_name).width)
            written += 1
    states_path = library.root / "states.json"
    for target_name, base_name in (json.loads(states_path.read_text(encoding="utf-8")).items()
                                   if states_path.is_file() else []):
        if (args.only and target_name not in args.only and base_name not in args.only) \
                or library.master_path(target_name).is_file() or not sources.has(target_name):
            continue  # a state painted in its own right wins over its base's
        found = painting(base_name, library, sources, recolored)
        if found is None:
            continue
        target_source = sources.image(target_name)
        image = dark_faces(guides.state_variant(found[0], sources.image(base_name), target_source), target_name, sources)
        record = dict(found[1], alpha=target_source.convert("RGBA").getchannel("A").getextrema()[0] < 255)
        image = edition(image, record, target_source.width * args.size // 16, target_source)
        target = out / Sources.entry(target_name)
        target.parent.mkdir(parents=True, exist_ok=True)
        image.save(target)
        copy_meta(target_name, sources, out)
        written += 1
    for target_name, partner in twins().items():
        if (args.only and target_name not in args.only and partner not in args.only) \
                or library.master_path(target_name).is_file() or not sources.has(target_name):
            continue  # a texture painted in its own right wins over its twin's painting
        found = painting(partner, library, sources, recolored)
        target_source = sources.image(target_name)
        if found is None:
            continue
        if not identical(target_source, sources.image(partner)):
            print(f"twin {target_name} no longer matches {partner} in the game's pixels; left to the game")
            continue
        image = edition(found[0], found[1], target_source.width * args.size // 16, target_source)
        target = out / Sources.entry(target_name)
        target.parent.mkdir(parents=True, exist_ok=True)
        image.save(target)
        copy_meta(target_name, sources, out)
        written += 1
    def drawn(resource):
        path = out / Sources.entry(resource)
        return Image.open(path).convert("RGBA") if path.is_file() else None

    if not args.only or any(t in sheet_patches.SHEETS for t in args.only):
        # Sheets painted as one picture (turtle eggs, sea pickle, bamboo stalk): each cell from the painting's best patch.
        for resource, image in sheet_patches.sheets(sources, drawn, sheet_patches.rebuild(master_bytes)).items():
            image.save(out / Sources.entry(resource))
            print(f"mended {resource}: each cell its models sample, from the painting's best-matching patch")
    if not args.only or any(t in sheet_patches.CELL_MENDS or t in sheet_patches.GAME_CELLS for t in args.only):
        # Thin cells off in otherwise right paintings: the table cloths' hem rows, the open pipe end's hole.
        for resource, image in sheet_patches.fixed_cells(sources, drawn).items():
            image.save(out / Sources.entry(resource))
            print(f"mended {resource}: the thin cells its painting drew off")
    if not args.only or any("candle" in t for t in args.only):
        # The candles' wick: the unlit painting's, kept dark, as the game draws it lit or not.
        mended = sheet_patches.wicks(sources, drawn)
        for resource, image in mended.items():
            image.save(out / Sources.entry(resource))
        if mended:
            print(f"{len(mended)} candles take their unlit painting's wick, kept dark")
    if not args.only or any("chest" in t for t in args.only):
        # An open chest shows its lower box's top: the painting's floor is rebuilt dark where it drew it bright.
        floors = chest_interior.floors(sources, drawn, entity_uv.load())
        for resource, image in floors.items():
            image.save(out / Sources.entry(resource))
        if floors:
            print(f"{len(floors)} chests had a bright inside floor; rebuilt dark from their own underside")
        # A double chest half whose painted latch is misread takes the other half's latch.
        for resource, image in chest_interior.latches(sources, drawn, entity_uv.load()).items():
            image.save(out / Sources.entry(resource))
            print(f"rebuilt {resource}'s latch from its other half's painting")
    if not args.only or any(t.endswith("_planks") or "boat" in t for t in args.only):
        # Boats and rafts in the edition's painted planks, chest boats with its painted chest (after the floors).
        for resource, image in boat_planks.boats(sources, drawn, entity_uv.load()).items():
            if library.master_path(resource).is_file():
                continue  # a boat painted in its own right wins
            target = out / Sources.entry(resource)
            target.parent.mkdir(parents=True, exist_ok=True)
            image.save(target)
            written += 1
    if not args.only or any("shield" in t or "armorstand" in t or "minecart" in t or "models/armor/" in t
                            or t.endswith(("_planks", "iron_block", "gold_block", "diamond_block", "netherite_block",
                                           "smooth_stone")) for t in args.only):
        # Shields, the armour stand, the minecart and the metal armour in the edition's painted wood, metals and stone
        # (after the planks).
        for resource, image in material_entities.entities(sources, drawn, entity_uv.load()).items():
            if library.master_path(resource).is_file():
                continue  # painted in its own right wins
            target = out / Sources.entry(resource)
            target.parent.mkdir(parents=True, exist_ok=True)
            image.save(target)
            written += 1
    if not args.only or any(t in material_entities.GRAIN for t in args.only):
        # Leather, turtle, elytra, trident and Create's worn armour: the game's colours with painted grain.
        for resource, image in material_entities.grained(sources, drawn, entity_uv.load(), library, args.size).items():
            if library.master_path(resource).is_file():
                continue  # painted in its own right wins
            target = out / Sources.entry(resource)
            target.parent.mkdir(parents=True, exist_ok=True)
            image.save(target)
            written += 1
    if not args.only or any(t.startswith(creature_materials.PREFIX) or t in creature_materials.REVIEWED
                            for t in args.only):
        # Coppermine's creatures: the mod's material cells with the relief of the painted swatches (one sheet).
        for resource, image in creature_materials.creatures(sources, library, args.size).items():
            if library.master_path(resource).is_file():
                continue  # painted in its own right wins
            target = out / Sources.entry(resource)
            target.parent.mkdir(parents=True, exist_ok=True)
            image.save(target)
            written += 1
    for cloth_name, prefix in ((banner_cloth.CLOTH, banner_cloth.PREFIX), (banner_cloth.SHIELD, banner_cloth.SHIELD_PREFIX)):
        cloth = out / Sources.entry(cloth_name)
        if not cloth.is_file() or (args.only and not any(t == cloth_name or t.startswith(prefix) or "shield" in t
                                                         for t in args.only)):
            continue
        # The face the game shows is the base pattern over the cloth: give it and the masks the painted cloth.
        for resource, image in banner_cloth.patterns(Image.open(cloth), sources, prefix).items():
            if library.master_path(resource).is_file():
                continue  # a pattern painted in its own right wins
            target = out / Sources.entry(resource)
            target.parent.mkdir(parents=True, exist_ok=True)
            image.save(target)
            written += 1
    composed = 0
    for name, count in FRAME_SETS.items():
        first = f"{name}_00"
        if (args.only and not any(t.startswith(name + "_") for t in args.only)) or not library.master_path(first).is_file():
            continue
        frames = [sources.image(f"{name}_{n:02d}") for n in range(count)]
        found = painting(first, library, sources, recolored)
        width = frames[0].width * args.size // 16
        base = edition(found[0], found[1], width, frames[0]).convert("RGBA")
        for n in range(count):
            target = out / Sources.entry(f"{name}_{n:02d}")
            target.parent.mkdir(parents=True, exist_ok=True)
            guides.frame(base, frames, n, width).save(target)
            composed += 1
    # Contributor variants ship with the mod. Add their exact edition after cleanup.
    gallery = canvas_gallery.sprites(args.size, args.only)
    written += len(gallery) + sum(name.endswith(".png") for name in omni)
    if native or plates or gallery or omni:  # A native-only selection may have no other textures to create the folder.
        out.mkdir(parents=True, exist_ok=True)
    elif args.only and not out.is_dir():
        raise ValueError(f"No texture produced for the selection at {args.size}px")
    description = f"Copper & Canvas {args.name} ({args.size}x)"
    (out / "pack.mcmeta").write_text(json.dumps({"pack": {"pack_format": PACK_FORMAT, "description": description}},
                                                indent=2), encoding="utf-8")
    print(f"{written} textures at {args.size} px in {out}" + (f" ({composed} item frames composed)" if composed else "")
          + (f" ({len(variants)} variants share their family's painting)" if variants else "")
          + (f"; left to the game: {', '.join(skipped)}" if skipped else ""))
    if CUTOUT["report"]:  # the painted cutouts' own record: what changed and what each left to the game
        (out / "cutouts.json").write_text(json.dumps(CUTOUT["report"], indent=1) + "\n", encoding="utf-8")
        flagged = sum(len(r["flags"]) for r in CUTOUT["report"].values())
        print(f"painted cutouts: {len(CUTOUT['report'])} masters cut from their paintings; {flagged} openings or "
              "pieces left to the game's alpha (see cutouts.json)")
    # The interface step builds on the whole interface written above, so a narrow --only build leaves it out.
    finished_ui = interface_pass(out, sources, args.size, library) if not args.only or any(
        ":gui/" in name for name in args.only) else 0
    if finished_ui:
        print(f"interface: {finished_ui} textures locked to the game's layout or made from the pack's own pieces")
        dropped = guides.atlas_drops(gui_atlas_sizes(out, sources))
        print("GUI atlas: every sprite fits" if not dropped else
              f"GUI atlas: the game would leave out {', '.join(dropped)} (see ATLAS_ANCHOR)")
    refilled = unmagenta_pack(out, sources)
    if refilled:
        print(f"{refilled} textures had guide magenta at cut-out edges; refilled from the paint beside them")
    cleared = blacken_clear(out)
    if cleared:
        print(f"{cleared} textures had colour under clear texels; now black")
    if not getattr(args, "no_font", False):
        drawn = font_pass(out, sources, args.size)
        if drawn:
            print(f"font: {drawn} glyphs drawn from {', '.join(canvas_font.FACES)}; the rest left to the game's own")
            # The sheets are derived from the two faces: their licences and notice go with the pack (#584).
            notices = out / "licenses"
            notices.mkdir(exist_ok=True)
            for source in sorted(FONT_LICENCES.iterdir()):
                shutil.copyfile(source, notices / source.name)
            print(f"font notices: {', '.join(sorted(p.name for p in FONT_LICENCES.iterdir()))} in licenses/")
    # The accepted cutouts already passed alpha, guide and digest checks. An additional cleanup
    # can recolor legitimate dark edges. Install only the validated, selected files at the end.
    for resource, (data, expected) in plates.items():
        if resource in native:
            raise ValueError(f"Conflicting native item and repair for {resource}")
        approved_repairs.check_base(out, sources, resource, expected)
        native[resource] = data
    if plates:
        print(f"{len(plates)} native repairs verified at {args.size}px")
    completed = model_sheets.complete(sheets, out, sources, args.size, fresh_stills)
    for name, master in gear_masters.items():
        recipe, label = gear_recipes[name]
        target = out / Sources.entry(name)
        if name not in fresh_stills or target.with_suffix(".png.mcmeta").exists():
            raise ValueError(f"Expected a fresh static {label}")
        completed[name] = recipe.finish(master, target.read_bytes(), args.size)
    if completed.keys() & native.keys():
        raise ValueError("Conflicting native and model sheet repairs")
    native.update(completed)
    for resource, data in native.items():
        target = out / Sources.entry(resource)
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(data)
    # Static consumers and cleanup need the normal one-frame texture. Animate only the
    # intended stills actually produced by this build, at the very end (including --only).
    # Never use leftover files in a reused output folder as animation input.
    for resource in sorted(procedural):
        target = out / Sources.entry(resource)
        with Image.open(target) as still:
            still.load()
        source_meta = (sources.read(resource, ".mcmeta")
                       if Sources.entry(resource, suffix=".png.mcmeta") in sources.index else None)
        write_procedural_strip(target, still, resource, GLOW[resource], source_meta)
    if procedural:
        print(f"procedural motion: {len(procedural)} painted stills animated")
    # Check the actual file after cleanup. A reviewed native replacement has its own exact pins.
    for resource, (path, width) in painted_items.items():
        if resource not in native:
            with Image.open(path) as original, Image.open(out / Sources.entry(resource)) as final:
                guides.check_painted_alpha(original, final, width, resource)
    for resource in items.REVIEWED.keys() - expected_items.keys() - legacy_items:
        if not args.only or resource in args.only or getattr(args, "zip", None):
            path = out / Sources.entry(resource)
            if not path.exists() and not path.with_suffix(".png.mcmeta").exists():
                continue
            raise ValueError(f"Unverified painted item in output folder: {resource}")
    for resource, expected in expected_items.items():
        if (out / Sources.entry(resource)).read_bytes() != expected:
            raise ValueError(f"Packed file differs from transparent cell for {resource}")
    for resource, expected in completed.items():
        path = out / Sources.entry(resource)
        if path.read_bytes() != expected or path.with_suffix(".png.mcmeta").exists():
            raise ValueError(f"Changed static model sheet for {resource}")
    for member, raw in (gallery | omni).items():
        target = out / member
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(raw)
    canvas_omni.check_folder(out, args.size, omni, whole=bool(getattr(args, "zip", None)))
    # A ZIP includes the whole folder, even after a selective rebuild.
    approved_icons.check_output(out, Sources.entry, expected_icons,
                                None if getattr(args, "zip", None) else args.only)
    if getattr(args, "zip", None):
        if (out / canvas_gallery.TEXTURES).is_dir():
            canvas_gallery.check_folder(out, canvas_gallery.sprites(args.size) if args.only else gallery)
        for name, (_, label) in gear_recipes.items():
            target = out / Sources.entry(name)
            sidecar = target.with_suffix(".png.mcmeta")
            if name not in fresh_stills:
                if target.exists() or sidecar.exists():
                    raise ValueError(f"Stale {label} in ZIP folder. Rebuild it or use a fresh folder.")
                continue
            # A fresh PNG can still have a stale sidecar. Keep exact provider metadata.
            actual = sidecar.read_bytes() if sidecar.exists() else None
            if actual != sources.read(name, ".mcmeta"):
                raise ValueError(f"Stale {label} metadata in ZIP folder")
        # The four static consumers cannot carry metadata. A leftover sheet has
        # no proof of edition or style, even when no reviewed repair applies.
        # Fresh ordinary 128px and alternate-style stills keep their own bytes.
        for key in model_sheets.PROVIDERS:
            name = model_sheets.PREFIX + key
            path = out / Sources.entry(name)
            if path.with_suffix(".png.mcmeta").exists():
                raise ValueError(f"Unexpected static model metadata for {name}")
            if path.exists() and name not in fresh_stills:
                raise ValueError(f"Stale static model in ZIP folder: {name}. Rebuild it or use a fresh folder.")
        print(f"zipped {zip_pack(out, args.zip)}")
    return 0


def interface(resource):
    """Whether RESOURCE is drawn by the game's interface (screens, HUD and widget sprites, effect icons), which the
    pack writes at the game's own proportions; the title panorama is a backdrop and is not."""
    path = resource.split(":", 1)[-1]
    return (path.startswith("gui/") and not path.startswith("gui/title/background/")) or path.startswith("mob_effect/")


def tile_middle(image, left, right, keep=6):
    """IMAGE with the columns between LEFT and RIGHT pixels from its ends evened out for repeating: a nine-slice
    sprite's middle, which the game draws from its start to fill any width, repeating it past its end, before the
    right cap. Each row's large-scale light (a sheen, a stain) is evened out to the row's mean, so wherever the middle
    stops or repeats it meets the cap or itself at the same tone; its fine painted texture is kept, and KEEP pixels
    next to each cap stay as painted so the caps join it unbroken."""
    width = image.width - left - right
    if width < 4 * keep:
        return image
    rgba = np.asarray(image.convert("RGBA"), dtype=np.float64).copy()
    middle = rgba[:, left:left + width, :3]
    x = np.arange(width, dtype=np.float64)
    centred = x - x.mean()
    slope = (middle * centred[None, :, None]).sum(axis=1, keepdims=True) / (centred ** 2).sum()
    line = middle.mean(axis=1, keepdims=True) + slope * centred[None, :, None]  # each row's straight trend
    window = max(3, width // 8) | 1  # and its bumps, a moving mean of what the line leaves
    padded = np.pad(middle - line, ((0, 0), (window // 2, window // 2), (0, 0)), mode="edge")
    sums = np.cumsum(np.pad(padded, ((0, 0), (1, 0), (0, 0))), axis=1)
    trend = line + (sums[:, window:] - sums[:, :-window]) / window
    even = middle - trend + middle.mean(axis=1, keepdims=True)
    weight = np.clip((np.minimum(x, width - 1 - x) - keep) / keep, 0, 1)[None, :, None]
    rgba[:, left:left + width, :3] = middle * (1 - weight) + even * weight
    return Image.fromarray(np.clip(np.rint(rgba), 0, 255).astype(np.uint8), "RGBA")


def nine_slice_meta(resource, border, sources):
    """The .mcmeta of a nine-slice sprite: the game's own width and height in GUI pixels (the texture may be any
    multiple), with the pack's own BORDER: the caps and edges drawn once, round the middle the game repeats."""
    width, height = sources.image(resource).size
    return {"gui": {"scaling": {"type": "nine_slice", "width": width, "height": height, "border": border}}}


FONT_INCLUDE = "assets/minecraft/font/include/default.json"


def font_pass(out, sources, size):
    """The pack's font (canvas_font): its three sheets under copper_canvas:font/, and include/default.json listing
    them before the game's own providers, which then draw any character our faces lack. Written after the texture
    passes, which are about painted art. A 16x edition keeps the game's pixel font, which suits it; returns the
    number of glyphs drawn."""
    if size < 32:
        return 0
    game = json.loads(sources.raw(FONT_INCLUDE))["providers"]
    widths = canvas_font.game_widths(game, lambda file: sources.image(file[:-len(".png")]))
    providers, sheets = canvas_font.font_sheets(game, widths=widths)
    folder = Path(out) / "assets" / canvas_font.NAMESPACE / "textures" / "font"
    folder.mkdir(parents=True, exist_ok=True)
    for name, sheet in sheets.items():
        sheet.save(folder / f"{name}.png", optimize=True)
    blacken_clear(folder)  # written after the pack's clean-up, so cleaned here (the Dec 26 audit found colour there)
    target = Path(out) / FONT_INCLUDE
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(json.dumps({"providers": providers + game}, indent=1, ensure_ascii=True) + "\n", encoding="utf-8")
    return sum(1 for p in providers for row in p["chars"] for char in row if char != "\0")


def interface_pass(out, sources, size, library=None):
    """Finish the interface textures a pack wrote, from the game's layout and the pack's own pieces (#504 interface
    pilot, Dec 25). The screens in INTERFACE_SCREENS are built on the game's exact layout from the painted panel's
    board and frame and the painted socket (guides.compose_screen); half hearts, hunger and armour are cut from the
    full ones by the game's own half shapes; the furnaces' flame and arrow are cut from the built screen
    (guides.progress_overlay), so their opaque boxes match the panel; nine-slice widgets get a middle that repeats
    and the pack's own borders, and their highlighted and disabled states are made from the plain one; Create's menu
    panorama is the pack's own; the HUD's and menus' variants and extras are made from the pack's paintings (hud_pass);
    the small sprites of the game and the mods are retinted into the pack's materials (sprites_pass), and Coppermine's
    station kit is drawn in them (station_pass). Returns how many files it wrote."""
    out = Path(out)
    library = library or canvas.Library()
    where = lambda resource: out / Sources.entry(resource)
    written = 0
    panel, socket = library.master_path(INTERFACE_PANEL), library.master_path(INTERFACE_SOCKET)
    if panel.is_file() and socket.is_file():
        painted = Image.open(panel)
        pieces = guides.panel_pieces(painted, texel=painted.width / sources.image(INTERFACE_PANEL).width)
        socket_image = Image.open(socket).convert("RGBA")
        for screen in INTERFACE_SCREENS:
            if not sources.has(screen):
                continue
            where(screen).parent.mkdir(parents=True, exist_ok=True)
            bezel = {"bezel": INTERFACE_SCREEN_BEZEL[screen]} if screen in INTERFACE_SCREEN_BEZEL else {}
            guides.compose_screen(sources.image(screen), pieces, size, socket_image, **bezel).save(where(screen))
            meta = sources.read(screen, ".mcmeta")  # a nine-slice popup keeps its borders, in GUI pixels
            if meta is not None:
                Path(str(where(screen)) + ".mcmeta").write_bytes(meta)
            written += 1
        if library.master_path(NINE_SLICE_BUTTON).is_file():
            written += hud_pass(out, sources, size, library, sprite_materials(library, pieces, socket_image))
    for target, base in INTERFACE_HALVES.items():
        if not sources.has(target) or not where(base).is_file() or (
                where(target).is_file() and library.master_path(target).is_file()):
            continue
        image = Image.open(where(base)).convert("RGBA")
        half = np.asarray(sources.image(target).convert("RGBA").getchannel("A").resize(image.size, Image.NEAREST)) > 0
        rgba = np.asarray(image).copy()
        rgba[~half, 3] = 0
        where(target).parent.mkdir(parents=True, exist_ok=True)
        Image.fromarray(rgba, "RGBA").save(where(target))
        written += 1
    for target, screen in INTERFACE_PROGRESS.items():
        if not where(screen).is_file() or not sources.has(target):
            continue
        made = guides.progress_overlay(Image.open(where(screen)), sources.image(screen), sources.image(target),
                                       OVERLAY_PLACES.get(target))
        if made is not None:
            where(target).parent.mkdir(parents=True, exist_ok=True)
            made.save(where(target))
            written += 1
    scale = size / 16
    for resource, border in NINE_SLICE.items():
        if not where(resource).is_file():
            continue
        left, right = round(border["left"] * scale), round(border["right"] * scale)
        image = tile_middle(Image.open(where(resource)), left, right, keep=max(2, round(1.5 * scale)))
        if library.master_path(resource).is_file():
            master = Image.open(library.master_path(resource))
            across = sources.image(resource).width
            rivets = guides.find_rivets(master, across, border["left"], border["right"]) if resource in RIVETED else ()
            image = guides.assemble_widget(image, left, right, scale, guides.widget_outline(master, across), rivets)
        if resource in canvas_text.TEXT_FACES:
            image = canvas_text.fit_face(image, *canvas_text.TEXT_FACES[resource])
        image.save(where(resource))
        Path(str(where(resource)) + ".mcmeta").write_text(json.dumps(nine_slice_meta(resource, border, sources),
                                                                     indent=2) + "\n", encoding="utf-8")
        written += 1
    for target, base in PANORAMA_TWINS.items():
        if where(base).is_file() and sources.has(target):
            where(target).parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(where(base), where(target))
            written += 1
    anchor = out / Sources.entry(ATLAS_ANCHOR)
    anchor.parent.mkdir(parents=True, exist_ok=True)
    Image.new("RGBA", ATLAS_ANCHOR_SIZE, (0, 0, 0, 0)).save(anchor)
    written += 1
    for target, (base, how) in WIDGET_STATES.items():
        if not where(base).is_file():
            continue
        plain = Image.open(where(base))
        image = guides.lit_widget(plain, scale) if how == "lit" else guides.dim_widget(plain)
        if target in canvas_text.TEXT_FACES:
            image = canvas_text.fit_face(image, *canvas_text.TEXT_FACES[target])
        image.save(where(target))
        meta = Path(str(where(base)) + ".mcmeta")
        if meta.is_file():
            Path(str(where(target)) + ".mcmeta").write_text(meta.read_text(encoding="utf-8"), encoding="utf-8")
        written += 1
    if panel.is_file() and socket.is_file() and library.master_path(NINE_SLICE_BUTTON).is_file():
        written += sprites_pass(out, sources, size, library, pieces, socket_image)
        written += station_pass(out, size, library, pieces, socket_image)
        written += mods_pass(out, sources, size, library, pieces, socket_image)
    written += text_pass(out, sources)
    return written


def text_pass(out, sources, client_jar=CLIENT_JAR):
    """The game's text shader with its container label grey turned to walnut ink in the interface (canvas_text),
    so labels read on the pack's oak as they do on the game's grey. The shader is read from the game's client jar
    (Sources indexes only textures and JSON). Returns the number of files written."""
    if not Path(client_jar).is_file():
        return 0
    shader = Path(out) / "assets" / "minecraft" / "shaders" / "core" / "rendertype_text.vsh"
    shader.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(client_jar) as jar:
        source = jar.read("assets/minecraft/shaders/core/rendertype_text.vsh").decode("utf-8")
    shader.write_text(canvas_text.text_shader(source), encoding="utf-8", newline="\n")
    return 1


STATION_THEME = "assets/coppermine/station_theme.json"


def station_pass(out, size, library, pieces, socket):
    """Coppermine's station kit (its StationUi sprites, coppermine:gui/sprites/station/) and its theme file, in the
    pack's materials (canvas_station). They follow the game's built screens, the copper button and its lit state,
    which must be written first. Returns how many files it wrote."""
    scale = size / 16
    if scale < 2:
        return 0  # a 16x edition keeps the mod's own pixel kit
    out = Path(out)
    edition = lambda resource: Image.open(out / Sources.entry(resource)).convert("RGBA")
    materials = sprite_materials(library, pieces, socket)
    written = 0
    for name, (image, meta) in canvas_station.sprites(edition, pieces, socket, materials, scale).items():
        target = out / Sources.entry(canvas_station.NAMESPACE + name)
        target.parent.mkdir(parents=True, exist_ok=True)
        image.save(target)
        mcmeta = Path(str(target) + ".mcmeta")
        if meta is None:
            mcmeta.unlink(missing_ok=True)
        else:
            mcmeta.write_text(json.dumps(meta, indent=2) + "\n", encoding="utf-8")
        written += 1
    paper = out / Sources.entry(canvas_station.NAMESPACE + "paper")
    made = canvas_station.theme(materials, Image.open(paper) if paper.is_file() else None)
    (out / STATION_THEME).write_text(json.dumps(made, indent=2) + "\n", encoding="utf-8")
    return written + 1


def mod_file(name, mod_cache=MOD_CACHE):
    """The bytes of NAME (an assets/ path) from the first mod jar that has it, or None: for the files Sources doesn't
    index, such as FTB Quests' theme text."""
    for jar in sorted(Path(mod_cache).glob("*.jar")):
        with zipfile.ZipFile(jar) as archive:
            if name in archive.namelist():
                return archive.read(name)
    return None


def mods_pass(out, sources, size, library, pieces, socket):
    """The other mods' interfaces (canvas_mods, Phase 4): JEI's and Lootr's sprites from the pack's built pieces,
    FTB Library's buttons, FTB Quests' theme and background, and Jade's default theme. Written after the station
    kit, whose pieces they reuse; each only where its mod is installed. Returns how many files it wrote."""
    scale = size / 16
    if scale < 2:
        return 0
    out = Path(out)
    where = lambda resource: out / Sources.entry(resource)
    edition = lambda resource: Image.open(where(resource)).convert("RGBA")

    def scaling_of(resource):
        meta = Path(str(where(resource)) + ".mcmeta")
        if not meta.is_file():
            return None
        return json.loads(meta.read_text(encoding="utf-8")).get("gui", {}).get("scaling")

    def station(name):
        resource = canvas_station.NAMESPACE + name
        scaling = scaling_of(resource)
        return edition(resource), (None if scaling is None else {"gui": {"scaling": scaling}})

    def write(resource, image, meta):
        target = where(resource)
        target.parent.mkdir(parents=True, exist_ok=True)
        image.save(target)
        mcmeta = Path(str(target) + ".mcmeta")
        if meta is None:
            mcmeta.unlink(missing_ok=True)
        else:
            mcmeta.write_text(canvas_mods.dumps(meta), encoding="utf-8")

    materials = sprite_materials(library, pieces, socket)
    grain = canvas_station.oak_tile(materials, scale)
    written = 0
    made = canvas_mods.sprites(edition, scaling_of, pieces, socket, grain, scale, station)
    for resource, (image, meta) in made.items():
        if sources.has(resource):
            write(resource, image, meta)
            written += 1
    if all(sources.has(resource) for resource in canvas_mods.FTB_BUTTONS):
        for resource, image in canvas_mods.ftb_buttons(edition, scaling_of, scale).items():
            write(resource, image, None)
            written += 1
    for resource in canvas_mods.CREATE_SHEETS:
        if sources.has(resource):
            write(resource, canvas_mods.build_sheet(sources.image(resource), pieces, size, socket), None)
            written += 1
    for resource, block in canvas_mods.CREATE_TWINS.items():
        if sources.has(resource) and where(block).is_file():
            where(resource).parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(where(block), where(resource))
            written += 1
    theme = mod_file("assets/ftbquests/ftb_quests_theme.txt")
    if theme is not None:
        write(canvas_mods.QUEST_BACKGROUND, canvas_mods.quest_background(socket, scale), None)
        target = out / "assets" / "ftbquests" / "ftb_quests_theme.txt"
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(canvas_mods.ftb_theme(theme.decode("utf-8"), materials), encoding="utf-8", newline="\n")
        written += 2
    if "assets/jade/jade_themes/dark.json" in sources.index:
        target = out / "assets" / "jade" / "jade_themes" / "dark.json"
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(canvas_mods.dumps(canvas_mods.jade_theme(materials)), encoding="utf-8")
        written += 1
    return written


NINE_SLICE_BUTTON = "minecraft:gui/sprites/widget/button"


def hud_pass(out, sources, size, library, materials):
    """The HUD's and the menus' variants and extras, from the pack's own paintings (canvas_hud, Phase 2 of the
    interface plan): the INTERFACE_VARIANTS of the hearts, hunger, air and offhand slot; the boss bars in their seven
    colours with our dividers for their notches, and the horse's jump bar, from our experience bar; the menus'
    walnut veils and copper separators; and each wood's hanging sign editor. A texture with its own painting is left
    to it; a 16x edition keeps the game's pixel sprites. The crosshair and its attack indicator are drawn inverting
    what is behind them, so they stay the game's. Returns how many files it wrote."""
    scale = size / 16
    if scale < 2:
        return 0
    out = Path(out)
    where = lambda resource: out / Sources.entry(resource)
    free = lambda resource: sources.has(resource) and not library.master_path(resource).is_file()
    written = 0

    def save(resource, image):
        nonlocal written
        where(resource).parent.mkdir(parents=True, exist_ok=True)
        image.save(where(resource))
        meta = sources.read(resource, ".mcmeta")
        if meta is not None:
            Path(str(where(resource)) + ".mcmeta").write_bytes(meta)
        written += 1

    for target, (how, base) in INTERFACE_VARIANTS.items():
        if not free(target) or not where(base).is_file():
            continue
        ours = Image.open(where(base)).convert("RGBA")
        if how == "recolour":
            image = canvas_hud.recolour(ours, sources.image(base), sources.image(target))
        elif how == "flash":
            image = canvas_hud.flash(ours, sources.image(base), sources.image(target))
        elif how == "cut":
            image = canvas_hud.cut(ours, sources.image(target), grow=max(1, round(scale / 4)))
        elif how == "offhand":
            image = canvas_hud.offhand(ours, sources.image(target), sources.image(base).width)
        else:
            image = ours
        save(target, image)
    background, progress = where(_H + "experience_bar_background"), where(_H + "experience_bar_progress")
    if background.is_file() and progress.is_file():
        bg, pr = Image.open(background).convert("RGBA"), Image.open(progress).convert("RGBA")
        k = pr.width / sources.image(_H + "experience_bar_progress").width
        pitch, ends, divider = round(10 * k), round(2 * k), max(1, round(1.5 * k))
        plain_pr, plain_bg = canvas_hud.plain_bar(pr, pitch, ends, divider), canvas_hud.plain_bar(bg, pitch, ends, divider)
        track, ribbed = canvas_hud.glass_of(plain_pr), canvas_hud.glass_of(pr)
        for colour in BOSS_COLOURS:
            res = _BOSS + f"{colour}_progress"
            if free(res):
                save(res, canvas_hud.glass_bar(plain_pr, canvas_hud.columns_of(sources.image(res), pr.width)))
            res = _BOSS + f"{colour}_background"
            if free(res):
                save(res, canvas_hud.tint(plain_bg, canvas_hud.columns_of(sources.image(res), bg.width).mean(0), 0.35, track))
        centre = round(10.5 * k)  # our first divider, on the game's first notch
        dividers = {"progress": canvas_hud.divider(pr, centre, divider, (0, pr.height)),
                    "background": canvas_hud.divider(bg, centre, divider, (0, bg.height))}
        for count in BOSS_NOTCHES:
            for part, piece in dividers.items():
                res = _BOSS + f"notched_{count}_{part}"
                if free(res):
                    save(res, canvas_hud.notches(sources.image(res), piece, k, (0, pr.height)))
        jump = _H + "jump_bar_"
        if free(jump + "background"):
            save(jump + "background", bg)
        if free(jump + "cooldown"):
            save(jump + "cooldown", canvas_hud.tint(
                bg, canvas_hud.columns_of(sources.image(jump + "cooldown"), bg.width).mean(0), 0.5, ribbed))
        if free(jump + "progress"):
            save(jump + "progress", canvas_hud.glass_bar(pr, canvas_hud.columns_of(sources.image(jump + "progress"), pr.width)))
    tile = round(32 * scale)  # the game spreads a menu's 16-pixel background over 32 GUI pixels
    for res, darken in MENU_VEILS.items():
        if free(res):
            save(res, canvas_hud.veil(materials.swatches["walnut"], sources.image(res), tile, darken))
    for res in MENU_SEPARATORS:
        if free(res):
            save(res, canvas_hud.separator(materials.swatches["copper"], sources.image(res), scale, tile))
    signs = {wood: f"minecraft:gui/hanging_signs/{wood}" for wood in HANGING_SIGN_WOODS}
    games = [np.asarray(sources.image(res).convert("RGBA")) for res in signs.values() if sources.has(res)]
    if len(games) > 1 and len({g.shape for g in games}) == 1:  # the chains: where every wood's sign agrees
        chains = np.all([(g == games[0]).all(-1) for g in games], axis=0) & (games[0][..., 3] > 0)
        for wood, res in signs.items():
            block = HANGING_SIGN_WOODS[wood]
            if free(res) and where(block).is_file():
                save(res, canvas_hud.hanging_sign(sources.image(res), Image.open(where(block)), scale, chains))
    return written


def sprite_materials(library, pieces, socket):
    """The painted materials the retinted sprites are drawn in (canvas_sprites.Materials), each at 4 pixels to a GUI
    pixel, the scale they are painted at in a 64x edition: copper from the button's middle, oak from the panel's
    board, walnut from the socket's floor."""
    button = Image.open(library.master_path(NINE_SLICE_BUTTON)).convert("RGB")
    k = 4 * 20 / button.height
    copper = button.crop((int(button.width * .2), int(button.height * .3), int(button.width * .8), int(button.height * .7)))
    copper = copper.resize((max(8, round(copper.width * k)), max(8, round(copper.height * k))), Image.LANCZOS)
    board = pieces["board"]
    board = board.resize((max(8, round(board.width * 4 / pieces["texel"])), max(8, round(board.height * 4 / pieces["texel"]))),
                         Image.LANCZOS)
    return canvas_sprites.Materials(copper, board, guides.walnut_floor(socket, 128, 128, 4))


def sprites_pass(out, sources, size, library, pieces, socket):
    """The small interface sprites of INTERFACE_SPRITES, in the pack's materials (canvas_sprites); each keeps the
    game's .mcmeta (its nine-slice borders are in GUI pixels, whatever the texture's size). A sprite with a painted
    master of its own is left to it. Animated sprites stay with the provider. Returns how many were written."""
    out = Path(out)
    where = lambda resource: out / Sources.entry(resource)
    # Sources.image reads only the opening frame. Pairing that frame with the complete
    # timeline can even produce a divisible but incorrect strip (Realms expires_soon).
    inherited = {r for r in INTERFACE_SPRITES if animated(r, sources)}
    for resource in sorted(inherited):
        path = where(resource)
        if path.exists() or path.with_suffix(".png.mcmeta").exists():
            raise ValueError(f"Unexpected override for animated GUI sprite {resource}. Use a fresh output folder.")
    scale = size / 16
    if scale < 2:
        return 0  # a 16x edition keeps the game's pixel sprites, which suit it
    materials = sprite_materials(library, pieces, socket)
    made = dict.fromkeys(inherited)  # Also skip derived states that need an animated base.

    def make(resource):
        if resource in made:
            return made[resource]
        role = INTERFACE_SPRITES[resource]
        game = sources.image(resource)
        if isinstance(role, tuple) and role[0] in ("lit", "dim"):
            plain = make(role[1])
            image = None if plain is None else (guides.lit_widget(plain, scale) if role[0] == "lit"
                                                else guides.dim_widget(plain))
        elif isinstance(role, tuple) and role[0] == "warn":
            plain = make(role[1])
            image = None if plain is None else canvas_sprites.warn(plain)
        elif isinstance(role, tuple) and role[0] == "block":  # a picture of a block: the pack's painting of it
            block = where(role[1])
            image = None
            if block.is_file():
                image = Image.open(block).convert("RGBA").resize(
                    (round(game.width * scale), round(game.height * scale)), Image.LANCZOS)
        elif isinstance(role, tuple):  # a bar cut from the HUD's
            hud = where(role[1])
            image = None
            if hud.is_file():
                image = canvas_sprites.bar_from(Image.open(hud), game.width)
                image = canvas_sprites.lighter(image) if len(role) > 2 else image
        elif role == "hint":
            image = canvas_sprites.slot_hint(game, socket, scale, materials)
        elif role == "slots":
            image = canvas_sprites.slot_sheet(game, socket, scale)
        else:
            image = canvas_sprites.retint(game, role, materials, scale)
            if resource in SOCKETED:
                image = guides.lock_screen(image, game, socket)
        made[resource] = image
        return image

    written = 0
    for resource in INTERFACE_SPRITES:
        if not sources.has(resource) or library.master_path(resource).is_file():
            continue
        image = make(resource)
        if image is None:
            continue
        where(resource).parent.mkdir(parents=True, exist_ok=True)
        image.save(where(resource))
        meta = sources.read(resource, ".mcmeta")
        if meta is not None:
            Path(str(where(resource)) + ".mcmeta").write_bytes(meta)
        written += 1
    return written


def gui_atlas_sizes(out, sources):
    """Every sprite the game's GUI atlas stitches with this pack on, as {name: (width, height)}: the game's and the
    mods' sprites under textures/gui/sprites in any namespace, and Curios's under textures/gui/curios (its own source
    for the same atlas), with the pack's files in place of the ones they replace."""
    sizes = {}
    def name_of(entry):
        namespace, rest = entry[len("assets/"):].split("/", 1)
        for folder in ("textures/gui/sprites/", "textures/gui/curios/"):
            if rest.startswith(folder) and rest.endswith(".png"):
                return f"{namespace}:{rest[len(folder):-4]}"
        return None
    for entry in sources.index:
        name = name_of(entry)
        if name and name not in sizes:
            try:
                sizes[name] = Image.open(io.BytesIO(sources.raw(entry))).size
            except Exception:  # a file the game would fail on too; it is not stitched
                continue
    for path in Path(out).glob("assets/*/textures/gui/*/**/*.png"):
        name = name_of(path.relative_to(out).as_posix())
        if name:
            sizes[name] = Image.open(path).size
    return sizes


def unmagenta_pack(folder, sources):
    """guides.unmagenta over every texture of a built pack that the game also draws, whichever way it was made (a
    painting, a recolour, a derived or state texture, a twin, a frame strip); returns how many files changed."""
    changed = 0
    for path in sorted((Path(folder) / "assets").rglob("*.png")):
        namespace, _, rest = path.relative_to(Path(folder) / "assets").as_posix().partition("/textures/")
        resource = f"{namespace}:{rest[:-4]}"
        if resource in MAGENTA_KEEP or resource in GREY_OVERLAYS or not sources.has(resource):
            continue
        with Image.open(path) as image:
            image.load()
        fixed = guides.unmagenta(image, sources.image(resource))
        if fixed is not image:
            fixed.save(path)
            changed += 1
    return changed


def blacken_clear(folder):
    """Black under every fully clear texel of the pack's textures; returns how many files changed. The game draws
    eyes layers (the dragon's, the enderman's, the phantom's) additively without their alpha, so a clear texel's
    colour still lights the model: the guide's magenta left under them lit the whole Ender Dragon magenta in Test 6
    (#504). Vanilla keeps black there, and the game's mipmaps take colour only from texels that are not clear."""
    changed = 0
    for path in sorted(Path(folder).rglob("*.png")):
        with Image.open(path) as image:
            if image.mode not in ("RGBA", "LA", "PA") and "transparency" not in image.info:
                continue
            rgba = np.asarray(image.convert("RGBA")).copy()
        hidden = (rgba[..., 3] == 0) & rgba[..., :3].any(axis=-1)
        if hidden.any():
            rgba[hidden, :3] = 0
            Image.fromarray(rgba, "RGBA").save(path)
            changed += 1
    return changed


def magenta(args):
    """Report the guide magenta left in a built pack that the game's own art does not explain (guides.stray_magenta),
    texture by texture, most first. Returns 1 when any is left, so a build script can stop on it."""
    sources, root = Sources(), Path(args.pack)
    found = []
    for path in sorted((root / "assets").rglob("*.png")):
        namespace, _, rest = path.relative_to(root / "assets").as_posix().partition("/textures/")
        resource = f"{namespace}:{rest[:-4]}"
        if not sources.has(resource):
            continue
        with Image.open(path) as image:
            edge, inside = guides.stray_magenta(image, sources.image(resource))
        if edge.any() or inside.sum() >= 4:
            found.append((int(edge.sum()) + int(inside.sum()), int(edge.sum()), int(inside.sum()), resource))
    found.sort(reverse=True)
    print("  edge  inside  texture")
    for _, edge, inside, resource in found[:args.top]:
        print(f"{edge:6d}  {inside:6d}  {resource}")
    print(f"{len(found)} textures with stray magenta: {sum(f[1] for f in found)} texels at cut-out edges, "
          f"{sum(f[2] for f in found)} inside faces")
    return 1 if found else 0


# The audit's names for the mods whose interfaces the pack restyles (#504 audit, Dec 26), and each mod's interface
# folder, whose originals the audit lists when the pack leaves them to the mod.
AUDIT_MODS = {"curios": "Curios", "invtweaks": "Inventory Tweaks", "jei": "JEI", "jade": "Jade", "lootr": "Lootr",
              "ftblibrary": "FTB Library", "ftbquests": "FTB Quests", "create": "Create", "coppermine": "Coppermine stations"}
AUDIT_KITS = {"Coppermine station kit": "assets/coppermine/textures/gui/sprites/station/",
              "Curios": "assets/curios/textures/gui/", "Inventory Tweaks": "assets/invtweaks/textures/gui/",
              "JEI": "assets/jei/textures/gui/", "Jade": "assets/jade/textures/gui/", "Lootr": "assets/lootr/textures/gui/",
              "FTB Library": "assets/ftblibrary/textures/gui/", "FTB Quests": "assets/ftbquests/textures/gui/",
              "Create": "assets/create/textures/gui/"}
FONT_SHEETS = f"assets/{canvas_font.NAMESPACE}/textures/font/"
FTB_THEME = "assets/ftbquests/ftb_quests_theme.txt"
JADE_THEME = "assets/jade/jade_themes/dark.json"
# The fonts' licence texts and the notice on what the sheets took from each (art-and-assets/copper-canvas/licences).
FONT_LICENCES = Path(__file__).resolve().parents[1] / "art-and-assets" / "copper-canvas" / "licences"


def audit_targets(sources):
    """Every file the pack means to put in another mod's interface: {resource or assets/ path: mod name}."""
    targets = {}
    namespace = lambda resource: resource.split(":", 1)[0] if ":" in resource else resource.split("/")[1]
    for resource in INTERFACE_SPRITES:
        if namespace(resource) != "minecraft":
            targets[resource] = AUDIT_MODS.get(namespace(resource), namespace(resource))
    for table in (canvas_mods.JEI, canvas_mods.LOOTR, canvas_mods.FTB_BUTTONS):
        for resource in table:
            targets[resource] = AUDIT_MODS.get(namespace(resource), namespace(resource))
    targets[canvas_mods.QUEST_BACKGROUND] = "FTB Quests"
    targets[FTB_THEME] = "FTB Quests"
    targets[JADE_THEME] = "Jade"
    for resource in list(canvas_mods.CREATE_SHEETS) + list(PANORAMA_TWINS) + list(canvas_mods.CREATE_TWINS):
        targets[resource] = "Create"
    targets[STATION_THEME] = "Coppermine stations"
    return targets


def audit_16x_interface(root, archive, coverage):
    """Only the 16x edition keeps the original station, mod and sprite kits. Verify that edition before
    separating those planned omissions from missing targets. Return a diagnostic on inconsistent evidence."""
    try:
        pack = json.loads((root / "pack.mcmeta").read_text(encoding="utf-8"))["pack"]
        description = pack["description"]
    except (OSError, ValueError, KeyError, TypeError):
        return  # No edition claim. The ordinary indexed-target checks still apply.
    if not (isinstance(description, str) and description.startswith("Copper & Canvas ")
            and description.endswith(" (16x)")):
        return
    if type(pack.get("pack_format")) is not int or pack["pack_format"] != PACK_FORMAT:
        return "Unexpected 16x pack format."
    # Static, single-tile blocks from all three namespaces scale with the edition, unlike GUI sheets.
    for resource in ("minecraft:block/stone", "minecraft:block/dirt", "create:block/andesite_casing",
                     "coppermine:block/conduit_hallmark"):
        path = root / Sources.entry(resource)
        if not path.is_file() or path.with_suffix(".png.mcmeta").exists():
            return f"Expected a static 16x block for {resource}."
        with Image.open(path) as image:
            if image.format != "PNG" or image.size != (16, 16) or image.is_animated:
                return f"Invalid 16x block for {resource}."
    if archive:
        files = {p.relative_to(root).as_posix(): p for p in root.rglob("*") if p.is_file()}
        with zipfile.ZipFile(archive) as z:
            if (sorted(z.namelist()) != sorted(files)
                    or any(z.read(name) != p.read_bytes() for name, p in files.items())):
                return "The 16x ZIP and audited folder differ."

    # Match the exact passes skipped below 32x. interface_pass still writes PANORAMA_TWINS at every size.
    planned = {STATION_THEME, FTB_THEME, JADE_THEME, canvas_mods.QUEST_BACKGROUND, *canvas_mods.JEI,
               *canvas_mods.LOOTR, *canvas_mods.FTB_BUTTONS, *canvas_mods.CREATE_SHEETS, *canvas_mods.CREATE_TWINS}
    planned.update(t for t in INTERFACE_SPRITES if not t.startswith("minecraft:"))
    planned.difference_update(PANORAMA_TWINS)
    missing = {m["target"] for row in coverage.values() for m in row["missing"]}
    if not planned <= missing:
        return "The 16x pack contains targets from a skipped interface pass."
    for row in coverage.values():
        row["fallbacks_16x"] = [m for m in row["missing"] if m["target"] in planned]
        row["missing"] = [m for m in row["missing"] if m["target"] not in planned]
    print(f"16x planned interface fallbacks: {len(planned)} targets left to the station, mod and sprite kits.")
    if missing - planned:
        return "The 16x pack is missing required interface targets."


def audit(args):
    """The pack's coverage audit (art/pack_audit.py): the PNGs the clean-up and the magenta scan skipped, by reason,
    each checked directly; every mod interface target against the ZIP; the mods' interface originals the pack leaves
    to them; painted masters with nothing to replace. Prints Markdown; --json writes the full report. Returns 1 when
    a skipped file has hidden colour or magenta, an indexed target is missing, or the 16x interface is inconsistent."""
    sources, library, root = Sources(), canvas.Library(), Path(args.pack)
    entries = pack_audit.zip_entries(args.zip) if args.zip else [
        p.relative_to(root).as_posix() for p in root.rglob("*") if p.is_file()]
    report = {"pack": str(root), "zip": args.zip}
    report["skips"] = pack_audit.skip_reasons(root, sources.has, MAGENTA_KEEP, GREY_OVERLAYS, late=(FONT_SHEETS,))
    report["targets"] = pack_audit.target_coverage(audit_targets(sources), entries, sources.has)
    error = audit_16x_interface(root, args.zip, report["targets"])
    if error:
        print(error)
    report["kits"] = {name: pack_audit.originals_not_replaced(prefix, sources.index, entries)
                      for name, prefix in AUDIT_KITS.items()}
    painted = [(record["resource"], record.get("kind")) for record, _ in masters(library)]
    for name in ("recolored.json", "derived.json"):
        listed = library.root / name
        if listed.is_file():
            painted += [(target, name[:-len("d.json")]) for target in json.loads(listed.read_text(encoding="utf-8"))]
    report["masters"] = pack_audit.unmatched_masters(painted, sources.has, lambda r: animated(r, sources))
    print(pack_audit.markdown(report))
    if args.json:
        Path(args.json).write_text(json.dumps(report, indent=1) + "\n", encoding="utf-8")
    dirty = any(c["hidden"] or c["magenta"] for c in report["skips"]["checked"].values())
    lost = any(m["indexed"] for row in report["targets"].values() for m in row["missing"])
    return 1 if dirty or lost or error else 0


def text_report(args):
    """Report how the game's labels read on a built pack (canvas_text): each container label's contrast over the
    darkest tenth of the panel under it, with the game's grey and with the pack's ink, and each button face's middle
    with its label. With --frames (McBotty evidence folders), also each label as the game drew it: which ink it
    showed and its contrast. Returns 1 when a label in the pack's ink, or a button, falls short."""
    root = Path(args.pack) / "assets"
    with zipfile.ZipFile(CLIENT_JAR) as jar:
        game_width = canvas_text.vanilla_width(Image.open(io.BytesIO(jar.read("assets/minecraft/textures/font/ascii.png"))))
    include = root / "minecraft" / "font" / "include" / "default.json"
    width_of = game_width
    if include.is_file():
        providers = json.loads(include.read_text(encoding="utf-8"))["providers"]
        width_of = canvas_text.pack_width(providers, lambda file: Image.open(
            root / file.split(":")[0] / "textures" / file.split(":")[1]), lambda c: game_width(c))
    shader = root / "minecraft" / "shaders" / "core" / "rendertype_text.vsh"
    ink = canvas_text.INK if shader.is_file() else canvas_text.LABEL
    print(f"label ink: #{ink:06x} ({'the pack' + chr(39) + 's text shader' if shader.is_file() else 'the game' + chr(39) + 's grey'})")
    gui = root / "minecraft" / "textures" / "gui" / "container"
    textures = {name: Image.open(gui / f"{name}.png") for name in canvas_text.SCREENS if (gui / f"{name}.png").is_file()}
    short = 0
    print("  game's grey  pack's ink  screen / label   (darkest tenth of the panel under the label)")
    for name, text, _, ratios in canvas_text.audit(textures, width_of, (canvas_text.LABEL, canvas_text.INK)):
        grey, walnut = ratios[canvas_text.LABEL][1], ratios[canvas_text.INK][1]
        mine = ratios[ink][1]
        flag = "" if mine >= canvas_text.TARGET - 0.05 else "  SHORT"
        short += bool(flag)
        print(f"  {grey:10.2f}  {walnut:10.2f}  {name} / {text}{flag}")
    widgets = root / "minecraft" / "textures" / "gui" / "sprites" / "widget"
    for resource, (colour, target) in canvas_text.TEXT_FACES.items():
        path = widgets / (resource.rsplit("/", 1)[1] + ".png")
        if not path.is_file():
            continue
        face = canvas_text.face_pixels(np.asarray(Image.open(path).convert("RGBA"), dtype=np.float64))
        ratio = float(canvas_text.contrast(np.median(canvas_text.luminance(face)),
                                           canvas_text.luminance(canvas_text.rgb(colour))))
        flag = "" if ratio >= target - 0.05 else "  SHORT"
        short += bool(flag)
        print(f"  button {path.stem}: #{colour:06x} label {ratio:.2f} (target {target}){flag}")
    for folder in args.frames or ():
        for meta_path in sorted(Path(folder).glob("*.json")):
            png = meta_path.with_suffix(".png")
            meta = json.loads(meta_path.read_text(encoding="utf-8"))
            if not png.is_file() or not isinstance(meta, dict) or "window" not in meta:
                continue
            seen = canvas_text.frame_labels(Image.open(png), meta, width_of)
            if seen is None:
                continue
            for text, found in seen["labels"].items():
                ratio = found["contrast_darkest_tenth"]
                print(f"  frame {png.name}: {text} in #{found['ink']} "
                      f"{'-' if ratio is None else f'{ratio:.2f}'}  {found['counts']}")
    return 1 if short else 0


def zip_pack(folder, target):
    """The pack folder as a resource-pack ZIP (pack.mcmeta at its root), written beside TARGET and moved into place
    only when complete, so a game watching the folder never reads half a file."""
    folder, target = Path(folder), Path(target)
    if target.parent.resolve().is_relative_to(folder.resolve()) or target.resolve().is_relative_to(folder.resolve()):
        raise ValueError("the ZIP and its temporary file must be outside the pack folder")
    target.parent.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(dir=target.parent) as scratch:
        partial = Path(scratch) / "pack.partial"
        with zipfile.ZipFile(partial, "x", zipfile.ZIP_DEFLATED) as archive:
            for path in sorted(folder.rglob("*")):
                if path.is_file():
                    archive.write(path, path.relative_to(folder).as_posix())
        partial.replace(target)
    return target


def review(args):
    """Contact sheets of masters at 64x: the original sprite, the painting and a 2x2 repeat, labelled. --plan picks a
    paint plan's targets; --per-page splits the sheet into numbered pages (OUT-001.png ...)."""
    library, sources = canvas.Library(), Sources()
    only = set(args.only or [])
    planned = set()
    expected_style = None
    if args.plan:
        plan = json.loads(Path(args.plan).read_text(encoding="utf-8"))
        planned = set(unit_resources(selected(plan, None)))
        expected_style = plan.get("style")
        only.update(planned)
        if not only:  # masters treats an empty filter as the whole library
            print("no masters")
            return 1
    cells = []
    for record, path in masters(library, only or None):
        resource = record["resource"]
        if (resource in planned and expected_style and record.get("style")
                and record["style"] != expected_style):
            raise ValueError(f"{resource}: master style {record['style']} differs from plan style {expected_style}")
        try:
            source = sources.image(record["resource"])
        except KeyError:
            source = None
        if record["kind"] == approved_icons.KIND:
            resource = record["resource"]
            with Image.open(path) as plate:
                data = approved_icons.read(resource, plate, sources.read(resource), 64)
            small = Image.open(io.BytesIO(data)).convert("RGBA")
        elif record["kind"] == approved_items.KIND:
            data = approved_items.read(record["resource"], path.read_bytes(), record, 64)
            small = Image.open(io.BytesIO(data)).convert("RGBA")
        else:
            small = edition(Image.open(path), record, 64, source).convert("RGBA")
        cell = Image.new("RGB", (64 * 4 + 16, 128 + 18), (24, 24, 26))
        backdrop = lambda img: Image.alpha_composite(Image.new("RGBA", img.size, (60, 60, 64, 255)), img)
        if source is not None:
            cell.paste(backdrop(source.convert("RGBA").resize((64, 64 * source.height // source.width),
                                                              Image.NEAREST)).convert("RGB"), (0, 32))
        cell.paste(backdrop(small).convert("RGB"), (72, 32))
        cell.paste(backdrop(tiling.tile(small, 2)).convert("RGB"), (144, 0))
        ImageDraw.Draw(cell).text((2, 130), record["resource"].split(":", 1)[-1][-44:], fill=(230, 230, 230))
        cells.append(cell)
    if not cells:
        print("no masters")
        return 1
    columns, per_page = 5, args.per_page or len(cells)
    w, h = cells[0].size
    out = Path(args.out)
    out.parent.mkdir(parents=True, exist_ok=True)
    pages = [cells[i:i + per_page] for i in range(0, len(cells), per_page)]
    for number, page in enumerate(pages, 1):
        sheet = Image.new("RGB", (columns * (w + 6), ((len(page) + columns - 1) // columns) * (h + 6)), (16, 16, 18))
        for index, cell in enumerate(page):
            sheet.paste(cell, ((index % columns) * (w + 6), (index // columns) * (h + 6)))
        sheet.save(out if len(pages) == 1 else out.with_name(f"{out.stem}-{number:03d}{out.suffix}"))
    print(f"{len(cells)} masters on {len(pages)} page(s) at {out}")
    return 0


def textures(args):
    sources = Sources()
    found = {}
    for block in args.blocks:
        for texture in sorted(sources.textures_of(block)):
            found.setdefault(texture, []).append(block)
    for texture, blocks in sorted(found.items()):
        image = sources.image(texture)
        meta = sources.read(texture, ".mcmeta")
        alpha = image.getchannel("A").getextrema()[0] < 255
        print(f"{texture}  {image.width}x{image.height}{' animated' if meta else ''}{' alpha' if alpha else ''}"
              f"{' grey' if grey(image) else ''}  <- {', '.join(blocks)}")
    return 0


# #504's source log: for each source of game or mod art a texture was made from, its version and the terms its
# files state, read from what ships (Dec 26). Keys are the names the layout notes give a source.
LOG_SOURCES = {
    "minecraft": ("Minecraft", "1.21.1 client", "Mojang Studios' art: the Minecraft EULA and Usage Guidelines"),
    "create": ("Create", "6.0.10", "All Rights Reserved: Create's assets (LICENSE.md in create-1.21.1-6.0.10.jar)"),
    "lootr": ("Lootr", "1.11.38.127", "its mods.toml names https://github.com/noobanidus/Lootr/blob/1.16/LICENSE "
                                      "(not read here)"),
    "coppermine": ("Coppermine", "this repository", "the project's own art"),
}
# How a layout note says the source was used, in its words, and whether that use carries the source's pixels.
LOG_USES = [
    ("native-1", "original Coppermine item artwork and assembled layers, four native sizes", False),
    ("traced: enlarged", "the source texture, enlarged, guided the painting (layout and palette)", True),
    ("frame ", "the source's animation frames, enlarged, guided the painting of each frame (layout and palette)", True),
    ("traced: texel map", "the source's texels were mapped onto a painting", True),
    ("face-work sheet", "the source's faces were laid out as the painting's guide", True),
    ("traced:", "a painting was moved where the source's own variant differs", True),
    ("shape only", "only the source's outline (its alpha) shaped the painting", False),
    ("own guide", "the pack's own guide", False),
]
# Families the pack builds in code from game or mod art, not from a master (#504's "one shared entry can cover a
# family"): what each takes from its source.
LOG_BUILT = [
    ("minecraft", "interface screens and HUD", "built on the game's exact layouts; its marks inlaid in the pack's "
     "colours", "minecraft:gui/*"),
    ("minecraft", "interface sprites", "the game's small sprites retinted into the pack's materials",
     "minecraft:gui/sprites/*"),
    ("create", "Create's interface sheets", "built on Create's exact layouts; its marks inlaid, and its loose "
     "sprites smaller than 24 GUI pixels kept as Create drew them, enlarged", "create:gui/*"),
    ("minecraft", "relief entities (armour, chests and others)", "the game's texel lighting kept, times the "
     "painted material's tone and grain", "minecraft:entity/*, minecraft:models/armor/*"),
    ("coppermine", "Coppermine's creatures and clockwork armour", "the mod's material cells kept, colour for colour, "
     "with the relief of the pack's nine painted swatches (copper_canvas:material/*)",
     "coppermine:entity/*, coppermine:models/armor/clockwork_*"),
    ("minecraft", "grained armour (leather, turtle, elytra, trident; Create's cardboard and diving)", "the game's "
     "colours kept texel for texel, with a painted material's fine grain", "minecraft:models/armor/leather_*, "
     "minecraft:models/armor/turtle_*, minecraft:entity/elytra, minecraft:entity/trident, create:models/armor/*"),
]


def log_source(layout, resource):
    """The LOG_SOURCES key a layout note names (the JAR it was traced from, or the namespace whose outline or faces
    it took), or "" for none."""
    for key in ("minecraft_", "create-", "lootr-"):
        if key in layout:
            return key.rstrip("_-")
    if layout.endswith("coppermine") or "from coppermine" in layout:
        return "coppermine"
    named = layout.split(" of ", 1)[1].split(":", 1)[0] if " of " in layout else resource.split(":", 1)[0]
    return named if named in LOG_SOURCES and layout != "none" else ""


def log_row(row):
    """ROW (texture, layout, ...) with the source's name, version and terms, its use, and whether to replace it
    before any commercial use: yes where the source's pixels are carried, review where only its outline is."""
    layout = row["layout"]
    source = log_source(layout, row["texture"])
    use, carries = next(((u, c) for prefix, u, c in LOG_USES if layout.startswith(prefix)), ("none", False))
    name, version, terms = LOG_SOURCES.get(source, ("", "", ""))
    own = source in ("", "coppermine")
    row.update({"source": name, "version": version, "terms": terms, "use": use,
                "replace_before_commercial_use": "no" if own else "yes" if carries else "review",
                "third_party_layout": "no" if own else "yes" if carries else "shape"})
    return row


def compare_packs(before, after):
    """The files of two built pack folders, by bytes: (changed, added, removed), each a sorted list of paths
    relative to the folder, written with forward slashes."""
    import hashlib

    def files(root):
        root = Path(root)
        return {p.relative_to(root).as_posix(): hashlib.sha256(p.read_bytes()).hexdigest()
                for p in root.rglob("*") if p.is_file()}

    a, b = files(before), files(after)
    changed = sorted(k for k in a.keys() & b.keys() if a[k] != b[k])
    return changed, sorted(b.keys() - a.keys()), sorted(a.keys() - b.keys())


def compare(args):
    """The one-block workflow's last check: every file of AFTER byte for byte against BEFORE (two pack folders
    built with the same name and size). Lists what changed, was added or was removed; exits 1 if anything outside
    --expect changed."""
    changed, added, removed = compare_packs(args.before, args.after)
    expected = set(args.expect or [])
    total = sum(1 for p in Path(args.after).rglob("*") if p.is_file())
    for label, paths in (("changed", changed), ("added", added), ("removed", removed)):
        for path in paths:
            print(f"{label:<8} {path}{'' if path in expected else '  (unexpected)'}")
    others = [p for p in changed + added + removed if p not in expected]
    print(f"{total} files; {len(changed)} changed, {len(added)} added, {len(removed)} removed; "
          + ("everything else byte-identical" if not others else f"{len(others)} unexpected"))
    return 1 if others else 0


def source_log(args):
    """#504's source log. OUT (CSV) has one row per texture in the library: how its layout was found, its anchors
    and its job, and, from LOG_SOURCES and LOG_USES, the source's name, version and terms, how it was used and
    whether it should be replaced before any commercial use. Beside it, OUT's stem + "-families.csv" groups those
    rows into families (source, use and plan) with LOG_BUILT's code-built families: the lightweight log #504 keeps
    with the asset manifest."""
    import csv
    from collections import defaultdict
    library, sources = canvas.Library(), Sources()

    rows = []
    for record, path in masters(library):
        rows.append({"texture": record["resource"], "kind": record["kind"], "layout": record.get("layout", ""),
                     "anchors": " ".join(record.get("anchors", [])), "job": record.get("job", ""),
                     "plan": record.get("plan", ""), "sha256": record.get("sha256", "")})
    rows += frame_sheet_rows(library)
    derived = library.root / "derived.json"
    for target, base in (json.loads(derived.read_text(encoding="utf-8")).items() if derived.is_file() else []):
        if library.master_path(base).is_file():
            rows.append({"texture": target, "kind": "derive", "layout": f"traced: texel map of {target} from "
                         f"{sources.origin(target)}", "anchors": base, "job": "", "plan": "", "sha256": ""})
    states = library.root / "states.json"
    for target, base in (json.loads(states.read_text(encoding="utf-8")).items() if states.is_file() else []):
        if library.master_path(base).is_file() and not library.master_path(target).is_file():
            rows.append({"texture": target, "kind": "state", "layout": f"traced: {base}'s painting moved where the "
                         f"game's {target} differs ({sources.origin(target)})", "anchors": base, "job": "",
                         "plan": "", "sha256": ""})
    rows = sorted((log_row(r) for r in rows), key=lambda r: r["texture"])
    fields = ["texture", "kind", "source", "version", "terms", "use", "replace_before_commercial_use", "layout",
              "third_party_layout", "anchors", "job", "plan", "sha256"]
    with open(args.out, "w", newline="", encoding="utf-8") as out:
        writer = csv.DictWriter(out, fieldnames=fields)
        writer.writeheader()
        writer.writerows(rows)
    families = defaultdict(list)
    for r in rows:
        families[(r["source"], r["version"], r["terms"], r["use"], r["replace_before_commercial_use"],
                  r["plan"] or r["kind"])].append(r["texture"])
    out_families = Path(args.out).with_name(Path(args.out).stem + "-families.csv")
    with open(out_families, "w", newline="", encoding="utf-8") as out:
        writer = csv.writer(out)
        writer.writerow(["family", "source", "version", "terms", "use", "outputs", "count",
                         "replace_before_commercial_use"])
        for (name, version, terms, use, replace, plan), textures in sorted(families.items()):
            writer.writerow([plan, name or "none", version, terms, use, f"{textures[0]} ... {textures[-1]}",
                             len(textures), replace])
        for source, family, use, outputs in LOG_BUILT:
            name, version, terms = LOG_SOURCES[source]
            writer.writerow([family + " (built in code)", name, version, terms, use, outputs, "", "yes"])
    flagged = sum(r["replace_before_commercial_use"] == "yes" for r in rows)
    print(f"{len(rows)} textures, {flagged} carrying game or mod art to replace before any commercial use -> "
          f"{args.out}; {len(families) + len(LOG_BUILT)} families -> {out_families}")
    return 0


def frame_sheet_rows(library):
    """One source-log row for each frame sheet in LIBRARY (masters TEXTURE@NN, which masters() leaves to pack): the
    texture's name, its first frame's record and how many frames were painted."""
    sheets = {}
    for record_path in sorted((library.root / "masters").glob("*/**/*@*.json")):
        record = json.loads(record_path.read_text(encoding="utf-8"))
        if "@" in record["resource"]:
            sheets.setdefault(record["resource"].split("@", 1)[0], []).append(record)
    return [{"texture": texture, "kind": frames[0]["kind"],
             "layout": f"{frames[0].get('layout', '')}; {len(frames)} frames painted",
             "anchors": " ".join(frames[0].get("anchors", [])), "job": frames[0].get("job", ""),
             "plan": frames[0].get("plan", ""), "sha256": ""} for texture, frames in sorted(sheets.items())]


def ledger(_args):
    spent, count = canvas.Library().spent()
    print(f"{count} paid requests, about ${spent:.2f} (estimate from receipts)")
    return 0


def main(argv=None):
    parser = argparse.ArgumentParser(prog="copper_canvas")
    sub = parser.add_subparsers(dest="cmd", required=True)
    p = sub.add_parser("paint")
    p.add_argument("plan")
    p.add_argument("--only", nargs="+")
    p.add_argument("--max-requests", type=int, default=1, help="maximum image requests (default 1, 0 previews only)")
    p.add_argument("--budget", type=float, default=5.0, help="stop before the library's estimated total passes this")
    p.add_argument("--dry-run", action="store_true")
    p.add_argument("--workers", type=int, default=1, help="requests to run side by side")
    p.add_argument("--out", help="save finished textures in this folder instead of the library's masters (trials)")
    p = sub.add_parser("finish")
    p.add_argument("plan")
    p.add_argument("--only", nargs="+")
    p = sub.add_parser("pack")
    p.add_argument("out")
    p.add_argument("--style-plan", help="require an isolated library matching this explicit style and paint plan")
    p.add_argument("--style-sha256", help="also pin the exact style JSON bytes for --style-plan")
    p.add_argument("--size", type=int, required=True)
    p.add_argument("--only", nargs="+")
    p.add_argument("--name", default="pilot")
    p.add_argument("--no-variants", action="store_true", help="paint each near-identical variant from its own master")
    p.add_argument("--glow-addon", action="store_true", help="instead: write only the glow trial (GLOW), faces the "
                   "game keeps still made to glow from their painted stills, as an add-on pack to place above the main one")
    p.add_argument("--alternates-addon", action="store_true", help="instead: write only the weighted alternatives of "
                   "alternates.json, with their models and blockstates, as an add-on pack to place above the main one")
    p.add_argument("--zip", metavar="FILE", help="also write the finished pack as this resource-pack ZIP")
    p.add_argument("--no-font", action="store_true", help="leave the game's font (by default the pack draws its own "
                   "font sheets from open-licence system fonts; see art/canvas_font.py)")
    p.add_argument("--cutout-pilot", action="store_true", help="opt-in trial: also take the cutouts of CUTOUT_PILOT's "
                   "textures from their paintings (guides.painted_cutout) instead of the game's enlarged alpha")
    p = sub.add_parser("review")
    p.add_argument("out")
    p.add_argument("--only", nargs="+")
    p.add_argument("--plan", help="review this paint plan's targets")
    p.add_argument("--per-page", type=int, default=0, help="masters per page; 0 puts all on one sheet")
    p = sub.add_parser("compare", help="two built pack folders, file by file: what a one-block change touched")
    p.add_argument("before", help="the pack folder built before the change")
    p.add_argument("after", help="the pack folder built after it, with the same --name and --size")
    p.add_argument("--expect", nargs="+", help="paths (as listed) the change should touch; others fail the check")
    p = sub.add_parser("log")
    p.add_argument("out", help="CSV file to write")
    p = sub.add_parser("textures")
    p.add_argument("blocks", nargs="+", help="block or item ids such as create:mechanical_press")
    sub.add_parser("ledger")
    p = sub.add_parser("repair", help="repaint only the selected texels of finished masters (art/repair.py)")
    p.add_argument("spec", help="a repair spec: a JSON path, or a name in art-and-assets/copper-canvas/repairs")
    p.add_argument("--max-requests", type=int, default=0, help="1 allows the one paid request; 0 prepares only")
    p.add_argument("--budget", type=float, default=5.0, help="stop before the library's estimated total passes this")
    p.add_argument("--dry-run", action="store_true")
    p = sub.add_parser("magenta", help="report guide magenta the game's art does not explain, in a built pack")
    p.add_argument("pack", help="a built pack folder")
    p.add_argument("--top", type=int, default=40, help="textures to list")
    p = sub.add_parser("text", help="report how the game's labels read on a built pack's screens (art/canvas_text.py)")
    p.add_argument("pack", help="a built pack folder")
    p.add_argument("--frames", nargs="+", help="McBotty evidence folders whose screen frames to check as well")
    p = sub.add_parser("audit", help="a built pack's coverage audit: skipped files, mod targets, unmatched masters")
    p.add_argument("pack", help="a built pack folder")
    p.add_argument("--zip", help="the pack's ZIP, to check its entries rather than the folder's files")
    p.add_argument("--json", help="write the full report here")
    args = parser.parse_args(argv)
    return {"audit": audit, "paint": paint, "finish": refinish, "pack": pack, "review": review, "ledger": ledger,
            "textures": textures, "log": source_log, "compare": compare, "repair": repair, "magenta": magenta,
            "text": text_report}[args.cmd](args)


if __name__ == "__main__":
    sys.exit(main())
