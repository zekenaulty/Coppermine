"""Run exactly one test in each new process and pass only whole synthetic records."""

from hashlib import sha256
import json
from pathlib import Path
import re
import subprocess
from tempfile import mkdtemp

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
AIR, PAVED = "block.minecraft.air", "block.minecraft.stone_bricks"


def require(ok, label):
    if not ok:
        raise RuntimeError(label)


def digest(path):
    return sha256(path.read_bytes()).hexdigest()


def execute(path, mode):
    (path / "mode").write_text(mode)
    require(not (path / "game").exists(), "game directory already used")
    print(f"Starting {mode} in {path.name}", flush=True)
    with (path / "run.log").open("x") as log:
        p = subprocess.run(["bash", "gradlew", "--offline", "--no-daemon", "--no-build-cache",
                            "--max-workers=3", "--console=plain", "-Pcoppermine", "-PcopperTests",
                            "-I", str(HERE / "probe.gradle"), f"-PpavingScratch={path}", "runGameTestServer"],
                           cwd=ROOT, stdout=log, stderr=subprocess.STDOUT)
    text = (path / "run.log").read_text(errors="replace")
    require(p.returncode == 0 and re.findall(r"All (\d+) required tests passed", text) == ["1"],
            f"Expected one passing test. See {path / 'run.log'}")
    return json.loads((path / "observation.json").read_bytes())


def run(work, layout):
    shared = layout == "shared"
    source = work / layout
    source.mkdir()
    truth = execute(source, layout)
    require((truth["from"], truth["to"], truth["paid"]) == (68, 67, 1), "paid fixture")
    files = ["table"] if shared else ["table", "floor"]
    originals = {(key, when): source / when / (key + ".nbt")
                 for key in files for when in ("before", "after")}
    hashes = {pair: digest(path) for pair, path in originals.items()}
    require(all(hashes[k, "before"] != hashes[k, "after"] for k in files), "unchanged column")
    # Read the two coherent controls first. No legal mixed input in the one-slot case.
    combinations = [("before", "before"), ("after", "after")]
    if not shared:
        combinations += [("before", "after"), ("after", "before")]
    rows = []
    for t, x in combinations:
        directory = Path(mkdtemp(prefix="reader-", dir=work))
        (directory / "positions.json").write_text(json.dumps(truth["positions"]))
        chosen = {"table": t} if shared else {"table": t, "floor": x}
        for key, when in chosen.items():
            path = directory / (key + ".nbt")
            path.write_bytes(originals[key, when].read_bytes())
            require(digest(path) == hashes[key, when], "copy changed")
        # The reader receives neither the source directory nor an expected state.
        observed = execute(directory, "read")
        require(observed.pop("binding") == truth["binding"], "assignment changed on load")
        for key, when in chosen.items():
            require(digest(directory / (key + ".nbt")) == hashes[key, when], "input changed")
        row = dict(inputs=chosen, **observed)
        print(json.dumps(row, sort_keys=True), flush=True)
        rows.append(row)
    require(all(digest(path) == hashes[pair] for pair, path in originals.items()), "original changed")
    return dict(layout=layout, table_worker_X_gap=truth["coordinates"], paid=truth["paid"],
                capture_tick=truth["serverTick"], capture_time=truth["gameTime"],
                sha256={f"{k}_{when}": value for (k, when), value in hashes.items()}, rows=rows)


def main():
    runs = ROOT / "runs"
    runs.mkdir(exist_ok=True)
    work = Path(mkdtemp(prefix="paving810-", dir=runs))
    print(f"Private synthetic fixtures and logs in {work}", flush=True)
    results = [run(work, layout) for layout in ("shared", "adjacent")]
    (work / "results.json").write_text(json.dumps(results, indent=2) + "\n")
    for result in results:
        for row in result["rows"]:
            t = row["inputs"]["table"]
            x = row["inputs"].get("floor", t)
            expected = (68, 4) if t == "before" else (67, 3)
            require((row["quantity"], row["free"]) == expected, "different drawer outcome")
            require(row["cell"] == (AIR if x == "before" else PAVED), "different cell outcome")
            require(row["gap"] == AIR and row["columns"] == len(row["inputs"]), "site changed")
    print("Verified two accepted placements and six isolated record reads.")


if __name__ == "__main__":
    main()
