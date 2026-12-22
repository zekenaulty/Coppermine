"""Blind comparisons: give builds random labels and keep which is which sealed until a verdict is written.

seal(builds, run_dir) takes {build name: {"digest": ..., anything else}} and writes two files:
  labels.json          label -> digest, all a run needs to launch each label
  sealed-mapping.json  label -> the full build record; the evaluator must not read it before judging
python blind.py unseal RUN_DIR --verdict FILE   prints the mapping, but only once FILE holds a written verdict
"""
import argparse
import json
import random
import string
import sys
from pathlib import Path

LABELS = "labels.json"
SEALED = "sealed-mapping.json"


def seal(builds, run_dir):
    if len(builds) < 2:
        raise ValueError("a blind comparison needs at least two builds")
    if len(builds) > 26:
        raise ValueError("at most 26 builds")
    run_dir = Path(run_dir)
    run_dir.mkdir(parents=True, exist_ok=True)
    if (run_dir / SEALED).exists():
        raise FileExistsError(f"{run_dir / SEALED} already exists; use a new run folder")
    names = list(builds)
    random.SystemRandom().shuffle(names)
    sealed = {label: dict(builds[name], name=name) for label, name in zip(string.ascii_uppercase, names)}
    public = {label: record["digest"] for label, record in sealed.items()}
    (run_dir / SEALED).write_text(json.dumps(sealed, indent=1, sort_keys=True), encoding="utf-8")
    (run_dir / LABELS).write_text(json.dumps(public, indent=1, sort_keys=True), encoding="utf-8")
    return public


def unseal(run_dir, verdict):
    verdict = Path(verdict)
    if not verdict.is_file() or not verdict.read_text(encoding="utf-8").strip():
        raise SystemExit("write the verdict first: the verdict file is missing or empty")
    return json.loads((Path(run_dir) / SEALED).read_text(encoding="utf-8"))


def main(argv):
    parser = argparse.ArgumentParser(prog="blind")
    sub = parser.add_subparsers(dest="cmd", required=True)
    p = sub.add_parser("unseal")
    p.add_argument("run_dir")
    p.add_argument("--verdict", required=True)
    args = parser.parse_args(argv)
    print(json.dumps(unseal(args.run_dir, args.verdict), indent=1, sort_keys=True))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
