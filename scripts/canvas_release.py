"""Resolve a versioned Copper & Canvas recipe. No network, tag, or release writes."""
import argparse
import json
import os
from pathlib import Path
import re
import subprocess

from canvas_build import SIZES, check_checkout, check_inventory, digest

ROOT = Path(__file__).resolve().parents[1]
TAG = re.compile(r"copper-canvas/(test/[0-9]{4,8}|release/[0-9]+\.[0-9]+\.[0-9]+)")
FIELDS = {"schema", "channel", "version", "pipeline", "artwork", "inventory",
          "snapshot_id", "minecraft", "neoforge", "lock_sha256", "editions"}


def unique(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError(f"Duplicate manifest field {key}")
        result[key] = value
    return result


def resolve(ref, root=ROOT):
    if ref.startswith("refs/heads/canvas-request/test/"):
        ref = "copper-canvas/test/" + ref.removeprefix("refs/heads/canvas-request/test/")
    tag = ref.removeprefix("refs/tags/")
    if not TAG.fullmatch(tag):
        raise ValueError("Expected copper-canvas/test/NNNN or copper-canvas/release/X.Y.Z")
    path = root / "releases" / (tag + ".json")
    if path.is_symlink() or not path.resolve().is_relative_to(root.resolve()):
        raise ValueError("Manifest must be in the release checkout")
    spec = json.loads(path.read_text(encoding="utf-8"), object_pairs_hook=unique)
    if set(spec) != FIELDS or type(spec["schema"]) is not int or spec["schema"] != 1:
        raise ValueError("Expected a complete schema 1 manifest with no extra fields")
    if [spec["channel"], spec["version"]] != tag.split("/")[1:]:
        raise ValueError("Manifest does not match requested tag")
    for field in ("pipeline", "artwork", "snapshot_id", "lock_sha256"):
        n = 40 if field in ("pipeline", "artwork") else 64
        if not re.fullmatch("[a-f0-9]{%d}" % n, spec[field]):
            raise ValueError(f"Require a full immutable identifier for {field}")
    if not re.fullmatch(r"manifest/snapshot-[0-9]{4}\.json", spec["inventory"]):
        raise ValueError("Invalid snapshot path")
    if (spec["minecraft"], spec["neoforge"]) != ("1.21.1", "21.1.268"):
        raise ValueError("Unsupported client or loader")
    sizes = spec["editions"]
    if (not isinstance(sizes, list) or not sizes or not all(type(n) is int and n in SIZES for n in sizes)
            or len(set(sizes)) != len(sizes)):
        raise ValueError(f"Choose distinct editions from {SIZES}")
    return tag, spec


def preflight(spec, pipeline, art):
    check_checkout(pipeline, spec["pipeline"])
    check_checkout(art, spec["artwork"])
    check_inventory(art, spec)
    lock = json.loads((pipeline / "pack.lock.json").read_bytes())
    if any(lock[k] != spec[k] for k in ("minecraft", "neoforge")):
        raise ValueError("Game/loader mismatch")
    if digest(pipeline / "coppermine/mods.lock.json") != spec["lock_sha256"]:
        raise ValueError("Mod lock mismatch")
    for script in ("canvas_assets.py", "copper_canvas.py", "guidance.py"):
        if not (pipeline / "scripts" / script).is_file():
            raise ValueError(f"Pipeline missing {script}")


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("tag")
    cli.add_argument("--compare", help="Earlier recipe tag in this checkout")
    cli.add_argument("--pipeline", type=Path)
    cli.add_argument("--art", type=Path)
    cli.add_argument("--output", type=Path, help="Write the resolved manifest for the builder")
    cli.add_argument("--emit", type=Path, help="Actions output file")
    args = cli.parse_args()
    tag, spec = resolve(args.tag)
    if bool(args.pipeline) != bool(args.art):
        cli.error("Supply both --pipeline and --art")
    if args.pipeline:
        preflight(spec, args.pipeline, args.art)
    print(f"### {tag} · GitHub {'prerelease' if spec['channel'] == 'test' else 'release'}")
    print("Validated recipe" + (" and checkout pins" if args.art else " only"))
    if os.getenv("GITHUB_EVENT_NAME") == "workflow_dispatch":
        print("Manual preview only. No publication.")
    if args.compare:
        _, old = resolve(args.compare)
        for key in sorted(spec):
            if old[key] != spec[key]:
                print(f"- {key} changed from {old[key]} to {spec[key]}")
    for key in ("pipeline", "artwork", "inventory", "snapshot_id", "lock_sha256"):
        print(f"- {key} {spec[key]}")
    for n in spec["editions"]:
        print(f"- Copper-and-Canvas-{n}x-{spec['version']}.zip")
    if args.output:
        resolved = {**spec, "definition_commit": subprocess.check_output(
            ["git", "-C", ROOT, "rev-parse", "HEAD"], text=True).strip()}
        args.output.write_text(json.dumps(resolved, sort_keys=True, indent=2) + "\n", encoding="utf-8")
    if args.emit:
        with args.emit.open("a", encoding="utf-8") as out:
            print(f"tag={tag}\npipeline={spec['pipeline']}\nartwork={spec['artwork']}", file=out)


if __name__ == "__main__":
    main()
