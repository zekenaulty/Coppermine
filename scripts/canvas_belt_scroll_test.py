"""Offline Mechanical Belt geometry regression for #838. No mod or art downloads."""
import io
import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import Mock, patch
from zipfile import ZipFile

from PIL import Image

import copper_canvas as pack


class BeltScrollTest(unittest.TestCase):
    def setUp(self):
        temp = TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.sources = Mock(index={})
        self.sources.image.return_value = Image.new("RGBA", (16, 32), "white")

    def test_full_face_fits_at_phase_wrap_and_both_ends_match(self):
        self.assertEqual(len(pack.BELT_SCROLLS), 34)
        for size in (16, 32, 64):
            face = Image.new("RGB", (size, size))
            for y in range(size):
                face.paste((y * 3, 50, 30), (0, y, size, y + 1))
            for resource in pack.BELT_SCROLLS:
                with self.subTest(resource=resource, size=size):
                    pack.write_still(resource, face, self.sources, self.root, size)
                    with Image.open(self.root / pack.Sources.entry(resource)) as strip:
                        self.assertEqual(strip.size, (size, 2 * size))
                        pitch = strip.height * (3 if "diagonal" in resource else 4) // 8
                        self.assertLessEqual(size + pitch, strip.height)
                        self.assertEqual(strip.crop((0, 0, size, strip.height - pitch)).tobytes(),
                                         strip.crop((0, pitch, size, strip.height)).tobytes())
                        turn = face.resize((size, pitch), Image.Resampling.LANCZOS)
                        self.assertEqual(strip.crop((0, 0, size, pitch)).tobytes(), turn.tobytes())

    def test_other_consumers_keep_their_painting(self):
        face = Image.new("RGB", (16, 16), "tan")
        for resource in ("create:block/belt", "create:block/belt_offset", "create:block/belt_diagonal",
                         "create:block/bogey/belt_scroll", "create:block/belt/brass_belt_casing",
                         "other:block/belt_scroll", "create:item/belt_connector", "create:block/belt/custom_scroll"):
            pack.write_still(resource, face, self.sources, self.root, 16)
            with Image.open(self.root / pack.Sources.entry(resource)) as result:
                self.assertEqual(face.size, result.size)
                self.assertEqual(face.tobytes(), result.tobytes())
        self.sources.image.assert_not_called()

    def test_provider_drift_or_stale_metadata_fails_before_writing(self):
        resource = "create:block/belt_scroll"
        target = self.root / pack.Sources.entry(resource)
        target.parent.mkdir(parents=True)
        target.write_bytes(b"untouched")
        for source, face, meta in [((16, 16), (16, 16), False), ((16, 32), (16, 32), False),
                                   ((16, 32), (16, 16), True)]:
            self.sources.image.return_value = Image.new("RGBA", source)
            if meta:
                target.with_suffix(".png.mcmeta").write_text('{"animation":{}}')
            with self.assertRaisesRegex(ValueError, "Mechanical Belt"):
                pack.write_still(resource, Image.new("RGB", face), self.sources, self.root, 16)
            self.assertEqual(target.read_bytes(), b"untouched")

    def test_pack_zip_includes_both_painted_and_recoloured_strips(self):
        base = "create:block/belt/white_diagonal_scroll"
        dyed = "create:block/belt/red_diagonal_scroll"
        plain = "create:block/belt_scroll"
        library = pack.canvas.Library(self.root)
        with ZipFile(self.root / "fixture.jar", "w") as jar:
            for name in (base, dyed, plain):
                provider = Image.new("RGB", (16, 32), "red" if name == dyed else "white")
                jar.writestr(pack.Sources.entry(name), pack.canvas.png(provider))
                if name != dyed:
                    master = library.master_path(name)
                    master.parent.mkdir(parents=True, exist_ok=True)
                    Image.new("RGB", (64, 64), "tan").save(master)
                    master.with_suffix(".json").write_text(json.dumps(dict(resource=name, kind="guided", wrap=False)))
        (self.root / "recolored.json").write_text(json.dumps({dyed: base}))
        out, archive = self.root / "out", self.root / "out.zip"
        class FixtureSources(pack.Sources):
            def __init__(self):
                super().__init__(library.root / "unused", library.root, library.root / "unused")

        with patch.object(pack, "MOD_CACHE", self.root), patch.object(pack.canvas, "Library", return_value=library), \
                patch.object(pack, "Sources", FixtureSources):
            pack.main(["pack", str(out), "--size", "32", "--zip", str(archive), "--no-font", "--only", plain, dyed])
        with ZipFile(archive) as result:
            self.assertEqual(set(result.namelist()), {"pack.mcmeta", pack.Sources.entry(plain), pack.Sources.entry(dyed)})
            for name in (plain, dyed):
                with Image.open(io.BytesIO(result.read(pack.Sources.entry(name)))) as strip:
                    self.assertEqual(strip.size, (32, 64))
