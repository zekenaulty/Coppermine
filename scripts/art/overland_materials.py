"""Face-local Workshop finishes for the remaining Minecraft 1.21.1 land creatures."""
from io import BytesIO

import numpy as np
from PIL import Image

from .furniture_materials import _coords, _grain, _patch
from .livestock_materials import _brush, _relief
from .texture_sheets import digest, png


# Native dimensions and decoded RGBA SHA-256 prefixes, including transparent
# reserves. Spider and cave spider share their mask but have different markings.
_LAYOUT = {
    "entity/allay/allay": ((32, 32), "64f5d775e38b41f3"),
    "entity/armadillo": ((64, 64), "096b2bd3c448acb6"),
    "entity/bat": ((32, 32), "919ebc490a59225c"),
    "entity/bear/polarbear": ((128, 64), "49fc14f5daeb0670"),
    "entity/camel/camel": ((128, 128), "e5bd35106b7fbceb"),
    "entity/horse/horse_skeleton": ((64, 64), "372f896d2597bde0"),
    "entity/horse/horse_zombie": ((64, 64), "53eab0189d8be512"),
    "entity/sniffer/sniffer": ((192, 192), "5dd89920d57d5910"),
    "entity/snow_golem": ((64, 64), "e01e4389a2ac1372"),
    "entity/silverfish": ((64, 32), "580f86b749f2a3c0"),
    "entity/spider/spider": ((64, 32), "ed56d8021ded2c9b"),
    "entity/spider/cave_spider": ((64, 32), "02f7cc1518816fdc"),
}
SUPPORTED = frozenset(("minecraft", path) for path in _LAYOUT)


def _allay(canvas, swatches):
    # AllayModel mirrors a single membrane. Keep the translucent lower robe,
    # glowing face and both arms clear for the held item and dancing poses.
    wing = _patch(canvas, 16, 22, 8, 5)
    x, y = _coords(wing)
    vein = (x-.55*y) % 1.8
    wing += _grain(wing, swatches[2], .6)[..., None]
    wing[vein < .42] += (61, 30, 14)
    tunic = _patch(canvas, 0, 12, 10, 4)
    x, y = _coords(tunic)
    tunic += _grain(tunic, swatches[6], .75)[..., None]
    tunic[abs(y-2.25+.5*abs(x % 5-3.5)) < .35] += (62, 37, 7)


def _bat(canvas, swatches):
    # BatModel has separately hinged tips. Both sides of each depth-zero
    # wing share the same fan of ribs measured from its moving knuckle.
    for u, v, w, h, reverse in ((12, 0, 2, 7, True), (16, 0, 6, 8, True),
                                (12, 7, 2, 7, False), (16, 8, 6, 8, False)):
        panel = _patch(canvas, u, v, w, h)
        x, y = _coords(panel)
        if reverse:
            x = w-x
        ray = np.arctan2(y+.2, x+.3)
        ribs = np.minimum(abs(ray-.68), abs(ray-1.12)) * np.hypot(x, y)
        shade = _grain(panel, swatches[5], .48) + 9*np.cos(14*ray)
        shade[ribs < .23] += 24
        panel += shade[..., None] * (1, .76, .57)
        _patch(canvas, u+w, v, w, h)[:] += shade[:, ::-1, None] * (1, .76, .57)


def _armadillo(canvas, swatches):
    # ArmadilloModel switches from an inflated walking shell at (0,20)
    # to a separate 10-cube when rolled. Keep the folded face and eyes clear.
    for u, v, w, h, top in ((12, 20, 8, 12, True), (0, 32, 12, 8, False),
                             (20, 32, 12, 8, False), (10, 0, 10, 10, True),
                             (0, 10, 10, 10, False), (20, 10, 10, 10, False)):
        plate = _patch(canvas, u, v, w, h)
        x, y = _coords(plate)
        along = y if top else w-x if u == 0 else x
        bend = .12*abs(x-w/2) if top else .04*y*y
        lip = (along+bend) % 2.5
        relief = _grain(plate, swatches[5], .78)
        relief[lip < .34] -= 30
        relief[(lip >= .34) & (lip < .7)] += 24
        plate += relief[..., None]


def _coat(canvas, swatches, faces, *, polar=False):
    brush = _brush(swatches[7 if polar else 5])
    for u, v, w, h in faces:
        panel = _patch(canvas, u, v, w, h)
        # PolarBearModel rotates both body boxes onto their sides. Comb the
        # coat down the flank in model space, away from the shoulder ridge.
        if polar:
            panel = panel.transpose(1, 0, 2)
            w, h = h, w
        if polar:
            x, y = _coords(panel)
            grain = _grain(panel, swatches[7], .67)
            # Longer tufts of guard hair against a soft, cool undercoat.
            lock = (x + .19*y + .07*grain + .35*np.floor(y/3.5)) % 1.55
            tip = (y + .1*grain + 1.25*abs(lock-.78)) % 3.5
            shade = grain*.7 - 3 + np.where(tip < .45, -17, np.where(tip < .9, 8, 0))
            panel += shade[..., None] * (1, .87, .56)
        else:
            panel += _relief("coat", w, h, u, v, brush)[..., None] * (.86, .82, .69)


def _tack(panel, swatches):
    # Copper-thread edging around a recessed leather pad.
    x, y = _coords(panel)
    h, w = panel.shape[0]/4, panel.shape[1]/4
    edge = np.minimum.reduce((x, y, w-x, h-y))
    panel += _grain(panel, swatches[5], .92)[..., None]
    panel[edge < .62] *= .64
    panel[(edge < .52) & ((x+y) % 1.5 < .72)] += (101, 75, 34)
    braid = abs(abs(x-w/2)+abs(y-h/2)-min(w, h)*.31)
    panel[braid < .27] += (57, 35, 13)


def _camel(canvas, swatches):
    _coat(canvas, swatches, ((0, 52, 27, 12), (42, 52, 27, 12), (69, 52, 15, 12),
                             (74, 11, 40, 5), (85, 0, 9, 11)))
    # CamelModel toggles the entire saddle, with separate reins and bridle.
    # Fit the two pads on the 15x27 top without filling the hole for the hump.
    for v in (89, 109):
        _tack(_patch(canvas, 29, v, 11, 7), swatches)


def _horse(canvas, role, swatches):
    # UndeadHorseRenderer uses HorseModel. Avoid the unused chest artwork in
    # this sheet and leave all the saddle straps, bridle and eyes unchanged.
    _tack(_patch(canvas, 35, 0, 10, 9), swatches)
    if role == "horse_zombie":
        _coat(canvas, swatches, ((0, 54, 22, 10), (32, 54, 22, 10), (22, 32, 10, 22)))
        return
    # Restrict the cool bone bevel to the actual rib and leg silhouettes.
    for rect in ((0, 54, 64, 10), (48, 25, 16, 11)):
        bone = _patch(canvas, *rect)
        x, _ = _coords(bone)
        relief = _grain(bone, swatches[2], .77) + 14*np.cos((x-.25)*np.pi)
        bone += relief[..., None] + (-6, -3, 1)


def _sniffer(canvas, swatches):
    # SnifferModel inflates a second, shorter box over the red body. Work
    # on the visible 25x40 moss cap and its four continuous hanging edges.
    for u, v, w, h in ((102, 0, 25, 40), (62, 40, 130, 24)):
        moss = _patch(canvas, u, v, w, h)
        x, y = _coords(moss)
        noise = _grain(moss, swatches[6])
        row = y/2.3 + .029*noise + .26*np.sin(.7*x)
        leaf = (x/2 + .5*np.floor(row) + .021*noise + .29*np.cos(.52*y)) % 1 - .5
        edge = row % 1 + abs(leaf)*.9
        shade = noise + np.where(edge > 1, -18, np.where(edge > .81, 12, 0))
        moss += shade[..., None] * (.58, 1, .76)
        # Small sprigs on the cap and each flank, clear of the ragged hem.
        sprigs = ((4, 7), (18, 15), (8, 23), (20, 34)) if v == 0 else (
            (7, 11), (17, 6), (31, 13), (58, 8), (73, 12), (88, 7), (101, 11), (119, 9))
        for sx, sy in sprigs:
            dx, dy = x-sx, y-sy
            moss[(abs(dx+.28*dy) < .19) & (dy > 0) & (dy < 2)] = (96, 158, 72)
            moss[abs(dx) + abs(dy) < .73] = (184, 124, 39)
            moss[abs(dx+.18) + abs(dy+.18) < .43] = (244, 195, 82)
    # Five rows of shaggy coat hang below the outer box.
    _coat(canvas, swatches, ((62, 132, 130, 5),))


def _snow(canvas, swatches):
    # SnowGolemHeadLayer can remove the pumpkin. Never paint into the face.
    # The scarf wraps the 10-cube below it, leaving coal buttons exposed.
    for rect in ((0, 26, 40, 10), (0, 48, 48, 12)):
        snow = _patch(canvas, *rect)
        pure = snow[..., 0] > 200
        frost = _grain(snow, swatches[7], .54) - 3
        snow[pure] += frost[pure, None] * (1.2, .82, .48)
    neck = _patch(canvas, 0, 26, 40, 10)
    x, y = _coords(neck)
    scarf = ((y < 2) | ((x > 10.5) & (x < 13.5) & (y < 7))) & (neck[..., 0] > 200)
    thread = _grain(neck, swatches[7], .65) + np.where((x+y) % 1 < .3, -12, 6)
    neck[scarf] = (35, 98, 98) + thread[scarf, None]
    neck[scarf & ((abs(y-1.3) < .25) | (abs(y-6) < .35))] = (211, 128, 58)


def _silverfish(canvas, swatches):
    # SilverfishModel segment UVs, skipping the face at (0,0). The three
    # taller outer plates move independently of the underlying segments.
    for u, v, w, h, d in ((0, 4, 4, 3, 2), (0, 9, 6, 4, 3), (0, 16, 3, 3, 3),
                          (0, 22, 2, 2, 3), (11, 0, 2, 1, 2), (13, 4, 1, 1, 2),
                          (20, 0, 10, 8, 3), (20, 11, 6, 4, 3), (20, 18, 6, 5, 2)):
        for rect in ((u+d, v, w, d), (u, v+d, 2*(w+d), h)):
            segment = _patch(canvas, *rect)
            _, y = _coords(segment)
            edge = np.minimum(y, rect[3]-y)
            grain = _grain(segment, swatches[2], .84)
            relief = grain + np.where(edge < .3, -24, np.where(edge < .6, 22, 0))
            segment += relief[..., None] + (-5, 1, 6)


def _spider(canvas, role, swatches):
    # Both renderers share SpiderModel and the separate emissive eye layer.
    # The abdomen's top is (12,12) and the rump faces out at (34,24).
    hue = (18, 45, 45) if role == "cave_spider" else (49, 31, 20)
    for u, v, w, h in ((12, 12, 10, 12), (34, 24, 10, 8)):
        shell = _patch(canvas, u, v, w, h)
        x, y = _coords(shell)
        dx = abs(x-5)
        chevron = (y-.57*dx) % 3
        shell += _grain(shell, swatches[3], .65)[..., None]
        shell[(chevron < .85) & (dx < 4)] += hue
        shell[(chevron > 2.5) & (dx < 4)] -= 11
    # Eight legs reuse a single long strip and the same pair of joint bands.
    leg = _patch(canvas, 18, 2, 36, 2)
    x, _ = _coords(leg)
    leg[abs(abs(x % 18-10)-5) < .48] += np.array(hue)*.63


def render(row, data, meta, swatches):
    name = row["Texture"]
    if ((row["Namespace"], name) not in SUPPORTED or meta is not None
            or row.get("Animated", "False") != "False"):
        return None, "unreviewed overland layer"
    size, signature = _LAYOUT[name]
    with Image.open(BytesIO(data), formats=["PNG"]) as image:
        if image.size != size or image.is_animated:
            return None, "changed overland layout"
        source = image.convert("RGBA")
    if not digest(source.tobytes()).startswith(signature):
        return None, "changed overland artwork"
    guide = source.resize((size[0]*4, size[1]*4), Image.Resampling.NEAREST)
    original = np.asarray(guide)
    canvas = original[..., :3].astype(float)
    role = name.rsplit("/", 1)[1]
    if role.startswith("horse_"):
        _horse(canvas, role, swatches)
    elif role.endswith("spider"):
        _spider(canvas, role, swatches)
    elif role == "polarbear":
        _coat(canvas, swatches, ((0, 30, 50, 14), (39, 10, 44, 12)), polar=True)
    else:
        painter = {"allay": _allay, "armadillo": _armadillo, "bat": _bat, "camel": _camel,
                   "silverfish": _silverfish, "sniffer": _sniffer, "snow_golem": _snow}
        painter[role](canvas, swatches)
    keep = original[..., 3] != 255
    canvas[keep] = original[keep, :3]
    master = Image.fromarray(np.clip(canvas, 0, 255).round().astype(np.uint8))
    outputs = {}
    for tier in (16, 32, 64):
        target = size[0]*tier//16, size[1]*tier//16
        art = master.resize(target, Image.Resampling.BOX)
        art.putalpha(source.getchannel("A").resize(target, Image.Resampling.NEAREST))
        outputs[tier] = png(art)
    return outputs, "fitted overland"
