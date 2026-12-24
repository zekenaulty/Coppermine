"""Sample a McBotty QA server's JVM while a scenario runs, then summarise it by phase.

python server_memory.py sample --server-dir runs/qa-server-NAME --out DIR [--interval 2] [--tps-every 15]
    Runs until DIR/stop exists. Every interval it finds the server's game JVM (a NeoForge dev launch of this
    checkout's server run, so a restart's new process is picked up), and appends one row to DIR/samples.jsonl:
    the G1 heap from `jstat -gc` (used, committed, old generation, GC counts and times), the process's working set and
    peak working set, and whether RCON is listening. Every --tps-every seconds it also asks the server for
    `neoforge tps`. On each new process it turns on GC logging with `jcmd PID VM.log`, into DIR/gc-PID.log, so every
    pause and the heap left after it are recorded (written in the server's folder, copied to DIR). Only this folder's server is sampled; clients and Gradle aren't.
python server_memory.py mark --out DIR LABEL
    Appends a timestamped phase marker to DIR/markers.jsonl. A phase runs from its marker to the next one.
python server_memory.py report --out DIR [--server-log FILE ...]
    Writes DIR/summary.json and prints it: per phase, the peak and settled heap used, the heap left after GC (the
    lowest and highest post-GC values from the GC logs, and the same after mixed or full collections, which is the live
    set), peak and settled working set, the longest GC pause and total
    GC time, the lowest TPS read, and "Can't keep up" or OutOfMemoryError lines from the server logs given.
Needs the JDK's jstat and jcmd, from PATH or JAVA_HOME. The working set comes from Windows' process counters, or on
Linux from /proc/PID/status (resident set and its peak).
"""
import argparse
import ctypes
import json
import os
import re
import shutil
import statistics
import subprocess
import sys
import time
from datetime import datetime, timezone
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
sys.path.insert(0, str(HERE))
import rcon  # noqa: E402


def tool(name):
    home = os.environ.get("JAVA_HOME")
    found = shutil.which(name) or (shutil.which(name, path=str(Path(home) / "bin")) if home else None)
    if not found:
        raise SystemExit(f"{name} not found on PATH or in JAVA_HOME")
    return found


class _Counters(ctypes.Structure):
    _fields_ = [("cb", ctypes.c_uint32), ("PageFaultCount", ctypes.c_uint32), ("PeakWorkingSetSize", ctypes.c_size_t),
                ("WorkingSetSize", ctypes.c_size_t), ("QuotaPeakPagedPoolUsage", ctypes.c_size_t),
                ("QuotaPagedPoolUsage", ctypes.c_size_t), ("QuotaPeakNonPagedPoolUsage", ctypes.c_size_t),
                ("QuotaNonPagedPoolUsage", ctypes.c_size_t), ("PagefileUsage", ctypes.c_size_t),
                ("PeakPagefileUsage", ctypes.c_size_t)]


def resident_set(status):
    """(resident set, peak resident set) in MB from the text of Linux's /proc/PID/status."""
    sizes = {}
    for line in status.splitlines():
        key, _, value = line.partition(":")
        if key in ("VmRSS", "VmHWM") and value.split():
            sizes[key] = round(int(value.split()[0]) / 1024, 1)  # reported in kB
    return sizes.get("VmRSS"), sizes.get("VmHWM")


def working_set(pid):
    """(working set, peak working set) in MB, or (None, None) once the process is gone. On Linux these are the
    resident set and its high-water mark."""
    if os.name != "nt":
        try:
            return resident_set(Path(f"/proc/{pid}/status").read_text(encoding="utf-8"))
        except OSError:
            return None, None
    kernel32 = ctypes.WinDLL("kernel32", use_last_error=True)
    handle = kernel32.OpenProcess(0x1000, False, pid)  # PROCESS_QUERY_LIMITED_INFORMATION
    if not handle:
        return None, None
    try:
        counters = _Counters()
        counters.cb = ctypes.sizeof(counters)
        if not kernel32.K32GetProcessMemoryInfo(handle, ctypes.byref(counters), counters.cb):
            return None, None
        return round(counters.WorkingSetSize / 2**20, 1), round(counters.PeakWorkingSetSize / 2**20, 1)
    finally:
        kernel32.CloseHandle(handle)


def working_dir(properties):
    """user.dir from `jcmd PID VM.system_properties`, whose values escape colons and backslashes."""
    for line in properties.splitlines():
        if line.startswith("user.dir="):
            return re.sub(r"\\(.)", r"\1", line[len("user.dir="):].strip())
    return None


def same_dir(a, b):
    return os.path.normcase(os.path.normpath(str(a))) == os.path.normcase(os.path.normpath(str(b)))


def server_pid(jcmd, server_dir):
    """The game JVM running server_dir: a NeoForge dev launch of this checkout's server run whose working directory, the
    run's game directory, is server_dir. Every QA server from one checkout shares the run's argument file, so the
    folder decides; more than one match is refused rather than guessed."""
    listing = subprocess.run([jcmd, "-l"], capture_output=True, text=True, timeout=30).stdout
    root = str(ROOT).lower().replace("/", "\\")
    found = []
    for line in listing.splitlines():
        pid, _, rest = line.partition(" ")
        flat = rest.lower().replace("\\\\", "\\").replace("/", "\\")
        if "devlaunch" in flat and "serverrunprogramargs" in flat and root in flat:
            properties = subprocess.run([jcmd, pid, "VM.system_properties"], capture_output=True, text=True,
                                        timeout=30).stdout
            folder = working_dir(properties)
            if folder and same_dir(folder, Path(server_dir).resolve()):
                found.append(int(pid))
    if len(found) > 1:
        raise SystemExit(f"more than one JVM runs {server_dir}: {found}")
    return found[0] if found else None


def jstat_gc(jstat, pid):
    out = subprocess.run([jstat, "-gc", str(pid)], capture_output=True, text=True, timeout=30).stdout.split("\n")
    if len(out) < 2 or not out[1].strip():
        return None
    values = dict(zip(out[0].split(), out[1].split()))
    try:
        kb = {k: float(values[k]) for k in ("S0C", "S1C", "S0U", "S1U", "EC", "EU", "OC", "OU")}
    except (KeyError, ValueError):
        return None
    return {"heap_used_mb": round((kb["S0U"] + kb["S1U"] + kb["EU"] + kb["OU"]) / 1024, 1),
            "heap_committed_mb": round((kb["S0C"] + kb["S1C"] + kb["EC"] + kb["OC"]) / 1024, 1),
            "old_used_mb": round(kb["OU"] / 1024, 1),
            "young_gcs": int(float(values.get("YGC", 0))), "full_gcs": int(float(values.get("FGC", 0))),
            "gc_seconds": float(values.get("GCT", 0))}


GC_LOG = "mcbotty-gc-{pid}.log"


def now():
    return datetime.now(timezone.utc).isoformat(timespec="milliseconds")


def sample(server_dir, out, interval, tps_every):
    out.mkdir(parents=True, exist_ok=True)
    jstat, jcmd = tool("jstat"), tool("jcmd")
    port = int(rcon.properties(server_dir).get("rcon.port", "0"))
    logged, last_tps, pid = set(), 0.0, None
    with (out / "samples.jsonl").open("a", encoding="utf-8") as rows:
        while not (out / "stop").exists():
            started = time.monotonic()
            if pid is None or working_set(pid)[0] is None:
                pid = server_pid(jcmd, server_dir)
            row = {"wall": now(), "pid": pid}
            if pid is not None:
                if pid not in logged:
                    # A path relative to the server's folder: a drive letter's colon or quotes don't survive jcmd.
                    answer = subprocess.run([jcmd, str(pid), "VM.log", f"output=file={GC_LOG.format(pid=pid)}", "what=gc",
                                             "decorators=utctime,uptime"], capture_output=True, text=True, timeout=30)
                    row["gc_log"] = " ".join(answer.stdout.split())[-160:]
                    logged.add(pid)
                row.update(jstat_gc(jstat, pid) or {})
                row["working_set_mb"], row["peak_working_set_mb"] = working_set(pid)
                row["rcon_up"] = rcon.listener(port) is not None
                if row["rcon_up"] and time.monotonic() - last_tps >= tps_every:
                    last_tps = time.monotonic()
                    try:
                        client = rcon.Rcon.for_server(server_dir, timeout=10)
                        reply = client.command("neoforge tps")
                        client.close()
                        overall = re.search(r"Overall: ([\d.]+) TPS \(([\d.]+) ms/tick\)", reply)
                        if overall:
                            row["tps"], row["mspt"] = float(overall.group(1)), float(overall.group(2))
                    except (ConnectionError, OSError, TimeoutError):
                        pass
            rows.write(json.dumps(row) + "\n")
            rows.flush()
            copy_gc_logs(server_dir, out)
            time.sleep(max(0.0, interval - (time.monotonic() - started)))
    copy_gc_logs(server_dir, out)


def copy_gc_logs(server_dir, out):
    for log in Path(server_dir).glob(GC_LOG.format(pid="*")):
        shutil.copyfile(log, out / log.name.removeprefix("mcbotty-"))


def mark(out, label):
    out.mkdir(parents=True, exist_ok=True)
    with (out / "markers.jsonl").open("a", encoding="utf-8") as markers:
        markers.write(json.dumps({"wall": now(), "label": label}) + "\n")


PAUSE = re.compile(r"^\[(?P<time>[^\]]+)\].*GC\(\d+\) Pause (?P<kind>.*?) "
                   r"(?P<before>\d+)M->(?P<after>\d+)M\((?P<size>\d+)M\) (?P<ms>[\d.]+)ms")


def pauses(out):
    found = []
    for log in sorted(Path(out).glob("gc-*.log*")):
        for line in log.read_text(encoding="utf-8", errors="replace").splitlines():
            match = PAUSE.match(line)
            if match:
                stamp = re.sub(r"([+-]\d\d)(\d\d)$", r"\1:\2", match["time"])  # utctime ends +0000
                found.append({"wall": datetime.fromisoformat(stamp).isoformat(),
                              "kind": match["kind"].strip(), "after_mb": int(match["after"]),
                              "heap_mb": int(match["size"]), "ms": float(match["ms"])})
    return found


def reclaims(pause):
    return "Mixed" in pause["kind"] or pause["kind"].startswith("Full")


def parse(wall):
    return datetime.fromisoformat(wall)


def settled(values):
    """The median of a phase's last quarter: where it sat once things calmed down."""
    tail = values[len(values) * 3 // 4:] or values
    return round(statistics.median(tail), 1) if tail else None


def report(out, server_logs):
    out = Path(out)
    samples = [json.loads(line) for line in (out / "samples.jsonl").read_text(encoding="utf-8").splitlines() if line]
    markers = sorted((json.loads(line) for line in (out / "markers.jsonl").read_text(encoding="utf-8").splitlines() if line),
                     key=lambda m: parse(m["wall"]))
    gc = pauses(out)
    summary = {"phases": []}
    for index, marker in enumerate(markers):
        start = parse(marker["wall"])
        end = parse(markers[index + 1]["wall"]) if index + 1 < len(markers) else None

        def inside(wall):
            moment = parse(wall)
            return moment >= start and (end is None or moment < end)

        rows = [s for s in samples if inside(s["wall"]) and s.get("pid")]
        heap = [s["heap_used_mb"] for s in rows if "heap_used_mb" in s]
        sets = [s["working_set_mb"] for s in rows if s.get("working_set_mb") is not None]
        tps = [s["tps"] for s in rows if "tps" in s]
        phase_gc = [p for p in gc if inside(p["wall"])]
        summary["phases"].append({
            "phase": marker["label"], "seconds": round(((end or parse(samples[-1]["wall"])) - start).total_seconds()),
            "processes": sorted({s["pid"] for s in rows}),
            "heap_used_mb": {"peak": max(heap, default=None), "settled": settled(heap)},
            "heap_committed_mb_peak": max((s["heap_committed_mb"] for s in rows if "heap_committed_mb" in s), default=None),
            "heap_after_gc_mb": {"lowest": min((p["after_mb"] for p in phase_gc), default=None),
                                 "highest": max((p["after_mb"] for p in phase_gc), default=None)},
            # A young pause leaves old garbage in place; mixed and full pauses show what is really live.
            "heap_after_mixed_gc_mb": {"lowest": min((p["after_mb"] for p in phase_gc if reclaims(p)), default=None),
                                       "highest": max((p["after_mb"] for p in phase_gc if reclaims(p)), default=None)},
            "working_set_mb": {"peak": max(sets, default=None), "settled": settled(sets)},
            "gc": {"pauses": len(phase_gc), "longest_ms": max((p["ms"] for p in phase_gc), default=None),
                   "total_ms": round(sum(p["ms"] for p in phase_gc), 1),
                   "mixed_or_full": sum(1 for p in phase_gc if reclaims(p)),
                   "full": sum(1 for p in phase_gc if p["kind"].startswith("Full"))},
            "tps_lowest": min(tps, default=None),
            "mspt_highest": max((s["mspt"] for s in rows if "mspt" in s), default=None)})
    warnings = []
    for log in server_logs:
        for line in Path(log).read_text(encoding="utf-8", errors="replace").splitlines():
            if "Can't keep up" in line or "OutOfMemoryError" in line:
                warnings.append(line.strip()[:200])
    summary["warnings"] = warnings
    summary["peak_working_set_mb"] = max((s.get("peak_working_set_mb") or 0 for s in samples), default=None)
    (out / "summary.json").write_text(json.dumps(summary, indent=1) + "\n", encoding="utf-8")
    return summary


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = parser.add_subparsers(dest="cmd", required=True)
    p = sub.add_parser("sample")
    p.add_argument("--server-dir", required=True)
    p.add_argument("--out", required=True)
    p.add_argument("--interval", type=float, default=2.0)
    p.add_argument("--tps-every", type=float, default=15.0)
    p = sub.add_parser("mark")
    p.add_argument("--out", required=True)
    p.add_argument("label")
    p = sub.add_parser("report")
    p.add_argument("--out", required=True)
    p.add_argument("--server-log", nargs="*", default=[])
    args = parser.parse_args(argv)
    if args.cmd == "sample":
        sample(Path(args.server_dir), Path(args.out), args.interval, args.tps_every)
    elif args.cmd == "mark":
        mark(Path(args.out), args.label)
    else:
        print(json.dumps(report(args.out, args.server_log), indent=1))


if __name__ == "__main__":
    main()
