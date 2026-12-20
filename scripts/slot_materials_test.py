"""Check empty-slot silhouettes against the actual fitted Workshop inventory wells."""
from io import BytesIO
import os
from pathlib import Path
import unittest
from zipfile import ZipFile

try:
    import numpy as np
    from PIL import Image
    from art import entity_materials, interface_materials, slot_materials as slots
    from art.texture_sheets import png
except ModuleNotFoundError as error:
    if error.name not in ("PIL", "numpy"):
        raise
    raise unittest.SkipTest("Slot materials need Pillow and NumPy") from None


ARCHIVE = Path(__file__).resolve().parents[1] / "art-and-assets/2026-12-19/Copperline-art-sources.zip"
CLIENT = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")) / (
    "caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar")
ARMOR = ["empty_armor_slot_" + n for n in ("helmet", "chestplate", "leggings", "boots", "shield")]
# InventoryMenu, CreativeModeInventoryScreen, EnchantmentMenu and SmithingMenu
# use logical 16x16 wells, independent of the resolution of the panel.
WELLS = {
    "inventory": [(8, 8+i*18, [armor]) for i, armor in enumerate(ARMOR[:4])] + [(77, 62, ARMOR[4:])],
    "creative_inventory/tab_inventory": [(54+(i//2)*54, 6+(i%2)*27, [armor])
                                         for i, armor in enumerate(ARMOR[:4])] + [(35, 20, ARMOR[4:])],
    "enchanting_table": [(35, 47, ["empty_slot_lapis_lazuli"])],
    "smithing": [
        (8, 48, ["empty_slot_smithing_template_" + n for n in ("armor_trim", "netherite_upgrade")]),
        (26, 48, ARMOR[:4] + ["empty_slot_" + n for n in ("axe", "sword", "pickaxe", "shovel", "hoe")]),
        (44, 48, ["empty_slot_" + n for n in ("ingot", "amethyst_shard", "diamond", "emerald",
                                              "lapis_lazuli", "quartz", "redstone_dust")]),
    ],
}


def pixels(data):
    with Image.open(BytesIO(data)) as image:
        return np.array(image.convert("RGBA"))


def row(name):
    return {"Namespace": "minecraft", "Texture": "item/" + name, "Animated": "False"}


def light(rgb):
    rgb = np.array(rgb, dtype=float)/255
    linear = np.where(rgb <= .04045, rgb/12.92, ((rgb+.055)/1.055)**2.4)
    return linear @ np.array([.2126, .7152, .0722])


class GuideTests(unittest.TestCase):
    def test_only_known_unmodified_sprites(self):
        names = {n for wells in WELLS.values() for _, _, group in wells for n in group}
        self.assertEqual(len(names), 19)
        self.assertEqual(slots.SUPPORTED, {("minecraft", "item/" + n) for n in names})
        helmet = row(ARMOR[0])
        for entry, meta in ((row("iron_helmet"), None), (row("empty_slot_unknown"), None),
                            (dict(helmet, Namespace="other"), None), (dict(helmet, Animated="True"), None),
                            (helmet, b"{}")):
            self.assertIsNone(slots.render(entry, b"", meta, [])[0])
        for size in ((16, 16), (16, 32), (64, 64)):
            data = png(Image.new("RGBA", size, "#555555"))
            self.assertIsNone(slots.render(helmet, data, None, [])[0])

    def test_engraving_stays_dark_on_station_slots(self):
        swatches, _ = entity_materials.materials(ARCHIVE)
        mask = np.zeros((64, 64), dtype=bool)
        mask[2:62, 2:62] = True
        mask[6:58, 6:58] = False
        ink = slots._engraving(mask, swatches)[mask]
        self.assertGreater(np.ptp(ink), 10)
        # Active and locked equipment backgrounds in StationUi.slot.
        for well in ((175, 156, 126), (121, 125, 107)):
            self.assertGreater(((light(well)+.05)/(light(ink)+.05)).min(), 3)


@unittest.skipUnless(CLIENT.is_file(), "Needs the local NeoForm Minecraft 1.21.1 client")
class ClientGuideTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.swatches, _ = entity_materials.materials(ARCHIVE)
        with ZipFile(CLIENT) as jar:
            cls.guides = {n: jar.read(f"assets/minecraft/textures/item/{n}.png") for n in slots._GUIDES}
            cls.panels = {n: jar.read(f"assets/minecraft/textures/gui/container/{n}.png") for n in WELLS}
        cls.layers = {}
        for name, src in cls.guides.items():
            result, method = slots.render(row(name), src, None, cls.swatches)
            if method != "fitted slot guide":
                raise AssertionError(f"{name}: {method}")
            cls.layers[name] = result

    def test_all_masks_and_negative_variants(self):
        for n, src in self.guides.items():
            a = pixels(src)
            self.assertEqual(set(self.layers[n]), {16, 32, 64})
            for t, data in self.layers[n].items():
                guide = a.repeat(t//16, 0).repeat(t//16, 1)
                art = pixels(data)
                np.testing.assert_array_equal(art[..., 3], guide[..., 3])
                hidden = guide[..., 3] == 0
                np.testing.assert_array_equal(art[hidden], guide[hidden])
                self.assertLess(art[~hidden, :3].max(), 55, n)
            self.assertIsNone(slots.render(row(n), self.layers[n][16], None, self.swatches)[0])
        self.assertIsNone(slots.render(row(ARMOR[0]), self.guides[ARMOR[1]], None, self.swatches)[0])

    def test_real_panel_contrast_and_smithing_fades(self):
        # Match or exceed vanilla-on-vanilla contrast, with the same polarity.
        native = (light([139]*3)+.05)/(light([85]*3)+.05)
        for panel, data in self.panels.items():
            row_data = dict(Namespace="minecraft", Texture="gui/container/" + panel, Category="gui",
                            Width=256, Height=256, Animated="False")
            pack, method = interface_materials.render(row_data, data, None, self.swatches)
            self.assertEqual(method, "workshop-panel")
            for tier, panel_data in pack.items():
                background, scale = pixels(panel_data), tier//16
                for x, y, names in WELLS[panel]:
                    well = background[y*scale:y*scale+tier, x*scale:x*scale+tier, :3]
                    for name in names:
                        icon = pixels(self.layers[name][tier])
                        on = icon[..., 3] > 0
                        ink, surface = icon[on, :3], well[on].astype(float)
                        ratio = (light(surface)+.05)/(light(ink)+.05)
                        self.assertGreaterEqual(ratio.min(), native, (panel, name, tier))
                        if panel == "smithing":
                            # CyclingSlotBackground fades with white RGB and modulated alpha.
                            mid = (light(surface)+.05)/(light((surface+ink)/2)+.05)
                            self.assertGreater(mid.min(), 1.5, (name, tier))


if __name__ == "__main__":
    unittest.main()
