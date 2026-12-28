"""Offline preflight for a clockwork armor icon overlay. No pack or art is written.

Model the front face as alpha >= 128 cutouts with a multiplied layer1 tint.
The 16px probe tries every integer nearest-sample origin at a fixed stride.
It cannot predict filtering, depth, lighting or legibility in the client.
"""
import argparse
from collections import Counter
from dataclasses import dataclass, field
from hashlib import sha256
from io import BytesIO
from itertools import product
import json
from pathlib import Path
import re
import stat
from zipfile import BadZipFile, ZipFile
import zlib

import numpy as np
from PIL import Image

RESOURCES = Path(__file__).resolve().parents[2] / "coppermine/src/main/resources"
PIECES = ("helmet", "chestplate", "leggings", "boots")
FITTINGS = ("laminate", "lining", "damper")
BASES = tuple(f"base_{tier}" for tier in range(5))
MARKS = tuple(f"{kind}_{n}" for kind in FITTINGS for n in (1, 2, 3)) + ("worn",)
LAYERS = BASES + tuple(base + "_metal" for base in BASES) + MARKS
FILES = {f"assets/coppermine/textures/item/armor/{p}/{k}.png": (p, k) for p in PIECES for k in LAYERS}
SIZES = (16, 32, 64, 128)


def registration(resources=RESOURCES):
    """Check the loader, its child layer slots and their original texture providers."""
    models = resources / "assets/coppermine/models/item"

    def check(name, **fields):
        path = models / (name + ".json")
        if json.loads(path.read_bytes()) != {"parent": "minecraft:item/generated", **fields}:
            raise ValueError(f"{name}.json must register {fields} on minecraft:item/generated")

    for piece in PIECES:
        folder = f"armor/{piece}/"
        prefix = "coppermine:item/" + folder
        check("clockwork_" + piece, piece=piece, loader="coppermine:clockwork_armor",
              textures={"particle": prefix + "base_0"})
        for part in BASES + MARKS:
            slots = {"layer0": prefix + part}
            if part in BASES:
                slots["layer1"] = prefix + part + "_metal"
            check(folder + part, textures=slots)
    for path in FILES:
        if not (resources / path).is_file():
            raise ValueError(f"missing registered texture {path}")


def core_tints(resources=RESOURCES):
    path = resources / "data/coppermine/data_maps/item/omni_material.json"
    cores = {}
    for item, entry in json.loads(path.read_bytes())["values"].items():
        if "core" in entry:
            name, tier = entry["material"], entry["core"]["tier"]
            tint = entry.get("color", "#d8d8d8")
            if not isinstance(tint, str) or not re.fullmatch(r"#?[0-9A-Fa-f]{1,6}", tint):
                raise ValueError(f"invalid core tint for {item}")
            color = int(tint.removeprefix("#"), 16).to_bytes(3, "big")
            if not isinstance(name, str) or not name or name in cores or type(tier) is not int or not 0 <= tier <= 6:
                raise ValueError(f"check core material, tier and tint for {item}")
            cores[name] = (tier, tuple(color))
    if "copper" not in cores or cores["copper"][0] != 0:
        raise ValueError("missing starting copper core")
    return cores


def cutout(raw, name, size):
    try:
        with Image.open(BytesIO(raw), formats=["PNG"]) as image:
            width, height = image.size
            if image.is_animated or width not in SIZES or width != height or size not in (None, width):
                raise ValueError(f"expected static square PNG of size {size or SIZES}, got {width}x{height}")
            image.verify()
        with Image.open(BytesIO(raw), formats=["PNG"]) as image:
            rgba = np.array(image.convert("RGBA"))
    except (OSError, ValueError, SyntaxError, Image.DecompressionBombError) as exc:
        raise ValueError(f"{name} invalid PNG ({exc})") from exc
    visible = rgba[:, :, 3] >= 128
    if not visible.any() or visible.all():
        raise ValueError(f"{name} empty or fully opaque at alpha 128")
    # Ignore RGB under transparent pixels. One uint32 per texel allows exact comparisons.
    rgba[~visible] = 0
    rgba[visible, 3] = 255
    return rgba.view(np.uint32).reshape(width, width)


def read_overlay(path, size=None):
    layers = {piece: {} for piece in PIECES}
    with ZipFile(path) as pack:
        names = Counter(pack.namelist())
        expected = set(FILES) | {"pack.mcmeta"}
        missing, extra = expected - names.keys(), names.keys() - expected
        duplicates = [name for name, count in names.items() if count > 1]
        if missing or extra or duplicates:
            problems = [f"{kind} ({len(names)}) {sorted(names)[:3]}" for kind, names in
                        (("missing", missing), ("extra", extra), ("duplicate", duplicates)) if names]
            raise ValueError("expected only 80 icon PNGs and pack.mcmeta, " + ", ".join(problems))
        for info in pack.infolist():
            if (info.orig_filename != info.filename
                    or stat.S_IFMT(info.external_attr >> 16) not in (0, stat.S_IFREG)
                    or info.file_size > 4 * 1024 * 1024):
                raise ValueError(f"invalid or oversized overlay entry {info.orig_filename!r}")
        try:
            meta = json.loads(pack.read("pack.mcmeta"))
        except ValueError as exc:
            raise ValueError(f"invalid pack.mcmeta ({exc})") from exc
        header = meta.get("pack") if isinstance(meta, dict) else None
        if (not isinstance(header, dict) or set(meta) != {"pack"}
                or type(header.get("pack_format")) is not int or header["pack_format"] != 34
                or not isinstance(header.get("description"), (str, list, dict)) or not header["description"]):
            raise ValueError("expected pack.mcmeta with pack format 34 and a description")
        for name, (piece, part) in FILES.items():
            layer = cutout(pack.read(name), name, size)
            size = layer.shape[0]
            layers[piece][part] = layer
    return layers


def selections(tier):
    # EquipmentProgress: one slot plus one per visual tier, up to three per fitting.
    for counts in product(range(4), repeat=3):
        if sum(counts) <= tier + 1:
            for worn in (0, 1):
                yield counts + (worn,)


def tint(metal, rgb):
    rgba = metal.view(np.uint8).reshape(*metal.shape, 4).copy()
    rgba[:, :, :3] = (rgba[:, :, :3] * np.array(rgb, dtype=np.uint16) + 127) // 255
    return rgba.view(np.uint32).reshape(metal.shape)


@dataclass
class Report:
    selections: int = 0
    states: int = 0
    changes: int = 0
    unchanged: int = 0
    hidden: int = 0
    faint: int = 0
    pairs: int = 0
    sampled_pairs: int = 0
    outside: int = 0
    examples: dict = field(default_factory=dict)

    def observe(self, seen, pixels, label, kind, offset=""):
        """Each previous identical state at this resolution and offset adds one pair."""
        key = sha256(pixels).digest()
        first, count = seen.get(key, (label, 0))
        if count:
            self.examples.setdefault(kind, f"{first} matches {label}{offset}")
        seen[key] = (first, count + 1)
        return count

    def step(self, previous, current, label, mark, stride):
        # Each row samples one offset throughout the icon. Together the rows cover
        # every original pixel. Keep subtle steps separate from completely lost marks.
        delta = previous.view(np.uint8).astype(np.int16) - current.view(np.uint8)
        strongest = np.abs(delta).max(axis=1)
        visible = strongest != 0
        self.faint += int(np.count_nonzero(visible & (strongest < 24)))
        self.changes += 1
        self.unchanged += not visible.any()
        self.hidden += int(visible.size - np.count_nonzero(visible))
        if not visible.all():
            y, x = divmod(int(visible.argmin()), stride)
            self.examples.setdefault("hidden step", f"{mark} in {label} at x={x}, y={y}")


def audit(layers, cores):
    report = Report()
    size = next(iter(layers.values()))["base_0"].shape[0]
    stride = size // 16
    native, sampled = {}, [{} for _ in range(stride ** 2)]
    offsets = [f" at x={k % stride}, y={k // stride}" for k in range(len(sampled))]
    for piece, parts in layers.items():
        for tier, base in enumerate(BASES):
            fixed, metal = parts[base], parts[base + "_metal"]
            # ArmorAppearance.parts selects a single grade per fitting, with wear on top.
            states = {s: [f"{kind}_{n}" for kind, n in zip(FITTINGS, s)] + ["worn"]
                      for s in selections(tier)}
            report.selections += len(states)
            outside = (fixed | metal) == 0
            for mark in MARKS:
                if mark == "worn" or int(mark[-1]) <= tier + 1:
                    report.outside += bool(np.any(outside & (parts[mark] != 0)))
            for core, (level, color) in cores.items():
                # Any rank in this stage may unlock the core. Upgrades are optional.
                if 2 * level > min(3 * tier + 2, 12):
                    continue
                start = np.where(metal, tint(metal, color), fixed)
                seen = {}
                for state, marks in states.items():
                    label = f"{piece}/{base}/{core} {state}"
                    icon = start
                    for key, n in zip(marks, state):
                        if n:
                            icon = np.where(parts[key], parts[key], icon)
                    report.states += 1
                    report.pairs += report.observe(native, icon, label, "native tie")
                    # Each phase takes a single pixel from every stride x stride cell.
                    phases = icon.reshape(16, stride, 16, stride).transpose(1, 3, 0, 2)
                    samples = seen[state] = phases.reshape(-1, 256)
                    for table, sample, offset in zip(sampled, samples, offsets):
                        report.sampled_pairs += report.observe(table, sample, label, "16px tie", offset)
                    for i, n in enumerate(state):
                        if n:
                            prior = state[:i] + (n - 1,) + state[i+1:]
                            report.step(seen[prior], samples, label, marks[i], stride)
    return report


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("overlay", type=Path)
    parser.add_argument("--size", type=int, choices=SIZES, help="require a specific edition")
    parser.add_argument("--strict", action="store_true", help="also fail on native or 16px ties")
    args = parser.parse_args(argv)
    try:
        registration()
        cores = core_tints()
        layers = read_overlay(args.overlay, args.size)
    except (OSError, ValueError, RuntimeError, BadZipFile, EOFError, KeyError, zlib.error) as exc:
        parser.error(str(exc))
    size = layers["helmet"]["base_0"].shape[0]
    phases = (size // 16) ** 2
    result = audit(layers, cores)
    print(f"{len(FILES)} registered {size}x{size} layers, {len(cores)} cores, "
          f"{result.outside} stage marks extend outside the base")
    print(f"{result.selections} selections, {result.states} tinted states, {result.pairs} identical pairs")
    print(f"{result.changes} adjacent fitting or wear steps, {result.unchanged} unchanged")
    print(f"16px nearest probe over {phases} offsets, {result.sampled_pairs} pair ties, "
          f"{result.hidden}/{result.changes * phases} hidden step samples")
    print(f"{result.faint} other step samples have every channel change below 24/255")
    for kind, example in result.examples.items():
        print(f"{kind}: {example} (laminate, lining, damper, worn)")
    return int(args.strict and bool(result.pairs or result.sampled_pairs))


if __name__ == "__main__":
    raise SystemExit(main())
