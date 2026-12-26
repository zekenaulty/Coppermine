"""Offline walking checks on encoded Landfall cottages, independent of the builder's route."""
import gzip
import io
import unittest

import nbtlib as n

import landfall
from village_citadel import rotate
from village_studio import cells


DIRECTIONS = {"north": (0, -1), "east": (1, 0), "south": (0, 1), "west": (-1, 0)}


def walk(blocks, start):
    """Join matching floor levels at cell edges. A straight tread supplies two half-steps."""
    edges = {}
    for pos, (state, _) in blocks.items():
        x, y, z = pos
        name = state["Name"]
        stair = name.endswith("_stairs")
        if stair and 1 <= y <= 5:
            props = state["Properties"]
            if props.get("half") != "bottom" or props.get("shape") != "straight":
                continue
            dx, dz = DIRECTIONS[props["facing"]]
            sides = {(dx, dz): y, (-dx, -dz): y-1}
        elif y in (0, 5) and name in ("minecraft:oak_planks", "minecraft:stone_bricks", "minecraft:deepslate_bricks"):
            sides = dict.fromkeys(DIRECTIONS.values(), y)
        else:
            continue
        feet = blocks.get((x, y+1, z))
        if feet and (stair or not feet[0]["Name"].endswith("_carpet")):
            continue
        if (x, y+2, z) not in blocks and (x, y+3, z) not in blocks:
            edges[pos] = sides

    todo = [start] if start in edges else []
    seen = set(todo)
    while todo:
        x, y, z = todo.pop()
        for (dx, dz), level in edges[x, y, z].items():
            for h in (level, level+1):
                other = x+dx, h, z+dz
                if other not in seen and edges.get(other, {}).get((-dx, -dz)) == level:
                    seen.add(other)
                    todo.append(other)
    return seen


class LandfallStairs(unittest.TestCase):
    def test_street_to_both_floors_and_back(self):
        self.assertEqual(len(landfall.HOMES), 9)
        for job in landfall.HOMES:
            t = landfall.cottage(job)
            landfall.audit_cottage(job, t)
            raw = gzip.decompress((landfall.OUT / f"{job}.nbt").read_bytes())
            self.assertTrue(raw == t.encode(), f"Rebuild landfall/{job}.nbt")
            data = n.File.parse(io.BytesIO(raw))
            resident, = data["entities"]
            self.assertEqual(tuple(resident["blockPos"]), (6, 1, 5))
            self.assertEqual(resident["nbt"]["VillagerData"]["profession"], "minecraft:"+job)
            self.assertIn(landfall.HOMES[job][0], resident["nbt"]["CustomName"])
            blocks = cells(data)
            self.assertNotIn("minecraft:ladder", {s["Name"] for s, _ in blocks.values()})
            for turns in range(4):
                with self.subTest(job=job, turns=turns):
                    # The citadel helper turns a 13-wide plot around (6, 6).
                    def at(x, y, z):
                        for _ in range(turns):
                            x, z = 12-z, x
                        return x, y, z

                    rotated = rotate(blocks, turns)
                    street, loft = at(6, 0, 11), at(3, 5, 6)
                    stops = {street, at(6, 0, 8), at(6, 0, 5), at(3, 0, 5),
                             at(8, 0, 6), at(8, 0, 5), at(8, 0, 4),
                             at(3, 0, 2), at(9, 5, 2), at(9, 5, 6), loft}
                    stops.update(at(3+y, y, 2) for y in range(1, 6))
                    self.assertLessEqual(stops, walk(rotated, street))
                    self.assertLessEqual(stops, walk(rotated, loft))

    def test_bad_tread(self):
        for change in ({"facing": "west"}, {"shape": "inner_left"}, {"half": "top"}):
            with self.subTest(change=change):
                t = landfall.cottage("farmer")
                props = dict(facing="east", half="bottom", shape="straight")
                t.at(6, 3, 2, "spruce_stairs", **(props | change))
                with self.assertRaisesRegex(ValueError, "farmer at .*6, 3, 2"):
                    landfall.audit_cottage("farmer", t)
                broken = cells(n.File.parse(io.BytesIO(t.encode())))
                self.assertNotIn((9, 5, 2), walk(broken, (6, 0, 11)))

    def test_obstructed_or_unsupported_route(self):
        for pos, block in (
            ((3, 1, 2), "barrel"), ((9, 7, 2), "oak_log"),  # landings
            ((5, 5, 2), "oak_planks"),  # clears a standing body, catches it in motion
            ((6, 2, 2), "air"), ((7, 6, 3), "air"),  # support and guard
            ((3, 2, 5), "oak_fence"), ((8, 1, 4), "ladder"), ((9, 5, 4), "air"),
        ):
            with self.subTest(pos=pos):
                t = landfall.cottage("mason")
                t.at(*pos, block)
                with self.assertRaises(ValueError):
                    landfall.audit_cottage("mason", t)

    def test_arch_stays_open_without_operating_a_door(self):
        for opened in ("true", "false"):
            t = landfall.cottage("fisherman")
            for y, half in ((1, "lower"), (2, "upper")):
                t.at(6, y, 8, "oak_door", facing="south", half=half, open=opened)
            with self.assertRaisesRegex(ValueError, "fisherman at .*6, 1, 8"):
                landfall.audit_cottage("fisherman", t)


if __name__ == "__main__":
    unittest.main()
