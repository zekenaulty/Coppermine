"""Production benchmark reports (#395).

The benchmark GameTests (batch ``benchmark``) log one ``COPPERMINE-BENCHMARK {json}`` line per scenario. This script
reads those lines from a GameTest log and compares them with the checked-in baseline.

    python scripts/production_benchmark.py report LOG        print each scenario and its change from the baseline
    python scripts/production_benchmark.py rebaseline LOG    deliberately replace the baseline with LOG's results

A log comes from a local run (``./gradlew -Pcoppermine -PcopperTests runGameTestServer -PgameTests=benchmark``, log in
``runs/coppermine-gametest/logs/latest.log``) or from CI (``gh run view RUN --log > ci.log``).
"""
import argparse
import json
import math
import pathlib
import sys

LOGGER = "[de.zy.co.ProductionBenchmarkGameTests/"
MARKER = "COPPERMINE-BENCHMARK "
BASELINE = pathlib.Path(__file__).resolve().parent.parent / "coppermine/src/testmod/resources/benchmarks/production-baseline.json"
# Small whole-number results such as levels and ranks may shift by one when a seeded draw lands on either side of a
# boundary. Everything else seeded is a count of independent finds, which may move by four standard deviations of a
# Poisson count: sqrt of the count, at least one.
STEP_KEYS = ("practice.worker_mining_level", "practice.mining_rank", "tool.mining_level", "talent.")
RERUN = [
    "Cobbleforge payouts, Stone Hammer conversion or the forge's drop handling",
    "Omni-Tool speed, wear, repair, experience or mastery rules",
    "companion work, rounds, storage, recovery or talent auto-buy",
    "mining pockets, ranks, proofs, operator caps or the Expert progression defaults",
    "player break speed, Mining practice or pocket XP",
]
ABOUT = ("One hour (72,000 ticks) of real production code under Expert progression rules. Exact values must match. "
         "Near values follow a fixed process but shift slightly with random draws, and may move by one percent. "
         "Seeded values come from fixed seeds and may move by their tolerance. Rebaseline only on purpose, with "
         "scripts/production_benchmark.py rebaseline LOG, and explain the change in the pull request.")


def reports(text, *, strict=False):
    """Ad hoc inspection keeps the last result. Verification requires one report per scenario."""
    found = {}
    for line in text.splitlines():
        if strict:
            prefix, _, message = line.partition("]: ")
            if not prefix.endswith(LOGGER) or not message.strip().startswith(MARKER):
                continue
        at = line.find(MARKER)
        if at < 0:
            continue
        report = json.loads(line[at + len(MARKER):])
        name = report.get("scenario") if isinstance(report, dict) else None
        if not isinstance(name, str) or not name.strip():
            raise ValueError("Missing benchmark scenario name")
        if strict:
            if name in found:
                raise ValueError(f"Repeated benchmark scenario: {name}")
            groups = [report.get(kind, {}) for kind in ("exact", "near", "seeded")]
            if any(not isinstance(group, dict) or any(type(v) is not int for v in group.values())
                   for group in groups):
                raise ValueError(f"Malformed measurements for benchmark scenario: {name}")
            if not any(groups):
                raise ValueError(f"No measured values for benchmark scenario: {name}")
        found[name] = report
    return found


def require_scenarios(found, baseline, *, adding=False):
    """Keep the reviewed scenario set even when the total number of reports looks right."""
    expected = baseline.get("scenarios") if isinstance(baseline, dict) else None
    if not isinstance(expected, dict) or not expected:
        raise ValueError("Missing production benchmark baseline scenarios")
    missing = expected.keys() - found.keys()
    if missing:
        raise ValueError("Missing benchmark scenarios: " + ", ".join(sorted(missing)))
    new = found.keys() - expected.keys()
    if new and not adding:
        raise ValueError("No benchmark baseline for: " + ", ".join(sorted(new)))


def tolerance(key, value):
    if any(key == step or key.startswith(step) for step in STEP_KEYS):
        return 1
    return math.ceil(4 * math.sqrt(max(abs(value), 1)))


def near_band(value):
    """Nearly fixed totals may move by one percent, and at least one. Mirrors ProductionBenchmark.nearBand."""
    return max(1, (abs(value) + 99) // 100)


def baseline_from(found):
    scenarios = {}
    for name in sorted(found):
        report = found[name]
        scenarios[name] = {
            "setup": report.get("setup", {}),
            "exact": dict(sorted(report.get("exact", {}).items())),
            "near": {key: {"value": value, "tolerance": near_band(value)}
                     for key, value in sorted(report.get("near", {}).items())},
            "seeded": {key: {"value": value, "tolerance": tolerance(key, value)}
                       for key, value in sorted(report.get("seeded", {}).items())},
        }
    return {"about": ABOUT, "rerun_after_changes_to": RERUN,
            "tolerance": "near: one percent, at least 1; seeded counts: ceil(4 * sqrt(max(value, 1))); "
                         "seeded levels, ranks and talent ranks: 1",
            "scenarios": scenarios}


def compare(report, baseline):
    """Rows of (kind, key, value, baseline, delta, ok) for one scenario. Mirrors ProductionBenchmark.compare."""
    entry = baseline.get("scenarios", {}).get(report["scenario"])
    rows = []
    if entry is None:
        for kind in ("exact", "near", "seeded"):
            for key, value in sorted(report.get(kind, {}).items()):
                rows.append((kind, key, value, None, None, False))
        return rows
    exact = entry.get("exact", {})
    for key in sorted(set(exact) | set(report.get("exact", {}))):
        got, want = report.get("exact", {}).get(key, 0), exact.get(key, 0)
        rows.append(("exact", key, got, want, got - want, got == want))
    for kind in ("near", "seeded"):
        bands = entry.get(kind, {})
        for key in sorted(set(bands) | set(report.get(kind, {}))):
            got = report.get(kind, {}).get(key, 0)
            if key not in bands:
                rows.append((kind, key, got, None, None, False))
                continue
            want, band = bands[key]["value"], bands[key]["tolerance"]
            rows.append((kind, key, got, want, got - want, abs(got - want) <= band))
    return rows


def render(found, baseline, out=sys.stdout):
    failures = 0
    for name in sorted(found):
        report = found[name]
        setup = report.get("setup", {})
        print(f"\n{name}  (rules {setup.get('profile_rules')}, seed {setup.get('seed')}, revision {setup.get('revision')})", file=out)
        for kind, key, got, want, delta, ok in compare(report, baseline):
            mark = "  " if ok else "!!"
            if want is None:
                print(f"{mark} {kind:6} {key:44} {got:>12}   (no baseline)", file=out)
            else:
                print(f"{mark} {kind:6} {key:44} {got:>12}   baseline {want:>12}   {delta:+d}", file=out)
            failures += 0 if ok else 1
        for part in ("converted", "info"):
            for key, value in sorted(report.get(part, {}).items()):
                print(f"   info   {key:44} {value:>12}", file=out)
    return failures


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("command", choices=["report", "rebaseline"])
    parser.add_argument("log", type=pathlib.Path)
    parser.add_argument("--baseline", type=pathlib.Path, default=BASELINE)
    args = parser.parse_args(argv)
    try:
        found = reports(args.log.read_text(encoding="utf-8", errors="replace"), strict=True)
        if not found:
            raise ValueError(f"No {MARKER.strip()} lines in {args.log}")
        if args.command == "report" or args.baseline.exists():
            baseline = json.loads(args.baseline.read_text(encoding="utf-8"))
            require_scenarios(found, baseline, adding=args.command == "rebaseline")
    except (ValueError, OSError) as error:
        print(error, file=sys.stderr)
        return 2
    if args.command == "rebaseline":
        args.baseline.parent.mkdir(parents=True, exist_ok=True)
        args.baseline.write_text(json.dumps(baseline_from(found), indent=2) + "\n", encoding="utf-8")
        print(f"Wrote {len(found)} scenarios to {args.baseline}. Explain the change in the pull request.")
        return 0
    failures = render(found, baseline)
    print(f"\n{failures} value(s) outside the baseline." if failures else "\nAll values within the baseline.")
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
