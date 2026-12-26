"""Index a v1 repository lesson store. No model calls, remote reads or background jobs."""
import argparse
from contextlib import contextmanager
from datetime import datetime, timedelta, timezone
from hashlib import sha256
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile

from agent_skills import LESSON_ID, PRIVATE, lesson_record_problems
from scoped_guidance import receipt


def encode(obj):
    return (json.dumps(obj, ensure_ascii=False, sort_keys=True, separators=(",", ":")) + "\n").encode()


def digest(value):
    return sha256(encode(value)).hexdigest()


def publish(path, data, *, create=False):
    """Flush before visibility. A capture must never replace an existing record."""
    fd, filename = tempfile.mkstemp(dir=path.parent)
    name = Path(filename)
    try:
        with os.fdopen(fd, "wb") as tmp:
            tmp.write(data)
            tmp.flush()
            os.fsync(tmp.fileno())
        if create:
            os.link(name, path)
        else:
            os.replace(name, path)
    finally:
        name.unlink(missing_ok=True)


@contextmanager
def exclusive(directory):
    """A process exit, including a crash, releases the kernel lock."""
    directory.mkdir(parents=True, exist_ok=True)
    with (directory / "writer.lock").open("a+b") as lock:
        if os.name == "nt":
            import msvcrt
            lock.seek(0)
            msvcrt.locking(lock.fileno(), msvcrt.LK_LOCK, 1)
        else:
            import fcntl
            fcntl.flock(lock, fcntl.LOCK_EX)
        yield


def revision(path):
    if path.is_symlink() or not path.is_file():
        raise ValueError(f"expected a regular file: {path.name}")
    stat = path.stat()
    return [stat.st_dev, stat.st_ino, stat.st_size, stat.st_mtime_ns, stat.st_ctime_ns]


def stamp(now):
    return now.isoformat(timespec="seconds").replace("+00:00", "Z")


def classify(cards):
    """Only accepted corrections and retractions retire records. Keep disputed forks visible."""
    ancestors, visiting, replaced = {}, set(), set()

    def visit(key):
        if key not in cards or key in visiting:
            raise ValueError(f"missing or circular supersession: {key}")
        if key in ancestors:
            return
        visiting.add(key)
        lineage = set()
        for old in cards[key].get("supersedes", []):
            visit(old)
            if cards[key]["status"] != "candidate":
                replaced.add(old)
                lineage.add(cards[old]["match"])
                lineage.update(ancestors[old])
        visiting.remove(key)
        ancestors[key] = lineage

    for key in cards:
        visit(key)
    # An exact duplicate cannot resurrect a corrected lesson.
    retired_matches = {cards[key]["match"] for key in replaced}
    replaced.update(key for key, card in cards.items() if card["match"] in retired_matches)
    groups, branches = {}, {}
    for key, card in sorted(cards.items()):
        if key in replaced:
            continue
        groups.setdefault(card["match"], []).append(key)
        for previous in ancestors[key]:
            branches.setdefault(previous, set()).add(card["match"])
    forks = {sig for sig, choices in branches.items() if len(choices) > 1}
    conflicts = sorted(k for k in replaced if cards[k]["match"] in forks)
    disputed = {sig for ancestor in forks for sig in branches[ancestor]}
    return {"active": [ids[0] for sig, ids in groups.items() if sig not in disputed
                       and cards[ids[0]]["status"] == "accepted"],
            "pending": [ids[0] for sig, ids in groups.items()
                        if cards[ids[0]]["status"] != "retracted"
                        and (sig in disputed or cards[ids[0]]["status"] == "candidate")],
            "conflicts": conflicts, "retired": sorted(replaced),
            "duplicates": {ids[0]: ids[1:] for ids in groups.values() if len(ids) > 1}}


class Store:
    def __init__(self, root, cache=None):
        self.root = Path(root).resolve()
        self.base = self.root / ".agents/learning"
        self.files = self.base / "records"
        if not self.files.is_dir() or self.files.resolve() != self.files:
            raise ValueError("expected a local .agents/learning/records directory")
        self.marker = self.base / "scope.json"
        self.marker_revision = revision(self.marker)
        marker = json.loads(self.marker.read_bytes())
        self.scope = marker["scope"]
        if marker["schema_version"] != 1 or not LESSON_ID.fullmatch(self.scope):
            raise ValueError("invalid scope")
        self.hours = marker.get("interval_hours", 24)
        self.days = marker.get("review_days", 7)
        if any(type(v) is not int or v < 1 for v in (self.hours, self.days)):
            raise ValueError("invalid cadence")
        if cache is None:
            # Sibling Git worktrees coordinate, independent clones remain independent.
            if (self.root / ".git").exists():
                git = subprocess.check_output(["git", "-C", str(self.root), "rev-parse",
                                               "--path-format=absolute", "--git-common-dir"], text=True)
                cache = Path(git.strip())
            else:
                cache = self.root / ".local"
        self.cache = Path(cache) / "work-learning" / self.scope / "v1"
        self.path = self.cache / "current.json"

    def snapshot(self):
        if revision(self.marker) != self.marker_revision:
            raise ValueError("scope changed, retry")
        if not self.files.is_dir() or self.files.resolve() != self.files:
            raise ValueError("records directory changed, retry")
        return {"@scope": self.marker_revision,
                **{p.name: revision(p) for p in sorted(self.files.glob("*.json"))}}

    def current(self):
        if not self.path.exists():
            return {}
        state = json.loads(self.path.read_bytes())
        if state["scope"] != self.scope or state["schema_version"] != 1:
            raise ValueError("incompatible summary")
        return state

    def card(self, path, data, *, importing=False):
        item = json.loads(data)
        if not isinstance(item, dict) or PRIVATE.search(json.dumps(item, ensure_ascii=False)):
            raise ValueError(f"{path.name}: unsafe or invalid record")
        # Two existing companion stores use v1 with free-text evidence references.
        # Never relax capture validation or treat a missing date as verified.
        foreign = importing and self.scope in ("agentica", "raistlin-bridge")
        missing_date = foreign and "recorded_on" not in item
        errors = lesson_record_problems(item, path.stem, self.scope, self.root, foreign=foreign)
        if errors:
            raise ValueError(f"{path.name}: {errors[0]}")
        # Always follow the source for full evidence, exceptions and recheck conditions.
        card = {k: item[k] for k in ("title", "status", "tags", "recorded_on", "supersedes") if k in item}
        if missing_date:
            card["incomplete"] = "missing recorded_on"
        card["match"] = digest([item[k] for k in ("kind", "status", "trigger", "guidance", "recheck")]
                               + [sorted(item.get("supersedes", []))])
        card["trigger"] = item["trigger"]
        card["source"] = sha256(data).hexdigest()
        return card

    def capture(self, data):
        key = json.loads(data)["id"]
        if not LESSON_ID.fullmatch(key):
            raise ValueError("invalid lesson ID")
        path = self.files / (key + ".json")
        with exclusive(self.cache):
            self.snapshot()
            card = self.card(path, data)
            for old in card.get("supersedes", []):
                revision(self.files / (old + ".json"))
            publish(path, data, create=True)
        return {"captured": key, "scope": self.scope}

    def run(self, action, *, now=None, force=False, reviewed=False):
        with exclusive(self.cache):
            now = now or datetime.now(timezone.utc)
            old = self.current()
            before = self.snapshot()
            changed = old.get("metadata") != before
            eligible = not old or now >= datetime.fromisoformat(old["next_eligible_at_utc"])
            review = bool(old and now >= datetime.fromisoformat(old["review_due_at_utc"]))
            if reviewed and (changed or (isinstance(reviewed, str) and reviewed != old.get("cursor"))):
                raise ValueError("review snapshot changed, reconcile and inspect the new summary first")
            reviewed = reviewed and (review or old.get("reviewed_cursor") != old.get("cursor"))
            if action == "status" or (not reviewed and (not changed or (not eligible and not force))):
                result = "current" if not changed else "due" if eligible else "deferred"
                return self.report(old, result, review, metadata_only=action == "status" or changed)
            previous = old.get("cards", {})
            cards = {}
            for name, meta in before.items():
                if name == "@scope":
                    continue
                path = self.files / name
                if old.get("metadata", {}).get(name) == meta:
                    cards[path.stem] = previous[path.stem]
                else:
                    cards[path.stem] = self.card(path, path.read_bytes(), importing=True)
            if before != self.snapshot():
                raise ValueError("source changed during reconciliation, retry")
            cursor = digest([self.scope, self.hours, self.days, {k: v["source"] for k, v in cards.items()}])
            if cursor == old.get("cursor") and not reviewed:
                # Same inputs in a new worktree. Remember local stats without advancing success.
                publish(self.path, encode(dict(old, metadata=before)))
                return self.report(old, "current", review)
            # Legacy foreign records are discoverable as open questions only.
            graph, gaps = {}, {}
            for key, card in cards.items():
                missing = set(card.get("supersedes", [])) - cards.keys()
                if card.get("incomplete") or (missing and self.scope in ("agentica", "raistlin-bridge")):
                    gaps[key] = card.get("incomplete") or "missing predecessor " + ", ".join(sorted(missing))
                    graph[key] = dict(card, supersedes=[], status="candidate")
                else:
                    graph[key] = card
            state = dict(schema_version=1, scope=self.scope, revision=old.get("revision", 0) + 1,
                         cursor=cursor, metadata=before, cards=cards, gaps=gaps, **classify(graph),
                         last_successful_reconciliation_at_utc=stamp(now), summary_updated_at_utc=stamp(now),
                         next_eligible_at_utc=stamp(now + timedelta(hours=self.hours)),
                         review_due_at_utc=stamp(now + timedelta(days=self.days)) if reviewed or not old
                         else old["review_due_at_utc"],
                         reviewed_cursor=cursor if reviewed else old.get("reviewed_cursor"),
                         last_reviewed_at_utc=stamp(now) if reviewed else old.get("last_reviewed_at_utc"))
            if before != self.snapshot():
                raise ValueError("source changed before publish, retry")
            publish(self.path, encode(state))
            return self.report(state, "published", review and not reviewed)

    def report(self, state, result, review, metadata_only=False):
        fields = ("revision", "cursor", "summary_updated_at_utc", "last_successful_reconciliation_at_utc",
                  "next_eligible_at_utc", "review_due_at_utc", "last_reviewed_at_utc", "reviewed_cursor")
        info = {k: state[k] for k in fields if k in state}
        if not metadata_only:
            info.update({k: state[k] for k in ("pending", "conflicts", "retired", "duplicates", "gaps")})
            info["active"] = len(state["active"])
        return dict(scope=self.scope, result=result, review_due=review, **info)

    def summary(self):
        state = self.current()
        if self.snapshot() != state.get("metadata"):
            raise ValueError("run reconcile on this checkout first")
        source = sum(m[2] for m in state["metadata"].values())
        index = self.path.stat().st_size
        return dict(self.report(state, "current", datetime.now(timezone.utc) >=
                                datetime.fromisoformat(state["review_due_at_utc"])),
                    source_bytes=source, summary_bytes=index, total_bytes=source + index,
                    lessons={k: state["cards"][k]["title"] for k in state["active"]})

    def find(self, query, limit=3, *, accepted_only=False):
        # Never recommend obsolete guidance during cooldown. An explicit lookup can refresh changes.
        self.run("reconcile", force=True)
        state = self.current()
        if self.snapshot() != state.get("metadata"):
            raise ValueError("source changed before lookup, retry")
        terms = set(re.findall(r"[a-z0-9]+", query.lower()))
        ranked = []
        keys = state["active"] if accepted_only else state["active"] + state["pending"]
        for key in keys:
            names = [key] + state["duplicates"].get(key, [])
            fields = []
            for name in names:
                c = state["cards"][name]
                fields.extend([name, c["title"], c["trigger"], *c["tags"]])
            words = " ".join(fields)
            hits = terms.intersection(re.findall(r"[a-z0-9]+", words.lower()))
            if hits:
                ranked.append((-len(hits), key not in state["active"], key))
        found = []
        for _, pending, key in sorted(ranked)[:limit]:
            data = (self.files / (key + ".json")).read_bytes()
            if sha256(data).hexdigest() != state["cards"][key]["source"]:
                raise ValueError("record changed, retry")
            item = json.loads(data)
            found.append(dict(id=key, scope=self.scope, status="pending" if pending else "accepted",
                              guidance=item["guidance"], recheck=item["recheck"],
                              evidence=[e["reference"] for e in item["evidence"]],
                              also=state["duplicates"].get(key, [])))
        if self.snapshot() != state["metadata"]:
            raise ValueError("source changed during lookup, retry")
        return found


def task_start(store, terms, limit, *, host=None):
    """Look up the task, without letting pending questions displace reviewed guidance."""
    local = store.find(" ".join(terms), limit, accepted_only=True)
    return {"scope": store.scope, "local": local,
            "optional": receipt(store, host, tuple(terms), limit)}


def main(*, host=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--repo", type=Path, default=Path.cwd())
    sub = parser.add_subparsers(dest="action", required=True)
    sub.add_parser("status")
    sub.add_parser("summary")
    rec = sub.add_parser("reconcile")
    rec.add_argument("--force", action="store_true")
    rec.add_argument("--reviewed", metavar="CURSOR", default=False)
    for name, help_text in (("find", "search lessons and pending questions"),
                            ("start", "look up accepted guidance for a non-blind task")):
        search = sub.add_parser(name, help=help_text)
        search.add_argument("terms", nargs="+")
        search.add_argument("--limit", type=int, choices=range(1, 11), default=3)
    sub.add_parser("capture").add_argument("file", type=Path)
    args = parser.parse_args()
    store = Store(args.repo)
    if args.action == "capture":
        answer = store.capture(args.file.read_bytes())
    elif args.action == "summary":
        answer = store.summary()
    elif args.action == "find":
        answer = store.find(" ".join(args.terms), args.limit)
    elif args.action == "start":
        answer = task_start(store, args.terms, args.limit, host=host)
    else:
        answer = store.run(args.action, force=getattr(args, "force", False), reviewed=getattr(args, "reviewed", False))
        if args.action == "status":
            answer["optional"] = receipt(store, host)
    print(json.dumps(answer, indent=2, ensure_ascii=False))


if __name__ == "__main__":
    try:
        main()
    except (ValueError, TypeError, OSError, KeyError, subprocess.CalledProcessError) as exc:
        raise SystemExit(f"work-learning: {exc}") from None
