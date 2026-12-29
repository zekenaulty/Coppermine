"""Refresh the asset census on the exact 0033 release commit using its three downloads."""
from hashlib import sha256
import json
from pathlib import Path
import subprocess
import sys
from zipfile import ZipFile


repo, packs = map(Path, sys.argv[1:])
here = Path(__file__).parent
pinned = "88e181dc5563f3c211fdd163ac29f32ddfa80a6a"
prefix = "coppermine/src/main/resources/assets/coppermine/textures/"
prior = json.loads((here/"coverage.json").read_bytes())
slots = set(sum(prior["new_model_slots"].values(), []))
if len(slots) != 8:
    raise ValueError("Review new shared models")
expected = json.loads((here/"local.json").read_bytes())


def git(*args):
    return subprocess.check_output(["git", "-C", repo, *args], text=True).splitlines()


if git("diff", "--name-only", prior["source"], pinned, "--", prefix.split("textures/")[0]):
    raise ValueError("Inspect the changed asset tree before retaining the shared model list")
result = {"commit": pinned, "shared_model_inputs": sorted(slots), "editions": {}}
for n in ("16", "32", "64"):
    pack = packs/f"Copper-and-Canvas-{n}x-0033.zip"
    if sha256(pack.read_bytes()).hexdigest() != expected[n]["sha256"]:
        raise ValueError(pack)
    with ZipFile(pack) as z:
        entries = set(z.namelist())
    if slots-entries:
        raise ValueError(slots-entries)
    edition = {"shared_inputs_present":len(slots)}
    for kind in ("block", "item", "entity", "gui"):
        files = git("ls-tree", "-r", "--name-only", pinned, "--", prefix+kind)
        paths = {p.split("resources/")[1] for p in files if p.endswith(".png")}
        edition[kind] = {"total":len(paths), "covered":len(paths & entries), "inherited":sorted(paths - entries)}
    result["editions"][n] = edition
print(json.dumps(result, indent=2))
