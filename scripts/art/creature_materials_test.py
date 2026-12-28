import io
import tempfile
import unittest
from pathlib import Path

import numpy as np
from PIL import Image

from art import creature_materials


def swatch(seed):
    rng = np.random.default_rng(seed)
    return Image.fromarray(rng.integers(60, 200, (64, 64, 3), dtype=np.uint8), "RGB")


class FakeLibrary:
    def __init__(self, root):
        self.root = Path(root)

    def master_path(self, resource):
        namespace, path = resource.split(":", 1)
        return self.root / "masters" / namespace / f"{path}.png"


class FakeSources:
    def __init__(self, images):
        self.images = images

    def has(self, resource):
        return resource in self.images

    def image(self, resource):
        return self.images[resource]

    def read(self, resource):
        buffer = io.BytesIO()
        self.images[resource].save(buffer, "PNG")
        return buffer.getvalue()


def golem():
    rgba = np.zeros((64, 64, 4), dtype=np.uint8)
    rgba[:32, :32] = (200, 150, 60, 255)  # warm brass
    rgba[32:48, :64] = (90, 90, 95, 255)  # grey
    return Image.fromarray(rgba, "RGBA")


class CreatureMaterialsTest(unittest.TestCase):
    def setUp(self):
        self.swatches = [swatch(n) for n in range(9)]

    def test_a_bank_keeps_its_size_and_each_cell_stays_near_its_colour(self):
        source = Image.new("RGBA", (128, 64), (120, 80, 40, 255))
        made = creature_materials.creature("coppermine:entity/work_belt", source, self.swatches, 64)
        self.assertEqual(made.size, source.size)
        mean = np.asarray(made.convert("RGB"), dtype=float).reshape(-1, 3).mean(axis=0)
        self.assertTrue(np.all(np.abs(mean - (120, 80, 40)) < 12), mean)
        self.assertGreater(np.asarray(made.convert("L"), dtype=float).std(), 1.0)  # it took the swatch's relief

    def test_a_fitted_creature_is_built_at_four_times_and_resized_per_edition_on_the_games_cut_out(self):
        source = golem()
        alpha = np.asarray(source.getchannel("A"))
        for size, side in ((64, 256), (32, 128), (16, 64), (128, 512)):
            made = creature_materials.creature("coppermine:entity/ratchet_marksman", source, self.swatches, size)
            self.assertEqual(made.size, (side, side))
            scale = side // 64
            want = np.kron(alpha > 0, np.ones((scale, scale), dtype=bool))
            self.assertTrue(np.array_equal(np.asarray(made.getchannel("A")) > 0, want), size)

    def test_the_bench_golem_is_left_as_the_mod_draws_it(self):
        self.assertNotIn("coppermine:entity/bench_golem", creature_materials.REVIEWED)
        self.assertEqual(len(creature_materials.REVIEWED), 12)

    def test_only_reviewed_sources_are_built_and_nothing_before_the_swatches_are_painted(self):
        changed = golem()
        sources = FakeSources({"coppermine:entity/ratchet_marksman": changed})
        with tempfile.TemporaryDirectory() as tmp:
            library = FakeLibrary(tmp)
            self.assertEqual(creature_materials.creatures(sources, library, 64), {})  # no swatches yet
            for name, image in zip(creature_materials.SWATCHES, self.swatches):
                path = library.master_path(creature_materials.PREFIX + name)
                path.parent.mkdir(parents=True, exist_ok=True)
                image.save(path)
            self.assertEqual(len(creature_materials.swatches(library)), 9)
            # These bytes are not the reviewed layout's, so it stays as the game draws it.
            self.assertEqual(creature_materials.creatures(sources, library, 64), {})


if __name__ == "__main__":
    unittest.main()
