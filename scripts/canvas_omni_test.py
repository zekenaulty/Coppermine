"""Regression checks for the reviewed 16x base and two larger Omni-Tool sets."""
from io import BytesIO
import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest

from PIL import Image

import canvas_omni as omni
import canvas_publish as publish


class OmniLayers(unittest.TestCase):
    def test_base_and_editions_cover_the_actual_models(self):
        resources = omni.ROOT / "coppermine/src/main/resources"
        models = resources / "assets/coppermine/models/item/omni"
        frames = {"drive_bearing": 4, "drive_fixed": 4, "wrench_cog": 16}
        for size in omni.EDITIONS:
            layers = omni.sprites(size)
            self.assertEqual(83, len(layers))
            for name, data in layers.items():
                if size == 16:
                    self.assertEqual((resources / name).read_bytes(), data)
                if name.endswith(".png"):
                    stem = Path(name).stem
                    with Image.open(BytesIO(data)) as image:
                        self.assertEqual((size, size * frames.get(stem, 1)), image.size, name)
                    self.assertEqual(stem in frames, name + ".mcmeta" in layers)
            for path in models.glob("*.json"):
                for ref in json.loads(path.read_bytes())["textures"].values():
                    self.assertIn("assets/coppermine/textures/" + ref.split(":")[1] + ".png", layers, path)
        for part in ("blade", "temper_copper", "temper_iron", "temper_deepslate", "temper_gold",
                     "temper_redstone", "temper_obsidian", "temper_diamond", "temper_netherite"):
            for view, suffix in (("gui", ""), ("held", "_face")):
                model = json.loads((models / f"{part}_{view}.json").read_bytes())
                self.assertIn("coppermine:item/omni/" + part + suffix, model["textures"].values())

    def test_selective_animation_and_static(self):
        name = omni.PREFIX + "omni/drive_fixed.png"
        self.assertEqual({name, name + ".mcmeta"}, set(omni.sprites(32, ["coppermine:item/omni/drive_fixed"])))
        self.assertEqual({omni.PREFIX + "omni/blade.png"}, set(omni.sprites(16, ["coppermine:item/omni/blade"])))
        self.assertFalse(omni.sprites(64, ["minecraft:item/iron_ingot"]))
        self.assertFalse(omni.sprites(128))

    def test_wrong_source_and_mixed_output(self):
        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            (root / "scripts").mkdir()
            (root / "scripts/canvas_approved.json").write_bytes(publish.APPROVAL_FILE.read_bytes())
            path = root / "art-and-assets/copper-canvas/omni/32/omni/blade.png"
            path.parent.mkdir(parents=True)
            path.write_bytes(b"old")
            with self.assertRaisesRegex(ValueError, "Unreviewed"):
                omni.sprites(32, ["coppermine:item/omni/blade"], root)
            drive = omni.PREFIX + "omni/drive_fixed.png"
            selected = omni.sprites(16, ["coppermine:item/omni/drive_fixed"])
            for name, data in selected.items():
                target = root / name
                target.parent.mkdir(parents=True, exist_ok=True)
                target.write_bytes(data)
            omni.check_folder(root, 16, selected, whole=False)
            with self.assertRaisesRegex(ValueError, "Stale"):
                omni.check_folder(root, 64, {}, whole=True)
            (root / drive).unlink()
            with self.assertRaisesRegex(ValueError, "missing"):
                omni.check_folder(root, 16, {}, whole=True)
            (root / drive).write_bytes(selected[drive])
            blade = omni.PREFIX + "omni/blade.png"
            (root / blade).write_bytes(omni.sprites(16)[blade])
            (root / (blade + ".mcmeta")).write_bytes(b"{}")
            with self.assertRaisesRegex(ValueError, "Unexpected"):
                omni.check_folder(root, 16, {}, whole=True)

    def test_publisher_preserves_history_and_checks_each_new_member(self):
        prior = dict(channel="test", version="0035")
        for size in omni.EDITIONS:
            entries = {n: t[str(size)] for n, t in publish.approvals(prior)["members"].items() if t[str(size)]}
            publish.check_approved_members(prior, size, entries)
            for spec in (dict(channel="test", version="0036"), dict(channel="release", version="1.0.0")):
                full = entries | {k: v[str(size)] for k, v in omni.pins(omni.ROOT).items()}
                publish.check_approved_members(spec, size, full)
                for key in full.keys() - entries.keys():
                    with self.assertRaisesRegex(ValueError, "Missing or changed"):
                        publish.check_approved_members(spec, size, full | {key: "old"})
                with self.assertRaisesRegex(ValueError, "Unexpected static"):
                    publish.check_approved_members(spec, size, full | {omni.PREFIX + "omni/blade.png.mcmeta": "old"})
