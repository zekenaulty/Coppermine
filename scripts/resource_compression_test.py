"""Resource generation checks that don't require an installed Minecraft client."""
import json
from pathlib import Path
import tempfile
import unittest

import resource_compression as compression


class ResourceCompressionTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.out = Path(tmp.name)
        self.manifest = self.out / "sources.json"

    def build(self, config):
        self.manifest.write_text(json.dumps(config), encoding="utf-8")
        compression.generate(self.manifest, self.out)

    def read(self, path):
        return json.loads((self.out / path).read_text(encoding="utf-8"))

    def test_register_block_or_sprite_once(self):
        self.build({"test:rock": {}, "test:gem": {"item": True, "from": ["test:chip"]}})
        registry = self.read("data/coppermine/copperline/compression.json")
        self.assertEqual(registry[1]["base"], ["test:chip", "test:gem"])
        blocks = self.read("data/coppermine/tags/block/compressed_resources.json")["values"]
        self.assertEqual(len(blocks), 18)
        for family, kind in zip(registry, ["block", "item"]):
            source = family["base"][-1]
            previous = source
            self.assertEqual(len(family["tiers"]), 9)
            for tier, name in enumerate(family["tiers"], 1):
                block = "coppermine:" + name
                self.assertIn(block, blocks)
                model = self.read(f"assets/coppermine/models/block/{name}.json")
                self.assertEqual(model["parent"], f"coppermine:block/compression/{kind}")
                self.assertEqual(model["textures"]["material"], source.replace(":", f":{kind}/"))
                self.assertEqual(model["textures"]["frame"], f"coppermine:block/compression/frame_{tier}")
                self.assertEqual(self.read(f"assets/coppermine/models/item/{name}.json")["parent"], f"coppermine:block/{name}")
                pack = self.read(f"data/coppermine/recipe/compression/pack/{name}_manual_only.json")
                self.assertEqual(pack["key"]["#"]["items"], previous)
                self.assertEqual(pack["result"], {"id": block})
                unpack = self.read(f"data/coppermine/recipe/compression/unpack/{name}.json")
                self.assertEqual(unpack["result"], {"id": previous, "count": 9})
                book = self.read(f"data/coppermine/advancement/recipes/compression/{name.rsplit('_', 1)[0]}.json")
                self.assertIn("coppermine:compression/pack/" + name + "_manual_only", book["rewards"]["recipes"])
                self.assertIn("coppermine:compression/unpack/" + name, book["rewards"]["recipes"])
                previous = block
        frames = (self.out / "assets/coppermine/textures").rglob("*.png")
        self.assertEqual(len({p.read_bytes() for p in frames}), 9)

    def test_ambiguous_steps_or_unsafe_ids_are_rejected(self):
        for inputs in [{"a:ore": {}, "b:ore": {}},
                       {"a:rock": {}, "b:gem": {"from": ["a:rock"]}},
                       {"a:ore": {"name": "../../leak"}},
                       {"a:ore": {"sprite": "item"}}]:
            with self.subTest(inputs=inputs), self.assertRaises(ValueError):
                self.build(inputs)
