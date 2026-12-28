"""#584: copy Copper & Canvas's finished masters to the orphan `assets/copper-canvas` branch, one batch at a time.

  py -3 scripts/canvas_assets.py plan                 freeze the manifest and the batches; report sizes and times
  py -3 scripts/canvas_assets.py build                make the commits locally (no network)
  py -3 scripts/canvas_assets.py run --remote URL     dry run: list the pushes it would make
  py -3 scripts/canvas_assets.py run --remote URL --live
                                                      push one batch at a time, paced; resumes where it stopped
  py -3 scripts/canvas_assets.py status               progress, throughput, ETA, last error
  py -3 scripts/canvas_assets.py stop                 finish the current batch, then stop
  py -3 scripts/canvas_assets.py verify --remote URL  clone the branch clean and check every file's SHA-256
  py -3 scripts/canvas_assets.py check-tree DIR       check the snapshot chain and the latest snapshot's files

The runbook is docs/canvas-assets.md. Standard library and Git only: no model calls, no other services.

How it holds together:
- plan reads the library (COPPER_CANVAS) once and freezes what goes: the finished masters and their records, the three
  config files and the two fonts with their licence texts. Every other file stays local, with its reason in the
  report. The manifest keeps each file's size, SHA-256 and Git blob id.
- build writes the commits with Git plumbing into its own bare repository under the state folder. The author, dates
  and messages come from the plan, so building again gives the same commit ids. The checkout you run it from is never
  touched.
- run pushes the base commit to assets/copper-canvas, then each batch to the staging branch, oldest first, never
  forced. Before anything it checks the library still matches the manifest and reads the remote branches. A remote
  branch already at one of the plan's commits counts that batch and those before it as sent. This covers a push the
  server accepted just before a crash or a lost connection. Any other remote history pauses the run.
- Between pushes it waits so the average rate stays under --rate-mbps. Git can't cap a single push's speed, so this
  evens the rate out between pushes; it doesn't limit a push's peak.
- Transient network errors are retried with growing waits. Authentication problems, rejected pushes, changed inputs
  and unexpected remote history pause the run at once with a reason and an exit code; nothing is ever deleted or
  forced.
- The checkpoint is written atomically after each confirmed batch, and the lock keeps a second copy from running.
  A lock left by a process that has gone (a crash or a power cut) is taken over safely.
- The upload counts as complete only after verify has cloned the staging branch clean and matched every file.
"""
import argparse
import datetime
import hashlib
import json
import os
import re
import shutil
import socket
import struct
import subprocess
import sys
import tempfile
import time
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
LIBRARY = os.environ.get("COPPER_CANVAS", r"D:\Copperline Assets\Copper-and-Canvas")
STATE = ROOT / ".local" / "canvas-assets"
FONTS_DIR = Path(os.environ.get("WINDIR", r"C:\Windows")) / "Fonts"
BASE_BRANCH = "assets/copper-canvas"
BATCH_MIB = 64
RATE_MBPS = 1.5
RETRIES = 5
BACKOFF = (30, 60, 120, 300, 600)
CONFIG_FILES = ("derived.json", "recolored.json", "states.json")
# Font file -> (family, the licence text file expected in --licence-dir, the licence its name table must declare,
# where this copy comes from). Both are the copies Windows installs, sent as installed: checked Dec 26 against their
# upstream releases' tables (#584).
FONTS = {"ZillaSlab-Bold.ttf": ("Zilla Slab", "ZillaSlab-OFL.txt", "ofl",
                                "as Windows installs it: a glyph subset of Mozilla's v1.002 release, whose hinting "
                                "and OS/2 tables it shares"),
         "NotoSerif-Bold.ttf": ("Noto Serif", "NotoSerif-LICENSE.txt", "apache-2.0",
                                "as Windows installs it: Google's, older than the builds in Google's public Git "
                                "history, whose hinting tables it shares")}
# Licence -> (its name, words its text must hold, lowercased, and words a font's name table declares it by).
LICENCES = {"ofl": ("the SIL Open Font License 1.1", ("sil open font license version 1.1",),
                    ("open font license", "openfontlicense.org", "scripts.sil.org/ofl")),
            "apache-2.0": ("the Apache License 2.0", ("apache license", "version 2.0", "terms and conditions"),
                           ("apache.org/licenses/license-2.0", "apache license, version 2.0"))}
EXCLUDED_FOLDERS = {
    "jobs": "raw model output, requests and receipts (stay local)",
    "history": "superseded masters (later archival review)",
    "editions": "built packs (regenerable; the playable ZIP ships apart)",
    "benchmark": "benchmark and blind review material",
    "review": "contact sheets (regenerable)",
    "scenes": "McBotty captures and logs",
    "blobs": "layout guides derived from the game's textures",
    "trials": "early experiments",
    "pilot": "early experiments",
    "references": "private reference images",
    "logs": "run logs",
    "audit": "local audit output",
}
EXCLUDED_FILES = {"ledger.jsonl": "the spend ledger"}
# A second guard: files shaped like private material are refused even inside masters/. It looks at file and folder
# shapes, not words inside names, since masters mirror game resources (Coppermine has an order_ledger item).
DENY = re.compile(r"(^|/)(ledger|receipts?|requests?|responses?|usage)\.jsonl?$|\.(jsonl|key|pem|pfx|p12|env)$|"
                  r"(^|/)\.env|(^|/)(blind|private|receipts|references|secrets?)/|api[_-]?key|secret|credential|"
                  r"password", re.I)

OK, USAGE, STOPPED, TRANSIENT, AUTH, CHANGED, UNEXPECTED, FAILED, LOCKED = 0, 2, 3, 4, 5, 6, 7, 8, 9
EXIT_MEANING = {
    OK: "done",
    USAGE: "usage or setup problem",
    STOPPED: "stopped on request between batches; run again to resume",
    TRANSIENT: "network errors outlasted the retries; run again to resume",
    AUTH: "authentication or permission failed; fix credentials, then run again",
    CHANGED: "the library changed since the plan; finish or abandon this snapshot, then plan again",
    UNEXPECTED: "the remote branch has history this plan didn't make; nothing was forced; review before going on",
    FAILED: "verification or preflight failed; nothing is marked complete",
    LOCKED: "another copy is running",
}


class Pause(Exception):
    def __init__(self, code, message):
        super().__init__(message)
        self.code = code


# --- small utilities ---------------------------------------------------------------------------------------------

def write_atomic(path, data):
    """Write DATA (str or bytes) to PATH so a crash leaves either the old file or the new one, never half of either."""
    path = Path(path)
    path.parent.mkdir(parents=True, exist_ok=True)
    raw = data.encode("utf-8") if isinstance(data, str) else data
    fd, temp = tempfile.mkstemp(dir=path.parent, prefix=path.name + ".", suffix=".tmp")
    try:
        with os.fdopen(fd, "wb") as handle:
            handle.write(raw)
            handle.flush()
            os.fsync(handle.fileno())
        os.replace(temp, path)
    except BaseException:
        if os.path.exists(temp):
            os.unlink(temp)
        raise
    if os.name != "nt":
        dir_fd = os.open(path.parent, os.O_RDONLY)
        try:
            os.fsync(dir_fd)
        finally:
            os.close(dir_fd)


def remove_tree(path):
    """Delete a folder this tool made, including Git's read-only object files."""
    def writable(function, target, _):
        os.chmod(target, 0o700)
        function(target)
    if Path(path).exists():
        shutil.rmtree(path, onerror=writable)


def dump(data):
    return json.dumps(data, indent=1, sort_keys=True, ensure_ascii=False) + "\n"


def load(path, default=None):
    path = Path(path)
    return json.loads(path.read_text(encoding="utf-8")) if path.is_file() else default


def shown(remote):
    """REMOTE with any user name or token in a URL taken out, for logs and messages."""
    return re.sub(r"(?<=://)[^/@\s]+@", "", str(remote))


def is_local(remote):
    return "://" not in str(remote) and not re.match(r"^[\w.-]+@[\w.-]+:", str(remote)) and Path(remote).exists()


def now():
    return datetime.datetime.now(datetime.timezone.utc).replace(microsecond=0)


def mib(n):
    return n / 2 ** 20


def duration(seconds):
    seconds = int(round(seconds))
    return f"{seconds // 3600}h {seconds % 3600 // 60:02d}m" if seconds >= 3600 else f"{seconds // 60}m {seconds % 60:02d}s"


def hashes(path):
    """(size, SHA-256, Git blob id) of a file, read once."""
    size = os.path.getsize(path)
    sha, blob = hashlib.sha256(), hashlib.sha1(b"blob %d\0" % size)
    with open(path, "rb") as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b""):
            sha.update(chunk)
            blob.update(chunk)
    return size, sha.hexdigest(), blob.hexdigest()


def data_hashes(data):
    return len(data), hashlib.sha256(data).hexdigest(), hashlib.sha1(b"blob %d\0" % len(data) + data).hexdigest()


def png_problem(data):
    """Why DATA isn't a whole PNG (signature, every chunk's CRC, IHDR first, IEND last), or None."""
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        return "not a PNG"
    pos, first = 8, True
    while pos + 12 <= len(data):
        length, kind = struct.unpack(">I4s", data[pos:pos + 8])
        end = pos + 12 + length
        if end > len(data):
            return "truncated chunk"
        if zlib.crc32(data[pos + 4:pos + 8 + length]) != struct.unpack(">I", data[end - 4:end])[0]:
            return f"bad CRC in {kind.decode('latin-1')}"
        if first and kind != b"IHDR":
            return "first chunk is not IHDR"
        first = False
        if kind == b"IEND":
            return None if end == len(data) else "data after IEND"
        pos = end
    return "no IEND"


def font_names(path):
    """The name table of a TrueType or OpenType font: {name id: text}, preferring Windows English entries."""
    data = Path(path).read_bytes()
    count = struct.unpack(">H", data[4:6])[0]
    for index in range(count):
        tag, _, offset, _ = struct.unpack(">4sIII", data[12 + 16 * index:28 + 16 * index])
        if tag == b"name":
            break
    else:
        return {}
    _, records, strings = struct.unpack(">HHH", data[offset:offset + 6])
    names = {}
    for index in range(records):
        platform, _, language, name, length, start = struct.unpack(
            ">HHHHHH", data[offset + 6 + 12 * index:offset + 18 + 12 * index])
        raw = data[offset + strings + start:offset + strings + start + length]
        if platform == 3 and language == 0x409:
            names[name] = raw.decode("utf-16-be", "replace")
        elif platform == 1 and name not in names:
            names[name] = raw.decode("mac_roman", "replace")
    return names


def font_status(path):
    """(the licence it declares, a LICENCES key or None; version; copyright; declared text) from a font's own name
    table (ids 0, 5, 13, 14)."""
    names = font_names(path)
    text = " ".join(names.get(i, "") for i in (13, 14)).strip()
    lowered = text.lower()
    kind = next((key for key, (_, _, marks) in LICENCES.items() if any(mark in lowered for mark in marks)), None)
    return kind, names.get(5, ""), names.get(0, ""), text


def licence_text_matches(path, kind):
    """Whether the licence text file at PATH holds the words LICENCES expects of KIND."""
    lowered = " ".join(Path(path).read_text(encoding="utf-8", errors="replace").lower().split())
    return all(word in lowered for word in LICENCES[kind][1])


# --- planning ----------------------------------------------------------------------------------------------------

def walk(root, *, checkout=False):
    stack = [Path(root)]
    while stack:
        with os.scandir(stack.pop()) as entries:
            for entry in entries:
                if checkout and entry.name == ".git" and Path(entry.path).parent == root:
                    # A linked worktree has a gitfile. Never follow its pointer or traverse Git's own files.
                    if entry.is_dir(follow_symlinks=False):
                        continue
                    if entry.is_file(follow_symlinks=False) and re.fullmatch(
                            rb"gitdir: [^\r\n\0]+\r?\n?", Path(entry.path).read_bytes()):
                        continue
                    raise ValueError("invalid .git marker")
                if entry.is_dir(follow_symlinks=False):
                    stack.append(Path(entry.path))
                elif entry.is_file(follow_symlinks=False):
                    yield Path(entry.path), entry.stat()
                elif checkout:
                    raise ValueError(f"{entry.name}: links and special files are not allowed")


def scan(library, fonts_dir=None, licence_dir=None):
    """(included, excluded, problems). Included: [{path, source, size, sha256, git_blob, mtime_ns}] with the asset
    branch path and the file it comes from. Excluded: {reason: [count, bytes, [paths]]}. Problems: files that must not
    be sent as they are (a broken PNG or record, a name on the deny list)."""
    library = Path(library)
    included, excluded, problems = [], {}, []

    def exclude(reason, rel, size, keep_path=False):
        row = excluded.setdefault(reason, [0, 0, []])
        row[0] += 1
        row[1] += size
        if keep_path and len(row[2]) < 200:
            row[2].append(rel)

    def include(rel, source, stat):
        size, sha, blob = hashes(source)
        included.append(dict(path=rel, source=str(source), size=size, sha256=sha, git_blob=blob,
                             mtime_ns=stat.st_mtime_ns))

    for source, stat in walk(library):
        rel = source.relative_to(library).as_posix()
        top = rel.split("/", 1)[0]
        if rel in CONFIG_FILES:
            include(rel, source, stat)
        elif top == "masters" and source.suffix in (".png", ".json"):
            if DENY.search(rel):
                exclude("refused by the deny list", rel, stat.st_size, keep_path=True)
                problems.append(f"{rel}: name is on the deny list")
                continue
            include(rel, source, stat)
        elif rel in EXCLUDED_FILES:
            exclude(EXCLUDED_FILES[rel], rel, stat.st_size)
        elif top in EXCLUDED_FOLDERS:
            exclude(EXCLUDED_FOLDERS[top], rel, stat.st_size)
        else:
            exclude("not on the allowlist", rel, stat.st_size, keep_path=True)
    for font, (family, licence, kind, _source) in FONTS.items():
        path = Path(fonts_dir or FONTS_DIR) / font
        text = Path(licence_dir) / licence if licence_dir else None
        if not path.is_file():
            exclude("font not installed", f"fonts/{font}", 0, keep_path=True)
            continue
        declares, version, _, declared = font_status(path)
        if declares != kind:
            exclude(f"font declares {declared or 'no licence'}, not {LICENCES[kind][0]} "
                    f"({font}, {version.split(';')[0]})", f"fonts/{font}", path.stat().st_size, True)
        elif text is None or not text.is_file():
            exclude("font's licence text not found locally (--licence-dir)", f"fonts/{font}", path.stat().st_size,
                    True)
        elif not licence_text_matches(text, kind):
            exclude(f"{licence} is not {LICENCES[kind][0]}", f"fonts/{font}", path.stat().st_size, True)
        else:
            include(f"fonts/{font}", path, path.stat())
            include(f"fonts/{licence}", text, text.stat())
    for row in included:
        if row["path"].endswith(".png"):
            problem = png_problem(Path(row["source"]).read_bytes())
            if problem:
                problems.append(f"{row['path']}: {problem}")
        elif row["path"].startswith("masters/") and row["path"].endswith(".json"):
            try:
                if not isinstance(json.loads(Path(row["source"]).read_text(encoding="utf-8")), dict):
                    problems.append(f"{row['path']}: record is not a JSON object")
            except (ValueError, UnicodeDecodeError) as error:
                problems.append(f"{row['path']}: unreadable record ({error.__class__.__name__})")
    included.sort(key=lambda row: row["path"])
    return included, excluded, problems


def batches(files, target):
    """FILES (sorted by path) in runs of about TARGET bytes. A master's PNG and its record stay together, and a file
    bigger than TARGET goes alone."""
    out, current, size, stem = [], [], 0, None
    for row in files:
        this = row["path"].rsplit(".", 1)[0]
        if current and size + row["size"] > target and this != stem:
            out.append(current)
            current, size = [], 0
        current.append(row["path"])
        size += row["size"]
        stem = this
    if current:
        out.append(current)
    return out


def snapshot_id(files):
    return hashlib.sha256("".join(f"{row['path']}\t{row['sha256']}\n" for row in files).encode()).hexdigest()


def staging_branch(snapshot):
    return f"{BASE_BRANCH}-import-{snapshot:04d}"


def font_line(font, notice):
    """ATTRIBUTION.md's line for a font: family, version and copyright (from its name table), licence, source."""
    family, licence, kind, source = FONTS[font]
    version = notice.get("version", "").split(";")[0].strip()
    owner = notice.get("copyright", "").strip().rstrip(".")
    said = ", ".join(part for part in (version, owner) if part)
    return (f"- `fonts/{font}`: {family} Bold{f' ({said})' if said else ''}, under {LICENCES[kind][0]} "
            f"(`fonts/{licence}`), {source}. Sent unmodified.\n")


def base_files(snapshot, sid, fonts, notices=None):
    """The files the base commit and the final batch generate: README, licence, attribution, attributes, manifest.
    NOTICES: {font: {version, copyright}} from the plan."""
    font_lines = "".join(font_line(font, (notices or {}).get(font, {})) for font in fonts) or \
        "- No fonts yet: they join once their licence texts are verified.\n"
    readme = f"""# Copper & Canvas artwork (never merge into main)

This branch holds the finished paintings of Copper & Canvas, Coppermine's resource pack (#504, #584): each master
PNG with its record, the pipeline's config, and the fonts it draws text with. It has its own history, unrelated to
Coppermine's code. Imports arrive through `{BASE_BRANCH}-import-NNNN` branches and one pull request each.

- **Never merge this branch into main.** Git refuses without `--allow-unrelated-histories`.
- **Code work doesn't need it.** `git clone --single-branch --branch main` skips it. In an existing clone, run
  `git config --add remote.origin.fetch "^refs/heads/assets/*"` and later fetches leave it out.
- **To use it with the pipeline,** clone it beside Coppermine and point `COPPER_CANVAS` at the clone:
  `git clone --single-branch --branch {BASE_BRANCH} <url> copper-canvas-art`.
- Every file's SHA-256 is in `manifest/`. Snapshot {snapshot}: `{sid}`.
"""
    licence = """# Artwork licence

Copyright (c) Coppermine's authors. All rights reserved.

The paintings, their records and the config on this branch may be downloaded and used with Coppermine and its
Copper & Canvas resource pack. They may not be redistributed or reused elsewhere without permission. This is the
initial policy, pending a final licensing review (#584).

Third-party files keep their own terms: see ATTRIBUTION.md.
"""
    attribution = f"""# Attribution

- The paintings were made with OpenAI image models from Coppermine's own written descriptions, using layout guides
  traced from the textures they replace. The guides and the raw model output are not on this branch.
- No other resource pack's art was used as input.
- Minecraft is a trademark of Mojang Synergies AB. Create is by the Create team. This branch holds none of their
  files.
{font_lines}"""
    return {"README.md": readme, "LICENSE-ART.md": licence, "ATTRIBUTION.md": attribution,
            ".gitattributes": "# Keep every byte as committed, on every platform.\n* -text\n"}


def public_manifest(plan, files):
    return dump({"snapshot": plan["snapshot"], "snapshot_id": plan["snapshot_id"], "created": plan["created"],
                 "pipeline_commit": plan["pipeline_commit"],
                 "files": [{key: row[key] for key in ("path", "size", "sha256")} for row in files],
                 "excluded": {reason: {"files": row[0], "bytes": row[1]} for reason, row in plan["excluded"].items()}})


def git(*args, cwd=None, env=None, input=None, check=True, git_dir=None):
    """Run Git. Input goes as UTF-8 bytes: text-mode stdin on Windows would turn each newline into CRLF, which
    `update-index --index-info` keeps as part of the path."""
    command = ["git"] + (["--git-dir", str(git_dir)] if git_dir else []) + list(args)
    raw = subprocess.run(command, cwd=cwd, env=env, input=input.encode("utf-8") if input is not None else None,
                         capture_output=True)
    result = subprocess.CompletedProcess(command, raw.returncode, raw.stdout.decode("utf-8", "replace"),
                                         raw.stderr.decode("utf-8", "replace"))
    if check and result.returncode:
        raise RuntimeError(f"git {args[0]} failed: {result.stderr.strip()[:500]}")
    return result


def make_plan(args):
    if args.snapshot != 1:
        raise Pause(USAGE, "only snapshot 1 is built so far: later snapshots must start from the merged base and send "
                           "only changed files (docs/canvas-assets.md, \"Later snapshots\")")
    state = Path(args.state)
    previous = load(state / "plan.json")
    if previous and previous.get("snapshot") == args.snapshot and not args.replace:
        checkpoint = load(state / "checkpoint.json", {})
        if checkpoint.get("confirmed", 0) > 0 and checkpoint.get("state") != "complete":
            raise Pause(USAGE, "this snapshot is part way up; finish it with run, or pass --replace to start over")
    files, excluded, problems = scan(args.library, args.fonts_dir, args.licence_dir)
    if not files:
        raise Pause(USAGE, f"nothing to send under {args.library}")
    pipeline = git("rev-parse", "HEAD", cwd=ROOT, check=False).stdout.strip() or "unknown"
    name = args.author_name or git("config", "user.name", cwd=ROOT, check=False).stdout.strip()
    email = args.author_email or git("config", "user.email", cwd=ROOT, check=False).stdout.strip()
    if not name or not email:
        raise Pause(USAGE, "no Git identity: set git config user.name and user.email, or pass --author-name/--author-email")
    target = int(args.batch_mib * 2 ** 20) if args.batch_bytes is None else args.batch_bytes
    sid = snapshot_id(files)
    plan = {
        "version": 1, "snapshot": args.snapshot, "snapshot_id": sid, "pipeline_commit": pipeline,
        "created": now().strftime("%Y-%m-%dT%H:%M:%S+00:00"), "author": {"name": name, "email": email},
        "base_branch": BASE_BRANCH, "staging_branch": staging_branch(args.snapshot), "batch_bytes": target,
        "fonts": sorted(row["path"][6:] for row in files if row["path"].startswith("fonts/") and
                        row["path"].endswith((".ttf", ".otf"))),
        "font_notices": {row["path"][6:]: dict(zip(("version", "copyright"), font_status(row["source"])[1:3]))
                         for row in files if row["path"].startswith("fonts/") and
                         row["path"].endswith((".ttf", ".otf"))},
        "batches": batches(files, target),
        "excluded": {reason: row for reason, row in sorted(excluded.items())},
        "problems": problems,
    }
    write_atomic(state / "manifest.json", dump({"snapshot_id": sid, "files": files}))
    write_atomic(state / "plan.json", dump(plan))
    for stale in ("build.json", "checkpoint.json"):
        if (state / stale).exists():
            (state / stale).unlink()
    report = plan_report(plan, files, args.rate_mbps)
    write_atomic(state / "report.md", report)
    return plan, files, report


def plan_report(plan, files, rate_mbps):
    total = sum(row["size"] for row in files)
    rows = by_path(files)
    sizes = sorted(sum(rows[path]["size"] for path in batch) for batch in plan["batches"])
    lines = [f"# Copper & Canvas snapshot {plan['snapshot']}: dry-run plan", "",
             f"- Snapshot id: `{plan['snapshot_id']}`; pipeline commit `{plan['pipeline_commit'][:12]}`.",
             f"- Files to send: {len(files):,}, {mib(total):,.1f} MiB ({total / 2 ** 30:.2f} GiB).",
             f"- Batches: {len(sizes)} after the base commit; target {mib(plan['batch_bytes']):.0f} MiB, "
             f"smallest {mib(sizes[0]):.1f}, median {mib(sizes[len(sizes) // 2]):.1f}, largest {mib(sizes[-1]):.1f} MiB.",
             f"- Fonts: {', '.join(plan['fonts']) or 'none'}.", ""]
    kinds = {}
    for row in files:
        kind = "masters (PNG)" if row["path"].endswith(".png") else "records (JSON)" if row["path"].startswith("masters/") \
            else "fonts and licences" if row["path"].startswith("fonts/") else "config"
        kinds.setdefault(kind, [0, 0])
        kinds[kind][0] += 1
        kinds[kind][1] += row["size"]
    lines += ["| Included | Files | MiB |", "|---|---:|---:|"]
    lines += [f"| {kind} | {count:,} | {mib(size):,.1f} |" for kind, (count, size) in sorted(kinds.items())]
    lines += ["", "| Left out | Files | MiB |", "|---|---:|---:|"]
    lines += [f"| {reason} | {row[0]:,} | {mib(row[1]):,.1f} |" for reason, row in plan["excluded"].items()]
    named = [(reason, path) for reason, row in plan["excluded"].items() for path in row[2]]
    if named:
        lines += ["", "Left out by name (local only, not published):"] + [f"- `{path}`: {reason}" for reason, path in named]
    lines += ["", "| Rate | Whole snapshot | One 64 MiB batch |", "|---|---:|---:|"]
    for rate in sorted({rate_mbps, 2.0, 1.5}, reverse=True):
        lines.append(f"| {rate:g} Mbps | {duration(total * 8 / (rate * 1e6))} | "
                     f"{duration(64 * 2 ** 20 * 8 / (rate * 1e6))} |")
    lines += ["", "Times are wire time only: no setup, interruptions or retries. A retried batch costs one batch again.",
              f"Disk: about {mib(total) / 1024:.2f} GiB for the local commits (PNG barely compresses), and twice that "
              "again while verify holds a clean clone and its checkout."]
    if plan["problems"]:
        lines += ["", "**Problems (run refuses to start until they're fixed):**"] + [f"- {p}" for p in plan["problems"]]
    return "\n".join(lines) + "\n"


def by_path(files):
    return {row["path"]: row for row in files}


# --- building ----------------------------------------------------------------------------------------------------

def commit_env(plan):
    author = plan["author"]
    return dict(os.environ, GIT_AUTHOR_NAME=author["name"], GIT_AUTHOR_EMAIL=author["email"],
                GIT_COMMITTER_NAME=author["name"], GIT_COMMITTER_EMAIL=author["email"],
                GIT_AUTHOR_DATE=plan["created"], GIT_COMMITTER_DATE=plan["created"])


def build(state):
    """Make the plan's commits in STATE/work.git: [base, batch 1, ..., batch n]. Same plan, same commit ids."""
    state = Path(state)
    plan, manifest = load(state / "plan.json"), load(state / "manifest.json")
    if not plan:
        raise Pause(USAGE, "no plan: run plan first")
    if plan["problems"]:
        raise Pause(FAILED, "the plan lists problems; fix them and plan again:\n  " + "\n  ".join(plan["problems"]))
    built = load(state / "build.json")
    work = state / "work.git"
    if built and built.get("snapshot_id") == plan["snapshot_id"] and work.is_dir() and all(
            git("cat-file", "-e", sha, git_dir=work, check=False).returncode == 0 for sha in built["commits"]):
        return built
    if not work.is_dir():
        git("init", "-q", "--bare", str(work))
        git("config", "core.compression", "1", git_dir=work)
    files = by_path(manifest["files"])
    generated = base_files(plan["snapshot"], plan["snapshot_id"], plan["fonts"], plan.get("font_notices"))
    generated_dir = state / "generated"
    shutil.rmtree(generated_dir, ignore_errors=True)
    for name, text in generated.items():
        write_atomic(generated_dir / name, text)
    manifest_name = f"manifest/snapshot-{plan['snapshot']:04d}.json"
    write_atomic(generated_dir / manifest_name, public_manifest(plan, manifest["files"]))

    def store(paths):
        """Write the files' blobs, byte for byte (no line-ending filters), and check each one against the manifest's
        id: a file changed since plan stops it."""
        sources = [str(generated_dir / path) if path in generated or path == manifest_name else files[path]["source"]
                   for path in paths]
        ids = git("hash-object", "-w", "--no-filters", "--stdin-paths", git_dir=work, input="\n".join(sources) + "\n").stdout.split()
        for path, blob in zip(paths, ids):
            if path in files and files[path]["git_blob"] != blob:
                raise Pause(CHANGED, f"{path} changed since the plan")
        return list(zip(paths, ids))

    env = commit_env(plan)
    index = state / "index.tmp"
    if index.exists():
        index.unlink()
    env["GIT_INDEX_FILE"] = str(index)
    commits, parent = [], None
    steps = [(sorted(generated), f"Start the Copper & Canvas asset branch, snapshot {plan['snapshot']} (#584)")]
    total = len(plan["batches"])
    for number, batch in enumerate(plan["batches"], 1):
        paths = batch + ([manifest_name] if number == total else [])
        steps.append((paths, f"Add Copper & Canvas masters, snapshot {plan['snapshot']}, batch {number} of {total} (#584)"))
    for paths, message in steps:
        entries = store(paths)
        git("update-index", "--add", "--index-info", git_dir=work, env=env,
            input="".join(f"100644 {blob}\t{path}\n" for path, blob in entries))
        tree = git("write-tree", git_dir=work, env=env).stdout.strip()
        command = ["commit-tree", tree, "-m", message] + (["-p", parent] if parent else [])
        parent = git(*command, git_dir=work, env=env).stdout.strip()
        commits.append(parent)
    index.unlink()
    problems = preflight(work, commits[-1], plan, manifest["files"], generated_dir, manifest_name)
    built = {"snapshot_id": plan["snapshot_id"], "commits": commits, "preflight": problems,
             "bytes": [sum(files[p]["size"] for p in batch) for batch in plan["batches"]]}
    write_atomic(state / "build.json", dump(built))
    return built


def preflight(work, tip, plan, files, generated_dir, manifest_name):
    """Check the whole staged tree before anything is sent: exactly the planned files, each with its planned blob, every
    path allowed, no name on the deny list."""
    expected = {row["path"]: row["git_blob"] for row in files}
    for path in list(base_files(plan["snapshot"], plan["snapshot_id"], plan["fonts"], plan.get("font_notices"))) + [manifest_name]:
        expected[path] = data_hashes((generated_dir / path).read_bytes())[2]
    listed = git("ls-tree", "-r", "--full-tree", tip, git_dir=work).stdout.splitlines()
    tree = {}
    for line in listed:
        meta, path = line.split("\t", 1)
        tree[path] = meta.split()[2]
    problems = [f"{path}: missing from the staged tree" for path in sorted(set(expected) - set(tree))]
    problems += [f"{path}: in the staged tree but not planned" for path in sorted(set(tree) - set(expected))]
    problems += [f"{path}: staged content differs from the plan" for path in sorted(set(tree) & set(expected))
                 if tree[path] != expected[path]]
    for path in tree:
        top = path.split("/", 1)[0]
        allowed = path in CONFIG_FILES or path in expected and (top in ("masters", "fonts", "manifest") or "/" not in path)
        if not allowed:
            problems.append(f"{path}: not on the allowlist")
        if DENY.search(path):
            problems.append(f"{path}: name is on the deny list")
    return problems


# --- the lock ----------------------------------------------------------------------------------------------------

def process_started(pid):
    """When process PID started (an opaque number), or None when no such process is running."""
    if os.name == "nt":
        import ctypes
        from ctypes import wintypes
        kernel = ctypes.windll.kernel32
        handle = kernel.OpenProcess(0x1000, False, pid)  # PROCESS_QUERY_LIMITED_INFORMATION
        if not handle:
            return None
        try:
            code = wintypes.DWORD()
            if not kernel.GetExitCodeProcess(handle, ctypes.byref(code)) or code.value != 259:  # STILL_ACTIVE
                return None
            times = [wintypes.FILETIME() for _ in range(4)]
            if not kernel.GetProcessTimes(handle, *(ctypes.byref(t) for t in times)):
                return None
            return (times[0].dwHighDateTime << 32) | times[0].dwLowDateTime
        finally:
            kernel.CloseHandle(handle)
    try:
        os.kill(pid, 0)
    except ProcessLookupError:
        return None
    except PermissionError:
        pass
    try:
        return int(Path(f"/proc/{pid}/stat").read_text().rsplit(")", 1)[1].split()[19])
    except (OSError, IndexError, ValueError):
        return 0


class Lock:
    """One writer per state folder. The lock names its process and when it started, so a lock left by a process that
    has gone (or a reused process id) is recognised as stale and taken over."""

    def __init__(self, state):
        self.path = Path(state) / "lock.json"

    def __enter__(self):
        self.path.parent.mkdir(parents=True, exist_ok=True)
        mine = {"pid": os.getpid(), "host": socket.gethostname(), "started": process_started(os.getpid()),
                "since": now().isoformat()}
        for _ in range(2):
            try:
                fd = os.open(self.path, os.O_CREAT | os.O_EXCL | os.O_WRONLY)
            except FileExistsError:
                try:
                    held = load(self.path, {})
                except ValueError:
                    # Empty or half written: its writer died between creating and filling it, or is filling it now.
                    if time.time() - self.path.stat().st_mtime < 60:
                        raise Pause(LOCKED, "another copy is starting; try again in a minute")
                    held = {"host": mine["host"]}
                if held.get("host") != mine["host"]:
                    raise Pause(LOCKED, f"locked by {held.get('host')}; if that machine is off, delete {self.path}")
                if held.get("pid") and process_started(held["pid"]) == held.get("started") is not None:
                    raise Pause(LOCKED, f"another copy (process {held['pid']}) is running since {held.get('since')}")
                self.path.unlink(missing_ok=True)
                continue
            with os.fdopen(fd, "w", encoding="utf-8") as handle:
                handle.write(dump(mine))
                handle.flush()
                os.fsync(handle.fileno())
            return self
        raise Pause(LOCKED, "couldn't take the lock")

    def __exit__(self, *exc):
        try:
            held = load(self.path, {})
        except ValueError:
            held = {}
        if held.get("pid") == os.getpid():
            self.path.unlink(missing_ok=True)


# --- running -----------------------------------------------------------------------------------------------------

def classify(stderr):
    """transient, auth, rejected or other, from a failed push's or ls-remote's error text."""
    text = stderr.lower()
    if re.search(r"authentication failed|permission denied|could not read username|invalid username|403|401|"
                 r"access denied|not authorized|repository not found", text):
        return "auth"
    if re.search(r"\[rejected\]|non-fast-forward|fetch first|failed to update ref|protected branch|"
                 r"pre-receive hook declined|gh006|stale info", text):
        return "rejected"
    if re.search(r"could not resolve host|timed out|timeout|connection (reset|refused|closed|was aborted)|"
                 r"rpc failed|early eof|remote end hung up|unexpected disconnect|http/2 stream|ssl|tls|"
                 r"50[0234]|429|temporarily|network is unreachable|broken pipe|operation too slow", text):
        return "transient"
    return "other"


class Runner:
    def __init__(self, args):
        self.state = Path(args.state)
        self.args = args
        self.plan = load(self.state / "plan.json")
        self.manifest = load(self.state / "manifest.json")
        if not self.plan:
            raise Pause(USAGE, "no plan: run plan first")
        self.checkpoint = load(self.state / "checkpoint.json", {})
        self.log_path = self.state / "progress.log"

    def log(self, event, **fields):
        stamp = now().strftime("%Y-%m-%d %H:%M:%SZ")
        text = " ".join([stamp, event] + [f"{key}={value}" for key, value in fields.items()])
        print(text, flush=True)
        with open(self.log_path, "a", encoding="utf-8") as handle:
            handle.write(text + "\n")

    def save(self, **changes):
        self.checkpoint.update(changes, updated=now().isoformat())
        write_atomic(self.state / "checkpoint.json", dump(self.checkpoint))

    def stop_requested(self):
        return (self.state / "STOP").exists()

    def wait(self, seconds):
        """Sleep, a second at a time, so a stop request ends the wait."""
        end = time.monotonic() + seconds
        while time.monotonic() < end:
            if self.stop_requested():
                raise Pause(STOPPED, EXIT_MEANING[STOPPED])
            time.sleep(min(1.0, end - time.monotonic()))

    def inputs_unchanged(self):
        """Pause if any file in the manifest changed since the plan: size and time first, the hash when they moved."""
        for row in self.manifest["files"]:
            source = Path(row["source"])
            try:
                stat = source.stat()
            except OSError:
                raise Pause(CHANGED, f"{row['path']} is gone from the library")
            if stat.st_size == row["size"] and stat.st_mtime_ns == row["mtime_ns"]:
                continue
            if hashes(source)[1] != row["sha256"]:
                raise Pause(CHANGED, f"{row['path']} changed since the plan")

    def remote_heads(self, remote):
        refs = [f"refs/heads/{self.plan['base_branch']}", f"refs/heads/{self.plan['staging_branch']}"]
        for attempt in range(self.args.retries + 1):
            result = git("ls-remote", remote, *refs, check=False)
            if result.returncode == 0:
                heads = dict(reversed(line.split("\t", 1)) for line in result.stdout.splitlines() if "\t" in line)
                return heads.get(refs[0]), heads.get(refs[1])
            kind = classify(result.stderr)
            if kind == "auth":
                raise Pause(AUTH, f"reading {shown(remote)}: {result.stderr.strip()[:300]}")
            if kind != "transient" or attempt == self.args.retries:
                raise Pause(TRANSIENT if kind == "transient" else USAGE,
                            f"reading {shown(remote)}: {result.stderr.strip()[:300]}")
            self.log("retry", what="read remote", wait=self.backoff(attempt))
            self.wait(self.backoff(attempt))

    def backoff(self, attempt):
        steps = self.args.backoff
        return steps[min(attempt, len(steps) - 1)]

    def pending(self, commits, base_head, staging_head):
        """The indexes of COMMITS still to push (0 is the base), from what the remote branches hold. A branch at one of
        the plan's commits confirms it and everything before it; any other history pauses the run."""
        if staging_head is not None and staging_head not in commits[1:]:
            raise Pause(UNEXPECTED, f"{self.plan['staging_branch']} on the remote is at {staging_head[:12]}, "
                                    f"which this plan didn't make")
        if base_head is None:
            base_done = False
        elif base_head == commits[0]:
            base_done = True
        elif self.git_is_ancestor(commits[0], base_head):
            base_done = True  # the base has moved on from ours: an import merged into it
        else:
            raise Pause(UNEXPECTED, f"{self.plan['base_branch']} on the remote is {base_head[:12]}, "
                                    f"not this plan's base {commits[0][:12]}")
        start = commits.index(staging_head) + 1 if staging_head else 1
        return ([] if base_done else [0]) + list(range(start, len(commits)))

    def git_is_ancestor(self, older, newer):
        result = git("merge-base", "--is-ancestor", older, newer, git_dir=self.state / "work.git", check=False)
        return None if result.returncode > 1 else result.returncode == 0

    def fault(self, when, number):
        """Test hook: CANVAS_ASSETS_FAULT=exit-before-push:N or exit-after-push:N ends the process abruptly there."""
        if os.environ.get("CANVAS_ASSETS_FAULT") == f"{when}:{number}":
            os._exit(70)

    def push(self, remote, commit, branch, number):
        """Push one commit, retrying transient failures. A failure followed by the remote showing the commit (the
        server took it but the answer was lost) counts as done."""
        fail = os.environ.get("CANVAS_ASSETS_FAIL", "")  # test hook: "N:K" fails batch N's first K tries
        for attempt in range(self.args.retries + 1):
            self.fault("exit-before-push", number)
            if fail and fail.split(":")[0] == str(number) and attempt < int(fail.split(":")[1]):
                result = subprocess.CompletedProcess([], 128, "", "fatal: unable to access: Could not resolve host")
            else:
                result = git("-c", "pack.window=0", "push", "--porcelain", remote,
                             f"{commit}:refs/heads/{branch}", git_dir=self.state / "work.git", check=False)
            if result.returncode == 0:
                return attempt
            kind = classify(result.stderr + result.stdout)
            if kind in ("transient", "rejected"):
                try:
                    base_head, staging_head = self.remote_heads(remote)
                except Pause:
                    base_head = staging_head = None
                if commit in (base_head, staging_head):
                    self.log("lost-ack", batch=number, note="the remote already has it")
                    return attempt
            if kind == "auth":
                raise Pause(AUTH, f"push of batch {number}: {result.stderr.strip()[:300]}")
            if kind == "rejected":
                raise Pause(UNEXPECTED, f"push of batch {number} was rejected: {result.stderr.strip()[:300]}")
            if kind != "transient":
                raise Pause(USAGE, f"push of batch {number} failed: {result.stderr.strip()[:300]}")
            if attempt == self.args.retries:
                raise Pause(TRANSIENT, f"push of batch {number}: {result.stderr.strip()[:300]}")
            pause = self.backoff(attempt)
            self.save(retries=self.checkpoint.get("retries", 0) + 1, last_error=result.stderr.strip()[:300])
            self.log("retry", batch=number, attempt=attempt + 1, wait=f"{pause}s", error=kind)
            self.wait(pause)

    def run(self):
        remote = self.args.remote
        built = build(self.state)
        if built["preflight"]:
            raise Pause(FAILED, "preflight found problems:\n  " + "\n  ".join(built["preflight"][:20]))
        commits, sizes = built["commits"], [0] + built["bytes"]
        live = self.args.live or is_local(remote)
        if not live:
            total = sum(sizes)
            print(f"Dry run: nothing is sent without --live. Snapshot {self.plan['snapshot']} to {shown(remote)}:")
            for number, (commit, size) in enumerate(zip(commits, sizes)):
                branch = self.plan["base_branch"] if number == 0 else self.plan["staging_branch"]
                print(f"  {'base' if number == 0 else f'batch {number:>3}'}  {commit[:12]}  {mib(size):7.1f} MiB  "
                      f"-> {branch}")
            print(f"  {mib(total):,.1f} MiB in {len(commits)} pushes; about "
                  f"{duration(total * 8 / (self.args.rate_mbps * 1e6))} at {self.args.rate_mbps:g} Mbps")
            return OK
        (self.state / "STOP").unlink(missing_ok=True)
        self.inputs_unchanged()
        base_head, staging_head = self.remote_heads(remote)
        todo = self.pending(commits, base_head, staging_head)
        if (self.checkpoint.get("snapshot_id"), self.checkpoint.get("remote")) != (self.plan["snapshot_id"], shown(remote)):
            # A new snapshot or another remote (a rehearsal before the live run): start the record afresh.
            self.checkpoint = {"snapshot_id": self.plan["snapshot_id"], "retries": 0}
        rate = self.args.rate_mbps * 1e6 / 8
        confirmed = [n for n in range(len(commits)) if n not in todo]
        self.save(remote=shown(remote), batches=len(commits) - 1, confirmed=len([n for n in confirmed if n]),
                  confirmed_bytes=sum(sizes[n] for n in confirmed), total_bytes=sum(sizes), state="running",
                  paused_reason=None, exit_code=None)
        self.log("start", snapshot=self.plan["snapshot"], remote=shown(remote),
                 done=f"{len([n for n in confirmed if n])}/{len(commits) - 1}", rate=f"{self.args.rate_mbps:g}Mbps")
        started = time.monotonic()
        sent = 0
        for position, number in enumerate(todo):
            if self.stop_requested():
                raise Pause(STOPPED, EXIT_MEANING[STOPPED])
            branch = self.plan["base_branch"] if number == 0 else self.plan["staging_branch"]
            began = time.monotonic()
            retries = self.push(remote, commits[number], branch, number)
            took = time.monotonic() - began
            self.fault("exit-after-push", number)
            sent += sizes[number]
            confirmed.append(number)
            confirmed_bytes = sum(sizes[n] for n in confirmed)
            elapsed = time.monotonic() - started
            average = sent / elapsed if elapsed else rate
            left = sum(sizes[n] for n in todo[position + 1:])
            self.save(confirmed=len([n for n in confirmed if n]), confirmed_bytes=confirmed_bytes,
                      last_batch_seconds=round(took, 1), last_error=None)
            self.log("sent", batch=f"{number}/{len(commits) - 1}", mib=f"{mib(sizes[number]):.1f}",
                     seconds=f"{took:.0f}", confirmed=f"{mib(confirmed_bytes):.0f}/{mib(sum(sizes)):.0f}MiB",
                     throughput=f"{average * 8 / 1e6:.2f}Mbps", eta=duration(left / min(rate, average or rate)),
                     retries=retries)
            if position < len(todo) - 1:
                self.wait(max(0.0, sizes[number] / rate - took))
        self.save(state="sent")
        self.log("sent-all", note="verifying from a clean clone")
        return self.verify(remote)

    def verify(self, remote):
        """Clone the staging branch clean and check it holds exactly the planned files, byte for byte."""
        built = load(self.state / "build.json")
        if not built:
            raise Pause(USAGE, "nothing built yet")
        files = self.manifest["files"]
        generated_dir = self.state / "generated"
        expected = {row["path"]: row["sha256"] for row in files}
        for path in generated_dir.rglob("*"):
            if path.is_file():
                expected[path.relative_to(generated_dir).as_posix()] = hashlib.sha256(path.read_bytes()).hexdigest()
        target = Path(tempfile.mkdtemp(prefix="verify-", dir=self.state))
        try:
            result = git("-c", "core.autocrlf=false", "clone", "-q", "--single-branch", "--no-tags", "--branch",
                         self.plan["staging_branch"], remote, str(target / "tree"), check=False)
            if result.returncode:
                raise Pause(TRANSIENT if classify(result.stderr) == "transient" else FAILED,
                            f"clone for verify: {result.stderr.strip()[:300]}")
            tree = target / "tree"
            head = git("rev-parse", "HEAD", cwd=tree).stdout.strip()
            problems = []
            if head != built["commits"][-1]:
                problems.append(f"the branch is at {head[:12]}, not the plan's last commit {built['commits'][-1][:12]}")
            if git("merge-base", "--is-ancestor", built["commits"][0], head, cwd=tree, check=False).returncode:
                problems.append("the base commit isn't in the branch's history")
            found = {}
            for path, _ in walk(tree):
                rel = path.relative_to(tree).as_posix()
                if not rel.startswith(".git/"):
                    found[rel] = hashes(path)[1]
            problems += [f"{p}: missing" for p in sorted(set(expected) - set(found))]
            problems += [f"{p}: not in the plan" for p in sorted(set(found) - set(expected))]
            problems += [f"{p}: SHA-256 differs" for p in sorted(set(found) & set(expected)) if found[p] != expected[p]]
        finally:
            remove_tree(target)
        if problems:
            self.save(state="verify-failed", verify_problems=problems[:50])
            raise Pause(FAILED, "verify found problems:\n  " + "\n  ".join(problems[:20]))
        self.save(state="complete", verified=now().isoformat(), verify_problems=[])
        self.log("complete", files=len(expected), note="every file matches the manifest")
        return OK


ROOT_FILES = (".gitattributes", "README.md", "LICENSE-ART.md", "ATTRIBUTION.md")
FONT_FILES = {f"fonts/{name}" for font, (_, licence, _, _) in FONTS.items() for name in (font, licence)}


def unique_fields(pairs):
    obj = dict(pairs)
    if len(obj) != len(pairs):
        raise ValueError("duplicate JSON field")
    return obj


# Windows rejects these device names even with an extension. Check them on every host.
DEVICE = re.compile(r"(?:con|prn|aux|nul|com[1-9¹²³]|lpt[1-9¹²³]|conin\$|conout\$)", re.IGNORECASE)


def inventory_rows(files):
    """Check paths even in earlier snapshots where a bad row could be absent from today's checkout."""
    if not isinstance(files, list) or not files:
        raise ValueError("expected a nonempty file list")
    rows, seen = {}, set()
    for row in files:
        if not isinstance(row, dict) or row.keys() != {"path", "size", "sha256"}:
            raise ValueError("public inventory rows must contain only path, size and sha256")
        name = row["path"]
        if not isinstance(name, str):
            raise ValueError("invalid inventory path")
        master = name.startswith("masters/") and name.endswith((".png", ".json"))
        if (not (master or name in CONFIG_FILES or name in FONT_FILES) or DENY.search(name)
                or re.search(r'[\x00-\x1f\x7f\\:*?"<>|]', name)
                or any(not part or part.startswith(".") or part.endswith((" ", "."))
                       or DEVICE.fullmatch(part.partition(".")[0].rstrip()) for part in name.split("/"))):
            raise ValueError("unsafe or disallowed inventory path")
        if name.casefold() in seen:
            raise ValueError(f"{name}: duplicate inventory path")
        seen.add(name.casefold())
        if (type(row["size"]) is not int or row["size"] < 0 or not isinstance(row["sha256"], str)
                or not re.fullmatch("[0-9a-f]{64}", row["sha256"])):
            raise ValueError(f"{name}: invalid size or SHA-256")
        rows[name] = row
    for font, (_, licence, _, _) in FONTS.items():
        if (f"fonts/{font}" in rows) != (f"fonts/{licence}" in rows):
            raise ValueError(f"{font} and {licence} must be listed together")
    return rows


def check_manifests(manifests, problems):
    """Check cumulative inventories from 0001. Compare parents to recomputed IDs, never to an unchecked claim."""
    previous, parent_id = {}, None
    for number, path in enumerate(manifests, 1):
        if path.name != f"snapshot-{number:04d}.json":
            raise ValueError(f"{path.name}: expected snapshot-{number:04d}.json")
        try:
            doc = json.loads(path.read_text(encoding="utf-8"), object_pairs_hook=unique_fields)
            if not isinstance(doc, dict) or type(doc.get("snapshot")) is not int or doc["snapshot"] != number:
                raise ValueError("wrong snapshot number")
            rows = inventory_rows(doc.get("files"))
        except ValueError as error:
            raise ValueError(f"{path.name}: {error}") from error
        sid = snapshot_id([rows[name] for name in sorted(rows)])
        if doc.get("snapshot_id") != sid:
            problems.append(f"{path.name}: its snapshot id doesn't match its file list")
        if number == 1:
            if "based_on" in doc:
                problems.append(f"{path.name}: the first snapshot cannot have a parent")
        else:
            parent = doc.get("based_on")
            if (not isinstance(parent, dict) or type(parent.get("snapshot")) is not int
                    or parent["snapshot"] != number - 1 or parent.get("snapshot_id") != parent_id):
                problems.append(f"{path.name}: wrong parent snapshot or id")
            changed = parent.get("changed") if isinstance(parent, dict) else None
            delta = {name for name in previous.keys() | rows.keys() if previous.get(name) != rows.get(name)}
            if (not isinstance(changed, list) or not all(isinstance(name, str) for name in changed)
                    or len(changed) != len(delta) or set(changed) != delta):
                problems.append(f"{path.name}: based_on.changed must list each added, modified or removed path once")
        previous, parent_id = rows, sid
    return previous


def check_tree(folder):
    """Check manifest lineage, then verify only the newest inventory against the files in this checkout."""
    folder = Path(folder)
    problems = []
    try:
        paths = {path.relative_to(folder).as_posix(): path for path, _ in walk(folder, checkout=True)}
        directory = folder / "manifest"
        manifests = sorted(directory.iterdir()) if directory.is_dir() else []
        if not manifests:
            return ["no manifest/snapshot-*.json"]
        listed = check_manifests(manifests, problems)
    except (OSError, ValueError) as error:
        return problems + [str(error)]
    problems += [f"{name}: missing" for name in ROOT_FILES if name not in paths]
    for rel, path in paths.items():
        if DENY.search(rel):
            problems.append(f"{rel}: name is on the deny list")
        if rel in listed:
            size, sha, _ = hashes(path)
            if (size, sha) != (listed[rel]["size"], listed[rel]["sha256"]):
                problems.append(f"{rel}: SHA-256 differs from the manifest")
            elif rel.endswith(".png"):
                problem = png_problem(path.read_bytes())
                if problem:
                    problems.append(f"{rel}: {problem}")
        elif rel not in ROOT_FILES and path.parent != directory and rel != ".github/workflows/assets.yml":
            problems.append(f"{rel}: not in the manifest")
    problems += [f"{rel}: listed but missing" for rel in sorted(listed.keys() - paths.keys())]
    for font, (_, licence, kind, _) in FONTS.items():
        face, notice = f"fonts/{font}", f"fonts/{licence}"
        if face not in listed or face not in paths or notice not in paths:
            continue
        try:
            if font_status(paths[face])[0] != kind:
                problems.append(f"{face}: font does not declare {LICENCES[kind][0]}")
            if not licence_text_matches(paths[notice], kind):
                problems.append(f"{notice}: expected {LICENCES[kind][0]}")
        except (OSError, struct.error, ValueError):
            problems.append(f"{face}: unreadable font or licence")
    return problems


def status(state):
    state = Path(state)
    plan, checkpoint, lock = load(state / "plan.json"), load(state / "checkpoint.json", {}), load(state / "lock.json")
    if not plan:
        return "No plan yet."
    lines = [f"Snapshot {plan['snapshot']} ({plan['snapshot_id'][:12]}): {len(plan['batches'])} batches to "
             f"{plan['staging_branch']}."]
    if checkpoint:
        total, done = checkpoint.get("total_bytes") or 1, checkpoint.get("confirmed_bytes", 0)
        lines.append(f"State: {checkpoint.get('state')}; batches confirmed {checkpoint.get('confirmed', 0)}/"
                     f"{checkpoint.get('batches')}; {mib(done):,.0f} of {mib(total):,.0f} MiB ({100 * done / total:.0f}%); "
                     f"retries {checkpoint.get('retries', 0)}; remote {checkpoint.get('remote')}.")
        if checkpoint.get("paused_reason"):
            lines.append(f"Paused: {checkpoint['paused_reason']} (exit {checkpoint.get('exit_code')}: "
                         f"{EXIT_MEANING.get(checkpoint.get('exit_code'), '')}).")
        if checkpoint.get("last_error"):
            lines.append(f"Last error: {checkpoint['last_error']}")
    else:
        lines.append("Nothing sent yet.")
    if lock:
        alive = process_started(lock.get("pid", 0)) == lock.get("started") is not None
        lines.append(f"Lock: process {lock.get('pid')} since {lock.get('since')} ({'running' if alive else 'gone: stale'}).")
    log = state / "progress.log"
    if log.is_file():
        lines += ["Last log lines:"] + ["  " + line for line in log.read_text(encoding="utf-8").splitlines()[-5:]]
    return "\n".join(lines)


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    sub = parser.add_subparsers(dest="command", required=True)
    commands = {name: sub.add_parser(name) for name in ("plan", "build", "run", "status", "stop", "verify")}
    for command in commands.values():
        command.add_argument("--state", default=str(STATE), help="state folder (default .local/canvas-assets)")
    sub.add_parser("check-tree").add_argument("folder", help="a checked-out asset branch")
    plan = commands["plan"]
    plan.add_argument("--library", default=LIBRARY, help="the art library (default COPPER_CANVAS)")
    plan.add_argument("--snapshot", type=int, default=1)
    plan.add_argument("--batch-mib", type=float, default=BATCH_MIB)
    plan.add_argument("--batch-bytes", type=int, help=argparse.SUPPRESS)
    plan.add_argument("--fonts-dir", default=str(FONTS_DIR))
    plan.add_argument("--licence-dir", "--ofl-dir", dest="licence_dir",
                      help="folder holding each font's licence text: " +
                           ", ".join(row[1] for row in FONTS.values()))
    plan.add_argument("--author-name")
    plan.add_argument("--author-email")
    plan.add_argument("--replace", action="store_true", help="plan again over a snapshot that is part way up")
    for name in ("plan", "run"):
        commands[name].add_argument("--rate-mbps", type=float, default=RATE_MBPS)
    for name in ("run", "verify"):
        commands[name].add_argument("--remote", required=True, help="Git URL, or a local bare repository to rehearse")
        commands[name].add_argument("--retries", type=int, default=RETRIES)
        commands[name].add_argument("--backoff", type=lambda text: [float(x) for x in text.split(",")],
                                    default=list(BACKOFF), help="seconds between retries, comma separated")
    commands["run"].add_argument("--live", action="store_true", help="really push (a local repository needs none)")
    args = parser.parse_args(argv)
    if args.command == "check-tree":
        problems = check_tree(args.folder)
        print("\n".join(problems) if problems else "The tree matches its manifest.")
        return FAILED if problems else OK
    state = Path(args.state)
    try:
        if args.command == "plan":
            with Lock(state):  # never replace the plan under a running build, upload or verify (#643 review)
                _, _, report = make_plan(args)
            print(report)
            return OK
        if args.command == "status":
            print(status(state))
            return OK
        if args.command == "stop":
            write_atomic(state / "STOP", now().isoformat() + "\n")
            print("Stop requested: the run finishes its current batch, then stops (exit 3). Run again to resume.")
            return OK
        if args.command == "build":
            with Lock(state):
                built = build(state)
            print(f"Built {len(built['commits'])} commits; tip {built['commits'][-1][:12]}; "
                  f"preflight: {'clean' if not built['preflight'] else str(len(built['preflight'])) + ' problems'}.")
            return FAILED if built["preflight"] else OK
        with Lock(state):
            runner = Runner(args)
            try:
                return runner.run() if args.command == "run" else runner.verify(args.remote)
            except Pause as pause:
                if (state / "checkpoint.json").exists() or args.command == "run":
                    runner.save(state="paused", paused_reason=str(pause).splitlines()[0][:300], exit_code=pause.code)
                    runner.log("paused", exit=pause.code, reason=str(pause).splitlines()[0][:200])
                raise
    except Pause as pause:
        print(f"{pause}\nexit {pause.code}: {EXIT_MEANING[pause.code]}", file=sys.stderr)
        return pause.code
    except KeyboardInterrupt:
        print("Interrupted. Run again to resume.", file=sys.stderr)
        return STOPPED


if __name__ == "__main__":
    sys.exit(main())
