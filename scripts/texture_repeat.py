"""Compare translated and optionally U-mirrored block faces in private tier archives."""
from argparse import ArgumentParser
from base64 import b64encode
from html import escape
from io import BytesIO
from pathlib import Path
from zipfile import BadZipFile, ZipFile

import numpy as np
from PIL import Image, ImageChops

from art.mod_sources import resource
from art.texture_sheets import digest, png
from block_textures import encode, read, save_import
from texture_tiers import CORE, EXTRA, PRIMARY


def repeat(source, cell=None, *, mirror_u=False):
    """Copy pixels exactly first. Any display filter samples one complete image."""
    side = source.width
    field = Image.new(source.mode, (3*side, 3*side))
    reflected = source.transpose(Image.Transpose.FLIP_LEFT_RIGHT) if mirror_u else source
    for dy in range(3):
        for dx in range(3):
            field.paste(reflected if (dx+dy) % 2 else source, (dx*side, dy*side))
    if cell and side != cell:
        field = field.resize((cell*3, cell*3), Image.Resampling.BICUBIC)
    return field


def rms(values):
    return round(float(np.sqrt(np.mean(values**2))), 3)


def shifted(image, axis):
    """Bring the join to the center on the requested axes without resampling."""
    if axis not in ("x", "y", "xy"):
        raise ValueError("Use x, y or xy for the offset")
    return ImageChops.offset(image, image.width//2 if "x" in axis else 0,
                             image.height//2 if "y" in axis else 0)


def motif(lines):
    """Strongest cyclic correlation between quarter and half a tile along this axis."""
    # Remove variation constant down the axis (e.g. straight vertical stripes on Y).
    centered = lines - lines.mean(axis=0)
    energy = np.abs(np.fft.rfft(centered, axis=0))**2
    correlation = np.fft.irfft(energy.sum(axis=(1, 2)), n=len(lines))
    if correlation[0] <= 1e-8:
        return None
    lo, hi = len(lines)//4, len(lines)//2
    lag = lo + int(np.argmax(correlation[lo:hi+1]))
    return dict(lag=lag, correlation=round(float(correlation[lag]/correlation[0]), 4))


def join(previous, following):
    """One face boundary. Keep gradient discontinuity separate from color mismatch."""
    gap = following[0] - previous[-1]
    incoming = previous[-1] - previous[-2]
    outgoing = following[1] - following[0]
    # Tangential changes flag a broken furrow even if mean edge colors agree.
    return dict(edge=rms(gap), tangent=rms(np.diff(gap, axis=0)),
                bend=rms(np.stack((gap-incoming, outgoing-gap))),
                corners=rms(gap[[0, -1]]))


def signals(rgb, *, mirror_u=False):
    """For X compare columns, for Y compare rows. RGB values are signed floats."""
    rgb = np.asarray(rgb, dtype=float)
    result = dict(diagonal_corners=rms(rgb[0, [0, -1]] - rgb[-1, [-1, 0]]))
    for key, axis in (("x", 1), ("y", 0)):
        lines = np.moveaxis(rgb, axis, 0)
        edge = lines[-1] - lines[0]
        step = np.diff(lines, axis=0)
        # Sample one Minecraft texel at each end, not a fixed width in HD pixels.
        width = len(lines)//16
        inside = np.sqrt(np.mean(step[width:-width]**2, axis=(1, 2)))
        mean = lines.mean(axis=1) @ [.2126, .7152, .0722]
        # A circular window avoids adding fake end bands. Retain raw profiles as well.
        smoothed = np.mean([np.roll(mean, i) for i in range(-width, width+1)], axis=0)
        result[key] = dict(edge_rms=rms(edge), worst=int(np.abs(edge).max()),
                           near_start=rms(step[:width]), near_end=rms(step[-width:]),
                           interior=round(float(np.median(inside)), 3),
                           band_span=round(float(np.ptp(smoothed)), 3),
                           profile=mean.round(3).tolist())
        metrics = result[key]
        metrics.update(first=rms(step[0]), last=rms(step[-1]),
                       translated=join(lines, lines), interior_bend=rms(np.diff(step, axis=0)),
                       motif=motif(lines))
        if mirror_u:
            other = np.moveaxis(rgb[:, ::-1], axis, 0)
            metrics["normal_to_mirror"] = join(lines, other)
            metrics["mirror_to_normal"] = join(other, lines)
    return result


def entry(name):
    ns, sep, texture = name.partition(":")
    if not sep or "/" in ns or texture.startswith("block/") or texture.endswith(".png"):
        raise ValueError(f"Expected namespace:short_block_name, got {name!r}")
    return f"assets/{resource(ns)}/textures/block/{resource(texture)}.png"


def read_tier(folder, names, tier):
    path = folder / PRIMARY.replace("64x", f"{tier}x")
    manifest = folder / "layer-manifest.json"
    if not manifest.is_file():
        manifest = folder / "coverage.json"
    receipt = read(manifest) if manifest.is_file() else None
    archive_hash = digest(path.read_bytes())
    if receipt is not None and receipt["tiers"][str(tier)]["sha256"] != archive_hash:
        raise ValueError(f"Archive no longer matches {manifest}")
    images = {}
    with ZipFile(path) as pack:
        if len(pack.namelist()) != len(pack.NameToInfo):
            raise ValueError(f"Duplicate archive entries in {path}")
        for name in names:
            key = entry(name)
            if key not in pack.NameToInfo or key + ".mcmeta" in pack.NameToInfo:
                raise ValueError(f"Missing or metadata-driven sprite {name} in {path}")
            data = pack.read(key)
            effective = tier
            if tier in EXTRA:
                if receipt is None:
                    raise ValueError("Larger repeat proofs need the tier manifest to identify fallbacks")
                paintings = receipt.get("painting_tiers", receipt["tiers"])[str(tier)]
                effective = paintings["sizes"].get(key, 64)
                if effective not in (tier, 64):
                    raise ValueError(f"Unknown effective resolution for {key}")
            with Image.open(BytesIO(data), formats=["PNG"]) as image:
                if (image.is_animated or image.size != (effective, effective)
                        or image.convert("RGBA").getchannel("A").getextrema() != (255, 255)):
                    raise ValueError(f"Expected an opaque static {tier}x block face for {name}")
                images[name] = (image.convert("RGB"), digest(data))
    return archive_hash, images


def panel(label, display, metrics, scale, offsets=False):
    def uri(image):
        return "data:image/png;base64," + b64encode(png(image)).decode("ascii")

    def line(axis, values):
        profile = values["profile"]
        # Compare all panels in a tier at the same scale, including sharp plate rims.
        center = np.mean(profile)
        points = " ".join(f"{i*250/(len(profile)-1):.1f},{32+(center-v)*scale:.1f}"
                          for i, v in enumerate(profile))
        return (f'<tr><th>{axis}</th>' + "".join(f'<td>{values[key]:.1f}</td>' for key in (
            "edge_rms", "worst", "near_start", "near_end", "interior", "band_span")) +
            f'</tr><tr><td colspan="7"><svg viewBox="0 0 250 64" preserveAspectRatio="none" aria-label="{axis} mean brightness">'
            '<path d="M0 32H250" stroke="#546267"/><polyline fill="none" stroke="#f5c581" '
            f'points="{points}"/></svg></td></tr>')

    field = repeat(display)
    views = ""
    if offsets:
        examples = "".join(f'<figure><img src="{uri(shifted(display, axis))}" alt="Centered {axis}">'
                           f'<figcaption>{axis.upper()}</figcaption></figure>' for axis in ("x", "y", "xy"))
        views = f'<details><summary>Center the original joins</summary><div class="offsets">{examples}</div></details>'
    rows = [f'<p>Opposite corner pairs · {metrics["diagonal_corners"]:.1f}</p>']
    mirror = ""
    if "normal_to_mirror" in metrics["x"]:
        alternate = repeat(display, mirror_u=True)
        mirror = ('<details open><summary>Alternating U reflection</summary>'
                  f'<div class="art"><img alt="Single" src="{uri(display)}">'
                  f'<img alt="Alternating U" src="{uri(alternate)}"></div></details>')
    for axis in ("x", "y"):
        signal = metrics[axis]
        pattern = signal["motif"]
        score = "flat" if pattern is None else f"{pattern['correlation']:.2f} at {pattern['lag']} px"
        rows.append(f'<p>{axis.upper()} · First / last step {signal["first"]:.1f} / {signal["last"]:.1f}'
                    f' · Inside bend {signal["interior_bend"]:.1f}<br>Offset correlation {score}</p>')
        for kind, title in (("translated", "Repeat"), ("normal_to_mirror", "Normal → mirror"),
                            ("mirror_to_normal", "Mirror → normal")):
            if kind in signal:
                values = signal[kind]
                rows.append(f'<div>{title} · ' + " / ".join(f"{values[k]:.1f}" for k in
                            ("edge", "tangent", "bend", "corners")) + "</div>")
    detail = ('<details><summary>Edge / tangent / bend / corners</summary>' + "".join(rows) + '</details>')
    return (f'<section><h3>{label}</h3><div class="art">'
            f'<img alt="Single" src="{uri(display)}">'
            f'<img alt="Whole 3 by 3" src="{uri(field)}"></div>'
            '<details><summary>Whole field filtered to 24 px per tile</summary>'
            f'<img alt="Filtered 3 by 3" src="{uri(repeat(display, 24))}"></details>'
            '<table><tr><th>Axis</th><th>Edge</th><th>Max</th><th>Near 1</th><th>Near 2</th>'
            '<th>Inside</th><th>Band</th></tr>' + line("X", metrics["x"]) +
            line("Y", metrics["y"]) + '</table>' + detail + views + mirror + '</section>')


_PAGE = """<!doctype html><meta charset="utf-8"><title>Copperline · Repeat proofs</title>
<style>
body{margin:2vw;background:#132127;color:#e6eeed;font:15px system-ui}
h1,h2,h3,a{color:#ffcf93;font-weight:550}h2,h3{margin:10px 0}a{margin-right:1em}
p{max-width:90ch;line-height:1.5}nav{display:flex;flex-wrap:wrap;gap:8px}
article{display:flex;flex-wrap:wrap;gap:14px;margin-bottom:32px}
section{padding:12px;background:#1f343a;border-radius:6px}
table{width:100%;text-align:right;font-size:13px;font-variant-numeric:tabular-nums}
th{text-align:right;color:#a8cecb}svg{width:100%;height:55px;display:block}
.art{display:flex;align-items:center;gap:12px}img{image-rendering:pixelated;display:block}
.art img{width:128px;cursor:zoom-out}.art img+img{width:384px}
@media(max-width:1740px){.art img{width:64px}.art img+img{width:192px}}
.offsets{display:flex;gap:4px}.offsets figure{margin:0;text-align:center;flex:1}
.offsets img{width:100%;max-width:128px;margin:auto;cursor:zoom-in}
.art img.native,.offsets img.native{width:auto;max-width:none;flex:none;cursor:zoom-out}
details{margin:12px 0;color:#a8cecb;cursor:pointer}
</style>
<h1>Block face repeats</h1>
<p>Each single and 3 × 3 field uses the same scale and orientation. The filter check resizes
the complete mosaic once. Click a tile, field or centered join to toggle native resolution.</p>
<p>X compares columns, Y compares rows. Edge is the RGB RMS jump across the join.
Max is the worst channel jump. Near 1 and 2 sample interior gradients within one base texel
of each boundary. Inside is the median interior step. Band is the range of smoothed mean brightness
across the tile. Traces show unsmoothed means relative to their own average, with matching scales within each tier.</p>
<p>First and last show individual steps. Tangent measures changes in the edge gap along the join.
Bend compares the gap to slopes on both sides. Corners sample both endpoints. Offset correlation
tests quarter to half a tile for strong motifs. A reflected neighbor reverses U before placement.
Alternating reflections are a stress test. World placement varies.</p>
<p>Difference shows absolute changes amplified fourfold. Its numbers use unamplified signed changes.
Use the joins as evidence alongside the repeats. Intentional joints and metal rims may score high.
<a href="report.json">Measurements</a></p>
<script>document.addEventListener('click',e=>{
 if(e.target.matches('.art img,.offsets img'))e.target.classList.toggle('native')
})</script>"""


def compare(names, out, *, before=None, after=None, mirror_u=(), tiers=CORE, offsets=False):
    if not set(mirror_u).issubset(names):
        raise ValueError("Select mirrored names from the repeat list")
    if not tiers or len(set(tiers)) != len(tiers) or not set(tiers).issubset(CORE + EXTRA):
        raise ValueError("Choose distinct supported tiers")
    folders = {k: v for k, v in (("before", before), ("after", after)) if v is not None}
    if not folders or not names or len(names) != len(set(names)):
        raise ValueError("Select one or two pack folders and distinct block names")
    if any(out.resolve().is_relative_to(p.resolve()) for p in folders.values()):
        raise ValueError("Choose an output directory outside the input packs")
    report = dict(diagnostics=2, tiers=list(tiers), mirror_u=sorted(set(mirror_u)), offsets=offsets,
                  archives={}, sprites={n: {} for n in names})
    sections = {n: [] for n in names}
    for tier in tiers:
        packs = {}
        for key, folder in folders.items():
            sha, packs[key] = read_tier(folder, names, tier)
            report["archives"].setdefault(key, {})[str(tier)] = sha
        for name in names:
            record = report["sprites"][name][str(tier)] = {}
            cards = []
            for label, images in packs.items():
                image, sha = images[name]
                stats = signals(image, mirror_u=name in mirror_u)
                record[label] = dict(sha256=sha, pixels=image.width, **stats)
                cards.append((f"{label.capitalize()} · {image.width} px", image, stats))
            if len(packs) == 2 and len({card[1].size for card in cards}) == 1:
                a, b = packs["before"][name][0], packs["after"][name][0]
                delta = np.asarray(b, dtype=float) - np.asarray(a, dtype=float)
                stats = signals(delta)
                record["difference"] = dict(rms=rms(delta), worst=int(np.abs(delta).max()), **stats)
                highlight = ImageChops.difference(a, b).point(lambda v: min(255, v*4))
                cards.append((f'Difference ×4 · RMS {rms(delta):.1f}', highlight, stats))
            profiles = [np.array(stats[axis]["profile"]) for _, _, stats in cards for axis in ("x", "y")]
            extent = max(float(np.max(np.abs(p - p.mean()))) for p in profiles)
            scale = 30/max(60, extent)
            cards = [panel(*card, scale, offsets=offsets) for card in cards]
            sections[name].append(f'<h2>{escape(name)} · {tier}×</h2><article>{"".join(cards)}</article>')
    nav = "".join(f'<a href="#n{i}">{escape(n)}</a>' for i, n in enumerate(names))
    source = " · ".join(f"{k.capitalize()} {escape(p.name)}" for k, p in folders.items())
    body = "".join(f'<div id="n{i}">{"".join(sections[n])}<a href="#">Back to top</a></div>'
                   for i, n in enumerate(names))
    page = _PAGE + f"<p>{source}</p><nav>{nav}</nav>" + body
    save_import({out / "index.html": page.encode("utf-8"), out / "report.json": encode(report)})
    return report


if __name__ == "__main__":
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("--before", type=Path, help="Reference folder with 16x, 32x and 64x ZIPs")
    parser.add_argument("--after", type=Path, help="Candidate folder with the same tiers")
    parser.add_argument("--names", nargs="+", required=True, help="Block names such as minecraft:oak_log")
    parser.add_argument("--offsets", action="store_true", help="Show lossless half-period X, Y and XY views")
    parser.add_argument("--mirror-u", nargs="+", default=(), help="Also alternate U on these selected faces")
    parser.add_argument("--tiers", nargs="+", type=int, default=CORE, choices=CORE + EXTRA)
    parser.add_argument("--out", type=Path, required=True, help="Separate directory for HTML and JSON")
    args = parser.parse_args()
    try:
        compare(args.names, args.out, before=args.before, after=args.after, mirror_u=args.mirror_u,
                tiers=args.tiers, offsets=args.offsets)
    except (OSError, ValueError, BadZipFile, KeyError) as error:
        raise SystemExit(str(error)) from None
    print(args.out / "index.html")
