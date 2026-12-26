# Touring the Astra towns

After pulling main, restart with **Play Coppermine.cmd**. Make a new **singleplayer** world named exactly **Astra**, choose **Creative**, turn commands on and select **Superflat** under World. In the Overworld, type `/astra`. Leave flight on while the town builds. Wait for the ready message before switching towns. The first load can briefly stall while Minecraft places the fort.

![Inkspire from the first arrival point](inkspire.png)

| Command | Where to look |
| --- | --- |
| `/astra crown` | Inkspire, with a paper and survey trade |
| `/astra river` | Sheaf Quay, where grain becomes expedition supplies |
| `/astra highland` | Redfell, where farm and workshop deliveries meet |
| `/astra crown washhouse` | Nell Reed's gravel washing and sample handoff |
| `/astra crown sand_mill` | Mill, living quarters and market stalls |
| `/astra highland barracks` | The guard yard and barracks |
| `/astra river crew` | Read about the four local mill workers |

Use Tab after the town name to find all 37 stops. Fly down for the interior, then follow the street back to the central fort. Repeat a command to resume an interrupted build. Completed parcels are saved and revisiting does not repair edits. Each 504 × 504 tour sits above the flat world on a separate platform. Use a fresh save to see a rebuilt edition.

![Sand mill district](sand-mill.png)

## What changes between towns

The same 25 work plots and 12 civic and landmark plots move between districts. Every town has its own 195 × 195 inner layout with two wall circuits, 28 towers and four working mills, plus regional greens. There are 37 recurring residents and four additional mill workers per town. Their introductions describe work and progression. They do not start quests, run deliveries or build upgrades. New Sky and Ocean villages also draw individual estates from this catalog. See [island generation and repeatable revisions](../islands/README.md).

![Barracks yard](barracks.png)

## Rebuilding the edition

The eight numbered design files are the GPT-6.3 Astra extra-high run. Each batch saw the preceding decisions, the cast so far and up to three continuity notes. Work plots are ordered by footprint, then height. Civic plots and landmarks follow, ending with whole regions. The architect chooses materials, uses, forms, district relationships and workers. The compiler fits those choices to protected workshop cells, Terra buildings and tested wall connectors. Suggested external mill sites remain in the briefs. The four operational mills stay at the proven positions inside each fort.

Use Python 3.11+ with the [studio dependencies](../../../scripts/underworks/requirements.txt) and assertions enabled. From the repository root, inspect the order, verify the saved decisions and compile into a new folder.

```powershell
$env:COPPERMINE_OFFLINE = '1'
python scripts/village_astra.py list
python scripts/village_astra.py run
python scripts/author_content.py replay astra --batch 8 --out .local/astra-review
```

Both `run` and `revise` verify all eight saved decisions and their receipts offline. A missing or changed record stops the check. The optional `--out` on these two commands names an **existing** plans directory. For [new proposals](../../content-authoring.md), select `astra` or [`revision`](../islands/README.md#author-another-revision) and a batch from 1 to 8. A proposal sees the earlier decisions. Its preview replaces only the chosen batch and compiles the whole edition, including the later saved choices. Check those handoffs before adopting any change. The original network batch embedded the mill crew in its growth text. New proposals supply separate crew and district story fields.

Compare `.local/astra-review/compiled` with the shipping data. Look for 43 structures under `structure/astra`, the placement and resident ledger in `copperline/astra.json` and three layout reports at the top level. Check decompressed NBT and parsed JSON. The standalone `village_astra_build.py` writes directly to the checkout. Reserve it for an intentional rebuild in an isolated tree.

### Check the original parents

The [parent inventory](../../../scripts/village_parents.json) records the original and current payload digests. The verifier checks the current sources, then reconstructs the original requests using the old registry names and recorded compressed parent hashes. To compare an actual pre-#383 archive, start with the original commit available locally. Use a new archive and extraction directory under `.local`. Point the checker at the extracted **data** directory.

```powershell
git archive --format=zip --output=.local/astra-original.zip 68d31b803f7d89f21439dd004be78c7447443988 demo/src/main/resources/data/mycraft
Expand-Archive .local/astra-original.zip .local/astra-original
python scripts/village_preservation_test.py --historical .local/astra-original/demo/src/main/resources/data/mycraft
```

This compares workshop and estate sources across the rename, checks the original compressed files used in the requests, builds Pilot Street from the old templates and verifies both sets of Astra requests. Keep the archive separate from game resources. A mismatch calls for a comparison of the protected cells, entities and registry references. Preserve the original receipts.

### Native review

Use the prepared Java 21 setup and the [isolated review procedure](../README.md#native-review). An overlay loads the candidate for this trial only. The normal build still reads the shipped resources.

```powershell
.\gradlew.bat --offline -Pcoppermine -PcopperTests "-PastraOverlay=.local/astra-review/compiled" -I gradle/astra-review.gradle runGameTestServer
```

### Review notes

The Maze Tile Lab approach carries through at two scales. Preserve the sill, protected volume and worker clearance at each plot, then check the street and silhouette across the assembled neighborhood. A camera that framed an isolated plot ended up behind the opposite roof in a full district. Use the street approach in the assembled town for visual review. Native tests also check mill output in barrels after feeding cobblestone, since a spinning wheel alone cannot prove delivery.
