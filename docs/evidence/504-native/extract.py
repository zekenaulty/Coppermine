"""Summarize logs from the disposable #504 client. No raw log lines or local paths are copied."""
import json
from pathlib import Path
import re
import sys
from PIL import Image

BOXES = [(370,188,594,215), (705,188,918,215), (394,235,565,267), (694,235,918,267), (587,674,694,706)]


def count_labels(file):
    with Image.open(file) as image:
        if image.size != (1280, 720):
            raise ValueError("Use GUI scale 2 at 1280x720")
        values = []
        for box in BOXES:
            crop = image.crop(box).convert("RGB")
            hist = crop.getcolors(maxcolors=crop.width * crop.height)
            values.append(sum(count for count, color in hist if min(color) > 213))
        return values


def summary(path, label):
    lines = (path/(label+".log")).read_text(errors="replace").splitlines()
    observation = []
    for line in lines:
        if "[FontProbe] " not in line:
            continue
        entry = line.partition("[FontProbe] ")[2]
        if entry.startswith(("stress ", "apply ", "CLOSED ")) or entry.endswith("prior=true"):
            observation.append(entry)
    return {
        "case": label,
        "loads": [re.findall(r"file/([^,]+)", line) for line in lines if "Reloading ResourceManager" in line],
        "observations": observation,
        "lookup_stacks": sum("[FontProbe] lookup cycle=" in line for line in lines),
        "writes_in_replacement": sum(bool(re.search(r"write cycle=[1-9]\d* phase=[12] ", line)) for line in lines),
        "ponder_frames": sum("PonderTooltipHandler.makeProgressBar(" in line for line in lines),
        "upload_fault": any("Image is not allocated" in line for line in lines),
        "menus": {p.stem:count_labels(p) for p in sorted((path/"qa").glob(label+"[0-9]*-options.png"))},
    }


if __name__ == "__main__":
    print(json.dumps([summary(Path(sys.argv[1]), l) for l in sys.argv[2:]],indent=2))
