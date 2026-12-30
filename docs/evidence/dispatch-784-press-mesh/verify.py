"""Consistency checks for the recorded #784 client run. No game or network needed."""
from collections import Counter
import hashlib
import json
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parent


def load(name):
    return json.loads((ROOT / name).read_text())


def verify():
    events = list(map(json.loads, (ROOT / "actions.jsonl").read_text().splitlines()))
    by_id = {e["action"]: e for e in events}
    images = load("images.json")
    for name, entry in images.items():
        action = by_id[entry["action"]]
        assert (action["step"], action["game_time_before"]) == (name, entry["tick"])
        path = ROOT / "images" / (name + ".png")
        assert hashlib.sha256(path.read_bytes()).hexdigest() == entry["sha256"]
    assert len(images) == len(list((ROOT / "images").glob("*.png")))
    assert all(e["step"] == "world" for e in events if e.get("error"))
    cmds = [e["request"]["command"] for e in events if e["cmd"] == "command"]
    assert [c for c in cmds if c.startswith("give ")] == [
        "give @s coppermine:iron_mesh 1", "give @s minecraft:cobblestone 4"]
    assert all(c.split()[0] in {"gamerule", "time", "weather", "tp", "fill", "setblock", "clear",
                               "gamemode", "give", "summon", "difficulty", "execute", "data"} for c in cmds)
    assert all(c.startswith(("data get ", "execute unless entity @e[type=item,distance=..48]",
                             "execute as @e[type=item,distance=..48] run data get", "execute if block "))
               for c in cmds if c.startswith(("data ", "execute ")))
    keys = [e["request"]["mapping"] for e in events if e["cmd"] == "key"]
    assert "key.sneak" not in keys and "key.chat" not in keys
    clicks = [a for a in events if a["cmd"] == "mouse" and a["request"]["action"] == "click" and a["step"] != "world"]
    assert {a["screen"] for a in clicks} == {"VillageBoardScreen", "BeltScreen", "CraftingScreen"}
    button, = load("inspect.json")
    assert button["message"] == "Inspect" and button["visible"] and button["active"]
    on_board = [a for a in clicks if a["screen"] == "VillageBoardScreen"]
    assert [a["step"] for a in on_board] == ["slot", "accept-press", "slot", "inspect-once"]
    assert all(a["ok"] and a["handled"] for a in on_board)
    assert all(button[k] <= on_board[-1]["request"][k] < button[k] + button[size]
               for k, size in [("x", "width"), ("y", "height")])
    hits = [a["hit"] for a in load("aim.json") if a["hit"]["id"] == "create:depot"]
    assert [h["face"] for h in hits] == ["north", "up", "up", "up", "up"]
    assert all((h["x"], h["y"], h["z"]) == (7, 80, 9) for h in hits)

    uses = [(e["game_time_before"], e["request"]["action"]) for e in events
            if e["cmd"] == "key" and e["request"]["mapping"] == "key.use"]
    assert [(t, a) for t, a in uses if a in ("down", "up")] == [
        (3646, "down"), (3756, "up"), (4397, "down"), (4508, "up")]
    assert [(t, a) for t, a in uses if t > 5772] == [(6074, "click")]
    crafting = [e["request"] for e in clicks if e["screen"] == "CraftingScreen"]
    assert [(e["x"], e["y"], e["button"]) for e in crafting] == [
        (284, 247, 0), (288, 122, 1), (288, 158, 0), (248, 247, 0),
        (288, 140, 0), (364, 140, 0), (248, 247, 0)]
    messages = (ROOT / "messages.txt").read_text().splitlines()
    assert sum("Pressing house accepted · 2 × Copper Ingot" in m for m in messages) == 1
    audits = load("checks.json")
    assert cmds.count("execute unless entity @e[type=item,distance=..48]") == len(audits)
    copper, sheet = "minecraft:copper_ingot", "create:copper_sheet"
    iron, mesh = "coppermine:iron_mesh", "coppermine:copper_mesh"
    start = {iron: 1, "minecraft:cobblestone": 4}
    post = {mesh: 1, "minecraft:cobblestone": 4}
    gift = {"create:cogwheel": 3}
    finish = {**gift, "coppermine:foldstone_grain": 1, "minecraft:andesite": 1,
              "minecraft:iron_nugget": 1, "coppermine:tin_fines": 1, "coppermine:coal_dust": 1,
              "coppermine:luminous_grit": 1, "create:copper_nugget": 4}
    expected = {
        "initial": (start, {}, None),
        "issued": ({**start, "coppermine:construction_blueprint": 1}, {}, None),
        "preinspect": (start, {}, None),
        "paid": (start, {copper: 2}, None),
        "withdrawn": ({**start, copper: 2}, {}, None),
        "first": ({**start, copper: 2}, {}, None),
        "first-top": ({**start, copper: 1}, {}, copper),
        "one-pressed": ({**start, copper: 1}, {}, sheet),
        "one-collected": ({**start, copper: 1, sheet: 1}, {}, None),
        "second-top": ({**start, sheet: 1}, {}, copper),
        "two-pressed": ({**start, sheet: 1}, {}, sheet),
        "two-collected": ({**start, sheet: 2}, {}, None),
        "crafted": (post, gift, None),
        "before-rinse": (post, gift, None),
        "rinsed": ({mesh: 1}, finish, None),
        "final": ({mesh: 1}, finish, None),
    }
    assert list(audits) == list(expected)
    for name, (items, stock, held) in expected.items():
        lines = audits[name]["lines"]
        assert all(line in messages for line in lines)
        assert sum(line.endswith("Test passed") for line in lines) == 1
        inv, = [line for line in lines if "Dev has the following entity data:" in line]
        if name == "before-rinse":
            assert 'count: 4, Slot: -106b, id: "minecraft:cobblestone"' in inv
        ordinary, belt = inv.split("Slot: 94b,")
        assert 'id: "coppermine:work_belt"' in belt
        found = Counter()
        for count, item in re.findall(r'count: (\d+), Slot: -?\d+b, .*?id: "([\w:]+)"', ordinary):
            found[item] += int(count)
        assert found == items, (name, found)
        rows = re.findall(r'Type: \{count: 1, id: "([\w:]+)"\}, Slot: \d+, Quantity: (\d+)', belt)
        assert len(rows) == belt.count("Quantity:") == len(stock)
        assert {item: int(n) for item, n in rows} == stock, name
        if name not in ("initial", "issued", "before-rinse"):
            block, = [line for line in lines if "7, 80, 9 has the following block data:" in line]
            assert 'id: "create:depot"' in block and "Items: []" in block
            assert ("HeldItem:" in block) == bool(held)
            if held:
                assert f'Item: {{count: 1, id: "{held}"}}' in block, name
    print(len(images), "images verified,", len(audits), "inventory, belt and drop checks passed.")
    print("One board payment, two single-ingot press cycles, one Copper Mesh and one rinse.")


if __name__ == "__main__":
    if not __debug__:
        raise SystemExit("Use Python without -O to enable assertions.")
    verify()
