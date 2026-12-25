"""Read blocks and block data from a stopped or flushed Minecraft 1.21 world, for scenarios that compare whole areas.

NBT compounds become dicts, lists and arrays become lists, and numbers and strings are plain Python values. Nothing
here writes to a world. Run save-all flush first, or stop the server.
"""
import gzip
import math
import struct
import zlib
from pathlib import Path

NUMBERS = {1: ">b", 2: ">h", 3: ">i", 4: ">q", 5: ">f", 6: ">d"}
ARRAYS = {7: "b", 11: "i", 12: "q"}


def nbt(data):
    """The root compound of an uncompressed NBT document."""
    at = 0

    def take(form):
        nonlocal at
        values = struct.unpack_from(form, data, at)
        at += struct.calcsize(form)
        return values

    def text():
        nonlocal at
        size = take(">H")[0]
        value = data[at:at + size].decode("utf-8", "surrogatepass" if b"\xed" in data[at:at + size] else "replace")
        at += size
        return value

    def value(kind):
        if kind in NUMBERS:
            return take(NUMBERS[kind])[0]
        if kind == 8:
            return text()
        if kind in ARRAYS:
            return list(take(f">{take('>i')[0]}{ARRAYS[kind]}"))
        if kind == 9:
            inner, size = take(">bi")
            return [value(inner) for _ in range(size)]
        if kind == 10:
            found = {}
            while (inner := take(">b")[0]) != 0:
                name = text()
                found[name] = value(inner)
            return found
        raise ValueError(f"unknown NBT tag {kind} at byte {at}")

    kind = take(">b")[0]
    text()
    return value(kind)


def read(path):
    """A gzipped NBT file, such as level.dat or a saved-data file."""
    return nbt(gzip.decompress(Path(path).read_bytes()))


def chunk(region_dir, x, z):
    """One chunk's NBT from a region folder, or None if it was never saved."""
    path = Path(region_dir) / f"r.{x >> 5}.{z >> 5}.mca"
    if not path.is_file():
        return None
    with path.open("rb") as f:
        f.seek(4 * ((x & 31) + (z & 31) * 32))
        sector = int.from_bytes(f.read(4), "big") >> 8
        if not sector:
            return None
        f.seek(sector * 4096)
        size, compression = struct.unpack(">IB", f.read(5))
        raw = f.read(size - 1)
    if compression == 1:
        return nbt(gzip.decompress(raw))
    if compression == 2:
        return nbt(zlib.decompress(raw))
    if compression == 3:
        return nbt(raw)
    raise ValueError(f"chunk {x}, {z} uses unsupported compression {compression}")


def state(entry):
    """A palette entry as name[key=value,...], with sorted keys."""
    properties = entry.get("Properties") or {}
    return entry["Name"] + ("[" + ",".join(f"{k}={v}" for k, v in sorted(properties.items())) + "]" if properties else "")


def section_states(section):
    """The 4,096 states of a chunk section, in y, z, x order."""
    stored = section["block_states"]
    palette = [state(entry) for entry in stored["palette"]]
    if len(palette) == 1:
        return palette * 4096
    bits = max(4, math.ceil(math.log2(len(palette))))
    each, mask = 64 // bits, (1 << bits) - 1
    return [palette[(stored["data"][i // each] >> (i % each * bits)) & mask] for i in range(4096)]


def area(region_dir, low, high):
    """Every block state in low..high, and the block data in it without its position: ({pos: state}, {pos: data})."""
    states, data = {}, {}
    for cz in range(low[2] >> 4, (high[2] >> 4) + 1):
        for cx in range(low[0] >> 4, (high[0] >> 4) + 1):
            found = chunk(region_dir, cx, cz)
            if found is None or found.get("Status") != "minecraft:full":
                raise ValueError(f"chunk {cx}, {cz} is not saved in full")
            for section in found["sections"]:
                base = section["Y"] * 16
                if "block_states" not in section or base > high[1] or base + 15 < low[1]:
                    continue
                values = section_states(section)
                for y in range(max(low[1], base), min(high[1], base + 15) + 1):
                    for z in range(max(low[2], cz * 16), min(high[2], cz * 16 + 15) + 1):
                        for x in range(max(low[0], cx * 16), min(high[0], cx * 16 + 15) + 1):
                            states[x, y, z] = values[(y - base) * 256 + (z & 15) * 16 + (x & 15)]
            for entry in found.get("block_entities", []):
                pos = (entry["x"], entry["y"], entry["z"])
                if all(a <= p <= b for a, p, b in zip(low, pos, high)):
                    data[pos] = {k: v for k, v in entry.items() if k not in ("x", "y", "z", "keepPacked")}
    return states, data
