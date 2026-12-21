"""64x64 texture for the Johnny-5-style bench golems. Plain Python 3, no imaging library.

Each model box samples one zone, so every part gets a clean material:
  L  (0,0)-(32,24)   brushed light metal; the renderer tints it with each golem's color
  W  (32,0)-(64,24)  white body plate with panel seams
  G  (0,24)-(16,32)  eye glow
  K  (16,24)-(32,32) black lens glass with a rim
  W2 (32,24)-(64,48) more body plate; L2 (0,32)-(32,48) more tintable metal
  T  (0,48)-(32,64)  tread rubber with cleats
  D  (32,48)-(64,64) dark steel for joints, neck and hips
"""
import struct, zlib
from pathlib import Path

OUT = Path(__file__).resolve().parents[2] / "coppermine/src/main/resources/assets/coppermine/textures/entity/bench_golem.png"
W = H = 64
px = [[(0, 0, 0, 0)] * W for _ in range(H)]

def rgb(h): return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) + (255,)
def fill(x0, y0, x1, y1, color):
    for y in range(y0, y1):
        for x in range(x0, x1): px[y][x] = rgb(color) if isinstance(color, str) else color
def shade(c, d): return tuple(max(0, min(255, v + d)) for v in c[:3]) + (255,)

def metal(x0, y0, x1, y1, base):
    b = rgb(base)
    for y in range(y0, y1):
        for x in range(x0, x1):
            n = ((x * 7 + y * 13) % 5) - 2          # brushed grain
            px[y][x] = shade(b, n * 3 + (6 if (y - y0) % 8 == 0 else 0))
def plate(x0, y0, x1, y1, base):
    metal(x0, y0, x1, y1, base)
    for y in range(y0, y1):
        for x in range(x0, x1):
            if (x - x0) % 8 == 7 or (y - y0) % 8 == 7: px[y][x] = shade(rgb(base), -38)   # seams
            elif (x - x0) % 8 == 1 and (y - y0) % 8 == 1: px[y][x] = shade(rgb(base), 40) # rivets

metal(0, 0, 32, 24, "d8d8d8"); metal(0, 32, 32, 48, "d8d8d8")
plate(32, 0, 64, 24, "e9e6dc"); plate(32, 24, 64, 48, "e9e6dc")
fill(0, 24, 16, 32, "8ff7ff")
for y in range(24, 32):
    for x in range(0, 16):
        if (x + y) % 3 == 0: px[y][x] = rgb("d9feff")
fill(16, 24, 32, 32, "101418")
for y in range(24, 32):
    for x in range(16, 32):
        if y in (24, 31) or x in (16, 31): px[y][x] = rgb("3c4650")
metal(0, 48, 32, 64, "2b2b2e")
for y in range(48, 64):
    for x in range(0, 32):
        if (x % 4) == 0: px[y][x] = rgb("17171a")          # cleats
        elif y in (48, 63): px[y][x] = rgb("45454a")
metal(32, 48, 64, 64, "4a4f55")
for y in range(48, 64):
    for x in range(32, 64):
        if (x + y) % 6 == 0: px[y][x] = rgb("5d636a")

def save(path):
    raw = b"".join(b"\x00" + bytes(c for p in row for c in p) for row in px)
    def chunk(tag, data): return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xffffffff)
    png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", W, H, 8, 6, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b"")
    path.parent.mkdir(parents=True, exist_ok=True); path.write_bytes(png)

if __name__ == "__main__":
    save(OUT); print(OUT)
