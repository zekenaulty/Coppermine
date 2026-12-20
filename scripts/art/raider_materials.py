"""Face-fitted raid gear and travelling robes for the Minecraft 1.21.1 models."""
from io import BytesIO

import numpy as np
from PIL import Image

from .furniture_materials import _coords, _grain, _patch
from .texture_sheets import digest, png


# Decoded RGBA SHA-256 prefixes distinguish identically shaped role/state masks.
_SKINS = {
    "evoker": ((64, 64), "874dd4006a30f818"),
    "evoker_fangs": ((64, 32), "23b0a49b2dc1c423"),
    "illusioner": ((64, 64), "168c6c012a45b650"),
    "pillager": ((64, 64), "9a5e4b1d014b5203"),
    "ravager": ((128, 128), "0ef72a5567f68b5b"),
    "vex": ((32, 32), "25f8aafc5ae5c0b5"),
    "vex_charging": ((32, 32), "a1ce765ede0fda87"),
    "vindicator": ((64, 64), "6702d2090c0b297b"),
    "wandering_trader": ((64, 64), "5acdccf9d9a4f3df"),
    "witch": ((64, 128), "0012193b985b2c94"),
}
_NAMES = {("entity/" if n in ("witch", "wandering_trader") else "entity/illager/") + n: n
          for n in _SKINS}
SUPPORTED = frozenset(("minecraft", name) for name in _NAMES)


def _cloth(panel, role, swatches):
    # Select the actual fabric. Retain exposed hands, collar, buttons, buckles,
    # original illusioner sequins, the witch's placket and trader's satchels.
    r, _, b = panel.transpose(2, 0, 1)
    fabric = {
        "evoker": r < 65, "illusioner": b-r > 65, "vindicator": r < 100,
        "witch": b > r, "wandering_trader": b-r > 31, "pillager": r-b > 10,
    }[role]
    x, y = _coords(panel)
    leather = role in ("vindicator", "pillager")
    shade = _grain(panel, swatches[5 if leather else 7], .7)
    # A diagonal twill on cloth, a basket weave on the short leather jackets.
    shade += np.where((x+y) % 1 < .35, 6, -2)
    if leather:
        shade[(x-y) % 2 < .3] -= 12
    panel[fabric] += shade[fabric, None]
    return x, y, fabric


def _robes(canvas, role, swatches):
    # IllagerModel, VillagerModel and WitchModel share this inflated 8x20x6
    # coat. A pillager only wears its bottom eight rows, exposing the tunic.
    coat = _patch(canvas, 0, 44, 28, 20)
    x, y, fabric = _cloth(coat, role, swatches)
    dx = abs(x-24)  # back centre, clear of the crossed arms and any held item
    if role == "evoker":
        # Gilt fork and a second interrupted braid along the hem.
        rune = (dx + abs(y-7) * .6 < 2.7) & (dx + abs(y-7) * .6 > 2.2)
        rune |= (dx < .25) & (y > 7) & (y < 14)
        rune |= (abs(y-10+dx) < .3) & (dx < 1.65)
        coat[fabric & (rune | (abs(y-17.5) < .3))] = (206, 163, 70)
        coat[fabric & (abs(y-16.5) < .3) & (x % 2 < .9)] = (137, 101, 52)
    elif role == "illusioner":
        star = np.sqrt(dx) + np.sqrt(abs(y-7))
        coat[fabric & (star < 2)] = (89, 152, 188)
        coat[fabric & (star < 1.45)] = (180, 223, 234)
        coat[fabric & (abs(y-17+abs(x % 4-2)) < .28)] = (85, 132, 196)
    elif role == "witch":
        # Trailing vines around the skirt. WitchModel replaces the ordinary
        # hood with four angled boxes. Keep the front jewel of hat2 intact.
        vine = y - 16 + .65*np.cos(x*np.pi/2)
        coat[fabric & (abs(vine) < .32)] = (153, 99, 172)
        coat[fabric & (abs(vine+1.1) + abs(x % 2-1) < .83)] = (93, 133, 70)
        band = _patch(canvas, 0, 83, 28, 4)
        bx, by = _coords(band)
        trim = abs(bx-10.5) > 2.5
        band[trim] += _grain(band, swatches[5], .65)[trim, None]
        band[trim & (abs(by-2) < .4)] = (132, 74, 42)
    elif role == "wandering_trader":
        # Chevron blanket edging directly above the original gold border.
        chevron = y-15.55 + .63*abs(x % 4-2)
        coat[fabric & (abs(chevron) < .38)] = (231, 164, 72)
        coat[fabric & (abs(chevron+.8) < .32)] = (46, 147, 149)
    elif role == "vindicator":
        # Cross-braced hauberk. The steel fasteners are original bright cells.
        brace = abs(dx - .62*abs(y-6))
        coat[fabric & (dx < 4) & (brace < .67)] += (38, 17, 7)
        coat[fabric & (dx < 4) & (brace < .22)] += (29, 22, 11)
    else:
        tunic = _patch(canvas, 16, 26, 28, 12)
        tx, ty, cloth = _cloth(tunic, role, swatches)
        strap = abs(abs(tx-24) - (3.5 - ty*.37))
        tunic[cloth & (tx > 20) & (strap < .71)] = (122, 63, 35)
        tunic[cloth & (tx > 20) & (strap < .25) & (ty % 1.5 < .6)] = (203, 144, 83)

    # Folded arms use (44,22) shoulders and (40,38) forearms. Casting,
    # aiming or swinging swaps in (40,46) arms. Keep the hands untouched.
    if role != "pillager":
        _cloth(_patch(canvas, 44, 26, 16, 8), role, swatches)
        if role != "wandering_trader":
            _cloth(_patch(canvas, 40, 42, 24, 4), role, swatches)
    if role not in ("witch", "wandering_trader"):
        _cloth(_patch(canvas, 40, 50, 16, 9), role, swatches)


def _ravager(canvas, swatches):
    # RavagerModel uses mirrored pairs of 8x37x8 legs. Work only the existing
    # iron collars and saddle leather, clear of the chain, jaws and rider.
    for u in (64, 96):
        cuff = _patch(canvas, u, 35, 32, 6)
        x, y = _coords(cuff)
        cuff += _grain(cuff, swatches[2], 1.1)[..., None]
        cuff[(y < .4) | (y > 5.6)] -= 35
        stud = np.hypot(abs(x % 8-4)-2, y-3)
        cuff[stud < 1.05] = (43, 65, 65)
        cuff[stud < .70] = (187, 99, 53)
        cuff[(stud < .57) & (y < 3)] = (248, 182, 101)
    saddle = _patch(canvas, 0, 75, 68, 16)
    leather = saddle[..., 0]-saddle[..., 2] > 60
    saddle[leather] += _grain(saddle, swatches[5])[leather, None]


def _fangs(canvas, swatches):
    # EvokerFangsModel shares one jaw between both opposed halves. Keep every
    # light tooth intact and incise the emerging plinth on all four faces.
    base = _patch(canvas, 0, 10, 40, 12)
    x, y = _coords(base)
    base += _grain(base, swatches[8])[..., None]
    cut = abs(x % 10 - 5) + abs(y-4)*.7
    base[abs(cut-2.5) < .38] -= 30
    base[abs(cut-1.8) < .28] += (66, 45, 12)
    jaw = _patch(canvas, 40, 8, 24, 14)
    root = jaw[..., 0] < 120
    jaw[root] += _grain(jaw, swatches[8], 1.3)[root, None]


def _vex(canvas, swatches):
    # VexModel mirrors one zero-width membrane. Both states use the same
    # wings and sleeves. Preserve the complete head, torso and translucent tail.
    wing = _patch(canvas, 16, 22, 8, 5)
    x, y = _coords(wing)
    vein = (x + .7*y) % 2
    wing += _grain(wing, swatches[2], .7)[..., None]
    wing[vein < .51] -= (49, 32, 9)
    for v in (2, 8):
        arm = _patch(canvas, 23, v, 8, 4)
        arm += _grain(arm, swatches[2], .75)[..., None]
        arm[9:11] += (12, 27, 41)


def render(row, data, meta, swatches):
    name = row["Texture"]
    if ((row["Namespace"], name) not in SUPPORTED or meta is not None
            or row.get("Animated", "False") != "False"):
        return None, "unreviewed raid layer"
    role = _NAMES[name]
    size, signature = _SKINS[role]
    with Image.open(BytesIO(data), formats=["PNG"]) as image:
        if image.size != size or image.is_animated:
            return None, "changed raid layout"
        source = image.convert("RGBA")
    if not digest(source.tobytes()).startswith(signature):
        return None, "changed raid artwork"
    guide = source.resize((size[0]*4, size[1]*4), Image.Resampling.NEAREST)
    original = np.asarray(guide)
    canvas = original[..., :3].astype(float)
    if role == "ravager":
        _ravager(canvas, swatches)
    elif role == "evoker_fangs":
        _fangs(canvas, swatches)
    elif role in ("vex", "vex_charging"):
        _vex(canvas, swatches)
    else:
        _robes(canvas, role, swatches)
    keep = original[..., 3] != 255
    canvas[keep] = original[keep, :3]
    master = Image.fromarray(np.clip(canvas, 0, 255).round().astype(np.uint8))
    outputs = {}
    for tier in (16, 32, 64):
        target = size[0]*tier//16, size[1]*tier//16
        art = master.resize(target, Image.Resampling.BOX)
        art.putalpha(source.getchannel("A").resize(target, Image.Resampling.NEAREST))
        outputs[tier] = png(art)
    return outputs, "fitted raider"
