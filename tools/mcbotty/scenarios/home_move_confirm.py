"""#285: /coppermine rtp home move asks before it searches, in a real client on a dedicated server.

python scenarios/home_move_confirm.py --alpha runs/qa-client-NAME --server runs/qa-server-NAME --digest DIGEST
                                      --evidence EVIDENCE_DIR
Needs a fresh Hub-preset server running from DIGEST and one launched client. The player founds a Wilds home through the
gate, is made an operator, then: confirms with nothing asked; asks, and waits 20 s to see that nothing starts; clicks
[Move base] in the chat; and waits for the base to arrive. A second ask should say the last move can't be undone any
more. It lets that one expire, confirms too late, and checks that home hasn't moved. Then it asks to undo the move, waits,
and clicks [Undo move]. --undo does only that part, for a player whose base has moved. report.json holds each step's chat.
"""
import argparse
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
from two_players import Pair, found_wilds, say  # noqa: E402

MOVE = "coppermine rtp home move"
UNDO = "coppermine rtp home revert"
UNDO_ENDS = ("Your base is back", "was not moved back", "The revert stopped", "Moving your base back failed")
ENDS = ("Your base moved to", "Wilds base move stopped", "cancelled")


def main():
    parser = argparse.ArgumentParser()
    for name in ("--alpha", "--server", "--digest", "--evidence"):
        parser.add_argument(name, required=True)
    parser.add_argument("--heap", default="3G")
    parser.add_argument("--founded", action="store_true", help="the player already stands at their Wilds home")
    parser.add_argument("--undo", action="store_true", help="only undo; the player stands at a base that has moved")
    parser.add_argument("--click", nargs=2, type=int, default=(20, 1),
                        help="where the link is: GUI x, and lines above the newest chat line")
    args = parser.parse_args()
    args.bravo = None
    pair, report = Pair(args), {}

    def save(key, value):
        report[key] = value
        (Path(args.evidence) / "report.json").write_text(json.dumps(report, indent=1) + "\n", encoding="utf-8")
        print(key, value, flush=True)

    pair.join()
    alpha, server = pair.alpha, pair.server
    server.run("setup", "difficulty peaceful")  # the player stands still outdoors for minutes
    if not args.founded:
        server.run("setup", f"op {alpha.name}")
        found_wilds(pair, "alpha", report)
        save("home", report["alpha_home"])

    def ask_and_click(step, command, started, ends):
        """Confirm with nothing asked, ask, wait 20 s, click the link and wait for the end."""
        save(f"{step}_confirm_unasked", say(alpha, step, command + " confirm"))
        start, mark = server.pos(alpha.name), alpha.chat_mark()
        asked = say(alpha, step, command)
        save(f"{step}_asked", asked)
        time.sleep(20)
        save(f"{step}_after_20_s", {"new_chat": alpha.chat_since(mark)[len(asked):], "moved": server.pos(alpha.name) != start})
        alpha.act(step, "raw-key", "key.keyboard.t", "click")
        time.sleep(1)
        alpha.frame(f"{step}-asked", 5)
        height = alpha.status()["screen"]["height"]
        alpha.act(step, "mouse", "click", "--x", args.click[0], "--y", height - 45 - 9 * args.click[1])
        time.sleep(1)
        alpha.act(step, "raw-key", "key.keyboard.escape", "click")
        time.sleep(2)
        clicked = alpha.chat_since(mark)[len(asked):]
        save(f"{step}_clicked", clicked)
        if not any(started in line for line in clicked):
            raise SystemExit(f"the click did not start it; see {step}-asked.png")
        for _ in range(200):
            if any(end in line for line in alpha.chat_since(mark) for end in ends):
                break
            time.sleep(3)
        time.sleep(5)
        save(f"{step}_result", [line for line in alpha.chat_since(mark) if any(end in line for end in ends)])
        save(f"{step}_arrived", server.pos(alpha.name))

    if not args.undo:
        ask_and_click("move", MOVE, "Searching", ENDS)
        save("asked_again", say(alpha, "again", MOVE))
        time.sleep(63)
        save("too_late", say(alpha, "late", MOVE + " confirm"))
        save("still_there", server.pos(alpha.name) == report["move_arrived"])
    ask_and_click("undo", UNDO, "Moving your base back", UNDO_ENDS)
    save("undo_twice", say(alpha, "twice", UNDO))


if __name__ == "__main__":
    main()
