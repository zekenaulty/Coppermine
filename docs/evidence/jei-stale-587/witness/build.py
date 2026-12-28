"""Build the #587 server observer from the prepared McBotty checkout and local caches."""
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
modId="jeitrace587"
version="1"
displayName="Disposable JEI receipt witness"
[[mixins]]
config="jeitrace587.mixins.json"
"""
MIXINS = b"""{
  "required": true, "minVersion": "0.8", "compatibilityLevel": "JAVA_21",
  "package": "jeitrace587.mixin", "server": ["ReceiptMixin"]
}
"""


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    dest = parser.parse_args().output.resolve()
    if dest.suffix != ".jar" or dest.exists():
        parser.error("Choose a new .jar path")
    version = json.loads(Path("pack.lock.json").read_bytes())["neoforge"]
    artifacts = Path(".local/mcbotty/build-tree/build/copper-release/moddev/artifacts")
    legacy = Path("build/copper-play/moddev/serverLegacyClasspath.txt").read_text().splitlines()
    cache = next(parent for p in legacy for parent in Path(p).parents if parent.name == "files-2.1")
    extra, = cache.glob("io.github.llamalad7/mixinextras-neoforge/0.5.5/*/mixinextras-neoforge-0.5.5.jar")
    cp = [artifacts / f"neoforge-{version}.jar", extra,
          Path(".local/mod-cache/coppermine/jei-1.21.1-neoforge-19.76.1.484.jar")]
    cp.extend(Path(p) for p in legacy if not p.endswith("-client-extra-aka-minecraft-resources.jar"))
    if not all(p.is_file() for p in cp):
        parser.error("Missing pinned McBotty build, JEI cache or prepared server classpath")
    javac = Path(os.environ["JAVA_HOME"]) / "bin/javac" if os.environ.get("JAVA_HOME") else "javac"
    with tempfile.TemporaryDirectory(dir=dest.parent) as tmp:
        subprocess.run([javac, "-J-XX:-UsePerfData", f"-J-Djava.io.tmpdir={tmp}",
                        "--release", "21", "-proc:none", "-encoding", "UTF-8",
                        "-cp", os.pathsep.join(map(str, cp)), "-d", tmp,
                        HERE / "Witness.java", HERE / "ReceiptMixin.java"], check=True)
        with zipfile.ZipFile(dest, "x") as archive:
            archive.writestr(zipfile.ZipInfo("META-INF/neoforge.mods.toml"), META)
            archive.writestr(zipfile.ZipInfo("jeitrace587.mixins.json"), MIXINS)
            for file in sorted(Path(tmp).rglob("*.class")):
                archive.writestr(zipfile.ZipInfo(file.relative_to(tmp).as_posix()), file.read_bytes())
    print(hashlib.sha256(dest.read_bytes()).hexdigest(), dest)


if __name__ == "__main__":
    main()
