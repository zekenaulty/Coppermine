"""Exercise drafting registration on a controlled sheet and the locked model paths."""
from io import BytesIO
import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from zipfile import ZipFile

try:
    import numpy as np
    from PIL import Image
except ImportError:
    raise unittest.SkipTest("Drafting checks need NumPy and Pillow") from None

from art import drafting as d
from art.texture_sheets import digest, png


def masters(root):
    info = {}
    for name, color in (("sheet", "#004587"), ("vellum", "#203c40")):
        raw = png(Image.new("RGB", (768, 768), color))
        (root / f"{name}.png").write_bytes(raw)
        info[name] = dict(sha256=digest(raw), prompt="test paper")
    (root / "selection.json").write_text(json.dumps(info))
    return d.load(root)


class DraftingTests(unittest.TestCase):
    def setUp(self):
        temp = TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.work = masters(self.root)

    def test_opt_in_and_replay_checks(self):
        self.assertEqual(d.load(None), {})
        self.assertEqual(self.work.keys(), d.SOURCES.keys())
        (self.root / "sheet.png").write_bytes(b"replacement")
        with self.assertRaisesRegex(ValueError, "undocumented"):
            d.load(self.root)
        (self.root / "selection.json").write_text('{"sheet": {}, "sheet": {}}')
        with self.assertRaisesRegex(ValueError, "Duplicate"):
            d.load(self.root)

    def test_receipts_reject_missing_and_mixed_layers(self):
        records = {}
        for key, (_, info) in self.work.items():
            record = dict(info, source=d.SOURCES[key])
            if key == d.PAPER:
                record.update(method=d.PAPER_METHOD, native=[256, 256])
            else:
                record.update(method=d.BOARD_METHOD, pixels=768//d.BOARDS[key][1])
            records[key] = record
        d.verify(records)
        paper = records.pop(d.PAPER)
        with self.assertRaisesRegex(ValueError, "Incomplete"):
            d.verify(records)
        records[d.PAPER] = dict(paper, selection="c"*64)
        with self.assertRaisesRegex(ValueError, "inconsistent"):
            d.verify(records)
        records[d.PAPER] = paper
        records[next(iter(d.BOARDS))]["pixels"] += 1
        with self.assertRaisesRegex(ValueError, "Invalid"):
            d.verify(records)

    def test_masks_detail_limit_and_native_background(self):
        for key in self.work:
            edge, blocks = (256, 16) if key == d.PAPER else d.BOARDS[key][:2]
            im = Image.new("RGBA", (edge, edge))
            im.paste((104, 150, 200, 255), (0, 0, blocks*16, blocks*16))
            raw = png(im)
            row = {"SHA-256": digest(raw), "Width": edge, "Height": edge, "Animated": "False"}
            with patch.dict(d.SOURCES, {key: digest(raw)}):
                outputs, record = d.render(self.work[key], key, row, raw, None, (16, 32, 64, 256, 512))
                with self.assertRaisesRegex(ValueError, "mask"):
                    d.render(self.work[key], key, row, raw, b"{}", (16,))
            if key == d.PAPER:
                self.assertEqual(len(set(outputs.values())), 1)
                self.assertEqual(record["native"], [256, 256])
                continue
            self.assertEqual(record["pixels"], 768//blocks)
            for tier, data in outputs.items():
                n = tier if tier*blocks <= 768 else 64
                face = Image.open(BytesIO(data))
                self.assertEqual(face.size, (n*edge//16,)*2)
                self.assertEqual(face.getbbox(), (0, 0, n*blocks, n*blocks))
                self.assertEqual(data == outputs[64], n == 64)

    def test_paper_is_dark_and_respects_grid(self):
        paper = self.work[d.PAPER][0]
        source = Image.new("RGB", (256, 256), "#3c424b")
        source.paste("#262e36", (0, 0, 1, 256))
        tile = np.asarray(Image.open(BytesIO(d._paper(paper, source))))
        self.assertTrue((tile[:, 0, :3] < tile[:, 1, :3]).all())
        with self.assertRaisesRegex(ValueError, "bright"):
            d._paper(Image.new("RGB", (256, 256), "white"), source)

    def test_quest_heading_is_the_only_theme_override(self):
        self.assertEqual(d.TASK_LABEL.decode().splitlines(), ["[*]", "tasks_text_color: #78CFFF"])
        root = Path(__file__).resolve().parents[1] / ".local/mod-cache/coppermine"
        jars = list(root.glob("ftb-quests-*.jar"))
        if not jars:
            self.skipTest("Needs the locked FTB Quests JAR")
        with ZipFile(jars[0]) as jar:
            theme = jar.read(d.QUEST_THEME).decode()
        self.assertRegex(theme, r"(?m)^tasks_text_color:\s+#5555FF\s*$")

    def test_locked_board_uv_and_station_flag(self):
        jars = list((Path(__file__).resolve().parents[1] / ".local/mod-cache/coppermine").glob("create-1.21.1-*.jar"))
        if not jars:
            self.skipTest("Needs the locked game Create JAR")
        with ZipFile(jars[0]) as jar:
            for key, (edge, blocks, sha) in d.BOARDS.items():
                self.assertEqual(digest(jar.read(key)), sha)
                name = Path(key).stem
                model = json.loads(jar.read(f"assets/create/models/entity/crafting_{name}.json"))
                faces = model["elements"][0]["faces"]
                span = 16*blocks*16/edge
                self.assertEqual(faces["up"]["uv"], [0, 0, span, span])
                for side in ("east", "west", "north", "south"):
                    l, t, r, b = faces[side]["uv"]
                    self.assertEqual(min(abs(r-l), abs(b-t)), 16/edge)
            flag = json.loads(jar.read("assets/create/models/block/track_station/flag_assemble.json"))
            self.assertEqual(flag["textures"]["1"], "create:entity/blueprint_small")
            self.assertTrue(any(face.get("uv") == [2, 1, 6, 7] for el in flag["elements"]
                                for face in el["faces"].values() if face["texture"] == "#1"))


if __name__ == "__main__":
    unittest.main()
