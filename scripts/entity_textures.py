"""Map entity and worn armor PNGs to review targets offline. No row certifies UV fit."""
import argparse
import csv
from collections import defaultdict
from pathlib import Path
import re

from art.mod_sources import resource
from texture_inventory import HEADER

COLUMNS = (*HEADER, "Family", "Layer", "Variant", "Consumer", "Inspection", "SamePNG")
UNKNOWN = "Unknown"
DYNAMIC = "Dynamic layers or states; inspect together on the model"
MANUAL = "Manual UV and renderer review"
# Consumers in coppermine/.../client/GolemClient, DungeonBestiaryClient and individual renderers.
COPPERLINE = {
    "assembly_golem": ("clockwork golem", "body", "AssemblyGolemRenderer",
                       "Usage unconfirmed; GolemClient registers BenchGolemRenderer for assembly"),
    "bench_golem": ("clockwork golem", "shared sheet", "BenchGolemRenderer, MobileGolemRenderer, RotorHarnessLayer", DYNAMIC),
    "work_belt": ("player", "belt", "WorkBeltLayer", DYNAMIC),
    "clockwork_chopper": ("chopper", "body", "ChopperRenderer", "Also inspect minecraft:entity/boat/oak"),
    "dungeon_bestiary": ("dungeon rigs", "palette", "DungeonBestiaryClient.RigRenderer", "Check both goblin and colossus"),
    "ratchet_marksman": ("pillager", "livery", "PillagerRenderer + DungeonBestiaryClient.Livery", DYNAMIC),
    "rivet_axeman": ("vindicator", "livery", "VindicatorRenderer + DungeonBestiaryClient.Livery", DYNAMIC),
    "slag_warden": ("iron_golem", "livery", "IronGolemRenderer + DungeonBestiaryClient.Livery", DYNAMIC),
}
# Minecraft Java 1.21.1. Layer and renderer names refer to the Mojang client mappings.
LAYERS = {
    "creeper/creeper_armor": ("charged energy swirl", "CreeperPowerLayer"),
    "zombie/drowned_outer_layer": ("outer", "DrownedOuterLayer"),
    "skeleton/stray_overlay": ("overlay", "StrayRenderer"),
    "skeleton/bogged_overlay": ("overlay", "BoggedRenderer"),
    "wolf/wolf_collar": ("collar", "WolfCollarLayer"),
    "cat/cat_collar": ("collar", "CatCollarLayer"),
    "sheep/sheep_fur": ("wool", "SheepFurLayer"),
    "pig/pig_saddle": ("saddle", "SaddleLayer"),
    "strider/strider_saddle": ("saddle", "SaddleLayer"),
}
BODIES = {
    "creeper/creeper": "CreeperRenderer", "iron_golem/iron_golem": "IronGolemRenderer",
    "skeleton/skeleton": "SkeletonRenderer", "skeleton/stray": "StrayRenderer",
    "skeleton/bogged": "BoggedRenderer", "skeleton/wither_skeleton": "WitherSkeletonRenderer",
    "zombie/zombie": "ZombieRenderer", "zombie/husk": "HuskRenderer", "zombie/drowned": "DrownedRenderer",
}


def classify(namespace, texture):
    """Return family, layer, variant, consumer and inspection note. Keep unknown paths visible."""
    name = texture.rsplit("/", 1)[-1]
    if texture.startswith("models/armor/"):
        if namespace == "coppermine" and re.fullmatch(r"clockwork_[0-4]", name):
            return "clockwork armor", "tier", name[-1], "EquipmentContent.Armor + ArmorAppearance", DYNAMIC
        match = re.fullmatch(r"(.+)_layer_([12])(_overlay)?", name)
        if namespace == "minecraft" and match:
            material, index, overlay = match.groups()
            slot = "leggings" if index == "2" else "outer"
            return "humanoid armor", slot + (" overlay" if overlay else ""), material, "HumanoidArmorLayer", DYNAMIC
        return "mod armor", UNKNOWN, name, UNKNOWN, MANUAL

    path = texture.removeprefix("entity/")
    family = path.split("/")[0]
    villager = re.fullmatch(r"(villager|zombie_villager)/(type|profession|profession_level)/([^/]+)", path)
    if villager and namespace in {"minecraft", "coppermine"}:
        family, layer, variant = villager.groups()
        return family, "biome" if layer == "type" else layer, variant, "VillagerProfessionLayer", DYNAMIC
    if namespace == "coppermine" and path in COPPERLINE:
        family, layer, consumer, note = COPPERLINE[path]
        return family, layer, name, consumer, note
    if namespace != "minecraft":
        return namespace, UNKNOWN, path, UNKNOWN, MANUAL

    if path in ("villager/villager", "zombie_villager/zombie_villager"):
        renderer = "VillagerRenderer" if family == "villager" else "ZombieVillagerRenderer"
        return family, "base", name, renderer, DYNAMIC
    if path in LAYERS:
        layer, consumer = LAYERS[path]
        return family, layer, name, consumer, DYNAMIC
    if path in BODIES:
        return family, "base", name, BODIES[path], DYNAMIC
    if path.startswith("iron_golem/iron_golem_crackiness_"):
        return family, "damage", name.split("_")[-1], "IronGolemCrackinessLayer", DYNAMIC
    if re.fullmatch(r"player/(wide|slim)/[^/]+", path):
        return "player " + path.split("/")[1], "default skin", name, "PlayerRenderer", "Dynamic profile skins may override"
    if path.startswith("wolf/wolf_armor"):
        layer = "damage" if "crackiness" in name else "tint" if name.endswith("_overlay") else "base"
        return "wolf armor", layer, name, "WolfArmorLayer", DYNAMIC
    if path.startswith("wolf/wolf"):
        state = name.split("_")[-1]
        if state in ("angry", "tame"):
            return family, state, name.rsplit("_", 1)[0], "WolfRenderer", DYNAMIC
        return family, "wild", name, "WolfRenderer", DYNAMIC
    if path.startswith("horse/horse_markings_"):
        return family, "markings", name.removeprefix("horse_markings_"), "HorseMarkingLayer", DYNAMIC
    if path.startswith("horse/armor/"):
        return family, "armor", name, "HorseArmorLayer", DYNAMIC
    if path.startswith("llama/decor/"):
        return family, "decor", name, "LlamaDecorLayer", DYNAMIC
    if path.startswith("fish/tropical_"):
        layer, renderer = ("pattern", "TropicalFishPatternLayer") if "_pattern_" in name else ("base", "TropicalFishRenderer")
        return "tropical fish " + name.split("_")[1], layer, name, renderer, DYNAMIC
    if family in {"cat", "fox", "frog", "rabbit", "parrot", "panda", "axolotl", "cow", "horse", "llama", "bee",
                  "pig", "sheep", "strider", "fish"} and path not in {"bee/bee_stinger", "llama/spit"}:
        return family, "animal variant", name, UNKNOWN, MANUAL
    if family in {"banner", "shield", "decorated_pot", "signs", "bed", "chest", "conduit", "boat", "chest_boat"}:
        return family, "object", path.split("/", 1)[-1], UNKNOWN, MANUAL
    return family, UNKNOWN, name, UNKNOWN, MANUAL


def report(stream):
    reader = csv.DictReader(stream)
    if reader.fieldnames != list(HEADER):
        raise ValueError("Expected a texture_inventory CSV")
    groups = defaultdict(set)
    rows = {}
    for row in reader:
        texture = row["Texture"]
        if not texture or not texture.startswith(("entity/", "models/armor/")):
            continue
        namespace, digest = row["Namespace"], row["SHA-256"]
        key = f"{namespace}:{resource(texture)}"
        if not re.fullmatch(r"[a-z0-9_.-]+", namespace) or row["Category"] != texture.split("/")[0]:
            raise ValueError(f"Invalid resource: {key}")
        if None in row or not re.fullmatch(r"[a-f0-9]{64}", digest or ""):
            raise ValueError(f"Invalid inventory row or SHA-256: {key}")
        if key in rows:
            raise ValueError(f"Duplicate resource: {key}")
        rows[key] = row
        groups[digest].add(key)
    if not rows:
        raise ValueError("No entity or armor textures in inventory")
    results = []
    for key, row in sorted(rows.items()):
        peers = " ".join(sorted(groups[row["SHA-256"]] - {key}))
        results.append((*row.values(), *classify(row["Namespace"], row["Texture"]), peers))
    return results


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--inventory", type=Path, required=True)
    parser.add_argument("--out", type=Path, required=True, help="New CSV path. Existing files are preserved.")
    args = parser.parse_args(argv)
    with args.inventory.open(encoding="utf-8-sig", newline="") as source:
        rows = report(source)
    args.out.parent.mkdir(parents=True, exist_ok=True)
    with args.out.open("x", encoding="utf-8-sig", newline="") as output:
        writer = csv.writer(output)
        writer.writerow(COLUMNS)
        writer.writerows(rows)
    print(f"{len(rows)} entity and armor paths, {sum(bool(row[-1]) for row in rows)} with identical PNG peers in {args.out}")


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, csv.Error) as error:
        raise SystemExit(str(error)) from None
