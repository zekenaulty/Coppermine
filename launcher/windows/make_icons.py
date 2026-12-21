"""Draw two original copper block icons locally. No installed game or artwork required."""
from pathlib import Path
import sys
from PIL import Image, ImageChops, ImageDraw

HOME = Path(sys.argv[1]).resolve()


def panel(face):
    image = Image.new('RGBA', (16, 16), '#38272a')
    draw = ImageDraw.Draw(image)
    draw.rectangle((1, 1, 14, 14), fill='#ae5130', outline='#ed9556')
    draw.line((1, 1, 14, 1), fill='#ffce8d')
    draw.line((2, 14, 14, 14, 14, 2), fill='#723731')
    for x in (2, 12):
        for y in (2, 12):
            draw.rectangle((x, y, x+1, y+1), fill='#633732')
            draw.point((x, y), fill='#ffca85')
    if face == 'client':
        draw.rectangle((2, 3, 13, 12), fill='#132b36', outline='#65332a')
        draw.rectangle((3, 4, 12, 11), fill='#138882')
        draw.polygon(((5, 4), (11, 7), (5, 11)), fill='#fff3bd')
    elif face == 'server':
        for y in (3, 7, 11):
            draw.rectangle((2, y-1, 13, y+1), fill='#282535')
            draw.line((4, y, 8, y), fill='#dfa76a')
            draw.point((11, y), fill='#82ffb4')
    else:
        draw.rectangle((5, 5, 10, 10), outline='#7a3e2d')
        draw.rectangle((6, 6, 9, 9), fill='#e68d52')
    return image


def tint(image, rgb):
    color = Image.new('RGBA', image.size, (*rgb, 255))
    result = ImageChops.multiply(image, color)
    result.putalpha(image.getchannel('A'))
    return result


def face(canvas, image, points, shade):
    p0, p1, p2 = points
    ax, ay = (p1[0]-p0[0])/16, (p1[1]-p0[1])/16
    bx, by = (p2[0]-p0[0])/16, (p2[1]-p0[1])/16
    det = ax*by - bx*ay
    a, b, d, e = by/det, -bx/det, -ay/det, ax/det
    affine = (a, b, -a*p0[0]-b*p0[1], d, e, -d*p0[0]-e*p0[1])
    layer = tint(image, (shade, shade, shade)).transform((256,256), Image.Transform.AFFINE,
                                                      affine, Image.Resampling.NEAREST)
    canvas.alpha_composite(layer)


def cube(top, left, right):
    image = Image.new('RGBA', (256,256))
    face(image, top, ((128,12),(244,70),(12,70)), 255)
    face(image, left, ((12,70),(128,128),(12,186)), 205)
    face(image, right, ((128,128),(244,70),(128,244)), 235)
    return image


client = cube(panel('top'), panel('side'), panel('client'))
server = cube(panel('top'), panel('side'), panel('server'))
for name, image in (('client', client), ('server', server)):
    image.save(HOME / 'icons' / (name + '.png'))
    image.save(HOME / 'icons' / (name + '.ico'), sizes=[(16,16),(24,24),(32,32),(48,48),(64,64),(128,128),(256,256)])
server.resize((64,64), Image.Resampling.NEAREST).save(HOME / 'server/server-icon.png')
preview = Image.new('RGB',(576,304),(32,36,42))
preview.paste(client,(16,8),client)
preview.paste(server,(304,8),server)
draw = ImageDraw.Draw(preview)
draw.text((100,274),'CLIENT',fill='white')
draw.text((388,274),'SERVER',fill='white')
preview.save(HOME / 'icons/preview.png')
