# Wash House to Assay Works · #784 V1

**Use the Assay Works when the mill has a mixed backlog.** Keep the mill grinding. Send gravel and sand to the assay chamber, take flint and clay out separately and give recovered tin and gold a real second wash. Those fines can otherwise enter the kiln dry. The original front fan still serves small orders while the tower works. A dedicated smeltery can keep firing clean stock instead of waiting behind a clogged wash hopper.

This is a family slice for [Dispatch's integration](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8179527383). The optional outlets require the shared hooks described below. The [measurements](measurements.txt) come from fresh, staged NeoForge servers. Only the [earlier hand-crank trial](../784-workshops/README.md) is client evidence. I did not play a fresh island, operate a merchant screen or measure an unattended district.

## Fit and operate the catches

Stand at the door looking in. Keep the front of the rear chamber free for a bucket. At chamber height place ordinary barrels with **both lids up**. Coordinates are right, up and forward from the registered ground corner.

| Location | What arrives | Next use |
| --- | --- | --- |
| Behind the chamber (1,5,7) | Flint and clay balls | One flint with eight coal dust under the press makes a carbon pellet. The Mixing House combines one clay ball, one sand and one gravel into two dirt. |
| Right of the chamber (2,5,6) | Iron nuggets, loose tin and gold fines | Collect nuggets. Return each grade of fines to the top in a separate lot for washing. |
| Existing bottom barrel (1,1,6) | Fired metal | Send ingots to the press or trade completed lots. |

Either upright catch engages sorting on this registered Tier V wash socket. No other building gains a catch. With both spaces loaded and neither barrel upright the ordinary down port is unchanged. A missing or full destination, pending loot, cold boundary or lost drive leaves the head in the existing saved queue. Clear the matching barrel, restore power or take the head by hand. Empty the queue before removing **both** barrels. Ordinary washed grain still goes down. Named stacks with changed components and unrecognized items keep their normal route. One turn moves at most one head into one slot. No roll, tag, saved machine mode or recipe is added.

The two barrels cost 12 planks and four wooden slabs in Java Edition. They fit unused space inside the same lot and require no extra funnels. Do not make them compulsory on existing lots. Suggested wording for the How to page reads “Fit two barrels lids up against the chamber. Flint and clay behind, metal at right. Wash recovered fines again. Empty a full catch or take the waiting stack by hand.”

## One island route

These are Normal recipe and plan costs. The live checks exercise the stocked Spring, loaded recipes, machine transfers and production. They stage the buildings and components. Use JEI for other profiles.

1. Start with [homestead stock](../../../coppermine/src/main/java/dev/zythis/coppermine/StartBuilder.java), including the bucket, spare Spring, hammer, kelp and saplings. Grow wheat and wood. Mine the Cobbleforge for cobble, hammer for gravel, then hammer gravel for sand. Fire logs into charcoal. At running water use a [Fiber Mesh](../../refinery-meshes.md) made from four sticks and four wheat or string. Eight handfuls cost 32 cobble and guarantee eight andesite and eight iron nuggets before bonuses. Craft four alloy. Allow a 40-tick cooldown between handfuls.
2. Run a hand millstone with shafts, casing and crank. Mill cobble to sand, sand to gravel and gravel to iron fines. Smelt dry fines initially, nine singles per ingot or one packed pile per ingot. The first mechanical press costs a shaft, andesite casing and iron block. Press four more iron ingots into sheets for the fan propeller around one alloy. Add shaft and casing for the fan. A Depot costs casing and alloy. These steps avoid assuming a washer to build a washer.
3. After mill credit and nine iron fines, the [Normal Assay Office](../../../coppermine/content/chapters/04-assay.json) supplies the first crushing pair. Crushing gravel gives iron, copper and zinc fines plus clay dust. Use the front fan before firing. Hold paper or the Omni-Tool to the successful Depot plate for the [washing drawing](../../../coppermine/src/main/java/dev/zythis/coppermine/FanCommission.java). Use the [pre-wheel route](../../audits/prewheel-redstone-432.md) on harder profiles.
4. Press iron and copper for mesh upgrades. Sift sand with a Copper Mesh for two luminous grit per handful. Four grit make dust. Four dust make a glowstone block. The four lights below alone can cost 128 sand without bonuses. Substitute polished andesite for prismarine brick trim and stone bricks for prismarine, including the permitted full-block roof substitutes. Use iron bars for grilles. Glass comes from firing sand.

### Pay only the additions

The [bill test](../../../coppermine/src/testmod/java/dev/zythis/coppermine/WashHouseSupplyGameTests.java) compares the authored cells in place, including the original Depot and fan. It excludes flowing water and air. Only the crank comes out. The [full default bill](measurements.txt) lists even trim. The manual stage anchors a 9×9×9 claim. No second copy is upgraded by this helper.

| Stage | New materials | Work, drive and carry-forward |
| --- | --- | --- |
| I · Wash House | 20 floor cells, three solid stone-brick stops/dams, 12 fences, 20 roof slabs, one each of fan, Depot, crank and water source | Use the crank with a single fine. The earlier client trial retained two washed iron grains and mark 1. Keep the trough, stops, fan and Depot. |
| II · Water | Wheel, two small cogs, gearbox, two shafts, eight cobble and a source | Swap the crank for the geared connection. A small wheel takes a shaft and eight planks. A gearbox uses four cogs around a casing. Check flow and fan direction. Four orientations processed on their original Depots. |
| III · Automatic | Two Precision Funnels and two barrels. Add 23 prismarine, 12 prismarine stairs, three prismarine bricks, four matching stairs, six glass, six stripped spruce logs, two stone bricks, two lights and two grilles or permitted substitutes | Keep the wheel. Set the exit filter to washed iron grain only. One fine fed from supply produced two in collection. |
| IV · Wash tower | Chamber, drive, barrel, hopper, seven ladders, nine stone bricks, eight prismarine, five prismarine bricks, two lights and two glass | Add the tower behind the operating front. Fill the chamber once with 1,000 mB. Before the kiln is added the chamber can retain two grains from one fine for pickup. |
| V · Assay Works | Integrated Kiln, three hoppers, two barrels, four glass, four prismarine and two prismarine bricks. Optional two catches as above | Keep the chamber and water. Point charge and collection hoppers down, fuel hopper into the kiln side. Use Auto with charcoal. The working specialist recovers three washed grains per fine or three washed piles per pile. |

**Second shop.** The public depot award covers one pair once. With the first pair installed and feeding, the test assembled two more from the loaded ordinary recipes. One tube, a brass ingot and dried kelp make two Brass Funnels. Each Precision Funnel needs one of these, two further tubes, a brass sheet and a comparator. Total from scratch is five tubes, three brass ingots including two pressed into sheets, one dried kelp and two comparators. The tubes and comparator torches cost 46 redstone together, or 184 grit. Add seven quartz, five iron sheets, polishing, sticks and stone. Fiber Mesh sand pays two quartz chips per handful, four chips per quartz. Press two stone with gravel and crush the cobbled deepslate for redstone grit. For brass, use the [nine-panel midday heat route](../../../coppermine/content/chapters/07-quarryworks.json) with conduit and a receiver under a Basin. Mix copper and zinc for two brass per pair. The [lighter fitting under trial](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8179720603) is separate from this ordinary craft.

**Rear machines.** At the Project Table the [chamber](../../../coppermine/src/main/resources/data/coppermine/recipe/integration/hydraulic_washing_chamber.json) consumes four additional fans, a Depot, glass, one tank and two pipes. Two copper sheets around a barrel make the tank. Two sheets around a copper ingot make four pipes. For [geared line](../../../coppermine/content/chapters/05-hydraulics.json) witness the working wheel and 4× gauge, then four wheels with five doublings to 256 RPM. A Compact Water Mill uses four small wheels, two shafts, a casing, gearbox and five stages of large cog, small cog and shaft. The default advanced drive takes four compact mills, four further gearboxes and a water bucket. A permitted alternative still needs actual compact water power and sufficient stress capacity. For the [kiln](../../../coppermine/src/main/resources/data/coppermine/recipe/integration/integrated_kiln.json) first witness four stone going from furnace through hopper into a chest. Fabrication takes three chests, three hoppers, a furnace and two copper ingots. Each ordinary hopper costs five iron and a chest. Keep the original fan usable throughout.

## What the player can collect

Both sides received three iron fines piles at tick 0 and four copper piles at tick 1, equivalent to 27 and 36 loose fines. Stocks were already packed. Both ran at 256 RPM. The unchanged Advanced Refinery had a full 32× drive, rock generation disabled and solar heat. Count only its drawer or the workshop's final barrel. The workshop began cold with eight charcoal staged. Heat spent deducts burn credit remaining at delivery. These are elapsed server ticks, including transport.

| Revision and entry | Barrel at tick 5, iron + copper | Final barrel | Ticks to last delivery | Charcoal burn ticks |
| --- | --- | --- | ---: | ---: |
| 06d4e669 direct | 0 + 0 | 9 + 12 | 565 | 554 |
| 06d4e669 top barrel | 0 + 0 | 9 + 12 | 574 | 554 |
| 5a3898a2 and wired eff03f5e direct | 9 + 12 | 9 + 12 | 3 | 525 |
| 5a3898a2 and wired eff03f5e top barrel | 0 + 0 | 9 + 12 | 59 | 567 |

The refinery drawer reached **6 iron and 8 copper at tick 5** in all four setups. The direct specialist finished sooner. The hopper-fed specialist delivered 50% more metal but took longer. The Presswright's loaded offers accepted an eight-iron and a twelve-copper lot from copies of the barrel totals, with one iron left. Neither drawer total met its threshold. Prices here are base offers, with no claim of an actual sale. Dispatch's separate eight-iron-pile control on 5a3898a2 measured 2,064 SU for the whole wash shop and 475,136 SU for the refinery. The control delivered 24 vs 16 ingots at ticks 2 vs 3, using 600 cold and 601 warm burn ticks.

**Wet recovery on the disposable socket overlay.** Two full chamber lots, 64 gravel then 64 sand, each blocked for 16 ticks. Actual rolls yielded 17 flint, 17 clay, seven iron nuggets, 18 tin fines and four gold fines. The test compared each restored queue against both physical catches. It fed the recovered fines back by grade, collected **54 tin and 12 gold nuggets**, then fired one iron fines pile into three ingots. Total 79 ticks including jams. Rolls vary. The test checks conservation against the first roll, with a separate deterministic split fixture. The [gravel](../../../coppermine/src/main/resources/data/create/recipe/splashing/gravel.json) and [sand](../../../coppermine/src/main/resources/data/create/recipe/splashing/sand.json) recipes differ from refinery sifting. The [refinery mineral wash](../../../coppermine/src/main/java/dev/zythis/coppermine/AdvancedRefineryEntity.java) takes fines piles. The raw lots are excluded from the matched comparison.

**Interruptions.** The stocked Spring and bucket filled two trough ends. The middle source regenerated after withdrawal. At 16 RPM removing the chamber bucket held two paid piles at 143 remaining exposures for 20 ticks. Refilling resumed. A locked hopper held six washed piles with one additional input waiting. A module serialization round trip, pickup and restart delivered exactly six then three piles in 72 ticks with 1,000 mB retained. A separate restored queue held seven flint and three nuggets through a missing mate and a stopped shaft. Downward inspection, simulation and real extraction stayed empty. The hand took seven flint and restored power moved three nuggets once. A partial catch accepted two of five clay, then the other three after space opened. A pending loot barrel remained unopened. The unloaded check used a detached endpoint on a real loaded boundary and checked the cold neighbor stayed unloaded. Full server restart and sustained export remain untested.

## Replay and integrate

Local focused checks were needed for the family comparison before Dispatch's single integration PR. Use Java 21, the prepared offline cache and a fresh disposable world per run. No paid calls, player saves or shared installs. The code and tests are pinned at `93debe8ef4a3e01ad34a67f6819ab7b36a40e9cc`. For each overlay use a separate disposable checkout of its named commit and apply the family delta from `06d4e669b47980406db5ece9c927451f1406f88d` through that test SHA. Bring this evidence directory along for the adapter.

```bash
cases=wash_house,waterdrivenwashhouses,automaticwashhouse,washhouseadds
bash ./gradlew --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests \
  -PgameTests="$cases" compileJava runGameTestServer --console=plain
```

| Checkpoint | Selection | Required passes |
| --- | --- | ---: |
| Pinned base plus family | Above, no shared hooks | 7 new + 3 existing |
| `5a3898a2abc4bae53daec9d1e4a417662638810e` plus family | Append `,assayworksrecoveryagainstfulldrive` | 7 new + 4 existing |
| `eff03f5ecb1f44292f5354c9b4516637262e3908` plus family and outlet adapter | Above, including the two outlet tests | 9 new + 3 existing |

**Original overlay on [the pinned family return](https://github.com/zekenaulty/Coppermine/commit/0dfd3a1bdf4639b084e05c52b06d25a230a3692d).** Use the indexed `WorkshopSpecialists.assayLot` even without power. In the server washer tick collect one retained head before the blocked-discharge return and dirty the inventory only on a move. In the down port guard peek, simulated extraction and actual extraction. Leave hand pickup alone. [Exact scratch wiring](assay-overlay.patch) is a replay aid. For a disposable copy of eff03f5e with the family files installed, the following gives the tested sources. The actual isolated run used an alternate Gradle source directory for that washer and the two tests, leaving the retained files intact.

```bash
git apply docs/evidence/wash-house-784/assay-overlay.patch
cp docs/evidence/wash-house-784/AssayOutletGameTests.java coppermine/src/testmod/java/dev/zythis/coppermine/
sha256sum coppermine/src/main/java/dev/zythis/coppermine/HydraulicWashingChamberEntity.java
# fd60ab0288ea7290467a5c2c2d3dfdfc48dcdf4e847291858d6d3e5e11b05c87
```

The integrated suite includes [the two outlet checks](../../../coppermine/src/testmod/java/dev/zythis/coppermine/AssayOutletGameTests.java) in the nine wash-house tests. The integrated code removes the paid quantity from the chamber before notifying barrel neighbors. The [new fitting](../../workshop-tiers.md#fit-the-next-pair) is an alternative to the ordinary recipes used in this comparison. Full CI, new fitting, multiplayer, player reach on the ladder and sustained export remain outside this measurement. The hopper result is the reason to keep the port and whole-line claims separate.

### Integrated upper feed

Both upright barrels together let the powered Tier V chamber draw a compatible stack through its existing feed hopper. The hopper, barrel and chamber remain separate inventories. An unavailable, locked or reoriented hopper blocks the transfer. The partial rack keeps the original hopper rate.

In the combined focused comparison, three iron and four copper fines piles yielded nine iron and twelve copper at tick 3 with the rack, spending 525 burn ticks. Direct input also took three ticks. The same top barrel without a rack took 59 ticks and 567 heat. The 32× solar refinery reached six iron and eight copper at tick 5. A separate test locked the top hopper for 16 ticks with one pile inside it and two in the barrel, then recovered exactly nine ingots. The combined run included all eleven wash cases.
