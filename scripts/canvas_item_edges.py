"""Offline Copper & Canvas item edge review. No painting requests or pack writes.

    python scripts/canvas_item_edges.py BASE.zip --client CLIENT.jar > review.json

An exact alpha match is a lead for inspection, never a recommendation to edit.
The inventory is conservative. Check renderer code and runtime before accepting a change.
"""
import argparse
from collections import Counter, defaultdict
from dataclasses import replace
from io import BytesIO
import json
from pathlib import Path
from zipfile import ZipFile

import numpy as np
from PIL import Image

from art import canvas_guides as guides
from canvas_patch import entries
from copper_canvas import Sources, build


def references(value):
    if isinstance(value, str):
        yield value if ":" in value else "minecraft:" + value
    elif isinstance(value, (dict, list)):
        for child in value.values() if isinstance(value, dict) else value:
            yield from references(child)


def model_index(sources, pack, names):
    """Include pack overrides and indirect uses, e.g. a child referring to its parent."""
    users = defaultdict(set)
    models = {}
    for path in sorted(set(sources.index) | names):
        if path.startswith("assets/") and "/models/" in path and path.endswith(".json"):
            data = json.loads(pack.read(path) if path in names else sources.raw(path))
            models[path] = data
            for key in references(data):
                users[key].add(path)
    return models, users


def disposition(target, sources, pack, names, models, users):
    model = Sources.entry(target, "models", ".json")
    image = Sources.entry(target)
    if model in names or any("assets/minecraft/models/item/" + parent + ".json" in names
                             for parent in ("generated", "handheld")):
        return "pack model"
    if model not in models or image not in sources.index:
        return "no direct model or provider"
    data = models[model]
    if (not isinstance(data, dict) or set(data) != {"parent", "textures"}
            or data["parent"] not in ("minecraft:item/generated", "minecraft:item/handheld",
                                     "item/generated", "item/handheld")
            or data["textures"] not in ({"layer0": target}, {"layer0": target.removeprefix("minecraft:")})):
        return "custom model or layers"
    if users.get(target) != {model}:
        return "shared or indirect"
    if image + ".mcmeta" in sources.index or image + ".mcmeta" in names:
        return "metadata"
    with Image.open(BytesIO(sources.raw(image))) as source, Image.open(BytesIO(pack.read(image))) as shipped:
        for im in (source, shipped):
            if im.is_animated or im.width != im.height:
                return "animation or layout"
            if set(np.unique(np.asarray(im.convert("RGBA").getchannel("A")))) != {0, 255}:
                return "solid or translucent"
        expected = source.convert("RGBA").getchannel("A").resize(shipped.size, Image.NEAREST)
        if expected.tobytes() != shipped.convert("RGBA").getchannel("A").tobytes():
            return "independent alpha"
        return "inspect"


def audit(sources, pack):
    names = set(entries(pack))
    models, users = model_index(sources, pack, names)
    items = {}
    for path in sorted(names):
        if path.startswith("assets/") and "/textures/item/" in path and path.endswith(".png"):
            namespace, resource = path[7:-4].split("/textures/", 1)
            target = namespace + ":" + resource
            items[target] = disposition(target, sources, pack, names, models, users)
    return items


def transparent_request(entry, sources, pack, library, words):
    """Preview a single approved cutout brief offline. Never reuse a sheet's job or send it."""
    target = entry["target"]
    if audit(sources, pack).get(target) != "inspect":
        raise ValueError(f"{target} needs separate provider and model review")
    if entry.get("kind") != "silhouette" or not set(entry) <= {
            "target", "kind", "brief", "object", "quality", "reference", "anchors",
            "sheet", "grid", "margin", "canvas"}:
        raise ValueError("Expected one unmodified silhouette entry")
    # Common sprite words refer to stems and leaves. The ordinary silhouette
    # words ask for solid magenta. Neither describes the output of this job.
    subject = ("Image 1 shows the scale, orientation and position of one inventory item. "
               "Paint that single item on a transparent background. Keep the silhouette natural, "
               "including its internal openings. Leave all air fully transparent. "
               "Do not paint the guide background, a drop shadow, a glow or a second copy.")
    solo = {k: v for k, v in entry.items() if k not in {"sheet", "grid", "margin", "canvas"}}
    profiles = dict(words, kinds=dict(words["kinds"], silhouette=subject))
    job, _, _ = build(solo, library, sources, profiles)
    return replace(job, background="transparent")


def composite(layers):
    """Flatten approved RGBA layers back to front at master size, before sampling."""
    result = None
    for layer in layers:
        if layer.mode != "RGBA" or layer.width != layer.height or getattr(layer, "is_animated", False):
            raise ValueError("Each item layer must be a static square RGBA painting")
        if result is None:
            result = Image.new("RGBA", layer.size)
        if layer.size != result.size:
            raise ValueError("Layers must be registered on the same canvas")
        result.alpha_composite(layer)
    if result is None:
        raise ValueError("Supply at least one layer")
    low, high = result.getchannel("A").getextrema()
    if low > 1 or high < 128:
        raise ValueError("Missing transparent ground or visible subject")
    return result


def render(master, size, *, openings, joins=(), open_edges=()):
    """Preserve reviewed coverage independently of the provider's original outline."""
    if master.mode != "RGBA" or size not in (16, 32, 64):
        raise ValueError("Review a transparent master at 16, 32 or 64 pixels")
    alpha = np.asarray(master.getchannel("A")) >= 128
    edition = guides.cutout_edition(master, alpha, size, sharpen=False)
    pixels = np.asarray(edition).copy()
    for x, y in (*joins, *open_edges):
        if not (0 <= x < size and 0 <= y < size):
            raise ValueError("Coverage decision outside the edition")
    for x, y in joins:
        if not pixels[y, x, :3].any():
            raise ValueError("Join has no foreground color")
        pixels[y, x, 3] = 255
    for x, y in open_edges:
        pixels[y, x, 3] = 0
    solid = pixels[..., 3] > 0
    _, components = guides._components(solid)
    # A transparent border added only for the measurement joins all exterior air,
    # even when the painting meets the edge of its canvas.
    clear, _ = guides._components(np.pad(~solid, 1, constant_values=True))
    holes = sorted(np.bincount(clear.ravel())[2:].tolist(), reverse=True)
    if components != 1 or len(holes) != openings:
        raise ValueError(f"{size}px has {components} parts and holes {holes}, expected 1 part and {openings} holes")
    pixels[~solid] = 0
    return Image.fromarray(pixels), dict(pixels=int(solid.sum()), holes=holes)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("pack", type=Path)
    parser.add_argument("--client", required=True, type=Path)
    args = parser.parse_args()
    with ZipFile(args.pack) as baseline:
        items = audit(Sources(client_jar=args.client), baseline)
    print(json.dumps(dict(counts=Counter(items.values()), items=items), indent=2))
