"""Check actual GUI-scale inventory crops, paired by edition. Requires Pillow."""
import hashlib
import json
from pathlib import Path
import sys
from PIL import Image

folder = Path(sys.argv[1])
runs = {
    "16x": ("base16", "roast16", "restored16"),
    "32x": ("base32", "roast32", "restored32"),
    "64x": ("release-base", "roast64", "restored64"),
    "16x-small": ("pocket-base", "pocket-trial", "pocket-restored"),
}


def cells(label, scale):
    with Image.open(folder / (label + "-bag.png")) as frame:
        assert frame.size == (1280,720)
        left, top = 640 - 91*scale, 360 + 42*scale
        for i in range(9):
            x = left + 18*i*scale
            yield frame.crop((x,top,x + 18*scale,top + 19*scale)).convert("RGB").tobytes()


def compare(labels, scale):
    original, trial, restored = [list(cells(label, scale)) for label in labels]
    changed = [k for k in range(9) if original[k] != trial[k]]
    if original != restored or changed != [0,7]:
        raise ValueError((labels, changed, [k for k in range(9) if original[k] != restored[k]]))
    return {"scale": scale, "changed_zero_based": changed, "rollback_equal": True,
            "sha256": {label:hashlib.sha256(b"".join(row)).hexdigest()
                       for label,row in zip(labels,[original,trial,restored])}}


print(json.dumps({key:compare(labels,1 if key.endswith("small") else 2) for key,labels in runs.items()},indent=2))
