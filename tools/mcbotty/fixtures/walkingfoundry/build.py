"""Compile the disposable Walking Foundry server fixture from local prepared artifacts."""
import argparse
import hashlib
import json
import os
import subprocess
import tempfile
import zipfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[3]


def classpath(moddev, mods):
    legacy = moddev / "serverLegacyClasspath.txt"
    if not legacy.is_file():
        raise SystemExit(f"Missing {legacy}. Prepare the disposable server with prepareServerRun first.")
    version = json.loads((ROOT / "pack.lock.json").read_bytes())["neoforge"]
    jars = [moddev / "artifacts" / f"neoforge-{version}.jar"]
    jars.extend(Path(line) for line in legacy.read_text(encoding="utf-8").splitlines() if line)
    locked = json.loads((ROOT / "coppermine/mods.lock.json").read_bytes())["mods"]
    by_id = {mod["id"]: mod for mod in locked}
    for name in ("ftbchunks", "ftblibrary", "ftbteams", "architectury", "create"):
        mod = by_id[name]
        jar = mods / mod["filename"]
        if not jar.is_file() or hashlib.sha256(jar.read_bytes()).hexdigest() != mod["sha256"]:
            raise SystemExit(f"Missing or mismatched locked dependency: {jar}")
        jars.append(jar)
    for jar in jars:
        if not jar.is_file():
            raise SystemExit(f"Missing local classpath entry: {jar}")
    return os.pathsep.join(map(str, jars))


def entry(name):
    info = zipfile.ZipInfo(name)  # Fixed 1980 timestamp, including on subsequent builds.
    info.create_system = 3  # Keep the same header on Windows and Linux.
    return info


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--moddev", type=Path, required=True, help="Prepared build/copper-play/moddev")
    parser.add_argument("--mods", type=Path, help="Defaults to the prepared checkout's .local/mod-cache/coppermine")
    parser.add_argument("--output", type=Path, required=True, help="Destination .jar for disposable QA")
    args = parser.parse_args()
    if args.output.suffix != ".jar":
        parser.error("--output must name a .jar file")
    moddev = args.moddev.resolve()
    cp = classpath(moddev, args.mods or moddev.parents[2] / ".local/mod-cache/coppermine")
    sources = sorted(HERE.glob("*.java"))
    if not sources:
        parser.error(f"No Java sources in {HERE}")
    javac = Path(os.environ["JAVA_HOME"]) / "bin/javac" if os.environ.get("JAVA_HOME") else "javac"
    args.output.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=args.output.parent) as tmp:
        out = Path(tmp)
        subprocess.run([javac, "--release", "21", "-proc:none", "-encoding", "UTF-8",
                        "-cp", cp, "-d", out, *sources], check=True)
        jar = out / "walkingpilot.jar"
        with zipfile.ZipFile(jar, "w") as archive:
            archive.writestr(entry("META-INF/neoforge.mods.toml"),
                             (HERE / "neoforge.mods.toml").read_text(encoding="utf-8"))
            for path in sorted(out.rglob("*.class"), key=Path.as_posix):
                archive.writestr(entry(path.relative_to(out).as_posix()), path.read_bytes())
        jar.replace(args.output)
    print(hashlib.sha256(args.output.read_bytes()).hexdigest(), args.output)


if __name__ == "__main__":
    main()
