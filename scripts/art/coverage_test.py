import sys
import unittest
from pathlib import Path

import numpy as np
from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parent))
import coverage  # noqa: E402


class FakeTree:
    def __init__(self, images):
        self.files = {path: path for path in images}
        self.images = images

    def image(self, path):
        return self.images[path]

    def read(self, path):
        value = self.images[path]
        return value if isinstance(value, bytes) else value.tobytes()


def texture(seed, size=16):
    rng = np.random.default_rng(seed)
    return Image.fromarray(rng.integers(0, 255, (size, size, 4), dtype=np.uint8))


class CoverageTest(unittest.TestCase):
    def test_categories_follow_the_path(self):
        cases = {"textures/block/stone.png": "blocks", "textures/item/apple.png": "items",
                 "textures/entity/zombie/zombie.png": "entities",
                 "textures/entity/villager/profession/farmer.png": "entity overlays",
                 "textures/entity/spider_eyes.png": "entity overlays", "textures/models/armor/iron_layer_1.png": "equipment",
                 "textures/entity/elytra.png": "equipment", "textures/gui/sprites/hud/heart/full.png": "hud",
                 "textures/gui/title/minecraft.png": "menus", "textures/gui/container/furnace.png": "gui",
                 "textures/environment/sun.png": "environment", "textures/particle/flame.png": "particles",
                 "textures/painting/kebab.png": "miscellaneous", "textures/entity/bed/red.png": "miscellaneous",
                 "font/default.json": "typography", "textures/font/ascii.png": "typography",
                 "textures/block/grass_block_side_overlay.png": "blocks", "textures/item/potion_overlay.png": "items",
                 "textures/entity/sheep/sheep_fur.png": "entities", "textures/fluid/honey_still.png": "fluids",
                 "optifine/ctm/glass/1.png": "optifine",
                 "textures/entity/decorated_pot/archer_pottery_pattern.png": "miscellaneous",
                 "textures/entity/llama/decor/red.png": "entity overlays"}
        for path, expected in cases.items():
            self.assertEqual(coverage.category(path), expected, path)

    def test_a_scaled_copy_is_told_from_custom_art(self):
        base = texture(1)
        self.assertTrue(coverage.same_art(base, base.resize((64, 64), Image.NEAREST)))
        self.assertFalse(coverage.same_art(base, texture(2, 64)))
        self.assertFalse(coverage.same_art(base, texture(1, 8)))  # smaller than the game's: not comparable
        flat = Image.new("RGBA", (16, 16), (120, 80, 60, 255))
        painted = np.asarray(flat.resize((64, 64)), dtype=np.int16) + np.random.default_rng(3).integers(-30, 31, (64, 64, 4))
        painted[..., 3] = 255
        self.assertFalse(coverage.same_art(flat, Image.fromarray(np.clip(painted, 0, 255).astype(np.uint8))))  # averages alike

    def test_statuses_fallbacks_animation_and_extras(self):
        game = FakeTree({"assets/minecraft/textures/block/a.png": texture(1), "assets/minecraft/textures/block/b.png": texture(2),
                         "assets/minecraft/textures/block/c.png": texture(3), "assets/minecraft/textures/block/fire.png": texture(4),
                         "assets/minecraft/textures/block/fire.png.mcmeta": b'{"animation": {}}',
                         "assets/minecraft/textures/gui/sprites/widget/button.png": texture(6),
                         "assets/minecraft/textures/gui/sprites/widget/button.png.mcmeta": b'{"gui": {"scaling": {}}}',
                         "assets/minecraft/textures/entity/pig/pig.png": texture(5)})
        pack = FakeTree({"assets/minecraft/textures/block/a.png": texture(9, 64),
                         "assets/minecraft/textures/block/b.png": texture(2).resize((64, 64), Image.NEAREST),
                         "assets/minecraft/textures/block/a2.png": texture(10, 64),
                         "assets/minecraft/textures/block/pale_oak_log.png": texture(11, 64)})
        rows = coverage.audit(game, {"pack": pack}, {"minecraft:block/c": "kept original"},
                              later={"assets/minecraft/textures/block/pale_oak_log.png"})
        status = {r["path"].split("/")[-1]: r.get("pack", r.get("status")) for r in rows}
        self.assertEqual(status, {"a.png": "custom", "b.png": "copy", "c.png": "fallback", "fire.png": "fallback",
                                  "pig.png": "missing", "button.png": "missing", "a2.png": "exclusive",
                                  "pale_oak_log.png": "version"})
        fire = next(r for r in rows if r["path"].endswith("fire.png"))
        self.assertEqual((fire["pack_reason"], fire["pack_animation"]), ("animated", "game"))


class KeepsTest(unittest.TestCase):
    def test_a_keep_marks_only_what_the_pack_leaves_to_the_game(self):
        game = FakeTree({"assets/minecraft/textures/painting/kebab.png": texture(1),
                         "assets/minecraft/textures/painting/wasteland.png": texture(2),
                         "assets/minecraft/textures/entity/pig/pig.png": texture(3)})
        pack = FakeTree({"assets/minecraft/textures/painting/wasteland.png": texture(8, 64)})
        keeps = coverage.load_keeps(Path(__file__).resolve().parents[2] / "art-and-assets/copper-canvas/coverage/keeps.json")
        rows = coverage.audit(game, {"pack": pack, "other": FakeTree({})}, keeps=keeps)
        status = {r["path"].split("/")[-1]: (r["pack"], r.get("pack_reason"), r["other"]) for r in rows}
        self.assertEqual(status["kebab.png"][:2], ("kept", "paintings: pictures, and repainting changes what they show"))
        self.assertEqual(status["wasteland.png"][0], "custom")  # a keep never hides art the pack draws
        self.assertEqual(status["pig.png"][0], "missing")
        self.assertEqual(status["kebab.png"][2], "missing")  # keeps are the pack's decisions, not a compared pack's
        self.assertIn("| kept |", coverage.summary(rows, {"pack": None}))

    def test_the_keeps_file_holds_group_one_and_not_the_title_art(self):
        keeps = coverage.load_keeps(Path(__file__).resolve().parents[2] / "art-and-assets/copper-canvas/coverage/keeps.json")
        self.assertTrue(coverage.kept("assets/minecraft/textures/gui/sprites/hud/crosshair.png", keeps))
        self.assertTrue(coverage.kept("assets/coppermine/textures/gui/station/assembly.png", keeps))
        for still_open in ("assets/minecraft/textures/gui/title/realms.png", "assets/minecraft/textures/misc/vignette.png",
                           "assets/minecraft/textures/gui/title/minecraft.png"):
            self.assertIsNone(coverage.kept(still_open, keeps), still_open)


class RedirectTest(unittest.TestCase):
    def test_a_model_override_naming_another_texture_redirects_the_game_texture(self):
        game = FakeTree({"assets/minecraft/textures/item/oak_door.png": texture(1),
                         "assets/minecraft/models/item/oak_door.json": b'{"textures": {"layer0": "minecraft:item/oak_door"}}'})
        pack = FakeTree({"assets/minecraft/models/item/oak_door.json": b'{"textures": {"layer0": "item_alt/oak_door"}}'})
        rows = coverage.audit(game, {"other": pack})
        self.assertEqual(next(r for r in rows if r["path"].endswith("oak_door.png"))["other"], "redirected")


if __name__ == "__main__":
    unittest.main()
