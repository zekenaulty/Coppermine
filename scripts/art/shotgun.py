"""Author the Clockwork Shotgun's pixel icons and native cuboid model parts.

The shotgun shares the flintlock's palette, cuboid atlas, chamber gear, hammer and
clockwork action; only its long body and its fittings are drawn here. Run with
stock Python 3 after flintlock.py (it reads that module's helpers).
"""
from __future__ import annotations

import argparse
import json
import tempfile
from pathlib import Path

import flintlock as f
import project_table
from project_table import Pixels

ASSETS = f.ASSETS
CORES = f.CORES
# Draw order as for the flintlock: trims under fittings, the moving parts on top.
PARTS = ("body", "mastery_3", "mastery_7", *(f"core_{m}" for m in CORES), "repair",
         "barrel", "action", "sight", "loader", "laser", "double",
         "gear", "cock_down", "cock_up", "broken")
# Parts whose geometry sits exactly where the pistol's does: the lock, its gear and hammer.
SHARED = ("action", "gear", "cock_down", "cock_up")
ITEMS = ("shotgun_double_barrel", "solar_coupler")


def project(x, y):
    # A long gun laid corner to corner: the butt low on the left, the muzzle high on the right.
    return 1.25*(x+3) + .3*y + .2, 35 - 1.65*y - .55*(x+3)


class Drawing(f.Drawing):
    def face(self, points, color):
        f.polygon(self.p, [project(*q) for q in points], color)

    def stroke(self, points, color, width=1):
        f.line(self.p, [project(*q) for q in points], color, width)


def shared_icon(name):
    # The flintlock draws these through its own module-level projection; borrow it for the shotgun's.
    original = f.project
    f.project = project
    try:
        return f.icon(name)
    finally:
        f.project = original


def icon(name):
    if name in SHARED:
        return shared_icon(name)
    d = Drawing()
    if name == "body":
        # Stock, butt plate and wrist.
        d.plate(-1.9, 7.0, 3.6, 8.6, f.WOOD)
        d.plate(-1.9, 5.5, 1.6, 7.0, f.WOOD)
        d.plate(1.55, 6.05, 3.2, 7.0, f.WOOD)
        d.stroke(((-1.7, 8.5), (3.4, 8.5)), f.WOOD_LIGHT)
        d.stroke(((-1.6, 5.7), (1.4, 5.7)), "5a3f30")
        d.plate(-2.45, 5.3, -1.9, 8.75, f.COPPER)
        d.stroke(((-2.4, 8.6), (-2.4, 5.4)), f.COPPER_LIGHT)
        # Receiver, forend and lock plate.
        d.plate(3.1, 7.2, 8.4, 8.8, f.WOOD)
        d.plate(8.4, 7.75, 12.8, 9.2, f.WOOD)
        d.stroke(((8.6, 9.1), (12.6, 9.1)), f.WOOD_LIGHT)
        d.plate(4.7, 8.35, 7.45, 10.45, f.STEEL_DARK)
        # The long barrel, its bands and muzzle.
        d.plate(6.7, 9.25, 18.15, 10.65, f.STEEL)
        d.stroke(((7.0, 10.6), (18.0, 10.6)), f.STEEL_LIGHT)
        d.stroke(((7.5, 9.3), (18.0, 9.3)), f.STEEL_DARK)
        for x in (9.0, 15.6):
            d.plate(x, 8.95, x+.5, 11.0, f.COPPER)
            d.stroke(((x, 10.9), (x+.45, 10.9)), f.COPPER_LIGHT)
        d.plate(18.1, 9.15, 18.55, 10.75, f.INK)
        # Trigger guard.
        d.stroke(((6.25, 7.7), (7.9, 7), (7.5, 5.9), (5.65, 5.85), (5.1, 6.65)), f.BRASS)
    elif name == "mastery_3":
        d.plate(-1.2, 7.6, 1.0, 7.9, f.BRASS)
        d.plate(12.9, 8.7, 15.5, 9.0, f.BRASS)
    elif name == "mastery_7":
        d.stroke(((.6, 6.3), (.9, 6.6), (1.2, 6.3), (.9, 6.0), (.6, 6.3)), f.BRASS_LIGHT)
        d.plate(9.0, 8.1, 12.0, 8.35, f.BRASS_LIGHT)
        d.stroke(((13.0, 10.05), (15.4, 10.05)), f.COPPER_LIGHT)
    elif name.startswith("core_"):
        base, light, _, dark = f.METALS[name.removeprefix("core_")]
        d.plate(-2.45, 5.3, -1.9, 8.75, base)
        d.stroke(((-2.4, 8.6), (-2.4, 5.4)), light)
        for x in (9.0, 15.6):
            d.plate(x, 8.95, x+.5, 11.0, base)
            d.stroke(((x, 10.9), (x+.45, 10.9)), light)
        d.stroke(((18.3, 9.15), (18.3, 10.75)), dark)
    elif name == "repair":
        base, light, _, dark = f.LEATHER
        d.plate(1.7, 6.9, 3.3, 8.75, base)
        d.stroke(((1.8, 8.65), (3.2, 8.65)), light)
        d.stroke(((1.8, 7.0), (3.2, 7.0)), dark)
        d.plate(2.2, 7.5, 2.8, 8.0, f.COPPER_LIGHT)
    elif name == "barrel":
        d.plate(9.8, 10.85, 15.3, 11.35, f.STEEL_DARK)
        d.stroke(((9.9, 11.3), (15.2, 11.3)), f.STEEL_LIGHT)
        for x in (9.7, 15.0):
            d.plate(x, 10.8, x+.4, 11.45, f.BRASS)
    elif name == "sight":
        d.plate(8.15, 11.0, 8.65, 11.75, f.BRASS_DARK)
        d.plate(7.25, 11.7, 10.4, 12.55, f.STEEL_DARK)
        d.stroke(((7.35, 12.5), (10.3, 12.5)), f.STEEL_LIGHT)
        d.plate(10.4, 11.75, 10.7, 12.5, f.TEAL)
        d.plate(17.5, 10.85, 17.8, 11.5, f.BRASS)
    elif name == "loader":
        d.plate(-1.0, 5.75, 1.4, 6.8, f.BRASS)
        d.stroke(((-.9, 6.7), (1.3, 6.7)), f.BRASS_LIGHT)
        for x in (-.6, .1, .8):
            d.plate(x, 5.95, x+.45, 6.6, f.COPPER)
    elif name == "laser":
        d.plate(15.5, 10.95, 17.3, 11.35, f.GLOW[0])
        d.stroke(((15.6, 11.3), (17.2, 11.3)), f.GLOW[1])
        d.plate(16.4, 9.05, 17.1, 10.85, f.LENS[0])
        d.stroke(((16.75, 9.3), (16.75, 10.6)), f.LENS[1])
    elif name == "double":
        d.plate(12.8, 7.85, 18.0, 9.0, f.STEEL)
        d.stroke(((13.0, 8.95), (17.9, 8.95)), f.STEEL_LIGHT)
        d.stroke(((13.0, 7.9), (17.9, 7.9)), f.STEEL_DARK)
        d.plate(17.95, 7.75, 18.4, 9.1, f.INK)
        d.plate(13.6, 7.7, 14.0, 9.05, f.BRASS)
    elif name == "broken":
        d.stroke(((12.0, 10.6), (12.3, 10.0), (12.0, 9.6), (12.35, 9.1)), f.INK)
        d.stroke(((.4, 8.4), (.7, 7.9), (.4, 7.4)), "3e2b27")
    else:
        raise ValueError(name)
    return f.outline(d.p) if name == "body" else d.p


def double_barrel_icon():
    p = Pixels(32, 32)
    # Two barrels, over and under, joined by brass bands.
    for dy, color, light in ((0, f.STEEL, f.STEEL_LIGHT), (5, f.STEEL_DARK, f.STEEL)):
        f.polygon(p, ((3, 20+dy), (22, 3+dy), (27, 7+dy), (8, 24+dy)), color)
        f.line(p, ((4, 20+dy), (22, 4+dy)), light)
    for x, y in ((8, 16), (19, 6)):
        f.polygon(p, ((x, y), (x+3, y-3), (x+8, y+5), (x+5, y+8)), f.BRASS)
        f.line(p, ((x, y), (x+3, y-3)), f.BRASS_LIGHT)
    f.polygon(p, ((22, 3), (27, 7), (27, 13), (22, 9)), f.INK)
    return f.outline(p)


def solar_coupler_icon():
    """The Work Belt's Solar Coupler: a lens set in a copper collar, fed by a pipe of hearth heat."""
    p = Pixels(32, 32)
    f.line(p, ((5, 27), (5, 20), (12, 20)), f.INK, 5)
    f.line(p, ((5, 27), (5, 20), (12, 20)), f.COPPER, 3)
    f.line(p, ((5, 26), (5, 20), (11, 20)), f.GLOW[0])
    p.box(2, 26, 8, 29, f.BRASS)
    p.box(2, 26, 8, 26, f.BRASS_LIGHT)
    f.disc(p, 19, 14, 10, f.BRASS_DARK)
    f.disc(p, 19, 14, 9, f.COPPER)
    f.disc(p, 18, 13, 7.5, f.COPPER_LIGHT)
    f.disc(p, 19, 14, 7, f.STEEL_DARK)
    f.disc(p, 19, 14, 6, f.GLOW[3])
    f.disc(p, 19, 14, 4.8, f.GLOW[0])
    f.disc(p, 18, 13, 2.6, f.GLOW[1])
    for x, y in ((11, 13), (26, 13), (18, 5), (18, 21)):
        p.box(x, y, x+1, y+1, f.BRASS_LIGHT)
    return f.outline(p)


def textures():
    for name in PARTS:
        icon(name).save(f"item/shotgun/{name}.png")
    double_barrel_icon().save("item/shotgun_double_barrel.png")
    solar_coupler_icon().save("item/solar_coupler.png")


box, both = f.box, f.both


def geometry(name):
    if name in SHARED:
        return f.geometry(name)
    p = []
    if name == "body":
        p += [box(-1.9, 7.0, 3.6, 8.6, 1.5, "wood"),
              box(-1.9, 5.5, 1.6, 7.0, 1.45, "wood"),
              box(1.55, 6.05, 3.2, 7.0, 1.4, "wood"),
              box(3.1, 5.6, 4.9, 8.4, 1.45, "wood", angle=-22.5),
              box(-2.45, 5.3, -1.9, 8.75, 1.65, "copper"),
              box(4.1, 7.2, 8.4, 8.8, 1.75, "wood"),
              box(4.7, 8.35, 7.45, 10.45, 2.35, "dark"),
              box(8.4, 7.75, 12.8, 9.2, 1.7, "wood"),
              box(6.7, 9.25, 18.15, 10.65, 1.6, "steel"),
              box(7.0, 10.65, 18.15, 10.9, 1.05, "steel"),
              box(7.0, 9.0, 18.15, 9.25, 1.05, "dark"),
              box(18.1, 9.15, 18.55, 10.75, 1.8, "steel"),
              box(18.551, 9.48, 18.58, 10.42, 1.0, "black"),
              box(9.0, 8.95, 9.5, 11.0, 1.95, "copper"),
              box(15.6, 8.95, 16.05, 11.0, 1.95, "copper"),
              box(6.15, 5.75, 7.5, 6.1, .55, "brass"),
              box(7.4, 5.9, 7.7, 7.55, .55, "brass", angle=-22.5),
              box(5.45, 5.9, 5.75, 7.15, .55, "brass", angle=22.5),
              box(5.95, 6.75, 6.22, 7.85, .4, "steel", angle=-22.5)]
        p += both([box(5.72, 9.07, 6.28, 9.63, .23, "steel", 6.35),
                   box(1.0, 7.55, 1.4, 7.95, .12, "copper", 7.17),
                   box(10.3, 8.2, 10.65, 8.55, .12, "copper", 7.07)])
    elif name == "mastery_3":
        p += [box(-1.2, 7.6, 1.0, 7.9, 1.53, "brass"),
              box(12.9, 8.7, 15.5, 9.0, 1.28, "brass")]
    elif name == "mastery_7":
        p += both([box(.6, 6.0, 1.2, 6.6, .09, "brass", 7.26, 45),
                   box(9.0, 8.1, 12.0, 8.35, .1, "brass", 7.12),
                   box(13.0, 9.95, 15.4, 10.15, .1, "copper", 7.17)])
    elif name.startswith("core_"):
        metal = name.removeprefix("core_")
        metal = "blued" if metal == "steel" else metal
        p += [box(-2.48, 5.27, -1.87, 8.78, 1.69, metal),
              box(8.98, 8.93, 9.52, 11.02, 1.99, metal),
              box(15.58, 8.93, 16.07, 11.02, 1.99, metal),
              box(18.07, 9.12, 18.53, 10.78, 1.84, metal)]
    elif name == "repair":
        p += [box(1.7, 6.9, 3.3, 8.75, 1.62, "leather")]
        p += both([box(2.2, 7.5, 2.8, 8.0, .1, "copper", 7.17)])
    elif name == "barrel":
        p += [box(9.8, 10.85, 15.3, 11.35, 1.25, "dark"),
              box(9.7, 10.8, 10.1, 11.45, 1.4, "brass"),
              box(15.0, 10.8, 15.4, 11.45, 1.4, "brass")]
    elif name == "sight":
        p += [box(8.15, 11.0, 8.65, 11.75, .7, "brass"),
              box(7.25, 11.7, 10.4, 12.55, 1.0, "dark"),
              box(7.25, 12.5, 10.4, 12.7, .6, "steel"),
              box(10.4, 11.72, 10.68, 12.54, 1.02, "brass"),
              box(10.681, 11.88, 10.7, 12.36, .6, "teal"),
              box(17.5, 10.85, 17.8, 11.5, .32, "brass")]
    elif name == "loader":
        p += [box(-1.0, 5.75, 1.4, 6.8, 1.6, "brass")]
        p += both([box(x, 5.95, x+.45, 6.6, .1, "copper", 7.17) for x in (-.6, .1, .8)])
    elif name == "laser":
        p += [box(15.5, 10.9, 17.3, 11.35, .7, "glow"),
              box(15.45, 10.85, 15.75, 11.42, .85, "brass"),
              box(17.05, 10.85, 17.35, 11.42, .85, "brass"),
              box(16.4, 9.05, 17.0, 10.85, 1.95, "lens")]
    elif name == "double":
        p += [box(8.6, 7.85, 18.0, 9.0, 1.25, "steel"),
              box(17.95, 7.75, 18.4, 9.1, 1.45, "steel"),
              box(18.401, 8.05, 18.43, 8.8, .8, "black"),
              box(13.6, 7.7, 14.0, 9.05, 1.5, "brass")]
    elif name == "broken":
        p += both([box(12.0, 9.6, 12.15, 10.55, .035, "black", 7.17, 22.5),
                   box(12.1, 9.1, 12.24, 9.7, .035, "black", 7.17, -22.5),
                   box(.4, 7.6, .53, 8.4, .035, "black", 7.22, 22.5)])
    else:
        raise ValueError(name)
    return p


def models():
    root = {"parent": "minecraft:item/handheld", "loader": "coppermine:clockwork_shotgun", "gui_light": "front",
            "textures": {"particle": "coppermine:item/shotgun/body"},
            "display": {
                "gui": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
                "firstperson_righthand": {"rotation": [0, 100, 0], "translation": [-1, 1.6, .6], "scale": [.8, .8, .8]},
                "firstperson_lefthand": {"rotation": [0, -100, 0], "translation": [-1, 1.6, .6], "scale": [.8, .8, .8]},
                "thirdperson_righthand": {"rotation": [0, -90, 0], "translation": [0, 1.5, 1.6], "scale": [.8, .8, .8]},
                "thirdperson_lefthand": {"rotation": [0, 90, 0], "translation": [0, 1.5, 1.6], "scale": [.8, .8, .8]},
                "ground": {"rotation": [0, 0, -20], "translation": [0, 2, 0], "scale": [.55, .55, .55]},
                "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [.8, .8, .8]}}}
    yield ASSETS/"models/item/clockwork_shotgun.json", root
    for name in PARTS:
        yield ASSETS/f"models/item/shotgun/{name}_gui.json", {
            "parent": "minecraft:item/generated", "gui_light": "front",
            "textures": {"layer0": f"coppermine:item/shotgun/{name}"}}
        yield ASSETS/f"models/item/shotgun/{name}_held.json", {
            "textures": {"particle": "coppermine:item/flintlock/atlas", "atlas": "coppermine:item/flintlock/atlas"},
            "elements": geometry(name)}
    for name in ITEMS:
        yield ASSETS/f"models/item/{name}.json", {
            "parent": "minecraft:item/generated", "textures": {"layer0": f"coppermine:item/{name}"}}


def write_models(check=False):
    stale = []
    for path, payload in models():
        content = json.dumps(payload, indent=2)+"\n"
        if not path.exists() or path.read_text() != content:
            stale.append(str(path.relative_to(ASSETS)))
            if not check:
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text(content)
    return stale


def check_textures():
    actual, old_root = project_table.ASSETS, project_table.ASSETS
    with tempfile.TemporaryDirectory(prefix="copperline-shotgun-art-") as temporary:
        try:
            project_table.ASSETS = Path(temporary)
            textures()
            return [str(p.relative_to(temporary)) for p in Path(temporary).rglob("*")
                    if p.is_file() and (not (actual/p.relative_to(temporary)).exists()
                    or p.read_bytes() != (actual/p.relative_to(temporary)).read_bytes())]
        finally:
            project_table.ASSETS = old_root


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    if not args.check:
        textures()
    stale = write_models(args.check)
    if args.check:
        stale += check_textures()
    if args.check and stale:
        raise SystemExit("Outdated shotgun art: "+", ".join(stale))
    print(f"Shotgun: {len(PARTS)} native presentation parts, one shotgun and {len(ITEMS)} item icons.")
