"""Finished private plates. Each contains the exact reviewed sizes stacked vertically."""
from io import BytesIO
import json
from pathlib import Path
from PIL import Image

from hashlib import sha256

PLAN = Path(__file__).resolve().parents[2] / "art-and-assets/copper-canvas/plans/icon-approved.json"
SHEET = "74b1502ee39a1389bc3f49cac47e5f4f06e6b610ffdb38d276d4c16c96a756e7"
RECIPE = "ed087f29bc7d35b2ace33ffa1e1d4024c7106059db5d3427b2f1900fe9f2f296"


def digest(data):
    return sha256(data).hexdigest()


def checked(path, pin):
    data = path.read_bytes()
    if digest(data) != pin:
        raise ValueError("Unexpected approved icon inventory")
    return BytesIO(data)



KIND = 'reviewed_icon'
CONFIG = json.load(checked(PLAN,
                           'a2632235bc4063f6d0934080d834042e8ef208a54462e1ffea22154fe0069eb1'))


def record(name):
    return dict(resource=name, kind=KIND, recipe=RECIPE, material=SHEET, **CONFIG[name])


def validate(records):
    seen = {name for name, row in records.items() if row.get('kind') == KIND}
    if not seen and not records.keys() & CONFIG.keys():
        return  # older snapshots inherit all three
    if seen != CONFIG.keys() or any(records[name] != record(name) for name in CONFIG):
        raise ValueError("Expected exactly the three approved icon records")


def provider(raw, spec):
    if not raw or digest(raw) != spec['source']:
        raise ValueError("Icon provider changed")
    return Image.open(BytesIO(raw)).convert('RGBA')


def read(name, plate, raw, size):
    spec = CONFIG[name]
    source = provider(raw, spec)
    widths = {int(n): source.width * int(n) // 16 for n in spec['sizes']}
    if plate.mode != 'RGBA' or plate.size != (max(widths.values()), sum(widths.values())):
        raise ValueError("Unexpected icon plate")
    y = 0
    selected = None
    for n, width in widths.items():
        tile = plate.crop((0, y, width, y + width))
        y += width
        if digest(tile.tobytes()) != spec['sizes'][str(n)] or tile.getchannel('A').tobytes() != (
                source.getchannel('A').resize(tile.size, Image.Resampling.NEAREST).tobytes()):
            raise ValueError("Icon pixels or geometry changed")
        if n == size:
            stream = BytesIO()
            tile.save(stream, 'PNG')
            selected = stream.getvalue()
    return selected  # 16x effect UI is inherited
