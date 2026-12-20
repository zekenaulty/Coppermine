"""Exercise the real offline gallery in headless Chromium. Set CHROME_BIN if it isn't on PATH."""
from base64 import b64decode, b64encode
from io import BytesIO
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import unittest

try:
    from PIL import Image, ImageChops
except ModuleNotFoundError:
    raise unittest.SkipTest("The optional texture tools require Pillow") from None

CHROME = os.getenv("CHROME_BIN") or shutil.which("chromium") or shutil.which("google-chrome") or shutil.which("chrome")
TEMPLATE = Path(__file__).with_name("art") / "tier_preview.html"


@unittest.skipUnless(CHROME, "Set CHROME_BIN to a local Chromium executable to check the gallery")
class GalleryTests(unittest.TestCase):
    def check_gallery(self, sprite, copies):
        data = BytesIO()
        sprite.save(data, "PNG")
        previews = {"assets/minecraft/textures/block/proof.png": [b64encode(data.getvalue()).decode()] * 3}
        page = TEMPLATE.read_text(encoding="utf-8")
        self.assertIn("<!-- collection -->", page)
        page = page.replace("__TIERS__", '{"64":[1,0]}').replace("__PREVIEWS__", json.dumps(previews))
        # Show the same fixture at three zooms, retaining the gallery's actual rendering and controls.
        proof = """
<style>
body{margin:0;padding:0}body>:not(section),figcaption{display:none}
section{display:flex;align-items:start;justify-content:start;gap:0}
figure{width:192px;border:0;padding:0}.checker{background:#101010}
figure:first-child{zoom:.375}figure:last-child{zoom:1.5}
</style>
<script>
document.querySelectorAll('button')[BUTTON].click();
window.addEventListener('load',()=>{
  document.body.dataset.frames=Array.from(document.querySelectorAll('.tile'),
    tile=>tile.toDataURL().split(',')[1]).join(' ');
});
</script>""".replace("BUTTON", str(int(copies == 3)))
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            html, capture = root / "index.html", root / "gallery.png"
            html.write_text(page.replace("</html>", proof + "</html>"), encoding="utf-8")
            result = subprocess.run([
                CHROME, "--headless", "--disable-background-networking", "--disable-component-update",
                "--host-resolver-rules=MAP * ~NOTFOUND", "--no-first-run", "--disable-gpu",
                f"--user-data-dir={root / 'profile'}", "--force-device-scale-factor=1", "--window-size=800,600",
                "--dump-dom", f"--screenshot={capture}", html.as_uri(),
            ], capture_output=True, check=True, timeout=30)
            frames = re.search(rb'data-frames="([^"]+)"', result.stdout)
            self.assertIsNotNone(frames, result.stderr)
            screenshot = Image.open(capture).convert("RGB")

        first = sprite.crop((0, 0, 64, 64)).convert("RGBA")
        native = Image.new("RGBA", (64 * copies,) * 2)
        for x in range(copies):
            for y in range(copies):
                native.paste(first, (64 * x, 64 * y))
        offset = 0
        for encoded, width in zip(frames[1].split(), (72, 192, 288), strict=True):
            with self.subTest(width=width):
                canvas = Image.open(BytesIO(b64decode(encoded))).convert("RGBA")
                self.assertEqual(native.size, canvas.size)
                self.assertEqual(native.tobytes(), canvas.tobytes(), "Changed native mosaic pixels or alpha")
                scaled = native.convert("RGB").resize((width, width), Image.Resampling.NEAREST)
                panel = screenshot.crop((offset, 0, offset + width, width))
                error = ImageChops.difference(panel, scaled)
                self.assertLessEqual(max(hi for lo, hi in error.getextrema()), 1)
            offset += width

    def test_no_false_grid_on_flat_swatch(self):
        self.check_gallery(Image.new("RGB", (64, 64), (211, 205, 196)), 3)

    def test_directional_first_frame_is_never_flipped(self):
        strip = Image.new("RGB", (64, 128), "magenta")
        strip.paste("#27323c", (0, 0, 64, 64))
        strip.paste("#ffc457", (0, 0, 8, 24))
        strip.paste("#51b5be", (32, 56, 64, 64))
        strip.paste("#e55d38", (48, 8, 56, 16))
        for copies in (1, 3):
            self.check_gallery(strip, copies)


if __name__ == "__main__":
    unittest.main()
