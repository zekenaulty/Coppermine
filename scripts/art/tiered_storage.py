"""Paint the grayscale storage upgrade kit (#392). Run from any directory.

The game tints the kit with its tier's anchor colour (StorageTier.color). Chest and barrel trims have a file per look
and come from scripts/storage_finish_textures.py (#426).
"""
from pathlib import Path
from PIL import Image

ASSETS = Path(__file__).resolve().parents[2] / "coppermine/src/main/resources/assets/coppermine"
LIGHT, MID, DARK, SHADOW, RIVET = 236, 196, 150, 118, 252


def grey(value, alpha=255):
    return (value, value, value, alpha)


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
    plate, marks = kit()
    save(plate, "textures/item/storage_upgrade.png")
    save(marks, "textures/item/storage_upgrade_overlay.png")


if __name__ == "__main__":
    main()
