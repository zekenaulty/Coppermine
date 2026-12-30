"""Cold-start observations using real blocks in one new isolated test server."""
from pathlib import Path
import re
import subprocess
from tempfile import mkdtemp

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
runs = ROOT / "runs"
if runs.is_symlink():
    raise ValueError("Need a disposable checkout")
runs.mkdir(exist_ok=True)
work = Path(mkdtemp(prefix="recognition-810-", dir=runs))
print(work, flush=True)
(work / "new-trial").touch(exist_ok=False)
with (work / "run.log").open("x") as log:
    run = subprocess.run(["bash", "gradlew", "--offline", "--no-daemon", "--no-build-cache",
                          "--project-cache-dir", ".gradle/copper-tests", "--max-workers=3", "--console=plain",
                          "-Pcoppermine", "-PcopperTests", "-I", str(HERE / "probe.gradle"),
                          f"-PrecognitionScratch={work}", "runGameTestServer"],
                         cwd=ROOT, stdout=log, stderr=subprocess.STDOUT)
text = (work / "run.log").read_text(errors="replace")
rows = sorted(line.split("OBS810 ", 1)[1] for line in text.splitlines() if "OBS810 " in line)
print(*rows, sep="\n")
if (run.returncode or re.findall(r"All (\d+) required tests passed", text) != ["9"]
        or len(rows) != 9 or "All dimensions are saved" not in text):
    raise RuntimeError(f"Check {work / 'run.log'}")
if rows != (HERE / "expected.txt").read_text().splitlines():
    raise RuntimeError("Observed rows differ from expected.txt")
print("Matched nine rows and a clean server shutdown")
