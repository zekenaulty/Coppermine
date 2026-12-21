"""Offline checks against Create's actual hat and minecart partial models."""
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
    from art import create_plates as plates, entity_materials
    from art.texture_sheets import png
except ModuleNotFoundError as error:
    if error.name not in ("PIL", "numpy"):
        raise
    raise unittest.SkipTest("Create plates need Pillow and NumPy") from None


ROOT = Path(__file__).resolve().parents[1]
LOCK = next(m for m in json.loads((ROOT / "coppermine/mods.lock.json").read_text())["mods"] if m["id"] == "create")
CREATE = Path(os.environ.get("CREATE_JAR", ROOT / ".local/mod-cache/coppermine" / LOCK["filename"]))
ARCHIVE = ROOT / "art-and-assets/2026-12-19/Copperline-art-sources.zip"


def pixels(data):
    with Image.open(BytesIO(data)) as image:
        return np.array(image.convert("RGBA"))


def row(name):
    return {"Namespace": "create", "Texture": "entity/" + name, "Animated": "False"}


def footprint(parts):
    covered = np.zeros((16, 16), dtype=bool)
    for name, x, y, w, h, turns in parts:
        area = covered[y:y+h, x:x+w]
        if area.shape != (h, w) or area.any():
            raise AssertionError(f"Overlapping or truncated UVs for {name}")
        area[:] = True
    return covered


class PlateTests(unittest.TestCase):
    def test_catalog_and_unverified_inputs(self):
        self.assertEqual(plates.SUPPORTED, {("create", "entity/" + n)
                                           for n in ("coupling", "train_hat", "logistics_hat")})
        self.assertEqual(footprint(plates._HAT).sum(), 208)
        self.assertEqual(footprint(plates._COUPLING).sum(), 62)
        train = row("train_hat")
        for entry, meta in ((row("blueprint_small"), None), (dict(train, Namespace="other"), None),
                            (dict(train, Animated="True"), None), (train, b"")):
            self.assertIsNone(plates.render(entry, b"", meta, [])[0])
        for size in ((16, 16), (16, 32), (64, 64)):
            data = png(Image.new("RGBA", size, "gold"))
            self.assertIsNone(plates.render(train, data, None, [])[0])

    def test_stretched_bar_and_mirrored_ring(self):
        swatches, _ = entity_materials.materials(ARCHIVE)
        bar = plates._coupling("drawbar", np.zeros((8, 4, 3)), swatches)
        self.assertFalse(np.ptp(bar, axis=1).any())
        self.assertGreater(bar[:4].mean(), bar[4:].mean())
        rim = plates._coupling("rim", np.zeros((8, 20, 3)), swatches)
        np.testing.assert_array_equal(rim, rim[:, ::-1])


@unittest.skipUnless(CREATE.is_file(), "Set CREATE_JAR to the locked Create archive")
class LockedPlatesTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        if sha256(CREATE.read_bytes()).hexdigest() != LOCK["sha256"]:
            raise AssertionError("Create JAR no longer matches coppermine/mods.lock.json")
        cls.swatches, _ = entity_materials.materials(ARCHIVE)
        with ZipFile(CREATE) as jar:
            cls.models = {n: json.loads(jar.read(f"assets/create/models/entity/{n}.json"))
                          for n in ("train_hat", "logistics_hat", "minecart_coupling/attachment",
                                    "minecart_coupling/ring", "minecart_coupling/connector")}
            cls.data = {n: jar.read(f"assets/create/textures/entity/{n}.png") for n in plates._SKINS}
        cls.outputs = {}
        for skin, data in cls.data.items():
            outputs, method = plates.render(row(skin), data, None, cls.swatches)
            if method != "fitted Create plates":
                raise AssertionError(f"{skin}: {method}")
            cls.outputs[skin] = outputs

    def test_geometry_and_quarter_turns(self):
        self.assertEqual(self.models["logistics_hat"]["parent"], "create:entity/train_hat")
        self.assertEqual(self.models["logistics_hat"]["render_type"], "minecraft:cutout")
        seen = {name: np.zeros((16, 16), dtype=bool) for name in plates._SKINS}
        for name, model in self.models.items():
            skin = model["textures"]["0"].removeprefix("create:entity/")
            geometry = self.models["train_hat"] if name == "logistics_hat" else model
            for element in geometry["elements"]:
                for face in element["faces"].values():
                    self.assertEqual(face["texture"], "#0")
                    u, v, right, bottom = face["uv"]
                    seen[skin][min(v, bottom):max(v, bottom), min(u, right):max(u, right)] = True
        for skin, actual in seen.items():
            parts = plates._COUPLING if skin == "coupling" else plates._HAT
            np.testing.assert_array_equal(actual, footprint(parts))

        hat = self.models["train_hat"]["elements"]
        for index, direction, part in ((0, "north", "back"), (0, "west", "side"), (0, "up", "crown"),
                                       (0, "south", "front"), (2, "south", "band"), (2, "west", "tab"),
                                       (3, "up", "brim")):
            face = hat[index]["faces"][direction]
            _, u, v, w, h, turns = next(p for p in plates._HAT if p[0] == part)
            self.assertEqual(face["uv"], [u, v, u+w, v+h])
            self.assertEqual(face.get("rotation", 0), turns*90)

    def test_masks_and_unused_palette(self):
        for skin, tiers in self.outputs.items():
            self.assertEqual(set(tiers), {16, 32, 64})
            src = pixels(self.data[skin])
            used = footprint(plates._COUPLING if skin == "coupling" else plates._HAT)
            active = used & (src[..., 3] != 0)
            self.assertEqual(active.sum(), {"train_hat": 208, "logistics_hat": 82, "coupling": 62}[skin])
            for tier, data in tiers.items():
                scale = tier//16
                art = pixels(data)
                guide = src.repeat(scale, 0).repeat(scale, 1)
                mask = active.repeat(scale, 0).repeat(scale, 1)
                np.testing.assert_array_equal(art[..., 3], guide[..., 3])
                np.testing.assert_array_equal(art[~mask], guide[~mask])
                self.assertGreater(np.any(art[mask] != guide[mask], axis=1).mean(), .90)
            changed = src.copy()
            changed[0, 0, 3] = 127
            for data in (png(Image.fromarray(changed)), tiers[16]):
                self.assertIsNone(plates.render(row(skin), data, None, self.swatches)[0])
        self.assertIsNone(plates.render(row("train_hat"), self.data["logistics_hat"], None, self.swatches)[0])

    def test_distinct_liveries_and_hardware(self):
        for tier in (16, 32, 64):
            s = tier//16
            train, visor, coupling = (pixels(self.outputs[n][tier]).astype(float)
                                      for n in ("train_hat", "logistics_hat", "coupling"))
            crown = train[5*s:14*s, :9*s, :3].reshape(9, s, 9, s, 3).mean(axis=(0, 1, 3))
            self.assertTrue((crown[::2, 0] > crown[::2, 1] + 60).all())
            self.assertTrue((crown[1::2, 1] > 160).all())
            self.assertFalse(visor[5*s:14*s, :9*s, 3].any())
            green = visor[:2*s, :9*s, :3].mean(axis=(0, 1))
            self.assertGreater(green[1], green[0]+60)
            # The two lower corners of the winged badge are dark leather.
            pin = train[14*s:16*s, 11*s:12*s, :3].mean(axis=(0, 1))
            self.assertGreater(pin[0], pin[2]+70)
            wings = train[14*s:15*s, 10*s:13*s, :3].mean(axis=(0, 1))
            self.assertGreater(wings[0], wings[2]+70)
            self.assertLess(coupling[2*s:3*s, 2*s:3*s, :3].mean(), 65)
            bar = coupling[2*s:4*s, 5*s:6*s, :3]
            self.assertFalse(np.ptp(bar, axis=1).any())
            self.assertGreater(bar[:s].mean(), bar[s:].mean()+35)


if __name__ == "__main__":
    unittest.main()
