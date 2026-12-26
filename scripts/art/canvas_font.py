"""The Copper & Canvas font: the game's three bitmap font sheets drawn again, deterministically, from open-licence
system fonts (no paint request).

How the game draws text. `assets/minecraft/font/include/default.json` lists three bitmap sheets (nonlatin_european,
accented, ascii). Each is a grid of cells, with one character per cell, given row by row in the provider's `chars`.
A provider's `height` is the cell's height in GUI pixels and `ascent` is how far its baseline sits below the cell's
top. The game measures each glyph's advance from its sheet: the rightmost column with any ink, scaled to GUI
pixels and rounded, plus one pixel of spacing. Glyphs are kept in 256-pixel font pages, so one cell must fit in 256
pixels.

What this module makes. Every cell is CELL GUI pixels square, at SCALE sheet pixels per GUI pixel. The baseline sits
ASCENT pixels down, leaving three GUI pixels above the capitals for accents and two below the baseline for
descenders. The capitals are CAP pixels tall, near the game's seven. Each glyph is drawn white (the game tints it)
from the first face in FACES that has it and cropped to its ink. A wide glyph is then resized by a sheet pixel or
two to a whole number of GUI pixels, so the game's rounding leaves the same gap after every letter.
A descender deeper than the room below the baseline, or an accent taller than the room above the capitals, is
squeezed into that room instead of being cut off.

A character no face has is left out of our sheets ("\\u0000"). The game's own three providers follow ours in the
written `include/default.json`, so it falls through to the game's glyph.

PureBDcraft (studied locally, structure only) replaces just `ascii.png` at four times the size and keeps the game's
JSON, so its accented and non-Latin letters stay at the game's size. Here all three sheets come from one face, so
"é" and "Ж" match "e".
"""

import os
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

# Open-licence faces (Zilla Slab under the SIL Open Font License 1.1, Noto Serif 1.02 under the Apache License 2.0;
# their texts and a notice go into the pack's licenses/, from art-and-assets/copper-canvas/licences), first match
# wins: Zilla Slab's slab serifs read as stamped plate
# lettering; Noto Serif covers the accented, Greek and Cyrillic letters Zilla Slab lacks. Bold, because the game
# draws text with nearest sampling: at GUI scale 2 it keeps every other sheet pixel, and the regular weights' thin
# strokes broke up (compared Dec 26). Rendering them into
# bitmaps is the fonts' ordinary use; the font files themselves are never copied into the pack.
FACES = ("ZillaSlab-Bold.ttf", "NotoSerif-Bold.ttf")
# Characters drawn from a later face first. Zilla Slab's default figures are old-style (3, 4, 5, 7 and 9 hang below
# the baseline), which reads oddly in item counts; its lining figures need OpenType features, which Pillow only has
# with libraqm, so the digits come from Noto Serif, whose figures line.
PREFER = {char: "NotoSerif-Bold.ttf" for char in "0123456789"}
# Zilla Slab Bold set at the game's capital height runs 11% wider than the game's own font over 3,000 English UI
# strings, and buttons and container labels have fixed widths: glyphs are condensed to 90% (Dec 26 measurement).
CONDENSE = 0.9
# Condensing evened the average, not each letter: t, l, k and the round capitals stayed a pixel wider than the game's,
# m, w, M and W two to four, so a word full of them ("Output") overflowed a tab sized for the game's font. Each glyph
# is now fitted to the game's own width (game_widths, Dec 26): a wider one is narrowed, so no string is wider than the
# game's, and a narrower one (a, c, e, the digits) widened by up to STRETCH, so the wide letters aren't the only ones
# to give way. Capping alone made text 14% narrower than before and squeezed M and W against roomy vowels.
STRETCH = 1.35
CELL = 12  # GUI pixels, square
ASCENT = 10  # GUI pixels from the cell's top to the baseline
CAP = 7.0  # capital height in GUI pixels; the game's own capitals are 7
SCALE = 4  # sheet pixels per GUI pixel
FAINT = 26  # the game's text shader discards alpha under 0.1; such fringes would still widen a glyph's advance
SHEETS = ("nonlatin_european", "accented", "ascii")
NAMESPACE = "copper_canvas"

FONT_DIRS = tuple(Path(p) for p in (
    os.path.join(os.environ.get("WINDIR", r"C:\Windows"), "Fonts"),
    os.path.join(os.environ.get("LOCALAPPDATA", ""), "Microsoft", "Windows", "Fonts"),
    "/usr/share/fonts", "/usr/local/share/fonts", os.path.expanduser("~/.fonts"),
    "/Library/Fonts", os.path.expanduser("~/Library/Fonts"),
) if p)


def find_face(name, dirs=FONT_DIRS):
    for folder in dirs:
        if folder.is_dir():
            hits = sorted(folder.rglob(name))
            if hits:
                return hits[0]
    raise FileNotFoundError(f"font {name} is not installed (looked in {', '.join(map(str, dirs))})")


class Face:
    """One font file at the size whose capitals are CAP GUI pixels tall at SCALE."""

    def __init__(self, path, cap=CAP, scale=SCALE):
        self.path = Path(path)
        probe = ImageFont.truetype(str(path), 1000)
        cap_per_em = -probe.getbbox("H", anchor="ls")[1] / 1000
        self.font = ImageFont.truetype(str(path), round(cap * scale / cap_per_em))
        self.cap = -self.font.getbbox("H", anchor="ls")[1]
        missing = "\U0010FFFD"
        self._notdef = (self.font.getmask(missing).size, bytes(self.font.getmask(missing)))

    def has(self, char):
        mask = self.font.getmask(char)
        return (mask.size, bytes(mask)) != self._notdef


def _squeeze_rows(image, top, bottom, room):
    """Rows top..bottom of IMAGE resized to ROOM rows, the rest kept; returns the image and the change in height."""
    part = image.crop((0, top, image.width, bottom)).resize((image.width, room), Image.LANCZOS)
    out = Image.new("L", (image.width, image.height - (bottom - top) + room))
    out.paste(image.crop((0, 0, image.width, top)), (0, 0))
    out.paste(part, (0, top))
    out.paste(image.crop((0, bottom, image.width, image.height)), (0, top + room))
    return out, room - (bottom - top)


def glyph(char, faces, scale=SCALE, cell=CELL, ascent=ASCENT, condense=CONDENSE, widest=None):
    """CHAR's cell (an L image, cell*scale square) from the first face that has it, or None when none does. With
    WIDEST, the game's own ink width in GUI pixels, the ink is fitted to it: narrowed when wider, so the advance is
    never more than the game's, and widened when narrower by up to STRETCH, so text keeps the game's measure."""
    preferred = [f for f in faces if f.path.name == PREFER.get(char)]
    face = next((f for f in preferred + list(faces) if f.has(char)), None)
    if face is None:
        return None
    side, base = cell * scale, ascent * scale
    margin = side
    canvas = Image.new("L", (side * 3, side * 3))
    ImageDraw.Draw(canvas).text((margin, margin + base), char, font=face.font, fill=255, anchor="ls")
    box = canvas.getbbox()
    if box is None:
        return Image.new("L", (side, side))
    baseline = margin + base
    below = side - base  # room under the baseline
    if box[3] > baseline + below:  # a long descender: squeeze what lies under the baseline
        canvas, _ = _squeeze_rows(canvas, baseline, box[3], below)
        box = canvas.getbbox()
    cap_line = baseline - face.cap
    if box[1] < margin:  # an accent above the cell: squeeze what lies above the capitals into the room left
        canvas, change = _squeeze_rows(canvas, box[1], cap_line, cap_line - margin)
        canvas = canvas.crop((0, -change, canvas.width, canvas.height))  # keep the baseline where it was
        box = canvas.getbbox()
    ink = canvas.crop((box[0], margin, box[2], margin + side)).point(lambda v: 0 if v < FAINT else v)
    box = ink.getbbox()
    if box is None:
        return Image.new("L", (side, side))
    ink = ink.crop((box[0], 0, box[2], side))
    if condense != 1 and ink.width > scale:
        ink = ink.resize((max(scale, round(ink.width * condense)), side), Image.LANCZOS)
    if ink.width > side - scale:  # wider than a cell: narrow it to fit, with a pixel to spare
        ink = ink.resize((side - scale, side), Image.LANCZOS)
    if widest and ink.width > widest * scale:  # wider than the game's own glyph: narrow it to the game's width
        ink = ink.resize((max(scale, widest * scale), side), Image.LANCZOS)
    elif widest and widest >= 3 and ink.width < widest * scale:  # narrower: widen it towards the game's width
        grown = min(widest * scale, scale * int(ink.width * STRETCH / scale))
        if grown > ink.width:
            ink = ink.resize((grown, side), Image.LANCZOS)
    out = Image.new("L", (side, side))
    out.paste(even_width(ink, scale), (0, 0))
    return out.point(lambda v: 0 if v < FAINT else v)  # the resizes leave faint fringes of their own


def even_width(ink, scale=SCALE):
    """INK at a width the game's rounding leaves exactly one GUI pixel after. The game rounds the ink's width to
    GUI pixels, so ink one or two sheet pixels past a whole GUI pixel would get a gap of 0.75 to 1.5 GUI pixels. A
    glyph at least three GUI pixels wide is resized by up to two sheet pixels to the nearest whole width (ties go
    narrower); a narrower one (i, l, punctuation) keeps its shape and its rounding."""
    whole = scale * int(ink.width / scale + 0.5 - 1e-9)
    if ink.width >= 3 * scale and whole != ink.width and abs(whole - ink.width) <= 2 and whole > 0:
        return ink.resize((whole, ink.height), Image.LANCZOS)
    return ink


def game_widths(game_providers, read):
    """The game's ink width of each character its bitmap sheets draw, in GUI pixels, as BitmapProvider measures it:
    the rightmost column with any ink, scaled from the sheet's cell to the provider's height and rounded. READ(file)
    opens a provider's sheet ("minecraft:font/ascii.png"). The advance is this plus one."""
    widths = {}
    for provider in game_providers:
        if provider.get("type") != "bitmap":
            continue
        sheet = read(provider["file"]).convert("RGBA")
        rows = provider["chars"]
        columns = max(len(row) for row in rows)
        cw, ch = sheet.width // columns, sheet.height // len(rows)
        factor = provider.get("height", 8) / ch
        alpha = sheet.getchannel("A")
        for r, row in enumerate(rows):
            for c, char in enumerate(row):
                if char in "\0 " or char in widths:
                    continue
                box = alpha.crop((c * cw, r * ch, (c + 1) * cw, (r + 1) * ch)).getbbox()
                widths[char] = int(0.5 + (box[2] if box else 0) * factor)
    return widths


def font_sheets(game_providers, faces=None, scale=SCALE, widths=None):
    """Our providers (to stand before GAME_PROVIDERS, the game's include/default.json providers) and their sheets,
    {sheet name: RGBA image}. A provider keeps the game's grid of characters; a character no face has is written as
    "\\u0000", so the game's own provider after ours draws it. WIDTHS (game_widths) caps each glyph at the game's
    own width, so no label is wider than the layouts made for the game's font expect."""
    faces = faces or [Face(find_face(name), scale=scale) for name in FACES]
    providers, sheets = [], {}
    for name in SHEETS:
        game = next(p for p in game_providers if p.get("type") == "bitmap" and p["file"].endswith(f"font/{name}.png"))
        rows = game["chars"]
        columns = max(len(row) for row in rows)
        side = CELL * scale
        sheet = Image.new("L", (columns * side, len(rows) * side))
        kept = []
        for r, row in enumerate(rows):
            line = []
            for c, char in enumerate(row):
                cell = None if char in "\0 " else glyph(char, faces, scale, widest=(widths or {}).get(char))
                if cell is None:
                    line.append("\0")
                    continue
                sheet.paste(cell, (c * side, r * side))
                line.append(char)
            kept.append("".join(line).ljust(columns, "\0"))
        white = Image.new("RGBA", sheet.size, (255, 255, 255, 0))
        white.putalpha(sheet)
        sheets[name] = white
        providers.append({"type": "bitmap", "file": f"{NAMESPACE}:font/{name}.png", "height": CELL, "ascent": ASCENT,
                          "chars": kept})
    return providers, sheets


def advance(cell, scale=SCALE):
    """The advance the game gives a glyph cell, in GUI pixels (BitmapProvider: the ink's right edge, scaled and
    rounded, plus one)."""
    box = cell.getchannel("A").getbbox() if cell.mode == "RGBA" else cell.getbbox()
    width = 0 if box is None else box[2]
    return int(0.5 + width / scale) + 1
