"""Mechanical Crafting Module art. Rebuild with python scripts/art/crafting_grid.py."""
from project_table import Pixels
from tooling import grid


def module():
    """A brass casing plate carrying a three-by-three crafter grid, each cell with Create's crafter arrow."""
    p = Pixels(16, 16)
    grid(p, 0, 9, (
        "oooooooooooooooo",
        "ollllllllllllllo",
        "obbbbbbbbbbbbbbo",
        "obbcbbbbbbbbcbbo",
        "obbbbbbbbbbbbbbo",
        "oooooooooooooooo",
    ), dict(o="3b2a12", l="f6d27a", b="c9962f", c="8a5f1c"))
    cells = dict(o="2a2620", f="6b5a44", a="d8a24a", e="9c8a6c")
    for r in range(3):
        for c in range(3):
            grid(p, 1 + 5 * c, r * 3 + (0 if r < 2 else 0), (
                "oooo",
                "ofaf",
                "oeeo",
            ), cells)
    p.save("item/mechanical_crafting_module.png")


if __name__ == "__main__":
    module()
