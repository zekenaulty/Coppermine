"""#300: how long the Wilds gate and /coppermine rtp home preview search for a clearing, and where the time goes.

python scenarios/wilds_search_times.py --game-dir runs/qa-client-NAME --server runs/qa-server-NAME --address HOST:PORT
    --log SERVER_LOG --evidence EVIDENCE_DIR [--previews 2] [--reserve-wait SECONDS]
Start the client at the title screen and a freshly prepared server (world preset coppermine:hub) with the seed to test.
For fresh searches set reserveSize = 0 under [wilds] in the server's config/coppermine-server.toml before it starts, or
the background reserve prepares clearings while the player is online. The player must be the server's only one.
  founding  use the Hub's Wilds gate with no home yet, and wait for the search to end
  preview   back at the original home each time, /coppermine rtp home preview, and wait for the search to end
  --reserve-wait waits in the Hub first, up to that long, for the reserve to prepare a clearing for the gate
Results come from the server's own "Wilds search finished" line, so they need no chat reading. times.json holds one row
per search. Searches pick random places, so compare several, never one with one.
"""
import argparse
import json
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import rcon  # noqa: E402
import ui  # noqa: E402
from hub_no_progress import aim, chat, log_mark  # noqa: E402
from rtp_travel import GATES, HUB_SPAWN, dimension, pos  # noqa: E402

DONE = "Wilds search finished: "
FIELDS = re.compile(r"kind=(\w+), outcome=(.*?), candidates=(\d+), elapsedMs=(\d+), rejections=\{(.*?)\}, "
                    r"captured=(\d+), uncaptured=(\d+), phases=\{(.*)\}")
PHASE = re.compile(r"(\w+)=\{loaded=(\d+), unfinished=(\d+), loadMs=(\d+), checkMs=(\d+)\}")


def parse(line):
    """One finished search from the server's log line."""
    found = FIELDS.search(line)
    if not found:
        raise SystemExit(f"unreadable search line: {line}")
    kind, outcome, candidates, elapsed, rejections, captured, uncaptured, phases = found.groups()
    return {"kind": kind, "outcome": outcome, "candidates": int(candidates), "seconds": round(int(elapsed) / 1000, 1),
            "rejections": {k: int(n) for k, n in re.findall(r"([^=,][^=]*)=(\d+)(?:, |$)", rejections)},
            "captured": int(captured), "uncaptured": int(uncaptured),
            "phases": {name: dict(zip(("loaded", "unfinished", "load_ms", "check_ms"), map(int, numbers)))
                       for name, *numbers in PHASE.findall(phases)}}


def finished(log, start, kinds, seconds):
    """The first search of these kinds to finish after byte start of the log."""
    end = time.monotonic() + seconds
    while time.monotonic() < end:
        with open(log, "rb") as f:
            f.seek(start)
            text = f.read().decode("utf-8", "replace")
        for line in text.splitlines(keepends=True):
            if DONE in line and line.endswith("\n") and (row := parse(line))["kind"] in kinds:
                return row
        time.sleep(1)
    raise SystemExit(f"no {'/'.join(kinds)} search finished within {seconds} s")


def main():
    parser = argparse.ArgumentParser()
    for name in ("--game-dir", "--server", "--address", "--log", "--evidence"):
        parser.add_argument(name, required=True)
    parser.add_argument("--previews", type=int, default=2)
    parser.add_argument("--reserve-wait", type=int, default=0)
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    server = rcon.Rcon.for_server(args.server)
    player = json.loads((Path(args.game_dir) / "mcbotty-client.json").read_text())["user"]
    rows = []

    def add(row):
        rows.append(row)
        (Path(args.evidence) / "times.json").write_text(json.dumps(rows, indent=1) + "\n", encoding="utf-8")
        print(json.dumps(row), flush=True)

    def size():
        return Path(args.log).stat().st_size

    started = size()
    session.join_server(args.address)
    server.command(f"op {player}")  # known to an offline-mode server only once they have joined
    time.sleep(5)
    if args.reserve_wait:
        add(finished(args.log, started, ("reserve",), args.reserve_wait))
    server.command(f"gamemode survival {player}")
    # A preview can take five minutes beside the home at night; a death cancels the search.
    server.command(f"effect give {player} minecraft:resistance infinite 4 true")
    server.command(f"execute in minecraft:overworld run tp {player} {HUB_SPAWN}")
    time.sleep(3)
    server.command(f"item replace entity {player} weapon.mainhand with minecraft:air")
    gate = GATES["wilds"]
    mark, said = size(), log_mark(session)
    for _ in range(5):  # claims may still be loading just after the join
        aim(session, (gate[0] + 0.5, 64, gate[2] + 2.5), gate)
        session.act("gate", "key", "key.use", "click")
        time.sleep(4)
        if any("Stay near this gate" in line for line in chat(session, said)[0]):
            break
    else:
        raise SystemExit(f"the gate started no search: {chat(session, said)[0][-3:]}")
    add(finished(args.log, mark, ("founding",), 900))
    time.sleep(5)
    if dimension(session) == "minecraft:overworld":
        raise SystemExit("the gate made no home, so there is nothing to preview")
    session.frame("W-home", 4)
    x, y, z = pos(session)
    wilds = dimension(session)
    for number in range(args.previews):
        server.command(f"execute in {wilds} run tp {player} {x} {y} {z}")
        time.sleep(15)  # let the home's own chunks settle
        mark = size()
        session.act("preview", "command", "coppermine rtp home preview")
        add(finished(args.log, mark, ("preview",), 900))
    session.disconnect()


if __name__ == "__main__":
    main()
