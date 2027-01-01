# Pressing House and Clockmaker · #971

[Player steps and bills](../../pressing-house.md) · [Bench](../../workshop-clockmaker.md) · [Selected readbacks](readbacks.txt) · [Street](press-front.png) · [Hands](three-hands.png) · [Staff](crew.png)

[Interrupted setup, plaque recovery and sequencing checks](restart.md)

These are informed, staged observations in private disposable QA. Supplies, lots, access, camera and time of day were staged. The machines, recipes, delivery, pauses and random rolls ran in Minecraft. This leaves fresh discovery and unaided Survival to independent verification.

## Corrected drawing with the installed controls

D used a new disposable local flat Survival world (seed 971123, peaceful, Normal). The fixture staged the builds, ownership, stocks, camera and faults. It opened each real plaque session from the street and operated the client buttons with a test driver, including paging through confirmations. The server issued and filed plans, validated each paste, selected the routes and ran the machines. No direct port configuration on D7 or D8 except the two deliberate wrong-filter injections after initial delivery. D6 is a separately staged pressure control. [Selected ticks and actions](client-d.txt) include the intervening wrong filters and idle restock. The captures are unedited client frames.

| Check | Observed |
| --- | --- |
| Arrival and first setup | [Clear entrance](entrance.png). Open Service, use Paste connection at each indicated row. Close after eight and open again. The [next connection](resume.png) was still pending. [15/15 filed](filed.png) with both heads and all three hands turning. D8 independently filed four connections. |
| III top barrel | At tick 2,084 two bills and eight ingots went into D7 and two kits into its bench. Four sheets were waiting at 2,972 behind 27 full slots. [Blocked](blocked.png) pointed at the outlet. Last inspection before save at 3,229 had three ingots, five table sheets and two workpieces at steps 13 and 11. First inspected at 3,410 after re-entry, one result and one step 13, with all eight copper accounted for. Both sites retained their jobs. |
| Recovery | Cleared only the staged blockers at 3,541. [Delivery observed](delivery.png), eight conduits at 3,555, sixteen at 3,935. At 4,014, both bench rolls had delivered mechanisms. The last press head was still returning. No reset or resupply was necessary. |
| II next door | D8 held four Stone for 100 ticks without Gravel. Two Gravel yielded two Cobbled Deepslate across the same save. Choose Netherrack. [Kindled heat requested](cold.png). Four Cobblestone, two Redstone Dust and two Coal Dust held for 221 ticks cold. After fitting the Hearth, four Netherrack joined the two blocks. Two unrelated Copper Ingots stayed in stock. |
| Branches | D7 changed back to sheets. At 4,391 it took two more ingots and one more bench kit. Cutting the [front shaft](shaft.png) at 4,697 held the second ingot while the bench advanced. Removing the bench shaft at 4,876 held step six. Restoring the front shaft at 4,914 allowed the second sheet. Restoring the bench at 5,000 recovered all fifteen settings. A third mechanism arrived at 5,712. |
| Service | Staged Golden Sheet filters on both copper connections. The plaque showed 13/15. [Review and repair one face](repair.png) gave 14/15. Canceled a reset preview and repaired the other face. Next ingot gave a third sheet. Changed the pair again and confirmed Restore workshop defaults after reviewing all seven pages. The next ingot gave sheet four. At 6,491 the sixteen conduits, three mechanisms and D8 stock and products were intact. |

This run used the corrected physical sources and the Java changes on Deep 541e579e and Dispatch f8a04d34 including Foundry efd65d98, before Dispatch's three guidance strings changed at 88c8e75c. It does not verify merged artifacts, acquisition from zero, every profile in a live client, every variant of decorative cover or unaided discovery. The pilot uses the existing production and payment rules. No quest or balance changes are part of the hardware patch.

## Replay the physical line

Use a fresh flat Normal lot in ticking range. Look north into the shop from its plaque. Use the shop's default drawing. Keep the press at the right and the Basin at the left. The full lot is 9 × 9 including the wheel and both rear stations. In the receipts, `iron` is the shared barrel even on copper orders, `catch` the street barrel, `made` the top barrel, `stuck` the table sheet count, `bin` the bench stock and `foreign` the rear catch. D2–D4 are the three Depots, H the corresponding hand, @ the completed step. A Depot readback repeats its held stack in brackets. Count it once. Compare game ticks within a run and fixture only. The + clock restarts on resupply or re-entry.

1. On II inspect both spinning heads with and without the optional bench. The regular wheel gave 8 RPM and 128/256 SU in A6. The same wheel with the three hands gave 224/256 SU in C7, with 32 SU spare. No clutch, extra wheel or speed change needed. A dedicated Advanced Compact Water Mill test gave 896/4096 at 32 RPM and 1792/4096 at 64 RPM. These are measured magnitudes. The wheel drives the front line and optional bench. Each staffed bay has a separate drive.
2. Commission four connections for II, three more for III and eight for the optional bench. Check one at a time. Test jobs individually at the plaque. Stock the sheet barrel with eight Copper Ingots. For an order, put four Andesite Alloy, two Redstone Dust, two Shafts and two Fluid Pipes in the table drawers. Fill the top barrel with unrelated stock, wait for a paid order, free one slot and expect sixteen conduits in total. Wait for the last stroke to finish before switching to Iron Sheets. Check the shared barrel with one Iron Ingot.
3. Try four Stone without Gravel. Supply two Gravel and collect two Cobbled Deepslate at the street. Select Netherrack and supply sixteen Cobblestone, eight Redstone Dust and eight Coal Dust. Check a cold floor, then a Solar Hearth. The Basin needs the product filter as well as the metered input. Unfiltered surplus can take another recipe. A cold Netherrack job can hold a charge until heated. Finish or empty it before switching.
4. Stock the bench with two Golden Sheets and ten each of small cogs, large cogs and Iron Nuggets. Provide no intermediate samples. Check five passes per sheet and a total of two rolls in the separate catch. With a full catch inspect the last Depot before clearing space. Refill from idle. Repeat with one kit and with three. Remove power mid-sequence, restore it and inspect the paid work. Leave and re-enter mid-round. Expect completed steps to continue, with no fresh charge for earlier steps. Do not assert a specific random roll.

## What ran

* Run B used the early physical candidate (29fa156d and the d9ba1c51 server contract). Settings were staged directly. In B7, two paid attempts gave two mechanisms by +1,465 ticks. The nearby Artisan on its own drive made a Large Cogwheel, spending two alloy and two planks. B11 held a returned Golden Sheet on the final Depot behind 27 full slots. It drained at tick 1,208. A fresh kit at tick 1,312 gave a mechanism and left that sheet intact. **Zero salvaged parts fed back.** B12 stalled at step two without nuggets. With nuggets and separate Basin heat it finished with one salvaged sheet and four Netherrack.
* B2 retained all three workpieces during the drive interruption, then gave two mechanisms and one small cog. B8 saved at steps 10, 11 and 12. The first readback after re-entry was 44 game ticks later, already at 12, 10 and 11 across the three stations. Three mechanisms and sixteen conduits were present at tick 2,356. No claim that the server was frozen for those 44 ticks. B1 at 64 RPM gave two mechanisms and a clock by +660 ticks. Two more kits from idle brought it to four mechanisms and that clock.
* C used the same hardware with native recipe ratios (Foundry 3267c478). To stress the whole drive, the fixture deliberately enabled both front feeds at once. Players select **one** front job at a time. The bench can run alongside it. C7 (III) and C6 (V) each took eight ingots, eight hot charges and two bench kits. Table stock allowed four crafts, sheets paid for two. At +2,400 ticks each held sixteen conduits and sixteen Netherrack. C7 had one mechanism and a cog, C6 two mechanisms. C8 (II with early Hearth) returned eight sheets, sixteen Netherrack, two mechanisms and one iron ingot from three kits. C12 (cold II) waited for Gravel, then gave eight sheets, two Cobbled Deepslate and two mechanisms. The table in B and C was in the doorway. The later growth test caught that collision. The corrected line moves the table one block, uses one through connection and two lifts, and keeps both entrance blocks clear.
* **Recommendation** is to keep heat optional from I, draw a cold floor at II and show the Solar Hearth at III. Earlier heat works just as well. Waiting saves six panels, a Glowstone Core, a Solar Heat Receiver and an Insulated Thermal Cell when the player first needs the extra head. On Normal that defers fourteen Copper Sheets just in those four ingredients (4 + 4 + 3 + 3). An existing sound floor or heater is accepted. The Hearth supplies its own 10 kW. A receiver alone needs the equivalent of nine clear midday panels. This is a parts comparison, not time to acquire them in Survival.

## Cost and staffed alternative

The recorded starter bill totaled 47 parts. The ordinary floor comparison in DirectMillGameTests counted cumulative 93, 133, 172 and 181 at II–V including reuse. The optional bench is separate. III after II added one barrel, eight Bricks, three conduits, six Glass, six Polished Blackstone Bricks, one Project Table, two Shroomlights and thirteen Stone Bricks. A new drawing can show a Hearth where an upgrade keeps its installed floor. IV added an Advanced Compact Water Mill, eighteen Deepslate Tiles, two Glass, four Polished Blackstone Bricks, a Press Golem, a Project Table and twelve Stripped Spruce Logs. V added another Advanced Compact Water Mill, a Mechanical Assembly Golem, five Polished Blackstone Bricks, one Shroomlight and one Waxed Copper Grate. Counts describe physical parts on this path, not equivalent resource values.

IV uses drawer stock to press gold without the player moving it to the front. V can spend that sheet in the same drawer. At 256 RPM with equal workers, paid a Gold Ingot and five each of the three parts per attempt, the specialist completed eight rolls by 512 ticks. The maxed Advanced Refinery completed four by that cutoff and eight by 1,024. In the 62-case pass six and three respectively were usable mechanisms at the cutoff, six in the control by the end. Rolls vary. Both crews used 5,120 SU. This is a separately powered staff comparison. The wheel figures above cover the physical presses and hands only.


## Focused replay

Use a disposable QA worktree with Java 21. This hardware slice consumes the new route and precision APIs. Before those land, use hardware `7e85ad56089b0b72bf41b2864677776f72bb056a`, overlay the Java changes from Dispatch `88c8e75c96ea157f06fa77505c5eee32ac43a2d1` (includes Foundry `efd65d980b1c6df77cf375e8fe0976e0c5d0424d`) and Deep `541e579e9150eb8cd6657c1aaa5804e1cb05f1a2`, each against `762499151e06cd4ce6da849fd53f1d7d7f76c962`. In a throwaway copy this is equivalent to the following command for each of those two heads. The original local run used isolated Gradle source directories and three-way combined WorkshopPlan and ConstructionWorkshopGameTests. All 48 overlaid Java files match the three-way replay byte for byte (temporary index tree `37559691bab5bedea1e02456bdb8032f22560ea3`). Skip overlays after their respective changes are on main.

```sh
git diff 762499151e06cd4ce6da849fd53f1d7d7f76c962 "$head" -- coppermine/src/main/java coppermine/src/testmod/java | git apply --3way
```

Run only on disposable fixtures. The local exception checks physical timing and payment across dependency branches before consuming shared CI.

```sh
bash gradlew -Pcoppermine -PcopperTests compileJava
bash gradlew -Pcoppermine -PcopperTests runGameTestServer \
  -PgameTests=clockmakerusesonlysparecellsateverytier,pressandhandfinishfiveroundsineveryrotation,gearedpressandbenchkeepeverystroke,wrongpartpauseanddisconnectedbranchkeepthework,bothinstalledpressesdeliver,twoclockmakerrollsfromstock,press_clockworks,frontdeliveryandpaid,onlyauthoredcompatible,islandbillcounts,fittingnames,fittingchecks,sawmillfitsthenextpair,directworkshoppress,personalpresscompletes,pressusestheupper,presssharesitsgold,originalpressshifts,automaticpresswaits,pressshipsmetered,presscompactsacharge,mixershipsonlytheselected,mixeralloys,pressingordercrafts,coveredworkshoponly,coveredworkshopall,omniinspectsoriginal,presswaitsformanual,upgradeskeepthesurface,assistingonepress,pressfinishesanoldguide,paidpressguide,acoldburner,workshop_commission,workshop_connections,sharedmilldrivesboth,notiercanmove,billkeepstheactual,rotatedworkshopsamples,donotfireoveraninstalledheater,coldmixerusesanordinary,coveredworkshopfloor,conduit_precision
```

WorkshopConnectionGameTests checks installed recipe definitions across all four profiles. WorkshopCommissionGameTests came from Deep `342b50cd6b01dd02c963f417574a103e9088fa1c` with the retained cold floor, updated table and entrance offsets on this slice. It covers the actual server lesson and receipt including Builder, independent rotated settings, unauthorized access, interrupted setup, repair and the table's two faces. PressingHouseGameTests exercises the physical outputs. The full drive stress test deliberately enables both idle front arms at once. The table and paired bench tests use per-connection service actions. Other focused cases include all four copy tiers, covers, shaft alternatives, the unchanged Mixer socket, adjacent ownership and all-family growth.

**Result** · [62/62 focused](focused.txt) followed by [72/72 combined](combined.txt) including the ten native conduit checks. These runs overlap. The Press contribution is thirteen additional cases counting the ten transferred from Deep. The four workshop connection cases stay with Deep.

During direct-copy checks the removed crank could land on the Depot. The shop correctly refused the first paste. The subsequent attempt to place the next tier masked the cause with a passage error. With the fixture picking up and accounting for that crank before setup, four direct stages and twelve temporary repeats of the V path passed together. Those twelve local repeats are excluded from registration, totals and the combined run.

## Four industrial profiles on the server

The [profile readbacks](profiles.txt) cover four scenarios on each of four fresh GameTest worlds with the same combined Java sources as the 72-case run above. Each world actually loaded its own profile. The local exception exercises combined APIs and per-world recipe packs ahead of integration. CI normally runs on Normal. No extra registered tests or production changes. These are staged server checks. Only Normal has a separate client run.

| Profile | Copper Ingots | Extra drawer parts for both orders | Conduits | Test tick at final stock check |
| --- | ---: | --- | ---: | ---: |
| Easy | 4 | None | 16 | 1,058 |
| Expert | 4 | 2 Pressure Frames and 2 Ceramic Seals | 16 | 1,058 |
| Extreme | 4 | 2 Frame Banks and 2 Thermal Regulators | 16 | 1,057 |
| Normal | 8 | None | 16 | 2,017 |

All four also consumed 4 Andesite Alloy, 2 Redstone Dust, 2 Shafts and 2 Fluid Pipes. These bills come from the guide, independently of the pattern read from the installed recipe. The press made the sheets. The table waited behind 27 full stacks for 160 ticks after the first payable craft. Opening one slot yielded both orders. The remaining 1,664 Dirt stayed put. The check waited for the press to finish and found no raw stock, held item, spare sheets, drawer groups or buffered craft. Switching to Iron Sheets then returned one sheet to the shared barrel and left all sixteen conduits above the door. The tick counts include the deliberate blockage and check for an idle press.

In each profile the other three cases passed unchanged. The II stress case drove both heads, waited for Gravel and then for heat, and produced the selected cold and hot blocks. The III case repaired one wrong channel without touching its neighbor's priority and verified a heated shipment. The bench delivered two paid rolls past a full catch and left no unused kits in the hands, on the Depots or in stock. Random salvage counts as a delivered roll. A roll need not be a usable mechanism.

### Replay a profile

Use this evidence commit in a throwaway checkout with a fresh GameTest directory. It already contains the hardware. Apply the two Java overlays from the combined replay above. Apply [the test-only patch](profile-fixture.patch) once. This changes only the payment fixture, assertions and diagnostic prints for the table case. The original run overlaid that test class from a separate source directory. Select one profile per new world. The following shell example refuses to overwrite a world. Use a fresh disposable directory for each subsequent run.

```sh
git apply docs/evidence/machinist-971-press/profile-fixture.patch
export PRESS_QA_PROFILE=expert  # easy, expert, extreme or normal
world=runs/coppermine-gametest/world
mkdir -p runs/coppermine-gametest
mkdir "$world" || exit 1
printf '{"schema":1,"active":"normal","pending":"%s","history":[]}\n' "$PRESS_QA_PROFILE" >"$world/coppermine-industrial.json"
bash gradlew --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests \
  -PgameTests=pressingordercrafts,bothinstalledpressesdeliver,twoclockmakerrollsfromstock,heatedreceiptandindividualfilterrepair runGameTestServer
```

Verify the activated profile in the journal, the three `PRESSQA` lines including the actual pattern, and `All 4 required tests passed`. Remove the disposable fixture from consideration for any ordinary run. The extra assertion expects the selected profile in the environment.

## Four metals in the shared barrel

[Observed stock at each handoff](mixed.txt) · [Disposable test patch](mixed.patch)

These are two private GameTests. A fixture built and registered a south-facing II and a west-facing III in separate test plots. It supplied the materials, selected jobs with the server's preview and confirm actions, and staged a blockage. Workshop setup used individual connection actions. The installed wheel, press, Basin and conduits ran in game. This checks paid deliveries and switching. It does not exercise the client or count toward the PR's +13.

1. Put one Copper Ingot, one Brass Ingot, one Gold Ingot and one Iron Ingot in separate slots. Fill the other 23 slots with dirt. Leave two Stone and one Gravel in the Basin supply barrel.
2. Start Copper Sheets. Once the ingot reaches the Depot, fill its vacated slot with 64 dirt. Wait 160 ticks after the sheet appears. In both plots the sheet stayed on its Depot. Requesting Brass Sheets returned “Finish or clear the item on the Depot.” The current job remained Copper Sheets.
3. Remove the extra 64 dirt. Switch only after the prior sheet has returned and the press is clear. Select Brass Sheets, Golden Sheets, then Iron Sheets. Each time only that ingot left stock. The cold charge remained intact until the switch to Cobbled Deepslate.
4. After the block arrives, select Copper Sheets again. Wait 120 ticks and replace one more dirt stack with one Copper Ingot. At the final check both barrels held two Copper Sheets, one Brass Sheet, one Golden Sheet and one Iron Sheet apiece with 22 dirt stacks and no ingots. Both street catches held one Cobbled Deepslate apiece. III's order barrel and drawer groups remained empty.

| GameTest tick | II | III |
| --- | ---: | ---: |
| Load the four metals | 61 | 61 |
| Switch refused, then free the slot | 368 | 353 |
| Copper returned | 375 | 368 |
| Brass returned | 629 | 634 |
| Gold returned | 889 | 894 |
| Iron returned | 1,149 | 1,154 |
| Cold block collected at street | 1,409 | 1,398 |
| Final stock check after restocking and settling | 1,889 | 1,874 |

The arrays in the log follow copper, brass, gold, iron. The tick values are observations and may vary between runs.

### Replay only in a fresh disposable worktree

Java 21. Use the patch from this evidence directory. The test uses hardware `5bbc4ed7934f7171f2394c122c1e94c6951cec6f` (Java unchanged from `7e85ad56`), ordinary controls `1f3117f3`, Deep `541e579e` and the workshop Java from Dispatch `88c8e75c`. To reconstruct the Java combination in a clean throwaway checkout of this evidence branch, fetch the pins if needed, then run the following once. These source combinations are provisional until the actual landings.

```sh
set -eu
base=762499151e06cd4ce6da849fd53f1d7d7f76c962
apply_java_971() {
    git diff "$1" "$2" -- coppermine/src/main/java coppermine/src/testmod/java | git apply --3way
}
apply_java_971 "$base" 1f3117f3d354f958ee4d58b62955bdae5f1d9420
apply_java_971 "$base" 541e579e9150eb8cd6657c1aaa5804e1cb05f1a2
apply_java_971 6440994e6093d2a3f4dc5638a2563403eba3d773 88c8e75c96ea157f06fa77505c5eee32ac43a2d1
git apply docs/evidence/machinist-971-press/mixed.patch
test ! -e runs/coppermine-gametest/world
bash gradlew --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests \
  -PgameTests=press_mixed_qa compileJava runGameTestServer
```

Expect two cases in `press_mixed_qa:0`, eight `MIX971` lines per tier and `All 2 required tests passed`. Keep the fixture out of normal registration.
