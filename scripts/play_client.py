"""Start the normal NeoForge client with one immutable Create: Coppermine build for this session."""
import hashlib
import io
import os
import subprocess
import tempfile
from pathlib import Path
import zipfile

import guidance


def stage():
    subprocess.run(guidance.gradle() + ["--project-cache-dir", ".gradle/copper-release", "-Pcoppermine",
                                        "-PcopperRelease", "jar", "--console=plain"], cwd=guidance.ROOT, check=True)
    base, _ = guidance.lock_data()
    name = guidance.runtime_name(base)
    data = (guidance.ROOT / "build/copper-release/libs" / name).read_bytes()
    with zipfile.ZipFile(io.BytesIO(data)) as jar:
        guidance.verify_runtime(jar, base)
    digest = hashlib.sha256(data).hexdigest()
    target = guidance.ROOT / ".local/play-runtime" / digest / name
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
        print(f"Starting Create: Coppermine build {build[:12]}", flush=True)
        subprocess.run(guidance.gradle() + ["-Pcoppermine", f"-PcopperPlay={build}", "runClient", "--console=plain"],
                       cwd=guidance.ROOT, check=True)
    except (OSError, ValueError, KeyError, zipfile.BadZipFile) as exc:
        raise SystemExit(f"Coppermine: {exc}") from exc
    except subprocess.CalledProcessError as exc:
        raise SystemExit(exc.returncode)
