import json
import tempfile
import unittest
from pathlib import Path

import server_memory


def rows(path, items):
    path.write_text("".join(json.dumps(item) + "\n" for item in items), encoding="utf-8")


class ServerMemoryReportTest(unittest.TestCase):
    def test_phases_split_the_samples_pauses_and_warnings_by_marker(self):
        with tempfile.TemporaryDirectory() as tmp:
            out = Path(tmp)
            # Written out of order, as a driver adds a checks marker after its phase ends.
            rows(out / "markers.jsonl", [{"wall": "2026-12-23T23:00:00+00:00", "label": "startup"},
                                         {"wall": "2026-12-23T23:02:00+00:00", "label": "checks"},
                                         {"wall": "2026-12-23T23:01:00+00:00", "label": "idle"}])
            samples = [{"wall": f"2026-12-23T23:0{m}:{s:02d}+00:00", "pid": 7, "heap_used_mb": heap,
                        "heap_committed_mb": 1024.0, "working_set_mb": heap + 500, "peak_working_set_mb": 1900.0}
                       for m, s, heap in ((0, 10, 300.0), (0, 40, 900.0), (1, 10, 500.0), (1, 50, 520.0),
                                          (2, 10, 1500.0), (2, 30, 700.0), (2, 50, 650.0))]
            samples[3]["tps"], samples[3]["mspt"] = 19.5, 51.2
            samples.insert(0, {"wall": "2026-12-23T22:59:59+00:00", "pid": None})
            rows(out / "samples.jsonl", samples)
            (out / "gc-7.log").write_text(
                "[2026-12-23T23:00:20.000+0000][1.0s] GC(1) Pause Young (Normal) (G1 Evacuation Pause) 400M->120M(512M) 4.5ms\n"
                "[2026-12-23T23:02:20.000+0000][9.0s] GC(9) Pause Young (Mixed) (G1 Evacuation Pause) 1500M->610M(2048M) 21.0ms\n"
                "[2026-12-23T23:02:40.000+0000][9.5s] GC(10) Pause Remark 700M->690M(2048M) 3.0ms\n", encoding="utf-8")
            log = out / "server.log"
            log.write_text("[Server thread/WARN] Can't keep up! Is the server overloaded?\nfine\n", encoding="utf-8")
            server_memory.report(out, [log])
            summary = json.loads((out / "summary.json").read_text(encoding="utf-8"))
        phases = {p["phase"]: p for p in summary["phases"]}
        self.assertEqual([p["phase"] for p in summary["phases"]], ["startup", "idle", "checks"])
        self.assertEqual(phases["startup"]["heap_used_mb"]["peak"], 900.0)
        self.assertEqual(phases["startup"]["gc"]["pauses"], 1)
        self.assertIsNone(phases["startup"]["heap_after_mixed_gc_mb"]["lowest"])
        self.assertEqual(phases["idle"]["tps_lowest"], 19.5)
        self.assertEqual(phases["idle"]["mspt_highest"], 51.2)
        self.assertEqual(phases["checks"]["heap_after_mixed_gc_mb"], {"lowest": 610, "highest": 610})
        self.assertEqual(phases["checks"]["heap_after_gc_mb"], {"lowest": 610, "highest": 690})
        self.assertEqual(phases["checks"]["gc"]["longest_ms"], 21.0)
        self.assertEqual(phases["checks"]["gc"]["mixed_or_full"], 1)
        self.assertEqual(phases["checks"]["working_set_mb"]["peak"], 2000.0)
        self.assertEqual(len(summary["warnings"]), 1)
        self.assertEqual(summary["peak_working_set_mb"], 1900.0)


class ServerMemoryProcessTest(unittest.TestCase):
    def test_the_working_directory_is_read_from_escaped_system_properties(self):
        properties = ("#Sun Dec 24 00:00:00 UTC 2026\njava.version=21\n"
                      "user.dir=C\\:\\\\work\\\\runs\\\\qa-server-jei\nuser.name=qa\n")
        self.assertEqual(server_memory.working_dir(properties), "C:\\work\\runs\\qa-server-jei")
        self.assertEqual(server_memory.working_dir("/srv/runs/qa-server-jei"), None)
        self.assertEqual(server_memory.working_dir("user.dir=/srv/runs/qa-server-jei\n"), "/srv/runs/qa-server-jei")

    def test_the_linux_resident_set_is_read_from_proc_status(self):
        status = "Name:\tjava\nVmPeak:\t 9000000 kB\nVmHWM:\t 2611200 kB\nVmRSS:\t 1966080 kB\nThreads:\t80\n"
        self.assertEqual(server_memory.resident_set(status), (1920.0, 2550.0))
        self.assertEqual(server_memory.resident_set("Name:\tjava\n"), (None, None))

    def test_folders_compare_after_normalising(self):
        with tempfile.TemporaryDirectory() as tmp:
            self.assertTrue(server_memory.same_dir(Path(tmp) / "a" / ".." / "b", Path(tmp) / "b"))
            self.assertFalse(server_memory.same_dir(Path(tmp) / "qa-server-jei", Path(tmp) / "qa-server-pair"))


if __name__ == "__main__":
    unittest.main()
