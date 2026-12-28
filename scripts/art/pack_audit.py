"""A built pack's coverage audit (#504, Dec 26; Lumina's routine-audit request, issue comment 8081566543).

Three questions, each answered from the finished pack rather than from the build's own counts:

1. Which PNGs the clean-up (copper_canvas.blacken_clear) and the magenta scan (copper_canvas.unmagenta_pack and the
   `magenta` report) never looked at, grouped by why. Both can skip a file silently: the magenta scan needs the
   game's original (Sources.has), and the font sheets are written after both. Each skipped file is then checked
   directly: colour under clear texels, and guide magenta judged without a game original.
2. Whether every interface target the pack means to replace in another mod is in the ZIP, and whether the game's
   original was indexed (a target whose mod isn't installed is expected to be missing).
3. Painted masters with no game texture to replace, left to the game unless someone looks.

`copper_canvas.py audit PACK [--zip ZIP] [--json OUT]` wires these to the pack's own tables.
"""
import zipfile
from collections import defaultdict
from pathlib import Path

import numpy as np
from PIL import Image

ALPHA_MODES = ("RGBA", "LA", "PA")


def resource_of(path, root):
    """The resource name of a pack PNG (assets/NS/textures/PATH.png -> NS:PATH), or None for one outside textures/."""
    namespace, sep, rest = Path(path).relative_to(Path(root) / "assets").as_posix().partition("/textures/")
    return f"{namespace}:{rest[:-4]}" if sep else None


def hidden_colour(image):
    """How many fully clear texels carry colour (what blacken_clear zeroes)."""
    if image.mode not in ALPHA_MODES and "transparency" not in image.info:
        return 0
    rgba = np.asarray(image.convert("RGBA"))
    return int(((rgba[..., 3] == 0) & rgba[..., :3].any(axis=-1)).sum())


def bare_magenta(image):
    """Texels that read as the painting guide's magenta with no game original to compare against: visible, red and
    blue both high and green low (the guide's #FF00FF as resizing leaves it). Stricter than guides.guide_pink, which
    is only fair where the game's own art has no pinks."""
    rgba = np.asarray(image.convert("RGBA")).astype(int)
    r, g, b, a = rgba[..., 0], rgba[..., 1], rgba[..., 2], rgba[..., 3]
    return int(((a > 0) & (r >= 200) & (b >= 200) & (g <= 80)).sum())


def skip_reasons(root, has, keep=(), overlays=(), late=()):
    """Every PNG of the pack at ROOT with the passes that skipped it and why.

    HAS(resource): whether the game's original is indexed. KEEP: resources opted out of the magenta scan
    (MAGENTA_KEEP); OVERLAYS: grey overlays the game tints (GREY_OVERLAYS), also left out of it; LATE: path prefixes
    (relative to ROOT, '/'-separated) written after both passes, such as the font sheets.

    Returns {"cleanup": {reason: [resource, ...]}, "magenta": {reason: [...]}, "checked": {resource: {"hidden": n,
    "magenta": n}}, "total": n}: CHECKED holds the direct check of every file either pass skipped."""
    root = Path(root)
    cleanup, magenta, checked = defaultdict(list), defaultdict(list), {}
    paths = sorted((root / "assets").rglob("*.png"))
    for path in paths:
        resource = resource_of(path, root) or path.relative_to(root).as_posix()
        relative = path.relative_to(root).as_posix()
        written_late = any(relative.startswith(prefix) for prefix in late)
        with Image.open(path) as image:
            image.load()
            alpha = image.mode in ALPHA_MODES or "transparency" in image.info
            skipped = False
            if written_late:
                cleanup["written after the clean-up"].append(resource)
                skipped = True
            elif not alpha:
                cleanup["opaque (no alpha channel, so nothing to clear)"].append(resource)
            if written_late:
                magenta["written after the magenta scan"].append(resource)
                skipped = True
            elif resource in keep:
                magenta["opted out (MAGENTA_KEEP)"].append(resource)
                skipped = True
            elif resource in overlays:
                magenta["grey overlay the game tints (GREY_OVERLAYS)"].append(resource)
                skipped = True
            elif not has(resource):
                namespace = resource.split(":", 1)[0]
                reason = ("the pack's own texture (no game original)" if namespace == "copper_canvas"
                          else "no indexed game original")
                magenta[reason].append(resource)
                skipped = True
            if skipped:
                checked[resource] = {"hidden": hidden_colour(image), "magenta": bare_magenta(image)}
    return {"cleanup": dict(cleanup), "magenta": dict(magenta), "checked": checked, "total": len(paths)}


def target_coverage(targets, entries, has):
    """Each intended target against the ZIP: TARGETS maps a resource (NS:PATH, a texture) or an assets/ path (a
    non-texture file) to the mod or group it belongs to; ENTRIES is the ZIP's names. Returns {group: {"present": n,
    "missing": [{"target", "indexed"}]}}; INDEXED is whether the game's original is there to replace (None for a
    file Sources doesn't index, such as a theme)."""
    entries = set(entries)
    report = defaultdict(lambda: {"present": 0, "missing": []})
    for target, group in targets.items():
        if target.startswith("assets/"):
            entry, indexed = target, None
        else:
            namespace, path = target.split(":", 1)
            entry, indexed = f"assets/{namespace}/textures/{path}.png", has(target)
        if entry in entries:
            report[group]["present"] += 1
        else:
            report[group]["missing"].append({"target": target, "indexed": indexed})
    return dict(report)


def originals_not_replaced(prefix, index, entries):
    """Game or mod originals under PREFIX (an assets/ path such as assets/coppermine/textures/gui/sprites/station/)
    that the ZIP doesn't replace: the files of a kit the pack means to cover whole."""
    entries = set(entries)
    return sorted(e for e in index if e.startswith(prefix) and e.endswith(".png") and e not in entries)


def unmatched_masters(masters, has, animated=lambda resource: False):
    """Painted masters with nothing to replace: MASTERS is (resource, kind) pairs. Returns {"no game texture":
    [...], "animated (keeps the game's frames)": [...]}, the second expected."""
    found = defaultdict(list)
    for resource, kind in masters:
        if not has(resource):
            found["no game texture"].append(resource if not kind else f"{resource} ({kind})")
        elif animated(resource):
            found["animated (keeps the game's frames)"].append(resource)
    return dict(found)


def zip_entries(path):
    with zipfile.ZipFile(path) as archive:
        return archive.namelist()


def markdown(report, limit=12):
    """The audit as Markdown, grouped by reason, each list cut at LIMIT names."""
    def names(items):
        shown = ", ".join(f"`{item}`" for item in items[:limit])
        return shown + (f" and {len(items) - limit} more" if len(items) > limit else "")

    lines = [f"**{report['skips']['total']} PNGs in the pack.**", "", "**Skipped by the clean-up**"]
    for reason, items in sorted(report["skips"]["cleanup"].items()):
        lines.append(f"- {reason}: {len(items)}. {names(items)}")
    lines += ["", "**Skipped by the magenta scan**"]
    for reason, items in sorted(report["skips"]["magenta"].items()):
        lines.append(f"- {reason}: {len(items)}. {names(items)}")
    checked = report["skips"]["checked"]
    dirty = {r: c for r, c in checked.items() if c["hidden"] or c["magenta"]}
    lines += ["", f"**Direct check of the {len(checked)} skipped files:** "
              + ("nothing found." if not dirty else
                 "; ".join(f"`{r}` {c['hidden']} hidden, {c['magenta']} magenta" for r, c in sorted(dirty.items())))]
    lines += ["", "**Mod interface targets in the ZIP**", "", "| Mod | In the ZIP | Missing |", "|---|---|---|"]
    for group, row in sorted(report["targets"].items()):
        missing = row["missing"]
        text = "none" if not missing else ", ".join(
            f"`{m['target']}` ({'original indexed' if m['indexed'] else 'no original' if m['indexed'] is False else 'not indexed'})"
            for m in missing[:limit]) + (f" and {len(missing) - limit} more" if len(missing) > limit else "")
        lines.append(f"| {group} | {row['present']} | {text} |")
    for group, items in sorted(report.get("kits", {}).items()):
        lines += ["", f"**{group}: originals the pack doesn't replace:** " + (names(items) if items else "none")]
    lines += ["", "**Painted masters with nothing to replace**"]
    if not report["masters"]:
        lines.append("- none")
    for reason, items in sorted(report["masters"].items()):
        lines.append(f"- {reason}: {len(items)}. {names(items)}")
    return "\n".join(lines) + "\n"
