"""#504: a line-up of villagers and zombie villagers, each mixing biome, profession and level layers, for judging
painted entity skins in game.

python scenarios/villager_lineup.py --game-dir runs/qa-client-NAME --evidence DIR [--build] [--suffix=-x] [--family]

Run it in the pack scene's world. --build places a stage east of the brick wall (x 70 to 84, z -44 to -36): a stone
floor and a solid froglight roof, which lights the figures evenly and keeps zombie villagers from burning at noon, and
summons the line-up (no AI, silent, invulnerable, facing south). Without --build it opens the latest world and
captures the line-up as it stands, so the same figures can be photographed under different packs.

Shots (HUD hidden, spectator camera, noon): front (the whole row), close-left and close-right (three figures each,
from two blocks), back (from behind), angle (three quarters). Writes NAME.png per shot and contact.png.

--family shows the whole villager family instead, on a second stage (x 90 to 108, z -78 to -36): five rows of up to
eight, each in front of its own stone backdrop: the seven biome types and the wandering trader; the fourteen vanilla
professions over two rows at levels 1 to 5, so every badge shows; Coppermine's eight; zombie villagers of every
type. Shots: ROW-front and ROW-close-left/-right for each row, and contact.png.

--mobs does the same for the common mobs on a third stage (x 112 to 130): farm animals (cow, both mooshrooms, a pig
with and without saddle, a chicken, dyed sheep), the undead (zombie, husk, drowned, skeleton, stray, wither skeleton,
bogged), and the creeper, both spiders and more sheep (dyed and sheared).

--blocks places block entities on a fourth stage (x 134 to 152): chests (single, double, trapped, ender, Lootr's),
Coppermine's tiered chests with a bell, a conduit and decorated pots, beds, shulker boxes and a banner, and signs.

--beasts shows every other mob on a fifth stage (x 156 to 174): wolves (tame, angry, armoured), cats, foxes, rabbits,
parrots, bees, axolotls, frogs, fish, horses, llamas, camel, sniffer, panda, the nether's mobs, the hostiles and a raid.
--bosses puts the warden, wither, ghast, elder guardian, an end crystal, a phantom and the Ender Dragon in a tall hall
(x 180 to 210). Shots: bosses-front, bosses-left, bosses-right and dragon.
--animated shows animated textures on a sixth stage (x 214 to 232): Coppermine's running machines beside their idle
twins, then lanterns, lit furnaces, campfires, the stems, sculk, water and fire. With --frames N each view is shot N
times a quarter second apart (NAME-f1 ...), to see whether a texture moves and whether any shows the missing texture.
--turned, --upside and --babies pose every summoned figure for the review battery's other sides: facing away, drawn
upside down (named Dinnerbone) to show undersides, or young. Give each pose its own --suffix.
"""
import argparse
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import ui  # noqa: E402
from origin_waypoint import join_latest  # noqa: E402

GROUND = -61
X0, X1, Z0, Z1 = 70, 84, -44, -36
ROW_Z = -40
# (entity, biome type, profession, level): the base, a type alone, types with professions and badges, Coppermine's
# own profession, and zombie villagers (whose painted base is worn with the game's own layers until those are painted).
FIGURES = [
    ("villager", "plains", "none", 1), ("villager", "desert", "none", 1), ("villager", "desert", "librarian", 2),
    ("villager", "snow", "farmer", 1), ("villager", "plains", "coppermine:smelter", 1),
    ("zombie_villager", "plains", "none", 1), ("zombie_villager", "snow", "farmer", 1),
]


FAMILY_X0, FAMILY_X1, FAMILY_Z1 = 90, 108, -36
ROW_STEP = 9
VANILLA = ["armorer", "butcher", "cartographer", "cleric", "farmer", "fisherman", "fletcher", "leatherworker",
           "librarian", "mason", "nitwit", "shepherd", "toolsmith", "weaponsmith"]
COPPERMINE = ["crusher", "line_fitter", "miller", "ore_dresser", "presswright", "sawyer", "washer", "smelter"]
TYPES = ["plains", "desert", "jungle", "savanna", "snow", "swamp", "taiga"]
FAMILY = [
    ("types", [("villager", t, "none", 1) for t in TYPES] + [("wandering_trader", None, None, None)]),
    ("professions-1", [("villager", "plains", j, 1 + i % 5) for i, j in enumerate(VANILLA[:7])]),
    ("professions-2", [("villager", "plains", j, 1 + (i + 2) % 5) for i, j in enumerate(VANILLA[7:])]),
    ("coppermine", [("villager", "plains", f"coppermine:{j}", 1 + i % 5) for i, j in enumerate(COPPERMINE)]),
    ("zombies", [("zombie_villager", t, j, 2) for t, j in zip(TYPES, ["farmer", "librarian", "cleric", "armorer",
                                                                     "fisherman", "shepherd", "butcher"])]
     + [("zombie_villager", "plains", "coppermine:smelter", 2)]),
]


# The common mobs (#504): a figure is (entity, extra NBT). Summoned with NBT, the game skips its spawn setup, so
# skeletons hold no bow and zombies wear no armour: the painted skin is all that shows.
MOBS_X0 = 112
MOBS = [
    ("farm", [("cow", ""), ("mooshroom", 'Type:"red"'), ("mooshroom", 'Type:"brown"'), ("pig", ""), ("pig", "Saddle:1b"),
              ("chicken", ""), ("sheep", "Color:0b"), ("sheep", "Color:14b")]),
    ("undead", [("zombie", ""), ("husk", ""), ("drowned", ""), ("skeleton", ""), ("stray", ""), ("wither_skeleton", ""),
                ("bogged", "")]),
    ("wild", [("creeper", ""), ("spider", ""), ("cave_spider", ""), ("sheep", "Color:11b"), ("sheep", "Color:15b"),
              ("sheep", "Color:4b"), ("sheep", "Sheared:1b")]),
]
# Block entities (#504) on a fourth stage: a figure is (x offset, block state with NBT, extra blocks as
# (dx, dy, dz, state)). A double chest's right half sits west of its left half when the chest faces south.
BLOCKS_X0 = 134
POTS = '{sherds:["minecraft:heart_pottery_sherd","minecraft:skull_pottery_sherd","minecraft:archer_pottery_sherd",' \
       '"minecraft:prize_pottery_sherd"]}'
BLOCK_ROWS = [
    ("chests", [(0, "chest[facing=south]", []),
                (2, "chest[facing=south,type=right]", [(1, 0, 0, "chest[facing=south,type=left]")]),
                (5, "trapped_chest[facing=south]", []),
                (7, "trapped_chest[facing=south,type=right]", [(1, 0, 0, "trapped_chest[facing=south,type=left]")]),
                (10, "ender_chest[facing=south]", []), (12, "lootr:lootr_chest[facing=south]", []),
                (14, "lootr:lootr_trapped_chest[facing=south]", []), (16, "lootr:lootr_shulker[facing=up]", [])]),
    ("storage", [(0, "coppermine:copper_chest[facing=south]", []), (2, "coppermine:iron_chest[facing=south]", []),
                 (4, "coppermine:gold_chest[facing=south]", []), (6, "coppermine:diamond_chest[facing=south]", []),
                 (8, "coppermine:netherite_chest[facing=south]", []), (10, "bell[attachment=floor,facing=south]", []),
                 (12, "conduit[waterlogged=false]", []), (14, "decorated_pot[facing=south]" + POTS, []),
                 (16, "decorated_pot[facing=north]" + POTS, [])]),
    ("beds", [(0, "red_bed[facing=north,part=foot]", [(0, 0, -1, "red_bed[facing=north,part=head]")]),
              (2, "white_bed[facing=north,part=foot]", [(0, 0, -1, "white_bed[facing=north,part=head]")]),
              (4, "black_bed[facing=north,part=foot]", [(0, 0, -1, "black_bed[facing=north,part=head]")]),
              (6, "blue_bed[facing=north,part=foot]", [(0, 0, -1, "blue_bed[facing=north,part=head]")]),
              (8, "shulker_box[facing=up]", []), (10, "white_shulker_box[facing=up]", []),
              (12, "red_shulker_box[facing=up]", []), (14, "lime_shulker_box[facing=up]", []),
              (16, "white_banner[rotation=0]", [])]),
    ("signs", [(0, "oak_sign[rotation=0]", []), (2, "spruce_sign[rotation=0]", []), (4, "birch_sign[rotation=0]", []),
               (6, "bamboo_sign[rotation=0]", []), (8, "crimson_sign[rotation=0]", []),
               (10, "cherry_sign[rotation=0]", []),
               (12, "oak_hanging_sign[rotation=0]", [(0, 1, 0, "stone")]),
               (14, "warped_hanging_sign[rotation=0]", [(0, 1, 0, "stone")]),
               (16, "mangrove_hanging_sign[rotation=0]", [(0, 1, 0, "stone")])]),
    # the owner's remarks of Dec 24: pumpkin stems, crop and dripstone cut-outs, item frame backings
    ("decor", [(0, "pumpkin", []), (2, "carved_pumpkin[facing=south]", []), (4, "jack_o_lantern[facing=south]", []),
               (6, "farmland", [(0, 1, 0, "wheat[age=7]")]), (8, "farmland", [(0, 1, 0, "wheat[age=3]")]),
               (10, "pointed_dripstone[vertical_direction=up,thickness=base]",
                [(0, 1, 0, "pointed_dripstone[vertical_direction=up,thickness=middle]"),
                 (0, 2, 0, "pointed_dripstone[vertical_direction=up,thickness=tip]")]),
               (12, "summon minecraft:item_frame {x} {y1} {back} {{Facing:3b,Item:{{id:\"minecraft:diamond_sword\",count:1}}}}", []),
               (14, "summon minecraft:glow_item_frame {x} {y1} {back} {{Facing:3b,Item:{{id:\"minecraft:map\",count:1}}}}", []),
               (16, "summon minecraft:item_frame {x} {y1} {back} {{Facing:3b}}", [])]),
    # cut-out sprites (#504 wheat blur class): crops, grass, flowers, berries and stems
    ("plants", [(0, "farmland", [(0, 1, 0, "wheat[age=0]")]), (2, "farmland", [(0, 1, 0, "wheat[age=2]")]),
                (4, "farmland", [(0, 1, 0, "wheat[age=5]")]), (6, "grass_block", [(0, 1, 0, "short_grass")]),
                (8, "grass_block", [(0, 1, 0, "white_tulip")]), (10, "grass_block", [(0, 1, 0, "wither_rose")]),
                (12, "grass_block", [(0, 1, 0, "sweet_berry_bush[age=3]")]),
                (14, "farmland", [(0, 1, 0, "pumpkin_stem[age=7]")]),
                (16, "farmland", [(0, 1, 0, "attached_pumpkin_stem[facing=west]"), (-1, 1, 0, "pumpkin")])]),
    ("flora", [(0, "grass_block", [(0, 1, 0, "oak_sapling")]), (2, "grass_block", [(0, 1, 0, "cherry_sapling")]),
               (4, "grass_block", [(0, 1, 0, "dandelion")]), (6, "grass_block", [(0, 1, 0, "poppy")]),
               (8, "grass_block", [(0, 1, 0, "fern")]),
               (10, "grass_block", [(0, 1, 0, "tall_grass[half=lower]"), (0, 2, 0, "tall_grass[half=upper]")]),
               (12, "podzol", [(0, 1, 0, "red_mushroom")]), (14, "podzol", [(0, 1, 0, "brown_mushroom")]),
               (16, "sand", [(0, 1, 0, "sugar_cane"), (0, 2, 0, "sugar_cane")])]),
    # the owner's remarks of Dec 24 morning: cobweb, flax flowers, melons; and full blocks painted as icons
    ("garden", [(0, "stone", [(0, 1, 0, "cobweb")]), (2, "farmland", [(0, 1, 0, "coppermine:flax[age=1]")]),
                (4, "farmland", [(0, 1, 0, "coppermine:flax[age=3]")]), (6, "farmland", [(0, 1, 0, "coppermine:flax[age=5]")]),
                (8, "farmland", [(0, 1, 0, "coppermine:flax[age=7]")]),
                (10, "melon", [(1, 0, 0, "melon")]),
                (13, "farmland", [(0, 1, 0, "melon_stem[age=7]")]),
                (15, "farmland", [(0, 1, 0, "attached_melon_stem[facing=east]"), (1, 1, 0, "melon")])]),
    ("pantry", [(0, "cake", []), (2, "cake[bites=3]", []), (4, "sniffer_egg", []), (6, "sniffer_egg[hatch=2]", []),
                (8, "honey_block", []), (10, "wet_sponge", []), (12, "grass_block", [(0, 1, 0, "sunflower[half=lower]"),
                (0, 2, 0, "sunflower[half=upper]")]), (14, "grass_block", [(0, 1, 0, "lilac[half=lower]"),
                (0, 2, 0, "lilac[half=upper]")]), (16, "grass_block", [(0, 1, 0, "rose_bush[half=lower]"),
                (0, 2, 0, "rose_bush[half=upper]")])]),
    # hanging and climbing cut-outs whose words asked for thin growth (#504): each hangs from a block above it
    ("hanging", [(0, "air", [(0, 3, 0, "stone"), (0, 2, 0, "cave_vines_plant[berries=false]"),
                             (0, 1, 0, "cave_vines[berries=true]")]),
                 (2, "air", [(0, 3, 0, "stone"), (0, 2, 0, "cave_vines_plant[berries=true]"),
                             (0, 1, 0, "cave_vines[berries=false]")]),
                 (4, "air", [(0, 3, 0, "netherrack"), (0, 2, 0, "weeping_vines_plant"), (0, 1, 0, "weeping_vines")]),
                 (6, "warped_nylium", [(0, 1, 0, "twisting_vines_plant"), (0, 2, 0, "twisting_vines")]),
                 (8, "air", [(0, 3, 0, "rooted_dirt"), (0, 2, 0, "hanging_roots")]),
                 (10, "air", [(0, 0, -1, "stone"), (0, 1, -1, "stone"), (0, 0, 0, "vine[north=true]"),
                              (0, 1, 0, "vine[north=true]")]),
                 (12, "air", [(0, 3, 0, "stone"), (0, 2, 0, "spore_blossom")]),
                 (14, "air", [(0, 3, 0, "mangrove_leaves[persistent=true]"),
                              (0, 2, 0, "mangrove_propagule[hanging=true,age=4]")]),
                 (16, "sand", [(0, 1, 0, "dead_bush")])]),
]
# Every other mob (#504, Dec 25) on a fifth stage: a row is (name, figures[, spacing]); big animals stand three
# blocks apart. Tame wolves and cats need an owner to wear their collars; anger, sleep and nectar show their states.
OWNER = "Owner:[I;1,2,3,4]"
BEASTS_X0 = 156
BEASTS = [
    ("wolves", [("wolf", ""), ("wolf", 'variant:"minecraft:ashen"'),
                ("wolf", f'variant:"minecraft:black",{OWNER},CollarColor:14b'), ("wolf", 'variant:"minecraft:chestnut"'),
                ("wolf", 'variant:"minecraft:rusty",AngerTime:999999'), ("wolf", 'variant:"minecraft:snowy"'),
                ("wolf", 'variant:"minecraft:spotted",body_armor_item:{id:"minecraft:wolf_armor",count:1}'),
                ("wolf", 'variant:"minecraft:woods"')]),
    ("cats", [("cat", 'variant:"minecraft:tabby"'), ("cat", f'variant:"minecraft:black",{OWNER},CollarColor:11b'),
              ("cat", 'variant:"minecraft:red"'), ("cat", 'variant:"minecraft:siamese"'),
              ("cat", 'variant:"minecraft:british_shorthair"'), ("cat", 'variant:"minecraft:calico"'),
              ("cat", 'variant:"minecraft:persian"'), ("ocelot", "")]),
    ("small", [("fox", ""), ("fox", 'Type:"snow",Sleeping:1b'), ("rabbit", "RabbitType:0"), ("rabbit", "RabbitType:3"),
               ("rabbit", "RabbitType:99"), ("parrot", "Variant:0"), ("bee", "HasNectar:1b"), ("bee", "AngerTime:9999")]),
    ("water", [("axolotl", "Variant:0"), ("axolotl", "Variant:1"), ("frog", 'variant:"minecraft:warm"'),
               ("frog", 'variant:"minecraft:cold"'), ("tadpole", ""), ("cod", ""), ("pufferfish", "PuffState:2"),
               ("tropical_fish", f"Variant:{1 | 1 << 8 | 1 << 16 | 0 << 24}")]),
    ("undead-horses", [("skeleton_horse", ""), ("zombie_horse", ""), ("skeleton_horse", "Age:-24000")], 3),
    ("horses", [("horse", "Variant:3"), ("horse", f"Variant:{2 | 1 << 8}"), ("horse", f"Variant:{4 | 3 << 8}"),
                ("horse", 'Variant:0,body_armor_item:{id:"minecraft:diamond_horse_armor",count:1}'),
                ("donkey", "ChestedHorse:1b"), ("mule", "")], 3),
    ("big", [("llama", 'Variant:0,body_armor_item:{id:"minecraft:red_carpet",count:1}'), ("trader_llama", ""),
             ("camel", ""), ("sniffer", ""), ("polar_bear", ""), ("panda", 'MainGene:"playful",HiddenGene:"playful"')], 3),
    ("nether", [("piglin", ""), ("piglin_brute", ""), ("zombified_piglin", ""), ("hoglin", "IsImmuneToZombification:1b"),
                ("zoglin", ""), ("strider", "Saddle:1b")], 3),
    ("hostile", [("enderman", ""), ("witch", ""), ("blaze", ""), ("slime", "Size:1"), ("magma_cube", "Size:1"),
                 ("silverfish", ""), ("endermite", ""), ("breeze", "")]),
    ("raid", [("pillager", ""), ("vindicator", ""), ("evoker", ""), ("illusioner", ""), ("vex", ""),
              ("snow_golem", "Pumpkin:0b"), ("iron_golem", "Health:40f")], 2),
    ("odd", [("ravager", ""), ("goat", ""), ("turtle", ""), ("dolphin", ""), ("glow_squid", ""), ("guardian", "")], 3),
]
# The bosses (#504, Dec 25) in a tall hall of their own: (entity, extra NBT, x offset, height above the floor).
BOSSES_X0 = 180
BOSSES = [("warden", "", 3, 0), ("wither", "", 8, 0), ("ghast", "", 14, 0), ("elder_guardian", "", 20, 0),
          ("end_crystal", "ShowBottom:1b", 24, 0), ("phantom", "Size:0", 27, 2), ("ender_dragon", "", 12, 4)]
BOSSES_Z = -60
# Animated textures (#504, notes/animation-plan.md): running machines beside their idle twins, then the fixed-light
# blocks. Shot with --frames N to see the motion.
ANIMATED_X0 = 214
GLASS_RING = [(1, 0, 0, "glass"), (-1, 0, 0, "glass"), (0, 0, 1, "glass"), (0, 0, -1, "glass")]
MACHINES = ["coppermine:hydraulic_washing_chamber[active={a},facing=south]", "coppermine:thermal_exchanger[active={a},facing=south]",
            "coppermine:milling_column[facing=south,active={a}]", "coppermine:cobble_crucible[active={a},core=none,facing=south]",
            "coppermine:paired_roll_crusher[facing=south,active={a},right_head=false,integrated=true]",
            "coppermine:quarry_refinery[facing=south,active={a}]"]
ANIMATED = [
    ("running", [(2 * n, state.format(a="true"), []) for n, state in enumerate(MACHINES)]),
    ("idle", [(2 * n, state.format(a="false"), []) for n, state in enumerate(MACHINES)]),
    ("lights", [(0, "lantern[hanging=false]", []), (2, "soul_lantern[hanging=false]", []), (4, "sea_lantern", []),
                (6, "prismarine", []), (8, "magma_block", []), (10, "smoker[facing=south,lit=true]", []),
                (12, "blast_furnace[facing=south,lit=true]", []), (14, "campfire[facing=south,lit=true]", []),
                (16, "stonecutter[facing=south]", [])]),
    ("living", [(0, "crimson_stem", []), (2, "warped_stem", []), (4, "sculk", []),
                (6, "sculk_catalyst[bloom=true]", []), (8, "soul_campfire[facing=south,lit=true]", []),
                (10, "water_cauldron[level=3]", []), (12, "fire", [(0, -1, 0, "netherrack")])]),
    # Fluid sources held in glass rings: the top shows the still face, the sides (seen through the glass) the flow.
    ("fluids", [(0, "lava", GLASS_RING), (2, "water", GLASS_RING), (4, "create:chocolate", GLASS_RING),
                (6, "create:honey", GLASS_RING), (8, "command_block[facing=up]", []),
                (10, "chain_command_block[facing=up]", []), (12, "repeating_command_block[facing=up]", [])]),
    # Cut-out textures whose edges the pack derives (#504 transparency pilot): fire on its blocks, an open trapdoor
    # each way, flour in a frame, and a spyglass held by an armor stand (its hand model uses spyglass_model).
    ("cutouts", [(0, "fire", [(0, -1, 0, "netherrack")]), (2, "soul_fire", [(0, -1, 0, "soul_sand")]),
                 (4, "warped_trapdoor[open=true,facing=south,half=bottom]", []),
                 (6, "warped_trapdoor[open=true,facing=north,half=bottom]", []),
                 (8, "summon minecraft:item_frame {x} {y1} {back} {{Facing:3b,Item:{{id:\"create:wheat_flour\",count:1}}}}", []),
                 (10, "summon minecraft:armor_stand {x} {y1} {back} {{ShowArms:1b,NoBasePlate:1b,Rotation:[0f,0f],"
                      "HandItems:[{{id:\"minecraft:spyglass\",count:1}},{{}}]}}", []),
                 (12, "warped_trapdoor[open=false,facing=south,half=top]", [])]),
    # The glow trial (#504, pack --glow-addon): faces the game keeps still, made to glow. Each is a 4 x 3 wall, so the
    # seams between blocks show whether the painting and the glow wrap with the tile, and the rolling band can be seen
    # crossing a span of blocks.
    ("glow", [(0, "glowstone", [(dx, dy, 0, "glowstone") for dx in range(4) for dy in range(3) if dx or dy]),
              (5, "redstone_block", [(dx, dy, 0, "redstone_block") for dx in range(4) for dy in range(3) if dx or dy])]),
    # The seam fix (#504, seamless.json): 3 x 3 walls of faces the pack now quilts so they wrap.
    ("seams", [(x, b, [(dx, dy, 0, b) for dx in range(3) for dy in range(3) if dx or dy])
               for x, b in ((0, "mossy_cobblestone"), (4, "sponge"), (8, "redstone_ore"))]),
    ("seams2", [(x, b, [(dx, dy, 0, b) for dx in range(3) for dy in range(3) if dx or dy])
                for x, b in ((0, "stripped_oak_log"), (4, "nether_bricks"), (8, "terracotta"))]),
    # Glow trial 3 (#504): 3 x 3 walls of every glowing face.
    ("glow3", [(x, b, [(dx, dy, 0, b) for dx in range(3) for dy in range(3) if dx or dy])
               for x, b in ((0, "glowstone"), (4, "redstone_block"), (8, "soul_sand"))]),
    ("ores", [(x, b, [(dx, dy, 0, b) for dx in range(3) for dy in range(3) if dx or dy])
              for x, b in ((0, "redstone_ore"), (4, "deepslate_redstone_ore"), (8, "nether_gold_ore"))]),
    ("ores2", [(x, b, [(dx, dy, 0, b) for dx in range(3) for dy in range(3) if dx or dy])
               for x, b in ((0, "nether_quartz_ore"), (4, "soul_soil"))]),
    # The layer graph (#504, layers.json): 3 x 3 walls of a base with a face layered on it in the middle, so the
    # middle block's stone, bricks or dirt should run on from its neighbours with only the layer standing out.
    ("layers", [(x, b, [(dx, dy, 0, c if (dx, dy) == (1, 1) else b) for dx in range(3) for dy in range(3) if dx or dy])
                for x, b, c in ((0, "stone", "iron_ore"), (4, "deepslate", "deepslate_diamond_ore"),
                                (8, "stone_bricks", "mossy_stone_bricks"))]),
    ("layers2", [(x, b, [(dx, dy, 0, c if (dx, dy) == (1, 1) else b) for dx in range(3) for dy in range(3) if dx or dy])
                 for x, b, c in ((0, "dirt", "grass_block"), (4, "netherrack", "nether_gold_ore"),
                                 (8, "stone_bricks", "cracked_stone_bricks"))]),
    ("layers3", [(x, b, [(dx, dy, 0, c if (dx, dy) == (1, 1) else b) for dx in range(3) for dy in range(3) if dx or dy])
                 for x, b, c in ((0, "cobblestone", "mossy_cobblestone"), (4, "stone", "redstone_ore"),
                                 (8, "obsidian", "crying_obsidian"))]),
    # The magenta check (#504, Test 11): faces whose painted pinks now take the game's own hue.
    ("magenta", [(0, "create:nixie_tube[facing=south]", []), (2, "blue_shulker_box[facing=up]", []),
                 (4, "summon minecraft:item_frame {x} {y1} {back} {{Facing:3b,Item:{{id:\"minecraft:music_disc_mall\",count:1}}}}", []),
                 (6, "create:track_signal", []), (8, "polished_andesite", [(0, 1, 0, "create:nixie_tube[facing=south]")])]),
]
STAGES = {"family": (FAMILY_X0, FAMILY), "mobs": (MOBS_X0, MOBS), "blocks": (BLOCKS_X0, BLOCK_ROWS),
          "beasts": (BEASTS_X0, BEASTS), "animated": (ANIMATED_X0, ANIMATED)}


def place(state, x, y, z):
    return f"setblock {x} {y} {z} {state if ':' in state.split('[')[0] else 'minecraft:' + state} replace"


# Poses for the review battery (notes/review-questions.md, Part 2): --turned faces every figure away to show its back,
# --upside names it Dinnerbone so the game draws it upside down and shows its undersides, --babies asks for the young.
POSE = {"yaw": 0, "extra": ""}
# Contrasting backdrops for cut-out checks (#504): each row's back wall in one colour, or a black and white checker.
# A backdrop shows what is see-through; it cannot alone say what should be. ROWS limits a run to the named rows.
BACKDROP = {"wall": "smooth_stone", "rows": None}
WALLS = {"lime": "lime_concrete", "magenta": "magenta_concrete", "black": "black_concrete", "white": "white_concrete",
         "checker": "white_concrete"}


def figure_tags():
    tags = f"NoAI:1b,Silent:1b,Invulnerable:1b,PersistenceRequired:1b,Rotation:[{POSE['yaw']}f,0f]"
    return tags + ("," + POSE["extra"] if POSE["extra"] else "")


def summon(kind, x, z, biome=None, job=None, level=None, extra=""):
    tags = figure_tags()
    if biome:
        job = job if ":" in job else f"minecraft:{job}"
        tags += f',VillagerData:{{type:"minecraft:{biome}",profession:"{job}",level:{level}}}'
    if extra:
        tags += "," + extra
    return f"summon minecraft:{kind} {x} {GROUND + 1} {z} {{{tags}}}"


def summon_figure(figure, x, z):
    if len(figure) == 2:  # a mob: (entity, extra NBT)
        return summon(figure[0], x, z, extra=figure[1])
    kind, biome, job, level = figure
    return summon(kind, x, z, biome, job, level)


def row_z(index):
    return FAMILY_Z1 - 4 - index * ROW_STEP


def stage_area(stage):
    x0, rows = STAGES[stage]
    return x0, row_z(len(rows) - 1) - 3, x0 + (FAMILY_X1 - FAMILY_X0), FAMILY_Z1


def build_stage(stage):
    x0, rows = STAGES[stage]
    _, z0, x1, z1 = stage_area(stage)
    top = GROUND + 5
    commands = [f"fill {x0} {GROUND + 1} {z0} {x1} {top + 1} {z1} minecraft:air",
                f"fill {x0} {GROUND} {z0} {x1} {GROUND} {z1} minecraft:smooth_stone",
                f"fill {x0} {top} {z0} {x1} {top} {z1} minecraft:ochre_froglight",
                f"kill @e[type=!minecraft:player,x={x0},y={GROUND},z={z0},dx={x1 - x0},dy=8,dz={z1 - z0}]"]
    for index, (name, figures, *spacing) in enumerate(rows):
        if BACKDROP["rows"] and name not in BACKDROP["rows"]:
            continue
        z = row_z(index)
        step = spacing[0] if spacing else 2
        wall = WALLS.get(BACKDROP["wall"], BACKDROP["wall"])
        commands.append(f"fill {x0} {GROUND + 1} {z - 2} {x1} {top - 1} {z - 2} minecraft:{wall}")
        if BACKDROP["wall"] == "checker":
            commands += [f"setblock {x} {y} {z - 2} minecraft:black_concrete" for x in range(x0, x1 + 1)
                         for y in range(GROUND + 1, top) if (x + y) % 2 == 0]
        for slot, figure in enumerate(figures):
            if stage in ("blocks", "animated"):
                dx, state, extras = figure
                if state.startswith("summon "):  # a hanging entity on the row's back wall (an item frame)
                    commands.append(state.format(x=x0 + 2 + dx, y1=GROUND + 2, back=z - 1))
                    continue
                # Supports first: soul fire placed before its soul sand goes out at once.
                below = [e for e in extras if e[1] < 0]
                commands += [place(extra, x0 + 2 + dx + ex, GROUND + 1 + ey, z + ez) for ex, ey, ez, extra in below]
                commands.append(place(state, x0 + 2 + dx, GROUND + 1, z))
                commands += [place(extra, x0 + 2 + dx + ex, GROUND + 1 + ey, z + ez)
                             for ex, ey, ez, extra in extras if (ex, ey, ez, extra) not in below]
            else:
                commands.append(summon_figure(figure, x0 + 2.5 + slot * step, z + 0.5))
    return commands


def stage_shots(stage):
    x0, rows = STAGES[stage]
    eye = GROUND + 2.1
    shots = []
    for index, (name, figures, *spacing) in enumerate(rows):
        if BACKDROP["rows"] and name not in BACKDROP["rows"]:
            continue
        z = row_z(index) + 0.5
        step = spacing[0] if spacing else 2
        mid = x0 + 2.5 + (figures[-1][0] / 2 if stage in ("blocks", "animated") else (len(figures) - 1) * step / 2)
        shots += [(f"{name}-front", (mid, eye, z + 6.3, 180, 8)),
                  (f"{name}-close-left", (x0 + 5.5, eye - 0.3, z + 3.6, 180, 6)),
                  (f"{name}-close-right", (x0 + 13.5, eye - 0.3, z + 3.6, 180, 6))]
        if BACKDROP["wall"] != "smooth_stone":  # cut-out checks also want an oblique view
            shots.append((f"{name}-oblique", (x0 - 1.5, eye + 0.8, z + 4.0, 225, 14)))
    return shots


BOSSES_AREA = (BOSSES_X0, BOSSES_Z - 14, BOSSES_X0 + 30, BOSSES_Z + 12)


def build_bosses():
    x0, z0, x1, z1 = BOSSES_AREA
    top = GROUND + 13
    commands = [f"fill {x0} {GROUND + 1} {z0} {x1} {top + 1} {z1} minecraft:air",
                f"fill {x0} {GROUND} {z0} {x1} {GROUND} {z1} minecraft:smooth_stone",
                f"fill {x0} {top} {z0} {x1} {top} {z1} minecraft:ochre_froglight",
                f"fill {x0} {GROUND + 1} {BOSSES_Z - 4} {x1} {top - 1} {BOSSES_Z - 4} minecraft:smooth_stone",
                f"kill @e[type=!minecraft:player,x={x0},y={GROUND},z={z0},dx={x1 - x0},dy=14,dz={z1 - z0}]"]
    for kind, extra, dx, dy in BOSSES:
        tags = figure_tags() + ("," + extra if extra else "")
        z = BOSSES_Z + (6 if kind == "ender_dragon" else 0) + 0.5
        commands.append(f"summon minecraft:{kind} {x0 + dx + 0.5} {GROUND + 1 + dy} {z} {{{tags}}}")
    return commands


def bosses_shots():
    eye = GROUND + 3
    x0 = BOSSES_X0
    return [("bosses-front", (x0 + 15, eye + 3, BOSSES_Z + 22, 180, 12)),
            ("bosses-left", (x0 + 6, eye, BOSSES_Z + 9, 180, 4)),
            ("bosses-right", (x0 + 21, eye, BOSSES_Z + 9, 180, 4)),
            ("dragon", (x0 + 12, eye + 8, BOSSES_Z + 26, 180, 18))]


def build():
    top = GROUND + 5
    commands = [f"fill {X0} {GROUND + 1} {Z0} {X1} {top + 1} {Z1} minecraft:air",
                f"fill {X0} {GROUND} {Z0} {X1} {GROUND} {Z1} minecraft:smooth_stone",
                f"fill {X0} {top} {Z0} {X1} {top} {Z1} minecraft:ochre_froglight",
                f"kill @e[type=!minecraft:player,x={X0},y={GROUND},z={Z0},dx={X1 - X0},dy=8,dz={Z1 - Z0}]"]
    for index, figure in enumerate(FIGURES):
        commands.append(summon_figure(figure, X0 + 1.5 + index * 2, ROW_Z + 0.5))
    return commands


def shots():
    mid = X0 + 1.5 + (len(FIGURES) - 1)  # the row's middle x
    eye = GROUND + 2.1
    return [("front", (mid, eye, ROW_Z + 6.5, 180, 8)),
            ("close-left", (X0 + 3.5, eye - 0.3, ROW_Z + 3.2, 180, 6)),
            ("close-right", (X0 + 10.5, eye - 0.3, ROW_Z + 3.2, 180, 6)),
            ("back", (mid, eye, ROW_Z - 5.5, 0, 8)),
            ("angle", (X0 - 2.5, eye + 0.6, ROW_Z + 4.5, 225, 14))]


def capture(session, suffix="", plan=None, frames=1):
    """Each shot of PLAN; with FRAMES above one, that many a quarter second apart (NAME-f1, -f2, ...), so an
    animated texture shows whether it moves."""
    for name, (x, y, z, yaw, pitch) in plan or shots():
        session.act("camera", "command", f"tp @s {x} {y} {z} {yaw} {pitch}")
        if frames <= 1:
            session.frame(name + suffix, 60)
            continue
        session.frame(f"{name}-f1{suffix}", 60)
        for n in range(2, frames + 1):
            time.sleep(0.25)
            session.frame(f"{name}-f{n}{suffix}", 1)


def contact(evidence, suffix="", width=480, plan=None):
    from PIL import Image, ImageDraw
    evidence = Path(evidence)
    frames = [(n + suffix, Image.open(evidence / f"{n}{suffix}.png").convert("RGB")) for n, _ in plan or shots()
              if (evidence / f"{n}{suffix}.png").is_file()]
    if not frames:
        return
    height = round(frames[0][1].height * width / frames[0][1].width)
    columns = 3
    rows = (len(frames) + columns - 1) // columns
    sheet = Image.new("RGB", (columns * (width + 6) + 6, rows * (height + 22) + 6), (24, 24, 26))
    draw = ImageDraw.Draw(sheet)
    for index, (name, frame) in enumerate(frames):
        x, y = 6 + (index % columns) * (width + 6), 6 + (index // columns) * (height + 22)
        sheet.paste(frame.resize((width, height)), (x, y))
        draw.text((x + 2, y + height + 4), name, fill=(235, 235, 235))
    sheet.save(evidence / f"contact{suffix}.png")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--build", action="store_true")
    parser.add_argument("--suffix", default="", help="added to each shot's name, e.g. --suffix=-facesheet")
    parser.add_argument("--family", action="store_true", help="the whole villager family on its own stage")
    parser.add_argument("--mobs", action="store_true", help="the common mobs on their own stage")
    parser.add_argument("--blocks", action="store_true", help="block entities (chests, signs, beds, ...) on their own stage")
    parser.add_argument("--beasts", action="store_true", help="every other mob on its own stage")
    parser.add_argument("--bosses", action="store_true", help="the bosses in a tall hall")
    parser.add_argument("--animated", action="store_true", help="running machines and lit blocks on their own stage")
    parser.add_argument("--frames", type=int, default=1, help="shots of each view a quarter second apart")
    parser.add_argument("--turned", action="store_true", help="figures face away, to show their backs")
    parser.add_argument("--upside", action="store_true", help="figures named Dinnerbone, drawn upside down")
    parser.add_argument("--babies", action="store_true", help="the young of every mob that has them")
    parser.add_argument("--backdrop", choices=sorted(WALLS), help="each row's back wall in a contrasting colour")
    parser.add_argument("--rows", help="only these rows, by name, comma separated (built and shot)")
    args = parser.parse_args()
    BACKDROP["wall"] = args.backdrop or "smooth_stone"
    BACKDROP["rows"] = set(args.rows.split(",")) if args.rows else None
    POSE["yaw"] = 180 if args.turned else 0
    POSE["extra"] = ",".join(([r"""CustomName:'"Dinnerbone"'"""] if args.upside else []) +
                             (["Age:-24000", "IsBaby:1b"] if args.babies else []))
    stage = "family" if args.family else "mobs" if args.mobs else "blocks" if args.blocks else \
        "beasts" if args.beasts else "bosses" if args.bosses else "animated" if args.animated else None
    if stage == "bosses":
        plan, area = bosses_shots(), BOSSES_AREA
    else:
        plan = stage_shots(stage) if stage else shots()
        area = stage_area(stage) if stage else (X0, Z0, X1, Z1)
    session = ui.Session(args.game_dir, args.evidence)
    join_latest(session)
    time.sleep(3)
    session.act("camera", "command", "gamemode spectator")
    session.act("camera", "command", "time set 6000")
    if args.build:
        session.act("setup", "command", "forceload add {} {} {} {}".format(*area))
        for command in build_bosses() if stage == "bosses" else build_stage(stage) if stage else build():
            session.act("setup", "command", command)
            time.sleep(0.3)
    x, y, z, yaw, pitch = plan[0][1]
    session.act("camera", "command", f"tp @s {x} {y} {z} {yaw} {pitch}")
    time.sleep(8)
    session.act("camera", "raw-key", "key.keyboard.f1", "click")
    capture(session, args.suffix, plan, args.frames)
    session.act("camera", "raw-key", "key.keyboard.f1", "click")
    session.act("done", "release-all")
    contact(args.evidence, args.suffix, plan=plan if args.frames <= 1 else
            [(f"{name}-f{n}", view) for name, view in plan for n in range(1, args.frames + 1)])
    print("scenario complete")


if __name__ == "__main__":
    main()
