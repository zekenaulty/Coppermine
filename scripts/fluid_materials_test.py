"""Source, phase and UV controls for the optional ripple sheet."""
from io import BytesIO
import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest

try:
    import numpy as np
    from PIL import Image
except ImportError:
    raise unittest.SkipTest("Install Pillow and NumPy for fluid checks") from None

from art import fluid_materials as fluid
from art.texture_sheets import digest, png


def fixture(root, clip=False):
    sheet = Image.new("RGBA", (392, 384))
    boxes = {}
    for i, key in enumerate(sorted(fluid.CELLS)):
        x, y = (i % 3) * 128, (i // 3) * 128
        boxes[key] = [x, y, x+128, y+128]
        sheet.paste((211, 75+i, 52, 208), (x+12, y+17, x+90, y+57))
    if clip:
        sheet.putpixel((391, 200), (0, 0, 0, 250))
    raw = png(sheet)
    (root / "sheet.png").write_bytes(raw)
    recipe = dict(prompt="directional swatches", sha256=digest(raw), boxes=boxes,
                  sources={k: sample(k)[3] for k in fluid.PROFILES})
    (root / "selection.json").write_text(json.dumps(recipe))
    return recipe


def sample(key):
    w, count = fluid.layout(key)
    y, x = np.indices((w*count, w))
    value = (x % 16 + y % 16 + (y//w) % 16) * 3 + 70
    pixels = np.stack([value, value, value, 160 + y % 16], axis=2)
    data = png(Image.fromarray(pixels.astype(np.uint8)))
    ns, name = key.split(":")
    row = dict(Namespace=ns, Texture=name, Animated=str(count > 1), **{"SHA-256": digest(data)})
    ticks = {"chocolate_flow": 2, "honey_flow": 2, "water_still": 2, "lava_still": 2, "lava_flow": 3}
    clock = {"frametime": ticks.get(name.split("/")[-1], 1)}
    if name == "block/lava_still":
        clock["frames"] = list(range(20)) + list(range(18, 0, -1))
    meta = json.dumps({"animation": clock}).encode() if count > 1 else None
    return row, data, meta, [digest(data), digest(meta) if meta else None]


class FluidTests(unittest.TestCase):
    def test_full_profile_preserves_masks_tint_and_wall_period(self):
        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            fixture(root)
            jobs = fluid.load(root)
            self.assertEqual(len(jobs), 14)
            for key, work in jobs.items():
                row, data, meta, _ = sample(key)
                outputs, record = fluid.render(work, row, data, meta)
                self.assertEqual(digest((root / "selection.json").read_bytes()), record["selection"])
                for size in (16, 32, 64):
                    with self.subTest(key=key, tier=size):
                        source = Image.open(BytesIO(data))
                        out = Image.open(BytesIO(outputs[size]))
                        w, n = fluid.layout(key)
                        side = w*size//16
                        self.assertEqual(out.size, (side, n*side))
                        alpha = source.getchannel("A").resize(out.size, Image.Resampling.NEAREST)
                        self.assertEqual(alpha.tobytes(), out.getchannel("A").tobytes())
                        frames = np.asarray(out).reshape(n, side, side, 4)
                        if "water" in key or "potion" in key:
                            self.assertTrue((frames[..., :3] == frames[..., :1]).all())
                        if key.endswith("_flow"):
                            wall = frames[:, :size, :size]
                            np.testing.assert_array_equal(frames, np.tile(wall, (1, 2, 2, 1)))

    def test_fluid_receipts_are_one_set_including_fallbacks(self):
        with TemporaryDirectory() as tmp:
            from texture_progress import layers
            root = Path(tmp)
            csv = root / "inventory.csv"
            csv.write_bytes(b"fixture")
            pack = root / "Copperline-Original-256x.zip"
            pack.write_bytes(b"archive")
            targets, actual, entries = {}, {}, {}
            for key in fluid.PROFILES:
                ns, path = key.split(":")
                w, n = fluid.layout(key)
                targets[key] = dict(Namespace=ns, Texture=path, Animated=str(n > 1),
                                    Width=str(w), Height=str(w*n), **{"SHA-256": "a"*64})
                metadata = "e"*64 if n > 1 else None
                actual[key] = "b"*64, n > 1, metadata, (4*w, 4*w*n)
                entries[f"assets/{ns}/textures/{path}.png"] = dict(
                    method="fitted fluid", source="a"*64, sheet="c"*64, selection="d"*64,
                    metadata=metadata, output={"64": "b"*64})
            receipt = dict(entries=entries, counts={"fitted fluid": 14}, inventory=digest(csv.read_bytes()),
                           painting_tiers={"256": dict(sizes={}, at_target=0, fallback=0)},
                           tiers={"256": dict(sha256=digest(pack.read_bytes()), at_target=0, fallback_64=14)})

            def check():
                (root / "layer-manifest.json").write_text(json.dumps(receipt))
                return layers(csv, pack, targets, actual)

            self.assertEqual(len(check()), 14)
            key = "minecraft:block/water_flow"
            correct = actual[key]
            actual[key] = (*correct[:3], (64, 4096))
            with self.assertRaisesRegex(ValueError, "fluid strip"):
                check()
            actual[key] = correct
            record = entries["assets/minecraft/textures/block/water_flow.png"]
            record["sheet"] = "1"*64
            with self.assertRaisesRegex(ValueError, "inconsistent"):
                check()
            record["method"] = "registered animation"
            receipt["counts"] = {"fitted fluid": 13, "registered animation": 1}
            with self.assertRaisesRegex(ValueError, "Incomplete"):
                check()

    def test_flow_closes_on_the_first_frame_for_both_periods(self):
        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            fixture(root)
            for name, job in fluid.load(root).items():
                liquid, flow = fluid.PROFILES[name]
                if not flow:
                    continue
                with self.subTest(name=name):
                    width, length = fluid.layout(name)
                    base = Image.new("RGB", (width, width), (94, 85, 64))
                    marks = fluid._marks(job[0], liquid, True)
                    def paint(i):
                        return fluid._surface(base, marks, i, length, liquid, True)
                    start = paint(0)
                    np.testing.assert_allclose(start, paint(length), atol=1e-8)
                    # One frame moves a source texel down, not up or sideways.
                    errors = [np.abs(paint(1) - np.roll(start, step, axis=0)).mean()
                              for step in (-4, 0, 4)]
                    self.assertEqual(np.argmin(errors), 2)

    def test_sheet_hash_cuts_and_retained_flecks(self):
        self.assertEqual(fluid.load(None), {})
        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            recipe = fixture(root, clip=True)
            with self.assertRaisesRegex(ValueError, "Unclaimed"):
                fluid.load(root)
            recipe = fixture(root)
            recipe["boxes"]["tea"] = recipe["boxes"]["milk"]
            (root / "selection.json").write_text(json.dumps(recipe))
            with self.assertRaisesRegex(ValueError, "bounds"):
                fluid.load(root)
            (root / "sheet.png").write_bytes(b"changed")
            with self.assertRaisesRegex(ValueError, "Changed"):
                fluid.load(root)

    def test_clock_and_source_are_independently_checked(self):
        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            fixture(root)
            jobs = fluid.load(root)
            name = "minecraft:block/lava_still"
            row, data, meta, _ = sample(name)
            with self.assertRaisesRegex(ValueError, "drift"):
                fluid.render(jobs[name], row, data, meta + b" ")
            with self.assertRaisesRegex(ValueError, "drift"):
                fluid.render(jobs[name], row, data + b" ", meta)
            for clock in ({"frametime": 2}, {"frametime": 2, "frames": list(range(20))},
                          {"frametime": 2, "interpolate": True}, {"frametime": 0}):
                with self.assertRaisesRegex(ValueError, "playback"):
                    fluid._check_clock(name, 20, json.dumps({"animation": clock}).encode())

    def test_luminance_tint_and_nonidentical_water_quadrants(self):
        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            fixture(root)
            name = "minecraft:block/water_flow"
            row, data, meta, _ = sample(name)
            jobs = fluid.load(root)
            cells, hashes, receipt = jobs[name]
            frame = Image.open(BytesIO(data)).convert("RGBA")
            for color in ((240, 240, 240, 177), (240, 100, 20, 177)):
                frame.paste(color, (16, 16, 32, 32))
                raw = png(frame)
                row["SHA-256"] = hashes[0] = digest(raw)
                if color[0] == color[1]:
                    output, _ = fluid.render((cells, hashes, receipt), row, raw, meta)
                    image = np.asarray(Image.open(BytesIO(output[64])))
                    self.assertGreater(image[64:128, 64:, 0].mean() - image[:64, :64, 0].mean(), 80)
                else:
                    with self.assertRaisesRegex(ValueError, "neutral"):
                        fluid.render(jobs[name], row, raw, meta)


if __name__ == "__main__":
    unittest.main()
