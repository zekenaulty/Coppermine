"""Author a single Underworks review draft. Only the explicit generate command can use the network."""
import argparse
import gzip
from hashlib import sha256
import json
from pathlib import Path
from zipfile import ZIP_STORED, ZipFile, ZipInfo

from authoring_io import load, unique_keys
from underworks.contract import packet
from underworks.preview import render
from underworks.proof import compile_room
from underworks.provider import MODELS, generate, write_json


def read(path, limit):
    with path.open("rb") as source:
        data = source.read(limit + 1)
    if len(data) > limit:
        raise ValueError(f"{path.name} exceeds {limit} bytes")
    return data.decode("utf-8-sig")


def emit(folder, plan, compiled):
    template, room, checks = compiled
    raw = template.encode()
    digest = sha256(raw).hexdigest()
    payload = gzip.compress(raw, mtime=0)
    slug = plan["slug"] + "_" + digest[:8]
    name = "underworks_drafts/v1/" + slug
    preview = render(plan, template, room, checks)
    write_json(folder / "blueprint.json", plan)
    write_json(folder / "encounter.json", room)
    (folder / "room.nbt").write_bytes(payload)
    (folder / "preview.html").write_text(preview, encoding="utf-8")
    write_json(folder / "checks.json", dict(checks, template="coppermine:"+name, structure_sha256=digest,
                                            status="candidate", native_rehearsal="pending"))
    # Only two entries. No worldgen pools, functions, overrides of shipped rooms, or model-supplied NBT.
    pack = {"pack": {"pack_format": 48, "description": "Underworks rehearsal | " + plan["title"]}}
    with ZipFile(folder / (slug+".zip"), "x", compression=ZIP_STORED) as archive:
        archive.writestr(ZipInfo("pack.mcmeta"), json.dumps(pack))
        archive.writestr(ZipInfo("data/coppermine/structure/" + name + ".nbt"), payload)
    return "coppermine:" + name


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(required=True, dest="command")
    for kind, title in [("prompt", "Export a self-contained brief and schema for another author"),
                        ("build", "Check a local blueprint and create a fresh review folder"),
                        ("generate", "Spend API usage to author a single candidate and build it")]:
        sub = commands.add_parser(kind, help=title, allow_abbrev=False)
        if kind == "build":
            sub.add_argument("blueprint", type=Path)
        else:
            sub.add_argument("--brief", required=True, type=Path)
            sub.add_argument("--revise", type=Path, help="Prior blueprint JSON. The brief becomes playtest feedback.")
        if kind == "generate":
            sub.add_argument("--allow-paid", action="store_true", help="Confirm separately authorized spending")
            sub.add_argument("--model", choices=MODELS, required=True)
            sub.add_argument("--repairs", type=int, choices=[0, 1], default=0,
                             help="Allow one extra call only for a rejected completed draft")
        sub.add_argument("--out", required=True, type=Path, help="New file for prompt, new directory otherwise")
    args = parser.parse_args(argv)
    try:
        previous = (load(args.revise, 32768)
                    if getattr(args, "revise", None) else None)
        if getattr(args, "revise", None) and not isinstance(previous, dict):
            raise ValueError("--revise requires a previous blueprint object")
        if args.command == "prompt":
            text = packet(read(args.brief, 6000), previous)
            args.out.parent.mkdir(parents=True, exist_ok=True)
            with args.out.open("x", encoding="utf-8") as out:
                out.write(text)
            return
        if args.command == "build":
            plan = load(args.blueprint, 32768)
            compiled = compile_room(plan)
            args.out.mkdir(parents=True, exist_ok=False)
        else:
            plan, compiled = generate(read(args.brief, 6000), args.model, args.repairs, args.out, compile_room,
                                      previous=previous, allow_paid=args.allow_paid)
        draft = emit(args.out, plan, compiled)
        print(f"Review candidate: {plan['title']}\n{args.out.resolve() / 'preview.html'}")
        print(f"After enabling the ZIP in a QA world: /coppermine qa dungeons\n/coppermine qa goto {draft}")
    except (ValueError, RuntimeError, OSError, RecursionError) as exc:
        parser.exit(1, f"Studio stopped: {exc}\n")


if __name__ == "__main__":
    main()
