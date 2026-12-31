"""Synthetic oak, model and CLI controls. No private master or provider needed."""
from hashlib import sha256
import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from zipfile import ZipFile

import numpy as np
from PIL import Image

import copper_canvas as cc
from art import canvas, cog_faces, small_cog as cog


def fixture():
    model = {"textures": {"oak": cog.NAME}, "elements": []}
    for name in ("Gear", "Gear2", "Gear3", "Gear4", "GearCaseInner"):
        faces = {}
        for f in cog_faces.AXES:
            uv = [7, 8, 16, 9.5]
            if name == "GearCaseInner":
                uv = [0, 6, 6, 7.5]
            elif f in ("up", "down"):
                uv = [7, 6, 16, 7.5]
            elif (f in ("east", "west")) != (name == "Gear4"):
                uv = [5, 8, 6.5, 9.5]
            faces[f] = dict(uv=uv, texture="#oak")
        model["elements"].append(dict(name=name, faces=faces))
    for f in ("up", "down"):
        model["elements"][3]["faces"][f]["rotation"] = 90
    return model


class Faces(unittest.TestCase):
    def test_half_unit_and_rotation(self):
        image = Image.new("RGB", (32, 32))
        self.assertEqual(cog_faces.joins(fixture(), image), [0]*48)
        for attr, value in (("rotation", 0), ("uv", [7, 6, 16, 8]), ("texture", "#other")):
            model = fixture()
            model["elements"][3]["faces"]["up"][attr] = value
            with self.assertRaisesRegex(ValueError, "Gear4 up"):
                cog_faces.joins(model, image)

    def test_turn_changes_sample_direction(self):
        pixels = np.broadcast_to(np.arange(32), (32, 32))
        face = fixture()["elements"][3]["faces"]["up"]
        # U follows local Z. At +X the rotated V is at the strip's top.
        y, x = np.indices(pixels.shape)
        got = cog_faces.edge(100*y+x, face, cog_faces.AXES["up"],
                             np.array([[1, 1], [1, 1], [-1, 1]]))
        np.testing.assert_array_equal(got, [1214, 1231])

    def test_local_wood_and_unchanged_alpha(self):
        for n in (16, 32, 64):
            stock = Image.new("RGBA", (2*n, 2*n), (61, 50, 39, 123))
            atlas = Image.new("RGB", (1024, 1024), "magenta")
            expected = stock.copy()
            for rect, (l, t, r, b) in cog.ISLANDS.values():
                x, y, u, v = [i*32 for i in rect]
                atlas.paste((130, 80, 50), (x+l, y+t, u-r, v-b))
                expected.paste((130, 80, 50, 123), tuple(i*n//16 for i in rect))
            self.assertEqual(cog.wood(atlas, stock, n).tobytes(), expected.tobytes())


class CogPack(unittest.TestCase):
    def setUp(self):
        root = self.root = Path(self.enterContext(TemporaryDirectory()))
        library = canvas.Library(root / "library")
        self.other = "create:block/large_cogwheel"
        self.image = Image.new("RGB", (1024, 1024), "brown")
        self.record = dict(kind="guided", style="copper-canvas", wrap=False, alpha=True)
        for key in (cog.NAME, self.other):
            library.save_master(key, self.image, self.record)
        self.path = library.master_path(cog.NAME)
        self.source = canvas.png(Image.new("RGBA", (32, 32), "white"))
        with ZipFile(root / "fixture.jar", "w") as jar:
            for key in (cog.NAME, self.other):
                jar.writestr(cc.Sources.entry(key), self.source)
            for key in cog.MODELS:
                jar.writestr(cc.Sources.entry(key, "models", ".json"), b"{}")

        class Sources(cc.Sources):
            def __init__(self):
                super().__init__(root / "unused", root, root / "unused")

        self.enterContext(patch.object(cc, "MOD_CACHE", root))
        self.enterContext(patch.object(cc, "Sources", Sources))
        self.enterContext(patch.object(canvas, "Library", return_value=library))
        self.out = root / "out"
        self.cog = self.out / Sources.entry(cog.NAME)
        self.archive = root / "pack.zip"

    def pack(self, n, *only):
        return cc.main(["pack", str(self.out), "--no-font", "--no-variants", "--size", str(n),
                        "--zip", str(self.archive), "--only", *only])

    def pin(self):
        self.enterContext(patch.object(cog, "MASTER", sha256(self.path.read_bytes()).hexdigest()))
        self.enterContext(patch.object(cog, "PROVIDER", sha256(self.source).hexdigest()))
        self.enterContext(patch.object(cog, "MODELS", {k: sha256(b"{}").hexdigest() for k in cog.MODELS}))

    def test_new_painting_and_ordinary_128(self):
        self.assertEqual(self.pack(16, cog.NAME), 0)
        self.pin()
        self.assertEqual(self.pack(128, cog.NAME), 0)
        with Image.open(self.cog) as image:
            self.assertEqual(image.size, (256, 256))

    def test_stale_unselected_file_and_sidecar(self):
        self.cog.parent.mkdir(parents=True)
        for n in (16, 32, 64, 128):
            for target in (self.cog, self.cog.with_suffix(".png.mcmeta")):
                with self.subTest(n=n, path=target):
                    target.write_bytes(b"{}" if target != self.cog else self.source)
                    with self.assertRaisesRegex(ValueError, "Stale small cog"):
                        self.pack(n, self.other)
                    self.assertFalse(self.archive.exists())
                    target.unlink()

    def check_sidecar(self, size):
        self.cog.parent.mkdir(parents=True)
        meta = self.cog.with_suffix(".png.mcmeta")
        meta.write_bytes(b'{"animation":{"frametime":2}}')
        with self.assertRaisesRegex(ValueError, "Stale small cog metadata"):
            self.pack(size, cog.NAME)
        self.assertFalse(self.archive.exists())
        meta.unlink()
        self.assertEqual(self.pack(size, cog.NAME), 0)
        with ZipFile(self.archive) as archive:
            self.assertNotIn(cc.Sources.entry(cog.NAME) + ".mcmeta", archive.namelist())

    def test_new_painting_rejects_stale_animation(self):
        self.check_sidecar(16)

    def test_unqualified_128_rejects_stale_animation(self):
        self.pin()
        self.check_sidecar(128)

    def test_other_style_rejects_stale_animation(self):
        self.pin()
        record = self.path.with_suffix(".json")
        data = json.loads(record.read_text())
        data["style"] = "other"
        record.write_text(json.dumps(data))
        self.check_sidecar(32)

    def test_ordinary_still_keeps_current_provider_metadata(self):
        key = cc.Sources.entry(cog.NAME) + ".mcmeta"
        current = b'{"texture":{"blur":true}}'
        with ZipFile(self.root / "fixture.jar", "a") as jar:
            jar.writestr(key, current)
        self.cog.parent.mkdir(parents=True)
        self.cog.with_suffix(".png.mcmeta").write_bytes(b'{"animation":{}}')
        self.assertEqual(self.pack(16, cog.NAME), 0)
        with ZipFile(self.archive) as archive:
            self.assertEqual(archive.read(key), current)

    def test_role_provider_model_and_record(self):
        self.pin()
        record = dict(self.record, resource=cog.NAME, sha256=cog.MASTER)
        sources = cc.Sources()
        self.assertIsNone(cog.selected(dict(record, style="other"), self.path, sources, 16))
        for key in ("kind", "sha256"):
            with self.assertRaisesRegex(ValueError, "master"):
                cog.selected(dict(record, **{key: "changed"}), self.path, sources, 16)
        with patch.object(cog, "PROVIDER", "stale"), self.assertRaisesRegex(ValueError, "provider"):
            self.pack(16, cog.NAME)
        with patch.dict(cog.MODELS, {cog.NAME: "stale"}), self.assertRaisesRegex(ValueError, "model"):
            self.pack(16, cog.NAME)
        self.assertFalse(self.archive.exists())

    def test_verify_both_png_pins(self):
        self.pin()
        with self.assertRaisesRegex(ValueError, "base edition"):
            self.pack(16, cog.NAME)
        base = sha256(self.cog.read_bytes()).hexdigest()
        with patch.dict(cog.EDITIONS, {16: (base, "wrong")}), self.assertRaisesRegex(ValueError, "result"):
            self.pack(16, cog.NAME)
        self.assertFalse(self.archive.exists())
        with patch.dict(cog.EDITIONS, {16: (base, base)}):
            self.assertEqual(self.pack(16, cog.NAME), 0)
        with ZipFile(self.archive) as z:
            self.assertEqual(sha256(z.read(cc.Sources.entry(cog.NAME))).hexdigest(), base)
