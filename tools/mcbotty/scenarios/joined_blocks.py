"""#573: the same generated buildings on two servers with one seed, before and after a change to how blocks join.

python scenarios/joined_blocks.py --game-dir runs/qa-client-NAME --server runs/qa-server-NAME --evidence EVIDENCE_DIR
                                  --view NAME X Y Z YAW PITCH [--view ...]

The client joins the server in spectator mode at noon and takes one HUD-less frame from each view. Run it once per
server with the same views. The areas should already be generated and saved.
"""
import argparse
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import rcon  # noqa: E402
import ui  # noqa: E402


def main():
    parser = argparse.ArgumentParser()
    for name in ("--game-dir", "--server", "--evidence"):
        parser.add_argument(name, required=True)
    parser.add_argument("--view", nargs=6, action="append", required=True)
    args = parser.parse_args()
    Path(args.evidence).mkdir(parents=True, exist_ok=True)
    session = ui.Session(args.game_dir, args.evidence)
    server = rcon.Rcon.for_server(args.server)
    player = json.loads((Path(args.game_dir) / "mcbotty-client.json").read_text())["user"]
    session.join_server("127.0.0.1:" + rcon.properties(args.server)["server-port"])
    time.sleep(4)
    for command in ("gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "time set noon", "weather clear",
                    f"gamemode spectator {player}"):
        server.command(command)
    session.act("hud", "raw-key", "key.keyboard.f1", "click")
    for name, *where in args.view:
        server.command(f"execute in minecraft:overworld run tp {player} {' '.join(where)}")
        session.frame(name, 120)
    session.act("hud", "raw-key", "key.keyboard.f1", "click")
    session.disconnect()


if __name__ == "__main__":
    main()
