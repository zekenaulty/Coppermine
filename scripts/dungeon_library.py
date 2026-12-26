"""Verify and extend the Underworks catalog offline. Publication uses the normal PR workflow."""
import argparse
import gzip
from hashlib import sha256
import json
import os
from pathlib import Path
import re
import subprocess
from tempfile import NamedTemporaryFile
import zlib

from authoring_io import fingerprint, load, parse
from dungeon_studio import emit, read
from underworks.proof import compile_room
from underworks.provider import generate, require_paid, write_json

REPO = Path(__file__).resolve().parents[1]
DATA = Path("coppermine/src/main/resources/data/coppermine")
LIBRARY = Path("underworks_library/v1")
MANIFEST = DATA / LIBRARY / "rooms.json"
PLANS = Path("coppermine/content/underworks")
STRUCTURES = DATA / "structure" / LIBRARY
MIGRATION = Path(__file__).with_name("underworks") / "library_migration.json"
# Frozen independently of the checkout being checked. The namespace migration (#383)
# changed NBT bytes but deliberately retained the eight original ordered identities.
MIGRATION_SHA256 = "f12f9e688836f9ba06f725355e0d516225d80e961b98fee360444dac7f4208d9"


def layout(plan):
    return tuple(sorted(tuple(sorted(link.split("-"))) for link in plan["links"]))


def base_json(root, ref, path):
    """Read a local base without checking it out or fetching missing objects."""
    if not ref or ref.startswith("-") or ":" in ref:
        raise ValueError("Supply a local Git revision for --base.")
    result = subprocess.run(["git", "cat-file", "blob", f"{ref}:{path.as_posix()}"],
                            cwd=root, stdout=subprocess.PIPE, check=True,
                            env=dict(os.environ, GIT_NO_LAZY_FETCH="1", GIT_ALLOW_PROTOCOL=""))
    return parse(result.stdout.decode("utf-8"), 1_048_576)


def validate_library(root, base=None):
    """Require the frozen prefix even in an archive. A Git base also protects later additions."""
    migration = load(MIGRATION)
    if fingerprint(migration) != MIGRATION_SHA256:
        raise ValueError("Underworks namespace migration evidence changed.")
    original = migration["rooms"]
    prefix = [{k: room[k] for k in ("name", "title", "sha256")} for room in original]
    entries = load(root / MANIFEST, 1_048_576)
    if not isinstance(entries, list) or entries[:len(prefix)] != prefix:
        raise ValueError("The original eight Underworks rooms must retain their identities and order.")
    baseline = base_json(root, base, MANIFEST) if isinstance(base, str) else base
    if baseline is not None and (not isinstance(baseline, list) or entries[:len(baseline)] != baseline):
        raise ValueError("The library is append-only. Changing an earlier room can split a saved dungeon cell.")

    seen = set()
    for i, entry in enumerate(entries):
        name = entry.get("name") if isinstance(entry, dict) else None
        if not isinstance(name, str) or not re.fullmatch(r"[a-z][a-z0-9_]{2,30}_[0-9a-f]{8}", name) or name in seen:
            raise ValueError(f"Invalid or duplicate room ID: {name}")
        seen.add(name)
        path = PLANS / (name + ".json")
        plan = load(root / path)
        if i < len(original):
            if fingerprint(plan) != original[i]["blueprint_sha256"]:
                raise ValueError(f"Published blueprint changed: {name}")
        elif isinstance(base, str) and i < len(baseline):
            if fingerprint(plan) != fingerprint(base_json(root, base, path)):
                raise ValueError(f"Published blueprint changed since {base}: {name}")

        template, _, _ = compile_room(plan)
        expected = template.encode()
        with gzip.open(root / STRUCTURES / (name + ".nbt"), "rb") as stream:
            actual = stream.read(len(expected) + 1)
        if actual != expected:
            raise ValueError(f"Room and source blueprint differ: {name}")
        digest = sha256(actual).hexdigest()
        if i < len(original) and digest != original[i]["payload_sha256"]:
            raise ValueError(f"Room differs from its migrated payload: {name}")
        identity = original[i]["sha256"] if i < len(original) else digest
        if entry != dict(name=plan["slug"] + "_" + identity[:8], title=plan["title"], sha256=identity):
            raise ValueError(f"Room identity, title or digest differs: {name}")

    if {path.stem for path in (root / PLANS).glob("*.json")} != seen:
        raise ValueError("Blueprint files and library entries differ.")
    if {path.stem for path in (root / STRUCTURES).glob("*.nbt")} != seen:
        raise ValueError("Structure files and library entries differ.")
    print(f"Verified {len(entries)} reproducible structures and manifest entries.", flush=True)
    return entries


def prepare(root, batch, keep_repeat_layouts=False, *, base=None):
    """Preflight the shipped catalog and the entire batch before creating any output."""
    paths = sorted(batch.glob("*/blueprint.json"))
    if not paths:
        raise ValueError("Supply a batch with at least one draft folder containing blueprint.json.")
    library = validate_library(root, base)
    names = {entry["name"] for entry in library}
    slugs = {name.rsplit("_", 1)[0] for name in names}
    titles = {entry["title"].casefold() for entry in library}
    layouts = {layout(load(root / PLANS / (name + ".json"))) for name in names}
    additions = []
    for path in paths:
        plan = load(path)
        template, _, _ = compile_room(plan)
        raw = template.encode()
        digest = sha256(raw).hexdigest()
        name = plan["slug"] + "_" + digest[:8]
        if name in names:
            continue
        shape = layout(plan)
        if plan["slug"] in slugs or plan["title"].casefold() in titles:
            print(f"Skipped {plan['title']}: title or slug already shipped")
            continue
        if shape in layouts and not keep_repeat_layouts:
            print(f"Skipped {plan['title']}: matching doorway layout")
            continue
        additions.append((dict(name=name, title=plan["title"], sha256=digest), plan, raw))
        names.add(name)
        slugs.add(plan["slug"])
        titles.add(plan["title"].casefold())
        layouts.add(shape)
    if not additions:
        return []

    # Never overwrite existing plans or structures. Install the catalog last and
    # undo only files created here if writing the batch fails.
    manifest = root / MANIFEST
    created = []
    try:
        for entry, plan, raw in additions:
            name = entry["name"]
            with (root / PLANS / (name + ".json")).open("x", encoding="utf-8") as stream:
                created.append(Path(stream.name))
                json.dump(plan, stream, indent=2)
                stream.write("\n")
            with (root / STRUCTURES / (name + ".nbt")).open("xb") as stream:
                created.append(Path(stream.name))
                stream.write(gzip.compress(raw, mtime=0))
            library.append(entry)
        with NamedTemporaryFile(dir=manifest.parent, delete=False) as stream:
            pending = Path(stream.name)
            created.append(pending)
        write_json(pending, library)
        pending.replace(manifest)
    except BaseException:
        for path in created:
            path.unlink(missing_ok=True)
        raise
    print(f"Added {len(additions)} rooms to the library ({len(library)} total).", flush=True)
    return [entry["name"] for entry, _, _ in additions]


def test_native(root, names, log):
    """Run focused trials only when requested, keeping evidence outside the catalog."""
    entries = validate_library(root)
    if not names or set(names) - {entry["name"] for entry in entries} or len(set(names)) != len(names):
        raise ValueError("Select distinct names from the verified library.")
    wrapper = [str(root / "gradlew.bat")] if os.name == "nt" else ["bash", "gradlew"]
    selection = log.with_name(log.name + ".rooms")
    if log.exists() or selection.exists():
        raise ValueError("Choose a new trial log path.")
    log.parent.mkdir(parents=True, exist_ok=True)
    with selection.open("x", encoding="utf-8") as stream:
        stream.write("\n".join(names) + "\n")
    print(f"Running native trials. Follow {log}", flush=True)
    with log.open("x", encoding="utf-8") as stream:
        subprocess.run([*wrapper, "--offline", "-x", "downloadAssets", "--console=plain", "-Pcoppermine", "-PcopperTests",
                        "-I", "gradle/dungeon-studio.gradle", f"-PstudioLibrary={selection.resolve()}",
                        "runGameTestServer"], env=dict(os.environ, COPPERMINE_OFFLINE="1"),
                       cwd=root, stdout=stream, stderr=subprocess.STDOUT, check=True)
    result = log.read_text(encoding="utf-8", errors="replace")
    found = re.findall(r"\bSTUDIO_LIBRARY_PASS ([a-z0-9_]+)\s*$", result, re.MULTILINE)
    if sorted(found) != sorted(names):
        raise ValueError(f"Expected exactly one native encounter result for each selected room in {log}")
    if re.findall(r"All (\d+) required tests passed", result) != [str(len(names))]:
        raise ValueError(f"Expected {len(names)} required tests to pass in {log}")
    print(f"Native encounter trials passed. Log at {log}", flush=True)


def generate_batch(briefs, count, out, *, allow_paid=False):
    require_paid(allow_paid)
    if not 1 <= count <= 500:
        raise ValueError("Request 1–500 drafts per run. Each draft uses one Terra call.")
    brief_paths = sorted(briefs.glob("*.txt")) if briefs.is_dir() else [briefs]
    if not brief_paths:
        raise ValueError("Supply a brief or a directory of .txt briefs.")
    prompts = [read(path, 6000).strip() for path in brief_paths]
    if any(not prompt or len(prompt) > 1360 for prompt in prompts):
        raise ValueError("Batch briefs must be 1 to 1360 characters.")
    if not os.environ.get("OPENAI_API_KEY"):
        raise ValueError("Set OPENAI_API_KEY in the process environment.")
    out.mkdir(parents=True, exist_ok=False)
    for index in range(count):
        folder = out / f"{index + 1:04}"
        brief = prompts[index % len(prompts)] + f"\nDraft {index + 1} of {count}. Give it a distinctive layout and cast."
        try:
            plan, compiled = generate(brief, "terra", 0, folder, compile_room, allow_paid=allow_paid)
        except ValueError as error:
            if not (folder / "proposal-1.json").is_file():
                raise
            print(f"Rejected draft {index + 1}: {error}", flush=True)
            continue
        emit(folder, plan, compiled)
        print(f"{index + 1}/{count}: {plan['title']}", flush=True)


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, allow_abbrev=False)
    commands = parser.add_subparsers(dest="command", required=True)
    check = commands.add_parser("check", help="Verify blueprints, payloads and append-only identities")
    build = commands.add_parser("admit", help="Compile a reviewed batch into this checkout")
    for command in (check, build):
        command.add_argument("--base", help="Also protect the prefix published in this local Git revision")
    build.add_argument("batch", type=Path)
    build.add_argument("--keep-repeat-layouts", action="store_true", help="Allow repeated floor plans")
    trial = commands.add_parser("trial", help="Run focused native tests for named library entries only")
    trial.add_argument("names", nargs="+")
    trial.add_argument("--log", type=Path, required=True)
    new = commands.add_parser("generate", allow_abbrev=False, help="Request paid Terra drafts without admitting them")
    new.add_argument("--allow-paid", action="store_true", help="Confirm separate approval for one paid request per draft")
    new.add_argument("--brief", type=Path, required=True, help="Text brief or folder of text briefs")
    new.add_argument("--count", type=int, required=True)
    new.add_argument("--out", type=Path, required=True)
    args = parser.parse_args(argv)
    try:
        if args.command == "check":
            validate_library(REPO, args.base)
        elif args.command == "admit":
            prepare(REPO, args.batch, args.keep_repeat_layouts, base=args.base)
        elif args.command == "trial":
            test_native(REPO, args.names, args.log)
        else:
            generate_batch(args.brief, args.count, args.out, allow_paid=args.allow_paid)
    except (ValueError, RuntimeError, OSError, EOFError, zlib.error, subprocess.CalledProcessError) as error:
        parser.exit(1, f"Library stopped: {error}\n")


if __name__ == "__main__":
    main()
