"""Draw the Village Noticeboard's pinned notices (#258): three parchment sheets with ink lines and red pins.

The board model maps the sheets' 14 by 9 area (x 1 to 14, y 1 to 9) onto its front; the rest stays transparent.
Run with stock Python 3 from anywhere: python scripts/art/noticeboard.py
"""
from project_table import Pixels

COLORS = {"p": "eee6cf", "P": "d9d1bb", "s": "b9ab88", "i": "514638", "r": "b84f3e", "w": "e8d8a0"}

ROWS = (
    "................",
    ".pprpp..sss.....",
    ".pppPp.wwrww.pp.",
    ".piiip.wiiiw.prp",
    ".pppPp.wwwww.pip",
    ".piipp.wiiiw.ppp",
    ".pppPp.wwwww.pip",
    ".ssss..wiiww.ppp",
    ".......wwwww.sss",
    ".......sssss....",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
)


def noticeboard():
    assert len(ROWS) == 16 and all(len(row) == 16 for row in ROWS), [len(row) for row in ROWS]
    canvas = Pixels(16, 16)
    for y, row in enumerate(ROWS):
        for x, pixel in enumerate(row):
            if pixel != ".":
                canvas.dot(x, y, COLORS[pixel])
    canvas.save("block/village_noticeboard_notes.png")


if __name__ == "__main__":
    noticeboard()
