"""#300: the Wilds gate with two teams searching at once, and across server restarts.

python scenarios/wilds_gate_shared.py --alpha runs/qa-client-alpha --bravo runs/qa-client-bravo --server runs/qa-server-NAME
                                      --digest DIGEST --log SERVER_LOG --evidence EVIDENCE_DIR [--heap 3G]
Needs a freshly prepared server (Hub preset) running from DIGEST with reserveSize = 1 under [wilds], and two prepared,
launched clients at the title screen. Players use the gate from their own clients. One world, in order:
  prepared  both wait in the Hub until the reserve has one clearing, then the server restarts
  stopped   both use the gate together. Alpha is given the prepared clearing, which came through the restart, while Bravo
            searches afresh. The server stops during Bravo's search
  retried   after that restart Bravo is still in the Hub with no home. Their next search should end in a home
  returned  Alpha is still in their own home after the restarts
Or, with --fresh and a server prepared with reserveSize = 0:
  together  both use the gate within a second and search afresh side by side
Or, with --stops N and reserveSize = 0 (#560):
  stops     N times over, the players use the gate and the server stops --stop-after seconds later, in the middle of
            their searches, then starts again. Records how long each stop took, or its hang. One player is enough:
            leave out --bravo
report.json holds each player's chat with times, positions and the server's own line for every finished search.
"""
import argparse
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import ui  # noqa: E402
from two_players import Pair, WILDS_GATE, aim, distance, everyone  # noqa: E402
from wilds_search_times import DONE, parse  # noqa: E402

HUB = "minecraft:overworld"


def searches(logs):
    """Every finished search in these server logs, in order."""
    return [parse(line) for log in logs if Path(log).exists()
            for line in Path(log).read_text(encoding="utf-8", errors="replace").splitlines() if DONE in line]


class Shared:
    def __init__(self, args):
        self.pair, self.args = Pair(args), args
        self.server = self.pair.server
        self.report = {}

    def save(self):
        self.report["searches"] = searches(self.logs())
        (self.pair.evidence / "report.json").write_text(json.dumps(self.report, indent=1) + "\n", encoding="utf-8")

    def logs(self):
        return [self.args.log] + [self.pair.evidence.parent / f"{self.pair.evidence.name}-server-{n}.log"
                                  for n in range(1, self.server.launches + 1)]

    def ready(self):
        """Survival, unharmed, so nothing but the search itself can end a search."""
        everyone(self.pair, "ready", "gamerule doMobSpawning false", "effect give @a minecraft:resistance infinite 4 true",
                 "effect give @a minecraft:saturation infinite 0 true", "gamemode survival @a",
                 *(f"item replace entity {s.name} weapon.mainhand with minecraft:air" for s in self.pair.players.values()))

    def state(self):
        return {key: {"dimension": self.server.dimension(s.name), "pos": self.server.pos(s.name)}
                for key, s in self.pair.players.items()}

    def use_gate(self, *keys):
        """These players use the gate together. Returns what to watch: their chat marks and the start time."""
        for offset, key in enumerate(keys):
            stand = (WILDS_GATE[0] + 0.5 + offset, 64, WILDS_GATE[2] + 2.5)
            aim(self.server, self.pair.players[key].name, stand, WILDS_GATE)
        marks = {key: self.pair.players[key].chat_mark() for key in keys}
        started = time.time()
        for key in keys:
            self.pair.players[key].act("gate", "key", "key.use", "click")
        return marks, started

    def watch(self, marks, started, seconds, until):
        """Each player's chat, stamped with seconds since the gate, and when each left the Hub."""
        seen = {key: {"chat": [], "arrived": None} for key in marks}
        while time.time() - started < seconds:
            now = round(time.time() - started, 1)
            for key, mark in marks.items():
                lines = self.pair.players[key].chat_since(mark)
                seen[key]["chat"] += [[now, line] for line in lines[len(seen[key]["chat"]):]]
                if seen[key]["arrived"] is None and self.server.dimension(self.pair.players[key].name) != HUB:
                    seen[key]["arrived"] = now
            if until(seen, now):
                break
            time.sleep(0.5)
        return seen

    def frames(self, step):
        for key, session in self.pair.players.items():
            session.frame(f"{key}-{step}", 4)

    def restarts(self):
        report = self.report
        end = time.time() + 900
        while not (done := [s for s in searches(self.logs()) if s["kind"] == "reserve"]):
            if time.time() > end:
                raise SystemExit("the reserve prepared nothing in 15 minutes")
            time.sleep(2)
        report["prepared"] = done[0]
        self.save()
        if done[0]["outcome"] != "Reserve filled":
            raise SystemExit(f"the reserve search ended with {done[0]['outcome']}; try another seed")
        time.sleep(20)  # let unfinished chunk generation drain before the stop
        report["first_restart_hang"] = self.pair.restart("prepared")
        self.ready()
        marks, started = self.use_gate("alpha", "bravo")
        # Stop once Alpha is home and Bravo has had two progress lines, so the stop lands inside Bravo's search.
        seen = self.watch(marks, started, 300, lambda seen, now: seen["bravo"]["arrived"] is not None or (
            seen["alpha"]["arrived"] is not None and now > 25))
        report["stopped"] = seen
        report["before_stop"] = self.state()
        self.save()
        report["second_restart_hang"] = self.pair.restart("stopped")
        report["after_stop"] = self.state()
        self.frames("after-stop")
        self.save()
        if seen["bravo"]["arrived"] is not None:
            raise SystemExit("Bravo's search finished before the stop; try another seed")
        self.ready()
        marks, started = self.use_gate("bravo")
        report["retried"] = self.watch(marks, started, 330, lambda seen, now: seen["bravo"]["arrived"] is not None
                                       or any("Wilds search timed out" in line for _, line in seen["bravo"]["chat"]))
        time.sleep(5)
        self.finish("retried")

    def together(self):
        self.ready()
        marks, started = self.use_gate("alpha", "bravo")
        self.report["together"] = self.watch(marks, started, 330, lambda seen, now: all(
            s["arrived"] is not None or any("Wilds search timed out" in line for _, line in s["chat"]) for s in seen.values()))
        time.sleep(5)
        self.finish("together")

    def stops(self, count, after):
        rows = self.report["stops"] = []
        for number in range(count):
            self.ready()
            marks, started = self.use_gate(*self.pair.players)
            seen = self.watch(marks, started, after, lambda seen, now: any(s["arrived"] for s in seen.values()))
            row = {"searches": seen}
            rows.append(row)
            if any(s["arrived"] for s in seen.values()):
                raise SystemExit("a search finished before the stop; use a shorter --stop-after")
            began = time.time()
            row["hang"] = self.server.stop(f"stop-{number}")
            row["stop_seconds"] = round(time.time() - began, 1)
            self.save()
            time.sleep(10)
            self.server.launch()
            self.pair.join()
            row["after"] = self.state()
            self.save()

    def finish(self, step):
        self.report["end"] = end = self.state()
        self.report["homes_apart"] = distance(end["alpha"]["pos"], end["bravo"]["pos"])
        self.frames(step)
        self.save()


def main():
    parser = argparse.ArgumentParser()
    for name in ("--alpha", "--server", "--digest", "--log", "--evidence"):
        parser.add_argument(name, required=True)
    parser.add_argument("--bravo")
    parser.add_argument("--heap")
    parser.add_argument("--fresh", action="store_true")
    parser.add_argument("--stops", type=int, default=0)
    parser.add_argument("--stop-after", type=float, default=20)
    args = parser.parse_args()
    if not args.bravo and not args.stops:
        parser.error("--bravo is needed except with --stops")
    shared = Shared(args)
    shared.pair.join()
    shared.ready()
    if args.stops:
        shared.stops(args.stops, args.stop_after)
    elif args.fresh:
        shared.together()
    else:
        shared.restarts()
    ui.together(*(s.disconnect for s in shared.pair.players.values()))


if __name__ == "__main__":
    main()
