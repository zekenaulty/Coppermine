"""Workshop finishes for 1.21.1 map paper, projectiles and XP icons."""
from io import BytesIO

import numpy as np
from PIL import Image

from .livestock_materials import _brush
from .texture_sheets import digest, png


# Decoded RGBA fingerprints. The generated map model gives only layer1
# (filled_map_markings) MAP_COLOR. Leave that separate tint mask inherited.
_LAYOUTS = {
    "item/filled_map": ((16, 16), "ce68bcd69cd9f529"),
    "entity/enderdragon/dragon_fireball": ((16, 16), "7a5237c9ee94d461"),
    "entity/llama/spit": ((64, 32), "35227e627c00e9e5"),
    "entity/shulker/spark": ((64, 32), "e870371eb95863e9"),
    "entity/projectiles/wind_charge": ((64, 32), "8e6dcafa752546a0"),
    "entity/experience_orb": ((64, 64), "cbd1988bdcdca668"),
}
SUPPORTED = frozenset(("minecraft", name) for name in _LAYOUTS)


def _grid(w, h):
    y, x = (np.indices((h*4, w*4)) + .5)/4
    return x, y


def _gleam(offset, width):
    return np.exp(-(offset/width)**2)


def _grain(cell, width, height):
    tile = _brush(cell)
    return tile[np.arange(height*4)[:, None] % tile.shape[0], np.arange(width*4) % tile.shape[1]]


def _paper(art, swatches):
    # Project the hand map's survey rule onto the isometric inventory paper.
    # Keep the registration area pale even below translucent route markings.
    x, y = _grid(16, 16)
    u = (6*(y-2) - 5.5*(x-10))/85.5
    v = (6*(x-10) + 9*(y-2))/85.5
    across, along = 10*np.minimum(u, 1-u), 8*np.minimum(v, 1-v)
    edge = np.minimum(across, along)
    paper = np.array([252, 231, 180]) + (6*_grain(swatches[7], 16, 16) + 5*np.cos(8*u))[..., None]
    brass = np.array([169, 111, 49]) + (17*_grain(swatches[1], 16, 16) + 18*(u-v))[..., None]
    cap = np.hypot(across-.55, along-.55)
    rule = (edge < .52) | ((edge < .92) & (np.maximum(across, along) % 1.7 < .3))
    art[:] = np.where(rule[..., None], brass, paper)
    art += (43*_gleam(edge-.51, .18) - 28*_gleam(edge-.15, .19) + 55*_gleam(cap, .25))[..., None]
    # Two route endpoints sit near the rule, including a partly tinted turn.
    art[28:36, 12:16] = paper[28:36, 12:16]
    art[40:44, 20:24] = paper[40:44, 20:24]


def _fireball(art, swatches):
    # Full camera-facing cutout. A pair of hot violet curls spins visually
    # around a white spark set in the cracked dark shell.
    x, y = _grid(16, 16)
    r = np.hypot(x-8, y-8)
    theta = np.arctan2(y-8, x-8)
    stone = _grain(swatches[8], 16, 16)
    heat = np.cos(2*theta + 1.52*r + .28*stone)
    flame = np.clip((heat+.28)*.89, 0, 1) * np.clip((5.55-r)*.75, 0, 1)
    shell = 77 - 10*r + 14*stone + 17*_gleam(r-4.8, .5)
    art[:] = np.array([28, 17, 28]) + shell[..., None]*(.93, .69, .84)
    art += flame[..., None]*(144, 47, 177)
    art += _gleam(r-1.65, .7)[..., None]*(79, 46, 115)
    art += _gleam(r, 1.02)[..., None]*(182, 189, 204)


def _cubes(art, swatches, spit):
    # LlamaSpitModel samples one 2x2 face set for all seven cubes.
    # ShulkerBulletModel interlocks three slabs and reuses them in the 1.5x
    # translucent halo. Keep the six broad face medallions concentric.
    boxes = [(0, 0, 2, 2, 2)] if spit else [(0, 0, 8, 8, 2), (0, 10, 2, 8, 8), (20, 0, 8, 2, 8)]
    metal = _grain(swatches[2 if spit else 1], 8, 8)
    for u, v, w, h, d in boxes:
        for left, top, width, height in (
            (u+d, v, w, d), (u+d+w, v, w, d), (u, v+d, d, h),
            (u+d, v+d, w, h), (u+d+w, v+d, d, h), (u+2*d+w, v+d, w, h),
        ):
            face = art[4*top:4*(top+height), 4*left:4*(left+width)]
            x, y = _grid(width, height)
            edge = np.minimum.reduce((x, width-x, y, height-y))
            grain = metal[:4*height, :4*width]
            if spit:
                shine = _gleam(np.hypot(x-.6, y-.57), .45)
                depth = 22*y + 21*_gleam(edge, .35) - 6*grain
                face[:] = (230, 255, 255) - depth[..., None]*(1.65, .52, .18) + shine[..., None]*57
            elif width == height:
                r = np.hypot(x-4, y-4)
                ring = 42*_gleam(r-2.89, .31) - 47*_gleam(r-2.46, .29)
                lens = _gleam(r, 1.28)
                face[:] = (198, 145, 96) + (ring + 12*grain + 24*np.cos(1.92*r))[..., None]
                face += lens[..., None]*(87, 101, 109)
                face += _gleam(edge-.46, .31)[..., None]*(40, 51, 52)
            else:
                face += (12*grain - 41*_gleam(edge, .26) + 22*_gleam(edge-.55, .22))[..., None]


def _wind(art, swatches):
    # WindChargeRenderer scrolls U at .03 turns per tick, so all columns
    # participate. An eight-texel wave preserves the native sixteen-texel
    # repeat (row 6 alternates). Both wind bands retain wrapped streaks.
    x, y = _grid(8, 8)
    wave = np.cos(x*np.pi/4 + 1.9*y)
    frost = 17*wave + 21*wave**5 + 6*_grain(swatches[2], 8, 8)
    art[:32] += np.tile(frost, (1, 8))[..., None]*(1.16, 1, .87)
    x = (np.arange(256)+.5)/4
    for y in (15, 16, 17, 18, 28, 29):
        band = art[4*y:4*(y+1)]
        gust = np.cos((x+2*y)*np.pi/8)
        lit = 24*gust + np.array([11, 20, 1, -18])[:, None]
        band += lit[..., None]*(1.34, 1.1, .65)


def _orbs(art, swatches):
    # ExperienceOrb.getIcon selects cells 0..10. The renderer modulates the
    # neutral shell per vertex. Preserve the colored cores and spare cells.
    x, y = _grid(16, 16)
    grain = _grain(swatches[2], 16, 16)
    for index, radius in enumerate((4, 5, 6, 6, 6, 7, 7, 7, 8, 8, 8)):
        v, u = divmod(index, 4)
        cell = art[64*v:64*(v+1), 64*u:64*(u+1)]
        neutral = cell[..., 0] == cell[..., 1]
        dx, dy = (x-8)/radius, (y-8)/radius
        r = np.hypot(dx, dy)
        lens = _gleam(np.hypot(dx+.4, dy+.45), .22)
        edge = 37*_gleam(r-.81, .065) - 25*_gleam(r-.7, .075)
        relief = edge + 72*lens - 16*(dx+dy) + 5*grain
        cell += np.where(neutral, relief, 0)[..., None]


def render(row, data, meta, swatches):
    name = row["Texture"]
    if (row["Namespace"], name) not in SUPPORTED or meta is not None or row.get("Animated", "False") != "False":
        return None, "unsupported signal layer"
    size, expected = _LAYOUTS[name]
    with Image.open(BytesIO(data), formats=["PNG"]) as image:
        if image.is_animated or image.size != size:
            return None, "changed signal layout"
        source = image.convert("RGBA")
    if not digest(source.tobytes()).startswith(expected):
        return None, "changed signal mask or markings"

    guide = np.asarray(source.resize((size[0]*4, size[1]*4), Image.Resampling.NEAREST))
    art = guide[..., :3].astype(float)
    if name == "item/filled_map":
        _paper(art, swatches)
    elif name == "entity/enderdragon/dragon_fireball":
        _fireball(art, swatches)
    elif name in ("entity/llama/spit", "entity/shulker/spark"):
        _cubes(art, swatches, name == "entity/llama/spit")
    elif name == "entity/projectiles/wind_charge":
        _wind(art, swatches)
    else:
        _orbs(art, swatches)
    hidden = guide[..., 3] == 0
    art[hidden] = guide[hidden, :3]
    master = Image.fromarray(art.clip(0, 255).round().astype(np.uint8))
    outputs = {}
    for tier in (16, 32, 64):
        dims = size[0]*tier//16, size[1]*tier//16
        sprite = master.resize(dims, Image.Resampling.BOX)
        sprite.putalpha(source.getchannel("A").resize(dims, Image.Resampling.NEAREST))
        outputs[tier] = png(sprite)
    return outputs, "fitted signal"
