# Mixing House to Whisk Works · V1

For [#784](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8179107734) on `06d4e669b47980406db5ece9c927451f1406f88d`. Normal industry. Keep the first machine making brass while the back room turns the metal into fittings for the street. A second processing fork would duplicate the two work surfaces already available. The repeat order is optional, with no new unlock or commission.

[Dispatch's integration seam](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8179452202) in `WorkshopInstructions.steps` goes after the stage switch and before the final Finish instruction.

```java
if (family == VillageBlueprint.MIX_HOUSE) MixingHouseOrders.append(out, plan.stage());
```

The seam and test floors belong to Dispatch. This slice adds a family guide and seven required tests in `mixing_house:0`. It changes no shared machines, prices or payouts.

## What the island actually supplied

On the pinned base, McBotty opened a new Sky Island, seed 784, Survival, Normal, with commands for positioning and inspection. No items were granted. The barrel at (1,64,6) held tools, seeds, a bucket, four sand and two kelp among its supplies. Zero ingots, meshes or ports. Taking the Stone Hammer and Stone Pickaxe from that barrel and mining the same Cobbleforge at (−1,64,−7) yielded one gravel and one cobblestone respectively. The forge remained. Two of the six oak saplings fueled the existing furnace at (0,64,6) to dry **one** of the two kelp. Keep the other kelp for propagation. The starter Project Table at (−1,64,6) is available before either annex. Survival observation stops at that first dried kelp. The route below combines recipes and staged tests.

### From those materials to first brass

1. Replant wheat and oak. Four wheat and four sticks make a Fiber Mesh. Draw from the Spring and make a sideways current. Hold the mesh in the main hand and four cobble in the offhand. One rinse gives one andesite and one iron nugget. Allow 40 ticks between rinses. Two of each make one Andesite Alloy. Apply alloy to stripped logs for casings. Two alloy make eight shafts. Add one plank per shaft for small cogs or two for large cogs. Four small cogs around a casing make a gearbox. A hand crank takes three planks and an alloy. Hammer gravel for more sand. Four hand rinses of four sand each pay four Clay Dust for one Clay Ball and eight Quartz Chips. Reserve one sand and gravel for loam.
2. Craft the Millstone from a cog, casing and stone. Turn it by crank. Mill gravel for iron fines. Weigh nine after running it and claim the first pair of Crushing Wheels on Normal. Crush gravel for one iron, copper and zinc fine each plus Clay Dust. Fire matching piles of nine for single ingots. Washing first improves recovery. No wheel reward assumed on Expert or Extreme. Their [pre-wheel route](../../audits/prewheel-redstone-432.md) and altered costs need separate checks.
3. A Mechanical Press takes a shaft, casing and iron block. A Depot takes a casing and alloy. Run the press over the Depot before the first mixer. A small water wheel uses a shaft and eight planks. Five iron sheets and two alloy make the first Whisk by hand. Add one casing and one small cog for a Mechanical Mixer. Five more alloy make the Basin. The annex never has to make its own prerequisite.
4. For all-weather heat, upgrade Fiber Mesh with two iron sheets, then two copper sheets. Eight Copper Mesh hand rinses of four sand supply 16 Luminous Grit for four glowstone dust. Save the 16 Quartz Chips. Press 14 more copper sheets. Reserve a copper block, four iron ingots, two zinc ingots, five alloy, eight glass, six smooth stone and a furnace. This pays two three-panel crafts, one Glowstone Core, one Insulated Thermal Cell and one Solar Heat Receiver, then one basic Solar Hearth. The recipe replay checks the loaded shapes and the live heater runs under the roof. No brass required. At single-yield furnace rates this is 49 smelts from fines piles, sand and cobble plus four more for the mesh upgrades. Fuel for smelting is separate from running heat.
5. Keep a solid walkway three blocks below the heater with two air blocks above it and an entrance from outside. Fit the Hearth in the floor directly below the Basin. One isolated basic Hearth supplies 10 kW against a 9 kW Kindled threshold, including at night. A powered neighbor pauses it. A captured burner can instead be fed from this walkway. The path is player-built outside the blueprint. Check land rights, depth and clearance before building. Leave the Basin and its stocked ports in place.

## Incremental work

These are additional block placements observed on the illustrated plan, before optional heaters, scaffolding and the service walk. Island substitutions are alternatives for the same slots. For each test keep the original machine, wheel and drive, use the builder's book and finish the fresh job. The fixture stages construction and arms the server trials directly. Earning reputation, hauling the bill, builder permissions and commissions are outside the fixture.

| Tier | Add to the same lot | Work delivered |
| --- | --- | --- |
| I · Mixing House | 16 floor, 12 fence posts, 16 roof, crank, small cog, Basin and Mixer | Repeated crank turns, 1 sand + 1 gravel + 1 clay ball → 2 dirt. Keep the dirt for the gardener’s pots. |
| II · Water | Remove the crank. Add 8 cobble, 3 small cogs, 2 large cogs, gearbox, shaft, small water wheel and a water source. | 8 → 16 → 32 RPM. Cold copper and zinc waited 100 ticks. Fitting the Hearth yielded 2 brass from that same pair. |
| III · Automatic | 2 barrels, 2 Precision Funnels, 4 glass, 2 stone bricks, 6 stripped logs, 30 prismarine roof pieces, 6 cut copper pieces, 2 grilles and 2 lights. | Rear barrel feeds toward the door. Set both ports to one per turn, leave feed open and filter exit to brass. Two charges shipped four ingots. |
| IV · Mixing shop | Project Table, Mixer Golem and drive. Add 12 stripped logs, 2 glass, 18 prismarine and 4 cut copper. | Make two dirt at the cold table while the original line ships two brass. Hot rear orders need a second heater below the table or worker. |
| V · Whisk Works | Add Press Golem and drive to the same table, 4 cut copper, 2 grilles and 1 light. | Empty the spare stock. Order one Whisk with the Press idle. The five paid press jobs and crafting job leave the earlier dirt and brass intact. |

Use local stone bricks instead of prismarine, bricks for copper, iron bars for grilles, oak for spruce and glowstone for lights. Each glowstone block costs 16 Luminous Grit or 32 hand-sifted sand with the Copper Mesh. **Save the chips** from the 64 sand for the first two lights. Those 32 chips cover the next two ports with four left over.

The receiving depot opens at 180 reputation and pays two Precision Funnels once per player per village. Leave both in place. A later copy still needs its own lot, purchases and tests. The starter and annex use separate supplies. A second Project Table costs a copper ingot, two planks, crafting table and barrel.

For golemwork, inspect a furnace above a downward hopper above a single chest, then deliver four stone from cobble. Fabricate the Gardener Golem with one Crop Pot, Tree Pot, casing, cog and two shafts. The pots together take a flower pot, ten terracotta and three dirt. Fire clay balls into bricks for the flower pot and clay blocks into terracotta. Each process golem costs a **new** machine of its type, two brass sheets, two cogs, Basin, shaft and Electron Tube. Add a Depot for the Press Golem.

For the sealed drive, read a water-only train of four wheels at 256 RPM with copper on the gauge. One Advanced Compact Water Mill takes four Compact Water Mills, four gearboxes and a water bucket. Each compact takes four small wheels, two shafts, casing, gearbox and five gear stages. A stage takes a small cog, large cog and shaft. That is 16 wheels per independent sealed drive. Share an adequately powered compact axle through the marked shaft instead when possible. The trial uses independent drives. The two extra high-speed drives in the upstream supply measurement are separate capital costs. They are a timing choice. The first deepslate and brass do not require a specialist.

## The next shop's ports

The original two ports never move. One copper and one zinc make two brass at Kindled heat. Run twice, carry three ingots to the next job and keep one. Press two into sheets. Craft the other ingot with one tube and one dried kelp for two Brass Funnels. A comparator needs three redstone torches, one quartz and three stone. Each torch needs a stick and one dust.

| For two Precision Funnels | Regular recipe, exercised | [Paid fitting trial](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8179720603), calculated |
| --- | ---: | ---: |
| Brass Funnels / brass sheets / comparators | 2 / 2 / 2 | 2 / 2 / 2 |
| Tubes, including the Brass Funnel craft | 5 | 1 |
| Redstone for Rose Quartz + torches | 40 + 6 | 8 + 6 |
| Redstone Grit at four per dust | 184 | 56 |
| Quartz / Quartz Chips | 7 / 28 | 3 / 12 |
| Fresh hand feed if no saved chips, sand **or** gravel | 56 or 112 | 24 or 48 |
| Iron ingots for sheets / brass ingots consumed | 5 / 3 | 1 / 3 |
| Stone for comparators / sticks / dried kelp | 6 / 6 / 1 | 6 / 6 / 1 |
| Direct press route, extra stone at guaranteed grit yield | 368 | 112 |

One tube takes one iron sheet and one Polished Rose Quartz. Use eight dust around a quartz, then polish. One sandpaper from paper and sand covers the five. The manual replay assembles real tagged quarry redstone, torches, comparators, funnels and both final ports. It uses loaded recipe results for four-to-one conversions, rolling sand, pressing and polishing. Supply stock other than delivered brass and grit is staged. It prices 14 sand rolls at four sand per hand rinse. Reuse saved chips instead of spending sand twice. Keep a separate circulating gravel for compacting.

**Operating cost calculation.** With the press and no Deepslate Core, meter two stone and one gravel into an unheated Basin each time. Four stone can compact into bricks instead. Crush each Cobbled Deepslate for one gravel back and one grit plus a 20% second roll. With zero bonus grit and no washed-metal yield bonus, the ordinary pair costs at most 368 stone firings for the dust, six more for comparators, five iron, two copper, two zinc and one kelp. That is 384 standard furnace operations or 48 charcoal at full utilization. The fitting would cost 112 + 6 + 1 + 4 + 1 = 124, or 16 charcoal rounded up. Both leave one brass. These figures exclude initial machines, tools, heater, paper and fuel-making. Cooldown, partial burns, hand loading and local yields change elapsed time.

**Repeat production.** Compact four deepslate with eight stone and four gravel up front. Add two copper sheets, two alloy and one iron for a Deepslate Crucible Core. A Cobble Crucible takes a Mechanical Drill, hopper or chute, barrel and filled water and lava buckets. One casing, three alloy and one iron make a drill. Two iron sheets sandwiching an ingot make four chutes. Draw water at the Spring. For lava use a Stone Crucible (furnace surrounded by eight cobble), a charge of eight more cobble and four logs, and a two-stick Fire Starter. Draw the bucket after 1,200 loaded ticks. Run gravel through the original paired Crushing Wheels, then inspect a wheel with paper or the Omni-Tool before fabricating the Paired Roll Crusher from both wheels, gearbox, chute and casing. A fitted crucible above the rolls then makes deepslate on shaft power. This removes the recurring 368 stone firings. With the same single-yield assumptions the ordinary repeat uses 16 furnace operations, or two fully used charcoal, plus shaft work and Kindled heat. The fitting would use 12 operations. These are input equivalents. The timed supply test begins with installed equipment.

**Whisk Works order.** Move three ingots from the front outlet to the rear drawer. Add five iron ingots, five Polished Rose Quartz, two comparators and one dried kelp. Set the Mixer Golem to keep two Precision Funnels in stock and leave the Press idle. It supplies all seven sheets. The Mixer crafts the tubes, Brass Funnels and Precision Funnels. No second heater is needed for that order. Keep-stock can start another paid order after pickup. The regular recipe remains available without the proposed fitting. Dispatch owns the separate fitting across all families and its payment, confirmation, authorization and recovery tests.

## Measured machine trials

[Java revision](https://github.com/zekenaulty/Coppermine/commit/4ab49327efc467499de14278396dfe341877f7c7) on the assigned base. The same three Java files were overlaid without other changes on [Dispatch's checkpoint](https://github.com/zekenaulty/Coppermine/commit/52a437eb1f60f2ad292af6ce3d145e1f2ee2a54b), which includes the common heat and construction changes. Separate fresh NeoForge GameTest worlds, no paid services. Counts are finished items in a barrel, Basin output or table drawer. Times are server ticks from charge or order unless stated. The harness stages buildings, research and stock. The registered Tier V test stages the lot record, while the progression test requires fresh production receipts through IV and V before any specialist bonus.

| Check on the integration checkpoint | Result |
| --- | --- |
| Original line, south, tiers I to III | 2 dirt by game tick 83. 2 brass in 86 ticks from fitting the Hearth after a 100-tick cold hold. 4 brass delivered by two ports in 177 ticks. |
| Annex at the guide's 64 RPM | IV delivered 2 dirt behind and 2 brass in front by 111 ticks. V completed a Whisk in 198 ticks, preserving 2 dirt and 6 brass. |
| Whisk Works repeat at 256 RPM | Four brass delivered in 181 ticks. Move three. The rear produced 2 Precision Funnels in 94 more ticks with seven paid press batches. One fresh front charge brought the barrel back to three. No parts remained in the drawer. |
| Second pair at III | A powered, preinstalled Deepslate Core crucible fed real rolls at 256 RPM. A test collector took at most one stack per tick. First 56 grit at tick 571, 184 at tick 1,844. Stopping the crucible and draining left 1 surplus grit, 153 gravel, 47 bone meal, zero stone in the crucible. The two drives used 1,024 + 4,096 SU. This measures upstream supply only. The first line ran concurrently. |
| Two independent lines | A Survival test actor installed the two ordinary crafted items in the second house. During a 160-tick window the unheated neighbor shipped 2 dirt and the first house shipped 2 additional brass. Both kept their own filters and passed fresh delivery checks. |
| Blocked and interrupted orders | A redstone hold kept both metals in the Basin. A full output barrel withheld credit. Freeing one slot released exactly 2 brass with no hidden stock. The rear could not borrow front heat. After payment an 80-tick heat cut held the rear order. Restoring heat delivered exactly one pair. |
| Heat service | A Survival test actor reached the underside of the original burner through the two-block service space at V, spent one charcoal, kept the specialist active and shipped 2 brass. The first attempt failed because the shared actor starts crouched and bypasses normal use. Explicit standing fixed the fixture. |

**Matched job.** Each side had a fresh Mixer and Press Golem on separate 256 RPM sealed drives, 20 iron ingots, 8 Andesite Alloy and an order to keep four Whisks. No spare sheets. Control was the unchanged Advanced Refinery with the full 32× drive, both source fluids, Kindled heat and generation off. Its two workers faced the refinery's own table. At tick 105 the shop held **4 usable Whisks** and the control held **2**. The control reached 4 at tick 189. Each used 20 press and 4 crafting jobs with zero leftover ingredients or sheets and no further output during 40 idle ticks. The cold job needs no fuel. Each pair of workers draws 3,072 SU. The starter Mixer draws another 128 SU. The control plant reported 475,136 SU on its own drive. Do not add those independent loads to estimate a single shaft's capacity.

The advantage is shorter waits for finished tools using the existing specialist bonus. The refinery can do this job too. This does not measure unattended transport, every installed refinery option, or village-wide production. No new speed or yield bonus is warranted. The expensive step in equipping the street is upstream redstone. The proposed template would save 128 grit and four tubes per pair. Neither tested tree had the fitting transaction. Dispatch should repeat the two-line delivery with the fitting's output, including blocked payment and retry, before advertising that path.

**Repeat on the assigned base.** All 38 required cases passed (31 shared + 7 family). The overlay passed all 48 (41 shared + 7 family). The matched Whisk delivery times were identical. On the base the front delivered four brass at tick 178, and the stocked rear delivered two funnels 87 ticks later. The rolls reached 56 grit at tick 596 and 186 at tick 1,838. Final surplus after reserving 184 was 3 grit, 153 gravel and 35 bone meal. Extraction phase and rolls vary. The tests assert counts, conservation and relative completion order while allowing the exact yield and tick to vary.

## Replay

Use JDK 21 and the repository's normal locked dependencies. Use a separate worktree with no previous GameTest world for each pass. Focused local comparison supports the V1 handoff without an independent PR. Hosted CI and review belong to Dispatch's integration PR.

```sh
sh gradlew --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests compileJava
sh gradlew --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests runGameTestServer -PgameTests=mixing_house,workshop_tiers --console=plain
```

With populated caches the commands ran offline. The first test compile caught a missing Items import, corrected before the server trials. Search the log for `MIX784`, both batch names and the final required count. For the overlay, apply only the three new Java files from `git diff 06d4e669b47980406db5ece9c927451f1406f88d 4ab49327efc467499de14278396dfe341877f7c7 -- coppermine/src` to the clean checkpoint. No shared source edit is needed to replay the production scenarios. The family text only becomes visible after wiring the call above. Check pagination in that build.

For the client observation, use the [McBotty procedure](../../../tools/mcbotty/README.md) to build the pinned base, prepare a fresh English client with the bridge and select Sky Island, Survival, seed 784. Client jar SHA-256 `e4181c79a11446f76cd69a04aa8f80ee88fcc725223afd697aa1d34f671537cd`. Inspect the barrel and use the native inventory, mining and furnace controls described above. The client was closed after the observation. No full island playthrough, independent QA, multiplayer, save reload or live builder certification is claimed.
