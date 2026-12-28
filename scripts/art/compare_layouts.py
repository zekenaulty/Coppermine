"""#504: compare the same textures painted individually and on sheets.

python scripts/art/compare_layouts.py TRIALS OUT [--pack EDITION --size 64]

TRIALS is the folder `copper_canvas.py paint --out` filled: one sub-folder per sheet, each holding finished textures
and their records. The individual paintings are the library's masters. For every texture painted on a sheet this
writes OUT/<name>.png, a board with one column per layout:
  row 1  the same central region of each master, shown at one size (nearest neighbour, so lost resolution shows)
  row 2  the texture at the game size (64 by default), enlarged four times
and OUT/report.md with each layout's returned canvas, crop, master size, the upscale 256x and 512x need, paint found
in the sheet's magenta margins, and the cost per texture from the ledger. With --pack, OUT/packs/<layout>/ gets a copy
of that edition folder with the trial textures swapped in, for checking each layout in game with the same cameras.
"""
from __future__ import annotations

import argparse
import json
import shutil
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import copper_canvas  # noqa: E402
from art import canvas  # noqa: E402

REGION = 0.4  # the central share of each side shown in row 1
CELL = 280


def layouts(trials, library):
    """{layout: {resource: (master path, record)}}: the library's individual masters and every trial sheet."""
    found = {}
    for folder in sorted(p for p in Path(trials).iterdir() if p.is_dir()):
        for record_path in sorted(folder.glob("*/**/*.json")):
            record = json.loads(record_path.read_text(encoding="utf-8"))
            found.setdefault(folder.name, {})[record["resource"]] = (record_path.with_suffix(".png"), record)
    resources = sorted({r for sheet in found.values() for r in sheet})
    single = {}
    for resource in resources:
        path = library.master_path(resource)
        if path.is_file():
            single[resource] = (path, json.loads(path.with_suffix(".json").read_text(encoding="utf-8")))
    return {"individual": single, **found}, resources


def ledger_costs(library):
    rows = [json.loads(line) for line in (library.root / "ledger.jsonl").read_text(encoding="utf-8").splitlines()
            if line.strip()]
    return {row["job"]: row for row in rows if "job" in row}


def margin_paint(raw, record):
    """The share of a sheet's magenta margins (outside every cell's crop) that the painter filled."""
    layout = copper_canvas.sheet_layout({"grid": record["grid"], "canvas": record["canvas"]})
    rgb = np.asarray(raw.convert("RGB").resize((layout["width"], layout["height"])), dtype=np.int32)
    inside = np.zeros(rgb.shape[:2], bool)
    for n in range(layout["columns"] * layout["rows"]):
        x0, y0, x1, y1 = copper_canvas.cell_box(n, layout)
        inside[y0:y1, x0:x1] = True
    distance = np.abs(rgb - np.array([255, 0, 255])).sum(axis=-1)
    margins = ~inside
    return float((distance[margins] > 90).mean())


def board(resource, variants, sources, size):
    names = [name for name in variants if resource in variants[name]]
    sheet = Image.new("RGB", (len(names) * (CELL + 8) + 8, 2 * (CELL + 8) + 44), (34, 34, 38))
    draw = ImageDraw.Draw(sheet)
    source = sources.image(resource) if sources.has(resource) else None
    for column, name in enumerate(names):
        path, record = variants[name][resource]
        master = Image.open(path)
        x = 8 + column * (CELL + 8)
        w, h = master.size
        side = round(w * REGION)
        crop = master.crop(((w - side) // 2, (h - side) // 2, (w + side) // 2, (h + side) // 2)).convert("RGBA")
        backdrop = Image.new("RGBA", crop.size, (90, 140, 90, 255))
        backdrop.alpha_composite(crop)
        sheet.paste(backdrop.convert("RGB").resize((CELL, CELL), Image.NEAREST if side < CELL else Image.LANCZOS),
                    (x, 26))
        small = copper_canvas.edition(master, record, size, source).convert("RGBA")
        backdrop = Image.new("RGBA", small.size, (90, 140, 90, 255))
        backdrop.alpha_composite(small)
        sheet.paste(backdrop.convert("RGB").resize((CELL, CELL), Image.NEAREST), (x, 26 + CELL + 8))
        draw.text((x, 6), f"{name}  master {w}px", fill=(235, 235, 235))
    draw.text((8, 2 * (CELL + 8) + 26), f"{resource}: centre {REGION:.0%} of each master (top), {size}x tile "
              f"enlarged (bottom)", fill=(200, 200, 200))
    return sheet


def report(variants, resources, library, costs):
    lines = ["| Layout | Returned canvas | Cells | Crop per cell | Master | 256x needs | 512x needs | Margin paint |"
             " Cost per texture |", "|---|---|---|---|---|---|---|---|---|"]
    for name, found in variants.items():
        if not found:
            continue
        records = [record for _, record in found.values()]
        sizes = sorted({tuple(Image.open(path).size) for path, _ in found.values()})
        smallest = min(w for w, _ in sizes)
        need = lambda target: "none" if smallest >= target else f"{target / smallest:.2f}x upscale"
        if name == "individual":
            jobs = {record["job"] for record in records}
            usd = [costs[job]["usd"] for job in jobs if job in costs]
            per = f"${sum(usd) / len(usd):.3f}" if usd else "n/a"
            lines.append(f"| individual | 1024x1024 | 1 | 1024 | {', '.join(str(w) for w, _ in sizes)} | "
                         f"{need(256)} | {need(512)} | n/a | {per} |")
            continue
        record = records[0]
        raw = Image.open(library.root / "jobs" / record["job"] / "raw.png")
        crop = record["crop"]
        row = costs.get(record["job"], {})
        per = f"${row['usd'] / len(records):.3f}" if row else "n/a"
        lines.append(f"| {name} ({record['grid']}) | {record['returned'][0]}x{record['returned'][1]} | {len(records)} |"
                     f" {crop[2] - crop[0]} | {', '.join(str(w) for w, _ in sizes)} | {need(256)} | {need(512)} | "
                     f"{margin_paint(raw, record):.1%} | {per} |")
    return "\n".join(lines) + "\n"


def packs(variants, base, out, size, sources):
    for name, found in variants.items():
        target = Path(out) / "packs" / name
        shutil.copytree(base, target)
        for resource, (path, record) in found.items():
            source = sources.image(resource)
            image = copper_canvas.edition(Image.open(path), record, source.width * size // 16, source)
            entry = target / copper_canvas.Sources.entry(resource)
            entry.parent.mkdir(parents=True, exist_ok=True)
            image.save(entry)
        meta = json.loads((target / "pack.mcmeta").read_text(encoding="utf-8"))
        meta["pack"]["description"] = f"Copper & Canvas layout trial: {name}"
        (target / "pack.mcmeta").write_text(json.dumps(meta, indent=2), encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("trials")
    parser.add_argument("out")
    parser.add_argument("--size", type=int, default=64)
    parser.add_argument("--pack", help="an edition folder to copy for each layout")
    args = parser.parse_args()
    library, sources = canvas.Library(), copper_canvas.Sources()
    variants, resources = layouts(args.trials, library)
    out = Path(args.out)
    if args.pack and out.resolve().is_relative_to(Path(args.pack).resolve()):
        parser.error("use an output path outside the edition")
    out.mkdir(parents=True, exist_ok=False)
    for resource in resources:
        board(resource, variants, sources, args.size).save(out / f"{resource.replace(':', '-').replace('/', '-')}.png")
    (out / "report.md").write_text(report(variants, resources, library, ledger_costs(library)), encoding="utf-8")
    if args.pack:
        packs(variants, args.pack, out, args.size, sources)
    print(f"wrote {len(resources)} boards and report.md to {out}")


if __name__ == "__main__":
    main()
