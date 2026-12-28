"""Build the read-only #232 QA witness from this checkout's prepared McBotty artifacts."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import subprocess
import tempfile
import zipfile

HERE = Path(__file__).resolve().parent
META = b"""modLoader="javafml"
loaderVersion="[4,)"
license="All Rights Reserved"
[[mods]]
modId="cliptrace232"
version="1"
displayName="Disposable Explorer chunk witness"
"""


def entry(name):
    info = zipfile.ZipInfo(name)
    info.create_system = 3
    return info


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    dest = parser.parse_args().output
    if dest.suffix != ".jar" or dest.exists():
        parser.error("Choose a new .jar path")
    version = json.loads(Path("pack.lock.json").read_bytes())["neoforge"]
    artifacts = Path(".local/mcbotty/build-tree/build/copper-release/moddev/artifacts")
    cp = [str(artifacts / f"neoforge-{version}.jar")]
    legacy = Path("build/copper-play/moddev/serverLegacyClasspath.txt").read_text().splitlines()
    cp.extend(p for p in legacy if not p.endswith("-client-extra-aka-minecraft-resources.jar"))
    if not all(Path(p).is_file() for p in cp):
        parser.error("Rebuild the pinned McBotty jar and prepareServerRun first")
    javac = Path(os.environ["JAVA_HOME"]) / "bin/javac" if os.environ.get("JAVA_HOME") else "javac"
    with tempfile.TemporaryDirectory(dir=dest.parent) as tmp:
        out = Path(tmp)
        subprocess.run([javac, "--release", "21", "-proc:none", "-encoding", "UTF-8", "-cp",
                        os.pathsep.join(cp), "-d", out, HERE / "ClipTrace.java", HERE / "ClientTrace.java"], check=True)
        with zipfile.ZipFile(dest, "x") as archive:
            archive.writestr(entry("META-INF/neoforge.mods.toml"), META)
            for file in sorted(out.rglob("*.class")):
                archive.writestr(entry(file.relative_to(out).as_posix()), file.read_bytes())
    print(hashlib.sha256(dest.read_bytes()).hexdigest(), dest)


if __name__ == "__main__":
    main()
