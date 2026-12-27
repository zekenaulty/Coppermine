"""Compile a QA-only server probe. Run after prepareServerRun for the isolated hall396 fixture."""
import os
import shutil
import subprocess
import tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[3]
SERVER = ROOT / "runs/qa-server-hall396"
SOURCE = Path("coppermine/src/main/java/dev/zythis/coppermine")
FILES = ("FoldRoomRegistry.java", "FoldRoomData.java", "FoldRoomPlacement.java", "FoldRoomLatch.java",
         "FoldRoomLoading.java")
CLASSPATH = ROOT / "build/copper-play/moddev/serverLegacyClasspath.txt"


def stage():
    target = SERVER / "mods" / "stopprobe.jar"
    marker = SERVER / ".stopprobe"
    if (not (SERVER / ".mcbotty-disposable").is_file() or SERVER.resolve() != SERVER
            or target.parent.is_symlink() or target.is_symlink() or marker.is_symlink()
            or (SERVER / ".mcbotty-disposable").is_symlink() or (SERVER / "server.properties").is_symlink()):
        raise SystemExit("prepare the disposable server first")
    if "server-ip=127.0.0.1" not in (SERVER / "server.properties").read_text().splitlines():
        raise SystemExit("expected loopback")
    if not CLASSPATH.is_file():
        raise SystemExit("run prepareServerRun for hall396 first")
    staged = ROOT / ".local/mcbotty/build-tree" / SOURCE
    if any((staged / name).read_bytes() != (ROOT / SOURCE / name).read_bytes() for name in FILES):
        raise SystemExit("probe sources differ from the staged build")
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
            '[[mods]]\nmodId="stopprobe"\nversion="1"\ndisplayName="Disposable stop probe"\n')
        # Isolate the planner, latch and registry types from the release module.
        units = []
        for name in FILES:
            local = build / name
            local.write_text((staged / name).read_text().replace("dev.zythis.coppermine", "stopprobe"))
            units.append(local)
        subprocess.run(["javac", "-proc:none", "-cp", os.pathsep.join(cp), "-d", out,
                        *units, HERE / "StopProbe.java"], check=True)
        subprocess.run(["jar", "cf", build / target.name, "-C", out, "."], check=True)
        shutil.copyfile(build / target.name, target)
    marker.write_text("hall396\n")
    print(target)


if __name__ == "__main__":
    stage()
