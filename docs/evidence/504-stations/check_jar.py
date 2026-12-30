"""Verify the eight approved assets in an actual mod JAR under each stock Test 0033 pack."""
import hashlib
import json
from pathlib import Path
import sys
from zipfile import ZipFile


def check(old, current, folder):
    expected = json.loads(Path(__file__).with_name("verify.json").read_text())
    prefix = "assets/coppermine/textures/gui/station/"
    changed = {prefix+key+".png": pins for key, pins in expected["plates"].items()}
    with ZipFile(current) as jar, ZipFile(old) as previous:
        paths = [p for p in jar.namelist() if p.startswith(prefix) and p.endswith(".png")]
        assert len(paths) == len(set(paths)) == 27
        assert set(changed) <= set(paths)
        for name in paths:
            before, after = previous.read(name), jar.read(name)
            assert name+".mcmeta" not in jar.namelist()
            if name in changed:
                assert hashlib.sha256(before).hexdigest() == changed[name]["source"], name
                assert hashlib.sha256(after).hexdigest() == changed[name]["output"], name
            else:
                assert after == before, name
        print("Approved 8/8, other 19 unchanged")
    for tier, info in expected["packs"].items():
        pack = folder / f"Copper-and-Canvas-{tier}x-0033.zip"
        with pack.open("rb") as stream:
            assert hashlib.file_digest(stream, "sha256").hexdigest() == info["stock"]
        with ZipFile(pack) as archive:
            assert not any(p.startswith(prefix) for p in archive.namelist())
        print(tier+"x inherits all 27 station assets")


if __name__ == "__main__":
    check(*map(Path, sys.argv[1:]))
