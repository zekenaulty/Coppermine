"""Editable art descriptions for Copper & Canvas (#506) and the layered prompts they resolve to.

Layers, broad to specific, each in its own small JSON file under art-and-assets/copper-canvas:

  styles/<id>.json            the global look (ink, gouache, light, detail, contrast)
  materials/<id>.json         one shared material, such as honey oak or forged iron
  families/<id>.json          conventions for a family of objects, and its default technical profile
  descriptions/<ns>/<kind>/<name>.json   one object: identity, art direction, faces, what to keep and avoid
  profiles.json               technical profiles: what each job kind sends and requires

A description owns the textures listed in its faces. A texture another object owns is listed under shared and is
described there once. Every rule that reaches a prompt carries its source file and a hash, so a master records what it
was painted from, and a change to a shared rule lists the outputs it would affect without repainting anything.
"""
from __future__ import annotations

import hashlib
import json
from functools import cache
from pathlib import Path

ART = Path(__file__).resolve().parents[2] / "art-and-assets/copper-canvas"
KINDS = {"tile", "face", "layout", "overlay", "guided", "silhouette", "door", "panorama"}
REQUIRED = ("asset", "family", "materials", "identity", "art_direction", "faces")
CONTENT = ("family", "materials", "identity", "art_direction", "preserve", "avoid", "faces", "shared", "uncertain")


def sha(data):
    if not isinstance(data, bytes):
        data = json.dumps(data, sort_keys=True, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    return hashlib.sha256(data).hexdigest()


def words(name):
    return name.split("/")[-1].replace("_", " ")


@cache
def legacy_order():
    """The last checkpoint whose direction hashes discarded key order. Never refresh this from live edits."""
    path = Path(__file__).with_name("legacy_direction_order.json")
    order = json.loads(path.read_text(encoding="utf-8"))
    if sha(order) != "bb446ea6cd1999f80db173ca95b97886579570f555fd7dff37182edacc84538a":
        raise ValueError(f"Restore the original direction order table at {path}")
    return order


def fingerprint_value(record, field):
    """Use ordered pairs for direction, except for the one order already represented by a legacy hash."""
    value = record.get(field)
    if field == "art_direction" and isinstance(value, dict):
        # Prompt sentences follow insertion order, but sha() sorts mapping keys. Keep the original
        # encoding for exactly one permutation per existing asset. New assets always use pairs.
        if list(value) != legacy_order().get(record.get("asset")):
            return list(value.items())
    return value


class Art:
    def __init__(self, root=ART):
        self.root = Path(root)

    # Layers ----------------------------------------------------------------------------------------------------
    def layer_path(self, kind, ident):
        return self.root / kind / f"{ident}.json"

    def layer(self, kind, ident):
        path = self.layer_path(kind, ident)
        if not path.is_file():
            raise KeyError(f"no {kind[:-1]} {ident!r} ({path.relative_to(self.root).as_posix()})")
        return json.loads(path.read_text(encoding="utf-8"))

    def layer_ids(self, kind):
        return sorted(p.stem for p in (self.root / kind).glob("*.json"))

    def source(self, path):
        """A rule's source, as a path relative to the art folder, and the hash of that whole file."""
        return path.relative_to(self.root).as_posix(), sha(path.read_bytes())

    def rule_source(self, folder, ident):
        """A shared layer's path relative to the art folder. Its rules are hashed by the words they put in a prompt,
        so a setting that never reaches the prompt (a family's calibration) doesn't make masters stale."""
        return self.layer_path(folder, ident).relative_to(self.root).as_posix()

    # Records ---------------------------------------------------------------------------------------------------
    def record_path(self, asset):
        namespace, rest = asset.split(":", 1)
        return self.root / "descriptions" / namespace / f"{rest}.json"

    def record(self, asset):
        path = self.record_path(asset)
        return json.loads(path.read_text(encoding="utf-8")) if path.is_file() else None

    def records(self):
        folder = self.root / "descriptions"
        for path in sorted(folder.rglob("*.json")):
            if path.name.endswith(".proposed.json"):
                continue
            yield json.loads(path.read_text(encoding="utf-8")), path

    def owners(self):
        owned = {}
        for record, _ in self.records():
            for texture in record.get("faces", {}):
                owned.setdefault(texture, []).append(record["asset"])
        return owned

    def owner(self, texture):
        return next(iter(self.owners().get(texture, [])), None)

    # Technical profile of one face ----------------------------------------------------------------------------
    def entries(self, asset):
        """Plan entries for every texture an object paints: one per face, with a door's halves in one entry."""
        record = self.record(asset)
        if record is None:
            raise KeyError(f"no description for {asset}; run: python scripts/art_descriptions.py generate --target {asset}")
        family = self.layer("families", record["family"])
        result = []
        for texture, face in record["faces"].items():
            if face.get("linked"):
                continue
            if face.get("keep_original"):
                continue  # the pack leaves the game's or mod's own texture (the reason is the value)
            kind = face.get("kind") or ("silhouette" if ":item/" in texture else family.get("kind", "guided"))
            entry = {"target": texture, "kind": kind, "object": asset}
            for key in ("layout", "anchors", "base", "boxes", "regions", "guide", "calibrate", "quality", "wrap", "individual",
                        "facesheet", "tint", "sprite", "item_policy"):
                value = face.get(key, family.get(key) if key in ("layout", "anchors", "calibrate") else None)
                if value is not None:
                    entry[key] = value
            if kind == "door" and not face.get("kind") and not any(
                    f.get("linked") == texture for f in record["faces"].values()):
                kind = entry["kind"] = "guided"  # a door's edge or trim texture, not one of its halves
            if kind == "door":
                bottom = [t for t, f in record["faces"].items() if f.get("linked") == texture]
                if len(bottom) != 1:
                    raise ValueError(f"{asset}: door face {texture} needs exactly one linked lower half")
                entry["bottom"] = bottom[0]
            result.append(entry)
        return result

    # Prompt rules ----------------------------------------------------------------------------------------------
    def rules(self, asset, texture):
        """The description layers for one texture, broad to specific: (layer, source, hash, text)."""
        record = self.record(asset)
        path = self.record_path(asset)
        source = path.relative_to(self.root).as_posix()
        found = []
        for material in record["materials"]:
            data = self.layer("materials", material)
            found.append(("material", self.rule_source("materials", material), sha(data["text"]), data["text"]))
        family = self.layer("families", record["family"])
        found.append(("family", self.rule_source("families", record["family"]), sha(family["text"]), family["text"]))
        direction = " ".join(f"{key.replace('_', ' ').capitalize()}: {value.rstrip('.')}."
                             for key, value in record["art_direction"].items() if value)
        subject = f"Subject: {record['identity'].rstrip('.')}. {direction}".strip()
        alone = record["faces"][texture].get("alone")
        if not alone:
            # A face marked "alone" paints from its own words: the object's subject and its whole-object "keep
            # exactly" list would make it paint the whole object or its other faces, such as a table's drawers on a
            # plain copper sheet or sawn ends on a log's side. Record-level avoids still apply.
            fields = ("identity", "art_direction", "materials", "family")
            found.append(("object", source, sha({k: fingerprint_value(record, k) for k in fields}), subject))
        faces = [texture] + [t for t, f in record["faces"].items() if f.get("linked") == texture]
        for name in faces:
            face = record["faces"][name]
            part = f" ({face['part'].rstrip('.')})" if face.get("part") else ""
            label = "This texture" if name == texture else "Its lower half"
            words = {key: face.get(key) for key in ("part", "direction", "linked")}  # not finish settings like calibrate
            found.append(("face", source, sha(words), f"{label}{part}: {face['direction'].rstrip('.')}."))
        keep = ([] if alone else list(record.get("preserve", []))) + [p for n in faces for p in record["faces"][n].get("preserve", [])]
        if keep:
            found.append(("preserve", source, sha(keep), "Keep exactly: " + "; ".join(k.rstrip(".") for k in keep) + "."))
        avoid = list(record.get("avoid", [])) + [a for n in faces for a in record["faces"][n].get("avoid", [])]
        if avoid:
            found.append(("avoid", source, sha(avoid), "Avoid: " + "; ".join(a.rstrip(".") for a in avoid) + "."))
        return found

    def style(self, ident):
        path = self.layer_path("styles", ident)
        return self.layer("styles", ident), self.source(path)

    # Checks ----------------------------------------------------------------------------------------------------
    def validate(self, sources=None):
        problems = []
        for kind in ("styles", "materials", "families"):
            for ident in self.layer_ids(kind):
                try:
                    data = self.layer(kind, ident)
                except ValueError as exc:
                    problems.append(f"{kind}/{ident}.json: {exc}")
                    continue
                if data.get("id") != ident or not data.get("text"):
                    problems.append(f"{kind}/{ident}.json: needs id {ident!r} and text")
                if kind == "families" and data.get("kind", "guided") not in KINDS:
                    problems.append(f"families/{ident}.json: unknown kind {data.get('kind')!r}")
        families, materials = set(self.layer_ids("families")), set(self.layer_ids("materials"))
        owned = {}
        folder = self.root / "descriptions"
        for path in sorted(folder.rglob("*.json")) if folder.is_dir() else []:
            if path.name.endswith(".proposed.json"):
                continue
            where = path.relative_to(self.root).as_posix()
            try:
                record = json.loads(path.read_text(encoding="utf-8"))
            except ValueError as exc:
                problems.append(f"{where}: not JSON ({exc})")
                continue
            missing = [k for k in REQUIRED if not record.get(k)]
            if missing:
                problems.append(f"{where}: missing {', '.join(missing)}")
                continue
            if self.record_path(record["asset"]) != path:
                problems.append(f"{where}: asset {record['asset']} belongs at "
                                f"{self.record_path(record['asset']).relative_to(self.root).as_posix()}")
            if record["family"] not in families:
                problems.append(f"{where}: unknown family {record['family']}")
            for material in record["materials"]:
                if material not in materials:
                    problems.append(f"{where}: unknown material {material}")
            if not all(isinstance(v, str) for v in record["art_direction"].values()):
                problems.append(f"{where}: art_direction values must be text")
            for texture, face in record["faces"].items():
                owned.setdefault(texture, []).append(record["asset"])
                if not face.get("direction"):
                    problems.append(f"{where}: face {texture} has no direction")
                if face.get("kind") and face["kind"] not in KINDS:
                    problems.append(f"{where}: face {texture} has unknown kind {face['kind']}")
                if face.get("linked") and face["linked"] not in record["faces"]:
                    problems.append(f"{where}: face {texture} is linked to {face['linked']}, which it doesn't own")
                if sources is not None and not sources.has(texture):
                    problems.append(f"{where}: no texture {texture} in the game, mods or Coppermine")
            try:
                self.entries(record["asset"])
            except (KeyError, ValueError) as exc:
                problems.append(f"{where}: {exc}")
        for texture, assets in sorted(owned.items()):
            if len(assets) > 1:
                problems.append(f"{texture} is owned by {', '.join(assets)}; one owner, the others list it as shared")
        return problems

    def affected(self, material=None, family=None, style=None, library=None):
        """Textures a shared rule reaches, each with its master's state: (texture, asset, state)."""
        found = []
        for record, _ in self.records():
            if (material and material not in record["materials"]) or (family and record["family"] != family):
                continue
            for texture, face in record["faces"].items():
                state = "not painted"
                if library is not None:
                    path = library.master_path(texture).with_suffix(".json")
                    if path.is_file():
                        painted = json.loads(path.read_text(encoding="utf-8"))
                        if style and painted.get("style") != style:
                            continue
                        state = "stale" if self.stale(painted) else "painted"
                found.append((texture, record["asset"], state))
        return found

    def stale(self, painted):
        """The rule sources that changed since a master was painted: its recorded rules against the current ones."""
        if not painted.get("object") or "rules" not in painted:
            return []
        recorded = {tuple(rule) for rule in painted["rules"]}
        try:
            current = {(layer, source, digest) for layer, source, digest, _ in
                       self.rules(painted["object"], painted.get("texture", painted["target"]))}
            if painted.get("style"):
                path = self.layer_path("styles", painted["style"])
                source = path.relative_to(self.root).as_posix()
                # Styles use whole-file hashes. Compare both checkout forms without
                # rewriting historical hashes or ignoring edits to the JSON.
                data = path.read_bytes()
                lf = data.replace(b"\r\n", b"\n")
                equivalents = {("style", source, sha(raw)) for raw in (data, lf, lf.replace(b"\n", b"\r\n"))}
                current.update(recorded & equivalents or {("style", source, sha(data))})
            # A master painted since profiles were tracked also records its technical profile's words.
            profiles = json.loads((self.root / "profiles.json").read_text(encoding="utf-8"))
            for layer, source, _ in painted["rules"]:
                if layer == "profile":
                    key = source.split("#", 1)[1]
                    text = profiles["kinds"].get(key) or (profiles.get(key) if key != "kinds" else None)
                    current.add(("profile", source, sha(text) if text else "missing"))
        except (KeyError, ValueError) as exc:
            return [str(exc)]
        return sorted({source for _, source, _ in recorded ^ current})

    def coverage(self, texture_names, derived=()):
        """Each texture's state: described (owned by a description), derived, or gap."""
        owned = self.owners()
        derived = set(derived)
        return {t: "described" if t in owned else "derived" if t in derived else "gap" for t in sorted(texture_names)}
