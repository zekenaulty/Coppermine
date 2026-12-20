"""Offline UV registration tests with no game installation or paid requests."""
from io import BytesIO
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
from zipfile import ZipFile

try:
    from PIL import Image
    from art import entity_materials as em
except ModuleNotFoundError as error:
    if error.name not in ("PIL", "numpy"):
        raise
    raise unittest.SkipTest("The entity material tools require Pillow and NumPy") from None


WORKSHOP = Path(__file__).resolve().parents[1] / "art-and-assets/2026-12-19/Copperline-art-sources.zip"


class MaterialTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.swatches, cls.sheet = em.materials(WORKSHOP)

    def test_face_registration_and_tint(self):
        self.assertEqual(len(self.swatches), 9)
        base = Image.new("RGBA", (64, 32))
        base.paste((150, 150, 150, 255), (0, 0, 32, 32))
        base.paste((200, 90, 12, 255), (32, 0, 48, 32))
        base.putpixel((63, 31), (40, 90, 200, 8))
        outputs = em.fitted(em.png(base), "creeper", self.swatches)
        self.assertEqual(set(outputs), {16, 32, 64})
        for size, data in outputs.items():
            with Image.open(BytesIO(data)) as image:
                self.assertEqual(image.size, (4 * size, 2 * size))
                guide = base.resize(image.size, Image.Resampling.NEAREST)
                self.assertEqual(guide.getchannel("A").tobytes(), image.getchannel("A").tobytes())
                self.assertNotEqual(guide.tobytes(), image.tobytes())
                # Directly adjacent atlas regions must never tint a neutral component.
                left = image.crop((0, 0, 2 * size, 2 * size))
                self.assertEqual(left.getchannel("R").tobytes(), left.getchannel("G").tobytes())
                self.assertEqual(left.getchannel("B").tobytes(), left.getchannel("G").tobytes())

    def test_bad_mask_and_dimensions(self):
        with self.assertRaisesRegex(ValueError, "Empty"):
            em.fitted(em.png(Image.new("RGBA", (64, 32))), "creeper_armor", self.swatches)
        with self.assertRaisesRegex(ValueError, "layout"):
            em.fitted(em.png(Image.new("RGB", (64, 64), "blue")), "creeper_armor", self.swatches)

    def test_uv_trace_pins_part_face_corner_and_winding(self):
        header = b"Rig,Part,Cube,Face,Corner,U,V,X\n"
        row = b"test,/head,0,1,2,0.125,0.0,0.25\n"
        expected = em.digest(b'[["/head","0","1","2","0.125","0.0"]]')
        with patch.object(em, "LAYOUTS", {"test": ((64, 64), expected)}):
            em.verify_uv(header + row)
            em.verify_uv(header + row.replace(b"0.25", b"0.75"))
            for changed in (b"", row + row, row.replace(b"0.125", b"0.5"), row.replace(b"head", b"hat")):
                with self.assertRaisesRegex(ValueError, "UV layout"):
                    em.verify_uv(header + changed)

    def test_tampered_materials(self):
        target = BytesIO()
        with ZipFile(WORKSHOP) as original, ZipFile(target, "w") as bad:
            for name in ("request.json", "receipt.json"):
                path = "jobs/materials/" + name
                bad.writestr(path, original.read(path))
            bad.writestr("jobs/materials/raw.png", b"changed")
        with self.assertRaisesRegex(ValueError, "sheet hash"):
            em.materials(target)

    def test_villager_hat_and_output_provenance(self):
        key = "assets/minecraft/textures/entity/villager/profession/farmer.png"
        src = em.png(Image.new("RGB", (64, 64), "tan"))
        hat = b'{"villager":{"hat":"full"}}'
        game = BytesIO()
        with ZipFile(game, "w") as archive:
            archive.writestr("version.json", '{"id":"1.21.1"}')
        with tempfile.TemporaryDirectory() as tmp, patch.object(em, "verify_uv"), patch.object(em, "sources") as source:
            trace = Path(tmp) / "uv.csv"
            trace.write_bytes(b"test")
            source.return_value = [(key, "villager", src, hat)]
            tiers, records = em.build(game, WORKSHOP, trace)
            record = records[key]
            self.assertEqual(record["source"], em.digest(src))
            self.assertEqual(record["material"], self.sheet)
            self.assertEqual(record["method"], "registered materials")
            for size, entries in tiers.items():
                self.assertEqual(entries[key + ".mcmeta"], hat)
                self.assertEqual(record["output"][str(size)], em.digest(entries[key]))
            json.dumps(records)
            source.return_value = [(key, "villager", src, b'{"animation":{}}')]
            with self.assertRaisesRegex(ValueError, "metadata"):
                em.build(game, WORKSHOP, trace)
