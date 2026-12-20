"""Register Workshop materials on the Minecraft 1.21.1 Nether creature rigs."""
from io import BytesIO

import numpy as np
from PIL import Image

from .furniture_materials import _coords, _grain, _patch
from .texture_sheets import digest, png


# SHA-256 prefixes over decoded RGBA. Masks alone cannot distinguish the
# attacking ghast or the shivering strider from their other renderer states.
_LAYOUT = {
    "entity/piglin/piglin": ((64, 64), "0ebdcaeb42ed2063"),
    "entity/piglin/piglin_brute": ((64, 64), "539737c998ac97a7"),
    "entity/piglin/zombified_piglin": ((64, 64), "0d5b6ab22ffad3cd"),
    "entity/hoglin/hoglin": ((128, 64), "50ee00fbef55be52"),
    "entity/hoglin/zoglin": ((128, 64), "c41b554fd287a7a7"),
    "entity/strider/strider": ((64, 128), "d9c933ca6e9dc83d"),
    "entity/strider/strider_cold": ((64, 128), "4ed66b047563c1cd"),
    "entity/strider/strider_saddle": ((64, 128), "834c7f685e82269b"),
    "entity/ghast/ghast": ((64, 32), "1a98f7ba0abab223"),
    "entity/ghast/ghast_shooting": ((64, 32), "57b2224ea00bdcff"),
    "entity/blaze": ((64, 32), "d06f1881278ba598"),
}
SUPPORTED = frozenset(("minecraft", name) for name in _LAYOUT)


def _piglin(canvas, role, swatches):
    # PiglinModel uses the wide PlayerModel limbs, with a replacement torso
    # at (16,16). Keep its gold buckle, ears, snout, tusks and held hands.
    if role == "zombified_piglin":
        # Moss and scraps of leather only. Leave the exposed bones unchanged.
        for u, v, w in ((16, 20, 24), (0, 20, 16), (16, 52, 16), (40, 20, 16), (32, 52, 16)):
            panel = _patch(canvas, u, v, w, 12)
            r, g, _ = panel.transpose(2, 0, 1)
            moss = g > r
            leather = np.isin(r, (91, 115, 132))
            x, y = _coords(panel)
            shade = _grain(panel, swatches[6]) + 10*np.sin(4*x-2*y)
            panel[moss] += shade[moss, None]
            panel[leather] += _grain(panel, swatches[5])[leather, None]
        return

    # Stitch the wrap above the belt, using the same base under the brute's
    # outer jacket. The two 8-wide torso faces start at U=20 and U=32.
    wrap = _patch(canvas, 16, 20, 24, 7)
    leather = np.isin(wrap[..., 0], (83, 107, 132, 162))
    x, y = _coords(wrap)
    wrap[leather] += _grain(wrap, swatches[5])[leather, None]
    # Follow one continuous strap from shoulder to hip and back up, with the
    # return stroke reversed and the two four-wide side sections level.
    drop = np.clip(np.minimum(x-4, 24-x), 0, 8)
    seam = abs(y - .68*drop - .55)
    wrap[leather & (seam < .83)] -= (29, 21, 14)
    wrap[leather & (seam < .47)] += (64, 31, 12)
    wrap[leather & (seam < .21) & (x % 1.5 < .7)] += (57, 51, 27)
    if role == "piglin_brute":
        # Jacket at (16,32), plus black iron bicep plates on the two base
        # arms. Both the broad gold bracer and the raised belt remain native.
        for rect in ((16, 40, 24, 8), (40, 20, 16, 5), (32, 52, 16, 5)):
            plate = _patch(canvas, *rect)
            steel = np.isin(plate[..., 0], (26, 35, 48))
            x, y = _coords(plate)
            plate[steel] += _grain(plate, swatches[3], .85)[steel, None]
            groove = (y-.55*abs(x % 4-2)) % 3
            plate[steel & (groove < .47)] -= 14
            plate[steel & (groove > 2.6)] += (43, 33, 17)


def _hoglin(canvas, role, swatches):
    # HoglinModel body (1,1), 16x14x26. The two long flank UVs run in
    # opposite directions. Taper the bristles back from the shoulder on each.
    for u in (1, 43):
        flank = _patch(canvas, u, 27, 26, 14)
        if u == 1:
            flank = flank[:, ::-1]
        x, y = _coords(flank)
        r, g, _ = flank.transpose(2, 0, 1)
        hide = r-g > (60 if role == "zoglin" else 30)
        grain = _grain(flank, swatches[5], .85)
        phase = (x - .45*y + grain*.018 + .28*np.sin(2*y)) % 2.75
        shade = grain + np.where(phase < .4, -17, np.where(phase < .8, 12, 0))
        # Three longer tufts breaking the light along the shoulder.
        shoulder = x - .39*y - 4
        tips = abs(shoulder - 2.75*np.round(shoulder/2.75))
        shade[(shoulder > -1) & (shoulder < 7) & (tips < .74-.073*y)] -= 23
        flank[hide] += shade[hide, None]
    # Part the coat away from the mane. Exclude its dark roots, along with
    # the pale ribs and exposed spine on the transformed animal.
    back = _patch(canvas, 27, 1, 16, 26)
    x, y = _coords(back)
    r, g, _ = back.transpose(2, 0, 1)
    hide = (r > 135) & (r-g > 60) & (abs(x-8) > 1)
    grain = _grain(back, swatches[5], .7)
    lock = (abs(x-8) + .35*y + grain*.02) % 2.75
    back[hide] += (grain + np.where(lock < .42, -14, 2))[hide, None]


def _strider(canvas, swatches):
    # StriderModel 16x14x16. Use identical bounded integer relief on the
    # warm red and cold mauve hides. Their RGB difference survives all tiers.
    # The face (16,16), legs, bristles and neutral patches stay untouched.
    for u, v, h in ((0, 16, 14), (32, 16, 14), (48, 16, 14), (16, 0, 16)):
        flank = _patch(canvas, u, v, 16, h)
        x, y = _coords(flank)
        r, g, _ = flank.transpose(2, 0, 1)
        hide = (r-g > 15) & (r < 200)
        grain = _grain(flank, swatches[8], .72)
        # Staggered ripples resembling cooling lava on the broad scales.
        ridge = (y + .43*np.cos(x*np.pi/2 + np.floor(y/3)*np.pi) + grain*.02) % 3
        shade = grain + np.where(ridge < .37, -17, np.where(ridge < .8, 13, 0))
        flank[hide] += np.clip(shade[hide, None], -22, 24).round()


def _saddle(canvas, swatches):
    # SaddleLayer renders a second StriderModel. Work inside the seat on
    # the top face only, leaving hanging stirrups and translucent edges alone.
    seat = _patch(canvas, 19, 3, 10, 10)
    x, y = _coords(seat)
    leather = (seat[..., 0] > 100) & (seat[..., 0] < 235)
    seat[leather] += _grain(seat, swatches[5])[leather, None]
    radius = np.hypot(x-5, y-5)
    seam = np.abs(radius-3.28)
    angle = np.arctan2(y-5, x-5)
    seat[leather & (seam < .56)] = (105, 44, 20)
    seat[leather & (seam < .25) & (np.cos(angle*16) > -.3)] = (241, 164, 76)
    stud = np.hypot(abs(x-5)-2.55, y-5)
    seat[leather & (stud < .65)] = (88, 40, 21)
    seat[leather & (stud < .41)] = (255, 197, 92)


def _ghast(canvas, swatches):
    # GhastModel shares one 2-wide tentacle strip among nine variable-length
    # boxes. Only the first eight rows are guaranteed to appear on every limb.
    limbs = _patch(canvas, 0, 2, 8, 8)
    x, y = _coords(limbs)
    limbs += (_grain(limbs, swatches[7], .32) - 11*(x % 2 < .5)*(y/8))[..., None]
    # Etch pale wisps into both sides and the rear. Keep the entire face,
    # including all 55 shooting-state changes, and the dark underside intact.
    for u in (0, 32, 48):
        veil = _patch(canvas, u, 16, 16, 16)
        x, y = _coords(veil)
        grain = _grain(veil, swatches[7], .45)
        drift = x + .5*np.sin(y*.78) + grain*.02
        distance = abs(drift % 4 - 2)
        tip = 10 + 3*np.sin(2*np.floor(drift/4))
        wisp = (distance < (tip-y)*.11) & (y > 2)
        veil += grain[..., None]
        veil[wisp] -= (27, 18, 9)
        veil[wisp & (distance < .21)] += (19, 18, 13)


def _blaze(canvas, swatches):
    # BlazeModel reuses (0,16) for all twelve rotating rods. BlazeRenderer
    # supplies block light 15. Leave the hot caps, highlights and face intact.
    rods = _patch(canvas, 0, 18, 8, 8)
    x, y = _coords(rods)
    metal = rods[..., 1] < 240
    shade = _grain(rods, swatches[1], .8) + 16*np.cos((x-.5)*np.pi)
    band = np.abs(abs(y-4)-2.15)
    shade[band < .48] -= 44
    shade[band < .23] += 91
    rods[metal] += shade[metal, None] * (1, .92, .36)


def render(row, data, meta, swatches):
    name = row["Texture"]
    if ((row["Namespace"], name) not in SUPPORTED or meta is not None
            or row.get("Animated", "False") != "False"):
        return None, "unreviewed Nether layer"
    size, signature = _LAYOUT[name]
    with Image.open(BytesIO(data), formats=["PNG"]) as image:
        if image.size != size or image.is_animated:
            return None, "changed Nether layout"
        source = image.convert("RGBA")
    if not digest(source.tobytes()).startswith(signature):
        return None, "changed Nether artwork"
    guide = source.resize((size[0]*4, size[1]*4), Image.Resampling.NEAREST)
    original = np.asarray(guide)
    canvas = original[..., :3].astype(float)
    role = name.rsplit("/", 1)[1]
    if name.startswith("entity/piglin/"):
        _piglin(canvas, role, swatches)
    elif name.startswith("entity/hoglin/"):
        _hoglin(canvas, role, swatches)
    elif role == "strider_saddle":
        _saddle(canvas, swatches)
    elif name.startswith("entity/strider/"):
        _strider(canvas, swatches)
    elif role == "blaze":
        _blaze(canvas, swatches)
    else:
        _ghast(canvas, swatches)
    keep = original[..., 3] != 255
    canvas[keep] = original[keep, :3]
    master = Image.fromarray(np.clip(canvas, 0, 255).round().astype(np.uint8))
    outputs = {}
    for tier in (16, 32, 64):
        target = size[0]*tier//16, size[1]*tier//16
        art = master.resize(target, Image.Resampling.BOX)
        art.putalpha(source.getchannel("A").resize(target, Image.Resampling.NEAREST))
        outputs[tier] = png(art)
    return outputs, "fitted nether"
