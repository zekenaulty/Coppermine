"""Fixtures below are constructed in empty temporary directories. No installed game or save is used."""
import gzip
import hashlib
import json
from pathlib import Path
import struct
import subprocess
import sys
import tempfile
import unittest
from unittest import mock
import uuid

import coppermine_client
import reset_preview as rp
import reset_source
from world_files_test import string, tag

ACTOR = "QA_Alpha"
TARGET = "641a4220-ec21-3b77-86b6-9d3780a5d00d"
FRIEND = "00703359-ddec-35fc-b958-e76021f8ff8f"
PARTY = "00000000-0000-4000-8000-000000000001"


def nbt(**fields):
    def value(x):
        if isinstance(x, dict):
            return 10, b"".join(tag(kind, k, data) for k, v in x.items() for kind, data in [value(v)]) + b"\0"
        if isinstance(x, list):
            kind = value(x[0])[0] if x else 0
            return 9, struct.pack(">bi", kind, len(x)) + b"".join(value(v)[1] for v in x)
        if isinstance(x, uuid.UUID):
            return 11, struct.pack(">i", 4) + x.bytes
        if isinstance(x, str):
            return 8, string(x)
        return 3, struct.pack(">i", x)
    return gzip.compress(tag(10, "", value(fields)[1]))


def fixture(root):
    server = coppermine_client.server_dir("demo", root)
    (server / "config").mkdir(parents=True)
    (server / coppermine_client.MARKER).write_text(
        "Made by tools/mcbotty. Deleted and rebuilt by every prepare-server.\n")
    (server / "server.properties").write_text(coppermine_client.SERVER_PROPERTIES.format(
        port=25601, rcon_port=25611, level_type="coppermine:hub", seed=263, password="PRIVATE"))
    world = server / "world"
    for folder in ("data", "playerdata", "ftbteams/player", "ftbteams/party", "ftbquests", "ftbchunks"):
        (world / folder).mkdir(parents=True)
    (world / "session.lock").write_bytes("☃".encode())
    (world / "level.dat").write_bytes(nbt(Data={"DataVersion": 3955, "WorldGenSettings": {"seed": 263}}))
    (world / "coppermine-industrial.json").write_text('{"schema":1,"active":"expert","history":[]}')
    (world / "ftbteams/player" / (TARGET + ".snbt")).write_text(
        '{id: "' + TARGET + '"\n type: "player"\n player_name: "QA_Alpha"\n message_history: ["PRIVATE"]}')
    (world / "playerdata" / (TARGET + ".dat")).write_bytes(player({}))
    return world


def player(proving_ground):
    return nbt(
        DataVersion=3955, UUID=uuid.UUID(TARGET), Inventory=[{"Slot": 3, "id": "minecraft:bucket", "count": 1}],
        EnderItems=[], XpLevel=3, XpP=0, XpTotal=27, Dimension="minecraft:overworld", Pos=[2, 64, 1],
        NeoForgeData={"PlayerPersisted": {"coppermine_proving_ground": proving_ground, "CoppermineCopperline": {
            "PlaytestEquipmentV1": 31, "TravelAtlas": {"Charted": 7, "Discoveries": 3}}}})


def manifest(folder):
    return {p.relative_to(folder): (p.stat().st_ctime_ns, hashlib.sha256(p.read_bytes()).hexdigest())
            for p in folder.rglob("*") if p.is_file()}


@unittest.skipUnless(sys.platform == "linux", "read-only mount/lock checks require Linux")
class OfflinePreview(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.world = fixture(self.root)
        self.people = [ACTOR]

    def baseline(self):
        return rp.baseline("demo", self.people, root=self.root)

    def inspect(self, digest):
        return rp.preview("demo", self.people, ACTOR, digest, root=self.root)

    def test_snapshot_does_not_write_or_report_private_text(self):
        before = manifest(self.root)
        paths = [self.world, self.world / "session.lock", self.world / "playerdata" / (TARGET + ".dat")]
        access_times = [p.stat().st_atime_ns for p in paths]
        result = self.inspect(self.baseline())
        self.assertEqual(access_times, [p.stat().st_atime_ns for p in paths])
        self.assertEqual(before, manifest(self.root))
        self.assertNotIn("PRIVATE", json.dumps(result))
        self.assertNotIn("password", json.dumps(result))
        self.assertEqual(result["target"], TARGET)
        self.assertEqual(result["world"]["seed"], 263)
        self.assertEqual(result["world"]["industrial_journal_active"], "expert")
        self.assertEqual(result["reset"], "refused")
        self.assertEqual(result["player_records"]["dat"]["inventory"][0]["slot"], 3)
        self.assertEqual(result["player_records"]["dat"]["kit_receipt_bits"], 31)
        self.assertFalse(result["player_records"]["dat"]["parked_inventory"])
        self.assertEqual(result["player_records"]["dat"]["charted_chunks"], 7)
        self.assertEqual(result["player_records"]["dat"]["discoveries"], 3)
        self.assertFalse(result["ownership"]["bonds"])

    def test_proving_ground_arrival_departure_and_inconsistent_custody(self):
        saved = {"Inventory": [{"Slot": 1, "id": "minecraft:bucket"}], "EnderItems": []}
        folder = self.world / "playerdata"
        (folder / (TARGET + ".dat_old")).write_bytes(player({"Inside": 1, "Outside": saved, "Kept": saved}))
        (folder / (TARGET + ".dat")).write_bytes(player({"Inside": 0, "Kept": saved}))
        records = self.inspect(self.baseline())["player_records"]
        self.assertTrue(all(r["parked_inventory"] for r in records.values()))
        inside = records["dat_old"]["proving_ground"]
        self.assertTrue(inside["inside"])
        self.assertEqual(inside["outside"]["inventory"][0]["id"], "minecraft:bucket")
        left = records["dat"]["proving_ground"]
        self.assertFalse(left["inside"])
        self.assertIsNone(left["outside"])
        self.assertTrue(left["kept"]["inventory"])
        for bad in ({"Inside": 1}, {"Outside": saved}, {"Inside": 2}):
            with self.assertRaisesRegex(rp.Refused, "custody"):
                rp.proving_ground(bad)

    def test_party_home_bond_credit_and_fallback_are_distinct(self):
        self.people.append("QA_Bravo")
        (self.world / "ftbteams/party" / (PARTY + ".snbt")).write_text(json.dumps(
            dict(id=PARTY, type="party", owner=TARGET, ranks={TARGET: "owner", FRIEND: "member"})))
        (self.world / "ftbquests" / (PARTY + ".snbt")).write_text(json.dumps(
            dict(uuid=uuid.UUID(PARTY).hex, task_progress={}, completed={}, claimed_rewards={"id": 1})))
        (self.world / "ftbchunks" / (PARTY + ".snbt")).write_text(
            '{chunks: {"coppermine:home_ocean": [{x: -3, z: 7, force_loaded: 91L}]}}')
        data = self.world / "data"
        actor = uuid.UUID(TARGET)
        (data / "coppermine_homes.dat").write_bytes(nbt(data={"StarterMembers": [actor], "Homes": [
            {"Owner": uuid.UUID(PARTY), "Home": "OCEAN", "Pos": 64, "Active": 1}]}))
        (data / "coppermine_companions.dat").write_bytes(nbt(data={"Bonds": [
            {"Owner": actor, "Bond": uuid.uuid4(), "BondTicket": uuid.uuid4(), "State": "PACKED"}]}))
        (data / "coppermine_production_mastery.dat").write_bytes(nbt(data={"Production": [
            {"Maker": actor, "Profile": "expert", "Item": "create:shaft", "Units": 16}]}))
        primary = self.world / "playerdata" / (TARGET + ".dat")
        primary.rename(primary.with_suffix(".dat_old"))
        result = self.inspect(self.baseline())
        self.assertEqual(list(result["player_records"]), ["dat_old"])
        self.assertEqual(result["effective_team"], PARTY)
        team = result["teams"][PARTY]
        self.assertIn(FRIEND, team["members"])
        self.assertEqual(team["quests"]["claimed_rewards"], 1)
        self.assertTrue(team["claims"][0]["force_requested"])
        self.assertEqual(team["claims"][0]["x"], -3)
        self.assertTrue(result["ownership"]["starter_member"])
        self.assertEqual(result["ownership"]["homes"][0]["arrival"], [0, 64, 0])
        self.assertEqual(result["ownership"]["bonds"][0]["state"], "PACKED")
        self.assertEqual(result["ownership"]["production"][0]["units"], 16)

    def test_unknown_actor_and_stale_world_refused(self):
        digest = self.baseline()
        with self.assertRaises(rp.Refused):
            rp.preview("demo", self.people, "QA_Other", digest, root=self.root)
        (self.world / "data" / "opaque.dat").write_bytes(b"changed")
        with self.assertRaisesRegex(rp.Refused, "stale"):
            self.inspect(digest)
        (self.world / "playerdata" / (FRIEND + ".dat")).write_bytes(b"PRIVATE")
        with self.assertRaisesRegex(rp.Refused, "unexpected actor"):
            self.baseline()

    def test_refuses_malformed_personal_records_without_writes(self):
        (self.world / "playerdata" / (TARGET + ".dat")).write_bytes(b"PRIVATE")
        before = manifest(self.root)
        with self.assertRaises(rp.Refused) as why:
            self.inspect(self.baseline())
        self.assertNotIn("PRIVATE", str(why.exception))
        self.assertEqual(before, manifest(self.root))

    def test_mid_read_change_prevents_result(self):
        digest = self.baseline()
        read = rp.inspect_files

        def interrupted(*args):
            result = read(*args)
            (self.world / "data" / "new.dat").write_bytes(b"unexpected")
            return result

        with mock.patch.object(rp, "inspect_files", interrupted), self.assertRaisesRegex(rp.Refused, "changed"):
            rp._inspect("demo", self.people, self.root, ACTOR, digest)

    def test_entry_budget_applies_before_sorting(self):
        with mock.patch.object(reset_source, "MAX_ENTRIES", 2), self.assertRaisesRegex(rp.Refused, "entries"):
            rp._inspect("demo", self.people, self.root)

    def test_traversal_and_symlinks(self):
        with self.assertRaises(rp.Refused):
            rp.baseline("../demo", self.people, root=self.root)
        link = self.world / "elsewhere"
        link.symlink_to(self.root)
        with self.assertRaises(rp.Refused):
            self.baseline()

    def test_marker_and_integrated_owner(self):
        (self.world / "level.dat").write_bytes(nbt(Data={"DataVersion": 3955, "Player": {}}))
        with self.assertRaisesRegex(rp.Refused, "integrated"):
            self.baseline()
        (self.world.parent / coppermine_client.MARKER).write_text("other")
        with self.assertRaisesRegex(rp.Refused, "disposable"):
            self.baseline()

    def test_pending_profile_and_ambiguous_properties(self):
        (self.world / "coppermine-industrial.json").write_text(
            '{"schema":1,"active":"expert","pending":"normal","history":[]}')
        with self.assertRaisesRegex(rp.Refused, "pending"):
            self.baseline()
        with (self.world.parent / "server.properties").open("a") as props:
            props.write(" level-name:other\n")
        with self.assertRaisesRegex(rp.Refused, "ambiguous"):
            self.baseline()

    def test_unknown_offline_identity_and_hardlinks(self):
        other = self.world.parent / "usercache.json"
        other.write_text(json.dumps([dict(name="QA_Bravo", uuid=FRIEND)]))
        with self.assertRaisesRegex(rp.Refused, "identity"):
            self.baseline()
        self.people.append("QA_Bravo")
        (self.world / "link").hardlink_to(other)
        with self.assertRaisesRegex(rp.Refused, "linked"):
            self.baseline()

    def test_cli_refuses_active_session(self):
        import fcntl
        digest = self.baseline()
        with (self.world / "session.lock").open("r+b") as lock:
            fcntl.lockf(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
            with self.assertRaisesRegex(rp.Refused, "active world"):
                self.inspect(digest)
            # Also proves that importing the inspector did not release this process's lock.
            result = subprocess.run([sys.executable, "-B", str(Path(rp.__file__).absolute()),
                                     "demo", "--actor", ACTOR, "--target", ACTOR, "--expected", digest],
                                    cwd=self.root, capture_output=True, text=True, timeout=10)
        self.assertEqual(result.returncode, 2, result.stderr)
        self.assertEqual(json.loads(result.stdout)["reason"], "active world")
