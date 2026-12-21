"""Draw the Solar Hearth tiers and the Glowstone Core: original geometry over vanilla and Copperline textures."""
from project_table import Pixels
from processing_machines import box, json_file

# shell, band, mirror, trim for each tier
TIERS = {
    "solar_hearth": ("coppermine:block/crucible_stone", "coppermine:block/quarry_band", "minecraft:block/iron_block", "coppermine:block/project_table_copper"),
    "concentrated_solar_hearth": ("minecraft:block/polished_deepslate", "minecraft:block/lapis_block", "minecraft:block/quartz_block_top", "coppermine:block/project_table_copper"),
    "radiant_solar_hearth": ("minecraft:block/polished_blackstone", "minecraft:block/redstone_block", "minecraft:block/quartz_block_top", "minecraft:block/gold_block"),
    "master_solar_hearth": ("minecraft:block/obsidian", "minecraft:block/diamond_block", "minecraft:block/quartz_block_top", "minecraft:block/diamond_block"),
}
# focal core and side glass for each heat level; fading looks kindled
HEAT = {
    "none": ("minecraft:block/tuff", "coppermine:block/crucible_face_0"),
    "smouldering": ("coppermine:block/crucible_face_2", "coppermine:block/crucible_face_1"),
    "kindled": ("minecraft:block/lava_still", "coppermine:block/crucible_face_2"),
    "seething": ("minecraft:block/shroomlight", "coppermine:block/crucible_face_2"),
}


def base_model():
    els = [
        box("base plinth", [0, 0, 0], [16, 2, 16], "band"),
        box("bottom conduit socket", [5.2, -0.02, 5.2], [10.8, 0.5, 10.8], "trim"),
        box("insulated cell body", [1, 2, 1], [15, 13, 15], "shell"),
        box("copper cell band", [0.8, 3.5, 0.8], [15.2, 5, 15.2], "trim"),
    ]
    # A window onto the glowstone core on each side, and a sealed panel wing above each.
    for name, lo, hi, face in (("north", [4, 6, 0.4], [12, 11, 1], "north"), ("south", [4, 6, 15], [12, 11, 15.6], "south"),
                               ("west", [0.4, 6, 4], [1, 11, 12], "west"), ("east", [15, 6, 4], [15.6, 11, 12], "east")):
        els.append(box(name + " glowstone core window", lo, hi, "trim", **{face: "glow"}))
    for name, lo, hi, face in (("north", [1, 11.5, 0], [15, 13, 1], "north"), ("south", [1, 11.5, 15], [15, 13, 16], "south"),
                               ("west", [0, 11.5, 1], [1, 13, 15], "west"), ("east", [15, 11.5, 1], [16, 13, 15], "east")):
        els.append(box(name + " sealed panel wing", lo, hi, "trim", **{face: "mirror", "up": "mirror"}))
    els += [
        box("focal core", [2, 12.8, 2], [14, 14.3, 14], "core"),
        box("top rim north", [0, 13, 0], [16, 16, 2], "band"),
        box("top rim south", [0, 13, 14], [16, 16, 16], "band"),
        box("top rim west", [0, 13, 2], [2, 16, 14], "band"),
        box("top rim east", [14, 13, 2], [16, 16, 14], "band"),
        box("emitter grate bar 1", [2, 14.8, 5.2], [14, 15.8, 6.6], "trim"),
        box("emitter grate bar 2", [2, 14.8, 9.4], [14, 15.8, 10.8], "trim"),
        box("emitter cross bar", [7.2, 14.8, 2], [8.8, 15.8, 14], "trim"),
    ]
    # Stand the spectral core off its dark reveal. Paired retaining clips hold each collector leaf.
    for x in (4.1, 11.3):
        for z in (.24, 15.15):
            els.append(box("collector leaf clip", [x, 10.75, z], [x+.6, 13.15, z+.61], "trim"))
    for z in (4.1, 11.3):
        for x in (.24, 15.15):
            els.append(box("collector leaf clip", [x, 10.75, z], [x+.61, 13.15, z+.6], "trim"))
    tex = {"particle": "#shell", "glow": "minecraft:block/glowstone"}
    json_file("models/block/solar_hearth_base.json", dict(parent="minecraft:block/block", textures=tex, elements=els))


def tiers():
    for tier, (shell, band, mirror, trim) in TIERS.items():
        for heat, (core, _) in HEAT.items():
            json_file(f"models/block/{tier}_{heat}.json", dict(parent="coppermine:block/solar_hearth_base", textures=dict(
                shell=shell, band=band, mirror=mirror, trim=trim, core=core, particle=shell)))
        variants = {f"blaze={h}": {"model": f"coppermine:block/{tier}_{'kindled' if h == 'fading' else h}"}
                    for h in ("none", "smouldering", "fading", "kindled", "seething")}
        json_file(f"blockstates/{tier}.json", dict(variants=variants))
        json_file(f"models/item/{tier}.json", dict(parent=f"coppermine:block/{tier}_kindled"))


def core():
    """A copper-framed lens over glowing glowstone."""
    p = Pixels(16, 16)
    rim, light, dark = "a66d48", "dfa770", "674a3c"
    p.box(2, 2, 13, 13, dark)
    p.box(3, 3, 12, 12, rim)
    p.box(3, 3, 12, 3, light); p.box(3, 3, 3, 12, light)
    glow = ("f9e7a0", "f2c64e", "d99a2b", "fff6cf")
    for y in range(5, 11):
        for x in range(5, 11):
            p.dot(x, y, glow[(x * 3 + y * 5) % 3])
    for x, y in ((6, 6), (9, 7), (7, 9)):
        p.dot(x, y, glow[3])
    for x, y in ((7, 0), (8, 0), (7, 15), (8, 15), (0, 7), (0, 8), (15, 7), (15, 8)):
        p.dot(x, y, "f2c64e")
    for x, y in ((7, 1), (8, 1), (7, 14), (8, 14), (1, 7), (1, 8), (14, 7), (14, 8)):
        p.dot(x, y, rim)
    p.save("item/glowstone_core.png")
    json_file("models/item/glowstone_core.json", dict(parent="minecraft:item/generated", textures={"layer0": "coppermine:item/glowstone_core"}))


if __name__ == "__main__":
    base_model(); tiers(); core()
