# Pressing House after a barrel upgrade

Directed engineering for [#971](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8281125629). Keep these answers away from independent players.

## Reproduce

- [Control](https://github.com/zekenaulty/Coppermine/commit/29e08a638f847a85950f7f6329bca991493bf1d9) and [candidate](https://github.com/zekenaulty/Coppermine/commit/feba36205788ead40c637698a9cee2e9f8d18649). The same QA command fixture is separate from both. The candidate client has the exact production source of this commit. The regression edit is in the test source set only.
- Use the locked runtime, Java 21, and a **new disposable** singleplayer world in each run. Put [DispatchShop971.java](DispatchShop971.java) under `barrel-qa` in an empty temporary directory and export that directory as `H`. Pass [barrel-qa.gradle](barrel-qa.gradle) via `-I` to the offline `-Pcoppermine -PcopperRelease jar` build only for these sessions. Use McBotty, seed `971805`, GUI scale 2, cheats for staging, Survival for interaction, normal advancing game time. Client JAR hashes accompany the runs. No staged class belongs in the production JAR.
- Each input log lists commands, clicks, keys and original capture identifiers. Only the relevant images are retained. Each server log is filtered to the QA command samples. Repeated samples are observations of the same stock. The first installation sample precedes water and drive settlement.
- The fixture supplies terrain, location, completed lot and registration, 64 RPM compact drives, and specified inventory. `kit` calls the real in-place storage upgrade on the barrel by the Depot, without testing kit acquisition or charging a player. `half` supplies one Andesite Alloy. `parts` adds the missing non-sheet ingredients of one bill. Only the pre-fix control stages prior sheets directly. The candidate runs below press ingots in the game. Connections were applied individually through Service. Selection, confirmation, inventory clicks, Refresh and Repair used client controls. An invalid index is a separate server probe.

## Before editing · south III, Normal, 854 × 480

[Server](base/server.txt) · [inputs](base/input.jsonl) · [QA digest](base/qa-jar.sha256)

At (2, 80, 6), [vanilla](base/vanilla0.png) showed four sheets left in the barrel, the four fresh ingots needed and [the outstanding parts](base/vanilla1.png) after one Alloy was supplied. The installed upgrade returned UPGRADED. Slot count rose from 27 to 45. [Copper](base/upgraded0.png) still had seven connections and the same items but lost both readings. The full bill by itself could not tell the builder which parts were already present.

## Candidate · south III, Normal, 854 × 480

[Server](small/server.txt) · [inputs](small/input.jsonl) · [QA digest](small/qa-jar.sha256)

1. After the copper upgrade the sheet job took four ingots. At tick 1858 it had three returned sheets and one ingot on the Depot. After switching to conduits all [four sheets](small/fourStore.png) remained in the barrel. The table held one Alloy. An invalid index was refused and the selected job remained conduits. Compare [Service](small/upgraded0.png) and [the missing parts](small/upgraded1.png) against the control.
2. I [took the sheets](small/taken.png) by hand and put them into the occupied first Supplies slot. This [swapped the Alloy](small/manual.png) into my hand, then my inventory on close. [The table needed two Alloy](small/tableShort0.png). At tick 3829 the [Alloy was back in the second slot](small/inSupplies.png) and [only one was missing](small/oneAlloy0.png). No new ingots went in.
3. At tick 3923 the table had four sheets, two Alloy, one Redstone Dust, one Shaft and one Fluid Pipe. At 4039 the feed barrel, Depot, table parts and output buffer were empty, the builder held only the book and [eight conduits had arrived](small/manualDelivery.png) in the barrel over the door. Refresh distinguishes that delivery from the next bill.
4. A staged channel change [blocked the line](small/channelBreak0.png). [One face](small/channelFault.png) was [repaired](small/channelFixedDone.png). A staged [lock](small/noAccess0.png) on the empty feed barrel suppressed the readout. [Removing it](small/accessRestored0.png) restored the actual empty view. The eight conduits remained in the high barrel. A fresh view did not count those old items as another delivery.

## Candidate · east IV, 1280 × 720

[Server](wide/server.txt) · [inputs](wide/input.jsonl) · [QA digest](wide/qa-jar.sha256)

The [east site](wide/fourManage.png) took copper and iron upgrades. Feed at (20, 80, 6), front Supplies at (18, 80, 5), delivery at (18, 82, 6). The linked rear worker ran at 64 RPM. I gave its table one Gold Ingot and chose Golden Sheet in the fixture. It retained one sheet independently. Profile changes used the normal command, save to title and rejoin.

Each order yields eight conduits and calls for two Andesite Alloy, one Redstone Dust, one Shaft and one Fluid Pipe in front Supplies. The server bill and Service previews also show the following differences.

| Profile | Fresh Copper Ingots | Additional parts | Verification |
|---|---:|---|---|
| [Normal](wide/eastLocked.png) | 4 | None | Menu here, paid III and V |
| [Easy](wide/easyPreview0.png) | 2 | [None](wide/easyPreview1.png) | Recipe and preview |
| [Expert](wide/expertPreview0.png) | 2 | [Pressure Frame and Ceramic Seal](wide/expertPreview1.png) | Recipe and preview |
| [Extreme](wide/extremePreview0.png) | 2 | [Reinforced Frame Bank and Thermal Regulator](wide/extremePreview1.png) | Paid IV |

For Extreme I selected the job through the screen. The invalid server index left it selected. The [partial drawer](wide/extremeMissing0.png) needed one more Alloy plus the other [parts](wide/extremeMissing1.png). When Supplies were complete, [only two ingots were missing](wide/eastNoFeed0.png). Both went to the Depot at tick 3941. At 4198, [one on the Depot and one sheet at the table](wide/eastProgress0.png) covered the copper. The next server read at 4334 showed eight delivered and all listed inputs spent. [Refresh](wide/eastProgress2.png) recorded that delivery. Client and server readings are sampled separately and can straddle a transfer. The eight stayed in the upper barrel through tick 5463. That last east sample is after switching back to Normal. It reports that the pinned table order needs replacement, withholds the stock reading and preserves the delivery. I left that old shop alone and staged the north site separately. No carried input or rear sheet was spent.

## Candidate · north V, Normal, 1280 × 720

On a second staged site in the wide run, the feed barrel at (6, 80, −14) took all five upgrades through netherite. The rear pair remained linked with both docks at 64 RPM, bonus active and one Golden Sheet left in the rear drawer. The front pressed four Copper Ingots into four [returned sheets](wide/northStock0.png) before the change to conduits. They survived an invalid index, [a changed channel](wide/northRepairBreak0.png) and [individual repair](wide/northRepairFixedDone.png). They stayed in the barrel through the entire following order.

- At 9032 two fresh ingots were [on the Depot](wide/partial0.png). Service identified two ingots still needed and offered two of the four sheets for manual use. At 9578 [two new sheets](wide/twoPressed0.png) were in Supplies. The same two-unit gap remained.
- I added the Normal parts. [Only copper was missing](wide/justCopper0.png). At 9991 two further ingots in the barrel plus the two new sheets covered the bill. At 10223 the [last ingot and three sheets](wide/northProgress0.png) covered it. No player handling of sheets for this order.
- Refresh [observed delivery](wide/northProgress2.png). At 10478 and 11021 the high barrel held eight, the original four sheets remained, and the ingots, Depot, front ingredients and craft buffer were empty. The builder carried only the book. A later [fresh view](wide/northPaid0.png) reports the requirements for another batch. The rear Golden Sheet is unrelated to front stock.

## Automated checks and limits

[Three focused GameTests](focused.txt) ran before routing because the disposable client cannot establish fitted quantity, untouched loot, drawer reserve or serialized state by sight. Use the offline test configuration with `-PgameTests=pressingordercraftstwo,pintheprofilesownconduitrecipe,presssharesitsgoldsheets`. The same paid Press test now compares the vanilla guide with all five upgrades in one tick and checks each upgraded barrel's serialized state before and after the read. It covers a reserved sheet, a partial feed plus Depot work, unopened loot, 68 fitted sheets, lock and stock revision. No new registrations or floors. Release build SHA-256 `3786fe06c206b4d5d575063bfe50831089d4402bc8ef3291a5cc464b355fe84f` excludes both test and QA classes. The guide class matches the instrumented client byte for byte.

These checks cover loaded, directed Press orders. They do not measure player discovery, independent construction, all combinations of profile and tier, other families or relative throughput. The front sheet and conduit jobs were exercised. No new optional Clockmaker run. No recovery fault or unload was induced in the client. The existing storage guard still excludes swaps, unavailable chunks and recovery. Earlier stages, permissions, collection mechanics and the owner's clean Survival run remain unchanged.
