"""Coppermine glue for McBotty: build revisions as play jars and run them in disposable QA client folders.

python coppermine_client.py build REV [REV ...] [--blind RUN_DIR] [--offline]
    Build each revision in a separate worktree (.local/mcbotty/build-tree) and stage its jar for -PcopperPlay.
    With --blind and two or more revisions, the builds get random labels sealed in RUN_DIR (see blind.py).
python coppermine_client.py prepare NAME --bridge-jar JAR
    Rebuild runs/qa-client-NAME from tools/mcbotty/template and the MineClient Bridge jar.
python coppermine_client.py launch NAME DIGEST [--log FILE] [--offline] [--window WIDTHxHEIGHT]
    Run that staged jar in runs/qa-client-NAME through runClient -PqaClient=NAME. Blocks until the client exits.
    --window sizes the game window (default 854x480). GUI scale N needs a window at least 320N x 240N, so scale 3
    needs 960x720 or larger.

prepare deletes only folders it made itself, which carry a marker file. Played worlds in runs/coppermine-client are
never used. launch always turns on the bridge's process-local input, so nothing reaches the real keyboard or mouse.
"""
import argparse
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
TEMPLATE = HERE / "template"
MARKER = ".mcbotty-disposable"
NAME = re.compile(r"[a-z0-9][a-z0-9-]{0,39}")
# The client takes its base game and its other mods from these files in the launching checkout.
LOCKS = ("pack.lock.json", "coppermine/mods.lock.json")

sys.path.insert(0, str(HERE))
import blind  # noqa: E402


def client_dir(name, root=ROOT):
    if not NAME.fullmatch(name):
        raise SystemExit(f"client name must be a short lowercase name such as 'pilot', not {name!r}")
    return Path(root) / "runs" / f"qa-client-{name}"


def prepare(name, bridge_jar, root=ROOT, template=TEMPLATE):
    target = client_dir(name, root)
    bridge_jar = Path(bridge_jar)
    if not bridge_jar.is_file():
        raise SystemExit(f"no bridge jar at {bridge_jar}")
    if target.exists():
        if not (target / MARKER).is_file():
            raise SystemExit(f"refusing to replace {target}: McBotty did not create it")
        shutil.rmtree(target)
    shutil.copytree(template, target)
    (target / MARKER).write_text("Made by tools/mcbotty. Deleted and rebuilt by every prepare.\n", encoding="utf-8")
    (target / "mods").mkdir(exist_ok=True)
    shutil.copyfile(bridge_jar, target / "mods" / bridge_jar.name)
    return target


def gradle(tree, offline):
    wrapper = [str(Path(tree) / "gradlew.bat")] if os.name == "nt" else ["sh", str(Path(tree) / "gradlew")]
    return wrapper + (["--offline"] if offline else [])


def lock_mismatches(tree, root=ROOT):
    """The lock files whose content differs between a build tree and the launching checkout."""
    def text(path):
        return path.read_bytes().replace(b"\r\n", b"\n") if path.is_file() else None
    return [name for name in LOCKS if text(Path(tree) / name) != text(Path(root) / name)]


def run_version(root=ROOT):
    return json.loads((Path(root) / "coppermine/pack.json").read_text(encoding="utf-8"))["version"]


def build(revision, offline, root=ROOT):
    """Build one revision and stage it where -PcopperPlay looks. Returns its record for blind.seal."""
    tree = root / ".local/mcbotty/build-tree"
    if tree.exists():
        # The build tree is McBotty's own; generated files left by the last build must not block the checkout.
        subprocess.run(["git", "-C", str(tree), "checkout", "-q", "-f", "--detach", revision], check=True)
    else:
        subprocess.run(["git", "-C", str(root), "worktree", "add", "-q", "--detach", str(tree), revision], check=True)
    commit = subprocess.run(["git", "-C", str(tree), "rev-parse", "HEAD"], check=True, capture_output=True,
                            text=True).stdout.strip()
    # A revision with different locks would compile against its own mods but run with this checkout's.
    mismatched = lock_mismatches(tree, root)
    if mismatched:
        raise SystemExit(f"{revision} differs from this checkout in {', '.join(mismatched)}; run it from a matching one")
    if (root / ".local/mod-cache").is_dir() and not (tree / ".local/mod-cache").is_dir():
        shutil.copytree(root / ".local/mod-cache", tree / ".local/mod-cache")
    subprocess.run(gradle(tree, offline) + ["--project-cache-dir", ".gradle/copper-release", "-Pcoppermine",
                                            "-PcopperRelease", "jar", "--console=plain", "-q"], cwd=tree, check=True)
    jar = tree / "build/copper-release/libs" / f"coppermine-{run_version(tree)}.jar"
    data = jar.read_bytes()
    digest = hashlib.sha256(data).hexdigest()
    # -PcopperPlay looks for this checkout's version in the file name, whatever revision built the jar.
    target = root / ".local/play-runtime" / digest / f"coppermine-{run_version(root)}.jar"
    target.parent.mkdir(parents=True, exist_ok=True)
    if not target.exists():
        target.write_bytes(data)
    return {"commit": commit, "digest": digest, "revision": revision}


def window_size(text):
    match = re.fullmatch(r"(\d{3,4})x(\d{3,4})", text or "")
    if not match:
        raise SystemExit("--window takes WIDTHxHEIGHT, such as 1280x720")
    return int(match[1]), int(match[2])


def size_window(target, width, height):
    """Size a client's window. NeoForge opens its early loading window at the size in config/fml.toml and Minecraft
    keeps that window, so the vanilla overrideWidth and overrideHeight options alone do not change it."""
    fml = target / "config/fml.toml"
    text = fml.read_text(encoding="utf-8") if fml.is_file() else ""
    for key, value in (("earlyWindowWidth", width), ("earlyWindowHeight", height)):
        line = f"{key} = {value}"
        text, found = re.subn(rf"(?m)^{key}\s*=.*$", line, text)
        if not found:
            text += ("" if text.endswith("\n") or not text else "\n") + line + "\n"
    fml.parent.mkdir(parents=True, exist_ok=True)
    fml.write_text(text, encoding="utf-8")
    options = target / "options.txt"
    lines = options.read_text(encoding="utf-8").splitlines() if options.is_file() else []
    wanted = {"overrideWidth": width, "overrideHeight": height}
    lines = [f"{line.split(':', 1)[0]}:{wanted[line.split(':', 1)[0]]}" if line.split(":", 1)[0] in wanted else line
             for line in lines]
    lines += [f"{key}:{value}" for key, value in wanted.items() if not any(l.startswith(key + ":") for l in lines)]
    options.write_text("\n".join(lines) + "\n", encoding="utf-8")


def launch(name, digest, log=None, offline=False, root=ROOT, window=(854, 480)):
    if not re.fullmatch(r"[a-f0-9]{64}", digest):
        raise SystemExit("digest must be a 64-character sha256")
    target = client_dir(name, root)
    if not (target / MARKER).is_file():
        raise SystemExit(f"prepare {name} first")
    size_window(target, *window)
    env = dict(os.environ, MINECLIENT_BRIDGE_ISOLATED_INPUT="true")
    command = gradle(root, offline) + ["-Pcoppermine", f"-PcopperPlay={digest}", f"-PqaClient={name}", "runClient",
                                       "--console=plain"]
    if log:
        Path(log).parent.mkdir(parents=True, exist_ok=True)
        with open(log, "w", encoding="utf-8") as out:
            return subprocess.run(command, cwd=root, env=env, stdout=out, stderr=subprocess.STDOUT).returncode
    return subprocess.run(command, cwd=root, env=env).returncode


def main(argv):
    parser = argparse.ArgumentParser(prog="coppermine_client")
    sub = parser.add_subparsers(dest="cmd", required=True)
    p = sub.add_parser("build")
    p.add_argument("revisions", nargs="+")
    p.add_argument("--blind", metavar="RUN_DIR")
    p.add_argument("--offline", action="store_true")
    p = sub.add_parser("prepare")
    p.add_argument("name")
    p.add_argument("--bridge-jar", required=True)
    p = sub.add_parser("launch")
    p.add_argument("name")
    p.add_argument("digest")
    p.add_argument("--log")
    p.add_argument("--offline", action="store_true")
    p.add_argument("--window", default="854x480", help="WIDTHxHEIGHT, such as 1280x720 for GUI scale 3")
    args = parser.parse_args(argv)

    if args.cmd == "build":
        builds = {revision: build(revision, args.offline) for revision in args.revisions}
        if args.blind:
            labels = blind.seal(builds, args.blind)
            print("sealed", ", ".join(f"{label}={digest[:12]}" for label, digest in sorted(labels.items())))
        else:
            for revision, record in builds.items():
                print(revision, record["commit"][:12], record["digest"])
        return 0
    if args.cmd == "prepare":
        print("prepared", prepare(args.name, args.bridge_jar))
        return 0
    return launch(args.name, args.digest, args.log, args.offline, window=window_size(args.window))


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
