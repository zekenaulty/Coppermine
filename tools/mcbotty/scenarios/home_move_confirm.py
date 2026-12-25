"""#285: /coppermine rtp home move asks before it searches, in a real client on a dedicated server.

python scenarios/home_move_confirm.py --alpha runs/qa-client-NAME --server runs/qa-server-NAME --digest DIGEST
                                      --evidence EVIDENCE_DIR
Needs a fresh Hub-preset server running from DIGEST and one launched client. The player founds a Wilds home through the
gate, is made an operator, then: confirms with nothing asked; asks, and waits 20 s to see that nothing starts; clicks
[Move base] in the chat; and waits for the base to arrive. A second ask should say the last move can't be undone any
more. It lets that one expire, confirms too late, and checks that home hasn't moved. report.json holds each step's chat.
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
ENDS = ("Your base moved to", "Wilds base move stopped", "cancelled")


def main():
    parser = argparse.ArgumentParser()
    for name in ("--alpha", "--server", "--digest", "--evidence"):
        parser.add_argument(name, required=True)
    parser.add_argument("--heap", default="3G")
    parser.add_argument("--founded", action="store_true", help="the player already stands at their Wilds home")
    parser.add_argument("--click", nargs=2, type=int, default=(20, 1),
                        help="where [Move base] is: GUI x, and lines above the newest chat line")
    args = parser.parse_args()
    args.bravo = None
    pair, report = Pair(args), {}

    def save(key, value):
        report[key] = value
        (Path(args.evidence) / "report.json").write_text(json.dumps(report, indent=1) + "\n", encoding="utf-8")
        print(key, value, flush=True)

    pair.join()
    alpha, server = pair.alpha, pair.server
    if not args.founded:
        server.run("setup", f"op {alpha.name}")
        server.run("setup", "difficulty peaceful")
        found_wilds(pair, "alpha", report)
        save("home", report["alpha_home"])
    save("confirm_unasked", say(alpha, "unasked", MOVE + " confirm"))
    start = server.pos(alpha.name)
    mark = alpha.chat_mark()
    save("asked", say(alpha, "ask", MOVE))
    time.sleep(20)
    save("after_20_s", {"new_chat": alpha.chat_since(mark)[len(report["asked"]):], "moved": server.pos(alpha.name) != start})
    alpha.act("chat", "raw-key", "key.keyboard.t", "click")
    time.sleep(1)
    alpha.frame("asked", 5)
    height = alpha.status()["screen"]["height"]
    alpha.act("click", "mouse", "click", "--x", args.click[0], "--y", height - 45 - 9 * args.click[1])
    time.sleep(1)
    alpha.act("click", "raw-key", "key.keyboard.escape", "click")
    time.sleep(2)
    save("clicked", alpha.chat_since(mark)[len(report["asked"]):])
    if not any("Searching" in line for line in report["clicked"]):
        raise SystemExit("the click did not start the search; see asked.png")
    for _ in range(200):
        if any(end in line for line in alpha.chat_since(mark) for end in ENDS):
            break
        time.sleep(3)
    save("result", alpha.chat_since(mark)[-2:])
    save("arrived", server.pos(alpha.name))
    time.sleep(5)
    save("asked_again", say(alpha, "again", MOVE))
    time.sleep(63)
    save("too_late", say(alpha, "late", MOVE + " confirm"))
    save("still_there", server.pos(alpha.name) == report["arrived"])


if __name__ == "__main__":
    main()
