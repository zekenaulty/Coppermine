"""One fresh village_lot GameTest per invocation. No existing instance or world input."""

from pathlib import Path
import re
import subprocess
from tempfile import mkdtemp

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]


def replay():
    runs = ROOT / "runs"
    if runs.is_symlink():
        raise ValueError("Use an isolated checkout")
    runs.mkdir(exist_ok=True)
    work = Path(mkdtemp(prefix="shared-810-", dir=runs))
    print(work, flush=True)
    (work / "new-trial").touch(exist_ok=False)
    with (work / "run.log").open("x") as log:
        run = subprocess.run(["bash", "gradlew", "--offline", "--no-daemon", "--no-build-cache",
                              "--max-workers=3", "--console=plain", "-Pcoppermine", "-PcopperTests",
                              "-I", str(HERE / "probe.gradle"), f"-PpressScratch={work}",
                              "--project-cache-dir", ".gradle/copper-tests", "runGameTestServer"],
                             cwd=ROOT, stdout=log, stderr=subprocess.STDOUT)
    text = (work / "run.log").read_text(errors="replace")
    rows = [line.split("SHARED810 ", 1)[1] for line in text.splitlines() if "SHARED810 " in line]
    print(*rows, sep="\n")
    if (run.returncode or re.findall(r"All (\d+) required tests passed", text) != ["1"]
            or not rows or "All dimensions are saved" not in text):
        raise RuntimeError(f"Check {work / 'run.log'}")


if __name__ == "__main__":
    replay()
