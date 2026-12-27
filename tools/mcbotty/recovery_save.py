"""Conservative admission check for the disposable factory interruption controls."""
import re
import subprocess
import time

import server_memory


def workers(dump):
    """Compare Java IDs as well as CPU counters. Replacing a worker isn't idleness."""
    counters = {}
    for thread in re.split(r'^"', dump, flags=re.MULTILINE)[1:]:
        name, _, header = thread.partition('"')
        if name.startswith(("wgen_", "worldgen")) or ".level.levelgen." in header:
            raise RuntimeError("generation in progress")
        # Minecraft temporarily renames pool workers after the task they're running.
        if not (name.startswith(("Worker-", "IO-Worker-", "ForkJoinPool-", "Chunk-", "RegionFile"))
                or "ForkJoinWorkerThread.run" in header):
            continue
        match = re.match(r" #(\d+) .*?\bcpu=(\d+(?:\.\d+)?)ms\b", header)
        if not match or not re.search(r"Thread.State: (?:TIMED_)?WAITING \(parking\)", header):
            raise RuntimeError("worker busy or counters unavailable")
        counters[name, match[1]] = match[2]
    if not any(name.startswith("Worker-Main-") for name, _ in counters):
        raise RuntimeError("no main worker counters")
    return counters


def regions(world):
    files = {}
    for path in world.rglob("*.mca"):
        stat = path.stat()
        files[path] = stat.st_mtime_ns, stat.st_size
    if not any(path.parent == world / "region" for path in files):
        raise RuntimeError("no overworld region files")
    return files


def require_quiet(world, tick, frozen, note):
    """Observe two five-second windows. Never retry or submit a save from here."""
    try:
        jcmd = server_memory.tool("jcmd")
        pid = server_memory.server_pid(jcmd, world.parent)
        if not pid:
            raise RuntimeError("cannot identify the QA server")
        previous = None
        for sample in range(3):
            if sample:
                time.sleep(5)
            dump = subprocess.run([jcmd, str(pid), "Thread.print"], capture_output=True,
                                  text=True, timeout=10, check=True)
            current = workers(dump.stdout), regions(world)
            start = time.monotonic()
            now = tick()
            elapsed = time.monotonic() - start
            note(dict(sample=sample, workers=len(current[0]), regions=len(current[1]),
                      tick=now, seconds=round(elapsed, 3)))
            if now != frozen or elapsed >= 2:
                raise RuntimeError("tick advanced or server slow to respond")
            if previous and previous != current:
                raise RuntimeError("worker activity or region writes")
            previous = current
    except (OSError, subprocess.SubprocessError, RuntimeError, SystemExit, ValueError) as exc:
        note(dict(deferred=str(exc)))
        raise RuntimeError(f"flush deferred: {exc}") from exc
