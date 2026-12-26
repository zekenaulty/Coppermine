"""Coppermine's side of an optional, in-process host integration.

Only the approved host can supply a grant and perform scoped, offline retrieval.
No discovery of private files, command lines, environment variables or plugins.
"""
from contextlib import redirect_stderr, redirect_stdout
from dataclasses import dataclass
from datetime import datetime, timezone
from itertools import islice
import os
from pathlib import Path
from typing import Callable


@dataclass(frozen=True)
class Match:
    """Original source scope. The host retains lineage, attribution, evidence and text."""
    scope: str
    status: str
    owner_approved: bool


@dataclass(frozen=True)
class Snapshot:
    """A view for the granted project. Each match keeps its own source scope."""
    scope: str
    version: int
    published: datetime
    expires: datetime
    matches: tuple[Match, ...] = ()


@dataclass
class Host:
    """Supplied by the trusted caller, never inferred from the checkout's scope marker."""
    root: Path
    grant: str
    minimum_version: int
    lookup: Callable[[str, tuple[str, ...]], Snapshot]
    deliver: Callable[[Snapshot, tuple[int, ...]], bool]
    allow_global: bool = False


def receipt(store, host, terms=(), limit=0):
    """Return only public metadata. Status uses an empty query and never delivers."""
    scope = store.scope
    if scope != "coppermine":
        return {"status": "wrong-scope"}
    if host is None:
        return {"status": "no-grant"}
    try:
        # A failed optional lookup must not expose host diagnostics or hide local lessons.
        with open(os.devnull, "w") as sink, redirect_stdout(sink), redirect_stderr(sink):
            return _check(store, host, terms, limit)
    except (Exception, SystemExit):
        return {"status": "unavailable"}


def _check(store, host, terms, limit):
    scope = store.scope
    unavailable = {"status": "unavailable"}
    if not host.grant:
        return {"status": "no-grant"}
    if host.grant != scope or store.root != host.root:
        return {"status": "wrong-scope"}

    if terms and (not any(word.strip() for word in terms) or not 1 <= limit <= 10):
        return unavailable
    snap = host.lookup(scope, terms)
    if snap.scope != scope:
        return {"status": "wrong-scope"}
    if not all(type(v) is int and 0 < v < 2**63 for v in (snap.version, host.minimum_version)):
        return unavailable
    if snap.version < host.minimum_version:
        return {"status": "rollback"}
    if snap.published.utcoffset() is None or snap.expires.utcoffset() is None:
        return unavailable
    published = snap.published.astimezone(timezone.utc)
    expires = snap.expires.astimezone(timezone.utc)
    now = datetime.now(timezone.utc)
    if published > now or expires <= published:
        return unavailable
    # Include empty/withdrawn results. Persistent rollback checks belong to the host.
    host.minimum_version = snap.version
    info = {"scope": scope, "version": snap.version, "published_utc": published.isoformat(),
            "expires_utc": expires.isoformat()}
    if now >= expires:
        return dict(info, status="stale")
    if not terms:
        return dict(info, status="current")
    # Positions are meaningful only within this exact lookup. The host rechecks
    # the grant and withdrawals at delivery and keeps the result in private context.
    sources = (scope, "global") if host.allow_global is True else (scope,)
    eligible = (i for i, match in enumerate(snap.matches)
                if match.scope in sources and match.status == "accepted" and match.owner_approved is True)
    selected = tuple(islice(eligible, limit))
    if selected and host.deliver(snap, selected) is not True:
        return unavailable
    return dict(info, status="current", matches=len(selected),
                global_matches=sum(snap.matches[i].scope == "global" for i in selected))
