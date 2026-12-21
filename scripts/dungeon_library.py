"""Build, test and publish append-only batches of Underworks rooms."""
import argparse
import gzip
from hashlib import sha256
import json
import os
from pathlib import Path
import re
import subprocess
import sys
from uuid import uuid4

from dungeon_studio import emit, read, unique_keys
from underworks.proof import compile_room
from underworks.provider import generate, write_json

REPO = Path(__file__).resolve().parents[1]
DATA = Path("coppermine/src/main/resources/data/coppermine")
LIBRARY = Path("underworks_library/v1")
MANIFEST = DATA / LIBRARY / "rooms.json"
PLANS = Path("coppermine/content/underworks")
STRUCTURES = DATA / "structure" / LIBRARY


def load(path):
    return json.loads(read(path, 1_048_576), object_pairs_hook=unique_keys)


def layout(plan):
    return tuple(sorted(tuple(sorted(link.split("-"))) for link in plan["links"]))


def prepare(root, batch, keep_repeat_layouts=False):
    manifest = root / MANIFEST
    library = load(manifest) if manifest.is_file() else []
    names = {entry["name"] for entry in library}
    slugs = {name.rsplit("_", 1)[0] for name in names}
    titles = {entry["title"].casefold() for entry in library}
    layouts = {layout(load(root / PLANS / (name + ".json"))) for name in names}
    additions = []
    for path in sorted(batch.glob("*/blueprint.json")):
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
    for folder in (PLANS, STRUCTURES, MANIFEST.parent):
        (root / folder).mkdir(parents=True, exist_ok=True)
    new_paths = [root / folder / (entry["name"] + ext)
                 for entry, _, _ in additions for folder, ext in ((PLANS, ".json"), (STRUCTURES, ".nbt"))]
    if any(path.exists() for path in new_paths):
        raise ValueError("A candidate's destination exists outside the library manifest.")
    for entry, plan, raw in additions:
        name = entry["name"]
        write_json(root / PLANS / (name + ".json"), plan)
        (root / STRUCTURES / (name + ".nbt")).write_bytes(gzip.compress(raw, mtime=0))
        library.append(entry)
    write_json(manifest, library)
    print(f"Added {len(additions)} rooms to the library ({len(library)} total).", flush=True)
    return [entry["name"] for entry, _, _ in additions]


def validate_library(root, base=None):
    entries = load(root / MANIFEST)
    if base is not None and entries[:len(base)] != base:
        raise ValueError("The shipped library is append-only. Changing an earlier room can split a saved dungeon cell.")
    seen = set()
    for entry in entries:
        name = entry["name"]
        if not re.fullmatch(r"[a-z][a-z0-9_]{2,30}_[0-9a-f]{8}", name) or name in seen:
            raise ValueError(f"Invalid or duplicate room ID: {name}")
        seen.add(name)
        plan = load(root / PLANS / (name + ".json"))
        template, _, _ = compile_room(plan)
        expected = template.encode()
        actual = gzip.decompress((root / STRUCTURES / (name + ".nbt")).read_bytes())
        digest = sha256(actual).hexdigest()
        if actual != expected or entry != dict(name=plan["slug"] + "_" + digest[:8], title=plan["title"], sha256=digest):
            raise ValueError(f"Room and source blueprint differ: {name}")
    if {path.stem for path in (root / PLANS).glob("*.json")} != seen:
        raise ValueError("Blueprint files and library entries differ.")
    if {path.stem for path in (root / STRUCTURES).glob("*.nbt")} != seen:
        raise ValueError("Structure files and library entries differ.")
    print(f"Verified {len(entries)} reproducible structures and manifest entries.", flush=True)


def run(root, *command, capture=False, check=True):
    result = subprocess.run(command, cwd=root, check=check, text=True, encoding="utf-8",
                            stdout=subprocess.PIPE if capture else None)
    return result.stdout.strip() if capture else result.returncode


def test_native(root, names, log):
    wrapper = root / ("gradlew.bat" if os.name == "nt" else "gradlew")
    log.parent.mkdir(parents=True, exist_ok=True)
    selection = log.with_suffix(".txt")
    selection.write_text("\n".join(names) + "\n", encoding="utf-8")
    print(f"Running native trials. Follow {log}", flush=True)
    with log.open("w", encoding="utf-8") as stream:
        subprocess.run([str(wrapper), "--console=plain", "-Pcoppermine", "-PcopperTests", "-I", "gradle/dungeon-studio.gradle",
                        f"-PstudioLibrary={selection}", "runGameTestServer"],
                       cwd=root, stdout=stream, stderr=subprocess.STDOUT, check=True)
    result = log.read_text(encoding="utf-8", errors="replace")
    for name in names:
        if "STUDIO_LIBRARY_PASS " + name not in result:
            raise ValueError(f"Missing native encounter evidence for {name} in {log}")
    print(f"Native encounter trials passed. Log at {log}", flush=True)


def preflight(remote):
    slug = run(REPO, "gh", "repo", "view", "--json", "nameWithOwner", "--jq", ".nameWithOwner", capture=True)
    push = run(REPO, "git", "remote", "get-url", "--push", remote, capture=True)
    if not re.fullmatch(r"https://github\.com/" + re.escape(slug) + r"(?:\.git)?", push, re.IGNORECASE):
        raise ValueError(f"Expected {remote} to push to https://github.com/{slug}.git")
    run(REPO, "gh", "auth", "status", "--hostname", "github.com", capture=True)
    return slug


def publish(batch, remote, keep_repeat_layouts, slug):
    run(REPO, "git", "fetch", remote, "main")
    base = run(REPO, "git", "rev-parse", "FETCH_HEAD", capture=True)
    suffix = uuid4().hex[:10]
    branch = "codex/underworks-batch-" + suffix
    root = REPO / ".local" / ("underworks-batch-" + suffix)
    run(REPO, "git", "worktree", "add", "-b", branch, str(root), base)
    old_path = root / MANIFEST
    old = load(old_path) if old_path.exists() else []
    names = prepare(root, batch, keep_repeat_layouts)
    if not names:
        print(f"No new rooms to publish. Checkout at {root}")
        return
    validate_library(root, old)
    # Let Gradle verify every pinned cache entry. Share bytes by copying the existing cache.
    from shutil import copytree
    cache = REPO / ".local" / "mod-cache" / "coppermine"
    if cache.is_dir():
        copytree(cache, root / ".local" / "mod-cache" / "coppermine")
    test_native(root, names, root / ".local" / "native-trials.log")
    run(root, "git", "add", "--", str(MANIFEST), str(PLANS), str(STRUCTURES))
    run(root, "git", "diff", "--cached", "--check")
    title = f"Add {len(names)} Underworks library rooms"
    run(root, "git", "commit", "-m", title)
    head = run(root, "git", "rev-parse", "HEAD", capture=True)
    run(root, "git", "push", "-u", remote, branch)
    pr = run(root, "gh", "pr", "create", "--repo", slug, "--base", "main", "--head", branch,
             "--title", title, "--body", "Adds compiled Underworks rooms and their source blueprints. "
             "Offline compilation and the focused native encounter tests passed.", capture=True)
    print(pr, flush=True)
    # Keep the PR open if the target moves while tests are running or repository rules block it.
    run(root, "git", "fetch", remote, "main")
    if run(root, "git", "rev-parse", "FETCH_HEAD", capture=True) != base:
        raise ValueError(f"Main advanced during testing. Update and retest {pr} before merging.")
    run(root, "gh", "pr", "merge", pr, "--repo", slug, "--merge", "--match-head-commit", head)
    run(root, "git", "fetch", remote, "main")
    run(root, "git", "merge-base", "--is-ancestor", head, "FETCH_HEAD")
    print(f"Merged and verified {pr}")


def generate_batch(briefs, count, out):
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
            plan, compiled = generate(brief, "terra", 0, folder, compile_room)
        except ValueError as error:
            if not (folder / "proposal-1.json").is_file():
                raise
            print(f"Rejected draft {index + 1}: {error}", flush=True)
            continue
        emit(folder, plan, compiled)
        print(f"{index + 1}/{count}: {plan['title']}", flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    commands.add_parser("check", help="Verify the checked-in manifest against its plan and NBT files")
    build = commands.add_parser("admit", help="Compile a batch into this checkout without any Git operation")
    upload = commands.add_parser("publish", help="Take an existing batch through native trials, a PR and merge")
    new = commands.add_parser("generate", help="Make one Terra API request per requested draft")
    for command in (build, upload):
        command.add_argument("batch", type=Path)
    for command in (build, upload, new):
        command.add_argument("--keep-repeat-layouts", action="store_true", help="Allow repeated floor plans")
    new.add_argument("--brief", type=Path, required=True, help="Text brief or folder of text briefs")
    new.add_argument("--count", type=int, required=True)
    new.add_argument("--out", type=Path, required=True)
    new.add_argument("--publish", action="store_true", help="Open and merge a PR after native trials pass")
    for command in (new, upload):
        command.add_argument("--remote", default="dev-play")
    args = parser.parse_args()
    try:
        if args.command == "check":
            validate_library(REPO)
        elif args.command == "admit":
            prepare(REPO, args.batch.resolve(), args.keep_repeat_layouts)
            validate_library(REPO)
        elif args.command == "publish":
            publish(args.batch.resolve(), args.remote, args.keep_repeat_layouts, preflight(args.remote))
        else:
            if not 1 <= args.count <= 500:
                raise ValueError("Request 1–500 drafts per run. Each draft uses one Terra call.")
            slug = preflight(args.remote) if args.publish else None
            generate_batch(args.brief, args.count, args.out)
            if args.publish:
                publish(args.out.resolve(), args.remote, args.keep_repeat_layouts, slug)
    except (ValueError, RuntimeError, OSError, subprocess.CalledProcessError) as error:
        parser.exit(1, f"Library stopped: {error}\n")


if __name__ == "__main__":
    main()
