"""Verify profile aliases, the exported identity and launcher handoff without downloads or a client."""
import contextlib
import io
import json
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path
from unittest.mock import patch

import guidance
import play_client


class CoppermineReleaseTests(unittest.TestCase):
    def setUp(self):
        self.base, self.mods = guidance.lock_data()
        self.game = guidance.PROFILES[guidance.GAME]
        self.meta = (self.game / "src/main/resources/META-INF/neoforge.mods.toml").read_text(encoding="utf-8")
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)

    def runtime(self, metadata=None):
        jar = self.root / "build/copper-release/libs" / guidance.runtime_name(self.base)
        jar.parent.mkdir(parents=True, exist_ok=True)
        with zipfile.ZipFile(jar, "w") as archive:
            archive.writestr("META-INF/neoforge.mods.toml", metadata or self.meta)
            archive.writestr("dev/zythis/coppermine/Copperline.class", b"fixture")
            archive.writestr("coppermine.mixins.json", b"{}")
            archive.writestr("coppermine.sorting.mixins.json", b"{}")
        return jar

    def test_alias_and_default_choose_the_same_game_without_selecting_the_pilot(self):
        self.assertEqual(self.base["name"], "Create: Coppermine")
        self.assertEqual(guidance.lock_data("demo"), guidance.lock_data("coppermine"))
        self.assertEqual(guidance.lock_data("demo"), (self.base, self.mods))
        self.assertNotEqual(self.base["name"], guidance.lock_data("guidance")[0]["name"])
        for args in ([], ["--profile", "demo"], ["--profile", "coppermine"]):
            with patch.object(sys, "argv", ["guidance.py", "verify", *args]), patch.object(guidance, "verify") as verify:
                guidance.main()
                verify.assert_called_once_with(self.base, self.mods, guidance.ROOT / ".local/mod-cache/coppermine", strict=False)

    @patch.dict("os.environ", COPPERMINE_OFFLINE="1")
    def test_offline_profile_never_fetches_a_missing_pin(self):
        self.assertEqual(guidance.gradle().count("--offline"), 1)
        self.assertEqual(guidance.gradle(offline=True).count("--offline"), 1)
        with patch("subprocess.run") as network, self.assertRaisesRegex(ValueError, "missing.jar"):
            guidance.sync(self.base, [dict(filename="missing.jar")], self.root)
        network.assert_not_called()

    def test_old_cache_is_read_only_and_extra_files_are_ignored(self):
        old = self.root / "demo"
        new = self.root / "coppermine"
        old.mkdir()
        (old / "extra.jar").write_bytes(b"unlocked")
        pin = old / "pinned.jar"
        pin.write_bytes(b"pinned")
        mods = [dict(filename=pin.name, sha256=guidance.digest(pin))]
        with patch.object(guidance, "verify"), patch("subprocess.run") as network:
            guidance.sync(self.base, mods, new, legacy_cache=old)
            network.assert_not_called()
        self.assertEqual([p.name for p in new.iterdir()], [pin.name])
        self.assertEqual((new / pin.name).read_bytes(), b"pinned")
        (new / pin.name).write_bytes(b"modified")
        self.assertEqual(pin.read_bytes(), b"pinned")
        self.assertTrue((old / "extra.jar").exists())

    def test_export_and_immutable_launch_use_same_runtime_and_version(self):
        source = self.root / "coppermine"
        overrides = source / "overrides/config"
        overrides.mkdir(parents=True)
        (overrides / "defaults.toml").write_text("enabled=true")
        (source / "mods.lock.json").write_text(json.dumps({"mods": self.mods}), encoding="utf-8")
        jar = self.runtime()
        version = self.base["version"]
        self.assertEqual(jar.name, f"coppermine-{version}.jar")
        with patch.object(guidance, "ROOT", self.root), patch.dict(guidance.PROFILES, coppermine=source), \
                patch("subprocess.run") as run, patch.object(guidance, "lock_data", return_value=(self.base, self.mods)), \
                contextlib.redirect_stdout(io.StringIO()):
            guidance.build(self.base, self.mods, "demo")
            digest = play_client.stage()
            self.assertEqual(digest, play_client.stage())
            self.assertEqual(digest, guidance.digest(jar))
            self.assertTrue(all("-Pcoppermine" in call.args[0] for call in run.call_args_list[1:]))
            staged = self.root / ".local/play-runtime" / digest / jar.name
            self.assertEqual(staged.read_bytes(), jar.read_bytes())
            with zipfile.ZipFile(self.root / "dist" / f"create-coppermine-{version}.zip") as archive:
                manifest = json.loads(archive.read("manifest.json"))
                self.assertEqual((manifest["name"], manifest["version"]), ("Create: Coppermine", version))
                self.assertEqual([n for n in archive.namelist() if n.endswith(".jar")], ["overrides/mods/" + jar.name])
                self.assertEqual(archive.read("overrides/mods/" + jar.name), staged.read_bytes())
            (overrides.parent / "mods").mkdir()
            (overrides.parent / "mods/previous.jar").write_bytes(b"old")
            with self.assertRaisesRegex(ValueError, "overrides/mods"):
                guidance.build(self.base, self.mods)

    def test_renderers_stay_off_servers_and_shader_packs_are_launcher_files(self):
        client = {m["id"]: m for m in self.mods if m.get("side") == "client"}
        self.assertEqual(set(client), {"sodium", "iris", "colorwheel", "fusion"})
        self.assertFalse(set(client) & {m["id"] for m in guidance.server_mods(self.mods)})
        # Iris 1.8.14-beta.1 is published against exactly this Sodium.
        self.assertEqual((client["iris"]["version"], client["sodium"]["version"]),
                         ("1.8.14-beta.1+mc1.21.1", "0.8.13+mc1.21.1"))
        shaders = guidance.shader_packs()
        self.assertEqual([s["id"] for s in shaders], ["complementary-reimagined", "makeup-ultra-fast"])
        overrides = self.game / "overrides"
        # Complementary's license allows a modpack to reference its CurseForge file, not to carry the ZIP.
        self.assertFalse((overrides / "shaderpacks").exists())
        self.runtime()
        with patch.object(guidance, "ROOT", self.root), patch("subprocess.run"), \
                contextlib.redirect_stdout(io.StringIO()):
            guidance.build(self.base, self.mods)
        with zipfile.ZipFile(self.root / "dist" / guidance.archive_name(self.base)) as archive:
            files = json.loads(archive.read("manifest.json"))["files"]
        self.assertEqual({(f["projectID"], f["fileID"]) for f in files},
                         {(m["projectID"], m["fileID"]) for m in self.mods + shaders})
        # Iris's own defaults, K and R, belong to the skill trees and the golem link.
        keys = dict(line[4:].split(":", 1) for line in (overrides / "config/defaultoptions/keybindings.txt")
                    .read_text(encoding="utf-8").splitlines() if ":" in line)
        self.assertEqual({k: v for k, v in keys.items() if k.startswith("iris.")},
                         {"iris.keybind.shaderPackSelection": "key.keyboard.o",
                          "iris.keybind.toggleShaders": "key.keyboard.f8",
                          "iris.keybind.reload": "key.keyboard.unknown"})

    def test_controls_search_finds_every_coppermine_key(self):
        # Controlling matches plain text against a key's own name only, never its category (#997).
        names = json.loads((guidance.ROOT / "coppermine/src/main/resources/assets/coppermine/lang/en_us.json")
                           .read_text(encoding="utf-8"))
        keys = {key: name for key, name in names.items() if key.startswith("key.coppermine.")}
        self.assertTrue(keys)
        self.assertEqual([key for key, name in keys.items() if "Coppermine" not in name], [])

    def test_mixed_namespace_builds_are_rejected(self):
        for path in ("assets/mycraft/lang/en_us.json", "data/mycraft/recipe/furnace.json",
                     "dev/mycraft/copperline/Copperline.class", "mycraft.sorting.mixins.json"):
            with self.subTest(path=path), zipfile.ZipFile(self.runtime(), "a") as jar:
                jar.writestr(path, b"obsolete")
                with self.assertRaisesRegex(ValueError, "Stale mycraft"):
                    guidance.verify_runtime(jar, self.base)

    def test_stale_identity_and_optional_create_are_rejected(self):
        changes = {
            'displayName="Coppermine"': 'displayName="Copperline"',
            'modId="coppermine"': 'modId="mycraft"',
            f'version="{self.base["version"]}"': 'version="0.0.0"',
            'config="coppermine.sorting.mixins.json"': 'config="mycraft.sorting.mixins.json"',
            '[[dependencies.coppermine]]': '[[dependencies.mycraft]]',
            'modId="create"\ntype="required"': 'modId="create"\ntype="optional"',
        }
        for change, replacement in changes.items():
            bad = self.meta.replace(change, replacement)
            with self.subTest(change=change), zipfile.ZipFile(self.runtime(bad)) as jar:
                with self.assertRaises(ValueError):
                    guidance.verify_runtime(jar, self.base)

    def test_journeymap_pin_configs_and_keybindings_do_not_conflict(self):
        by_id = {m["id"]: m for m in self.mods}
        self.assertIn("ftbchunks", by_id)
        self.assertIn("journeymap", by_id)
        jm = by_id["journeymap"]
        self.assertEqual((jm["version"], jm["projectID"], jm["fileID"]), ("1.21.1-6.0.11", 32274, 10140858))
        self.assertEqual(jm["sha256"], "4dcafef3a117c7d6a2580e4f9e774241b6a6ba83ec814b1aac3a52130b669eb2")

        overrides = self.game / "overrides"
        jm_server = json.loads((overrides / "journeymap/server/6.0/journeymap.server.global.config").read_text(encoding="utf-8"))
        for key, value in {
            "caveMapping": "ALL",
            "surfaceMapping": "ALL",
            "caveRenderRange": "2",
            "mobRadarEnabled": "false",
            "seeUndergroundPlayers": "NONE",
            "teleport": "OPS",
            "radarLateralDistance": "96",
            "radarVerticalDistance": "32",
            "configVersion": "6.0.11",
        }.items():
            self.assertEqual(jm_server[key], value, key)

        ftb_world = (overrides / "config/ftbchunks-world.snbt").read_text(encoding="utf-8")
        self.assertRegex(ftb_world, r'^\s*\{\s*force_loading:\s*\{\s*force_load_mode:\s*"always"\s*\}\s*\}\s*$')
        ftb_client = (overrides / "config/ftbchunks-client.snbt").read_text(encoding="utf-8")
        self.assertRegex(ftb_client, r"minimap:\s*\{\s*enabled:\s*false\s*\}")
        self.assertRegex(ftb_client, r"waypoints:\s*\{\s*death_waypoints:\s*false\s*\}")

        keys = {}
        for line in (overrides / "config/defaultoptions/keybindings.txt").read_text(encoding="utf-8").splitlines():
            if line.startswith("key_key."):
                name, binding = line[len("key_"):].split(":", 1)
                keys[name] = binding
        expected = {
            "key.ftbchunks.map": "key.keyboard.m",
            "key.ftbchunks.claim_manager": "key.keyboard.m:SHIFT",
            "key.ftbchunks.minimap.zoomIn": "key.keyboard.unknown",
            "key.ftbchunks.minimap.zoomOut": "key.keyboard.unknown",
            "key.journeymap.map_toggle_alt": "key.keyboard.j",
            "key.journeymap.minimap_toggle_alt": "key.keyboard.j:CONTROL",
            "key.journeymap.minimap_preset": "key.keyboard.right.bracket",
            "key.journeymap.zoom_in": "key.keyboard.equal",
            "key.journeymap.zoom_out": "key.keyboard.minus",
            "key.journeymap.toggle_entity_names": "key.keyboard.unknown",
            "key.journeymap.hold_entity_names": "key.keyboard.unknown",
            # R over a slot shows JEI's recipes; sorting stays on middle click (#389).
            "key.jei.showRecipe": "key.keyboard.r",
            "key.jei.showUses": "key.keyboard.u",
            "key.invtweaks_sort_either.desc": "key.mouse.middle",
            "key.coppermine.sort_hovered": "key.keyboard.unknown",
            "key.curios.open.desc": "key.keyboard.g",
            "key.coppermine.harness_engage": "key.keyboard.h",
        }
        for name, binding in expected.items():
            self.assertEqual(keys.get(name), binding, name)

        # These shipped defaults replace the ones in code, so a clash has to be fixed here too (#535).
        curios = {binding for name, binding in keys.items() if name.startswith("key.curios.")} - {"key.keyboard.unknown"}
        self.assertEqual([name for name, binding in keys.items() if name.startswith("key.coppermine.") and binding in curios], [])

        # A saved G moves to H once, so nothing else the pack ships may use H (#997).
        self.assertEqual([name for name, binding in keys.items() if binding.split(":")[0] == "key.keyboard.h"],
                         ["key.coppermine.harness_engage"])

        jm_ingame = {
            name: binding for name, binding in keys.items()
            if name.startswith("key.journeymap.") and not name.startswith("key.journeymap.fullscreen")
            and binding != "key.keyboard.unknown"
        }
        other = {
            name: binding for name, binding in keys.items()
            if binding != "key.keyboard.unknown" and (
                name.startswith(("key.ftbchunks.", "key.invtweaks_", "key.curios.", "key.coppermine."))
                or name == "key.playerlist"
            )
        }
        for jm_name, jm_bind in jm_ingame.items():
            for other_name, other_bind in other.items():
                self.assertNotEqual(jm_bind, other_bind, f"{jm_name} conflicts with {other_name} on {jm_bind}")


if __name__ == "__main__":
    unittest.main()
