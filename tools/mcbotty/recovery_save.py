"""Ordinary saves and guarded synchronous checkpoints for disposable QA servers."""
import re
import subprocess
import time

import server_memory
import world_files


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


def require_quiet(world, tick, frozen, note, *, settle=False):
    """Require two consecutive quiet five-second windows. Never issue a save."""
    try:
        jcmd = server_memory.tool("jcmd")
        pid = server_memory.server_pid(jcmd, world.parent)
        if not pid:
            raise RuntimeError("cannot identify the QA server")
        previous = None
        quiet = 0
        # A freshly placed block can have writes still draining. Allow bounded
        # settling only for live inspection, never for the interruption controls.
        for sample in range(7 if settle else 3):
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
            if previous == current:
                quiet += 1
                if quiet == 2:
                    return
            elif previous:
                quiet = 0
                if not settle:
                    break
            previous = current
        raise RuntimeError("worker activity or region writes")
    except (OSError, subprocess.SubprocessError, RuntimeError, SystemExit, ValueError) as exc:
        note(dict(deferred=str(exc)))
        raise RuntimeError(f"flush deferred: {exc}") from exc


def save_records(cmd):
    """Save player and server records. This does not establish region durability."""
    reply = cmd("save-all")
    if "Saved the game" not in reply.splitlines():
        raise RuntimeError(f"save failed: {reply}")


def require_clients(cmd, clients):
    names = sorted(c.name for c in clients)
    roster = re.fullmatch(r"There are (\d+) of a max of \d+ players online: (.+)", cmd("list").strip())
    if not names or not roster or int(roster[1]) != len(names) or sorted(roster[2].split(", ")) != names:
        raise RuntimeError("unexpected player list during save check")
    for client in clients:
        if not client.status().get("in_world") or (client.state().get("player") or {}).get("name") != client.name:
            raise RuntimeError(f"{client.name}: client not ready for save check")


def read_live(world, cmd, clients, read):
    """For a live region read only. Leave a running QA server running, even on deferral."""
    def tick():
        reply = cmd("time query gametime").strip()
        match = re.fullmatch(r"The time is (\d+)", reply)
        if not match:
            raise RuntimeError(f"cannot read game time: {reply}")
        return int(match[1])

    if not (world.parent / ".mcbotty-disposable").is_file():
        raise RuntimeError("expected a disposable QA server")
    require_clients(cmd, clients)
    if cmd("tick query").partition("\n")[0].strip() != "The game is running normally":
        raise RuntimeError("expected a running server before region check")
    try:
        if cmd("tick freeze").strip() != "The game is frozen":
            raise RuntimeError("could not pause for region check")
        frozen = tick()
        require_quiet(world, tick, frozen, lambda sample: print("region check", sample, flush=True), settle=True)
        start = time.monotonic()
        require_clients(cmd, clients)
        if tick() != frozen or time.monotonic() - start >= 2:
            raise RuntimeError("flush deferred: tick advanced or final readiness checks too slow")
        reply = cmd("save-all flush")
        if "Saved the game" not in reply.splitlines() or tick() != frozen:
            raise RuntimeError(f"unconfirmed flush at tick {frozen}: {reply}")
        require_clients(cmd, clients)
        if world_files.read(world / "level.dat")["Data"]["Time"] != frozen:
            raise RuntimeError("level clock does not match the flush")
        result = read()
        require_clients(cmd, clients)
        if tick() != frozen:
            raise RuntimeError("tick advanced during region read")
        return result
    finally:
        if cmd("tick unfreeze").strip() != "The game is running normally":
            raise RuntimeError("could not resume the QA server after region check")
