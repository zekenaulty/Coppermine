"""Synthetic negative controls for the ordinary producer."""
from hashlib import sha256
from io import BytesIO
from unittest import TestCase
from unittest.mock import patch

from PIL import Image

from art import approved_icons as icons


def digest(b):
    return sha256(b).hexdigest()


class ApprovedIconsTest(TestCase):
    def test_complete_set_or_legacy(self):
        records = {name: icons.record(name) for name in icons.CONFIG}
        icons.validate({})
        icons.validate(records)
        name = next(iter(records))
        with self.assertRaises(ValueError):
            icons.validate({name: records[name]})
        with self.assertRaises(ValueError):
            icons.validate({**records, name: dict(records[name], material='changed')})
        with self.assertRaises(ValueError):
            icons.validate({**records, "minecraft:mob_effect/other": records[name]})

    def test_exact_eligibility(self):
        heart = 'minecraft:mob_effect/regeneration'
        self.assertEqual(set(icons.CONFIG), {heart, 'minecraft:map/decorations/red_banner',
                                            'minecraft:map/decorations/blue_banner'})
        for name, spec in icons.CONFIG.items():
            self.assertEqual(list(spec['sizes']), ['32', '64'] if name == heart else ['16', '32', '64'])

    def test_cutout_and_provider_guards(self):
        name = 'minecraft:mob_effect/regeneration'
        raw = BytesIO()
        Image.new('RGBA', (18, 18), 'red').save(raw, 'PNG')
        plate = Image.new('RGBA', (72, 108), 'green')
        spec = dict(source=digest(raw.getvalue()), sizes={str(n): digest(Image.new(
            'RGBA', (w, w), 'green').tobytes()) for n, w in [(32, 36), (64, 72)]})
        with patch.dict(icons.CONFIG, {name: spec}):
            self.assertIsNone(icons.read(name, plate, raw.getvalue(), 16))
            self.assertEqual(Image.open(BytesIO(icons.read(name, plate, raw.getvalue(), 32))).size, (36, 36))
            with self.assertRaisesRegex(ValueError, 'provider'):
                icons.read(name, plate, b'bad', 32)
            with self.assertRaisesRegex(ValueError, 'plate'):
                icons.read(name, plate.convert('RGB'), raw.getvalue(), 64)
            plate.putpixel((0, 0), (0, 0, 0, 0))
            with self.assertRaisesRegex(ValueError, 'geometry'):
                icons.read(name, plate, raw.getvalue(), 64)
            spec['sizes']['32'] = digest(plate.crop((0, 0, 36, 36)).tobytes())
            with self.assertRaisesRegex(ValueError, 'geometry'):
                icons.read(name, plate, raw.getvalue(), 32)
