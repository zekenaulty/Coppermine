"""Draw Copperline's Project Table. Run with stock Python 3. No downloaded art or fonts."""
from pathlib import Path
import struct
import zlib


ASSETS = Path(__file__).resolve().parents[2] / "coppermine/src/main/resources/assets/coppermine/textures"


def rgba(color):
    return bytes.fromhex(color.removeprefix("#") + ("ff" if len(color.removeprefix("#")) == 6 else ""))


class Pixels:
    def __init__(self, w, h, color="00000000"):
        self.w, self.h = w, h
        self.rows = [bytearray(rgba(color) * w) for _ in range(h)]

    def box(self, x0, y0, x1, y1, color):
        """Inclusive coordinates, drawn as crisp square pixels."""
        assert 0 <= x0 <= x1 < self.w and 0 <= y0 <= y1 < self.h, (x0, y0, x1, y1)
        paint = rgba(color) * (x1 - x0 + 1)
        for y in range(y0, y1 + 1):
            self.rows[y][4*x0:4*(x1+1)] = paint

    def dot(self, x, y, color):
        self.box(x, y, x, y, color)

    def save(self, rel):
        def chunk(name, data):
            return struct.pack(">I", len(data)) + name + data + struct.pack(">I", zlib.crc32(name + data))
        head = struct.pack(">IIBBBBB", self.w, self.h, 8, 6, 0, 0, 0)
        path = ASSETS / rel
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", head)
                         + chunk(b"IDAT", zlib.compress(b"".join(b"\0" + r for r in self.rows), 9))
                         + chunk(b"IEND", b""))


def timber():
    img = Pixels(16, 16, "875435")
    for y, col in enumerate(("a26c42","a67348","95613f","905b38","845334","74462e","905b39","97623c",
                             "895735","784b30","6c412b","945e3a","99643f","845436","75472f","653b28")):
        img.box(0,y,15,y,col)
    # Small runs follow the grain. All surfaces share this wood.
    for x,y,end,col in ((1,1,4,"b48252"),(8,2,13,"a26d46"),(4,4,9,"97603a"),(0,7,3,"a26e46"),
                        (8,8,11,"935e3a"),(3,11,5,"a56e44"),(8,12,13,"a16c43"),(1,13,4,"805032")):
        img.box(x,y,end,y,col)
    return img


def block_textures():
    top = timber()
    top.box(1, 1, 11, 12, "523d30")     # recessed mat and a narrow copper binding
    top.box(1, 1, 11, 11, "bb8051")
    top.box(2, 2, 10, 10, "497367")
    for line in (4, 7):
        top.box(line, 2, line, 10, "34584e")
        top.box(2, line, 10, line, "34584e")
    for x,y in ((3,3),(6,6),(9,9)):
        top.dot(x,y,"5a8273")
    for x,y in ((1,1),(11,1),(1,11),(11,11)):
        top.dot(x,y,"efba77")
    # The inset brass rule runs down the free edge of the bench.
    top.box(13, 1, 14, 12, "5c412d")
    top.box(13, 1, 14, 11, "d6aa69")
    for y in (2,4,6,8,10):
        top.box(13, y, 14 if y == 6 else 13, y, "8e633b")
    top.box(0,14,15,14,"aa7448")
    top.box(1,15,14,15,"70452d")
    top.save("block/project_table_top.png")

    # Uses the full matching world-space UV for each assembled cuboid.
    side = timber()
    for target in ("side", "front"):
        panel = timber()
        panel.box(0,0,15,2,"a06942")
        panel.box(0,0,15,0,"c18c56")
        panel.box(0,2,15,2,"623c2c")
        for x in (0,14):
            panel.box(x,0,x+1,2,"b1724c")
            panel.box(x,0,x+1,0,"e2a46d")
            panel.dot(x,1,"d89562")
        panel.box(1,3,14,12,"61412e")
        panel.box(2,4,13,11,"915c39")
        panel.box(2,4,13,4,"af774a")
        if target == "front":
            # Planed drawer face above two long, quieter boards.
            panel.box(3,4,12,8,"553b2f")
            panel.box(3,4,12,7,"af7950")
            panel.box(4,5,11,6,"96633f")
            panel.dot(4,5,"c18855")
            panel.box(3,9,12,9,"a36e44")
            panel.box(7,10,11,10,"965e3b")
            panel.box(3,11,12,11,"70492f")
        else:
            panel.box(3,5,12,10,"795236")
            panel.box(3,5,12,5,"68442e")
            panel.box(4,6,11,6,"8d603c")
            panel.box(3,8,12,8,"67452f")
            panel.box(5,9,10,9,"865b39")
        # Mortised corner posts and a joint in the bottom rail.
        for x in (1,13):
            panel.box(x,3,x+1,12,"7d5034")
            panel.box(x,3,x,12,"a06a41")
            panel.dot(x,4,"ce985c")
            panel.dot(x,11,"583b2c")
        panel.box(1,12,14,12,"5e3c2b")
        panel.box(1,13,14,13,"8e5c3a")
        panel.box(1,14,14,14,"6b462f")
        panel.box(1,15,14,15,"553a2c")
        panel.save("block/project_table_" + target + ".png")
    side.save("block/project_table_wood.png")
    copper = Pixels(16,16,"ae744c")
    for y,col in enumerate(("f0be84","da9c66","bc8053","936144")):
        copper.box(0,y*4,15,y*4+3,col)
    copper.save("block/project_table_copper.png")


def background():
    p = Pixels(256,256)
    b = p.box
    outline = "42352a"
    b(2,0,173,239,outline)
    b(0,2,175,237,outline)
    b(2,2,173,237,"875b3e")
    b(3,1,172,2,"d6a475")
    b(1,3,2,236,"ac7951")
    b(173,3,174,236,"684834")
    b(3,237,172,238,"604534")
    # Continuous light panel. The darker drawer fascia separates the two inventories.
    b(4,3,171,236,"d5c6a6")
    b(4,3,171,3,"f1dfba")
    b(4,4,4,235,"ecdbb7")
    b(171,4,171,235,"ad997b")
    b(5,14,170,70,"bbaa8d")
    b(6,15,169,70,"d1bfa0")
    # Verdigris work mat and four square copper tacks.
    b(12,13,72,70,"74503c")
    b(13,13,71,69,"b17c55")
    b(14,14,70,68,"456a5f")
    for x,y in ((13,14),(71,14),(13,68),(71,68)):
        p.dot(x,y,"f3bd78")
    # Output sits in its own dark panel, distinct from a fourth input column.
    b(131,14,166,62,"ad9879")
    b(132,15,165,61,"45594e")
    b(133,16,164,60,"526b5c")
    b(137,30,160,52,"283e37")
    b(138,31,159,51,"ad8258")
    b(139,32,158,50,"d7b887")
    # Simple inlaid arrow from work surface toward the result.
    b(78,35,124,35,"b39d7f")
    b(79,36,124,36,"f2dfb9")
    b(120,32,121,32,"a78965")
    b(122,33,123,33,"a78965")
    b(124,34,125,34,"a78965")
    b(125,35,126,36,"a78965")
    b(123,37,124,37,"a78965")
    b(121,38,122,38,"a78965")
    b(119,39,120,39,"a78965")
    # The ruler is decorative. Its scale never competes with the native labels.
    b(118,6,166,6,"b79870")
    for x in range(118,167,4):
        b(x,7,x,9 if (x-118)%16 == 0 else 7,"ac8d6b")
    b(4,72,171,73,"71533d")
    b(4,74,171,87,"455d52")
    b(5,74,170,74,"698372")
    b(4,87,171,87,"32483f")
    # Inset copper label holder / drawer pull.
    b(133,78,160,83,"2e453d")
    b(133,78,136,82,"bf8558")
    b(157,78,160,82,"bf8558")
    b(135,78,158,79,"e2ad72")
    b(135,80,158,80,"a67550")
    b(4,88,171,143,"c2ad8b")
    b(4,143,171,143,"9d8668")
    b(4,144,171,144,"eddfbf")
    b(5,211,170,211,"bdab8d")
    b(5,212,170,212,"e4d5b4")
    b(5,234,170,234,"e1d2b2")
    b(5,235,170,235,"baa788")
    # Each item gets its full 16x16 centre with an external 1px bevel.
    def slot(x,y,center,shadow,shine):
        b(x-1,y-1,x+16,y+16,shadow)
        b(x+16,y,x+16,y+16,shine)
        b(x,y+16,x+16,y+16,shine)
        b(x,y,x+15,y+15,center)
    for r in range(3):
        for c in range(3):
            slot(17+18*c,16+18*r,"b4b29b","454e42","d2ccb0")
    slot(141,34,"c8b799","6f583e","eed2a4")
    for r in range(3):
        for c in range(9):
            slot(8+18*c,90+18*r,"ae9e83","675c4b","e9d4ad")
            slot(8+18*c,158+18*r,"b6ad98","716c5e","eee0bd")
    for c in range(9):
        slot(8+18*c,216,"ada58f","686657","ebdbb8")
    p.save("gui/container/project_table.png")


if __name__ == "__main__":
    block_textures()
    background()
