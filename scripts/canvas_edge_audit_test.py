"""Offline packed-coverage regressions. All fixtures are synthetic."""
import unittest
from types import SimpleNamespace

try:
    import numpy as np
    from PIL import Image
except ImportError:
    raise unittest.SkipTest("Canvas tests need Pillow and NumPy") from None

from canvas_edge_audit import inspect, missing, shape


class EdgeAudit(unittest.TestCase):
    def test_source_silhouette_is_an_observation(self):
        src = Image.new("RGBA", (3, 3), "gold")
        src.putpixel((1, 1), (0, 0, 0, 0))
        im = src.resize((12, 12), Image.Resampling.NEAREST)
        result = inspect(im, src, detail=True)
        self.assertEqual((result["alpha"], result["parts"], result["holes"]), ("same", 1, 1))
        im.putpixel((3, 3), (220, 0, 240, 255))
        im.putpixel((5, 5), (220, 0, 240, 0))
        im.putpixel((2, 2), (0, 0, 0, 0))
        changed = inspect(im, src, detail=True)
        self.assertEqual((changed["alpha"], changed["pink"], changed["hidden"]), ("independent", 1, 1))

    def test_sheet_geometry_and_clear_slots(self):
        src = Image.new("RGBA", (16, 64), "gray")
        flat = Image.new("RGBA", (64, 64), "gray")
        self.assertEqual(inspect(flat, src)["ratio"], "inspect")
        self.assertEqual(inspect(flat, src, animated=True)["ratio"], "")
        self.assertEqual(inspect(Image.new("RGBA", (64, 256)), src)["alpha"], "empty")
        self.assertEqual(inspect(src, src)["alpha"], "opaque")
        self.assertEqual(inspect(Image.new("RGBA", (2, 2), (0, 0, 0, 120)))["alpha"], "no provider")

    def test_air_continues_around_the_border(self):
        self.assertEqual(shape(np.eye(4, dtype=np.uint8) * 255), (4, 0))
        self.assertEqual(shape(np.zeros((3, 3), dtype=np.uint8)), (0, 0))

    def test_missing_scopes_the_provider_check(self):
        src = SimpleNamespace(index={"assets/coppermine/textures/item/a.png": ("file", None),
                                     "assets/coppermine/textures/item/b.png": ("file", None),
                                     "assets/coppermine/textures/gui/test.png": ("file", None),
                                     "assets/coppermine/textures/entity/c.png": ("jar", None)})
        self.assertEqual(list(missing(src, {"coppermine:item/b"})), ["coppermine:item/a"])
