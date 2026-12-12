"""Tin, bronze, rose gold, steel, Omni-Tool and Toolmaking Module art. Rebuild with python scripts/art/tooling.py.

The Omni-Tool's head is drawn in greys and tinted in game with its core material's colour, so one drawing serves every
core. The handle keeps its own wood colours.
"""
import math
from project_table import Pixels

GREY = dict(o="3a3a3a", d="6e6e6e", m="a4a4a4", l="d6d6d6", w="ffffff")
WOOD = dict(o="3b2714", d="5e3f22", m="7e5732", l="a27a4a")


def grid(p, x, y, rows, pal):
    for r, line in enumerate(rows):
        for c, ch in enumerate(line):
            if ch != ".":
                p.dot(x + c, y + r, pal[ch])


# ---- The Omni-Tool: handle from bottom left to the head at the top right ----
# The head is an arc round the butt of the handle, like a pickaxe's: its upper half a pick spike tapering to a point, its
# lower half an axe blade flaring to a broad edge, with a spade tip standing out where the handle meets it. Drawn in
# greys and tinted in game with the core material's colour.
BUTT = (1.5, 14.5)
R0, R1 = 9.4, 12.6


def head_shape(x, y):
    dx, dy = x + .5 - BUTT[0], BUTT[1] - (y + .5)
    r, a = math.hypot(dx, dy), math.degrees(math.atan2(dy, dx))
    if 41 <= a <= 49 and R1 <= r <= R1 + 2.6 * (1 - abs(a - 45) / 4.5):
        return "spade", r, a
    if 40 <= a <= 50:
        lo, hi, part = R0, R1, "socket"
    elif 50 < a <= 88:
        t = (a - 50) / 38
        lo, hi, part = R0 + 1.1 * t, R1 - 1.3 * t, "pick"
    elif 2 <= a < 40:
        t = (40 - a) / 38
        lo, hi, part = R0 - 1.6 * t, R1 + 1.5 * t, "blade"
    else:
        return None
    return (part, r, a) if lo <= r <= hi else None


def omni():
    head = Pixels(16, 16)
    inside = {(x, y): head_shape(x, y) for y in range(16) for x in range(16)}
    for (x, y), hit in inside.items():
        if not hit:
            continue
        part, r, a = hit
        edge = any(not inside.get((x + i, y + j)) for i, j in ((1, 0), (-1, 0), (0, 1), (0, -1)))
        if part == "blade" and a < 12:
            shade = "w" if not edge or r > R1 else "l"  # the honed edge
        elif edge:
            shade = "l" if r > (R0 + R1) / 2 + .4 else "o"  # lit along the outer curve, dark inside
        else:
            mid = (R0 + R1) / 2
            shade = "l" if r > mid + .5 else "m" if r > mid - .6 else "d"
        head.dot(x, y, GREY[shade])
    head.save("item/omni_tool_head.png")
    # Handle: a wooden shaft with a leather grip, under the head's socket.
    h = Pixels(16, 16)
    for x in range(1, 10):
        y = 15 - x
        h.dot(x, y, WOOD["l"] if x % 3 else WOOD["m"])
        h.dot(x, y + 1, WOOD["d"]) if y + 1 < 16 else None
        h.dot(x - 1, y, WOOD["o"]) if x > 1 else None
    for x in range(1, 4):
        h.dot(x, 15 - x, "6b4a2e" if x % 2 else "4a3322")
    h.save("item/omni_tool_handle.png")
    # Cracks across the head for a worn-out tool: two jagged lines through the pick and the blade.
    c = Pixels(16, 16)
    for (x, y), hit in inside.items():
        if hit and (abs(hit[2] - 62 - (x % 2)) < 3 or abs(hit[2] - 24 + (y % 2)) < 2.4):
            c.dot(x, y, "2a1d1a")
    c.save("item/omni_tool_cracks.png")


# ---- Metals ----
TIN = dict(o="4b5257", d="7f8a90", m="a9b4b8", l="cfd8da", w="f2f6f6")
BRONZE = dict(o="5a3518", d="8c5627", m="b77a3a", l="d9a25c", w="f3cf8e")
ROSE_GOLD = dict(o="6b3a33", d="a8615a", m="d08a7c", l="eab0a0", w="fbe0d6")
STEEL = dict(o="2c3238", d="525c66", m="76828e", l="a3afba", w="dfe6ec")
INGOT = (
    "................",
    "................",
    "................",
    "................",
    ".....oooooooo...",
    "....owwlllllmo..",
    "...owllllllmdo..",
    "..owllllllmddo..",
    "..olmmmmmmddo...",
    "..odddddddo.....",
    "..oooooooo......",
)
NUGGET = (
    "......ooo.......",
    ".....owlmo......",
    "....owllmdo.....",
    "....olmmddo.....",
    ".....oddoo......",
    "......oo........",
)
SHEET = (
    "................",
    "...oooooooooo...",
    "..owwlllllllmo..",
    "..owlllllllmmo..",
    "..olllllllmmdo..",
    "..olllllllmmdo..",
    "..ollllllmmddo..",
    "..olmmmmmmmddo..",
    "..odddddddddoo..",
    "...oooooooooo...",
)


def metals():
    for name, pal in (("tin", TIN), ("bronze", BRONZE), ("rose_gold", ROSE_GOLD), ("steel", STEEL)):
        i = Pixels(16, 16); grid(i, 0, 1, INGOT, pal); i.save(f"item/{name}_ingot.png")
        n = Pixels(16, 16); grid(n, 1, 5, NUGGET, pal); n.save(f"item/{name}_nugget.png")
        # Storage block: one bevelled plate of stacked bars, like the vanilla metal blocks, so a wall reads as metal
        # and not as a grid of tiles.
        b = Pixels(16, 16, pal["m"])
        for y in range(1, 15):
            for x in range(1, 15):
                if (x * 5 + y * 3) % 13 == 0:
                    b.dot(x, y, pal["l"])
        for y in (5, 10):
            b.box(1, y, 14, y, pal["d"])
            b.box(1, y + 1, 14, y + 1, pal["l"])
        b.box(0, 0, 15, 0, pal["w"]); b.box(0, 0, 0, 15, pal["l"])
        b.box(0, 15, 15, 15, pal["o"]); b.box(15, 1, 15, 15, pal["d"])
        b.save(f"block/{name}_block.png")
    s = Pixels(16, 16); grid(s, 0, 3, SHEET, BRONZE); s.save("item/bronze_sheet.png")


def module():
    """A bench plate with a small anvil horn and a grindstone wheel, on an andesite base."""
    p = Pixels(16, 16)
    grid(p, 1, 2, (
        "......oooo....",
        ".....ollllo...",
        "....olmmmmdo..",
        "....olmmmmdo..",
        ".....oddddo...",
    ), dict(o="2f2f2f", l="c9c9c9", m="9a9a9a", d="6a6a6a"))
    grid(p, 0, 7, (
        "oooooooooooooooo",
        "ollllllllllllllo",
        "obbbbbbbbbbbbbbo",
        "oaaaaaaaaaaaaaao",
        "oaaaaaaaaaaaaaao",
        "oaaacaaaaaacaaao",
        "oaaaaaaaaaaaaaao",
        "oooooooooooooooo",
    ), dict(o="3a3a36", l="d9a25c", b="b77a3a", a="8e8f87", c="b4b5ac"))
    p.save("item/toolmaking_module.png")


if __name__ == "__main__":
    omni()
    metals()
    module()
