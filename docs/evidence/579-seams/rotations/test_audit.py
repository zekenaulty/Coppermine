"""Local checks with numeric arrays and dictionaries. No calls to creative or hosted services."""
import copy
import itertools
import json
import unittest
from types import SimpleNamespace as NS

import numpy as np

import audit as a


class Rotation(unittest.TestCase):
    def test_north_top_clockwise(self):
        # North is row zero. A positive quarter turn sends north-west to north-east.
        cells = np.arange(1, 10).reshape(3, 3)
        original = cells.copy()
        for degrees, north, east, south, west in [
            (0,   [1,2,3], [3,6,9], [7,8,9], [1,4,7]),
            (90,  [7,4,1], [1,2,3], [9,6,3], [7,8,9]),
            (180, [9,8,7], [7,4,1], [3,2,1], [9,6,3]),
            (270, [3,6,9], [9,8,7], [1,4,7], [3,2,1]),
        ]:
            np.testing.assert_equal(np.array(a.borders(cells, 0, degrees)), [north, south])
            np.testing.assert_equal(np.array(a.borders(cells, 1, degrees)), [west, east])
        np.testing.assert_array_equal(cells, original)
        for axis, angle in [(0, 45), (2, 90), (0, 360)]:
            self.assertRaises(ValueError, a.borders, cells, axis, angle)

    def test_ordered_and_cross_axis(self):
        tool = NS(STEP_FLOOR=2., texel_grid=lambda steps: 1)
        cells = np.array([[0,2,4],[1,3,5],[9,11,13]], dtype=float)[:, :, None]
        pairs = a.measure(cells, tool)
        self.assertEqual((len(pairs), sum(i==j for k,i,j in pairs)), (32,8))
        # Row steps are 1 and 8, column steps 2 and 2. Use 4.5 for differing axes.
        self.assertEqual(pairs[0,0,0], 2.)
        self.assertEqual(pairs[0,0,90], round(((0**2+10**2+13**2)/3)**.5/4.5,3))
        self.assertNotEqual(pairs[0,0,90], pairs[0,90,0])
        # Rotating a north-south arrangement counterclockwise preserves the measurement.
        for i,j in itertools.product(a.ANGLES, repeat=2):
            self.assertEqual(pairs[0,i,j], pairs[1,(i-90)%360,(j-90)%360])

    def test_floor_and_sign(self):
        cells = np.array([[0,1,2],[0,1,2],[0,1,2]], dtype=np.float64)[:, :, None]
        pairs = a.measure(cells, NS(STEP_FLOOR=2., texel_grid=lambda _:1))
        self.assertEqual(pairs[1,0,0],1.)
        self.assertEqual(pairs[1,180,0],0.)

    def test_remain_below_or_exact_limit(self):
        def outcome(x,y):
            keys = set(itertools.product((0,1),a.ANGLES,a.ANGLES))
            return {r["flag"] for r in a.ranked_rows(64,"sand",dict.fromkeys(keys,x),dict.fromkeys(keys,y))}
        for x, y, expected in [(1.6,0,0), (1.601,.7,1), (2.7,2,0), (2.701,2,1), (2.5,2,0)]:
            self.assertEqual(outcome(x,y), {expected})
        with self.assertRaises(ValueError):
            list(a.ranked_rows(64, "sand", {}, {}))


class Inputs(unittest.TestCase):
    def test_wrong_model_or_state(self):
        tag = "minecraft:block/dirt"
        model = {"parent":"minecraft:block/cube_all","textures":{"all":tag}}
        state = {"variants":{"":[{"model":tag}] + [{"model":tag,"y":y} for y in (90,180,270)]}}
        a.check_state("dirt", state, model)
        for delta in ({"uvlock":True}, {"x":90}, {"y":270}, {"weight":2}, {"model":tag+"_other"}):
            changed = copy.deepcopy(state)
            changed["variants"][""][1].update(delta)
            self.assertRaises(ValueError, a.check_state, "dirt", changed, model)
        bad = dict(model, parent="minecraft:block/column")
        self.assertRaises(ValueError, a.check_state, "dirt", state, bad)
        state["variants"][""].pop()
        self.assertRaises(ValueError, a.check_state, "dirt", state, model)

    def test_filters_metadata_and_coverage(self):
        meta = {"pack":{"pack_format":34, "description":"Copper & Canvas test 0030 (64x)"}}
        files = sorted(a.TEXTURES)+["misc"+str(i) for i in range(4511-len(a.TEXTURES))]
        z = NS(namelist=lambda:files, read=lambda name:json.dumps(meta))
        a.check_pack(z,64)
        self.assertRaises(ValueError,a.check_pack,z,32)
        for bad in (files[0], "assets/minecraft/models/block/dirt.json",
                    "over/assets/minecraft/blockstates/sand.json", files[0]+".mcmeta"):
            files[-1]=bad
            self.assertRaises(ValueError,a.check_pack,z,64)
        files[-1]="other"
        meta["filter"]={}
        self.assertRaises(ValueError,a.check_pack,z,64)
        del meta["filter"]
        files[0]="missing"
        self.assertRaises(ValueError,a.check_pack,z,64)

    def test_recorded_pair_coverage(self):
        import csv
        import io
        table = (a.ROOT / "recorded/ranked.csv").read_bytes()
        rows = list(csv.DictReader(io.StringIO(table.decode())))
        self.assertEqual(len(rows),1920)
        keys = {(r['size'],r['texture'],r['direction'],r['first_y'],r['second_y']) for r in rows}
        self.assertEqual(len(keys),1920)
        expected = set(itertools.product(map(str,a.SIZES),a.ALL,("N-S","W-E"),map(str,a.ANGLES),map(str,a.ANGLES)))
        self.assertEqual(keys, expected)
        self.assertEqual(sum(r["pair"]=="straight" for r in rows),480)
        for size, mixed, straight in [("64",50,0),("32",22,0),("16",12,4)]:
            for kind, total in [("mixed",mixed),("straight",straight)]:
                found = sum(int(r["flag"]) for r in rows if r["size"]==size and r["pair"]==kind)
                self.assertEqual(found,total)


if __name__ == "__main__":
    unittest.main()
