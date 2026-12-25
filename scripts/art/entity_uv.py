"""Entity UV maps for Copper & Canvas (#504): which model draws each entity texture, and its boxes, from the game.

The game's entity models are code, not JSON, so their UV layout is measured: scripts/art/TextureProbe.java bakes
every vanilla model factory that needs no game state and records each face's four UV corners
(`gradlew -I scripts/art/texture_uv.gradle -PtextureLayers=all -PtextureCsv=.local/uv/entity-uv.csv textureUV`).
This module reads that trace, turns each cube back into Minecraft's box form (texture offset u, v and size w, h, d)
for canvas_guides.uv_legend, and matches each entity texture to the model that draws it: by name first, then by how
much of the texture's painted pixels the model's faces cover. A texture no model covers well is reported, never
guessed.
"""
import csv
import json
import re
from collections import defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
TRACE = ROOT / ".local/uv/entity-uv.csv"
SAVED = ROOT / "art-and-assets/copper-canvas/entity-uv.json"  # the trace's face rectangles, committed (export)

# Clearer names for traced parts whose model calls them by position: (rig, traced label) -> name in the legend.
ALIASES = {
    "VillagerModel.createBodyModel": {"jacket": "robe", "arms + arms 2": "folded arms", "arms 3": "folded hands"},
    "ZombieVillagerModel.createBodyLayer": {"head 2": "nose", "body 2": "robe"},
    "IllagerModel.createBodyLayer": {"body 2": "robe", "arms + left shoulder": "folded arms", "arms 2": "folded hands"},
    "WitchModel.createBodyLayer": {"body 2": "robe"},
}

# Textures drawn by a model whose class is named after something else: texture folder or stem -> rigs.
# Several rigs together draw one texture (a bed's head and foot halves).
SHARED = {
    "zombie": ["HumanoidModel.createMesh"], "husk": ["HumanoidModel.createMesh"],
    "player/wide": ["PlayerModel.createMesh(false)"], "player/slim": ["PlayerModel.createMesh(true)"],
    "stray": ["SkeletonModel.createBodyLayer"], "wither_skeleton": ["SkeletonModel.createBodyLayer"],
    "skeleton": ["SkeletonModel.createBodyLayer"],
    "piglin": ["PiglinModel.createMesh"], "zombified_piglin": ["PiglinModel.createMesh"],
    "piglin_brute": ["PiglinModel.createMesh"],
    "illager": ["IllagerModel.createBodyLayer"], "wandering_trader": ["VillagerModel.createBodyModel"],
    "villager": ["VillagerModel.createBodyModel"], "zombie_villager": ["ZombieVillagerModel.createBodyLayer"],
    "horse": ["HorseModel.createBodyMesh"], "donkey": ["ChestedHorseModel.createBodyLayer"],
    "mule": ["ChestedHorseModel.createBodyLayer"],
    "cat": ["OcelotModel.createBodyMesh"], "ocelot": ["OcelotModel.createBodyMesh"],
    "wolf": ["WolfModel.createMeshDefinition"], "bed": ["BedRenderer.createHeadLayer", "BedRenderer.createFootLayer"],
    "chest": ["ChestRenderer.createSingleBodyLayer"],
    "chest_left": ["ChestRenderer.createDoubleBodyLeftLayer"], "chest_right": ["ChestRenderer.createDoubleBodyRightLayer"],
    "signs": ["SignRenderer.createSignLayer"], "signs/hanging": ["HangingSignRenderer.createHangingSignLayer"],
    "shield": ["ShieldModel.createLayer"], "banner": ["BannerRenderer.createBodyLayer"],
    "bell": ["BellRenderer.createBodyLayer"], "shulker": ["ShulkerModel.createBodyLayer"],
    "decorated_pot": ["DecoratedPotRenderer.createBaseLayer"],
    "iron_golem": ["IronGolemModel.createBodyLayer"], "snow_golem": ["SnowGolemModel.createBodyLayer"],
    "slime": ["SlimeModel.createOuterBodyLayer", "SlimeModel.createInnerBodyLayer"],
    "creeper": ["CreeperModel.createBodyLayer"], "spider": ["SpiderModel.createSpiderBodyLayer"],
    "cave_spider": ["SpiderModel.createSpiderBodyLayer"], "magmacube": ["LavaSlimeModel.createBodyLayer"],
    "sheep": ["SheepModel.createBodyLayer"], "cow": ["CowModel.createBodyLayer"],
    "fish/tropical_a": ["TropicalFishModelA.createBodyLayer"], "fish/tropical_b": ["TropicalFishModelB.createBodyLayer"],
    "fish/pufferfish": ["PufferfishBigModel.createBodyLayer", "PufferfishMidModel.createBodyLayer",
                        "PufferfishSmallModel.createBodyLayer"],
    "guardian_elder": ["GuardianModel.createBodyLayer"], "armorstand": ["ArmorStandModel.createBodyLayer"],
    "wither": ["WitherBossModel.createBodyLayer"], "lead_knot": ["LeashKnotModel.createBodyLayer"],
    "enchanting_table_book": ["BookModel.createBodyLayer"], "polarbear": ["PolarBearModel.createBodyLayer"],
    "boat/bamboo": ["RaftModel.createBodyModel"], "chest_boat/bamboo": ["ChestRaftModel.createBodyModel"],
    "boat": ["BoatModel.createBodyModel"], "chest_boat": ["ChestBoatModel.createBodyModel"],
    "banner_base": ["BannerRenderer.createBodyLayer"], "shield_base": ["ShieldModel.createLayer"],
    "shield_base_nopattern": ["ShieldModel.createLayer"], "vex": ["VexModel.createBodyLayer"],
    "llama/spit": ["LlamaSpitModel.createBodyLayer"], "shulker/spark": ["ShulkerBulletModel.createBodyLayer"],
}
# Overlay and state suffixes: the layer is drawn on its base mob's model.
SUFFIX = re.compile(r"_(eyes|overlay|outer_layer|armor|saddle|pattern_\d+|charging|angry|tame|baby|collar|glow|crackiness_\w+)$")


def snake(name):
    return re.sub(r"(?<!^)(?=[A-Z])", "_", name).lower()


def rig_name(rig):
    """CowModel.createBodyLayer -> cow; ZombieVillagerModel.createBodyLayer -> zombie_villager."""
    return snake(re.sub(r"(Model|Renderer)$", "", rig.split(".")[0]))


def export(rigs, path=SAVED):
    """Save the rigs' face rectangles (texels) compactly, so plans can be written without a local trace."""
    data = {rig: {"size": list(r["size"]), "assumed": r["assumed"],
                  "faces": [[part, cube, face, *rect] for part, cube, face, rect in r["faces"]]}
            for rig, r in sorted(rigs.items())}
    Path(path).write_text(json.dumps({"about": "Entity model UVs traced by scripts/art/TextureProbe.java "
                                               "(-PtextureLayers=all) from Minecraft 1.21.1; see entity_uv.py.",
                                      "rigs": data}, separators=(",", ":")) + "\n", encoding="utf-8")


def load(path=None):
    """{rig: {"size": (w, h), "assumed": bool, "faces": [(part, cube, face, (x0, y0, x1, y1))]}} in texels, from the
    committed JSON by default, or from a probe CSV."""
    path = Path(path) if path else (SAVED if SAVED.is_file() else TRACE)
    if path.suffix == ".json":
        data = json.loads(path.read_text(encoding="utf-8"))["rigs"]
        return {rig: {"size": tuple(r["size"]), "assumed": r["assumed"],
                      "faces": [(f[0], f[1], f[2], tuple(f[3:])) for f in r["faces"]]} for rig, r in data.items()}
    sizes = {}
    with open(path.with_name(path.stem + "-sizes.csv"), encoding="utf-8") as handle:
        for row in csv.DictReader(handle):
            sizes[row["Rig"]] = ((int(row["Width"]), int(row["Height"])), row.get("Size") == "assumed")
    corners = defaultdict(list)
    with open(path, encoding="utf-8") as handle:
        for row in csv.DictReader(handle):
            corners[(row["Rig"], row["Part"], int(row["Cube"]), int(row["Face"]))].append((float(row["U"]), float(row["V"])))
    rigs = {rig: {"size": size, "assumed": assumed, "faces": []} for rig, (size, assumed) in sizes.items()}
    for (rig, part, cube, face), points in sorted(corners.items()):
        if rig not in rigs:
            continue
        w, h = rigs[rig]["size"]
        xs, ys = [u * w for u, _ in points], [v * h for _, v in points]
        rect = (round(min(xs)), round(min(ys)), round(max(xs)), round(max(ys)))
        rigs[rig]["faces"].append((part, cube, face, rect))
    return rigs


def boxes(rig):
    """The rig's cubes as uv_legend boxes (part, u, v, w, h, d), one per distinct texture box: mirrored and repeated
    cubes that read the same pixels share one box named after all of them. Flat cubes (one dimension zero) keep
    only their two drawn faces, which box form still places correctly."""
    cubes = defaultdict(list)
    for part, cube, _, rect in rig["faces"]:
        cubes[(part, cube)].append(rect)
    found = {}
    for (part, cube), rects in cubes.items():
        if len(rects) == 1:
            # A lone quad, not a box (a decorated pot's side): a flat box whose front face is that quad.
            x0, y0, x1, y1 = rects[0]
            u, v, w, h, d = x0, y0, x1 - x0, y1 - y0, 0
        else:
            u, v = min(r[0] for r in rects), min(r[1] for r in rects)
            top_row = sorted((r for r in rects if r[1] == v), key=lambda r: r[0])
            if not top_row:
                continue
            top = top_row[0]
            w, d = top[2] - top[0], top[3] - top[1]
            if d == 0 and len(top_row) > 1:
                w = top_row[0][2] - top_row[0][0]
            h = max(r[3] for r in rects) - v - d
        if w < 0 or h < 0 or d < 0:
            continue
        name = label(part, cube)
        key = (u, v, w, h, d)
        if key in found:
            if name not in found[key].split(" + "):
                found[key] += " + " + name
        else:
            found[key] = name
    return [(name, *key) for key, name in sorted(found.items(), key=lambda kv: (kv[0][1], kv[0][0]))]


def painted_boxes(box_list, image, scale=1.0):
    """The boxes with any painted (non-transparent) pixel in one of their faces: a model part the texture leaves
    empty (a chested horse's packs on a plain horse) is no part of this texture's legend."""
    from .canvas_guides import box_faces
    alpha = image.convert("RGBA").getchannel("A")
    kept = []
    for box in box_list:
        for _, x0, y0, x1, y1 in box_faces(*box[1:]):
            area = (round(x0 * scale), round(y0 * scale), round(x1 * scale), round(y1 * scale))
            if area[2] > area[0] and area[3] > area[1] and alpha.crop(area).getextrema()[1] > 0:
                kept.append(box)
                break
    return kept


def label(part, cube):
    parts = [p for p in part.strip("/").split("/") if p and p != "root"]
    words = (parts[-1] if parts else "body").replace("_", " ")
    return words + (f" {cube + 1}" if cube else "")


def coverage(rig_list, rigs, image):
    """(recall, precision): the share of the texture's painted pixels inside the rigs' faces, and the share of face
    pixels that are painted. Texel coordinates are scaled to the image when its size differs from the rig's."""
    alpha = image.getchannel("A") if image.mode == "RGBA" else image.convert("RGBA").getchannel("A")
    width, height = image.size
    covered = [[False] * width for _ in range(height)]
    for rig in rig_list:
        (rw, rh), assumed = rigs[rig]["size"], rigs[rig]["assumed"]
        sx = width / rw if not assumed else width / 64
        sy = height / rh if not assumed else sx
        for _, _, _, (x0, y0, x1, y1) in rigs[rig]["faces"]:
            for y in range(max(0, round(y0 * sy)), min(height, round(y1 * sy))):
                row = covered[y]
                for x in range(max(0, round(x0 * sx)), min(width, round(x1 * sx))):
                    row[x] = True
    data = alpha.load()
    painted = inside = face = 0
    for y in range(height):
        for x in range(width):
            p = data[x, y] > 0
            painted += p
            face += covered[y][x]
            inside += p and covered[y][x]
    return (inside / painted if painted else 0.0), (inside / face if face else 0.0)


def candidates(texture, rigs):
    """Rig lists that may draw TEXTURE (namespace:entity/...), most specific name first."""
    texture = DRAWN_AS.get(texture, texture)
    path = texture.split(":", 1)[1][len("entity/"):]
    pieces = path.split("/")
    stem = pieces[-1]
    base = SUFFIX.sub("", stem)
    keys = ["/".join(pieces[:2]), "/".join(pieces[:-1] + [base]), pieces[0], stem, base, re.sub(r"_(left|right)$", "", stem)]
    if pieces[0] == "chest":
        keys.insert(0, "chest_left" if stem.endswith("_left") else "chest_right" if stem.endswith("_right") else "chest")
    found = []
    for key in keys:
        if key in SHARED and SHARED[key] not in found:
            found.append(SHARED[key])
    by_name = defaultdict(list)
    for rig in rigs:
        by_name[rig_name(rig)].append(rig)
    for key in keys:
        for rig in by_name.get(key, []):
            if [rig] not in found:
                found.append([rig])
    return [c for c in found if all(r in rigs for r in c)]


def fits(rig_list, rigs, image, texture):
    """Whether these rigs can draw IMAGE: a declared texture size of the same shape, and armor rigs only for armor."""
    for rig in rig_list:
        (w, h), assumed = rigs[rig]["size"], rigs[rig]["assumed"]
        if not assumed and w * image.height != h * image.width:
            return False
        if "Armor" in rig and "armor" not in texture:
            return False
    return True


# Layers drawn over a base skin: painted with the base's painting as style anchor so skin, cloth and light agree.
OVERLAY_BASES = {"entity/villager/": "minecraft:entity/villager/villager",
                 "entity/zombie_villager/": "minecraft:entity/zombie_villager/zombie_villager",
                 # a mob's own layers: drawn over (or just outside) its skin, so painted to match it
                 "entity/skeleton/stray_overlay": "minecraft:entity/skeleton/stray",
                 "entity/skeleton/bogged_overlay": "minecraft:entity/skeleton/bogged",
                 "entity/zombie/drowned_outer_layer": "minecraft:entity/zombie/drowned",
                 "entity/pig/pig_saddle": "minecraft:entity/pig/pig",
                 "entity/sheep/sheep_fur": "minecraft:entity/sheep/sheep",
                 "entity/spider_eyes": "minecraft:entity/spider/spider",
                 # the rest of the mobs (#504, Dec 25): markings, armour, collars, saddles, eyes, cracks and carpets
                 # drawn over a coat; a fish's patterns over its body
                 "entity/horse/horse_markings_": "minecraft:entity/horse/horse_brown",
                 "entity/horse/armor/": "minecraft:entity/horse/horse_brown",
                 "entity/wolf/wolf_collar": "minecraft:entity/wolf/wolf",
                 "entity/wolf/wolf_armor_": "minecraft:entity/wolf/wolf_armor",  # its dye layer and cracks
                 "entity/wolf/wolf_armor": "minecraft:entity/wolf/wolf",
                 "entity/cat/cat_collar": "minecraft:entity/cat/tabby",
                 "entity/llama/decor/": "minecraft:entity/llama/creamy",
                 "entity/strider/strider_saddle": "minecraft:entity/strider/strider",
                 "entity/enderman/enderman_eyes": "minecraft:entity/enderman/enderman",
                 "entity/phantom_eyes": "minecraft:entity/phantom",
                 "entity/breeze/breeze_eyes": "minecraft:entity/breeze/breeze",
                 "entity/enderdragon/dragon_eyes": "minecraft:entity/enderdragon/dragon",
                 "entity/warden/warden_": "minecraft:entity/warden/warden",
                 "entity/iron_golem/iron_golem_crackiness": "minecraft:entity/iron_golem/iron_golem",
                 "entity/fish/tropical_a_pattern": "minecraft:entity/fish/tropical_a",
                 "entity/fish/tropical_b_pattern": "minecraft:entity/fish/tropical_b",
                 # block entities: a double chest's halves and the trapped chest match the single chest they pair
                 # with; Coppermine's tiered trims are drawn over the plain chest's wood (TieredStorageClient)
                 "entity/chest/normal_": "minecraft:entity/chest/normal",
                 "entity/chest/trapped_": "minecraft:entity/chest/trapped",
                 "entity/chest/trapped": "minecraft:entity/chest/normal",
                 "entity/chest/christmas_": "minecraft:entity/chest/christmas",
                 "entity/chest/storage/": "minecraft:entity/chest/normal",
                 # a decorated pot: its neck and base first, then its plain side, then each pattern on that side
                 "entity/decorated_pot/decorated_pot_base": None,
                 "entity/decorated_pot/decorated_pot_side": "minecraft:entity/decorated_pot/decorated_pot_base",
                 "entity/decorated_pot/": "minecraft:entity/decorated_pot/decorated_pot_side",
                 "entity/conduit/base": None,
                 "entity/conduit/": "minecraft:entity/conduit/base"}


# Mod textures outside entity/ that a vanilla model draws (Lootr's loot chests, shulkers and pots): matched by the
# vanilla texture's name, and painted to match the texture given here.
DRAWN_AS = {"lootr:chest": "minecraft:entity/chest/normal", "lootr:chest_opened": "minecraft:entity/chest/normal",
            "lootr:chest_trapped": "minecraft:entity/chest/normal",
            "lootr:chest_trapped_opened": "minecraft:entity/chest/normal",
            "lootr:shulker": "minecraft:entity/shulker/shulker", "lootr:shulker_opened": "minecraft:entity/shulker/shulker",
            "lootr:entity/loot_pot": "minecraft:entity/decorated_pot/decorated_pot_base"}
# (Lootr's opened pot, entity/loot_pot_open, is a 64x32 sheet for a model of Lootr's own that the probe has not traced;
# it stays Lootr's art.)
# A looted chest anchors on the plain chest, not the gold-framed loot chest: its silver frame must stay its own.
EXACT_BASES = {"lootr:chest": "minecraft:entity/chest/normal", "lootr:chest_opened": "minecraft:entity/chest/normal",
               "lootr:chest_trapped": "lootr:chest", "lootr:chest_trapped_opened": "minecraft:entity/chest/normal",
               "lootr:shulker": "minecraft:entity/shulker/shulker_white", "lootr:shulker_opened": "lootr:shulker",
               "lootr:entity/loot_pot": "minecraft:entity/decorated_pot/decorated_pot_base"}


# Textures anchored only to match another's paint (a double chest's half, a pot's pattern on its plain side, Lootr's
# chests): drawn on their own, not as a layer over the anchor. The describer must not call them layers.
MATCH_ONLY = ("entity/chest/", "entity/decorated_pot/", "entity/conduit/", "lootr:")


def matches_only(texture):
    """Whether TEXTURE's anchor is a style match only, not a skin it is drawn over."""
    return texture.startswith("lootr:") or texture.split(":", 1)[-1].startswith(MATCH_ONLY) and \
        not texture.split(":", 1)[-1].startswith("entity/chest/storage/")


def is_entity(texture):
    """Whether a vanilla entity or block-entity model draws TEXTURE (an entity/ texture, or one in DRAWN_AS)."""
    return ":entity/" in texture or texture in DRAWN_AS


def layer_base(texture):
    """The texture TEXTURE is painted to match (the base skin a layer goes over, the chest a double chest's half
    pairs with), or None for one that stands alone. The first prefix that matches decides; None there means alone."""
    if texture in EXACT_BASES:
        return EXACT_BASES[texture]
    path = texture.split(":", 1)[1]
    for prefix, base in OVERLAY_BASES.items():
        if path.startswith(prefix) and texture != base:
            return base
    return None


def plan_extras(texture, image, rigs):
    """What a paint-plan entry for an entity texture needs from the model: its face-legend boxes (painted boxes only)
    and, for a layer, its base as anchor. None when no model covers the texture."""
    rig_list, recall, precision, how = match(texture, image, rigs)
    # A named model whose faces nearly all land on painted texels is the right one even when the texture paints more
    # than the model draws (the parrots carry an unused second layout: 27% recall, 88% precision).
    if how != "name" or (recall < 0.6 and precision < 0.85):
        return None
    found = []
    for rig in rig_list:
        scale = image.width / (64 if rigs[rig]["assumed"] else rigs[rig]["size"][0])
        for box in painted_boxes(boxes(rigs[rig]), image, scale):
            box = (ALIASES.get(rig, {}).get(box[0], box[0]), *[round(v * scale) for v in box[1:]])
            if box not in found:
                found.append(box)
    extras = {"boxes": [list(b) for b in found], "model": "+".join(rig_list)}
    base = layer_base(texture)
    if base:
        extras["anchors"] = [base]
    return extras


def match(texture, image, rigs, threshold=0.9, named=0.6):
    """(rig list, recall, precision, how): the named candidate that covers TEXTURE's painted pixels best (kept from
    NAMED coverage up: a zombie villager's profession layer still paints the villager's folded arms its own model
    never draws), or, when no name matches, the best of every rig of the same size (how 'size': review it). how is
    'name', 'size' or 'none'."""
    best = None
    for rig_list in candidates(texture, rigs):
        if not fits(rig_list, rigs, image, texture):
            continue
        recall, precision = coverage(rig_list, rigs, image)
        if best is None or (recall, precision) > best[1:3]:
            best = (rig_list, recall, precision, "name")
    if best and best[1] >= named:
        return best
    for rig, data in rigs.items():
        if data["assumed"] or tuple(data["size"]) != image.size:
            continue
        recall, precision = coverage([rig], rigs, image)
        if recall >= threshold and (best is None or best[3] != "size" or (recall, precision) > best[1:3]):
            best = ([rig], recall, precision, "size")
    return best if best else ([], 0.0, 0.0, "none")
