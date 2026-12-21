"""Exercise the original-only import to private fitted-pack boundary without a client."""
from argparse import Namespace
from contextlib import redirect_stdout
from io import BytesIO, StringIO
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
from zipfile import ZipFile

try:
    import numpy
    from PIL import Image
except ImportError:
    raise unittest.SkipTest("Install the optional Pillow and NumPy texture tools") from None

import texture_collection as collection
import texture_tiers as tiers
from art import pack_finishes
from art.texture_sheets import digest, png


def sample(name="block/marble", color=(120, 91, 76, 255), animation=False):
    source = Image.new("RGBA", (16, 32 if animation else 16), color)
    source.putpixel((0, 0), (31, 31, 31, color[3] // 2))
    if animation:
        source.paste((72, 73, 72, 128), (0, 16, 16, 32))
    data = png(source)
    row = dict(Texture=name, Namespace="minecraft", Category=name.split("/")[0],
               Animated=str(animation))
    row["SHA-256"] = digest(data)
    return row, data, b'{"animation":{"frames":[1,0,1],"frametime":4}}' if animation else None


class FinishTests(unittest.TestCase):
    def setUp(self):
        self.swatches = [Image.linear_gradient("L")] * 9

    def test_exact_material_registrations_are_unique(self):
        self.assertIs(collection.ROUTES[("minecraft", "entity/illager/vex")], collection.raider_materials)
        self.assertIs(collection.ROUTES[("create", "map/decorations/station")], collection.map_markers)
        with self.assertRaisesRegex(ValueError, "Multiple material renderers"):
            collection.material_routes([collection.map_markers, collection.map_markers])

    def test_protected_layouts(self):
        for example in (sample("colormap/grass"), sample("models/armor"), sample("block/water_flow"),
                        sample("block/destroy_stage_1"), sample(color=(0, 0, 0, 0))):
            outputs, reason = pack_finishes.render(*example, self.swatches)
            self.assertIsNone(outputs)
            self.assertTrue(reason)
        row, data, _ = sample()
        for meta in (b'{"animation":{"width":4}}', b'{"custom":true}'):
            self.assertIsNone(pack_finishes.render(row, data, meta, self.swatches)[0])

    def test_light_colored_items_are_not_debug_light_levels(self):
        swatch = sample("icons/color_blank")[0] | {"Namespace": "ftblibrary"}
        self.assertEqual(pack_finishes.role(swatch), "runtime color swatch")
        for level in range(16):
            self.assertEqual(pack_finishes.role(sample(f"item/light_{level:02}")[0]),
                             "renderer mask or technical icon")
        for dye in ("blue", "gray"):
            for item in ("dye", "candle"):
                self.assertIsNone(pack_finishes.role(sample(f"item/light_{dye}_{item}")[0]))

    def test_animated_mask_and_neutral_pixels(self):
        row, data, meta = sample(animation=True)
        output, kind = pack_finishes.render(row, data, meta, self.swatches)
        self.assertEqual(kind, "registered animation")
        with Image.open(BytesIO(data)) as src:
            for n in tiers.CORE:
                with Image.open(BytesIO(output[n])) as im:
                    self.assertEqual(im.size, (n, 2*n))
                    expected = src.getchannel("A").resize(im.size, Image.Resampling.NEAREST)
                    self.assertEqual(im.getchannel("A").tobytes(), expected.tobytes())
                    self.assertEqual(len(set(im.getpixel((0, 0))[:3])), 1)
                    self.assertNotEqual(im.getpixel((5, 5)), im.getpixel((5, 5+n)))

    def test_restored_layer_preserves_shipped_pixels_masks_and_timing(self):
        path = "assets/coppermine/textures/block/mill.png"
        row, data, meta = sample(animation=True)
        with Image.open(BytesIO(data)) as source:
            outputs = {n: png(source.resize((n, 2*n), Image.Resampling.NEAREST)) for n in tiers.CORE}
        record = {"method": "restored workshop animation"}
        incoming = (outputs, meta, record)
        self.assertEqual(collection.restore(path, incoming, data, meta), (outputs, record))
        with self.assertRaisesRegex(ValueError, "timing"):
            collection.restore(path, incoming, data, None)
        with self.assertRaisesRegex(ValueError, "default"):
            collection.restore(path, incoming, sample(color=(255, 0, 0, 255), animation=True)[1], meta)
        outputs[64] = png(Image.new("RGBA", (64, 128)))
        with self.assertRaisesRegex(ValueError, "block mask"):
            collection.restore(path, incoming, data, meta)
        self.assertFalse(collection.workshop_layers(None, None))
        with self.assertRaisesRegex(ValueError, "both"):
            collection.workshop_layers(Path("missing"), None)

    def test_layer_export_and_replay(self):
        with tempfile.TemporaryDirectory() as tmp, redirect_stdout(StringIO()):
            root = Path(tmp)
            args = Namespace(out=root / "preview", painted=root / "tiers", inventory=root / "list",
                             original=root / "src", workshop_sources=None, minecraft_jar=None,
                             mod_cache=None, uv_csv=None)
            args.inventory.write_bytes(b"snapshot")
            args.original.mkdir()
            name = "assets/minecraft/textures/block/marble.png"
            painted = png(Image.new("RGBA", (64, 64), "salmon"))
            files = {"pack.mcmeta": b'{"pack":{"pack_format":34}}', name: painted}
            (args.original / tiers.PRIMARY).write_bytes(tiers.zip_bytes(files))
            tiers.export(args.original, args.painted)
            rows = [sample(), sample("item/clock", animation=True), sample("font/test")]
            args.gallery = root / "gallery"
            folder = args.gallery / "postcards"
            folder.mkdir(parents=True)
            wall = png(Image.new("RGBA", (320, 160), "gold"))
            (folder / "sheet.png").write_bytes(wall)
            (folder / "selection.json").write_text(json.dumps(dict(
                images={"sea": [0, 0, 320, 160]}, sha256=digest(wall), prompt="A ship")))
            row, data, meta = sample("painting/sea")
            rows.append((row | dict(Width="32", Height="16"), data, meta))
            with (patch.object(collection, "verified_sources", return_value=rows),
                  patch.object(collection.wood_species, "build", return_value={}),
                  patch.object(collection.entity_materials, "materials", return_value=(self.swatches, "sig")),
                  patch.object(collection.entity_materials, "build", return_value=({}, {}))):
                result = collection.build(args)
                self.assertEqual(result, collection.build(args))
                receipt = json.loads((args.out / "layer-manifest.json").read_bytes())
                self.assertEqual(receipt["entries"], result)
                self.assertEqual(receipt["counts"], {"dedicated painting": 1, "registered animation": 1,
                                                     "inherited": 1, "original wall art": 1})
                self.assertIn("1 painted sprites and 1 gallery textures", (args.out / "index.html").read_text(encoding="utf8"))
                for size in tiers.CORE:
                    pack = args.out / f"Copperline-Original-{size}x.zip"
                    self.assertEqual(receipt["tiers"][str(size)]["sha256"], digest(pack.read_bytes()))
                    with ZipFile(pack) as archive:
                        scene = archive.read("assets/minecraft/textures/painting/sea.png")
                        self.assertEqual(Image.open(BytesIO(scene)).size, (2*size, size))
                        path = "assets/minecraft/textures/item/clock.png"
                        self.assertEqual(archive.read(path + ".mcmeta"), rows[1][2])
                        self.assertEqual(digest(archive.read(path)), result[path]["output"][str(size)])
                        self.assertNotIn("assets/minecraft/textures/font/test.png", archive.namelist())
                        if size == 64:
                            self.assertEqual(archive.read(name), painted)
                pack.write_bytes(b"previous work")
                with self.assertRaisesRegex(ValueError, "Keeping existing"):
                    collection.build(args)
                self.assertEqual(pack.read_bytes(), b"previous work")
                (args.original / tiers.PRIMARY).write_bytes(b"old library")
                with self.assertRaisesRegex(ValueError, "different original"):
                    collection.build(args)
                (args.painted / tiers.PRIMARY).write_bytes(b"tampered")
                with self.assertRaisesRegex(ValueError, "Changed 64x"):
                    collection.build(args)
