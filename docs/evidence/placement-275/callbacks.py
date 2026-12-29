"""Check the 22 callback maps produced by callbacks.patch in disposable QA."""
import argparse
import itertools
from pathlib import Path

from audit import intersect, read_sites, translations

LABELS = {
    "theskystartisstocked": "sky",
    "thestonestartisacompact": "stone",
    "dungeonholdsfitone": "hold",
    "homesteadsclaimseparate": "home",
    "thehubplazahas": "hub",
    "freshhomesaccept": "fresh",
}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("directory", type=Path, help="GameTest working directory with cb-*.csv files")
    args = parser.parse_args()
    initial = read_sites(None)
    boxes = {}
    total = 0
    for path in sorted(args.directory.glob("cb-*.csv")):
        name = path.stem[3:]
        label = next((v for k, v in LABELS.items() if k in name), name)
        assert label not in boxes
        with path.open() as stream:
            cells = {tuple(map(int, line.split(","))) for line in stream}
        total += len(cells)
        if cells:
            boxes[label] = tuple((min(p[i] for p in cells), max(p[i] for p in cells))
                                 for i in range(3))
        else:
            boxes[label] = ()
        print(label, len(cells), *boxes[label])
        if label in initial:
            assert cells == initial[label], f"{label} differs from the first trace"
    assert len(boxes) == 22 and initial.keys() <= boxes.keys()
    print("22 fixtures,", total, "positions summed, all six builder maps matched")

    # Seven advances by at most 29 each. Allow up to 15 additional blocks
    # on either side for alignments that round down to a chunk boundary.
    for (a, first), (b, second) in itertools.combinations(boxes.items(), 2):
        if not first or not second or (a in initial and b in initial):
            continue
        lo, hi = first[0]
        left, right = second[0]
        gap = max(lo - right, left - hi)
        assert gap > 7 * 29 + 2 * 15, f"check {a} and {b} in detail, X gap {gap}"
    print("No additional pair within the conservative X bound.")
    for shifts in [translations([0]), translations([1], (13,)), translations(range(8))]:
        print(len(shifts), "shifts")
        rows = list(intersect(initial, shifts))
        for names, group in itertools.groupby(rows, lambda r: r[:2]):
            counts = [r[-1] for r in group]
            print(*names, len(counts), "overlaps,", min(counts), "to", max(counts))
        assert all("sky" not in row[:2] for row in rows)


if __name__ == "__main__":
    main()
