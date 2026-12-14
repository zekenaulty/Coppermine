# FE power from the solar line

Copperline makes Forge Energy (FE) from the same solar parts as its heat. The generators and batteries compress in the same tiers as the panels, cells and hearths. Copperline Conduits carry FE on the same segments as heat and items.

The Copperline pack contains no other mod that uses FE yet. The electric lights in the next phase will be its first consumers. Until then a generator fills batteries.

## Generators (4× a tier)

| Generator | Recipe | Output |
| --- | --- | ---: |
| Solar Generator | crafting table: 1 Solar Thermal Panel, 2 copper sheets, 1 electron tube, 2 andesite alloy, 1 redstone | 20 FE/t in full sun |
| Concentrated Solar Generator | Project Table: 4 generators, 2 quartz, 2 redstone, 1 lapis block | 80 FE/t |
| Radiant Solar Generator | 4 Concentrated, 2 quartz blocks, 2 redstone blocks, 1 glowstone | 320 FE/t |
| Master Solar Generator | 4 Radiant, **4 diamonds**, 1 lapis block | 1,280 FE/t |
| Glowstone Core Generator | crafting table: 4 Solar Generators, 1 Glowstone Core, 2 electron tubes, 1 Battery, 1 redstone block | 60 FE/t, day and night |
| Concentrated Glowstone Core Generator | Project Table: 4 generators, 2 Glowstone Cores, 2 redstone, 1 lapis block | 240 FE/t |
| Radiant Glowstone Core Generator | 4 Concentrated, 2 Glowstone Cores, 2 quartz blocks, 1 glowstone | 960 FE/t |
| Master Glowstone Core Generator | 4 Radiant, **4 diamonds**, 1 lapis block | 3,840 FE/t |

A **solar generator** is a photovoltaic panel. Like a thermal panel, it needs open sky above it. Its output follows the sun: none at night, less in rain and storms. A **glowstone core generator** lights its sealed cells from inside, the way a Solar Hearth does. It makes the same FE day and night, under a roof or deep underground.

The Project Table plans need the **Solar array** lesson, like the other solar tiers.

## Batteries (5× a tier)

| Battery | Recipe | Stores | In / out |
| --- | --- | ---: | ---: |
| Battery | crafting table: 1 Insulated Thermal Cell, 4 copper sheets, 4 redstone | 200k FE | 400 FE/t |
| Reinforced Battery | Project Table: 5 batteries, 2 redstone, 2 quartz | 1M FE | 2k FE/t |
| Industrial Battery | 5 Reinforced, 2 redstone blocks, 2 lapis blocks | 5M FE | 10k FE/t |
| Master Battery | 5 Industrial, **2 diamonds**, 2 obsidian | 25M FE | 50k FE/t |

A battery is a rewired thermal cell with brass trim. Its lamp gauge brightens as it fills, and a comparator reads its charge. A redstone signal holds the charge in reserve, but the battery still accepts charge. **A battery keeps its charge** when it is mined. When you compress charged batteries, the new battery holds their combined charge.

## Connecting

A generator sends FE into a battery or machine it touches, and into any Copperline Conduit it touches. A solar generator connects on its sides and bottom, never through its face to the sky. Conduits draw an arm to every block with an FE port.

Generators serve **machines and lights first**, and batteries take what is left. Batteries discharge only into machines and lights, never into another battery. That way, two batteries on one line keep their own charge. Wrench a conduit arm to close that face to FE, heat and items at once.

## Turn the refinery into a power plant

Use a generator of any tier on the Advanced Refinery, or crouch-use it, to install it. The refinery then sends FE out of its four sides and bottom into conduits, batteries and machines. A glowstone core generator works anywhere. A solar generator in the refinery still needs open sky above the refinery. The generator runs whether or not the refinery is working, and it works alongside an installed Solar Hearth.

The plant screen's **Hearth** button returns the hearth first, then the generator. The button reads **Generator** when only a generator is fitted. Resetting an empty refinery also returns it.
