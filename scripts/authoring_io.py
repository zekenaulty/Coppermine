"""Bounded design input and repeatable review packs. No transport or credentials."""
import hashlib
import json
from pathlib import Path
from zipfile import ZipFile, ZipInfo

from jsonschema import Draft202012Validator

ROOT = Path(__file__).resolve().parents[1]
DOCS = ROOT / "docs/village-studio"
MAX_DESIGN = 65536


def unique_keys(pairs):
    value = dict(pairs)
    if len(value) != len(pairs):
        raise ValueError("Duplicate JSON key")
    return value


def invalid_number(value):
    raise ValueError(f"Invalid JSON number {value}")


def parse(text, limit=MAX_DESIGN):
    if len(text.encode("utf-8")) > limit:
        raise ValueError(f"Design exceeds {limit} bytes")
    return json.loads(text, object_pairs_hook=unique_keys, parse_constant=invalid_number)


def load(path, limit=MAX_DESIGN):
    with path.open("rb") as file:
        return parse(file.read(limit + 1).decode("utf-8"), limit)


def fingerprint(value):
    data = json.dumps(value, ensure_ascii=True, allow_nan=False, separators=(",", ":"))
    return hashlib.sha256(data.encode()).hexdigest()


def accepted(path, *, reference=None):
    """Check order and contents. For isolated copies, supply the original reviewed path."""
    name = (reference or path).resolve().relative_to(ROOT).as_posix()
    value = load(path)
    if fingerprint(value) != load(Path(__file__).with_name("accepted_designs.json")).get(name):
        raise ValueError(f"Changed or unreviewed design input: {name}")
    return value


def validate(schema, design):
    failures = list(Draft202012Validator(schema).iter_errors(design))
    if failures:
        raise ValueError("\n".join(f"{e.json_path}: {e.message[:200]}" for e in failures[:8]))


class ReviewZip(ZipFile):
    """Use stable member times instead of the time of the current authoring session."""
    def writestr(self, name, data):
        info = ZipInfo(name)
        info.create_system = 3
        super().writestr(info, data, compress_type=self.compression)
