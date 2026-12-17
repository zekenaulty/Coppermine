"""Register the generated sheets to Copperline's item layers, UV islands and animation frames."""
from __future__ import annotations

import json
import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageOps

from art.texture_sheets import digest


NEAREST = Image.Resampling.NEAREST
FILTER = Image.Resampling.LANCZOS


def cells(sheet, folder):
    job = folder / sheet.name
    rec = json.loads((job / "request.json").read_bytes())
    if rec["sources"] != sheet.sources or rec["grid"] != [sheet.columns, sheet.rows]:
        raise ValueError(f"Sheet layout changed: {job}")
    path = job / "raw.png"
    if digest(path.read_bytes()) != json.loads((job / "receipt.json").read_bytes())["sha256"]:
        raise ValueError(f"Sheet hash changed: {path}")
    with Image.open(path) as im:
        if im.width * sheet.rows != im.height * sheet.columns or im.width % sheet.columns:
            raise ValueError(f"Unexpected sheet aspect ratio: {path} {im.size}")
        side = im.width // sheet.columns
        for i in range(sheet.rows * sheet.columns):
            x, y = i % sheet.columns * side, i // sheet.columns * side
            yield im.crop((x, y, x+side, y+side)).convert("RGBA")


def icon(raw):
    # Keep the tiny rim teeth inside Minecraft's square thumbnail.
    canvas = Image.new("RGBA", (256, 256), "#10292c")
    subject = raw.resize((244, 244), FILTER)
    canvas.alpha_composite(subject, (6, 6))
    return canvas.convert("RGB")


def foreground(cell):
    """Remove key color and very low alpha residue before fitting a free-standing sprite."""
    data = np.array(cell)
    r, g, b, a = data.astype(np.int16).transpose(2, 0, 1)
    key = np.minimum(r, b)-g
    a = np.where((key > 105) & (r > 130) & (b > 130), 0, a)
    # Keep black ink outlines intact while removing any remaining reflected magenta.
    spill = np.maximum(0, key-32)
    data[:, :, 0] = np.maximum(0, r-spill)
    data[:, :, 2] = np.maximum(0, b-spill)
    data[:, :, 3] = np.clip((a-36)*1.45, 0, 255)
    fg = Image.fromarray(data)
    bounds = fg.getchannel("A").point(lambda v: 255 if v > 127 else 0).getbbox()
    if not bounds:
        raise ValueError("Generated sprite has no subject")
    return fg.crop(bounds)


def sprite(cell, original, plant=False):
    fg = foreground(cell)
    if plant:
        x0, y0, x1, y1 = original.getbbox()
        x0, y0, x1, y1 = [round(x * 64/original.width) for x in (x0, y0, x1, y1)]
        fitted = fg.resize((x1-x0, y1-y0), FILTER)
    else:
        # Retain inventory-relative scale, including the difference between nuggets and ingots.
        x0, y0, x1, y1 = original.getbbox()
        original_span = max(x1-x0, y1-y0) / original.width
        span = max(33, min(60, round(64*original_span + 3)))
        fitted = ImageOps.contain(fg, (span, span), method=FILTER)
        x0, y0 = (64-fitted.width)//2, (64-fitted.height)//2
    out = Image.new("RGBA", (64, 64))
    out.alpha_composite(fitted, (x0, y0))
    out.putalpha(out.getchannel("A").point(lambda x: 255 if x >= 105 else 0))
    if out.getbbox() is None:
        raise ValueError("Blank icon after fitting")
    return out


def materialize(source, size, swatches, *, neutral=False, atlas=False, ui=False):
    """Use the painted swatches as a detail layer. UVs, tints and cutouts stay source-locked."""
    base = source.resize(size, NEAREST)
    a = np.asarray(base)
    rgb = a[:, :, :3].astype(np.float32)
    r, g, b = rgb.transpose(2, 0, 1)
    lum = .28*r+.56*g+.16*b
    saturation = rgb.max(axis=2)-rgb.min(axis=2)
    # Swatches: copper, gold, silver, iron, wood, leather, teal, fabric, stone.
    idx = np.where(lum > 114, 2, 3)
    warm = (r > b+20) & (r > g+8)
    idx = np.where(warm, np.where(g > 0.73*r, 1, 0), idx)
    idx = np.where(warm & (lum < 92), 5, idx)
    idx = np.where((g > r+8) | (b > r+25), 6, idx)
    if ui:
        idx = np.where(warm & (lum > 140), 7, idx)
    yy, xx = np.indices(lum.shape)
    period = 112 if atlas or ui else 54
    detail = np.zeros_like(lum)
    for i in np.unique(idx):
        im = swatches[int(i)].convert("L").resize((period, period), FILTER)
        values = np.asarray(im).astype(np.float32)
        mask = idx == i
        detail[mask] = ((values[yy[mask] % period, xx[mask] % period]-values.mean())
                        / max(float(values.std()), 6))
    if not ui:
        rgb = (rgb-lum[:, :, None])*1.1 + ((lum-115)*1.06+115)[:, :, None]
    # A thin edge highlight stays on the brighter side of a material transition.
    edge = np.zeros_like(lum)
    if not atlas:
        for axis in (0, 1):
            d = np.diff(lum, axis=axis, prepend=np.take(lum,[0],axis=axis))
            edge += np.where(d > 18, 10, np.where(d < -18, -7, 0))
    strength = np.minimum(1, lum/62) * (3.5 if ui else 9 if atlas else 6)
    light = detail*strength + edge
    out = rgb + light[:, :, None]
    if neutral:
        out = np.repeat((lum+light)[:, :, None], 3, axis=2)
    elif atlas:
        # Do not introduce a tint in the renderer's white metal and dye channels.
        achromatic = saturation < 4
        out[achromatic] = (lum+light)[achromatic, None]
    result = Image.fromarray(np.clip(out, 0, 255).astype(np.uint8))
    result.putalpha(base.getchannel("A"))
    return result


def fitted_layers(cell, fixed, metal, swatches):
    # The game recombines the layers and dyes the metal. Never bake a dye into the fixed layer.
    union = Image.alpha_composite(fixed, metal).resize((64, 64), NEAREST)
    bounds = union.getbbox()
    x, y, right, bottom = bounds
    fg = foreground(cell).resize((right-x, bottom-y), FILTER)
    art = Image.new("RGBA", (64, 64))
    art.alpha_composite(fg, (x, y))
    registered = materialize(fixed, (64, 64), swatches)
    mask = ImageChops.multiply(registered.getchannel("A"), art.getchannel("A"))
    # Keep edge pixels and narrow exposed fittings aligned to their own UV masks.
    mask = mask.filter(ImageFilter.MinFilter(3)).point(lambda v: round(v*.80))
    painted = Image.composite(art.convert("RGB"), registered.convert("RGB"), mask)
    painted.putalpha(registered.getchannel("A"))
    return painted, materialize(metal, (64, 64), swatches, neutral=True)


def active_strip(name, art, source):
    """Reapply game motion to the edited panel so idle casing pixels never flicker."""
    frames = source.height // source.width
    out = Image.new("RGBA", (64, frames*64))
    arr = np.asarray(source.convert("RGB")).reshape((frames, 16, 16, 3)).astype(np.float32)
    for i in range(frames):
        if "flutes" in name or "quarry_roll" in name:
            axis = 0 if "roll" in name else 1
            direction = 1 if "west" in name else -1
            frame = Image.fromarray(np.roll(np.asarray(art), 4*i*direction, axis=axis))
        elif "millstone" in name:
            frame = art.copy()
            frame.paste(ImageChops.offset(art.crop((0, 12, 64, 48)), -4*i, 0), (0, 12))
        else:
            # Use the animated source regions as a moving light and color map in the inspection glass.
            delta = arr[i]-arr[0]
            delta = delta.repeat(4, 0).repeat(4, 1)
            a = np.array(art)
            a[:, :, :3] = np.clip(a[:, :, :3].astype(np.float32)+.87*delta, 0, 255)
            frame = Image.fromarray(a)
        out.paste(frame, (0, i*64))
    return out


def gui(source, swatches):
    panel = materialize(source, (1024, 1024), swatches, ui=True)
    draw = ImageDraw.Draw(panel)
    for x, y in [(10, 10), (693, 10), (10, 949), (693, 949)]:
        draw.ellipse((x-5, y-5, x+5, y+5), fill="#502b20")
        draw.ellipse((x-4, y-4, x+3, y+3), fill="#cd8744")
        draw.line((x-2, y-2, x+1, y-2), fill="#ffdfa0", width=2)
    # A broad copper arrow sits entirely within the original transfer gutter.
    draw.polygon([(310,137),(465,137),(465,121),(510,144),(465,167),(465,151),(310,151)],
                 fill="#603d2c")
    draw.polygon([(313,139),(469,139),(469,127),(503,143),(469,161),(469,148),(313,148)],
                 fill="#c9874b")
    draw.line([(314,140),(470,140),(470,128),(501,143)], fill="#ffda90", width=3)
    panel.putalpha(source.getchannel("A").resize(panel.size, NEAREST))
    return panel

