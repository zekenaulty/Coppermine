"""Check candidate arena receipts from a repository worktree. Python 3.10+.

python3 -B candidate_verify.py [receipts [u0 u32 u227 ...]]
"""
from functools import cache
import importlib.util
import json
from pathlib import Path
import sys

import route


HERE = Path(__file__).resolve().parent
ORDER = "u0 u32 u227 u4 v227 v4 v0 v32 w4 w227 w32 w0".split()


@cache
def checker(saturated):
    # Private instances keep the original fixture tables intact for the controls.
    source = HERE.parent / "armor-arena-740" / "verify_arena.py"
    spec = importlib.util.spec_from_file_location("arena740", source)
    arena = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(arena)
    if not saturated:
        return arena

    model = route.calculate()
    arena.check((model["steps"], model["cost"], model["extra"], model["enchantability"])
                == (227, 1233, 2454, 105), "saturation model")
    arena.check(model["max_damage"] == [2674, 2774, 2754, 2714], "saturated maxima")
    arena.check(sum(model["credits"].values()) == 227, "credit total")

    # Verify the new fixture under its own step count throughout. Delegate the fight,
    # before-restore observations and stopped player check to the baseline verifier.
    arena.ROUTE[227] = model["credits"]
    arena.METAL[227] = model["durability_bonus"]
    check, near = arena.check, arena.near

    def saturated_fixture(rows, units):
        check(units == 227, "wrong saturation trial")
        for i, (_, kind, fields) in enumerate(rows[:4]):
            check(kind == "piece" and int(fields["slot"]) == i, "piece")
            check(int(fields["units"]) == units, "saturated setup units")
            check(int(fields["cost"]) == model["cost"], "cost")
            check(fields["core"] == "minecraft:netherite_ingot", "core")
            data = arena.fields(fields["route"].removeprefix("{").removesuffix("}").split(","))
            check({k: int(v) for k,v in data.items()} == model["credits"], "materials")
            near(float(fields["armorBonus"]), 2)
            near(float(fields["toughnessBonus"]), 2)
            check(int(fields["max"]) == model["max_damage"][i], "capacity")
        _, kind, stage = rows[4]
        check(kind == "stage" and int(stage["units"]) == units and int(stage["starter"]) == 1, "saturated setup units")
        entered, kind, start = rows[5]
        check(kind == "entered" and start["normal"] == start["claim"] == "true", "entry")
        check(stage["gear"] == start["gear"], "pre-entry training")
        check(float(start["hp"]) == 20 and float(start["sat"]) == 5 and int(start["food"]) == 20, "vitals")
        check(int(start["defense"]) == int(start["wear"]) == 0, "prior defense or wear")
        pieces = arena.gear(start["gear"], units)
        check(pieces[0][0] == pieces[0][5] == 0 and pieces[0][4] == 2304, "training")
        near(float(start["armor"]), 20)
        near(float(start["toughness"]), 8)
        return entered, pieces

    arena.fixture = saturated_fixture
    return arena


def trial(folder):
    if folder.name not in ORDER:
        raise ValueError("unknown candidate trial " + folder.name)
    return checker(folder.name[1:] == "227").trial(folder)


if __name__ == "__main__":
    root = Path(sys.argv[1]) if len(sys.argv) > 1 else HERE / "receipts"
    for name in sys.argv[2:] or ORDER:
        if name not in ORDER:
            raise ValueError("unknown candidate trial " + name)
        try:
            result = trial(root / name)
        except Exception as exc:
            raise ValueError(f"{name}: {exc}") from exc
        print(json.dumps(result, separators=(",", ":"), allow_nan=False))
