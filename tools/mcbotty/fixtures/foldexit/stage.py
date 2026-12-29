"""Stage the #396 test pilot into a private McBotty server. No production registrations."""
import os
import shutil
import subprocess
import tempfile
import uuid
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[3]
SERVER = ROOT / "runs/qa-server-escape396"
SOURCE = ROOT / "coppermine/src/testmod/java/dev/zythis/coppermine/FoldRoomExit.java"


def stage():
    target = SERVER / "mods" / "exitprobe.jar"
    marker = SERVER / ".exitprobe"
    for path in (SERVER / ".mcbotty-disposable", SERVER / "server.properties"):
        if path.resolve() != path or not path.is_file():
            raise SystemExit("Prepare the disposable server first")
    if "server-ip=127.0.0.1" not in (SERVER / "server.properties").read_text().splitlines():
        raise SystemExit("Expected loopback")
    if target.resolve() != target or marker.is_symlink() or marker.exists() or target.exists():
        raise SystemExit("Refusing to replace a staged probe")
    cp = [str(ROOT / "build/copper-tests/moddev/artifacts/*"), str(ROOT / ".local/mod-cache/coppermine/*"),
          *(ROOT / "build/copper-play/moddev/serverLegacyClasspath.txt").read_text().splitlines()]
    with tempfile.TemporaryDirectory(dir=ROOT / ".local") as tmp:
        build = Path(tmp)
        out = build / "classes"
        meta = out / "META-INF"
        meta.mkdir(parents=True)
        (meta / "neoforge.mods.toml").write_text(
            'modLoader="javafml"\nloaderVersion="[4,)"\nlicense="All Rights Reserved"\n'
            '[[mods]]\nmodId="exitprobe"\nversion="1"\ndisplayName="Disposable exit probe"\n')
        local = build / SOURCE.name
        local.write_text(SOURCE.read_text().replace("package dev.zythis.coppermine;", "package exitprobe;"))
        subprocess.run(["javac", "-proc:none", "-cp", os.pathsep.join(cp), "-d", out, local,
                        HERE / "ExitProbe.java"], check=True)
        subprocess.run(["jar", "cf", build / target.name, "-C", out, "."], check=True)
        target.parent.mkdir(exist_ok=True)
        shutil.copyfile(build / target.name, target)
    marker.write_text(str(uuid.uuid4()) + "\n")
    print(target)


if __name__ == "__main__":
    stage()
