"""Replay the #275 layout study on recorded or freshly traced Level.setBlock positions."""
import argparse
import collections
import csv
import itertools
from pathlib import Path

NAMES = ("sky", "stone", "hold", "home", "hub", "fresh")
COUNTS = dict(zip(NAMES, (30836, 22103, 700, 30836, 202534, 64485)))
RECORDED = Path(__file__).with_name("columns.csv")


def read_sites(directory):
    if directory:
        return {
            name: {tuple(map(int, line.split(","))) for line in
                   (directory / f"layout-{name}.csv").read_text().splitlines()}
            for name in NAMES
        }
    sites = {name: set() for name in NAMES}
    with RECORDED.open(newline="") as stream:
        for name, x, z0, z1, bands in list(csv.reader(stream))[1:]:
            for band in bands.split():
                bottom, top = map(int, band.split(".."))
                for z in range(int(z0), int(z1) + 1):
                    sites[name].update((int(x), y, z) for y in range(bottom, top + 1))
    return sites


def translations(slots, allowed_pitch=(13, 21, 29)):
    # Width + 5 and depth + 6. The runner does not clear rows between batches.
    # Order of the k earlier rooms cannot change total width or maximum depth.
    pitch = {13: 14, 21: 22, 29: 34}
    shifts = set()
    for k in slots:
        for prefix in itertools.combinations_with_replacement(allowed_pitch, k):
            x, z, step = sum(prefix), 0, pitch[max(prefix, default=13)]
            grid = []
            for j in range(19):
                grid.append((x, z))
                x += 13
                if (k + j) % 8 == 7:
                    x, z, step = 0, z + step, 14
            shifts.update((bx - ax, bz - az)
                          for (ax, az), (bx, bz) in itertools.permutations(grid, 2))
    return shifts


def intersect(sites, shifts):
    bounds = {name: [(min(axis), max(axis)) for axis in zip(*cells)]
              for name, cells in sites.items()}
    for a, b in itertools.combinations(sites, 2):
        for dx, dz in sorted(shifts):
            if any(lo > end + d or hi < start + d
                   for (lo, hi), (start, end), d in zip(bounds[a], bounds[b], (dx, 0, dz))):
                continue
            count = sum((x + dx, y, z + dz) in sites[a] for x, y, z in sites[b])
            if count:
                yield a, b, dx, dz, count


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--trace", type=Path, help="directory of six uncompressed layout-*.csv traces")
    parser.add_argument("--all", action="store_true", help="also print every intersecting pair and shift")
    args = parser.parse_args()
    sites = read_sites(args.trace)
    assert {k: len(v) for k, v in sites.items()} == COUNTS
    if args.trace:
        assert sites == read_sites(None), "fresh write coordinates differ"
    cases = {
        "fresh row": translations([0]),
        "one earlier test_room": translations([1], (13,)),
        "three earlier test_rooms": translations([3], (13,)),
        "including partial rows": translations(range(8)),
    }
    for label, shifts in cases.items():
        print(label, len(shifts), "translations")
        rows = list(intersect(sites, shifts))
        if args.all:
            for row in rows:
                print(*row)
        for pair, group in itertools.groupby(rows, lambda r: r[:2]):
            counts = [r[-1] for r in group]
            print(*pair, len(counts), "overlaps, shared cells", min(counts), "to", max(counts))
        assert all("sky" not in row[:2] for row in rows)
        assert ("stone", "hold", 52, 0, 700) in rows
        if label == "including partial rows":
            assert ("stone", "home", -147, 22, 2225) in rows
        else:
            assert not any("home" in row[:2] for row in rows)
        for a, b in (("sky", "stone"), ("sky", "hold"), ("sky", "home")):
            old = {a: {(x, y - 64, z) for x, y, z in sites[a]}, b: sites[b]}
            print("translated down 64", a, b, len(list(intersect(old, shifts))))
    # Forge relative to the Sky room, then to the Stone room four columns west.
    assert (3, 156, -3) in sites["sky"]
    assert (55, 92, -3) in sites["stone"] and (55, 156, -3) not in sites["stone"]


if __name__ == "__main__":
    main()
