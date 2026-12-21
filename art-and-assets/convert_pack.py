"""Copy a local pre-0.41 resource pack to a new Coppermine ZIP. No installation or world access."""

import argparse
import json
from pathlib import Path
import re
import shutil
from stat import S_ISLNK
from tempfile import TemporaryFile
from zipfile import BadZipFile, ZipFile, ZIP_DEFLATED


def rename(path):
    if "\\" in path or ":" in path or any(p in ("", ".", "..") for p in path.split("/")):
        raise ValueError(f"Unsafe pack path: {path}")
    for prefix in ("assets/", "assets/ftblibrary/textures/faces/"):
        if path.startswith(prefix + "mycraft/"):
            return prefix + "coppermine/" + path[len(prefix + "mycraft/"):]
    return path


def references(text):
    # Namespaced IDs, translation keys and Jade plugin labels, including references in other mods' models.
    text = re.sub(r"(ftblibrary:(?:textures/)?faces/)mycraft/", r"\1coppermine/", text)
    text = re.sub(r"(?<![\w.-])mycraft:", "coppermine:", text)
    return re.sub(r"(?<=\.)mycraft(?=\.|$)|(?<=\.plugin_)mycraft(?=\.)", "coppermine", text)


def metadata(path, data):
    if b"mycraft" not in data and path != "pack.mcmeta":
        return data

    def unique(pairs):
        result = {}
        for key, value in pairs:
            new = references(key)
            if new in result:
                raise ValueError(f"Duplicate key {new} in {path}")
            result[new] = value
        return result

    def rewrite(value):
        if isinstance(value, dict):
            return {key: rewrite(item) for key, item in value.items()}
        if isinstance(value, list):
            return [rewrite(item) for item in value]
        return references(value) if isinstance(value, str) else value

    original = json.loads(data)
    updated = rewrite(json.loads(data, object_pairs_hook=unique))
    if path == "pack.mcmeta":
        if not isinstance(updated, dict) or not isinstance(updated.get("pack"), dict):
            raise ValueError("Expected pack metadata in pack.mcmeta")
        pack = updated["pack"]
        label = pack.get("description")
        if isinstance(label, str) and label.startswith(("Copperline | ", "Copperline local installation:")):
            pack["description"] = "Coppermine" + label[len("Copperline"):]
    gate = "config.jade.plugin_coppermine.gate_guide"
    if path.startswith("assets/coppermine/lang/") and isinstance(updated, dict) and updated.get(gate) == "Copperline gate guide":
        updated[gate] = "Coppermine gate guide"
    return data if updated == original else (json.dumps(updated, ensure_ascii=False, indent=2) + "\n").encode()


def entries(source):
    message = "Choose a single resource pack with pack.mcmeta at its root."
    if source.is_dir():
        if not (source / "pack.mcmeta").is_file():
            raise ValueError(message)
        for path in sorted(source.rglob("*")):
            if path.is_symlink():
                raise ValueError(f"Refusing symbolic link: {path}")
            if path.is_file():
                with path.open("rb") as stream:
                    yield path.relative_to(source).as_posix(), stream
    else:
        with ZipFile(source) as archive:
            if "pack.mcmeta" not in archive.namelist():
                raise ValueError(message)
            for entry in archive.infolist():
                if S_ISLNK(entry.external_attr >> 16):
                    raise ValueError(f"Refusing symbolic link: {entry.filename}")
                if not entry.is_dir():
                    with archive.open(entry) as stream:
                        yield entry.filename, stream


def convert(source, target):
    if target.suffix.lower() != ".zip" or source.resolve() in target.resolve().parents:
        raise ValueError("Choose a new ZIP outside the original pack.")
    if target.exists():
        raise FileExistsError(f"Choose a new ZIP. {target} already exists.")
    seen = set()
    # Validate and finish the whole archive before opening the destination, which must not already exist.
    with TemporaryFile() as temporary:
        with ZipFile(temporary, "w", ZIP_DEFLATED) as archive:
            for path, stream in entries(source):
                name = rename(path)
                if name.casefold() in seen:
                    raise ValueError(f"Duplicate destination: {name}")
                seen.add(name.casefold())
                if name.endswith((".json", ".mcmeta")):
                    archive.writestr(name, metadata(name, stream.read()))
                else:
                    with archive.open(name, "w") as out:
                        shutil.copyfileobj(stream, out)
        temporary.seek(0)
        with target.open("xb") as output:
            shutil.copyfileobj(temporary, output)
    return len(seen)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path, help="Original resource pack ZIP or folder")
    parser.add_argument("target", type=Path, help="New ZIP filename")
    args = parser.parse_args()
    try:
        print(f"Copied {convert(args.source, args.target)} files to {args.target}")
    except (BadZipFile, OSError, ValueError, KeyError, RuntimeError) as error:
        parser.exit(1, f"{error}\n")
