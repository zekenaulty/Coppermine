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

    def test_entity_faces_come_from_the_rigs(self):
        from unittest import mock
        game = np.full((64, 64, 4), (150, 110, 60, 255), np.uint8)
        game[1:5, 3:4, :3] = 160  # a grey latch half
        painted = np.kron(game, np.ones((4, 4, 1), np.uint8))
        painted[4:20, 12:16, :3] = 5  # painted black
        texture = "minecraft:entity/chest/normal_right"
        rigs = {"Right": {"size": (64, 64), "assumed": False,
                          "faces": [("/lock", 0, 5, (3, 1, 4, 5)), ("/base", 0, 0, (0, 19, 14, 33))]}}
        sources = Sources({texture: Image.fromarray(game, "RGBA")}, {})
        with pack({"assets/minecraft/textures/entity/chest/normal_right.png": Image.fromarray(painted, "RGBA")}) as z, \
                mock.patch("art.entity_uv.match", return_value=(["Right"], 1.0, 1.0, "name")):
            rows = face_audit.entity_faces(sources, z, rigs)
        self.assertEqual([row[3] for row in rows], [(3, 1, 4, 5), (0, 19, 14, 33)])
        self.assertEqual([r for _, _, _, r in face_audit.suspects(rows)], [(3, 1, 4, 5)])

    def test_a_texture_repainted_everywhere_is_not_a_suspect(self):
        rows = [(100.0, 95.0, "minecraft:block/flower", (0, 0, 16, 16)), (20.0, 10.0, "minecraft:block/x", (0, 0, 2, 2))]
        self.assertEqual(face_audit.suspects(rows), [])


if __name__ == "__main__":
    unittest.main()
