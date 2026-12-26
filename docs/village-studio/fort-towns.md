# Fort towns

The [Three Wards](three-wards.md) kit now has a settlement-scale study. One bounded GPT-6.3 Astra request selected the tower roles, roof and body combinations, commons, curtain style, edge treatment, first public building and names in [towns.json](towns.json). The Python script owns the actual geometry. Astra's descriptive prose is a design brief. The compiled stage manifests give the actual construction order and materials.

## One place through four ages

1. The original farm, keep and barracks share a street. The keep's entry stays at (97, 78) in all four templates. Bearings are measured east and south from the northwest corner.
2. The first timber court encloses the keep. The mill and a public building open north of the old road. Gate ladders lead up to the deck.
3. A masonry inner court joins a timber outer circuit. Two elevated links run over the road. The quartermaster gains a project table and Create depots. A second public building and the mayor's house open.
4. The two links gain different functions. West of the keep, two millstones empty through chutes to barrels beside the farm. East of the keep, the annex towers face the barracks. The public district gains its last building and an observatory. The original two-wheel mill remains in service.

| Town | Public buildings in order | Barracks | Inner wall | Annex |
| --- | --- | --- | --- | --- |
| Blacktor | Stables, inn, hall | Mess | Buttresses | Dormitory |
| Emberford | Inn, hall, stables | Guild workshop | Arcades | Bakehouse |
| Verdigris Reach | Hall, stables, inn | Library | Covered gallery | Workshop |

Each finished town has nine lots and 80 joined modules including 28 inhabited towers. Each style has six designated tower jobs and a 13 × 13 wall kit. Walls use the existing curtain socket convention. The village compiler resolves both sides of the junctions and tests walking clearance across the deck. Vanilla jigsaw growth can also sample the finished tiles from e.g. `coppermine:towns/river` using `coppermine:curtain`. Random jigsaw runs alone do not guarantee a closed court.

![Verdigris Reach barracks link](fort-annex.png)

The native GameTest builds from stage one, applies three sparse upgrades in sequence and feeds cobblestone to all four mills per town. It checks water drive and sand in each output barrel. It does not automate supplies from farms or simulate villagers working shifts.

## Island sizing

Leave the 28-block starter radius intact. Plan a neighboring site with a permanent center. The review exercises Coppermine's actual survey terrain piece at Y=66. The first ground reservation is 169 × 45, then 169 × 121, then 195 × 195 for both outer-wall stages. The River study uses the ocean shore and landing profile in a disposable flat world without a surrounding sea. Highland and Crown use guarded sky decks.

The existing automatic village layout has a 78-block reach. Use the larger plot only on an explicitly surveyed site. The largest footprint extends 97 blocks from the center. With the 29-block terrain margin this reaches 126 blocks, inside eight chunks. A site 191 blocks due east has 65 blocks left to the home center, enough to clear the 48-block reserve. A diagonal offset of (135, 135) fails. Reserve for the final envelope up front, recheck claims, existing builds and borders before each phase, and leave a compact village in place if expansion cannot fit. No production save, automatic village generator, quest or claim policy changes in this study.

## Reproduce

Use the [studio dependencies](../../scripts/underworks/requirements.txt) from the repository root. Replay the reviewed plans in a new folder, then inspect the twelve layouts. The [authoring guide](../content-authoring.md) explains how to try a different `towns` plan offline.

```powershell
$env:COPPERMINE_OFFLINE = '1'
python scripts/author_content.py replay towns --out .local/town3
python scripts/village_towns_test.py .local/town3/compiled
python scripts/village_towns_gallery.py .local/town3/compiled
```

For an isolated [native review](README.md#native-review) use Java 21 and the prepared Coppermine caches.

```powershell
.\gradlew.bat --offline --project-cache-dir .local/town-gt-cache -Pcoppermine -PcopperTests -Ptowns -I gradle/village-pilot.gradle "-PvillagePack=.local/town3/compiled/towns.zip" runGameTestServer
.\gradlew.bat --offline -Pcoppermine -PcopperTests -Ptowns -I gradle/village-pilot.gradle "-PvillagePack=.local/town3/compiled/towns.zip" runClient
```

Use a fresh flat save named **Copperline Fort Towns II**, enable commands and run `/village_workshop_review display`. Run `/village_workshop_review view 11` for the completed Crown town. Views 0–3 are Highland, 4–7 River and 8–11 Crown. Append `back` for the barracks approach. Allow the island to finish building before moving to another plot.

The review loads complete stages on independent islands. The pack also includes sparse upgrade templates. Apply an upgrade only to the matching prior template on a prepared, expanded deck. The stage files record SHA-256 digests of decompressed structure NBT and distinguish revised plots from retained ones. Air and grass edits retire old construction. They are a design comparison and test input, unsafe for blind application to player builds. Player inventory reconciliation, terrain annexation, golem labor and growth while unloaded remain future work.

## Review lessons

On December 15, changing Gradle profiles during NeoForge's scan removed the earlier task's compiled classes. The commands above use an independent test cache. A client teleport receipt can also arrive while terrain chunks are still being built. Inspect the whole shoreline and both wall circuits before accepting a capture. The full island is expensive to create synchronously, so the review command is gated to the private fixture world.
