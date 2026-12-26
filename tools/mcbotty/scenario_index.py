"""List McBotty scenarios without importing them, and check the README's file references."""
import argparse
import ast
from pathlib import Path
import re
import sys


ROOT = Path(__file__).resolve().parent


def summary(path):
    try:
        doc = ast.get_docstring(ast.parse(path.read_text(encoding="utf-8")))
    except (SyntaxError, UnicodeError):
        return "(cannot parse with this interpreter)"
    return doc.splitlines()[0] if doc else "(see source)"


def main(argv=None, root=ROOT):
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("--strict", action="store_true", help="also fail on files awaiting a README entry")
    args = cli.parse_args(argv)
    readme = (root / "README.md").read_text(encoding="utf-8")
    documented = set(re.findall(r"\bscenarios/[\w./-]+\.py\b", readme))
    files = {p.relative_to(root).as_posix(): p for p in (root / "scenarios").rglob("*.py")
             if p.is_file() and p.name != "__init__.py"}
    for name in sorted(files):
        print(f"{name}  {summary(files[name])}")
    missing = documented - files.keys()
    pending = files.keys() - documented
    print(f"{len(files)} files, {len(pending)} awaiting README entries, {len(missing)} missing")
    if missing:
        print("README refers to missing scenarios: " + ", ".join(sorted(missing)), file=sys.stderr)
    if pending:
        print("Add README entries for: " + ", ".join(sorted(pending)), file=sys.stderr)
    return int(not files or not documented or bool(missing) or (args.strict and bool(pending)))


if __name__ == "__main__":
    sys.exit(main())
