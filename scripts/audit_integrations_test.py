"""Focused fixtures for audit_integrations.py, independent of the checkout."""

import json
import unittest

import audit_integrations as audit


class JadeNamesTest(unittest.TestCase):
    java = """
        r.registerBlockDataProvider(Both.INSTANCE, Furnace.class);
        r.registerBlockComponent(Both.INSTANCE, Block.class);
        r.registerBlockComponent(
            Client.INSTANCE, Block.class);
        // r.registerBlockComponent(Unused.INSTANCE, Block.class);
        enum Both {
            INSTANCE;
            final ResourceLocation id = ResourceLocation.fromNamespaceAndPath("coppermine", "fuel");
            public ResourceLocation getUid() { return id; }
        }
        enum Client {
            INSTANCE;
            public ResourceLocation getUid() {
                return ResourceLocation.fromNamespaceAndPath("coppermine", "guide");
            }
        }
        enum Unused {
            INSTANCE;
            public ResourceLocation getUid() {
                return ResourceLocation.fromNamespaceAndPath("coppermine", "unused");
            }
        }
    """
    lang = {"config.jade.plugin_coppermine.fuel": "Fuel", "config.jade.plugin_coppermine.guide": "Guide"}

    def test_registered_ids_only_and_shared_provider_once(self):
        self.assertEqual(audit.jade_names(self.java, self.lang), {
            "Both": "config.jade.plugin_coppermine.fuel",
            "Client": "config.jade.plugin_coppermine.guide",
        })

    def test_missing_or_empty_names(self):
        for key in self.lang:
            with self.subTest(key=key), self.assertRaisesRegex(ValueError, key):
                audit.jade_names(self.java, {**self.lang, key: " "})
        with self.assertRaisesRegex(ValueError, "plugin_coppermine.unused"):
            audit.jade_names(self.java.replace("// ", ""), self.lang)

    def test_unresolved_uid_or_registration_never_silently_skipped(self):
        for expr in ("return computeId();", "return other;"):
            with self.subTest(expr=expr), self.assertRaisesRegex(ValueError, "Both.getUid"):
                audit.jade_names(self.java.replace("return id;", expr), self.lang)
        with self.assertRaisesRegex(ValueError, "unsupported registration"):
            audit.jade_names(self.java.replace("Client.INSTANCE", "new Client()"), self.lang)


class MixinCountsTest(unittest.TestCase):
    def setUp(self):
        self.main = audit.MAIN + "main.mixins.json"
        self.test = audit.TEST + "test.mixins.json"
        self.files = {
            audit.MAIN + "META-INF/neoforge.mods.toml": '[[mixins]]\nconfig="main.mixins.json"',
            "build.gradle": r"""line == 'config="main.mixins.json"' ? line + '\n[[mixins]]\nconfig="test.mixins.json"' : line""",
            self.main: json.dumps({"package": "example", "mixins": ["A"], "client": ["client.B"]}),
            self.test: json.dumps({"package": "test", "mixins": ["C"]}),
            audit.SRC + "main/java/example/A.java": "",
            audit.SRC + "main/java/example/client/B.java": "",
            audit.SRC + "testmixin/java/test/C.java": "",
        }

    def counts(self):
        return audit.mixin_counts(set(self.files), self.files.__getitem__)

    def test_count_sides_and_test_config_separately(self):
        self.assertEqual(self.counts(), {
            self.main: {"mixins": 1, "client": 1, "server": 0},
            self.test: {"mixins": 1, "client": 0, "server": 0},
        })

    def test_unwired_config(self):
        self.files["build.gradle"] = ""
        with self.assertRaisesRegex(ValueError, "test.mixins.json"):
            self.counts()

    def test_valid_toml_can_miss_literal_gradle_filter(self):
        path = audit.MAIN + "META-INF/neoforge.mods.toml"
        self.files[path] = self.files[path].replace("config=", "config = ")
        with self.assertRaisesRegex(ValueError, "test.mixins.json"):
            self.counts()

    def test_missing_source(self):
        del self.files[audit.SRC + "main/java/example/client/B.java"]
        with self.assertRaisesRegex(ValueError, "missing .*client/B.java"):
            self.counts()

    def test_missing_entry(self):
        self.files[audit.SRC + "main/java/example/client/B.java"] = "@Mixin(Block.class) class B {}"
        self.files[self.main] = json.dumps({"package": "example", "mixins": ["A"]})
        with self.assertRaisesRegex(ValueError, "Unregistered mixin .*client/B.java"):
            self.counts()

    def test_bad_list_or_duplicate(self):
        for entries in ("C", ["C", "C"]):
            self.files[self.test] = json.dumps({"package": "test", "mixins": entries})
            with self.subTest(entries=entries), self.assertRaisesRegex(ValueError, "invalid|duplicate"):
                self.counts()


if __name__ == "__main__":
    unittest.main()
