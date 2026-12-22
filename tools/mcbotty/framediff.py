"""Compare two frames pixel by pixel.

python framediff.py A.png B.png [--threshold N] [--overlay OUT.png]
Prints the number of pixels whose largest channel difference exceeds the threshold (default 24 of 255) and the box
that holds them. --overlay paints those pixels magenta over B. Needs Pillow.
"""
import argparse
import json
import sys


def compare(a_path, b_path, threshold=24):
    """Return (changed pixel count, bounding box or None, mask image)."""
    from PIL import Image, ImageChops

    a, b = Image.open(a_path).convert("RGB"), Image.open(b_path).convert("RGB")
    if a.size != b.size:
        raise ValueError(f"frames differ in size: {a.size} and {b.size}")
    # The largest channel difference decides, so a change in one colour channel is not averaged away.
    channels = ImageChops.difference(a, b).split()
    largest = channels[0]
    for channel in channels[1:]:
        largest = ImageChops.lighter(largest, channel)
    mask = largest.point(lambda value: 255 if value > threshold else 0)
    return mask.histogram()[255], mask.getbbox(), mask


def main(argv):
    parser = argparse.ArgumentParser(prog="framediff")
    parser.add_argument("a")
    parser.add_argument("b")
    parser.add_argument("--threshold", type=int, default=24)
    parser.add_argument("--overlay")
    args = parser.parse_args(argv)
    count, box, mask = compare(args.a, args.b, args.threshold)
    if args.overlay and box:
        from PIL import Image
        b = Image.open(args.b).convert("RGB")
        Image.composite(Image.new("RGB", b.size, (255, 0, 255)), b, mask).save(args.overlay)
    print(json.dumps({"changed_pixels": count, "box": box, "threshold": args.threshold}))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
