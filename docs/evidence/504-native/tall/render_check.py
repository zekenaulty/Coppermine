"""Measure fixed HUD-hidden frames. Argument is the directory of original game captures."""
from pathlib import Path
import json
import sys

import numpy as np
from PIL import Image


def crop(path):
    with Image.open(path) as image:
        if image.size != (1280, 720):
            raise ValueError(f"Different camera size for {path}")
        return np.asarray(image.convert("RGB").crop((450, 118, 830, 609)))


def changes(a,b):
    return int(np.any(a != b, axis=2).sum())


def compare(folder, size):
    prefix="uv"+(size if size != '64' else "")
    report={}
    for actor in range(3):
        for view in ("front","side","top"):
            if view == "top" and actor < 2:
                continue
            frame=f"{actor}-{view}"
            # Repeat all three 64x overhead shots together on the final pass.
            group = "fresh64" if size == "64" and view == "top" else prefix
            before,trial,back=(crop(folder/f"{group}{state}{frame}.png")
                               for state in ("base","trial","return"))
            delta=changes(before,trial)
            undo=changes(before,back)
            if not delta or undo >= delta:
                raise ValueError((size,frame,delta,undo))
            report[frame]={"stock_vs_overlay":delta,"stock_vs_reverted":undo}
    return report


if __name__=="__main__":
    print(json.dumps({n:compare(Path(sys.argv[1]),n) for n in sys.argv[2:]}, indent=2))
