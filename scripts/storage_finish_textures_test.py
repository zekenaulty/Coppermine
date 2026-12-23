import json
import struct
import unittest
import zlib

import storage_finish_textures as trims


def decode(png):
    """Width, height and RGBA rows of an unfiltered 8-bit RGBA PNG, as the generator writes them."""
    assert png[:8] == b"\x89PNG\r\n\x1a\n"
    width, height = struct.unpack(">II", png[16:24])
    data, at = b"", 8
    while at < len(png):
        length = struct.unpack(">I", png[at:at + 4])[0]
        if png[at + 4:at + 8] == b"IDAT":
            data += png[at + 8:at + 8 + length]
        at += 12 + length
    raw = zlib.decompress(data)
    stride = 1 + 4 * width
    rows = [raw[y * stride + 1:(y + 1) * stride] for y in range(height)]
    return width, height, [[tuple(row[x * 4:x * 4 + 4]) for x in range(width)] for row in rows]


class StorageFinishTexturesTest(unittest.TestCase):
    def test_every_finish_in_the_game_has_a_look_and_a_palette(self):
        found = trims.finishes()
        self.assertEqual(len(found), 6, found)
        for tier, finish in found:
            self.assertIn(tier, ("copper", "iron", "gold"))
            self.assertIn(finish, trims.PALETTES)
        names = [name for name, _, _ in trims.looks()]
        self.assertEqual(len(names), len(set(names)))
        self.assertIn("iron_bronze", names)
        self.assertIn("netherite", names)

    def test_each_look_has_its_own_chest_and_barrel_files(self):
        files = trims.files()
        chests = {}
        for name, _, _ in trims.looks():
            chest = files[f"textures/entity/chest/storage/{name}.png"]
            self.assertEqual(decode(chest)[:2], (64, 64), name)
            chests[chest] = name
            for face in ("top", "side", "bottom"):
                self.assertEqual(decode(files[f"textures/block/storage/{name}_barrel_{face}.png"])[:2], (16, 16))
        self.assertEqual(len(chests), len(trims.looks()), "two looks share a chest texture")

    def test_the_wood_still_shows_on_every_chest_face(self):
        for name, _, _ in trims.looks():
            _, _, pixels = decode(trims.files()[f"textures/entity/chest/storage/{name}.png"])
            # Body front (42..56, 33..43) and lid top (28..42, 0..14) keep open wood in the middle.
            for x0, y0, w, h in ((42, 33, 14, 10), (28, 0, 14, 14)):
                clear = sum(1 for y in range(y0, y0 + h) for x in range(x0, x0 + w) if pixels[y][x][3] == 0)
                self.assertGreater(clear, w * h // 5, f"{name} covers the wood at {x0},{y0}")
            # Nothing outside vanilla's chest UVs is painted.
            self.assertTrue(all(p[3] == 0 for row in pixels[43:] for p in row), name)

    def test_barrels_name_their_tier_models_and_tiered_parents_take_no_tint(self):
        files = trims.files()
        for tier in trims.TIERS:
            model = json.loads(files[f"models/block/{tier}_barrel.json"])
            self.assertEqual(model["textures"]["side_trim"], f"coppermine:block/storage/{tier}_barrel_side")
            states = json.loads((trims.ASSETS / f"blockstates/{tier}_barrel.json").read_text(encoding="utf-8"))
            used = {variant["model"] for variant in states["variants"].values()}
            self.assertEqual(used, {f"coppermine:block/{tier}_barrel", f"coppermine:block/{tier}_barrel_open"})
        for parent in ("tiered_barrel", "tiered_barrel_open"):
            text = (trims.ASSETS / f"models/block/{parent}.json").read_text(encoding="utf-8")
            self.assertNotIn("tintindex", text)

    def test_the_committed_files_are_current(self):
        stale = [path for path, data in trims.files().items() if not trims.current(trims.ASSETS / path, data)]
        self.assertEqual(stale, [], "run python scripts/storage_finish_textures.py")


if __name__ == "__main__":
    unittest.main()
