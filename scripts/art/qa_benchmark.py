"""Visual QA benchmark for Copper & Canvas (#504): immutable copies of defective, intermediate and repaired textures,
the McBotty captures and packs that show them, and a manifest tying each copy to the coverage ledger's content hashes.

    python scripts/art/qa_benchmark.py preserve            # copy what the cases name; never overwrites a different file
    python scripts/art/qa_benchmark.py preserve --case wolf-ears

The cases live in art-and-assets/copper-canvas/benchmark/cases.json. The copies go to the private library's
benchmark/visual-qa folder (game art and paintings stay private); the manifest without the private files is written
beside the cases. Expected findings are kept apart from the manifest (labels.json in the private folder), so a blind
reviewer can be shown the manifest's files without them.
"""
import argparse
import glob
import hashlib
import json
import os
import re
import shutil
import stat
import subprocess
import sys
import time
from pathlib import Path

from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import copper_canvas as cc  # noqa: E402
from art import canvas  # noqa: E402

ROOT = Path(__file__).resolve().parents[2]
CASES = ROOT / "art-and-assets/copper-canvas/benchmark/cases.json"
PUBLIC = ROOT / "art-and-assets/copper-canvas/benchmark/manifest.json"
EVIDENCE = ROOT / "art-and-assets/copper-canvas/coverage/evidence.jsonl"
MCBOTTY = ROOT / ".local/mcbotty"
BACKGROUNDS = (("lime", (0, 255, 0)), ("magenta", (255, 0, 255)), ("black", (0, 0, 0)), ("white", (255, 255, 255)),
               ("checker", None))


def sha256(path):
    digest = hashlib.sha256()
    with open(path, "rb") as source:
        for block in iter(lambda: source.read(1 << 20), b""):
            digest.update(block)
    return digest.hexdigest()


def freeze(source, target):
    """Copy SOURCE to TARGET read-only. A copy already there is kept when identical; a different file there is an
    error, never overwritten: the benchmark only grows."""
    target = Path(target)
    if target.exists():
        if sha256(target) != sha256(source):
            raise SystemExit(f"{target} exists with different content; the benchmark keeps the first copy")
        return target
    target.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(source, target)
    os.chmod(target, stat.S_IREAD | stat.S_IRGRP | stat.S_IROTH)
    return target


def save_frozen(image, target):
    """IMAGE saved to TARGET read-only, through a temporary file so freeze's rules apply."""
    target = Path(target)
    temporary = target.with_name(target.stem + ".tmp.png")
    temporary.parent.mkdir(parents=True, exist_ok=True)
    image.save(temporary)
    try:
        freeze(temporary, target)
    finally:
        temporary.unlink()
    return target


def versions(library, texture):
    """[(label, png, record or {}, replaced_at)] for every saved painting of TEXTURE: its history, oldest first, then
    the live master. A history file is named for the time it was replaced."""
    master = library.master_path(texture)
    folder = library.root / "history" / master.parent.relative_to(library.root / "masters")
    pattern = re.compile(rf"^{re.escape(master.stem)}-(\d{{8}}-\d{{6}})(-[^.]*)?\.png$")
    found = []
    for path in sorted(folder.glob("*.png")) if folder.is_dir() else []:
        match = pattern.match(path.name)
        if match:
            record = path.with_suffix(".json")
            found.append((match.group(1) + (match.group(2) or ""), path,
                          json.loads(record.read_text(encoding="utf-8")) if record.is_file() else {}, match.group(1)))
    found.sort(key=lambda item: item[3])
    labelled = [(f"v{n + 1}-replaced-{stamp}", path, record, when)
                for n, (stamp, path, record, when) in enumerate(found)]
    if master.is_file():
        record = master.with_suffix(".json")
        labelled.append((f"v{len(found) + 1}-live", master,
                         json.loads(record.read_text(encoding="utf-8")) if record.is_file() else {}, None))
    return labelled


def ledger_events():
    events = []
    if EVIDENCE.is_file():
        for line in EVIDENCE.read_text(encoding="utf-8").splitlines():
            if line.strip():
                events.append(json.loads(line))
    return events


def events_for(events, texture, digest):
    return [{"stage": e["stage"], "time": e["time"], "note": e.get("note", "")[:120]}
            for e in events if e.get("textures", {}).get(texture) == digest]


def freeze_version(source, target):
    """FREEZE for a file that may legitimately change under one name (an edition patched in place, as Test 8 was): a
    later different version is kept beside the first, named by its content hash, instead of being refused."""
    target = Path(target)
    if target.exists() and sha256(target) != sha256(source):
        target = target.with_name(f"{target.stem}-{sha256(source)[:8]}{target.suffix}")
    return freeze(source, target)


def render(path, target, scale=8, limit=512):
    """PATH composited over each test background side by side, enlarged without smoothing: what is see-through, not
    what should be."""
    image = Image.open(path).convert("RGBA")
    factor = max(1, min(scale, limit // max(image.size)))
    big = image.resize((image.width * factor, image.height * factor), Image.NEAREST)
    strip = Image.new("RGB", (len(BACKGROUNDS) * (big.width + 8), big.height), (40, 40, 40))
    for n, (_name, colour) in enumerate(BACKGROUNDS):
        if colour is None:
            ground = Image.new("RGBA", big.size, (255, 255, 255, 255))
            cell = max(4, factor * 2)
            for y in range(0, big.height, cell):
                for x in range((y // cell % 2) * cell, big.width, 2 * cell):
                    ground.paste((160, 160, 160, 255), (x, y, x + cell, y + cell))
        else:
            ground = Image.new("RGBA", big.size, colour + (255,))
        ground.alpha_composite(big)
        strip.paste(ground.convert("RGB"), (n * (big.width + 8), 0))
    return save_frozen(strip, target)


def unblackened(library, sources, texture, size=64):
    """TEXTURE's live master as the pack wrote it before clear texels were blackened (Dec 25): recreated, not kept."""
    record = json.loads(library.master_path(texture).with_suffix(".json").read_text(encoding="utf-8"))
    source = sources.image(texture)
    return cc.edition(Image.open(library.master_path(texture)), record, source.width * size // 16, source)


def preserve(case, library, sources, out, events, packs):
    entries, notes = [], []
    base = out / case["id"]
    for texture in case.get("textures", []):
        stem = texture.replace(":", "/")
        if sources.has(texture):
            game = sources.image(texture)
            target = save_frozen(game.convert("RGBA"), base / stem / "game.png")
            entries.append({"case": case["id"], "texture": texture, "label": "game", "kind": "game art",
                            "file": target.relative_to(out).as_posix(), "sha256": sha256(target)})
        for label, path, record, replaced in versions(library, texture):
            target = freeze(path, base / stem / f"{label}.png")
            digest = sha256(target)
            entries.append({"case": case["id"], "texture": texture, "label": label, "kind": "painting",
                            "file": target.relative_to(out).as_posix(), "sha256": digest,
                            "source": path.relative_to(library.root).as_posix(), "replaced_at": replaced,
                            "saved": record.get("saved"), "job": record.get("job"),
                            "repairs": [r.get("name") or r.get("spec") or r.get("job", "")[:12] for r in record.get("repairs", [])],
                            "ledger": events_for(events, texture, digest)})
        if case.get("recreate") == "unblackened" and library.master_path(texture).is_file():
            target = save_frozen(unblackened(library, sources, texture), base / stem / "recreated-unblackened.png")
            entries.append({"case": case["id"], "texture": texture, "label": "recreated-unblackened",
                            "kind": "packed (recreated)", "recreated": True, "file": target.relative_to(out).as_posix(),
                            "sha256": sha256(target),
                            "note": "the live master packed without blackening clear texels, as packs were before the "
                                    "fix; the shipped defective file was not kept"})
    for texture in case.get("textures", []) + case.get("packed", []):
        if "@" in texture or not sources.has(texture):
            continue
        stem = texture.replace(":", "/")
        for edition in case.get("editions", []):
            path = library.root / "editions" / edition / cc.Sources.entry(texture)
            if not path.is_file():
                continue
            target = freeze_version(path, base / stem / f"packed-{edition}.png")
            label = target.stem  # packed-<edition>, or packed-<edition>-<hash> for a later patch of the same edition
            entries.append({"case": case["id"], "texture": texture, "label": label, "kind": "packed",
                            "file": target.relative_to(out).as_posix(), "sha256": sha256(target),
                            "pack": packs.get(edition)})
            if case.get("alpha"):
                strip = render(target, base / stem / f"render-{label[len('packed-'):]}.png")
                entries.append({"case": case["id"], "texture": texture, "label": f"render-{label[len('packed-'):]}",
                                "kind": "background render", "file": strip.relative_to(out).as_posix(),
                                "sha256": sha256(strip), "backgrounds": [name for name, _ in BACKGROUNDS]})
        for label, folder in case.get("candidates", {}).items():
            path = Path(folder) / cc.Sources.entry(texture)
            if not path.is_file():
                continue
            target = freeze(path, base / stem / f"candidate-{label}.png")
            entries.append({"case": case["id"], "texture": texture, "label": f"candidate-{label}",
                            "kind": "packed candidate", "file": target.relative_to(out).as_posix(),
                            "sha256": sha256(target), "built_from": folder})
            if case.get("alpha"):
                strip = render(target, base / stem / f"render-candidate-{label}.png")
                entries.append({"case": case["id"], "texture": texture, "label": f"render-candidate-{label}",
                                "kind": "background render", "file": strip.relative_to(out).as_posix(),
                                "sha256": sha256(strip), "backgrounds": [name for name, _ in BACKGROUNDS]})
    for capture in case.get("captures", []):
        folder = MCBOTTY / capture["dir"]
        if not folder.is_dir():
            notes.append(f"missing capture folder {capture['dir']}")
            continue
        for path in sorted(folder.glob(capture.get("glob", "*"))):
            if path.suffix not in (".png", ".json", ".jsonl"):
                continue
            target = freeze(path, out / "captures" / capture["dir"] / path.name)
            entry = {"case": case["id"], "label": f"{capture['dir']}/{path.name}", "kind": "mcbotty capture",
                     "file": target.relative_to(out).as_posix(), "sha256": sha256(target),
                     "pack": capture.get("pack"), "stage": capture.get("stage")}
            meta = path.with_suffix(".json")
            if path.suffix == ".png" and meta.is_file():
                data = json.loads(meta.read_text(encoding="utf-8"))
                entry.update(view=data.get("step"), wall=data.get("wall"),
                             window=f"{data.get('window', {}).get('width')}x{data.get('window', {}).get('height')}")
            if path.suffix == ".png":
                entries.append(entry)
    for external in case.get("external", []):
        target = out / case["id"] / "external" / Path(external["path"]).name
        if not target.exists():
            data = subprocess.run(["git", "show", f"{external['ref']}:{external['path']}"], cwd=ROOT,
                                  capture_output=True, check=False).stdout
            if not data:
                notes.append(f"could not read {external['ref']}:{external['path']}")
                continue
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(data)
            os.chmod(target, stat.S_IREAD | stat.S_IRGRP | stat.S_IROTH)
        entries.append({"case": case["id"], "label": external["path"], "kind": "external evidence",
                        "file": target.relative_to(out).as_posix(), "sha256": sha256(target),
                        "ref": external["ref"], "note": external.get("note", "")})
    return entries, notes


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = parser.add_subparsers(dest="cmd", required=True)
    p = sub.add_parser("preserve")
    p.add_argument("--case", action="append", help="only these case ids")
    args = parser.parse_args(argv)
    spec = json.loads(CASES.read_text(encoding="utf-8"))
    library, sources = canvas.Library(), cc.Sources()
    out = library.root / "benchmark" / spec["set"]
    out.mkdir(parents=True, exist_ok=True)
    packs = {}
    for name, path in spec.get("packs", {}).items():
        if Path(path).is_file():
            target = freeze(path, out / "packs" / Path(path).name)
            packs[name] = {"zip": target.relative_to(out).as_posix(), "sha256": sha256(target)}
    events = ledger_events()
    manifest_path = out / "manifest.json"
    manifest = json.loads(manifest_path.read_text(encoding="utf-8")) if manifest_path.is_file() else {"entries": []}
    keep = [e for e in manifest["entries"] if args.case and e["case"] not in args.case]
    gaps = {k: v for k, v in manifest.get("gaps", {}).items() if args.case and k not in args.case}
    for case in spec["cases"]:
        if args.case and case["id"] not in args.case:
            continue
        entries, notes = preserve(case, library, sources, out, events, packs)
        keep.extend(entries)
        gaps[case["id"]] = case.get("gaps", []) + notes
        print(f"{case['id']}: {len(entries)} files")
    manifest = {"set": spec["set"], "updated": time.strftime("%Y-%m-%dT%H:%M:%S"), "root": str(out),
                "packs": packs, "entries": keep, "gaps": gaps,
                "labels": "labels.json in the private folder (expected findings, kept from reviewers)"}
    manifest_path.write_text(json.dumps(manifest, indent=1) + "\n", encoding="utf-8")
    PUBLIC.parent.mkdir(parents=True, exist_ok=True)
    PUBLIC.write_text(json.dumps(dict(manifest, root="private library: benchmark/" + spec["set"]), indent=1) + "\n",
                      encoding="utf-8", newline="\n")
    print(f"{len(keep)} entries in {manifest_path}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
