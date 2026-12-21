"""Offline classification and inventory contract tests."""
import csv
from io import StringIO
from pathlib import Path
import tempfile
import unittest

try:
    import entity_textures as entities
except ModuleNotFoundError as error:
    if error.name != "PIL":
        raise
    raise unittest.SkipTest("The optional texture tools require Pillow") from None


def inventory(*textures):
    data = StringIO()
    writer = csv.writer(data)
    writer.writerow(entities.HEADER)
    for name, digest in textures:
        namespace, path = name.split(":")
        writer.writerow((namespace, path.split("/")[0], path, 64, 32, False, "Check UV layout", "fixture", digest))
    data.seek(0)
    return data


class EntityTests(unittest.TestCase):
    def test_villager_composites(self):
        for family in ("villager", "zombie_villager"):
            for namespace, path, layer in (("minecraft", "type/taiga", "biome"),
                                           ("minecraft", "profession_level/emerald", "profession_level"),
                                           ("coppermine", "profession/miller", "profession")):
                result = entities.classify(namespace, f"entity/{family}/{path}")
                self.assertEqual((family, layer, path.split("/")[-1], "VillagerProfessionLayer"), result[:4])

    def test_distinct_layers_and_unknown_namespaces(self):
        for path, layer in (("entity/creeper/creeper_armor", "charged energy swirl"),
                            ("entity/creeper/creeper", "base"), ("entity/skeleton/bogged_overlay", "overlay"),
                            ("entity/zombie/drowned_outer_layer", "outer"), ("entity/wolf/wolf_black_tame", "tame"),
                            ("entity/horse/horse_markings_white", "markings"), ("entity/llama/decor/red", "decor"),
                            ("entity/fish/tropical_b_pattern_2", "pattern"), ("entity/bed/blue", "object"),
                            ("models/armor/leather_layer_2_overlay", "leggings overlay")):
            self.assertEqual(layer, entities.classify("minecraft", path)[1])
            self.assertEqual(entities.UNKNOWN, entities.classify("other", path)[3])

    def test_copperline_consumers(self):
        self.assertIn("MobileGolemRenderer", entities.classify("coppermine", "entity/bench_golem")[3])
        self.assertIn("unconfirmed", entities.classify("coppermine", "entity/assembly_golem")[4])
        self.assertEqual("livery", entities.classify("coppermine", "entity/slag_warden")[1])
        self.assertEqual("3", entities.classify("coppermine", "models/armor/clockwork_3")[2])

    def test_sorted_hash_peers_across_namespaces_and_families(self):
        textures = [("coppermine:entity/a", "a" * 64), ("minecraft:entity/b", "a" * 64),
                    ("create:models/armor/c", "a" * 64), ("minecraft:entity/d", "b" * 64),
                    ("minecraft:item/a", "a" * 64)]
        rows = entities.report(inventory(*textures))
        self.assertEqual(rows, entities.report(inventory(*reversed(textures))))
        self.assertEqual(4, len(rows))
        self.assertEqual("minecraft:entity/b coppermine:entity/a", rows[0][-1])
        self.assertEqual("", rows[2][-1])

    def test_invalid_or_duplicate_inputs_and_no_clobber(self):
        entry = ("minecraft:entity/a", "c" * 64)
        for source in (StringIO("bad header"), inventory(), inventory(entry, entry),
                       inventory(("coppermine:entity/../a", entry[1])), inventory((entry[0], "bad"))):
            with self.assertRaises(ValueError):
                entities.report(source)
        with tempfile.TemporaryDirectory() as tmp:
            file = Path(tmp) / "inventory.csv"
            content = inventory(entry).read()
            file.write_bytes(content.encode())
            with self.assertRaises(FileExistsError):
                entities.main(["--inventory", str(file), "--out", str(file)])
            self.assertEqual(content.encode(), file.read_bytes())


if __name__ == "__main__":
    unittest.main()
