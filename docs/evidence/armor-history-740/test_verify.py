"""Refusal checks against temporary copies of the public #740 history records."""
import json
from pathlib import Path
import shutil
import tempfile

from verify import DIA, FE, NAMES, ROOT, check, require


def snapshot(phase, change):
    def apply(root):
        path = root / (phase + ".json")
        data = json.loads(path.read_text())
        change(data)
        path.write_text(json.dumps(data,sort_keys=True,indent=2)+"\n")
    return apply


def mutate(phase, name, change):
    return snapshot(phase, lambda d: change(d["gear"][name]["components"]["minecraft:custom_data"]["CopperEquipment"]))


def replace(file, old, new):
    def apply(root):
        path = root / file
        source = path.read_text()
        require(old in source and new != old, "mutation did not apply")
        path.write_text(source.replace(old, new, 1))
    return apply


def run(alter):
    with tempfile.TemporaryDirectory() as tmp:
        dest = Path(tmp) / "copy"
        (dest / "items").mkdir(parents=True)
        for phase in "ABC":
            for suffix in (".json", ".rows"):
                filename = phase + suffix
                shutil.copyfile(ROOT / filename, dest / filename)
        for name in NAMES:
            item = Path("items") / (name + ".snbt")
            shutil.copyfile(ROOT / item, dest / item)
        alter(dest)
        try:
            check(dest)
        except ValueError:
            return
        raise RuntimeError("altered history accepted")


if __name__ == "__main__":
    check(ROOT)
    cases = [
        mutate("B", "iron", lambda d: d["MetalBonuses"].update({FE: 4})),
        mutate("B", "both", lambda d: d["MetalBonuses"].update({DIA: 3})),
        mutate("A", "legacy", lambda d: d.pop("MetalOffsets")),
        mutate("A", "both", lambda d: d["Investments"].pop(FE)),
        mutate("A", "steel", lambda d: d.update(Units=36)),
        mutate("C", "prepaid", lambda d: d.update(Travel=255)),
        mutate("C", "direct", lambda d: d.update(Core=FE)),
        mutate("B", "unpaid", lambda d: d.update(Id=[0,0,0,1])),
        snapshot("C", lambda d: d["change"].update({FE: 19})),
        snapshot("A", lambda d: d.update(tickets=1)),
        snapshot("A", lambda d: d.update(players=True)),
        mutate("B", "iron", lambda d: d.update(Units=32.0)),
        replace("C.json", '"players": 1', '"players": 1, "players": 1'),
        replace("A.rows","3 4 30 3 6 32","3 4 30 3 5 32"),
        replace("B.rows","next two iron minecraft:iron_ingot 4 3 false","next two iron minecraft:iron_ingot 4 3 true"),
        replace("B.rows","direct minecraft:diamond 2 false minecraft:diamond 2 3 3",
                "direct minecraft:diamond 2 false minecraft:diamond 2 3 30"),
        replace("C.rows","0.81 0.8","0.82 0.8"),
        replace("items/legacy.snbt","MetalOffsets","Discarded"),
        replace("items/iron.snbt","Id:[I;","Id:["),
    ]
    for case in cases:
        run(case)
    print(len(cases), "corrupted histories refused. Source fixtures unchanged.")
