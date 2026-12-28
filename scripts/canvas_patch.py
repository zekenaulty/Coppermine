"""Build a new resource pack or a small overlay from a baseline ZIP and a selective pack folder."""

import argparse
from hashlib import sha256
from io import BytesIO
import json
import os
from pathlib import Path
import re
import stat
import subprocess
from tempfile import TemporaryDirectory
from zipfile import BadZipFile, ZIP_DEFLATED, ZipFile, ZipInfo

from PIL import Image

from canvas_build import check_animation

HEADER = "pack.mcmeta"


def checked_names(names):
    """File entries only, with unambiguous paths on disk and in Info-ZIP's line input."""
    files = set()
    folded = set()
    for name in names:
        if (not re.fullmatch(r"[a-zA-Z0-9_][a-zA-Z0-9_./-]*", name)
                or any(not part or part.endswith(".") for part in name.split("/"))):
            raise ValueError(f"Unsafe path {name!r}")
        if name.lower() in folded:
            raise ValueError(f"Duplicate path {name}")
        folded.add(name.lower())
        files.add(name)
    for name in folded:
        parts = name.split("/")
        if any("/".join(parts[:i]) in folded for i in range(1, len(parts))):
            raise ValueError(f"File used as a directory in {name}")
    return files


def entries(pack):
    for item in pack.infolist():
        if item.filename != item.orig_filename or stat.S_ISLNK(item.external_attr >> 16):
            raise ValueError(f"Unsafe ZIP entry {item.orig_filename!r}")
    return checked_names(pack.namelist())


def read_selection(folder):
    def linked(path):
        return path.is_symlink() or (hasattr(path, "is_junction") and path.is_junction())

    if linked(folder) or not folder.is_dir():
        raise ValueError("Use a fresh selective pack folder")
    files = {}
    for path in folder.rglob("*"):
        if linked(path) or not (path.is_file() or path.is_dir()):
            raise ValueError(f"Unexpected file or link {path}")
        if path.is_file():
            files[path.relative_to(folder).as_posix()] = path.read_bytes()
    checked_names(files)
    return files


def plan(base, selected, expect, remove, overlay):
    old = entries(base)
    if HEADER not in old or selected.get(HEADER) != base.read(HEADER):
        raise ValueError("Missing or different pack.mcmeta. Check edition name and size.")
    header = json.loads(selected[HEADER])
    pack = header.get("pack") if isinstance(header, dict) else None
    if not isinstance(pack, dict) or type(pack.get("pack_format")) is not int or "description" not in pack:
        raise ValueError("Invalid pack.mcmeta")
    if overlay and set(header) != {"pack"}:
        raise ValueError("Use a simple pack.mcmeta without filters or other pack-wide rules")

    touched = checked_names([*expect, *remove])
    if not touched or any(not re.fullmatch(r"assets/[a-z0-9_.-]+/[a-z0-9_./-]+", n) for n in touched):
        raise ValueError("List exact assets/ paths to change or remove")
    expect, remove = set(expect), set(remove)
    if overlay and remove:
        raise ValueError("An overlay cannot remove lower pack entries")
    if invalid := (remove - old) | remove.intersection(selected):
        raise ValueError(f"Removal must exist only in the baseline: {sorted(invalid)}")

    # A timing edit can leave the PNG identical. A new PNG may still need its old timing.
    resources = {n.removesuffix(".mcmeta") for n in touched}
    group = resources | {n + ".mcmeta" for n in resources}
    if extras := selected.keys() - group - {HEADER}:
        raise ValueError(f"Unrelated selective output: {sorted(extras)}")
    actual = {n for n in selected if n not in old or selected[n] != base.read(n)}
    if actual != expect:
        raise ValueError(f"Missing or unchanged: {sorted(expect - actual)}. "
                         f"Unexpected changes: {sorted(actual - expect)}")
    final = checked_names((old - remove) | expect)
    for name in resources:
        meta = name + ".mcmeta"
        if meta in final and name not in final:
            raise ValueError(f"Orphaned metadata. Remove {meta} too.")
        if name in expect and meta in final and meta not in selected:
            raise ValueError(f"Supply {meta} or explicitly remove it")
        if meta in selected and not isinstance(json.loads(selected[meta]), dict):
            raise ValueError(f"Invalid resource metadata {meta}")
    if overlay:
        return (final & group) | {HEADER}
    return final


def copy_compressed_entries(baseline, pending, keep):
    """Copy retained members into a new private archive. Never update the input ZIP."""
    env = {k: v for k, v in os.environ.items() if k.upper() not in ("ZIP", "ZIPOPT")}
    subprocess.run(["zip", "-U", "-nw", "-q", "-@", baseline.resolve(), "--out", pending.resolve()],
                   input="".join(n + "\n" for n in sorted(keep)).encode("ascii"), env=env, check=True)


def check_sprites(result, names, edits):
    """Verify changed sprites against the timing that will ship, including a metadata-only edit."""
    sprites = {path.removesuffix(".mcmeta") for path in edits}
    for path in sorted(sprites):
        if not path.endswith(".png") or path not in names:
            continue
        with Image.open(BytesIO(result.read(path)), formats=["PNG"]) as image:
            image.verify()
        meta = path + ".mcmeta"
        if meta not in names:
            continue
        data = json.loads(result.read(meta))
        if "animation" not in data:
            continue
        timing = data["animation"]
        if (not isinstance(timing, dict) or not isinstance(timing.get("frames", []), list)
                or not isinstance(timing.get("interpolate", False), bool)
                or any(isinstance(step, dict) and "index" not in step for step in timing.get("frames", []))):
            raise ValueError(f"Invalid animation metadata in {meta}")
        check_animation(result, meta, timing)


def build(baseline, folder, output, expect=(), remove=(), *, overlay=False, copy_compressed=False):
    if output.exists() or output.is_symlink():
        raise FileExistsError(output)
    if output.resolve().is_relative_to(folder.resolve()):
        raise ValueError("Write the ZIP outside the selective folder")
    if overlay and copy_compressed:
        raise ValueError("Compressed copying applies only to a patched edition")

    selected = read_selection(folder)
    with ZipFile(baseline) as base, TemporaryDirectory(dir=output.parent) as work:
        names = plan(base, selected, expect, remove, overlay)
        pending = Path(work) / "pack.zip"
        copied = names - set(expect) if copy_compressed else set()
        if copied:
            copy_compressed_entries(baseline, pending, copied)
        hashes = {}
        with ZipFile(pending, "a" if copied else "x") as dest:
            for name in sorted(names):
                data = selected[name] if name in selected else base.read(name)
                hashes[name] = sha256(data).hexdigest()
                if name not in copied:
                    info = ZipInfo(name)
                    info.create_system = 3
                    dest.writestr(info, data, compress_type=ZIP_DEFLATED)

        with ZipFile(pending) as result:
            if entries(result) != names:
                raise ValueError("Output entry list differs from the plan")
            check_sprites(result, names, set(expect) | set(remove))
            for name in names:
                if sha256(result.read(name)).hexdigest() != hashes[name]:
                    raise ValueError(f"Output differs from planned bytes for {name}")

        # Publish only the verified file, atomically failing if another writer got there first.
        os.link(pending, output)
        return hashes


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("baseline", type=Path)
    parser.add_argument("folder", type=Path, help="fresh pack --only output")
    parser.add_argument("output", type=Path, help="new ZIP outside the input folder")
    parser.add_argument("--expect", action="extend", nargs="+", default=[], help="all changed or added asset paths")
    parser.add_argument("--remove", action="extend", nargs="+", default=[], help="retire these baseline paths")
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--overlay", action="store_true", help="only changed resources and their metadata")
    mode.add_argument("--copy-compressed", action="store_true", help="use Info-ZIP to copy unchanged compressed entries")
    args = parser.parse_args()
    try:
        hashes = build(**vars(args))
    except (ValueError, OSError, SyntaxError, BadZipFile, subprocess.CalledProcessError) as error:
        parser.error(str(error))
    print(f"Verified {len(hashes)} entries in {args.output}")
