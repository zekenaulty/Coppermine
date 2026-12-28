"""Build the #775 server-only comparison outside any mod source tree, with the f250s QA classpath."""
import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import zipfile

root = Path(__file__).resolve().parent
out = Path(sys.argv[1]).absolute()
if out.suffix != ".jar" or out.exists():
    raise ValueError("choose a fresh .jar")
digest = "5c51af12f16b7b186615b9704003cd7049649213acb80093075ba37584577baf"
mod = Path(".local/play-runtime", digest, "coppermine-0.41.0.jar")
if hashlib.sha256(mod.read_bytes()).hexdigest() != digest:
    raise ValueError("expected the #484 QA build")
env = Path("build/copper-play/moddev")
cp = [str(env / "artifacts/neoforge-21.1.268.jar"), str(mod)]
cp += [p for p in (env / "serverLegacyClasspath.txt").read_text().splitlines()
       if not p.endswith("-client-extra-aka-minecraft-resources.jar")]
meta = """modLoader="javafml"
loaderVersion="[4,)"
license="All Rights Reserved"
[[mods]]
modId="pickuptrial"
version="1"
displayName="Disposable pickup comparison"
[[mixins]]
config="pickuptrial.mixins.json"
"""
config = {"required": True, "minVersion": "0.8", "package": "qa.pickup.mixin", "compatibilityLevel": "JAVA_21",
          "mixins": ["PickupTrial"], "injectors": {"defaultRequire": 1}}
with tempfile.TemporaryDirectory(dir=out.parent) as temp:
    classes = Path(temp)
    subprocess.run(["javac", "-proc:none", "--release", "21", "-cp", os.pathsep.join(cp),
                    "-d", classes, root / "Fixture.java", root / "PickupTrial.java"], check=True)
    with zipfile.ZipFile(out, "x") as jar:
        jar.writestr(zipfile.ZipInfo("META-INF/neoforge.mods.toml"), meta)
        jar.writestr(zipfile.ZipInfo("pickuptrial.mixins.json"), json.dumps(config))
        for p in sorted(classes.rglob("*.class")):
            jar.writestr(zipfile.ZipInfo(p.relative_to(classes).as_posix()), p.read_bytes())
print(hashlib.sha256(out.read_bytes()).hexdigest())
