"""#400: the wrench's aim preview against what each click really does, on all nine regions of three faces.

python scenarios/wrench_preview.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR
Start it in a Creative world with commands. A furnace, an upright oak log and oak stairs are each clicked in all nine
regions of a side face (from the north), the top face (from the south edge of a glass post) and the bottom face (from
the floor, the block raised above it), with an Omni-Tool in explicit Wrench mode. The furnace and the log are then
clicked on the side again with Ctrl held in Smart mode, which should show the same previews and make the same turns.

Each click is aimed at the middle of its region with an exact yaw and pitch from the eye. Before the click a frame shows
the preview; after it, the same view with the HUD hidden (which hides the preview too) shows the block. The state after is
read with `execute if block ... run say`. Frames: <block>-<face>-<region>-preview and -after, and ctrl-<block>-side-...
The JSON report gives, per click, the hit point, the region it falls in, the preview's colour (from its pixels: green
turns, amber leaves it as it is, red refuses), the state before and after, and whether colour and outcome agree.
"""
import argparse
import json
import math
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import ui  # noqa: E402

EYE = 1.62
REGIONS = [(row, col) for row in range(3) for col in range(3)]
NAMES = {(0, 0): "top-left", (0, 1): "top", (0, 2): "top-right", (1, 0): "left", (1, 1): "centre", (1, 2): "right",
         (2, 0): "bottom-left", (2, 1): "bottom", (2, 2): "bottom-right"}
BLOCKS = {
    "furnace": ("minecraft:furnace[facing=north]",
                [f"minecraft:furnace[facing={d}]" for d in ("north", "south", "east", "west")]),
    "log": ("minecraft:oak_log[axis=y]", [f"minecraft:oak_log[axis={a}]" for a in ("x", "y", "z")]),
    "stairs": ("minecraft:oak_stairs[facing=north,half=bottom]",
               [f"minecraft:oak_stairs[facing={d},half={h}]" for d in ("north", "south", "east", "west") for h in ("bottom", "top")]),
}
# Each face: the block's position, where the player stands, the face's outward normal, and its "up" and "right" as the
# player sees them (WrenchTurn.Basis): up the screen on a side, away on a top face, toward the player on a bottom face.
FACES = {
    "side": {"pos": (0, -60, 12), "stand": (0.5, -60.0, 10.2), "normal": (0, 0, -1), "up": (0, 1, 0), "right": (-1, 0, 0)},
    "top": {"pos": (4, -60, 12), "stand": (4.5, -58.0, 10.95), "normal": (0, 1, 0), "up": (0, 0, 1), "right": (-1, 0, 0)},
    "bottom": {"pos": (8, -57, 12), "stand": (8.5, -60.0, 10.5), "normal": (0, -1, 0), "up": (0, 0, -1), "right": (-1, 0, 0)},
}
COLOURS = {"green": (0x6F, 0xE0, 0x8A), "amber": (0xE8, 0xB3, 0x4A), "red": (0xE0, 0x54, 0x4A)}


def aim_point(face, row, col):
    """The middle of a region, as WrenchTurn.Basis.aim gives it."""
    f = FACES[face]
    across, upward = (col - 1) / 3, (1 - row) / 3
    centre = [c + 0.5 for c in f["pos"]]
    return tuple(centre[i] + f["normal"][i] * 0.5 + f["right"][i] * across + f["up"][i] * upward for i in range(3))


def surface(block, face, point):
    """Move an aim point onto the block's real surface. A bottom stair facing north is full height on its north half
    and half height on its south half, so the top face's far row is on the lower step, and the middle row's centre,
    on the step's edge, moves just inside the upper half."""
    if block != "stairs" or face != "top":
        return point
    x, y, z = FACES[face]["pos"]
    px, py, pz = point
    if abs(pz - (z + 0.5)) < 1e-9:
        return px, py, z + 0.42
    # From the tall side the back half hides all but the last sliver of the lower step (beyond about z + 0.79 here).
    return (px, y + 0.5, z + 0.94) if pz > z + 0.5 else point


def region_of(face, hit):
    """The region a hit point falls in, as WrenchTurn.region reads it: a boundary belongs to the middle."""
    f = FACES[face]
    offset = [hit[i] - (f["pos"][i] + 0.5) for i in range(3)]
    across = sum(offset[i] * f["right"][i] for i in range(3))
    upward = sum(offset[i] * f["up"][i] for i in range(3))
    col = 0 if across < -1 / 6 else 2 if across > 1 / 6 else 1
    row = 0 if upward > 1 / 6 else 2 if upward < -1 / 6 else 1
    return NAMES[(row, col)]


def look(stand, target):
    eye = (stand[0], stand[1] + EYE, stand[2])
    dx, dy, dz = (target[i] - eye[i] for i in range(3))
    return math.degrees(math.atan2(-dx, dz)), -math.degrees(math.atan2(dy, math.hypot(dx, dz)))


def preview_colour(path):
    """The preview tint that covers most of the middle of the frame, from its own three colours."""
    from PIL import Image
    image = Image.open(path).convert("RGB")
    w, h = image.size
    middle = image.crop((w // 4, h // 6, 3 * w // 4, 5 * h // 6)).resize((w // 4, h // 3))
    counts = {name: 0 for name in COLOURS}
    for pixel in middle.getdata():
        for name, colour in COLOURS.items():
            if sum((pixel[i] - colour[i]) ** 2 for i in range(3)) < 30 ** 2:
                counts[name] += 1
    best = max(counts, key=counts.get)
    return (best if counts[best] >= 20 else "none"), counts


def read_state(session, pos, candidates, tag):
    """Which candidate state the block is in, by `say` lines in the client log."""
    log = Path(session.game_dir) / "logs" / "latest.log"
    start = log.stat().st_size
    x, y, z = pos
    for index, state in enumerate(candidates):
        session.act("read", "command", f"execute if block {x} {y} {z} {state} run say WRENCH-{tag} {index}")
    session.act("read", "command", f"say WRENCH-{tag} end")
    for _ in range(40):
        time.sleep(0.15)
        with log.open("rb") as stream:
            stream.seek(start)
            text = stream.read().decode("utf-8", errors="replace")
        if f"WRENCH-{tag} end" in text:
            break
    session.act("read", "raw-key", "key.keyboard.f3", "down")  # F3+D clears chat, so the lines never cover a frame
    session.act("read", "raw-key", "key.keyboard.d", "click")
    session.act("read", "raw-key", "key.keyboard.f3", "up")
    found = [candidates[int(part.split()[0])] for part in text.split(f"WRENCH-{tag} ")[1:] if part.split()[0].isdigit()]
    return found[0] if found else "none of the candidates"


def tool(session, mode):
    session.act("tool", "command", f'item replace entity @s hotbar.0 with coppermine:omni_tool[coppermine:omni_mode="{mode}"]')
    session.act("tool", "key", "key.hotbar.1", "click")
    time.sleep(0.4)


def click(session, report, block, face, row, col, prefix=""):
    placed, candidates = BLOCKS[block]
    f = FACES[face]
    x, y, z = f["pos"]
    session.act("reset", "command", f"setblock {x} {y} {z} {placed}")
    time.sleep(0.3)
    target = surface(block, face, aim_point(face, row, col))
    yaw, pitch = look(f["stand"], target)
    session.act("aim", "command", f"tp @s {f['stand'][0]} {f['stand'][1]} {f['stand'][2]} {yaw:.4f} {pitch:.4f}")
    time.sleep(0.6)
    crosshair = session.state().get("crosshair", {})
    hit = crosshair.get("location") or {}
    hit = (hit.get("x", 0), hit.get("y", 0), hit.get("z", 0))
    name = f"{prefix}{block}-{face}-{NAMES[(row, col)]}"
    preview = session.frame(f"{name}-preview", 2)
    session.act("click", "key", "key.use", "click")
    time.sleep(0.5)
    # The same view with the HUD hidden: F1 hides the preview too (it skips drawing under hideGui), and the hand.
    session.act("after", "raw-key", "key.keyboard.f1", "click")
    session.frame(f"{name}-after", 2)
    session.act("after", "raw-key", "key.keyboard.f1", "click")
    after = read_state(session, (x, y, z), candidates, f"{len(report)}")
    colour, counts = preview_colour(preview) if preview else ("no frame", {})
    turned = after != placed
    report.append({
        "block": block, "face": face, "aimed": NAMES[(row, col)], "hit_block": crosshair.get("id"),
        "hit_face": crosshair.get("face"), "hit": hit,
        "hit_region": region_of(face, hit) if crosshair.get("id") == placed.split("[")[0] else f"missed: {crosshair.get('id')}",
        "preview": colour, "preview_pixels": counts, "before": placed, "after": after, "turned": turned,
        # A click only agrees when a preview was seen: a missing preview must not pass as "unchanged".
        "agrees": colour in COLOURS and (colour == "green") == turned and after != "none of the candidates",
        "ctrl": bool(prefix),
    })
    print(json.dumps(report[-1]))


def run(session):
    for command in ("gamemode creative", "gamerule sendCommandFeedback false", "time set 6000", "clear @s",
                    "fill -2 -60 9 10 -54 15 minecraft:air", "fill -2 -61 9 10 -61 15 minecraft:smooth_stone",
                    "fill 4 -60 10 4 -59 10 minecraft:glass", "weather clear"):
        session.act("setup", "command", command)
        time.sleep(0.3)
    report = []
    tool(session, "wrench")
    for block in BLOCKS:
        for face in FACES:
            for row, col in REGIONS:
                click(session, report, block, face, row, col)
    tool(session, "smart")
    session.act("ctrl", "raw-key", "key.keyboard.left.control", "down")
    for block in ("furnace", "log"):
        for row, col in REGIONS:
            click(session, report, block, "side", row, col, prefix="ctrl-")
    session.act("ctrl", "raw-key", "key.keyboard.left.control", "up")
    session.act("done", "command", "clear @s")
    session.act("done", "release-all")
    wrench = {(r["block"], r["aimed"]): (r["preview"], r["after"]) for r in report if r["face"] == "side" and not r["ctrl"]}
    summary = {
        "clicks": len(report),
        "on_target": sum(1 for r in report if r["hit_region"] == r["aimed"]),
        "colour_agrees_with_outcome": sum(1 for r in report if r["agrees"]),
        "ctrl_matches_wrench": all((r["preview"], r["after"]) == wrench[(r["block"], r["aimed"])] for r in report if r["ctrl"]),
        "kept_a_known_state": all(r["after"] != "none of the candidates" for r in report),
    }
    return {"summary": summary, "clicks": report}


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    args = parser.parse_args()
    result = run(ui.Session(args.game_dir, args.evidence))
    (Path(args.evidence) / "report.json").write_text(json.dumps(result, indent=1), encoding="utf-8")
    print(json.dumps(result["summary"], indent=1))
    print("scenario complete")
