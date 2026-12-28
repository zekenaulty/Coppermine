"""Offline incremental packing with synthetic textures and a disposable edition."""

from hashlib import sha256
from io import BytesIO
from pathlib import Path
import shutil
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from zipfile import ZIP_DEFLATED, ZipFile

from PIL import Image

import canvas_patch as packs


HEADER = "pack.mcmeta"
PNG = "assets/minecraft/textures/block/lamp.png"
META = PNG + ".mcmeta"
OTHER = "assets/create/textures/block/plate.png"
NEW = "assets/create/textures/block/plate_top.png"


def strip(colour):
    stream = BytesIO()
    Image.new("RGB", (16, 32), colour).save(stream, "PNG")
    return stream.getvalue()


class PatchTest(unittest.TestCase):
    def setUp(self):
        work = TemporaryDirectory()
        self.addCleanup(work.cleanup)
        self.root = Path(work.name)
        self.base = self.root / "original.zip"
        self.folder = self.root / "fresh"
        self.out = self.root / "patched.zip"
        self.before = {
            "licenses/NOTICE.txt": b"Keep these bytes.\n" * 2000,
            HEADER: b'{"pack":{"pack_format":34,"description":"Test 16x"}}',
            OTHER: strip("white"), PNG: strip("black"), META: b'{"animation":{}}',
        }
        with ZipFile(self.base, "x", ZIP_DEFLATED, compresslevel=1) as archive:
            for name, data in self.before.items():
                archive.writestr(name, data)
        self.original = self.base.read_bytes()
        self.select({HEADER: self.before[HEADER]})

    def select(self, contents):
        for name, data in contents.items():
            path = self.folder / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(data)

    def check_output(self, expected, **options):
        hashes = packs.build(self.base, self.folder, self.out, **options)
        self.assertEqual(hashes, {n: sha256(b).hexdigest() for n, b in expected.items()})
        with ZipFile(self.out) as archive:
            self.assertCountEqual(archive.namelist(), expected.keys())
            self.assertEqual({n: archive.read(n) for n in expected}, expected)
        repeat = self.out.with_name("repeat-" + self.out.name)
        packs.build(self.base, self.folder, repeat, **options)
        self.assertEqual(repeat.read_bytes(), self.out.read_bytes())
        self.assertEqual(self.base.read_bytes(), self.original)

    def reject(self, error, **options):
        with self.assertRaisesRegex(ValueError, error):
            packs.build(self.base, self.folder, self.out, **options)
        self.assertFalse(self.out.exists())
        self.assertEqual(self.base.read_bytes(), self.original)

    def test_changed_png_carries_unchanged_metadata_and_rolls_back(self):
        fresh = {PNG: strip("blue"), META: self.before[META]}
        self.select(fresh)
        self.check_output(self.before | fresh, expect=[PNG])
        for path in (self.base, self.out):
            prior = path.read_bytes()
            with self.assertRaises(FileExistsError):
                packs.build(self.base, self.folder, path, [PNG])
            self.assertEqual(path.read_bytes(), prior)
        self.out = self.root / "overlay.zip"
        self.check_output({HEADER: self.before[HEADER], **fresh}, expect=[PNG], overlay=True)
        self.assertEqual((self.folder / PNG).read_bytes(), fresh[PNG])

    def test_timing_only_overlay_includes_baseline_strip(self):
        timing = b'{"animation":{"frametime":2}}'
        self.select({META: timing})
        self.check_output({HEADER: self.before[HEADER], PNG: self.before[PNG], META: timing},
                          expect=[META], overlay=True)

    def test_add_and_retire(self):
        self.select({NEW: strip("red")})
        self.reject("Orphaned", expect=[NEW], remove=[PNG])
        self.reject("cannot remove", expect=[NEW], remove=[PNG, META], overlay=True)
        kept = {n: data for n, data in self.before.items() if n not in (PNG, META)}
        self.check_output(kept | {NEW: strip("red")}, expect=[NEW], remove=[PNG, META])

    def test_retire_metadata_explicitly(self):
        still = strip("red")
        self.select({PNG: still})
        self.reject("Supply", expect=[PNG])
        self.reject("only in the baseline", expect=[PNG], remove=[NEW])
        self.check_output({n: b for n, b in self.before.items() if n != META} | {PNG: still},
                          expect=[PNG], remove=[META])

    def test_invalid_animation_cannot_ship_with_either_output(self):
        for timing in (b'{"frames":[0,2]}', b'{"height":3}', b'{"frametime":0}',
                       b'{"frames":[{"time":1}]}', b'{"frames":null}', b'{"interpolate":"yes"}', b'[]'):
            self.select({META: b'{"animation":' + timing + b'}'})
            for overlay in (True, False):
                with self.subTest(timing=timing, overlay=overlay):
                    self.reject("Invalid (animation|frame)", expect=[META], overlay=overlay)

    def test_unchanged_timing_checked_against_shorter_new_strip(self):
        self.before[META] = b'{"animation":{"frames":[0,1]}}'
        with ZipFile(self.base, "w") as base:
            for name, data in self.before.items():
                base.writestr(name, data)
        self.original = self.base.read_bytes()
        single = BytesIO()
        Image.new("RGB", (16, 16), "red").save(single, "PNG")
        self.select({PNG: single.getvalue(), META: self.before[META]})
        self.reject("Invalid frame", expect=[PNG])

    def test_exact_change_set(self):
        self.reject("Missing or unchanged", expect=[PNG])
        self.select({PNG: self.before[PNG], META: self.before[META]})
        self.reject("Missing or unchanged", expect=[PNG])
        self.select({META: b"[]"})
        self.reject("Invalid resource metadata", expect=[META])
        self.select({PNG: strip("red"), META: b'{"animation":{"frametime":2}}'})
        self.reject("Unexpected changes", expect=[PNG])
        self.reject("only in the baseline", expect=[PNG], remove=[META])
        self.select({OTHER: self.before[OTHER]})
        self.reject("Unrelated", expect=[PNG, META])
        self.select({HEADER: b"other edition"})
        self.reject("pack.mcmeta", expect=[PNG, META])

    def test_unsafe_paths_and_duplicates(self):
        self.select({OTHER: strip("red")})
        for name in ("/absolute", "../up", "a/./b", "a//b", "a\\b", "C:/abs", "a\nb", OTHER.upper()):
            with self.subTest(name=name), patch.object(packs, "copy_compressed_entries") as copy:
                with ZipFile(self.base, "w") as archive:
                    for path in (HEADER, OTHER, name):
                        archive.writestr(path, self.before.get(path, b"oops"))
                with self.assertRaisesRegex(ValueError, "Unsafe|Duplicate"):
                    packs.build(self.base, self.folder, self.out, [OTHER], copy_compressed=True)
                copy.assert_not_called()
                self.assertFalse(self.out.exists())
        with self.assertWarns(UserWarning), ZipFile(self.base, "w") as archive:
            archive.writestr(HEADER, self.before[HEADER])
            archive.writestr(OTHER, b"first")
            archive.writestr(OTHER, b"duplicate")
        with self.assertRaisesRegex(ValueError, "Duplicate"):
            packs.build(self.base, self.folder, self.out, [OTHER])
        with self.assertRaisesRegex(ValueError, "outside"):
            packs.build(self.base, self.folder, self.folder / "patch.zip", [OTHER])

    def test_incorrect_copy_never_published(self):
        def broken_copy(baseline, pending, keep):
            with ZipFile(pending, "x") as archive:
                for name in keep:
                    archive.writestr(name, b"wrong")

        self.select({OTHER: strip("red")})
        with patch.object(packs, "copy_compressed_entries", broken_copy):
            self.reject("differs from planned bytes", expect=[OTHER], copy_compressed=True)

    @unittest.skipUnless(shutil.which("zip"), "optional Info-ZIP executable unavailable")
    def test_copy_compressed_keeps_the_original_deflate_stream(self):
        self.select({OTHER: strip("red")})
        self.check_output(self.before | {OTHER: strip("red")}, expect=[OTHER], copy_compressed=True)
        # The whole first local record up to the second header, including level-1 deflate data.
        with ZipFile(self.base) as source:
            end = source.infolist()[1].header_offset
        self.assertEqual(self.out.read_bytes()[:end], self.original[:end])


if __name__ == "__main__":
    unittest.main()
