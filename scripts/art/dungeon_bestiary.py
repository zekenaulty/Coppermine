"""Material atlas for the arena creatures and transparent insignia worn over native mob skins."""
from pathlib import Path
from random import Random
from PIL import Image, ImageDraw

OUT = Path(__file__).resolve().parents[2] / "coppermine/src/main/resources/assets/coppermine/textures/entity"


def palette():
    colors = [(91, 102, 104), (200, 148, 63), (163, 83, 48), (255, 185, 63),
              (48, 49, 48), (115, 139, 75), (113, 66, 49), (226, 218, 170)]
    im = Image.new("RGB", (128, 320))
    rng = Random(467)
    for band, color in enumerate(colors):
        for y in range(40):
            for x in range(128):
                shade = rng.choice([-4, -2, -1, 0, 1, 3, 5])
                if band in (0, 1, 2):
                    shade += (6 if y % 13 == 2 else -8 if y % 13 == 12 else 0)
                    if x % 11 == 5 and y % 13 == 4:
                        shade += 24
                elif band == 3:
                    shade += 14 if (x + y) % 7 < 2 else -4
                elif band == 6:
                    shade -= 12 if x % 8 == 1 and y % 4 < 2 else 0
                im.putpixel((x, band * 40 + y), tuple(max(0, min(255, c + shade)) for c in color))
    return im


def uniform(marksman):
    im = Image.new("RGBA", (64, 64))
    d = ImageDraw.Draw(im)
    leather, brass = "#543b34", "#e2ac5f"
    # Illager head, tunic and sleeves use the standard vanilla box UVs.
    d.rectangle((0, 8, 31, 10), fill="#506862" if marksman else "#ad6542")
    d.line((0, 8, 31, 8), fill=brass)
    if marksman:
        d.rectangle((13, 11, 16, 14), fill=leather)
        d.rectangle((13, 11, 15, 13), fill=brass)
        d.point((14, 12), fill="#75beb4")
        d.line((20, 26, 27, 37), fill=leather, width=3)
        d.line((20, 26, 27, 37), fill=brass)
    else:
        d.rectangle((8, 14, 15, 17), fill="#6a7974")
        for x in (9, 12, 14):
            d.line((x, 15, x, 17), fill="#37413e")
        d.rectangle((20, 27, 27, 33), fill="#915036")
        for x in (21, 26):
            d.line((x, 27, x, 33), fill=brass)
    d.rectangle((40, 32, 55, 34), fill=leather)
    d.line((40, 32, 55, 32), fill=brass)
    return im


def warden():
    im = Image.new("RGBA", (128, 128))
    d = ImageDraw.Draw(im)
    d.rectangle((0, 8, 31, 11), fill="#454947")
    d.line((0, 8, 31, 8), fill="#c89b56")
    d.rectangle((8, 11, 15, 13), fill="#303e3a")
    for x in (9, 13):
        d.line((x, 12, x + 1, 12), fill="#ff9e43")
    # The forge apron and heat shutters sit over the golem's front chest face.
    d.rectangle((10, 50, 27, 58), fill="#604237")
    d.rectangle((13, 50, 24, 57), fill="#303a38")
    for i in range(4):
        d.line((15 + 2*i, 51, 15 + 2*i, 55), fill="#ff9240")
    for y in (33, 70):
        d.rectangle((60, y, 87, y + 2), fill="#9b6540")
        d.line((60, y, 87, y), fill="#e5b16d")
    return im


if __name__ == "__main__":
    for name, art in [("dungeon_bestiary", palette()), ("rivet_axeman", uniform(False)),
                      ("ratchet_marksman", uniform(True)), ("slag_warden", warden())]:
        art.save(OUT / (name + ".png"))
