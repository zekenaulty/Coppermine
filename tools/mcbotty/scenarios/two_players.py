"""#263 and #387 with two players on a dedicated server: random travel beside another player, inside someone else's
claim and across restarts; Hub exhibits with a bystander, a teammate and an owner in another dimension.

python scenarios/two_players.py --alpha runs/qa-client-alpha --bravo runs/qa-client-bravo --server runs/qa-server-NAME
                                --digest DIGEST --evidence EVIDENCE_DIR [--heap 3G] [--phase all|PHASE ...]
Needs a server from `coppermine_client.py prepare-server NAME` (Hub preset) already running from DIGEST, and two clients
prepared with their own --user and --port and launched. Alpha is the operator; Bravo is an ordinary player. Commands
that set up the world or read a player's state go to the server through RCON and are kept in server-commands.jsonl;
everything a player does goes through that player's own client. The scenario restarts the server itself (three times,
more if the restart case has to retry) by stopping it and launching DIGEST again. Phases, in order (each one picks up where the last left off):
  setup     both join by Direct Connection; op Alpha; fixed noon and clear weather; /coppermine difficulty set expert;
            restart so the profile applies, and both join again
  homes     each player founds a Wilds home through the Hub's Wilds gate, with an empty hand, in survival
  pairs     in the Wilds, from a datapack function so the requests start in one tick: both players' rtp together;
            both, then Alpha cancels 21 ticks later, while its search is likely waiting for a distant chunk; both,
            then Alpha is kicked (a disconnect); both, then Alpha is sent to the Hub (a dimension change). Bravo's
            search should finish each time, and Alpha should stay where it was
  restart   Bravo starts an rtp and the server stops 21 ticks later; after the restart Bravo has not moved, and its
            next rtp travels as usual. Retried if the trip finished before the stop or never started (a cooldown).
            A server that hangs while stopping is recorded in shutdown_hangs, with a thread dump, and ended
  hub-solo  the Hub's Kindled Skyfire receiver, made Alpha's while Alpha is in its Wilds home and Bravo (not on
            Alpha's team) is beside it, then 30 s; then the same rig cloned 100 blocks east, outside the Hub, made
            Alpha's the same way. Only Alpha, the owner, should sign solar_kindled, and only from the copy
  claims    restart with FTB Chunks' no_wilderness on for the Wilds only, so only claimed columns allow building.
            Alpha claims around Bravo's spot and two large squares inside rtp's 256-2,048 ring. Bravo, standing
            inside Alpha's claim with no access, has no permitted column and should find none. Alpha, the owner,
            should land inside its own squares. Bravo then joins Alpha's party and should land inside them too
  hub-team  Bravo, now Alpha's teammate, waits 30 s beside the Hub's receiver (no fact) and then beside the copy
            (solar_kindled); both players leave and join again and the facts are read once more
report.json holds each step's chat (per player), RCON replies, positions and verdicts; frames are per player.
"""
import argparse
import json
import math
import os
import re
import shutil
import signal
import subprocess
import sys
import time
from pathlib import Path

HERE = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(HERE))
import coppermine_client  # noqa: E402
import rcon  # noqa: E402
import ui  # noqa: E402

PHASES = ["setup", "homes", "pairs", "restart", "hub-solo", "claims", "hub-team"]
HUB_SPAWN = "0.5 64 31.5"
WILDS_GATE = (-7, 63, 15)
WILDS = "coppermine:wilds"
FACTS = ["quarry/solar_kindled", "hydraulics/first_turn", "hydraulics/gear_train", "hydraulics/field_work"]
# The Hub's nine-panel Skyfire exhibit (HubBuilder offsets from 0, 64, 0) and the copy 100 blocks east.
# Bravo waits on the receiver's own floor, which the copy keeps, 2.9 blocks away: well inside the 24-block witness box.
RECEIVER, RECEIVER_STAND = (19, 64, 18), (20.5, 64, 20.5)
SKYFIRE_REGION = ((13, 63, 16), (21, 69, 21))
SHIFT = 100
DONE = ("Teleported to", "No safe random destination", "timed out", "cancelled", "unavailable", "cooling down",
        "Already searching", "No random teleport pending")
# Two claim squares of radius 512 blocks (FTB Chunks' largest), centred 1,150 blocks east and west of the traveller:
# every column in them is 638-1,739 blocks away, inside rtp's 256-2,048 ring. Together they cover 16% of the ring.
CLAIM_RADIUS, CLAIM_OFFSET = 512, 1150


def east(pos):
    return (pos[0] + SHIFT, *pos[1:])


class Server:
    """The QA server, reached through RCON. Every command and its reply is kept in server-commands.jsonl."""

    def __init__(self, server_dir, evidence, digest, heap):
        self.dir = Path(server_dir)
        self.name = self.dir.name.removeprefix("qa-server-")
        self.rcon = rcon.Rcon.for_server(self.dir)
        props = rcon.properties(self.dir)
        self.address = f"127.0.0.1:{props.get('server-port', '25565')}"
        self.evidence = Path(evidence)
        self.digest, self.heap = digest, heap
        # Server logs are numbered per evidence folder; a resumed scenario carries on after the highest one.
        logs = self.evidence.parent.glob(f"{self.evidence.name}-server-*.log")
        self.launches = max((int(n) for n in (log.stem.rsplit("-", 1)[1] for log in logs) if n.isdigit()), default=0)
        self.hangs = []

    def run(self, step, command):
        reply = self.rcon.command(command)
        with (self.evidence / "server-commands.jsonl").open("a", encoding="utf-8") as out:
            out.write(json.dumps({"step": step, "command": command, "reply": reply,
                                  "wall": time.strftime("%Y-%m-%dT%H:%M:%S")}) + "\n")
        return reply

    def passed(self, step, command):
        return self.run(step, command).startswith("Test passed")

    def pos(self, player):
        found = re.search(r"\[([-\d.E]+)d, ([-\d.E]+)d, ([-\d.E]+)d\]", self.run("pos", f"data get entity {player} Pos"))
        return tuple(round(float(v), 2) for v in found.groups())

    def dimension(self, player):
        return self.run("dimension", f"data get entity {player} Dimension").split('"')[-2]

    def facts(self, player):
        return {fact: self.passed("facts", f"execute if entity @a[name={player},advancements={{coppermine:{fact}=true}}]")
                for fact in FACTS}

    def uuid(self, player):
        return re.search(r"\[I; (-?\d+), (-?\d+), (-?\d+), (-?\d+)\]", self.run("uuid", f"data get entity {player} UUID")).groups()

    def stop(self, step, function=None):
        """Stop the server, by RCON or by running a function that stops it, and wait until it is gone. A server that
        still answers three minutes later is recorded in self.hangs and ended; returns that record, or None."""
        # Note the process now: a server closes its game port early in stopping, and only both ports identify it.
        pid = rcon.server_process(self.dir)
        if function:
            self.run(step, f"function {function}")
        else:
            with (self.evidence / "server-commands.jsonl").open("a", encoding="utf-8") as out:
                out.write(json.dumps({"step": step, "command": "stop",
                                      "wall": time.strftime("%Y-%m-%dT%H:%M:%S")}) + "\n")
            try:
                self.rcon.command("stop")
            except (ConnectionError, OSError):
                pass
        self.rcon.close()
        try:
            self.rcon.wait_stopped(180)
            return None
        except TimeoutError:
            return self.end_hung(step, pid)

    def end_hung(self, step, pid):
        """The server began to stop but did not finish. Keep who it still lists and its threads, then end the process
        that held both of this folder's loopback ports before the stop, if it still holds the RCON one. Players were saved before the hang; chunks since the last
        autosave are lost, which is fine for a disposable QA world."""
        hang = {"step": step, "wall": time.strftime("%Y-%m-%dT%H:%M:%S"), "launch": self.launches}
        try:
            hang["still_listed"] = self.run(step, "list")
        except (ConnectionError, OSError) as error:
            hang["still_listed"] = f"no reply: {error}"
        finally:
            self.rcon.close()
        if pid is None or pid != rcon.listener(rcon.properties(self.dir).get("rcon.port", "25575")):
            raise SystemExit("the server still answers after stop, and no single process held its ports before it")
        home = os.environ.get("JAVA_HOME")
        jstack = shutil.which("jstack") or (shutil.which("jstack", path=str(Path(home) / "bin")) if home else None)
        if jstack:
            dump = self.evidence / f"server-hang-{len(self.hangs) + 1}.jstack"
            with open(dump, "w", encoding="utf-8") as out:
                subprocess.run([str(jstack), str(pid)], stdout=out, stderr=subprocess.STDOUT, timeout=120)
            hang["threads"] = dump.name
            text = dump.read_text(encoding="utf-8", errors="replace")
            server = re.search(r'^"Server thread".*?\n\n', text, re.S | re.M)
            if server:
                hang["server_thread"] = [line.strip() for line in server.group(0).splitlines()[1:12]]
        # A JVM's own shutdown hook would wait for the stuck server thread, so end it outright.
        os.kill(pid, getattr(signal, "SIGKILL", signal.SIGTERM))
        self.rcon.wait_stopped(60)
        hang["ended"] = True
        self.hangs.append(hang)
        print(f"server hung while stopping ({step}); ended it", file=sys.stderr)
        return hang

    def launch(self):
        """Start DIGEST in the server folder again, in the background, and wait until it answers RCON."""
        self.launches += 1
        log = self.evidence.parent / f"{self.evidence.name}-server-{self.launches}.log"
        with open(log, "w", encoding="utf-8") as out:
            subprocess.Popen([sys.executable, str(HERE / "coppermine_client.py"), "launch-server", self.name, self.digest,
                              "--offline"] + (["--heap", self.heap] if self.heap else []),
                             stdout=out, stderr=subprocess.STDOUT, stdin=subprocess.DEVNULL)
        time.sleep(20)
        self.rcon.wait_ready(900)


class Pair:
    def __init__(self, args):
        evidence = Path(args.evidence)
        evidence.mkdir(parents=True, exist_ok=True)
        self.evidence = evidence
        self.server = Server(args.server, evidence, args.digest, args.heap)
        self.players = {}
        for key in ("alpha", "bravo"):
            if key == "bravo" and not args.bravo:  # a scenario may let its caller leave the second player out
                continue
            game_dir = Path(getattr(args, key))
            user = coppermine_client.client_user(game_dir)
            if not user:
                raise SystemExit(f"{game_dir} has no player name; prepare it with --user")
            self.players[key] = ui.Session(game_dir, evidence / key, user)
        self.alpha, self.bravo = self.players["alpha"], self.players.get("bravo")

    def join(self):
        ui.together(*(lambda s=s: s.join_server(self.server.address) for s in self.players.values()))
        time.sleep(5)

    def restart(self, step, before_start=None, stop_function=None):
        """Stop the server (by RCON, or by a function that stops it), optionally change its files, start it again and
        bring both players back. Returns the hang record if the server had to be ended, else None."""
        hang = self.server.stop(step, stop_function)
        time.sleep(10)  # let the old server's Gradle run finish and release the world
        if before_start:
            before_start()
        self.server.launch()
        self.join()
        return hang


def say(session, step, command):
    """A command typed by the player, as chat; returns the chat lines it produced within a few seconds."""
    mark = session.chat_mark()
    session.act(step, "command", command)
    time.sleep(1.5)
    return session.chat_since(mark)


def wait_outcome(session, mark, seconds):
    """Chat since mark until an rtp outcome appears or seconds pass; returns (lines, seconds or None)."""
    start = time.time()
    while time.time() - start < seconds:
        lines = session.chat_since(mark)
        if any(word in line for line in lines for word in DONE):
            return lines, round(time.time() - start, 1)
        time.sleep(0.5)
    return session.chat_since(mark), None


def distance(a, b):
    return round(math.hypot(a[0] - b[0], a[2] - b[2]))


def landing(server, player, lines):
    """The floor, feet and head blocks at the feet block rtp reported ("Teleported to X, Y, Z."), as pass/fail tests.
    The reported block, not the player's position: on mud or soul sand the player stands 1/8 block into the floor."""
    found = [m for line in lines for m in [re.search(r"Teleported to (-?\d+), (-?\d+), (-?\d+)\.", line)] if m]
    if not found:
        return None
    x, y, z = (int(v) for v in found[-1].groups())
    dimension = server.dimension(player)
    tests = {"floor_not_air": f"unless block {x} {y - 1} {z} #minecraft:air",
             "floor_not_water": f"unless block {x} {y - 1} {z} minecraft:water",
             "feet_air": f"if block {x} {y} {z} #minecraft:air", "head_air": f"if block {x} {y + 1} {z} #minecraft:air"}
    return {name: server.passed("landing", f"execute in {dimension} {test}") for name, test in tests.items()}


def everyone(pair, step, *commands):
    for command in commands:
        pair.server.run(step, command)


# ---------------------------------------------------------------------------------------------------------- setup
def setup(pair, report):
    pair.join()
    a, b = pair.alpha.name, pair.bravo.name
    report["players"] = {"alpha": a, "bravo": b}
    everyone(pair, "setup", f"op {a}", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false",
             "gamerule doMobSpawning false", "time set 6000", "weather clear", "gamerule sendCommandFeedback true",
             "effect give @a minecraft:saturation infinite 0 true", "effect give @a minecraft:resistance infinite 4 true")
    report["profile_request"] = pair.server.run("setup", "coppermine difficulty set expert")
    for key, session in pair.players.items():
        session.frame(f"{key}-hub-joined", 5)
    pair.restart("setup-restart")
    report["profile_after_restart"] = pair.server.run("setup", "coppermine difficulty")
    report["online_after_restart"] = pair.server.run("setup", "list")
    for key, session in pair.players.items():
        session.frame(f"{key}-hub-rejoined", 5)


# ---------------------------------------------------------------------------------------------------------- homes
def aim(server, player, stand, target):
    """Teleport a player to stand, looking at the centre of the target block from eye height."""
    eye = (stand[0], stand[1] + 1.62, stand[2])
    dx, dy, dz = target[0] + .5 - eye[0], target[1] + .5 - eye[1], target[2] + .5 - eye[2]
    yaw = math.degrees(math.atan2(-dx, dz))
    pitch = -math.degrees(math.atan2(dy, math.hypot(dx, dz)))
    server.run("aim", f"execute in minecraft:overworld run tp {player} {stand[0]} {stand[1]} {stand[2]} {yaw:.1f} {pitch:.1f}")
    time.sleep(1)


def found_wilds(pair, key, report):
    session, server = pair.players[key], pair.server
    player = session.name
    server.run("homes", f"gamemode survival {player}")
    server.run("homes", f"item replace entity {player} weapon.mainhand with minecraft:air")
    aim(server, player, (WILDS_GATE[0] + 0.5, 64, WILDS_GATE[2] + 2.5), WILDS_GATE)
    mark = session.chat_mark()
    session.act("gate", "key", "key.use", "click")
    for _ in range(60):
        time.sleep(5)
        if server.dimension(player) != "minecraft:overworld":
            break
    time.sleep(5)
    report[f"{key}_gate_chat"] = session.chat_since(mark)[-4:]
    report[f"{key}_home"] = {"dimension": server.dimension(player), "pos": server.pos(player)}
    session.frame(f"{key}-wilds-home", 5)


def homes(pair, report):
    for key in ("alpha", "bravo"):
        found_wilds(pair, key, report)
    report["homes_apart"] = distance(report["alpha_home"]["pos"], report["bravo_home"]["pos"])


# ---------------------------------------------------------------------------------------------------------- pairs
def install_functions(pair):
    a, b = pair.alpha.name, pair.bravo.name
    both = f"execute as {a} run coppermine rtp\nexecute as {b} run coppermine rtp\n"
    functions = {
        "pair_rtp": both,
        "pair_cancel_first": both + "schedule function mcbotty:cancel_alpha 21t\n",
        "cancel_alpha": f"execute as {a} run coppermine rtp cancel\n",
        "pair_kick_first": both + "schedule function mcbotty:kick_alpha 21t\n",
        "kick_alpha": f"kick {a} McBotty disconnect check\n",
        "pair_hub_first": both + "schedule function mcbotty:alpha_to_hub 21t\n",
        "alpha_to_hub": f"execute in minecraft:overworld run tp {a} {HUB_SPAWN}\n",
        "bravo_rtp_then_stop": f"execute as {b} run coppermine rtp\nschedule function mcbotty:stop 21t\n",
        "stop": "stop\n",
    }
    pack = pair.server.dir / "world" / "datapacks" / "mcbotty"
    (pack / "data" / "mcbotty" / "function").mkdir(parents=True, exist_ok=True)
    (pack / "pack.mcmeta").write_text('{"pack": {"pack_format": 48, "description": "McBotty QA functions"}}\n')
    for name, body in functions.items():
        (pack / "data" / "mcbotty" / "function" / f"{name}.mcfunction").write_text(body)
    pair.server.run("functions", "reload")
    time.sleep(3)
    return pair.server.run("functions", "datapack list enabled")


def gather(pair):
    """Both players back in their own Wilds homes, in survival, past any cooldown."""
    for session in pair.players.values():
        pair.server.run("gather", f"execute as {session.name} run coppermine home wilds")
        pair.server.run("gather", f"gamemode survival {session.name}")
    time.sleep(7)


def pair_case(pair, report, name, function, wait=40):
    """Run a two-player function and record both players' chat and movement until both have an outcome."""
    gather(pair)
    server = pair.server
    before = {key: server.pos(s.name) for key, s in pair.players.items()}
    marks = {key: s.chat_mark() for key, s in pair.players.items()}
    server.run(name, f"function mcbotty:{function}")
    outcome = {}
    deadline = time.time() + wait
    while time.time() < deadline:
        time.sleep(1)
        if all(any(w in line for line in s.chat_since(marks[k]) for w in DONE) for k, s in pair.players.items()):
            break
    time.sleep(3)
    for key, session in pair.players.items():
        if not session.status().get("in_world"):
            outcome[key] = {"chat": session.chat_since(marks[key]), "in_world": False, "from": before[key]}
            continue
        after = server.pos(session.name)
        outcome[key] = {"chat": session.chat_since(marks[key]), "from": before[key], "to": after,
                        "moved": distance(before[key], after), "dimension": server.dimension(session.name)}
        if any("Teleported to" in line for line in outcome[key]["chat"]):
            outcome[key]["landing"] = landing(server, session.name, outcome[key]["chat"])
            session.frame(f"{key}-{name}", 4)
    report[name] = outcome
    return outcome


def pairs(pair, report):
    report["functions"] = install_functions(pair)
    pair_case(pair, report, "pair_together", "pair_rtp")
    # The cancel has to find Alpha's search still waiting; if Alpha's trip finished within 21 ticks, try again.
    for attempt in range(3):
        result = pair_case(pair, report, f"pair_cancel_{attempt}", "pair_cancel_first")
        if any("Random teleport cancelled" in line for line in result["alpha"]["chat"]):
            report["pair_cancel"] = result
            break
    for attempt in range(3):
        result = pair_case(pair, report, f"pair_kick_{attempt}", "pair_kick_first")
        alpha = pair.alpha
        report[f"pair_kick_{attempt}"]["alpha_screen"] = alpha.screen_class()
        alpha.frame(f"alpha-kicked-{attempt}")
        alpha.join_server(pair.server.address)
        time.sleep(4)
        result["alpha"]["after_rejoin"] = pair.server.pos(alpha.name)
        result["alpha"]["moved_after_rejoin"] = distance(result["alpha"]["from"], result["alpha"]["after_rejoin"])
        if not any("Teleported to" in line for line in result["alpha"]["chat"]):
            report["pair_kick"] = result
            break
    for attempt in range(3):
        result = pair_case(pair, report, f"pair_hub_{attempt}", "pair_hub_first")
        if any("changing worlds" in line for line in result["alpha"]["chat"]):
            report["pair_hub"] = result
            break


# -------------------------------------------------------------------------------------------------------- restart
def restart_case(pair, report):
    server, bravo = pair.server, pair.bravo
    # The case counts only if Bravo's search had started and was still waiting when the server stopped. A trip that
    # finished within the 21 ticks, or a request that never started (a cooldown), is retried, up to four restarts.
    # Every attempt is kept, across runs of this phase, in restart_attempts.
    attempts = report.setdefault("restart_attempts", [])
    for attempt in range(4):
        gather(pair)
        before = server.pos(bravo.name)
        mark = bravo.chat_mark()
        result = report["restart"] = {"attempt": attempt, "from": before}
        attempts.append(result)
        hang = pair.restart("restart-pending", stop_function="mcbotty:bravo_rtp_then_stop")
        if hang:
            result["shutdown_hang"] = {key: hang.get(key) for key in ("wall", "still_listed", "threads")}
        chat = result["chat_before_stop"] = bravo.chat_since(mark)
        result["started"] = any("Searching for a safe destination" in line for line in chat)
        result["pending_at_stop"] = result["started"] and not any(
            word in line for line in chat for word in DONE if word != "Already searching")
        result["after_restart"] = server.pos(bravo.name)
        result["moved_by_restart"] = distance(before, result["after_restart"])
        result["dimension_after_restart"] = server.dimension(bravo.name)
        if result["pending_at_stop"]:
            break
    bravo.frame("bravo-after-restart", 5)
    time.sleep(6)
    mark = bravo.chat_mark()
    say(bravo, "rtp-after-restart", "coppermine rtp")
    lines, seconds = wait_outcome(bravo, mark, 60)
    time.sleep(2)
    after = server.pos(bravo.name)
    result["next_rtp"] = {"chat": lines, "seconds": seconds, "to": after, "moved": distance(result["after_restart"], after)}
    if any("Teleported to" in line for line in lines):
        result["next_rtp"]["landing"] = landing(server, bravo.name, lines)
        bravo.frame("bravo-rtp-after-restart", 4)


# ------------------------------------------------------------------------------------------------------------ hub
def own(server, player, at):
    return server.run("owner", "data merge block %d %d %d {Owner:[I;%s,%s,%s,%s]}" % (*at, *server.uuid(player)))


def kindled(server, at):
    return server.passed("heat", "execute if block %d %d %d coppermine:solar_heat_receiver[blaze=kindled]" % at)


def wait_beside(pair, report, name, receiver, watch, owner=None, seconds=30):
    """Bravo waits in survival inside the receiver's 24-block witness box; both players' chat is kept. With owner,
    the receiver becomes that player's only once Bravo is in place, so any award lands inside the window."""
    server, bravo = pair.server, pair.bravo
    # Mark the chat before Bravo arrives: a receiver credits a player within a tick of them coming into range.
    marks = {key: s.chat_mark() for key, s in pair.players.items()}
    aim(server, bravo.name, watch, receiver)
    owned = own(server, owner, receiver) if owner else None
    time.sleep(seconds)
    report[name] = {
        "kindled": kindled(server, receiver),
        "owner_set": owned,
        "owner": server.run(name, "data get block %d %d %d Owner" % receiver),
        "alpha_dimension": server.dimension(pair.alpha.name),
        "bravo_distance": round(math.dist(watch, receiver), 1),
        "chat": {key: s.chat_since(marks[key]) for key, s in pair.players.items()},
        "facts": {key: server.facts(s.name) for key, s in pair.players.items()},
    }
    bravo.frame(f"bravo-{name}", 5)


def make_copy(pair, report):
    server = pair.server
    if server.passed("copy", "execute if block %d %d %d coppermine:solar_heat_receiver" % east(RECEIVER)):
        return
    everyone(pair, "copy", "forceload add 110 10 125 25")
    time.sleep(2)
    low, high = SKYFIRE_REGION
    report["copy"] = server.run("copy", "clone %d %d %d %d %d %d %d %d %d" % (*low, *high, *east(low)))


def hub_solo(pair, report):
    server = pair.server
    a, b = pair.alpha.name, pair.bravo.name
    everyone(pair, "hub-solo", f"execute as {a} run coppermine home wilds", f"gamemode survival {a}",
             f"gamemode survival {b}", "time set 6000", "weather clear")
    report["hub_solo_before"] = {"alpha": server.facts(a), "bravo": server.facts(b)}
    # Copy the rig while the Hub's receiver has no owner yet, so the copy starts without one too.
    make_copy(pair, report)
    report["copy_owner_cleared"] = server.run("copy", "data remove block %d %d %d Owner" % east(RECEIVER))
    wait_beside(pair, report, "hub_bystander", RECEIVER, RECEIVER_STAND, owner=a)
    wait_beside(pair, report, "copy_bystander", east(RECEIVER), east(RECEIVER_STAND), owner=a)


# --------------------------------------------------------------------------------------------------------- claims
def no_wilderness(server_dir):
    """FTB Chunks' world config on the disposable server: building only in claimed chunks, in the Wilds only, and
    room for the claims below."""
    config = Path(server_dir) / "config" / "ftbchunks-world.snbt"
    text = config.read_text(encoding="utf-8")
    text, wild = re.subn(r"(?m)^(\s*)no_wilderness_dimensions: \[[^\]]*\]", rf'\1no_wilderness_dimensions: ["{WILDS}"]', text)
    text, limit = re.subn(r"(?m)^(\s*)max_claimed_chunks: -?\d+", r"\1max_claimed_chunks: 20000", text)
    if not (wild and limit):
        raise SystemExit("ftbchunks-world.snbt has no no_wilderness_dimensions or max_claimed_chunks line")
    config.write_text(text, encoding="utf-8")


def claim(server, player, centre, radius, verb="claim"):
    return server.run("claims", f"execute as {player} in {WILDS} positioned {centre[0]} 100 {centre[2]} "
                                f"run ftbchunks {verb} {radius}")


def inside_squares(origin, pos):
    return any(abs(pos[0] - (origin[0] + side * CLAIM_OFFSET)) <= CLAIM_RADIUS + 16 and abs(pos[2] - origin[2]) <= CLAIM_RADIUS + 16
               for side in (1, -1))


def traveller(pair, report, name, session, origin):
    """One rtp from origin in survival; records the outcome and whether the landing is in Alpha's squares."""
    server = pair.server
    server.run(name, f"execute in {WILDS} run tp {session.name} {origin[0] + .5} {origin[1]} {origin[2] + .5}")
    server.run(name, f"gamemode survival {session.name}")
    time.sleep(7)
    start = server.pos(session.name)
    mark = session.chat_mark()
    session.act(name, "command", "coppermine rtp")
    lines, seconds = wait_outcome(session, mark, 120)
    time.sleep(2)
    after = server.pos(session.name)
    result = report[name] = {"chat": lines, "seconds": seconds, "from": start, "to": after, "moved": distance(start, after)}
    if any("Teleported to" in line for line in lines):
        result["landing"] = landing(server, session.name, lines)
        result["in_alpha_claims"] = inside_squares(origin, after)
        result["claim_info"] = server.run(name, f"execute as {pair.alpha.name} in {WILDS} positioned "
                                                f"{after[0]} {after[1]} {after[2]} run ftbchunks info")
        session.frame(f"{session.name.lower()}-{name}", 4)
    return result


def claims(pair, report):
    server = pair.server
    a, b = pair.alpha.name, pair.bravo.name
    gather(pair)
    origin = tuple(math.floor(v) for v in server.pos(b))
    report["claims_origin"] = origin
    pair.restart("claims-restart", before_start=lambda: no_wilderness(server.dir))
    rules = report["claims_rules"] = {}
    rules["config"] = [line.strip() for line in (server.dir / "config/ftbchunks-world.snbt").read_text(encoding="utf-8")
                       .splitlines() if "no_wilderness" in line and ":" in line or "max_claimed_chunks:" in line]
    # No claims in the ring yet: no column allows Bravo to build, so no landing is permitted.
    traveller(pair, report, "claims_none", pair.bravo, origin)
    time.sleep(6)
    rules["claim_spot"] = claim(server, a, origin, 32)
    rules["claim_east"] = claim(server, a, (origin[0] + CLAIM_OFFSET, 0, origin[2]), CLAIM_RADIUS)
    rules["claim_west"] = claim(server, a, (origin[0] - CLAIM_OFFSET, 0, origin[2]), CLAIM_RADIUS)
    rules["spot_info"] = server.run("claims", f"execute as {a} in {WILDS} positioned {origin[0]} {origin[1]} {origin[2]} "
                                              "run ftbchunks info")
    # Bravo stands inside Alpha's claim with no access, and every permitted column belongs to Alpha.
    traveller(pair, report, "claims_no_access", pair.bravo, origin)
    time.sleep(6)
    traveller(pair, report, "claims_owner", pair.alpha, origin)
    join_party(pair, rules)
    time.sleep(6)
    traveller(pair, report, "claims_teammate", pair.bravo, origin)


def join_party(pair, record):
    """Alpha makes a party and invites Bravo, who joins it by the party's short ID (Name#xxxxxxxx)."""
    a, b = pair.alpha.name, pair.bravo.name
    record["party_create"] = say(pair.alpha, "party", "ftbteams party create McBotty_Pair")
    record["party_invite"] = say(pair.alpha, "party", f"ftbteams party invite {b}")
    short = re.search(r"Short Team ID: (\S+)", pair.server.run("party", f"execute as {a} run ftbteams info"))
    if not short:
        raise SystemExit("Alpha's party has no short team ID")
    record["party_join"] = say(pair.bravo, "party", f"ftbteams party join {short.group(1)}")
    record["party_info"] = pair.server.run("party", f"execute as {b} run ftbteams info")


# ------------------------------------------------------------------------------------------------------- hub-team
def hub_team(pair, report):
    server = pair.server
    a, b = pair.alpha.name, pair.bravo.name
    report["team_check"] = server.run("hub-team", f"execute as {b} run ftbteams info")
    everyone(pair, "hub-team", f"execute as {a} run coppermine home wilds", f"gamemode survival {b}", "time set 6000",
             "weather clear")
    report["hub_team_before"] = {"alpha": server.facts(a), "bravo": server.facts(b)}
    wait_beside(pair, report, "hub_teammate", RECEIVER, RECEIVER_STAND, owner=a)
    make_copy(pair, report)
    wait_beside(pair, report, "copy_teammate", east(RECEIVER), east(RECEIVER_STAND), owner=a)
    ui.together(pair.alpha.disconnect, pair.bravo.disconnect)
    time.sleep(3)
    pair.join()
    report["hub_team_rejoined"] = {"alpha": server.facts(a), "bravo": server.facts(b)}
    everyone(pair, "hub-team", "forceload remove all")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--alpha", required=True, help="Alpha's client folder (the operator)")
    parser.add_argument("--bravo", required=True, help="Bravo's client folder (an ordinary player)")
    parser.add_argument("--server", required=True, help="the QA server folder, runs/qa-server-NAME")
    parser.add_argument("--digest", required=True, help="the staged play jar the server runs, for restarts")
    parser.add_argument("--heap", default="3G", help="the server's heap cap for restarts")
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--phase", nargs="+", default=["all"], choices=["all"] + PHASES)
    args = parser.parse_args()
    pair = Pair(args)
    out = pair.evidence / "report.json"
    report = json.loads(out.read_text(encoding="utf-8")) if out.exists() else {}
    # Every server that hung while stopping, across runs of this scenario on the same evidence folder.
    pair.server.hangs = report.setdefault("shutdown_hangs", [])
    steps = {"setup": setup, "homes": homes, "pairs": pairs, "restart": restart_case, "hub-solo": hub_solo,
             "claims": claims, "hub-team": hub_team}
    for phase in (PHASES if args.phase == ["all"] else args.phase):
        try:
            if phase != "setup":
                pair.join()
            steps[phase](pair, report)
        finally:
            out.write_text(json.dumps(report, indent=1, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps(report, indent=1, ensure_ascii=False))


if __name__ == "__main__":
    main()
