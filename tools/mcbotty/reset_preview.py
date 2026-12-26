"""Inspect one synthetic QA player. No edits, restores, live worlds or action tokens.

Linux, Python 3.11+. Run from the private checkout owning runs/qa-server-NAME. A trusted
controller must own the fixture since creation, predeclare all QA_ identities, exclude other
writers and confirm a clean stop. Never adopt an existing installation, save or unknown lease.

After clean shutdown the controller can import reset_preview from tools/mcbotty and call
    digest = reset_preview.baseline(name, actors, root=checkout)
Keep this local digest with the run ID, actor list, build hashes and lease. While still
holding the lease inspect that same baseline, for example
    python3 -B tools/mcbotty/reset_preview.py hub-1 --actor QA_Alpha --target QA_Alpha --expected DIGEST

Repeat --actor for every fixture member. The digest covers the named world, server config
and identity records. It detects local changes. It cannot prove ownership or provenance.
A new baseline needs a fresh authorized lifecycle. Never recompute it to work around a refusal.
Exit 0 means a report was produced, never that a reset is safe. Exit 2 means inspection was refused.
Treat reports as private. Empty or omitted evidence only describes the decoded stores.
In particular a saved stack with components can hold other items or reference an owner.
Treat all other dimensions, holders, jobs, external mods and live state as unresolved.
See docs/player-reset-boundaries.md for storage owners and the proposed recovery drill.
"""
import argparse
import gzip
import io
import json
import math
from pathlib import Path
import re
import struct
import subprocess
import sys
import uuid
import zlib

import world_files
from reset_source import Refused, require, roster, snapshot

DATA_VERSION = 3955  # Minecraft 1.21.1
PROFILES = ("easy", "normal", "expert", "extreme")


def nbt(raw):
    with gzip.GzipFile(fileobj=io.BytesIO(raw)) as stream:
        limit = 2 * 1024**2
        data = stream.read(limit + 1)
    require(len(data) <= limit and data[:3] == b"\x0a\x00\x00", "unsupported NBT size or root")
    return world_files.nbt(data)


def uid(parts):
    return str(uuid.UUID(bytes=struct.pack(">4i", *parts)))


def resource(value):
    require(re.fullmatch(r"[a-z0-9_.-]+:[a-z0-9_./-]{1,200}", value), "invalid resource name")
    return value


def number(value):
    require(type(value) in (int, float) and math.isfinite(value), "invalid numeric field")
    return value


def stacks(entries):
    require(isinstance(entries, list), "invalid saved inventory")
    return [{"slot": number(row["Slot"]), "id": resource(row["id"]), "count": number(row.get("count", 1)),
             "has_components": bool(row.get("components"))} for row in entries]


def proving_ground(data):
    # ProvingGround.reconcile creates even an empty tag. After departure Kept survives,
    # and after re-entry it can describe a previous snapshot of the active inventory.
    inside = data.get("Inside", 0)
    require(inside in (0, 1) and bool(inside) == ("Outside" in data), "ambiguous Proving Ground custody")
    result = {"inside": bool(inside), "outside": None, "kept": None}
    for key in ("Outside", "Kept"):
        if key in data:
            custody = data[key]
            result[key.lower()] = {"inventory": stacks(custody["Inventory"]),
                                   "ender_chest": stacks(custody["EnderItems"])}
    return result


def personal(raw, target):
    player = nbt(raw)
    require(player["DataVersion"] == DATA_VERSION, "unsupported player version")
    require(uid(player["UUID"]) == target, "player record identity mismatch")
    saved = player.get("NeoForgeData", {}).get("PlayerPersisted", {})
    ledger = saved.get("CoppermineCopperline", {})
    ground = proving_ground(saved.get("coppermine_proving_ground", {}))
    respawn = None
    if "SpawnX" in player:
        respawn = {"dimension": resource(player.get("SpawnDimension", "minecraft:overworld")),
                   "pos": [number(player["Spawn" + axis]) for axis in "XYZ"],
                   "forced": bool(player.get("SpawnForced"))}
    return {
        "inventory": stacks(player["Inventory"]), "ender_chest": stacks(player["EnderItems"]),
        "xp": {k: number(player[k]) for k in ("XpLevel", "XpP", "XpTotal")},
        "dimension": resource(player["Dimension"]), "pos": list(map(number, player["Pos"])), "respawn": respawn,
        "attachment_ids": sorted(map(resource, player.get("neoforge:attachments", {}))),
        "proving_ground": ground, "parked_inventory": bool(ground["outside"] or ground["kept"]),
        "kit_receipt_bits": number(ledger["PlaytestEquipmentV1"]) if "PlaytestEquipmentV1" in ledger else None,
        "journal_issued": bool(ledger.get("issued")), "hub_manual": bool(ledger.get("WorkshopManualIssued")),
        "charted_chunks": number(ledger.get("TravelAtlas", {}).get("Charted", 0)),
        "discoveries": number(ledger.get("TravelAtlas", {}).get("Discoveries", 0)),
        "practice_marks": {key: number(ledger[key]["Marks"]) for key in
                           ("Mining", "Harvest", "Building", "Combat", "Swordsmanship", "Marksmanship", "Defense")
                           if "Marks" in ledger.get(key, {})},
        "skill_allocations_present": any(number(n) > 0 for skill in ledger.get("SkillTrees", {}).values()
                                         for n in skill.get("Ranks", {}).values()),
    }


def saved_data(files, name):
    path = f"data/coppermine_{name}.dat"
    return nbt(files[path])["data"] if path in files else {}


def position(packed):
    # BlockPos.asLong packs signed 26-bit X/Z and 12-bit Y.
    return [packed >> 38, ((packed + 2048) & 4095) - 2048, (((packed >> 12) + 2**25) & (2**26 - 1)) - 2**25]


def ownership(files, target, teams):
    registry = saved_data(files, "homes")
    homes = []
    for entry in registry.get("Homes", []):
        owner = uid(entry["Owner"])
        if owner in teams:
            require(entry["Home"] in ("OCEAN", "STONE", "WILDS", "SKY"), "unknown home")
            homes.append({"owner": owner, "kind": entry["Home"], "active": bool(entry.get("Active")),
                          "arrival": position(entry["Pos"]), "origin": position(entry.get("Origin", entry["Pos"]))})
    bonds = []
    for entry in saved_data(files, "companions").get("Bonds", []):
        if uid(entry["Owner"]) == target:
            require(entry["State"] in ("ACTIVE", "PACKED", "DROPPED", "LOST"), "unknown companion state")
            bonds.append({"bond": uid(entry["Bond"]), "state": entry["State"], "snapshot": "Snapshot" in entry,
                          "ticket": uid(entry["BondTicket"]), "entity": uid(entry["Entity"]) if "Entity" in entry else None})
    production = []
    for entry in saved_data(files, "production_mastery").get("Production", []):
        if uid(entry["Maker"]) == target:
            require(entry["Profile"] in PROFILES, "unknown production profile")
            production.append({"profile": entry["Profile"], "item": resource(entry["Item"]), "units": number(entry["Units"])})
    return {"homes": homes, "starter_member": target in map(uid, registry.get("StarterMembers", [])),
            "pending_respawn": any(uid(e["Player"]) == target for e in
                                   saved_data(files, "offline_home_respawns").get("Players", [])),
            "bonds": bonds, "production": production}


def snbt(raw):
    """Read the simple compounds, lists and scalar text in FTB's saved team records only."""
    source = raw.decode("utf-8")
    token = re.compile(r'\s*("(?:[^"\\]|\\.)*"|[{}:,\[\]]|[^\s"{}:,\[\]]+)')
    at = 0

    def take():
        nonlocal at
        match = token.match(source, at)
        require(match is not None, "unreadable FTB record")
        at = match.end()
        return match[1]

    def scalar(s):
        require(s not in "{}[]:,", "unsupported FTB scalar")
        return json.loads(s) if s.startswith('"') else s

    def parse(first, depth=0):
        require(depth < 48, "excessive FTB nesting")
        if first not in ("{", "["):
            return scalar(first)
        result = {} if first == "{" else []
        closing = "}" if first == "{" else "]"
        part = take()
        while part != closing:
            if first == "{":
                key = scalar(part)
                require(key not in result and take() == ":", "ambiguous FTB field")
                result[key] = parse(take(), depth + 1)
            else:
                result.append(parse(part, depth + 1))
            part = take()
            if part == ",":
                part = take()
        return result

    record = parse(take())
    require(isinstance(record, dict) and not source[at:].strip(), "unsupported FTB document")
    return record


def team_facts(files, target, people):
    """Keep both personal and party records. TeamManagerImpl applies party membership at load."""
    teams = {}
    for path, raw in files.items():
        if not path.startswith(("ftbteams/player/", "ftbteams/party/")):
            continue
        record = snbt(raw)
        team = str(uuid.UUID(record["id"]))
        kind = record["type"]
        require(path == f"ftbteams/{kind}/{team}.snbt" and kind in ("player", "party"), "team record mismatch")
        if kind == "player":
            require(people.get(record["player_name"]) == team, "unexpected player identity")
            if team == target:
                teams[team] = {"type": kind, "owner": target, "members": [target]}
        else:
            ranks = record["ranks"]
            members = {k for k, rank in ranks.items() if rank in ("owner", "officer", "member")}
            require(set(ranks.values()) <= {"enemy", "none", "ally", "invited", "member", "officer", "owner"}
                    and {k for k, v in ranks.items() if v == "owner"} == {record["owner"]}
                    and members <= set(people.values()) and team not in people.values(), "unresolved party roster")
            if target in members:
                teams[team] = {"type": kind, "owner": record["owner"], "members": sorted(members)}
    require(target in teams and len(teams) <= 2, "missing or ambiguous team membership")
    for team, facts in teams.items():
        quest = files.get(f"ftbquests/{team}.snbt")
        if quest is not None:
            data = snbt(quest)
            require(str(uuid.UUID(data["uuid"])) == team, "quest identity mismatch")
            facts["quests"] = {key: len(data[key]) for key in ("task_progress", "completed", "claimed_rewards")}
        claims = files.get(f"ftbchunks/{team}.snbt")
        if claims is not None:
            chunks = snbt(claims).get("chunks", {})
            facts["claims"] = [{"dimension": resource(dim), "x": int(c["x"]), "z": int(c["z"]),
                                "force_requested": "force_loaded" in c, "expiry_recorded": "expiry_time" in c}
                               for dim, rows in chunks.items() for c in rows]
    return teams


def inspect_files(files, people, target):
    teams = team_facts(files, target, people)
    records = {suffix: personal(files[f"playerdata/{target}.{suffix}"], target)
               for suffix in ("dat", "dat_old") if f"playerdata/{target}.{suffix}" in files}
    require(records, "no saved player record")
    adv = files.get(f"advancements/{target}.json")
    dependencies = ownership(files, target, teams)
    blockers = ["No reset operation is authorized or implemented.",
                "Offline records cannot establish live tickets, open menus, in-flight jobs or all physical holders.",
                "Nested items, accessories, external mods and dimension contents are outside this inventory."]
    if any(r["parked_inventory"] for r in records.values()):
        blockers.append("Preserve both Proving Ground snapshots. Kept can overlap active inventory while inside.")
    if any(r["attachment_ids"] or
           any(s["has_components"] for s in r["inventory"] + r["ender_chest"]) for r in records.values()):
        blockers.append("Attachments or components require a separate custody check.")
    if "dat_old" in records:
        blockers.append("A fallback player record can restore older items and receipts.")
    if len(teams) > 1:
        blockers.append("Party membership couples claims, quest progress and home access to other players.")
    if any(t.get("claims") for t in teams.values()):
        blockers.append("Claim transfer, live loading and neighboring ownership cannot be established offline.")
    if any(t.get("quests") for t in teams.values()):
        blockers.append("Team progress and reward receipts survive separately. Spent rewards cannot be inferred.")
    if dependencies["homes"] or dependencies["starter_member"] or dependencies["pending_respawn"]:
        blockers.append("Home, starter and respawn records must be preserved independently of player data.")
    if dependencies["bonds"]:
        blockers.append("Ledger records alone cannot prove sole custody of companion entities, drops or packed items.")
    if dependencies["production"]:
        blockers.append("Production credit survives player replacement and paid work may deliver more.")
    return {"schema": 1, "mode": "inspection-only", "reset": "refused", "target": target,
            "players_in_scope": sorted(people.values()), "player_records": records,
            "advancements_done": sum(v.get("done") is True for v in json.loads(adv).values() if isinstance(v, dict))
            if adv is not None else None, "stats_present": f"stats/{target}.json" in files,
            "teams": teams, "effective_team": next((k for k in teams if k != target), target),
            "ownership": dependencies, "blockers": blockers,
            "recovery_plan": ["Preserve an immutable stopped instance, matching build, configs and hashes privately.",
                              "After separate approval restore into an empty isolated sibling and verify byte equality.",
                              "Compare all players, teams, items, jobs, claims and dimensions after reconnect and restart.",
                              "Quarantine interrupted copies. Never retry grants or modify the original."]}


def world_facts(files):
    require("level.dat" in files, "missing world metadata")
    for path in ("level.dat_old", "level.dat"):
        if path in files:
            data = nbt(files[path])["Data"]
            require("Player" not in data and data["DataVersion"] == DATA_VERSION, "integrated or unsupported world")
    profile = {}
    if "coppermine-industrial.json" in files:
        profile = json.loads(files["coppermine-industrial.json"])
        require(profile["schema"] == 1 and profile["active"] in PROFILES and profile.get("pending") is None,
                "unknown or pending industrial profile")
    return {"data_version": DATA_VERSION, "seed": number(data["WorldGenSettings"]["seed"]),
            "industrial_journal_active": profile.get("active")}


def _inspect(name, actors, root, target=None, expected=None):
    try:
        people = roster(actors)
        if target is not None:
            require(target in people and re.fullmatch("[0-9a-f]{64}", expected), "invalid target or baseline")
        digest, files = snapshot(name, people, root)
        if target is not None:
            require(expected == digest, "stale or unrelated baseline")
        world = world_facts(files)
        if target is None:
            return digest
        report = inspect_files(files, people, people[target])
        require(snapshot(name, people, root)[0] == digest, "fixture changed during preview")
        return dict(report, world=world, baseline=digest)
    except (OSError, EOFError, ValueError, TypeError, KeyError, IndexError, AttributeError,
            RuntimeError, OverflowError, struct.error, zlib.error):
        raise Refused("unreadable, unsafe or unsupported fixture metadata") from None


def _worker():
    try:
        print(json.dumps(_inspect(*json.load(sys.stdin))))
    except Refused as exc:
        print(json.dumps(str(exc)))
        raise SystemExit(2)


def _isolated(name, actors, root, target=None, digest=None):
    # POSIX locks are process-wide. Even closing another descriptor for session.lock can
    # release a controller's lock. Keep all opens and lock checks in a separate process.
    script = "import sys; sys.path.insert(0, sys.argv[1]); import reset_preview; reset_preview._worker()"
    try:
        request = json.dumps([name, actors, str(Path(root).absolute()), target, digest])
        result = subprocess.run([sys.executable, "-I", "-B", "-c", script, str(Path(__file__).resolve().parent)],
                                input=request, capture_output=True, text=True, timeout=120)
        require(result.returncode in (0, 2), "inspector failed")
        reply = json.loads(result.stdout)
        if result.returncode:
            raise Refused(reply)
        return reply
    except (OSError, ValueError, TypeError, subprocess.SubprocessError):
        raise Refused("could not isolate inspection") from None


def baseline(name, actors, *, root):
    """Trusted controller only. Call once after a clean stop, never to override a stale result."""
    return _isolated(name, actors, root)


def preview(name, actors, target, digest, *, root):
    """Return local evidence for a named synthetic actor. No standalone path or reset interface."""
    require(target is not None, "missing target")
    return _isolated(name, actors, root, target, digest)


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("name")
    parser.add_argument("--actor", action="append", required=True)
    parser.add_argument("--target", required=True)
    parser.add_argument("--expected", required=True)
    args = parser.parse_args(argv)
    try:
        report = preview(args.name, args.actor, args.target, args.expected, root=Path.cwd())
    except Refused as exc:
        print(json.dumps({"inspection": "refused", "reason": str(exc)}))
        return 2
    print(json.dumps(report, sort_keys=True, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
