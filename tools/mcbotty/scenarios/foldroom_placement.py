"""#396. What survives placing a marked Copper Barrel, a restart and a same-site replacement?

Use a fresh one-client disposable loopback pair named door396, Superflat seed 396, player
DoorKeeper. Run place, relaunch the same server and run reopen with the same evidence path.
Each phase stops the server. The shell has no contents. The serial is inert fixture data.
"""
import argparse
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import ui  # noqa: E402
from recovery_save import read_live  # noqa: E402
from recovery_stop import stop_and_verify  # noqa: E402
import world_files  # noqa: E402
from rcon import Rcon, properties  # noqa: E402

PLAYER = "DoorKeeper"
SERVER = Path("runs/qa-server-door396")
CLIENT = Path("runs/qa-client-door396")
SOURCE = "40 -60 40"
SECOND = "44 -60 40"
STAMP = {"Seat": "QA396", "Serial": 71, "Generation": 1}
ITEM = "coppermine:copper_barrel"
BLOCK = "coppermine:tiered_barrel"


def require(condition, message):
    if not condition:
        raise RuntimeError(message)


def read_save(world, step):
    """Only after a successful save-all flush or normal stop. Limit this probe to its one fixture chunk."""
    chunk = world_files.chunk(world / "region", 2, 2)
    entities = world_files.chunk(world / "entities", 2, 2)
    player, = [world_files.read(f) for f in (world / "playerdata").glob("*.dat")]
    stats, = [json.loads(f.read_text())["stats"] for f in (world / "stats").glob("*.json")]
    scores = world_files.read(world / "data" / "scoreboard.dat")["data"].get("PlayerScores", [])
    return dict(label=step, world=world_files.read(world / "level.dat")["Data"]["Time"], chunk=chunk["LastUpdate"],
                stock=player["Inventory"], blocks=chunk.get("block_entities", []),
                uses=stats.get("minecraft:used", {}).get(ITEM, 0), breaks=stats.get("minecraft:mined", {}).get(ITEM, 0),
                scores=[[x["Objective"], x["Score"]] for x in scores if x["Name"] == PLAYER
                        and x["Objective"] in ("nativeUse", "nativeBreak")],
                drops=[x["Item"] for x in (entities or {}).get("Entities", []) if x["id"] == "minecraft:item"])


def check(record):
    """The fixture holds exactly one key or its installed carrier, except during the deliberate copy."""
    step = record["label"]
    stock = [{"Slot": 3, "id": "minecraft:iron_ingot", "count": 13}, {"Slot": 5, "id": "minecraft:iron_axe", "count": 1}]
    issued = step == "issued"
    if issued:
        stock.insert(0, {"Slot": 0, "id": ITEM, "count": 1, "components": {"minecraft:custom_data": STAMP}})
    require(record["stock"] == stock and not record["drops"], f"{step} inventory or loose items changed")
    require(record["uses"] == int(not issued) and record["breaks"] == 0
            and record["scores"] == ([] if issued else [["nativeUse", 1]]), f"{step} unexpected native counters")
    expected = {"issued": [], "copied": [40, 44], "vacant": [44]}.get(step, [40])
    require(sorted(b["x"] for b in record["blocks"]) == expected, f"{step} wrong number or location of carriers")
    for block in record["blocks"]:
        require(block["id"] == BLOCK and (block["y"], block["z"]) == (-60, 40)
                and block["Items"] == [] and block["components"] == {"minecraft:custom_data": STAMP},
                f"{step} unexpected barrel or marker")


def run(phase, evidence):
    require(all((directory / ".mcbotty-disposable").is_file() for directory in (SERVER, CLIENT)),
            "prepare the disposable server and client first")
    props = properties(SERVER)
    require(props["level-name"] == "world" and props["server-ip"] == "127.0.0.1" and props["level-seed"] == "396"
            and props["level-type"].replace("\\", "") == "minecraft:flat", "need the isolated seed 396 flat fixture")
    world = SERVER / "world"
    if phase == "place":
        require(not any((world / "playerdata").glob("*.dat")), "need a world with no previous players")
        evidence.mkdir(parents=True, exist_ok=False)
    else:
        require((evidence / "stopped.json").exists() and not (evidence / "reopened.json").exists(),
                "restart after a successful place phase")
        for step in ("issued", "placed", "stopped"):
            record = json.loads((evidence / f"{step}.json").read_text(encoding="utf-8"))
            require(record["label"] == step, "wrong phase record")
            check(record)
    r = Rcon.for_server(SERVER, timeout=120)
    s = ui.Session(CLIENT, evidence, PLAYER)

    def cmd(command):
        reply = r.command(command)
        with (evidence / "server.jsonl").open("a", encoding="utf-8") as log:
            log.write(json.dumps([command, reply]) + "\n")
        return reply

    def present():
        require(cmd("list").strip().endswith(": " + PLAYER) and s.status()["in_world"],
                "expected only DoorKeeper")

    def save(step, stop=False):
        if stop:
            s.disconnect()
            for _ in range(10):
                if cmd("list").startswith("There are 0 "):
                    break
                time.sleep(1)
            else:
                raise RuntimeError("player still present")
            stop_and_verify(SERVER, r)
            record = read_save(world, step)
        else:
            record = read_live(world, cmd, [s], lambda: read_save(world, step))
        with (evidence / f"{step}.json").open("x", encoding="utf-8") as out:
            json.dump(record, out, indent=2)
        check(record)

    r.wait_ready()
    require(cmd("list").startswith("There are 0 ") and not s.status()["in_world"], "start disconnected")
    s.join_server("127.0.0.1:" + props["server-port"])
    s.wait_for("join", lambda v: v["in_world"] and not v["screen"]["present"] and bool(s.state().get("world")),
               timeout=150)
    present()
    if phase == "place":
        for key, stat in (("nativeUse", "used"), ("nativeBreak", "mined")):
            require("Created new objective" in cmd(f"scoreboard objectives add {key} minecraft.{stat}:coppermine.copper_barrel"),
                    "use a new world")
        for line in ("difficulty peaceful", "gamerule doMobSpawning false", "gamerule doDaylightCycle false",
                     "time set 6000", "weather clear", "tp DoorKeeper 40.5 -60 37.5 0 29", "gamemode survival DoorKeeper",
                     "clear DoorKeeper", "curios clear DoorKeeper", "fill 37 -61 34 47 -61 43 polished_andesite",
                     "fill 37 -60 34 47 -56 43 air",
                     'item replace entity DoorKeeper hotbar.0 with coppermine:copper_barrel[minecraft:custom_data={Seat:"QA396",Serial:71,Generation:1}]',
                     "item replace entity DoorKeeper hotbar.3 with minecraft:iron_ingot 13",
                     "item replace entity DoorKeeper hotbar.5 with minecraft:iron_axe"):
            cmd(line)
        s.act("select", "key", "key.hotbar.1", "click")
        s.frame("01-key", 12)
        target = s.state()["crosshair"]
        require((target["x"], target["y"], target["z"], target["face"]) == (40, -61, 40, "up"), "aim missed")
        save("issued")
        present()
        s.act("place", "key", "key.use", "click")
        s.frame("02-placed", 12)
        save("placed")
        save("stopped", stop=True)
    else:
        s.frame("03-rejoined", 12)
        save("reopened")
        # Move the empty copy back only after documenting that the original site is vacant.
        for line, step in ((f"clone {SOURCE} {SOURCE} {SECOND} replace", "copied"),
                           (f"setblock {SOURCE} air", "vacant"),
                           (f"clone {SECOND} {SECOND} {SOURCE} replace move", "replacement")):
            present()
            reply = cmd(line)
            require(reply.startswith(("Changed the block at ", "Successfully cloned 1 block")), reply)
            save(step)
        present()
        s.wait_for("replacement", lambda _: (s.state().get("crosshair") or {}).get("id") == ITEM, timeout=90)
        s.frame("04-replacement")
        save("final", stop=True)


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("phase", choices=("place", "reopen"))
    cli.add_argument("--evidence", required=True, type=Path)
    args = cli.parse_args()
    run(args.phase, args.evidence)
