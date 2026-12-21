"""Paint the chopper material atlas and its inventory sprite. Run from any directory."""
from pathlib import Path
from random import Random
from PIL import Image, ImageDraw

ASSETS = Path(__file__).resolve().parents[2] / "coppermine/src/main/resources/assets/coppermine"

def materials():
    bands = [(170,120,60),(77,85,82),(56,112,102),(216,195,146),
             (165,76,44),(130,89,49),(73,164,173),(47,46,42)]
    im = Image.new("RGB",(128,256))
    rng = Random(1739)
    for band,(r,g,b) in enumerate(bands):
        for y in range(32):
            for x in range(128):
                variation = rng.choice((-5,-3,-1,0,0,1,3,5))
                if band == 3:
                    variation += (8 if x % 6 == 0 else 0) - (9 if y % 7 == 0 else 0)
                elif band == 5:
                    variation += (6,-10,4,0,-2,9,0)[(y + x // 17) % 7]
                elif band == 6:
                    variation += (18 if (x+y)%8<2 else -3)
                else:
                    variation += (6 if y%9==0 else 0) - (8 if y%11==7 else 0)
                    if x%11==4 and y%9==4: variation += 25
                im.putpixel((x,y+32*band),tuple(max(0,min(255,v+variation)) for v in (r,g,b)))
    return im

def icon():
    im=Image.new("RGBA",(32,32)); d=ImageDraw.Draw(im)
    ink="#332e2c"; steel="#6e7977"; brass="#e2af62"; copper="#b45b3d"; sail="#e3d3a9"
    def polygon(points,fill):
        d.polygon(points, fill=fill, outline=ink)
    polygon([(3,17),(10,20),(11,22),(2,20)],steel)
    polygon([(7,21),(16,18),(28,21),(30,24),(25,28),(15,29),(7,26)],"#8c5734")
    polygon([(7,21),(15,18),(26,20),(30,22),(24,26),(16,27)],"#d0a26a")
    polygon([(11,21),(16,20),(25,22),(23,24),(16,25)],"#593d33")
    d.line([(8,24),(16,28),(23,27)],fill="#b47e48")
    polygon([(9,19),(14,17),(18,19),(17,23),(14,24),(9,22)],"#467e72")
    d.line([(10,19),(14,20),(17,19)],fill=brass)
    d.line([(14,20),(14,23)],fill="#a87945")
    d.line([(16,20),(16,9)],fill=ink,width=2)
    d.line([(16,18),(16,10)],fill=steel)
    d.line([(10,19),(15,10)],fill="#606866")
    d.line([(6,18),(3,14)],fill=steel,width=2)
    d.line([(1,15),(6,13)],fill=brass)
    d.line([(4,17),(3,10)],fill=sail)
    polygon([(15,8),(29,7),(31,8),(19,10)],sail)
    polygon([(16,9),(9,14),(5,15),(10,10)],sail)
    polygon([(16,8),(4,5),(1,4),(6,4),(17,7)],sail)
    d.point((29,8),fill=copper); d.line([(5,14),(7,14)],fill=copper);d.point((4,5),fill=copper)
    d.rectangle((15,7,17,9),fill=brass);d.point((15,7),fill="#fff3be")
    d.point((28,22),fill="#fff3be");d.point((27,23),fill=brass)
    return im

if __name__=="__main__":
    for name,im in (("entity",materials()),("item",icon())):
        target=ASSETS / "textures" / name / "clockwork_chopper.png"
        target.parent.mkdir(parents=True,exist_ok=True)
        im.save(target)
