"""Check four anonymized stopped inventory records for #740, without opening a save."""
import importlib.util
import json
import math
from pathlib import Path


HERE = Path(__file__).resolve().parent
spec = importlib.util.spec_from_file_location("route740", HERE.parent / "armor-candidate-740/route.py")
route = importlib.util.module_from_spec(spec)
spec.loader.exec_module(route)
CORE = "minecraft:netherite_ingot"
GOLD = "minecraft:gold_ingot"


def require(ok, label):
    if not ok:
        raise ValueError(label)


def saturation():
    materials = HERE.parents[2] / route.MATERIALS
    return route.calculate(materials if materials.is_file() else None)


def fixtures(build):
    # The middle fixture is row 426 of armor-pairs-740. Only the candidate
    # added a gold credit. Its original netherite step stays in the old ledger.
    sat = dict(Core=CORE, CoreTier=3, Fittings={"lining": 1})
    pair = dict(Core=CORE, CoreTier=3, Fittings={"laminate": 1, "lining": 1, "damper": 1},
                Units=1, Investments={CORE: 1}, MetalBonuses={CORE: 1})
    if build == "baseline":
        sat.update(Units=32, Investments=route.MIXED32, MetalBonuses=route.MIXED32)
        maximum = 1299
    else:
        require(build == "candidate", "unknown build")
        model = saturation()
        maximum = model["max_damage"][1]
        require((model["steps"], model["cost"], maximum) == (227, 1233, 2774), "route")
        sat.update(Investments=model["credits"],
                   ArmorCredits={key: [0, n] for key, n in model["credits"].items()})
        pair["Investments"][GOLD] = 1
        pair["ArmorCredits"] = {GOLD: [0, 1]}
    return ((102, 7401, maximum, sat), (9, 426, 584, pair), (10, 7403, 320, {}))


def check(build, saves):
    require(isinstance(saves, list) and len(saves) == 4, "four stopped records required")
    cases = fixtures(build)
    previous = [2304, 2304, 15]
    for phase, row in enumerate(saves):
        require(isinstance(row, dict) and row.keys() == {"phase", "health", "pieces"}
                and type(row["phase"]) is int and row["phase"] == phase, f"record {phase}")
        hp = row["health"]
        require(type(hp) in (int, float) and math.isfinite(hp) and hp > 0, f"health {phase}")
        require(isinstance(row["pieces"], list) and len(row["pieces"]) == 3, f"pieces {phase}")
        for i, (slot, index, maximum, fixed) in enumerate(cases):
            stack = row["pieces"][i]
            label = f"{build} phase {phase} slot {slot}"
            try:
                components = stack["components"]
                xp = components["minecraft:custom_data"]["CopperEquipment"]["Protection"]
            except (KeyError, TypeError) as exc:
                raise ValueError(label) from exc
            # 3 HP against 7/2, 6/1.45 or 5/0 armor/toughness. Fractional
            # practice is shared by the player. The worn hit earns no item XP.
            floor = (4, 4, 5)[i]
            gains = (floor, floor + 1) if phase in (1, 3) else (0,)
            require(type(xp) is int and xp - previous[i] in gains, label + " practice")
            previous[i] = xp
            gear = dict(fixed, Id=[0, 740, 0, index], Protection=xp)
            if i < 2:
                gear["WearRemainder"] = (8000, 9000, 9000, 0)[phase]
            elif phase:
                # The exhausting hit also reaches rank one. Capacity grows
                # without restoring the last point. The unlined repair wears normally.
                maximum += 12
            damage = maximum - (2, 1, 81, 81)[phase] + int(i == 2 and phase == 3)
            expected = {"minecraft:damage": damage, "minecraft:custom_data": {"CopperEquipment": gear}}
            if maximum != 320 or "minecraft:max_damage" in components:
                expected["minecraft:max_damage"] = maximum
            item = {"Slot": slot, "id": "coppermine:clockwork_chestplate", "count": 1, "components": expected}
            # Match the whole component patch, including numeric types and absence of unrelated changes.
            require(json.dumps(stack, sort_keys=True) == json.dumps(item, sort_keys=True), label + " item")
