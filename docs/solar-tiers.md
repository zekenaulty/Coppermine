# Compressed solar panels and thermal cells

Solar Thermal Panels and Insulated Thermal Cells compress the way water mills do. Each **panel** tier packs four panels of the tier below. Each **cell** tier packs five cells of the tier below. A compressed block counts as all the blocks inside it, so it joins a conduit network exactly as they would.

The same panels and cells also make FE generators and batteries in matching tiers: see [FE power from the solar line](fe-power.md).

All six plans are made at a Project Table. They need the **Solar array** lesson, which you earn by focusing a Solar Heat Receiver to Kindled.

## Panels (4× a tier)

| Panel | Project Table plan | Worth | Full sun |
| --- | --- | ---: | ---: |
| Solar Thermal Panel | crafting table | 1 panel | 1 kW |
| Concentrated Solar Panel | 4 panels, 2 quartz, 2 redstone, 1 lapis block | 4 | 4 kW |
| Radiant Solar Panel | 4 Concentrated, 2 quartz blocks, 2 redstone blocks, 1 glowstone | 16 | 16 kW |
| Master Solar Panel | 4 Radiant, **4 diamonds**, 1 lapis block | 64 | 64 kW |

One Radiant panel alone holds a receiver at Kindled (9 kW). One Master panel holds two receivers at Seething (24 kW each).

## Thermal cells (5× a tier)

| Cell | Project Table plan | Worth | Stores | Charge / discharge |
| --- | --- | ---: | ---: | ---: |
| Insulated Thermal Cell | crafting table | 1 cell | 1,800 kJ | 24 / 12 kW |
| Reinforced Thermal Cell | 5 cells, 2 redstone, 2 quartz | 5 | 9,000 kJ | 120 / 60 kW |
| Industrial Thermal Cell | 5 Reinforced, 2 redstone blocks, 2 lapis blocks | 25 | 45,000 kJ | 600 / 300 kW |
| Master Thermal Cell | 5 Industrial, **2 diamonds**, 2 obsidian | 125 | 225,000 kJ | 3,000 / 1,500 kW |

**Stored heat is kept.** Compress charged cells and the new cell holds their combined heat. A mined cell still carries its charge, as before. Standby loss scales with the cells inside, so a compressed cell loses heat at the same rate as the cells it replaced.

## Solar Hearths

A **Solar Hearth** packs sealed solar panels, a **Glowstone Core** that lights them, a thermal cell and a heat emitter into one block. Put a Basin, Steam Boiler or Integrated Kiln on top, and it heats it by itself: no separate panels, conduits, cell or receiver.

**It needs no sky.** The core lights the panels from inside, so a hearth gives the same heat day and night, in any weather, under a roof or deep underground. That makes it the Stone Block world's first route to Kindled heat, and so to brass. Glowstone light is weaker than the sun: the six panels in a first hearth give a steady 10 kW.

**Glowstone Core:** four glowstone dust, four copper sheets and a glass at a crafting table. Glowstone dust comes from Luminous Grit (Copper Mesh at the refinery), so nothing in a first hearth needs brass.

| Hearth | Plan | Steady output | Stores |
| --- | --- | ---: | ---: |
| Solar Hearth | crafting table: 6 Solar Thermal Panels, 1 Glowstone Core, 1 Solar Heat Receiver, 1 Insulated Thermal Cell | 10 kW | 1,800 kJ |
| Concentrated Solar Hearth | Project Table: 4 hearths, 2 cores, 2 redstone, 1 lapis block | 40 kW | 7,200 kJ |
| Radiant Solar Hearth | Project Table: 4 Concentrated, 2 cores, 2 quartz blocks, 1 glowstone | 160 kW | 28,800 kJ |
| Master Solar Hearth | Project Table: 4 Radiant, **4 diamonds**, 1 lapis block | 640 kW | 115,200 kJ |

The three Project Table plans need the **Solar array** lesson. A first Solar Hearth reaching Kindled teaches that lesson, just as a receiver does.

What each tier does on its own:

- **Solar Hearth:** Kindled, banking the last 1 kW.
- **Concentrated:** Seething, with 16 kW to spare.
- **Radiant:** Seething for itself and five more receivers over conduits.
- **Master:** Seething for itself and 25 more receivers: a whole foundry.

Every hearth joins a conduit network on any side but its top, counting as a steady source, a cell and one receiver. Touching hearths pool their heat, and a hearth can run plain receivers elsewhere through conduits.

- **Wrench** a hearth or a separate Solar Heat Receiver to cap its heat at Seething, Kindled or Smouldering. Both use the same cycle. The limit is shown in inspection and goggles and survives saving, mining and replacement. A capped endpoint takes no more than its cap, leaving the remaining power for storage or other receivers.
- **For brass, choose Kindled (9 kW).** A receiver left at the default Seething limit may draw 24 kW from a charged cell bank even when the recipe only needs ordinary heat. Nine clear-sky base panels meet the 9 kW demand with no charging surplus. More panels or a pause are needed to refill the reserve. Three full base cells hold 5,400 kJ: at Kindled they give about 590 seconds with their combined 150 W standby loss; at Seething they give about 224 seconds. These estimates assume one receiver, no sunlight, no other loads and continuous 20 TPS.
- **Redstone** pauses the emitter, and the whole output goes into the cell.
- **Mining** a hearth keeps its stored heat in the item. Compressing charged hearths adds their heat together.
- **A comparator** reads how full it is.
