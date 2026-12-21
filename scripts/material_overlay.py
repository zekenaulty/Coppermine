"""Build a standalone 64× preview from an ImageGen materials sheet and selected original paintings.

A material pass registers new surface detail to existing UVs. Only the supplied original
paintings may be baked back into the game. This never writes into the collection library.
"""
import argparse
from io import BytesIO
from pathlib import Path
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED

from PIL import Image

import block_textures as bt
from art.collection import special_sheets
from art.collection_render import cells, materialize
from art.texture_sheets import digest, png
from copperline_pack import load, roster, validate


def registered(source, factor, swatches, domain, rel, animated):
    atlas = domain in ("models", "entity") or rel.endswith(("/atlas", "/chassis", "/hammer"))
    stride = source.width if animated else source.height
    if source.height % stride:
        raise ValueError(f"Expected a strip of square frames for {rel}")
    size = source.width * factor, stride * factor
    art = Image.new("RGBA", (size[0], source.height * factor))
    for y in range(0, source.height, stride):
        frame = source.crop((0, y, source.width, y + stride))
        result = materialize(frame, size, swatches, atlas=atlas, ui=domain == "gui",
                             neutral=rel.endswith("_metal"))
        art.paste(result, (0, y * factor))
    return art


def build(jobs, paintings, output):
    if output.exists():
        raise FileExistsError(f"Choose a new file to preserve {output}")
    root = bt.ASSETS / "textures"
    inputs = roster(root)
    originals = roster(paintings)
    if not originals or originals.keys() - inputs.keys():
        raise ValueError("Expected a directory containing known 64× Copperline paintings")
    sheet = next(s for s in special_sheets() if s.name == "materials")
    swatches = [s.convert("RGB") for s in cells(sheet, jobs)]
    stream = BytesIO()
    entries = {}
    with ZipFile(stream, "w") as archive:
        def write(name, data):
            archive.writestr(ZipInfo(name), data, compress_type=ZIP_DEFLATED)

        write("pack.mcmeta", bt.encode({"pack": {"pack_format": 34,
              "description": "Copperline | Workshop copper and walnut | 64×"}}))
        for name, path in inputs.items():
            domain, rel = name.split("/", 1)
            src = load(root, name)
            size = 64 // src.width if domain in ("block", "item") else 4
            sidecar = path.with_suffix(".png.mcmeta")
            animated = sidecar.exists() and "animation" in bt.read(sidecar)
            if name in originals:
                if domain not in ("block", "item") or animated or src.width != src.height:
                    raise ValueError(f"Expected a single unanimated block or item: {name}")
                art = load(paintings, name)
                if art.size != (64, 64) or not art.getbbox():
                    raise ValueError(f"Invalid painting: {name}")
                method = "painting"
            elif size == 1:
                art = src
                method = "native"
            else:
                art = registered(src, size, swatches, domain, rel, animated)
                method = "registered animation" if animated else "registered materials"
                validate(root, name, art, method)
            data = png(art)
            prefix = "assets/coppermine/textures/" + name + ".png"
            write(prefix, data)
            if name == "block/project_table_top":
                write("pack.png", data)
            if sidecar.exists():
                write(prefix + ".mcmeta", sidecar.read_bytes())
            entries[name] = dict(method=method, source=digest(path.read_bytes()), output=digest(data))
        write("copperline-overlay.json", bt.encode({"textures": entries, "paintings": sorted(originals)}))
    output.parent.mkdir(parents=True, exist_ok=True)
    with output.open("xb") as target:
        target.write(stream.getbuffer())
    print(f"Verified {len(entries)} textures including {len(originals)} paintings in {output}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("jobs", type=Path, help="collection/jobs directory with the receipted materials sheet")
    parser.add_argument("paintings", type=Path, help="Selected original 64× sprites under block/ and item/")
    parser.add_argument("output", type=Path, help="A new ZIP path outside the private collection")
    args = parser.parse_args()
    build(args.jobs, args.paintings, args.output)
