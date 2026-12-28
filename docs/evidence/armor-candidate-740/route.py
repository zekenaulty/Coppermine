"""Independent #740 price and saturation model for one piece at default settings.

Run python3 route.py inside the repository, or pass the pinned omni_material.json
as its sole argument. calculate(path=None) also returns the per-piece breakdown.
All prices exclude initial crafting. The endpoint depends on purchase order.
"""
import argparse
import hashlib
import json
import math
from pathlib import Path
import subprocess


PIN = "aec15cf17af48ec82f23392a6a6c5c346f35622b"
MATERIALS = "coppermine/src/main/resources/data/coppermine/data_maps/item/omni_material.json"
SHA256 = "3c77a4f7aef56b58497f7c2d7c143cb3b6e225956ebff17a23b6554fe57ed868"
BASE = (220, 320, 300, 260)  # Head to feet
RANK = math.isqrt(2304) // 4
# Mixed 32 purchase order, starting on a fresh piece with Protection 2304.
MIXED32 = {
    "minecraft:iron_ingot": 4, "minecraft:diamond": 3,
    "coppermine:steel_ingot": 2, "minecraft:netherite_ingot": 1,
    "minecraft:copper_ingot": 4, "coppermine:tin_ingot": 4,
    "create:andesite_alloy": 4, "coppermine:rose_gold_ingot": 4,
    "create:brass_ingot": 4, "create:zinc_ingot": 2,
}


def calculate(path=None):
    raw = (Path(path).read_bytes() if path is not None else
           subprocess.check_output(["git", "show", f"{PIN}:{MATERIALS}"]))
    if hashlib.sha256(raw).hexdigest() != SHA256:
        raise ValueError(f"Expected byte-for-byte {PIN}:{MATERIALS}")
    data = json.loads(raw)["values"]
    credits = {key: MIXED32.get(key, 0) for key in sorted(data)}

    def totals(extra=None):
        # Sequential binary64 addition in full resource-ID order. Round once
        # after all contributions, with positive half ties rounded upward.
        durability = enchantment = 0.0
        for key, paid in credits.items():
            weight = (1 - 0.8 ** (paid + (key == extra))) / (1 - 0.8)
            durability += 2 * data[key].get("durability", 0) * weight
            enchantment += data[key].get("enchantability", 0) * weight
        return tuple(int(x) + (x % 1 >= 0.5) for x in (durability, enchantment))

    # The netherite core is final. Armor and toughness bonuses already reach
    # 2 each at Mixed 32, so only these two rounded totals can still increase.
    current = totals()
    if len(credits) != 14 or sum(credits.values()) != 32 or current != (835, 30):
        raise ValueError("Mixed 32 starting totals differ")
    passes = []
    while True:
        bought = 0
        for key in credits:
            trial = totals(key)
            if trial[0] > current[0] or trial[1] > current[1]:
                credits[key] += 1
                current = trial
                bought += 1
        passes.append(bought)
        if not bought:  # Every skipped material was retried at the same final state.
            break

    # Every credit is paid. Position i (starting at zero) costs ceil(1 + i/2).
    spend = {key: sum(1 + (i + 1) // 2 for i in range(n)) for key, n in credits.items()}
    extra = RANK * 12 + current[0]
    return {
        "credits": credits, "spend": spend, "passes": passes,
        "steps": sum(credits.values()), "cost": sum(spend.values()),
        "durability_bonus": current[0], "enchantment_bonus": current[1],
        "extra": extra, "max_damage": [base + extra for base in BASE],
        "enchantability": 12 + current[1],
    }


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("materials", nargs="?", type=Path)
    result = calculate(parser.parse_args().materials)
    print("material credits loose_per_piece loose_per_set")
    for key, count in result["credits"].items():
        price = result["spend"][key]
        print(key, count, price, 4 * price)
    print("total", result["steps"], result["cost"], 4 * result["cost"])
    print("max damage", *result["max_damage"], "enchantability", result["enchantability"])
    print("credits per pass", *result["passes"])
