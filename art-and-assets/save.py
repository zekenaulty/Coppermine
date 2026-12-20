"""Copy verified Copperline art snapshots from this checkout into a local folder."""

import argparse
from hashlib import sha256
from pathlib import Path


def save(source, destination):
    manifests = sorted(source.glob("????-??-??/ART-SHA256SUMS.txt"))
    if not manifests:
        raise ValueError(f"No dated art snapshots found in {source}")
    for manifest in manifests:
        folder = destination / manifest.parent.name
        if folder.is_symlink() or folder.resolve().parent != destination.resolve():
            raise ValueError(f"Refusing redirected snapshot folder {folder}")
        folder.mkdir(parents=True, exist_ok=True)
        files = [line.split("  ", 1) for line in manifest.read_text().splitlines()]
        files.append((sha256(manifest.read_bytes()).hexdigest(), manifest.name))
        for expected, name in files:
            if not name or Path(name).name != name or name == ".." or ":" in name:
                raise ValueError(f"Invalid filename in {manifest}")
            data = (manifest.parent / name).read_bytes()
            if sha256(data).hexdigest() != expected:
                raise ValueError(f"Checksum mismatch for {name}. Check your checkout.")
            target = folder / name
            if not target.exists():
                with target.open("xb") as output:
                    output.write(data)
                print(f"Saved {target}")
            if target.is_symlink() or sha256(target.read_bytes()).hexdigest() != expected:
                raise ValueError(f"Different file at {target}. Move it aside before retrying.")
        print(f"Verified {folder}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("destination", type=Path)
    args = parser.parse_args()
    try:
        save(Path(__file__).resolve().parent, args.destination)
    except (OSError, ValueError) as error:
        parser.exit(1, f"{error}\n")
