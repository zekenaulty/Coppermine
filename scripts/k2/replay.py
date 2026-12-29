"""Deterministic observations from disposable files. No expected answers are inputs."""

from collections import Counter
from itertools import product
import json
from pathlib import Path
from tempfile import TemporaryDirectory

from scripts.k1.book import OWNER, RECEIVER, Refused
from .seal import ACTIONS, LOCAL, Vault

KEYS = (*LOCAL, "witness")
PATH = ("send", "arrive", "withdraw", "spend")
BRANCHES = (PATH, ("send", "recall", "release", "take"), ("send", "revoke", "release"))


def command(vault, action, **options):
    actor = ACTIONS[action]
    token = vault.view(actor)["token"]
    if action == "arrive":
        options.setdefault("tick", 6000)
    if action == "spend":
        options.setdefault("amount", 12)
    vault.apply(actor, token, action, **options)


def snapshot(root):
    return {key: (root / (key + ".json")).read_bytes() for key in KEYS}


def substitute(root, image):
    # Test-only injection of independently saved whole files with no live clients.
    for key, data in image.items():
        (root / (key + ".json")).write_bytes(data)


def trace(root, actions):
    vault = Vault.create(root, "ford")
    history = [vault.view(OWNER)]
    images = [snapshot(root)]
    for action in actions:
        command(vault, action)
        vault = Vault(root)
        history.append(vault.view(OWNER))
        images.append(snapshot(root))
    return history, images


def mixed(root, images):
    """Use K1's north x book x west balances. The witness follows the book for these 16."""
    rows = []
    for north, phase, west in product((0, 1), range(4), (0, 3)):
        # Before collection, zero physical stock retains the phase's own berth record.
        image = dict(images[phase], north=images[north]["north"], west=images[west or min(phase, 2)]["west"])
        substitute(root, image)
        home = json.loads(image["north"])["stock"]
        book = json.loads(image["book"])["phase"]
        physical = json.loads(image["west"])["stock"]
        total = home + physical + (16 if book in ("outbound", "confirmed") else 0)
        status = Vault(root).view(OWNER)["status"]
        rows.append(dict(image=[home, book, physical], total=total, status=status))
    return rows


def independently_saved(root, images):
    """Vary all four generations independently, including the 12-unit spend."""
    dimensions = [list(dict.fromkeys(image[key] for image in images)) for key in KEYS]
    counts = Counter()
    for values in product(*dimensions):
        substitute(root, dict(zip(KEYS, values)))
        status = Vault(root).view(RECEIVER)["status"]
        if (status == "ready") != (snapshot(root) in images):
            raise AssertionError("wrong custody after independent restore")
        counts[status] += 1
    return counts


class Cut(Exception):
    """Synthetic interruption after publication."""


def interrupt(index):
    names = []

    def hook(key):
        names.append(key)
        if len(names) == index:
            raise Cut

    return hook


def cuts(root):
    """Cut after every publication in either order, including loss of the final reply."""
    counts = Counter()
    seen = set()
    for branch in BRANCHES:
        _, images = trace(root / "-".join(branch), branch)
        for index, action in enumerate(branch):
            if action in seen:
                continue
            seen.add(action)
            before, after = images[index:index + 2]
            writes = 2 + sum(before[key] != after[key] for key in LOCAL)
            trial = root / "trial"
            trial.mkdir(exist_ok=True)
            for reverse, edge in product((False, True), range(1, writes + 1)):
                substitute(trial, before)
                try:
                    command(Vault(trial), action, reverse=reverse, cut=interrupt(edge))
                except Cut:
                    pass
                else:
                    raise AssertionError("missing publication")
                vault = Vault(trial)
                actor = ACTIONS[action]
                if edge < writes:
                    if vault.view(actor) != {"status": "sealed"}:
                        raise AssertionError("access during publication")
                    try:
                        vault.repair(actor, reverse=not reverse, cut=interrupt(1))
                    except Cut:
                        pass
                    else:
                        raise AssertionError("missing repair publication")
                    vault = Vault(trial)
                    if vault.view(actor)["status"] == "sealed":
                        vault.repair(actor)
                        counts["second_repair"] += 1
                    counts["interrupted_then_repaired"] += 1
                else:
                    counts["committed_without_reply"] += 1
                if snapshot(trial) != after:
                    raise AssertionError("unreconciled after recovery")
    return counts


def replay():
    with TemporaryDirectory() as temp:
        root = Path(temp)
        path = root / "crossing"
        history, images = trace(path, PATH)
        final = history[-1]
        demand = min(8, final["available"])
        output = dict(crossing=history, demand_eight=dict(usable=demand, short=8 - demand),
                      original=mixed(path, images), independent=independently_saved(path, images),
                      interruptions=cuts(root))
        for name in ("recall", "revoke"):
            output[name] = trace(root / name, ("send", name, "release", "take"))[0]
        # Counterexample when even the independent witness is rolled back.
        substitute(path, images[-2])
        command(Vault(path), "spend")
        output["all_files_rolled_back"] = dict(accepted_again=snapshot(path) == images[-1])
        return output


if __name__ == "__main__":
    print(json.dumps(replay(), sort_keys=True, indent=2))
