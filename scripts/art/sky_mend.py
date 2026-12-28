"""Keep a sky painting only on its bodies (#504): the painter reads the game's faint glow as haze.

The sky draws each moon phase as its own square and adds it as light, so haze that reaches a cell's edge shows as a
glowing square at night. Twice the painter turned the game's faint blue glow around each moon into a bright haze
(Dec 26), though the moons themselves (their craters and phases) came out well. mend() keeps the painting where the
game draws a body, a texel past its edge, and takes the game's own glow everywhere else. The master before the mend
stays in the library's history.

    python scripts/art/sky_mend.py minecraft:environment/moon_phases
"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageFilter

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

# The game's brightest channel over BODY is a body: moons are 100 and up; the glow and the new moon's outline
# stay under 60.
BODY = 60


def mend(painted, game):
    """PAINTED (a master, any size) kept where GAME (the game's texture) draws a body, and the game's own texture,
    enlarged texel for texel, everywhere else; the edge feathered over half a texel."""
    w, h = painted.size
    game = game.convert("RGBA")
    body = Image.fromarray(((np.asarray(game)[..., :3].max(axis=-1) > BODY) * 255).astype(np.uint8))
    body = body.filter(ImageFilter.MaxFilter(3))  # a texel past the body's edge, for a painted rim
    texel = w / game.width
    mask = body.resize((w, h), Image.NEAREST).filter(ImageFilter.GaussianBlur(texel / 2))
    return Image.composite(painted.convert("RGBA"), game.resize((w, h), Image.NEAREST), mask)


def main(resource):
    import copper_canvas as cc
    from art import canvas
    library = canvas.Library()
    path = library.master_path(resource)
    record = __import__("json").loads(path.with_suffix(".json").read_text(encoding="utf-8"))
    mended = mend(Image.open(path), cc.Sources().image(resource))
    library.save_master(resource, mended, dict(record, mended="art/sky_mend.py: painting kept on the bodies only"))
    print(f"mended {resource}")


if __name__ == "__main__":
    main(sys.argv[1])
