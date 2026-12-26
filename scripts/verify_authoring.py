"""Offline studio regression gate. Run from a provisioned checkout after the NeoForge build."""
import argparse
import gzip
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
from tempfile import TemporaryDirectory
import unittest

from authoring_io import parse

ROOT = Path(__file__).resolve().parents[1]
DATA = Path("coppermine/src/main/resources/data/coppermine")
DOCS = Path("docs/village-studio")


def run(script, *arguments):
    print("+", script, *arguments, flush=True)
    subprocess.run([sys.executable, script, *arguments], cwd=ROOT, check=True)


def canonical_json(data):
    # Python equality would silently accept 0 in place of false.
    return json.dumps(parse(data.decode("utf-8"), 1_048_576), sort_keys=True, allow_nan=False)


def compare(original, rebuilt, pattern, count):
    def paths(folder):
        return {p.relative_to(folder) for p in folder.glob(pattern)}

    names = paths(original)
    changes = names ^ paths(rebuilt)
    if len(names) != count or changes:
        raise ValueError(f"{original}: expected {count} {pattern}, found {len(names)}, changed {sorted(changes)}")
    for name in sorted(names):
        left, right = ((root / name).read_bytes() for root in (original, rebuilt))
        decode = gzip.decompress if name.suffix == ".nbt" else canonical_json
        if decode(left) != decode(right):
            raise ValueError(f"Generated content differs: {original / name}")
    print("Matched", count, pattern, "in", original, flush=True)


def regenerate(tmp):
    # Legacy generators write relative to __file__. Run copies with no original outputs
    # in their destination, so a missing write cannot pass by inheriting a stale file.
    scripts = tmp / "scripts"
    scripts.mkdir()
    for name in ("landfall", "expedition_templates", "structure_loot"):
        shutil.copy(ROOT / f"scripts/{name}.py", scripts)
    run(scripts / "landfall.py")
    for folder, pattern, count in (("structure/landfall", "*.nbt", 25),
                                   ("loot_table/chests/landfall", "*.json", 5)):
        compare(ROOT / DATA / folder, tmp / DATA / folder, pattern, count)

    def replay(task, *args):
        out = tmp / task
        run("scripts/author_content.py", "replay", task, *args, "--out", out)
        return out

    islands = replay("islands")
    compare(ROOT / DATA / "copperline", islands, "astra_islands.json", 1)
    estate = replay("astra", "--batch", "8") / "compiled"
    compare(ROOT / DATA / "structure/astra", estate / "structure/astra", "*.nbt", 43)
    compare(ROOT / DATA / "copperline", estate / "copperline", "astra.json", 1)
    compare(ROOT / DOCS / "astra", estate, "*_layout.json", 3)
    run("scripts/village_astra_lanes.py", "--out", tmp / "lanes")
    compare(ROOT / DATA / "structure/astra_lane", tmp / "lanes", "*.nbt", 7)

    candidate = tmp / "second"
    run("scripts/village_astra_revise.py", "--plans", DOCS / "revision-2", "--out", candidate)
    run("scripts/village_astra_revision_test.py", candidate)
    run("scripts/village_towns_test.py", replay("towns") / "compiled")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base", help="Locally available Git revision for the append-only catalog check")
    args = parser.parse_args()
    if not __debug__ or sys.flags.optimize:
        parser.error("Enable assertions for studio verification")
    os.environ.pop("OPENAI_API_KEY", None)
    os.environ.update(COPPERMINE_OFFLINE="1", PYTHONDONTWRITEBYTECODE="1")
    os.chdir(ROOT)
    from village_jobs import CLIENT, CLIENT_NAME
    candidates = list((ROOT / "build").glob("**/moddev/artifacts/" + CLIENT_NAME))
    if not CLIENT.is_file() or len(candidates) != 1:
        parser.error(f"Expected exactly one prepared {CLIENT_NAME} in build, found {candidates}")
    for name in ("village_jobs", "village_works", "village_schematics", "expedition_templates"):
        run(f"scripts/{name}.py", "--check")
    run("scripts/dungeon_library.py", "check", *(["--base", args.base] if args.base else []))
    for pattern in ("dungeon_*test.py", "village_*test.py", "authoring_*test.py"):
        suite = unittest.defaultTestLoader.discover("scripts", pattern=pattern)
        result = unittest.TextTestRunner(verbosity=2).run(suite)
        if not result.testsRun or not result.wasSuccessful() or result.skipped:
            sys.exit(f"Failed or incomplete discovery for {pattern}. Skips: {result.skipped}")
    with TemporaryDirectory() as tmp:
        regenerate(Path(tmp))
    print("Offline authoring verification passed.")


if __name__ == "__main__":
    main()
