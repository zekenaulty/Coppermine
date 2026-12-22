"""Derive the Netherite Mesh and Netherite Fleck sprites from the shipped painted sprites (#430).

The painted collection has no Netherite paintings yet. The new tier reuses the baked
Diamond Mesh, its quarry weave and the Uranium Fleck, so it matches their style:
- the mesh and weave keep their lattice and shading. The timber frame is plated in
  purple-black netherite and the teal corner fittings take its pale sheen, so the tier
  reads at inventory size as the Gold Mesh's frame does;
- the fleck keeps the shard's outline and shading on a dark netherite ramp.

Run after a collection bake, or after changing the ramps below, from the repository root:
    python scripts/art/netherite_mesh.py [--check]
art/refinery_meshes.py remains the procedural fallback for every weave. It draws plainer
sprites, so don't run it over painted ones. Requires Pillow.
"""
import argparse
import colorsys
from pathlib import Path

from PIL import Image

TEX = Path(__file__).resolve().parents[2] / "coppermine/src/main/resources/assets/coppermine/textures"
# Netherite plate, purple-black, and the warm pale sheen of a netherite ingot's edge.
FRAME = ((0.0, "171213"), (0.4, "2c2427"), (0.75, "463c40"), (1.0, "6b5f63"))
FITTING = ((0.0, "5d5154"), (0.5, "a5958f"), (1.0, "eee1d2"))
FLECK = ((0.0, "160f10"), (0.45, "2f2322"), (0.75, "54423e"), (0.92, "86706a"), (1.0, "c9b2a4"))


def rgb(hex_colour):
    return tuple(int(hex_colour[i:i + 2], 16) for i in (0, 2, 4))


def ramp(stops, t):
    t = min(1.0, max(0.0, t))
    for (a, ca), (b, cb) in zip(stops, stops[1:]):
        if t <= b:
            f = (t - a) / (b - a)
            return tuple(round(x + (y - x) * f) for x, y in zip(rgb(ca), rgb(cb)))
    return rgb(stops[-1][1])


def hue(low, high, brightest=0.0):
    """Saturated pixels in a hue band; the weave's near-black teal ground is not a fitting."""
    def pick(r, g, b):
        h, s, v = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
        return s >= 0.25 and v >= brightest and low <= h * 360 <= high
    return pick


TEAL = hue(150, 215, brightest=0.3)


def recolour(image, stops, pick, gamma=1.0):
    """Map each picked opaque pixel's brightness, stretched over the picked range, onto the ramp."""
    pixels = image.load()
    chosen = [(x, y) for y in range(image.height) for x in range(image.width)
              if pixels[x, y][3] > 0 and pick(*pixels[x, y][:3])]
    if not chosen:
        raise SystemExit("a sprite has no pixels to recolour")
    values = [max(pixels[x, y][:3]) for x, y in chosen]
    low, high = min(values), max(values)
    for (x, y), value in zip(chosen, values):
        pixels[x, y] = ramp(stops, ((value - low) / max(1, high - low)) ** gamma) + (pixels[x, y][3],)
    return image


def plated(source):
    """Pick both colour groups from the original before either changes, so plating can't feed the fittings."""
    image = Image.open(TEX / source).convert("RGBA")
    fittings = Image.open(TEX / source).convert("RGBA")
    recolour(fittings, FITTING, TEAL)
    recolour(image, FRAME, hue(10, 65))
    frame, sheen, original = image.load(), fittings.load(), Image.open(TEX / source).convert("RGBA").load()
    for y in range(image.height):
        for x in range(image.width):
            if original[x, y][3] > 0 and TEAL(*original[x, y][:3]):
                frame[x, y] = sheen[x, y]
    return image


def sprites():
    yield "item/netherite_mesh.png", plated("item/diamond_mesh.png")
    yield "block/refinery_netherite_weave.png", plated("block/refinery_diamond_weave.png")
    yield "item/netherite_fleck.png", recolour(Image.open(TEX / "item/uranium_fleck.png").convert("RGBA"),
                                               FLECK, lambda r, g, b: True, gamma=2.2)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--check", action="store_true", help="report sprites that differ from their derivation")
    stale = []
    check = parser.parse_args().check
    for name, image in sprites():
        path = TEX / name
        if check:
            if not path.is_file() or Image.open(path).convert("RGBA").tobytes() != image.tobytes():
                stale.append(name)
        else:
            image.save(path, optimize=True)
    if stale:
        raise SystemExit("Stale Netherite sprites:\n" + "\n".join(stale))


if __name__ == "__main__":
    main()
