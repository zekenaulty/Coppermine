"""Offline checks for the Three Wards pack. No provider call or game installation."""
from collections import deque
import gzip
import hashlib
import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from zipfile import ZipFile

import village_citadel as wards

PLAN = json.loads((Path(__file__).resolve().parents[1]/"docs/village-studio/citadel.json").read_text())


def walk(blocks, start):
    # Only use the shared deck. No jumping gaps, dropping to grade or leaving the wall.
    def clear(x, z):
        return (x,6,z) in blocks and all((x,y,z) not in blocks for y in (7,8))
    queue = deque([start] if clear(*start) else [])
    seen = set(queue)
    while queue:
        x,z = queue.popleft()
        for dx,dz in wards.DIR.values():
            pos = x+dx,z+dz
            if pos not in seen and clear(*pos):
                seen.add(pos)
                queue.append(pos)
    return seen


class WardTests(unittest.TestCase):
    def test_wall_walks(self):
        for style, design in PLAN.items():
            parts = {key:wards.module(style,design,key) for key in wards.MODULES}
            for base,branches in wards.WALL_PATHS.items():
                early = wards.timber(parts[base],design)
                self.assertNotEqual(early,parts[base])
                self.assertEqual(walk(early,(6,6)),walk(parts[base],(6,6)))
                def sockets(blocks):
                    return {pos:cell for pos,cell in blocks.items() if cell[1]}
                for target in [early]+[parts[b] for b in branches]:
                    self.assertEqual(sockets(parts[base]),sockets(target))
            for key, blocks in parts.items():
                self.assertEqual(wards.rotate(wards.rotate(blocks,1),3),blocks)
                ports = {(x,z) for (x,y,z),(_,tag) in blocks.items() if tag and tag["name"]=="coppermine:curtain"}
                self.assertEqual(len(ports),len(wards.MODULES[key]))
                self.assertLessEqual(ports,walk(blocks,(6,6)),(style,key))
            blocks,layout = wards.circuit(style,parts,{})
            centers = {(x+6,z+6) for x,_,z in (row["origin"] for row in layout)}
            self.assertEqual(len(centers),len(layout))
            self.assertLessEqual(centers,walk(blocks,(45,6)),style)

    def test_renovations(self):
        with TemporaryDirectory() as tmp:
            out = Path(tmp)/"wards"
            wards.build(PLAN,out)
            with ZipFile(out/"citadel.zip") as archive:
                self.assertEqual(sum(k.endswith(".nbt") for k in archive.namelist()),171)
                transitions = list(out.glob("*_wall_*.json"))
                self.assertEqual(len(transitions),42)
                for path in transitions:
                    style,pair = path.stem.split("_wall_")
                    delta = json.loads(path.read_text())
                    self.assertTrue(delta["place"])
                    for field,tile in zip(("source","target"),pair.split("_to_")):
                        data = archive.read(f"data/coppermine/structure/wards/{style}/wall/{tile}.nbt")
                        self.assertEqual(delta[field],hashlib.sha256(gzip.decompress(data)).hexdigest())
                for style in wards.STYLES:
                    pool = json.loads(archive.read(f"data/coppermine/worldgen/template_pool/citadel/{style}.json"))
                    self.assertEqual({e["element"]["location"] for e in pool["elements"]},
                                     {f"coppermine:wards/{style}/wall/{key}" for key in wards.MODULES})
                    for kind in wards.FAMILIES:
                        previous = None
                        for stage in range(1,6):
                            key = f"{kind}_{stage}"
                            delta = json.loads((out/f"{style}_{key}.json").read_text())
                            data = archive.read(f"data/coppermine/structure/wards/{style}/{key}.nbt")
                            digest = hashlib.sha256(gzip.decompress(data)).hexdigest()
                            self.assertEqual(previous,delta["source"])
                            self.assertEqual(digest,delta["target"])
                            self.assertNotEqual(previous,digest)
                            self.assertEqual(len(delta["place"]),sum(delta["needed"].values()))
                            if previous:
                                self.assertIn([22,0,0],delta["keep"])
                            previous = digest


if __name__ == "__main__":
    unittest.main()
