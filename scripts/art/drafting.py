"""Fit the shared drafting sheet and the tiled FTB paper without changing their UV contracts."""
from io import BytesIO
import json
import re

from PIL import Image

from .texture_sheets import digest, png

# FTB merges theme files in resource-stack order. Only override the blue
# task heading, which otherwise has poor contrast over the dark paper.
QUEST_THEME = "assets/ftbquests/ftb_quests_theme.txt"
TASK_LABEL = b"[*]\ntasks_text_color: #78CFFF\n"
PAPER = "assets/ftblibrary/textures/gui/background_squares.png"
# Source edge, visible blocks, locked source hash. The large model uses only UV 0..12.
BOARDS = {
    "assets/create/textures/entity/blueprint_" + k + ".png": v
    for k, v in {
        "small": (16, 1, "21bbdc574e825fe118e7f554589dbccf506246fb632ee09ee714ed8f2e977083"),
        "medium": (32, 2, "f34670ff6e35fbb533660345bbefa20236ff7cb9d3e057b31c7adbee95276cc7"),
        "large": (64, 3, "8fd1e4154bbef02ab20c04a57e59671e4ef650512a6e2ff148c626aa4e9a8db2"),
    }.items()
}
SOURCES = {k: spec[2] for k, spec in BOARDS.items()}
SOURCES[PAPER] = "7fe6209f6634824e23d5745b104c77c85e22c2042e61cefb48237b30189e5421"
BOARD_METHOD = "fitted blueprint"
PAPER_METHOD = "native quest paper"


def _unique(pairs):
    if len(dict(pairs)) != len(pairs):
        raise ValueError("Duplicate drafting input")
    return dict(pairs)


def load(folder):
    if folder is None:
        return {}
    recipe = (folder / "selection.json").read_bytes()
    selection = json.loads(recipe, object_pairs_hook=_unique)
    if not isinstance(selection, dict) or selection.keys() != {"sheet", "vellum"}:
        raise ValueError("Expected the blueprint and quest paper together")
    work = {}
    for name, detail in selection.items():
        raw = (folder / (name + ".png")).read_bytes()
        if (not isinstance(detail, dict) or digest(raw) != detail.get("sha256")
                or not isinstance(detail.get("prompt"), str) or not detail["prompt"].strip()):
            raise ValueError(f"Changed or undocumented drafting master {name}")
        with Image.open(BytesIO(raw), formats=["PNG"]) as im:
            if (im.width != im.height or im.width < 256 or im.is_animated
                    or im.convert("RGBA").getchannel("A").getextrema() != (255, 255)):
                raise ValueError(f"Expected opaque square drafting master {name}")
            master = im.convert("RGB")
        info = dict(sheet=digest(raw), selection=digest(recipe), master=master.width)
        for key in ([PAPER] if name == "vellum" else BOARDS):
            work[key] = master, info
    return work


def _paper(master, source):
    import numpy as np

    # The game tiles a 256px sprite at 64 logical pixels behind quest nodes.
    # Keep the original ruling and limit its value range under white text.
    ground = np.asarray(master.resize((256, 256), Image.Resampling.LANCZOS), dtype=float)
    rules = np.asarray(source.convert("L"), dtype=float)
    rgb = np.clip(ground + (rules - rules.mean())[..., None] * .85, 0, 255)
    if rgb.max() > 110:
        raise ValueError("Quest paper too bright for overlay text")
    return png(Image.fromarray(rgb.round().astype(np.uint8)).convert("RGBA"))


def _board(master, source, blocks, tier):
    import numpy as np

    side = source.width * tier // 16
    visible = blocks * tier
    art = master.resize((visible, visible), Image.Resampling.LANCZOS)
    # Keep Create's block-center registration marks and edge cues visible
    # under the item layer. The top-left region also supplies the station flag.
    guide = source.crop((0, 0, blocks*16, blocks*16)).convert("L")
    levels = np.asarray(guide.resize(art.size, Image.Resampling.NEAREST), dtype=float)
    paper = np.asarray(art, dtype=float)
    # Keep the crosses stronger than the alternating paper squares.
    ink = (np.clip((levels-150) / 550, -.02, .04)
           + np.clip((levels-172) / 180, 0, .28))[..., None]
    paper += np.where(ink > 0, (255-paper)*ink, paper*ink)
    output = Image.new("RGBA", (side, side))
    output.paste(Image.fromarray(paper.round().astype(np.uint8)), (0, 0))
    return png(output)


def render(work, key, row, data, meta, tiers):
    master, info = work
    edge = 256 if key == PAPER else BOARDS[key][0]
    if (row["SHA-256"] != SOURCES[key] or digest(data) != SOURCES[key]
            or meta is not None or row["Animated"] != "False"
            or (int(row["Width"]), int(row["Height"])) != (edge, edge)):
        raise ValueError(f"Changed drafting source or mask {key}")
    with Image.open(BytesIO(data), formats=["PNG"]) as im:
        source = im.convert("RGBA")
    if key == PAPER:
        payload = _paper(master, source)
        return dict.fromkeys(tiers, payload), dict(info, native=[256, 256], method=PAPER_METHOD)
    blocks = BOARDS[key][1]
    pixels = master.width // blocks
    sizes = {t: t if t <= pixels else 64 for t in tiers}
    sprites = {n: _board(master, source, blocks, n) for n in set(sizes.values())}
    return {t: sprites[s] for t, s in sizes.items()}, dict(info, pixels=pixels, method=BOARD_METHOD)


def verify(entries):
    """All three faces derive from one sheet. Reject mixed selections or missing surfaces."""
    found = {k: v for k, v in entries.items() if v["method"] in (PAPER_METHOD, BOARD_METHOD)}
    if not found:
        return
    if (found.keys() != SOURCES.keys() or len({v["selection"] for v in found.values()}) != 1
            or len({(found[k]["sheet"], found[k]["master"]) for k in BOARDS}) != 1):
        raise ValueError("Incomplete or inconsistent drafting set")
    for key, rec in found.items():
        if (rec["method"] != (PAPER_METHOD if key == PAPER else BOARD_METHOD)
                or rec["source"] != SOURCES[key] or "metadata" in rec
                or type(rec["master"]) is not int or rec["master"] < 256
                or not all(re.fullmatch("[a-f0-9]{64}", rec[f]) for f in ("sheet", "selection"))
                or (key in BOARDS and rec["pixels"] != rec["master"] // BOARDS[key][1])
                or (key == PAPER and rec["native"] != [256, 256])):
            raise ValueError(f"Invalid drafting receipt {key}")
