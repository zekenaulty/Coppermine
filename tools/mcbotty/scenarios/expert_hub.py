"""One fresh seed-263 Expert admission, Ocean visit, restart and revisit. Run twice in separate receipts."""
import argparse
import errno
import hashlib
import json
import math
import os
from pathlib import Path
import platform
import re
import secrets
import shutil
import socket
import struct
import subprocess
import sys
import tempfile
from collections import Counter
import time
import tomllib
import uuid
from contextlib import ExitStack, contextmanager

HERE = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(HERE))
import coppermine_client as qa  # noqa: E402
import rcon  # noqa: E402
import ui  # noqa: E402
import world_files  # noqa: E402

ACTOR = "QA_Alpha"
PLAYER = uuid.UUID("641a4220-ec21-3b77-86b6-9d3780a5d00d")
WORDS = list(struct.unpack(">4i", PLAYER.bytes))
OCEAN = "coppermine:home_ocean"
CONFIG = "config/coppermine-server.toml"


def check(condition, message):
    if not condition:
        raise RuntimeError(message)


def sha(path):
    with path.open("rb") as inp:
        return hashlib.file_digest(inp, "sha256").hexdigest()


def files(folder):
    return {str(p.relative_to(folder)): sha(p) for p in sorted(folder.rglob("*")) if p.is_file()}


def ports():
    with ExitStack() as stack:
        values = []
        for _ in range(3):
            sock = stack.enter_context(socket.socket())
            sock.bind(("127.0.0.1", 0))
            values.append(sock.getsockname()[1])
        return values


def identity(path):
    return [(s.st_dev, s.st_ino) for s in (path.lstat(), (path / qa.MARKER).lstat())]


def check_mounts(path, mountinfo):
    # st_dev alone does not detect bind mounts on the same filesystem.
    for row in mountinfo.splitlines():
        target = Path(re.sub(r"\\([0-7]{3})", lambda m: chr(int(m[1], 8)), row.split()[4]))
        check(not target.is_relative_to(path), f"mount inside QA tree: {target}")


def validate_tree(path, original):
    check(path.resolve() == path and identity(path) == original, f"replaced QA directory or marker: {path}")
    check(not path.is_mount() and not (path / qa.MARKER).is_symlink(), "unexpected mount or marker")
    check_mounts(path, Path("/proc/self/mountinfo").read_text())
    for node in path.rglob("*"):
        check(not node.is_symlink() and not node.is_mount(), f"unsafe QA path: {node}")


def exploration(ledger):
    # Protected Hub travel earns no credit (#604). Even the first Ocean landing
    # can precede the first chunk visit recorded by ExplorationSkill.
    atlas = ledger.get("TravelAtlas", {})
    return {"charted": atlas.get("Charted", 0), "discoveries": atlas.get("Discoveries", 0)}


def arrived(status, dimension):
    return (status.get("in_world") and status.get("world", {}).get("dimension") == dimension
            and status.get("screen", {}).get("present") is False)


def verify_start(first):
    check(first["pos"] == [.5, 64, 31.5], "expected Hub spawn")
    check(first["charted"] == first["discoveries"] == 0, "unexpected Hub exploration credit")
    check(first["home"].get("Next", [0] * 4)[:3] == [0, 0, 0], "prior non-Wilds allocation")
    check(first["dimension"] == "minecraft:overworld" and not first["home"].get("Homes")
          and not first["home"].get("StarterMembers"), "expected untouched Hub")
    check(sorted(first["items"].values()) == [["coppermine:workshop_manual", 1],
                                             ["minecraft:written_book", 1]], first["items"])


def starter():
    rows = """
        stone_pickaxe stone_axe coppermine:stone_hammer stone_shovel stone_hoe
        oak_sapling*6 birch_sapling*3 spruce_sapling*3 bread*12 wheat_seeds*8 sugar_cane*4
        kelp*2 bamboo cactus sweet_berries*2 melon_seeds pumpkin_seeds bone_meal*8 torch*16
        bucket dirt*8 sand*4 coppermine:spring coppermine:flax_seeds*2
        coppermine:companion_golem coppermine:omni_tool"""
    result = {}
    for i, entry in enumerate(rows.split()):
        name, _, count = entry.partition("*")
        result[i] = [name if ":" in name else "minecraft:" + name, int(count or 1)]
    return result


def parse_barrel(reply):
    # The starter stacks have no nested inventories. Reject unexpected or truncated shapes.
    slots = re.findall(r"\bSlot: (\d+)b", reply)
    ids = re.findall(r'\bid: "([^"]+)"', reply)
    counts = re.findall(r"\bcount: (\d+)\b", reply)
    check(reply.rstrip().endswith("]") and slots and len(slots) == len(set(slots)) == len(ids) == len(counts),
          "ambiguous barrel reply")
    return {int(slot): [name, int(n)] for slot, name, n in zip(slots, ids, counts)}


def verify_stores(first, expected, current):
    check(current["barrel"] == expected, "barrel contents changed")
    original = Counter(tuple(item) for item in first["items"].values())
    original[("minecraft:bucket", 1)] += 1
    check(Counter(tuple(item) for item in current["items"].values()) == original, "player stock changed")


def wait_for(test, timeout, description):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        if result := test():
            return result
        time.sleep(1)
    raise TimeoutError(description)


def verify_build(text, commit, digest):
    records = re.findall(r"^\S+ ([0-9a-f]{12}) ([0-9a-f]{64})$", text, re.MULTILINE)
    check(records == [(commit[:12], digest)], "expected one matching McBotty build record")


def verify_profile(admission, reopened):
    for key in ("packs", "effective"):
        check(admission[key] and admission[key] == reopened[key], f"changed {key} on restart")
    old = admission["book"]
    current = reopened["book"].copy()
    # FTB Quests writes an empty chapter group list on the first save. Permit just
    # the exact generated bytes if this optional file was absent on admission.
    group = "chapter_groups.snbt"
    if group not in old and group in current:
        check(current.pop(group) == "e57d8311aec9f524911ed1313cabf138bb7fa5a2d3ba985a00a2a267ff35ef78",
              "unexpected generated chapter groups")
    check("data.snbt" in old and any(k.startswith("chapters/") for k in old)
          and current == old, "missing or changed Expert quest book")


class Run:
    def __init__(self, args):
        self.args = args
        self.out = args.evidence.resolve()
        self.out.mkdir(parents=True, exist_ok=False)
        self.name = "hub-" + secrets.token_hex(8)
        self.server = qa.server_dir(self.name)
        self.client = qa.client_dir(self.name)
        self.world = self.server / "world"
        self.report = dict(name=self.name, digest=args.digest, actor=ACTOR, seed=263, preset="coppermine:hub",
                           timings={}, exits=[], cleaned=False)
        self.owned = {}
        self.launches = {}
        self.report["platform"] = platform.platform()
        self.report["python"] = platform.python_version()
        self.report["utc"] = time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime())

    def record(self):
        (self.out / "report.json").write_text(json.dumps(self.report, indent=2) + "\n")

    @contextmanager
    def phase(self, step):
        start = time.monotonic()
        print(step, self.name, flush=True)
        self.report["stage"] = step
        self.record()
        try:
            yield
        finally:
            self.report["timings"][step] = round(time.monotonic() - start, 3)
            self.record()

    def prepare(self):
        runs = self.server.parent
        check(runs.resolve() == runs and not runs.is_mount(), "private checkout with a real runs directory required")
        jar = qa.ROOT / ".local/play-runtime" / self.args.digest / f"coppermine-{qa.run_version()}.jar"
        check(sha(jar) == self.args.digest, "runtime mismatch")
        self.report["packaged"] = qa.run_version()
        tree = qa.ROOT / ".local/mcbotty/build-tree"
        packaged = tree / "build/copper-release/libs" / jar.name
        check(sha(packaged) == self.args.digest and not qa.lock_mismatches(tree), "build provenance mismatch")
        self.report["source"] = subprocess.check_output(["git", "-C", tree, "rev-parse", "HEAD"], text=True).strip()
        verify_build(self.args.build_log.read_text(errors="replace"), self.report["source"], self.args.digest)
        self.report["drivers"] = {f: sha(HERE / f) for f in ("coppermine_client.py", "ui.py", "rcon.py", "mcbotty.py")}
        self.report["jdk"] = subprocess.run(["java", "-version"], text=True, capture_output=True,
                                              check=True).stderr.splitlines()[-3:]
        self.report["patches"] = files(HERE / "bridge")
        self.report.update(bridge=sha(self.args.bridge_jar), scenario=sha(Path(__file__)),
                           locks={f: sha(qa.ROOT / f) for f in qa.LOCKS},
                           checkout=subprocess.check_output(["git", "-C", qa.ROOT, "rev-parse", "HEAD"], text=True).strip())
        self.report["mods"] = {}
        for mod in json.loads((qa.ROOT / qa.LOCKS[1]).read_text())["mods"]:
            digest = sha(qa.ROOT / ".local/mod-cache/coppermine" / mod["filename"])
            check(digest == mod["sha256"], mod["filename"])
            self.report["mods"][mod["id"]] = [mod.get("side", "both"), digest]
        self.game, self.console, self.bridge = self.report["ports"] = ports()
        # prepare() normally replaces existing marked directories. Stage inside a new private
        # parent, then claim each final name exclusively before placing even the first file.
        with tempfile.TemporaryDirectory(dir=runs) as staging:
            qa.prepare_server(self.name, self.args.eula_file, staging, self.game, self.console, seed="263")
            qa.prepare(self.name, self.args.bridge_jar, staging, user=ACTOR, bridge_port=self.bridge)
            for target in (self.server, self.client):
                target.mkdir()
                for entry in (Path(staging) / "runs" / target.name).iterdir():
                    entry.rename(target / entry.name)
                self.owned[target] = identity(target)
        (self.server / CONFIG).write_text("[playtesting]\nplaytestEquipmentKit = false\nprovingGroundOpen = false\n[worldEdit]\npermissionLevel = 2\n")
        props = self.server / "server.properties"
        props.write_text(props.read_text().replace("view-distance=8", "view-distance=3")
                         .replace("simulation-distance=6", "simulation-distance=3"))
        self.remote = rcon.Rcon.for_server(self.server)
        self.session = ui.Session(self.client, self.out / "actor", ACTOR)

    def start(self, stage, client=False):
        target = self.client if client else self.server
        validate_tree(target, self.owned[target])
        command = "launch" if client else "launch-server"
        with (self.out / (stage + ".log")).open("w") as log:
            proc = subprocess.Popen([sys.executable, HERE / "coppermine_client.py", command, self.name,
                                     self.args.digest, "--offline"], cwd=qa.ROOT, stdin=subprocess.DEVNULL,
                                    stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
        self.launches[proc] = (stage, target)
        self.report.setdefault("wrappers", {})[stage] = proc.pid
        self.record()

        def ready():
            check(proc.poll() is None, f"{stage} exited before ready")
            pid = rcon.listener(self.bridge) if client else rcon.server_process(self.server)
            if not pid:
                return False
            check(Path(f"/proc/{pid}/cwd").resolve() == target, f"unexpected listener for {stage}")
            if client:
                try:
                    return self.session.screen_class().endswith("TitleScreen")
                except (OSError, TimeoutError):
                    return False
            logs = (target / "logs/latest.log").read_text(errors="replace")
            return "Done (" in logs and "FTB Quests reads config/ftbquests/quests" in logs
        wait_for(ready, 1800 if client else 900, stage)
        if client:
            self.isolated()
        return proc

    def isolated(self, joined=False):
        status = self.session.status()
        iso = status["input_isolation"]
        check(iso["enabled"] and iso["mode"] == "process_local_virtual", "virtual input required")
        if joined:
            check(str(PLAYER) == status["player"]["uuid"], "unexpected client identity")
        self.report["window"] = status["window"]

    def quarantine(self):
        # A failed run never becomes reusable. Stop only processes still tied to our
        # fresh paths. Inconclusive ownership stays visible for operator reconciliation.
        self.report["failed"] = self.report.get("stage", "bootstrap")
        errors = self.report["shutdown_errors"] = []
        for proc, (stage, target) in reversed(self.launches.items()):
            if proc.poll() is not None:
                continue
            try:
                validate_tree(target, self.owned[target])
                client = target == self.client
                pid = rcon.listener(self.bridge) if client else rcon.server_process(self.server)
                check(pid and Path(f"/proc/{pid}/cwd").resolve() == target, "unconfirmed owner")
                if client:
                    self.session.act("abort", "release-all")
                    self.session.act("abort", "close")
                else:
                    self.remote.close()
                    self.remote.stop()
                self.exited(proc)
            except (Exception, SystemExit) as error:
                errors.append([stage, type(error).__name__])
        self.record()
        print(f"Quarantined {self.name}. Inspect local report and listeners before cleanup.", file=sys.stderr)

    def cmd(self, command):
        reply = self.remote.command(command)
        with (self.out / "server.jsonl").open("a") as log:
            log.write(json.dumps([self.report["stage"], command, reply]) + "\n")
        return reply

    def stop(self, proc):
        self.remote.stop()
        self.exited(proc)
        log = (self.server / "logs/latest.log").read_text(errors="replace")
        check("All dimensions are saved" in log, "save not confirmed")

    def exited(self, proc):
        code = proc.wait(timeout=180)
        self.report["exits"].append(code)
        check(code == 0, f"launch exited {code}")

    def profile(self, stage):
        live = self.cmd("coppermine difficulty")
        history = self.cmd("coppermine difficulty history")
        journal = json.loads((self.world / "coppermine-industrial.json").read_text())
        logs = (self.server / "logs/latest.log").read_text(errors="replace")
        check("Industry • expert" in live and "After restart" not in live, live)
        check(journal["active"] == "expert" and not journal.get("pending")
              and "activated" in history and "queued" in history, history)
        check("Coppermine expert world: FTB Quests reads config/ftbquests/quests-expert" in logs, "quest fallback")
        check(not json.loads((self.server / "ops.json").read_text()), "operator found")
        configs = [p for p in (self.server / CONFIG, self.world / "serverconfig/coppermine-server.toml") if p.exists()]
        effective = {}
        for path in configs:
            config = tomllib.loads(path.read_text())
            effective[str(path.relative_to(self.server))] = hashlib.sha256(
                json.dumps(config, sort_keys=True).encode()).hexdigest()
            check(config["worldEdit"]["permissionLevel"] == 2, "WorldEdit not restricted")
            settings = config["playtesting"]
            check(settings["playtestEquipmentKit"] is False and settings["provingGroundOpen"] is False, settings)
        check(configs and "0 of a max" in self.cmd("list"), "unexpected admission or missing config")
        self.report[stage] = dict(history=journal, packs=self.cmd("datapack list enabled"),
                                  settings={str(p.relative_to(self.server)): sha(p) for p in configs}, effective=effective,
                                  book=files(self.server / "config/ftbquests/quests-expert"))

    def absent(self):
        data = world_files.read(self.world / "level.dat")["Data"]
        generation = data["WorldGenSettings"]
        check(generation["seed"] == 263, "unexpected seed")
        generator = generation["dimensions"]["minecraft:overworld"]["generator"]
        check(generator["type"] == "minecraft:flat" and generator["settings"]["biome"] == "minecraft:the_void"
              and not generator["settings"]["layers"] and data["GameType"] == 0
              and [data[k] for k in ("SpawnX", "SpawnY", "SpawnZ")] == [0, 64, 31], "expected Survival Hub")
        self.report["worldgen"] = generation
        self.report["world"] = {k: data[k] for k in ("Time", "GameType", "Difficulty", "DataPacks", "GameRules")}
        check(not data.get("Player"), "integrated world")
        for folder in ("playerdata", "stats", "advancements", "ftbteams/player", "ftbteams/party"):
            check(not any((self.world / folder).glob("*")), f"prior {folder}")
        for path in self.world.rglob("*"):
            if not path.is_file():
                continue
            check(str(PLAYER) not in path.name, "prior actor file")
            if path.suffix == ".snbt":
                text = path.read_text()
                check(str(PLAYER) not in text and ACTOR not in text, f"prior team data in {path}")
            if path.parent.name == "data" and path.suffix == ".dat":
                record = world_files.read(path)
                check(str(WORDS) not in str(record) and str(PLAYER) not in str(record), f"prior record in {path}")
                if path.name == "coppermine_homes.dat":
                    check(not record["data"].get("Homes") and not record["data"].get("StarterMembers"), "prior home")

    def state(self, step):
        # A flush waits for all pending chunks and can stall first admission. Normal save-all
        # writes the player and saved data. Inspect the live barrel over RCON separately.
        check("Saved the game" in self.cmd("save-all"), "save failed")
        player = world_files.read(self.world / "playerdata" / f"{PLAYER}.dat")
        check(player["UUID"] == WORDS and player["playerGameType"] == 0, "identity or Survival mismatch")
        team = self.cmd(f"execute as {ACTOR} run ftbteams info")
        check(f"Long Team ID: {PLAYER}" in team and f"{ACTOR} [player]" in team, team)
        ledger = player["NeoForgeData"]["PlayerPersisted"]["CoppermineCopperline"]
        check(ledger["IndustryGuide"] == "expert" and ledger["issued"] and ledger["WorkshopManualIssued"]
              and not ledger.get("PlaytestEquipmentV1") and not ledger.get("PlaytestEquipmentWaiting"), "starter receipt")
        curios = player["neoforge:attachments"]["curios:inventory"]["Curios"]
        check(curios and all(not row["StacksHandler"][kind]["Items"]
                             for row in curios for kind in ("Stacks", "Cosmetics")), "unexpected equipped items")
        if step == "login":
            check(player["XpTotal"] == 0 and not player.get("EnderItems"), "unexpected progress")
        items = {i["Slot"]: [i["id"], i["count"]] for i in player["Inventory"]}
        homes = self.world / "data/coppermine_homes.dat"
        home = world_files.read(homes)["data"] if homes.exists() else {}
        self.report[step] = dict(uuid=str(PLAYER), team=team, items=items, home=home,
                                 **exploration(ledger), manual=True, journal=True, kit=False,
                                 pos=player["Pos"], dimension=player["Dimension"], xp=player["XpTotal"],
                                 gameTime=self.cmd("time query gametime"))
        return self.report[step]

    def settle(self, step, ticks):
        try:
            self.session.act(step, "settle", ticks)
        except SystemExit as exc:
            # A read can time out during a dimension change. Reacquire the game
            # clock and repeat only the observation, never the preceding input.
            if str(exc) != "not in a world: no game time to wait on":
                raise
            self.report.setdefault("clock_retries", []).append(step)
            wait_for(lambda: self.session.bridge.game_time() is not None, 90, "client clock")
            self.isolated(joined=True)
            self.session.act(step, "settle", ticks)

    def use(self, dimension, block, name):
        # Only positioning is injected. Empty-hand use and the resulting grants are real.
        x, y, z = block
        height = 64 if dimension == "minecraft:overworld" else y
        pitch = math.degrees(math.atan2(height + 1.62 - (y + .5), 2))
        self.session.act(name, "key", "key.hotbar.7", "click")
        self.cmd(f"execute in {dimension} run tp {ACTOR} {x + .5} {height} {z + 2.5} 180 {pitch:.2f}")
        self.settle(name, 25)
        check("Test passed" in self.cmd(f"execute in {dimension} if block {x} {y} {z} {name}"
                                        f" unless items entity {ACTOR} weapon.mainhand *"), "target or hand")
        self.session.act(name, "key", "key.use", "click")

    def reach(self, dimension):
        wait_for(lambda: f'"{dimension}"' in self.cmd(f"data get entity {ACTOR} Dimension"), 300, dimension)
        # The game clock can advance behind the loading screen. Wait for client
        # admission before settling or aiming, without replaying any input.
        self.session.wait_for("arrival", lambda s: arrived(s, dimension), timeout=180, retry_transport=True)
        self.settle("arrival", 50)

    def gate(self):
        mark = self.session.chat_mark()
        self.use("minecraft:overworld", (29, 63, 0), "coppermine:ocean_gate")

        def result():
            if OCEAN in self.cmd(f"data get entity {ACTOR} Dimension"):
                return "arrived"
            if any("The village could not load in time" in line for line in self.session.chat_since(mark)):
                return "village timeout"
        return wait_for(result, 360, "Ocean gate")

    def visit(self, step):
        if step == "founded":
            attempts = self.report["gate_attempts"] = []
            result = self.gate()
            attempts.append(dict(tickrate=20, result=result))
            if result == "village timeout" and self.args.slow_retry:
                # World time limits the asynchronous generator to 1,200 ticks. On an
                # overloaded worker let it finish a second request under a documented rate.
                try:
                    check("4.0 per second" in self.cmd("tick rate 4"), "could not change tick rate")
                    result = self.gate()
                    attempts.append(dict(tickrate=4, result=result))
                finally:
                    check("20.0 per second" in self.cmd("tick rate 20"), "tick rate not restored")
        else:
            result = self.gate()
        check(result == "arrived", result)
        self.reach(OCEAN)
        return self.landing(step)

    def landing(self, step):
        snapshot = self.state(step)
        x, y, z = map(math.floor, snapshot["pos"])
        home, = snapshot["home"]["Homes"]
        plots = len(self.report["gate_attempts"])
        check((x, y, z) == (4096 * plots, 64, 0) and snapshot["home"]["Next"][:3] == [0, 0, plots],
              "unexpected Ocean plot")
        check(home["Owner"] == WORDS and home["Home"] == "OCEAN" and home["Active"]
              and snapshot["home"]["StarterMembers"] == [WORDS], home)
        packed = ((x & 0x3ffffff) << 38) | ((z & 0x3ffffff) << 12) | (y & 4095)
        check(packed == home["Pos"] % (1 << 64) == home["Origin"] % (1 << 64), "unexpected landing")
        check("Test passed" in self.cmd(f"execute in {OCEAN} if block {x} {y} {z} #minecraft:air"
                                       f" if block {x} {y+1} {z} #minecraft:air"
                                       f" unless block {x} {y-1} {z} #minecraft:air"
                                       f" unless block {x} {y-1} {z} minecraft:water"), "landing")
        self.barrel = x + 1, y, z + 6
        return snapshot

    def stock(self, snapshot):
        coords = " ".join(map(str, self.barrel))
        reply = self.cmd(f"execute in {OCEAN} run data get block {coords} Items")
        items = parse_barrel(reply)
        snapshot["barrel"] = items
        return items

    def transfer(self):
        s = self.session
        self.use(OCEAN, self.barrel, "minecraft:barrel")
        wait_for(lambda: s.screen_class().endswith("ContainerScreen"), 15, "barrel menu")
        def synced():
            screen = s.screen()
            slots = screen.get("slots", [])
            if len(slots) == 63 and any(slot["menu_index"] == 19 and slot["item"].get("id") == "minecraft:bucket"
                                        and slot["item"].get("count") == 1 for slot in slots):
                return screen
        screen = wait_for(synced, 30, "bucket slot sync")
        # Three-row chest, slot 19. Shift-click through the real container.
        left, top = (screen["gui_width"] - 176) // 2, (screen["gui_height"] - 168) // 2
        s.act("bucket", "raw-key", "key.keyboard.left.shift", "down")
        try:
            s.press("bucket", left + 34, top + 62)
        finally:
            s.act("bucket", "raw-key", "key.keyboard.left.shift", "up")
        s.act("bucket", "raw-key", "key.keyboard.escape", "click")
        self.settle("bucket", 15)

    def generate(self):
        with self.phase("generate"):
            proc = self.start("generate")
            check("0 of a max" in self.cmd("list"), "unexpected player")
            self.cmd("coppermine difficulty set expert")
            status = self.cmd("coppermine difficulty")
            check("Industry • normal" in status and "After restart • expert" in status, status)
        with self.phase("checkpoint"):
            self.stop(proc)
            self.absent()

    def join(self, address):
        try:
            self.session.join_server(address)
        except SystemExit as exc:
            # A timed out menu click may already have started a connection. Do not
            # blindly click again. Accept only an observed completed connection.
            if "join: mouse" not in str(exc):
                raise
            self.report.setdefault("ambiguous_menu_actions", []).append("join")
        def ready():
            status = self.session.status()
            return (status.get("in_world") and not (status.get("screen") or {}).get("present")
                    and self.session.bridge.game_time() is not None)
        wait_for(ready, 180, "client world clock")
        self.isolated(joined=True)
        check(f"1 of a max of 4 players online: {ACTOR}" in self.cmd("list"), "unexpected admission")

    def disconnect(self):
        try:
            self.session.disconnect()
        except SystemExit as exc:
            if "disconnect: mouse" not in str(exc):
                raise
            self.report.setdefault("ambiguous_menu_actions", []).append("disconnect")
        def left():
            status = self.session.status()
            return (status.get("in_world") is False and "0 of a max" in self.cmd("list"))
        wait_for(left, 120, "confirmed disconnect")

    def play(self):
        with self.phase("activate"):
            proc = self.start("activate")
            self.profile("admission")
        with self.phase("title"):
            client = self.start("title", client=True)
        address = f"127.0.0.1:{self.game}"
        with self.phase("login"):
            self.join(address)
            self.settle("login", 60)
            first = self.state("login")
            verify_start(first)
        with self.phase("found"):
            visit = self.visit("founded")
            items = self.stock(visit).copy()
            check(items == starter(), "unexpected first stock")
            items.pop(19)
            self.transfer()
            taken = self.state("taken")
            self.stock(taken)
            verify_stores(first, items, taken)
        with self.phase("stop"):
            self.disconnect()
            self.stop(proc)
        with self.phase("restart"):
            proc = self.start("restart")
            self.profile("reopened")
            verify_profile(self.report["admission"], self.report["reopened"])
            self.join(address)
            self.reach(OCEAN)
            rejoined = self.state("rejoined")
            check(rejoined["items"] == taken["items"] and self.stock(rejoined) == items
                  and ownership(rejoined) == ownership(visit) and rejoined["team"] == first["team"],
                  "restart changed stock or owner")
        with self.phase("revisit"):
            x, y, z = map(math.floor, visit["pos"])
            self.use(OCEAN, (x - 3, y, z - 3), "coppermine:hub_gate")
            self.reach("minecraft:overworld")
            again = self.visit("revisit")
            check(again["items"] == taken["items"] and self.stock(again) == items and
                  ownership(again) == ownership(visit) and again["team"] == first["team"], "revisit mismatch")
        with self.phase("shutdown"):
            self.disconnect()
            self.session.act("end", "release-all")
            self.session.act("end", "close")
            self.exited(client)
            self.stop(proc)

    def cleanup(self):
        check(self.report["exits"] == [0, 0, 0, 0], "missing shutdown confirmation")
        for port in self.report["ports"]:
            with socket.socket() as sock:
                sock.settimeout(3)
                check(not rcon.listener(port) and sock.connect_ex(("127.0.0.1", port)) == errno.ECONNREFUSED,
                      f"port {port} not proven closed")
        for target, original in self.owned.items():
            validate_tree(target, original)
            sizes = [p.stat() for p in target.rglob("*") if p.is_file()]
            self.report[target.name] = dict(files=len(sizes), logical=sum(s.st_size for s in sizes),
                                            allocated=sum(s.st_blocks * 512 for s in sizes))
        for target in self.owned:
            check(target in (self.server, self.client) and target.parent == qa.ROOT / "runs", "unknown target")
            validate_tree(target, self.owned[target])
            shutil.rmtree(target)
            check(not target.exists(), f"{target} still present")
        self.report["cleaned"] = True


def ownership(snapshot):
    # NearbyWildsHomes.topUpReserve can allocate a Wilds plot in the background.
    # Keep the full counters in the receipt, compare just the selected home and roster.
    home = snapshot["home"]
    return home.get("Homes", []), home.get("StarterMembers", []), home.get("Next", [0] * 4)[2]


def validate_route(record):
    normal = [{"tickrate": 20, "result": "arrived"}]
    retry = [{"tickrate": 20, "result": "village timeout"}, {"tickrate": 4, "result": "arrived"}]
    path = record["gate_attempts"]
    check(path in (normal, retry), "unverified admission path")
    verify_start(record["login"])
    original = ownership(record["founded"])
    x = 4096 * len(path)
    check(original[2] == len(path) and record["founded"]["pos"] == [x + .5, 64, .5],
          "unexpected first address")
    for step in ("taken", "rejoined", "revisit"):
        check(ownership(record[step]) == original, f"ownership changed at {step}")
    check(record["revisit"]["pos"] == record["founded"]["pos"], "return address changed")
    return x


def compare(left, right):
    """Compare the claims we actually test, excluding times, weather, fresh UUIDs and paths."""
    check(left["name"] != right["name"], "same attempt")
    for record in (left, right):
        check(record["cleaned"] and not record.get("failed"), "unverified cleanup")
        verify_profile(record["admission"], record["reopened"])
    for key in ("source", "checkout", "drivers", "digest", "scenario", "mods", "locks",
                "bridge", "patches", "jdk", "actor", "seed", "preset", "worldgen"):
        check(left[key] == right[key], f"different {key}")
    addresses = [validate_route(r) for r in (left, right)]
    for step in ("login", "founded", "taken", "rejoined", "revisit"):
        for key in ("uuid", "dimension", "items", "barrel", "team", "kit", "journal", "manual"):
            check(left[step].get(key) == right[step].get(key), f"different {step} {key}")
    check(left["admission"]["effective"] == right["admission"]["effective"], "different server settings")
    check(left["admission"]["packs"] == right["admission"]["packs"], "different enabled data packs")
    if addresses[0] != addresses[1]:
        print("Different gate paths and Ocean X coordinates:", *addresses)
    check(left["admission"]["book"] == right["admission"]["book"], "different quest books")
    print("Matched Expert starts, stock and persistence in cleaned trials:", left["name"], right["name"])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    if sys.argv[1:2] == ["--compare"]:
        parser.add_argument("--compare", nargs=2, type=Path)
        compare(*(json.loads(p.read_text()) for p in parser.parse_args().compare))
        return
    parser.add_argument("digest", type=qa.digest_of)
    parser.add_argument("--slow-retry", action="store_true",
                        help="after a village timeout, retry once at four ticks per second")
    for arg in ("build-log", "bridge-jar", "eula-file", "evidence"):
        parser.add_argument("--" + arg, type=Path, required=True)
    args = parser.parse_args()
    check(sys.platform == "linux" and shutil.which("lsof"), "requires Linux with lsof")
    os.umask(0o077)
    run = Run(args)
    run.server.parent.mkdir(exist_ok=True)
    try:
        with run.phase("prepare"):
            run.prepare()
        run.generate()
        run.play()
        with run.phase("cleanup"):
            run.cleanup()
    except (Exception, SystemExit, KeyboardInterrupt):
        run.quarantine()
        raise


if __name__ == "__main__":
    main()
