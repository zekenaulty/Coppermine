"""#396. Earn the grain, find the hidden card by name, click the barrel invitation and walk out.

Start a fresh disposable client at title with isolated input, English defaults, both bridge patches,
1280x720 and GUI scale 2. Run with --game-dir runs/qa-client-NAME --evidence DIR. Repeat with
--profile easy, expert or extreme (one new world and evidence folder per run). Inspect the query,
result title, card directions and clicked link in the frames. With --revisit, save and reopen the
world, look up the card again, deposit the remaining cobblestone and check the second reading.
Color checks are layout guards, not OCR.
"""
import argparse
import json
import sys
import time
from pathlib import Path

from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from belt_reach import command, use  # noqa: E402
from field_manual import say  # noqa: E402
from foldstone_fitting import COBBLE, COPPER, GRAIN, IRON, MESH, STONE, STREAM, select, stock  # noqa: E402
from origin_waypoint import join_latest, quit_to_title  # noqa: E402
from project_find_memory import close  # noqa: E402
from quest_live import SoloSession  # noqa: E402


def require(ok, reason):
    if not ok:
        raise SystemExit(reason)


def chord(s, key):
    try:
        s.act("search", "raw-key", "key.keyboard.left.control", "down")
        s.act("search", "raw-key", "key.keyboard." + key, "click")
    finally:
        s.act("search", "raw-key", "key.keyboard.left.control", "up")


def copy_query(s):
    # FTB's search box is not a vanilla focused widget. Copy from unsent chat into the
    # isolated client's virtual clipboard and paste into both searches, without a quest ID.
    s.act("type", "key", "key.chat", "click")
    s.wait_for("chat", lambda v: v["screen"].get("class", "").endswith("ChatScreen"), timeout=15)
    s.act("type", "text", "Foldstone")
    chord(s, "a")
    chord(s, "c")
    s.act("type", "raw-key", "key.keyboard.escape", "click")


def search(s, earned, prefix=""):
    s.act("book", "key", "key.ftbquests.quests", "click")
    s.act("book", "settle", 6)
    chord(s, "f")
    s.act("search", "settle", 5)
    require(s.screen().get("title") == "Select Quest Object", "Ctrl+F did not open quest search")
    chord(s, "v")
    s.act("search", "mouse", "move", "--x", 4, "--y", 4)
    with Image.open(s.frame(prefix + ("03-result" if earned else "01-hidden"), 5)) as image:
        rgb = image.convert("RGB")
        # A typed query, then either a uniform empty list or a green completed row.
        query = rgb.crop((456, 232, 562, 256)).getcolors(3000)
        require(sum(n for n, color in query if min(color) > 195) > 200, "missing query")
        colors = rgb.crop((470, 278, 806, 300)).getcolors(10000)
        green = sum(n for n, (r, g, b) in colors if g > 230 and r < 100 and b < 100)
        require(green > 150 if earned else len(colors) == 1, "unexpected result, inspect search frame")
    if earned:
        s.press("open-result", 270, 143)
        s.act("card", "mouse", "move", "--x", 4, "--y", 4)
        s.frame(prefix + "04-card", 5)
        require(s.screen_class().endswith("ScreenWrapper") and s.screen()["title"] != "Select Quest Object",
                "result did not open")
    close(s)
    require(not s.screen_class(), "book still open")


def setup_barrel(s):
    # Two empty hands. Swap the unspent cobble into a spare hotbar slot without clearing it.
    command(s, "setblock 8 -60 5 coppermine:copper_barrel[facing=north]",
            "item replace block 8 -60 5 container.0 with minecraft:gravel 23", "tp @s 8.5 -60 2.5 0 20")
    select(s, 8)
    s.act("hands", "key", "key.swapOffhand", "click")
    select(s, 9)


def visit(s, expected, prefix=""):
    require(stock(s) == expected, "unexpected stock before the visit")
    s.frame(prefix + "05-seam", 6)
    mark = s.chat_mark()
    try:
        s.act("hands", "key", "key.sneak", "down")
        time.sleep(.25)
        use(s)
    finally:
        s.act("hands", "key", "key.sneak", "up")
    s.act("chat", "key", "key.chat", "click")
    with Image.open(s.frame(prefix + "06-invitation", 1)) as image:
        # The underlined gold link is on the penultimate line at the specified chat width.
        red, green, blue = image.convert("RGB").getpixel((410, 622))
        require(red > 230 and 145 < green < 185 and blue < 20, "check the link position and chat scale")
    require(any("[Step inside]" in t for t in s.chat_since(mark)), "no new invitation")
    require(s.screen_class().endswith("ChatScreen"), "chat closed before click")
    s.act("step-inside", "mouse", "click", "--x", 206, "--y", 306)
    s.wait_for("land", lambda v: v["in_world"] and not v["screen"]["present"]
               and (s.state().get("world") or {}).get("dimension") == "coppermine:fold_gallery", timeout=45)
    s.frame(prefix + "07-inside", 24)
    try:
        s.act("return", "key", "key.back", "down")
        until = time.monotonic() + 15
        while time.monotonic() < until:
            if (s.state().get("world") or {}).get("dimension") == "minecraft:overworld":
                break
            time.sleep(.25)
        else:
            raise SystemExit("walk to the near light did not return")
    finally:
        s.act("return", "key", "key.back", "up")
    s.wait_for("returned", lambda v: v["in_world"] and not v["screen"]["present"], timeout=45)
    s.frame(prefix + "08-return", 8)
    require(stock(s) == expected, "carried counts changed")
    barrel = say(s, "stock", "data get block 8 -60 5 Items")
    rows = [t for t in barrel if "block data:" in t]
    require(len(rows) == 1, f"missing barrel readback {rows}")
    stacks = rows[0].split("block data:", 1)[1].split("}, {")
    require(len(stacks) == (2 if prefix else 1), f"unexpected barrel contents {rows}")
    require(any('count: 23,' in t and '"minecraft:gravel"' in t for t in stacks), f"check gravel {rows}")
    if prefix:
        require(any('count: 8,' in t and '"minecraft:cobblestone"' in t for t in stacks),
                f"missing deposit after second visit {rows}")
    return {"carried": expected, "barrel": rows}


def revisit(s, held):
    quit_to_title(s)
    join_latest(s)
    s.act("rejoin", "settle", 35)
    require(stock(s) == held, "stock changed at rejoin")
    copy_query(s)
    search(s, True, "again-")
    command(s, "tp @s 8.5 -60 2.5 0 20")
    s.act("aim", "settle", 5)
    use(s)
    s.wait_for("deposit", lambda _: s.screen_class().endswith("TieredStorageScreen"), timeout=15)
    screen = s.screen()
    slots = [v for v in screen["slots"] if v["item"].get("id") == COBBLE]
    require(len(slots) == 1 and slots[0]["menu_index"] >= 45, "expected one player stack of cobblestone")
    # The copper tier shows five rows in a standard chest panel.
    x = (screen["gui_width"] - 176) // 2 + slots[0]["x"] + 8
    y = (screen["gui_height"] - (114 + 5 * 18)) // 2 + slots[0]["y"] + 8
    try:
        s.act("deposit", "raw-key", "key.keyboard.left.shift", "down")
        s.act("deposit", "mouse", "click", "--x", x, "--y", y)
    finally:
        s.act("deposit", "raw-key", "key.keyboard.left.shift", "up")
    s.frame("deposit", 6)
    close(s)
    expected = held.copy()
    del expected[COBBLE]
    return visit(s, expected, "again-")


def check_sift(held, lines):
    # A mining pocket can add items even on the first rinse. Preserve that exact roll on both visits.
    copper = 8 if any("Pocket +4 Copper Nugget" in line for line in lines) else 4
    require(held[MESH] == 1 and held[GRAIN] == 1 and held[COBBLE] == 8
            and held[STONE] >= 1 and held[IRON] >= 1 and held[COPPER] == copper,
            f"first rinse accounting {held}")
    require(any("search for Foldstone" in t for t in lines), "missing search lead")
    require(sum("Ada sent you four copper" in t for t in lines) == 1, "missing or repeated payment")


def run(s, profile, repeat):
    require(s.status().get("input_isolation", {}).get("enabled"), "use isolated bridge input")
    s.create_world("396")
    s.act("start", "settle", 30)
    if profile != "normal":
        say(s, "queue", f"coppermine difficulty set {profile}")
        quit_to_title(s)
        join_latest(s)
        s.act("profile", "settle", 35)
    active = say(s, "profile", "coppermine difficulty")
    require(any(t.startswith(f"Industry • {profile} ") for t in active), f"wrong profile {active}")
    command(s, "difficulty peaceful", "gamerule doMobSpawning false", "gamerule doDaylightCycle false",
            "time set 6000", "weather clear", "gamemode survival", "clear @s", "curios clear @s",
            "fill 0 -61 0 5 -61 0 air", "setblock 0 -61 0 water", STREAM,
            f"item replace entity @s hotbar.0 with {MESH}", f"item replace entity @s weapon.offhand with {COBBLE} 12")
    select(s, 1)
    s.act("stream", "settle", 30)
    copy_query(s)
    search(s, False)
    mark = s.chat_mark()
    use(s)
    s.frame("02-sift", 12)
    held, lines = stock(s), s.chat_since(mark)
    check_sift(held, lines)
    search(s, True)
    setup_barrel(s)
    result = {"profile": profile, "sift": held, "chat": lines, **visit(s, held)}
    if repeat:
        result["revisit"] = revisit(s, held)
    (s.bridge.evidence / "report.json").write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    quit_to_title(s)


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("--game-dir", type=Path, required=True)
    cli.add_argument("--evidence", type=Path, required=True)
    cli.add_argument("--profile", choices=["normal", "easy", "expert", "extreme"], default="normal")
    cli.add_argument("--revisit", action="store_true", help="save, rejoin, deposit and visit a second time")
    args = cli.parse_args()
    require((args.game_dir / ".mcbotty-disposable").is_file(), "use a disposable McBotty client")
    run(SoloSession(args.game_dir, args.evidence), args.profile, args.revisit)
