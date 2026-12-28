"""Compile a QA-only server probe. Run after prepareServerRun for the isolated transfer396 fixture."""
import os
import shutil
import subprocess
import tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[3]
SERVER = ROOT / "runs/qa-server-transfer396"
SOURCE = Path("coppermine/src/main/java/dev/zythis/coppermine")
FILES = ("FoldRoomRegistry.java", "FoldRoomData.java", "FoldRoomPlacement.java", "FoldRoomInput.java",
         "FoldRoomLoading.java")
CLASSPATH = ROOT / "build/copper-play/moddev/serverLegacyClasspath.txt"


def stage():
    target = SERVER / "mods" / "transferprobe.jar"
    marker = SERVER / ".transferprobe"
    if (not (SERVER / ".mcbotty-disposable").is_file() or SERVER.resolve() != SERVER
            or target.parent.is_symlink() or target.is_symlink() or marker.is_symlink()
            or (SERVER / ".mcbotty-disposable").is_symlink() or (SERVER / "server.properties").is_symlink()):
        raise SystemExit("prepare the disposable server first")
    if "server-ip=127.0.0.1" not in (SERVER / "server.properties").read_text().splitlines():
        raise SystemExit("expected loopback")
    if not CLASSPATH.is_file():
        raise SystemExit("run prepareServerRun for transfer396 first")
    staged = ROOT / ".local/mcbotty/build-tree"
    sources = [SOURCE / name for name in FILES]
    sources.append(Path("coppermine/src/testmod/java/dev/zythis/coppermine/RoomBindingStore.java"))
    if any((staged / path).read_bytes() != (ROOT / path).read_bytes() for path in sources):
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
            '[[mods]]\nmodId="transferprobe"\nversion="1"\ndisplayName="Disposable transfer probe"\n')
        # Isolate the dormant receiver and simulated store from the release module.
        units = []
        for path in sources:
            local = build / path.name
            local.write_text((staged / path).read_text().replace("dev.zythis.coppermine", "transferprobe"))
            units.append(local)
        subprocess.run(["javac", "-proc:none", "-cp", os.pathsep.join(cp), "-d", out,
                        *units, HERE / "TransferProbe.java", HERE / "PartyTrial.java"], check=True)
        subprocess.run(["jar", "cf", build / target.name, "-C", out, "."], check=True)
        shutil.copyfile(build / target.name, target)
    marker.write_text("transfer396\n")
    print(target)


if __name__ == "__main__":
    stage()
