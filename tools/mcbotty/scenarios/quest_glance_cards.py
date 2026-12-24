"""#434: a sample of the at-a-glance quest cards, open and completed, as the player sees them in the quest book.

python scenarios/quest_glance_cards.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR [--world]
    [--difficulties expert extreme easy]
Start it in a world with commands (or from the title screen with --world, which makes a Creative Superflat one).
Run it again after changing guiScale in options.txt to capture another GUI scale; frame names carry the scale.

For each card it completes the card's dependencies (three cards stay hidden until then, so a player never sees them
locked), resets the card and opens the book on it, then completes it and opens it again. It saves, per card:
  <card>-s<scale>-open     the card as a player first meets it
  <card>-s<scale>-open-end the same card scrolled to the bottom, when its text runs past the panel
  <card>-s<scale>-done     after its tasks are complete, rewards waiting
  <card>-s<scale>-done-end that card scrolled to the bottom
  <card>-s<scale>-<mode>   a card whose rewards or parts differ, after switching to each of --difficulties and rejoining
  keys-s<scale>-*          Tab, arrow keys and Escape pressed on one open card
"""
import argparse
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import ui  # noqa: E402
from storage_kit_repaint import rejoin  # noqa: E402

# Card slug, quest id, the ids that must be complete before the card shows.
CARDS = [
    ("first-kiln", "565BA1DB129C5F0C", ()),
    ("second-kiln", "6196AF250669C196", ("565BA1DB129C5F0C",)),
    ("two-wheel-shed", "06FD7FC8832ACC72", ("5CD6DAA72FC8191E",)),
    ("four-times-as-fast", "4227996CAB71ADEB", ("696BF1B9CCD63E67",)),
    ("stones-in-a-stream", "2CD94D5FCAA609A6", ()),
    ("omni-tool-notes", "2F9008003AEBB0AD", ()),
    ("other-address", "52B79795A7F5FAD1", ("23A54538EBAD3A97",)),
    ("first-two-fares", "0E8F0A2F4293FF4A", ("3E5A8DF754833EF6",)),
    ("second-grain", "77ADB2CFE1E2486E", ()),
    ("copper-streak", "35CACCA8DFA659DF", ()),
    ("skyfire", "43BA500E154971E8", ()),
    ("village-mill", "40B8C74EBCD682B8", ("28D108F07E208851",)),
]
# Cards whose rewards or remaining parts depend on the difficulty.
BY_DIFFICULTY = ("second-kiln", "two-wheel-shed", "second-grain", "copper-streak")


def open_card(session, quest):
    session.act("open", "command", f"ftbquests open_book {quest}")
    session.wait_for("open", lambda s: (s["screen"].get("class") or "").endswith("ScreenWrapper"), timeout=20)
    time.sleep(1)


def close(session):
    if session.screen_class():
        session.act("close", "raw-key", "key.keyboard.escape", "click")
        time.sleep(0.6)
    if session.screen_class():
        session.act("close", "raw-key", "key.keyboard.escape", "click")
        time.sleep(0.6)


def scroll_to_end(session, name):
    """Scroll the card's text panel down; save a frame only if the view changed."""
    status = session.status()
    window = status.get("window", {})
    x, y = window.get("gui_width", 640) // 2, int(window.get("gui_height", 360) * 0.7)
    session.act("scroll", "mouse", "scroll", "--x", str(x), "--y", str(y), "--scroll", "-20")
    time.sleep(0.6)
    session.frame(name, 3)


def by_difficulty(session, scale, modes):
    """Queue each difficulty, rejoin so it takes effect, and capture the cards that depend on it."""
    for mode in modes:
        close(session)
        session.act(mode, "command", f"coppermine difficulty set {mode}")
        time.sleep(1)
        rejoin(session)
        for slug, quest, needs in CARDS:
            if slug in BY_DIFFICULTY:
                open_card(session, quest)
                session.frame(f"{slug}-s{scale}-{mode}", 5)
                close(session)


def run(session, world, modes=()):
    if world:
        session.create_world("434")
    session.act("setup", "command", "gamerule sendCommandFeedback false")
    scale = int(session.status().get("window", {}).get("gui_scale", 0))
    for slug, quest, needs in CARDS:
        close(session)
        for need in needs:
            session.act(slug, "command", f"ftbquests change_progress @s complete {need}")
        session.act(slug, "command", f"ftbquests change_progress @s reset {quest}")
        time.sleep(1)
        open_card(session, quest)
        session.frame(f"{slug}-s{scale}-open", 5)
        scroll_to_end(session, f"{slug}-s{scale}-open-end")
        close(session)
        session.act(slug, "command", f"ftbquests change_progress @s complete {quest}")
        time.sleep(1)
        open_card(session, quest)
        session.frame(f"{slug}-s{scale}-done", 5)
        scroll_to_end(session, f"{slug}-s{scale}-done-end")
    close(session)
    # Keyboard: what Tab, the arrows and Escape do on an open card.
    open_card(session, CARDS[1][1])
    for key in ("tab", "tab", "down", "right"):
        session.act("keys", "raw-key", f"key.keyboard.{key}", "click")
        time.sleep(0.5)
        session.frame(f"keys-s{scale}-after-{key}", 2)
    session.act("keys", "raw-key", "key.keyboard.escape", "click")
    time.sleep(0.6)
    session.frame(f"keys-s{scale}-after-escape", 2)
    close(session)
    by_difficulty(session, scale, modes)
    session.act("done", "release-all")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--world", action="store_true", help="make a Creative Superflat world from the title screen first")
    parser.add_argument("--difficulties", nargs="*", default=(), choices=("easy", "normal", "expert", "extreme"))
    args = parser.parse_args()
    run(ui.Session(args.game_dir, args.evidence), args.world, args.difficulties)
    print("scenario complete")
