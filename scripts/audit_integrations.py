"""Check Coppermine's Jade config names and mixin references at one Git revision.

Run python3 scripts/audit_integrations.py --ref HEAD. This reads committed sources
only. It cannot verify that Jade opens or a mixin applies in Minecraft.
"""

import argparse
import json
import os
from pathlib import Path
import re
import subprocess
import tomllib

ROOT = Path(__file__).resolve().parents[1]
SRC = "coppermine/src/"
MAIN = SRC + "main/resources/"
TEST = SRC + "testmod/resources/"
JADE = SRC + "main/java/dev/zythis/coppermine/compat/CopperlineJade.java"
LANG = MAIN + "assets/coppermine/lang/en_us.json"


def jade_names(java, lang):
    """Follow registered singleton enums to their inline or field-backed UID."""
    # Ignore comments and Java strings that cannot be resource ID literals.
    java = re.sub(r'"(?:\\.|[^"\\])*"|//[^\n]*|/\*.*?\*/',
                  lambda m: m[0] if re.fullmatch(r'"[a-z0-9_./-]+"', m[0]) else " ", java, flags=re.S)
    enums = re.split(r"\benum\s+(\w+)\b", java)
    bodies = dict(zip(enums[1::2], enums[2::2]))
    names = {}
    for call in re.finditer(r"\.\s*register\w*\s*\(", java):
        arg = re.match(r"\s*(\w+)\s*\.\s*INSTANCE\s*,", java[call.end():])
        if not arg:
            raise ValueError(f"{JADE}: unsupported registration at {call[0]}")
        provider = arg[1]
        body = bodies.get(provider, "")
        uid = re.search(r"\bgetUid\s*\(\s*\)\s*\{\s*return\s+([^;]+);\s*}", body)
        expr = uid[1].strip() if uid else ""
        if expr.isidentifier():
            field = re.search(rf"\bResourceLocation\s+{expr}\s*=\s*([^;]+);", body)
            expr = field[1].strip() if field else ""
        location = re.fullmatch(
            r'ResourceLocation\s*\.\s*fromNamespaceAndPath\s*\(\s*"coppermine"\s*,\s*"([a-z0-9_./-]+)"\s*\)', expr)
        if not location:
            raise ValueError(f"{JADE}: cannot resolve {provider}.getUid()")
        key = "config.jade.plugin_coppermine." + location[1]
        if not isinstance(lang.get(key), str) or not lang[key].strip():
            raise ValueError(f"{LANG}: missing config name {key} for {provider}")
        names[provider] = key
    if not names:
        raise ValueError(f"{JADE}: no provider registrations found")
    return names


def mixin_counts(paths, read):
    """Match the loader and test build's config names to JSON and Java paths."""
    raw = read(MAIN + "META-INF/neoforge.mods.toml")
    metadata = tomllib.loads(raw)
    configs = {MAIN + entry["config"] for entry in metadata["mixins"]}
    # The copperTests build appends an extra [[mixins]] table at resource processing.
    filters = re.findall(r"""line\s*==\s*'([^']+)'\s*\?\s*line\s*\+\s*'\\n\[\[mixins]]\\nconfig="([^"]+)"'""",
                         read("build.gradle"))
    tests = [name for trigger, name in filters if raw.splitlines().count(trigger) == 1]
    configs.update(TEST + name for name in tests)
    files = {path for path in paths if path.endswith(".mixins.json")}
    if configs != files or not tests:
        raise ValueError(f"Check loader and GameTest mixin configs: {sorted(configs ^ files)}")

    counts, seen, packages = {}, set(), set()
    for path in sorted(configs):
        data = json.loads(read(path))
        source = SRC + ("testmixin" if path.startswith(TEST) else "main") + "/java/"
        package = source + data["package"].replace(".", "/") + "/"
        packages.add(package)
        sides = {}
        for side in ("mixins", "client", "server"):
            entries = data.get(side, [])
            if not isinstance(entries, list) or not all(isinstance(e, str) and e for e in entries):
                raise ValueError(f"{path}: invalid {side} entries")
            for entry in entries:
                target = package + entry.replace(".", "/") + ".java"
                if target not in paths:
                    raise ValueError(f"{path}: missing {target}")
                if target in seen:
                    raise ValueError(f"{path}: duplicate mixin {entry}")
                seen.add(target)
            sides[side] = len(entries)
        counts[path] = sides
    # Check the reverse direction too. Helpers in the package need no entry.
    for path in sorted(paths - seen):
        if path.endswith(".java") and path.startswith(tuple(packages)) and re.search(r"@Mixin\b", read(path)):
            raise ValueError(f"Unregistered mixin {path}")
    return counts


def git(*args):
    return subprocess.check_output(["git", *args], cwd=ROOT, encoding="utf-8-sig",
                                   env=dict(os.environ, GIT_NO_LAZY_FETCH="1", GIT_ALLOW_PROTOCOL=""))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--ref", default="HEAD")
    args = parser.parse_args()
    commit = git("rev-parse", "--verify", "--end-of-options", args.ref + "^{commit}").strip()
    print(f"Commit {commit}")
    paths = set(git("ls-tree", "-rz", "--name-only", commit, "--", SRC).split("\0"))

    def read(path):
        return git("show", f"{commit}:{path}")

    for path, counts in mixin_counts(paths, read).items():
        print(f"{path}: {counts['mixins']} common, {counts['client']} client, "
              f"{counts['server']} server, {sum(counts.values())} total")
    names = jade_names(read(JADE), json.loads(read(LANG)))
    print(f"Jade: {len(names)} registered providers with English config names")
    for provider, key in sorted(names.items()):
        print(f"  {provider}: {key}")


if __name__ == "__main__":
    try:
        main()
    except (ValueError, KeyError, subprocess.CalledProcessError) as error:
        raise SystemExit(f"Integration audit failed: {error}")
