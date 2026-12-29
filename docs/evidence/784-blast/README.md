# Blast house to Smeltery · V1 trial for #784

**Build this line when you already have loose washed metal.** Keep making glass on the front fan while the rear kiln converts complete nines to ingots. Give the Smeltery five stacks of 63 washed iron grains and one charcoal. Pick up 35 ingots below. Five of those ingots and a chest make the next shop's hopper. For nuggets, load the kiln directly. For prepacked ore or a solar factory, compare the much smaller difference below before buying another tower.

This is a proposed family slice. Dispatch owns installation in the shared kiln and tower, the guide, and CI registration. No save, blueprint, recipe, heat rate or refinery change. The assigned base `06d4e669b47980406db5ece9c927451f1406f88d` plus the family files tests the two hooks in isolation. The integration measurements use the separate disposable assembly described below.

## Starting on Windward Terrace

These are **source and recipe calculations**. All machine trials below stage the buildings, registration, fuel, stock and drives. No survival time or end-to-end island completion is inferred.

1. Start with the [current island](../../world-starts.md). Take the tools, bucket and four sand from the barrel, fell and replant the living oak. Use the furnace, Project Table, Spring, wheat and Cobbleforge. Hammer cobble into gravel and gravel into replacement sand. Preserve enough building space for the whole nine-by-nine lot and service access. The starter gear does not include the machines below.
2. Use [four sticks and four wheat](../../refinery-meshes.md) for a reusable Fiber Mesh. Work four cobble at a time in flowing water. Eight handfuls guarantee the eight andesite and eight iron nuggets for four alloy. Make eight shafts, a casing on a stripped log and a crank. A shaft plus a plank makes a cog. A cog, casing and stone make a Millstone. Mill cobble → sand → gravel → iron fines. Nine matching fines pack to one pile. Fire piles in the original furnace for iron. Keep the early press independent of the blast line.
3. Use a shaft, casing and iron block for a Mechanical Press. Make a Depot from a casing and alloy. Press four iron ingots for the four sheets around one alloy in a propeller. Add shaft and casing for each fan. Crank with three planks and one alloy. The fan alone needs four sheets, so budget at least 13 iron ingots including the first press block. Use mining pockets or stream flecks for early copper, then rolls on gravel for recurring copper and zinc. The Assay Office wheel reward is Easy/Normal. Expert/Extreme need [Mechanical Crafters and pre-wheel grit](../../audits/prewheel-redstone-432.md). Do not assume free rolls or guaranteed pocket timing.
4. Charge the Stone Crucible with eight cobble and four burnable logs. Ignite and keep loaded for 1,200 ticks. Collect with the starter bucket. Craft the [sealed grate](../../../coppermine/src/main/resources/data/coppermine/recipe/blast_grate.json) with four more cobble and four copper ingots. Recover the empty bucket. Never pour the lava at the shop. Char logs for the separate kiln.
5. Take a [village commission](../../village-works.md), have the resident inspect the starter, and keep the four sand reward distinct from starting materials. A personal copy costs paper and an ink sac after learning the design. A second copy needs its own materials, drive and signed stages. The first shop stays in service. No second depot payout assumed.

## What each step adds

The bill test compares canonical plan offsets and default samples at each step. It rejects removing previous fittings except the hand crank. Quantities count new placements, including architecture. Flowing water is free after placing its source. The [guide](../../workshop-tiers.md) permits local alternatives. The floor can use cobble, fence posts and roof can use local wood, red nether trim can use bricks, grilles can use iron bars, and shroomlights can use glowstone. Check stairs and tile counts separately.

| Tier | Added equipment and labor | Structure added | Working check |
| --- | --- | --- | --- |
| I · Blast house | 1 fan, Depot, crank, sealed grate, full stone brick stop and lower stone brick slab hood | 20 stone brick floor blocks, 12 fences, 20 roof slabs | Fit guards first. Hand crank sand to glass. Read the Depot with paper. |
| II · Wheel | Recover crank, add 1 water wheel, 2 small cogs, 1 gearbox, 2 shafts and water | 8 cobble | Wheel alone drives the original fan at 8 RPM, 16 SU of 256. Check the direction and stop. |
| III · Automatic | 2 Precision Funnels, 2 barrels | 12 deepslate tile stairs, 23 deepslate tiles, 6 glass, 6 polished andesite, 4 red nether brick stairs, 3 red nether bricks, 2 lights, 2 stone bricks, 2 grilles | Filter only glass at the exit. One sand from the rear supply barrel delivers one glass at the door. Use this glass in the new roof and windows. |
| IV · Kiln house | 1 Integrated Kiln, 3 hoppers, 2 barrels, 7 ladders | 7 stone bricks, 8 deepslate tiles, 2 glass, 5 red nether bricks, 2 lights | Supply charcoal at the side and washed grain from above. The ordinary kiln cooks one loose grain to a nugget. |
| V · Smeltery | 1 Hydraulic Washing Chamber, 1 feed barrel, 1 hopper, side drive, 1 bucket of water | 2 stone bricks, 5 deepslate tiles, 3 glass, 3 red nether bricks | Keep the wet head powered. Test fresh washing and firing. On a signed line use the middle hopper for already washed stock. |

**Where the expensive parts come from**

- A small wheel uses one shaft and eight planks. A gearbox uses four small cogs around a casing. File the ordinary four-wheel geared line with a gauge at the configured target (256 RPM here). A single starter wheel cannot sign it. One compact mill requires four wheels, two shafts, a casing, a gearbox and a five-stage train. The staged Advanced Compact Water Mill takes four compacts, four more gearboxes and a water bucket. Across 20 gear stages, budget 20 bushings on Expert or 40 on Extreme. Saw eight per Pressure Frame. An existing powered mill shaft at the marked socket avoids dedicating another motor if the network has spare capacity.
- The public receiving depot supplies the first two Precision Funnels once. A second pair uses two Brass Funnels, four Electron Tubes, two Brass Sheets and two Comparators at final assembly. [Foldsmith owns the repeatable pair check](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8179452202). Keep those ports installed. The blast house directly supplies glass and iron for hoppers or sheets, leaving brass, tubes, comparator supplies and the separate wet trial as real dependencies.
- Prove the original kiln with at least four cobble over an empty downward hopper and single chest. Inspect before firing and deliver four stone. At the Project Table combine the profile ingredients below. IV requires **six hoppers** on Normal/Expert/Extreme including the three in its kiln, four on Easy. That is 30 or 20 iron ingots plus a chest per hopper, before separate frame costs. An existing loose hopper can be reused if free.
- Prove a real water-fan wash on a Depot and read it with paper. A separate wet setup suffices before building Assay Works. Retain the original protected fan. The washer needs four more fans (16 iron sheets), a Depot, tank and two pipes, plus the profile fitting. Make the tank with two copper sheets and a barrel. Two copper sheets around a copper ingot give four pipes.

| Profile | Kiln plus 1 furnace | Washer fitting |
| --- | --- | --- |
| Easy | 2 chests, 1 hopper, 2 copper ingots | none |
| Normal | 3 chests, 3 hoppers, 2 copper ingots | glass |
| Expert | 3 chests, 3 hoppers, Pressure Frame and Thermal Regulator | Ceramic Seal |
| Extreme | 3 chests, 3 hoppers, Frame Bank and Regulator Bank | Thermal Regulator |

See [normal fabrication](../../../coppermine/src/main/resources/data/coppermine/recipe/integration), [profile replacements](../../../coppermine/src/main/resources/data/coppermine/industrial_profiles) and [parts and tool bills](../../industrial-recipes.md). These profile costs are static. No difficulty switch, alternate progression gate or simulated quest completion was used.

## Operation and limits for Dispatch

Use [the agreed hooks](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8179452202). The [two call sites](dispatch-trial.patch) are a disposable trial against draft #803. The patch is not applied to the branch.

- In a registered IV/V blast kiln, check `BlastHouse.hold(level, lot)` **before** specialist admission or regular fuel work. Use `WorkshopSpecialists.blastLot(kiln)` even when specialist checks fail. Loss of the wheel, live draft or guards, an unavailable drive or signal area, or a direct redstone signal at the kiln requests a cold hold. Relight only after rechecking. The proposed calls preserve paid burn and ordinary cook progress. The helper has no saved state, tickets or chunk requests.
- A cutoff stops rear heating. **Also lock the charge hopper to stop transfers.** The side fuel hopper and output hopper have their own locks. The front fan has its own water drive. Stop that drive and wait for the fan to halt before touching a guard. Keep clear of the hot path. Replace the hood, full stop and sealed grate before reconnecting. For dismantling isolate all flows, collect stock, disconnect power and remove the cold grate before opening the enclosure. Never use this guide to activate an older exposed forge. [Retrofit those sites first](../../village-jobs.md#making-an-older-blast-house-safe).
- Only in a running V Smeltery call `BlastHouse.pack(level, hopper, kiln)` after normal washer discharge. A true result ends this shared transfer turn even if no pile fits. The first nonempty slot must contain at least nine unmodified washed grains of one metal. The actual shaped packing recipe must still accept a full grid, leave no containers and yield exactly one clean matching pile. Debit nine per **accepted** pile. A successful movement uses the normal hopper cooldown so vanilla cannot peel a grain from the following stack in that turn. Ordinary inputs, the furnace lane and paid jobs are never swept into a group. A short tail follows ordinary firing, so 20 grains deliver two ingots and two nuggets. A single 64 stack delivers seven ingots and one nugget.
- A vanilla hopper can transfer **before** the first packing turn, especially at restart. Only grains still together in the charge hopper count. For an exact ingot order under uncertain timing, prepack at the crafting table. A full or locked output can retain stock. Leave room for both nuggets and ingots. Keep the wet head live for the specialty. A missing head or failing unrelated qualification can leave an otherwise guarded kiln on ordinary heat.

## Delivered output

Staged NeoForge GameTests on draft `52a437eb1f60f2ad292af6ce3d145e1f2ee2a54b` with the family overlay. Original refinery at 32× (1, 2, 4, 8, 8, 8), solar hearth, 1,000 mB each water and lava, generation off, Refine on. Both drives at 256 RPM. Measured network load was **2,064 SU** for the shop including the 8 RPM starter and **475,136 SU** for the refinery. Each charge enters the middle drop hopper versus the refinery drawer, with enough real storage matrices fitted for the drawer. Exactly the same material reaches both sides at ticks 0, 5, 10 and 15 for the four-load trial. Fuel is prestaged via the side barrel. Each tick the test removes actual products from the bottom barrel and the refinery product interface for 180 ticks. Time ends at the last pickup. Both must empty their jobs with no extra product. Neither machine is manually stepped.

| Washed iron per side | Usable ingots each | Last pickup, shop / refinery | Refinery ingots when shop finished | Shop charcoal lit | Heat spent / left then |
| --- | ---: | ---: | ---: | ---: | ---: |
| 35 piles, prepacked control | 35 | 1 / 2 ticks | 0 | 1 | 875 / 725 |
| 315 loose, 5 × 63 | 35 | 5 / 36 ticks | 3 | 1 | 875 / 725 |
| 1,260 loose, 4 × 315 | 140 | 20 / 142 ticks | 19 | 3 | 3,500 / 1,300 |

The advantage comes from packing whole groups ahead of a paid cook. One 200-tick smelt costs 25 ticks of specialist heat per pile or loose grain. The [same iron](../../../coppermine/src/main/resources/data/coppermine/recipe/smelting/washed_iron_grain_pile.json) yields one ingot per pile or nine nuggets per nine loose cooks. No extra yield or rate multiplier. The unchanged refinery packs through its drawer and uses no charcoal under solar heat. Remaining heat is measured at pickup and can burn away on an idle lit kiln. This is a prewashed charge-port comparison. Manual walking, automatic upstream feed, cold plant construction, other difficulty profiles and a full day's play remain unmeasured. Keep Dispatch's common eight-fines-pile recovery control separate.

**Interruptions and useful stock**

- One charcoal fired 64 piles and exhausted all 1,600 ticks. Twenty new grains waited without firing for 25 ticks. One fresh charcoal delivered the extra two ingots and two nuggets, leaving 1,500 ticks. The 68 receipts cover only paid cooks.
- With a real powered hopper, 45 grains waited 12 ticks. Five delivered ingots left 1,475 heat. A 12-tick powered kiln stop and another 20 ticks without the hood kept it dark. A block-entity save and detached readback preserved three queued piles in their slot and the heat. Replacing the hood resumed the live machine, yielding three more ingots and leaving 1,400 heat. Removing five bars and supplying one chest matched the real hopper recipe, with three bars still in the barrel. This checks the recipe and an in-world restart with separate NBT readback. A process restart remains untested.
- The ordinary Tier IV path paused a running cook for 40 ticks, then delivered one nugget with eight grains left. The cold V test let vanilla transfer one of 64 grains before release. One loose plus seven packed jobs cost 200 heat with the correct two products. Partial intake accepted only one pile from 20 grains, left 11 on the full retry, then accepted one more after a slot opened. Unrelated metal and named stock remained intact.
- GameTestServer normally disables fire spread. The isolated safety batch turns it on, checks the rule and restores its previous value afterward. The V starter delivered glass with the outlet filtered. The fan bounds reached the Depot and missed the service approach. Timber above and outside survived operation, wheel loss and cold teardown. No fire or lava was present in the inspected volume at the checkpoints. The existing workshop suite checks the guarded wheel in four orientations and in-place upgrades. Still check real player reach, live older sites, partial chunk unloading, physical drafts during deliberate guard damage and full server reload separately. This slice does not modify Create's fan.

## Replay and test registration

Java 21, locked mods, disposable exports, offline Gradle. Local focused tests were necessary because this family has no standalone PR and the draft needs both calls. From the **pinned family checkout** with the draft object fetched, use a new private directory on a filesystem with space. The two cached mod directories must already be provisioned as in the verification skill.

```bash
set -eu
export COPPERMINE_OFFLINE=1
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=4 -XX:TieredStopAtLevel=1"
J=coppermine/src/main/java/dev/zythis/coppermine
T=coppermine/src/testmod/java/dev/zythis/coppermine
E=docs/evidence/784-blast
trial=$(mktemp -d)
git archive 52a437eb1f60f2ad292af6ce3d145e1f2ee2a54b -- . ':!art-and-assets' ':!docs/evidence' | tar xf - -C "$trial"
mkdir -p "$trial/.local/mod-cache"
cp -a .local/mod-cache/coppermine .local/mod-cache/guidance "$trial/.local/mod-cache/"
cp "$J/BlastHouse.java" "$trial/$J/"
cp "$T/BlastHouseGameTests.java" "$E/SmelteryLineGameTests.java" "$trial/$T/"
git -C "$trial" apply "$PWD/$E/dispatch-trial.patch"
(cd "$trial" && sh gradlew --offline --no-build-cache --project-cache-dir .gradle/copper-tests \
    -Pcoppermine -PcopperTests --console=plain compileJava runGameTestServer -PgameTests=blast_firing,workshop_tiers)
```

- Assigned base plus branch files only, same Gradle command with `-PgameTests=blast_firing` in a fresh export. **5/5 passed** in 1.399 s server time. The shared calls are absent there.
- Intermediate `5a3898a2abc4bae53daec9d1e4a417662638810e` with a temporary indexed lot lookup and both calls. **46/46 passed** including 35 existing and 11 family cases before the additional single-grain handoff case.
- Draft plus both calls and [seven integration cases](SmelteryLineGameTests.java). **53/53 passed** in 12.02 s server time, 83 s build. See [selected log lines](results.txt). For the integrated tree, move this supplemental test into the testmod package. The branch alone contributes four `blast_firing` and one `blast_firing_safety`. Integrated delta is **+12**, comprising eleven and one respectively. Keep the 41 existing `workshop_tiers` cases. Dispatch owns test floors, independent review and full CI.

Early runs exposed the 256-item default drawer limit, a 34/35 ingot pickup before the hopper cooldown fix, disabled fire spread and an unfiltered outlet. The final fixture gives the refinery real matrix space, verifies spread and filters glass at the installed Precision Funnel. No cleanup of existing worlds is needed. All replay writes stay in the new export apart from normal Gradle caches.
