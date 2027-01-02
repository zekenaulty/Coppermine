"""Advisory only. Read the same unfiltered log as the required GameTest checker."""
import argparse
from collections import Counter
import json
import os
from pathlib import Path
import re

from check_gametest_log import BATCH, BROKEN

MIB = 1024 * 1024
FIELDS = ("tests uptimeMs limit used peak postGc gcEndMs gcMs advancements stats "
          "sweptAdvancements sweptStats teams").split()


def read_run(lines, revision):
    rows, batches, gaps = [], [], []
    announced = completed = passed = None
    saved = stopped = broken = False
    rerun_at = suite_at = None
    for line in lines:
        if "[minecraft/GameTestRunner]: Starting re-run of tests: " in line:
            # The retry may reuse the original name and size. Match the first sample before it.
            rerun_at = len(batches) if len(rows) == len(batches) else None
        if match := BATCH.search(line):
            batches.append([match[1], int(match[2])])
        if match := re.search(r"(\d+) tests are now running at position ", line):
            announced = int(match[1])
        if match := re.search(r"(\d+) GAME TESTS COMPLETE IN ", line):
            completed = int(match[1])
        if match := re.search(r"All (\d+) required tests passed", line):
            passed = int(match[1])
        saved |= "All dimensions are saved" in line
        stopped |= "Game test server shutting down" in line
        broken |= bool(BROKEN.search(line) or re.search(r"\d+ optional tests? failed", line))
        if not line.startswith("GTMEM "):
            continue
        try:
            data = dict(token.split("=", 1) for token in line.split()[1:])
            row = {"phase": data["phase"], "batch": data["batch"]}
            for field in FIELDS:
                n = int(data[field])
                row[field] = n if n >= 0 else None
            rows.append(row)
            if row["phase"] == "suite":
                suite_at = len(batches)
        except (KeyError, ValueError):
            gaps.append("malformed sample")

    seen = [[r["batch"], r["tests"]] for r in rows if r["phase"] == "batch"]
    # Vanilla can announce a retry and halt on the original tracker's result in the same tick.
    # Keep that start visible. There is no second completion or sweep to compare in that case.
    open_rerun = None
    if (batches and suite_at == len(batches) and rerun_at == len(batches) - 1
            and seen == batches[:-1] and sum(n for _, n in seen) == announced == completed == passed):
        open_rerun = batches[-1]
    elif seen != batches:
        expected = Counter(map(tuple, batches))
        actual = Counter(map(tuple, seen))
        gaps.extend(f"missing {name} ({size})" for name, size in (expected - actual).elements())
        gaps.extend(f"extra {name} ({size})" for name, size in (actual - expected).elements())
        if expected == actual:
            gaps.append("sample order differs from batch starts")
    if not batches:
        gaps.append("no batch starts")
    if [r["phase"] for r in rows][-2:] != ["suite", "shutdown"]:
        gaps.append("incomplete suite or shutdown samples")
    if announced is None or announced != completed or completed != passed:
        gaps.append("missing or inconsistent start, completion and pass counts")
    if not saved or not stopped or passed is None:
        gaps.append("incomplete pass, save or exit markers")
    limits = {r["limit"] for r in rows}
    limit = limits.pop() if len(limits) == 1 else None
    if not limit:
        gaps.append("missing or inconsistent heap limit")
    missing = {name: [r["batch"] if r["phase"] == "batch" else r["phase"]
                      for r in rows if r[name] is None] for name in FIELDS}
    for name in ("gcMs", "advancements", "stats", "teams", "peak", "used"):
        if any(label != "shutdown" or name != "teams" for label in missing[name]):
            gaps.append(f"unavailable {name}")
    if rows and rows[-1]["postGc"] is None:
        gaps.append("no observed post-GC heap")
    return dict(revision=revision, announced=announced, completed=completed, passed=passed,
                batches=batches, limit=limit, saved=saved,
                stopped=stopped, broken=broken, gaps=gaps, samples=rows, open_rerun=open_rerun,
                unavailable={k: v for k, v in missing.items() if v})


def mib(n):
    return "n/a" if n is None else f"{n / MIB:.1f}"


def summarize(run, baseline=None):
    rows, limit = run["samples"], run["limit"]
    warnings = []
    if run["gaps"]:
        warnings.append("Incomplete memory evidence. " + ", ".join(run["gaps"][:4]))
    if run["broken"]:
        warnings.append("Failure in source log. Inspect the required checker and shutdown.")
    if limit:
        for field, threshold, label in (("postGc", .75, "post-GC heap"), ("peak", .92, "observed peak")):
            high = next((r for r in rows if (r[field] or 0) >= threshold * limit), None)
            if high:
                where = high["batch"] if high["phase"] == "batch" else high["phase"]
                warnings.append(f"{label} reached {threshold:.0%} of the heap or more by {where}.")
    if any(r["advancements"] or r["stats"] for r in rows):
        warnings.append("Offline registrations remain after a batch or at exit. Check ownership.")

    comparison = "No previous main sample available."
    if baseline:
        comparison = "Comparison skipped. Check coverage, heap limit or incomplete runs."
        if (not any(x["gaps"] or x["broken"] for x in (run, baseline))
                and baseline["limit"] == limit and baseline["passed"] == run["passed"]
                and baseline.get("open_rerun") == run["open_rerun"]
                and sorted(baseline["batches"]) == sorted(run["batches"])):
            end, old = rows[-1], baseline["samples"][-1]
            delta = end["postGc"] - old["postGc"]
            comparison = (f"Compared with `{baseline['revision']}` at the same heap, pass count and named batch sizes, "
                          f"observed peak {(end['peak'] - old['peak']) / MIB:+.1f} MiB, "
                          f"last post-GC {delta / MIB:+.1f} MiB, GC {end['gcMs'] - old['gcMs']:+d} ms, "
                          f"suite teams {rows[-2]['teams'] - baseline['samples'][-2]['teams']:+d}.")
            if delta >= .10 * limit:
                warnings.append("Last post-GC sample grew by at least 10% of the heap limit.")

    notes = []
    if run["open_rerun"]:
        name, count = run["open_rerun"]
        notes.append(f"- Rerun `{name}` ({count} tests) started before suite end. "
                     "Only the suite snapshot followed. No extra pass or end-of-batch sample was recorded.")
    lines = ["## GameTest memory", "",
             f"Revision `{run['revision']}` · {run['passed'] if run['passed'] is not None else 'unknown'} reported passes "
             f"· {len(run['batches'])} batch starts · {mib(limit)} MiB heap limit",
             "", comparison, "", *notes,
             *[f"- **Warning** — {message}" for message in warnings],
             *[f"- Unavailable {name} in {len(labels)} samples, first at `{labels[0]}`."
               for name, labels in run["unavailable"].items()], "",
             "Heap figures are MiB. Peak includes observed pre-GC usage. Post-GC repeats until GC end time changes. "
             "GC time is cumulative. Swept counts are the batch fallback. Offline counts are taken afterwards.",
             "", "| Batch or phase | Tests | Used | Peak | Post-GC | GC end ms | GC ms | Offline adv/stats | Swept adv/stats | Teams |",
             "|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|"]
    for row in rows:
        name = row["batch"] if row["phase"] == "batch" else row["phase"]
        cells = [f"`{name}`", row["tests"], mib(row["used"]), mib(row["peak"]), mib(row["postGc"]),
                 row["gcEndMs"], row["gcMs"], f"{row['advancements']}/{row['stats']}",
                 f"{row['sweptAdvancements']}/{row['sweptStats']}", row["teams"]]
        lines.append("| " + " | ".join("n/a" if v is None else str(v) for v in cells) + " |")
    lines += ["", "Inspect `gametest-memory.json` and `gametest-ci.log` in `coppermine-gametest-logs`. "
              "Start at the first affected named batch. Check offline counts, team growth and distinct GC times, "
              "then compare the suite and shutdown rows. A peak alone does not establish a leak."]
    return "\n".join(lines) + "\n", warnings


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("log", type=Path)
    parser.add_argument("--revision", default=os.getenv("GITHUB_SHA", "unknown"))
    parser.add_argument("--baseline", type=Path)
    args = parser.parse_args()
    if args.log.exists():
        with args.log.open(errors="replace") as lines:
            run = read_run(lines, args.revision)
    else:
        run = read_run([], args.revision)
    baseline = None
    if args.baseline and args.baseline.exists():
        try:
            baseline = json.loads(args.baseline.read_text())
        except (OSError, ValueError):
            print("::warning::Could not read previous memory report")
    try:
        markdown, warnings = summarize(run, baseline)
    except (KeyError, TypeError, IndexError, ValueError):
        if baseline is None:
            raise
        print("::warning::Previous memory report incompatible")
        markdown, warnings = summarize(run)
    Path("gametest-memory.json").write_text(json.dumps(run, indent=2) + "\n")
    Path("gametest-memory.md").write_text(markdown)
    for message in warnings:
        print("::warning title=GameTest memory::" + message)


if __name__ == "__main__":
    main()
