"""Offline tests for Copper & Canvas (#504). No API key, network or Minecraft install needed."""
import argparse
import contextlib
import io
import json
from pathlib import Path
import shutil
import tempfile
import unittest
from unittest import mock

try:
    import numpy as np
    from PIL import Image, ImageDraw
except ModuleNotFoundError:
    raise unittest.SkipTest("Copper & Canvas needs NumPy and Pillow") from None

from art import canvas, canvas_font, canvas_guides as guides
import copper_canvas


def texture(size=16, alpha=False, seed=4):
    rng = np.random.default_rng(seed)
    rgba = np.concatenate([rng.integers(40, 200, (size, size, 3)), np.full((size, size, 1), 255)], axis=-1)
    if alpha:
        rgba[: size // 4, :, 3] = 0
    return Image.fromarray(rgba.astype(np.uint8), "RGBA")


class FakeSources:
    def __init__(self, images, tinted=(), drawn=()):
        self.images, self._tinted, self._drawn = images, set(tinted), {t: [("part", "up", [0, 0, 8, 8])] for t in drawn}
        self.index = {"assets/a/models/item/thing.json": None} if drawn else {}

    def item_policy(self, item, *, sprite=False):
        # Synthetic sheet and replay fixtures exercise the existing layout path.
        return None

    def tinted(self):
        return self._tinted

    def uses(self, namespace):
        return self._drawn

    def has(self, resource):
        return resource in self.images

    def image(self, resource):
        return self.images[resource].copy()

    def origin(self, resource):
        return "test"


def _font_faces():
    try:
        return [canvas_font.Face(canvas_font.find_face(name)) for name in canvas_font.FACES]
    except FileNotFoundError:
        return None


@unittest.skipUnless(_font_faces(), "the pack's open-licence fonts are not installed")
class FontTest(unittest.TestCase):
    """The font sheets keep the game's metrics: baseline, capital height, room for accents and descenders, and an
    advance that leaves one GUI pixel after every letter."""

    @classmethod
    def setUpClass(cls):
        cls.faces = _font_faces()
        cls.side = canvas_font.CELL * canvas_font.SCALE
        cls.base = canvas_font.ASCENT * canvas_font.SCALE

    def test_capitals_sit_on_the_baseline_at_the_games_height(self):
        box = canvas_font.glyph("H", self.faces).getbbox()
        self.assertAlmostEqual(box[3], self.base, delta=1)
        self.assertAlmostEqual(self.base - box[1], canvas_font.CAP * canvas_font.SCALE, delta=2)

    def test_descenders_and_accents_stay_inside_the_cell(self):
        for char in "gjpqyÇ":
            box = canvas_font.glyph(char, self.faces).getbbox()
            self.assertGreater(box[3], self.base + 2, char)  # it still hangs below the baseline
            self.assertLessEqual(box[3], self.side, char)
        for char in "ÉÅÂŐ":
            box = canvas_font.glyph(char, self.faces).getbbox()
            self.assertGreaterEqual(box[1], 0, char)
            self.assertLess(box[1], self.base - canvas_font.CAP * canvas_font.SCALE - 2, char)  # above the capitals

    def test_every_letter_gets_one_gui_pixel_after_it_and_no_faint_fringe(self):
        scale = canvas_font.SCALE
        for char in "ABCDEHKMNORSWXabdeghmnoqwx":
            cell = canvas_font.glyph(char, self.faces)
            box = cell.getbbox()
            self.assertEqual(box[0], 0, char)
            gap = canvas_font.advance(cell) * scale - box[2]  # what the game leaves after the ink
            self.assertTrue(scale <= gap <= scale + 2, (char, gap))
            values = [v for v in cell.get_flattened_data() if v] if hasattr(cell, "get_flattened_data") else \
                [v for v in cell.getdata() if v]
            self.assertGreaterEqual(min(values), canvas_font.FAINT, char)

    def test_digits_line_up_and_text_is_about_as_wide_as_the_games(self):
        tops = {canvas_font.glyph(d, self.faces).getbbox()[1] for d in "0123456789"}
        bottoms = {canvas_font.glyph(d, self.faces).getbbox()[3] for d in "0123456789"}
        self.assertLessEqual(max(bottoms) - min(bottoms), 2)  # lining figures: none hangs below the baseline
        self.assertLessEqual(max(tops) - min(tops), 3)
        # "Save and Quit to Title" is 107 GUI pixels in the game's font; buttons have fixed widths
        width = sum(4 if c == " " else canvas_font.advance(canvas_font.glyph(c, self.faces)) for c in "Save and Quit to Title")
        self.assertLess(abs(width - 107), 107 * 0.08)

    def test_sheets_keep_the_games_grid_and_leave_missing_characters_to_the_game(self):
        game = [{"type": "bitmap", "file": f"minecraft:font/{name}.png", "ascent": 7, "chars": ["A\ue000", "\0 "]}
                for name in canvas_font.SHEETS]
        providers, sheets = canvas_font.font_sheets(game, faces=self.faces)
        self.assertEqual([p["file"] for p in providers], [f"copper_canvas:font/{n}.png" for n in canvas_font.SHEETS])
        first = providers[0]
        self.assertEqual((first["height"], first["ascent"]), (canvas_font.CELL, canvas_font.ASCENT))
        self.assertEqual(first["chars"], ["A\0", "\0\0"])  # a private-use character no face has falls through
        sheet = sheets[canvas_font.SHEETS[0]]
        self.assertEqual(sheet.size, (2 * self.side, 2 * self.side))
        self.assertEqual(sheet.getpixel((self.side // 3, self.base - 8))[:3], (255, 255, 255))
        self.assertIsNone(sheet.crop((self.side, 0, 2 * self.side, 2 * self.side)).getchannel("A").getbbox())


    def test_a_glyph_fitted_to_the_games_width_never_runs_wider_and_a_narrow_one_fills_out(self):
        wide = canvas_font.glyph("W", self.faces)
        self.assertGreater(canvas_font.advance(wide), 6)  # the slab W is wider than the game's
        self.assertEqual(canvas_font.advance(canvas_font.glyph("W", self.faces, widest=5)), 6)
        narrow = canvas_font.advance(canvas_font.glyph("e", self.faces))
        fitted = canvas_font.advance(canvas_font.glyph("e", self.faces, widest=narrow + 1))
        self.assertEqual(fitted, narrow + 1)  # widened to the game's width, within STRETCH
        thin = canvas_font.advance(canvas_font.glyph(".", self.faces, widest=8))
        self.assertLess(thin, 9)  # a glyph under 3 GUI pixels is never stretched far

    def test_the_games_widths_are_read_from_its_sheets(self):
        sheet = Image.new("RGBA", (16, 8), (0, 0, 0, 0))
        for x in range(0, 5):
            sheet.putpixel((x, 3), (255, 255, 255, 255))  # "A": ink 5 pixels wide
        sheet.putpixel((8, 3), (255, 255, 255, 255))  # "i": 1 pixel
        providers = [{"type": "bitmap", "file": "minecraft:font/test.png", "height": 8, "chars": ["Ai"]},
                     {"type": "space", "advances": {" ": 4}}]
        self.assertEqual(canvas_font.game_widths(providers, lambda file: sheet), {"A": 5, "i": 1})


class SpritesTest(unittest.TestCase):
    """The game's small interface sprites retinted into the pack's materials (canvas_sprites, Dec 26)."""

    def materials(self):
        from art import canvas_sprites
        swatch = lambda colour: Image.new("RGB", (32, 32), colour)
        return canvas_sprites.Materials(swatch((180, 100, 55)), swatch((220, 150, 80)), swatch((100, 55, 34)))

    def test_static_gui_pass_preserves_provider_animations(self):
        prefix = "minecraft:gui/sprites/"
        trial, expiry, plain = (prefix + s for s in ("icon/trial_available", "realm_status/expires_soon",
                                                      "realm_status/open"))
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            data = {trial: ((16, 96), {"animation": {"frames": list(range(6))}}),
                    expiry: ((10, 56), {"animation": {"height": 28, "frametime": 10}}),
                    plain: ((10, 28), {"gui": {"scaling": {"type": "stretch"}}})}
            for resource, (shape, meta) in data.items():
                path = root / copper_canvas.Sources.entry(resource)
                path.parent.mkdir(parents=True, exist_ok=True)
                Image.new("RGBA", shape, "orange").save(path)
                path.with_suffix(".png.mcmeta").write_bytes(json.dumps(meta).encode())
            sources = copper_canvas.Sources(root / "absent.jar", root, root)
            library = canvas.Library(root / "library")
            with mock.patch.object(copper_canvas, "sprite_materials", return_value=self.materials()):
                for size in (16, 32, 64):
                    out = root / str(size)
                    count = copper_canvas.sprites_pass(out, sources, size, library, None, None)
                    self.assertEqual(count, int(size >= 32))
                    for resource in (trial, expiry):
                        path = out / sources.entry(resource)
                        self.assertFalse(path.exists())
                        self.assertFalse(path.with_suffix(".png.mcmeta").exists())
                    if size >= 32:
                        path = out / sources.entry(plain)
                        self.assertEqual(path.with_suffix(".png.mcmeta").read_bytes(), sources.read(plain, ".mcmeta"))
                        with Image.open(path) as image:
                            self.assertEqual(image.size, (10 * size // 16, 28 * size // 16))
                path = out / sources.entry(expiry)
                path.write_bytes(sources.read(expiry))
                with self.assertRaisesRegex(ValueError, "expires_soon"):
                    copper_canvas.sprites_pass(out, sources, 64, library, None, None)
                self.assertEqual(path.read_bytes(), sources.read(expiry))

    def test_scale2x_rounds_a_diagonal_and_keeps_straight_edges(self):
        import numpy as np
        from art import canvas_sprites
        a = np.zeros((3, 3, 1), np.int64)
        a[0, 1] = a[1, 0] = 1  # the pixel at (1, 1) has like neighbours above and to its left
        big = canvas_sprites.scale2x(a)[..., 0]
        self.assertEqual(big.shape, (6, 6))
        self.assertEqual(big[2, 2], 1)  # its top-left quarter takes their value
        self.assertEqual(big[2:4, 2:4].sum(), 1)  # and only that quarter
        flat = np.zeros((4, 4, 1), np.int64)
        flat[:, :2] = 1  # a straight edge
        self.assertTrue((canvas_sprites.scale2x(flat)[..., 0] == flat[..., 0].repeat(2, 0).repeat(2, 1)).all())

    def test_retint_moves_greys_onto_materials_and_keeps_colours(self):
        import numpy as np
        from art import canvas_sprites
        game = np.zeros((10, 10, 4), np.uint8)
        game[..., 3] = 255
        game[..., :3] = 139  # the game's button grey
        game[4:6, 4:6, :3] = (200, 20, 20)  # a red mark
        game[:2, :2, 3] = 0  # a clear corner (Scale2x rounds a one-pixel notch, as it should)
        out = np.asarray(canvas_sprites.retint(Image.fromarray(game), "copper", self.materials(), 4)).astype(int)
        self.assertEqual(out.shape, (40, 40, 4))
        self.assertTrue(abs(out[30, 30, :3] - (180, 100, 55)).max() <= 2)  # copper at the button grey
        self.assertTrue((out[18, 18, :3] == (200, 20, 20)).all())  # the red mark kept
        self.assertTrue((out[:4, :4, 3] == 0).all() and out[8, 8, 3] == 255)  # alpha kept
        field = np.zeros((6, 6, 4), np.uint8)
        field[..., 3] = 255
        field[0, :, :3] = 160  # a light border over a black field
        inset = np.asarray(canvas_sprites.retint(Image.fromarray(field), "inset", self.materials(), 2)).astype(int)
        self.assertGreater(inset[8, 8, :3].mean(), 30)  # the black field is walnut, not a hole
        self.assertGreater(inset[0, 0, 0], inset[0, 0, 2] + 60)  # the border copper

    def test_a_slot_hint_is_the_socket_with_the_hint_inlaid(self):
        import numpy as np
        from art import canvas_sprites
        hint = np.full((16, 16, 4), (139, 139, 139, 255), np.uint8)
        hint[4:12, 6:10, :3] = 100  # a darker silhouette
        socket = Image.new("RGBA", (72, 72), (60, 40, 25, 255))
        out = np.asarray(canvas_sprites.slot_hint(Image.fromarray(hint), socket, 4, self.materials())).astype(int)
        self.assertEqual(out.shape, (64, 64, 4))
        self.assertTrue((out[2, 2, :3] == (60, 40, 25)).all())  # the socket's floor
        self.assertTrue(abs(out[30, 30, :3] - (60, 40, 25)).max() > 20)  # with the hint inlaid


class TintTest(unittest.TestCase):
    def test_nearly_grey_vanilla_foliage_with_a_tintindex_is_painted_grey(self):
        noisy = Image.new("RGBA", (16, 16), (120, 122, 119, 255))  # the game's leaves carry a few levels of colour
        brown = Image.new("RGBA", (16, 16), (120, 90, 60, 255))
        grey = Image.new("RGBA", (16, 16), (128, 128, 128, 255))
        sources = FakeSources({}, tinted={"minecraft:block/oak_leaves", "minecraft:block/cherry_leaves"})
        tile = lambda target: {"target": target, "kind": "tile"}
        self.assertTrue(copper_canvas.tints(tile("minecraft:block/oak_leaves"), noisy, sources))
        self.assertFalse(copper_canvas.tints(tile("minecraft:block/cherry_leaves"), brown, sources))  # coloured art
        self.assertFalse(copper_canvas.tints(tile("create:block/chute_large"), noisy, sources))  # no vanilla tint
        self.assertTrue(copper_canvas.tints(tile("create:block/anything"), grey, sources))  # exactly grey: as before
        self.assertFalse(copper_canvas.tints({"target": "x:y", "kind": "guided"}, grey, sources))
        self.assertFalse(copper_canvas.tints(dict(tile("minecraft:block/oak_leaves"), tint=False), noisy, sources))


class WrapTest(unittest.TestCase):
    def test_a_guided_side_with_wrap_x_repeats_left_to_right_and_keeps_its_top_band(self):
        import numpy as np
        rng = np.random.default_rng(4)
        rows = np.zeros((256, 256, 3))
        rows[:64] = (60, 150, 50)  # a grass band along the top over dirt
        rows[64:] = (120, 80, 50)
        rows += np.linspace(0, 60, 256)[None, :, None] + rng.normal(0, 6, rows.shape)  # left and right edges differ
        painted = Image.fromarray(np.clip(rows, 0, 255).astype(np.uint8))
        entry = {"target": "minecraft:block/grass_block_side", "kind": "guided", "wrap": "x", "calibrate": 0.0}
        master, record = copper_canvas.finish_one(entry, painted, None, False)
        a = np.asarray(master, dtype=float)
        self.assertEqual(master.size, painted.size)
        self.assertEqual(record["wrap"], "x")
        before = np.abs(rows[:, 0] - rows[:, -1]).mean()
        self.assertLess(np.abs(a[:, 0] - a[:, -1]).mean(), before / 3)  # joined across the side edges
        self.assertGreater(a[:32, :, 1].mean() - a[-32:, :, 1].mean(), 40)  # still green on top, dirt below
        small = canvas.shrink(master, 64, wrap=record["wrap"])
        self.assertEqual(small.size, (64, 64))


class GridAndSpillTest(unittest.TestCase):
    def test_pixels_copied_as_squares_score_high_and_a_painting_does_not(self):
        rng = np.random.default_rng(3)
        sprite = Image.fromarray(rng.integers(0, 255, (16, 16, 3), dtype=np.uint8))
        copied = sprite.resize((512, 512), Image.NEAREST)
        painted = Image.fromarray(rng.integers(0, 255, (64, 64, 3), dtype=np.uint8)).resize((512, 512), Image.BICUBIC)
        self.assertGreater(guides.grid_score(copied, 16, 16), 3.0)
        self.assertLess(guides.grid_score(painted, 16, 16), 2.0)
        self.assertIn("grid", guides.checks(copied, sprite.convert("RGBA")))

    def test_magenta_invented_on_a_solid_texture_is_refilled_unless_the_game_has_magenta(self):
        source = Image.new("RGBA", (16, 16), (200, 190, 170, 255))
        painted = Image.new("RGB", (256, 256), (210, 200, 180))
        painted.paste((255, 0, 255), (64, 64, 96, 96))
        entry = {"target": "test:block/bark", "kind": "guided"}
        with contextlib.redirect_stdout(io.StringIO()):
            master, record = copper_canvas.finish_one(dict(entry, calibrate=0.0), painted, source, False)
        self.assertEqual(master.mode, "RGB")
        self.assertFalse(guides.spill_mask(np.asarray(master.convert("RGBA"))).any())
        magenta_source = source.copy()
        magenta_source.putpixel((0, 0), (230, 20, 220, 255))
        with contextlib.redirect_stdout(io.StringIO()):
            kept, _ = copper_canvas.finish_one(dict(entry, calibrate=0.0), painted, magenta_source, False)
        self.assertTrue(guides.spill_mask(np.asarray(kept.convert("RGBA"))).any())


class VariantTest(unittest.TestCase):
    def test_state_endings_make_one_family(self):
        stem = guides.variant_stem
        self.assertEqual(stem("create:block/threshold_switch/level_3"), stem("create:block/threshold_switch/level_0"))
        self.assertEqual(stem("minecraft:block/copper_bulb_lit_powered"), "minecraft:block/copper_bulb")
        self.assertEqual(stem("minecraft:block/observer_back_on"), "minecraft:block/observer_back")
        self.assertNotEqual(stem("minecraft:block/observer_back"), stem("minecraft:block/observer_front"))

    def test_a_variant_takes_the_base_painting_except_where_its_game_texture_differs(self):
        base_src = Image.new("RGBA", (16, 16), (100, 100, 100, 255))
        member_src = base_src.copy()
        member_src.putpixel((12, 12), (250, 40, 40, 255))
        share, differ = guides.source_difference(base_src, member_src)
        self.assertAlmostEqual(share, 1 / 256)
        base = Image.new("RGBA", (256, 256), (10, 120, 200, 255))
        member = Image.new("RGBA", (256, 256), (200, 30, 30, 255))
        out = guides.compose_variant(base, member, differ)
        self.assertEqual(out.getpixel((20, 20)), (10, 120, 200, 255))  # far from the difference: the base
        self.assertEqual(out.getpixel((12 * 16 + 8, 12 * 16 + 8)), (200, 30, 30, 255))  # inside it: the member
        self.assertEqual(guides.source_difference(base_src, Image.new("RGBA", (16, 32)))[1], None)


    def test_a_mob_state_moves_the_painting_only_where_the_game_changes_it(self):
        import numpy as np
        base_src = Image.new("RGBA", (16, 8), (120, 90, 60, 255))
        base_src.putpixel((3, 2), (240, 240, 240, 255))  # the eye
        tame = base_src.copy()
        tame.putpixel((3, 2), (150, 150, 150, 255))  # the eye closes to a lid
        # Seeded noise: a random painting could be darkened past black across the whole eye, leaving no brushwork.
        noise = np.random.default_rng(7).normal(128, 30, (128, 256, 3)).clip(0, 255).astype(np.uint8)
        painting = Image.fromarray(noise, "RGB")
        out = np.asarray(guides.state_variant(painting, base_src, tame), dtype=float)
        paint = np.asarray(painting, dtype=float)
        self.assertEqual(out.shape, paint.shape)
        far = (slice(80, 120), slice(150, 250))
        self.assertLess(np.abs(out[far] - paint[far]).max(), 1.0)  # untouched where the game's skins agree
        eye = (slice(2 * 16 + 4, 3 * 16 - 4), slice(3 * 16 + 4, 4 * 16 - 4))
        self.assertLess(out[eye].mean(), paint[eye].mean() - 60)  # darkened where the eye closes
        self.assertGreater(out[eye].std(), 1.0)  # with the painting's own brushwork kept


class LightFramesTest(unittest.TestCase):
    """#504, animation method 1: a lantern's frames rebuilt from one painting where the game's frames differ."""

    @staticmethod
    def strip():
        frames = []
        for n in range(3):
            frame = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
            ImageDraw.Draw(frame).rectangle((2, 2, 13, 13), fill=(90, 70, 50, 255))
            ImageDraw.Draw(frame).rectangle((6, 6, 9, 9), fill=(120 + 60 * n, 90 + 40 * n, 40, 255))  # the flame
            frames.append(frame)
        image = Image.new("RGBA", (16, 48))
        for n, frame in enumerate(frames):
            image.paste(frame, (0, 16 * n))
        return image, frames

    def test_a_strip_splits_into_square_frames_and_its_timeline_reads_the_metadata(self):
        image, frames = self.strip()
        found, _ = copper_canvas.Sources.split(image, {"frametime": 8})
        self.assertEqual([f.tobytes() for f in found], [f.tobytes() for f in frames])
        self.assertEqual(copper_canvas.timeline({"frametime": 8}, 3), [(0, 8), (1, 8), (2, 8)])
        self.assertEqual(copper_canvas.timeline({"frametime": 2, "frames": [0, {"index": 2, "time": 5}, 1]}, 3),
                         [(0, 2), (2, 5), (1, 2)])

    def test_a_light_strip_moves_colour_only_where_the_game_frames_differ(self):
        image, frames = self.strip()
        meta = {"animation": {"frametime": 8}}

        class Strip:
            def frames(self, resource):
                return copper_canvas.Sources.split(image, meta["animation"])

            def read(self, resource, suffix=""):
                return json.dumps(meta).encode("utf-8")

        painting = Image.effect_noise((1024, 1024), 40).convert("RGB")
        record = {"kind": "silhouette", "wrap": False, "alpha": True}
        with tempfile.TemporaryDirectory() as folder:
            strip = copper_canvas.light_strip("minecraft:block/lantern", record, painting, Strip(), 64, Path(folder))
            saved = json.loads((Path(folder) / "assets/minecraft/textures/block/lantern.png.mcmeta").read_text())
        self.assertEqual(strip.size, (64, 192))
        self.assertEqual(saved, meta)
        pixels = np.asarray(strip, dtype=np.int16).reshape(3, 64, 64, 4)
        self.assertTrue((pixels[..., 3] == pixels[0, ..., 3]).all())  # every frame keeps the game's alpha
        self.assertEqual(np.abs(pixels[1, 8:16, 8:56] - pixels[0, 8:16, 8:56]).max(), 0)  # the lantern's body is still
        self.assertGreater(pixels[2, 28:36, 28:36, :3].mean(), pixels[0, 28:36, 28:36, :3].mean() + 20)  # the flame brightens


class RollFramesTest(unittest.TestCase):
    """#504: a running machine's drum scrolls under fixed bands; its frames roll the idle face's painting."""

    def test_the_scroll_is_found_and_still_bands_stay_put(self):
        first = Image.new("RGB", (16, 16), (200, 190, 170))
        draw = ImageDraw.Draw(first)
        for x in range(0, 16, 4):
            draw.rectangle((x, 4, x + 1, 11), fill=(40, 50, 50))  # flutes between plain bands
        frame = Image.fromarray(np.roll(np.asarray(first), -1, axis=1))
        frame.paste(first.crop((0, 0, 16, 4)), (0, 0))
        frame.paste(first.crop((0, 12, 16, 16)), (0, 12))
        self.assertEqual(copper_canvas.best_roll(first, frame), (-1, 0))
        self.assertEqual(copper_canvas.best_roll(first, first), (0, 0))
        painting = Image.effect_noise((64, 64), 50).convert("RGB")
        still = (np.array([True] * 4 + [False] * 8 + [True] * 4), np.zeros(16, bool))
        moved = np.asarray(copper_canvas.rolled(painting, -1, 0, still, 4))
        a = np.asarray(painting)
        self.assertTrue((moved[:16] == a[:16]).all() and (moved[48:] == a[48:]).all())  # the bands stay
        self.assertTrue((moved[16:48] == np.roll(a, -4, axis=1)[16:48]).all())  # the drum rolls a texel


class FlowFramesTest(unittest.TestCase):
    """#504: a flowing fluid's frames are its still fluid's painting, tiled and scrolled as the game's flow scrolls."""

    def test_the_downward_scroll_is_found_without_a_sideways_guess(self):
        first = Image.effect_noise((32, 32), 60).convert("RGB")
        self.assertEqual(copper_canvas.best_scroll(first, first), 0)
        self.assertEqual(copper_canvas.best_scroll(first, Image.fromarray(np.roll(np.asarray(first), 3, axis=0))), 3)

    def test_a_flow_tiles_the_still_painting_and_rolls_it_frame_by_frame(self):
        first = Image.effect_noise((32, 32), 60).convert("RGBA")
        game = [Image.fromarray(np.roll(np.asarray(first), n, axis=0)) for n in range(4)]
        strip = Image.new("RGBA", (32, 128))
        for n, frame in enumerate(game):
            strip.paste(frame, (0, 32 * n))
        meta = {"animation": {}}

        class Flow:
            def frames(self, resource):
                return copper_canvas.Sources.split(strip, meta["animation"])

            def image(self, resource):
                return Image.new("RGBA", (16, 16))  # the still fluid's game face

            def read(self, resource, suffix=""):
                return json.dumps(meta).encode("utf-8")

        still = Image.effect_noise((64, 64), 50).convert("RGBA")  # its 64x edition: 4 pixels a texel
        with tempfile.TemporaryDirectory() as folder:
            built = copper_canvas.flow_strip("minecraft:block/water_flow", "minecraft:block/water_still", still,
                                             Flow(), Path(folder))
            saved = json.loads((Path(folder) / "assets/minecraft/textures/block/water_flow.png.mcmeta").read_text())
        self.assertEqual(saved, meta)
        self.assertEqual(built.size, (128, 512))  # a 32-texel flow at 4 pixels a texel, four frames
        pixels = np.asarray(built).reshape(4, 128, 128, 4)
        tiled = np.tile(np.asarray(still), (2, 2, 1))
        self.assertTrue((pixels[0] == tiled).all())
        self.assertTrue((pixels[2] == np.roll(tiled, 8, axis=0)).all())  # two texels down

    def test_a_drum_painting_is_rebuilt_to_repeat_every_period(self):
        painting = Image.effect_noise((64, 64), 60).convert("RGB")  # a 16-texel face, 4 pixels a texel
        built = np.asarray(copper_canvas.periodic_band(painting, 16, 8), dtype=np.int16)
        self.assertEqual(built.shape, (64, 64, 3))
        self.assertTrue((built[:32] == built[32:]).all())  # repeats every 8 texels, so a 16-texel roll wraps clean
        self.assertIn("coppermine:block/quarry_roll_active", copper_canvas.ROLL_FRAMES)

    def test_lit_twins_start_from_their_idle_face(self):
        self.assertEqual(copper_canvas.LIT_FROM["minecraft:block/soul_lantern"], "minecraft:block/lantern")
        self.assertNotIn("minecraft:block/soul_lantern", copper_canvas.LIGHT_FRAMES)  # not painted twice
        self.assertIn("minecraft:block/lava_still", copper_canvas.LIGHT_FRAMES)
        self.assertEqual(copper_canvas.FLOW_FROM["minecraft:block/lava_flow"], "minecraft:block/lava_still")


class FaceDriftTest(unittest.TestCase):
    """#504: the sheep's face was painted two texels right of its square, so only half of it showed in game."""

    @staticmethod
    def head(shift=0, scale=8):
        image = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        draw = ImageDraw.Draw(image)
        draw.rectangle((0, 0, 11, 5), fill=(200, 160, 130, 255))  # the head's unwrap: box (0, 0, 4, 4, 2)
        for x, y in ((2, 3), (5, 3), (3, 5), (4, 5)):  # two eyes and a mouth on the front square (2..5, 2..5)
            draw.point((x + shift, y), fill=(30, 20, 20, 255))
        return image if scale == 1 else image.resize((16 * scale, 16 * scale), Image.NEAREST)

    def test_a_face_painted_off_its_square_is_reported(self):
        box = ("head", 0, 0, 4, 4, 2)
        source = self.head(scale=1)
        kept = guides.face_drift(self.head(), source, box)
        moved = guides.face_drift(self.head(shift=2), source, box)
        self.assertEqual(kept[2:], (0, 0))
        self.assertFalse(guides.face_drifted(kept))
        self.assertEqual(moved[2:], (2, 0))
        self.assertTrue(guides.face_drifted(moved))

    def test_a_plain_or_empty_face_has_nothing_to_place(self):
        plain = Image.new("RGBA", (16, 16), (200, 160, 130, 255))
        self.assertIsNone(guides.face_drift(plain.resize((128, 128)), plain, ("head", 0, 0, 4, 4, 2)))
        empty = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        self.assertIsNone(guides.face_drift(empty.resize((128, 128)), empty, ("head", 0, 0, 4, 4, 2)))


class FrameTest(unittest.TestCase):
    def test_item_frames_keep_the_painted_case_and_move_only_the_games_needle(self):
        import numpy as np
        frames = []
        for n in range(8):  # a grey case, a dark dial and a red needle pixel walking round it
            f = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
            f.paste((150, 150, 150, 255), (2, 2, 14, 14))
            f.paste((30, 30, 30, 255), (4, 4, 12, 12))
            f.putpixel((5 + n % 6, 6 + n // 6), (220, 20, 20, 255))
            frames.append(f)
        base = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
        base.paste((200, 170, 90, 255), (8, 8, 56, 56))  # painted brass case
        base.paste((20, 40, 60, 255), (16, 16, 48, 48))  # painted dial
        base.paste((250, 250, 250, 255), (20, 24, 28, 28))  # the painting's own needle, where the game's first is
        for n in (0, 3):
            a = np.asarray(copper_canvas.guides.frame(base, frames, n, 64), dtype=int)
            x, y = 4 * (5 + n % 6) + 2, 4 * (6 + n // 6) + 2
            self.assertEqual(tuple(a[y, x, :3]), (220, 20, 20))  # the game's needle for this frame
            self.assertEqual(tuple(a[10, 10, :3]), (200, 170, 90))  # case untouched
            other = 4 * (5 + (n + 2) % 6) + 2
            self.assertLess(a[y, other, 0], 150)  # no needle where another frame has it
            self.assertFalse((a[16:48, 16:48, :3] == 250).all(axis=-1).any())  # the painted needle is filled over


class LibraryTest(unittest.TestCase):
    def setUp(self):
        self.root = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.root)
        self.library = canvas.Library(self.root)
        self.job = canvas.Job(prompt="stone", images=[("guide", b"png")], tags={"target": "minecraft:block/stone"})

    def test_job_name_ignores_tags_and_follows_the_request(self):
        same = canvas.Job(prompt="stone", images=[("guide", b"png")], tags={"other": 1})
        self.assertEqual(self.job.name(), same.name())
        self.assertNotEqual(self.job.name(), canvas.Job(prompt="stone", quality="medium").name())
        self.assertEqual(self.job.params()["n"], 1)

    def test_cost_counts_image_and_text_input_and_output(self):
        usage = {"input_tokens_details": {"image_tokens": 1000, "text_tokens": 200}, "output_tokens": 1000}
        self.assertAlmostEqual(canvas.cost(usage), 1000 * 8e-6 + 200 * 5e-6 + 1000 * 30e-6)
        self.assertEqual(canvas.cost(None), 0.0)

    def test_one_paid_request_is_saved_ledgered_and_then_reused(self):
        receipt = {"http_status": 200, "usage": {"output_tokens": 100}}
        with mock.patch.object(canvas, "request", return_value=(b"raw-png", dict(receipt))) as request:
            data, paid = self.library.paint(self.job, key="test-key")
            again, paid_again = self.library.paint(self.job, key="test-key")
        self.assertEqual((data, paid, again, paid_again), (b"raw-png", True, b"raw-png", False))
        self.assertEqual(request.call_count, 1)
        rows = [json.loads(l) for l in (self.root / "ledger.jsonl").read_text(encoding="utf-8").splitlines()]
        self.assertEqual(len(rows), 1)
        self.assertEqual(rows[0]["tags"], {"target": "minecraft:block/stone"})
        self.assertEqual(self.library.spent(), (rows[0]["usd"], 1))
        self.assertNotIn("test-key", json.dumps(rows) + (self.library.folder(self.job) / "request.json").read_text())

    def test_unknown_outcome_blocks_a_second_paid_request(self):
        with mock.patch.object(canvas, "request", side_effect=RuntimeError("interrupted")):
            with self.assertRaises(RuntimeError):
                self.library.paint(self.job, key="k")
        with mock.patch.object(canvas, "request") as request:
            with self.assertRaisesRegex(RuntimeError, "unknown outcome"):
                self.library.paint(self.job, key="k")
            request.assert_not_called()
        with self.assertRaisesRegex(RuntimeError, "no request allowed"):
            self.library.paint(canvas.Job(prompt="dirt"), allow=False)

    def test_ledger_failure_retains_png_but_blocks_reuse_and_repayment(self):
        def interrupted(job, key):
            (self.root / "ledger.jsonl").mkdir()  # make the append fail after a response arrives
            return b"raw-png", {"http_status": 200, "usage": {"output_tokens": 100}}

        with mock.patch.object(canvas, "request", side_effect=interrupted) as request:
            with self.assertRaises(OSError):
                self.library.paint(self.job, key="dummy")
            folder = self.library.folder(self.job)
            self.assertEqual((folder / "raw.png").read_bytes(), b"raw-png")
            self.assertTrue((folder / "receipt.json").is_file())
            self.assertTrue((folder / "pending").is_file())
            with self.assertRaisesRegex(RuntimeError, "unknown outcome"):
                self.library.raw(self.job)
            with self.assertRaisesRegex(RuntimeError, "unknown outcome"):
                self.library.paint(self.job, key="dummy")
            request.assert_called_once()

    def test_a_paid_job_with_missing_or_damaged_files_is_not_sent_again(self):
        with mock.patch.object(canvas, "request", return_value=(b"raw-png", {"http_status": 200})) as request:
            self.library.paint(self.job, key="dummy")
            folder = self.library.folder(self.job)
            (folder / "raw.png").write_bytes(b"damaged")
            with self.assertRaisesRegex(RuntimeError, "receipt"):
                self.library.raw(self.job)
            (folder / "raw.png").unlink()
            with self.assertRaisesRegex(RuntimeError, "receipt"):
                self.library.paint(self.job, key="dummy")
            (folder / "receipt.json").unlink()
            with self.assertRaisesRegex(RuntimeError, "already paid"):
                self.library.paint(self.job, key="dummy")
            request.assert_called_once()

    def test_a_refusal_stops_after_one_request_and_never_logs_provider_text(self):
        refused = canvas.RefusedError({"http_status": 400, "error": "safety system: private detail",
                                       "error_code": "moderation_blocked"})
        with mock.patch.object(canvas, "request", side_effect=refused) as request:
            with self.assertRaises(canvas.RefusedError) as raised:
                self.library.paint(self.job, key="dummy")
            request.assert_called_once()
        folder = self.library.folder(self.job)
        self.assertFalse((folder / "pending").exists())
        self.assertEqual(json.loads((folder / "refused-1.json").read_text()), {"http_status": 400})
        row = json.loads((self.root / "ledger.jsonl").read_text())
        self.assertEqual((row["usd"], row["outcome"]), (0, "refused"))
        self.assertNotIn("private detail", str(raised.exception) + json.dumps(row))
        self.assertEqual(self.library.spent(), (0, 0))

    def test_separate_attempts_keep_each_receipt_and_ignore_legacy_refusals_in_paid_count(self):
        (self.root / "ledger.jsonl").write_text('{"usd":0,"tags":{"outcome":"refused (attempt 1): old"}}\n')
        for code in (400, 401):
            with mock.patch.object(canvas, "request", side_effect=canvas.RefusedError({"http_status": code})):
                with self.assertRaises(canvas.RefusedError):
                    self.library.paint(self.job, key="dummy")
        folder = self.library.folder(self.job)
        self.assertEqual([json.loads((folder / f"refused-{i}.json").read_text())["http_status"]
                          for i in (1, 2)], [400, 401])
        self.assertEqual(self.library.spent(), (0, 0))

    def test_server_error_keeps_pending_and_does_not_echo_response(self):
        http = mock.Mock()
        http.post.return_value.status_code = 503
        http.post.return_value.text = "private detail"
        with mock.patch.dict("sys.modules", requests=http):
            with self.assertRaisesRegex(RuntimeError, "unknown") as error:
                self.library.paint(self.job, key="dummy")
        self.assertNotIn("private detail", str(error.exception))
        self.assertTrue((self.library.folder(self.job) / "pending").is_file())
        http.post.assert_called_once()

    def test_paint_previews_do_not_apply_cached_responses_and_default_cap_is_one(self):
        plan = self.root / "plan.json"
        jobs = [{"kind": "tile", "target": f"t:block/{name}"} for name in ("a", "b", "c")]
        plan.write_text(json.dumps({"jobs": jobs}))

        def prepare(name, group, *a, **k):
            return canvas.Job(prompt=group[0]["target"]), lambda raw: []

        with mock.patch.object(canvas, "Library", return_value=self.library), \
                mock.patch.object(copper_canvas, "Sources"), mock.patch.object(copper_canvas, "style"), \
                mock.patch.object(copper_canvas, "frame_batches", side_effect=lambda entries, _: entries), \
                mock.patch.object(copper_canvas, "paintable", return_value=True), \
                mock.patch.object(copper_canvas, "prepare", side_effect=prepare), \
                mock.patch.object(copper_canvas, "keep") as keep, \
                mock.patch.object(self.library, "raw", side_effect=lambda j: b"cached" if j.prompt.endswith("a") else None), \
                mock.patch.object(self.library, "paint", return_value=(b"png", True)) as request, \
                contextlib.redirect_stdout(io.StringIO()):
            command = ["paint", str(plan), "--workers", "4"]
            for flags in (["--dry-run"], ["--max-requests", "0"], ["--max-requests", "-1"]):
                self.assertEqual(copper_canvas.main(command + flags), 0)
                request.assert_not_called()
                keep.assert_not_called()
            self.assertEqual(copper_canvas.main(command), 0)
            request.assert_called_once()
            self.assertEqual(keep.call_count, 2)
            with mock.patch.object(copper_canvas, "register_derived") as register, \
                    mock.patch.object(copper_canvas, "retire_rejected") as retire:
                self.assertEqual(copper_canvas.main(command + ["--out", str(self.root / "trial")]), 0)
                register.assert_not_called()
                retire.assert_not_called()

    def test_saving_a_master_keeps_the_earlier_one(self):
        first = self.library.save_master("minecraft:block/stone", Image.new("RGB", (8, 8), "red"), {"kind": "tile"})
        self.library.save_master("minecraft:block/stone", Image.new("RGB", (8, 8), "blue"), {"kind": "tile"})
        self.assertEqual(Image.open(first).getpixel((0, 0)), (0, 0, 255))
        history = list((self.root / "history" / "minecraft" / "block").glob("stone-*.png"))
        self.assertEqual(len(history), 1)
        self.assertEqual(Image.open(history[0]).getpixel((0, 0)), (255, 0, 0))


    def test_saving_the_same_painting_again_files_nothing_in_history(self):
        self.library.save_master("minecraft:block/stone", Image.new("RGB", (8, 8), "red"), {"kind": "tile", "job": "a"})
        self.library.save_master("minecraft:block/stone", Image.new("RGB", (8, 8), "red"), {"kind": "tile", "job": "b"})
        self.assertFalse((self.root / "history").exists())
        record = json.loads(self.library.master_path("minecraft:block/stone").with_suffix(".json").read_text())
        self.assertEqual(record["job"], "b")

    def test_paint_leaves_finished_masters_even_without_the_private_response(self):
        class Job:
            def __init__(self, target):
                self.target, self.tags, self.images = target, {}, []

            def name(self):
                return "job-" + self.target

        library = self.library
        library.raw = lambda job: None if job.target == "a:block/done" else b"saved"
        library.save_master("a:block/done", Image.new("RGB", (4, 4)), {"kind": "tile", "job": "job-a:block/done"})
        library.save_master("a:block/old", Image.new("RGB", (4, 4)), {"kind": "tile", "job": "an earlier request"})
        units = [(None, [{"target": "a:block/done", "kind": "tile"}]), (None, [{"target": "a:block/old", "kind": "tile"}])]
        plan = self.root / "plan.json"
        plan.write_text('{"jobs": []}', encoding="utf-8")
        args = argparse.Namespace(plan=str(plan), only=None, dry_run=False, max_requests=5, budget=100.0, workers=1, out=None)
        with mock.patch.object(copper_canvas.canvas, "Library", return_value=library), \
                mock.patch.object(copper_canvas, "Sources"), mock.patch.object(copper_canvas, "Art"), \
                mock.patch.object(copper_canvas, "style", return_value={}), \
                mock.patch.object(copper_canvas, "register_derived"), mock.patch.object(copper_canvas, "retire_rejected"), \
                mock.patch.object(copper_canvas, "selected", side_effect=lambda plan, only, art: plan), \
                mock.patch.object(copper_canvas, "frame_batches", side_effect=lambda entries, sources: entries), \
                mock.patch.object(copper_canvas, "units", return_value=units), \
                mock.patch.object(copper_canvas, "paintable", return_value=True), \
                mock.patch.object(copper_canvas, "prepare", side_effect=lambda name, group, *a, **k: (Job(group[0]["target"]), lambda raw: [])), \
                mock.patch.object(copper_canvas, "keep") as keep, mock.patch.object(library, "paint") as paint, \
                contextlib.redirect_stdout(io.StringIO()):
            self.assertEqual(copper_canvas.paint(args), 0)
        paint.assert_not_called()
        # Only the master finished from another request is finished again from the saved one.
        self.assertEqual([call.args[1].target for call in keep.call_args_list], ["a:block/old"])

    def test_checkpoint_requires_every_door_half_frame_and_matching_png(self):
        for entry, resources in [
            ({"target": "a:t", "bottom": "a:b"}, ["a:t", "a:b"]),
            ({"target": "a:f@00", "texture": "a:f", "kind": "frames", "frames": [0, 2]}, ["a:f@00", "a:f@02"]),
            ({"target": "a:tile", "save_as": "a:variant"}, ["a:variant"]),
        ]:
            with self.subTest(entry=entry):
                self.assertFalse(copper_canvas.finished(self.library, [entry], self.job))
                for resource in resources:
                    path = self.library.save_master(resource, texture(), {"job": self.job.name()})
                self.assertTrue(copper_canvas.finished(self.library, [entry], self.job))
                path.write_bytes(b"damaged")
                self.assertFalse(copper_canvas.finished(self.library, [entry], self.job, cached=True))
                with self.assertRaisesRegex(ValueError, "Incomplete masters"):
                    copper_canvas.finished(self.library, [entry], self.job)
                path.unlink()
                with self.assertRaisesRegex(ValueError, "Incomplete masters"):
                    copper_canvas.finished(self.library, [entry], self.job)

    def test_matching_sheet_words_cannot_hide_damaged_paint(self):
        path = self.library.save_master("a:tile", texture(), {"cell_sha256": "cell"})
        path.write_bytes(b"damaged")
        with self.assertRaisesRegex(ValueError, "recorded master"):
            copper_canvas.current_cell(self.library, "a:tile", "sheet", "cell")

    def test_saves_within_one_second_keep_every_earlier_master(self):
        with mock.patch("time.strftime", return_value="20261223-120000"):
            for colour in ((255, 0, 0), (0, 255, 0), (0, 0, 255)):
                self.library.save_master("minecraft:block/stone", Image.new("RGB", (4, 4), colour), {"kind": "tile"})
        kept = sorted((self.root / "history" / "minecraft" / "block").glob("stone-*.png"))
        self.assertEqual([p.name for p in kept], ["stone-20261223-120000-2.png", "stone-20261223-120000.png"])
        self.assertEqual({Image.open(p).getpixel((0, 0)) for p in kept}, {(255, 0, 0), (0, 255, 0)})

    def test_a_rejected_entry_retires_its_master_so_pack_never_ships_it(self):
        plan = {"jobs": [{"target": "create:block/cogwheel", "kind": "guided", "brief": "x", "rejected": "cog icons"}]}
        # A repaint by another plan is the replacement, not the rejected painting.
        self.library.save_master("create:block/cogwheel", Image.new("RGB", (4, 4)), {"kind": "guided", "plan": "new.json"})
        with contextlib.redirect_stdout(io.StringIO()):
            copper_canvas.retire_rejected(plan, self.library, plan_name="old.json")
        self.assertTrue(self.library.master_path("create:block/cogwheel").exists())
        self.library.save_master("create:block/cogwheel", Image.new("RGB", (4, 4)), {"kind": "guided", "plan": "old.json"})
        with contextlib.redirect_stdout(io.StringIO()):
            copper_canvas.retire_rejected(plan, self.library, dry_run=True, plan_name="old.json")
            self.assertTrue(self.library.master_path("create:block/cogwheel").exists())
            copper_canvas.retire_rejected(plan, self.library, plan_name="old.json")
        self.assertFalse(self.library.master_path("create:block/cogwheel").exists())
        self.assertEqual(list(copper_canvas.masters(self.library)), [])
        notes = list((self.root / "history" / "create" / "block").glob("cogwheel-*-rejected.txt"))
        self.assertEqual(notes[0].read_text(encoding="utf-8"), "Rejected: cog icons\n")

    def test_rejection_retires_only_the_plans_saved_frames_even_after_a_timeline_change(self):
        texture = "minecraft:block/seagrass"
        plan = {"jobs": [{"target": texture, "kind": "guided", "rejected": "merged blades"}]}
        own = [texture, texture + "@00", texture + "@04", texture + "@123"]
        other = [texture + "@01", texture + "@04_alt", texture + "_top@00"]
        for name in own + other:
            self.library.save_master(name, Image.new("RGB", (4, 4)),
                                     {"plan": "retry.json" if name.endswith("@01") else "animated.json"})
        log = io.StringIO()
        with contextlib.redirect_stdout(log):
            copper_canvas.retire_rejected(plan, self.library, dry_run=True, plan_name="animated.json")
            self.assertEqual(log.getvalue().count("would retire"), len(own))
            self.assertTrue(all(self.library.master_path(name).exists() for name in own + other))
            copper_canvas.retire_rejected(plan, self.library, plan_name="animated.json")
            copper_canvas.retire_rejected(plan, self.library, plan_name="animated.json")
        self.assertFalse(any(self.library.master_path(name).exists() for name in own))
        self.assertTrue(all(self.library.master_path(name).exists() for name in other))
        self.assertEqual(len(list((self.root / "history").rglob("*-rejected.txt"))), len(own))

    def test_rejected_object_expands_faces_and_saved_outputs_without_rejecting_the_base(self):
        base = "minecraft:block/stone"
        outputs = [base + "_alt", "minecraft:block/door_top", "minecraft:block/door_bottom"]
        plan = {"jobs": [{"object": "fixture", "rejected": "wrong palette"}]}
        art = mock.Mock()
        art.entries.return_value = [{"target": base, "save_as": outputs[0], "kind": "tile"},
                                    {"target": outputs[1], "kind": "door", "bottom": outputs[2]}]
        for name in outputs + [base]:
            self.library.save_master(name, Image.new("RGB", (4, 4)), {"plan": "old.json"})
        with contextlib.redirect_stdout(io.StringIO()):
            copper_canvas.retire_rejected(plan, self.library, art, plan_name="old.json")
        self.assertTrue(self.library.master_path(base).exists())
        self.assertFalse(any(self.library.master_path(name).exists() for name in outputs))


class GuidesTest(unittest.TestCase):
    def test_layouts_continue_across_opposite_edges(self):
        # Joints sit on the canvas edge by design, so compare the edges with each other, not with the interior.
        for name, options in (("bricks", {}), ("planks", {}), ("grid", {"count": 2}),
                              ("bricks", {"rows": 2, "columns": 2})):
            grey = np.asarray(guides.layout(name, **options).convert("L")).astype(int)
            self.assertEqual(grey.shape, (guides.SIZE, guides.SIZE))
            self.assertTrue((grey[0] == grey[-1]).all() and (grey[:, 0] == grey[:, -1]).all(), (name, options))
            self.assertGreater(len(np.unique(grey)), 1)

    def test_silhouette_and_enlarged_follow_only_the_alpha(self):
        source = texture(alpha=True)
        shape = np.asarray(guides.silhouette(source))
        self.assertTrue((shape[:200] == guides.MAGENTA).all())
        self.assertEqual(len(np.unique(shape[600:].reshape(-1, 3), axis=0)), 1)
        enlarged = np.asarray(guides.enlarged(source))
        self.assertTrue((enlarged[:200] == guides.MAGENTA).all())
        self.assertGreater(len(np.unique(enlarged[600:].reshape(-1, 3), axis=0)), 10)

    def test_calibrate_moves_toward_the_game_colour_and_ignores_the_backdrop(self):
        source = Image.new("RGBA", (16, 16), (120, 90, 60, 255))
        painting = Image.new("RGB", (64, 64), (200, 60, 40))
        moved = np.asarray(guides.calibrate(painting, source, 1.0)).reshape(-1, 3).mean(axis=0)
        self.assertTrue(np.allclose(moved, (120, 90, 60), atol=3), moved)
        half = np.asarray(guides.calibrate(painting, source, 0.5)).reshape(-1, 3).mean(axis=0)
        self.assertTrue(120 < half[0] < 200 and 60 < half[1] < 90, half)
        self.assertIs(guides.calibrate(painting, source, 0), painting)
        cutout = source.copy()
        cutout.paste((0, 0, 0, 0), (0, 0, 16, 8))
        framed = Image.new("RGB", (64, 64), guides.MAGENTA)
        framed.paste((200, 60, 40), (0, 32, 64, 64))
        lower = np.asarray(guides.calibrate(framed, cutout, 1.0))[32:].reshape(-1, 3).mean(axis=0)
        self.assertTrue(np.allclose(lower, (120, 90, 60), atol=3), lower)

    def test_derive_rebuilds_a_composed_sheet_from_the_painted_base(self):
        base = texture()
        sheet = Image.new("RGBA", (32, 32))
        sheet.paste(base, (0, 0))
        sheet.paste(base.crop((0, 0, 16, 8)), (16, 0))     # same local position
        sheet.paste(base.crop((0, 8, 16, 16)), (16, 24))    # moved: found by colour
        painted = base.convert("RGB").resize((64, 64), Image.NEAREST)
        derived = np.asarray(guides.derive(painted, base, sheet, 64))
        self.assertEqual(derived.shape, (128, 128, 4))
        enlarged = np.asarray(base.resize((64, 64), Image.NEAREST))
        self.assertTrue((derived[:64, :64] == enlarged).all())
        self.assertTrue((derived[:32, 64:] == enlarged[:32]).all())
        self.assertTrue((derived[96:, 64:, :3] == enlarged[32:, :, :3]).all())
        self.assertTrue((derived[64:96, 64:, 3] == 0).all())

    def test_despill_refills_leftover_magenta_but_keeps_violet_paint(self):
        rgba = np.zeros((16, 16, 4), np.uint8)
        rgba[..., :3], rgba[..., 3] = (120, 90, 60), 255
        rgba[6:9, 6:9, :3] = (250, 10, 245)   # magenta left by the guide
        rgba[11, 4:12, :3] = (69, 9, 71)       # dark magenta where paint met the guide's edge
        rgba[0:3, 0:3, :3] = (150, 90, 200)   # violet paint
        rgba[12:, :, 3] = 0                   # cut out by the game's alpha
        out = np.asarray(guides.despill(Image.fromarray(rgba, "RGBA")))
        self.assertTrue(np.allclose(out[7, 7, :3], (120, 90, 60), atol=1))
        self.assertTrue(np.allclose(out[11, 8, :3], (120, 90, 60), atol=1))
        self.assertTrue((out[0:3, 0:3] == rgba[0:3, 0:3]).all())
        self.assertTrue((out[12:, :, 3] == 0).all())

    def test_recolor_lands_on_the_variants_colour_and_keeps_ink_neutral(self):
        rng = np.random.default_rng(3)
        def game(rgb):
            pixels = np.clip(np.array(rgb, float) + rng.normal(0, 8, (16, 16, 3)), 0, 255).astype(np.uint8)
            return Image.fromarray(pixels, "RGB").convert("RGBA")
        oak, teal = game((190, 150, 90)), game((40, 140, 130))
        master = np.array(Image.new("RGB", (64, 64), (200, 140, 70)))
        master[30:34] = (40, 40, 40)  # an ink joint
        variant = np.asarray(guides.recolor(Image.fromarray(master), oak, teal)).astype(int)
        body = variant[:28].reshape(-1, 3).mean(axis=0)
        self.assertGreater(body[1], body[0] + 40)   # teal: green and blue well above red
        self.assertGreater(body[2], body[0] + 40)
        joint = variant[31, 10]
        self.assertLess(max(joint) - min(joint), 25)  # the ink stays close to grey

    def test_checks_report_black_where_the_game_draws_and_leftover_magenta(self):
        source = Image.new("RGBA", (16, 16), (150, 110, 70, 255))
        source.paste((0, 0, 0, 0), (0, 12, 16, 16))       # transparent strip, never counted
        master = Image.new("RGBA", (64, 64), (140, 100, 60, 255))
        master.paste((5, 5, 5, 255), (0, 0, 64, 12))       # a quarter of the drawn area came out black
        master.paste((250, 0, 250, 255), (0, 40, 8, 48))   # some guide magenta
        master.paste((0, 0, 0, 255), (0, 48, 64, 64))      # black where the game draws nothing
        found = guides.checks(master, source)
        self.assertAlmostEqual(found["dark_intrusion"], 12 / 48, places=3)
        self.assertAlmostEqual(found["magenta"], 64 / (64 * 48), places=3)

    def test_regions_come_from_the_models_element_uvs(self):
        root = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, root)
        assets = root / "res"
        textures = assets / "assets/t/textures/block"
        models = assets / "assets/t/models/block"
        textures.mkdir(parents=True)
        models.mkdir(parents=True)
        Image.new("RGBA", (32, 32), (120, 80, 40, 255)).save(textures / "cog.png")
        bar = {"texture": "#cog", "uv": [7, 6, 16, 7.5]}
        model = {"textures": {"cog": "t:block/cog"}, "elements": [
            {"name": "Hub", "faces": {"up": {"texture": "#cog", "uv": [0, 0, 4, 4]}, "down": {"texture": "#cog", "uv": [0, 0, 4, 4]}}},
            {"name": "Gear", "faces": {"up": bar, "north": {"texture": "#cog"}}},
            {"name": "Gear2", "faces": {"down": dict(bar, uv=[7, 6, 16, 7])}}]}  # a pixel apart: merged
        (models / "cog.json").write_text(json.dumps(model), encoding="utf-8")
        sources = copper_canvas.Sources(client_jar=root / "none.jar", mod_cache=root / "none", coppermine=assets)
        self.assertEqual(sources.regions("t:block/cog"), [((0, 0, 8, 8), "Hub up, down"), ((14, 12, 32, 15), "Gear up, down")])
        legend = guides.region_legend(sources.image("t:block/cog"), [r for r, _ in sources.regions("t:block/cog")])
        self.assertEqual(legend.size, (1024, 1024))
        self.assertEqual(legend.getpixel((900, 900)), guides.MAGENTA)

        # Verify what the builder actually attaches, not just the standalone legend.
        entry = dict(target="t:block/cog", kind="guided", brief="Timber", reference=False)
        words = copper_canvas.style()
        plain, _, _ = copper_canvas.build(entry, None, sources, words)
        guided, _, _ = copper_canvas.build(dict(entry, regions=True), None, sources, words)
        self.assertEqual(guided.images, plain.images + [("region legend of t:block/cog", canvas.png(legend))])
        self.assertIn("2 = Gear up, down (pixels 14,12 to 32,15)", guided.prompt)
        self.assertNotEqual(guided.name(), plain.name())

    def test_box_legend_follows_layout_before_style_reference(self):
        target, source = "t:entity/test", texture(size=32)
        sources = FakeSources({target: source})
        boxes = [("head", 0, 0, 4, 4, 4)]
        entry = dict(target=target, kind="guided", brief="Paint the head", boxes=boxes)
        words = copper_canvas.style()
        with mock.patch.object(copper_canvas, "reference_image", return_value=b"style"):
            job, _, _ = copper_canvas.build(entry, None, sources, words)
        self.assertEqual(job.images[0][0], "layout of " + target)
        self.assertEqual(job.images[1], ("face legend of " + target, canvas.png(guides.uv_legend(source, boxes))))
        self.assertEqual(job.images[2][1], b"style")
        self.assertIn(words["legend"], job.prompt)
        self.assertIn(words["reference"].format(n=3), job.prompt)

    def test_screen_uses_layout_without_slots(self):
        target, source = "t:gui/screen", texture(size=64)
        entry = dict(target=target, kind="screen", brief="Frame", reference=False)
        words = copper_canvas.style()
        job, _, _ = copper_canvas.build(entry, None, FakeSources({target: source}), words)
        self.assertEqual(job.images, [("layout of " + target, canvas.png(guides.enlarged(guides.without_slots(source))))])
        self.assertIn(words["kinds"]["screen"], job.prompt)

    def test_rejected_plan_entries_are_never_painted(self):
        plan = {"jobs": [{"target": "create:block/cogwheel", "kind": "guided", "brief": "x", "rejected": "cog icons"},
                         {"target": "minecraft:block/stone", "kind": "tile", "brief": "y"}]}
        with contextlib.redirect_stdout(io.StringIO()) as out:
            chosen = copper_canvas.selected(plan, None)
        self.assertEqual([e["target"] for e in chosen], ["minecraft:block/stone"])
        self.assertIn("rejected create:block/cogwheel: cog icons", out.getvalue())

    def test_door_halves_split_back_where_they_were_drawn(self):
        top, bottom = Image.new("RGBA", (16, 16), (200, 0, 0, 255)), Image.new("RGBA", (16, 16), (0, 0, 200, 255))
        layout = guides.door(top, bottom, "guided")
        self.assertEqual(layout.size, guides.DOOR)
        upper, lower = guides.split_door(layout)
        self.assertEqual(upper.size, (guides.SIZE, guides.SIZE))
        self.assertEqual(upper.getpixel((512, 512)), (200, 0, 0))
        self.assertEqual(lower.getpixel((512, 512)), (0, 0, 200))


class FrameSources(FakeSources):
    """A fake strip: COUNT square frames of one 16-pixel texture whose bright band moves down a texel a frame."""

    def __init__(self, texture, count, alpha=False):
        frames = []
        for n in range(count):
            frame = Image.new("RGBA", (16, 16), (60, 90, 140, 255))
            ImageDraw.Draw(frame).rectangle((0, n % 16, 15, n % 16), fill=(220, 230, 250, 255))
            if alpha:
                ImageDraw.Draw(frame).rectangle((0, 0, 3, 15), fill=(0, 0, 0, 0))
            frames.append(frame)
        super().__init__({texture: frames[0]})
        self.texture, self.strip = texture, frames

    def has(self, resource):
        texture, index = copper_canvas.Sources.frame_of(resource)
        return texture == self.texture and (index is None or index < len(self.strip))

    def image(self, resource):
        texture, index = copper_canvas.Sources.frame_of(resource)
        return self.strip[index or 0].copy()

    def animation(self, resource):
        return {"frametime": 2}

    def frames(self, resource):
        return list(self.strip), {"frametime": 2}

    def read(self, resource, suffix=""):
        return json.dumps({"animation": {"frametime": 2}}).encode("utf-8")


class OnModelTest(unittest.TestCase):
    """#504: the parrots' skins are opaque white off the model; their blue came back lavender because calibration
    pulled it toward that white."""

    def test_an_entity_skin_is_measured_on_its_model_not_on_the_opaque_white_around_it(self):
        source = Image.new("RGBA", (32, 32), (255, 255, 255, 255))
        boxes = [("head", 0, 0, 8, 8, 4)]  # a quarter of the sheet, as the parrot's model covers about 30%
        for _, x0, y0, x1, y1 in guides.box_faces(0, 0, 8, 8, 4):
            source.paste((30, 60, 200, 255), (x0, y0, x1, y1))
        seen = guides.on_model(source, boxes)
        self.assertEqual(seen.getpixel((6, 6))[3], 255)    # the head's front is shown
        self.assertEqual(seen.getpixel((20, 20))[3], 0)    # the white beside the model is not
        self.assertEqual(seen.getpixel((0, 0))[3], 0)      # nor the corner a box's unfold leaves empty
        painting = Image.new("RGB", (256, 256), (40, 70, 210))
        whole = np.asarray(guides.calibrate(painting, source)).reshape(-1, 3).mean(axis=0)
        model = np.asarray(guides.calibrate(painting, seen)).reshape(-1, 3).mean(axis=0)
        self.assertGreater(whole[0], 120)                  # pulled toward the white: lavender
        self.assertLess(model[0], 70)                      # kept blue
        self.assertGreater(model[2] - model[0], 120)

    def test_a_skin_the_boxes_barely_cover_or_cover_whole_is_measured_as_it_is(self):
        source = Image.new("RGBA", (64, 64), (200, 100, 50, 255))
        self.assertIs(guides.on_model(source, [("nub", 0, 0, 1, 1, 1)]), source)
        clear = Image.new("RGBA", (16, 16), (0, 0, 0, 0))  # a skin already clear off its model
        for _, x0, y0, x1, y1 in guides.box_faces(0, 0, 2, 4, 2):
            clear.paste((200, 100, 50, 255), (x0, y0, x1, y1))
        self.assertIs(guides.on_model(clear, [("head", 0, 0, 2, 4, 2)]), clear)


class RepairCommandTest(unittest.TestCase):
    def setUp(self):
        self.root = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.root)
        self.library = canvas.Library(self.root)
        pieces = [{"target": f"t:block/{name}", "texels": [[0, 0]]} for name in ("one", "two")]
        self.spec = self.root / "patch.json"
        self.spec.write_text(json.dumps({"words": "blue", "pieces": pieces}))
        self.sources = FakeSources({p["target"]: texture(16) for p in pieces})
        self.paths = [self.library.save_master(p["target"], texture(64), {"job": "first"}) for p in pieces]
        self.data = canvas.png(Image.new("RGB", (1024, 1024), "blue"))
        self.send = mock.Mock(return_value=(self.data, True))

    def repair(self, *flags, cached=False):
        with mock.patch.object(canvas, "Library", return_value=self.library), \
                mock.patch.object(copper_canvas, "Sources", return_value=self.sources), \
                mock.patch.object(copper_canvas, "plan_boxes", return_value=None), \
                mock.patch.object(self.library, "raw", return_value=self.data if cached else None), \
                mock.patch.object(self.library, "paint", self.send), contextlib.redirect_stdout(io.StringIO()):
            return copper_canvas.main(["repair", str(self.spec), *flags])

    def test_preview_never_applies_a_cached_result_and_zero_only_writes_review_sheets(self):
        before = {p: p.read_bytes() for p in (self.root / "masters").rglob("*") if p.is_file()}
        self.assertEqual(self.repair("--dry-run", "--max-requests", "1", cached=True), 0)
        self.assertFalse((self.root / "review").exists())
        for flags in ([], ["--max-requests", "0"], ["--max-requests", "-1"]):
            self.assertEqual(self.repair(*flags, cached=True), 0)
            self.assertEqual({p: p.read_bytes() for p in before}, before)
        self.assertEqual({p.name for p in (self.root / "review").rglob("*.png")}, {"guide.png", "work.png"})
        self.assertEqual(self.repair("--max-requests", "1", cached=True), 0)
        self.send.assert_not_called()
        self.assertNotEqual(self.paths[0].read_bytes(), before[self.paths[0]])

    def test_all_records_checked_before_spending_or_writing_the_first_master(self):
        record = self.paths[1].with_suffix(".json")
        before = self.paths[0].read_bytes()
        valid = json.loads(record.read_text())
        record.unlink()
        for bad in (None, "{", "[]", json.dumps(dict(valid, sha256="stale")), json.dumps(dict(valid, repairs=[{}]))):
            if bad is not None:
                record.write_text(bad)
            with self.assertRaisesRegex(SystemExit, "record"):
                self.repair("--max-requests", "1")
            self.send.assert_not_called()
            self.assertEqual(self.paths[0].read_bytes(), before)

    def test_one_request_for_all_masters_and_no_writes_if_a_record_changes_during_it(self):
        before = self.paths[0].read_bytes()

        def interrupt(job):
            self.paths[1].with_suffix(".json").unlink()
            return self.data, True

        self.send.side_effect = interrupt
        with self.assertRaisesRegex(SystemExit, "record"):
            self.repair("--max-requests", "1")
        self.send.assert_called_once()
        self.assertEqual(self.paths[0].read_bytes(), before)

    def test_repair_respects_remaining_estimated_budget(self):
        for budget in ("nan", "0.01"):
            with self.assertRaisesRegex(SystemExit, "budget"):
                self.repair("--max-requests", "1", "--budget", budget)
            self.send.assert_not_called()

    def test_repeated_target_cannot_overwrite_its_earlier_piece(self):
        spec = json.loads(self.spec.read_text())
        spec["pieces"][1]["target"] = spec["pieces"][0]["target"]
        self.spec.write_text(json.dumps(spec))
        with self.assertRaisesRegex(SystemExit, "combine"):
            self.repair("--max-requests", "1")
        self.send.assert_not_called()


class RepairTest(unittest.TestCase):
    """Masked repair (art/repair.py): only the selected texels change, whatever the model returns."""

    def setUp(self):
        from art import repair
        self.repair = repair

    def painted_everywhere(self, colour=(250, 10, 10)):
        """A response that repainted the whole sheet, the gutters included: the worst a model can do."""
        return Image.new("RGB", (1024, 1024), colour)

    def test_repair_coordinates_never_wrap_clip_or_select_backwards(self):
        source = texture(16)
        for selection in ({"texels": [[-1, -1]]}, {"texels": [[16, 2]]}, {"texels": [[False, 0]]},
                          {"rects": [[0, 0, 17, 1]]}, {"rects": [[3, 4, 2, 8]]}, {"rects": [[0, 1, 2, 1]]}):
            with self.subTest(selection=selection), self.assertRaisesRegex(ValueError, "Invalid"):
                self.repair.selection(selection, source)
        self.assertTrue(self.repair.selection({"rects": [[0, 0, 16, 16]]}, source).all())

    def test_only_selected_texels_change_and_alpha_is_kept(self):
        source = texture(16, alpha=True)                 # the top four rows are clear in the game
        master = texture(64, seed=9)
        master.putalpha(source.getchannel("A").resize((64, 64), Image.NEAREST))
        piece = {"target": "minecraft:block/fire_0@16", "texels": [[3, 0], [5, 6]], "rects": [[8, 8, 10, 10]]}
        mask = self.repair.selection(piece, source)
        self.assertEqual(int(mask.sum()), 5)            # (3, 0) is clear in the game, so it is never selected
        cells = self.repair.cells(piece, source, mask)
        self.assertEqual(cells[0][1], (0, 0, 16, 16))
        slots = facesheet_slots(cells)
        out = self.repair.apply(master, self.painted_everywhere(), source, mask, cells, slots)
        before, after = np.asarray(master), np.asarray(out)
        changed = (before != after).any(axis=-1)
        expected = np.asarray(Image.fromarray(mask.astype(np.uint8) * 255).resize((64, 64), Image.NEAREST)) > 0
        self.assertTrue((changed == expected).all())
        self.assertTrue((after[..., 3] == before[..., 3]).all())
        self.assertEqual(after[20, 20].tolist(), before[20, 20].tolist())   # texel (5, 5): not selected
        self.assertEqual(after[26, 22, :3].tolist(), [250, 10, 10])         # texel (5, 6): selected

    def test_an_entity_piece_shows_the_whole_part_it_touches_and_maps_an_oblong_skin(self):
        source = Image.new("RGBA", (64, 32), (90, 90, 90, 255))
        master = Image.new("RGBA", (256, 256), (90, 90, 90, 255))   # masters may be square for a 64 x 32 skin
        boxes = [("head", 0, 0, 8, 8, 8), ("body", 16, 16, 8, 12, 4)]
        piece = {"target": "minecraft:entity/skeleton/skeleton", "faces": ["head bottom"]}
        mask = self.repair.selection(piece, source, boxes)
        self.assertEqual(int(mask.sum()), 64)
        cells = self.repair.cells(piece, source, mask, boxes)
        self.assertEqual(len(cells), 6)
        self.assertTrue(all(" head " in label for label, _ in cells))
        work, guide = self.repair.sheets([(piece, master, source, mask, cells)])
        self.assertEqual(work.size, (1024, 1024))
        self.assertEqual(np.asarray(guide.convert("L")).max(), 255)
        out = np.asarray(self.repair.apply(master, self.painted_everywhere(), source, mask, cells,
                                           facesheet_slots(cells)))
        changed = (out != np.asarray(master)).any(axis=-1)
        ys, xs = np.nonzero(changed)
        # head bottom is texels x 16..24, y 0..8: 4 master pixels a texel across, 8 down
        self.assertEqual((xs.min(), xs.max() + 1, ys.min(), ys.max() + 1), (64, 96, 0, 64))
        shown = self.repair.cells(dict(piece, show=["head front"]), source, mask, boxes)
        self.assertEqual([label.split(" ", 1)[1] for label, _ in shown], ["head bottom", "head front"])

    def test_a_refinish_from_the_same_painting_applies_recorded_repairs_again(self):
        with tempfile.TemporaryDirectory() as folder:
            library = canvas.Library(folder)
            source = texture(16)
            master = texture(64, seed=2)
            piece = {"target": "minecraft:block/stone", "rects": [[0, 0, 4, 4]]}
            mask = self.repair.selection(piece, source)
            cells = self.repair.cells(piece, source, mask)
            slots = facesheet_slots(cells)
            job = "a" * 64
            (Path(folder) / "jobs" / job).mkdir(parents=True)
            self.painted_everywhere((0, 200, 0)).save(Path(folder) / "jobs" / job / "raw.png")
            made = self.repair.entry(job, "test", "green", mask, cells, slots, library)
            repaired = self.repair.apply(master, self.painted_everywhere((0, 200, 0)), source, mask, cells, slots)
            library.save_master(piece["target"], repaired, {"job": "painting-1", "repairs": [made]})
            sources = mock.Mock()
            sources.image.return_value = source
            record = {"job": "painting-1"}
            again = copper_canvas.keep_repairs(master, record, piece["target"], library, sources)
            self.assertTrue((np.asarray(again) == np.asarray(repaired)).all())
            self.assertEqual(record["repairs"], [made])
            record = {"job": "painting-2"}
            with contextlib.redirect_stdout(io.StringIO()):
                fresh = copper_canvas.keep_repairs(master, record, piece["target"], library, sources)
            self.assertIs(fresh, master)
            self.assertNotIn("repairs", record)

    def test_a_missing_or_damaged_repair_keeps_the_approved_master_and_record(self):
        target, source = "t:block/stone", texture(16)
        sources = FakeSources({target: source})
        job = canvas.Job(prompt="base")
        for fault in ("response", "mask", "damaged", "changed", "pending", "cells", "dimensions", "corrupt"):
            with self.subTest(fault=fault), tempfile.TemporaryDirectory() as folder:
                library = canvas.Library(folder)
                original = approved = texture(64, seed=2)
                repairs = []
                for i in range(2):  # the second input goes bad after the first was successfully reapplied
                    name = "ab"[i] * 64
                    piece = {"target": target, "texels": [[i, i]]}
                    mask = self.repair.selection(piece, source)
                    cells = self.repair.cells(piece, source, mask)
                    slots = facesheet_slots(cells)
                    raw = self.painted_everywhere((0, 128 + i, 0))
                    path = library.root / "jobs" / name / "raw.png"
                    path.parent.mkdir(parents=True)
                    raw.save(path)
                    repairs.append(self.repair.entry(name, "test", "green", mask, cells, slots, library))
                    approved = self.repair.apply(approved, raw, source, mask, cells, slots)
                blob = library.root / "blobs" / f"{repairs[-1]['mask']}.png"
                if fault == "response":
                    path.unlink()
                elif fault == "mask":
                    blob.unlink()
                elif fault == "damaged":
                    blob.write_bytes(b"bad")
                elif fault == "changed":
                    (path.parent / "receipt.json").write_text('{"sha256":"different"}')
                elif fault == "pending":
                    (path.parent / "pending").touch()
                elif fault == "cells":
                    repairs[-1]["cells"] = []
                elif fault == "dimensions":
                    data = canvas.png(Image.new("L", (8, 8), 255))
                    repairs[-1]["mask"] = canvas.digest(data)
                    (blob.parent / (canvas.digest(data) + ".png")).write_bytes(data)
                else:
                    path.write_bytes(b"bad")
                png = library.save_master(target, approved, {"job": job.name(), "repairs": repairs})
                record = png.with_suffix(".json")
                before = png.read_bytes(), record.read_bytes()
                entry = {"kind": "guided", "target": target}
                with mock.patch.object(copper_canvas, "recorded_rules", return_value=[]), \
                        self.assertRaises((ValueError, RuntimeError, OSError)):
                    copper_canvas.keep([(original, {"wrap": False}, target, entry)], job, "test", library, sources,
                                       {"style_id": "test"}, None, "finished")
                self.assertEqual((png.read_bytes(), record.read_bytes()), before)
                self.assertFalse((library.root / "history").exists())

    def test_a_spec_must_select_something(self):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "empty.json"
            path.write_text(json.dumps({"words": "x", "pieces": [{"target": "minecraft:block/stone"}]}))
            with self.assertRaises(ValueError):
                self.repair.load(path)


def facesheet_slots(cells):
    from art import facesheet
    return facesheet.layout(cells)[3]


class BlackenClearTest(unittest.TestCase):
    """#504 Test 6: the dragon's eyes layer kept the guide's magenta under its clear texels, and the game draws eyes
    additively without alpha, so the whole Ender Dragon glowed magenta."""

    def test_clear_texels_carry_black_and_everything_else_is_untouched(self):
        with tempfile.TemporaryDirectory() as folder:
            eyes = np.zeros((8, 8, 4), np.uint8)
            eyes[...] = (250, 0, 250, 0)          # clear, with magenta left under it
            eyes[3, 3] = (200, 40, 220, 255)      # the eye itself
            eyes[4, 4] = (90, 30, 120, 100)       # a half-clear texel keeps its colour
            path = Path(folder) / "assets/minecraft/textures/entity/enderdragon/dragon_eyes.png"
            path.parent.mkdir(parents=True)
            Image.fromarray(eyes, "RGBA").save(path)
            solid = Path(folder) / "assets/minecraft/textures/block/stone.png"
            solid.parent.mkdir(parents=True)
            Image.new("RGB", (4, 4), (120, 120, 120)).save(solid)
            self.assertEqual(copper_canvas.blacken_clear(folder), 1)
            out = np.asarray(Image.open(path).convert("RGBA"))
            self.assertEqual(out[0, 0].tolist(), [0, 0, 0, 0])
            self.assertEqual(out[3, 3].tolist(), [200, 40, 220, 255])
            self.assertEqual(out[4, 4].tolist(), [90, 30, 120, 100])
            self.assertEqual(copper_canvas.blacken_clear(folder), 0)   # a second pass changes nothing


class FrameSheetTest(unittest.TestCase):
    """#504, animation method 2: frames painted together on 4 x 3 sheets, each frame its own master."""
    water = "minecraft:block/water_still"

    def setUp(self):
        self.root = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.root)
        self.library = canvas.Library(self.root)
        (self.root / "references").mkdir()
        Image.new("RGB", (60, 40), (200, 150, 90)).save(self.root / "references/clockwork-caretaker.png")
        self.words = copper_canvas.style()

    def test_a_long_loop_is_split_into_overlapping_sheets_that_close_the_loop(self):
        sources = FrameSources(self.water, 32)
        found = copper_canvas.frame_batches([{"target": self.water, "kind": "tile", "brief": "water"},
                                             {"target": "minecraft:block/stone", "kind": "tile"}], sources)
        sheets = [e for e in found if e["kind"] == "frames"]
        self.assertEqual([(e["keep"], e["frames"][0], e["frames"][-1]) for e in sheets],
                         [([], 0, 11), ([10, 11], 12, 21), ([20, 21], 22, 31)])
        self.assertEqual([e["target"] for e in sheets], [self.water + "@00", self.water + "@12", self.water + "@22"])
        self.assertEqual(sheets[1]["anchors"], [self.water + "@00"])
        self.assertEqual(sheets[2]["anchors"], [self.water + "@00", self.water + "@12"])
        self.assertEqual([e["loop"] for e in sheets], [[], [], [0, 1]])
        self.assertEqual(found[-1]["target"], "minecraft:block/stone")  # anything else passes through

    def test_a_texture_planned_on_a_shared_sheet_still_gets_every_frame_sheet(self):
        sources = FrameSources(self.water, 32)
        entry = {"target": self.water, "kind": "guided", "brief": "water", "sheet": "effects.overlay-guided-002",
                 "grid": "3x3", "canvas": "2048x2048"}
        found = copper_canvas.frame_batches([entry], sources)
        self.assertTrue(all("sheet" not in e and "grid" not in e and "canvas" not in e for e in found))
        units = copper_canvas.units(found)
        self.assertEqual([[e["target"] for e in group] for _, group in units],
                         [[self.water + "@00"], [self.water + "@12"], [self.water + "@22"]])

    def paint_sheet(self, entry, sources, colour):
        job, finisher = copper_canvas.build_frames(entry, self.library, sources, self.words)
        sheet = Image.new("RGB", (1536, 1024), colour)
        done = finisher(canvas.png(sheet))
        for frame_master, record, resource, _ in done:
            self.library.save_master(resource, frame_master, dict(record, resource=resource))
        return job, done

    def test_sheets_paint_their_new_frames_and_later_sheets_build_on_the_first(self):
        sources = FrameSources(self.water, 14)
        first, second = copper_canvas.frame_batches([{"target": self.water, "kind": "tile", "brief": "water"}], sources)
        job, done = self.paint_sheet(first, sources, (40, 90, 160))
        self.assertEqual(job.size, "1536x1024")
        self.assertIn("Cell 12 (row 3, column 4): frame 12 of 14", job.prompt)
        self.assertIn("carries on past the last cell", job.prompt)
        self.assertEqual([r for _, _, r, _ in done], [f"{self.water}@{n:02d}" for n in range(12)])
        job, done = self.paint_sheet(second, sources, (40, 90, 160))
        self.assertEqual([label.split(" ")[0] for label, _ in job.images], ["frame", "motion", "permanent", "loop", "loop"])
        self.assertIn("Cell 1 (row 1, column 1): frame 11 of 14; retained", job.prompt)
        self.assertEqual([r for _, _, r, _ in done], [f"{self.water}@12", f"{self.water}@13"])

    def test_a_moving_silhouettes_later_sheets_ask_for_the_whole_shape_and_a_still_ones_do_not(self):
        still = FrameSources(self.water, 14)
        moving = FrameSources(self.water, 14)
        for n, frame in enumerate(moving.strip):  # the cut-out edge moves, as fire's flames do
            ImageDraw.Draw(frame).rectangle((0, 0, n % 4, 15), fill=(0, 0, 0, 0))
        shape = self.words["frames"]["shape"]
        for sources, asked in ((still, False), (moving, True)):
            first, second = copper_canvas.frame_batches([{"target": self.water, "kind": "tile", "brief": "w"}], sources)
            job, _ = self.paint_sheet(first, sources, (40, 90, 160))
            self.assertNotIn(shape, job.prompt)                  # the appearance pass sets the painting
            job, _ = copper_canvas.build_frames(second, self.library, sources, self.words)
            self.assertEqual(shape in job.prompt, asked)

    def test_pack_stacks_every_frame_with_the_games_timing(self):
        sources = FrameSources(self.water, 3, alpha=True)
        (entry,) = copper_canvas.frame_batches([{"target": self.water, "kind": "silhouette", "brief": "w"}], sources)
        job, _ = self.paint_sheet(entry, sources, (200, 60, 60))
        self.assertIn("holds the whole loop", job.prompt)
        frames = []
        for n in range(3):
            path = self.library.master_path(f"{self.water}@{n:02d}")
            record = json.loads(path.with_suffix(".json").read_text(encoding="utf-8"))
            frames.append(copper_canvas.edition(Image.open(path), record, 64, sources.strip[n]).convert("RGBA"))
        with tempfile.TemporaryDirectory() as folder:
            strip = copper_canvas.write_strip(self.water, frames, sources, Path(folder), 4)
            meta = json.loads((Path(folder) / "assets/minecraft/textures/block/water_still.png.mcmeta").read_text())
        self.assertEqual(strip.size, (64, 192))
        self.assertEqual(meta, {"animation": {"frametime": 2}})
        self.assertEqual(strip.getpixel((2, 70))[3], 0)  # the game's cut-away stays clear in every frame


class RefinishTest(unittest.TestCase):
    """Offline replay of a private job library. Every response here is a synthetic fixture."""

    def setUp(self):
        root = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, root)
        self.library = canvas.Library(root)
        self.art = copper_canvas.Art(root / "art")
        self.plan = root / "reordered.json"
        for part in ("styles", "families", "materials"):
            (self.art.root / part).mkdir(parents=True)
        shutil.copy(copper_canvas.ART / "profiles.json", self.art.root)
        self.style = self.art.layer_path("styles", copper_canvas.DEFAULT_STYLE)
        self.style.write_text('{"text":"original"}')
        self.words = copper_canvas.style(art=self.art)

    def store(self, job, finish, sources, seed):
        folder = self.library.folder(job)
        folder.mkdir(parents=True)
        (folder / "request.json").write_bytes(canvas.encode(job.record()))
        data = canvas.png(texture(64, seed=seed))
        (folder / "raw.png").write_bytes(data)
        with contextlib.redirect_stdout(io.StringIO()):
            copper_canvas.keep(finish(data), job, "original.json", self.library, sources, self.words, self.art, "fixture")

    def replay(self, jobs, sources, expected=0):
        self.plan.write_text(json.dumps({"jobs": jobs}))
        with mock.patch.object(canvas, "Library", return_value=self.library), \
                mock.patch.object(copper_canvas, "Art", return_value=self.art), \
                mock.patch.object(copper_canvas, "Sources", wraps=copper_canvas.Sources, return_value=sources), \
                mock.patch.object(self.library, "paint") as paint, contextlib.redirect_stdout(io.StringIO()) as out:
            result = copper_canvas.main(["finish", str(self.plan)])
        paint.assert_not_called()
        self.assertEqual(result, expected, out.getvalue())
        return out.getvalue()

    def record(self, target):
        return json.loads(self.library.master_path(target).with_suffix(".json").read_text())

    def test_frame_replay_rebuilds_from_requests_then_uses_recorded_frames_after_anchor_changes(self):
        texture_id = "minecraft:block/nether_portal"
        sources = FrameSources(texture_id, 6)
        plan = [{"target": texture_id, "kind": "guided", "brief": "pilot", "calibrate": 0}]
        targets = [f"{texture_id}@{n:02d}" for n in range(6)]
        with mock.patch.dict(copper_canvas.FRAME_SHEET, grid="2x2", canvas="128x128", overlap=2):
            for i, batch in enumerate(copper_canvas.frame_batches(plan, sources)):
                job, finish = copper_canvas.prepare(None, [batch], self.library, sources, self.words, self.art)
                self.store(job, finish, sources, 10 + i)
            original = {t: self.record(t) for t in targets}
            self.assertEqual(original[targets[4]]["cell"], 3)  # two retained cells on the second sheet
            (self.library.root / "masters").rename(self.library.root / "original")
            self.assertEqual(self.replay(plan, sources).count("finished "), 6)
            for target in targets:
                self.assertEqual(self.record(target)["sha256"], original[target]["sha256"])
            # A new finish changes every anchor. Recomputing the second request from it would miss the old cache.
            plan[0].update(calibrate=0.85, sheet="now-shared", brief="different words")
            self.style.write_text('{"text":"edited"}')
            self.library.master_path(targets[-1]).unlink()
            self.assertEqual(self.replay(plan, sources).count("finished "), 6)
            self.assertFalse(self.library.master_path(texture_id).exists())
            for target in targets:
                record = self.record(target)
                self.assertNotEqual(record["sha256"], original[target]["sha256"])
                for field in ("texture", "frame", "cell", "crop", "layout", "anchors", "target", "sheet",
                              "job", "prompt_sha256", "rules"):
                    self.assertEqual(record[field], original[target][field])
            (self.library.folder(job) / "raw.png").unlink()
            self.assertIn("missing saved response", self.replay(plan, sources, expected=1))
            self.assertEqual(self.record(targets[-1]), record)

    def test_changed_rules_stay_stale_on_reordered_and_individually_repainted_cells(self):
        targets = ["t:item/" + name for name in ("a", "b", "c", "removed")]
        sources = FakeSources({t: texture() for t in targets})
        material = self.art.layer_path("materials", "brass")
        material.write_text('{"text":"old brass"}')
        self.art.layer_path("families", "tools").write_text('{"text":"tools"}')
        entries = []
        for t in targets:
            path = self.art.record_path(t)
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(json.dumps({"identity": "tool", "art_direction": {}, "materials": ["brass"],
                                        "family": "tools", "faces": {t: {"direction": "old face"}}}))
            entries.append({"kind": "guided", "target": t, "object": t, "sheet": "one", "grid": "2x2",
                            "canvas": "128x128"})
        job, info = copper_canvas.build_sheet("one", entries, self.library, sources, self.words, self.art)
        self.store(job, lambda raw: copper_canvas.finish_sheet("one", entries, raw, info, self.library, sources),
                   sources, 8)
        single, finish = copper_canvas.alone("one", entries[1], info[1][2], info[1][3], self.library, sources,
                                             self.words, self.art)
        self.store(single, finish, sources, 9)
        legacy = self.record(targets[2])
        for field in ("rules", "style", "object", "prompt_sha256", "origin", "target", "plan", "layout", "anchors"):
            legacy.pop(field)
        self.library.master_path(targets[2]).with_suffix(".json").write_text(json.dumps(legacy))
        saved = [self.record(t) for t in targets]
        self.assertEqual([self.art.stale(r) for r in saved], [[]] * 4)
        material.write_text('{"text":"new brass"}')
        self.style.write_text('{"text":"edited"}')
        profiles = self.art.root / "profiles.json"
        words = json.loads(profiles.read_text())
        words["kinds"]["guided"] += " New guide."
        words["sheet"]["text"] += " New sheet."
        profiles.write_text(json.dumps(words))
        desc = self.art.record_path(targets[0])
        desc.write_text(desc.read_text().replace("old face", "new face"))
        stale = [self.art.stale(r) for r in saved]
        self.assertIn("profiles.json#sheet", stale[0])
        self.assertIn("profiles.json#guided", stale[1])
        log = self.replay([dict(e, sheet="two") for e in reversed(entries[:3])], sources)
        self.assertEqual(log.count("finished "), 3)
        entries[1].pop("sheet")  # an individually repainted cell moved off the shared sheet
        self.assertEqual(self.replay(entries[1:2], sources).count("finished "), 1)
        for t, old, warnings in zip(targets, saved, stale):
            current = self.record(t)
            self.assertEqual(self.art.stale(current), warnings)
            self.assertEqual(dict(current, saved=old["saved"]), old)

    def test_mismatched_request_or_replaced_master_record_cannot_be_relabelled(self):
        target = "t:item/cog"
        entry = {"kind": "guided", "target": target, "brief": "cog", "sheet": "one", "canvas": "192x128"}
        sources = FakeSources({target: texture()})
        job, finish = copper_canvas.prepare("one", [entry], self.library, sources, self.words, self.art)
        self.store(job, finish, sources, 10)
        path = self.library.master_path(target)
        original = path.read_bytes()
        request = self.library.folder(job) / "request.json"
        inputs = request.read_bytes()
        changed = json.loads(inputs)
        changed["params"]["prompt"] += " wrong job"
        request.write_text(json.dumps(changed))
        with self.assertRaisesRegex(ValueError, "does not match job"):
            self.replay([entry], sources)
        request.write_bytes(inputs)
        found, _ = copper_canvas.painted_units("one", [entry], self.library, sources, self.words, self.art)
        saved, replay = found[0]
        path.with_suffix(".json").write_text(json.dumps(dict(self.record(target), job="a" * 64)))
        with self.assertRaisesRegex(ValueError, "record changed"):
            copper_canvas.keep(replay(self.library.raw(saved)), saved, "one", self.library, sources, self.words,
                               self.art, "finished")
        self.assertEqual(path.read_bytes(), original)
        self.assertEqual(self.record(target)["job"], "a" * 64)


class PlanTest(unittest.TestCase):
    def setUp(self):
        self.root = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.root)
        self.library = canvas.Library(self.root)
        (self.root / "references").mkdir()
        Image.new("RGB", (60, 40), (200, 150, 90)).save(self.root / "references/clockwork-caretaker.png")
        self.words = copper_canvas.style()
        self.library.save_master("minecraft:block/stone", Image.new("RGB", (64, 64), "grey"), {"kind": "tile"})
        grey = Image.fromarray(np.dstack([np.tile(np.arange(16, dtype=np.uint8) * 8, (16, 1))] * 3 +
                                         [np.full((16, 16), 255, np.uint8)]), "RGBA")
        self.sources = FakeSources({"minecraft:block/grass_block_top": grey, "create:block/gearbox": texture(),
                                    "minecraft:block/stone": texture()})

    def test_review_uses_paint_outputs_and_never_expands_an_empty_plan_to_all_masters(self):
        plan = self.root / "plan.json"
        args = argparse.Namespace(plan=plan, only=None, out=self.root / "review.png", per_page=0)
        face = "minecraft:block/dirt"
        door = ["test:block/top", "test:block/bottom"]
        for name in [face, *door, "minecraft:block/stone"]:
            self.library.save_master(name, texture(), dict(kind="guided", wrap=False, style="study"))
        art = mock.Mock()
        art.entries.return_value = [dict(target=door[0], kind="door", bottom=door[1])]
        with mock.patch.object(canvas, "Library", return_value=self.library), \
                mock.patch.object(copper_canvas, "Sources", return_value=FakeSources({})), \
                mock.patch.object(copper_canvas, "Art", return_value=art):
            plan.write_text(json.dumps(dict(style="study", jobs=[dict(object="test:block/door")])))
            with contextlib.redirect_stdout(io.StringIO()) as log:
                self.assertEqual(copper_canvas.review(args), 0)
            self.assertIn("2 masters", log.getvalue())
            args.out = self.root / "empty.png"
            plan.write_text(json.dumps(dict(jobs=[dict(kind="derive", target=face)])))
            self.assertEqual(copper_canvas.review(args), 1)
            self.assertFalse(args.out.exists())
            args.only = [face]
            self.assertEqual(copper_canvas.review(args), 0)
            plan.write_text(json.dumps(dict(style="other", jobs=[dict(kind="guided", target=face)])))
            with self.assertRaisesRegex(ValueError, "style"):
                copper_canvas.review(args)

    def test_images_are_labelled_in_prompt_order(self):
        entry = {"target": "create:block/gearbox", "kind": "guided", "brief": "a gearbox",
                 "anchors": ["minecraft:block/stone"]}
        job, source, tint = copper_canvas.build(entry, self.library, self.sources, self.words)
        self.assertEqual([label for label, _ in job.images], ["layout of create:block/gearbox",
                                                              "style reference references/clockwork-caretaker.png",
                                                              "style anchor minecraft:block/stone"])
        self.assertIn("Image 2 is a Copper & Canvas illustration given as a style reference only", job.prompt)
        self.assertIn("Image 3 is an approved stone texture", job.prompt)
        self.assertTrue(job.prompt.endswith("Subject: a gearbox"))
        self.assertFalse(tint)

    def test_grey_source_is_painted_neutral_for_the_biome_tint(self):
        entry = {"target": "minecraft:block/grass_block_top", "kind": "tile", "brief": "grass"}
        job, source, tint = copper_canvas.build(entry, self.library, self.sources, self.words)
        self.assertTrue(tint)
        self.assertIn(self.words["tint"], job.prompt)
        painted = Image.new("RGB", (1024, 1024), (40, 160, 40))
        master, record = copper_canvas.finish_one(dict(entry, kind="face"), painted, source, tint)
        r, g, b = np.asarray(master).reshape(-1, 3).mean(axis=0)
        self.assertLess(max(r, g, b) - min(r, g, b), 2)

    def test_derived_entries_are_registered_not_painted(self):
        plan = {"jobs": [{"target": "a:block/x", "kind": "tile", "brief": "x"},
                         {"target": "a:block/x_connected", "kind": "derive", "from": "a:block/x"}]}
        self.assertEqual([e["target"] for e in copper_canvas.selected(plan, None)], ["a:block/x"])
        self.assertEqual(copper_canvas.register_derived(plan, self.library), {"a:block/x_connected": "a:block/x"})

    def test_a_mob_state_is_registered_not_painted(self):
        plan = {"jobs": [{"target": "a:entity/wolf/wolf", "kind": "guided", "brief": "x"},
                         {"target": "a:entity/wolf/wolf_tame", "kind": "state", "from": "a:entity/wolf/wolf"}]}
        self.assertEqual([e["target"] for e in copper_canvas.selected(plan, None)], ["a:entity/wolf/wolf"])
        copper_canvas.register_derived(plan, self.library)
        states = json.loads((self.library.root / "states.json").read_text(encoding="utf-8"))
        self.assertEqual(states, {"a:entity/wolf/wolf_tame": "a:entity/wolf/wolf"})

    def test_editions_keep_size_alpha_and_repeat(self):
        master = canvas.seamless(Image.effect_noise((1024, 1024), 60).convert("RGB"))
        record = {"kind": "tile", "wrap": True, "alpha": False}
        for size in (16, 64, 512):
            image = copper_canvas.edition(master, record, size, None)
            self.assertEqual(image.size, (size, size))
        cut = texture(alpha=True)
        image = copper_canvas.edition(master, dict(record, alpha=True), 32, cut)
        self.assertEqual(image.getchannel("A").getextrema(), (0, 255))

    def sheet_entries(self):
        self.sources.images.update({"a:item/cog": texture(alpha=True, seed=5), "a:item/gear": texture(alpha=True, seed=6)})
        return [{"target": "a:item/cog", "kind": "silhouette", "brief": "a cog", "sheet": "s1"},
                {"target": "minecraft:block/grass_block_top", "kind": "tile", "brief": "grass", "sheet": "s1"},
                {"target": "a:item/gear", "kind": "silhouette", "brief": "a gear", "sheet": "s1"}]

    def test_entries_naming_a_sheet_paint_together_in_plan_order(self):
        entries = self.sheet_entries()
        found = copper_canvas.units([entries[0], {"target": "a:block/x", "kind": "tile", "brief": "x"}] + entries[1:])
        self.assertEqual([(name, [e["target"] for e in group]) for name, group in found],
                         [("s1", ["a:item/cog", "minecraft:block/grass_block_top", "a:item/gear"]), (None, ["a:block/x"])])

    def test_a_sheet_guides_each_cell_and_says_each_cells_words(self):
        job, info = copper_canvas.build_sheet("s1", self.sheet_entries(), self.library, self.sources, self.words)
        self.assertEqual(job.size, "1536x1024")
        self.assertEqual([label for label, _ in job.images],
                         ["sheet guide s1", "style reference references/clockwork-caretaker.png"])
        self.assertIn("Cell 1 (row 1, column 1): an object painted to fill exactly its grey shape", job.prompt)
        self.assertIn("Cell 3 (row 1, column 3):", job.prompt)
        self.assertIn(self.words["sheet"]["empty"], job.prompt)
        self.assertEqual([tint for _, tint, _, _ in info], [False, True, False])  # the grey grass is painted neutral
        guide = Image.open(io.BytesIO(job.images[0][1])).convert("RGB")
        box = copper_canvas.cell_box(1)
        self.assertEqual(guide.getpixel((box[0] + 5, box[1] + 5)), (160, 160, 160))  # the tile's grey square
        self.assertEqual(guide.getpixel((box[0] - 4, box[1] + 5)), (255, 0, 255))   # the margin between cells
        self.assertEqual(guide.getpixel((1536 - 40, 1024 - 40)), (255, 0, 255))     # unused cell

    def test_a_painted_sheet_is_cut_into_its_cells(self):
        entries = self.sheet_entries()
        job, finisher = copper_canvas.prepare("s1", entries, self.library, self.sources, self.words, None)
        sheet = Image.new("RGB", (1536, 1024), (255, 0, 255))
        for n, colour in enumerate([(200, 60, 40), (90, 160, 70), (40, 70, 200)]):
            sheet.paste(colour, copper_canvas.cell_box(n))
        done = finisher(canvas.png(sheet))
        self.assertEqual([resource for _, _, resource, _ in done], [e["target"] for e in entries])
        cog, record, _, _ = done[0]
        self.assertEqual(cog.size, (480, 480))
        self.assertEqual((record["sheet"], record["cell"]), ("s1", 1))
        self.assertEqual(cog.convert("RGB").getpixel((240, 400)), (200, 60, 40))
        self.assertLess(done[1][0].size[0], 480)  # the tile lost a band to its seam

    def test_sprite_sheets_ask_for_a_transparent_ground_and_keep_their_own_outline(self):
        entries = [dict(e, sprite=True) for e in self.sheet_entries() if e["kind"] == "silhouette"]
        plain, plain_info = copper_canvas.build_sheet("s1", [dict(e, sprite=False) for e in entries], self.library,
                                                      self.sources, self.words)
        job, info = copper_canvas.build_sheet("s1", entries, self.library, self.sources, self.words)
        self.assertEqual(job.params()["background"], "transparent")
        self.assertNotIn("background", plain.params())
        self.assertIn(copper_canvas.SPRITE, job.prompt)
        self.assertNotEqual(info[0][2], plain_info[0][2])  # a sprite cell is a different painting
        _, finisher = copper_canvas.prepare("s1", entries, self.library, self.sources, self.words, None)
        sheet = Image.new("RGBA", (1536, 1024), (0, 0, 0, 0))
        box = copper_canvas.cell_box(0)
        sheet.paste((200, 60, 40, 255), (box[0] + 200, box[1] + 100, box[0] + 260, box[1] + 400))  # a thin stalk
        cog, record, _, _ = finisher(canvas.png(sheet))[0]
        self.assertTrue(record["sprite"])
        alpha = np.asarray(cog.getchannel("A"))
        self.assertEqual(alpha[250, 230], 255)  # the stalk
        self.assertEqual(alpha[250, 100], 0)    # clear ground stays clear, whatever the game's shape covers there
        small = copper_canvas.edition(cog, record, 32, self.sources.image("a:item/cog"))
        self.assertEqual(set(np.unique(np.asarray(small.getchannel("A")))) - {0, 255}, set())

    def test_a_sprite_alone_asks_for_one_subject_on_a_clear_ground(self):
        self.sources.images["a:block/wheat"] = texture(alpha=True, seed=7)
        entry = {"target": "a:block/wheat", "kind": "silhouette", "brief": "wheat", "sprite": True}
        job, _, _ = copper_canvas.build(entry, self.library, self.sources, self.words)
        self.assertEqual(job.params()["background"], "transparent")
        self.assertIn(copper_canvas.SPRITE_ONE, job.prompt)
        plain, _, _ = copper_canvas.build(dict(entry, sprite=False), self.library, self.sources, self.words)
        self.assertNotIn("background", plain.params())
        self.assertNotEqual(job.name(), plain.name())

    def test_sprite_outline_stays_near_the_games_shape(self):
        source = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        source.paste((90, 160, 60, 255), (6, 0, 10, 16))  # a stem down the middle
        painted = Image.new("RGBA", (160, 160), (0, 0, 0, 0))
        painted.paste((80, 150, 50, 255), (60, 0, 100, 160))
        painted.paste((80, 150, 50, 255), (0, 0, 20, 20))  # a stray blot far from the stem
        alpha = np.asarray(guides.sprite_alpha(painted, source).getchannel("A"))
        self.assertEqual(alpha[80, 80], 255)
        self.assertEqual(alpha[10, 10], 0)

    def test_a_sprite_thinner_than_the_games_shape_is_reported(self):
        source = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        source.paste((90, 160, 60, 255), (5, 0, 11, 16))  # a broad stalk, six texels wide
        broad = Image.new("RGBA", (1024, 1024), (0, 0, 0, 0))
        broad.paste((80, 150, 50, 255), (320, 0, 704, 1024))
        thread = Image.new("RGBA", (1024, 1024), (0, 0, 0, 0))
        thread.paste((80, 150, 50, 255), (500, 0, 524, 1024))  # a thread down the stalk's middle
        self.assertGreater(guides.sprite_cover(broad, source), 0.9)
        self.assertLess(guides.sprite_cover(thread, source), copper_canvas.SPRITE_THIN)
        entry = {"target": "a:block/stalk", "kind": "silhouette", "sprite": True}
        out = io.StringIO()
        with contextlib.redirect_stdout(out):
            _, record = copper_canvas.finish_one(entry, thread, source, False)
        self.assertLess(record["checks"]["cover"], copper_canvas.SPRITE_THIN)
        self.assertIn("thinner than the game's", out.getvalue())

    def test_sprite_editions_take_no_colour_from_the_clear_ground(self):
        image = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
        image.paste((240, 220, 120, 255), (96, 0, 160, 256))
        small = np.asarray(guides.sprite_edition(image, 16, sharpen=False))
        solid = small[..., 3] == 255
        drift = np.abs(small[..., :3][solid].astype(int) - [240, 220, 120]).max()
        self.assertLess(drift, 16)  # no dark fringe from the transparent black

    def test_a_recolour_can_vary_another_recolour(self):
        self.sources.images.update({"a:block/andesite_cut": texture(seed=1), "a:block/asurine_cut": texture(seed=1),
                                    "a:block/asurine_cut_more": texture(seed=1)})
        self.library.save_master("a:block/andesite_cut", Image.new("RGB", (64, 64), (120, 120, 110)),
                                 {"kind": "tile", "wrap": True, "alpha": False})
        chain = {"a:block/asurine_cut": "a:block/andesite_cut", "a:block/asurine_cut_more": "a:block/asurine_cut"}
        image, record = copper_canvas.painting("a:block/asurine_cut_more", self.library, self.sources, chain)
        self.assertEqual(image.size, (64, 64))
        self.assertTrue(record["wrap"])
        self.assertIsNone(copper_canvas.painting("a:block/nothing", self.library, self.sources, chain))

    def test_a_create_dye_leaves_the_parts_the_game_leaves_alone(self):
        white = Image.new("RGBA", (16, 16), (230, 230, 230, 255))
        white.paste((25, 22, 20, 255), (4, 4, 12, 12))  # a post box's dark inside, which no dye touches
        blue = white.copy()
        for x, y in ((x, y) for x in range(16) for y in range(16) if not (4 <= x < 12 and 4 <= y < 12)):
            blue.putpixel((x, y), (60 + x, 80, 170 + y, 255))
        self.sources.images.update({"create:block/post_box/post_box_white_open": white,
                                    "create:block/post_box/post_box_blue_open": blue})
        painted = Image.new("RGB", (64, 64), (225, 222, 218))
        painted.paste((30, 28, 26), (16, 16, 48, 48))
        self.library.save_master("create:block/post_box/post_box_white_open", painted, {"kind": "face", "alpha": False})
        chain = {"create:block/post_box/post_box_blue_open": "create:block/post_box/post_box_white_open"}
        image, _ = copper_canvas.painting("create:block/post_box/post_box_blue_open", self.library, self.sources, chain)
        pixels = np.asarray(image.convert("RGB"), dtype=int)
        self.assertEqual(pixels[32, 32].tolist(), [30, 28, 26])  # the inside stays the painting's dark
        self.assertGreater(pixels[2, 2][2], pixels[2, 2][0] + 40)  # the frame is dyed blue

    def test_a_weathered_bulb_takes_its_light_from_the_plain_bulb(self):
        body_game = Image.new("RGBA", (16, 16), (80, 160, 130, 255))
        lit_game = body_game.copy()
        lit_game.paste((250, 200, 90, 255), (4, 4, 12, 12))  # the glow: the only texels the state changes
        body = Image.new("RGB", (64, 64), (70, 150, 120))
        lit = Image.new("RGB", (64, 64), (200, 110, 70))
        lit.paste((255, 230, 150), (16, 16, 48, 48))
        out = np.asarray(guides.graft_state(body, lit, body_game, lit_game), dtype=int)
        self.assertEqual(out[32, 32].tolist(), [255, 230, 150])  # the plain bulb's painted light
        self.assertEqual(out[2, 2].tolist(), [70, 150, 120])  # the weathered body
        self.assertEqual(copper_canvas.GRAFTS["minecraft:block/oxidized_copper_bulb_lit_powered"],
                         ("minecraft:block/oxidized_copper_bulb_powered", "minecraft:block/copper_bulb_lit_powered"))

    def test_a_small_part_takes_the_games_colour_and_keeps_its_shading(self):
        game = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        game.paste((240, 225, 170, 255), (6, 4, 8, 12))  # a cream damper two texels wide
        painted = Image.new("RGB", (64, 64), (20, 20, 22))  # painted black
        painted.paste((60, 60, 64), (24, 16, 28, 48))  # with a lighter stroke inside the part
        fixed = np.asarray(copper_canvas.colour_fixed("coppermine:item/armor/chestplate/damper_3", painted, game)
                           .convert("RGB"), dtype=int)
        self.assertGreater(fixed[40, 30].min(), 150)  # cream, not black
        self.assertGreater(fixed[40, 26].sum(), fixed[40, 30].sum())  # the painted stroke still shows lighter
        whole = Image.new("RGB", (64, 64), (20, 20, 22))
        self.assertIs(copper_canvas.colour_fixed("minecraft:item/stick", whole, game), whole)  # approved art untouched

    def test_lettering_the_game_draws_pixel_by_pixel_is_stamped_back(self):
        import numpy as np
        game = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        game.putpixel((1, 0), (238, 190, 70, 255))  # one texel of the light item's digit
        game.putpixel((2, 0), (82, 80, 78, 255))  # its shadow
        game.putpixel((8, 8), (200, 120, 40, 255))  # the lamp: painted art, not lettering
        painted = Image.new("RGBA", (64, 64), (90, 90, 90, 255))
        out = np.asarray(guides.keep_marks(painted, game, ((238, 190, 70), (82, 80, 78))))
        self.assertEqual(tuple(out[1, 5]), (238, 190, 70, 255))
        self.assertEqual(tuple(out[1, 9]), (82, 80, 78, 255))
        self.assertEqual(tuple(out[33, 33]), (90, 90, 90, 255))  # the painting elsewhere is untouched

    def test_the_fringe_mask_takes_dark_and_muted_pinks_but_not_greens_or_browns(self):
        import numpy as np
        colours = [(255, 116, 207), (122, 54, 112), (173, 84, 127), (150, 110, 135), (40, 140, 120), (120, 80, 50), (128, 128, 128)]
        rgba = np.array([[c + (255,) for c in colours]], dtype=np.uint8)
        self.assertEqual(guides.guide_pink(rgba)[0].tolist(), [True, True, True, True, False, False, False])

    def test_a_painted_cutout_follows_the_painting_inside_the_band_only(self):
        import numpy as np
        rng = np.random.default_rng(4)
        # The game: a 6x6-texel square on a 16x16 texture. The painting (8 px a texel): a textured disc on flat guide
        # magenta, rounder than the square, so the band round the square's edge should open its corners.
        game = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        game.paste((200, 180, 140, 255), (5, 5, 11, 11))
        size = 128
        yy, xx = np.mgrid[:size, :size]
        disc = (xx - 64) ** 2 + (yy - 64) ** 2 <= 26 ** 2
        rgb = np.empty((size, size, 3)); rgb[:] = (211, 43, 211)
        rgb[disc] = np.clip(np.array([200, 180, 140]) + rng.normal(0, 25, (int(disc.sum()), 3)), 0, 255)
        alpha = np.asarray(game.getchannel("A").resize((size, size), Image.NEAREST))
        master = Image.fromarray(np.dstack([rgb, alpha]).astype(np.uint8), "RGBA")
        report = {}
        cut = guides.painted_cutout(master, game, report=report)
        self.assertFalse(cut[42, 42])  # the square's corner, outside the painted disc: opened
        self.assertTrue(cut[64, 64])  # the middle stays
        self.assertFalse(cut[5, 5])  # far outside: as the game
        self.assertEqual(report["outside_band_changed"], 0)
        edition = guides.cutout_edition(master, cut, 32)
        self.assertEqual(edition.size, (32, 32))
        self.assertEqual(edition.getpixel((0, 0))[3], 0)

    def test_a_painted_cutout_keeps_an_opening_the_painting_would_fill(self):
        import numpy as np
        game = Image.new("RGBA", (16, 16), (200, 180, 140, 255))
        game.putpixel((8, 8), (0, 0, 0, 0))  # a one-texel hole the painter painted over
        rng = np.random.default_rng(5)
        rgb = np.clip(np.array([200, 180, 140]) + rng.normal(0, 25, (128, 128, 3)), 0, 255)
        alpha = np.asarray(game.getchannel("A").resize((128, 128), Image.NEAREST))
        master = Image.fromarray(np.dstack([rgb, alpha]).astype(np.uint8), "RGBA")
        report = {}
        cut = guides.painted_cutout(master, game, report=report)
        self.assertFalse(cut[68, 68])  # the game's hole is kept
        self.assertEqual([f["kind"] for f in report["flags"]], ["opening mostly closed"])

    def test_a_glow_moves_only_the_light_and_wraps_with_the_tile(self):
        import numpy as np
        from art import canvas_guides
        rgb = np.full((32, 32, 3), 60.0)  # dark mortar
        rgb[8:16, 8:16] = (250, 210, 90)  # a crystal inside the face
        rgb[20:26, 28:32] = rgb[20:26, 0:3] = (245, 205, 85)  # a crystal the right edge cuts, continued at the left
        rgb[2, 2] = (240, 200, 80)  # a light speck in the mortar
        still = Image.fromarray(np.clip(rgb, 0, 255).astype(np.uint8), "RGB")
        frames = canvas_guides.glow_frames(still, "test:block/crystals", frames=8, groups=60, min_group=4)
        self.assertEqual(len(frames), 8)
        arrays = [np.asarray(f.convert("RGB")).astype(int) for f in frames]
        base = np.asarray(still).astype(int)
        for a in arrays:
            self.assertTrue((a[0:6, 20:28] == base[0:6, 20:28]).all())  # mortar stays byte-identical
            self.assertTrue((a[2, 2] == base[2, 2]).all())  # so does a speck under MIN_GROUP
            self.assertTrue((a[22, 31] == a[22, 0]).all())  # one crystal across the seam: one phase
        self.assertGreater(max(abs(a[12, 12] - base[12, 12]).sum() for a in arrays), 20)  # the crystal glows
        again = canvas_guides.glow_frames(still, "test:block/crystals", frames=8, groups=60, min_group=4)
        self.assertTrue(all(x.tobytes() == y.tobytes() for x, y in zip(frames, again)))  # the same every build

    def test_the_gutter_trim_cuts_a_sheet_sliver_but_keeps_designed_borders(self):
        import numpy as np
        from art import canvas
        rng = np.random.default_rng(4)
        face = rng.integers(120, 200, (320, 320, 3)).astype(np.uint8)
        sliver = face.copy()
        sliver[:, :3] = 8  # three columns of the sheet's flat dark gutter on the left
        self.assertEqual(canvas.trim_gutter(Image.fromarray(sliver))[1], (3, 0, 0, 0))
        framed = face.copy()
        framed[:20], framed[-20:], framed[:, :20], framed[:, -20:] = 10, 10, 10, 10  # a texel-wide designed frame
        self.assertEqual(canvas.trim_gutter(Image.fromarray(framed))[1], (0, 0, 0, 0))
        bark = face.copy()
        bark[:, :5] = rng.integers(0, 110, (320, 5, 1)).repeat(3, axis=2)  # dark but textured: bark, not gutter
        self.assertEqual(canvas.trim_gutter(Image.fromarray(bark))[1], (0, 0, 0, 0))
        out, _ = canvas.trim_gutter(Image.fromarray(sliver))
        self.assertEqual(out.size, (320, 320))
        self.assertGreater(np.asarray(out)[:, 0].mean(), 60)

    def test_sandstone_underside_keeps_x_join_column_color_and_center(self):
        key = copper_canvas.SANDSTONE_BOTTOM
        for size in (16, 32, 64):
            image = texture(size).convert("RGB")
            src = np.array(image, dtype=int)
            self.assertIs(copper_canvas.balance_edges(key, image), image)
            with mock.patch.dict(copper_canvas.EDGE_INPUTS[key], {size: canvas.digest(image.tobytes())}):
                out = np.array(copper_canvas.balance_edges(key, image), dtype=int)
                self.assertFalse(np.array_equal(src, out))
                self.assertTrue(np.array_equal(src.sum(0), out.sum(0)))
                self.assertTrue(np.array_equal(src[:, 0] - src[:, -1], out[:, 0] - out[:, -1]))
                band = size // 8
                self.assertTrue(np.array_equal(src[band:-band], out[band:-band]))
                changed = image.copy()
                changed.putpixel((0, 0), (0, 0, 0))
                self.assertIs(copper_canvas.balance_edges(key, changed), changed)

    def test_cut_tuff_adjusts_only_the_outer_sixteenth_and_skips_other_faces(self):
        key = copper_canvas.CUT_TUFF
        for size in (16, 32, 64):
            image = texture(size).convert("RGB")
            src = np.array(image, dtype=int)
            with mock.patch.dict(copper_canvas.EDGE_INPUTS[key], {size: canvas.digest(image.tobytes())}):
                out = np.array(copper_canvas.balance_edges(key, image), dtype=int)
                band = size // 16
                center = np.s_[band:-band, band:-band]
                self.assertTrue(np.array_equal(src[center], out[center]))
                for a, b in ((src, out), (src.swapaxes(0, 1), out.swapaxes(0, 1))):
                    self.assertLess(np.abs(b[0] - b[-1]).mean(), np.abs(a[0] - a[-1]).mean())
                self.assertIs(copper_canvas.balance_edges("minecraft:block/polished_andesite", image), image)
                for other in (texture(size, alpha=True), image.resize((size, size * 2)), image.resize((128, 128))):
                    self.assertIs(copper_canvas.balance_edges(key, other), other)

    def test_cut_asurine_corrects_only_the_reviewed_opaque_editions_before_caching(self):
        target = "create:block/palettes/stone_types/cut/asurine_cut"
        control = "minecraft:block/polished_andesite"
        sources = FakeSources({target: texture(), control: texture()})
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "rock.png"
            texture(128).convert("RGB").save(path)
            cache = {}

            def render(name, size):
                return copper_canvas.still_edition(name, {"wrap": False}, path, None, sources,
                                                   size, {}, quilt=set(), layers={}, cache=cache)

            # A new painting must pass through unchanged, even with the same resource name.
            baseline = render(target, 32)
            self.assertEqual(baseline, render(control, 32))
            cache.clear()
            reviewed = "48ab157280469fc8656909955cc8a0e08b0d6ee18eade0c612b4549f6009b84f"
            with mock.patch.object(canvas, "digest", return_value=reviewed):
                for size in (16, 32, 64):
                    original = render(control, size)
                    expected = copper_canvas.tiling.make_periodic(original)
                    self.assertNotEqual(expected, original)
                    self.assertEqual(render(target, size), expected)
                    self.assertEqual(cache[target, size], expected)
                self.assertEqual(render(target, 128), render(control, 128))
                cache.clear()
                alpha = texture(32, alpha=True)
                with mock.patch.object(copper_canvas, "edition", return_value=alpha):
                    self.assertEqual(render(target, 32), alpha)

    def test_seam_fixed_trims_sheet_faces_and_quilts_only_the_listed(self):
        import numpy as np
        rng = np.random.default_rng(5)
        a = rng.integers(120, 200, (160, 160, 3)).astype(np.uint8)
        a[:2] = 6
        image, source = Image.fromarray(a), Image.new("RGB", (16, 16), (150, 150, 150))
        record = {"kind": "guided", "wrap": False}
        out, rec = copper_canvas.seam_fixed("test:block/face", record, image, source, set())
        self.assertFalse(rec["wrap"])
        self.assertGreater(np.asarray(out)[0].mean(), 60)  # the sliver is gone
        out, rec = copper_canvas.seam_fixed("test:block/face", record, image, source, {"test:block/face"})
        self.assertTrue(rec["wrap"])
        self.assertFalse(record["wrap"])  # the caller's record is left alone
        for skip in ({"kind": "guided", "wrap": False, "alpha": True}, {"kind": "tile", "wrap": True}):
            self.assertIs(copper_canvas.seam_fixed("test:block/face", skip, image, source, {"test:block/face"})[0], image)
        self.assertIs(copper_canvas.seam_fixed("test:item/face", record, image, source, set())[0], image)

    def test_a_layered_face_keeps_our_base_and_only_its_painted_layer(self):
        import numpy as np
        rng = np.random.default_rng(7)
        game_base = rng.integers(110, 150, (16, 16, 3)).astype(np.uint8)
        game_ore = game_base.copy()
        game_ore[5:9, 5:9] = (210, 140, 90)  # the game's vein, on its own stone
        ours = rng.integers(100, 160, (64, 64, 1)).repeat(3, axis=2).astype(np.uint8)  # our stone
        painted = rng.integers(60, 200, (64, 64, 1)).repeat(3, axis=2).astype(np.uint8)  # the ore's own, other stone
        painted[20:36, 20:36] = (220, 130, 80)
        out = np.asarray(guides.layer_over(Image.fromarray(painted), Image.fromarray(ours),
                                                  Image.fromarray(game_ore), Image.fromarray(game_base))).astype(int)
        far = np.ones((64, 64), bool)
        far[12:44, 12:44] = False  # two game texels clear of the vein
        self.assertLessEqual(np.abs(out - ours)[far].max(), 2)  # our stone everywhere else
        self.assertLess(np.abs(out[24:32, 24:32] - (220, 130, 80)).max(), 8)  # and the painted vein on it
        same = guides.layer_over(Image.fromarray(painted), Image.fromarray(ours), Image.fromarray(game_ore),
                                        Image.fromarray(game_base), method="same")
        self.assertEqual(same.tobytes(), Image.fromarray(ours).tobytes())

    def test_cracks_shade_our_base_and_a_shifted_base_falls_back_to_colour(self):
        import numpy as np
        rng = np.random.default_rng(8)
        game_base = rng.integers(110, 150, (16, 16, 3)).astype(np.uint8)
        game_cracked = game_base.copy()
        game_cracked[8, 3:13] = game_cracked[8, 3:13] // 2  # a crack: the same brick, darker
        ours = Image.fromarray(rng.integers(120, 180, (64, 64, 1)).repeat(3, axis=2).astype(np.uint8))
        out = np.asarray(guides.layer_over(ours, ours, Image.fromarray(game_cracked),
                                                  Image.fromarray(game_base), method="shade")).astype(float)
        base = np.asarray(ours).astype(float)
        self.assertLess(out[33:35, 16:48].mean() / base[33:35, 16:48].mean(), 0.7)  # the crack darkens our brick
        self.assertLessEqual(np.abs(out[:28] - base[:28]).max(), 2)  # and nothing else
        shifted = np.roll(game_base, 1, axis=0)  # the game redrew the stone under this ore
        shifted[4:7, 4:7] = (40, 60, 220)
        region = guides.layer_region(Image.fromarray(shifted), Image.fromarray(game_base))
        self.assertTrue(region[4:7, 4:7].all())
        self.assertLess(region.mean(), 0.2)

    def test_the_layer_graph_is_sound_and_lays_a_face_over_its_base(self):
        import numpy as np
        graph = copper_canvas.layer_graph()
        self.assertGreater(len(graph), 100)
        quilted = copper_canvas.seamless_faces()
        for face, spec in graph.items():
            self.assertIn(spec["method"], ("paint", "region", "shade", "tint", "same"))
            self.assertIn(spec["family"], ("ore", "moss", "crack", "soil", "stone", "suspicious", "state", "same"))
            self.assertNotIn(face, quilted)  # a layered face tiles with its base
            seen, at = set(), face
            while at in graph:  # every chain ends at a face that is no one's layer
                self.assertNotIn(at, seen)
                seen.add(at)
                at = graph[at]["base"]
        self.assertEqual(graph["minecraft:block/iron_ore"]["base"], "minecraft:block/stone")
        self.assertIn("minecraft:block/deepslate_iron_ore", copper_canvas.layer_dependents({"minecraft:block/deepslate"}))
        rng = np.random.default_rng(9)
        game_stone = rng.integers(110, 150, (16, 16, 3)).astype(np.uint8)
        game_ore = game_stone.copy()
        game_ore[6:10, 6:10] = (210, 140, 90)
        sources = FakeSources({"test:block/stone": Image.fromarray(game_stone).convert("RGBA"),
                               "test:block/ore": Image.fromarray(game_ore).convert("RGBA")})
        with tempfile.TemporaryDirectory() as folder:
            library = canvas.Library(folder)
            for name, low, high in (("stone", 120, 170), ("ore", 40, 90)):
                path = library.master_path(f"test:block/{name}")
                path.parent.mkdir(parents=True, exist_ok=True)
                face = rng.integers(low, high, (160, 160, 1)).repeat(3, axis=2).astype(np.uint8)
                if name == "ore":
                    face[60:100, 60:100] = (220, 130, 80)
                Image.fromarray(face).save(path)
                path.with_suffix(".json").write_text(json.dumps({"resource": f"test:block/{name}", "kind": "tile",
                                                                 "wrap": True}), encoding="utf-8")
            layers = {"test:block/ore": {"base": "test:block/stone", "method": "paint", "family": "ore"}}
            cache = {}
            make = lambda name: copper_canvas.still_edition(
                f"test:block/{name}", json.loads(library.master_path(f"test:block/{name}").with_suffix(".json")
                                                 .read_text(encoding="utf-8")),
                library.master_path(f"test:block/{name}"), library, sources, 32, {}, quilt=set(), cache=cache,
                layers=layers)
            ore, stone = np.asarray(make("ore")).astype(int), np.asarray(make("stone")).astype(int)
            self.assertIn(("test:block/stone", 32), cache)  # the base was made once, under the ore
            self.assertLessEqual(np.abs(ore[:6] - stone[:6]).max(), 2)  # the ore's stone is our stone
            self.assertGreater(ore[14:18, 14:18, 0].mean() - ore[14:18, 14:18, 2].mean(), 60)  # with its vein

    def test_magenta_slivers_at_cut_out_edges_are_refilled_but_the_games_own_pinks_kept(self):
        import numpy as np
        game = np.zeros((16, 16, 4), np.uint8)
        game[2:10, 2:10] = (235, 232, 225, 255)  # a white fur box on clear ground
        fur = np.zeros((64, 64, 4), np.uint8)
        fur[8:40, 8:40] = (240, 236, 228, 255)
        fur[8:10, 12:30] = (255, 120, 230, 255)  # a guide-magenta sliver along the box's top edge
        fur[20:24, 20:24] = (230, 40, 210, 255)  # and a magenta spot inside it
        image, source = Image.fromarray(fur), Image.fromarray(game)
        edge, inside = guides.stray_magenta(image, source)
        self.assertTrue(edge[8:10, 12:30].all() and not edge[20:24, 20:24].any())
        self.assertTrue(inside[20:24, 20:24].all())
        out = np.asarray(guides.unmagenta(image, source)).astype(int)
        self.assertLess(np.abs(out[8:10, 12:30, :3] - (240, 236, 228)).max(), 6)  # filled from the fur beside it
        self.assertTrue((guides._hue(out[20:24, 20:24].astype(float))[1] < 0.05).all())  # the spot takes the fur's off-white
        self.assertTrue((out[..., 3] == fur[..., 3]).all())
        pink_game = game.copy()
        pink_game[2:10, 2:10] = (200, 90, 200, 255)  # the game's own art is magenta: left alone
        self.assertFalse(guides.stray_magenta(image, Image.fromarray(pink_game))[0].any())

    def test_magenta_painted_inside_a_face_takes_the_games_nearest_hue(self):
        import numpy as np
        game = np.zeros((16, 16, 4), np.uint8)
        game[..., :] = (19, 88, 147, 255)  # a blue robe
        game[4:6, 4:6] = (92, 78, 147, 255)  # with an indigo dot
        robe = np.zeros((64, 64, 4), np.uint8)
        robe[..., :] = (20, 90, 150, 255)
        robe[16:24, 16:24] = (190, 96, 186, 255)  # painted as an orchid dot
        out = np.asarray(guides.unmagenta(Image.fromarray(robe), Image.fromarray(game))).astype(float)
        hue, sat, val = guides._hue(out[16:24, 16:24])
        self.assertTrue(((hue > 240) & (hue < 262)).all())  # the dot's indigo, not the robe's blue
        self.assertTrue((np.abs(val - 190) <= 1).all())  # its own light kept
        self.assertTrue((out[:16] == robe[:16]).all())
        self.assertFalse(guides.stray_magenta(Image.fromarray(out.astype(np.uint8)), Image.fromarray(game))[1].any())
        grey = np.full((16, 16, 4), (120, 120, 120, 255), np.uint8)  # no colour in the game at all: greys
        out = np.asarray(guides.retint(Image.fromarray(robe), Image.fromarray(grey), robe[..., 0] > 100)).astype(int)
        self.assertLessEqual(np.ptp(out[16:24, 16:24, :3], axis=-1).max(), 2)

    def test_screens_keep_the_games_slots_windows_and_overlay_places(self):
        import numpy as np
        game = np.zeros((48, 64, 4), np.uint8)
        game[2:46, 2:62] = (198, 198, 198, 255)  # a panel
        for x0, y0 in ((6, 6), (24, 6)):  # two vanilla slots: dark top and left, white bottom and right, grey well
            game[y0:y0 + 18, x0:x0 + 18, :3] = 139
            game[y0, x0:x0 + 17, :3] = 55
            game[y0:y0 + 17, x0, :3] = 55
            game[y0 + 17, x0 + 1:x0 + 18, :3] = 255
            game[y0 + 1:y0 + 18, x0 + 17, :3] = 255
        game[28:44, 40:58, :3] = 0  # a black window
        game[2, 2:62, :3] = 0  # and the panel's one-texel outline, which is no window
        screen = Image.fromarray(game)
        self.assertEqual(sorted(guides.find_slots(screen)), [(6, 6, 24, 24), (24, 6, 42, 24)])
        self.assertFalse(guides.black_windows(screen)[2].any())
        self.assertTrue(guides.black_windows(screen)[30, 45])
        painted = Image.new("RGBA", (256, 192), (180, 120, 60, 255))
        socket = Image.new("RGBA", (18, 18), (40, 30, 20, 255))
        locked = np.asarray(guides.lock_screen(painted, screen, socket)).astype(int)
        self.assertTrue((locked[24:96, 24:96, :3] == (40, 30, 20)).all())  # the socket fills the slot exactly
        self.assertTrue((locked[23, 24:96, :3] == (180, 120, 60)).all())
        self.assertTrue((locked[116:172, 164:228, :3] == 0).all())
        plain = np.asarray(guides.without_slots(screen)).astype(int)
        self.assertTrue((plain[6:24, 6:42, :3] == 198).all())  # painted from a guide without the slots
        big = Image.new("RGBA", (72, 72), (200, 160, 40, 255))
        big.paste((40, 30, 20, 255), (8, 8, 64, 64))  # a socket: a rim round a floor
        result = np.asarray(guides.socket_at(big, 104, 104)).astype(int)
        self.assertEqual(tuple(result[4, 52, :3]), (200, 160, 40))  # the 26-texel slot keeps an 18-texel slot's rim
        self.assertEqual(tuple(result[12, 52, :3]), (40, 30, 20))
        empty = game.copy()
        empty[30:34, 8:14, :3] = 139  # an empty arrow under the panel
        filled = game[28:36, 6:16].copy()
        filled[2:6, 2:8, :3] = 255  # the overlay lights it
        self.assertEqual(guides.overlay_place(Image.fromarray(empty), Image.fromarray(filled)), (6, 28))

    def test_screens_are_built_on_the_games_layout_from_the_painted_panel(self):
        import numpy as np
        rng = np.random.default_rng(5)
        painted = np.zeros((256, 256, 4), np.uint8)
        painted[..., 3] = 255
        painted[..., :3] = (205, 150, 90) + rng.integers(-12, 12, (256, 256, 1))  # an oak board with grain
        for band in (np.s_[:20, :], np.s_[-20:, :], np.s_[:, :20], np.s_[:, -20:]):
            painted[band][..., :3] = (190, 100, 60)  # in a copper frame 20 wide
        painted[18:20, 18:238, :3] = painted[236:238, 18:238, :3] = 30  # its dark inner line
        painted[18:238, 18:20, :3] = painted[18:238, 236:238, :3] = 30
        painted[40:90, 40:120, :3] = 0  # a window painted on the board, which the board's band leaves out
        pieces = guides.panel_pieces(Image.fromarray(painted), texel=4)
        self.assertTrue(all(19 <= v <= 23 for v in pieces["sides"].values()), pieces["sides"])
        self.assertGreater(np.asarray(pieces["board"]).max(-1).min(), 150)  # no window in the board
        game = np.zeros((48, 64, 4), np.uint8)
        game[2:46, 2:62] = (198, 198, 198, 255)
        game[6:24, 6:24, :3] = 139  # one slot
        game[6, 6:23, :3] = 55
        game[6:23, 6, :3] = 55
        game[23, 7:24, :3] = 255
        game[7:24, 23, :3] = 255
        game[30:34, 30:40, :3] = 139  # an arrow mark
        socket = Image.new("RGBA", (18, 18), (40, 30, 20, 255))
        built = np.asarray(guides.compose_screen(Image.fromarray(game), pieces, 64, socket)).astype(int)
        self.assertEqual(built.shape, (192, 256, 4))
        self.assertTrue((built[:8, :, 3] == 0).all() and (built[8:184, 8:248, 3] == 255).all())  # the game's outline
        self.assertTrue((built[24:96, 24:96, :3] == (40, 30, 20)).all())  # the socket, exactly on the slot
        arrow = built[124:132, 124:156, :3].mean(axis=(0, 1))
        self.assertTrue(abs(arrow - (128, 86, 42)).max() < 40, arrow)  # the arrow inlaid in dark brass
        self.assertGreater(built[100:110, 60:70, 0].mean(), 150)  # and the board round it

    def test_compare_lists_what_a_one_block_change_touched(self):
        import argparse, contextlib, io, tempfile
        with tempfile.TemporaryDirectory() as tmp:
            before, after = Path(tmp, "a"), Path(tmp, "b")
            for root in (before, after):
                (root / "assets/x").mkdir(parents=True)
                (root / "assets/x/same.png").write_bytes(b"same")
            (before / "assets/x/mark.png").write_bytes(b"old")
            (after / "assets/x/mark.png").write_bytes(b"new")
            (before / "assets/x/gone.png").write_bytes(b"gone")
            self.assertEqual(copper_canvas.compare_packs(before, after),
                             (["assets/x/mark.png"], [], ["assets/x/gone.png"]))
            args = lambda expect: argparse.Namespace(before=before, after=after, expect=expect)
            with contextlib.redirect_stdout(io.StringIO()) as out:
                self.assertEqual(copper_canvas.compare(args(["assets/x/mark.png", "assets/x/gone.png"])), 0)
                self.assertEqual(copper_canvas.compare(args(["assets/x/mark.png"])), 1)
            self.assertIn("(unexpected)", out.getvalue())

    def test_the_source_log_names_each_source_its_terms_and_what_to_replace(self):
        row = lambda layout, texture="minecraft:block/stone": copper_canvas.log_row({"texture": texture,
                                                                                     "layout": layout})
        create = row("traced: enlarged create:block/andesite_casing from create-1.21.1-6.0.10.jar")
        self.assertEqual((create["source"], create["version"], create["replace_before_commercial_use"]),
                         ("Create", "6.0.10", "yes"))
        self.assertIn("All Rights Reserved", create["terms"])
        shape = row("shape only: alpha of minecraft:item/clock_00", "minecraft:item/clock_00")
        self.assertEqual((shape["source"], shape["replace_before_commercial_use"]), ("Minecraft", "review"))
        own = row("traced: enlarged coppermine:block/kiln from coppermine, packed back to their UVs")
        self.assertEqual((own["source"], own["replace_before_commercial_use"]), ("Coppermine", "no"))
        self.assertEqual(row("none")["replace_before_commercial_use"], "no")
        frames = row("frame 0 of minecraft:block/kelp from minecraft_1.21.1_client.jar; 20 frames painted")
        self.assertEqual((frames["source"], frames["replace_before_commercial_use"]), ("Minecraft", "yes"))
        self.assertIn("animation frames", frames["use"])

    def test_the_source_log_counts_a_frame_sheet_once(self):
        import tempfile
        with tempfile.TemporaryDirectory() as root:
            folder = Path(root) / "masters" / "minecraft" / "block"
            folder.mkdir(parents=True)
            for n in range(3):
                (folder / f"kelp@{n:02d}.json").write_text(json.dumps({
                    "resource": f"minecraft:block/kelp@{n:02d}", "kind": "guided", "plan": "animated.json",
                    "layout": f"frame {n} of minecraft:block/kelp from minecraft_1.21.1_client.jar"}), encoding="utf-8")
            (folder / "stone.json").write_text(json.dumps({"resource": "minecraft:block/stone"}), encoding="utf-8")
            library = type("Library", (), {"root": Path(root)})()
            rows = copper_canvas.frame_sheet_rows(library)
        self.assertEqual([r["texture"] for r in rows], ["minecraft:block/kelp"])
        self.assertEqual((rows[0]["plan"], rows[0]["kind"]), ("animated.json", "guided"))
        self.assertTrue(rows[0]["layout"].startswith("frame 0 of minecraft:block/kelp"))
        self.assertTrue(rows[0]["layout"].endswith("3 frames painted"))

    def test_a_title_band_under_a_tab_and_with_a_faint_pattern_turns_light(self):
        # Dec 26: the postbox's blue band sits under a tab standing above the panel, and varies by 4.9 across; it
        # stayed a band, was built as walnut, and the postbox's dark title vanished into it in game.
        from art import canvas_mods
        rng = np.random.default_rng(6)
        panel = np.zeros((60, 80, 4), np.uint8)
        panel[0:4, 70:78] = (198, 198, 198, 255)  # the tab
        panel[4:60, 0:80] = (198, 198, 198, 255)
        panel[4, :, :3] = 0  # the top outline
        panel[5:15, 1:79, :3] = (104, 132, 159) + 3 * rng.choice([-1, 1], (10, 78, 1))  # two shades: spread 3
        panel[15, :, :3] = 0  # the black line under it
        out = np.asarray(canvas_mods.light_band(Image.fromarray(panel))).astype(int)
        self.assertTrue((out[6:14, 10:70, :3] == 198).all())
        self.assertTrue((out[4, :, :3] == 0).all() and (out[15, :, :3] == 0).all())  # the outlines stay
        busy = panel.copy()
        busy[5:15, 1:79, :3] = rng.integers(0, 255, (10, 78, 3))  # not a plate: left alone
        self.assertTrue((np.asarray(canvas_mods.light_band(Image.fromarray(busy))) == busy).all())

    def test_a_small_editions_walnut_tile_still_quilts(self):
        # Dec 26: the 32x edition's recess walnut is 29 texels wide, under the quilt's 16-texel band twice over.
        from art import canvas
        rng = np.random.default_rng(4)
        for width in (29, 18, 64):
            tile = Image.fromarray(rng.integers(0, 255, (width, width, 3), dtype=np.uint8))
            self.assertEqual(canvas.seamless_x(tile).size, (width, width))
            self.assertEqual(canvas.seamless(tile).size[0], tile.width - min(16, width // 2))
        small = Image.fromarray(rng.integers(0, 255, (16, 16, 3), dtype=np.uint8))
        self.assertEqual(canvas.seamless_x(small).tobytes(), small.tobytes())  # too small to quilt: as it is

    def test_a_create_sheet_keeps_its_cream_fields_paper_and_a_slot_only_part_builds(self):
        # Dec 26: Create writes dark text on its cream fields; built like any recess they turned walnut. And JEI's
        # widgets sheet has a part that is all slots, which crashed the ground finder.
        from art import canvas_mods
        rng = np.random.default_rng(3)
        painted = np.zeros((256, 256, 4), np.uint8)
        painted[..., 3] = 255
        painted[..., :3] = (205, 150, 90) + rng.integers(-12, 12, (256, 256, 1))
        for band in (np.s_[:20, :], np.s_[-20:, :], np.s_[:, :20], np.s_[:, -20:]):
            painted[band][..., :3] = (190, 100, 60)
        pieces = guides.panel_pieces(Image.fromarray(painted), texel=4)
        socket = Image.new("RGBA", (18, 18), (40, 30, 20, 255))
        game = np.zeros((64, 64, 4), np.uint8)
        game[0:40, 0:64] = (198, 198, 198, 255)  # a panel
        game[16:28, 12:52, :3] = (248, 248, 236)  # with a cream text field
        game[16, 12:52, :3] = game[27, 12:52, :3] = 60  # outlined
        game[44:62, 0:18] = (139, 139, 139, 255)  # and, apart, a part that is one slot
        game[44, 0:17, :3] = 55
        game[44:61, 0, :3] = 55
        game[61, 1:18, :3] = 255
        game[45:62, 17, :3] = 255
        built = np.asarray(canvas_mods.build_sheet(Image.fromarray(game), pieces, 64, socket)).astype(int)
        field, board = built[80:100, 100:150, :3].mean((0, 1)), built[130:150, 100:150, :3].mean((0, 1))
        self.assertGreater(field.mean(), board.mean() + 15, (field, board))  # paler than the board, not walnut
        self.assertGreater(field.mean(), 170, field)
        mask, grey = canvas_mods.paper_fields(Image.fromarray(game[:40]))
        self.assertEqual(int(mask.sum()), 10 * 40)  # the field inside its outline, nothing else
        self.assertTrue((np.asarray(grey)[17:27, 12:52, :3] == 198).all())

    def test_the_gui_atlas_check_finds_the_sprite_the_game_would_drop(self):
        # Curios's panel and the selection frame set the atlas 512 wide; the 4x hotbar then needs a downward strip
        # wider than that, and the game's stitcher leaves it out (seen in game, Dec 25). The clear anchor fixes it.
        sprites = {"curios:inventory": (256, 256), "minecraft:hud/hotbar_selection": (96, 92),
                   "minecraft:hud/hotbar": (728, 88), "minecraft:widget/button": (800, 80)}
        self.assertEqual(guides.atlas_drops(sprites), ["minecraft:hud/hotbar"])
        sprites[copper_canvas.ATLAS_ANCHOR] = copper_canvas.ATLAS_ANCHOR_SIZE
        self.assertEqual(guides.atlas_drops(sprites), [])

    def test_interface_pieces_keep_the_games_proportions(self):
        import numpy as np
        source = Image.new("RGBA", (200, 20), (100, 100, 100, 255))
        self.assertEqual(guides.gui_edition(Image.new("RGB", (1488, 149)), source, 64).size, (800, 80))
        layout = copper_canvas.sheet_layout({"grid": "1x5", "canvas": "1536x1024", "bands": True})
        box = copper_canvas.cell_box(1, layout, 10.0)
        self.assertAlmostEqual((box[2] - box[0]) / (box[3] - box[1]), 10.0, delta=0.1)
        self.assertTrue(204 <= box[1] and box[3] <= 408)
        bar = np.zeros((80, 800, 3), np.uint8)
        bar[:, :, 0] = np.linspace(0, 255, 800)[None, :]  # a sheen: its middle would not repeat
        bar[:, ::2, 1] = 60  # and a fine texture
        tiled = np.asarray(copper_canvas.tile_middle(Image.fromarray(bar), 16, 16)).astype(int)
        self.assertLess(np.ptp(tiled[40, 40:760, 0]), 8)  # the middle is one tone wherever it stops or repeats
        self.assertTrue((tiled[40, 40:760:2, 1] >= 45).all() and (tiled[40, 41:760:2, 1] <= 15).all())  # texture kept
        self.assertTrue((tiled[:, :22, 0] == bar[:, :22, 0]).all())  # the caps, and the middle next to them, as painted
        self.assertTrue((tiled[:, -22:, 0] == bar[:, -22:, 0]).all())
        lit = np.asarray(guides.lit_widget(Image.fromarray(bar), 4)).astype(int)
        self.assertTrue((lit[:4, :, :3] == (255, 236, 196)).all() and lit[40, 400, 0] >= bar[40, 400, 0])
        self.assertLess(np.asarray(guides.dim_widget(Image.fromarray(bar)))[40, 700, 0], bar[40, 700, 0])

    def test_recesses_and_the_panel_colour_come_from_the_screens_grounds(self):
        # The beacon's two dark effect panels together outnumber its light panel; taking the screen's commonest colour
        # as its panel made the dark panels wood and inlaid the light one as a mark (Dec 26).
        import numpy as np
        game = np.zeros((100, 100, 4), np.uint8)
        game[2:98, 2:98] = (198, 198, 198, 255)
        game[4:60, 4:48, :3] = game[4:60, 52:96, :3] = 33  # two dark recesses
        game[70:90, 10:30, :3] = 0  # a pure black window, which stays a window
        game[66:70, 60:70, :3] = 139  # a small mark, which is no recess
        panel, recesses = guides.screen_grounds(Image.fromarray(game), [])
        self.assertEqual(tuple(panel), (198, 198, 198))
        self.assertEqual(sorted(tuple(rgb) for _, rgb in recesses), [(33, 33, 33), (33, 33, 33)])
        painted = np.zeros((256, 256, 4), np.uint8)
        painted[..., 3] = 255
        painted[..., :3] = (205, 150, 90)
        for band in (np.s_[:20, :], np.s_[-20:, :], np.s_[:, :20], np.s_[:, -20:]):
            painted[band][..., :3] = (190, 100, 60)
        painted[18:20, 18:238, :3] = painted[236:238, 18:238, :3] = 30
        painted[18:238, 18:20, :3] = painted[18:238, 236:238, :3] = 30
        pieces = guides.panel_pieces(Image.fromarray(painted), texel=4)
        socket = Image.new("RGBA", (72, 72), (120, 80, 50, 255))
        built = np.asarray(guides.compose_screen(Image.fromarray(game), pieces, 64, socket)).astype(int)
        self.assertLess(built[60:200, 60:150, :3].max(), 90)  # sunken walnut, darker than the socket it comes from
        self.assertGreater(built[340:380, 240:380, 0].mean(), 150)  # the light panel stays the board

    def test_widgets_are_one_surface_with_clear_cut_corners(self):
        # The owner saw the seam where a button's painted caps met its repeating middle, and the matte painted round
        # its cut corners (Dec 26): the caps take the middle's background, keep their frame and rivets, and the
        # corners and ends outside the outline are clear.
        import numpy as np
        t, rng = 8, np.random.default_rng(3)
        w, h = 200 * t, 20 * t
        ys, xs = np.mgrid[0:h, 0:w]
        u = np.minimum(xs + .5, w - xs - .5) / t
        v = np.minimum(ys + .5, h - ys - .5) / t
        inside = np.minimum(u - 0.65, (u + v - 4) / np.sqrt(2))
        img = np.zeros((h, w, 3), np.float64)
        img[:] = (120, 80, 40)  # the matte
        img[inside >= 0] = (190, 110, 60)  # the frame
        img[(inside >= 0) & (inside < 0.25)] = 10  # its outline
        middle = (inside >= 4.2) & (v >= 3.75)
        img[middle & (u < 14)] = (30, 160, 120)  # verdigris painted on the caps
        img[middle & (u >= 14)] = (200, 100, 50)
        img[middle & (u >= 14)] += rng.integers(-6, 6, (int((middle & (u >= 14)).sum()), 1))
        for cx in (9.25, 200 - 9.25):
            d = np.hypot(xs / t - cx, ys / t - 10)
            img[d < 3.2] = 10
            img[d < 2.7] = 240
        master = Image.fromarray(img.astype(np.uint8), "RGB")
        outline = guides.widget_outline(master, 200)
        self.assertTrue(all(abs(c - 4) < 0.35 for c in outline["chamfer"].values()), outline)
        self.assertTrue(all(abs(i - 0.65) < 0.2 for i in outline["inset"].values()), outline)
        rivets = guides.find_rivets(master, 200, 14, 14)
        self.assertTrue(all(abs(r[0] - 9.25) < 0.6 and abs(r[1] - 10) < 0.6 and abs(r[2] - 3) < 0.6 for r in rivets),
                        rivets)
        edition = master.resize((800, 80), Image.LANCZOS)
        built = np.asarray(guides.assemble_widget(edition, 56, 56, 4, outline, rivets)).astype(int)
        self.assertTrue((built[0, :12, 3] == 0).all() and (built[79, -12:, 3] == 0).all())  # the cut corners
        self.assertTrue((built[30:50, :2, 3] == 0).all() and (built[30:50, -2:, 3] == 0).all())  # the ends' matte
        self.assertTrue((built[4:76, 20:780, 3] == 255).all())
        cap = built[16:24, 50:54, :3].mean(axis=(0, 1))
        self.assertTrue(abs(cap - (200, 100, 50)).max() < 25, cap)  # the cap has the middle's background
        self.assertGreater(built[40, 37, :3].mean(), 180)  # and keeps its rivet
        lit = np.asarray(guides.lit_widget(Image.fromarray(built.astype(np.uint8), "RGBA"), 4)).astype(int)
        self.assertTrue((lit[40, 3:5, :3] == (255, 236, 196)).all())  # lit along the outline
        self.assertTrue((lit[0, :12, 3] == 0).all())  # the corners stay clear

    def test_a_nose_painted_over_two_faces_moves_onto_the_front(self):
        import numpy as np
        fur = np.full((256, 256, 4), (150, 90, 50, 255), np.uint8)
        fur[124:136, 30:42] = 20  # nostrils centred on the line between the muzzle's front (x 5-9) and side (9-14)
        out = np.asarray(guides.move_face(Image.fromarray(fur), (64, 64), (5, 30, 14, 35), (5, 30, 9, 35),
                                          ((0, 30, 5, 35), (9, 30, 14, 35)))).astype(int)
        front, side = out[120:140, 20:36, :3], out[120:140, 36:56, :3]
        self.assertLess(front.mean(axis=-1).min(), 40)  # the nose is on the front face
        self.assertGreater(side.mean(axis=-1).min(), 80)  # and the side is plain fur
        self.assertTrue((out[:120] == fur[:120]).all())  # nothing else moves

    def test_a_keyed_glow_moves_only_the_ore_and_a_soft_glow_wraps(self):
        import numpy as np
        from art import canvas_guides, tiling
        rng = np.random.default_rng(6)
        stone = rng.integers(150, 210, (32, 32, 1)).repeat(3, axis=2)  # light grey stone with bright highlights
        stone[8:12, 8:12] = (200, 40, 35)  # a redstone gem, darker than the stone's highlights
        stone[20:23, 24:28] = (190, 35, 30)
        frames = canvas_guides.glow_frames(Image.fromarray(stone.astype(np.uint8)), "test:block/ore", frames=8,
                                           key=(220, 30, 30), lo=80, hi=99, groups=85, min_group=4, amplitude=0.2,
                                           hot=(255, 130, 100))
        stack = np.stack([np.asarray(f.convert("RGB")).astype(int) for f in frames])
        moving = (stack.max(0) - stack.min(0)).max(-1) > 0
        self.assertTrue(moving[8:12, 8:12].any() and moving[20:23, 24:28].any())  # the gems shimmer
        moving[8:12, 8:12] = moving[20:23, 24:28] = False
        self.assertFalse(moving.any())  # the grey stone, highlights and all, stays still
        pits = rng.integers(120, 170, (32, 32, 3))
        pits[4:8, 4:8], pits[0:3, 29:32] = 30, 30  # dark pits, one across the wrap
        soul = canvas_guides.glow_frames(Image.fromarray(pits.astype(np.uint8)), "test:block/soul", frames=8,
                                         key="dark", lo=75, hi=99, groups=88, min_group=4, amplitude=0.22, rise=1.0,
                                         glow=(35, 145, 165), soften=0.045)
        a = np.stack([np.asarray(f.convert("RGB")).astype(int) for f in soul])
        self.assertGreater((a[..., 2] - pits[..., 2]).max(), 10)  # a teal light rises in the pits
        self.assertTrue((a >= pits).all())  # it only adds light
        for frame in a:  # and the softened light wraps with the tile: no step across the join beyond its own
            added = (frame - pits).sum(-1)
            for lines in (added, added.T):
                self.assertLessEqual(np.abs(lines[:, 0] - lines[:, -1]).max(), np.abs(np.diff(lines, axis=1)).max() + 1)

    def test_a_sway_stirs_the_blades_but_not_the_field_from_afar(self):
        import numpy as np
        from art import canvas_guides, tiling
        rng = np.random.default_rng(7)
        still = Image.fromarray(rng.integers(90, 200, (32, 32, 1)).repeat(3, axis=2).astype(np.uint8))
        frames = canvas_guides.sway_frames(still, "test:block/grass", frames=8)
        base = np.asarray(still).astype(float)
        far = np.asarray(still.resize((2, 2), Image.BOX)).astype(float)
        moved = 0.0
        for frame in frames:
            a = np.asarray(frame).astype(int)
            self.assertEqual(np.ptp(a, axis=-1).max(), 0)  # grey stays grey, for the biome tint
            self.assertLessEqual(np.abs(np.asarray(frame.resize((2, 2), Image.BOX)).astype(float) - far).max(), 2)
            moved = max(moved, float(np.abs(a - base).mean()))
            self.assertEqual(tiling.seam_report(frame)["result"], "pass")
        self.assertGreater(moved, 3)  # up close the blades do stir

    def test_a_rolling_band_wraps_with_the_tile_and_moves(self):
        import numpy as np
        from art import canvas_guides, tiling
        still = Image.new("RGB", (32, 32), (200, 150, 60))
        frames = canvas_guides.glow_frames(still, "test:block/band", frames=8, amplitude=0.0, band=0.12, gain=0.8,
                                           spill=1.0, hot=(255, 240, 185), dim=(214, 120, 30), wobble=0.04)
        for frame in frames:  # a flat face carries only the band, so its own seams are the band's
            self.assertEqual(tiling.seam_report(frame.convert("RGB"))["result"], "pass")
        a, b = (np.asarray(f.convert("RGB")).astype(int) for f in frames[:2])
        self.assertGreater(np.abs(a - b).mean(), 2)  # the band moves frame to frame
        self.assertGreater(np.abs(a - np.asarray(still)).max(), 40)  # and is strong enough to see

    def test_a_kept_box_holds_the_games_alpha_in_a_painted_cutout(self):
        import numpy as np
        from art import canvas_guides
        game = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        for x in range(2, 14):
            for y in range(2, 14):
                if not (6 <= x < 9 and 6 <= y < 8):  # a 3x2 hole, like the horse's muzzle side
                    game.putpixel((x, y), (220, 215, 200, 255))
        solid = np.asarray(game.getchannel("A").resize((128, 128), Image.NEAREST)) > 0
        rgb = np.where(solid[..., None], 225.0, np.array([150.0, 120.0, 160.0]))
        rgb[48:64, 48:50] = (90, 50, 30)  # the painting closes part of the hole (under the guard) with a dark recess
        rng = np.random.default_rng(5)
        rgb = rgb + np.where(solid, rng.normal(0, 14, solid.shape), 0)[..., None]
        rgb[48:64, 48:50] += rng.normal(0, 14, (16, 2, 1))
        master = Image.fromarray(np.clip(rgb, 0, 255).astype(np.uint8), "RGB")
        hole = np.zeros_like(solid)
        hole[48:64, 48:72] = True  # the 3x2 hole at the master's size (8 px a texel)
        cut = canvas_guides.painted_cutout(master, game)
        kept = canvas_guides.painted_cutout(master, game, keep=[(5, 5, 10, 9)])
        self.assertTrue(cut[hole].any())  # without KEEP the recess closes part of the hole
        self.assertFalse(kept[hole].any())  # with it the hole is the game's
        self.assertTrue((kept[:40] == cut[:40]).all())  # and nothing outside the box moves

    def test_adopted_cutouts_are_cut_from_the_painting_without_the_pilot_flag(self):
        import numpy as np
        game = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        for x in range(4, 12):
            for y in range(4, 12):
                game.putpixel((x, y), (200, 180, 140, 255))
        rng = np.random.default_rng(3)
        rgb = np.clip(np.array([200, 180, 140]) + rng.normal(0, 25, (128, 128, 3)), 0, 255)
        alpha = np.asarray(game.getchannel("A").resize((128, 128), Image.NEAREST))
        master = Image.fromarray(np.dstack([rgb, alpha]).astype(np.uint8), "RGBA")
        record = {"alpha": True, "wrap": False}
        saved = dict(copper_canvas.CUTOUT)
        try:
            copper_canvas.CUTOUT.update(on=False, report={})
            copper_canvas.edition(master, record, 64, game, "create:item/wheat_flour")
            copper_canvas.edition(master, record, 64, game, "minecraft:block/fire_0")
            self.assertIn("create:item/wheat_flour", copper_canvas.CUTOUT["report"])  # adopted: always on
            self.assertNotIn("minecraft:block/fire_0", copper_canvas.CUTOUT["report"])  # pilot only: needs the flag
            copper_canvas.CUTOUT.update(on=True)
            copper_canvas.edition(master, record, 64, game, "minecraft:block/fire_0")
            self.assertIn("minecraft:block/fire_0", copper_canvas.CUTOUT["report"])
        finally:
            copper_canvas.CUTOUT.clear()
            copper_canvas.CUTOUT.update(saved)

    def test_a_grey_overlay_is_packed_grey(self):
        self.assertIn("minecraft:block/water_overlay", copper_canvas.GREY_OVERLAYS)
        self.assertIn("minecraft:block/destroy_stage_9", copper_canvas.GREY_OVERLAYS)
        game = Image.new("RGBA", (16, 16), (90, 180, 70, 255))
        olive = Image.new("RGB", (64, 64), (120, 120, 90))
        fixed = copper_canvas.colour_fixed("minecraft:block/slime_block", olive, game).convert("RGB").getpixel((5, 5))
        self.assertGreater(fixed[1], fixed[0] + 40)  # landed on the game's green

    def test_only_a_cut_out_on_a_flat_card_is_painted_as_a_sprite(self):
        from art import catalog
        from PIL import Image

        def shape(box):
            image = Image.new("RGBA", (16, 16))
            image.paste((90, 160, 60, 255), box)
            return image

        class Uses:
            def __init__(self, found):
                self.found = found

            def uses(self, namespace):
                return self.found

        stalks = Image.new("RGBA", (16, 16))
        for x in (2, 6, 10, 13):
            stalks.paste((200, 170, 60, 255), (x, 3, x + 1, 16))
        crop = Uses({"a:block/crop": [("part", "north", [0, 0, 16, 16])], "a:block/stem": [("part", "north", [0, 0, 16, 4])]})
        self.assertTrue(catalog.sprite_shaped("a:block/crop", stalks, crop))
        self.assertTrue(catalog.sprite_shaped("a:block/stem", stalks, crop))  # a growing stem shows a full-width strip
        pod = Uses({"a:block/pod": [("part", "north", [0, 0, 4, 4]), ("part", "up", [11, 4, 15, 9])]})
        self.assertFalse(catalog.sprite_shaped("a:block/pod", stalks, pod))  # a model's layout, mapped in pieces
        self.assertFalse(catalog.sprite_shaped("a:block/head", shape((3, 3, 13, 13)), Uses({})))  # a solid face
        self.assertFalse(catalog.sprite_shaped("a:block/clear", Image.new("RGBA", (16, 16)), Uses({})))
        self.assertFalse(catalog.sprite_shaped(sorted(catalog.NOT_SPRITES)[0], stalks, Uses({})))

    def test_catalogue_reads_variant_words_from_names(self):
        from art import catalog
        self.assertEqual(catalog.variant("minecraft:block/light_blue_wool"), ("dye", "minecraft:block/#_wool", "light_blue"))
        self.assertEqual(catalog.variant("minecraft:block/dark_oak_planks"), ("wood", "minecraft:block/#_planks", "dark_oak"))
        self.assertEqual(catalog.variant("minecraft:block/weathered_cut_copper"), ("copper", "minecraft:block/cut_copper", "weathered"))
        self.assertEqual(catalog.variant("create:block/palettes/stone_types/cut/scoria_cut")[2], "scoria")
        self.assertIsNone(catalog.variant("minecraft:block/diorite"))  # the game's own stones are painted each
        self.assertIsNone(catalog.variant("minecraft:block/blackstone"))

    def test_paint_plans_route_families_to_individual_or_sheets_of_nine(self):
        from art import catalog
        class FakeArt:
            records = {"a:block/bricks": "architecture.masonry", "a:block/m": "machinery.create"}
            def record(self, asset):
                return {"family": self.records[asset]} if asset in self.records else None
            def entries(self, asset):
                if asset == "a:block/bricks":
                    return [{"target": "a:block/bricks", "kind": "guided", "object": asset}]
                return [{"target": f"a:block/m_{n}", "kind": "guided", "object": asset} for n in range(11)]
        images = {f"a:block/m_{n}": texture() for n in range(11)}
        images["a:block/m_10"] = Image.new("RGBA", (16, 32))  # not square: painted alone
        images["a:block/bricks"] = texture()
        sources = FakeSources(images)
        plans = self.root / "plans"
        plans.mkdir()
        (plans / "a-block.json").write_text(json.dumps({"jobs": [
            {"object": "a:block/bricks"}, {"object": "a:block/m"}, {"object": "a:block/unknown"},
            {"target": "a:block/red", "kind": "recolor", "from": "a:block/white"}]}), encoding="utf-8")
        summary = catalog.production([plans / "a-block.json"], self.root / "paint", FakeArt(), sources)
        self.assertEqual(summary["a-block"], (2, 10, 1))
        plan = json.loads((self.root / "paint/a-block.json").read_text(encoding="utf-8"))
        self.assertEqual(plan["undescribed"], ["a:block/unknown"])
        sheets = [job.get("sheet") for job in plan["jobs"]]
        self.assertEqual(sheets.count("a-block-machinery.create-guided-001"), 9)
        self.assertEqual(sheets.count("a-block-machinery.create-guided-002"), 1)
        self.assertEqual({j["target"] for j in plan["jobs"] if "sheet" not in j and j["kind"] != "recolor"},
                         {"a:block/bricks", "a:block/m_10"})
        self.assertEqual(plan["jobs"][-1]["kind"], "recolor")
        self.assertEqual(next(j for j in plan["jobs"] if j.get("sheet"))["canvas"], "2048x2048")

    def test_item_textures_a_model_draws_are_painted_as_sheets_not_icons(self):
        from art import catalog
        class FakeArt:
            def record(self, asset):
                return {"family": "items.tools"}
            def entries(self, asset):
                entry = {"target": asset, "kind": "silhouette", "object": asset}
                return [dict(entry, individual=True) if asset == "a:item/apple" else entry]
        sources = FakeSources({"a:item/wrench": texture(), "a:item/apple": texture()}, drawn={"a:item/wrench"})
        plans = self.root / "plans"
        plans.mkdir()
        (plans / "a-item.json").write_text(json.dumps({"jobs": [{"object": "a:item/wrench"}, {"object": "a:item/apple"}]}),
                                           encoding="utf-8")
        catalog.production([plans / "a-item.json"], self.root / "paint", FakeArt(), sources)
        kinds = {j["target"]: j["kind"] for j in json.loads((self.root / "paint/a-item.json").read_text(encoding="utf-8"))["jobs"]}
        self.assertEqual(kinds, {"a:item/wrench": "guided", "a:item/apple": "silhouette"})
        jobs = json.loads((self.root / "paint/a-item.json").read_text(encoding="utf-8"))["jobs"]
        self.assertNotIn("sheet", next(j for j in jobs if j["target"] == "a:item/apple"))  # marked individual

    def test_sheet_layouts_fit_square_cells_to_the_canvas(self):
        nine = copper_canvas.sheet_layout({"grid": "3x3", "canvas": "1024x1024"})
        self.assertEqual((nine["cell"], nine["inset"]), (341, 11))
        self.assertEqual(copper_canvas.cell_box(8, nine), (693, 693, 1012, 1012))
        self.assertEqual(copper_canvas.cell_box(3), (16, 528, 496, 1008))  # default: 3x2 cells of 512
        entries = [dict(e, grid="2x2", canvas="1024x1024") for e in self.sheet_entries()]
        job, _ = copper_canvas.build_sheet("s1", entries, self.library, self.sources, self.words)
        self.assertEqual(job.size, "1024x1024")
        self.assertIn("2 columns by 2 rows", job.prompt)
        with self.assertRaises(ValueError):
            copper_canvas.build_sheet("s1", entries * 2, self.library, self.sources, self.words)

    def test_a_replaced_style_reference_repaints_its_cells_and_refinish_finds_each_cells_job(self):
        entries = self.sheet_entries()
        job, info = copper_canvas.build_sheet("s1", entries, self.library, self.sources, self.words)
        for entry, (_, _, digest, reference) in zip(entries, info):
            self.library.save_master(entry["target"], Image.new("RGB", (8, 8)),
                                     {"sheet": "s1", "cell_sha256": digest, "reference_sha256": reference,
                                      "job": job.name(), "cell": entries.index(entry) + 1,
                                      "crop": list(copper_canvas.cell_box(entries.index(entry),
                                                                          copper_canvas.sheet_layout(entries[0]))),
                                      "canvas": job.size})
        self.assertEqual(copper_canvas.prepare("s1", entries, self.library, self.sources, self.words, None,
                                               repaint=True), (None, None))
        (self.library.root / "jobs" / job.name()).mkdir(parents=True, exist_ok=True)
        (self.library.root / "jobs" / job.name() / "request.json").write_text(json.dumps(job.record()), encoding="utf-8")
        found, notes = copper_canvas.painted_units("s1", entries, self.library, self.sources, self.words, None)
        self.assertEqual(([j.name() for j, _ in found], notes), ([job.name()], []))
        self.assertEqual(found[0][0].prompt, job.prompt)
        # One cell repainted alone: refinish finds that request for it and the sheet for the others.
        alone, _ = copper_canvas.alone("s1", entries[2], info[2][2], info[2][3], self.library, self.sources,
                                       self.words, None)
        self.library.save_master("a:item/gear", Image.new("RGB", (8, 8)),
                                 {"sheet": "s1", "cell_sha256": info[2][2], "reference_sha256": info[2][3],
                                  "job": alone.name()})
        (self.library.root / "jobs" / alone.name()).mkdir(parents=True, exist_ok=True)
        (self.library.root / "jobs" / alone.name() / "request.json").write_text(json.dumps(alone.record()),
                                                                                encoding="utf-8")
        found, notes = copper_canvas.painted_units("s1", entries, self.library, self.sources, self.words, None)
        self.assertEqual(sorted(j.name() for j, _ in found), sorted([job.name(), alone.name()]))
        sheet_png = canvas.png(Image.new("RGB", tuple(int(v) for v in job.size.split("x")), (90, 60, 30)))
        finished = next(f for j, f in found if j.name() == job.name())(sheet_png)
        self.assertEqual([r for _, r, _, _ in finished][0]["cell_sha256"], info[0][2])  # cut at its recorded crop
        reference = self.library.root / self.words["reference_image"]
        if reference.is_file():  # the same path, new pixels: every cell is out of date
            Image.new("RGB", (4, 4), (9, 9, 9)).save(reference)
            redo, _ = copper_canvas.prepare("s1", entries, self.library, self.sources, self.words, None, repaint=True)
            self.assertEqual(redo.size, job.size)

    def test_only_changed_cells_of_a_sheet_are_repainted(self):
        entries = self.sheet_entries()
        job, info = copper_canvas.build_sheet("s1", entries, self.library, self.sources, self.words)
        for entry, (_, _, digest, reference) in zip(entries[:2], info[:2]):
            self.library.save_master(entry["target"], Image.new("RGB", (8, 8)),
                                     {"sheet": "s1", "cell_sha256": digest, "reference_sha256": reference})
        single, _ = copper_canvas.prepare("s1", entries, self.library, self.sources, self.words, None, repaint=True)
        self.assertEqual(single.size, "1024x1024")  # the one changed cell, alone
        self.assertEqual(single.tags["target"], "a:item/gear")
        self.library.save_master("a:item/gear", Image.new("RGB", (8, 8)),
                                 {"sheet": "s1", "cell_sha256": info[2][2], "reference_sha256": info[2][3]})
        self.assertEqual(copper_canvas.prepare("s1", entries, self.library, self.sources, self.words, None,
                                               repaint=True), (None, None))
        entries[0]["brief"] = "a brass cog"  # new words: that cell and the other changed one repaint as a sheet
        entries[2]["brief"] = "a brass gear"
        smaller, _ = copper_canvas.prepare("s1", entries, self.library, self.sources, self.words, None, repaint=True)
        self.assertEqual(smaller.tags["targets"], ["a:item/cog", "a:item/gear"])


class AlternatesTest(unittest.TestCase):
    def test_match_mean_brings_an_alternative_to_the_original_brightness(self):
        from PIL import Image
        bright = Image.new("RGBA", (4, 4), (132, 120, 110, 255))
        original = Image.new("RGBA", (4, 4), (110, 120, 132, 255))
        self.assertEqual(copper_canvas.match_mean(bright, original).getpixel((1, 1)), (110, 120, 132, 255))

    def test_a_single_model_variant_becomes_a_weighted_choice_with_copied_models(self):
        state = {"variants": {"": {"model": "minecraft:block/stone_bricks"}}}
        models = {"minecraft:block/stone_bricks": {"parent": "minecraft:block/cube_all",
                                                    "textures": {"all": "minecraft:block/stone_bricks"}}}
        new, made = copper_canvas.alternate_states(state, models, "minecraft:block/stone_bricks",
                                                   [("minecraft:block/stone_bricks_alt1", 3), ("minecraft:block/stone_bricks_alt2", 2)], 6)
        self.assertEqual(new["variants"][""], [{"model": "minecraft:block/stone_bricks", "weight": 6},
                                               {"model": "minecraft:block/stone_bricks_alt1", "weight": 3},
                                               {"model": "minecraft:block/stone_bricks_alt2", "weight": 2}])
        self.assertEqual(made["minecraft:block/stone_bricks_alt2"],
                         {"parent": "minecraft:block/cube_all", "textures": {"all": "minecraft:block/stone_bricks_alt2"}})

    def test_rotations_are_kept_and_other_models_and_weighted_states_are_left(self):
        state = {"variants": {"axis=x": {"model": "block/log", "x": 90, "y": 90}, "axis=y": {"model": "block/other"},
                              "axis=z": [{"model": "block/log"}, {"model": "block/log", "y": 180}]}}
        models = {"minecraft:block/log": {"textures": {"side": "block/log"}}, "minecraft:block/other": {"textures": {"all": "block/x"}}}
        new, made = copper_canvas.alternate_states(state, models, "minecraft:block/log", [("minecraft:block/log_b", 1)], 4)
        self.assertEqual(new["variants"]["axis=x"][1], {"model": "minecraft:block/log_b", "x": 90, "y": 90, "weight": 1})
        self.assertEqual(new["variants"]["axis=y"], {"model": "block/other"})
        self.assertEqual(new["variants"]["axis=z"], state["variants"]["axis=z"])
        self.assertEqual(list(made), ["minecraft:block/log_b"])


class VarietyTest(unittest.TestCase):
    """Alternatives any neighbour can sit beside (#579): the outer edge stays the original's, the inside changes."""

    @staticmethod
    def stones(seed, size=64):
        from PIL import ImageFilter
        rng = __import__("numpy").random.default_rng(seed)
        noise = Image.fromarray((rng.random((size, size, 3)) * 255).astype("uint8"), "RGB")
        return noise.filter(ImageFilter.GaussianBlur(2)).convert("RGBA")

    def test_every_alternative_keeps_the_original_edge_and_changes_the_inside(self):
        import numpy as np
        from art import variety
        original, other = self.stones(1), self.stones(2)
        image, share = variety.alternative(original, other, (0.25, 0.5))
        a, b, o = np.asarray(original), np.asarray(image), np.asarray(variety.roll(other, (0.25, 0.5)))
        keep, zone = variety.bands(64)
        self.assertEqual((keep, zone), (2, 16))
        # so any two alternatives meet exactly as the original meets itself
        self.assertTrue((b[:keep] == a[:keep]).all() and (b[-keep:] == a[-keep:]).all())
        self.assertTrue((b[:, :keep] == a[:, :keep]).all() and (b[:, -keep:] == a[:, -keep:]).all())
        inside = slice(zone, 64 - zone)
        self.assertTrue((b[inside, inside] == o[inside, inside]).all())
        self.assertLess(share, 0.5)

    def test_shifts_stay_apart_and_away_from_no_shift(self):
        from art import variety
        original = self.stones(3)
        found = variety.shifts(original, original, 3, away=0.3, avoid=((0, 0),))
        self.assertEqual(len(found), 3)
        wrap = lambda d: min(d % 1, 1 - d % 1)
        for n, (x, y) in enumerate(found):
            for px, py in [(0, 0)] + found[:n]:
                self.assertGreaterEqual((wrap(x - px) ** 2 + wrap(y - py) ** 2) ** 0.5, 0.3 - 1e-9)

    def test_a_wall_of_one_picture_repeats_fully_and_alternatives_lower_it(self):
        from art import variety
        original = self.stones(4)
        same, _ = variety.wall([original], [1], 6, 1)
        self.assertAlmostEqual(variety.repeat_score(same, 64), 1.0, places=6)
        tiles = [original] + [variety.alternative(original, original, s)[0]
                              for s in variety.shifts(original, original, 3, away=0.3, avoid=((0, 0),))]
        varied, _ = variety.wall(tiles, [2, 1, 1, 1], 6, 1)
        self.assertLess(variety.repeat_score(varied, 64), 0.8)

    def test_the_main_pack_leaves_out_alternatives_and_the_paintings_they_are_cut_from(self):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "alternates.json"
            path.write_text(json.dumps({"_about": "", "minecraft:block/cobblestone": {
                "block": "minecraft:cobblestone", "edges": "shared", "alternates": [
                    {"name": "minecraft:block/cobblestone_alt1", "from": "minecraft:block/cobblestone"},
                    {"name": "minecraft:block/cobblestone_alt2", "from": "minecraft:block/cobblestone_earlier"}]}}))
            self.assertEqual(copper_canvas.alternate_names(path), {
                "minecraft:block/cobblestone_alt1", "minecraft:block/cobblestone_alt2",
                "minecraft:block/cobblestone_earlier"})

    def test_a_layered_face_takes_one_alternative_per_alternative_beneath_it(self):
        spec = {"_about": "",
                "minecraft:block/mossy_cobblestone": {"block": "minecraft:mossy_cobblestone",
                                                      "over": "minecraft:block/cobblestone"},
                "minecraft:block/cobblestone": {"block": "minecraft:cobblestone", "weight": 2, "alternates": [
                    {"name": "minecraft:block/cobblestone_alt1", "weight": 1},
                    {"name": "minecraft:block/cobblestone_alt2", "weight": 3}]}}
        entries = copper_canvas.alternate_entries(spec)
        self.assertEqual([texture for texture, _ in entries],
                         ["minecraft:block/cobblestone", "minecraft:block/mossy_cobblestone"])  # beneath first
        mossy = entries[1][1]
        self.assertEqual(mossy["weight"], 2)
        self.assertEqual(mossy["alternates"], [
            {"name": "minecraft:block/mossy_cobblestone_alt1", "weight": 1, "under": "minecraft:block/cobblestone_alt1"},
            {"name": "minecraft:block/mossy_cobblestone_alt2", "weight": 3, "under": "minecraft:block/cobblestone_alt2"}])
        spec["minecraft:block/cobblestone"]["alternates"][0]["name"] = "minecraft:block/other_alt1"
        with self.assertRaises(ValueError):
            copper_canvas.alternate_entries(spec)
        # The repository's own file: every 'over' names a texture listed there, with the layer graph's base.
        real = json.loads(copper_canvas.ALTERNATES.read_text(encoding="utf-8"))
        layers = copper_canvas.layer_graph()
        for texture, entry in copper_canvas.alternate_entries(real):
            if "over" in entry:
                self.assertEqual(layers[texture]["base"], entry["over"], texture)


class MetadataTest(unittest.TestCase):
    class FakeSources:
        def __init__(self, meta):
            self.meta = meta
            self.index = {copper_canvas.Sources.entry(r, suffix=".png.mcmeta") for r in meta}

        def read(self, resource, suffix=""):
            return self.meta.get(resource)

    def test_only_an_animation_section_is_animation_and_other_metadata_is_copied(self):
        import tempfile
        sources = self.FakeSources({"minecraft:entity/villager/profession/farmer": b'{"villager": {"hat": "full"}}',
                                    "minecraft:block/magma": b'{"animation": {"frametime": 8}}'})
        self.assertFalse(copper_canvas.animated("minecraft:entity/villager/profession/farmer", sources))
        self.assertTrue(copper_canvas.animated("minecraft:block/magma", sources))
        self.assertFalse(copper_canvas.animated("minecraft:block/stone", sources))
        with tempfile.TemporaryDirectory() as folder:
            out = Path(folder)
            self.assertTrue(copper_canvas.copy_meta("minecraft:entity/villager/profession/farmer", sources, out))
            self.assertFalse(copper_canvas.copy_meta("minecraft:block/magma", sources, out))
            written = out / "assets/minecraft/textures/entity/villager/profession/farmer.png.mcmeta"
            self.assertEqual(written.read_bytes(), b'{"villager": {"hat": "full"}}')


class PaintWavesTest(unittest.TestCase):
    def test_failed_anchors_do_not_reuse_stale_masters_or_stop_unrelated_jobs(self):
        entries = [{"target": "t:grandchild", "kind": "guided", "anchors": ["t:child"]},
                {"target": "t:child", "kind": "guided", "anchors": ["t:base"]},
                {"target": "t:overlay", "kind": "overlay", "base": "t:base"},
                {"target": "t:mixed", "kind": "guided", "anchors": ["t:base", "t:other"]},
                {"target": "t:base", "kind": "guided"},
                {"target": "t:other", "kind": "guided"},
                {"target": "t:independent", "kind": "guided", "anchors": ["t:other"]}]
        for failure in ("request", "finish", "cached"):
            with self.subTest(failure=failure), tempfile.TemporaryDirectory() as folder:
                jobs = [dict(entry) for entry in entries]
                library = canvas.Library(folder)
                for entry in jobs:
                    library.save_master(entry["target"], texture(), {"job": "older"})
                plan = library.root / "plan.json"
                if failure != "request":  # a sheet's label differs from the resource the child needs
                    jobs[4]["sheet"] = "base sheet"
                    jobs.append({"target": "t:companion", "kind": "guided", "sheet": "base sheet"})
                plan.write_text(json.dumps({"jobs": jobs}))
                prepared, sent = [], []

                def prepare(name, group, *args, **kw):
                    label = name or group[0]["target"]
                    prepared.append(label)

                    def finish(data):
                        if label == "base sheet":
                            raise ValueError("bad response")
                        return []
                    return canvas.Job(prompt=label), finish

                def paint(job):
                    sent.append(job.prompt)
                    if job.prompt == "t:base":
                        raise RuntimeError("failed request")
                    return b"painted", True

                def saved(job):
                    return b"cached" if failure == "cached" and job.prompt == "base sheet" else None

                with mock.patch.object(canvas, "Library", return_value=library), \
                        mock.patch.object(copper_canvas, "Sources", return_value=FakeSources({})), \
                        mock.patch.object(copper_canvas, "prepare", side_effect=prepare), \
                        mock.patch.object(library, "raw", side_effect=saved), \
                        mock.patch.object(library, "paint", side_effect=paint), contextlib.redirect_stdout(io.StringIO()) as out:
                    self.assertEqual(copper_canvas.main(["paint", str(plan), "--max-requests", "10"]), 1)
                base = "t:base" if failure == "request" else "base sheet"
                self.assertEqual(prepared, [base, "t:other", "t:independent"])
                self.assertEqual(sent, ([] if failure == "cached" else [base]) + ["t:other", "t:independent"])
                self.assertIn("failed t:grandchild: its anchor t:child failed", out.getvalue())

    def test_an_overlay_can_wait_for_a_first_time_base(self):
        with tempfile.TemporaryDirectory() as folder:
            library = canvas.Library(folder)
            child = {"target": "t:layer", "kind": "overlay", "base": "t:base"}
            source = FakeSources({})
            with contextlib.redirect_stdout(io.StringIO()):
                self.assertFalse(copper_canvas.paintable(child, library, source))
                self.assertTrue(copper_canvas.paintable(child, library, source, {"t:base"}))

    def test_trial_with_in_run_dependencies_stops_before_spending(self):
        with tempfile.TemporaryDirectory() as folder:
            library = canvas.Library(folder)
            library.save_master("t:base", texture(), {"job": "old"})
            plan = library.root / "plan.json"
            trial = library.root / "trial"
            with mock.patch.object(canvas, "Library", return_value=library), \
                    mock.patch.object(copper_canvas, "Sources", return_value=FakeSources({})), \
                    mock.patch.object(copper_canvas, "prepare") as prepare, \
                    mock.patch.object(library, "paint") as request, contextlib.redirect_stdout(io.StringIO()):
                for linked in ({"kind": "guided", "anchors": ["t:base"]}, {"kind": "overlay", "base": "t:base"}):
                    plan.write_text(json.dumps({"jobs": [{"target": "t:base", "kind": "guided"},
                                                          dict(linked, target="t:child")]}))
                    with self.assertRaisesRegex(SystemExit, "Trial --out.*t:base"):
                        copper_canvas.main(["paint", str(plan), "--out", str(trial)])
                prepare.assert_not_called()
                request.assert_not_called()
                self.assertFalse(trial.exists())

    def test_panorama_trial_keeps_the_wrapped_source_private_until_explicit_finish(self):
        with tempfile.TemporaryDirectory() as folder:
            library = canvas.Library(folder)
            target, sidecar = "t:panorama_0", "t:panorama_0_equirectangular"
            old = library.save_master(sidecar, texture(), {"kind": "panorama-source"})
            before = old.read_bytes(), old.with_suffix(".json").read_bytes()
            plan, trial = library.root / "plan.json", library.root / "trial"
            plan.write_text(json.dumps({"jobs": [{"kind": "panorama", "target": target}]}))
            job = canvas.Job(prompt="panorama")
            data = canvas.png(texture(32))
            faces = [texture(16, seed=i) for i in range(6)]
            with mock.patch.object(canvas, "Library", return_value=library), \
                    mock.patch.object(copper_canvas, "Sources", return_value=FakeSources({})), \
                    mock.patch.object(copper_canvas, "build", return_value=(job, None, False)), \
                    mock.patch.object(guides, "cube_faces", return_value=faces), \
                    mock.patch.object(library, "raw", return_value=data), \
                    mock.patch.object(library, "paint") as request, contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual(copper_canvas.main(["paint", str(plan), "--out", str(trial)]), 0)
                self.assertEqual((old.read_bytes(), old.with_suffix(".json").read_bytes()), before)
                self.assertFalse((library.root / "history").exists())
                self.assertFalse(library.master_path(target).exists())
                self.assertEqual(len(list(trial.rglob("*.png"))), 7)
                self.assertEqual(copper_canvas.main(["finish", str(plan)]), 0)
                request.assert_not_called()
            for resource in [sidecar] + [f"t:panorama_{i}" for i in range(6)]:
                path = library.master_path(resource)
                with Image.open(path) as actual, Image.open(trial / "single/t" / path.name) as tested:
                    self.assertEqual(actual.tobytes(), tested.tobytes())
            self.assertEqual(json.loads(old.with_suffix(".json").read_text())["kind"], "panorama-source")

    def test_a_texture_waits_for_an_anchor_painted_in_the_same_run(self):
        import argparse, tempfile
        events = []

        class Job:
            def __init__(self, target):
                self.target, self.tags, self.images = target, {}, []

            def name(self):
                return self.target

        class Library:
            root = Path(".")

            def spent(self):
                return 0.0, 0

            def raw(self, job):
                return None

            def master_path(self, target):
                return Path(folder) / target.replace(":", "_")

            def paint(self, job):
                events.append(("paint", job.target))
                return b"png", True

        def prepare(name, group, *rest, **options):
            events.append(("prepare", group[0]["target"]))
            return Job(group[0]["target"]), lambda raw: []

        base = {"target": "minecraft:entity/villager/villager", "kind": "guided"}
        layer = {"target": "minecraft:entity/villager/type/snow", "kind": "guided", "anchors": [base["target"]]}
        with tempfile.TemporaryDirectory() as folder:
            plan = Path(folder) / "plan.json"
            plan.write_text('{"jobs": []}', encoding="utf-8")
            args = argparse.Namespace(plan=str(plan), only=None, dry_run=False, max_requests=5, budget=100.0, workers=4, out=None)
            with mock.patch.object(copper_canvas.canvas, "Library", Library), \
                    mock.patch.object(copper_canvas, "Sources"), mock.patch.object(copper_canvas, "Art"), \
                    mock.patch.object(copper_canvas, "style", return_value={}), \
                    mock.patch.object(copper_canvas, "register_derived"), mock.patch.object(copper_canvas, "retire_rejected"), \
                    mock.patch.object(copper_canvas, "selected", side_effect=lambda plan, only, art: plan), \
                    mock.patch.object(copper_canvas, "frame_batches", side_effect=lambda entries, sources: entries), \
                    mock.patch.object(copper_canvas, "units", return_value=[(None, [layer]), (None, [base])]), \
                    mock.patch.object(copper_canvas, "paintable", return_value=True), \
                    mock.patch.object(copper_canvas, "prepare", side_effect=prepare), \
                    mock.patch.object(copper_canvas, "keep"):
                self.assertEqual(copper_canvas.paint(args), 0)
        # The layer is prepared only after its anchor is painted, so its request carries the new painting.
        self.assertEqual(events, [("prepare", base["target"]), ("paint", base["target"]),
                                  ("prepare", layer["target"]), ("paint", layer["target"])])


    def test_an_anchor_painted_earlier_lets_the_layer_go_in_the_first_wave(self):
        import argparse, tempfile
        events = []

        class Job:
            def __init__(self, target):
                self.target, self.tags, self.images = target, {}, []

            def name(self):
                return self.target

        class Library:
            root = Path(".")

            def spent(self):
                return 0.0, 0

            def raw(self, job):
                return None

            def master_path(self, target):
                return Path(folder) / target.replace(":", "_")

            def paint(self, job):
                events.append(("paint", job.target))
                return b"png", True

        def prepare(name, group, *rest, **options):
            events.append(("prepare", group[0]["target"]))
            return Job(group[0]["target"]), lambda raw: []

        layer = {"target": "minecraft:entity/pig/pig_saddle", "kind": "guided", "anchors": ["minecraft:entity/pig/pig"]}
        with tempfile.TemporaryDirectory() as folder:
            plan = Path(folder) / "plan.json"
            plan.write_text('{"jobs": []}', encoding="utf-8")
            args = argparse.Namespace(plan=str(plan), only=None, dry_run=False, max_requests=5, budget=100.0, workers=4, out=None)
            with mock.patch.object(copper_canvas.canvas, "Library", Library), \
                    mock.patch.object(copper_canvas, "Sources"), mock.patch.object(copper_canvas, "Art"), \
                    mock.patch.object(copper_canvas, "style", return_value={}), \
                    mock.patch.object(copper_canvas, "register_derived"), mock.patch.object(copper_canvas, "retire_rejected"), \
                    mock.patch.object(copper_canvas, "selected", side_effect=lambda plan, only, art: plan), \
                    mock.patch.object(copper_canvas, "frame_batches", side_effect=lambda entries, sources: entries), \
                    mock.patch.object(copper_canvas, "units", return_value=[(None, [layer])]), \
                    mock.patch.object(copper_canvas, "paintable", return_value=True), \
                    mock.patch.object(copper_canvas, "prepare", side_effect=prepare), \
                    mock.patch.object(copper_canvas, "keep"):
                self.assertEqual(copper_canvas.paint(args), 0)
        self.assertEqual(events, [("prepare", layer["target"]), ("paint", layer["target"])])

    def test_a_chain_of_anchors_paints_one_wave_at_a_time(self):
        import argparse, tempfile
        events = []

        class Job:
            def __init__(self, target):
                self.target, self.tags, self.images = target, {}, []

            def name(self):
                return self.target

        class Library:
            root = Path(".")

            def spent(self):
                return 0.0, 0

            def raw(self, job):
                return None

            def paint(self, job):
                events.append(("paint", job.target))
                return b"png", True

            def master_path(self, target):
                return Path("missing") / target.replace(":", "_")

        def prepare(name, group, *rest, **options):
            return Job(group[0]["target"]), lambda raw: []

        chest = {"target": "minecraft:entity/chest/normal", "kind": "guided"}
        trapped = {"target": "minecraft:entity/chest/trapped", "kind": "guided", "anchors": [chest["target"]]}
        half = {"target": "minecraft:entity/chest/trapped_left", "kind": "guided", "anchors": [trapped["target"]]}
        loop_a = {"target": "a", "kind": "guided", "anchors": ["b"]}
        loop_b = {"target": "b", "kind": "guided", "anchors": ["a"]}
        with tempfile.TemporaryDirectory() as folder:
            plan = Path(folder) / "plan.json"
            plan.write_text('{"jobs": []}', encoding="utf-8")
            args = argparse.Namespace(plan=str(plan), only=None, dry_run=False, max_requests=9, budget=100.0, workers=1, out=None)
            with mock.patch.object(copper_canvas.canvas, "Library", Library), \
                    mock.patch.object(copper_canvas, "Sources"), mock.patch.object(copper_canvas, "Art"), \
                    mock.patch.object(copper_canvas, "style", return_value={}), \
                    mock.patch.object(copper_canvas, "register_derived"), mock.patch.object(copper_canvas, "retire_rejected"), \
                    mock.patch.object(copper_canvas, "selected", side_effect=lambda plan, only, art: plan), \
                    mock.patch.object(copper_canvas, "frame_batches", side_effect=lambda entries, sources: entries), \
                    mock.patch.object(copper_canvas, "units",
                                      return_value=[(None, [half]), (None, [trapped]), (None, [chest]), (None, [loop_a]),
                                                    (None, [loop_b])]), \
                    mock.patch.object(copper_canvas, "paintable", return_value=True), \
                    mock.patch.object(copper_canvas, "prepare", side_effect=prepare), \
                    mock.patch.object(copper_canvas, "keep"):
                self.assertEqual(copper_canvas.paint(args), 0)
        # Three waves down the chain; the two that anchor on each other are left, and the run still ends.
        self.assertEqual(events, [("paint", chest["target"]), ("paint", trapped["target"]), ("paint", half["target"])])

    def test_an_unpainted_anchor_blocks_a_layer_unless_this_run_paints_it(self):
        import tempfile
        layer = {"target": "minecraft:entity/pig/pig_saddle", "kind": "guided", "anchors": ["minecraft:entity/pig/pig"]}
        with tempfile.TemporaryDirectory() as folder:
            library = mock.Mock()
            library.master_path.side_effect = lambda target: Path(folder) / target.replace(":", "_")
            with mock.patch.object(copper_canvas, "animated", return_value=False):
                self.assertFalse(copper_canvas.paintable(layer, library, None))
                self.assertTrue(copper_canvas.paintable(layer, library, None, coming={"minecraft:entity/pig/pig"}))

class TwinsTest(unittest.TestCase):
    def test_twins_skip_notes_and_need_identical_game_pixels(self):
        import tempfile
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "twins.json"
            path.write_text('{"_about": "why", "minecraft:a": "minecraft:b"}', encoding="utf-8")
            self.assertEqual(copper_canvas.twins(path), {"minecraft:a": "minecraft:b"})
            self.assertEqual(copper_canvas.twins(Path(folder) / "missing.json"), {})
        one = Image.new("RGBA", (4, 4), (10, 20, 30, 255))
        self.assertTrue(copper_canvas.identical(one, one.copy()))
        other = one.copy()
        other.putpixel((1, 1), (10, 20, 31, 255))
        self.assertFalse(copper_canvas.identical(one, other))
        self.assertFalse(copper_canvas.identical(one, Image.new("RGBA", (8, 8))))


class ZipTest(unittest.TestCase):
    def test_a_preexisting_partial_is_never_touched(self):
        with tempfile.TemporaryDirectory() as folder:
            pack = Path(folder) / "pack"
            pack.mkdir()
            partial = Path(folder) / "Test.zip.partial"
            partial.write_text("previous work")
            copper_canvas.zip_pack(pack, Path(folder) / "Test.zip")
            self.assertEqual(partial.read_text(), "previous work")

    def test_nested_zip_is_refused_before_writing_any_files(self):
        with tempfile.TemporaryDirectory() as folder:
            pack = Path(folder)
            with self.assertRaisesRegex(ValueError, "outside"):
                copper_canvas.zip_pack(pack, pack / "build" / "Test.zip")
            self.assertEqual(list(pack.iterdir()), [])

    def test_a_pack_zips_with_its_metadata_at_the_root(self):
        import zipfile
        with tempfile.TemporaryDirectory() as folder:
            pack = Path(folder) / "pack"
            (pack / "assets/minecraft/textures/block").mkdir(parents=True)
            (pack / "pack.mcmeta").write_text("{}", encoding="utf-8")
            (pack / "assets/minecraft/textures/block/stone.png").write_bytes(b"png")
            made = copper_canvas.zip_pack(pack, Path(folder) / "out" / "Test.zip")
            with zipfile.ZipFile(made) as archive:
                self.assertEqual(sorted(archive.namelist()), ["assets/minecraft/textures/block/stone.png", "pack.mcmeta"])
            self.assertFalse((Path(folder) / "out" / "Test.zip.partial").exists())


class EntityPaintTest(unittest.TestCase):
    def test_dark_face_stays_dark_and_others_keep_their_paint(self):
        source = Image.new("RGBA", (8, 4), (150, 110, 60, 255))
        source.paste((10, 10, 10, 255), (4, 0, 8, 4))  # the game's black floor face
        painting = Image.new("RGBA", (32, 16), (170, 130, 70, 255))
        out = np.asarray(guides.keep_dark_faces(painting, source, [(0, 0, 4, 4), (4, 0, 8, 4)]), float)
        self.assertLess(out[:, 16:, :3].mean(), 20)  # darkened to the game's dark
        self.assertEqual(out[:, :16, :3].mean(), np.asarray(painting, float)[:, :16, :3].mean())  # untouched

    def test_face_painted_dark_already_is_kept(self):
        source = Image.new("RGBA", (4, 4), (20, 20, 20, 255))
        painting = Image.new("RGBA", (16, 16), (30, 28, 40, 255))  # an enderman painted dark: its own darks stay
        self.assertIs(guides.keep_dark_faces(painting, source, [(0, 0, 4, 4)]), painting)

    def test_dye_covers_only_texels_both_textures_show(self):
        base = Image.new("RGBA", (10, 10), (230, 230, 230, 255))
        target = Image.new("RGBA", (10, 10), (170, 40, 40, 255))
        target.paste((0, 0, 0, 0), (0, 0, 10, 2))  # cut out in the dyed variant only
        region = guides.dyed_region(base, target)
        self.assertFalse(region[:2].any())
        self.assertTrue(region[2:].all())



class StationKitTest(unittest.TestCase):
    """Coppermine's station kit in the pack's materials (canvas_station, Phase 3, Dec 26)."""

    def test_a_small_button_keeps_the_wide_buttons_ends_and_takes_its_middle(self):
        from art import canvas_station
        wide = np.zeros((20, 200, 4), dtype=np.uint8)
        wide[..., 3] = 255
        wide[:, :3, :3] = (10, 10, 10)  # the left end
        wide[:, 197:, :3] = (250, 250, 250)  # the right end
        wide[:, 3:197, :3] = (120, 60, 30)
        wide[:, 9:12, :3] = (0, 255, 0)  # a rivet near each end must not reach the middle
        wide[:, 188:191, :3] = (0, 255, 0)
        made = np.asarray(canvas_station.small_button(Image.fromarray(wide, "RGBA"), 1))
        self.assertEqual(made.shape[:2], (18, 20))
        self.assertTrue((made[:, :3, 0] == 10).all() and (made[:, 17:, 0] == 250).all())
        self.assertFalse((made[..., 1] == 255).any())

    def test_a_disabled_button_is_pale_enough_for_the_mods_dark_label(self):
        from art import canvas_station
        copper = Image.new("RGBA", (20, 18), (170, 90, 50, 255))
        made = np.asarray(canvas_station.pale(copper)).astype(float)
        muted = np.array([0x51, 0x46, 0x38], dtype=float)  # StationUi.MUTED
        self.assertGreater(made[..., :3].mean() - muted.mean(), 90)

    def test_the_theme_colours_the_tooltip_and_deepens_the_muted_text_only_where_the_paper_needs_it(self):
        from art import canvas_sprites, canvas_station
        materials = canvas_sprites.Materials(Image.new("RGB", (8, 8), (170, 90, 50)),
                                             Image.new("RGB", (8, 8), (198, 160, 110)),
                                             Image.new("RGB", (8, 8), (70, 44, 30)))
        theme = canvas_station.theme(materials)
        self.assertEqual(set(theme), {"tooltip"})
        for value in theme["tooltip"].values():
            self.assertRegex(value, r"^#[0-9a-f]{8}$")
        self.assertTrue(theme["tooltip"]["background"].startswith("#f0"))
        from art import canvas_text
        grain = np.zeros((20, 40, 4), np.uint8)
        grain[...] = (228, 177, 119, 255)  # the pack's oak paper, 4.7:1 with MUTED at its middle...
        grain[::2] = (205, 150, 95, 255)  # ...and 3.6:1 over its darker grain
        muted = canvas_station.theme(materials, Image.fromarray(grain, "RGBA"))["text"]["muted"]
        rgb = np.array([int(muted[i:i + 2], 16) for i in (1, 3, 5)], dtype=float)
        ratio = canvas_text.contrast(canvas_text.luminance(np.array([205.0, 150.0, 95.0])), canvas_text.luminance(rgb))
        self.assertGreaterEqual(ratio, canvas_text.TARGET)
        self.assertGreater(rgb[0], rgb[2])  # still the mod's warm grey
        self.assertNotIn("text", canvas_station.theme(materials, Image.new("RGBA", (8, 8), (250, 245, 230, 255))))

    def test_the_paper_is_pale_enough_for_the_mods_ink_and_the_wash_lets_the_screen_through(self):
        from art import canvas_station
        grain = Image.new("RGB", (64, 32), (198, 160, 110))
        paper = np.asarray(canvas_station.oak(grain, 4)).astype(float)
        self.assertEqual(paper.shape[:2], (32 + 8, 64 + 8))  # one GUI pixel of border round the tile
        ink = np.array([0x30, 0x2e, 0x28], dtype=float)  # StationUi.INK
        self.assertGreater(paper[8:32, 8:64, :3].mean() - ink.mean(), 110)
        self.assertTrue((paper[..., 3] == 255).all())
        self.assertLess(paper[0, 30, :3].mean(), paper[20, 30, :3].mean())  # a fine dark edge
        wash = np.asarray(canvas_station.oak(grain, 4, edge=False, alpha=110))
        self.assertEqual(wash.shape[:2], (32, 64))
        self.assertTrue((wash[..., 3] == 110).all())

    def test_the_oak_tile_repeats_both_ways_in_whole_gui_pixels(self):
        from art import canvas_sprites, canvas_station
        rng = np.random.default_rng(3)
        board = Image.fromarray(rng.integers(90, 200, (71, 153, 3), dtype=np.uint8), "RGB")
        materials = canvas_sprites.Materials(Image.new("RGB", (8, 8), (170, 90, 50)), board,
                                             Image.new("RGB", (8, 8), (70, 44, 30)))
        tile = canvas_station.oak_tile(materials, 4)
        self.assertEqual((tile.width % 4, tile.height % 4), (0, 0))
        a = np.asarray(tile).astype(float)
        inner = np.abs(np.diff(a, axis=1)).mean()
        self.assertLess(np.abs(a[:, 0] - a[:, -1]).mean(), inner * 1.5)  # the wrap is no worse than a step inside
        self.assertLess(np.abs(a[0] - a[-1]).mean(), np.abs(np.diff(a, axis=0)).mean() * 1.5)

    def test_the_board_repeats_a_plank_every_18_rows_with_its_joint_where_the_mod_draws_one(self):
        from art import canvas_station
        grain = Image.new("RGB", (128, 192), (150, 100, 60))
        socket = Image.new("RGBA", (96, 96), (90, 60, 40, 255))
        board = np.asarray(canvas_station.board(grain, socket, 4)).astype(float)  # the 64x edition: 4 pixels a GUI pixel
        self.assertEqual(board.shape[:2], (4 * (28 + 3 * 18 + 3), 128 + 4 * 6))  # three planks repeat
        middle = board[:, board.shape[1] // 2, :3].mean(-1)
        self.assertLess(middle[40], middle[4 * 28 + 20] - 30)  # the walnut band over the planks
        for row in (11, 29, 47):  # where the mod's board draws its plank lines
            self.assertLess(middle[4 * (28 + row) + 2], middle[4 * (28 + row - 6)] - 20)
        self.assertAlmostEqual(middle[4 * 28], middle[4 * 28 + 20], delta=1)  # no shadow where the repeat starts

    def test_the_scroll_thumb_lights_under_the_cursor_and_more_when_dragged(self):
        from art import canvas_sprites, canvas_station
        materials = canvas_sprites.Materials(Image.new("RGB", (8, 8), (170, 90, 50)),
                                             Image.new("RGB", (8, 8), (150, 100, 60)),
                                             Image.new("RGB", (8, 8), (70, 44, 30)))
        lum = {state: np.asarray(canvas_station.scroll_thumb(materials, 1, state))[4:12, :, :3].mean()
               for state in ("plain", "highlighted", "pressed", "disabled")}
        self.assertLess(lum["plain"], lum["highlighted"])
        self.assertLess(lum["highlighted"], lum["pressed"])
        grey = np.asarray(canvas_station.scroll_thumb(materials, 1, "disabled"))[8, 1, :3].astype(float)
        self.assertLess(grey.max() - grey.min(), 25)  # pewter, not copper

    def test_the_danger_button_is_red_and_keeps_its_shape(self):
        from art import canvas_station
        button = np.zeros((18, 20, 4), dtype=np.uint8)
        button[2:16, 2:18] = (170, 90, 50, 255)
        made = np.asarray(canvas_station.danger(Image.fromarray(button, "RGBA"))).astype(int)
        self.assertTrue((made[..., 3] == button[..., 3]).all())
        r, g, b = made[8, 10, :3]
        self.assertGreater(r, 2 * g)
        self.assertGreater(r, 2 * b)

    def test_a_lifted_tile_is_edged_in_brass_and_a_plain_one_in_copper(self):
        from art import canvas_station
        socket = Image.new("RGBA", (96, 96), (90, 60, 40, 255))
        plain = np.asarray(canvas_station.tile(socket, 4, False)).astype(float)
        lifted = np.asarray(canvas_station.tile(socket, 4, True)).astype(float)
        self.assertGreater(lifted[0, 32, 1], plain[0, 32, 1] + 40)  # brass is far greener than copper
        self.assertGreater(lifted[32, 32, :3].mean(), plain[32, 32, :3].mean())


class HudTest(unittest.TestCase):
    """The HUD's colour variants and extras made from the pack's own paintings (canvas_hud, Dec 26)."""

    def test_a_recolour_takes_the_variants_colours_and_keeps_our_shading(self):
        from art import canvas_hud
        base = Image.new("RGBA", (3, 3), (0, 0, 0, 0))
        variant = Image.new("RGBA", (3, 3), (0, 0, 0, 0))
        for x in range(3):
            base.putpixel((x, 1), (255, 20, 20, 255))
            variant.putpixel((x, 1), (30, 200, 40, 255))
        ours = Image.new("RGBA", (12, 12), (0, 0, 0, 0))
        for x in range(12):
            for y in range(4, 8):
                ours.putpixel((x, y), (150 + 8 * x, 10, 10, 255))
        made = np.asarray(canvas_hud.recolour(ours, base, variant)).astype(int)
        body = made[4:8]
        self.assertTrue((body[..., 1] > body[..., 0]).all())  # green now, not red
        self.assertGreater(body[:, 11, 1].mean(), body[:, 0, 1].mean())  # our light ramp is kept
        self.assertEqual(made[0, 0, 3], 0)  # and our alpha

    def test_notches_put_our_dividers_on_the_games_notches(self):
        from art import canvas_hud
        game = Image.new("RGBA", (20, 5), (0, 0, 0, 0))
        for y in range(1, 4):
            game.putpixel((10, y), (2, 2, 2, 128))
        piece = np.zeros((20, 4, 4))
        piece[..., :3], piece[..., 3] = 200, 255
        made = np.asarray(canvas_hud.notches(game, piece, 4, (0, 20)))
        shown = np.nonzero(made[10, :, 3])[0]
        self.assertEqual((shown.min(), shown.max()), (40, 43))  # centred on the game's notch column, 4x

    def test_a_hanging_sign_takes_our_wood_and_keeps_the_games_chains(self):
        from art import canvas_hud
        game = Image.new("RGBA", (2, 2), (180, 140, 90, 255))
        game.putpixel((0, 0), (60, 60, 70, 255))
        chains = np.array([[True, False], [False, False]])
        wood = Image.new("RGBA", (8, 8), (40, 160, 200, 255))
        made = np.asarray(canvas_hud.hanging_sign(game, wood, 4, chains)).astype(int)
        self.assertEqual(tuple(made[0, 0, :3]), (60, 60, 70))
        self.assertGreater(made[7, 7, 2], made[7, 7, 0])  # the wood is ours


if __name__ == "__main__":
    unittest.main()


class TextTest(unittest.TestCase):
    """Labels read on the pack's panels (canvas_text, Dec 26): the label ink in the text shader, button faces fitted
    to their labels, and the contrast audit."""

    def test_the_shader_turns_only_the_label_grey_in_the_interface_into_ink(self):
        from art import canvas_text
        game = ("void main() {\n    vertexDistance = fog_distance(Position, FogShape);\n"
                + canvas_text._GAME_COLOUR + "\n    texCoord0 = UV0;\n}\n")
        made = canvas_text.text_shader(game)
        self.assertIn("ProjMat[3][3] != 0.0", made)
        self.assertIn("vec3(64.0, 64.0, 64.0) / 255.0", made)
        self.assertIn("vec3(36.0, 22.0, 12.0) / 255.0", made)
        self.assertIn("vertexColor = textColor * texelFetch(Sampler2, UV2 / 16, 0);", made)
        self.assertNotIn(canvas_text._GAME_COLOUR, made)
        with self.assertRaises(ValueError):
            canvas_text.text_shader("void main() {}")

    def test_the_walnut_ink_reaches_the_target_where_the_games_grey_does_not(self):
        from art import canvas_text
        oak = canvas_text.luminance(np.array([200.0, 128.0, 66.0]))  # a dark tenth of the pack's oak
        self.assertLess(canvas_text.contrast(oak, canvas_text.luminance(canvas_text.rgb(canvas_text.LABEL))), 3.5)
        self.assertGreater(canvas_text.contrast(oak, canvas_text.luminance(canvas_text.rgb(canvas_text.INK))),
                           canvas_text.TARGET)

    def test_a_face_is_fitted_to_its_label_and_left_alone_when_it_already_reads(self):
        from art import canvas_text
        copper = Image.new("RGBA", (40, 20), (200, 123, 88, 255))  # the lit copper, 3.3:1 with white
        fitted = canvas_text.fit_face(copper, 0xFFFFFF, 4.5)
        face = canvas_text.face_pixels(np.asarray(fitted, dtype=np.float64))
        ratio = canvas_text.contrast(np.median(canvas_text.luminance(face)), 1.0)
        self.assertGreaterEqual(ratio, 4.5)
        self.assertLess(ratio, 4.6)  # no darker than it takes
        r, g, b = np.asarray(fitted)[10, 20, :3].astype(int)
        self.assertGreater(r, g)
        self.assertGreater(g, b)  # still copper
        dark = Image.new("RGBA", (40, 20), (40, 40, 40, 255))
        self.assertIs(canvas_text.fit_face(dark, 0xFFFFFF, 4.5), dark)
        pale = canvas_text.fit_face(Image.new("RGBA", (40, 20), (120, 90, 60, 255)), 0x404040, 4.5)
        self.assertGreater(np.asarray(pale)[10, 20, :3].mean(), 105)  # a dark label lightens the face

    def test_label_widths_come_from_the_packs_sheets_and_the_games_for_the_rest(self):
        from art import canvas_text
        sheet = Image.new("RGBA", (96, 48), (0, 0, 0, 0))
        for x in range(0, 20):
            sheet.putpixel((x, 20), (255, 255, 255, 255))  # "A": 20 sheet pixels, 5 GUI pixels at 48 to 12
        providers = [{"type": "bitmap", "file": "copper_canvas:font/ascii.png", "height": 12, "chars": ["A\0"]},
                     {"type": "bitmap", "file": "minecraft:font/ascii.png", "height": 8, "chars": ["AB"]}]
        width_of = canvas_text.pack_width(providers, lambda file: sheet, lambda char: 4)
        self.assertEqual(width_of("A"), 5)  # 6 advance, less the last pixel
        self.assertEqual(width_of("AB"), 10)  # B from the game: ink 4, advance 5
        self.assertEqual(width_of("A A"), 15)

    def test_the_audit_finds_each_label_band_on_the_games_layout(self):
        from art import canvas_text
        panel = Image.new("RGBA", (256, 256), (198, 198, 198, 255))
        for y in range(5 * 1, 15):  # a dark streak across the furnace's title band only
            for x in range(0, 256):
                panel.putpixel((x, y), (40, 40, 40, 255))
        rows = {(name, text): ratios for name, text, _, ratios in
                canvas_text.audit({"furnace": panel}, lambda text: 6 * len(text))}
        self.assertLess(rows[("furnace", "Furnace")][canvas_text.LABEL][1], 1.5)
        self.assertAlmostEqual(rows[("furnace", "Inventory")][canvas_text.LABEL][0], 6.07, places=1)


class ModsTest(unittest.TestCase):
    """The other mods' interfaces (canvas_mods, Phase 4): nine-slice drawing, the oak frame's repeat, JEI's tabs,
    Create's sheets cut into panels with their title plates made light, and the FTB Quests and Jade themes."""

    def test_a_nine_slice_draws_its_corners_once_and_repeats_its_middle(self):
        from art import canvas_mods
        self.assertEqual(canvas_mods._axis(6, 10, 2, 1), [0, 1, 2, 3, 4, 2, 3, 4, 2, 5])
        sprite = Image.new("RGBA", (6 * 2, 4 * 2), (10, 20, 30, 255))
        sprite.paste((200, 0, 0, 255), (0, 0, 2, 2))  # the top left corner pixel, 2 image pixels to a GUI pixel
        drawn = canvas_mods.render_nine(sprite, {"width": 6, "height": 4, "border": 1}, 9, 5, 2)
        self.assertEqual(drawn.size, (18, 10))
        a = np.asarray(drawn)
        self.assertEqual(tuple(a[0, 0, :3]), (200, 0, 0))
        self.assertEqual(tuple(a[0, 2, :3]), (10, 20, 30))  # not repeated along the edge

    def test_create_panels_that_touch_are_cut_apart_at_their_double_outline(self):
        from art import canvas_mods
        sheet = Image.new("RGBA", (40, 30), (0, 0, 0, 0))
        for box, width in (((0, 0, 30, 14), 30), ((0, 14, 40, 30), 40)):
            sheet.paste((198, 198, 198, 255), box)
            x0, y0, x1, y1 = box
            for x in range(x0, x1):
                sheet.putpixel((x, y0), (0, 0, 0, 255))
                sheet.putpixel((x, y1 - 1), (0, 0, 0, 255))
            for y in range(y0, y1):
                sheet.putpixel((x0, y), (0, 0, 0, 255))
                sheet.putpixel((x1 - 1, y), (0, 0, 0, 255))
        (whole,) = canvas_mods.regions(sheet.getchannel("A"))
        self.assertEqual(whole, (0, 0, 40, 30))
        self.assertEqual(canvas_mods.split(sheet, whole), [(0, 0, 30, 14), (0, 14, 40, 30)])

    def test_a_title_plate_becomes_the_panels_grey_and_its_outline_stays(self):
        from art import canvas_mods
        panel = Image.new("RGBA", (40, 30), (198, 198, 198, 255))
        a = np.asarray(panel).copy()
        a[0], a[:, 0], a[:, -1] = (0, 0, 0, 255), (0, 0, 0, 255), (0, 0, 0, 255)
        a[1] = (255, 235, 140, 255)  # the plate's highlight
        a[2:12, 1:-1] = (228, 183, 99, 255)  # the brass plate
        a[12, 1:-1] = (89, 36, 36, 255)  # its shade
        a[13] = (0, 0, 0, 255)  # the line under it
        made = np.asarray(canvas_mods.light_band(Image.fromarray(a, "RGBA")))
        self.assertEqual(tuple(made[5, 20, :3]), (198, 198, 198))
        self.assertEqual(tuple(made[1, 20, :3]), (198, 198, 198))
        self.assertEqual(tuple(made[13, 20, :3]), (0, 0, 0))
        self.assertEqual(tuple(made[5, 0, :3]), (0, 0, 0))  # the outline is kept
        plain = Image.new("RGBA", (40, 30), (198, 198, 198, 255))
        self.assertIs(canvas_mods.light_band(plain), plain)  # no outline, no plate: left alone

    def test_the_ftb_theme_keeps_every_line_and_sets_the_walnut_background_and_copper_border(self):
        from art import canvas_mods, canvas_sprites
        materials = canvas_sprites.Materials(Image.new("RGB", (8, 8), (170, 90, 50)),
                                             Image.new("RGB", (8, 8), (198, 160, 110)),
                                             Image.new("RGB", (8, 8), (70, 44, 30)))
        game = "\n".join(f"{key}: old" for key in canvas_mods.FTB_KEYS) + "\nsymbol_in:         #9BC600\n"
        made = canvas_mods.ftb_theme(game, materials)
        self.assertIn("background: copper_canvas:textures/gui/quest_background.png; color=#FFFFFFFF; tile_size=64",
                      made)
        self.assertIn("hollow_rectangle:{{widget_border}}; round_edges + {{background}}", made)
        self.assertIn("symbol_in:         #9BC600", made)
        self.assertRegex(made, r"widget_border: #[0-9A-F]{6}")
        with self.assertRaises(ValueError):
            canvas_mods.ftb_theme("text_color: #FFFFFF\n", materials)
        theme = canvas_mods.jade_theme(materials)
        self.assertEqual(theme["version"], 100)
        self.assertEqual(len(theme["tooltipStyle"]["borderColor"]), 4)
        from art import canvas_text
        back = canvas_text.rgb(int(theme["tooltipStyle"]["backgroundColor"][1:], 16))
        name = canvas_text.rgb(int(theme["text"]["modNameStyle"]["color"][1:], 16))
        self.assertGreaterEqual(canvas_text.contrast(canvas_text.luminance(name), canvas_text.luminance(back)), 4.5)

    def test_the_quest_background_repeats_without_a_seam(self):
        from art import canvas_mods
        socket = Image.new("RGB", (96, 96), (90, 50, 30))
        for x in range(0, 96, 5):
            for y in range(96):
                socket.putpixel((x, y), (60, 34, 20))
        tile = np.asarray(canvas_mods.quest_background(socket, 4).convert("RGB"), dtype=float)
        self.assertEqual(tile.shape[:2], (canvas_mods.QUEST_TILE * 4,) * 2)
        inside = np.abs(np.diff(tile, axis=1)).mean()
        across = np.abs(tile[:, 0] - tile[:, -1]).mean()
        self.assertLess(across, inside * 3 + 1)


class AuditTest(unittest.TestCase):
    """The pack's coverage audit (art/pack_audit.py): every skipped PNG gets a reason and a direct check, every
    intended target is found or reported missing with whether its original exists, and unmatched masters are named."""

    def test_skipped_files_are_grouped_by_reason_and_checked_directly(self):
        import tempfile
        from art import pack_audit
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            def put(entry, image):
                (root / entry).parent.mkdir(parents=True, exist_ok=True)
                image.save(root / entry)
            dirty = Image.new("RGBA", (4, 4), (0, 0, 0, 0))
            dirty.putpixel((0, 0), (255, 0, 255, 255))  # guide magenta, visible
            dirty.putpixel((1, 0), (90, 40, 20, 0))  # colour under a clear texel
            put("assets/minecraft/textures/block/stone.png", Image.new("RGB", (4, 4), (120, 120, 120)))
            put("assets/minecraft/textures/block/destroy_stage_0.png", Image.new("RGBA", (4, 4)))
            put("assets/othermod/textures/block/lost.png", dirty)
            put("assets/copper_canvas/textures/gui/sprites/atlas_anchor.png", Image.new("RGBA", (4, 4)))
            put("assets/copper_canvas/textures/font/ascii.png", Image.new("RGBA", (4, 4), (255, 255, 255, 0)))
            has = lambda resource: resource.startswith("minecraft:")
            report = pack_audit.skip_reasons(root, has, overlays={"minecraft:block/destroy_stage_0"},
                                             late=("assets/copper_canvas/textures/font/",))
        self.assertEqual(report["total"], 5)
        self.assertEqual(report["cleanup"]["opaque (no alpha channel, so nothing to clear)"], ["minecraft:block/stone"])
        self.assertEqual(report["cleanup"]["written after the clean-up"], ["copper_canvas:font/ascii"])
        self.assertEqual(report["magenta"]["no indexed game original"], ["othermod:block/lost"])
        self.assertEqual(report["magenta"]["the pack's own texture (no game original)"],
                         ["copper_canvas:gui/sprites/atlas_anchor"])
        self.assertEqual(report["magenta"]["grey overlay the game tints (GREY_OVERLAYS)"],
                         ["minecraft:block/destroy_stage_0"])
        self.assertEqual(report["checked"]["othermod:block/lost"], {"hidden": 1, "magenta": 1})
        self.assertEqual(report["checked"]["copper_canvas:font/ascii"], {"hidden": 16, "magenta": 0})
        self.assertNotIn("minecraft:block/stone", report["checked"])

    def test_targets_are_found_or_reported_missing_with_their_original(self):
        from art import pack_audit
        targets = {"jei:gui/sprites/slot": "JEI", "jei:gui/sprites/gone": "JEI",
                   "assets/jade/jade_themes/dark.json": "Jade", "curios:gui/curios/button": "Curios"}
        entries = ["assets/jei/textures/gui/sprites/slot.png", "assets/jade/jade_themes/dark.json"]
        has = lambda resource: resource != "curios:gui/curios/button"
        report = pack_audit.target_coverage(targets, entries, has)
        self.assertEqual(report["JEI"], {"present": 1, "missing": [{"target": "jei:gui/sprites/gone", "indexed": True}]})
        self.assertEqual(report["Jade"], {"present": 1, "missing": []})
        self.assertEqual(report["Curios"]["missing"], [{"target": "curios:gui/curios/button", "indexed": False}])
        index = ["assets/jei/textures/gui/sprites/slot.png", "assets/jei/textures/gui/sprites/info.png",
                 "assets/jei/textures/gui/sprites/info.png.mcmeta"]
        self.assertEqual(pack_audit.originals_not_replaced("assets/jei/textures/gui/", index, entries),
                         ["assets/jei/textures/gui/sprites/info.png"])
        masters = [("minecraft:block/stone", None), ("minecraft:block/fire_0", None), ("minecraft:block/alt1", "guided")]
        found = pack_audit.unmatched_masters(masters, lambda r: r != "minecraft:block/alt1",
                                             lambda r: r == "minecraft:block/fire_0")
        self.assertEqual(found, {"no game texture": ["minecraft:block/alt1 (guided)"],
                                 "animated (keeps the game's frames)": ["minecraft:block/fire_0"]})
        text = pack_audit.markdown({"skips": {"total": 0, "cleanup": {}, "magenta": {}, "checked": {}},
                                    "targets": report, "kits": {}, "masters": found})
        self.assertIn("`jei:gui/sprites/gone` (original indexed)", text)
        self.assertIn("`curios:gui/curios/button` (no original)", text)


class SmallInterfaceAuditTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.root = Path(folder.name) / "pack"
        self.sources = FakeSources(copper_canvas.audit_targets(None))
        for resource in ("minecraft:block/stone", "minecraft:block/dirt", "create:block/andesite_casing",
                         "coppermine:block/conduit_hallmark", *copper_canvas.PANORAMA_TWINS):
            path = self.root / copper_canvas.Sources.entry(resource)
            path.parent.mkdir(parents=True, exist_ok=True)
            texture().save(path)
        self.metadata = self.root / "pack.mcmeta"
        self.metadata.write_text(json.dumps({"pack": {"pack_format": copper_canvas.PACK_FORMAT,
                                                      "description": "Copper & Canvas test 0030 (16x)"}}))

    def audit(self, expected, archive=None):
        output = self.root.parent / "audit.json"
        args = argparse.Namespace(pack=self.root, zip=str(archive) if archive else None, json=output)
        with mock.patch.object(canvas, "Library", return_value=canvas.Library(self.root.parent)), \
                mock.patch.object(copper_canvas, "Sources", wraps=copper_canvas.Sources, return_value=self.sources), \
                contextlib.redirect_stdout(io.StringIO()) as log:
            self.assertEqual(copper_canvas.audit(args), expected, log.getvalue())
        return json.loads(output.read_text()), log.getvalue()

    def test_exact_fallbacks_keep_active_counts_and_skipped_png_checks(self):
        report, log = self.audit(0)
        self.assertIn("16x planned interface fallbacks", log)
        rows = report["targets"].values()
        self.assertEqual(sum(r["present"] for r in rows), 11)
        self.assertFalse(any(r["missing"] for r in rows))
        planned = {m["target"] for r in rows for m in r["fallbacks_16x"]}
        self.assertEqual(planned, self.sources.images.keys() - copper_canvas.PANORAMA_TWINS.keys())
        self.assertEqual(len(planned), 94)
        dirty = self.root / copper_canvas.Sources.entry("othermod:gui/skipped")
        dirty.parent.mkdir(parents=True)
        Image.new("RGBA", (1, 1), (255, 0, 255, 255)).save(dirty)
        report, _ = self.audit(1)
        self.assertEqual(report["skips"]["checked"]["othermod:gui/skipped"]["magenta"], 1)

    def test_missing_active_target_fails_even_without_an_indexed_original(self):
        resource = "create:gui/title/background/panorama_0"
        (self.root / copper_canvas.Sources.entry(resource)).unlink()
        del self.sources.images[resource]
        report, _ = self.audit(1)
        self.assertEqual(report["targets"]["Create"]["missing"], [{"target": resource, "indexed": False}])

    def test_partial_fallback_or_unrelated_missing_target_fails(self):
        extra = {**self.sources.images, "assets/othermod/theme.json": "Future"}
        with mock.patch.object(copper_canvas, "audit_targets", return_value=extra):
            self.audit(1)
        (self.root / copper_canvas.STATION_THEME).write_text("{}")
        self.audit(1)

    def test_larger_edition_or_wrong_size_block_cannot_claim_the_fallbacks(self):
        original = self.metadata.read_text()
        self.metadata.write_text(original.replace("(16x)", "(64x)"))
        report, _ = self.audit(1)
        self.assertNotIn("fallbacks_16x", report["targets"]["Create"])
        self.metadata.write_text(original)
        texture(64).save(self.root / copper_canvas.Sources.entry("create:block/andesite_casing"))
        self.audit(1)

    def test_zip_must_match_the_folder_even_when_all_names_agree(self):
        archive = copper_canvas.zip_pack(self.root, self.root.parent / "pack.zip")
        self.audit(0, archive)
        texture(seed=9).save(self.root / copper_canvas.Sources.entry("minecraft:block/stone"))
        self.audit(1, archive)

class ApprovedPackTest(unittest.TestCase):
    hammer = "coppermine:item/stone_hammer"
    core = "coppermine:item/armor/helmet/base_4_metal"

    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.root = Path(folder.name)
        self.library = canvas.Library(self.root / "art")
        self.editions = {}
        for n in copper_canvas.approved_items.SIZES:
            cell = Image.new("RGBA", (n, n))
            cell.paste((n, n, n, 255), (1, 1, n - 1, n - 1))
            buf = io.BytesIO()
            cell.save(buf, "PNG")
            self.editions[n] = buf.getvalue()
        for name in copper_canvas.approved_items.RESOURCES:
            png, record = copper_canvas.approved_items.bundle(name, self.editions)
            path = self.library.master_path(name)
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(png)
            path.with_suffix(".json").write_text(json.dumps(record))
        self.sources = FakeSources({self.hammer: texture(), self.core: texture()})
        (self.root / "dummy.jar").touch()

    def pack(self, target, size=64):
        out = self.root / f"out-{size}"
        args = argparse.Namespace(only=[target], out=out, size=size, no_font=True, name="test", no_variants=True,
                                  zip=self.root / f"out-{size}.zip")
        with mock.patch.object(copper_canvas, "MOD_CACHE", self.root), \
                mock.patch.object(canvas, "Library", return_value=self.library), \
                mock.patch.object(copper_canvas, "Sources", wraps=copper_canvas.Sources, return_value=self.sources), \
                mock.patch.object(copper_canvas, "still_edition", side_effect=AssertionError("reprocessed")), \
                contextlib.redirect_stdout(io.StringIO()):
            self.assertEqual(copper_canvas.pack(args), 0)
        with copper_canvas.zipfile.ZipFile(args.zip) as z:
            name = copper_canvas.Sources.entry(target)
            self.assertCountEqual(z.namelist(), ["pack.mcmeta", name])
            self.assertEqual(z.read(name), self.editions[size])
            self.assertEqual((out / name).read_bytes(), z.read(name))

    def test_fresh_unrepaired_model_can_ship_without_copper_pins(self):
        name = "minecraft:entity/witch"
        path = self.library.master_path(name)
        path.parent.mkdir(parents=True, exist_ok=True)
        self.sources.images[name] = Image.new("RGBA", (64, 128), "blue")
        self.sources.images[name].save(path)
        for size, style in ((16, "alternate"), (128, "copper-canvas")):
            path.with_suffix(".json").write_text(json.dumps(dict(resource=name, kind="guided", style=style)))
            args = argparse.Namespace(only=[name], out=self.root / f"fresh-{size}", size=size, no_font=True,
                                      name="test", no_variants=True, zip=self.root / f"fresh-{size}.zip")
            ordinary = Image.new("RGBA", (4 * size, 4 * size), "blue")
            with mock.patch.object(copper_canvas, "MOD_CACHE", self.root), \
                    mock.patch.object(canvas, "Library", return_value=self.library), \
                    mock.patch.object(copper_canvas, "Sources", wraps=copper_canvas.Sources, return_value=self.sources), \
                    mock.patch.object(copper_canvas, "still_edition", return_value=ordinary), \
                    contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual(copper_canvas.pack(args), 0)
            with copper_canvas.zipfile.ZipFile(args.zip) as archive:
                actual = Image.open(io.BytesIO(archive.read(copper_canvas.Sources.entry(name))))
                self.assertEqual(actual.convert("RGBA").tobytes(), ordinary.tobytes())

    def test_selective_zip_rejects_unselected_model_at_every_size(self):
        for size, key in zip((16, 32, 64, 128), ("strider/strider", "strider/strider_cold",
                                                "strider/strider_saddle", "witch")):
            with self.subTest(size=size, key=key):
                path = self.root / f"out-{size}" / copper_canvas.Sources.entry("minecraft:entity/" + key)
                path.parent.mkdir(parents=True)
                old = 16 if size == 64 else 64
                Image.new("RGBA", (4 * old, 8 * old), "green").save(path)
                with self.assertRaisesRegex(ValueError, "Stale static model"):
                    self.pack(self.core, size)
                self.assertFalse((self.root / f"out-{size}.zip").exists())

    def test_selective_zip_rejects_orphaned_model_metadata(self):
        path = self.root / "out-128" / copper_canvas.Sources.entry("minecraft:entity/witch")
        path.parent.mkdir(parents=True)
        path.with_suffix(".png.mcmeta").write_text("{}")
        with self.assertRaisesRegex(ValueError, "Unexpected static model metadata"):
            self.pack(self.core, 128)
        self.assertFalse((self.root / "out-128.zip").exists())

    def test_selective_zip_rejects_unselected_inherited_icon_from_previous_build(self):
        path = self.root / "out-16" / copper_canvas.Sources.entry("minecraft:mob_effect/regeneration")
        path.parent.mkdir(parents=True)
        Image.new("RGBA", (72, 72), "green").save(path)
        with self.assertRaisesRegex(ValueError, "Stale icon"):
            self.pack(self.core, 16)
        self.assertFalse((self.root / "out-16.zip").exists())

    def test_one_tool_or_tint_in_a_new_folder(self):
        self.pack(self.hammer)
        self.pack(self.core, 16)

    def test_absent_game_item_or_metadata_is_a_hard_failure(self):
        del self.sources.images[self.hammer]
        self.sources.index[copper_canvas.Sources.entry(self.core, suffix=".png.mcmeta")] = None
        for name in (self.hammer, self.core):
            with self.assertRaisesRegex(ValueError, "static game item"):
                self.pack(name)

    def test_partial_cohort_and_swapped_records_fail_even_on_a_selective_build(self):
        old = self.library.master_path(self.core).with_suffix(".json")
        moved = old.rename(old.with_name("other.json"))
        with self.assertRaisesRegex(ValueError, "master location"):
            self.pack(self.hammer)
        moved.unlink()
        with self.assertRaisesRegex(ValueError, "Incomplete approved"):
            self.pack(self.hammer)

    def test_a_missing_or_legacy_record_in_a_native_set_cannot_authorize_a_repaint(self):
        plan = {"jobs": [{"kind": "silhouette", "target": self.hammer}]}
        path = self.library.master_path(self.hammer).with_suffix(".json")
        path.unlink()
        for state in ("absent", "reverted"):
            if state == "reverted":
                path.write_text(json.dumps({"resource": self.hammer, "kind": "silhouette"}))
            with self.assertRaisesRegex(ValueError, "approved item"):
                copper_canvas.editable_units(plan, None, None, self.library, self.sources)
            with self.assertRaisesRegex(ValueError, "approved item"):
                self.library.save_master(self.hammer, texture(), {})

    def test_both_brief_and_style_inputs_use_one_validated_high_resolution_cell(self):
        import art_descriptions

        with Image.open(io.BytesIO(self.editions[128])) as cell:
            expected = art_descriptions.picture(cell.resize((256, 256), Image.LANCZOS))
            enlarged = canvas.png(cell.convert("RGB").resize((512, 512), Image.LANCZOS))
        sources = self.sources
        sources.textures_of = lambda resource: {self.hammer}
        sources.json = lambda *args: {}
        sources.read = lambda *args: None
        gathered = art_descriptions.gather(self.hammer, sources, copper_canvas.Art(copper_canvas.ART),
                                           self.library, copper_canvas.DEFAULT_STYLE)
        self.assertEqual(gathered["images"][1][1], expected)
        entry = dict(kind="silhouette", target=self.core, brief="ink", anchors=[self.hammer], reference=False)
        job, _, _ = copper_canvas.build(entry, self.library, sources, copper_canvas.style())
        self.assertEqual(job.images[-1][1], enlarged)

    def test_native_sheets_are_not_materials_for_ordinary_painting(self):
        target = "minecraft:item/stick"
        plan = {"jobs": [{"kind": "overlay", "target": target, "base": self.core}]}
        with self.assertRaisesRegex(ValueError, "approved item"):
            copper_canvas.editable_units(plan, None, None, self.library, self.sources)
        for source, output in ((target, self.hammer), (self.hammer, target)):
            job = {"kind": "derive", "from": source, "target": output}
            with self.assertRaisesRegex(ValueError, "approved item"):
                copper_canvas.register_derived({"jobs": [job]}, self.library)
        self.assertFalse((self.library.root / "derived.json").exists())

    def test_ordinary_plans_cannot_request_retire_or_overwrite_an_approved_cutout(self):
        plan = self.root / "plan.json"
        plan.write_text(json.dumps({"jobs": [{"target": "minecraft:block/stone", "kind": "tile"},
                                             {"target": self.hammer, "kind": "silhouette"}]}))
        spec = self.root / "repair.json"
        spec.write_text("{}")
        args = argparse.Namespace(plan=plan, only=None, max_requests=1, dry_run=False, out=None, spec=spec)
        with mock.patch.object(canvas, "Library", return_value=self.library), \
                mock.patch.object(copper_canvas, "Sources", return_value=self.sources), \
                mock.patch.object(copper_canvas, "style", return_value={}), \
                mock.patch.object(copper_canvas.repairs, "load", return_value={"pieces": [{"target": self.hammer}]}), \
                mock.patch.object(copper_canvas, "register_derived", side_effect=AssertionError("registered")), \
                mock.patch.object(copper_canvas, "prepare", side_effect=AssertionError("prepared")):
            for command in (copper_canvas.paint, copper_canvas.refinish, copper_canvas.repair):
                with self.assertRaisesRegex(ValueError, "approved item"):
                    command(args)
        with self.assertRaisesRegex(ValueError, "approved item"):
            self.library.reject(self.hammer, "old plan")
        with self.assertRaisesRegex(ValueError, "approved item"):
            self.library.save_master(self.hammer, texture(), {})
        self.assertFalse((self.library.root / "history").exists())


class ProceduralMotionPackTest(unittest.TestCase):
    soul = "minecraft:block/soul_sand"
    grass = "minecraft:block/grass_block_top"

    def pit(self, size):
        # One one-texel dark pit at 16px; its area is sixteen texels at 64px.
        rng = np.random.default_rng(7)
        pixels = rng.integers(125, 185, (size, size, 3), dtype=np.uint8)
        k = size // 16
        pixels[4*k:5*k, 4*k:5*k] = 20
        return Image.fromarray(pixels)

    def test_regenerate_motion_at_edition_area_not_reference_pixel_count(self):
        spec = copper_canvas.GLOW[self.soul]
        for size in (16, 32, 64):
            with self.subTest(size=size):
                image = self.pit(size)
                frames = copper_canvas.procedural_frames(image, self.soul, spec)
                self.assertEqual(len(frames), 48)
                self.assertGreater(len({frame.tobytes() for frame in frames}), 1)
                self.assertTrue(all(frame.size == image.size for frame in frames))
                self.assertTrue(all(frame.convert("RGBA").getchannel("A").getextrema() == (255, 255) for frame in frames))
                if size == 64:
                    original = guides.glow_frames(image, self.soul,
                        **{k: v for k, v in spec.items() if k != "frametime"})
                    self.assertEqual([f.tobytes() for f in frames], [f.tobytes() for f in original])

    def test_strip_preserves_source_metadata_and_refuses_native_animation(self):
        with tempfile.TemporaryDirectory() as directory:
            target = Path(directory) / "soul.png"
            still = self.pit(16)
            spec = copper_canvas.GLOW[self.soul]
            copper_canvas.write_procedural_strip(target, still, self.soul, spec, b'{"texture":{"blur":true}}')
            with Image.open(target) as image:
                self.assertEqual(image.size, (16, 16 * 48))
            self.assertEqual(json.loads(target.with_suffix(".png.mcmeta").read_text()),
                             {"texture": {"blur": True}, "animation": {"frametime": 3, "interpolate": True}})
            old = target.read_bytes()
            with self.assertRaisesRegex(ValueError, "native animation"):
                copper_canvas.write_procedural_strip(target, still, self.soul, spec, b'{"animation": {}}')
            self.assertEqual(target.read_bytes(), old)

    def test_normal_selective_pack_animates_only_its_fresh_still(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            library = canvas.Library(root / "art")
            source = self.pit(16)
            path = library.master_path(self.soul)
            path.parent.mkdir(parents=True, exist_ok=True)
            source.save(path)
            path.with_suffix(".json").write_text(json.dumps({"resource": self.soul, "kind": "face"}))
            (root / "dummy.jar").touch()
            sources = FakeSources({self.soul: source, self.grass: source})
            out = root / "pack"
            stale = out / copper_canvas.Sources.entry(self.grass)
            stale.parent.mkdir(parents=True)
            source.save(stale)
            old = stale.read_bytes()
            args = argparse.Namespace(only=[self.soul], out=out, size=16, no_font=True, name="test",
                                      no_variants=True, zip=root / "out.zip")
            with mock.patch.object(copper_canvas, "MOD_CACHE", root), \
                    mock.patch.object(canvas, "Library", return_value=library), \
                    mock.patch.object(copper_canvas, "Sources", wraps=copper_canvas.Sources, return_value=sources), \
                    mock.patch.object(copper_canvas, "still_edition", return_value=source), \
                    contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual(copper_canvas.pack(args), 0)
            name = copper_canvas.Sources.entry(self.soul)
            with copper_canvas.zipfile.ZipFile(args.zip) as archive:
                self.assertEqual(Image.open(io.BytesIO(archive.read(name))).size, (16, 16*48))
                self.assertEqual(json.loads(archive.read(name + ".mcmeta")),
                                 {"animation": {"frametime": 3, "interpolate": True}})
                self.assertEqual(archive.read(copper_canvas.Sources.entry(self.grass)), old)
                self.assertNotIn(copper_canvas.Sources.entry(self.grass) + ".mcmeta", archive.namelist())
