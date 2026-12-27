"""#396. Run only the disposable, single-site checkpoint experiment. No game or live storage."""
import os
import shutil
import subprocess
import tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[3]
BUILD = ROOT / "build/copper-tests"
MODDEV = BUILD / "moddev"


def run(root):
    (root / ".disposable").write_text("396")
    cp = os.pathsep.join([str(root), str(BUILD / "classes/java/main"), str(MODDEV / "artifacts/*"),
                          *(MODDEV / "gameTestServerLegacyClasspath.txt").read_text().splitlines()])
    subprocess.run(["javac", "-proc:none", "-cp", cp, "-d", root, HERE / "ColdDoor.java"],
                   cwd=root, check=True, timeout=180)
    java = ["java", "-Xmx256m", "-cp", cp, "dev.zythis.coppermine.ColdDoor"]

    def launch(action, *cases, code=0):
        result = subprocess.run([*java, action, *cases], cwd=root, timeout=120, text=True, stdout=subprocess.PIPE)
        print(result.stdout, end="", flush=True)
        if result.returncode != code:
            raise RuntimeError(f"{action} {cases} exited {result.returncode}, expected {code}")
        return result.stdout.splitlines()

    def verify(rows, expected):
        actual = [tuple(row.split()[:2]) for row in rows]
        if actual != expected:
            raise RuntimeError(f"saw {actual}, expected {expected}")

    def clone(src, dst):
        shutil.copytree(root / src, root / dst)

    launch("provision", "seed")
    launch("wrong-generation", "wrong-generation")
    clone("seed", "current")
    verify(launch("first", "current"), [("current", "ADMIT")])
    clone("current", "clean")
    # Competing process must leave the seal untouched. The clean case consumes it afterward.
    with subprocess.Popen([*java, "hold", "clean"], cwd=root, text=True, stdin=subprocess.PIPE,
                          stdout=subprocess.PIPE) as writer:
        try:
            if writer.stdout.readline().strip() != "LOCKED":
                raise RuntimeError("missing lock")
            verify(launch("first", "clean"), [("clean", "BUSY")])
        finally:
            writer.communicate(input="q", timeout=30)
        if writer.returncode:
            raise RuntimeError("writer failed")

    missing = {"no-head": "custody/head", "no-receipt": "world/receipt", "no-event": "custody/event",
               **{"no-" + name: "world/" + name for name in
                  ("owner", "offline", "drops", "chunk", "registry", "payments", "cells", "entrances", "roster", "stock")}}
    for case, name in missing.items():
        clone("current", case)
        (root / case / name).rename(root / case / "held")
    for case, name in (("replay", "world/receipt"), ("old-head", "custody/head")):
        clone("current", case)
        shutil.copyfile(root / "seed" / name, root / case / name)
    clone("current", "torn")
    (root / "torn/world/receipt").write_bytes(b"\x0a\x00")
    changes = ["copy", "stale", "substitute", "conflict", "retire"]
    for case in changes:
        clone("current", case)
        launch(case, case)
    for case in ("before-open", "after-open", "before-receipt", "after-receipt", "after-seal"):
        clone("current", case)
        launch(case, case, code=75)  # Deliberate exit from this standalone child JVM only.

    # Two negative controls for the method itself. An external operator must stop both in practice.
    clone("seed", "all-rolled-back")
    clone("current", "unwritable")
    disputed = root / "unwritable/world/receipt"
    disputed.rename(root / "unwritable/held")
    verify(launch("unwritable", "unwritable"), [("unwritable", "EXTERNAL")])
    (root / "unwritable/held").rename(disputed)
    holds = [*missing, "wrong-generation", "replay", "old-head", "torn", *changes,
             "after-open", "before-receipt", "after-receipt"]
    controls = ["clean", "before-open", "after-seal", "all-rolled-back", "unwritable"]
    expected = [(case, "HOLD") for case in holds] + [(case, "ADMIT") for case in controls]
    cases = [*holds, *controls]

    # Read the simulated files independently. Never count the contents of an absent file as zero.
    def inventory():
        return {(case, entry.name): entry.read_bytes() for case in cases
                for entry in (root / case / "world").iterdir() if entry.name != "receipt"}

    for index, phase in enumerate(("first", "second")):
        print("restart", phase, flush=True)
        before = inventory()
        rows = launch(phase, *cases)
        verify(rows, expected)
        if inventory() != before:
            raise RuntimeError("world or carrier changed")
        epochs = [int(row.split()[2].split("=")[1]) for row in rows]
        if epochs != [0] * len(holds) + [n + index for n in (2, 2, 3, 1, 2)]:
            raise RuntimeError(f"bad custody epochs {epochs}")
        if phase == "first":
            # Even an exact old file returning cannot reverse a recorded hold.
            for case, name in missing.items():
                if case != "no-head":
                    (root / case / "held").rename(root / case / name)
    print("Observed both limits. No live admission or tickets.")


if __name__ == "__main__":
    with tempfile.TemporaryDirectory(prefix="checkpoint396-", dir=ROOT / ".local") as work:
        run(Path(work))
