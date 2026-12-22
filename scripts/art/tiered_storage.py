"""Paint the grayscale trim for tiered chests and barrels and the upgrade kit (#392). Run from any directory.

The game tints every trim with its tier's anchor colour (StorageTier.color), so one set of textures serves all tiers.
The chest trim follows vanilla's 64x64 single-chest layout; the barrel trim overlays vanilla's barrel faces.
"""
from pathlib import Path
from PIL import Image

ASSETS = Path(__file__).resolve().parents[2] / "coppermine/src/main/resources/assets/coppermine"
LIGHT, MID, DARK, SHADOW, RIVET = 236, 196, 150, 118, 252


def grey(value, alpha=255):
    return (value, value, value, alpha)


def frame(im, x0, y0, w, h, corners=True):
    """A one-pixel metal band round a face, lit from the top left, with corner plates."""
    for x in range(x0, x0 + w):
        im.putpixel((x, y0), grey(LIGHT))
        im.putpixel((x, y0 + h - 1), grey(DARK))
    for y in range(y0, y0 + h):
        im.putpixel((x0, y), grey(MID))
        im.putpixel((x0 + w - 1, y), grey(SHADOW))
    if corners and w >= 6 and h >= 4:
        for cx, cy in ((x0 + 1, y0 + 1), (x0 + w - 2, y0 + 1), (x0 + 1, y0 + h - 2), (x0 + w - 2, y0 + h - 2)):
            im.putpixel((cx, cy), grey(RIVET))


def chest_trim():
    im = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    # Lock: a 2x4x1 box at (0,0). Solid metal with a dark keyhole on its front.
    for y in range(0, 6):
        for x in range(0, 6):
            if (y == 0 and 1 <= x < 5) or 1 <= y < 5:
                im.putpixel((x, y), grey(LIGHT if y == 1 else MID if y < 4 else DARK))
    im.putpixel((1, 2), grey(SHADOW // 2))
    im.putpixel((1, 3), grey(SHADOW // 2))
    # Lid: a 14x5x14 box at (0,0). Top and underside faces, then the four sides.
    for x0 in (14, 28):
        frame(im, x0, 0, 14, 14)
    for x0, w in ((0, 14), (14, 14), (28, 14), (42, 14)):
        frame(im, x0, 14, w, 5)
    # Base: a 14x10x14 box at (0,19). Inner floor and underside, then the sides with a middle band.
    for x0 in (14, 28):
        frame(im, x0, 19, 14, 14)
    for x0, w in ((0, 14), (14, 14), (28, 14), (42, 14)):
        frame(im, x0, 33, w, 10)
        for x in range(x0 + 1, x0 + w - 1):
            im.putpixel((x, 38), grey(MID))
    return im


def barrel_side():
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for top in (3, 11):  # vanilla's two hoops
        for x in range(16):
            im.putpixel((x, top), grey(LIGHT))
            im.putpixel((x, top + 1), grey(DARK))
        for x in (2, 7, 12):
            im.putpixel((x, top), grey(RIVET))
    for x in range(16):  # rims where the side meets the ends
        im.putpixel((x, 0), grey(MID))
        im.putpixel((x, 15), grey(SHADOW))
    return im


def barrel_end():
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    frame(im, 0, 0, 16, 16, corners=False)
    for cx, cy in ((1, 1), (14, 1), (1, 14), (14, 14)):
        im.putpixel((cx, cy), grey(RIVET))
    return im


def kit():
    """Layer 0 is the tinted plate; layer 1 is the untinted outline and an upward arrow."""
    plate = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    marks = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    left, top, right, bottom = 2, 4, 13, 13
    for y in range(top, bottom + 1):
        for x in range(left, right + 1):
            corner = (x in (left, right)) and (y in (top, bottom))
            if corner:
                continue
            edge = x in (left, right) or y in (top, bottom)
            if edge:
                marks.putpixel((x, y), (43, 36, 32, 255))
            else:
                shade = LIGHT if y == top + 1 or x == left + 1 else DARK if y == bottom - 1 or x == right - 1 else MID
                plate.putpixel((x, y), grey(shade))
    for cx, cy in ((left + 2, top + 2), (right - 2, top + 2), (left + 2, bottom - 2), (right - 2, bottom - 2)):
        plate.putpixel((cx, cy), grey(RIVET))
    # An arrow rising out of the plate: the next tier up.
    arrow = [(7, 1), (8, 1), (6, 2), (7, 2), (8, 2), (9, 2), (5, 3), (6, 3), (7, 3), (8, 3), (9, 3), (10, 3)]
    arrow += [(x, y) for y in range(4, 10) for x in (7, 8)]
    for x, y in arrow:
        marks.putpixel((x, y), (250, 246, 228, 255) if x == 7 else (196, 186, 160, 255))
    for x, y in ((6, 1), (9, 1), (5, 2), (10, 2), (4, 3), (11, 3), (6, 4), (9, 4)):
        if marks.getpixel((x, y))[3] == 0:
            marks.putpixel((x, y), (43, 36, 32, 255))
    return plate, marks


def save(image, path):
    target = ASSETS / path
    target.parent.mkdir(parents=True, exist_ok=True)
    image.save(target)


def main():
    save(chest_trim(), "textures/entity/chest/tiered_trim.png")
    save(barrel_side(), "textures/block/tiered_barrel_side_trim.png")
    save(barrel_end(), "textures/block/tiered_barrel_top_trim.png")
    save(barrel_end(), "textures/block/tiered_barrel_bottom_trim.png")
    plate, marks = kit()
    save(plate, "textures/item/storage_upgrade.png")
    save(marks, "textures/item/storage_upgrade_overlay.png")


if __name__ == "__main__":
    main()
