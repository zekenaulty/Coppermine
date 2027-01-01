"""Run from a clean evidence branch with Java 21, populated Gradle cache and an accepted QA EULA."""
import argparse
import hashlib
import json
from pathlib import Path
import shutil
import socket
import struct
import subprocess as sp
import sys
import tempfile
import uuid

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
BASE = "60ed23fbe1c68c3d033170e9acf91a3843db18a1"
PACKAGE = Path("java/dev/zythis/coppermine")
STAGE = "coppermine:mill_gear_stage"
GRADLE = ["bash", "./gradlew", "--offline", "--project-cache-dir", ".gradle/copper-tests",
          "-Pcoppermine", "-PcopperTests", "--console=plain"]
PHASES = ("install", "return", "clean", "rollback")


def require(ok, why):
    if not ok:
        raise ValueError("HOLD " + why)


def digest(data):
    return hashlib.sha256(data).hexdigest()


def git(*args):
    return sp.check_output(["git", *args], cwd=ROOT, text=True).strip()


def overlay(tree):
    src = tree / "coppermine/src"
    java = src / "testmod" / PACKAGE / "GiftWitness638.java"
    require(not java.exists(), "existing overlay")
    shutil.copyfile(HERE / java.name, java)
    edit = src / "main" / PACKAGE / "ConduitHardwareEdit.java"
    original = edit.read_text()
    write = "inventory.items.set(slot, remaining == 0 ? ItemStack.EMPTY : part.copyWithCount(remaining));"
    host = "node.hardwareChanged(next);"
    indent = "\n            "
    hook = "GiftWitness638.observe"
    old = indent.join((write, host))
    new = indent.join((
        hook + '("before", inventory, slot, null, node, key, action);',
        "var displaced638 = " + write,
        hook + '("slot", inventory, slot, displaced638, node, key, action);',
        host,
        hook + '("host", inventory, slot, null, node, key, action);',
    ))
    require(original.count(old) == 1, "exchange drift")
    edit.write_text(original.replace(old, new))
    return {p.name: digest(p.read_bytes()) for p in (java, edit)}


def prepare(tree, eula):
    # Reserve distinct ephemeral ports during preparation. RCON is disabled before any JVM starts.
    with socket.socket() as game, socket.socket() as rcon:
        for endpoint in (game, rcon):
            endpoint.bind(("127.0.0.1", 0))
        sp.run([sys.executable, "-B", "tools/mcbotty/coppermine_client.py", "prepare-server",
                "gift638", "--eula-file", str(eula), "--seed", "638178", "--level-type", "minecraft:flat",
                "--port", str(game.getsockname()[1]), "--rcon-port", str(rcon.getsockname()[1])],
               check=True, cwd=tree)
    home = tree / "runs/coppermine-qa-server"
    (tree / "runs/qa-server-gift638").rename(home)
    props = home / "server.properties"
    lines = [line for line in props.read_text().splitlines() if not line.startswith(("rcon.", "enable-rcon="))]
    require("server-ip=127.0.0.1" in lines and "level-name=world" in lines, "server defaults changed")
    props.write_text("\n".join(lines + ["enable-rcon=false", "white-list=true", ""]))
    return home


def chunk_digest(region, x, z):
    # Hash just the addressed on-disk chunk record, separate from unrelated region writes.
    with (region / f"r.{x >> 5}.{z >> 5}.mca").open("rb") as f:
        f.seek(4 * ((x & 31) + 32 * (z & 31)))
        location = int.from_bytes(f.read(4), "big")
        require(location >> 8 >= 2, "missing record")
        f.seek(4096 * (location >> 8))
        length = int.from_bytes(f.read(4), "big")
        require(1 < length <= 4096 * (location & 255) - 4, "length")
        data = f.read(length)
        require(len(data) == length, "short record")
        return digest(data)


def bag(file, owner, stage_count, guard):
    import world_files
    player = world_files.read(file)
    require(player["UUID"] == list(struct.unpack(">4i", uuid.UUID(owner).bytes)), "actor")
    slots = player["Inventory"]
    require(len(slots) == 2, "surrounding stock")
    spare, = [s for s in slots if s["id"] == STAGE]
    other, = [s for s in slots if s["id"] != STAGE]
    require(not spare.get("components") and spare.get("count", 1) == stage_count
            and 0 <= spare["Slot"] < 36 and spare["Slot"] != other["Slot"], "stage")
    require((other["Slot"], other["id"], other.get("count", 1)) == guard
            and not other.get("components"), "neighbor changed")
    return dict(sha256=digest(file.read_bytes()), slots=slots, slot=spare["Slot"])


def stopped(world, case, pos, people, expected):
    import world_files
    x, y, z = pos
    region = world / "region"
    chunk = world_files.chunk(region, x >> 4, z >> 4)
    require((chunk["xPos"], chunk["zPos"]) == (x >> 4, z >> 4), "chunk")
    host, = [b for b in chunk["block_entities"] if (b["x"], b["y"], b["z"]) == tuple(pos)]
    require(host["id"] == "coppermine:copperline_conduit", "host")
    n = expected[1]
    require(host.get("ExtractionStages", {}) == ({"north": [0]*3 + [1] + [0]*29} if n else {}), "ledger")
    paths = {p.stem: p for p in (world / "playerdata").glob("*.dat")}
    require(set(paths) == set(people), "roster")
    maker, buddy = people
    return dict(maker=bag(paths[maker], maker, 2, (12, "minecraft:iron_nugget", 11)),
                buddy=bag(paths[buddy], buddy, expected[0], (14, "minecraft:gold_nugget", 17)),
                host=dict(sha256=chunk_digest(region, x >> 4, z >> 4), pos=pos, installed=n,
                          last_update=chunk["LastUpdate"]), generation=case)


def verify(trace, phase, ids, pos, slot):
    boot, *lines = trace
    require(boot[:5] == ["boot", phase, *ids] and len(boot) == 10 and list(map(int, boot[5:8])) == pos, "boot")
    maker, buddy = ids[1:]
    shapes = {
        "install": "stock signal stock station before slot host stock end",
        "return": "stock full station stock before slot host race stock end",
        "clean": "stock end", "rollback": "stock end",
    }
    require([r[0] for r in lines] == shapes[phase].split() and lines[-1] == ["end", phase], "incomplete trial")
    if phase in ("clean", "rollback"):
        require(lines[0] == ["stock", phase, "2", "2" if phase == "clean" else "1", "0"], "cold stock")
        return
    installing = phase == "install"
    action = "INSTALL" if installing else "RECOVER"
    before, after = (2, 1) if installing else (1, 2)
    station, = [r for r in lines if r[0] == "station"]
    require(station[1:3] == [action, buddy if installing else maker] and int(station[3]) != 0
            and station[4:] == [str(2-before), "READY"], "second requester")
    if installing:
        require(lines[1] == ["signal", "UNAVAILABLE", "STALE"], "signal")
    else:
        require(lines[1] == ["full", "NO_SPACE", "STALE"]
                and lines[7][2:] == ["CHANGED", "STALE", "STALE", "0", "1"], "competing claims")
    stock = [r[1:] for r in lines if r[0] == "stock"]
    labels = ("gift", "denied", "installed") if installing else ("restart", "both-ready", "returned")
    require(stock == [[label, "2", str(n), str(2-n)] for label, n in zip(labels, (before, before, after))],
            "stock sequence")
    rows = lines[4:7]
    revision = int(rows[0][14])
    for i, row in enumerate(rows):
        require(row == [("before", "slot", "host")[i], action, buddy, str(slot), str(before if i == 0 else after),
                        str(before) if i == 1 else "-", "minecraft:overworld", *map(str, pos), "north", "ITEM", "3",
                        str(2 - (before if i < 2 else after)), str(revision + (i == 2)), "true", "true"], "write mismatch")


def wrong_recipient_control(trace, ids, pos, slot):
    # Perturb the observed destination in a copy of a real trace, leaving both cold files untouched.
    wrong = [row.copy() for row in trace]
    for row in wrong:
        if row[0] in ("before", "slot", "host"):
            row[2] = ids[1]
    try:
        verify(wrong, "return", ids, pos, slot)
    except ValueError as error:
        require(str(error) == "HOLD write mismatch", "unrelated control failure")
        return str(error)
    raise ValueError("HOLD reader accepted a different recipient")


def run(eula, output):
    # All game sources come from the fixed base. No writes to the checkout or an existing world.
    require(git("status", "--porcelain", "--untracked-files=all", "--", str(HERE)) == "", "dirty evidence")
    pin = git("rev-parse", "HEAD")
    require(git("merge-base", BASE, pin) == BASE, "wrong base")
    changed = git("diff", "--name-only", BASE, pin).splitlines()
    require(changed and all(p.startswith("docs/evidence/conduit-witness-638/") for p in changed), "unexpected delta")
    output.mkdir(mode=0o700)
    tree = Path(tempfile.mkdtemp(prefix="archive-", dir=output))
    with sp.Popen(["git", "archive", BASE], cwd=ROOT, stdout=sp.PIPE) as archive:
        sp.run(["tar", "-xf", "-", "-C", tree], stdin=archive.stdout, check=True)
        require(archive.wait() == 0, "archive")
    sys.path.insert(0, str(tree / "tools/mcbotty"))
    ids = [str(uuid.uuid4()) for _ in range(3)]
    receipts = {"base": BASE, "evidence": pin, "ids": ids, "overlay": overlay(tree)}
    home = prepare(tree, eula)
    world = home / "world"
    with (output / "compile.log").open("xb") as log:
        sp.run([*GRADLE, "compileJava"], cwd=tree, stdout=log, stderr=sp.STDOUT, check=True)
    pos = slot = None
    boots = set()
    generations = {}
    for phase in PHASES:
        require(not world.exists(), "old world")
        if phase != "install":
            parent = "install" if phase == "return" else "return"
            shutil.copytree(output / parent, world)
            expected = (1, 1) if parent == "install" else (2, 0)
            require(stopped(world, parent, pos, ids[1:], expected) == generations[parent], "copy mismatch")
            if phase == "rollback":
                # Only this disposable copy is mixed. No edits, replay, refund or retry on either original.
                player = Path("playerdata", ids[2] + ".dat")
                shutil.copyfile(output / "install" / player, world / player)
                mixed = stopped(world, phase, pos, ids[1:], (1, 0))
                require(mixed == dict(generations["return"], generation=phase,
                                      buddy=generations["install"]["buddy"]), "rollback not isolated")
                receipts["mixed_input"] = mixed
        (home / "gift638.request").write_text(" ".join([phase, *ids]))
        with (output / (phase + ".log")).open("xb") as log:
            with sp.Popen([*GRADLE, "runServer"], cwd=tree, stdin=sp.PIPE, stdout=log, stderr=sp.STDOUT) as server:
                try:
                    result = server.wait(timeout=900)
                except sp.TimeoutExpired:
                    server.communicate(input=b"stop\n")
                    raise
                require(result == 0, "server failed, see " + phase + ".log")
        rows = [line.split("\t") for line in (home / (phase + ".tsv")).read_text().splitlines()]
        if pos is None:
            pos = list(map(int, rows[0][5:8]))
        require(rows[0][-1] not in boots, "boot reused")
        boots.add(rows[0][-1])
        world.rename(output / phase)
        expected = {"install": (1, 1), "return": (2, 0), "clean": (2, 0), "rollback": (1, 0)}[phase]
        snapshot = stopped(output / phase, phase, pos, ids[1:], expected)
        generations[phase] = snapshot
        if slot is None:
            slot = snapshot["buddy"]["slot"]
        require(snapshot["buddy"]["slot"] == slot, "changed destination")
        verify(rows, phase, ids, pos, slot)
        if phase == "return":
            receipts["changed_recipient_control"] = wrong_recipient_control(rows, ids, pos, slot)
        if phase != "install":
            require(snapshot["maker"]["slots"] == generations["install"]["maker"]["slots"], "maker changed")
        if phase in ("clean", "rollback"):
            source = generations["return"] if phase == "clean" else receipts["mixed_input"]
            require(all(snapshot[k] == source[k] for k in ("maker", "buddy")), "cold player changed")
        receipts[phase] = {"trace": rows, "stopped": snapshot}
        if phase in ("install", "return"):
            receipts[phase]["operation"] = ids[0] + "/" + phase
        if phase == "return":
            receipts[phase]["installation"] = receipts["install"]["operation"]
            receipts[phase]["opening"] = generations["install"]
        with (output / (phase + ".json")).open("x") as file:
            json.dump(receipts[phase], file, indent=2)
        print(phase, "verified", expected, flush=True)
    a, b = generations["install"], generations["return"]
    require(all(a[k]["sha256"] != b[k]["sha256"] for k in ("buddy", "host")), "no distinct checkpoints")
    # Hold even if all other counts look plausible. Do not infer a receipt from the final balance.
    receipts["verdict"] = {"clean": "consistent in this run", "rollback": "HOLD"}
    with (output / "witness.json").open("x") as file:
        json.dump(receipts, file, indent=2)
    print(receipts["verdict"])


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--eula-file", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path, help="new private directory, outside checkout")
    options = parser.parse_args()
    destination = options.output.resolve()
    require(not destination.is_relative_to(ROOT) and not destination.exists(), "use a fresh sibling directory")
    run(options.eula_file.resolve(strict=True), destination)
