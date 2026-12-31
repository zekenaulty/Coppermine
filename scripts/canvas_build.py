"""Read-only Actions job for #668. Build a reviewed Copper & Canvas recipe on Linux.

The pinned packer and audit run only in this job, never in the publisher.
Use an empty output directory, a standalone art checkout and a clean pipeline checkout.
"""
import argparse
import hashlib
import io
import json
import os
from pathlib import Path
import platform
import shutil
import subprocess
import sys
from tempfile import TemporaryDirectory
import time
import zipfile
import zlib

from canvas_publish import approvals, check_approved_members, vanilla_font

# Mojang 1.21.1 client object and independent hash of the verified download.
CLIENT_URL = "https://piston-data.mojang.com/v1/objects/30c73b1c5da787909b2f73340419fdf13b9def88/client.jar"
CLIENT_SHA256 = "499f6897d1837516680f3114072d8106e11c9adcd933fe5cf051b551089b0c99"
LICENSES = ("licenses/FONTS.md", "licenses/NotoSerif-LICENSE.txt", "licenses/ZillaSlab-OFL.txt")
FONTS = ("NotoSerif-Bold.ttf", "ZillaSlab-Bold.ttf")
SIZES = (16, 32, 64, 128)


def require(condition, message):
    if not condition:
        raise ValueError(message)


def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def read(path):
    return json.loads(path.read_text(encoding="utf-8-sig"))


def check_checkout(folder, revision):
    def git(*args):
        return subprocess.check_output(["git", "-C", folder, *args], text=True).strip()

    require(git("rev-parse", "HEAD") == revision, f"Wrong revision in {folder}")
    require(not git("status", "--porcelain"), f"Dirty checkout in {folder}")


def check_inventory(art, recipe):
    # check-tree reads the last inventory by filename. Never let that silently
    # select a different snapshot from the one requested by the maintainer.
    inventories = sorted((art / "manifest").glob("snapshot-*.json"))
    require(inventories and inventories[-1] == art / recipe["inventory"], "Wrong snapshot inventory")
    manifest = read(inventories[-1])
    rows = sorted(manifest["files"], key=lambda row: row["path"])
    names = {row["path"] for row in rows}
    require(len(names) == len(rows), "Duplicate inventory path")
    require(all(f"fonts/{font}" in names for font in FONTS), "Missing font record")
    identity = "".join(f"{row['path']}\t{row['sha256']}\n" for row in rows)
    require(hashlib.sha256(identity.encode()).hexdigest() == manifest["snapshot_id"] == recipe["snapshot_id"],
            "Snapshot ID does not match the inventory and recipe")
    ledger = approvals(recipe)
    if ledger is not None:
        pins = {row["path"]: row["sha256"] for row in rows}
        for name, expected in ledger["sources"].items():
            path = art / name
            require(pins.get(name) == expected and path.is_file() and not path.is_symlink()
                    and digest(path) == expected, f"Missing or stale approved artwork in snapshot: {name}")
        print(f"Verified {len(ledger['sources'])} approved source files", flush=True)


def prepare(recipe, pipeline, art, home):
    require(recipe["minecraft"] == "1.21.1", "Unsupported client")
    require(recipe["editions"] and all(type(n) is int and n in SIZES for n in recipe["editions"]),
            "Unsupported edition")
    check_checkout(pipeline, recipe["pipeline"])
    check_checkout(art, recipe["artwork"])
    check_inventory(art, recipe)
    lock = read(pipeline / "pack.lock.json")
    for key in ("minecraft", "neoforge"):
        require(lock[key] == recipe[key], f"Wrong {key} in pack.lock.json")
    require(digest(pipeline / "coppermine/mods.lock.json") == recipe["lock_sha256"], "Wrong mod lock")

    # The legacy packer checks WINDIR/Fonts before any host-wide font paths.
    # Its game resource reader uses the home-relative NeoForm cache.
    env = {k: os.environ[k] for k in ("PATH", "LANG", "LD_LIBRARY_PATH", "SSL_CERT_FILE") if k in os.environ}
    env.update(HOME=str(home), WINDIR=str(home), COPPER_CANVAS=str(art),
               OPENBLAS_NUM_THREADS="1", PYTHONHASHSEED="0", PYTHONUNBUFFERED="1")

    def run(script, *args, capture=False):
        return subprocess.run([sys.executable, f"scripts/{script}.py", *args], cwd=pipeline, env=env,
                              text=True, check=True, stdout=subprocess.PIPE if capture else None).stdout

    run("canvas_assets", "check-tree", art)
    (home / "Fonts").mkdir()
    for face in FONTS:
        shutil.copyfile(art / "fonts" / face, home / "Fonts" / face)
    client = home / ".gradle/caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar"
    client.parent.mkdir(parents=True)
    if cached := os.getenv("CANVAS_CLIENT_JAR"):
        shutil.copyfile(cached, client)
    else:
        subprocess.run(["curl", "--fail", "--silent", "--show-error", "--retry", "3", "--max-time", "180",
                        "--output", client, CLIENT_URL], check=True)
    require(digest(client) == CLIENT_SHA256, "Minecraft client checksum mismatch")
    cache = pipeline / ".local/mod-cache/coppermine"
    run("guidance", "sync", "--mods-dir", cache)
    run("guidance", "verify", "--mods-dir", cache)  # strict mode also rejects stale extra JARs
    env["COPPERMINE_OFFLINE"] = "1"
    return run


TRIAL_ICON = "assets/minecraft/textures/gui/sprites/icon/trial_available.png"


def vanilla_fallbacks(folder):
    """Legacy packer classifies this Realms icon as 'keep' but can emit only its first frame."""
    from PIL import Image

    image = folder / TRIAL_ICON
    meta = folder / (TRIAL_ICON + ".mcmeta")
    frames = [{"index": i, "time": 2 if i else 10} for i in range(6)]
    if image.exists() and meta.exists() and read(meta) == {"animation": {"frames": frames}}:
        with Image.open(image) as icon:
            single = icon.width == icon.height
        if single:
            # These paths are in the new disposable edition, never the input library.
            image.unlink()
            meta.unlink()
            print(f"Using the game's six-frame animation for {TRIAL_ICON} (only one frame generated)")
            return [TRIAL_ICON]
    return []


def check_animation(archive, name, animation):
    from PIL import Image

    with Image.open(io.BytesIO(archive.read(name.removesuffix(".mcmeta")))) as image:
        w, h = image.size
    default = min(w, h)
    fw = animation.get("width", w if "height" in animation else default)
    fh = animation.get("height", h if "width" in animation else default)
    require(all(type(n) is int and n > 0 for n in (fw, fh, animation.get("frametime", 1)))
            and w % fw == h % fh == 0, f"Invalid animation geometry or timing in {name}")
    count = (w // fw) * (h // fh)
    for frame in animation.get("frames", []):
        if isinstance(frame, dict):
            duration = frame.get("time", 1)
            require(type(duration) is int and duration > 0, f"Invalid frame duration in {name}")
            frame = frame["index"]
        require(type(frame) is int and 0 <= frame < count, f"Invalid frame in {name}")


def inspect_zip(path, *, size=None):
    entries = {}
    with zipfile.ZipFile(path) as archive:
        for item in archive.infolist():
            name = item.filename
            require(name not in entries and "\\" not in name and ":" not in name
                    and not {"", ".", ".."}.intersection(name.split("/")), f"Duplicate or unsafe ZIP path {name}")
            data = archive.read(item)  # reads to EOF to verify CRC
            entries[name] = hashlib.sha256(data).hexdigest()
            if name in LICENSES:
                require(data.strip(), f"Empty notice {name}")
            if name.endswith(".png.mcmeta"):
                meta = json.loads(data)
                if "animation" in meta:
                    check_animation(archive, name, meta["animation"])
        if not vanilla_font(entries, size):
            require(set(LICENSES) <= entries.keys(), "Missing font licences")
        require(json.loads(archive.read("pack.mcmeta"))["pack"]["pack_format"] == 34, "Unexpected pack format")
        for namespace in ("coppermine", "minecraft", "create"):
            require(any(n.startswith(f"assets/{namespace}/textures/") and n.endswith(".png") for n in entries),
                    f"Missing {namespace} textures")
    return entries


def package(folder, target, *, size=None):
    # Set metadata once instead of recompressing the packer's timestamped ZIP.
    expected = {}
    with zipfile.ZipFile(target, "x", zipfile.ZIP_DEFLATED) as archive:
        for source in sorted(folder.rglob("*")):
            require(not source.is_symlink(), f"Unexpected symlink {source}")
            if not source.is_file():
                continue
            name = source.relative_to(folder).as_posix()
            require(name.startswith(("assets/", "licenses/")) or name in ("cutouts.json", "pack.mcmeta"),
                    f"Unexpected file {name}")
            require(source.suffix.lower() not in (".jar", ".zip", ".ttf", ".otf"), f"Forbidden file {name}")
            data = source.read_bytes()
            expected[name] = hashlib.sha256(data).hexdigest()
            archive.writestr(zipfile.ZipInfo(name), data, compress_type=zipfile.ZIP_DEFLATED)
    require(target.stat().st_size < 2 * 1024**3, "ZIP exceeds GitHub release asset limit")
    actual = inspect_zip(target, size=size)
    require(actual == expected, "ZIP does not match the generated edition")
    return actual


def edition(run, recipe, size, output, work):
    name = f"{recipe['channel']} {recipe['version']}"
    path = output / f"Copper-and-Canvas-{size}x-{recipe['version']}.zip"
    folder = work / "pack"
    log = run("copper_canvas", "pack", folder, "--size", str(size), "--name", name, capture=True)
    print(log, flush=True)
    require("GUI atlas: every sprite fits" in log.splitlines(), "Missing or failed GUI atlas check")
    fallbacks = vanilla_fallbacks(folder)
    entries = package(folder, path, size=size)
    inclusion = check_approved_members(recipe, size, entries)
    if vanilla_font(entries, size):
        fallbacks.append("assets/minecraft/font/include/default.json")
    audit = work / "audit.json"
    run("copper_canvas", "audit", folder, "--zip", path, "--json", audit)
    report = read(audit)
    require(report["skips"]["total"] == sum(n.endswith(".png") for n in entries), "Incomplete PNG audit")
    summary = {k: report[k] for k in ("targets", "kits", "masters")}
    if inclusion is not None:
        summary["approved"] = inclusion
        print(f"{size}x approved: {len(inclusion['included'])} included, "
              f"{len(inclusion['inherited'])} inherited", flush=True)
    summary.update(vanilla_fallbacks=fallbacks, png_count=report["skips"]["total"], gui_atlas="ok")
    return dict(size=size, filename=path.name, bytes=path.stat().st_size, sha256=digest(path),
                entries=entries, audit=summary)


def build(recipe, pipeline, art, output):
    import numpy
    from PIL import __version__ as pillow_version

    output.mkdir(parents=True, exist_ok=True)
    require(not any(output.iterdir()), "Use an empty output folder")
    report = {k: recipe[k] for k in ("version", "channel", "pipeline", "artwork", "snapshot_id",
                                      "lock_sha256", "minecraft", "neoforge")}
    report.update(schema=1, editions=[], toolchain=dict(python=platform.python_version(), numpy=numpy.__version__,
                  pillow=pillow_version, zlib=zlib.ZLIB_RUNTIME_VERSION, client_sha256=CLIENT_SHA256))
    with TemporaryDirectory() as home:
        run = prepare(recipe, pipeline, art, Path(home))
        for size in recipe["editions"]:
            start = time.monotonic()
            with TemporaryDirectory() as work:
                report["editions"].append(edition(run, recipe, size, output, Path(work)))
                # Use the pinned pipeline's catalogue. Historical pipelines predate the gallery.
                if (pipeline / "scripts/canvas_gallery.py").is_file():
                    run("canvas_gallery", output.resolve() / report["editions"][-1]["filename"], str(size))
                print(f"{size}x completed in {time.monotonic() - start:.1f}s, "
                      f"{shutil.disk_usage(output).free} bytes free", flush=True)
    (output / "build-report.json").write_text(json.dumps(report, sort_keys=True, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for flag in ("manifest", "pipeline", "art", "output"):
        parser.add_argument("--" + flag, type=Path, required=True)
    args = parser.parse_args()
    build(read(args.manifest), args.pipeline.resolve(), args.art.resolve(), args.output.resolve())
