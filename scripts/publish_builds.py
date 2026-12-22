"""Publish a verified Create: Coppermine jar to the orphan `builds` branch (#374).

The publish workflow builds the ordinary release jar (`-Pcoppermine -PcopperRelease jar`) after the GameTests pass on
a push to main, then runs `stage` against a checkout of the `builds` branch. Layout of that branch:

    README.md                                          downloads, requirements, every build, storage note
    .gitattributes                                     "* -text": every file checks out byte for byte
    latest/coppermine.jar                              the newest build of main
    latest/coppermine.jar.sha256                       "<sha256>  coppermine.jar"
    latest/build.json                                  version, source commit, checksum, requirements
    versions/<version>/<commit>/coppermine-<version>.jar   one immutable copy per source commit
    versions/<version>/<commit>/coppermine-<version>.jar.sha256
    versions/<version>/<commit>/build.json

`stage` checks the jar before it writes anything, never rewrites a published version, and moves `latest` only forward
along main's history, so a delayed older run cannot replace a newer build. An identical rerun changes nothing.

    python scripts/publish_builds.py check JAR
    python scripts/publish_builds.py stage --jar JAR --commit SHA --source REPO --builds CHECKOUT [--message FILE]
"""

import argparse
import hashlib
import io
import json
import re
import subprocess
import sys
import tomllib
import zipfile
from pathlib import Path

import guidance

REPO = "zekenaulty/Coppermine"
BRANCH = "builds"
LATEST = "coppermine.jar"
RAW = f"https://github.com/{REPO}/raw/{BRANCH}"


def runtime_name(version):
    return f"coppermine-{version}.jar"


def checked(data):
    """Runs the release package check on jar bytes; returns the pack data and the jar's own requirements."""
    base, mods = guidance.lock_data()
    with zipfile.ZipFile(io.BytesIO(data)) as jar:
        guidance.verify_runtime(jar, base)
        meta = tomllib.loads(jar.read("META-INF/neoforge.mods.toml").decode())
    pinned = {mod["id"]: mod["version"] for mod in mods}
    requires = []
    for dep in meta["dependencies"][guidance.GAME]:
        if dep.get("type") != "required":
            continue
        entry = {"id": dep["modId"], "range": dep.get("versionRange", "*"), "side": dep.get("side", "BOTH")}
        if dep["modId"] in pinned:
            entry["pinned"] = pinned[dep["modId"]]
        requires.append(entry)
    return base, requires


def describe(data, commit, committed, base, requires):
    return {
        "name": base["name"],
        "version": base["version"],
        "commit": commit,
        "committed": committed,
        "sha256": hashlib.sha256(data).hexdigest(),
        "size": len(data),
        "minecraft": base["minecraft"],
        "neoforge": base["neoforge"],
        "java": base["java"],
        "requires": requires,
    }


def git(source, *args):
    return subprocess.run(["git", "-C", str(source), *args], capture_output=True, text=True)


def is_ancestor(source, older, newer):
    return git(source, "merge-base", "--is-ancestor", older, newer).returncode == 0


def text(value):
    return json.dumps(value, indent=2) + "\n"


class Tree:
    """Writes into the builds checkout only where bytes differ, and remembers what changed."""

    def __init__(self, root):
        self.root = Path(root)
        self.changed = []

    def read(self, relative):
        path = self.root / relative
        return path.read_bytes() if path.is_file() else None

    def write(self, relative, data):
        if isinstance(data, str):
            data = data.encode("utf-8")
        if self.read(relative) == data:
            return
        path = self.root / relative
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)
        self.changed.append(relative)


def sha_line(digest, name):
    return f"{digest}  {name}\n"


def published(tree, folder, name):
    """The build already published in {@code folder}, after checking its bytes against its own record."""
    record = tree.read(f"{folder}/build.json")
    if record is None:
        return None, None
    info = json.loads(record)
    data = tree.read(f"{folder}/{name}")
    if data is None or hashlib.sha256(data).hexdigest() != info["sha256"]:
        raise ValueError(f"{folder} does not match its build.json; refusing to touch a damaged build")
    return info, data


def readme(builds):
    latest = builds[0]
    fixed = f"{RAW}/versions/{latest['version']}/{latest['commit'][:12]}/{runtime_name(latest['version'])}"
    lines = [
        f"# {latest['name']} builds",
        "",
        f"Verified jars of the Coppermine mod, published automatically after the GameTests pass on `main` of "
        f"[{REPO}](https://github.com/{REPO}). This branch has its own history: it shares no commits with `main` and "
        "holds only build output.",
        "",
        "## Download",
        "",
        f"- **Latest:** [{LATEST}]({RAW}/latest/{LATEST}) ([SHA-256]({RAW}/latest/{LATEST}.sha256), "
        f"[build.json]({RAW}/latest/build.json)): version {latest['version']}, "
        f"[{latest['commit'][:12]}](https://github.com/{REPO}/commit/{latest['commit']}). The same jar at an address "
        f"that never changes: [{runtime_name(latest['version'])}]({fixed}) ([SHA-256]({fixed}.sha256)).",
        "- **Every build** stays at `versions/<version>/<commit>/`, listed below. A newer build never replaces an "
        "older one there; only `latest/` moves.",
        "",
        "Check a download before you use it: `sha256sum -c coppermine.jar.sha256` (Linux or macOS), or "
        "`Get-FileHash coppermine.jar -Algorithm SHA256` in PowerShell and compare it with the `.sha256` file.",
        "",
        "`latest/` moves with every build, and GitHub caches downloads for up to five minutes. A jar and checksum "
        "fetched from `latest/` just after a new build can come from two different builds and fail the check. Use the "
        "fixed address above, or try again a few minutes later.",
        "",
        "## What this jar is",
        "",
        "This is the Coppermine mod alone. The full playable game is the Coppermine modpack: this mod plus every pinned "
        "mod, quest and config, built from `main` with `python scripts/guidance.py build` (the "
        "`create-coppermine-<version>.zip` archive) or started from a checkout with `Play Coppermine.cmd`. Put the jar "
        "into the pack's `mods` folder to update the mod in an existing Coppermine instance, or use it in your own "
        "instance with the requirements below.",
        "",
        "## Requirements",
        "",
        f"Minecraft {latest['minecraft']}, NeoForge {latest['neoforge']} or later in 21.1, and Java {latest['java']}. "
        "Required mods, with the versions the full game pins:",
        "",
        "| Mod | Accepts | Pinned in the game | Side |",
        "| --- | --- | --- | --- |",
    ]
    for dep in latest["requires"]:
        if dep["id"] in ("minecraft", "neoforge"):
            continue
        lines.append(f"| `{dep['id']}` | `{dep['range']}` | {dep.get('pinned', '-')} | {dep['side'].lower()} |")
    lines += [
        "",
        "Each of those mods brings its own requirements. The modpack lists every mod it installs in "
        f"[`coppermine/mods.lock.json`](https://github.com/{REPO}/blob/main/coppermine/mods.lock.json).",
        "",
        "## Install",
        "",
        f"1. Install NeoForge {latest['neoforge']} for Minecraft {latest['minecraft']}.",
        "2. Put the required mods and `coppermine.jar` in the instance's `mods` folder, replacing any older "
        "`coppermine-*.jar`.",
        "3. Start the game. Back up worlds before moving between versions.",
        "",
        "## Storage",
        "",
        f"Each build adds about {latest['size'] / 1_000_000:.0f} MB to this branch, and git keeps every version in "
        "history for good. A full `git clone` fetches this branch too. Clone only the source with "
        f"`git clone --single-branch --branch main https://github.com/{REPO}.git`.",
        "",
        "## All builds",
        "",
        "| Version | Commit | Committed | SHA-256 | Size |",
        "| --- | --- | --- | --- | --- |",
    ]
    for build in builds:
        folder = f"versions/{build['version']}/{build['commit'][:12]}"
        name = runtime_name(build["version"])
        lines.append(f"| [{build['version']}]({RAW}/{folder}/{name}) | "
                     f"[{build['commit'][:12]}](https://github.com/{REPO}/commit/{build['commit']}) | "
                     f"{build['committed']} | `{build['sha256']}` | {build['size']:,} bytes |")
    return "\n".join(lines) + "\n"


def stage(jar, commit, source, builds, message=None):
    """Publishes {@code jar} (built from {@code commit}) into the builds checkout. Returns the paths it changed."""
    if not re.fullmatch(r"[0-9a-f]{40}", commit):
        raise ValueError(f"Expected a full source commit, got {commit!r}")
    data = Path(jar).read_bytes()
    base, requires = checked(data)  # before anything is written: a jar that fails leaves the branch as it was
    shown = git(source, "show", "-s", "--format=%cI", commit)
    if shown.returncode != 0:
        raise ValueError(f"{commit} is not in {source}")
    tree = Tree(builds)
    name = runtime_name(base["version"])
    folder = f"versions/{base['version']}/{commit[:12]}"

    info, kept = published(tree, folder, name)
    if info is not None and info["commit"] != commit:
        raise ValueError(f"{folder} already holds {info['commit']}")
    if info is None:  # a version is immutable: a rerun keeps the bytes first published for this commit
        info, kept = describe(data, commit, shown.stdout.strip(), base, requires), data
        tree.write(f"{folder}/{name}", kept)
        tree.write(f"{folder}/{name}.sha256", sha_line(info["sha256"], name))
        tree.write(f"{folder}/build.json", text(info))

    current, _ = published(tree, "latest", LATEST)
    moved = current is None or current["commit"] != commit and is_ancestor(source, current["commit"], commit)
    if moved:
        tree.write(f"latest/{LATEST}", kept)
        tree.write(f"latest/{LATEST}.sha256", sha_line(info["sha256"], LATEST))
        tree.write("latest/build.json", text(info))

    tree.write(".gitattributes", "* -text\n")  # checksums and records must not gain CRLF in a Windows checkout
    every = [json.loads(path.read_bytes()) for path in sorted(Path(builds).glob("versions/*/*/build.json"))]
    every.sort(key=lambda b: (b["committed"], b["commit"]), reverse=True)
    newest = json.loads(tree.read("latest/build.json"))
    tree.write("README.md", readme([newest] + [b for b in every if b["commit"] != newest["commit"]]))

    if message is not None:
        verb = "Publish" if moved else "Add older build"
        Path(message).write_text(f"{verb} Coppermine {base['version']} from {commit[:12]}\n\n"
                                 f"Source: https://github.com/{REPO}/commit/{commit}\nSHA-256: {info['sha256']}\n",
                                 encoding="utf-8")
    return tree.changed


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    sub = parser.add_subparsers(dest="command", required=True)
    check = sub.add_parser("check", help="run the release package check on a jar")
    check.add_argument("jar")
    publish = sub.add_parser("stage", help="stage a checked jar into a builds-branch checkout")
    publish.add_argument("--jar", required=True)
    publish.add_argument("--commit", required=True)
    publish.add_argument("--source", required=True, help="a checkout of main with full history")
    publish.add_argument("--builds", required=True, help="a checkout of the builds branch (empty when new)")
    publish.add_argument("--message", help="write the commit message here")
    args = parser.parse_args(argv)
    if args.command == "check":
        data = Path(args.jar).read_bytes()
        base, _ = checked(data)
        print(f"{Path(args.jar).name}: Coppermine {base['version']}, sha256 {hashlib.sha256(data).hexdigest()}")
        return 0
    changed = stage(args.jar, args.commit, args.source, args.builds, args.message)
    print("\n".join(changed) if changed else "Already published: nothing changed.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
