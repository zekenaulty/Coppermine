"""Build a private offline gallery. No gallery data is shipped in the resource pack."""
import base64
from collections import Counter
from contextlib import ExitStack
import io
import json
from pathlib import Path
import zipfile

from PIL import Image
from art.texture_sheets import png


def thumb(image):
    if image is None:
        return None
    image = image.crop((0, 0, image.width, min(image.height, image.width)))
    image.thumbnail((64, 64), Image.Resampling.LANCZOS)
    return "data:image/png;base64," + base64.b64encode(png(image)).decode("ascii")


def report(libraries, consumers, args, work):
    rows = []
    print("Block textures by model reference. Patches on disk may be disabled in game.")
    print("Namespace            Paths   Patch   Ready     Gap  Review")
    with ExitStack() as stack:
        archives = {}
        for ns, lib in libraries.items():
            totals = Counter()
            for name in sorted(lib.tiles.keys() | lib.covered.keys() | lib.review.keys()):
                status = lib.status(name)
                totals[status] += 1
                tile = lib.tiles.get(name)
                source = thumb(tile.source) if tile else None
                image = source
                info = "Base artwork" if source else "No base artwork"
                if status == "Patch":
                    pack = lib.covered[name]
                    entry = f"assets/{ns}/textures/block/{name}.png"
                    if pack.is_dir():
                        data = (pack / entry).read_bytes()
                    else:
                        if pack not in archives:
                            archives[pack] = stack.enter_context(zipfile.ZipFile(pack))
                        data = archives[pack].read(entry)
                    image = thumb(Image.open(io.BytesIO(data)))
                    info = pack.name
                elif status in ("Ready", "Changed"):
                    image = thumb(Image.open(lib.target(name)))
                    info = "Local 64x artwork" if status == "Ready" else "Base artwork changed"
                    receipt = lib.target(name).with_suffix(".json")
                    if status == "Ready" and receipt.exists():
                        provenance = json.loads(receipt.read_bytes())
                        if "painting" in provenance:
                            info = "Reused Workshop painting"
                        elif "sheet" in provenance:
                            info = "Imported material sheet"
                elif status == "Review":
                    info = lib.review[name]
                if tile and tile.frames > 1:
                    info += f" · first of {tile.frames} frames"
                users = sorted(consumers[f"{ns}:block/{name}"])
                rows.append(dict(ns=ns, name=name, status=status, users=users, info=info,
                                 image=image, source=source if image != source else None))
            print(f"{ns:18} {sum(totals.values()):7} {totals['Patch']:7} {totals['Ready']:7} "
                  f"{totals['Gap']:7} {totals['Review'] + totals['Changed']:7}")
    # PowerShell quoting keeps the copied commands valid even for spaces in local paths.
    def quote(path):
        return "'" + str(path.resolve()).replace("'", "''") + "'"

    script = Path(__file__).resolve().parents[1] / "block_textures.py"
    config = dict(mode=args.mode, rows=rows, command="python " + quote(script),
                  options=f" --out {quote(args.out)} --assets {quote(args.assets)} --mode {args.mode}")
    if args.client:
        config["options"] += " --client " + quote(args.client)
    if args.minecraft_jar:
        config["originalOnly"] = True
        config["options"] += " --minecraft-jar " + quote(args.minecraft_jar)
    template = Path(__file__).with_name("texture_report.html").read_text(encoding="utf-8")
    work.mkdir(parents=True, exist_ok=True)
    path = work / "index.html"
    path.write_text(template.replace("__INVENTORY__", json.dumps(config).replace("<", "\\u003c")),
                    encoding="utf-8")
    print(f"Offline gallery: {path}")
