"""Read only the original sprites explicitly listed in a Copperline Workshop export."""
from io import BytesIO
import json
from zipfile import ZipFile

from PIL import Image

from .bake_collection import collection_prefix
from .mod_sources import resource
from .texture_sheets import digest


def _unique(pairs):
    data = dict(pairs)
    if len(data) != len(pairs):
        raise ValueError("Duplicate key in Workshop manifest")
    return data


def paintings(path) -> dict[str, bytes]:
    result = {}
    with ZipFile(path) as archive:
        if len(archive.namelist()) != len(archive.NameToInfo):
            raise ValueError("Duplicate Workshop ZIP member")
        if "copperline-overlay.json" not in archive.NameToInfo:
            raise ValueError("Missing Workshop manifest copperline-overlay.json")
        manifest = json.loads(archive.read("copperline-overlay.json"), object_pairs_hook=_unique)
        if not isinstance(manifest, dict) or not isinstance(manifest.get("textures"), dict):
            raise ValueError("Expected Workshop texture records")
        names = manifest.get("paintings")
        if not isinstance(names, list) or not names:
            raise ValueError("Expected a nonempty list of Workshop paintings")
        prefix = collection_prefix(archive)
        for name in names:
            if (not isinstance(name, str) or not name.startswith(("block/", "item/"))
                    or name.endswith((".png", ".mcmeta")) or name in result):
                raise ValueError(f"Invalid or repeated Workshop painting: {name!r}")
            member = f"{prefix}{resource(name)}.png"
            record = manifest["textures"].get(name)
            if not isinstance(record, dict) or record.get("method") != "painting":
                raise ValueError(f"No original painting record for {name}")
            if member not in archive.NameToInfo:
                raise ValueError(f"Missing Workshop painting: {member}")
            data = archive.read(member)
            if digest(data) != record.get("output"):
                raise ValueError(f"Workshop painting hash mismatch: {name}")
            try:
                with Image.open(BytesIO(data), formats=["PNG"]) as image:
                    # Item edges can be antialiased. Preserve their exact alpha and bytes.
                    if image.size != (64, 64) or image.is_animated or not image.convert("RGBA").getbbox():
                        raise ValueError(f"Expected a nonempty, static 64x64 painting: {name}")
            except OSError as exc:
                raise ValueError(f"Invalid PNG for {name}") from exc
            result[name] = data
    return result
