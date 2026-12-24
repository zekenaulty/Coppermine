"""#389: a dedicated server's industrial mode, seen in a separate client's JEI and in actual crafting.

python scenarios/server_profile_jei.py --client runs/qa-client-NAME --server runs/qa-server-NAME --digest DIGEST
                                       --evidence EVIDENCE_DIR --phase PHASE [--heap 2G]
Needs a server from `coppermine_client.py prepare-server NAME --level-type minecraft:flat` and a client prepared with
--user and launched. The scenario starts the server from DIGEST if it isn't answering. Run the phases in order:
  normal  The server's first start, on Normal. The client joins and records the baseline.
  expert  The client leaves, the console queues Expert and the server restarts. The same client process, which has
          seen Normal, joins again.
  fresh   After the client process has been restarted: a fresh login on Expert.
  back    The client leaves, the console queues Normal and the server restarts. The client joins again; nothing of
          Expert may be left.
  easy    The client leaves, the console queues Easy and the server restarts. The client joins again.
  extreme The same, for Extreme.
  sheet   Builds crafting.webp and jei.webp from the frames (needs Pillow).
  unbind  Run while the client is stopped, before the first phase, on a client whose options.txt predates #519. Until
          then, Coppermine's "Sort hovered" key (#243) was R and took R over an inventory slot from JEI's Show Recipe.
          #519 unbound it by default. This unbinds it in the client's options.txt so R over a slot reaches JEI. The
          report records the binding.
Each game phase reads /coppermine difficulty as the player. Over each part only the harder modes ask for it presses U,
and over each product R, in the survival inventory, and frames the tooltip and JEI's first three categories. Then it
crafts each product through the server with every mode's inputs, and reads the result slot the server fills: only the
active mode's inputs may craft. Easy's Mechanical Pump is Normal's. Shapeless recipes of up to four items use the
inventory's 2x2 grid; Extreme's five-item ones and the Solar Heat Receiver use a crafting table. Setup goes through RCON
and is kept in server-commands.jsonl. The bridge can't read JEI's pages, so the frames are the record of what JEI
shows; the report says whether each key opened JEI at all (an item with nothing to show leaves the inventory open).
"""
import argparse
import json
import re
import sys
import time
from collections import Counter
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import coppermine_client  # noqa: E402
import ui  # noqa: E402
from two_players import Server, say  # noqa: E402

MODES = ("easy", "normal", "expert", "extreme")
SMALL = {  # shapeless: the inventory's 2x2 grid will do for up to four items
    "mill_gear_stage": ("coppermine:mill_gear_stage", {
        "easy": ["create:cogwheel", "create:large_cogwheel"],
        "normal": ["create:cogwheel", "create:large_cogwheel", "create:shaft"],
        "expert": ["create:cogwheel", "create:large_cogwheel", "create:shaft", "coppermine:mill_bushing"],
        "extreme": ["create:cogwheel", "create:large_cogwheel", "create:shaft", "coppermine:mill_bushing",
                    "coppermine:mill_bushing"]}),
    "mechanical_pump": ("create:mechanical_pump", {
        "easy": ["create:cogwheel", "create:fluid_pipe"],
        "normal": ["create:cogwheel", "create:fluid_pipe"],
        "expert": ["create:cogwheel", "create:fluid_pipe", "coppermine:ceramic_seal"],
        "extreme": ["create:cogwheel", "create:fluid_pipe", "coppermine:ceramic_seal", "coppermine:mill_bushing",
                    "coppermine:mill_bushing"]}),
}
RECEIVER = ("coppermine:solar_heat_receiver", {"easy": [" G ", "IK ", "OCO"], "normal": ["IGI", "SKS", "TST"],
                                               "expert": ["IGI", "BKR", "TST"], "extreme": ["IGI", "FKR", "TST"]})
KEY = {"I": "minecraft:iron_ingot", "G": "minecraft:glass", "S": "create:copper_sheet", "K": "minecraft:furnace",
       "T": "minecraft:smooth_stone", "B": "coppermine:pressure_frame", "R": "coppermine:thermal_regulator",
       "F": "coppermine:frame_bank", "C": "minecraft:copper_ingot", "O": "minecraft:stone"}
# U over each part only Expert or Extreme asks for, R over each product.
JEI = [("mill_bushing", "coppermine:mill_bushing", "u"), ("mill_gear_stage", "coppermine:mill_gear_stage", "r"),
       ("ceramic_seal", "coppermine:ceramic_seal", "u"), ("mechanical_pump", "create:mechanical_pump", "r"),
       ("pressure_frame", "coppermine:pressure_frame", "u"), ("frame_bank", "coppermine:frame_bank", "u"),
       ("thermal_regulator", "coppermine:thermal_regulator", "u"),
       ("solar_heat_receiver", "coppermine:solar_heat_receiver", "r")]
PAGES = 3
OVERWORLD = "execute in minecraft:overworld run "
STAND, TABLE = "0.5 -60 1.5 0 29.2", "0 -60 3"  # standing there, the player faces the table
W, H = 176, 166  # the survival inventory and the crafting table, in GUI pixels
ACTIVE = {"normal": "normal", "expert": "expert", "fresh": "expert", "back": "normal", "easy": "easy",
          "extreme": "extreme"}
GAME_PHASES = list(ACTIVE)
SORT_OPTION = "key_key.coppermine.sort_hovered:"


def sort_binding(game_dir):
    options = Path(game_dir) / "options.txt"
    lines = options.read_text(encoding="utf-8").splitlines() if options.is_file() else []
    return next((line[len(SORT_OPTION):] for line in lines if line.startswith(SORT_OPTION)), "default")


def unbind(game_dir):
    """Unbind Sort hovered in a stopped client's options.txt."""
    options = Path(game_dir) / "options.txt"
    lines = options.read_text(encoding="utf-8").splitlines() if options.is_file() else []
    lines = [line for line in lines if not line.startswith(SORT_OPTION)] + [SORT_OPTION + "key.keyboard.unknown"]
    options.write_text("\n".join(lines) + "\n", encoding="utf-8")


def point(session, menu_index):
    screen = session.screen()
    left, top = (screen["gui_width"] - W) // 2, (screen["gui_height"] - H) // 2
    slot = next(s for s in screen["slots"] if s["menu_index"] == menu_index)
    return left + slot["x"] + 8, top + slot["y"] + 8


def click(session, step, menu_index, button=0):
    x, y = point(session, menu_index)
    session.act(step, "mouse", "click", "--x", x, "--y", y, "--button", button)
    time.sleep(0.35)


def shift_click(session, step, menu_index):
    session.act(step, "raw-key", "key.keyboard.left.shift", "down")
    click(session, step, menu_index)
    session.act(step, "raw-key", "key.keyboard.left.shift", "up")
    time.sleep(0.5)


def slot_item(session, menu_index):
    item = next(s for s in session.screen()["slots"] if s["menu_index"] == menu_index)["item"]
    return None if item.get("empty") else f'{item["id"]} x{item.get("count", 1)}'


def screen_name(session):
    return (session.screen_class() or "").rsplit(".", 1)[-1]


def close(session):
    for _ in range(4):
        if not session.screen_class():
            return
        session.act("close", "raw-key", "key.keyboard.escape", "click")
        time.sleep(0.6)


def open_inventory(session, step):
    close(session)
    session.act(step, "key", "key.inventory", "click")
    time.sleep(1.2)
    name = screen_name(session)
    if name != "InventoryScreen":
        raise SystemExit(f"{step}: E opened {name or 'nothing'}, not the survival inventory")


def found(server, player, item):
    """How many of item the player holds, without taking them."""
    reply = server.run("count", f"clear {player} {item} 0")
    match = re.search(r"Found (\d+)", reply)
    return int(match.group(1)) if match else 0


def ready(server, player):
    """A survival player, no belt (so E opens the vanilla inventory), on a stone floor in quiet daylight."""
    for command in ("difficulty peaceful", "time set 6000", "gamerule doDaylightCycle false",
                    "gamerule doMobSpawning false", "weather clear", f"gamemode survival {player}",
                    f"curios replace belt 0 {player} with minecraft:air", f"clear {player}",
                    OVERWORLD + f"tp {player} {STAND}"):
        server.run("ready", command)
    time.sleep(2)
    server.run("ready", OVERWORLD + "fill -2 -61 -2 2 -61 5 minecraft:stone")
    server.run("ready", OVERWORLD + "fill -2 -60 -2 2 -57 5 minecraft:air")
    server.run("ready", OVERWORLD + f"tp {player} {STAND}")
    time.sleep(1)


def jei(session, server, player, phase, entry):
    out = entry["jei"] = {}
    server.run("jei", f"clear {player}")
    for index, (_, item, _) in enumerate(JEI):
        server.run("jei", f"item replace entity {player} " + (f"hotbar.{index}" if index < 9 else f"inventory.{index - 9}")
                   + f" with {item} 1")
    time.sleep(0.8)
    for index, (name, _, key) in enumerate(JEI):
        open_inventory(session, f"jei-{name}")
        x, y = point(session, 36 + index)  # the hotbar, in the survival inventory
        session.act(name, "mouse", "move", "--x", x, "--y", y)
        time.sleep(0.6)
        session.frame(f"{phase}-{name}-tooltip", 2)
        session.act(name, "raw-key", f"key.keyboard.{key}", "click")
        time.sleep(1.5)
        shown = screen_name(session)
        out[name] = {"key": key.upper(), "screen": shown, "opened": shown == "RecipesGui"}
        if shown == "RecipesGui":
            session.act(name, "mouse", "move", "--x", 4, "--y", 4)
            for page in range(PAGES):
                if page:  # Shift+Page Down moves to JEI's next category
                    session.act(name, "raw-key", "key.keyboard.left.shift", "down")
                    session.act(name, "raw-key", "key.keyboard.page.down", "click")
                    session.act(name, "raw-key", "key.keyboard.left.shift", "up")
                    time.sleep(0.8)
                session.frame(f"{phase}-{name}-{key}{page + 1}", 2)
        else:
            session.frame(f"{phase}-{name}-{key}-none", 2)
        close(session)


def craft_small(session, server, player, phase, name, mode, entry):
    product, recipes = SMALL[name]
    inputs = recipes[mode]
    server.run("craft", f"clear {player}")
    for index, item in enumerate(inputs):
        server.run("craft", f"item replace entity {player} inventory.{index} with {item} 1")
    time.sleep(0.8)
    small = len(inputs) <= 4
    if small:
        open_inventory(session, f"craft-{name}")
    else:
        open_table(session, server, player)
    for index in range(len(inputs)):
        click(session, name, (9 if small else 10) + index)  # the main inventory starts at 9, or 10 in a crafting table
        click(session, name, 1 + index)  # the grid starts at 1
    time.sleep(1.2)
    return finish(session, server, player, phase, name, mode, product, entry)


def open_table(session, server, player):
    server.run("craft", OVERWORLD + f"setblock {TABLE} minecraft:crafting_table")
    server.run("craft", OVERWORLD + f"tp {player} {STAND}")
    time.sleep(1.2)
    close(session)
    session.act("table", "key", "key.use", "click")
    time.sleep(1.5)
    if screen_name(session) != "CraftingScreen":
        raise SystemExit(f"using the table opened {screen_name(session) or 'nothing'}")


def craft_receiver(session, server, player, phase, mode, entry):
    product, patterns = RECEIVER
    rows = patterns[mode]
    counts = Counter(key for row in rows for key in row if key != " ")
    server.run("craft", f"clear {player}")
    where = {}
    for index, (key, count) in enumerate(sorted(counts.items())):
        server.run("craft", f"item replace entity {player} inventory.{index} with {KEY[key]} {count}")
        where[key] = 10 + index  # the main inventory starts at 10 in a crafting table
    open_table(session, server, player)
    for r, row in enumerate(rows):
        for c, key in enumerate(row):
            if key == " ":
                continue
            click(session, "table", where[key])  # pick up the stack
            click(session, "table", 1 + r * 3 + c, button=1)  # place one in the grid
            click(session, "table", where[key])  # put the rest back (an empty cursor changes nothing)
    time.sleep(1.2)
    return finish(session, server, player, phase, "solar_heat_receiver", mode, product, entry)


def finish(session, server, player, phase, name, mode, product, entry):
    result = slot_item(session, 0)
    session.frame(f"{phase}-craft-{name}-{mode}", 1)
    if result:
        shift_click(session, name, 0)
    close(session)
    time.sleep(0.8)
    held = found(server, player, product)
    recipes = (SMALL.get(name) or RECEIVER)[1]
    expected = recipes[mode] == recipes[entry["mode"]]
    entry["crafts"][f"{name}/{mode}"] = {"inputs": mode, "result_slot": result, "taken": held,
                                         "pass": (held == 1) if expected else (result is None and held == 0)}


def checks(session, server, player, phase, report):
    mode = ACTIVE[phase]
    entry = report[phase] = {"mode": mode, "crafts": {}}
    ready(server, player)
    entry["server_difficulty"] = server.run("difficulty", "coppermine difficulty").splitlines()[:2]
    entry["player_difficulty"] = [line for line in say(session, phase, "coppermine difficulty")
                                  if line.startswith(("Industry", "After restart"))]
    jei(session, server, player, phase, entry)
    for name in SMALL:
        for inputs in MODES:
            craft_small(session, server, player, phase, name, inputs, entry)
    for inputs in MODES:
        craft_receiver(session, server, player, phase, inputs, entry)
    server.run("tidy", f"clear {player}")
    entry["pass"] = any(line.startswith(f"Industry • {mode} ") for line in entry["player_difficulty"]) \
        and all(c["pass"] for c in entry["crafts"].values())


def running(server):
    try:
        server.run("check", "list")
        return True
    except (ConnectionError, OSError):
        server.rcon.close()
        return False


def run(args):
    evidence = Path(args.evidence)
    evidence.mkdir(parents=True, exist_ok=True)
    player = coppermine_client.client_user(args.client)
    if not player:
        raise SystemExit(f"{args.client} has no player name; prepare it with --user")
    server = Server(args.server, evidence, args.digest, args.heap)
    session = ui.Session(args.client, evidence / "client", player)
    out = evidence / "report.json"
    report = json.loads(out.read_text(encoding="utf-8")) if out.is_file() else {}
    joined = {"sort_hovered": sort_binding(args.client)}
    if args.phase in ("expert", "back", "easy", "extreme"):
        session.disconnect()
        joined["queued"] = server.run(args.phase, f"coppermine difficulty set {ACTIVE[args.phase]}")
        joined["hang"] = server.stop(args.phase)
        time.sleep(10)  # let the old server's Gradle run finish and release the world
        server.launch()
    elif not running(server):
        server.launch()
    mark = session.chat_mark()
    session.join_server(server.address)
    time.sleep(5)
    joined["welcome"] = [line for line in session.chat_since(mark) if line.startswith("Industry")]
    checks(session, server, player, args.phase, report)
    report[args.phase]["join"] = joined
    out.write_text(json.dumps(report, indent=1, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps(report[args.phase], indent=1, ensure_ascii=False))


def sheet(evidence):
    """crafting.webp: each phase's six crafts. jei.webp: each phase's first JEI page for each key press."""
    from PIL import Image, ImageDraw
    frames = Path(evidence) / "client"
    phases = [p for p in GAME_PHASES if (frames / f"{p}-craft-mill_gear_stage-normal.png").is_file()]

    def tile(name, box, size):
        path = frames / f"{name}.png"
        if not path.is_file():
            return Image.new("RGB", size, (40, 40, 40))
        return Image.open(path).convert("RGB").crop(box).resize(size)

    crafts = [(n, m) for n in (*SMALL, "solar_heat_receiver") for m in MODES]
    size = (264, 249)
    out = Image.new("RGB", (size[0] * len(crafts), (size[1] + 20) * len(phases)), (20, 20, 20))
    draw = ImageDraw.Draw(out)
    for row, phase in enumerate(phases):
        for col, (name, mode) in enumerate(crafts):
            y = row * (size[1] + 20)
            draw.text((col * size[0] + 4, y + 4), f"{phase}: {name} with {mode} inputs", fill=(255, 255, 0))
            out.paste(tile(f"{phase}-craft-{name}-{mode}", (464, 194, 816, 526), size), (col * size[0], y + 20))
    out.save(Path(evidence) / "crafting.webp", quality=82)
    size = (320, 360)
    out = Image.new("RGB", (size[0] * len(JEI), (size[1] + 20) * len(phases)), (20, 20, 20))
    draw = ImageDraw.Draw(out)
    for row, phase in enumerate(phases):
        for col, (name, _, key) in enumerate(JEI):
            y = row * (size[1] + 20)
            first = f"{phase}-{name}-{key}1"
            if not (frames / f"{first}.png").is_file():
                first = f"{phase}-{name}-{key}-none"
            draw.text((col * size[0] + 4, y + 4), f"{phase}: {key.upper()} on {name}", fill=(255, 255, 0))
            out.paste(tile(first, (320, 0, 960, 720), size), (col * size[0], y + 20))
    out.save(Path(evidence) / "jei.webp", quality=82)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--client")
    parser.add_argument("--server")
    parser.add_argument("--digest")
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--phase", required=True, choices=GAME_PHASES + ["sheet", "unbind"])
    parser.add_argument("--heap", default=coppermine_client.SERVER_HEAP, help="the server's heap cap for restarts")
    args = parser.parse_args()
    if args.phase == "sheet":
        sheet(args.evidence)
        return
    if args.phase == "unbind":
        if not args.client:
            parser.error("unbind needs --client")
        unbind(args.client)
        print("Sort hovered:", sort_binding(args.client))
        return
    if not (args.client and args.server and args.digest):
        parser.error("game phases need --client, --server and --digest")
    run(args)


if __name__ == "__main__":
    main()
