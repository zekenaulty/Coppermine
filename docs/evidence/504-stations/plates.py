"""Recover the station sheet's original bands from a pinned Coppermine JAR, offline."""
from hashlib import file_digest, sha256
from io import BytesIO
import json
from pathlib import Path
import sys
from zipfile import ZipFile

import numpy as np
from PIL import Image
from art import interface_materials, station_surfaces
from art.interface_materials import PORTRAITS
from art.station_surfaces import REPAIRS
from art.texture_sheets import png
import canvas_patch

PREFIX = "assets/coppermine/textures/gui/station/"
COLUMNS = (("table", "drawer", "ports"), ("tooling", "coordinator", "watch"),
           ("grid", "navigation", "parchment"))
INPUTS = dict(REPAIRS)
INPUTS.update({name.split("/")[-1]: (y, pin) for name, (pin, y) in PORTRAITS.items()})
INPUTS.update({
    "ports": (192, "bc980d3f2c5723039d3ea4a9e43a6eba82114af52fe64376bfa7642324d0c7fc"),
    "watch": (192, "9ad4bdada29eef33717e0ef47efb7d04d7f910e5ba58492dc4334da2413ad69d"),
})
PACKS = {16:"d02cdcb3e46f9de65334842d899470e1776acd7e9fbf7f557406ffd0be41a4b1",
         32:"704883e9ac163e6186f577f4284cf53c57202ee90041bedd017e35084f88b5fc",
         64:"ca6720940617faaec1993cfadd0898c477e2a2b04bbf051a3c237275ac5fcba4"}


def check(value, message):
    if not value:
        raise ValueError(message)


def digest(data):
    return sha256(data).hexdigest()


def path(key):
    return PREFIX+key+".png"


def read(key, raw):
    check(digest(raw) == INPUTS[key][1], f"Review changed source for {key}")
    image = Image.open(BytesIO(raw), formats=["PNG"])
    check(image.size == (192, 192) and not image.is_animated, f"Review dimensions for {key}")
    check(image.convert("RGBA").getchannel("A").getextrema() == (255,255), "Unexpected alpha")
    return image.convert("RGB")


def fit(key, cell):
    # StationArt samples a whole square at any GUI scale. Keep the native texels
    # and use existing station inlays only for the small unused bottom margin.
    width, height = cell.size
    if height > width:
        # Keep the pocket watch round. Extend edge columns rather than flipping
        # the colored valves back into view. Every original row remains intact.
        pad = (height-width)//2
        square = Image.new("RGB", (height,height))
        square.paste(cell, (pad,0))
        for x, dst in ((0,0),(width-1,pad+width)):
            strip = cell.crop((x,0,x+1,height))
            square.paste(strip.resize((pad,height), Image.Resampling.NEAREST), (dst,0))
        return png(square)
    check(height in (180,181,182), "Review changed station boundaries")
    tile = Image.new("RGB", (192,192))
    tile.paste(cell)
    if key in ("drawer","table"):
        # Both have eleven rows free. Use the original eleven-row table trim.
        check(height == 181, "Unexpected brass trim height")
        trim = np.zeros((192,192,3),dtype=np.uint8)
        interface_materials._station(trim, "gui/station/table")
        tile.paste(Image.fromarray(trim[height:]), (0,height))
        return png(tile)
    # Flat swatches disable new grain, as in the native station fixture.
    flat = [Image.new("RGB", (1,1), "gray")]*9
    return station_surfaces._repair(tile.convert("RGBA"), key, height, flat)


def carried(key):
    for column in COLUMNS:
        if key in column:
            index = column.index(key)
            return 192-INPUTS[column[index-1]][0] if index else 0
    raise ValueError(key)


def recover(data):
    # Match the vertical UV intervals, not a fixed correction for the whole sheet.
    # The lower part of each cell is the next cell's header. The shared paper
    # under the UI is untouched even though the compass sampled its upper edge.
    images = {k:read(k,data[k]) for k in INPUTS}
    out = {}
    for column in COLUMNS:
        for i,key in enumerate(column):
            if key not in images:
                continue
            rows = INPUTS[key][0]
            before = column[i-1] if i else None
            carry = carried(key)
            start = 192-carry
            cell = Image.new("RGB", (192, rows+carry))
            if before:
                cell.paste(images[before].crop((0,start,192,192)))
            cell.paste(images[key].crop((0,0,192,rows)), (0,carry))
            out[key] = fit(key, cell)
    return out


def build(jar, folder, dest):
    with ZipFile(jar) as game:
        names = [p for p in game.namelist() if p.startswith(PREFIX) and p.endswith('.png')]
        check(len(names) == len(set(names)) == 27, "Review station inventory")
        check(not any(p+'.mcmeta' in game.namelist() for p in names), 'Review dynamic plates')
        original = {k:game.read(path(k)) for k in INPUTS}
    plates = recover(original)
    summary = {"plates":{}, "packs":{}}
    expected = [path(k) for k in plates]
    for k, raw in plates.items():
        im = Image.open(BytesIO(raw))
        summary["plates"][k] = dict(source=digest(original[k]), rows_kept=INPUTS[k][0],
                                   size=im.size, carried=carried(k), output=digest(raw))
    for n, pin in PACKS.items():
        pack = folder/f"Copper-and-Canvas-{n}x-0033.zip"
        with pack.open("rb") as stream:
            check(file_digest(stream, "sha256").hexdigest() == pin, "Unexpected pack")
        directory = dest/str(n)
        directory.mkdir(parents=True)
        with ZipFile(pack) as base:
            check(not any(k.startswith(PREFIX) for k in base.namelist()), "Review changed provider")
            (directory/"pack.mcmeta").write_bytes(base.read("pack.mcmeta"))
        for k, raw in plates.items():
            target = directory/path(k)
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(raw)
        overlay = dest/f"CC-Station-{n}x.zip"
        canvas_patch.build(pack, directory, overlay, expected, overlay=True)
        with ZipFile(overlay) as z:
            check(len(z.namelist()) == 9 and set(z.namelist()) == set(expected)|{"pack.mcmeta"}, "Wrong files")
            check(all(z.read(path(k)) == raw for k,raw in plates.items()), "Packaged pixels differ")
        summary["packs"][n] = dict(stock=pin, overlay=digest(overlay.read_bytes()))
    return summary


if __name__ == "__main__":
    print(json.dumps(build(*map(Path,sys.argv[1:])), indent=2))
