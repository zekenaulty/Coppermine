"""Build the Underworks' counterweight exhibit from vanilla piston mechanisms."""
import json

import nbtlib as n


def generate(Template, room, content):
    name = "counterweight_gallery"
    definition = json.loads((content / (name + ".json")).read_text(encoding="utf-8"))
    t = Template(41, 13, 31)
    floor = "polished_tuff"
    trim = "waxed_oxidized_cut_copper"
    room(t, (0, 9, 8, 21), 5, "tuff_bricks", floor, trim)
    room(t, (8, 1, 32, 29), 9, "deepslate_bricks", floor, "polished_deepslate")
    room(t, (32, 7, 40, 23), 7, "tuff_bricks", floor, trim)
    for x in (0, 8):
        t.fill(x, 1, 13, x, 4, 17, "air")
    for x in (10, 17, 24, 31):
        for z in (2, 28):
            t.fill(x, 1, z, x, 8, z, "polished_deepslate")
        t.fill(x, 9, 2, x, 9, 28, trim)
        for z in (11, 19):
            t.at(x, 8, z, "chain", axis="y")
            t.at(x, 7, z, "lantern", hanging="true")

    t.sign(3, 1, 12, ["WEIGH HOUSE", "Three balances.", "The relief says", "where they sit."], facing="west", standing=True)
    t.sign(10, 1, 17, ["THE OLD SEAL", "Find its three", "marks across", "the gallery."], facing="west", standing=True)
    for x in range(9, 31):
        t.at(x, 0, 13, "smooth_basalt")
        t.at(x, 0, 17, "smooth_basalt")

    # The old assay balance hangs over the aisle, a full-size example of the little
    # red weights on the workbenches. Even its lower pan clears a jumping player.
    t.at(20, 9, 15, "chain", axis="y")
    t.fill(15, 8, 15, 25, 8, 15, "stripped_dark_oak_log", axis="x")
    t.at(20, 8, 15, "waxed_chiseled_copper")
    t.at(20, 7, 15, "pointed_dripstone", vertical_direction="down", thickness="tip")
    for x, height, sample in ((15, 4, "raw_iron_block"), (25, 5, "amethyst_block")):
        t.fill(x - 1, 8, 14, x - 1, 8, 16, trim)
        t.fill(x + 1, 8, 14, x + 1, 8, 16, trim)
        t.fill(x - 1, height, 14, x + 1, height, 16, "waxed_cut_copper_slab", type="top")
        for dx in (-1, 1):
            for z in (14, 16):
                t.fill(x + dx, height + 1, z, x + dx, 7, z, "chain", axis="y")
        t.at(x, height + 1, 15, sample)

    # The stone relief repeats the real rails across the aisle. Each inlay shows which
    # end of that rail held the ruby weight; an identical plinth names each instrument.
    mechanisms = (
        (14, "amethyst_block", "MOON", "moon_seated"),
        (20, "waxed_chiseled_copper", "BELL", "bell_seated"),
        (26, "chiseled_quartz_block", "SUN", "sun_seated"),
    )
    seal = (35, 3, 14)

    def at_offset(offset):
        return tuple(a + b for a, b in zip(seal, offset))

    inputs = {entry["id"]: at_offset(entry["offset"]) for entry in definition["inputs"]}
    for x, glyph, label, signal in mechanisms:
        # Inked witness marks run from the back wall to the handle. A glass top keeps
        # actors out of the piston stroke but leaves the two positions visible.
        t.fill(x - 1, 1, 5, x + 1, 1, 9, "waxed_cut_copper")
        t.at(x, 2, 8, "sticky_piston", facing="north", extended="false")
        t.at(x, 2, 7, "redstone_block")
        t.at(x, 2, 9, glyph)
        t.at(x, 3, 9, "lever", face="floor", facing="south", powered="false")
        for z in (6, 7):
            t.at(x, 3, z, "glass")
            t.at(x - 1, 2, z, "glass")
            t.at(x + 1, 2, z, "glass")
        t.at(x, 2, 5, "gilded_blackstone")
        t.at(*inputs[signal], "redstone_lamp", lit="false")
        t.sign(x, 2, 10, [label, "Set the weight.", "Lamp lit means", "weight seated."], facing="south")

        t.fill(x - 1, 1, 26, x + 1, 5, 28, "chiseled_tuff_bricks")
        t.at(x, 2, 26, glyph)
        t.at(x, 3, 26, "light_gray_terracotta")
        t.at(x, 4, 26, "light_gray_terracotta")
        # The handles are the lower blocks in this elevation. The lamp socket shares
        # the same longitudinal coordinate as the fully seated real weight.
        higher = inputs[signal][2] == 6
        t.at(x, 4 if higher else 3, 26, "red_terracotta")
        t.at(x, 5, 26, "gilded_blackstone")
        t.sign(x, 2, 25, [label, "Gold is far.", "Handle is near.", "Red = weight."], facing="north")
        t.at(x + 1, 6, 26, "ochre_froglight")
    t.sign(18, 1, 21, ["CASTER'S RELIEF", "Match the red", "weights. Let", "them settle."], facing="north", standing=True)

    # Keep the seal in front of the bars so a Peaceful surveyor can reach it. The
    # narrow strongroom beyond holds the gallery's salvaged material and survey outlet.
    t.fill(32, 0, 8, 39, 2, 22, floor)
    t.fill(32, 3, 13, 32, 6, 17, "air")
    for x, height in ((30, 1), (31, 2)):
        t.fill(x, 1, 13, x, height, 17, floor)
        t.fill(x, height, 13, x, height, 17, "polished_tuff_stairs", facing="east")
    t.fill(36, 3, 8, 36, 7, 22, "tuff_bricks")
    t.fill(36, 3, 13, 36, 5, 16, "iron_bars")
    t.fill(36, 6, 13, 36, 6, 16, trim)
    t.at(36, 6, 15, "redstone_lamp", lit="false")
    t.sign(33, 3, 17, ["GALLERY SEAL", "One crew cache.", "Silent ward?", "Survey compass."], facing="west", standing=True)
    for z, gem in ((10, "lapis_block"), (19, "raw_copper_block")):
        t.fill(38, 3, z, 39, 3, z + 1, trim)
        t.at(38, 4, z, gem)
        t.at(39, 4, z + 1, "amethyst_cluster", facing="up")
    t.at(*at_offset(definition["outlet"]), "waxed_chiseled_copper")
    for wave in definition["waves"]:
        for guard in wave["guards"]:
            x, y, z = at_offset(guard["offset"])
            t.at(x, y - 1, z, "chiseled_tuff")
    data = n.Compound({"id": n.String("coppermine:survey_vault"),
                       "Schematic": n.String(json.dumps(definition, separators=(",", ":")))})
    t.at(*seal, "coppermine:survey_vault", data, facing="north")
    t.save(name)
