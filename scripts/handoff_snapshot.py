"""Build or verify a local Coppermine maintainer snapshot. No game processes or saves are opened."""
import argparse
import hashlib
import json
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
INDEX = "HANDOFF-CONTENTS.json"
ROOT_FILES = ("ANTIGRAVITY-HANDOFF.md", "README.md", "Play Coppermine.cmd", "Play Copperline.cmd", "Coppermine Textures.cmd", "Copperline Textures.cmd", "TEMPLATE_LICENSE.txt",
              ".gitattributes", ".gitignore", "build.gradle", "settings.gradle", "gradle.properties",
              "pack.lock.json", "gradlew", "gradlew.bat")
TREES = ("coppermine", "docs", "gradle", "scripts", "pilots")


def digest(data):
    return hashlib.sha256(data).hexdigest()


def inputs():
    version = json.loads((ROOT/"coppermine/pack.json").read_text(encoding="utf-8"))["version"]
    files = [ROOT/p for p in ROOT_FILES]
    for tree in TREES:
        files.extend(p for p in (ROOT/tree).rglob("*") if p.is_file()
                     and "__pycache__" not in p.parts and p.suffix.lower() not in (".pyc", ".pyo"))
    files.extend([ROOT/f"dist/create-coppermine-{version}.zip", ROOT/"dist/Copperline-The-Last-Siding-Void-Trial.zip"])
    for p in files:
        if p.resolve() != p or not p.is_file():
            raise ValueError(f"Missing or linked snapshot input: {p}")
    return version, sorted(files)


def verify(archive):
    with zipfile.ZipFile(archive) as z:
        names = z.namelist()
        index = json.loads(z.read(INDEX))
        hashes = index["sha256"]
        if len(names) != len(set(names)) or set(names) != set(hashes) | {INDEX}:
            raise ValueError("Archive and inventory differ")
        for name, wanted in hashes.items():
            if digest(z.read(name)) != wanted:
                raise ValueError(f"Checksum mismatch: {name}")
    print(f"Verified {len(hashes)} files for Coppermine {index['version']} in {archive}")
    print(f"Archive SHA-256 {digest(archive.read_bytes())}")


def build(archive):
    version, files = inputs()
    if archive.resolve() in files or any(archive.resolve().is_relative_to(ROOT/t) for t in TREES):
        raise ValueError("Place the archive outside the source trees")
    archive.parent.mkdir(parents=True, exist_ok=True)
    hashes = {}
    # Exclusive create preserves earlier baselines. Use a new filename for a later cut.
    with zipfile.ZipFile(archive, "x", zipfile.ZIP_DEFLATED, compresslevel=3) as z:
        for p in files:
            name = p.relative_to(ROOT).as_posix()
            data = p.read_bytes()
            z.writestr(name, data)
            hashes[name] = digest(data)
        z.writestr(INDEX, json.dumps({"version": version, "sha256": hashes}, indent=2) + "\n")
    verify(archive)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("mode", choices=("build", "verify"))
    parser.add_argument("archive", type=Path)
    args = parser.parse_args()
    (build if args.mode == "build" else verify)(args.archive)
