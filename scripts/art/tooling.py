"""Tin, bronze, rose gold, steel, Omni-Tool and Toolmaking Module art.

Rebuild with python scripts/art/tooling.py. Omni-Tool presentation parts are
authored in omni_tool.py; the head still takes its saved core material's tint.
"""
from project_table import Pixels
from omni_tool import textures as omni

GREY = dict(o="3a3a3a", d="6e6e6e", m="a4a4a4", l="d6d6d6", w="ffffff")
WOOD = dict(o="3b2714", d="5e3f22", m="7e5732", l="a27a4a")


def grid(p, x, y, rows, pal):
    for r, line in enumerate(rows):
        for c, ch in enumerate(line):
            if ch != ".":
                p.dot(x + c, y + r, pal[ch])


# ---- Metals ----
TIN = dict(o="4b5257", d="7f8a90", m="a9b4b8", l="cfd8da", w="f2f6f6")
BRONZE = dict(o="5a3518", d="8c5627", m="b77a3a", l="d9a25c", w="f3cf8e")
ROSE_GOLD = dict(o="6b3a33", d="a8615a", m="d08a7c", l="eab0a0", w="fbe0d6")
STEEL = dict(o="2c3238", d="525c66", m="76828e", l="a3afba", w="dfe6ec")
# Three-quarter projections. Shared light direction lets palette changes read as alloys.
INGOT = (
    ".........ooo...", "......ooowwlo..", "...ooollwwwllo.",
    ".oolllwwwlllmo.", "owwwwllllllmdo.", "olwwllllmooddo.",
    "odlllmoommmddo.", "odmmommmmdddoo.", "oddmomdddooo...",
    ".oddodooo......", "..oooo.........",
)
NUGGET = (
    "...ooo..", "..ollwo.", ".olwwlmo", ".omllmdo", "..omddo.", "...ooo..",
)
SHEET = (
    "........oo......", ".....ooollo.....", "..ooolwlllmo....",
    ".owwwllwwllmo...", ".omllwwlllmmmo..", "..omwwlllllmmmo.",
    "...omlllllllmoo.", "....omlllmooo...", ".....omooo......",
    "......oo........",
)


def casting(pal, alloy):
    # A broad cast face and a rolled rim tile in walls. Low-contrast streaks stay
    # quieter than the separate fitted plates used on Copperline's machines.
    blend = lambda a, b: "".join(f"{(int(a[i:i+2],16)*3 + int(b[i:i+2],16))//4:02x}" for i in (0,2,4))
    face = Pixels(16, 16, pal["m"])
    for y in range(1, 15):
        for x in range(1, 15):
            reflection = x+y if alloy in ("tin","rose_gold") else y
            band = reflection in (5,6,7,15,16) if alloy != "steel" else reflection in (3,4,10)
            if band or x+y > 22:
                face.dot(x,y,blend(pal["m"],pal["l"] if band else pal["d"]))
    face.box(0,0,15,0,pal["l"])
    face.box(0,1,0,14,blend(pal["l"],pal["m"]))
    face.box(15,1,15,15,pal["d"])
    face.box(0,15,14,15,blend(pal["d"],pal["m"]))
    face.dot(0,0,pal["w"])
    return face


def metals():
    for name, pal in (("tin", TIN), ("bronze", BRONZE), ("rose_gold", ROSE_GOLD), ("steel", STEEL)):
        for shape, rows, x, y in (("ingot", INGOT, 0, 3), ("nugget", NUGGET, 4, 5)):
            sprite = Pixels(16, 16)
            grid(sprite, x, y, rows, pal)
            sprite.save(f"item/{name}_{shape}.png")
        casting(pal, name).save(f"block/{name}_block.png")
    sheet = Pixels(16, 16)
    grid(sheet, 0, 3, SHEET, BRONZE)
    sheet.save("item/bronze_sheet.png")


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
