"""#997: engage the Rotor Harness from every starting condition, fly it, and find its keys in Controls.

python scenarios/harness_activation.py PHASE [PHASE ...] --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR [--key KEY]
  world     make a flat world with a Survival player (needs the title screen)
  refusals  press the engage key with no harness, an unwound, nearly empty and worn one, in water and riding,
            then with a wound one in the chest slot. Frames R-*. The half-second cooldown is left to EquipmentGameTests
  flight    with a wound harness on the back: engage, rise, move, change gear, descend, disengage. Frames F-*
  search    type words into the Controls search and keep a frame of the rows each one finds. Frames S-*
  shared    bind the engage key to G through Controls, as controls saved before #535 have it, and press it: Curios opens
            over the rotor and chat names the clash. The notice shows once a session.
            Leaves the key on G, so run it last. Frames G-*
  moved     from the title screen, with G saved, config/coppermine-harness-key.txt absent and a world to join: the key moves
            to H, chat says so and H engages. Then choose G in Controls, rejoin, and G is kept. Frames M-*
  kept      in a world: with the one-time check cleared before each rejoin, the key stays on G when Curios is on Ctrl+G and when
            H is taken, and moves when both are on plain G. On G with Curios on Ctrl+G, G engages with no screen and no
            shared-key notice. Frames K-*. Leaves Curios on G and the harness on H
  gears     hold, then tap the gear key on the harness and on a chopper, then engage again: taps count and none carry over.
            Frames V-*. Needs the default keys
--key is the engage key the phases press, key.keyboard.h unless given. Results go to EVIDENCE_DIR/PHASE.json.
The harness is given by command already wound, so this doesn't cover crafting or winding one.
"""
import argparse
import json
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import ui  # noqa: E402
from origin_waypoint import join_latest, quit_to_title  # noqa: E402

HARNESS = "coppermine:rotor_harness"
WORDS = ("coppermine", "rotor", "harness", "fly", "flight", "chopper", "skill", "belt", "golem")


class Run:
    def __init__(self, args):
        self.session = ui.Session(args.game_dir, args.evidence)
        self.key = args.key

    def do(self, *lines):
        for line in lines:
            self.session.act("setup", "command", line)
            time.sleep(0.25)

    def ask(self, line):
        """A command's chat reply."""
        mark = self.session.chat_mark()
        self.do(line)
        time.sleep(0.3)
        return " ".join(self.session.chat_since(mark))

    def wear(self, data="{DriveCharge:24000}", damage=0):
        self.do(f"curios replace back 0 @s with {HARNESS}[custom_data={data},damage={damage}]")

    def bare(self):
        self.do("curios replace back 0 @s with minecraft:air", "item replace entity @s armor.chest with air")

    def press(self, key, step="press"):
        self.session.act(step, "raw-key", key, "click")

    def hold(self, key, seconds):
        self.session.act("hold", "raw-key", key, "down")
        time.sleep(seconds)
        self.session.act("hold", "raw-key", key, "up")

    def reading(self):
        """Height and the harness's flight grant. Turns command feedback off again, so chat stays out of the frames."""
        self.do("gamerule sendCommandFeedback true")
        height = re.search(r"(-?[\d.]+)d", self.ask("data get entity @s Pos[1]"))
        flying = re.search(r"(\d)b", self.ask("data get entity @s abilities.mayfly"))
        self.do("gamerule sendCommandFeedback false")
        return {"y": float(height[1]) if height else None, "harness_flight": bool(flying and flying[1] == "1"),
                "screen": self.session.screen_class()}

    def frame(self, name, settle=4):
        """A frame with the chat cleared (F3+D), which otherwise covers the action bar and the rotor readout."""
        self.session.act("chat", "raw-key", "key.keyboard.f3", "down")
        self.press("key.keyboard.d", "chat")
        self.session.act("chat", "raw-key", "key.keyboard.f3", "up")
        self.session.frame(name, settle=settle)

    def engage(self, name):
        self.press(self.key)
        self.frame(name)
        return self.reading()

    def close(self):
        for _ in range(4):
            if not self.session.screen_class():
                return
            self.press("key.keyboard.escape", "close")
            time.sleep(0.5)

    def settle(self):
        """Back to the platform with no harness engaged and the cooldown over."""
        self.close()
        self.do("ride @s dismount", "effect clear @s", "tp @s 0.5 -60 0.5 0 0")
        self.bare()
        time.sleep(1)

    def world(self):
        self.session.create_world("997")
        self.do("gamerule doDaylightCycle false", "gamerule doMobSpawning false", "time set noon",
                "gamerule sendCommandFeedback true", "fill 6 -61 6 9 -61 9 water", "fill 6 -62 6 9 -62 9 water",
                "fill 6 -63 6 9 -63 9 stone", "gamemode survival")
        return self.reading()

    def refusals(self):
        found = {}

        def case(name, *setup):
            self.settle()
            for step in setup:
                step()
            time.sleep(0.6)
            found[name] = self.engage(f"R-{name}")

        case("none")
        case("unwound", lambda: self.wear("{}"))
        case("low", lambda: self.wear("{DriveCharge:40}"))
        case("worn", lambda: self.wear(damage=299))
        case("water", self.wear, lambda: self.do("tp @s 8 -62.5 8"))
        case("riding", self.wear, lambda: self.do("summon minecraft:pig 0.5 -60 0.5 {NoAI:1b,Tags:[\"q\"]}",
                                                  "ride @s mount @e[tag=q,limit=1]"))
        self.do("ride @s dismount", "kill @e[tag=q]")
        case("chest", lambda: self.do(f"item replace entity @s armor.chest with {HARNESS}[custom_data={{DriveCharge:24000}}]"))
        self.press(self.key)
        return found

    def flight(self):
        found = {}
        self.settle()
        self.wear()
        time.sleep(0.6)
        found["engaged"] = self.engage("F-engaged")
        self.close()
        self.hold("key.keyboard.space", 1.5)
        found["risen"] = self.reading()
        self.frame("F-risen", settle=2)
        self.hold("key.keyboard.w", 1)
        for gear in ("cruise", "express"):
            self.press("key.keyboard.v")
            self.frame(f"F-{gear}", settle=4)
        self.hold("key.keyboard.x", 0.6)
        found["descended"] = self.reading()
        self.frame("F-descended", settle=2)
        found["disengaged"] = self.engage("F-disengaged")
        return found

    def controls(self):
        session = self.session
        self.close()
        self.press("key.keyboard.escape", "controls")
        time.sleep(0.8)
        for label in ("Options...", "Controls..."):
            session.click("controls", label)
            time.sleep(0.8)
        # Option rows aren't reported as widgets. Key Binds is the second button of the first row.
        session.act("controls", "mouse", "click", "--x", 400, "--y", 50)
        time.sleep(1)

    def field(self):
        return next(w for w in self.session.widgets() if "EditBox" in (w.get("class") or ""))

    def type(self, word):
        box = self.field()
        self.session.act("search", "mouse", "click", "--x", box["x"] + 20, "--y", box["y"] + box["height"] / 2)
        self.session.act("search", "raw-key", "key.keyboard.left.control", "down")
        self.press("key.keyboard.a", "search")
        self.session.act("search", "raw-key", "key.keyboard.left.control", "up")
        self.press("key.keyboard.backspace", "search")
        self.session.act("search", "text", word)
        time.sleep(0.5)

    def search(self):
        self.controls()
        found = {}
        for word in WORDS:
            self.type(word)
            self.session.frame(f"S-{word}")
            found[word] = f"S-{word}.png"
        self.close()
        return found

    def saved(self, name="key.coppermine.harness_engage"):
        text = (Path(self.session.game_dir) / "options.txt").read_text(encoding="utf-8")
        return re.search(rf"^key_{re.escape(name)}:(.*)$", text, re.M)[1]

    def bind(self, word, y, *keys):
        """Bind the row at y that a Controls search finds. Several keys are held together, the last one pressed."""
        self.controls()
        self.type(word)
        self.session.act("bind", "mouse", "click", "--x", 397, "--y", y)
        time.sleep(0.3)
        for key in keys[:-1]:
            self.session.act("bind", "raw-key", key, "down")
        self.press(keys[-1], "bind")
        for key in keys[:-1]:
            self.session.act("bind", "raw-key", key, "up")
        time.sleep(0.5)

    def rejoin_unchecked(self):
        """Save and rejoin as if the one-time key check had never run. Returns the harness key and any chat about it."""
        self.close()
        quit_to_title(self.session)
        (Path(self.session.game_dir) / "config/coppermine-harness-key.txt").unlink(missing_ok=True)
        mark = self.session.chat_mark()
        join_latest(self.session)
        time.sleep(1)
        return {"key": self.saved(), "curios": self.saved("key.curios.open.desc"),
                "chat": [line for line in self.session.chat_since(mark) if "Rotor Harness now flies" in line]}

    def kept(self):
        g, h, ctrl = "key.keyboard.g", "key.keyboard.h", "key.keyboard.left.control"
        found = {}
        self.bind("rotor", 100, g)
        self.close()
        self.bind("curios", 50, ctrl, g)
        self.session.frame("K-curios-ctrl-g")
        found["curios_ctrl_g"] = self.rejoin_unchecked()
        self.settle()
        self.wear()
        time.sleep(0.6)
        mark = self.session.chat_mark()
        self.press(g)
        self.session.frame("K-engaged-on-g", settle=8)
        found["on_g"] = self.reading()
        found["on_g"]["notice"] = [line for line in self.session.chat_since(mark) if "also triggers" in line]
        self.press(g)
        self.bind("curios", 50, g)
        self.close()
        self.bind("golem", 50, h)
        self.session.frame("K-h-taken")
        found["h_taken"] = self.rejoin_unchecked()
        self.bind("golem", 50, "key.keyboard.r")
        found["both_g"] = self.rejoin_unchecked()
        return found

    def bind_g(self, frame):
        self.controls()
        self.type("rotor")
        # Key rows aren't reported as widgets. Fly on/off is the third of the three rotor rows.
        self.session.act("bind", "mouse", "click", "--x", 397, "--y", 100)
        time.sleep(0.3)
        self.press("key.keyboard.g", "bind")
        time.sleep(0.5)
        self.session.frame(frame)

    def moved(self):
        session = self.session
        found = {"saved": self.saved()}
        mark = session.chat_mark()
        join_latest(session)
        session.frame("M-joined", settle=20)
        found["chat"] = [line for line in session.chat_since(mark) if "Rotor Harness now flies" in line]
        found["moved"] = self.saved()
        self.settle()
        self.wear()
        time.sleep(0.6)
        self.press("key.keyboard.h")
        session.frame("M-engaged", settle=8)
        found["on_h"] = self.reading()
        self.press("key.keyboard.h")
        self.bind_g("M-chosen")
        self.close()
        found["chosen"] = self.saved()
        quit_to_title(session)
        mark = session.chat_mark()
        join_latest(session)
        time.sleep(1)
        found["rejoined"] = self.saved()
        found["chat_again"] = [line for line in session.chat_since(mark) if "Rotor Harness now flies" in line]
        return found

    def shared(self):
        session = self.session
        self.bind_g("G-bound")
        self.settle()
        self.wear()
        time.sleep(0.6)
        mark = session.chat_mark()
        self.press("key.keyboard.g")
        session.frame("G-pressed", settle=12)
        found = {"screen": session.screen_class()}
        self.press("key.keyboard.g")
        session.frame("G-closed", settle=12)
        found["chat"] = [line for line in session.chat_since(mark) if "also triggers" in line]
        return found

    def gears(self):
        gear = "key.keyboard.v"
        self.settle()
        self.wear()
        time.sleep(0.6)
        self.press(self.key)
        self.hold("key.keyboard.space", 1)
        self.hold(gear, 0.2)
        self.frame("V-harness-hold")
        self.press(gear)
        self.frame("V-harness-tap")
        self.press(self.key)
        self.settle()
        self.wear()
        self.do("summon coppermine:clockwork_chopper 0.5 -60 0.5",
                "ride @s mount @e[type=coppermine:clockwork_chopper,limit=1]")
        time.sleep(4)  # the pilot hint covers the gear message
        self.hold(gear, 0.2)
        self.frame("V-chopper-hold")
        self.press(gear)
        self.frame("V-chopper-tap")
        self.do("ride @s dismount", "kill @e[type=coppermine:clockwork_chopper]")
        time.sleep(1)
        self.press(self.key)
        self.frame("V-harness-again", settle=8)
        self.press(self.key)
        return {"frames": ["harness-hold", "harness-tap", "chopper-hold", "chopper-tap", "harness-again"]}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("phases", nargs="+", choices=("world", "refusals", "flight", "search", "gears", "moved", "kept", "shared"))
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--key", default="key.keyboard.h")
    args = parser.parse_args()
    run = Run(args)
    for phase in args.phases:
        result = getattr(run, phase)()
        (Path(args.evidence) / f"{phase}.json").write_text(json.dumps(result, indent=1) + "\n", encoding="utf-8")
        print("RESULT", phase, json.dumps(result))


if __name__ == "__main__":
    main()
