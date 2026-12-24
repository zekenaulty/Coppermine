"""Skin Lab-style face-work sheets for entity skins (#504; method from MazeQuestTileLab's SkinTools).

An entity texture is an unfolded atlas of small faces that touch each other. Painted in place, a face can bleed into
its neighbour and the smallest faces (a nose, a badge) get very few pixels. A face sheet lays every painted face of
the model out on its own cell of a grid, scaled up to fill the cell, with dark gutters between cells; the model paints
the sheet, and pack() puts each face back into its exact UV rectangle at the master's scale. Faces a layer leaves
fully transparent are not on the sheet. The source's alpha still decides what the game shows.
"""
import math

from PIL import Image

from .canvas_guides import box_faces

SIZE = 1024
GUTTER = 0.12  # share of each cell left as dark gutter around its face
BACKGROUND = (24, 27, 34)  # TileLab's work-sheet background: dark, never part of a face


LONE = 2  # a sheet of this few faces shows each face whole


def faces(boxes, source):
    """[(label, (x0, y0, x1, y1) texels)] for every face of BOXES with a painted pixel in SOURCE, in box order,
    each rectangle once. On a sheet of several faces each is cropped to the pixels the layer paints on it, so a strap
    fills its cell instead of sitting in empty robe the model would paint as robe. A sheet of LONE faces or fewer
    shows them whole: a badge's few pixels cropped to their own cell came back as a gem on black (#504), while the
    whole robe face shows where the badge sits."""
    alpha = source.convert("RGBA").getchannel("A")
    found, seen = [], set()
    for part, u, v, w, h, d in boxes:
        for side, x0, y0, x1, y1 in box_faces(u, v, w, h, d):
            rect = (x0, y0, x1, y1)
            if x1 <= x0 or y1 <= y0 or rect in seen or x1 > source.width or y1 > source.height:
                continue
            seen.add(rect)
            painted = alpha.crop(rect).getbbox()
            if painted:
                found.append((f"{part} {side}", rect, (x0 + painted[0], y0 + painted[1], x0 + painted[2], y0 + painted[3])))
    whole = len(found) <= LONE
    return [(label, rect if whole else cropped) for label, rect, cropped in found]


def layout(face_list, size=SIZE):
    """(columns, rows, cell, [slot (x, y, w, h)]) for each face: a square-ish grid, each face scaled to fill its cell
    less the gutter, keeping its proportions."""
    count = max(1, len(face_list))
    columns = math.ceil(math.sqrt(count))
    rows = math.ceil(count / columns)
    cell = size // max(columns, rows)
    inner = cell * (1 - GUTTER)
    slots = []
    for index, (_, (x0, y0, x1, y1)) in enumerate(face_list):
        scale = inner / max(x1 - x0, y1 - y0)
        w, h = max(1, round((x1 - x0) * scale)), max(1, round((y1 - y0) * scale))
        col, row = index % columns, index // columns
        slots.append((col * cell + (cell - w) // 2, row * cell + (cell - h) // 2, w, h))
    return columns, rows, cell, slots


def sheet(face_list, source, size=SIZE):
    """The source work sheet: each face's original pixels enlarged into its slot, on the dark background. A
    transparent pixel inside a face shows as background: empty in this layer."""
    rgba = source.convert("RGBA")
    image = Image.new("RGBA", (size, size), BACKGROUND + (255,))
    for (_, rect), (x, y, w, h) in zip(face_list, layout(face_list, size)[3]):
        face = rgba.crop(rect).resize((w, h), Image.NEAREST)
        image.alpha_composite(face, (x, y))
    return image.convert("RGB")


def describe(face_list, size=SIZE):
    """The cell listing for the prompt: which face of which part each slot holds and where."""
    columns, rows, cell, slots = layout(face_list, size)
    cells = " ".join(f"Cell {n + 1}: {label}, rectangle {x},{y},{w},{h}."
                     for n, ((label, _), (x, y, w, h)) in enumerate(zip(face_list, slots)))
    return columns, rows, cell, len(face_list), cells


def pack(painted, face_list, source, width=SIZE, fill=(255, 0, 255)):
    """Each face from the painted sheet, back in its UV rectangle on an atlas WIDTH wide (the master's scale), on
    FILL where no face lies. The painted sheet is read at SIZE x SIZE."""
    painted = painted.convert("RGB")
    if painted.size != (SIZE, SIZE):
        painted = painted.resize((SIZE, SIZE), Image.LANCZOS)
    scale = width / source.width
    atlas = Image.new("RGB", (width, round(source.height * scale)), fill)
    for (_, (x0, y0, x1, y1)), (x, y, w, h) in zip(face_list, layout(face_list)[3]):
        target = (round(x0 * scale), round(y0 * scale), round(x1 * scale), round(y1 * scale))
        face = painted.crop((x, y, x + w, y + h)).resize((target[2] - target[0], target[3] - target[1]), Image.LANCZOS)
        atlas.paste(face, target[:2])
    return atlas
