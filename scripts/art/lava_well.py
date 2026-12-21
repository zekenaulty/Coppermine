"""Draw the sealed drill and melt pot. The client animates the eccentric and crosshead in the open front."""
from processing_machines import box, json_file


def well():
    textures = {
        "shell": "minecraft:block/polished_blackstone",
        "band": "coppermine:block/quarry_band",
        "iron": "coppermine:block/quarry_iron",
        "copper": "coppermine:block/project_table_copper",
        "hearth": "minecraft:block/polished_deepslate",
        "heat": "minecraft:block/blackstone",
        "particle": "#shell",
    }
    parts = [
        box("foundry foot", [1, .65, 1], [15, 1.5, 15], "band"),
        box("underside drive bearing", [4.8, .1, 4.8], [11.2, .65, 11.2], "iron"),
        box("lined melt pot", [.7, 1.5, .8], [15.3, 6.4, 15.2], "shell"),
        box("pot rim", [.4, 6, .65], [15.6, 6.65, 15.4], "band"),
        box("slag catcher", [5.8, 6.4, .7], [10.2, 6.9, 4], "hearth"),
        box("hearth throat", [3, 7, 7.5], [13, 9, 14], "heat"),
        box("firebox casting", [1.1, 6.65, 5.3], [14.9, 12.4, 14.9], "hearth"),
        box("firebox jacket", [1.45, 12.4, 5.65], [14.55, 14, 14.6], "iron"),
        box("warm refractory opening", [4, 13.9, 7], [12, 14.2, 13], "heat"),
        box("crank backing", [2, 7.15, 3.5], [14, 14.4, 4.4], "band"),
        box("crank bearing", [6, 8.5, 3.1], [10, 12.5, 5.5], "iron"),
        box("gantry crown", [1, 14.4, 2.65], [15, 15.65, 5.7], "copper"),
        box("front gauge recess", [2.2, 2, .48], [5.8, 5.8, .85], "band"),
        box("gauge sill", [2, 1.9, .32], [6, 2.3, .85], "copper"),
    ]
    for x in (1, 12):
        for z in (1, 12):
            parts.append(box("mounting foot", [x, 0, z], [x+3, .65, z+3], "band"))
    for x in (1.5, 13.2):
        parts.append(box("gantry stay", [x, 6.5, 3], [x+1.3, 14.4, 5.2], "iron"))
    for x in (4.8, 7.6, 10.4):
        parts.append(box("heat guard", [x, 14.2, 6.5], [x+.65, 14.75, 13.5], "band"))
    for lo, hi in ((.45, 2.3), (13.7, 15.55)):
        parts.append(box("drive bearing", [lo, 5, 5], [hi, 11, 11], "iron"))
    json_file("models/block/lava_well.json", dict(parent="minecraft:block/block", textures=textures, elements=parts))
    json_file("models/block/lava_well_active.json", dict(parent="coppermine:block/lava_well",
                                                        textures={"heat": "minecraft:block/magma"}))


if __name__ == "__main__":
    well()
