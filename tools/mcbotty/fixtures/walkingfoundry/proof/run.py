"""One powered, unmanned job in fresh, private GameTest processes. Run from the checkout root."""
import json
import secrets
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[4]
sys.path.insert(0, str(HERE.parent))
from verify_press import INGOT, PLUG, SHEET, SHORE, check_stock, check_track, digest, packed, require, world_files  # noqa: E402

RECEIPT = "data/walking_pilot_719.dat"
# Parent image, expected pose, receipt phase, physical owner of the sheet.
STAGES = {
    "bend": (None, 4, "PRESSED", "Carrier"),
    "lag": ("bend", 3, "PRESSED", "Carrier"),
    "wait": ("bend", 12, "PRESSED", "Carrier"),
    "land": ("wait", 12, "DELIVERED", "Bent"),
    "split": ("wait", 12, "DELIVERED", "Carrier"),
    "stale": ("land", 12, "PRESSED", "Bent"),
    "away": ("land", 16, "DELIVERED", "Bent"),
    "retry": ("away", 16, "DELIVERED", "Bent"),
}


def stopped(world, stage):
    _, pose, phase, owner = STAGES[stage]
    receipt = world_files.read(world / RECEIPT)["data"]
    for field, value in dict(Version=3, Origin=packed(9, 100, 7), Pose=pose, Steps=pose, X=5, Y=4, Z=5).items():
        require(receipt.get(field) == value, f"{stage}: wrong {field}")
    press = receipt["Press"]
    require(press["Phase"] == phase and press["Bend"] == 1, "wrong route or phase")
    ids = {"Owner": receipt["Owner"], **{role: press[role] for role in (*SHORE, "Carrier")}}
    require(len(set(map(tuple, ids.values()))) == 5, "duplicate identity")
    physical = 4 if stage == "lag" else pose
    members = check_track(world, physical, receipt["Members"], dy=158)
    require(len(members) == 30, "incomplete deck")
    stock = check_stock(world, ids, physical, owner == "Carrier", dy=158, carrier_z=9 if physical == 4 else 11)
    rail, entities = world_files.area(world / "region", (8, 100, 5), (25, 100, 5))
    for x in range(8, 26):
        pos = x, 100, 5
        data = entities[pos]
        if x == 8:
            require(rail[pos] == "create:creative_motor[facing=east]", "wrong source")
        else:
            require(rail[pos].startswith("create:gantry_shaft[facing=east,") and
                    data["Source"] == [x-1, 100, 5], "rail disconnected")
        require(data["Speed"] == -128 and data["Network"]["Id"] == packed(8, 100, 5), "wrong network")
    return dict(stage=stage, pose=physical, receipt_pose=pose, phase=phase, rpm=-128,
                deck=digest(members), ids=digest(ids), **stock)


def check_trace(rows):
    """Check the live frames independently of the declared press and delivery counts."""
    route = [(10, 7), (10, 8), (10, 9), (11, 9), (12, 9), (12, 10), (12, 11)]
    actions = []
    empty, ingot, sheet = "0 minecraft:air", "1 " + INGOT, "1 " + SHEET
    for row in rows:
        require(row["trace"], "missing live observations")
        if row["stage"] in ("lag", "split", "stale"):
            continue  # These copies intentionally disagree with the receipt.
        for line in row["trace"]:
            if line.startswith("refused "):
                continue
            start, blocks, steps, _, bend, phase, _, pos, items = line.split(" | ")
            pose = int(start.split()[-1].split("/")[0])
            require(0 <= pose <= 16 and steps == f"{pose} steps" and blocks == "30 blocks" and bend == "bend", line)
            x, z = route[min(pose, len(route) - 1)]
            require(pos == f"{x+pose}, 101, {z}", line)
            feed, cargo, old, chosen = items.split(" / ")
            require(old == empty and feed == (ingot if phase == "READY" else empty), line)
            require(cargo == dict(READY=empty, INGOT=ingot, DOWN=sheet, PRESSED=sheet, DELIVERED=empty)[phase], line)
            require(chosen == sheet if phase == "DELIVERED" else chosen in (empty, "1 " + PLUG), line)
            if not actions or actions[-1] != (pose, phase):
                actions.append((pose, phase))
    expected = ([(0, "READY")] + [(i, "INGOT") for i in range(3)] + [(2, "DOWN")]
                + [(i, "PRESSED") for i in range(2, 13)] + [(i, "DELIVERED") for i in range(12, 17)])
    require(actions == expected, f"unexpected transitions: {actions}")


def launch(stage, previous, jar):
    rig = ROOT / "runs" / ("qa-server-bend613-" + secrets.token_hex(5))
    rig.mkdir()
    (rig / ".mcbotty-disposable").touch()
    (rig / "bend-stage").write_text(stage)
    (rig / "server.properties").write_text("server-ip=127.0.0.1\n")
    (rig / "mods").mkdir()
    shutil.copyfile(jar, rig / "mods/walkingpilot.jar")
    world = rig / "world"
    parent = STAGES[stage][0]
    if parent:
        shutil.copytree(previous[parent], world)
    # Interrupt the copy between the two durable writes. Never edit either source world.
    if stage == "lag":
        shutil.copyfile(previous["bend"].parent / "receipt-first.dat", world / RECEIPT)
    if stage == "split":
        shutil.copyfile(previous["land"].parent / "receipt-first.dat", world / RECEIPT)
    if stage == "stale":
        shutil.copyfile(previous["wait"] / RECEIPT, world / RECEIPT)
    print(f"{stage} in {rig.name}", file=sys.stderr, flush=True)
    log = rig / "check.log"
    with log.open("w") as stream:
        subprocess.run(["sh", "gradlew", "--offline", "-I", HERE / "rig.gradle", "-Pcoppermine", "-PcopperTests",
                        "-PgameTests=poweredBend613", "-PbendRig=" + rig.name.removeprefix("qa-server-"),
                        "runGameTestServer", "--console=plain"], cwd=ROOT, check=True,
                       stdout=stream, stderr=subprocess.STDOUT)
    text = log.read_text(encoding="utf-8")
    require("Running test batch 'poweredBend613:0' (1 tests)" in text and
            "All 1 required tests passed" in text and "All dimensions are saved" in text and
            "Exception stopping the server" not in text and "Could not save data" not in text,
            f"missing focused pass or failed shutdown in {log}")
    return world, [line[8:] for line in text.splitlines() if line.startswith("BEND613 ")]


def main():
    (ROOT / "runs").mkdir(exist_ok=True)
    subprocess.run(["sh", "gradlew", "--offline", "-Pcoppermine", "-PcopperTests", "compileJava",
                    "prepareGameTestServerRun", "--console=plain"], cwd=ROOT, stdout=sys.stderr, check=True)
    with tempfile.TemporaryDirectory(dir=ROOT / "build") as tmp:
        jar = Path(tmp) / "walkingpilot.jar"
        build = subprocess.check_output([sys.executable, HERE.parent / "build.py", "--proof", "--moddev",
                                         "build/copper-tests/moddev", "--output", jar], cwd=ROOT, text=True)
        previous, rows = {}, []
        for stage in STAGES:
            world, trace = launch(stage, previous, jar)
            row = stopped(world, stage)
            if rows:
                require(all(row[k] == rows[0][k] for k in ("ids", "deck")), "changed holder or deck")
            rows.append(dict(**row, trace=trace))
            previous[stage] = world
        check_trace(rows)
        print(json.dumps(dict(jar_sha256=build.split()[0], checks=rows), indent=2))


if __name__ == "__main__":
    main()
