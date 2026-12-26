"""Write the station kit's own GUI sprites (coppermine:station/*), drawn with StationUi's former flat fills.

python scripts/station_sprites.py [--check]
StationUi draws its rim, panels, slots, progress bars and buttons from these sprites so a resource pack can restyle
them (#504). The mod's copies replay the fills the kit used to make, so the screens look exactly as they did before.
--check writes nothing and exits 1 if a committed sprite or its .mcmeta differs from what this script would write.
"""
import argparse
import io
import json
import sys
from pathlib import Path

from PIL import Image

OUT = Path(__file__).resolve().parents[1] / "coppermine/src/main/resources/assets/coppermine/textures/gui/sprites/station"
EDGE, COPPER, WARNING, PAPER_LIGHT = 0xff1b302e, 0xffd98950, 0xffffce79, 0xffeee6cf


class Canvas:
    def __init__(self, w, h):
        self.image = Image.new("RGBA", (w, h), (0, 0, 0, 0))

    def fill(self, x0, y0, x1, y1, argb):
        """GuiGraphics.fill onto an empty or opaque canvas: the colour replaces what is there."""
        colour = (argb >> 16 & 255, argb >> 8 & 255, argb & 255, argb >> 24 & 255)
        for y in range(max(0, y0), min(self.image.height, y1)):
            for x in range(max(0, x0), min(self.image.width, x1)):
                self.image.putpixel((x, y), colour)


def frame(w=64, h=64):
    c = Canvas(w, h)
    c.fill(0, 0, w, h, EDGE)
    c.fill(1, 1, w - 1, h - 1, 0xff904624)
    c.fill(1, 1, w - 2, 2, 0xffffc279)
    c.fill(1, 2, 2, h - 2, COPPER)
    c.fill(2, 2, w - 2, h - 2, 0xff49382c)
    for x, y in ((1, 1), (w - 4, 1), (1, h - 4), (w - 4, h - 4)):
        c.fill(x, y, x + 3, y + 3, 0xff633720)
        c.fill(x, y, x + 2, y + 2, WARNING)
        c.fill(x, y, x + 1, y + 1, PAPER_LIGHT)
    return c.image


def panel(w=64, h=32):
    c = Canvas(w, h)
    c.fill(0, 0, w, h, 0xe022403e)
    c.fill(0, 0, w, 1, 0xff607c6d)
    return c.image


def slot(enabled):
    c, x, y = Canvas(18, 18), 1, 1
    c.fill(x - 1, y - 1, x + 17, y + 17, 0xff614638 if enabled else 0xff666a5c)
    c.fill(x, y, x + 16, y + 16, 0xffaf9c7e if enabled else 0xff797d6b)
    c.fill(x, y + 16, x + 17, y + 17, PAPER_LIGHT if enabled else 0xff969985)
    c.fill(x + 16, y, x + 17, y + 16, PAPER_LIGHT if enabled else 0xff969985)
    return c.image


def ghost_slot():
    c, x, y = Canvas(18, 18), 1, 1
    c.fill(x - 1, y - 1, x + 17, y + 17, 0xff253a33)
    for dy in (-1, 16):
        c.fill(x - 1, y + dy, x + 4, y + dy + 1, WARNING)
        c.fill(x + 12, y + dy, x + 17, y + dy + 1, WARNING)
    for dx in (-1, 16):
        c.fill(x + dx, y - 1, x + dx + 1, y + 4, WARNING)
        c.fill(x + dx, y + 12, x + dx + 1, y + 17, WARNING)
    return c.image


def solid(argb):
    c = Canvas(1, 1)
    c.fill(0, 0, 1, 1, argb)
    return c.image


def button(selected=False, active=True, primary=False, focus=False, w=20, h=18):
    c = Canvas(w, h)
    focus = focus and active
    fill = 0xff166357 if selected else 0xffb6ae98 if not active else 0xff3f6c5b if primary else 0xff304e4d
    c.fill(0, 0, w, h, WARNING if focus else EDGE)
    c.fill(1, 1, w - 1, h - 1, fill)
    if active:
        c.fill(1, 1, w - 1, 2, PAPER_LIGHT if focus else 0xffb98657)
    if selected:
        c.fill(1, 2, 3, h - 2, WARNING)
        c.fill(3, h - 2, w - 2, h - 1, WARNING)
    return c.image


def cover(w=64, h=32):
    """The filter menu's opaque card, lined top and bottom."""
    c = Canvas(w, h)
    c.fill(0, 0, w, h, 0xff22403e)
    c.fill(0, 0, w, 1, 0xff607c6d)
    c.fill(0, h - 1, w, h, 0xff607c6d)
    return c.image


def danger(focus, w=20, h=18):
    c = Canvas(w, h)
    c.fill(0, 0, w, h, WARNING if focus else EDGE)
    c.fill(1, 1, w - 1, h - 1, 0xff6b2f2a)
    c.fill(1, 1, w - 1, 2, PAPER_LIGHT if focus else 0xffc0736a)
    return c.image


def board(w=64, h=49):
    """The village board: a 3-pixel dark frame, a heading band to y 28, and planks with a light joint every 18 rows
    from y 21 (hidden under the band) on: from the band's foot the centre repeats every 18 rows, a joint at row 11."""
    dark, wood, light = 0xff3b2817, 0xff7a5434, 0xff946a43
    c = Canvas(w, h)
    c.fill(0, 0, w, h, dark)
    c.fill(3, 3, w - 3, h - 3, wood)
    for plank in range(3 + 18, h - 3, 18):
        c.fill(3, plank, w - 3, plank + 1, light)
    c.fill(3, 3, w - 3, 28, dark)
    return c.image


def tile(fill):
    """The Channels and block-face grids' dark tile, edged in the grid's line colour."""
    c = Canvas(16, 16)
    c.fill(0, 0, 16, 16, 0xff52776c)
    c.fill(1, 1, 15, 15, fill)
    return c.image


def scroll_track(inner):
    """PageScrollbar's recessed brass-edged track."""
    c = Canvas(6, 16)
    c.fill(0, 0, 6, 16, 0xff614638)
    c.fill(1, 1, 5, 15, inner)
    return c.image


def scroll_thumb(face, top, bottom):
    c = Canvas(4, 16)
    c.fill(0, 0, 4, 16, face)
    c.fill(0, 0, 4, 1, top)
    c.fill(0, 15, 4, 16, bottom)
    return c.image


def scroll_grip(colour):
    c = Canvas(2, 4)
    c.fill(0, 0, 2, 1, colour)
    c.fill(0, 3, 2, 4, colour)
    return c.image


def nine_slice(w, h, border):
    return {"gui": {"scaling": {"type": "nine_slice", "width": w, "height": h, "border": border}}}


BUTTON_BORDER = {"left": 3, "top": 2, "right": 2, "bottom": 2}
THUMB_BORDER = {"left": 0, "top": 1, "right": 0, "bottom": 1}
PAPER = 0xffd9d1bb
SPRITES = {
    "frame": (frame(), nine_slice(64, 64, 4)),
    "panel": (panel(), nine_slice(64, 32, {"left": 0, "top": 1, "right": 0, "bottom": 0})),
    "slot": (slot(True), None),
    "slot_disabled": (slot(False), None),
    "ghost_slot": (ghost_slot(), None),
    "progress_background": (solid(0xff22372f), None),
    "progress_fill": (solid(0xffffffff), None),
    "button": (button(), nine_slice(20, 18, BUTTON_BORDER)),
    "button_highlighted": (button(focus=True), nine_slice(20, 18, BUTTON_BORDER)),
    "button_disabled": (button(active=False), nine_slice(20, 18, BUTTON_BORDER)),
    "button_primary": (button(primary=True), nine_slice(20, 18, BUTTON_BORDER)),
    "button_primary_highlighted": (button(primary=True, focus=True), nine_slice(20, 18, BUTTON_BORDER)),
    "button_selected": (button(selected=True), nine_slice(20, 18, BUTTON_BORDER)),
    "button_selected_highlighted": (button(selected=True, focus=True), nine_slice(20, 18, BUTTON_BORDER)),
    "button_selected_disabled": (button(selected=True, active=False), nine_slice(20, 18, BUTTON_BORDER)),
    # Step 4 (#504): the pieces the screens used to fill by hand.
    "button_danger": (danger(False), nine_slice(20, 18, BUTTON_BORDER)),
    "button_danger_highlighted": (danger(True), nine_slice(20, 18, BUTTON_BORDER)),
    "tile": (tile(0xff142d2b), nine_slice(16, 16, 1)),
    "tile_on": (tile(0xff226559), nine_slice(16, 16, 1)),
    "board": (board(), nine_slice(64, 49, {"left": 3, "top": 28, "right": 3, "bottom": 3})),
    "cover": (cover(), nine_slice(64, 32, {"left": 0, "top": 1, "right": 0, "bottom": 1})),
    "paper": (solid(PAPER), None),
    "wash": (solid(0x90e1d6b9), None),
    "well": (solid(0xffa69a81), None),
    "rule": (solid(0xffb5ac95), None),
    "scroll_track": (scroll_track(0xff4a3a2f), nine_slice(6, 16, 1)),
    "scroll_track_highlighted": (scroll_track(0xff3f3128), nine_slice(6, 16, 1)),
    "scroll_thumb": (scroll_thumb(0xffcfae72, 0xfffff1cc, 0xff8d6c3f), nine_slice(4, 16, THUMB_BORDER)),
    "scroll_thumb_highlighted": (scroll_thumb(0xffe8c98a, 0xfffff1cc, 0xff8d6c3f), nine_slice(4, 16, THUMB_BORDER)),
    "scroll_thumb_pressed": (scroll_thumb(0xffffe2a6, 0xfffff1cc, 0xff8d6c3f), nine_slice(4, 16, THUMB_BORDER)),
    "scroll_thumb_disabled": (scroll_thumb(0xff8a8d7c, 0xffb4b6a6, 0xff6d6f61), nine_slice(4, 16, THUMB_BORDER)),
    "scroll_grip": (scroll_grip(0xff8d6c3f), None),
    "scroll_grip_disabled": (scroll_grip(0xff6d6f61), None),
}


def encoded(name):
    image, meta = SPRITES[name]
    png = io.BytesIO()
    image.save(png, "PNG", optimize=True)
    return png.getvalue(), None if meta is None else (json.dumps(meta, indent=2) + "\n").encode()


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    stale = []
    for name in SPRITES:
        png, meta = encoded(name)
        png_path, meta_path = OUT / f"{name}.png", OUT / f"{name}.png.mcmeta"
        if args.check:
            same_png = png_path.is_file() and Image.open(png_path).convert("RGBA").tobytes() == SPRITES[name][0].tobytes()
            same_meta = (meta is None and not meta_path.exists()) or (
                meta is not None and meta_path.is_file() and json.loads(meta_path.read_text()) == SPRITES[name][1])
            if not (same_png and same_meta):
                stale.append(name)
            continue
        OUT.mkdir(parents=True, exist_ok=True)
        png_path.write_bytes(png)
        if meta is None:
            meta_path.unlink(missing_ok=True)
        else:
            meta_path.write_bytes(meta)
    if args.check:
        print("station sprites:", "stale: " + ", ".join(stale) if stale else "up to date")
        return 1 if stale else 0
    print(f"wrote {len(SPRITES)} station sprites to {OUT}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
