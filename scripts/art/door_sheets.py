"""Import two whole opaque door leaves. Filter each 1:2 face before splitting at the real joint."""
from io import BytesIO

from PIL import Image

from .texture_sheets import digest, png


def pair_names(keys):
    if (len(keys) != 4 or len(set(keys)) != 4
            or not all(k.endswith("_door_top") for k in keys[:2])
            or [k.removesuffix("_top") + "_bottom" for k in keys[:2]] != list(keys[2:])):
        raise ValueError("List two door tops and their matching bottoms in the same order")
    return [k.removesuffix("_top") for k in keys[:2]]


def leaves(raw, recipe):
    names = pair_names(recipe["textures"])
    boxes = recipe["doors"]
    if ("cuts" in recipe or not isinstance(boxes, list) or len(boxes) != 2 or
            any(not isinstance(b, list) or len(b) != 4 or
                any(type(i) is not int for i in b) for b in boxes) or boxes[0][2] > boxes[1][0]):
        raise ValueError("Provide two separate full door rectangles in left-to-right order")
    with Image.open(BytesIO(raw), formats=["PNG"]) as sheet:
        if sheet.is_animated or sheet.convert("RGBA").getchannel("A").getextrema() != (255, 255):
            raise ValueError("Expected a static opaque door atlas")
        result = []
        for name, box in zip(names, boxes):
            left, top, right, bottom = box
            w, h = right-left, bottom-top
            if (not (0 <= left < right <= sheet.width and 0 <= top < bottom <= sheet.height)
                    or min(w, h//2) < 64 or not 1.8*w <= h <= 2.2*w):
                raise ValueError(f"Expected a whole 1:2 door, review the crop for {name}")
            result.append(sheet.crop(box).convert("RGBA"))
    return result


def slice_leaf(leaf, size, half):
    if min(leaf.width, leaf.height//2) < size or half not in (0, 1):
        raise ValueError("Door layers must preserve native detail and order")
    scaled = leaf.resize((size, 2*size), Image.Resampling.LANCZOS)
    return scaled.crop((0, half*size, size, (half+1)*size))


def split(raw, recipe, tiles):
    faces = leaves(raw, recipe)
    for i, tile in enumerate(tiles):
        yield tile, png(slice_leaf(faces[i % 2], 64, i // 2))


def verify(raw, recipe, names, reference, masters, provenance):
    faces = leaves(raw, recipe)
    for i, name in enumerate(names):
        leaf = faces[i % 2]
        if (name in masters or name not in reference or
                slice_leaf(leaf, 64, i // 2).tobytes() != reference[name].tobytes()):
            raise ValueError(f"Door sheet does not reproduce the original painting: {name}")
        masters[name] = leaf
        provenance[name] = dict(sheet=digest(raw), extraction="joined-door-v1", filter="lanczos",
                                box=recipe["doors"][i % 2], half=i // 2, partner=names[(i+2) % 4],
                                pixels=min(leaf.width, leaf.height//2))
