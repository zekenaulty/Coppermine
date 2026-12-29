"""Exercise village replay controls. --historical PATH also checks the original extracted data tree."""
import hashlib
import io
import json
from pathlib import Path
import shutil
import sys
import tempfile
import unittest
from unittest.mock import patch

import nbtlib as n

from authoring_io import accepted, load, validate
import village_astra as astra
import village_astra_revise as revision
from village_parents import PARENTS, check_sources, payload_digest
import village_studio as studio

PARENT = astra.BASE.parent.parent
REVISIONS = astra.DOC.parent / "revision-2"
PILOT = astra.DOC.parent / "pilot.json"


class Preservation(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.temp = Path(folder.name)
        offline = patch("urllib.request.OpenerDirector.open", side_effect=AssertionError("Network access"))
        offline.start()
        self.addCleanup(offline.stop)

    def test_pilot_historical_and_current(self):
        # Produce small offline controls from current tags. The original plan supplies
        # independent pre-rename hashes, and --historical checks the actual old archive.
        plan = accepted(PILOT)
        old = self.temp / "village"
        for key in studio.LOTS:
            path = studio.source(key)
            target = old/path.relative_to(studio.BASE)
            target.parent.mkdir(parents=True, exist_ok=True)
            tags = n.parse_nbt(n.load(path).snbt().replace("coppermine:", "mycraft:"))
            n.File(tags).save(target, gzipped=True)
            self.assertEqual(studio.digest(target), plan["sources"][key])
        with patch.object(studio, "BASE", old):
            studio.build(plan, self.temp/"legacy")
        studio.build(plan, self.temp/"current")
        with (studio.ZipFile(self.temp/"legacy/village-pilot.zip") as before,
              studio.ZipFile(self.temp/"current/village-pilot.zip") as after):
            for key, digest in studio.reviewed_sources().items():
                name = f"data/coppermine/structure/village_pilot/{key}.nbt"
                a = n.load(before.open(name), gzipped=True)
                b = n.load(after.open(name), gzipped=True)
                self.assertEqual(a.snbt().replace("mycraft:", "coppermine:"), b.snbt(), key)
                delta = self.temp/"current"/(key+".json")
                self.assertEqual(json.loads(delta.read_text())["source"], digest)

    def test_pilot_rejects_a_changed_source_even_with_matching_plan_hash(self):
        plan = accepted(PILOT)
        old = self.temp / "village"
        shutil.copytree(studio.BASE, old)
        with patch.object(studio, "BASE", old):
            path = studio.source("dispatch_post")
            template = n.load(path)
            table, = [state for state in template["palette"] if state["Name"] == "coppermine:project_table"]
            table["Name"] = n.String("minecraft:air")
            template.save()
            plan["sources"]["dispatch_post"] = studio.digest(path)
            with self.assertRaisesRegex(ValueError, "dispatch_post"):
                studio.build(plan, self.temp/"rejected")
        self.assertFalse((self.temp/"rejected").exists())

    def test_street_work_approaches(self):
        # Preserve floor and headroom from each jigsaw to the work area, plus
        # the washhouse depot's separate west approach. Door operation needs a client.
        approaches = {
            "sand_mill": [(x, 3) for x in range(9)] + [(3, 4), (3, 5), (3, 6), (8, 4), (8, 5)],
            "washhouse": [(x, 7) for x in range(5)] + [(4, z) for z in range(3, 7)]
                         + [(0, 4)],
            "dispatch_post": [(4, z) for z in range(4)] + [(5, z) for z in range(3, 10)],
        }
        for key, design in accepted(PILOT)["buildings"].items():
            _, before, after, _ = studio.renovate(key, design)
            floor = studio.LOTS[key][2]
            for x, z in approaches[key]:
                self.assertIn((x, floor, z), after)
                for y in (floor + 1, floor + 2):
                    cell = x, y, z
                    if cell in after:
                        self.assertEqual(after[cell], before[cell])
                        self.assertTrue(after[cell][0]["Name"].endswith("_door"), (key, cell))

    def test_both_queues_and_legacy_network(self):
        for plans, parent in ((astra.DOC, None), (REVISIONS, PARENT)):
            responses = astra.run(plans, parent)
            self.assertEqual([len(r["designs"]) for r in responses], [6, 6, 6, 6, 1, 6, 6, 3])
            request = astra.ordered_request(1, plans, parent, legacy=True)
            self.assertEqual(astra._original_digest(*request),
                             accepted(plans/"01_workshops.receipt.json")["request"])
        prompt, spec = astra.ordered_request(8, legacy=True)
        validate(spec, accepted(astra.DOC/"08_networks.json"))
        context = json.loads(prompt.splitlines()[-1])
        self.assertEqual(len(context["cast"]), 37)
        self.assertEqual(context["prior"], accepted(astra.DOC/"07_landmarks.json")["designs"])
        self.assertEqual(len(context["notes"]), 3)
        with self.assertRaises(ValueError):
            astra.ordered_request(0)
        with self.assertRaisesRegex(ValueError, "receipt"):
            astra.run(REVISIONS, PARENT, "unreviewed feedback")
        with patch.object(astra, "BRIEF", "Changed task"):
            with self.assertRaisesRegex(ValueError, "receipt"):
                astra.run(astra.DOC)

    def test_no_fallback_and_no_unchecked_tail(self):
        plans = self.temp/"plans"
        with self.assertRaisesRegex(ValueError, "Missing"):
            astra.run(plans)
        self.assertFalse(plans.exists())
        for edition, parent in ((astra.DOC, None), (REVISIONS, PARENT)):
            for path in edition.glob("[0-9][0-9]_*.json"):
                plans.mkdir(exist_ok=True)
                shutil.copy(path, plans)
            for name in ("01_workshops.receipt.json", "08_networks.json"):
                path = plans/name
                original = path.read_bytes()
                path.unlink()
                with self.assertRaisesRegex(ValueError, "Missing"):
                    astra.ordered_request(1, plans, parent)
                path.write_bytes(original)
                changed = load(path)
                changed["status" if "receipt" in name else "continuity"] = "altered"
                path.write_text(json.dumps(changed))
                with self.assertRaisesRegex(ValueError, "unreviewed"):
                    astra.run(plans, parent)
                path.write_bytes(original)

    def test_stair_edition_is_atomic_and_current_briefs_use_current_measurements(self):
        paths = {p.stem: p for p in (PARENT/"structure/astra").glob("*.nbt")}
        pins = PARENTS["astra"]
        self.assertEqual(check_sources(paths, pins, stairs=astra.STAIRS), "sealed")
        # Even an authentic pre-repair inn mixed into a repaired town is invalid.
        def mixed(path):
            return pins["inn"]["coppermine"] if path.stem == "inn" else payload_digest(path)
        with patch("village_parents.payload_digest", side_effect=mixed):
            with self.assertRaisesRegex(ValueError, "mixed parent"):
                astra.reviewed_parent(PARENT)
        prompt, _ = astra.ordered_request(8, REVISIONS, PARENT)
        current = json.loads(prompt.splitlines()[-1])["current"]
        for key,row in current.items():
            raw = paths[key].read_bytes()
            self.assertEqual((row["size"], row["cells"], row["materials"]), astra.measurements(raw))
            self.assertEqual(row["sha256"], hashlib.sha256(raw).hexdigest())
            self.assertNotEqual(row["cells"], astra.STAIRS[key]["cells"])

    def test_sealed_forge_is_in_both_current_parents_and_only_current_briefs(self):
        for parent in (PARENT/"structure/village/jobs", PARENT/"structure/astra"):
            template = n.load(parent/"blast_house.nbt")
            names = [template["palette"][int(r["state"])]["Name"] for r in template["blocks"]]
            self.assertEqual(names.count("coppermine:blast_grate"), 1)
            self.assertNotIn("minecraft:lava", names)
        prompt, _ = astra.ordered_request(4)
        self.assertIn("coppermine:blast_grate", prompt)
        legacy, _ = astra.ordered_request(4, legacy=True)
        self.assertNotIn("blast_grate", legacy)
        revision_prompt, _ = astra.ordered_request(4, REVISIONS, PARENT)
        forge = json.loads(revision_prompt.splitlines()[-1])["current"]["blast_house"]
        raw = (PARENT/"structure/astra/blast_house.nbt").read_bytes()
        self.assertEqual((forge["size"], forge["cells"], forge["materials"]), astra.measurements(raw))
        self.assertEqual(forge["sha256"], hashlib.sha256(raw).hexdigest())
        # Even a genuine pre-retrofit estate may not be mixed with the new job.
        def mixed(path):
            if path.parent.name == "astra" and path.stem == "blast_house":
                return PARENTS["astra"]["blast_house"]["coppermine"]
            return payload_digest(path)
        with patch("village_parents.payload_digest", side_effect=mixed):
            with self.assertRaisesRegex(ValueError, "Mixed blast_house"):
                astra.run(REVISIONS, PARENT)

    def test_wrong_revision_parent_is_not_a_candidate(self):
        parent = self.temp/"parent"
        src = Path("structure/astra")
        shutil.copytree(PARENT/src, parent/src)
        (parent/"copperline").mkdir()
        book = parent/"copperline/astra.json"
        shutil.copy(PARENT/"copperline/astra.json", book)
        before = book.read_bytes()
        ledger = load(book)
        ledger["plots"]["sand_mill"]["resident"] += " II"
        book.write_text(json.dumps(ledger))
        out = self.temp/"rejected"
        with self.assertRaisesRegex(ValueError, "unreviewed"):
            revision.build(parent, REVISIONS, out)
        book.write_bytes(before)
        green = parent/src/"river_green.nbt"
        raw = green.read_bytes()
        green.write_bytes(raw[:-1])
        with self.assertRaisesRegex(ValueError, "unreadable"):
            revision.build(parent, REVISIONS, out)
        green.write_bytes(raw)
        shutil.copy(parent/src/"washhouse.nbt", parent/src/"sand_mill.nbt")
        with self.assertRaisesRegex(ValueError, "sand_mill"):
            revision.build(parent, REVISIONS, out)
        self.assertFalse(out.exists())

    def test_candidate_substitution_leaves_receipts_alone(self):
        proposal = accepted(REVISIONS/"05_workshops.json")
        proposal["designs"]["dressing_works"]["accent"] = "quartz"
        with patch.object(revision, "_compile") as compile_overlay:
            revision.build_candidate(PARENT, REVISIONS, self.temp/"candidate", 5, proposal)
            choices = compile_overlay.call_args.args[-1]
            self.assertEqual(choices[4], proposal)
            self.assertEqual(choices[-1], accepted(REVISIONS/"08_networks.json"))
        proposal["designs"]["dressing_works"]["accent"] = "unknown"
        with self.assertRaisesRegex(ValueError, "accent"):
            revision.build_candidate(PARENT, REVISIONS, self.temp/"rejected", 5, proposal)


def historical(old):
    """With the original archive, prove that the recorded migration changed only the namespace."""
    for group in ("workshops", "astra"):
        pins = PARENTS[group]
        paths = {key: Path("structure") / (f"astra/{key}.nbt" if group == "astra" else key)
                 for key in pins}
        for root, edition in ((old, "mycraft"), (PARENT, "sealed")):
            stairs = group == "astra" and root == PARENT
            actual = check_sources({k: root/p for k, p in paths.items()}, pins,
                                   stairs=astra.STAIRS if stairs else None)
            if actual != edition:
                raise ValueError(f"Wrong {edition} parent")
        for key, path in paths.items():
            raw = pins[key].get("request_gzip")
            if raw and hashlib.sha256((old/path).read_bytes()).hexdigest() != raw:
                raise ValueError(f"Wrong original gzip file for {key}")
            if pins[key]["mycraft"] != pins[key]["coppermine"]:
                # Verify the exact pre-stair namespace migration even when the
                # working tree contains the later approved stair payload.
                renamed = n.load(old/path).snbt().replace("mycraft:", "coppermine:")
                stream = io.BytesIO()
                n.File(n.parse_nbt(renamed)).write(stream)
                if hashlib.sha256(stream.getvalue()).hexdigest() != pins[key]["coppermine"]:
                    raise ValueError(f"Non-namespace change in {key}")
        print(group, len(paths), "payloads compared")
    with patch.object(astra, "BASE", old/"structure/village"), patch.object(studio, "BASE", old/"structure/village"):
        with tempfile.TemporaryDirectory() as tmp:
            studio.build(accepted(PILOT), Path(tmp)/"pilot")
        for plans, parent in ((astra.DOC, None), (REVISIONS, old)):
            print(plans.name, len(astra.run(plans, parent)), "original requests verified")


if __name__ == "__main__":
    if len(sys.argv) == 3 and sys.argv[1] == "--historical":
        historical(Path(sys.argv[2]))
    else:
        unittest.main()
