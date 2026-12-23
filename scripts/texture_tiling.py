"""Check whether block faces tile: repeat each 2x2 and measure the join. Offline and free.

Inputs are PNG files, folders or resource pack ZIPs. With --names, each name is a block
face such as minecraft:stone, read from assets/<ns>/textures/block/ in a pack or folder,
or from <folder>/<name>.png in a block_textures library.
"""
import argparse
import io
import json
from pathlib import Path
import sys
import zipfile

from PIL import Image

from art import tiling


def entry(name):
    ns, sep, path = name.partition(":")
    if not sep or not path or path.endswith(".png"):
        raise ValueError(f"Expected namespace:block_texture, got {name!r}")
    return f"assets/{ns}/textures/block/{path}.png", path


def faces(source, names=None):
    """Yield (label, image) for every requested face. Unnamed packs give every block face."""
    source = Path(source)
    if source.is_file() and source.suffix.lower() == ".png":
        with Image.open(source) as image:
            yield source.stem, image.copy()
        return
    if source.is_dir():
        if names:
            for name in names:
                packed, path = entry(name)
                for candidate in (source / packed, source / (path + ".png")):
                    if candidate.is_file():
                        with Image.open(candidate) as image:
                            yield name, image.copy()
                        break
                else:
                    print(f"Missing {name} in {source}")
            return
        for path in sorted(source.rglob("*.png")):
            with Image.open(path) as image:
                yield path.relative_to(source).with_suffix("").as_posix(), image.copy()
        return
    with zipfile.ZipFile(source) as pack:
        listed = set(pack.namelist())
        if names:
            wanted = [(name, entry(name)[0]) for name in names]
        else:
            wanted = [(n.split("/")[1] + ":" + n.split("/textures/block/", 1)[1][:-4], n)
                      for n in sorted(listed) if "/textures/block/" in n and n.endswith(".png")]
        for name, path in wanted:
            if path not in listed:
                print(f"Missing {name} in {source}")
                continue
            yield name, Image.open(io.BytesIO(pack.read(path)))


def measurable(image):
    if image.width != image.height or image.width < 16:
        return "not a square face"
    if image.convert("RGBA").getchannel("A").getextrema() != (255, 255):
        return "has transparency"
    return None


def safe(label):
    return label.replace(":", "__").replace("/", "__")


def check(args):
    results, failed = {}, 0
    if args.out:
        (args.out / "previews").mkdir(parents=True, exist_ok=True)
    for source in args.inputs:
        for label, image in faces(source, args.names):
            reason = measurable(image)
            if reason:
                if args.names:
                    print(f"{label}: skipped, {reason}")
                continue
            report = tiling.seam_report(image, limit=args.limit)
            results[label] = report
            failed += report["result"] == "fail"
            print(f"{label}: {tiling.describe(report)}")
            if args.out:
                tiling.preview(image).save(args.out / "previews" / (safe(label) + ".png"))
    print(f"{len(results) - failed} pass, {failed} fail")
    if args.out:
        (args.out / "report.json").write_text(json.dumps(results, indent=2, sort_keys=True))
    return 1 if args.strict and failed else 0


def compare(args):
    before = dict(faces(args.before, args.names))
    after = dict(faces(args.after, args.names))
    args.out.mkdir(parents=True, exist_ok=True)
    rows, summary = [], {}
    for name in args.names:
        if name not in before or name not in after:
            continue
        pair = []
        for label, image in (("before", before[name]), ("after", after[name])):
            report = tiling.seam_report(image.convert("RGB"))
            summary.setdefault(name, {})[label] = report
            pair.append(tiling.preview(image, label=f"{label} {report['result']} {report['worst']:.2f}"))
            print(f"{name} {label}: {tiling.describe(report)}")
        row = Image.new("RGB", (pair[0].width + pair[1].width + 8, max(p.height for p in pair)), "#0d1417")
        row.paste(pair[0], (0, 0))
        row.paste(pair[1], (pair[0].width + 8, 0))
        row.save(args.out / (safe(name) + ".png"))
        rows.append(row)
    if rows:
        sheet = Image.new("RGB", (max(r.width for r in rows), sum(r.height + 8 for r in rows) - 8), "#0d1417")
        y = 0
        for row in rows:
            sheet.paste(row, (0, y))
            y += row.height + 8
        sheet.save(args.out / "before-after.png")
    (args.out / "report.json").write_text(json.dumps(summary, indent=2, sort_keys=True))
    return 0


def repair(args):
    """Even out tone across the join. It cannot reconnect a feature cut at the edge."""
    args.out.mkdir(parents=True, exist_ok=True)
    summary = {}
    for source in args.inputs:
        for label, image in faces(source, args.names):
            if measurable(image):
                continue
            fixed = tiling.make_periodic(image.convert("RGB"))
            target = args.out / (safe(label) + ".png")
            if target.exists():
                raise ValueError(f"Keeping existing {target}. Choose a new --out.")
            fixed.save(target)
            summary[label] = dict(before=tiling.seam_report(image), after=tiling.seam_report(fixed))
            print(f"{label}: {summary[label]['before']['worst']:.2f} -> {summary[label]['after']['worst']:.2f}")
    (args.out / "repair.json").write_text(json.dumps(summary, indent=2, sort_keys=True))
    return 0


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="action", required=True)
    one = sub.add_parser("check", help="Report pass or fail for each face's 2x2 join")
    one.add_argument("inputs", nargs="+", type=Path)
    one.add_argument("--names", nargs="+", help="namespace:block_texture faces to read")
    one.add_argument("--out", type=Path, help="Write report.json and 2x2 previews here")
    one.add_argument("--limit", type=float, default=tiling.SEAM_LIMIT)
    one.add_argument("--strict", action="store_true", help="Exit 1 if any face fails")
    two = sub.add_parser("compare", help="Side-by-side 2x2 previews of two versions of each face")
    two.add_argument("before", type=Path)
    two.add_argument("after", type=Path)
    two.add_argument("--names", nargs="+", required=True)
    two.add_argument("--out", type=Path, required=True)
    fix = sub.add_parser("repair", help="Remove smooth tone drift across the join into a new folder")
    fix.add_argument("inputs", nargs="+", type=Path)
    fix.add_argument("--names", nargs="+")
    fix.add_argument("--out", type=Path, required=True)
    args = parser.parse_args(argv)
    return dict(check=check, compare=compare, repair=repair)[args.action](args)


if __name__ == "__main__":
    try:
        sys.exit(main())
    except (ValueError, OSError, zipfile.BadZipFile) as exc:
        raise SystemExit(str(exc)) from None
