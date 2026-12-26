"""Compare the real compileCopperlineQuests task in warmed and clean temporary projects.

Run with Java 21, the Gradle wrapper distribution and plugin cache already provisioned,
and the matching client resources prepared by a Coppermine test build. For example

    python3 scripts/audit_quest_generation.py expert rewards lessons mesh

An exit code of 1 means Gradle skipped necessary work or disagreed with the clean build.
No game runs. Changes and build products stay in disposable copies of the current tree.
"""
import argparse
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
from tempfile import TemporaryDirectory

ROOT = Path(__file__).resolve().parents[1]
DATA = Path("coppermine/src/main/resources/data/coppermine")
BOOK = Path("coppermine/overrides/config/ftbquests")
REWARDS = Path("docs/quest-rewards.md")
LESSONS = Path("coppermine/src/testmod/resources/fixtures/coppermine/quest_lessons.json")
TASK = "compileCopperlineQuests"
# Remove one file at a time. Expert falls back to the Normal plan. A missing
# upgrade recipe must instead be rejected by both builds.
CASES = {
    "expert": DATA / "industrial_profiles/expert/coppermine/integration/integrated_kiln.json",
    "rewards": REWARDS,
    "lessons": LESSONS,
    "mesh": DATA / "recipe/iron_mesh.json",
}


def copy_project(target):
    version = json.loads((ROOT / "pack.lock.json").read_text(encoding="utf-8"))["neoforge"]
    jar = Path(f"build/copper-tests/moddev/artifacts/neoforge-{version}-client-extra-aka-minecraft-resources.jar")
    for path in (Path("gradle"), Path("build.gradle"), Path("settings.gradle"), Path("gradle.properties"),
                 Path("pack.lock.json"), Path("coppermine/pack.json"), Path("coppermine/mods.lock.json"),
                 Path("scripts/quests.py"), Path("scripts/shop_pricing.py"), Path("scripts/fixtures"),
                 Path("coppermine/content/chapters"), Path("coppermine/schema"), DATA.parent, BOOK,
                 Path("coppermine/src/main/java/dev/zythis/coppermine/BuilderSkill.java"),
                 Path("coppermine/src/main/resources/assets/coppermine/lang/en_us.json"), REWARDS, LESSONS, jar):
        out = target / path
        out.parent.mkdir(parents=True, exist_ok=True)
        if (ROOT / path).is_dir():
            shutil.copytree(ROOT / path, out)
        else:
            shutil.copyfile(ROOT / path, out)


def generated(root):
    paths = [REWARDS, LESSONS, DATA / "copperline/journal.json", DATA / "copperline/glances.json"]
    for folder, pattern in ((BOOK, "*.snbt"), (DATA / "advancement/shop/offer", "*.json"),
                            (DATA / "advancement/shop/discovered", "*.json")):
        paths.extend(p.relative_to(root) for p in (root / folder).rglob(pattern))
    return {p: hashlib.sha256((root / p).read_bytes()).hexdigest() for p in paths if (root / p).is_file()}


def build(root, gradle):
    result = subprocess.run([gradle, "--offline", "--no-build-cache", "--console=plain",
                             "--project-cache-dir", ".gradle/copper-tests", "-Pcoppermine", "-PcopperTests", TASK],
                            cwd=root, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True,
                            env=dict(os.environ, COPPERMINE_OFFLINE="1", PYTHONDONTWRITEBYTECODE="1"))
    status = next((line for line in result.stdout.splitlines() if line.startswith("> Task :" + TASK)), "")
    print(f"{root.name} {status} (exit {result.returncode})", flush=True)
    if result.returncode and TASK + " FAILED" in status and CASES["mesh"].name in result.stdout:
        return "rejected"
    if result.returncode or status not in ("> Task :" + TASK, "> Task :" + TASK + " UP-TO-DATE"):
        raise RuntimeError(result.stdout)
    return "skipped" if status.endswith("UP-TO-DATE") else "built"


def probe(name, gradle):
    with TemporaryDirectory() as folder:
        warm, cold = Path(folder) / "warm", Path(folder) / "clean"
        copy_project(warm)
        shutil.copytree(warm, cold)
        if build(warm, gradle) != "built" or build(warm, gradle) != "skipped":
            raise RuntimeError("Expected an initial build and an unchanged UP-TO-DATE control")
        baseline = generated(warm)
        # A Gradle clean alone leaves these tracked files in place and deletes
        # the client JAR. Start with no task history or generated files instead.
        for path in generated(cold):
            (cold / path).unlink()
        path = CASES[name]
        (warm / path).unlink()
        (cold / path).unlink(missing_ok=name in ("rewards", "lessons"))
        incremental, fresh = build(warm, gradle), build(cold, gradle)
        if name == "mesh":
            return incremental == fresh == "rejected"
        if fresh != "built" or incremental == "rejected":
            raise RuntimeError("Unexpected rejection of a valid build")
        before, after = generated(warm), generated(cold)
        if (baseline != after) != (name == "expert") or path in (REWARDS, LESSONS) and path not in after:
            raise RuntimeError("The clean control no longer demonstrates this case")
        different = sorted(p for p in before.keys() | after.keys() if before.get(p) != after.get(p))
        print(f"{len(after)} clean outputs. Differences: {[p.as_posix() for p in different]}")
        return incremental == "built" and not different


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("cases", choices=CASES, nargs="+")
    args = parser.parse_args()
    # Invoke the cached distribution directly. Wrapper bootstrap can download even with --offline.
    properties = (ROOT / "gradle/wrapper/gradle-wrapper.properties").read_text(encoding="utf-8")
    distribution = next(line.rsplit("/", 1)[-1].removesuffix(".zip") for line in properties.splitlines()
                        if line.startswith("distributionUrl="))
    home = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")).resolve()
    binary = "gradle.bat" if os.name == "nt" else "gradle"
    matches = list((home / "wrapper/dists" / distribution).glob("*/gradle-*/bin/" + binary))
    if len(matches) != 1:
        parser.error(f"Prepare one cached {distribution} distribution under {home}")
    failed = []
    for name in args.cases:
        print(f"Removing {CASES[name]}", flush=True)
        if not probe(name, matches[0]):
            failed.append(name)
    if failed:
        sys.exit("Quest generation disagreed for " + ", ".join(failed))


if __name__ == "__main__":
    main()
