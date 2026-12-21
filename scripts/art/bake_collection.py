"""Bake an original Copperline or Coppermine collection into the current mod."""
import json
from argparse import ArgumentParser
from io import BytesIO
from pathlib import Path
from zipfile import ZipFile
from PIL import Image, ImageFilter

ROOT = Path(__file__).resolve().parents[2] / "coppermine/src/main/resources/assets/coppermine/textures"


COPPERLINE = "assets/mycraft/textures/"
COPPERMINE = "assets/coppermine/textures/"


def collection_prefix(archive):
    # Choose once per pack. Never mix a stale partial export with its replacement.
    roots = [prefix for prefix in (COPPERLINE, COPPERMINE)
             if any(name.startswith(prefix) and name.endswith(".png") for name in archive.NameToInfo)]
    if len(roots) != 1:
        raise ValueError("Expected exactly one Copperline or Coppermine texture namespace")
    return roots[0]


def bake(source, size):
    # Process each frame separately. Filtering across strip boundaries introduces
    # a one-pixel ghost on the first row of the following frame.
    width, height = size
    result = Image.new("RGBA", size)
    stride = source.height * width // height
    if height % width or stride * height != source.height * width:
        raise ValueError("Unexpected sheet proportions")
    for y in range(0, height, width):
        top = y * stride // width
        tile = source.crop((0, top, source.width, top + stride))
        if tile.width == width:
            output = tile
        else:
            output = tile.resize((width, width), Image.Resampling.LANCZOS)
            # Hold the dark ink lines at inventory scale. Do not sharpen opacity.
            rgb = output.convert("RGB").filter(ImageFilter.UnsharpMask(radius=.75, percent=65, threshold=4))
            mask = tile.getchannel("A").resize((width, width), Image.Resampling.BOX)
            mask = mask.point(lambda a: 255 if a >= 112 else 0)
            rgb.putalpha(mask)
            output = rgb
        result.paste(output, (0, y))
    return result


def main():
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("collection", type=Path, help="Copperline-64x.zip from the original painted collection")
    parser.add_argument("--write", action="store_true", help="Write validated changes to the mod source")
    args = parser.parse_args()
    changes = {}
    with ZipFile(args.collection) as archive:
        prefix = collection_prefix(archive)
        # Registration uses the installed UVs and colors. Never feed that detail pass
        # back into the defaults. Only original paintings may replace them.
        paintings = None
        if "copperline-overlay.json" in archive.namelist():
            paintings = set(json.loads(archive.read("copperline-overlay.json"))["paintings"])
        for path in sorted(ROOT.rglob("*.png")):
            rel = path.relative_to(ROOT)
            if rel.parts[0] not in ("block", "item"):
                continue
            name = prefix + rel.as_posix()
            with Image.open(path) as original:
                w, h = original.size
            with Image.open(BytesIO(archive.read(name))) as image:
                if image.width != 64 or image.height * w != image.width * h:
                    raise ValueError(f"Wrong scale or frame count for {rel}")
                if path.with_suffix(".png.mcmeta").exists():
                    # Git can check out the same sidecar with CRLF on Windows and LF in CI.
                    packed = archive.read(name + ".mcmeta").replace(b"\r\n", b"\n")
                    local = path.with_suffix(".png.mcmeta").read_bytes().replace(b"\r\n", b"\n")
                    if packed != local:
                        raise ValueError(f"Changed animation timing for {rel}")
                sprite = bake(image.convert("RGBA"), (w, h))
                if path.with_suffix(".png.mcmeta").exists():
                    def frames(im):
                        return {im.crop((0, y, im.width, y+im.width)).tobytes()
                                for y in range(0, im.height, im.width)}
                    if len(frames(sprite)) != len(frames(image)):
                        raise ValueError(f"Animation lost a frame in {rel}")
                if image.getbbox() and not sprite.getbbox():
                    raise ValueError(f"Lost all pixels in {rel}")
                if paintings is not None and rel.with_suffix("").as_posix() not in paintings:
                    continue
                stream = BytesIO()
                sprite.save(stream, format="PNG", optimize=True)
                if stream.getvalue() != path.read_bytes():
                    changes[path] = stream.getvalue()
    print(f"{len(changes)} changes to native block and item textures")
    if args.write:
        for path, data in changes.items():
            path.write_bytes(data)


if __name__ == "__main__":
    main()
