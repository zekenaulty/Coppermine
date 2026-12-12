"""Tin, bronze and modular tool art. Rebuild with python scripts/art/tooling.py.

Tool heads and bindings are drawn in greys and tinted in game by their part's material colour, so one drawing serves
every metal. Handles keep their own wood colours.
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


# ---- Tools: handle from bottom left to the head at the top right (x + y = 15) ----
def handle(p, top=10, grip=False):
    for x in range(2, top + 1):
        y = 15 - x
        p.dot(x, y, WOOD["l"] if x % 3 else WOOD["m"])
        p.dot(x - 1, y, WOOD["o"]) if x > 2 else None
        if y + 1 < 16:
            p.dot(x, y + 1, WOOD["d"])
    if grip:  # a leather-dark grip at the butt for the loose part
        for x in range(2, 5):
            p.dot(x, 15 - x, "4a3322")


def pickaxe_head(p):
    cx, cy = 2.5, 13.5
    for y in range(16):
        for x in range(16):
            dx, dy = x + .5 - cx, cy - (y + .5)
            if dx <= 0 or dy <= 0:
                continue
            r, a = math.hypot(dx, dy), math.degrees(math.atan2(dy, dx))
            if not 8 <= a <= 82:
                continue
            if 9.3 <= r <= 12.6:
                shade = "w" if r > 12 else "l" if r > 11.2 else "m" if r > 10.2 else "d"
                p.dot(x, y, GREY[shade])
            elif 8.6 <= r < 9.3 or 12.6 < r <= 13.3:
                p.dot(x, y, GREY["o"])


AXE = (
    "..oooo.....",
    ".owllloo...",
    ".olmmmmdoo.",
    ".olmmmmmddo",
    ".olmmmmmdo.",
    ".olmmmmdo..",
    "..oddddo...",
    "...oooo....",
)
HOE = (
    ".....ooooooo....",
    "....ollllllmo...",
    "....olmmmmddo...",
    "....oldooooo....",
    "....oldo........",
    ".....oo.........",
)
WRAP = ((7, 6, "l"), (8, 7, "m"), (9, 8, "d"), (6, 7, "l"), (7, 8, "m"), (8, 9, "d"))


def tools():
    h = Pixels(16, 16); handle(h, top=11); h.save("item/tool/handle.png")
    p = Pixels(16, 16); pickaxe_head(p); p.save("item/tool/pickaxe.png")
    a = Pixels(16, 16); grid(a, 3, 1, AXE, GREY); a.save("item/tool/axe.png")
    o = Pixels(16, 16); grid(o, 3, 2, HOE, GREY); o.save("item/tool/hoe.png")
    w = Pixels(16, 16)
    for x, y, s in WRAP:
        w.dot(x, y, GREY[s])
    w.save("item/tool/binding.png")
    # Loose parts: the handle with a grip, and a coil of binding strip.
    hp = Pixels(16, 16); handle(hp, top=12, grip=True); hp.save("item/tool/handle_part.png")
    b = Pixels(16, 16)
    for y in range(16):
        for x in range(16):
            r = math.hypot(x + .5 - 8, y + .5 - 8)
            if 3.2 <= r <= 6.4:
                band = int(r * 2) % 3
                b.dot(x, y, GREY["o"] if r > 6 or r < 3.6 else GREY["lmd"[band]])
    b.save("item/tool/binding_part.png")
    for kind in ("pickaxe", "axe", "hoe"):
        pass  # part icons reuse the tool layer of the same shape (models/item/<metal>_<kind>_head.json)


# ---- Metals ----
TIN = dict(o="4b5257", d="7f8a90", m="a9b4b8", l="cfd8da", w="f2f6f6")
BRONZE = dict(o="5a3518", d="8c5627", m="b77a3a", l="d9a25c", w="f3cf8e")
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
    for name, pal in (("tin", TIN), ("bronze", BRONZE)):
        i = Pixels(16, 16); grid(i, 0, 1, INGOT, pal); i.save(f"item/{name}_ingot.png")
        n = Pixels(16, 16); grid(n, 1, 5, NUGGET, pal); n.save(f"item/{name}_nugget.png")
        # Storage block: brushed plates with a bevelled border.
        b = Pixels(16, 16, pal["m"])
        for y in range(16):
            for x in range(16):
                if (x * 7 + y * 3) % 11 == 0:
                    b.dot(x, y, pal["l"])
        b.box(0, 0, 15, 0, pal["w"]); b.box(0, 0, 0, 15, pal["l"])
        b.box(0, 15, 15, 15, pal["o"]); b.box(15, 0, 15, 15, pal["d"])
        b.box(7, 1, 8, 14, pal["d"]); b.box(1, 7, 14, 8, pal["d"])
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
    u = Pixels(16, 16)
    grid(u, 1, 4, SHEET[1:8], BRONZE)
    for x, y in ((6, 6), (7, 6), (8, 7), (9, 7)):
        u.dot(x, y, "5a3518")
    u.save("item/unfinished_tool_head.png")


if __name__ == "__main__":
    tools()
    metals()
    module()
