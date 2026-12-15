# Metal gearing plan

Planning proposal drafted 2026-12-14, reconciled with main at `d31f6ed`. The metal-grade system described here is not implemented. This document retains the proposal for design review; merging it does not approve its proposed mechanics. All six decisions at the end remain open and need answers before Phase 1 starts.

## The idea

Shafts, cogwheels, large cogwheels and gearboxes come in metal grades: iron, bronze and steel first, then diamond and netherite. One family of parts does three jobs:

1. **In the world**, a metal part carries more speed than Create's 256 RPM limit. You can plate a placed part where it stands, the way Create applies a casing, or craft plated parts directly.
2. **In recipes**, metal gears are what our machines are built from, as gears are in BuildCraft and Thermal. A machine that needs bronze gears waits until you have bronze.
3. **As explanation**, each grade becomes the place where the pack teaches speed, load, production and power. Every number the player sees follows one rule.

I think it is worth doing. Two cautions shape the plan:

* **Speed alone is not power.** Create charges stress per RPM. A machine at 1,024 RPM does four times the work and draws four times the stress. Faster parts buy compactness, not energy. The power bonus has to come from our own mills keeping their torque as they gear up, and it has to be priced.
* **The main engineering risk is overspeed propagation and recovery.** The Create rotation hook and Copperline's existing Compound Gearbox overspeed check need to be designed and tested together before any new content depends on them.

## The rule

Every kinetic block has a rated speed. Create's blocks, and every other mod's, are rated at Create's maximum (256 RPM by default). A plated part is rated for its metal.

* A part turns only at speeds it is rated for. If the drive reaching it is faster, the part **disengages**: it stops, and the goggles say why. It never pops and drops nothing. It engages again when the drive slows to its rating or when you plate it to a higher grade where it stands.
* A plated part in a slower network turns at that network's speed. Adding or upgrading a part never changes how an existing build behaves. This is how I read "upgraded parts downgrade to the source rotation drive and don't pop off". Decision 1 covers another reading.
* Everything else stays Create: ratios, direction, stress per RPM and overstress. Two drives fighting in opposite directions still pop (decision 6).

`RotationPropagator.propagateNewSource` enforces Create's propagated-speed limit and can destroy the block passing rotation on. Copperline's [Compound Gearboxes](../compound-gearboxes.md) also have an independent check in `CompoundGearboxEntity.tick()` that destroys a gearbox when its internal HIGH speed exceeds `maxRotationSpeed`, even with no neighbor on HIGH. If the recommended disengagement behavior is accepted, Phase 1 must cover both overspeed paths. Replacing the Create check alone would not fulfill this proposal.

## Grades

| Grade | Plating | Rated RPM | Doublings past 256 | First available |
| --- | --- | ---: | ---: | --- |
| Andesite (Create's parts) | none | 256 | 0 | Start |
| Iron | Iron Sheet | 512 | 1 | Millwright's Ledger (Create press) |
| Bronze | Bronze Sheet | 1,024 | 2 | Toolmaker's Bench (tin from the Iron Mesh, heated mixing) |
| Steel | Steel Sheet | 2,048 | 3 | Toolmaker's Bench (superheated mixing) |
| Diamond | Diamond | 4,096 | 4 | Late game |
| Netherite | Netherite Sheet | 8,192 | 5 | The Nether |

Each grade adds one more large-to-small doubling. That is the same step the [waterwheel doubling train](../waterwheel-gearing.md) already teaches, so every metal reads as one more gear pair. Bronze, steel and netherite sheets already exist in the pack.

I recommend shipping iron, bronze and steel, then playtesting 2,048 RPM before deciding whether diamond and netherite double again (decision 2). Past 2,048, both visuals and per-tick throughput get hard.

Brass, rose gold, tin, zinc and copper stay out of the ladder and keep their current roles. If one of them should be its own grade, that is a small addition later.

## Four bonuses, one rule

Create already prices speed. Stress is stress-per-RPM times RPM, and most processing scales with RPM. The plan extends both sides past 256.

| Effect | Where it comes from | Example |
| --- | --- | --- |
| Speed | The grade's rating | Bronze parts carry 1,024 RPM. |
| Load | Create's own rule, unchanged | A refinery uses 58 SU per RPM: 14,848 SU at 256 RPM, 59,392 SU at 1,024 RPM. |
| Production | Copperline machines scale their work with RPM up to their own rating. Today they stop at 256. | A refinery with a bronze drive at 1,024 RPM does four times the work it does at 256. |
| Power | Copperline mills fitted with metal gear stages keep their torque above 256, so their SU rises with RPM ("overdrive"). Create's own wheels and engines do not. | An Industrial Heavy Mill gives 32,768 SU at 256 RPM and 262,144 SU at 2,048 RPM with steel stages. |

Sources and machines scale together, so a works needs the same number of mills per machine at every grade. Each grade doubles what that works makes. The price of a grade is the plating on every part along the drive path, the stages in every mill and the drive in every machine.

### Overdrive

A **gear stage** is a plated shaft, cogwheel and large cogwheel, fitted to a mill by crouch-using it. Each stage of a metal opens that metal's gear on the mill's screen. A mill needs one stage per first-tier mill packed inside it: 1 for Compact and Heavy, 4 for Advanced, 16 for Industrial. Each mill tier is rated for one more metal: Compact and Heavy up to iron, Advanced up to bronze, Industrial up to steel. That keeps compressing mills worthwhile (decision 3).

| Mill | 256 RPM | Iron, 512 | Bronze, 1,024 | Steel, 2,048 |
| --- | ---: | ---: | ---: | ---: |
| Compact | 1,024 | 2,048 | | |
| Heavy | 2,048 | 4,096 | | |
| Advanced Compact | 4,096 | 8,192 | 16,384 | |
| Advanced Heavy | 8,192 | 16,384 | 32,768 | |
| Industrial Compact | 16,384 | 32,768 | 65,536 | 131,072 |
| Industrial Heavy | 32,768 | 65,536 | 131,072 | 262,144 |

Taking an Industrial Heavy Mill to steel takes 48 stages: about 52 sheets each of iron, bronze and steel. Water dynamos follow their mill, at 1 FE/t per 32 SU.

| Advanced Refinery | 256 RPM | 512 | 1,024 | 2,048 |
| --- | ---: | ---: | ---: | ---: |
| Bare load (58 SU per RPM) | 14,848 | 29,696 | 59,392 | 118,784 |
| Full cog drive (32×) load | 475,136 | 950,272 | 1,900,544 | 3,801,088 |
| Full cog drive, charges per second | 32 | 64 | 128 | 256 |

A full drive needs 14.5 Industrial Heavy Mills of the matching grade at every speed.

**Balance warning.** Overdrive makes today's endgame cheaper. Two steel Industrial Heavy Mills (524,288 SU), geared back down, run a full drive at 256 RPM; today that takes fifteen. That is the lever that takes the pack beyond Create. A server setting, `gearing.overdriveTorque`, would tune it during playtest: 1.0 is full torque, 0 turns overdrive off.

## Parts

**Phase 2, for each grade:** Shaft, Cogwheel, Large Cogwheel, Gearbox (with its vertical item) and Gear Stage.

**Later:** encased shafts and cogwheels in andesite and brass casings, clutch and gearshift. Our shift transmissions use our own block classes, so they take a metal property instead of new blocks.

**Never plated:** belts, chain drives, the rotation speed controller, sequenced gearshifts, bearings, pistons and gantries. They stay at 256 RPM. Create's speedometer and stressometer get an unlimited rating so a gauge placed in a fast line doesn't cut it. Their dials stop at 256, but the goggles show the true speed.

| Part | Crafting | Deployer | Where it stands |
| --- | --- | --- | --- |
| Shaft | 4 shafts + 1 plating → 4 | | 1 plating covers the shaft and up to 3 more in a straight run |
| Cogwheel | cogwheel + 1 plating | cogwheel + 1 plating | 1 plating |
| Large Cogwheel | large cogwheel + 2 plating | | 2 plating |
| Gearbox | gearbox + 4 plating, or 4 plated cogwheels + andesite casing | | 4 plating |
| Gear Stage | plated shaft + plated cogwheel + plated large cogwheel | | crouch-use on a mill |

Any grade can be made from a part of any lower grade. Any old plating is scrapped (decision 4). Plating a placed part swaps the block through `KineticBlockEntity.switchToBlockState`, the call Create's casings use, so the line keeps turning. Picking a part up with a wrench returns the plated item.

## Machines get a drive

Each Copperline kinetic machine gets a **drive**. Its default is andesite, rated 256. To raise the rating, crouch-use a plated gearbox on the machine, the way modules are fitted. The machine's screen or a wrench gives it back. The drive's grade sets the machine's rating, and its work scales with RPM up to that rating. This applies to:

* the Advanced Refinery, which is already a gearbox and passes rotation on;
* golem docks;
* the Cobble Crucible, Roll Crusher, Milling Column, Dry Refiner, Lava Well and Fan Module.

Mills get their speed from gear stages instead. FE generators that turn a shaft keep their current speed in v1.

Create's own processing machines stay at 256 RPM in v1 (decision 5):

* The press and mixer stop speeding up at 512 RPM, and fans stop at 256.
* Belts and moving contraptions behave badly at high speed.

A later phase could rate a short list (press, mixer, millstone, crushing wheel, saw and drill) by attaching the rating to their block entities.

## Gating existing recipes

The chapter order is: Millwright's Ledger → Fanworks → Quarry Works → Toolmaker's Bench → Power Line. Each gate below falls on a step where that metal is already available. Create's own recipes don't change. Anything already built keeps working.

| Recipe | Today | Proposed | Grade | Where it falls |
| --- | --- | --- | --- | --- |
| Industrial Compact Water Mill | 4 Gearboxes | 4 Iron Gearboxes | Iron | End of the Millwright's Ledger |
| Industrial Heavy Water Mill | 2 Gearboxes | 2 Iron Gearboxes | Iron | End of the Millwright's Ledger |
| Twin-source Refinery Works | Gearbox | Iron Gearbox | Iron | Quarry Works |
| Drive Cog Core | 2 Brass Sheets | 2 Large Iron Cogwheels | Iron | Quarry Works |
| Gardener Golem | Cogwheel | Iron Cogwheel | Iron | First golem |
| Compound Cog Core | 2 Iron Sheets | 2 Large Bronze Cogwheels | Bronze | After "Bronze for the bench" |
| Mixer Golem, Press Golem | Cogwheel, Shaft | Bronze Cogwheel, Bronze Shaft | Bronze | Toolmaker's Bench |
| Geared Tool Bearing | Cogwheel | Bronze Cogwheel | Bronze | Toolmaking Module (currently made with iron sheets); bronze would be an additional gate |
| Precision Cog Core | 2 Brass Sheets | 2 Large Steel Cogwheels | Steel | After "Steel" |
| Mechanical Assembly Golem | Cogwheel, Shaft | Steel Cogwheel, Steel Shaft | Steel | Toolmaker's Bench, after "Steel" |
| Industrial Cog Core | 2 Sturdy Sheets | 2 Large Diamond Cogwheels | Diamond | When diamond lands; unchanged until then |

The storage matrices from steel up are made with cog cores, so they follow the cores' grades. Compact and Heavy Mills, the gear trains, the Compound Gearboxes, the Advanced mills, the Roll Crusher and the shift transmissions stay at andesite as entry machines.

## Explaining it in game

* **Goggles drive card** on every rated part and machine:
  * Plated part: "Steel gearing · rated 2,048 RPM · turning 1,024 RPM".
  * Disengaged part: "Andesite shaft · rated 256 RPM · disengaged: its drive turns at 512 RPM · plate it with iron or better".
  * Mill: "Bronze stages 16/16 · gear 1,024 RPM · overdrive ×4 · 131,072 SU".
  * Refinery: "Bronze drive · rated 1,024 RPM · at 1,024 RPM: 4× production, 59,392 SU load".
* **Jade** shows the same first line.
* **JEI** gets an information page per grade. Plating shows under Create's Deploying category.
* **A player guide**, `docs/metal-gearing.md`.
* **A quest chapter** with witnessed facts, like the Power Line chapter:
  * plate a part where it stands;
  * run a line at 512 RPM;
  * find a disengaged part and fix it;
  * overdrive a mill;
  * fit a drive to a machine;
  * reach 2,048 RPM.

## Implementation notes

* **Propagation hook.** A mixin in `RotationPropagator.propagateNewSource` does three things:
  * It wraps the four `getConveyedSpeed` calls. When the receiving part can't take a speed, the pair conveys zero in both directions. Create already skips a pair that conveys nothing, which is the path an open clutch takes.
  * It lifts the two `maxRotationSpeed` reads in that method so Create's own check never fires.
  * It detaches a part that was already turning from a driver that has since sped up past its rating. Create has no hook for that, so an invoker on the private `propagateMissingSource` provides one.

  Create's flicker protection stays.
* **Compound Gearboxes.** If decision 1 adopts disengagement, apply that policy to `CompoundGearboxEntity.tick()` as well. Check the internal HIGH speed after applying the fixed ratio, including when HIGH is unconnected. Preserve the existing ratios and shared stress network. The current Compound Gearbox overspeed tests assert destruction and a returned gearbox; update those expectations only as part of the approved runtime phase.
* **Ratings.**
  * A block data map, `mycraft:kinetic_rating`, maps a block to its RPM. Blocks without an entry fall back to Create's `maxRotationSpeed`.
  * The grades are defined in code. Their ratings can be overridden in server config.
* **Blocks.**
  * Our classes extend Create's `ShaftBlock`, `CogWheelBlock` and `GearboxBlock`, with our own block entity types.
  * Create's visuals hard-code its own partial models (`SHAFT`, `COGWHEEL`, `SHAFTLESS_LARGE_COGWHEEL`, `COGWHEEL_SHAFT`). Plated parts therefore register their own Flywheel visual with per-grade partials; there can be many of them, so a block-entity renderer would be too slow.
* **Drawn speed.** Create turns a part 0.3° per tick for each RPM. That is 154° per tick at 512 RPM, so faster parts strobe. Our visuals cap the drawn speed and add a blur band from bronze up. Golem animations need the same cap.
* **Our 256 caps.**
  * `AdvancedRefineryEntity.productionSpeed` and its heat-lane clamp both stop at 256.
  * The mills' `gear(rpm)` rejects gears above 256, and `outputRpm` reads Create's setting.
  * Each of these becomes the machine's rating. Check per-tick batching at 256 charges per second.
* **Golems.** Plated parts use ordinary crafting and deploying recipes. The Artisan should be able to make them; verify this.
* **Art.** `scripts/art/metal_gearing.py` draws metal sleeves, teeth and gearbox bands for each metal, in the style of `power_line.py`.

## Phases

Each phase is its own PR, merged once the full GameTest suite passes.

0. **Done.** Removed Upgraded Iron Chests and Metal Barrels (#62).
1. **Rating engine, no pops.** This phase adds the hook, the data map and the goggles lines. The iron shaft and cogwheel come in as the first rated blocks, test-only until Phase 2. Tests:
   * an andesite shaft beside 512 RPM disengages, drops nothing and re-engages at 256;
   * an iron pair steps from 256 to 512, and a further step disengages;
   * a part already turning stops when its driver passes its rating, with no stale speed;
   * plating a disengaged part in place engages it;
   * a grid of cogwheels crossing the limit loses no blocks;
   * a Compound Gearbox with connected or unconnected HIGH disengages without dropping and resumes when its internal HIGH speed fits the rating, while retaining its fixed ratio and shared stress network;
   * save and reload, and chunk unload and reload, keep the same state;
   * a speedometer passes 1,024 RPM;
   * Create's direction-conflict pop is unchanged.
2. **Iron, bronze and steel parts.** Blocks, items, plating in place, crafting and deploying recipes, art, visuals, JEI and `docs/metal-gearing.md`.
3. **Drives and overdrive.** Gear stages for mills, drives for machines, the higher caps in our machines, per-tick throughput and the dynamo FE.
4. **Gating and quests.** The recipe table above, the quest chapter and the shop entries.
5. **Diamond and netherite** if the playtest supports them, plus encased plated parts, plated clutch and gearshift, and metal shift transmissions.
6. **Maybe:** rated Create processing machines.

## Risks

* **Propagation.** Stale speeds, loops and flicker. Phase 1 exists to find these before any content depends on them.
* **Strobing** above 512 RPM, in our visuals and on golems.
* **Throughput.** 256 refinery charges per second means batching within a tick.
* **Balance.** Overdrive collapses the cost of today's refinery endgame; see the balance warning.
* **Other mods.** Their kinetic blocks are rated 256 unless the data map raises them.

## Decisions

1. **Over-speed.** Recommended: the part disengages until the drive fits its rating. The alternative is that an over-driven step turns at its driver's speed, as if the ratio slipped, and disengages only if even that is too fast. That reading is closer to "downgrade to the source rotation drive", but it puts parts at speeds their gears don't match, which risks conflicts in loops. I would try it in Phase 1 only if you want it.
2. **Ladder.** Recommended: ship iron to steel (512 to 2,048 RPM) and decide on diamond and netherite after a playtest. The alternative is to plan all five doublings now.
3. **Overdrive.** Recommended: full torque (twice the SU per grade), capped by mill tier as above, with the server setting for tuning. The alternative is a weaker gain from the start.
4. **Plating cost.** Recommended: any grade from any lower part, with old plating scrapped. The alternative is a chain where steel is made only from bronze, bronze only from iron, and so on. That uses more metal and makes it harder to jump straight to a high grade.
5. **Create's processing machines.** Recommended: they stay at 256 in v1, and only Copperline machines get drives.
6. **Pops.** Recommended: only the over-speed pop goes away. Create's pop for two drives fighting in opposite directions stays, because that build is wrong. The alternative is to replace that pop with a disengage too.
