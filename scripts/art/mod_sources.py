"""Read block models and texture coverage from mod JARs and resource packs without extracting them."""
from __future__ import annotations

import json
import re
import zipfile


def resource(name):
    if not re.fullmatch(r"[a-z0-9_.-]+(?:/[a-z0-9_.-]+)*", name) or any(
            p in (".", "..") for p in name.split("/")):
        raise ValueError(f"Invalid block resource {name!r}")
    return name


def qualified(value):
    # Minecraft resource locations with no namespace always belong to minecraft,
    # even when a mod model contains them. #aliases stay local to the model.
    return "minecraft:" + value if isinstance(value, str) and value.startswith("block/") else value


def references(node, field, prefix):
    if isinstance(node, dict):
        for key, value in node.items():
            if key == field and isinstance(value, str):
                value = qualified(value)
                if value.startswith(prefix):
                    yield resource(value[len(prefix):])
            else:
                yield from references(value, field, prefix)
    elif isinstance(node, list):
        for child in node:
            yield from references(child, field, prefix)


def catalog(models, states, namespace, consumers=None):
    prefix = namespace + ":block/"

    def resolve(name, parents=()):
        if name in parents or name not in models:
            raise ValueError(f"Cyclic or missing block model: {' -> '.join((*parents, name))}")
        model = models[name]
        parent = qualified(model.get("parent", ""))
        slots, elements = {}, []
        if parent.startswith(prefix):
            slots, elements = resolve(resource(parent[len(prefix):]), (*parents, name))
        slots.update(model.get("textures", {}))
        return slots, model.get("elements", elements)

    by_model = {}
    for name in models:
        slots, elements = resolve(name)
        # Record effective slots after overrides, including inherited cross-mod uses.
        values = list(slots.values())
        values.extend(face.get("texture") for elem in elements
                      for face in elem.get("faces", {}).values())
        refs = {qualified(v) for v in values if isinstance(v, str) and not v.startswith("#")}
        by_model[name] = {resource(v[len(prefix):]) for v in refs if v.startswith(prefix)}
        if consumers is not None:
            for v in refs:
                if ":block/" in v:
                    consumers[v].add(namespace + ":" + name)
    by_block = {}
    for block, state in states.items():
        names = set(references(state, "model", prefix))
        if names - by_model.keys():
            raise ValueError(f"{block} references missing models {sorted(names - by_model.keys())}")
        by_block[block] = set().union(*(by_model[m] for m in names))
    return by_model, by_block


def mod_jars(client):
    if not (client / "resourcepacks").is_dir():
        raise ValueError(f"Missing resourcepacks folder in {client}")
    paths = list((client / "mods").glob("*.jar"))
    # The Coppermine launcher keeps the locked game dependencies outside client/mods.
    source = client.parent / "source"
    lock = source / "coppermine/mods.lock.json"
    if lock.is_file():
        files = {m["filename"] for m in json.loads(lock.read_bytes())["mods"]}
        paths.extend(p for p in (source / ".local/mod-cache/coppermine").glob("*.jar") if p.name in files)
    result = {}
    for path in sorted(paths):
        with zipfile.ZipFile(path) as jar:
            namespaces = {n.split("/")[1] for n in jar.namelist()
                          if re.fullmatch(r"assets/[a-z0-9_.-]+/models/block/.+\.json", n)}
            for ns in namespaces - {"minecraft", "coppermine"}:
                if ns in result:
                    raise ValueError(f"Multiple JARs supply {ns} block models: {path}, {result[ns]}")
                result[ns] = path
    return result


def load_sources(assets, namespace, jar, packs, consumers):
    """Index model overrides as well as PNGs. Pack presence does not imply activation."""
    models, states, covered = {}, {}, {}
    prefix = f"assets/{namespace}/"

    def add(paths, fetch, overlay):
        for path in paths:
            if path.startswith("models/block/") and path.endswith(".json"):
                models[path[len("models/block/"):-5]] = json.loads(fetch(path))
            elif path.startswith("blockstates/") and path.endswith(".json"):
                states[path[len("blockstates/"):-5]] = json.loads(fetch(path))
            elif overlay and path.startswith("textures/block/") and path.endswith(".png"):
                covered[path[len("textures/block/"):-4]] = overlay

    def folder(root, overlay):
        files = (p.relative_to(root).as_posix() for p in root.rglob("*") if p.is_file())
        add(files, lambda name: (root / name).read_bytes(), overlay)

    def archive(z, overlay):
        files = (n[len(prefix):] for n in z.namelist() if n.startswith(prefix))
        add(files, lambda name: z.read(prefix + name), overlay)

    if jar:
        archive(jar, False)
        root = zipfile.Path(jar, at=prefix + "textures/block/")
    else:
        folder(assets, False)
        root = assets / "textures/block"
    if not models:
        raise ValueError(f"No block models for {namespace} under {assets}")
    for pack in packs:
        if pack.is_dir() and (pack / "pack.mcmeta").is_file():
            folder(pack / "assets" / namespace, pack)
        elif pack.suffix.lower() == ".zip" and pack.is_file():
            with zipfile.ZipFile(pack) as z:
                if "pack.mcmeta" in z.NameToInfo:
                    archive(z, pack)
    models, blocks = catalog(models, states, namespace, consumers)
    return models, blocks, root, covered
