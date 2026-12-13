# Developing clockwork equipment

Copperline equipment keeps its identity while you repair, invest in and modify it. The initial set contains a copper Clockwork Helmet, Chestplate, Leggings and Boots, a Spring Anklet, a Survey Lens and a Rotor Harness.

## Fit and develop your gear

Craft the armor with the familiar armor patterns using copper ingots. Starting protection is 2 / 5 / 4 / 1. Enchant it normally. At its last durability point it becomes worn and loses protection until repaired. It follows the world's normal death and dropped-item rules.

Open **Equipment** at any Project Table or Advanced Refinery. Basic copper repair, copper investment and Armor Laminate do not require a module; advanced materials and harness fittings still require the Toolmaking Module. Put equipment in the tool slot and copper in the material slot to preview repair. The investment switch chooses permanent improvement instead. The result preview names the operation and material cost before payment. Copper repairs 80 wear per ingot at this bench. An anvil also accepts copper and enchanted books. Combining two developed items in an anvil, grindstone or crafting grid is blocked because it would discard one item's identity and investment history. Single-item grindstone disenchanting still works.

Materials use the existing Omni-Tool material data map. Each investment adds durability with diminishing returns, up to 32 investments. Every four investments of the same material increase its next cost by one ingot. Armor also gains bounded protection, with a default bonus cap of two armor points per piece. Enough investment and experience promote its material core and add bounded toughness.

Exploring a previously unvisited chunk grants one exploration XP to each equipped piece. Hostile damage grants protection XP to working armor. Revisiting chunks and standing idle grant neither. Rank is `floor(sqrt(exploration + protection) / 4)`, capped at 12. An item starts with one fitting slot and gains one every three ranks, up to five. Tooltips show experience, rank, investments, core and capacity.

| Fitting | Compatible equipment | Effect per fitting |
| --- | --- | --- |
| Armor Laminate | Clockwork armor | +0.25 armor, within the shared protection cap |
| Flight Governor | Rotor Harness | +8% level travel speed, up to three fittings |
| Spring Expander | Rotor Harness | First gives 4× spring capacity, second gives 16× |

Each fitting occupies one slot. Incompatible equipment refuses a fitting without taking payment.

For this testing build, new and existing players also receive a [one-time armor and Work Belt allowance](playtest-equipment.md). The server option can disable future delivery for ordinary Survival balance.

## Accessory slots

The demo pins **Curios 9.6.1 for NeoForge 1.21.1**. Copperline adds one Back, Feet and Charm slot. Create supplies a Head slot. Equip the Rotor Harness on your back, Spring Anklet at your feet and Survey Lens as a charm. The anklet gives half a block of additional step height and +0.025 walking speed. The lens reveals Ada's compass elevation earlier and increases a new survey site's discovery reward from eight to ten exploration XP.

Create goggles work in the Head accessory slot while you wear a helmet and chest armor. The native client recognized the goggles during the flight trial. Open Curios through its inventory button or configured key.

Curios is optional for Copperline itself. Without it, use an empty vanilla chest slot for the harness and hold an anklet or lens in the offhand. Only one canonical equipped stack supplies each ability. Removal releases its ability on the next server check.

## Wind the spring

Put a **Spring Cell** in Equipment at a turning Advanced Refinery fitted with the Toolmaking Module. The bench also winds an assembled harness. It requires at least 32 RPM and stops without drive or when overstressed. Winding machinery adds four SU per RPM to the station's stress demand. Default charge rate is 0.5 drive units per RPM per tick, capped at 256 per tick.

Cells hold 24,000, 96,000 and 384,000 drive units. Compress four cells with brass sheets and a large cog into a Spring Cell Matrix; compress four matrices with steel and a Precision Mechanism into a Spring Cell Core. Charge and constituent components survive crafting. Drive units are distinct from thermal joules and Create stress capacity.

## Fly the Rotor Harness

Use JEI for the integration recipe. String goes above a Clockwork Chopper, brass sheets flank it and a Spring Cell goes below. The craft retains the chopper's name and custom components, cell charge and a serialized record of both constituents. The current chopper has no cargo hold or passenger inventory to transfer. The result is one wearable device.

| Action | Default control |
| --- | --- |
| Engage or disengage | G |
| Move and steer | W / A / S / D and mouse look |
| Climb or descend | Space / X |
| Hover | Release movement and lift controls |
| Change gear | V cycles Survey, Cruise and Express |

Find these bindings under **Copperline Flight**. Default level speeds are 3.2, 5.8 and 8.6 blocks per second before governors. Activation costs 32 drive units. Survey costs 16 per tick, Cruise 26 and Express 36. A full base spring gives about 75, 46 or 33 seconds respectively. Plan short hops and fit expansion before long expeditions. The larger, faster Chopper retains its independently powered vehicle role.

Activation needs a repaired equipped harness, enough charge and a living player outside water, Elytra flight and vehicles. Depletion, unequipping or a dimension transition releases harness flight. Airborne shutdown supplies ten seconds of Slow Falling. Engage flight again after a transition. This landing aid cannot rescue every void crossing. The controller preserves any flight permission the player already had.

![Native survival flight with full armor and the back-mounted rotor](evidence/equipment/rotor-harness-flight.png)

![Curios slots beside the armor inventory](evidence/equipment/curios-equipment-slots.png)

## Implementation and authoring

`EquipmentProgress` owns identity, investments, discipline XP and fittings in `CopperEquipment` custom data. Operations copy the original stack and mutate their own keys, retaining enchantments and other mods' components. `EquipmentAssemblyRecipe` wraps native shaped crafting with constituent records and aggregate-charge overflow refusal. Use serializer `mycraft:equipment_assembly` for recipes consuming charged equipment. Ordinary shaped crafting loses input state.

`DriveBattery` accounts for stored work. `EquipmentCurios` loads only when Curios is present and reads the live designated slot directly. This avoids a stale lookup keeping an unequipped ability active. Server tests also run without Curios. `ClockworkFlight` is shared with the Chopper. The server owns activation, validation, mode and charge. The client predicts the same course and suppresses vanilla flight acceleration while the harness is active. Tracking packets animate the rotor for nearby players.

Balance settings live under `equipment` in the server configuration. Material definitions use the Omni material data map. Add fitting compatibility deliberately in `EquipmentProgress.plan`, with an explicit effect cap and tooltip. Do not accept a fitting that does nothing on its target.

The armor currently uses Minecraft's iron geometry and texture with copper item icons. Custom armor meshes, removable harness engines, battery swaps while worn and team charging remain future work. Mobile golem engines and rear-coupled docks are tracked in [Mobile golem power](mobile-golem-power.md).
