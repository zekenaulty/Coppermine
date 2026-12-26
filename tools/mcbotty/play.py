"""python3 play.py STEP ACTION [ARGS...]
Start at 1 and use the next number from each receipt. For a lost reply use
'python3 play.py receipt STEP' on the same host. This never sends an input.
If busy, wait and check again. If missing, stop and consult the operator.
Judge the result from the PNG. Input can be ignored
by the game and the world keeps ticking between actions.

  see | wait TICKS | bookmark | finish
  look RIGHT DOWN                 relative degrees (-180..180, -90..90)
  key NAME                        inventory, quests, 1..9, swap, drop, drop-stack,
                                  attack, use, sneak+use. Movement keys below
                                  (including jump) can overshoot under load.
  hold KEYS TICKS                 join with +, e.g. forward+jump, sneak+use
                                  forward/back/left/right/sneak/sprint/jump/attack/use
  hover X Y | shift-hover X Y     PNG pixels from the top left
  click BUTTON X Y                left/right, shift-left or shift-right
  drag BUTTON X Y X Y [X Y ...]   left/right, up to 9 points along the path
  scroll N X Y                    -1 down, 1 up, on screen
  key NAME                        in menus: escape, r, u, 1..9, backspace, tab,
                                  page-up/down, shift+page-up/down, arrows
                                  (left/right/up/down), space, equal, minus
  key NAME                        in a written book: page-up/down, escape
  text WORDS                      inventory search only, after clicking a field.
                                  May miss the search box. Check the frame.

Ticks are 1..80. To interrupt a held input use 'python3 play.py cancel' from
another terminal, then read the original receipt. Don't send overlapping steps.
"""
import json
import socket
import sys
from pathlib import Path


def main(args):
    if not args or args == ["--help"]:
        print(__doc__)
        return
    root = Path(__file__).resolve().parent
    try:
        with socket.socket(socket.AF_UNIX) as sock:
            sock.settimeout(75)  # A software-rendered JEI click took 39 s in the dedicated pilot.
            sock.connect(str(root / "input.sock"))
            sock.sendall(json.dumps(args).encode() + b"\n")
            receipt = json.loads(sock.makefile("rb").readline(2048))
    except (OSError, ValueError):
        raise SystemExit("No receipt. Check with the operator before continuing.") from None
    if "frame" in receipt:
        receipt["frame"] = str(root / receipt["frame"])
    print(json.dumps(receipt))


if __name__ == "__main__":
    main(sys.argv[1:])
