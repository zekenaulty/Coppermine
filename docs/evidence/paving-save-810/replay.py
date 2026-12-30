"""One fresh GameTest world, one bounded observation. Never accept a save path."""

import json
from pathlib import Path
import re
import subprocess
from tempfile import mkdtemp

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]


def trial():
    runs = ROOT / "runs"
    if runs.is_symlink():
        raise RuntimeError("Use a private worktree")
    runs.mkdir(exist_ok=True)
    work = Path(mkdtemp(prefix="paving-save-810-", dir=runs))
    print("New scratch directory", work, flush=True)
    (work / "new-trial").touch(exist_ok=False)
    with (work / "run.log").open("x") as log:
        run = subprocess.run(["bash", "gradlew", "--offline", "--no-daemon", "--no-build-cache",
                              "--max-workers=3", "--console=plain", "-Pcoppermine", "-PcopperTests",
                              "-I", str(HERE / "probe.gradle"), f"-PpavingScratch={work}", "runGameTestServer"],
                             cwd=ROOT, stdout=log, stderr=subprocess.STDOUT)
    text = (work / "run.log").read_text(errors="replace")
    if run.returncode or re.findall(r"All (\d+) required tests passed", text) != ["1"]:
        raise RuntimeError(f"Expected one passing test. See {work / 'run.log'}")
    events = json.loads((work / "trace.json").read_bytes())
    for entry in events:
        print(entry["us"], entry["event"], entry["detail"])
    print("Full log and trace in", work)
    if sum(e["event"] == "paid" for e in events) != 1:
        raise RuntimeError("No single accepted placement")
    if "All dimensions are saved" not in text or events[-1]["event"] != "server stopped":
        raise RuntimeError("No confirmed final read after normal shutdown")


if __name__ == "__main__":
    trial()
