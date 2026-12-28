"""Advisory still-tile measurements for every possible cut. No pack decisions or writes.

Run python -m scripts.art.seam_profile TILE.png [--all-cuts] from the project root.
Positions are native pixels. A cut at k lies between k-1 and k, with circular indexing.
X measures vertical lines. Y measures horizontal lines. Use opaque square stills.
"""
import argparse
import json
from pathlib import Path

import numpy as np
from PIL import Image

from . import tiling


def _axis(lines):
    """One row per candidate cut, one column per along-line sample.

    Check a step across a cut and a stripe centered on it. A stripe must be
    brighter or darker than BOTH flanks at the same sample. Keep the smaller
    signed difference. A single step has no stripe at that cut.
    Along-line cancellation and sign support penalize
    marks that are isolated or change direction halfway along the line.
    """
    n = len(lines)
    # Integer sums keep identity and ties exact under circular shifts.
    ends = np.concatenate((lines, lines), axis=0).cumsum(axis=0, dtype=np.int64)

    def band(start, width):
        # Modular starts in the first copy. Move the end into the second if needed.
        before = (np.arange(n) + start - 1) % n
        return ends[before + width] - ends[before]

    profiles = {kind: [None] * n for kind in ("step", "stripe")}

    def record(kind, delta, width):
        total = delta.sum(axis=1)
        same = (np.sign(delta) == np.sign(total)[:, None]).sum(axis=1)
        for cut in range(n):
            contrast = int(total[cut]) / (1000 * n * width)
            support = int(same[cut]) / n if contrast else 0.0
            # Multiplying rounded contrast and support can split a tie.
            score = abs(int(total[cut])) * int(same[cut]) / (1000 * n * n * width)
            old = profiles[kind][cut]
            if old is None or score > old["score"]:
                profiles[kind][cut] = dict(width=width, contrast=contrast, support=support, score=score)

    for w in sorted({max(1, round(n / scale)) for scale in (64, 32, 16)}):
        left = band(-w, w)
        right = band(0, w)
        record("step", right - left, w)
        center = left + right
        a = center - band(-3 * w, 2 * w)
        b = center - band(w, 2 * w)
        common = np.where((a > 0) & (b > 0), np.minimum(a, b),
                          np.where((a < 0) & (b < 0), np.maximum(a, b), 0))
        record("stripe", common, 2 * w)
    return profiles


def _rank(rows, k):
    """1 is strongest. Report the entire tie range and mid-percentile versus other cuts."""
    score = rows[k]["score"]
    stronger = sum(row["score"] > score for row in rows)
    weaker = sum(row["score"] < score for row in rows)
    ties = len(rows) - stronger - weaker
    percentile = 100 * (weaker + (ties - 1) / 2) / (len(rows) - 1)
    return dict(cut=k, **rows[k], first=stronger + 1, last=stronger + ties, percentile=percentile)


def measure(image, *, all_cuts=False):
    """Score first, then locate the actual wrap at 0. Keep the older tests unchanged."""
    if getattr(image, "is_animated", False) or image.convert("RGBA").getchannel("A").getextrema() != (255, 255):
        raise ValueError("Use a single opaque tile")
    baseline = tiling.seam_report(image)
    luma = np.asarray(image.convert("RGB"), dtype=np.int64) @ np.array([299, 587, 114])
    axes = {}
    for label, lines in (("x", luma.T), ("y", luma)):
        scores = _axis(lines)
        data = axes[label] = baseline["axes"][label].copy()
        for kind, rows in scores.items():
            data[kind] = _rank(rows, 0)
            strongest = max(row["score"] for row in rows)
            # Keep the strongest interior lines even when the actual wrap looks quiet.
            data[kind + "_peak"] = dict(score=strongest, cuts=[
                k for k, row in enumerate(rows) if strongest and row["score"] == strongest])
            if all_cuts:
                data[kind + "_cuts"] = rows
    return dict(size=image.width, axes=axes)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("tile", type=Path)
    parser.add_argument("--all-cuts", action="store_true")
    args = parser.parse_args()
    try:
        with Image.open(args.tile, formats=["PNG"]) as image:
            report = measure(image, all_cuts=args.all_cuts)
    except (OSError, ValueError) as exc:
        parser.error(str(exc))
    print(json.dumps(report, indent=2, allow_nan=False))


if __name__ == "__main__":
    main()
