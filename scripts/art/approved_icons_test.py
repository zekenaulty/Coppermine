"""Synthetic negative controls for the ordinary producer."""
from hashlib import sha256
from io import BytesIO
from pathlib import Path
from tempfile import TemporaryDirectory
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

    def test_128_inherits_every_icon_without_resampling(self):
        for name in icons.CONFIG:
            side = 18 if 'mob_effect' in name else 8
            widths = [side * int(n) // 16 for n in icons.CONFIG[name]['sizes']]
            raw = BytesIO()
            Image.new('RGBA', (side, side), 'red').save(raw, 'PNG')
            plate = Image.new('RGBA', (max(widths), sum(widths)), 'green')
            sizes = {n: digest(Image.new('RGBA', (w, w), 'green').tobytes())
                     for n, w in zip(icons.CONFIG[name]['sizes'], widths)}
            spec = dict(source=digest(raw.getvalue()), sizes=sizes)
            with self.subTest(name=name), patch.dict(icons.CONFIG, {name: spec}):
                self.assertIsNone(icons.read(name, plate, raw.getvalue(), 128))
                with self.assertRaisesRegex(ValueError, 'Unsupported'):
                    icons.read(name, plate, raw.getvalue(), 256)

    def test_stale_output_cannot_override_inherited_icons(self):
        with TemporaryDirectory() as folder:
            out = Path(folder)
            name = 'minecraft:mob_effect/regeneration'

            def entry(resource):
                return resource.split('/')[-1] + '.png'

            icons.check_output(out, entry, {})
            path = out / entry(name)
            path.write_bytes(b'old')
            with self.assertRaisesRegex(ValueError, 'Stale'):
                icons.check_output(out, entry, {})
            icons.check_output(out, entry, {}, ['minecraft:block/melon_side'])
            with self.assertRaisesRegex(ValueError, 'Changed'):
                icons.check_output(out, entry, {name: b'new'})
            icons.check_output(out, entry, {name: b'old'})
            path.unlink()
            path.with_suffix('.png.mcmeta').write_text('{}')
            with self.assertRaisesRegex(ValueError, 'metadata'):
                icons.check_output(out, entry, {})

    def test_only_legacy_trio_or_full_extension(self):
        self.assertEqual(set(icons.DYES), {f'minecraft:map/decorations/{color}_banner'
                                         for color in ('orange', 'lime', 'cyan', 'yellow')})
        first = {name: icons.record(name) for name in icons.CONFIG}
        added = {name: icons.record(name) for name in icons.DYES}
        icons.validate(first)
        icons.validate(first | added)
        name = next(iter(added))
        self.assertNotEqual(added[name]['material'], icons.SHEET)
        self.assertNotEqual(added[name]['recipe'], icons.RECIPE)
        for wrong in (added, first | {name: added[name]},
                      first | added | {name: dict(added[name], recipe=icons.RECIPE)},
                      first | added | {'minecraft:map/decorations/green_banner': added[name]}):
            with self.assertRaises(ValueError):
                icons.validate(wrong)

    def test_banner_plate_and_stale_128(self):
        name = next(iter(icons.DYES))
        plate = Image.new('RGBA', (32, 56))
        raw = BytesIO()
        Image.new('RGBA', (8, 8), 'red').save(raw, 'PNG')
        sizes = {}
        y = 0
        for n in (16, 32, 64):
            tile = Image.new('RGBA', (n//2, n//2), 'red')
            sizes[str(n)] = digest(tile.tobytes())
            plate.paste(tile, (0, y))
            y += n//2
        spec = dict(plate=digest(plate.tobytes()), source=digest(raw.getvalue()), sizes=sizes)
        with patch.dict(icons.DYES, {name: spec}):
            self.assertIsNone(icons.read(name, plate, raw.getvalue(), 128))
            self.assertEqual(icons.read(name, plate, raw.getvalue(), 16), raw.getvalue())
            plate.putpixel((31, 0), (0, 0, 1, 0))
            with self.assertRaisesRegex(ValueError, 'plate'):
                icons.read(name, plate, raw.getvalue(), 128)
        with TemporaryDirectory() as root:
            (Path(root) / 'stale.png').touch()
            with self.assertRaisesRegex(ValueError, 'Stale'):
                icons.check_output(Path(root), lambda _: 'stale.png', {}, [name])

    def test_revisions_are_a_complete_cumulative_batch(self):
        poison = 'minecraft:mob_effect/poison'
        self.assertEqual(set(icons.REVISIONS), {poison, 'minecraft:map/decorations/green_banner',
                                               'minecraft:map/decorations/purple_banner'})
        records = {name: icons.record(name) for name in icons.ALL}
        icons.validate(records)
        for name in records:
            with self.subTest(missing=name), self.assertRaisesRegex(ValueError, 'complete'):
                icons.validate({k: v for k, v in records.items() if k != name})
        for name in icons.REVISIONS:
            row = records[name]
            self.assertEqual(row['material'], icons.SHEET if name == poison else icons.BATCH['material'])
            self.assertEqual(list(row['sizes']), ['32', '64'] if name == poison else ['16', '32', '64'])
            for field in ('style', 'source', 'material', 'recipe', 'sizes', 'plate', 'kind'):
                with self.subTest(field=field), self.assertRaisesRegex(ValueError, 'complete'):
                    icons.validate(records | {name: row | {field: 'foreign'}})

    def test_poison_checks_both_cells_even_at_inherited_sizes(self):
        name = 'minecraft:mob_effect/poison'
        source = BytesIO()
        Image.new('RGBA', (18, 18), 'green').save(source, 'PNG')
        plate = Image.new('RGBA', (72, 108))
        sizes = {}
        for n, y, w in [(32, 0, 36), (64, 36, 72)]:
            tile = Image.new('RGBA', (w, w), 'green')
            plate.paste(tile, (0, y))
            sizes[str(n)] = digest(tile.tobytes())
        spec = dict(source=digest(source.getvalue()), plate=digest(plate.tobytes()), sizes=sizes)
        with patch.dict(icons.REVISIONS, {name: spec}):
            for n in (16, 128):
                self.assertIsNone(icons.read(name, plate, source.getvalue(), n))
            for n in (32, 64):
                raw = icons.read(name, plate, source.getvalue(), n)
                self.assertEqual(digest(Image.open(BytesIO(raw)).tobytes()), sizes[str(n)])
            with self.assertRaisesRegex(ValueError, 'provider'):
                icons.read(name, plate, b'wrong', 16)
            plate.putpixel((71, 107), (0, 0, 0, 0))
            with self.assertRaisesRegex(ValueError, 'plate'):
                icons.read(name, plate, source.getvalue(), 128)
            spec['plate'] = digest(plate.tobytes())
            sizes['64'] = digest(plate.crop((0, 36, 72, 108)).tobytes())
            with self.assertRaisesRegex(ValueError, 'geometry'):
                icons.read(name, plate, source.getvalue(), 16)

    def test_missing_or_orphan_plate_before_selection(self):
        with TemporaryDirectory() as directory:
            def path(name):
                return Path(directory) / (name.split('/')[-1] + '.png')
            records = {name: icons.record(name) for name in icons.SEVEN}
            for name in records:
                path(name).touch()
            icons.validate(records, path)
            path('minecraft:mob_effect/poison').touch()
            with self.assertRaisesRegex(ValueError, 'unexpected'):
                icons.validate(records, path)
            path('minecraft:mob_effect/poison').unlink()
            path('minecraft:map/decorations/lime_banner').unlink()
            with self.assertRaisesRegex(ValueError, 'Missing'):
                icons.validate(records, path)

    def test_stale_revision_and_metadata_on_inheritance(self):
        for name in icons.REVISIONS:
            with TemporaryDirectory() as directory:
                path = Path(directory) / 'tile.png'
                path.write_bytes(b'old')
                with self.assertRaisesRegex(ValueError, 'Stale'):
                    icons.check_output(path.parent, lambda _: path.name, {}, [name])
                path.unlink()
                path.with_suffix('.png.mcmeta').touch()
                with self.assertRaisesRegex(ValueError, 'metadata'):
                    icons.check_output(path.parent, lambda _: path.name, {}, [name])
