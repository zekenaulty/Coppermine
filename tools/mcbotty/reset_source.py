"""Read a stopped, controller-owned McBotty fixture without creating a lock, marker or other file.

The caller must already own the run from preparation through clean shutdown. Neither a matching
directory name nor the fingerprint authenticates that history. Only Linux provides the read-only
lock, descriptor-relative opens, mount identity and no-atime reads used by this first inspector.
"""
import hashlib
import json
import os
import re
import stat
import sys
import uuid
from contextlib import contextmanager
from pathlib import Path

import coppermine_client

MAX_ENTRIES = 20000

if sys.platform == "linux":
    import fcntl


class Refused(Exception):
    """Public failure reason. Never relay a filename, tag, command or secret from the input."""


def require(ok, reason):
    if not ok:
        raise Refused(reason)


def roster(actors):
    require(1 <= len(actors) <= 4 and all(re.fullmatch(r"QA_[a-zA-Z0-9_]{1,13}", a) for a in actors)
            and len(set(a.lower() for a in actors)) == len(actors), "expected distinct synthetic QA_ actors")
    # UUIDUtil.createOfflinePlayerUUID uses Java's nameUUIDFromBytes, without a namespace.
    return {a: str(uuid.UUID(bytes=hashlib.md5(("OfflinePlayer:" + a).encode(), usedforsecurity=False).digest(),
                             version=3)) for a in sorted(actors)}


def mount(fd):
    for line in Path(f"/proc/self/fdinfo/{fd}").read_text().splitlines():
        if line.startswith("mnt_id:"):
            return int(line.split()[1])
    raise Refused("cannot verify mount")


@contextmanager
def opened(parent, name, directory=False):
    flags = os.O_RDONLY | os.O_NOFOLLOW | os.O_NONBLOCK | os.O_NOATIME
    if directory:
        flags |= os.O_DIRECTORY
    expected_type = stat.S_ISDIR if directory else stat.S_ISREG
    before = os.stat(name, dir_fd=parent, follow_symlinks=False)
    require(expected_type(before.st_mode) and before.st_uid == os.geteuid()
            and not before.st_mode & 0o022 and (directory or before.st_nlink == 1),
            "unowned, shared, linked or special input")
    fd = os.open(name, flags, dir_fd=parent)
    try:
        require(os.path.samestat(before, os.fstat(fd)) and (parent is None or mount(parent) == mount(fd)),
                "substitution or mount boundary")
        yield fd
        after = os.stat(name, dir_fd=parent, follow_symlinks=False)
        require(os.path.samestat(before, after) and before.st_ctime_ns == after.st_ctime_ns,
                "input changed during inspection")
    finally:
        os.close(fd)


def named(name, people):
    prefix, _, tail = name.rpartition("/")
    suffixes = {"playerdata": (".dat", ".dat_old"), "stats": (".json",),
                "advancements": (".json",), "ftbteams/player": (".snbt",)}
    if prefix in suffixes:
        require(any(tail == uid + suffix for uid in people.values() for suffix in suffixes[prefix]),
                "unexpected actor or unrecognized personal record")


def check_settings(raw):
    # Accept the simple key=value form emitted by prepare-server and the dedicated server.
    # Reject escaped keys, continuations and duplicates rather than risk another effective value.
    entries = {}
    for line in raw.decode("utf-8").splitlines():
        if not line or line.startswith(("#", "!")):
            continue
        key, separator, value = line.partition("=")
        require(separator and re.fullmatch("[a-z0-9._-]+", key) and key not in entries
                and not value.endswith("\\"), "ambiguous server properties")
        entries[key] = value
    expected = {"level-name": "world", "server-ip": "127.0.0.1", "online-mode": "false",
                "motd": "Coppermine McBotty QA server"}
    require(expected.items() <= entries.items(), "expected a dedicated offline McBotty loopback server")


def snapshot(name, people, root):
    """Fingerprint the private run and return only bounded detached metadata to the decoder."""
    require(sys.platform == "linux", "read-only inspection requires Linux")
    require(coppermine_client.NAME.fullmatch(name), "invalid McBotty server name")
    root = Path(root).absolute()
    require(root.resolve(strict=True) == root, "checkout path includes a link")
    server_name = coppermine_client.server_dir(name, root).name
    digest = hashlib.sha256(json.dumps(["reset-preview-v1", name, people], sort_keys=True).encode())
    records = {}
    entries = total = retained = 0

    def names(fd):
        # Charge before sorting. Parent lists stay live while we descend into subdirectories.
        nonlocal entries
        with os.scandir(fd) as stream:
            for entry in stream:
                entries += 1
                require(entries <= MAX_ENTRIES, "too many fixture entries")
                yield entry.name

    def fingerprint(path, fd, keep=False):
        nonlocal total, retained
        info = os.fstat(fd)
        total += info.st_size
        require(total <= 1024**3, "fixture exceeds inspection budget")
        # Bind even identical copies to this local inode and include directories and the existing lock.
        digest.update(json.dumps([path, info.st_dev, info.st_ino, info.st_size, info.st_ctime_ns]).encode())
        if stat.S_ISDIR(info.st_mode):
            return
        if keep:
            retained += info.st_size
            require(info.st_size <= 4 * 1024**2 and retained <= 32 * 1024**2, "metadata exceeds inspection budget")
        raw = bytearray()
        remaining = info.st_size
        while remaining:
            block = os.read(fd, min(remaining, 128 * 1024))
            require(block, "truncated input")
            digest.update(block)
            remaining -= len(block)
            if keep:
                raw.extend(block)
        return bytes(raw)

    def scan(fd, path):
        require(path.count("/") <= 24, "excessive nesting")
        fingerprint(path, fd)
        for child in sorted(names(fd)):
            if path == "world" and child == "session.lock":
                continue  # Closing a second descriptor would drop our POSIX lock.
            key = f"{path}/{child}"
            directory = stat.S_ISDIR(os.stat(child, dir_fd=fd, follow_symlinks=False).st_mode)
            with opened(fd, child, directory) as item:
                if directory:
                    scan(item, key)
                    continue
                rel = key.removeprefix("world/")
                named(rel, people)
                keep = key.startswith("world/") and (
                    rel in ("level.dat", "level.dat_old", "coppermine-industrial.json")
                    or rel.startswith(("playerdata/", "advancements/", "stats/", "ftbteams/", "ftbchunks/", "ftbquests/"))
                    or rel in ("data/coppermine_homes.dat", "data/coppermine_companions.dat",
                               "data/coppermine_production_mastery.dat", "data/coppermine_offline_home_respawns.dat"))
                raw = fingerprint(key, item, keep)
                if keep:
                    records[rel] = raw

    with opened(None, root, True) as checkout, opened(checkout, "runs", True) as runs, \
            opened(runs, server_name, True) as server:
        with opened(server, coppermine_client.MARKER) as marker:
            stamp = b"Made by tools/mcbotty. Deleted and rebuilt by every prepare-server.\n"
            require(fingerprint("marker", marker, True) == stamp, "not a disposable McBotty server")
        with opened(server, "server.properties") as props:
            check_settings(fingerprint("properties", props, True))
        with opened(server, "world", True) as world, opened(world, "session.lock") as lock:
            try:
                fcntl.lockf(lock, fcntl.LOCK_SH | fcntl.LOCK_NB)
            except BlockingIOError:
                raise Refused("active world") from None
            require(fingerprint("lock", lock, True) == "☃".encode(), "unrecognized world lock")
            for leaf in sorted(names(server)):
                if leaf in ("ops.json", "whitelist.json", "usercache.json"):
                    with opened(server, leaf) as item:
                        players = json.loads(fingerprint(leaf, item, True))
                        require(isinstance(players, list) and all(entry["name"] in people and
                                people[entry["name"]] == entry["uuid"] for entry in players),
                                "unexpected server identity")
            scan(world, "world")
            with opened(server, "config", True) as config:
                scan(config, "config")
    return digest.hexdigest(), records
