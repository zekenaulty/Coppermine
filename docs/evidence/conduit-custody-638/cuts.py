"""Disposable Linux process-exit experiment on observations, never on a world."""
from collections import Counter
from itertools import pairwise
import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory

from verify import DOMAINS, observations, require

READER = Path(__file__).resolve().with_name("reader.py")
EXIT = 38


def encode(data):
    return json.dumps(data, sort_keys=True, separators=(",", ":"))


def domains(values, generation):
    return {key: encode([key, generation, value]) for key, value in zip(DOMAINS, values, strict=True)}


def total(values):
    maker, recipient, (installed, _), loose = values
    return maker + recipient + installed + loose


def publish(root, name, data, cut):
    pending = root / "pending"
    with pending.open("xb") as stream:
        stream.write(data.encode())
        stream.flush()
        os.fsync(stream.fileno())
    if cut == name + ".pending":
        os._exit(EXIT)
    os.replace(pending, root / name)
    fd = os.open(root, os.O_RDONLY | os.O_DIRECTORY)
    try:
        os.fsync(fd)
    finally:
        os.close(fd)
    if cut == name:
        os._exit(EXIT)


def image(root):
    return {p.name: p.read_bytes() for p in root.iterdir()}


def inspect_twice(root, expected, verdict):
    intent = expected["intent"]
    ticket = json.loads(intent)[0]
    reference = [ticket, hashlib.sha256(intent.encode()).hexdigest()]
    before = image(root)
    for _ in range(2):
        run = subprocess.run([sys.executable, "-I", "-B", "-S", READER], cwd=root,
                             input=encode(reference), capture_output=True, text=True, timeout=10, check=True)
        require(run.stdout == verdict + "\n" and not run.stderr, (verdict, run.stdout, run.stderr))
        require(image(root) == before, "reader wrote state")


def trial(ticket, old, new, order, cut, totals):
    # Synthetic external operation/generation, independent of both actors.
    start = domains(old, "prior")
    end = domains(new, ticket)
    prepared = {**start, **{name: end[name] for name in order}}
    intent = encode([ticket, start, prepared])
    seal = encode(["complete", ticket])
    expected = {**prepared, "intent": intent, "seal": seal}
    with TemporaryDirectory(prefix="custody-638-") as directory:
        root = Path(directory)
        for name, data in start.items():
            publish(root, name, data, None)
        pid = os.fork()
        if pid == 0:
            try:
                publish(root, "intent", intent, cut)
                for name in order:
                    publish(root, name, end[name], cut)
                require(image(root) == {k: v.encode() for k, v in {**prepared, "intent": intent}.items()},
                        "pre-seal mismatch")
                publish(root, "seal", seal, cut)
                os._exit(0)
            except BaseException:
                os._exit(1)
        _, status = os.waitpid(pid, 0)
        require(os.waitstatus_to_exitcode(status) == (0 if cut is None else EXIT), (ticket, cut, status))
        verdict = "SEALED" if cut in (None, "seal") else "HOLD"
        inspect_twice(root, expected, verdict)
        values = [json.loads((root / name).read_text())[2] for name in DOMAINS]
        units = total(values)
        if verdict == "SEALED":
            require(units == 4, (ticket, units))
        totals[verdict, units] += 1
        if cut is None:
            damage(root, expected, old, new, ticket, order)
    require(not root.exists(), "fixture retained")


def damage(root, expected, old, new, ticket, order):
    # Alter exactly one effect or witness under an otherwise good seal.
    first = order[0]
    for name, change in [
        ("intent", None), ("seal", "{"), ("pending", expected["seal"]),
        (first, domains(old, "prior")[first]), (first, domains(new, "foreign")[first]),
        ("seal", encode(["complete", ticket + "/another"])),
    ]:
        path = root / name
        if change is None:
            path.unlink()
        else:
            path.write_text(change)
        inspect_twice(root, expected, "HOLD")
        if name in expected:
            path.write_text(expected[name])
        else:
            path.unlink()
    require(image(root) == {k: v.encode() for k, v in expected.items()}, "fault isolation")


def veto_checks(rows):
    # Even a redirected pair that conserves the global total lacks proof
    # of delivery to the intended loose-item domain. Never seal from a sum.
    target = rows["ORDINARY"][5]
    for mode in ("BREAK_VETO", "SPAWN_VETO", "REDIRECT"):
        actual = rows[mode][5]
        require(actual != target, mode)
        ticket = "mine"
        prior = domains(rows["ORDINARY"][4], "prior")
        final = {**prior, **{k: v for k, v in domains(target, ticket).items() if k in ("arm", "loose")}}
        expected = {**final, "intent": encode([ticket, prior, final]), "seal": encode(["complete", ticket])}
        with TemporaryDirectory(prefix="custody-veto-") as directory:
            root = Path(directory)
            publish(root, "intent", expected["intent"], None)
            for key, data in domains(actual, ticket).items():
                if key in ("recipient", "maker") and data == domains(target, ticket)[key]:
                    data = prior[key]
                publish(root, key, data, None)
            inspect_twice(root, expected, "HOLD")
            # Even an erroneous complete marker cannot certify the wrong destination.
            publish(root, "seal", expected["seal"], None)
            inspect_twice(root, expected, "HOLD")
            if mode == "REDIRECT":
                # Same ticket, same total, different intended and actual recipient.
                redirected = {**prior, **{k: domains(actual, ticket)[k] for k in ("arm", "maker")}}
                alternate = {**redirected, "intent": encode([ticket, prior, redirected]),
                             "seal": expected["seal"]}
                for key, data in alternate.items():
                    publish(root, key, data, None)
                inspect_twice(root, expected, "HOLD")
                # A matching substitution of the external witness defeats detection.
                inspect_twice(root, alternate, "SEALED")
        require(not root.exists(), "veto retained")


def main():
    rows = observations()
    moves = list(pairwise(rows["RECOVER"])) + list(pairwise(rows["ORDINARY"][4:]))
    require(len(moves) == 10, "missing movement")
    totals = Counter()
    for index, (old, new) in enumerate(moves):
        require(total(old) == total(new) == 4, index)
        changed = [key for key, a, b in zip(DOMAINS, old, new, strict=True) if a != b]
        require(len(changed) == 2, changed)
        for order in (changed, changed[::-1]):
            for cut in ("intent.pending", "intent", order[0] + ".pending", order[0],
                        order[1] + ".pending", order[1], "seal.pending", "seal", None):
                trial(f"fixture-638/{index}", old, new, order, cut, totals)
    veto_checks(rows)
    require(totals == {("SEALED", 4): 40, ("HOLD", 4): 100, ("HOLD", 2): 12,
                       ("HOLD", 6): 12, ("HOLD", 3): 8, ("HOLD", 5): 8}, totals)
    print("10 movements, both write orders, 160 abrupt exits and 20 uninterrupted controls")
    for (verdict, units), count in sorted(totals.items()):
        print(verdict, units, count)
    print("120 altered files and 6 veto conditions held. Repeat inspections left all bytes unchanged.")
    print("Coherent redirect held with original reference, accepted with substituted reference.")


if __name__ == "__main__":
    main()
