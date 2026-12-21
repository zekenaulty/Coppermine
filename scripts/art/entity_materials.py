"""Register Workshop materials to the measured 1.21.1 entity pilot, entirely in memory."""
import csv
from collections import defaultdict
from io import BytesIO, StringIO
import json
from pathlib import Path
from zipfile import ZipFile

from PIL import Image, ImageChops

from .collection import special_sheets
from .collection_render import materialize
from .texture_sheets import digest, png

ASSETS = Path(__file__).resolve().parents[2] / "coppermine/src/main/resources/assets/coppermine"
# Hash the measured part, box, face, corner and normalized UV, independent of world
# positions, lighting and row order. Re-audit a changed layout before admitting it.
_CREEPER = "58b5ac4dd21895e5742c13b05fce74162f8d2a2564b891ee470f86232a575a44"
LAYOUTS = {
    "bench_golem": ((64, 64), "24621014a4158988937aa764bd26b9adeb693390defefe955f5bd387ded6aeeb"),
    "villager": ((64, 64), "60f51e471c8fc9d595ee04bdf4f99a180253ee9935d7b97f5f456356f22383b5"),
    "creeper": ((64, 32), _CREEPER),
    "creeper_armor": ((64, 32), _CREEPER),
}
TIERS = (16, 32, 64)


def verify_uv(data):
    rows = defaultdict(list)
    reader = csv.DictReader(StringIO(data.decode("utf-8-sig")))
    fields = ("Part", "Cube", "Face", "Corner", "U", "V")
    if not {"Rig", *fields}.issubset(reader.fieldnames or []):
        raise ValueError("Expected a TextureProbe CSV")
    for row in reader:
        if row["Rig"] in LAYOUTS:
            if not all(row[k] for k in fields):
                raise ValueError("Incomplete UV corner")
            rows[row["Rig"]].append(tuple(row[k] for k in fields))
    for rig, (_, expected) in LAYOUTS.items():
        trace = json.dumps(sorted(rows[rig]), separators=(",", ":")).encode()
        if digest(trace) != expected:
            raise ValueError(f"Missing or changed {rig} UV layout. Review the baked model.")


def materials(workshop_sources):
    with ZipFile(workshop_sources) as source:
        if len(source.namelist()) != len(source.NameToInfo):
            raise ValueError("Duplicate Workshop entries")
        spec = json.loads(source.read("jobs/materials/request.json"))
        raw = source.read("jobs/materials/raw.png")
        receipt = json.loads(source.read("jobs/materials/receipt.json"))
    sheet = next(s for s in special_sheets() if s.name == "materials")
    if (spec["grid"] != [sheet.columns, sheet.rows] or spec["direction"] != sheet.direction
            or spec["sources"] != sheet.sources or digest(raw) != receipt["sha256"]):
        raise ValueError("Workshop material layout or sheet hash changed")
    with Image.open(BytesIO(raw), formats=["PNG"]) as image:
        side = image.width // sheet.columns
        if image.is_animated or side < 64 or image.size != (side * sheet.columns, side * sheet.rows):
            raise ValueError("Invalid Workshop material grid")
        return [image.crop((x, y, x + side, y + side)).convert("RGB")
                for y in range(0, image.height, side) for x in range(0, image.width, side)], receipt["sha256"]


def fitted(data, rig, swatches):
    """Preserve tint and alpha registration. Never interpolate between atlas texels."""
    with Image.open(BytesIO(data), formats=["PNG"]) as image:
        if image.is_animated or image.size != LAYOUTS[rig][0]:
            raise ValueError(f"Unsupported {rig} texture layout")
        original = image.convert("RGBA")
    if not original.getbbox():
        raise ValueError(f"Empty {rig} texture")

    # Sample each shared patch once, even when dozens of fittings use the same UVs.
    # A static cut to the face union would remove parts of the scrolling charged
    # layer and the wearable rotor, which also samples the bench golem atlas.
    w, h = original.size
    master = materialize(original, (w * 4, h * 4), swatches, atlas=True)
    result = {}
    for tier in TIERS:
        size = w * tier // 16, h * tier // 16
        # An integer reduction of full source texels keeps neighboring islands isolated.
        art = master if tier == 64 else master.resize(size, Image.Resampling.BOX)
        guide = original.resize(size, Image.Resampling.NEAREST)
        alpha = guide.getchannel("A")
        if art.getchannel("A").tobytes() != alpha.tobytes():
            raise ValueError(f"Lost {rig} mask registration at {tier}x")
        delta = ImageChops.difference(art.convert("RGB"), guide.convert("RGB")).convert("L")
        if not ImageChops.multiply(delta, alpha).getbbox():
            raise ValueError(f"No visible material treatment on {rig}")
        result[tier] = png(art)
    return result


def sources(jar, assets):
    # Keep zombie villagers out. Their base and profession sheets use another rig.
    vanilla = {"creeper/creeper": "creeper", "creeper/creeper_armor": "creeper_armor",
               "villager/villager": "villager"}
    for layer, variants in (
        ("type", "desert jungle plains savanna snow swamp taiga"),
        ("profession_level", "stone iron gold emerald diamond"),
        ("profession", "armorer butcher cartographer cleric farmer fisherman fletcher leatherworker "
                       "librarian mason nitwit shepherd toolsmith weaponsmith"),
    ):
        for variant in variants.split():
            vanilla[f"villager/{layer}/{variant}"] = "villager"
    for key, rig in sorted(vanilla.items()):
        name = f"assets/minecraft/textures/entity/{key}.png"
        meta = name + ".mcmeta"
        yield name, rig, jar.read(name), jar.read(meta) if meta in jar.NameToInfo else None
    custom = {"bench_golem": "bench_golem"}
    for variant in "crusher line_fitter miller ore_dresser presswright sawyer smelter washer".split():
        custom["villager/profession/" + variant] = "villager"
    for key, rig in sorted(custom.items()):
        path = assets / "textures/entity" / (key + ".png")
        meta = path.with_suffix(".png.mcmeta")
        name = f"assets/coppermine/textures/entity/{key}.png"
        yield name, rig, path.read_bytes(), meta.read_bytes() if meta.exists() else None


def build(minecraft_jar, workshop_sources, uv_csv, *, assets=ASSETS):
    """Return {tier: {zip entry: bytes}} and a receipt per PNG. No filesystem writes."""
    trace = uv_csv.read_bytes()
    verify_uv(trace)
    trace_hash = digest(trace)
    swatches, sheet = materials(workshop_sources)
    tiers = {size: {} for size in TIERS}
    receipts = {}
    with ZipFile(minecraft_jar) as jar:
        if json.loads(jar.read("version.json")).get("id") != "1.21.1":
            raise ValueError("Expected the Minecraft 1.21.1 client JAR")
        for name, rig, data, meta in sources(jar, assets):
            if meta is not None:
                info = json.loads(meta)
                if (rig != "villager" or not isinstance(info, dict) or set(info) != {"villager"}
                        or not isinstance(info["villager"], dict)
                        or info["villager"] not in ({"hat": "partial"}, {"hat": "full"}, {"hat": "none"})):
                    raise ValueError(f"Review custom entity metadata for {name}")
            outputs = fitted(data, rig, swatches)
            for size, image in outputs.items():
                tiers[size][name] = image
                if meta is not None:
                    tiers[size][name + ".mcmeta"] = meta
            receipts[name] = dict(method="registered materials", rig=rig, source=digest(data),
                                  dimensions=LAYOUTS[rig][0], material=sheet, uv=trace_hash,
                                  output={str(k): digest(v) for k, v in outputs.items()})
            if meta is not None:
                receipts[name]["metadata"] = digest(meta)
    return tiers, receipts
