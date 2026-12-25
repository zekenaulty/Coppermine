import struct
import tempfile
import unittest
import zlib
from pathlib import Path

import world_files


def tag(kind, name, body):
    return struct.pack(">bH", kind, len(name)) + name.encode() + body


def string(value):
    return struct.pack(">H", len(value)) + value.encode()


def sample_chunk():
    """Chunk -1, 2 with a section at y 0: stone, a log at (-16, 0, 32) and 17 palette entries, so 5 bits each."""
    names = ["minecraft:stone", "minecraft:oak_log"] + [f"test:block_{n}" for n in range(15)]
    entries = b""
    for name in names:
        extra = tag(10, "Properties", tag(8, "axis", string("x")) + b"\0") if name.endswith("log") else b""
        entries += tag(8, "Name", string(name)) + extra + b"\0"
    indices = [1] + [0] * 4094 + [16]
    longs = []
    for start in range(0, 4096, 12):
        value = sum(index << (5 * n) for n, index in enumerate(indices[start:start + 12]))
        longs.append(value - (1 << 64) if value >= 1 << 63 else value)
    states = tag(9, "palette", struct.pack(">bi", 10, len(names)) + entries)
    states += tag(12, "data", struct.pack(f">i{len(longs)}q", len(longs), *longs))
    section = tag(1, "Y", b"\0") + tag(10, "block_states", states + b"\0") + b"\0"
    chest = b"".join(tag(3, k, struct.pack(">i", v)) for k, v in (("x", -15), ("y", 3), ("z", 33)))
    chest += tag(8, "id", string("minecraft:chest")) + b"\0"
    root = tag(8, "Status", string("minecraft:full")) + tag(9, "sections", struct.pack(">bi", 10, 1) + section)
    root += tag(9, "block_entities", struct.pack(">bi", 10, 1) + chest)
    return tag(10, "", root + b"\0")


class WorldFilesTest(unittest.TestCase):
    def test_reads_states_and_block_data_across_a_negative_chunk(self):
        with tempfile.TemporaryDirectory() as folder:
            raw = zlib.compress(sample_chunk())
            header = bytearray(8192)
            slot = 4 * ((-1 & 31) + 2 * 32)
            header[slot:slot + 4] = (2 << 8 | 1).to_bytes(4, "big")
            Path(folder, "r.-1.0.mca").write_bytes(bytes(header) + struct.pack(">IB", len(raw) + 1, 2) + raw)
            states, data = world_files.area(folder, (-16, 0, 32), (-1, 15, 47))
            self.assertEqual(len(states), 4096)
            self.assertEqual(states[-16, 0, 32], "minecraft:oak_log[axis=x]")
            self.assertEqual(states[-15, 0, 32], "minecraft:stone")
            self.assertEqual(states[-1, 15, 47], "test:block_14")
            self.assertEqual(data, {(-15, 3, 33): {"id": "minecraft:chest"}})
            with self.assertRaises(ValueError):
                world_files.area(folder, (0, 0, 32), (1, 1, 33))


if __name__ == "__main__":
    unittest.main()
