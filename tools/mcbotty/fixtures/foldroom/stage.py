"""Compile a QA-only server probe. Run after prepareServerRun for the isolated nest396 fixture."""
import os
import shutil
import subprocess
import tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[3]
SERVER = ROOT / "runs/qa-server-nest396"
PLANNER = ROOT / "coppermine/src/main/java/dev/zythis/coppermine/FoldRoomLoading.java"
CLASSPATH = ROOT / "build/copper-play/moddev/serverLegacyClasspath.txt"


def stage():
    if not (SERVER / ".mcbotty-disposable").is_file() or SERVER.is_symlink():
        raise SystemExit("prepare the disposable server first")
    if "server-ip=127.0.0.1" not in (SERVER / "server.properties").read_text().splitlines():
        raise SystemExit("expected loopback")
    if not CLASSPATH.is_file():
        raise SystemExit("run prepareServerRun for nest396 first")
    staged = ROOT / ".local/mcbotty/build-tree" / PLANNER.relative_to(ROOT)
    if staged.read_bytes() != PLANNER.read_bytes():
        raise SystemExit("probe planner differs from the staged source")
    target = SERVER / "mods" / "foldprobe.jar"
    target.parent.mkdir(exist_ok=True)
    cp = [str(ROOT / ".local/mcbotty/build-tree/build/copper-release/moddev/artifacts/*"),
          str(ROOT / ".local/mod-cache/coppermine/*"), *CLASSPATH.read_text().splitlines()]
    with tempfile.TemporaryDirectory(dir=ROOT / ".local") as tmp:
        build = Path(tmp)
        out = build / "classes"
        meta = out / "META-INF"
        meta.mkdir(parents=True)
        (meta / "neoforge.mods.toml").write_text(
            'modLoader="javafml"\nloaderVersion="[4,)"\nlicense="All Rights Reserved"\n'
            '[[mods]]\nmodId="foldprobe"\nversion="1"\ndisplayName="Disposable room loading probe"\n')
        # Compile the actual planner in an isolated package to avoid sharing a module with the release.
        local = build / PLANNER.name
        local.write_text(PLANNER.read_text().replace("package dev.zythis.coppermine;", "package foldprobe;"))
        subprocess.run(["javac", "-proc:none", "-cp", os.pathsep.join(cp), "-d", out,
                        local, HERE / "FoldProbe.java", HERE / "DrainTrace.java"], check=True)
        subprocess.run(["jar", "cf", build / target.name, "-C", out, "."], check=True)
        shutil.copyfile(build / target.name, target)
    (SERVER / ".foldprobe").write_text("nest396\n")
    print(target)


if __name__ == "__main__":
    stage()
