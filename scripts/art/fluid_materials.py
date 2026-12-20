"""Register painted ripples to the locked game's flowing and still fluid strips."""
from io import BytesIO
import json
import math

import numpy as np
from PIL import Image

from .texture_sheets import digest, png
from .wall_art import measured_box


# Width is in source pixels. Flow faces are two blocks wide, even on half-height falls.
LIQUIDS = {"minecraft:block/": ("lava", "water"),
           "create:fluid/": ("milk", "tea", "honey", "potion", "chocolate")}
PROFILES = {prefix + liquid + "_" + state: (liquid, state == "flow")
            for prefix, names in LIQUIDS.items() for liquid in names for state in ("still", "flow")}
CELLS = {v[0] for v in PROFILES.values()} | {"water_run", "lava_run"}


def _falling_glaze(liquid, flow):
    return flow and liquid in {"lava", "chocolate", "honey"}


def layout(name):
    liquid, flow = PROFILES[name]
    if liquid == "lava":
        return (32, 16) if flow else (16, 20)
    return (32, 32) if flow else (16, 1 if liquid == "honey" else 32)


def _unique(pairs):
    if len(dict(pairs)) != len(pairs):
        raise ValueError("Repeated fluid selection key")
    return dict(pairs)


def load(folder):
    """Optional layer. The same selections, source masks and clock must survive a replay."""
    if folder is None:
        return {}
    raw = (folder / "sheet.png").read_bytes()
    recipe = (folder / "selection.json").read_bytes()
    detail = json.loads(recipe, object_pairs_hook=_unique)
    if (detail["sha256"] != digest(raw) or not detail.get("prompt")
            or detail["boxes"].keys() != CELLS or detail["sources"].keys() != PROFILES.keys()):
        raise ValueError("Changed or incomplete fluid sheet")
    cells, boxes = {}, []
    with Image.open(BytesIO(raw), formats=["PNG"]) as sheet:
        if sheet.is_animated:
            raise ValueError("Expected a static ripple atlas")
        unclaimed = np.array(sheet.convert("RGBA").getchannel("A"))
        for name, box in detail["boxes"].items():
            x, y, r, b = measured_box(box)
            if (r > sheet.width or b > sheet.height or r-x != b-y or r-x < 128
                    or any(x < x2 and r > x1 and y < y2 and b > y1 for x1, y1, x2, y2 in boxes)):
                raise ValueError(f"Invalid fluid bounds for {name}")
            boxes.append(box)
            tile = sheet.crop(box).convert("RGBA")
            alpha = np.asarray(tile)[:, :, 3]
            if max(alpha[[0, -1]].max(), alpha[:, [0, -1]].max()) > 5 or alpha.max() < 128:
                raise ValueError(f"Clipped or empty ripple for {name}")
            cells[name] = tile
            unclaimed[y:b, x:r] = 0
        if unclaimed.max() > 5:
            raise ValueError("Unclaimed painted detail outside ripple cells")
    return {key: (cells, hashes, dict(sheet=detail["sha256"], selection=digest(recipe)))
            for key, hashes in detail["sources"].items()}


def _marks(cells, liquid, flow):
    """LiquidBlockRenderer samples U/V 0..0.5 of each flow frame on vertical walls."""
    width = height = 64
    alternate = liquid + "_run" if liquid + "_run" in cells else liquid
    # Each stamp has a center in block units, width and height in 64x texels.
    positions = [(liquid, .27, .24, 44, 37), (alternate, .78, .70, 32, 24)]
    if flow:
        positions = [(alternate, .16, .55, 41, 27), (liquid, .67, .11, 43, 32)]
    if _falling_glaze(liquid, flow):
        # A single long dark stroke prints a regular ladder on broad falls.
        # Scatter smaller chips across the wall sample, alternating their sizes.
        positions = [(alternate, .11, .42, 18, 13), (liquid, .41, .12, 13, 12),
                     (liquid, .74, .33, 26, 17), (alternate, .51, .68, 21, 19),
                     (liquid, .94, .81, 16, 11)]
    canvas = Image.new("RGBA", (width, height))
    for name, x, y, w, h in positions:
        stamp = cells[name].resize((w, h), Image.Resampling.LANCZOS)
        left, top = round(x*64) - w//2, round(y*64) - h//2
        for dx in (-width, 0, width):
            for dy in (-height, 0, height):
                if -w < left+dx < width and -h < top+dy < height:
                    canvas.alpha_composite(stamp, dest=(left+dx, top+dy))
    if liquid in {"water", "potion"}:
        alpha = canvas.getchannel("A")
        canvas = canvas.convert("L").convert("RGBA")
        canvas.putalpha(alpha)
    return np.asarray(canvas.convert("RGBa"), dtype=np.float64) / 255


def _sample(field, x, y):
    """Bilinear UV sampling within one repeating frame, never across time."""
    h, w = field.shape[:2]
    u, v = np.floor(x).astype(int), np.floor(y).astype(int)
    dx, dy = (x-u)[..., None], (y-v)[..., None]
    a = field[v % h, u % w] * (1-dx) + field[v % h, (u+1) % w] * dx
    b = field[(v+1) % h, u % w] * (1-dx) + field[(v+1) % h, (u+1) % w] * dx
    return a * (1-dy) + b * dy


def _surface(base, marks, i, frames, liquid, flow):
    side = base.width * 4
    y, x = np.indices((side, side))
    # Preserve the locked strip's current. Refract the painted layer through
    # the moving surface so glints brighten and break up as each crest passes.
    source = np.asarray(base.convert("RGB"), dtype=float)
    rgb = _sample(source, (x+.5)/4-.5, (y+.5)/4-.5)
    light = rgb.mean(axis=2)
    relief = (light-light.mean()) / max(5, light.std())
    phase = math.tau * i / frames
    # Repeat only the new detail every block. Retain all four water quadrants,
    # which have small differences in the source luminance.
    u, v = (x % 64)*math.tau/64, (y % 64)*math.tau/64
    drift = 4*i if flow else 0
    if _falling_glaze(liquid, flow):
        # Advect the low-contrast carrier with the small chips. A wave fixed
        # to the wall would overpower their downward motion on flat faces.
        v = ((y-drift) % 64)*math.tau/64
    wave = np.sin(u + 2*v + phase) + .6*np.cos(2*u - v - phase)
    layer = _sample(marks, (x % 64) + 2.3*wave, (y % 64) - drift + 1.4*np.sin(3*u - v + phase) + relief)
    # Keep sharp, illustrated bands on the underlying moving field. Foam catches
    # light on the upper lip of a wave. Dark crust collects in the cooler troughs.
    slope = np.roll(relief, 1, axis=0) - np.roll(relief, -1, axis=0)
    level = np.clip(relief + .31*wave, -2, 2)
    rim = np.clip((slope-.35) * 1.6, 0, 1)
    shade = (np.round(level*2)*.5 - level)*7 + level*4 + rim*14
    if liquid == "lava":
        rgb += shade[..., None] * (.35, 1.6, .8)
    else:
        rgb += shade[..., None]
    gleam = .61 + .25*wave + (.16 if liquid != "lava" else -.23)*relief
    if _falling_glaze(liquid, flow):
        # Glaze catches on ridges, cooling lava collects in the troughs.
        # Keep the brushwork inside the moving wave instead of crossing it.
        crest = -relief if liquid == "lava" else relief
        gleam *= np.clip(.42 + .24*crest + .13*wave, .08, .82)
    gain = np.clip(gleam, .06, .94)[..., None]
    return rgb * (1 - layer[:, :, 3:] * gain) + layer[:, :, :3] * (255*gain)


def _check_clock(name, frames, meta):
    if frames == 1:
        return
    duration = {"minecraft:block/lava_flow": 3, "minecraft:block/lava_still": 2,
                "minecraft:block/water_still": 2, "create:fluid/chocolate_flow": 2,
                "create:fluid/honey_flow": 2}.get(name, 1)
    default = list(range(frames))
    sequence = default
    if name == "minecraft:block/lava_still":
        sequence = default + list(range(frames-2, 0, -1))
    info = json.loads(meta, object_pairs_hook=_unique)
    clock = info.get("animation") if isinstance(info, dict) else None
    if (not isinstance(clock, dict) or set(info) != {"animation"} or clock.keys() - {"frametime", "frames"}
            or type(clock.get("frametime", 1)) is not int or clock.get("frametime", 1) != duration
            or clock.get("frames", default) != sequence
            or any(type(i) is not int for i in clock.get("frames", default))):
        raise ValueError(f"Unsupported fluid playback for {name}")


def render(work, row, data, meta):
    cells, hashes, receipt = work
    name = row["Namespace"] + ":" + row["Texture"]
    liquid, flow = PROFILES[name]
    stride, frames = layout(name)
    if (hashes != [digest(data), digest(meta) if meta is not None else None]
            or row["SHA-256"] != hashes[0] or row["Animated"] != str(frames > 1)
            or (meta is not None) != (frames > 1)):
        raise ValueError(f"Fluid source or clock drift for {name}")
    _check_clock(name, frames, meta)
    with Image.open(BytesIO(data), formats=["PNG"]) as src:
        if src.is_animated or src.size != (stride, stride*frames):
            raise ValueError(f"Wrong fluid frame shape for {name}")
        source = src.convert("RGBA")
        if liquid in {"water", "potion"}:
            r, g, b, _ = source.split()
            if not r.tobytes() == g.tobytes() == b.tobytes():
                raise ValueError(f"Unexpected color in neutral fluid mask {name}")
    marks = _marks(cells, liquid, flow)
    painted = []
    for i in range(frames):
        base = source.crop((0, i*stride, stride, (i+1)*stride))
        color = _surface(base, marks, i, frames, liquid, flow)
        painted.append(np.clip(color, 0, 255).round().astype(np.uint8))
    master = Image.fromarray(np.concatenate(painted, axis=0))
    outputs = {}
    for size in (16, 32, 64):
        dims = stride*size//16, stride*frames*size//16
        # Integer box reduction never samples the neighboring frame. Tint alpha comes last.
        result = master.resize(dims, Image.Resampling.BOX)
        result.putalpha(source.getchannel("A").resize(dims, Image.Resampling.NEAREST))
        outputs[size] = png(result)
    return outputs, receipt
