"""Coppermine glue for McBotty: build revisions as play jars and run them in disposable QA client and server folders.

python coppermine_client.py build REV [REV ...] [--blind RUN_DIR] [--offline]
    Build each revision in a separate worktree (.local/mcbotty/build-tree) and stage its jar for -PcopperPlay.
    With --blind and two or more revisions, the builds get random labels sealed in RUN_DIR (see blind.py).
python coppermine_client.py prepare NAME --bridge-jar JAR [--user PLAYER] [--port PORT]
    Rebuild runs/qa-client-NAME from tools/mcbotty/template and the MineClient Bridge jar. --user gives the client its
    own offline player name (default Dev) and --port its own bridge port (default 38121), so two clients can run at once.
python coppermine_client.py packs NAME [PACK ...]
    Give runs/qa-client-NAME exactly these resource packs (ZIPs or folders, lowest priority first) from its next
    launch. "mod_resources" may appear among them; no packs means the game's own resources only.
python coppermine_client.py launch NAME DIGEST [--log FILE] [--offline] [--window WIDTHxHEIGHT] [--heap SIZE]
    Run that staged jar in runs/qa-client-NAME through runClient -PqaClient=NAME. Blocks until the client exits.
    --window sizes the game window (default 854x480). GUI scale N needs a window at least 320N x 240N, so scale 3
    needs 960x720 or larger. --heap caps the client's Java heap, 4G unless given; 3584M
    also ran a two-player session (#484).
python coppermine_client.py prepare-server NAME --eula-file FILE [--port PORT] [--rcon-port PORT] [--level-type ID]
                                           [--seed SEED]
    Rebuild runs/qa-server-NAME: a loopback-only, offline-mode dedicated server with RCON on loopback for scenarios.
    --eula-file is the operator's already accepted Minecraft EULA file, copied as it is; this tool never accepts it.
python coppermine_client.py launch-server NAME DIGEST [--log FILE] [--offline] [--heap SIZE]
    Run that staged jar in runs/qa-server-NAME through runServer -PqaServer=NAME. Blocks until the server stops.
    --heap caps the server's Java heap, 2G unless given: enough for one player (#389). Two-player runs pass 3G.

prepare and prepare-server delete only folders they made themselves, which carry a marker file. Played worlds in
runs/coppermine-client and runs/coppermine-server are never used. launch always turns on the bridge's process-local
input, so nothing reaches the real keyboard or mouse. The RCON password is random, stays in the server folder's
server.properties, and is never printed.
"""
import argparse
import hashlib
import json
import os
import re
import secrets
import shutil
import subprocess
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
TEMPLATE = HERE / "template"
MARKER = ".mcbotty-disposable"
NAME = re.compile(r"[a-z0-9][a-z0-9-]{0,39}")
PLAYER = re.compile(r"[A-Za-z0-9_]{3,16}")
CLIENT_SETTINGS = "mcbotty-client.json"
BRIDGE_PORT = 38121
# The client takes its base game and its other mods from these files in the launching checkout.
LOCKS = ("pack.lock.json", "coppermine/mods.lock.json")

sys.path.insert(0, str(HERE))
import blind  # noqa: E402


def client_dir(name, root=ROOT):
    if not NAME.fullmatch(name or ""):
        raise SystemExit(f"client name must be a short lowercase name such as 'pilot', not {name!r}")
    return Path(root) / "runs" / f"qa-client-{name}"


def server_dir(name, root=ROOT):
    if not NAME.fullmatch(name or ""):
        raise SystemExit(f"server name must be a short lowercase name such as 'pair', not {name!r}")
    return Path(root) / "runs" / f"qa-server-{name}"


def fresh(target):
    """Empty a folder McBotty made, or refuse one it did not."""
    if target.exists():
        if not (target / MARKER).is_file():
            raise SystemExit(f"refusing to replace {target}: McBotty did not create it")
        shutil.rmtree(target)


def port(value, what):
    if not isinstance(value, int) or not 1024 < value < 65536:
        raise SystemExit(f"{what} must be a port number between 1025 and 65535, not {value!r}")
    return value


def prepare(name, bridge_jar, root=ROOT, template=TEMPLATE, user=None, bridge_port=BRIDGE_PORT):
    target = client_dir(name, root)
    bridge_jar = Path(bridge_jar)
    if not bridge_jar.is_file():
        raise SystemExit(f"no bridge jar at {bridge_jar}")
    if user is not None and not PLAYER.fullmatch(user):
        raise SystemExit(f"--user takes a player name of 3-16 letters, digits or _, not {user!r}")
    port(bridge_port, "--port")
    fresh(target)
    shutil.copytree(template, target)
    (target / MARKER).write_text("Made by tools/mcbotty. Deleted and rebuilt by every prepare.\n", encoding="utf-8")
    (target / "mods").mkdir(exist_ok=True)
    shutil.copyfile(bridge_jar, target / "mods" / bridge_jar.name)
    bridge = target / "config/mineclient-bridge.json"
    settings = json.loads(bridge.read_text(encoding="utf-8")) if bridge.is_file() else {"enabled": True, "host": "127.0.0.1"}
    if settings.get("port", BRIDGE_PORT) != bridge_port:
        settings["port"] = bridge_port
        bridge.parent.mkdir(parents=True, exist_ok=True)
        bridge.write_text(json.dumps(settings, separators=(",", ":")), encoding="utf-8")
    if user is not None:
        (target / CLIENT_SETTINGS).write_text(json.dumps({"user": user}) + "\n", encoding="utf-8")
    return target


def client_user(target):
    """The offline player name prepare gave this client, or None for the development default."""
    settings = Path(target) / CLIENT_SETTINGS
    user = json.loads(settings.read_text(encoding="utf-8")).get("user") if settings.is_file() else None
    if user is not None and not PLAYER.fullmatch(user):
        raise SystemExit(f"{settings} names an invalid player {user!r}; prepare the client again")
    return user


SERVER_PROPERTIES = """# Made by tools/mcbotty for a disposable two-player check. Offline mode, so loopback only.
server-ip=127.0.0.1
server-port={port}
online-mode=false
enforce-secure-profile=false
motd=Coppermine McBotty QA server
level-name=world
level-type={level_type}
level-seed={seed}
gamemode=survival
spawn-protection=0
view-distance=8
simulation-distance=6
max-players=4
function-permission-level=4
enable-command-block=false
sync-chunk-writes=false
enable-rcon=true
rcon.port={rcon_port}
rcon.password={password}
broadcast-rcon-to-ops=false
"""


def prepare_server(name, eula_file, root=ROOT, server_port=25601, rcon_port=25611, level_type="coppermine:hub", seed=""):
    target = server_dir(name, root)
    eula_file = Path(eula_file)
    if not eula_file.is_file() or not re.search(r"(?m)^eula=true\s*$", eula_file.read_text(encoding="utf-8")):
        raise SystemExit("--eula-file must be the operator's already accepted EULA file; McBotty never accepts it")
    port(server_port, "--port")
    port(rcon_port, "--rcon-port")
    if server_port == rcon_port:
        raise SystemExit("the game and RCON ports must differ")
    if not re.fullmatch(r"[a-z0-9_.-]+:[a-z0-9_/.-]+", level_type):
        raise SystemExit(f"--level-type takes a world preset id such as coppermine:hub, not {level_type!r}")
    if not re.fullmatch(r"-?[0-9A-Za-z]{0,32}", str(seed)):
        raise SystemExit(f"--seed takes a short seed, not {seed!r}")
    fresh(target)
    target.mkdir(parents=True)
    (target / MARKER).write_text("Made by tools/mcbotty. Deleted and rebuilt by every prepare-server.\n", encoding="utf-8")
    shutil.copyfile(eula_file, target / "eula.txt")
    (target / "server.properties").write_text(SERVER_PROPERTIES.format(
        port=server_port, rcon_port=rcon_port, level_type=level_type, seed=seed, password=secrets.token_urlsafe(24)),
        encoding="utf-8")
    # Load mods one at a time, as the GameTest server does: FTB's parallel mod constructors write Architectury's
    # packet codec maps without a lock, and a lost entry breaks party sync for the players who join.
    (target / "config").mkdir()
    (target / "config/fml.toml").write_text("maxThreads = 1\n", encoding="utf-8")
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
    # Resolve names such as HEAD here: inside the build tree they would mean its own last checkout.
    wanted = subprocess.run(["git", "-C", str(root), "rev-parse", "--verify", f"{revision}^{{commit}}"], check=True,
                            capture_output=True, text=True).stdout.strip()
    tree = root / ".local/mcbotty/build-tree"
    if tree.exists():
        # The build tree is McBotty's own; generated files left by the last build must not block the checkout.
        subprocess.run(["git", "-C", str(tree), "checkout", "-q", "-f", "--detach", wanted], check=True)
    else:
        subprocess.run(["git", "-C", str(root), "worktree", "add", "-q", "--detach", str(tree), wanted], check=True)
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


def set_packs(name, packs, root=ROOT):
    """Give a prepared client exactly these resource packs, lowest priority first, from the next launch on.

    Each pack is a ZIP or a folder, copied into the client's own resourcepacks folder. "mod_resources" may appear in
    the list to place the mods' own resources among the packs; otherwise it goes first, just above vanilla.
    """
    target = client_dir(name, root)
    if not (target / MARKER).is_file():
        raise SystemExit(f"prepare {name} first")
    folder = target / "resourcepacks"
    if folder.exists():
        shutil.rmtree(folder)
    folder.mkdir()
    ids = ["vanilla"] + ([] if "mod_resources" in packs else ["mod_resources"])
    for pack in packs:
        if pack == "mod_resources":
            ids.append(pack)
            continue
        pack = Path(pack)
        if pack.is_dir():
            shutil.copytree(pack, folder / pack.name)
        elif pack.is_file():
            shutil.copyfile(pack, folder / pack.name)
        else:
            raise SystemExit(f"no resource pack at {pack}")
        ids.append(f"file/{pack.name}")
    options = target / "options.txt"
    lines = options.read_text(encoding="utf-8").splitlines() if options.is_file() else []
    wanted = {"resourcePacks": json.dumps(ids, ensure_ascii=False, separators=(",", ":")), "incompatibleResourcePacks": "[]"}
    lines = [line for line in lines if line.split(":", 1)[0] not in wanted]
    lines += [f"{key}:{value}" for key, value in wanted.items()]
    options.write_text("\n".join(lines) + "\n", encoding="utf-8")
    return ids


CLIENT_HEAP = "4G"  # the owner's default for every QA client
SERVER_HEAP = "2G"  # the owner's default for a one-player QA server; #389 measured a live set under 0.85 GB


def heap_size(text):
    if text is not None and not re.fullmatch(r"[1-9][0-9]?G|[1-9][0-9]{3,4}M", text):
        raise SystemExit("--heap takes a size such as 3G or 3584M")
    return text


def digest_of(digest):
    if not re.fullmatch(r"[a-f0-9]{64}", digest or ""):
        raise SystemExit("digest must be a 64-character sha256")
    return digest


def run_gradle(command, root, log, env=None):
    if log:
        Path(log).parent.mkdir(parents=True, exist_ok=True)
        with open(log, "w", encoding="utf-8") as out:
            return subprocess.run(command, cwd=root, env=env, stdin=subprocess.DEVNULL, stdout=out,
                                  stderr=subprocess.STDOUT).returncode
    return subprocess.run(command, cwd=root, env=env).returncode


def launch(name, digest, log=None, offline=False, root=ROOT, window=(854, 480), heap=None):
    digest_of(digest)
    target = client_dir(name, root)
    if not (target / MARKER).is_file():
        raise SystemExit(f"prepare {name} first")
    size_window(target, *window)
    env = dict(os.environ, MINECLIENT_BRIDGE_ISOLATED_INPUT="true")
    user = client_user(target)
    command = gradle(root, offline) + ["-Pcoppermine", f"-PcopperPlay={digest}", f"-PqaClient={name}"] \
        + ([f"-PqaUser={user}"] if user else []) + ([f"-PqaHeap={heap_size(heap)}"] if heap else []) \
        + ["runClient", "--console=plain"]
    return run_gradle(command, root, log, env)


def launch_server(name, digest, log=None, offline=False, root=ROOT, heap=None):
    digest_of(digest)
    target = server_dir(name, root)
    if not (target / MARKER).is_file():
        raise SystemExit(f"prepare-server {name} first")
    command = gradle(root, offline) + ["-Pcoppermine", f"-PcopperPlay={digest}", f"-PqaServer={name}"] \
        + ([f"-PqaHeap={heap_size(heap)}"] if heap else []) + ["runServer", "--console=plain"]
    return run_gradle(command, root, log)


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
    p.add_argument("--user", help="offline player name, 3-16 letters, digits or _ (default: the development name Dev)")
    p.add_argument("--port", type=int, default=BRIDGE_PORT, help="bridge port; give each client its own")
    p = sub.add_parser("packs")
    p.add_argument("name")
    p.add_argument("packs", nargs="*", help="ZIPs or folders, lowest priority first; may include mod_resources")
    p = sub.add_parser("launch")
    p.add_argument("name")
    p.add_argument("digest")
    p.add_argument("--log")
    p.add_argument("--offline", action="store_true")
    p.add_argument("--window", default="854x480", help="WIDTHxHEIGHT, such as 1280x720 for GUI scale 3")
    p.add_argument("--heap", default=CLIENT_HEAP, help=f"Java heap cap, such as 3G (default {CLIENT_HEAP})")
    p = sub.add_parser("prepare-server")
    p.add_argument("name")
    p.add_argument("--eula-file", required=True, help="the operator's already accepted eula.txt")
    p.add_argument("--port", type=int, default=25601)
    p.add_argument("--rcon-port", type=int, default=25611)
    p.add_argument("--level-type", default="coppermine:hub", help="world preset id")
    p.add_argument("--seed", default="")
    p = sub.add_parser("launch-server")
    p.add_argument("name")
    p.add_argument("digest")
    p.add_argument("--log")
    p.add_argument("--offline", action="store_true")
    p.add_argument("--heap", default=SERVER_HEAP, help=f"Java heap cap, such as 3G (default {SERVER_HEAP})")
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
        print("prepared", prepare(args.name, args.bridge_jar, user=args.user, bridge_port=args.port))
        return 0
    if args.cmd == "packs":
        print("resource packs", ", ".join(set_packs(args.name, args.packs)))
        return 0
    if args.cmd == "prepare-server":
        print("prepared", prepare_server(args.name, args.eula_file, server_port=args.port, rcon_port=args.rcon_port,
                                         level_type=args.level_type, seed=args.seed))
        return 0
    if args.cmd == "launch-server":
        return launch_server(args.name, args.digest, args.log, args.offline, heap=args.heap)
    return launch(args.name, args.digest, args.log, args.offline, window=window_size(args.window), heap=args.heap)


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
