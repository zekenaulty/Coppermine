"""Confirm a normal stop before reading a disposable McBotty world's saved chunks."""
import errno
import os
import re
import time
from pathlib import Path

import coppermine_client
import rcon


def released(path):
    """Probe Minecraft's FileChannel lock without creating or modifying session.lock."""
    with path.open("rb") as handle:
        try:
            if os.name == "nt":
                import msvcrt
                msvcrt.locking(handle.fileno(), msvcrt.LK_NBRLCK, 1)
            else:
                import fcntl
                fcntl.lockf(handle, fcntl.LOCK_SH | fcntl.LOCK_NB)
        except OSError as error:
            if error.errno in (errno.EAGAIN, errno.EACCES):
                return False
            raise
        return True  # Closing the handle releases this probe's lock.


def stop_and_verify(server_dir, remote):
    """Wait for shutdown saves and world release. The launcher must still check its exit code."""
    server = Path(server_dir)
    marker = server / coppermine_client.MARKER
    lock = server / "world/session.lock"
    log = server / "logs/latest.log"
    if (not server.name.startswith("qa-server-")
            or any(p.resolve() != p.absolute() or not p.is_file()
                   for p in (marker, server / "server.properties", lock, log))
            or marker.read_text(encoding="utf-8") != "Made by tools/mcbotty. Deleted and rebuilt by every prepare-server.\n"):
        raise RuntimeError("expected a disposable McBotty server")
    props = rcon.properties(server)
    if (props.get("level-name") != "world" or props.get("online-mode") != "false"
            or props.get("server-ip") != "127.0.0.1" or props.get("enable-rcon") != "true"
            or not props.get("rcon.password") or remote.address != ("127.0.0.1", int(props["rcon.port"]))):
        raise RuntimeError("expected the fixture's loopback RCON address")
    original = lock.stat()
    if released(lock):
        raise RuntimeError("QA server does not hold the world lock")
    if not re.fullmatch(r"There are 0 of a max of \d+ players online:", remote.command("list").strip()):
        raise RuntimeError("expected an empty QA server")

    with log.open("rb") as stream:
        stream.seek(0, os.SEEK_END)
        deadline = time.monotonic() + 180
        if not remote.stop():
            raise RuntimeError("server did not stop")
        tail = b""
        while True:
            tail += stream.read()
            if b"[Server Watchdog/" in tail or b"/FATAL]" in tail or b"/ERROR]" in tail:
                raise RuntimeError("server reported an error during shutdown")
            stopping = re.search(rb"\[Server thread/INFO\].*: Stopping server\r?\n", tail)
            if stopping and re.search(rb"\[Server thread/INFO\].*: All dimensions are saved\r?\n", tail[stopping.end():]):
                if not os.path.samestat(original, lock.stat()):
                    raise RuntimeError("world lock replaced during shutdown")
                if released(lock):
                    return True
            if time.monotonic() >= deadline:
                raise TimeoutError("shutdown saves and world lock release not confirmed")
            time.sleep(0.25)
