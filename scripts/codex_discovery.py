"""Check Codex's local prompt assembly without sending a model request.

Run python3 scripts/codex_discovery.py [repo] with the Codex CLI on PATH.
Only the project policy and skill entry files go into a disposable fixture.
This checks discovery and precedence. It cannot show that a model used a skill.
"""
import argparse
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile


def probe(root, base):
    home, repo = base / "home", base / "project"
    child, skills = repo / "child", repo / ".agents/skills"
    for folder in (home / ".codex", repo / ".git", child, skills):
        folder.mkdir(parents=True)
    (home / ".codex/AGENTS.md").write_text("probe-user-policy", encoding="utf-8")
    (child / "AGENTS.md").write_text("probe-shadowed-policy", encoding="utf-8")
    (child / "AGENTS.override.md").write_text("probe-child-override", encoding="utf-8")
    policy = (root / "AGENTS.md").read_text(encoding="utf-8").strip()
    (repo / "AGENTS.md").write_text(policy, encoding="utf-8")
    expected = set()
    for src in sorted((root / ".agents/skills").glob("*/SKILL.md")):
        name = src.parent.name
        if not re.fullmatch(r"[a-z0-9-]+", name):
            raise SystemExit("Unexpected skill folder name")
        expected.add(name)
        (skills / name).mkdir()
        shutil.copyfile(src, skills / name / "SKILL.md")
        metadata = src.parent / "agents/openai.yaml"
        if metadata.exists():
            (skills / name / "agents").mkdir()
            shutil.copyfile(metadata, skills / name / "agents/openai.yaml")
    if not policy or not expected:
        raise SystemExit("Expected a root policy and project skills")

    env = {k: os.environ[k] for k in ("PATH", "SystemRoot", "PATHEXT") if k in os.environ}
    env.update(HOME=str(home), USERPROFILE=str(home), CODEX_HOME=str(home / ".codex"),
               TMPDIR=str(base), TEMP=str(base), TMP=str(base))

    binary = shutil.which("codex")
    if not binary:
        raise SystemExit("Codex CLI is missing from PATH")

    def cli(*args):
        result = subprocess.run([binary, *args], cwd=child, env=env, capture_output=True,
                                encoding="utf-8", stdin=subprocess.DEVNULL, timeout=30, check=True)
        return result.stdout

    version = cli("--version").strip()
    if not re.fullmatch(r"codex-cli [a-zA-Z0-9.+-]+", version):
        raise SystemExit("Unexpected Codex CLI version format")
    items = json.loads(cli("debug", "prompt-input", "Inspect available skills."))
    parts = [part.get("text", "") for item in items for part in item.get("content", [])]
    rules = "\n".join(part for part in parts if "# AGENTS.md instructions for" in part)
    if not (0 <= rules.find("probe-user-policy") < rules.find(policy) < rules.find("probe-child-override")
            and "probe-shadowed-policy" not in rules):
        raise SystemExit("Policy order or override check failed")
    catalog = "\n".join(part for part in parts if "<skills_instructions>" in part)
    roots = dict(re.findall(r"^- `(r\d+)` = `([^`]+)`$", catalog, re.M))
    discovered = set()
    for name, path in re.findall(r"^- ([a-z0-9-]+): .*\(file: (.+)\)$", catalog, re.M):
        prefix, _, rest = path.partition("/")
        location = Path(roots[prefix]) / rest if prefix in roots else Path(path)
        if location == skills / name / "SKILL.md":
            discovered.add(name)
    if expected != discovered:
        raise SystemExit("Skill discovery mismatch: " + ", ".join(sorted(expected ^ discovered)))
    print(f"{version} discovered {len(discovered)} repository skills")
    print(", ".join(sorted(discovered)))
    print("User, project and child override loaded in order. Shadowed policy omitted.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("repo", type=Path, nargs="?", default=Path(__file__).resolve().parents[1])
    args = parser.parse_args()
    try:
        with tempfile.TemporaryDirectory() as temp:
            probe(args.repo.resolve(), Path(temp).resolve())
    except (OSError, ValueError, subprocess.SubprocessError) as error:
        raise SystemExit(f"Cannot check Codex discovery ({type(error).__name__})") from None
