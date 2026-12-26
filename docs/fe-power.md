# FE power from the solar line

Generate Forge Energy (FE) with sunlight, glowstone, water or fuel. Generators and batteries compress into higher tiers. Coppermine Conduits carry FE on the same segments as heat and items.

Electric lights and the optional Electric Kiln Heater use this power. A factory can still run on shafts and furnace fuel alone.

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

**Solar and glowstone generators also turn a shaft.** A Create shaft below one turns at 32 RPM while the generator makes power. It gets 32 SU of capacity for every FE/t, so a first glowstone core generator supplies 1,920 SU and a Master solar generator up to 40,960 SU in full sun. The FE is made in full alongside the rotation. A solar generator's capacity follows the sun in eighths, and its shaft stops at night. A generator fitted inside the Advanced Refinery makes FE only.

## Dispatchable fuel

A [Fuel Generator](fuel-generators.md) supplies 40 FE/t from coal or charcoal. Its concentrated tier supplies 160 FE/t, enough for one electric kiln at its 128 FE/t peak. Connect a horizontal face and apply redstone to pause it. A full buffer stops fuel use. Higher tiers increase the rate at the same energy per coal. Fuel units make FE only.

## Water dynamos

Each water mill has a **water dynamo** version: the same mill with a brass generator hatch. Craft one from its mill, an electron tube and two Red Alloy Wire. It turns its shaft exactly as the mill does, with the same gears, current and sealed reservoir. While it turns it also makes FE, one FE/t for every 32 SU of rated capacity:

| Dynamo | FE/t |
| --- | ---: |
| Compact Water Dynamo | 32 |
| Heavy Water Dynamo | 64 |
| Advanced Compact Water Dynamo | 128 |
| Advanced Heavy Water Dynamo | 256 |
| Industrial Compact Water Dynamo | 512 |
| Industrial Heavy Water Dynamo | 1,024 |

FE leaves through its top and the two sides beside the shaft. A dynamo makes power even while a stronger network back-drives it. The Advanced Refinery's engine racks take plain mills only.

## Batteries (5× a tier)

| Battery | Recipe | Stores | In / out |
| --- | --- | ---: | ---: |
| Battery | crafting table: 1 Insulated Thermal Cell, 4 copper sheets, 4 redstone | 200k FE | 400 FE/t |
| Reinforced Battery | Project Table: 5 batteries, 2 redstone, 2 quartz | 1M FE | 2k FE/t |
| Industrial Battery | 5 Reinforced, 2 redstone blocks, 2 lapis blocks | 5M FE | 10k FE/t |
| Master Battery | 5 Industrial, **2 diamonds**, 2 obsidian | 25M FE | 50k FE/t |

Take a charged base Battery with you in a [Work Belt charger](belt-workshop.md#charge-equipment-from-the-belt). Choose the slots to supply and a reserve. A shared 32 FE/t can power compatible equipment or wind a Spring Cell or Rotor Harness at up to eight drive units per tick.

A battery is a rewired thermal cell with brass trim. Its lamp gauge brightens as it fills, and a comparator reads its charge. A redstone signal holds the charge in reserve, but the battery still accepts charge. **A battery keeps its charge** when it is mined. When you compress charged batteries, the new battery holds their combined charge.

## Electric Kiln Heater

A busy **Integrated Kiln** can spend FE to nearly halve its batch time. If you have a turning shaft and time to spare, the **Thermal Exchanger** keeps cooking without a running fuel or electricity bill.

1. Learn the kiln and fan blasting lessons. At the Project Table put a drained Thermal Exchanger in the center, a base Battery on the left and a brass casing on the right. Place electron tubes above and below and Red Alloy Wire in the corners. Use plain parts. The Battery can carry up to 16,384 FE. Discharge any excess first.
2. Fit the heater directly under the kiln. Its front shows when it works. Supply FE on either side or the back. Set a **side of the kiln to Output** because the heater occupies the bottom outlet. Keep the top for intake.
3. Select **Mech only** to wait for external heat. Power the heater with redstone to hold a batch while loading stock. Charging can continue. Release the signal to start. **Auto** can burn fuel during an outage or redstone pause. **Fuel only** bypasses the heater.
4. Watch the intake highlights, charge bar and heat button. Hover for the reason a batch is waiting. A comparator reads the heater's charge from 0 to 15. Mining returns its remaining FE.

The heater buys up to two progress units per tick at **64 FE each**. It advances once when only one step remains or only one is affordable. With Create's usual 150-tick fan setting, a cycle takes 153 units, or **9,792 FE in 77 powered ticks**. A single item pays as much as a full bay. Staging one stack drops the cost to 153 FE per product. Four stacks cost 38.25 FE each for one-to-one recipes. Clear room for the whole batch. Only the products that fit will finish and late arrivals wait for the next cycle.

The heater pauses when no product can fit. Removing every sampled input abandons that batch and its paid work. The heater only runs the standalone kiln. It cannot heat a basin or refinery.

## Connecting

A generator sends FE into a battery or machine it touches, and into any Coppermine Conduit it touches. A solar generator connects on its sides and bottom, never through its face to the sky. Conduits draw an arm to every block with an FE port.

Generators serve **machines and lights first**, and batteries take what is left. Batteries discharge only into machines and lights, never into another battery. That way, two batteries on one line keep their own charge. Wrench a conduit arm, or crouch-use an Omni Tool on it, to close that face to everything at once. To stop FE at one face only, use an Omni Tool on it and switch its energy **Insert** off. An energy face can also **Extract** from storage that does not push by itself. See [Coppermine Conduits](conduits.md).

## Red alloy wire and electric lights

**Red Alloy Wire** is a flat strip that lies on floors, walls and ceilings. Craft eight from a copper ingot between two redstone. Place it against any solid face. Use more wire on a block that already holds wire to add another face to it, the way glow lichen spreads. One block can hold wire on all six faces, and the faces in one block are joined.

Red alloy wire also carries redstone while it carries FE. The first segment takes the source strength and each additional wire step loses one level. Connect a redstone source to one end and a lamp or a conduit signal input to the other. External FE producers can push into a reachable wire face using NeoForge energy storage. The wire passes accepted energy directly to receivers and holds no charge.

**Wire covers.** Right-click the wire with any of the 16 wool carpets. One carpet wraps all the faces in that block. Use another color to swap, or use shears to recover it. Mining the wire returns one cover. The jacket follows your resource pack's wool texture.

- FE still travels through every connected strip, regardless of color. A color boundary never adds a second power path.
- Redstone passes between two bare wires or two wires of the same color. A bare strip next to a covered strip is a signal break. Vanilla components have no color and can deliberately bridge circuits.
- A covered run taps one matching redstone channel on a Coppermine conduit. Match the port color at both input and output. An inverted output on a different color stays off. Bare wire still uses the port's selected color. The conduit carries all 16 channels, so separate station signals can share the trunk. The jacket does not configure station logic.
- A [Channel Switch](conduits.md#channel-switches) or [Channel Button](conduits.md#channel-buttons) powers covered wire only on its own color. One panel can drive several covered runs.
- Fit carpet to the conduit itself for a route label in either casing mode. A yellow band can mark a trunk that carries red, blue and every other channel together. Shears remove the band without changing ports or links.

Two neighboring wires join when they lie in the same plane: floor wire meets floor wire, and wire on a north wall meets wire on that wall above, below or beside it. To turn a corner, give the corner block both faces. For example, lay floor wire and then wall wire in the block at the foot of a wall, and the run climbs. Wire also joins conduits, and anything with an FE port beside it or behind the face it lies on. Mining the block drops one wire per face. A face whose wall is removed drops off on its own.

| Light | Recipe | Lights | Uses |
| --- | --- | ---: | ---: |
| Electric Lamp | 4 copper sheets, 4 wire, 1 glowstone | 16 blocks around | 8 FE/t |
| Electric Lantern | 1 copper sheet over a lantern over 1 wire | 12 | 4 FE/t |
| Simple Lamp (×2) | glass over glowstone dust over a copper sheet | 8 | 2 FE/t |
| Electric Torch (×2) | glowstone dust over 1 wire | 6 | 1 FE/t |

A powered light does more than glow. Like a Feral Flare Lantern, it fills its radius with **invisible light**, about one source every five blocks. Each source goes in the open spot nearest its grid point, so rooms and cave pockets inside the radius are lit as well as open ground. In open air, every spot inside the radius has a block light level of at least 8, so mobs cannot spawn there.

The invisible light never takes the place of a block. Any block or fluid can replace it, and a light puts back missing sources every ten seconds. A light that loses power, gets a redstone signal or is broken takes all of its sources away. A light keeps glowing for one second after its power stops, so it does not flicker between network pushes.

**Try a switched lighting circuit.** Place a glowstone generator, conduit, red-covered wire and Simple Lamp in a row on a solid floor. Label the conduit with yellow carpet. Configure its north port to extract redstone on red, and its wire-facing port to insert redstone on red. Put a redstone block against the north port. The lamp goes dark. Swap the wire to blue and it relights because the red control signal stops at the tap while FE keeps flowing. The yellow trunk label has no effect on either circuit.

Lights take power from wire, conduits, batteries and generators they touch. A lantern stands on a block or hangs under one. A torch and a simple lamp stand on a block.

## Turn the refinery into a power plant

Crouch-use a generator on the Advanced Refinery, or install it from **Components**, to fit it. The rack holds up to 16 generators of any kind and tier, and their output adds up. The refinery then sends FE out of its four sides and bottom into conduits, batteries and machines. A glowstone core generator works anywhere. A solar generator in the refinery still needs open sky above the refinery. Solar and glowstone generators run even while production is paused. A fitted Fuel Generator uses its own stock and pauses with the station. All three can work alongside an installed Solar Hearth.

Batteries fit the same way, up to 16 of any tier, and keep their charge. They store what the generators make that nobody on the line takes, and conduits and other sources can charge them. They power the line's machines and lights when the generators can't, but never fill another battery. A battery comes back out with its charge, as when you break a placed one.

Generators and batteries fit placed refineries only. Use **Components** to eject them; Eject returns the last one fitted. The plant screen's **Hearth** button returns the hearth first, then a generator. Resetting an empty refinery returns everything. See [Energy racks](refinery-components.md#energy-racks-161) for ThermoCells and the full rules.

## The Power Line quests

The **Power Line** chapter of the quest book follows this page. It opens after the Quarryworks quest *Skyfire in the basin*. Crafting a Solar Generator, 16 wire and a Glowstone Core Generator completes the item quests. The other quests are signed only by working power: empty your hands and use a lit electric light, a battery that holds charge, or a generator whose shaft below is turning. Open a water dynamo while it makes FE, or fit a generator to the Advanced Refinery. Compressing a Solar Generator and a Battery signs the last two.
