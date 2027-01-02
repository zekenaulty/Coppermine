# Developing clockwork equipment

Coppermine equipment keeps its identity while you repair, invest in and modify it. The initial set contains a copper Clockwork Helmet, Chestplate, Leggings and Boots, a Spring Anklet, a Survey Lens and a Rotor Harness. The armor develops from a copper mechanical suit into an articulated, illuminated shell with additional cogwork and fittings.

## Fit and develop your gear

Craft the armor with the familiar armor patterns using copper ingots. Starting protection is 2 / 5 / 4 / 1. Enchant it normally. At its last durability point it becomes worn and loses its armor, toughness and fitting bonuses until repaired. Existing enchantments remain on the item and follow vanilla enchantment rules. It follows the world's normal death and dropped-item rules.

Open **Equipment** at any Project Table or Advanced Refinery. Basic core repair, copper or tin investment, Armor Laminate and Service Lining need no module. Advanced materials, Impact Dampers and harness fittings require the Toolmaking Module. Put equipment in the tool slot and copper in the material slot to preview repair. The investment switch chooses permanent improvement instead. The result preview names the operation or fitting before payment. Each loose unit of the current core material repairs 80 wear at this bench. An anvil also accepts that material and enchanted books. Combining two developed items in an anvil, grindstone or crafting grid is blocked because it would discard one item's identity and investment history. Single-item grindstone disenchanting still works.

### Investing in armor

Each material has its own price and progress on each piece. You can invest in iron, switch to copper and keep both sets of gains. Hold **Ctrl** over the piece for the payment history, pending cores and next prices. The bench uses the same Omni-Tool material data map. The [Clockwork Flintlock and Clockwork Shotgun](clockwork-flintlock.md#metal-investments) develop each material independently, like armor.

The **Rotor Harness, Spring Anklet and Survey Lens** follow the same per-material rule. Even a piece with 32 earlier investments can still improve. On these accessories, look for an increase in **maximum durability** or progress toward a higher core. Armor, toughness, damage and enchantability on the material give these pieces no benefit. Gold alone won't help. If the preview says there is no gain, keep your payment and try a different metal.

For example, fit a Toolmaking Module and offer an iron block to a fresh accessory. One step raises maximum durability from **300 to 330** and returns **8 iron ingots**. Shift-click the result to buy the first four steps together instead. They cost **8 iron** in total, return **1 ingot**, raise maximum durability to **389** and pay for the iron core. At rank 2 the core activates automatically. A core-only payment advances that metal's price and repeat curve without adding a stat investment. Investing preserves wear and stored charge. Winding a harness at a powered refinery is a separate operation.

With default settings the first four steps of a material cost **1, 2, 2, 3** loose items, and each later step costs a little more. For durability and enchantability, a repeat contributes 80% of the previous step's potential.

**Armor and toughness work the other way round (#1007).** Early steps add a little, and each stage adds more per step until one tier III block has gone into a metal:

| Net cost of one metal on one piece | Steps | Iron armor | Copper armor | Steel toughness |
| ---: | ---: | ---: | ---: | ---: |
| 8 (one block) | 4 | +0.02 | +0.004 | +0.016 |
| 80 (one tier I block) | 16 | +0.11 | +0.022 | +0.088 |
| 728 (one tier II block) | 52 | +0.47 | +0.094 | +0.376 |
| 6,560 (one tier III block) | 160 | +2.09 | +0.418 | +1.672 |
| 59,048 (one tier IV block) | 484 | +2.9 | +0.58 | +2.32 |

Each block returns one item of change. Diamond adds armor and toughness and each of its steps counts as two. Netherite counts as three. Nothing past the tier IV column adds armor, so the bench refuses it.

Metals, training and laminate together can add up to **3.75 armor** to a piece, and cores and metals up to **3 toughness**. The armor bar is full at 20, but Minecraft keeps counting to 30. Armor and toughness past a full bar reduce heavy hits. With a full bar either way, a 30-damage hit takes about 15 from the strongest suit available before this change and 6 from the strongest suit now. The preview shows what a 30-damage hit would take before and after, without enchantments or guard skills. No suit blocks more than 80% of a hit, and damage that ignores armor still ignores it.

Armor you earned before this change keeps its value. The next step of each metal continues from the number of steps you already paid.

On armor, each attempt checks for a real increase to maximum durability, enchantability, armor or toughness after caps and rounding. A payment can also advance a higher core. If neither is possible, the bench refuses that step for free. Another metal can still help. Training or a change in other bonuses can change which steps help.

Hover over the result for the price and the piece's gain. For example, at rank 12 a chestplate with 31 iron steps and no other improvements can spend **17 iron** to add **0.01 armor**. Effective armor uses the floor of the whole equipped total. The same step can leave that number unchanged or push a mixed suit from 16 to 17. The choice is yours. A piece on the bench has no immediate effect on equipped armor. Worn-out armor needs repair.

Hold **Shift** to preview a batch. Blocks and compressed blocks pay their loose value and the bench returns the excess as change. Leave room for the result and change. A batch stops at the first unaffordable or ineffective step. On modified servers very long purchases can take several clicks. Each armor or accessory quote covers at most 256 steps, with progress retained between clicks.

Bronze, steel and iron each require four payments and rank 2. Diamond requires three payments and rank 4. Netherite requires one payment and rank 6. Prepaying a core reserves promotion when you train. Several eligible cores at the same tier resolve in resource ID order when training catches up. An active core never switches to another at the same tier. Only promotion changes the core tint. Training controls Marks, and the armor and toughness bonus caps above still apply.

Charting a new chunk grants one exploration XP to each equipped piece. Walking inside the Hub’s claimed teaching area grants none. Health actually lost can grant **2 Defense XP per damage point**, up to **16 once per tick**. Hostile monster hits keep that rate. Other damage, including falls, fire, lava and drowning, draws on a [shared allowance](combat-tactics.md#repeated-injuries) on Normal, Expert and Extreme. By default it holds 24 points and recovers one every 100 ticks. Fractions accumulate in the player's saved practice ledger until they make a whole point, so tiny hits do not each round up to a full award; damage beyond the per-hit cap is not banked. Each whole player award also trains each usable Clockwork armor piece worn for that hit. The player's award does not multiply with the number of pieces. Blocked, canceled, fully absorbed and zero-health-loss hits grant no practice; creative, spectator and fake players do not train. A lethal hit counts only health actually lost, and an armor piece's final usable hit still trains it. Later rank growth preserves its worn condition until repaired.

Revisiting chunks and standing idle grant no equipment practice. Rank remains `floor(sqrt(exploration + protection) / 4)`, capped at 12, preserving existing saves. Each rank adds **12 durability**. Armor also gains **0.05 armor** per rank within the configured improvement cap. Typed materials add twice their weighted durability, rounded after summing. Only older untyped credits use `floor(sqrt(units) × 40)`. Existing larger custom durability is retained. Tooltips show separate defense/exploration practice, the next rank's XP requirement, core, investments, installed fittings, and compatible choices.

### Five visible stages

| Stage | Equipment rank | Combined equipment XP | Fitting slots | Visual development |
| --- | --- | --- | --- | --- |
| Mark I | 0–2 | 0 | 1 | Copper faceplate, teal eyes, chest flywheel, articulated plates and boots |
| Mark II | 3–5 | 144 | 2 | Extra brass bindings and shoulder trim |
| Mark III | 6–8 | 576 | 3 | Temple cog, drive stays, exposed arm and leg mechanisms |
| Mark IV | 9–11 | 1,296 | 4 | Reinforced crown, shoulder caps and heavier plates |
| Mark V | 12 | 2,304 | 5 | Further brass ribs, crown detail and small teal lamps |

These are stages of the same registered items. Material-core colors appear on the faceplate and selected
metalwork; each stage also has its own plate palette. Applied laminate, lining and dampers add physical
details and icon overlays. Working gears turn and pistons respond to movement. Worn armor has fractures,
dim lamps and stopped mechanisms. Minecraft still supplies the limb pose, armor-slot visibility and
enchantment glint, including on armor stands.

The player also has a separate [Defense skill tree](skill-trees.md). Open **Skills** with K or the inventory
button, then select **Defense**. Spending that XP buys passive protection, knockback resistance, armor,
maintenance and diminishing toughness mastery; it never lowers the armor item's stage or practice.

### What fittings are for

A fitting is a crafted physical upgrade, not a gem slot waiting for an unspecified item. Put supported
equipment on the left of the Equipment bench and the fitting in the material slot, then take the preview.
The item's tooltip and the empty material slot list compatible choices. JEI includes recipes and
explanation pages for equipment and fittings.

| Fitting | Compatible equipment | Effect per fitting | Limit | Bench requirement |
| --- | --- | --- | --- | --- |
| Armor Laminate | Clockwork armor | +0.25 armor, within the shared protection cap | 3 | Plain Project Table |
| Service Lining | Armor, Spring Anklet, Survey Lens, Rotor Harness | +25% equipment exploration XP and 10% less wear | 3 | Plain Project Table |
| Impact Damper | Clockwork armor | +4 percentage points knockback resistance | 3 | Toolmaking Module |
| Flight Governor | Rotor Harness | +8% level travel speed | 3 | Toolmaking Module |
| Spring Expander | Rotor Harness | First gives 4× spring capacity, second gives 16× | 2 | Toolmaking Module |

Each fitting occupies one slot. Incompatible equipment refuses a fitting without taking payment.
Service Lining carries fractional exploration gains between new chunks: one lining adds one equipment
XP after four new chunks. It does not multiply the player's exploration or Defense rewards. Its wear
savings also carry fractions through native item saves and combine with Careful Maintenance. Worn
equipment receives no active fitting benefits. Fittings remain installed when repaired.

For this testing build, new and existing players also receive a [one-time armor and Work Belt allowance](playtest-equipment.md). The server option can disable future delivery for ordinary Survival balance.

## Accessory slots

The pack pins **Curios 9.6.1 for NeoForge 1.21.1**. Coppermine adds Back, Feet, Charm and Belt slots. Create supplies a Head slot. Equip the Rotor Harness on your back, Spring Anklet at your feet, Survey Lens as a charm and Work Belt at your waist. The anklet gives half a block of additional step height and +0.025 walking speed. The lens reveals Ada's compass elevation earlier and increases a new survey site's discovery reward from eight to ten exploration XP.

Create goggles work in the Head accessory slot while you wear a helmet and chest armor. The native client recognized the goggles during the flight trial. Open Curios through its inventory button or configured key.

Curios is optional for Coppermine itself. Without it, use an empty vanilla chest slot for the harness or Work Belt and hold an anklet or lens in the offhand. Only one canonical equipped stack supplies each ability. Removal releases its ability on the next server check. The worn Work Belt displays linen pouches, a buckle and the installed magnet tier; Curios' belt visibility toggle controls that layer.

### One bag: the Work Belt

The Work Belt now uses the former linen field bag's icon. Its three magnet upgrades have upright U-shaped
icons and distinct steel, gold and violet/teal palettes. New recipes, shops, creative tabs and JEI expose
the Work Belt; the separate Linen Field Bag is retired.

Existing field bags retain a hidden compatibility item so saves can load safely. Carrying one converts
it into a Work Belt only after all its contents fit. A converted bag receives enough counted storage
pages for every distinct item variant, retains its name/lore/custom components, and preserves old custom
data in an archive if keys overlap belt storage. A bag containing an unsupported container remains
whole and usable; empty it to finish conversion. Existing villager offers retain their prices, uses,
demand and trade flags while their bag output becomes a Work Belt. Each purchased belt receives its
own identity when used.

## Wind the spring

Put a **Spring Cell** in Equipment at a turning Advanced Refinery fitted with the Toolmaking Module. The bench also winds an assembled harness. It requires at least 32 RPM and stops without drive or when overstressed. Winding machinery adds four SU per RPM to the station's stress demand. Default charge rate is 0.5 drive units per RPM per tick, capped at 256 per tick.

Cells hold 24,000, 96,000 and 384,000 drive units. Compress four cells with brass sheets and a large cog into a Spring Cell Matrix; compress four matrices with steel and a Precision Mechanism into a Spring Cell Core. Charge and constituent components survive crafting. Drive units are distinct from thermal joules and Create stress capacity.

## Fly the Rotor Harness

Use JEI for the integration recipe. String goes above a Clockwork Chopper, brass sheets flank it and a Spring Cell goes below. The craft retains the chopper's name and custom components, cell charge and a serialized record of both constituents. The current chopper has no cargo hold or passenger inventory to transfer. The result is one wearable device.

| Action | Default control |
| --- | --- |
| Engage or disengage | H |
| Move and steer | W / A / S / D and mouse look |
| Climb or descend | Space / X |
| Hover | Release movement and lift controls |
| Change gear | V cycles Survey, Cruise and Express |

Find these bindings in **Options → Controls → Key Binds** by searching for `rotor`, or `coppermine` for every key the mod adds. Engage was G until #535, which clashed with Curios. The first time you join a world after updating, a saved G that also opens Curios moves to H once, and chat says so. It stays on G if Curios uses another key or a modifier such as Ctrl+G, or if you already use H for something else. A G you choose afterwards is kept. If another action shares the key, the first press each session names it in chat. Default level speeds are 3.2, 5.8 and 8.6 blocks per second before governors. Activation costs 32 drive units. Survey costs 16 per tick, Cruise 26 and Express 36. A full base spring gives about 75, 46 or 33 seconds respectively. Plan short hops and fit expansion before long expeditions. The larger, faster Chopper retains its independently powered vehicle role.

Activation needs a repaired equipped harness, enough charge and a living player outside water, Elytra flight and vehicles. If it can't start, the message above the hotbar says which of these to fix. A new harness has only the charge of its Spring Cell, so [wind it](#wind-the-spring) first. Depletion, unequipping or a dimension transition releases harness flight. Airborne shutdown supplies ten seconds of Slow Falling. Engage flight again after a transition. This landing aid cannot rescue every void crossing. The controller preserves any flight permission the player already had.

![Native survival flight with full armor and the back-mounted rotor](evidence/equipment/rotor-harness-flight.png)

![Curios slots beside the armor inventory](evidence/equipment/curios-equipment-slots.png)

## Implementation and authoring

`EquipmentProgress` owns identity, investments, discipline XP and fittings in `CopperEquipment` custom data. Operations copy the original stack and mutate their own keys, retaining enchantments and other mods' components. `EquipmentAssemblyRecipe` wraps native shaped crafting with constituent records and aggregate-charge overflow refusal. Use serializer `coppermine:equipment_assembly` for recipes consuming charged equipment. Ordinary shaped crafting loses input state.

Armor and accessories keep old `Units`, `MetalBonuses` and `MetalOffsets` untouched. The original 32-step clamps and untyped remainder apply only to those fields. `Investments` counts all paid positions by item ID. `ArmorCredits` holds consecutive runs of new stat credits as zero-based, half-open integer pairs by item ID. For example, three original iron gains followed by a fourth core-only payment leave position 3 uncredited. A fifth payment that earns stats appends `[4,5)` and uses the fifth price and weight. Armor pieces now leave `ArmorCredits` frozen at the earlier 80% curve and record new credits the same way in `ArmorGrowth`, valued by `ArmorCurve` at the actual payment position. Reading an old item adds no fields. The `armor_investment` GameTests load seven original item records, including a synthetic legacy control.

`DriveBattery` accounts for stored work. `EquipmentCurios` loads only when Curios is present and reads the live designated slot directly. This avoids a stale lookup keeping an unequipped ability active. Server tests also run without Curios. `ClockworkFlight` is shared with the Chopper. The server owns activation, validation, mode and charge. The client predicts the same course and suppresses vanilla flight acceleration while the harness is active. Tracking packets animate the rotor for nearby players.

Balance settings live under `equipment` in the server configuration. `armorMilestones`, `armorImprovementCap` and `toughnessImprovementCap` set the armor curve. `armorImprovementCap` replaces `armorBonusCap`, whose saved value is no longer read. `python3 scripts/armor_curve.py` reprints the comparison tables. Material definitions use the Omni material data map. Add fitting compatibility deliberately in `EquipmentProgress.plan`, with an explicit effect cap and tooltip. Do not accept a fitting that does nothing on its target.

`ArmorAppearance` is a read-only projection of saved equipment state. `ClockworkArmorModel` supplies the
articulated shell through NeoForge's armor extension; `ClockworkArmorItemModel` selects authored icon
layers without adding duplicate JEI items. Regenerate armor assets with `scripts/art/clockwork_armor.py`,
fitting assets with `scripts/art/equipment_fittings.py`, and belt assets with `scripts/art/work_belt.py`.
Removable harness engines, battery swaps while worn and team charging remain future work. Mobile golem
engines and rear-coupled docks are tracked in [Mobile golem power](mobile-golem-power.md).

Native screenshots, gameplay tests, review findings and the production artifact receipt are recorded in
[Clockwork armor validation](evidence/clockwork-armor/README.md).
