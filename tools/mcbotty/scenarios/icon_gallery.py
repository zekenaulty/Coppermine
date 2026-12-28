"""#504: the menus' small icons Copper & Canvas retints (Dec 26).

python scenarios/icon_gallery.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR
Use a fresh disposable profile with no saved servers. From the title screen (its language and accessibility buttons), shoots the world list with the cursor on a world's
icon (the join arrow), then the server list with an unreachable server added for the shot (its signal icon, the
join and move arrows) and removed again. In the most recent world it shoots the statistics screen's general and
item tabs (the header icons and sort arrows), the social interactions screen and the spectator menu (its heads,
close and scroll icons), then sets survival back.
"""
import argparse
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import ui  # noqa: E402
from origin_waypoint import join_latest  # noqa: E402
from screen_gallery import close, command, gui  # noqa: E402


def hover(session, x, y):
    """Put the cursor at (x, y) GUI pixels without clicking, where the client allows it."""
    try:
        session.act("hover", "mouse", "move", "--x", x, "--y", y)
    except SystemExit:
        pass
    time.sleep(0.6)


def ends(session, suffix, timeout=30):
    session.wait_for(suffix, lambda s: (s["screen"].get("class") or "").endswith(suffix), timeout=timeout)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    args = parser.parse_args()
    game = Path(args.game_dir)
    if not (game / ".mcbotty-disposable").is_file() or any(game.glob("servers.dat*")):
        raise SystemExit("Use a fresh disposable profile without a saved server list")
    session = ui.Session(args.game_dir, args.evidence)
    ends(session, "TitleScreen", timeout=600)
    time.sleep(2.0)
    session.frame("title", 0)
    width, height = gui(session)
    session.click("worlds", "Singleplayer")
    ends(session, "SelectWorldScreen")
    time.sleep(1.0)
    hover(session, width // 2 - 117, 68)
    session.frame("world-hover", 0)
    close(session)
    ends(session, "TitleScreen")
    session.click("servers", "Multiplayer")
    time.sleep(1.5)
    if session.screen_class().endswith("SafetyScreen"):
        session.click("servers", "Proceed")
        time.sleep(1.0)
    session.click("add", "Add Server")
    time.sleep(1.0)
    session.act("address", "mouse", "click", "--x", width // 2, "--y", 116)
    session.act("address", "text", "127.0.0.1:25599")
    session.click("add", "Done")
    time.sleep(1.0)
    hover(session, width // 2 + 100, 52)
    time.sleep(1.5)
    session.frame("servers-pinging", 0)
    time.sleep(6.0)
    hover(session, width // 2 - 134, 52)
    session.frame("servers", 0)
    session.act("select", "mouse", "click", "--x", width // 2 + 60, "--y", 52)
    time.sleep(0.5)
    session.click("delete", "Delete")
    time.sleep(0.8)
    session.click("delete", "Delete")
    time.sleep(0.8)
    close(session)
    ends(session, "TitleScreen")
    join_latest(session)
    time.sleep(3)
    close(session)
    session.act("pause", "raw-key", "key.keyboard.escape", "click")
    time.sleep(1.2)
    session.click("stats", "Statistics")
    time.sleep(2.5)
    session.frame("statistics", 0)
    session.click("items", "Items")
    time.sleep(1.0)
    session.frame("statistics-items", 0)
    close(session)
    session.act("social", "key", "key.socialInteractions", "click")
    time.sleep(1.5)
    session.frame("social", 0)
    close(session)
    command(session, "gamemode spectator")
    time.sleep(1.0)
    session.act("spectate", "key", "key.hotbar.1", "click")
    time.sleep(1.0)
    session.frame("spectator", 0)
    session.act("spectate", "raw-key", "key.keyboard.escape", "click")
    time.sleep(0.6)
    close(session)
    command(session, "gamemode survival")
    session.act("done", "release-all")
    print("scenario complete")


if __name__ == "__main__":
    main()
