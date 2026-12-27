"""Compile a QA-only server probe. Run after prepareServerRun for the isolated witness396 fixture."""
import os
import shutil
import subprocess
import tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[3]
SERVER = ROOT / "runs/qa-server-witness396"
CLASSPATH = ROOT / "build/copper-play/moddev/serverLegacyClasspath.txt"


def stage():
    target = SERVER / "mods" / "doorprobe.jar"
    marker = SERVER / ".doorprobe"
    if (not (SERVER / ".mcbotty-disposable").is_file() or SERVER.resolve() != SERVER
            or target.parent.is_symlink() or target.is_symlink() or marker.is_symlink()
            or (SERVER / ".mcbotty-disposable").is_symlink() or (SERVER / "server.properties").is_symlink()):
        raise SystemExit("prepare the disposable server first")
    if "server-ip=127.0.0.1" not in (SERVER / "server.properties").read_text().splitlines():
        raise SystemExit("expected loopback")
    if not CLASSPATH.is_file():
        raise SystemExit("run prepareServerRun for witness396 first")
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
            '[[mods]]\nmodId="doorprobe"\nversion="1"\ndisplayName="Disposable installation witness"\n')
        subprocess.run(["javac", "-proc:none", "-cp", os.pathsep.join(cp), "-d", out,
                        HERE / "DoorProbe.java"], check=True)
        subprocess.run(["jar", "cf", build / target.name, "-C", out, "."], check=True)
        shutil.copyfile(build / target.name, target)
    marker.write_text("witness396\n")
    print(target)


if __name__ == "__main__":
    stage()
