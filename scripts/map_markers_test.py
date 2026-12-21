"""Map decoration shape, dye and heading checks with local game assets when available."""
from io import BytesIO
import json
import os
from pathlib import Path
import unittest
from zipfile import ZipFile

try:
    import numpy as np
    from PIL import Image
    from art import entity_materials, map_markers
    from art.texture_sheets import digest, png
except ModuleNotFoundError as error:
    if error.name not in ("PIL", "numpy"):
        raise
    raise unittest.SkipTest("Map markers need Pillow and NumPy") from None


ROOT = Path(__file__).resolve().parents[1]
ART = ROOT / "art-and-assets/2026-12-19/Copperline-art-sources.zip"
CLIENT = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")) / (
    "caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar")
CREATE = next(m for m in json.loads((ROOT / "coppermine/mods.lock.json").read_text(encoding="utf-8"))["mods"]
              if m["id"] == "create")
CREATE_JAR = ROOT / ".local/mod-cache/coppermine" / CREATE["filename"]


def _project(tile, step, station):
    """Sample the map-local quad at unit spacing with the renderer's UV order."""
    side = 9 if station else 8
    y, x = np.indices((15, 15)) - 7.
    if station:
        x -= .5
    else:
        angle = step*np.pi/8
        c, s = np.cos(angle), np.sin(angle)
        x, y = c*x+s*y+.5, -s*x+c*y-.5
    u = np.floor((.5+x/side)*tile.width).astype(int)
    v = np.floor((.5-y/side)*tile.height).astype(int)
    inside = (u >= 0) & (u < tile.width) & (v >= 0) & (v < tile.height)
    result = np.zeros((15, 15, 4), dtype=np.uint8)
    result[inside] = np.asarray(tile)[v[inside], u[inside]]
    return result


class MapMarkerTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.swatches, _ = entity_materials.materials(ART)

    def render(self, name, data, namespace="minecraft", meta=None, animated="False"):
        row = dict(Namespace=namespace, Texture="map/decorations/" + name, Animated=animated)
        return map_markers.render(row, data, meta, self.swatches)

    def test_protected_dots_and_unknown_inputs(self):
        self.assertEqual(len(map_markers.SUPPORTED), 34)
        for name in ("player_off_map", "player_off_limits", "station"):
            self.assertNotIn(("minecraft", "map/decorations/" + name), map_markers.SUPPORTED)
        data = png(Image.new("RGBA", (8, 8), "black"))
        self.assertIsNone(self.render("player", data)[0])
        self.assertIsNone(self.render("player", data, namespace="create")[0])
        self.assertIsNone(self.render("player", data, meta=b"{}")[0])
        self.assertIsNone(self.render("player", data, animated="True")[0])

    def test_darkest_banner_keeps_its_border(self):
        source = Image.new("RGBA", (8, 8), "black")
        source.paste((29, 29, 33, 255), (3, 1, 5, 6))
        master = map_markers._engrave("black_banner", source, self.swatches)
        native = source.convert("RGB").resize((32, 32), Image.Resampling.NEAREST)
        np.testing.assert_array_equal(np.asarray(master)[4:24], np.asarray(native)[4:24])
        self.assertGreater(np.asarray(master)[:4].max(), 100)

    def check_marker(self, name, data, namespace="minecraft"):
        station = namespace == "create"
        source = Image.open(BytesIO(data)).convert("RGBA")
        outputs, method = self.render(name, data, namespace)
        self.assertEqual(method, "fitted map marker")
        self.assertEqual(set(outputs), {16, 32, 64})
        self.assertEqual(outputs, self.render(name, data, namespace)[0])
        self.assertIsNone(self.render(name, data, namespace, meta=b"{}")[0])
        self.assertIsNone(self.render(name, data, namespace, animated="True")[0])
        for tier, tile in outputs.items():
            art = Image.open(BytesIO(tile)).convert("RGBA")
            k = tier//16
            self.assertEqual(art.size, ((9 if station else 8)*k,)*2)
            ref = np.asarray(source.resize(art.size, Image.Resampling.NEAREST))
            out = np.asarray(art)
            ink = (ref[..., 3] == 255) & (ref[..., :3] == 0).all(axis=2)
            np.testing.assert_array_equal(out[..., 3], ref[..., 3])
            np.testing.assert_array_equal(out[~ink], ref[~ink])
            self.assertTrue(np.any(out[ink] != ref[ink]))
            if station:
                self.assertFalse(out[3*k:6*k, 3*k:6*k, 3].any())
            if name in ("player", "red_marker", "blue_marker", "frame"):
                np.testing.assert_array_equal(out[:k], ref[:k])
            for step in range(1 if station else 16):
                original = _project(source, step, station)
                projected = _project(art, step, station)
                outline = (original[..., 3] == 255) & (original[..., :3] == 0).all(axis=2)
                np.testing.assert_array_equal(projected[..., 3], original[..., 3])
                np.testing.assert_array_equal(projected[~outline], original[~outline])
                self.assertLess(np.mean(projected[outline, :3] @ [.299, .587, .114]), 40)

    @unittest.skipUnless(CLIENT.is_file(), "No cached Minecraft 1.21.1 client")
    def test_locked_vanilla_markers_and_all_rotations(self):
        prefix = "assets/minecraft/textures/map/decorations/"
        with ZipFile(CLIENT) as jar:
            names = {p[len(prefix):-4] for p in jar.namelist() if p.startswith(prefix) and p.endswith(".png")}
            self.assertEqual(len(names), 35)
            for name in sorted(names - {"player_off_map", "player_off_limits"}):
                with self.subTest(name=name):
                    self.check_marker(name, jar.read(prefix + name + ".png"))
            # Identical cutouts must still reject the wrong dye and player identity.
            self.assertIsNone(self.render("black_banner", jar.read(prefix + "blue_banner.png"))[0])
            self.assertIsNone(self.render("player", jar.read(prefix + "frame.png"))[0])

    @unittest.skipUnless(CREATE_JAR.is_file(), "No locked Create JAR")
    def test_station_aperture_and_nine_pixel_scale(self):
        self.assertEqual(digest(CREATE_JAR.read_bytes()), CREATE["sha256"])
        with ZipFile(CREATE_JAR) as jar:
            self.check_marker("station", jar.read("assets/create/textures/map/decorations/station.png"), "create")


if __name__ == "__main__":
    unittest.main()
