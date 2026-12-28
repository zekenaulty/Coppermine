"""Optional third control. Inspect an intact independently saved world without any profile edits."""
from hashlib import sha256
from pathlib import Path
import os
import shutil

from carry import S, WHO, s, cmd, tick, snap, test_cursor, record, require, player, recovery_save
import world_files


def digest(folder):
    return {p.relative_to(folder): sha256(p.read_bytes()).hexdigest() for p in folder.rglob("*")
            if p.is_file() and p.name != "session.lock"}


def preserve():
    world = S / "world"
    dest = Path(os.environ["RE"]) / "checkpoint" / "world"
    require(not dest.exists() and not any(p.is_symlink() for p in world.rglob("*")), "fresh QA copy only")
    require(s.name == WHO and test_cursor("*") == 21 and s.screen_class().endswith("ProjectTableScreen"), "21")
    current = player()

    def capture():
        clock = tick()
        require(player() == current, "player changed")
        files = digest(world)
        shutil.copytree(world, dest, ignore=shutil.ignore_patterns("session.lock"))
        require(files == digest(dest) == digest(world), "world changed while copying")
        require(world_files.read(dest / "level.dat")["Data"]["Time"] == clock, "clock")
        entities = [v["Item"] for x in (-1, 0) for z in (-1, 0)
                    for v in (world_files.chunk(dest / "entities", x, z) or {}).get("Entities", [])
                    if v["id"] == "minecraft:item"]
        require(not entities, "prior item entities")
        master = sha256()
        for p in sorted(files):
            master.update(f"{p} {files[p]}\n".encode())
        return dict(tick=clock, files=len(files), sha256=master.hexdigest(), player=current, ground=entities)

    row = recovery_save.read_live(world, cmd, [s], capture)
    require(cmd("tick query").startswith("The game is running normally"), "did not resume")
    require(snap("checkpoint", "resumed")["split"] == [0, 256, 21, 0, 0], "live change")
    record("checkpoint-saved", row)
    print("Checked", row["files"], "files at tick", row["tick"], row["sha256"])


if __name__ == "__main__":
    preserve()
