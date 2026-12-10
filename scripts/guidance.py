"""Sync or package a Mycraft profile. Requires Python 3.11+ and curl for downloads."""

import argparse
import hashlib
import io
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import tomllib
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
PROFILES = {"guidance": ROOT / "pilots" / "guidance", "demo": ROOT / "demo"}


def read_json(path):
    return json.loads(path.read_text(encoding="utf-8-sig"))


def lock_data(profile="guidance"):
    base = read_json(ROOT / "pack.lock.json")
    if profile == "demo":
        demo = read_json(PROFILES[profile] / "pack.json")
        base.update(name=demo["name"], version=demo["version"])
    return base, read_json(PROFILES[profile] / "mods.lock.json")["mods"]


def digest(path):
    with path.open("rb") as handle:
        return hashlib.file_digest(handle, "sha256").hexdigest()


def version_key(value):
    # Compare the releases used here. NeoForge handles other Maven qualifier rules.
    match = re.fullmatch(r"(\d+(?:\.\d+)*)(-beta)?", value)
    if not match:
        raise ValueError(f"Unsupported version for the pilot dependency check: {value}")
    nums = [int(n) for n in match[1].split(".")]
    while nums and nums[-1] == 0:
        nums.pop()
    return tuple(nums), not bool(match[2])


def accepts(version, spec):
    """Check ordinary Maven intervals. None defers other syntax to NeoForge."""
    exact = re.fullmatch(r"\[([^,\[\]]+)\]", spec)
    interval = (len(spec) >= 3 and spec[0] in "[(" and spec[-1] in "])"
                and re.fullmatch(r"[^,\[\]()]*,[^,\[\]()]*", spec[1:-1]))
    try:
        v = version_key(version)
        if exact:
            return v == version_key(exact[1].strip())
        if interval:
            left, right = spec[0], spec[-1]
            low, high = spec[1:-1].split(",")
            if low.strip():
                limit = version_key(low.strip())
                if v < limit or (v == limit and left == "("):
                    return False
            if high.strip():
                limit = version_key(high.strip())
                if v > limit or (v == limit and right == ")"):
                    return False
            return True
    except ValueError:
        pass
    return None


def declared_mods(jar):
    """Read loader metadata from a distribution and the archives it explicitly embeds."""
    header = "META-INF/neoforge.mods.toml"
    if header in jar.namelist():
        yield tomllib.loads(jar.read(header).decode())
    nested = "META-INF/jarjar/metadata.json"
    if nested in jar.namelist():
        for entry in json.loads(jar.read(nested))["jars"]:
            with zipfile.ZipFile(io.BytesIO(jar.read(entry["path"]))) as child:
                yield from declared_mods(child)


def verify(base, mods, directory, strict=False):
    versions = {"minecraft": base["minecraft"], "neoforge": base["neoforge"]}
    versions.update((mod["id"], mod["version"]) for mod in mods)
    extra = sorted(p.name for p in directory.glob("*.jar")
                   if p.name not in {mod["filename"] for mod in mods})
    if strict and extra:
        raise ValueError(f"Untracked jars in profile directory {directory}: {', '.join(extra)}")
    distributions = []
    for mod in mods:
        path = directory / mod["filename"]
        if digest(path) != mod["sha256"]:
            raise ValueError(f"SHA-256 mismatch: {path}")
        with zipfile.ZipFile(path) as jar:
            documents = list(declared_mods(jar))
        owning = [doc for doc in documents if any(m["modId"] == mod["id"] for m in doc["mods"])]
        if len(owning) != 1:
            raise ValueError(f"Expected exactly one declared {mod['id']} in {path}")
        for doc in documents:
            for entry in doc["mods"]:
                if entry["modId"] not in versions:
                    versions[entry["modId"]] = entry["version"]
                distributions.append((entry["modId"], path, doc))
    for mod_id, path, meta in distributions:
        mod = {"id": mod_id, "version": versions[mod_id]}
        owners = {m["modId"]: m["version"] for m in meta["mods"]}
        actual = owners.get(mod["id"])
        if actual and "${" in actual:
            print(f"NeoForge resolves {mod['id']}'s version expression {actual}")
        elif actual != mod["version"]:
            raise ValueError(f"Mod identity/version mismatch: {path}: {owners}")
        fully_checked = True
        for dep in meta.get("dependencies", {}).get(mod["id"], []):
            if dep.get("type", "required") != "required":
                continue
            name, bounds = dep["modId"], dep["versionRange"]
            ok = accepts(versions[name], bounds) if name in versions else False
            # FML 4.0.45 VersionSupportMatrix on MC 1.21.1 also tests these two aliases.
            if ok is False and (base["minecraft"], base["neoforge"]) == ("1.21.1", "21.1.268"):
                alias = {"minecraft": "1.21", "neoforge": "21.0.166"}.get(name)
                if alias and accepts(alias, bounds) is True:
                    print(f"{name} {bounds}: supported by FML via {alias}")
                    ok = True
            if ok is False:
                raise ValueError(f"{path.name} needs {name} {bounds}, found {versions.get(name)}")
            if ok is None:
                fully_checked = False
                print(f"NeoForge must check {mod['id']}'s dependency {name} {bounds}")
        suffix = " and its required dependencies" if fully_checked else " SHA-256"
        print(f"Verified {mod['id']} {mod['version']}{suffix}")


def sync(base, mods, directory, strict=False):
    directory.mkdir(parents=True, exist_ok=True)
    for mod in mods:
        path = directory / mod["filename"]
        if path.is_file() and digest(path) == mod["sha256"]:
            continue
        curl = shutil.which("curl")
        if not curl:
            raise ValueError("Install curl to download the pinned jars")
        # Only replace a cached copy after a complete, hash-verified transfer.
        with tempfile.TemporaryDirectory(dir=directory) as temp:
            pending = Path(temp) / "download"
            subprocess.run([curl, "--fail", "--silent", "--show-error", "--location",
                            "--retry", "2", "--connect-timeout", "15", "--max-time", "180",
                            "--output", str(pending), mod["url"]], check=True)
            if digest(pending) != mod["sha256"]:
                raise ValueError(f"Download hash mismatch for {mod['url']}")
            pending.replace(path)
    verify(base, mods, directory, strict)


def build(base, mods, profile="guidance"):
    if profile == "demo":
        subprocess.run([sys.executable, str(ROOT / "scripts" / "quests.py"), "build"],
                       cwd=ROOT, check=True)
        wrapper = [str(ROOT / "gradlew.bat")] if os.name == "nt" else ["sh", str(ROOT / "gradlew")]
        subprocess.run(wrapper + ["--project-cache-dir", ".gradle/copper-release", "jar", "-Pdemo", "-PcopperRelease"], cwd=ROOT, check=True)
    manifest = {
        "minecraft": {"version": base["minecraft"], "modLoaders": [
            {"id": "neoforge-" + base["neoforge"], "primary": True}]},
        "manifestType": "minecraftModpack", "manifestVersion": 1,
        "name": base["name"] if profile == "demo" else base["name"] + " Guidance", "version": base["version"],
        "author": base["name"],
        "files": [{"projectID": m["projectID"], "fileID": m["fileID"], "required": True}
                  for m in mods],
        "overrides": "overrides",
    }
    entries = {"manifest.json": (json.dumps(manifest, indent=2) + "\n").encode()}
    profile_dir = PROFILES[profile]
    override_root = profile_dir / "overrides"
    for path in sorted(override_root.rglob("*")):
        if path.is_file():
            entries[path.relative_to(profile_dir).as_posix()] = path.read_bytes()
    if len(entries) == 1:
        raise ValueError(f"No profile overrides in {override_root}")
    if profile == "demo":
        runtime = ROOT / "build" / "copper-release" / "libs" / f"mycraft-copperline-{base['version']}.jar"
        with zipfile.ZipFile(runtime) as jar:
            if not any(m["modId"] == "mycraft" for doc in declared_mods(jar) for m in doc["mods"]):
                raise ValueError(f"Missing Mycraft runtime mod in {runtime}")
        entries[f"overrides/mods/{runtime.name}"] = runtime.read_bytes()
    dest = ROOT / "dist" / f"mycraft-{profile}-{base['version']}.zip"
    dest.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=dest.parent) as temp:
        pending = Path(temp) / dest.name
        with zipfile.ZipFile(pending, "w") as archive:
            for name, data in entries.items():
                archive.writestr(zipfile.ZipInfo(name), data, compress_type=zipfile.ZIP_DEFLATED)
        with zipfile.ZipFile(pending) as archive:
            if archive.testzip() or set(archive.namelist()) != set(entries):
                raise ValueError(f"Failed ZIP integrity check: {pending}")
        pending.replace(dest)
    print(dest)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="command", required=True)
    for command in ("sync", "verify", "build"):
        run = sub.add_parser(command)
        run.add_argument("--profile", choices=PROFILES, default="guidance")
        if command != "build":
            run.add_argument("--mods-dir", type=Path, help="Use a live mods folder and reject extra jars")
    args = parser.parse_args()
    base, mods = lock_data(args.profile)
    if args.command == "build":
        build(base, mods, args.profile)
    else:
        (sync if args.command == "sync" else verify)(
            base, mods, args.mods_dir or ROOT / ".local" / "mod-cache" / args.profile, strict=args.mods_dir is not None)


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, KeyError, zipfile.BadZipFile, subprocess.CalledProcessError) as exc:
        raise SystemExit(f"Mycraft: {exc}") from exc
