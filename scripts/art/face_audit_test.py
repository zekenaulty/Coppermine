"""Tests for art/face_audit.py."""
import io
import unittest
import zipfile

import numpy as np
from PIL import Image

from art import face_audit


class Sources:
    def __init__(self, images, uses):
        self.images, self._uses = images, uses

    def uses(self, namespace):
        return self._uses if namespace == "minecraft" else {}

    def has(self, resource):
        return resource in self.images

    def image(self, resource):
        return self.images[resource]


def pack(members):
    data = io.BytesIO()
    with zipfile.ZipFile(data, "w") as z:
        for name, image in members.items():
            out = io.BytesIO()
            image.save(out, "PNG")
            z.writestr(name, out.getvalue())
    return zipfile.ZipFile(io.BytesIO(data.getvalue()))


class FaceAuditTest(unittest.TestCase):
    def test_flags_a_face_far_worse_than_its_texture(self):
        game = np.full((16, 16, 4), (120, 100, 80, 255), np.uint8)
        painted = np.kron(game, np.ones((4, 4, 1), np.uint8))
        painted[0:16, 0:16] = (255, 0, 255, 255)  # a picture where the 4 by 4 cell should be
        texture = "minecraft:block/sheet"
        uses = {texture: [("part", "up", [0, 0, 4, 4]), ("part", "north", [0, 4, 16, 16])]}
        sources = Sources({texture: Image.fromarray(game, "RGBA")}, uses)
        with pack({"assets/minecraft/textures/block/sheet.png": Image.fromarray(painted, "RGBA")}) as z:
            rows = face_audit.faces(sources, z)
        self.assertEqual([row[3] for row in rows], [(0, 0, 4, 4), (0, 4, 16, 16)])
        found = face_audit.suspects(rows)
        self.assertEqual([(t, r) for _, _, t, r in found], [(texture, (0, 0, 4, 4))])

    def test_a_texture_repainted_everywhere_is_not_a_suspect(self):
        rows = [(100.0, 95.0, "minecraft:block/flower", (0, 0, 16, 16)), (20.0, 10.0, "minecraft:block/x", (0, 0, 2, 2))]
        self.assertEqual(face_audit.suspects(rows), [])


if __name__ == "__main__":
    unittest.main()
