"""Offline visibility and registration checks for map controls and Jade's fill pair."""
from hashlib import sha256
from io import BytesIO
import json
import os
from pathlib import Path
import unittest
from zipfile import ZipFile

try:
    import numpy as np
    from PIL import Image
    from art import entity_materials, navigation_materials as nav
    from art.texture_sheets import png
except ModuleNotFoundError as error:
    if error.name not in ("PIL", "numpy"):
        raise
    raise unittest.SkipTest("Navigation materials need Pillow and NumPy") from None


ROOT = Path(__file__).resolve().parents[1]
CACHE = Path(os.environ.get("COPPERLINE_MOD_CACHE", ROOT / ".local/mod-cache/coppermine"))
MODS = {m["id"]: m for m in json.loads((ROOT / "coppermine/mods.lock.json").read_text())["mods"]
        if m["id"] in ("ftbchunks", "ftbquests", "jade")}
ARCHIVE = ROOT / "art-and-assets/2026-12-19/Copperline-art-sources.zip"


def pixels(data):
    with Image.open(BytesIO(data)) as image:
        return np.array(image.convert("RGBA"))


def row(ns, name):
    return {"Namespace": ns, "Texture": name, "Animated": "False"}


class NavigationTests(unittest.TestCase):
    def test_technical_layers_and_unknown_masks_inherited(self):
        self.assertEqual(len(nav.SUPPORTED), 12)
        for ns, name in (("ftbchunks", "circle_mask"), ("ftbchunks", "compass_ne"),
                         ("ftbchunks", "waypoint_default"), ("ftbchunks", "lightmap_palette"),
                         ("ftbquests", "gui/dependency"), ("jade", "gui/sprites/progress_overlay")):
            self.assertIsNone(nav.render(row(ns, name), b"", None, [])[0])
        sprite = row("ftbchunks", "compass_n")
        for size in ((16, 16), (22, 16), (32, 32)):
            data = png(Image.new("RGBA", size, "white"))
            self.assertIsNone(nav.render(sprite, data, None, [])[0])
        self.assertIsNone(nav.render(dict(sprite, Animated="True"), b"", None, [])[0])
        self.assertIsNone(nav.render(sprite, b"", b"{}", [])[0])

    def test_progress_spine_on_dark_and_light_materials(self):
        guide = np.full((64, 88, 4), 255, np.uint8)
        for value in (0, 255):
            ink = [Image.new("RGB", (32, 32), (value, value, value))] * 9
            active = nav._progress(guide, True, ink)
            base = nav._progress(guide, False, ink)
            self.assertGreater((active[..., 0]-base[..., 0]).min(), 90)


@unittest.skipUnless(all((CACHE / m["filename"]).is_file() for m in MODS.values()),
                     "Requires the three pinned local FTB Chunks, FTB Quests and Jade JARs")
class PinnedNavigationTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.swatches, _ = entity_materials.materials(ARCHIVE)
        cls.sources, cls.outputs = {}, {}
        for ns, mod in MODS.items():
            path = CACHE / mod["filename"]
            if sha256(path.read_bytes()).hexdigest() != mod["sha256"]:
                raise AssertionError(f"Unexpected {ns} archive")
            with ZipFile(path) as archive:
                for other, name in nav.SUPPORTED:
                    if other != ns:
                        continue
                    entry = f"assets/{ns}/textures/{name}.png"
                    src = archive.read(entry)
                    sidecar = entry + ".mcmeta"
                    meta = archive.read(sidecar) if sidecar in archive.NameToInfo else None
                    tiers, method = nav.render(row(ns, name), src, meta, cls.swatches)
                    if method != "fitted navigation":
                        raise AssertionError(f"{entry}: {method}")
                    cls.sources[name] = src
                    cls.outputs[name] = tiers

    def test_original_masks_sampling_and_rejection(self):
        self.assertEqual(len(self.sources), 12)
        for name, src in self.sources.items():
            self.assertEqual(set(self.outputs[name]), {16, 32, 64})
            for tier, data in self.outputs[name].items():
                s = tier//16
                guide, art = pixels(src).repeat(s, 0).repeat(s, 1), pixels(data)
                np.testing.assert_array_equal(guide[..., 3], art[..., 3])
                opaque = guide[..., 3] == 255
                np.testing.assert_array_equal(guide[~opaque], art[~opaque])
                self.assertGreater(np.any(art[opaque] != guide[opaque], axis=1).mean(), .9)
        for meta in (None, b'{"texture":{"blur":true}}'):
            self.assertIsNone(nav.render(row("ftbchunks", "player"), self.sources["player"], meta, [])[0])
        self.assertIsNone(nav.render(row("ftbchunks", "compass_w"), self.sources["compass_e"], None, [])[0])

    def test_compass_contrast_and_heading(self):
        for tier in (16, 32, 64):
            s = tier//16
            for direction in "nesw":
                name = "compass_" + direction
                art = pixels(self.outputs[name][tier])[..., :3].astype(float)
                guide = pixels(self.sources[name]).repeat(s, 0).repeat(s, 1)
                light = art[guide[..., 0] == 255]
                shadow = art[guide[..., 0] == 128]
                self.assertGreater(light[:, 1].min(), 215)
                self.assertLess(shadow.max(), 45)
                self.assertEqual(light[:, 2].mean() > light[:, 0].mean(), direction == "n")
            marker = pixels(self.outputs["player"][tier])[..., :3].astype(float)
            nose = marker[2*s:8*s, 7*s:9*s].mean(axis=(0, 1))
            heel = marker[11*s:13*s, 6*s:10*s].mean(axis=(0, 1))
            self.assertGreater(nose[0], heel[0]+150)
            self.assertGreater(heel[1], heel[0]+20)
            self.assertLess(marker[s:2*s, 7*s:9*s].max(), 42)
            handle = pixels(self.outputs["rectangle"][tier])[13*s:14*s, 10*s:14*s, :3]
            self.assertGreater(handle[..., 1].min(), 210)

    def test_every_jade_fill_column_moves_the_leading_edge(self):
        for tier in (16, 32, 64):
            active, base = (pixels(self.outputs["gui/sprites/progress" + suffix][tier])
                            for suffix in ("", "_base"))
            self.assertFalse(np.array_equal(active[..., 3], base[..., 3]))
            # ElementHelper uses a 22x16 box. The filled tip sits one
            # pixel above the base tip. Keep that deliberate offset.
            s = tier//16
            self.assertTrue((active[7*s:8*s, :, 3] == 255).all())
            self.assertTrue((base[8*s:9*s, :, 3] == 255).all())
            self.assertFalse(base[7*s:8*s, -s:, 3].any())
            for filled in range(23):
                image = base.copy()
                overlay = active[:, :filled*s]
                image[:, :filled*s] = np.where(overlay[..., 3:] > 0, overlay, image[:, :filled*s])
                spine = image[7*s:8*s]
                hot = (spine[..., 0] > 180) & (spine[..., 3] == 255)
                self.assertTrue(hot[:, :filled*s].all())
                self.assertFalse(hot[:, filled*s:].any())


if __name__ == "__main__":
    unittest.main()
