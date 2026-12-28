"""Tests for entity_uv (traced boxes, matching) and facesheet (Skin Lab-style work sheets). Offline."""
import unittest

from PIL import Image

from art import entity_uv, facesheet
from art.canvas_guides import box_faces


def rig_from_boxes(box_list, size=(64, 64)):
    """A rig as entity_uv.load gives it, built from boxes the way the game unfolds them."""
    faces = []
    for part, u, v, w, h, d in box_list:
        for index, (_, x0, y0, x1, y1) in enumerate(box_faces(u, v, w, h, d)):
            faces.append((part, 0, index, (x0, y0, x1, y1)))
    return {"size": size, "assumed": False, "faces": faces}


def painted(size, rects, colour=(200, 120, 60, 255)):
    image = Image.new("RGBA", size, (0, 0, 0, 0))
    for rect in rects:
        image.paste(Image.new("RGBA", (rect[2] - rect[0], rect[3] - rect[1]), colour), rect[:2])
    return image


def entity_uv_faces(box):
    from art.canvas_guides import box_faces
    return box_faces(*box[1:])


class EntityUvTest(unittest.TestCase):
    def test_boxes_come_back_from_their_faces_and_shared_boxes_merge(self):
        rig = rig_from_boxes([("/head", 0, 0, 8, 10, 8), ("/left_leg", 0, 22, 4, 12, 4), ("/right_leg", 0, 22, 4, 12, 4)])
        self.assertEqual(entity_uv.boxes(rig), [("head", 0, 0, 8, 10, 8), ("left leg + right leg", 0, 22, 4, 12, 4)])

    def test_matching_prefers_the_named_model_and_checks_shape(self):
        rigs = {"CowModel.createBodyLayer": rig_from_boxes([("/body", 0, 0, 8, 8, 8)], (64, 32)),
                "BannerRenderer.createBodyLayer": rig_from_boxes([("/flag", 0, 0, 8, 8, 8)], (64, 64))}
        image = painted((64, 32), [(8, 0, 24, 8), (0, 8, 32, 16)])
        rig_list, recall, _, how = entity_uv.match("minecraft:entity/cow/cow", image, rigs)
        self.assertEqual((rig_list, how), (["CowModel.createBodyLayer"], "name"))
        self.assertGreater(recall, 0.99)
        self.assertFalse(entity_uv.fits(["BannerRenderer.createBodyLayer"], rigs, image, "minecraft:entity/cow/cow"))

    def test_layers_take_their_base_as_anchor_and_legends_keep_painted_boxes_only(self):
        rigs = {"VillagerModel.createBodyModel": dict(rig_from_boxes([("/head", 0, 0, 8, 10, 8), ("/jacket", 0, 38, 8, 20, 6)]),
                                                      assumed=True)}
        image = painted((64, 64), [(6, 44, 14, 64)])  # only the robe's faces are painted
        extras = entity_uv.plan_extras("minecraft:entity/villager/profession/farmer", image, rigs)
        self.assertEqual(extras["anchors"], ["minecraft:entity/villager/villager"])
        self.assertEqual([b[0] for b in extras["boxes"]], ["robe"])
        self.assertIsNone(entity_uv.layer_base("minecraft:entity/villager/villager"))
        # A mob's own layers anchor on its skin; the skin itself and similar names stand alone.
        self.assertEqual(entity_uv.layer_base("minecraft:entity/pig/pig_saddle"), "minecraft:entity/pig/pig")
        self.assertEqual(entity_uv.layer_base("minecraft:entity/spider_eyes"), "minecraft:entity/spider/spider")
        self.assertIsNone(entity_uv.layer_base("minecraft:entity/pig/pig"))
        self.assertIsNone(entity_uv.layer_base("minecraft:entity/skeleton/stray"))


    def test_a_lone_quad_is_a_flat_box_whose_front_is_that_quad(self):
        rig = {"size": (16, 16), "assumed": False, "faces": [("/front", 0, 0, (1, 0, 15, 16)), ("/back", 0, 0, (1, 0, 15, 16))]}
        found = entity_uv.boxes(rig)
        self.assertEqual(found, [("front + back", 1, 0, 14, 16, 0)])
        front = [f for f in entity_uv_faces(found[0]) if f[0] == "front"][0]
        self.assertEqual(front[1:], (1, 0, 15, 16))

class FaceSheetTest(unittest.TestCase):
    def test_a_sheet_packs_back_into_the_same_uv_rectangles(self):
        source = painted((64, 64), [(8, 8, 16, 18)], (220, 40, 40, 255))  # the head's front face only
        source.paste(Image.new("RGBA", (8, 8), (40, 40, 220, 255)), (8, 0))  # and its top
        faces = facesheet.faces([("head", 0, 0, 8, 10, 8)], source)
        self.assertEqual([label for label, _ in faces], ["head top", "head front"])
        atlas = facesheet.pack(facesheet.sheet(faces, source), faces, source)
        self.assertEqual(atlas.size, (1024, 1024))
        self.assertEqual(atlas.getpixel((12 * 16, 12 * 16)), (220, 40, 40))
        self.assertEqual(atlas.getpixel((12 * 16, 4 * 16)), (40, 40, 220))
        self.assertEqual(atlas.getpixel((40 * 16, 40 * 16)), (255, 0, 255))  # no face here

    def test_cells_list_every_face_once_inside_the_canvas(self):
        source = painted((64, 64), [(0, 0, 64, 64)])
        faces = facesheet.faces([("head", 0, 0, 8, 10, 8), ("body", 16, 20, 8, 12, 6)], source)
        columns, rows, cell, slots = facesheet.layout(faces)
        self.assertEqual(len(slots), 12)
        for x, y, w, h in slots:
            self.assertTrue(0 <= x and x + w <= 1024 and 0 <= y and y + h <= 1024)

    def test_faces_are_cropped_to_what_the_layer_paints_unless_alone(self):
        badge = painted((64, 64), [(10, 12, 12, 15)])  # a 2x3 badge on the head's 8x10 front face: shown whole
        self.assertEqual(facesheet.faces([("head", 0, 0, 8, 10, 8)], badge), [("head front", (8, 8, 16, 18))])
        straps = painted((64, 64), [(10, 12, 12, 15), (0, 8, 8, 18), (17, 9, 19, 12)])  # three faces: cropped
        self.assertEqual(facesheet.faces([("head", 0, 0, 8, 10, 8)], straps),
                         [("head right", (0, 8, 8, 18)), ("head front", (10, 12, 12, 15)), ("head left", (17, 9, 19, 12))])


if __name__ == "__main__":
    unittest.main()
