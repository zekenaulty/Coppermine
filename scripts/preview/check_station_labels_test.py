"""Repository source checks and synthetic advances. No resource JAR, Pillow or game needed."""
from dataclasses import replace
import io
import json
from pathlib import Path
import unittest
from unittest.mock import patch

import check_station_labels as labels


ADVANCES = {**dict.fromkeys("RequestMachines+19/", 6), "t": 4, "i": 2, "✔": 7, " ": 4}
REQUEST = ("Table request", "Request", 40)  # fits since #636 widened the button
ONLY = ("Filter Only machinery", "✔ Machines", 52)


class StationLabelTest(unittest.TestCase):
    def test_controls_and_translations(self):
        buttons = labels.controls()
        lang = json.loads((labels.MAIN / "resources/assets/coppermine/lang/en_us.json").read_text(encoding="utf-8"))
        cases = list(labels.cases(buttons, lang))
        self.assertIn(REQUEST, cases)
        self.assertIn(ONLY, cases)
        self.assertIn(("Capability rail", "Components", 58), cases)
        self.assertIn(("Table page counter", "999/999", 28), cases)
        key = "gui.coppermine.project_table.request"
        lang.pop(key)
        self.assertIn(REQUEST, labels.cases(buttons, lang))  # Java fallback
        lang[key] = "Request+"
        buttons["request"] = replace(buttons["request"], w=41)
        self.assertIn(("Table request", "Request+", 37), labels.cases(buttons, lang))
        missing = "gui.coppermine.filters.category.machinery"
        del lang[missing]
        self.assertIn(("Filter Any machinery", missing, 52), labels.cases(buttons, lang))

    def test_overlay_budget_and_find_boundaries(self):
        buttons = labels.controls()
        lang = json.loads((labels.MAIN / "resources/assets/coppermine/lang/en_us.json").read_text(encoding="utf-8"))
        cases = list(labels.cases(buttons, lang))
        self.assertIn(("Find count sample", "1000 hits", 44), cases)
        self.assertIn(("Filter done", "Done", 32), cases)
        source = labels.source

        def narrower(name):
            java = source(name)
            if name == "client/FilterOverlay":
                return java.replace("x + 136, y + 2, 36, 12", "x + 136, y + 2, 20, 12")
            return java.replace("int[] widths={", "int[] widths = { ")

        with patch.object(labels, "source", narrower):
            self.assertIn(("Filter done", "Done", 16), labels.cases(buttons, lang))

    def test_counter_fallback_must_still_fit(self):
        def counter(text, budget):
            return labels.measure(ADVANCES, "Table page counter", text, budget)
        self.assertEqual(counter("1/9", 28)["label"], "1/9")
        row = counter("999/999", 28)
        self.assertEqual((row["full_width_px"], row["label"], row["width_px"]), (42, "999", 18))
        self.assertFalse(counter("999/999", 17)["passes"])
        buttons = labels.controls()
        buttons["next"] = replace(buttons["next"], x=93)
        with self.assertRaisesRegex(ValueError, "overlaps"):
            labels.page_budget(labels.source("client/ProjectTableScreen"), buttons)

    def test_exact_baseline_only(self):
        for case in (("Table request", "Request", 37), ("Table request", "Request+", 38),
                     ("Table request", "Request", 38),  # the old budget: no longer an accepted miss
                     ("Other control", "Request", 38), ("Filter Only machinery", "✔ Machines", 51)):
            row = labels.measure(ADVANCES, *case)
            self.assertFalse(row["passes"] or row["known_miss"], case)
        self.assertFalse(labels.measure({**ADVANCES, "R": 7}, *REQUEST)["known_miss"])
        unknown = labels.measure(ADVANCES, "Hide", "✖ Machines", 52)
        self.assertEqual((unknown["passes"], unknown["width_px"], unknown["missing_glyphs"]), (False, None, ["✖"]))

    def test_exit_status_and_receipt_even_on_failure(self):
        for cases, flags, expected, passed in (([REQUEST, ONLY], [], 0, 1), ([REQUEST, ONLY], ["--strict"], 1, 1),
                                               ([REQUEST, ("Other", "Request", 38)], [], 1, 1),
                                               ([("Wider", "Request", 40)], ["--strict"], 0, 1)):
            with (self.subTest(cases=cases, flags=flags),
                  patch.object(labels, "font_advances", return_value=(ADVANCES, {})),
                  patch.object(labels, "cases", return_value=cases),
                  patch.object(Path, "write_text") as write, patch("sys.stdout", new_callable=io.StringIO)):
                self.assertEqual(labels.main(["--output", "receipt.json", *flags]), expected)
                receipt = json.loads(write.call_args.args[0])
                self.assertEqual(receipt["total"], len(cases))
                self.assertEqual(receipt["known_misses"], sum(c == ONLY for c in cases))
                self.assertEqual(receipt["passed"], passed)


if __name__ == "__main__":
    unittest.main()
