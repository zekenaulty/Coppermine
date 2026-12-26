"""Tests for art/campfire_logs.py."""
import hashlib
import io
import unittest

import numpy as np
from PIL import Image

from art import campfire_logs as logs


def sheet(bark, end, bed, frames=1, under=None):
    """A 16 by 16*FRAMES game sheet: BARK rows 0-3, END in the 4 by 4 log end (or UNDER across rows 4-7), BED rows
    8-13; clear elsewhere."""
    a = np.zeros((16 * frames, 16, 4), np.uint8)
    for n in range(frames):
        f = a[n * 16:(n + 1) * 16]
        f[0:4] = (*bark, 255)
        if under is None:
            f[4:8, 0:4] = (*end, 255)
        else:
            f[4:8] = (*under, 255)
        f[8:14] = (*bed, 255)
    return Image.fromarray(a, "RGBA")


class Sources:
    def __init__(self, images):
        self.images = images

    def has(self, resource):
        return resource in self.images

    def read(self, resource):
        out = io.BytesIO()
        self.images[resource].save(out, "PNG")
        return out.getvalue()


class CampfireLogsTest(unittest.TestCase):
    def test_rebuilds_only_the_misread_paintings(self):
        misread = {logs.LOG: b"log", logs.LIT[0]: b"lit"}
        digests = {r: hashlib.sha256(b).hexdigest()[:16] for r, b in misread.items()}
        original = dict(logs.MISREAD)
        try:
            logs.MISREAD.clear()
            logs.MISREAD.update(digests)
            self.assertEqual(logs.rebuild(misread.get), {logs.LOG, *logs.LIT})
            repainted = {logs.LOG: b"log", logs.LIT[0]: b"new lit"}
            self.assertEqual(logs.rebuild(repainted.get), {logs.LOG})
            soul_painted = {**misread, logs.LIT[1]: b"soul"}
            self.assertEqual(logs.rebuild(soul_painted.get), {logs.LOG, logs.LIT[0]})
        finally:
            logs.MISREAD.clear()
            logs.MISREAD.update(original)

    def test_log_end_from_the_log_top_and_lit_regions_from_the_unlit_painting(self):
        game_log = sheet((120, 90, 50), (175, 140, 85), (70, 70, 80))
        game_lit = sheet((120, 90, 50), (0, 0, 0), (250, 180, 40), frames=2, under=(200, 90, 20))
        charred = np.asarray(game_lit).copy()
        charred[3, 4:8] = (30, 25, 25, 255)  # frame 0's bark: a charred patch
        game_lit = Image.fromarray(charred, "RGBA")
        painted_log = sheet((110, 85, 45), (255, 0, 255), (60, 60, 70)).resize((64, 64), Image.NEAREST)
        painted_lit = sheet((110, 85, 45), (0, 0, 0), (255, 0, 255), frames=2, under=(255, 0, 255)).resize(
            (64, 128), Image.NEAREST)
        top = Image.new("RGB", (64, 64), (190, 150, 90))
        edition = {logs.LOG: painted_log, logs.LIT[0]: painted_lit, logs.TOP: top}.get
        made = logs.logs(Sources({logs.LOG: game_log, logs.LIT[0]: game_lit}), edition, {logs.LOG, logs.LIT[0]})
        log = np.asarray(made[logs.LOG]).astype(int)
        self.assertLess(np.abs(log[16:32, 0:16, :3].mean(axis=(0, 1)) - (175, 140, 85)).max(), 2)  # no magenta
        self.assertTrue((log[0:16] == np.asarray(painted_log)[0:16]).all())  # the unlit bark is the painting's
        lit = np.asarray(made[logs.LIT[0]]).astype(int)
        self.assertEqual(lit.shape, (128, 64, 4))
        self.assertLess(lit[13:16, 18:30, :3].mean(), 60)  # the char is on the lit bark
        self.assertLessEqual(np.abs(lit[0:10] - np.asarray(painted_log)[0:10].astype(int)).max(), 2)  # else unlit
        for top_row in (0, 64):
            under = lit[top_row + 16:top_row + 32, :, :3].mean(axis=(0, 1))
            bed = lit[top_row + 32:top_row + 56, :, :3].mean(axis=(0, 1))
            self.assertGreater(under[0], under[2] + 60)  # glowing orange, not magenta
            self.assertLess(abs(under[1] - under[2]), 120)
            self.assertGreater(bed[0], 200)
            self.assertLess(bed[2], 120)
            self.assertTrue((lit[top_row + 16:top_row + 56, :, 3] == 255).all())


if __name__ == "__main__":
    unittest.main()
