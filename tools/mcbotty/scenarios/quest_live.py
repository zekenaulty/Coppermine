"""#434: live quest cards and plan notices in fresh, disposable McBotty worlds.

Solo, from the title screen (repeat at GUI scales 2 and 3):
  python tools/mcbotty/scenarios/quest_live.py --game-dir runs/qa-client-one --world --evidence DIR
      [--difficulties expert extreme easy]
Party, with two named clients and a fresh flat server already running:
  python tools/mcbotty/scenarios/quest_live.py --game-dir runs/qa-client-alpha --bravo runs/qa-client-bravo
      --server runs/qa-server-pair --evidence DIR

The setup grants advancement witnesses, not the rewards. The clicks are real. Check the frames for text,
placement and live updates; report.json measures inventory counts and the solo Compound Gearbox chat notice.
FTB hides dependency-locked quests. Reset the prerequisite while the dependent card is already open.
"""
import argparse
import json
import re
import sys
import time
from pathlib import Path

from PIL import Image

HERE = Path(__file__).resolve().parents[1]
sys.path[:0] = [str(HERE), str(HERE / "scenarios")]
import ui  # noqa: E402
from field_manual import say  # noqa: E402
from origin_waypoint import join_latest, quit_to_title  # noqa: E402
from quest_glance_cards import CARDS, close, open_card  # noqa: E402
from two_players import Pair, join_party  # noqa: E402

IDS = {slug: quest for slug, quest, _ in CARDS}
IDS.update(gravel="51754600DE6D680D", sand="0C9AD686A9B3B6D0", pots="05E3BF85D332779F", gauges="696BF1B9CCD63E67")
PIPES = "create:fluid_pipe"
REDSTONE = "minecraft:redstone"


def timed_out_click(session):
    last = json.loads((session.bridge.evidence / "actions.jsonl").read_text().splitlines()[-1])
    return last.get("cmd") == "mouse" and last.get("reply", {}).get("error") == "minecraft_thread_timeout"


class SoloSession(ui.Session):
    def click(self, step, prefix):
        # World transitions can outlast the bridge response deadline on a cold software-rendered client.
        # Never repeat the click. Accept that specific timeout only after observing its destination.
        try:
            return super().click(step, prefix)
        except SystemExit:
            if not timed_out_click(self):
                raise
            if prefix == "Singleplayer":
                goal = lambda v: v.get("screen", {}).get("class", "").endswith(("CreateWorldScreen", "SelectWorldScreen"))
            elif prefix == "Save and Quit":
                goal = lambda v: v.get("screen", {}).get("class", "").endswith("TitleScreen")
            elif prefix in ("Play Selected World", "Yes", "Create New World"):
                goal = lambda v: ((v.get("in_world") and not v["screen"].get("present")) or
                                  v.get("screen", {}).get("class", "").endswith(("ConfirmScreen", "CreateWorldScreen")))
            else:
                raise
            self.wait_for(step, goal, timeout=600)
            return prefix


def card(session, slug, label):
    open_card(session, IDS[slug])
    session.act(label, "mouse", "move", "--x", 4, "--y", 4)
    return session.frame(label, 4)


def scroll_summary(session):
    # FTB Library routes wheel input to the widget already under the pointer.
    window = session.status()["window"]
    point = ("--x", window["gui_width"] // 2, "--y", int(window["gui_height"] * 0.7))
    session.act("hover", "mouse", "move", *point)
    session.act("hover", "settle", 10)
    for _ in range(2):
        session.act("scroll", "mouse", "scroll", *point, "--scroll", -2)
        session.act("scroll", "settle", 8)
    session.frame("long-list-why", 8)


def claim(session, frame, label):
    """FTB widgets aren't in the bridge. Use wheel_reward's close-cross anchor for a single reward."""
    scale = int(session.status()["window"]["gui_scale"])
    with Image.open(frame) as pic:
        rgb = pic.convert("RGB")
    x = rgb.width // 2 + 95 * scale
    top = next((y for y in range(rgb.height // 2) for i in range(x - 5 * scale, x + 5 * scale)
                if (pixel := rgb.getpixel((i, y)))[0] > 200 and max(pixel[1:]) < 100), None)
    if top is None:
        raise SystemExit(f"No FTB card close cross in {frame}")
    session.press(label, x / scale - 45, top / scale + 36)
    session.act(label, "mouse", "move", "--x", 4, "--y", 4)
    session.frame(label, 12)


def count(reply):
    match = re.search(r"Found (\d+) matching", reply)
    if match:
        return int(match[1])
    if "No items were found" in reply or "No items found" in reply:
        return 0
    raise SystemExit(f"Unexpected /clear count reply: {reply}")


def claim_all(session):
    """FTB 2101.1.39. With only the two gauges left, the reward selector uses its minimum width (220)."""
    card(session, "gauges", "gauges-before")
    session.act("map", "raw-key", "key.keyboard.escape", "click")
    session.frame("claim-map", 6)
    window = session.status()["window"]
    width, height = window["gui_width"], window["gui_height"]
    # Top of the right rail. Then Claim All immediately left of Close, at the foot of the 80%-high modal.
    session.press("selector", width - 10, 10)
    session.frame("claim-selector", 8)
    session.press("claim-all", width // 2 + 20, height * 9 // 10 - 12)
    session.frame("claim-all", 15)
    close(session)
    card(session, "gauges", "gauges-after")
    close(session)


def save(args, report):
    (Path(args.evidence) / "report.json").write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n",
                                                     encoding="utf-8")


def profiles(session, args, report):
    for mode in ("normal", *args.difficulties):
        if mode != "normal":
            say(session, mode, f"coppermine difficulty set {mode}")
            card(session, "second-kiln", f"queued-{mode}")
            close(session)
            quit_to_title(session)
            join_latest(session)
            session.act(mode, "settle", 35)
        active = say(session, mode, "coppermine difficulty")
        report[mode] = next((line for line in active if line.startswith("Industry")), "")
        if f"• {mode} " not in report[mode]:
            raise SystemExit(f"{mode} did not apply: {active}")
        for slug in ("second-kiln", "two-wheel-shed"):
            card(session, slug, f"{mode}-{slug}")
            close(session)
        save(args, report)


def solo(args):
    s = SoloSession(args.game_dir, args.evidence)
    if args.world:
        s.create_world("434")
    s.act("ready", "settle", 40)
    report = {"scale": s.status()["window"]["gui_scale"]}
    for command in ("gamerule sendCommandFeedback false", "clear @s", "curios clear @s", "time set 6000"):
        s.act("setup", "command", command)

    s.act("unlock", "command", f"ftbquests change_progress @s complete {IDS['gravel']}")
    s.act("unlock", "settle", 12)
    card(s, "sand", "sand-before-reset")
    s.act("lock", "command", f"ftbquests change_progress @s reset {IDS['gravel']}")
    s.frame("sand-locked", 20)
    close(s)
    s.act("partial", "command", "give @s minecraft:gravel 3")
    s.act("partial", "settle", 35)
    card(s, "gravel", "gravel-3")
    s.act("finish", "command", "give @s minecraft:gravel 5")
    s.frame("gravel-8-live", 35)
    close(s)
    card(s, "sand", "sand-open")
    close(s)
    s.act("pots", "command", "give @s coppermine:crop_pot")
    s.act("pots", "settle", 35)
    card(s, "pots", "pots-one-of-two")
    close(s)

    card(s, "second-grain", "pipes-pending")
    s.act("earn", "command", "advancement grant @s only coppermine:fanworks/water_trial")
    available = s.frame("pipes-available-live", 30)
    claim(s, available, "pipes-claimed-live")
    close(s)
    report["pipes_after_claim"] = count(" ".join(say(s, "pipes", f"clear @s {PIPES} 0")))
    claimed = card(s, "second-grain", "pipes-claimed-reopened")
    claim(s, claimed, "pipes-repeat")
    close(s)
    report["pipes_after_repeat"] = count(" ".join(say(s, "pipes", f"clear @s {PIPES} 0")))
    save(args, report)

    s.act("turn", "command", "advancement grant @s only coppermine:hydraulics/first_turn")
    s.act("turn", "settle", 25)
    card(s, "four-times-as-fast", "gears-pending")
    close(s)
    s.act("clear-chat", "raw-key", "key.keyboard.f3", "down")
    s.act("clear-chat", "raw-key", "key.keyboard.d", "click")
    s.act("clear-chat", "raw-key", "key.keyboard.f3", "up")
    mark = s.chat_mark()
    s.act("gear", "command", "advancement grant @s only coppermine:hydraulics/gear_train")
    s.frame("gear-notice", 15)
    card(s, "four-times-as-fast", "gears-done")
    close(s)
    claim_all(s)
    report["gauges"] = [count(" ".join(say(s, "gauges", f"clear @s create:{gauge} 0")))
                        for gauge in ("speedometer", "stressometer")]
    card(s, "skyfire", "long-list")
    for key in ("tab", "down", "page.down"):
        s.act("keys", "raw-key", f"key.keyboard.{key}", "click")
        s.frame("after-" + key.replace(".", "-"), 3)
    scroll_summary(s)
    close(s)

    for slug, _, needs in CARDS:
        if slug in ("second-kiln", "two-wheel-shed"):
            for quest in needs:
                s.act("profiles", "command", f"ftbquests change_progress @s complete {quest}")
    profiles(s, args, report)
    report["gear_notices"] = [line for line in s.chat_since(mark) if "Compound Gearbox" in line and "Project Table" in line]
    save(args, report)
    if (report["pipes_after_claim"] != 2 or report["pipes_after_repeat"] != 2 or report["gauges"] != [1, 1]
            or len(report["gear_notices"]) != 1):
        raise SystemExit(f"Expected two pipes, one of each gauge and one grouped notice: {report}")


def team(args):
    pair = Pair(args)
    a, b, server = pair.alpha, pair.bravo, pair.server
    # Stagger cold JEI and recipe loading on CPU-limited hosts.
    for player in (b, a):
        player.join_server(server.address)
    time.sleep(5)
    report = {}
    server.run("setup", "difficulty peaceful")
    join_party(pair, report)
    for player in (a, b):
        server.run("setup", f"clear {player.name}")
        server.run("setup", f"curios clear {player.name}")

    def view(player, slug, label):
        # Open the specified book page via the server. Neither player needs operator rights.
        server.run(label, f"execute as {player.name} run ftbquests open_book {IDS[slug]}")
        player.wait_for(label, lambda v: v.get("screen", {}).get("class", "").endswith("ScreenWrapper"))
        player.act(label, "mouse", "move", "--x", 4, "--y", 4)
        return player.frame(label, 15)

    def counts(item):
        return [count(server.run("count", f"clear {s.name} {item} 0")) for s in (a, b)]

    server.run("setup", f"advancement grant {a.name} only coppermine:fanworks/water_trial")
    time.sleep(2)
    view(b, "second-grain", "team-available")
    claim(a, view(a, "second-grain", "team-available"), "team-claimed")
    b.frame("teammate-claimed-live", 15)
    report["pipes_after_claim"] = counts(PIPES)
    # Same shared claim, independent personal lesson. Keep Bravo's card open through the second witness.
    server.run("lesson", f"advancement grant {b.name} only coppermine:fanworks/water_trial")
    b.frame("teammate-lesson-live", 25)
    close(a)
    close(b)
    try:
        b.disconnect()
    except SystemExit:
        if not timed_out_click(b):
            raise
        b.wait_for("disconnect", lambda v: not v.get("in_world") and
                   v.get("screen", {}).get("class", "").endswith(("JoinMultiplayerScreen", "TitleScreen")))
    b.join_server(server.address)
    b.act("reconnect", "settle", 35)
    claim(b, view(b, "second-grain", "teammate-claimed-rejoined"), "teammate-repeat")
    close(b)
    report["pipes_after_repeat"] = counts(PIPES)
    save(args, report)

    # Follow the actual chain so even a fresh party can see the personal reward card.
    for quest in (IDS["first-kiln"], "23A54538EBAD3A97", IDS["other-address"], "2B7622FE2C028996",
                  "2E58B3EE82F15346", "3E5A8DF754833EF6", IDS["first-two-fares"]):
        server.run("setup", f"ftbquests change_progress {a.name} complete {quest}")
    time.sleep(2)
    claim(a, view(a, "first-two-fares", "personal-available"), "personal-claimed")
    close(a)
    report["redstone_after_first"] = counts(REDSTONE)
    claim(b, view(b, "first-two-fares", "personal-still-available"), "personal-claimed")
    close(b)
    report["redstone_after_both"] = counts(REDSTONE)
    save(args, report)

    # Repeat the reset on Bravo's more compact layout and check long lists at that scale.
    server.run("unlock", f"ftbquests change_progress {b.name} complete {IDS['gravel']}")
    b.act("unlock", "settle", 12)
    view(b, "sand", "sand-before-reset")
    server.run("lock", f"ftbquests change_progress {b.name} reset {IDS['gravel']}")
    b.frame("sand-locked", 20)
    close(b)
    view(b, "skyfire", "long-list")
    scroll_summary(b)
    close(b)
    if (report["pipes_after_claim"] != [2, 0] or report["pipes_after_repeat"] != [2, 0]
            or report["redstone_after_first"] != [2, 0] or report["redstone_after_both"] != [2, 2]):
        raise SystemExit(f"Unexpected team/personal payouts: {report}")


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--game-dir", required=True)
    p.add_argument("--evidence", required=True)
    p.add_argument("--world", action="store_true")
    p.add_argument("--difficulties", nargs="+", choices=("expert", "extreme", "easy"), default=[])
    p.add_argument("--bravo")
    p.add_argument("--server")
    args = p.parse_args()
    if args.bravo or args.server:
        if not (args.bravo and args.server) or args.world or args.difficulties:
            p.error("Team mode needs --bravo and --server and no solo options")
        args.alpha, args.digest, args.heap = args.game_dir, None, None  # Pair only connects to the running server.
        team(args)
    else:
        solo(args)
    print("Counts checked. Review the captured frames for live status and layout.")
