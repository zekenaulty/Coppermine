"""Original 16px inventory sprites. Rebuild with python scripts/art/field_kit.py."""
from pathlib import Path
import json

from project_table import Pixels


ROOT = Path(__file__).resolve().parents[2] / "coppermine/src/main/resources/assets/coppermine"


def sprite(name, colors, rows):
    palette = dict(entry.split(":") for entry in colors.split())
    canvas = Pixels(16, 16)
    assert len(rows) <= 16
    for y, row in enumerate(rows):
        assert len(row) <= 16, (name, y, row)
        for x, pixel in enumerate(row):
            if pixel != ".":
                canvas.dot(x, y, palette[pixel])
    if name != "survey_cord":  # #994 supplies the reviewed texture. Keep generating the model.
        canvas.save(f"item/{name}.png")
    model = {"parent": "minecraft:item/generated", "textures": {"layer0": f"coppermine:item/{name}"}}
    filename = ROOT / f"models/item/{name}.json"
    filename.parent.mkdir(parents=True, exist_ok=True)
    filename.write_text(json.dumps(model, indent=2) + "\n", encoding="utf-8")


def main():
    # Uncooked dough with whole seeds and a slightly folded edge.
    sprite("seed_patty", "x:584938 b:897955 d:a29970 m:c1b78b h:daceaa s:796c40 g:70794b l:9ba56b", [
        "",
        "",
        "",
        ".......xxxxx",
        ".....xxhhmmmx",
        "...xxhhmsmhmmx",
        "..xhhlgmmmmdmmx",
        ".xhmmsmhmmshmdx",
        ".xmmhmmmdmmmdbx",
        ".xmmshmmmdlmdx",
        "..xmdmhmmdgdbx",
        "...xbddmmddbx",
        "....xxbbbxxx",
        "......xxx",
    ])
    # A round seedcake with a toasted edge and irregular toasted scoring.
    sprite("toasted_seedcake", "x:593822 b:91562d d:b67535 m:d29445 h:e7ac59 l:f6c57c s:965a2b", [
        "",
        "",
        "......xxxxx",
        "....xxhhhmhxx",
        "...xllmsshmmmx",
        "..xlhmmhlllmdmx",
        ".xllssmhhmsmmmdx",
        ".xlhhmmllmhhmddx",
        ".xhmhsshmssmddbx",
        ".xmmhhmhhmmddbbx",
        "..xdmmhmmmmddbx",
        "...xbddmmddbbx",
        "....xxbbbbbxx",
        "......xxxxx",
    ])
    # Oblique view of a copper mess tin. The unfilled one shows its tinned interior.
    metal = "x:49372f b:7e4935 d:9b5b3c c:bc7950 h:dd9a66 H:f2bc8c t:b2aba0 g:786f65 k:5c5552"
    sprite("mess_tin", metal, [
        "",
        "",
        ".....xxxxxx",
        "...xxHHhhHhxx",
        "..xHttgggggtHx",
        ".xHtgkkkggggtHx",
        ".xhgggggggttthxx",
        ".xcHHttttHHHccbx",
        ".xdccchhhcccdx.x",
        ".xbddccccccbdxxx",
        "..xbddccccbdx",
        "..xbdddcddbbx",
        "...xbbdddbbx",
        "....xxbbbxx",
        "......xxx",
    ])
    # Same reusable vessel. Split cake, seeds and roasted filling rise above the rim.
    sprite("porters_supper", metal + " p:edb761 f:f7cf85 a:b77b38 r:aa6940 R:d79158 v:6e7343 V:9c9753", [
        "",
        "......xxx",
        ".....xpfpx.xx",
        "...xxpappxxRrx",
        "..xvVappxafRrx",
        ".xHVvppaffpRrdx",
        ".xhVvpaaaRRdchxx",
        ".xcHHahhhHHHccbx",
        ".xdccchhhcccdx.x",
        ".xbddccccccbdxxx",
        "..xbddccccbdx",
        "..xbdddcddbbx",
        "...xbbdddbbx",
        "....xxbbbxx",
        "......xxx",
    ])
    # Notched wooden winding stick with flax-colored turns and two red tally marks.
    sprite("survey_cord",
           "x:48392e w:845b3d h:c18a55 R:b15b42 r:86452e k:796951 m:b8a17c t:d3c19d l:f1dfb8", [
        "",
        "...........xxxx",
        ".........xxhwhx",
        "........xtlhwwx",
        ".......xltktxx",
        "......xllktRtx",
        ".....xltktRtmx",
        "....xltktltmx",
        "...xhktltktx",
        "..xhwhttmtx",
        ".xhwxxmmxx..xx",
        ".xhhx.xxtx.xltx",
        ".xwxx...xtxxtkx",
        "..xx.....xltkx",
        "..........xxx",
    ])


if __name__ == "__main__":
    main()
