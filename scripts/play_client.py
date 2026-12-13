"""Start the normal NeoForge client with one immutable Copperline build for this session."""
import hashlib
import json
import os
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
GRADLE = str(ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew"))


def stage():
    subprocess.run([GRADLE, "--project-cache-dir", ".gradle/copper-release", "-Pdemo",
                    "-PcopperRelease", "jar", "--console=plain"], cwd=ROOT, check=True)
    version = json.loads((ROOT / "demo/pack.json").read_text(encoding="utf-8"))["version"]
    name = f"mycraft-copperline-{version}.jar"
    data = (ROOT / "build/copper-release/libs" / name).read_bytes()
    digest = hashlib.sha256(data).hexdigest()
    target = ROOT / ".local/play-runtime" / digest / name
    target.parent.mkdir(parents=True, exist_ok=True)
    if not target.exists():
        with tempfile.NamedTemporaryFile(dir=target.parent, delete=False) as temp:
            temp.write(data)
        try:
            # Publish the complete jar once. A second launcher may already have it open.
            try:
                os.link(temp.name, target)
            except FileExistsError:
                pass
        finally:
            Path(temp.name).unlink()
    if target.read_bytes() != data:
        raise RuntimeError(f"Play build failed its integrity check: {target}")
    return digest


if __name__ == "__main__":
    try:
        build = stage()
        print(f"Starting Copperline build {build[:12]}", flush=True)
        subprocess.run([GRADLE, "-Pdemo", f"-PcopperPlay={build}", "runClient", "--console=plain"],
                       cwd=ROOT, check=True)
    except subprocess.CalledProcessError as exc:
        raise SystemExit(exc.returncode)
