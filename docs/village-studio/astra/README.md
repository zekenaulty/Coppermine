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

With Python and nbtlib installed, run from the repository root on Windows.

```powershell
python scripts/village_astra.py list
python scripts/village_astra_build.py
python scripts/village_astra_test.py
.\gradlew.bat -Pcoppermine -PcopperTests -I gradle/astra-review.gradle runGameTestServer
.\gradlew.bat -Pcoppermine jar
```

None of these steps needs a provider key. Only `python scripts/village_astra.py run --out .local/fresh-astra` starts a new paid edition in an empty directory using OPENAI_API_KEY. It allows eight sequential calls capped at 12,000 output tokens each. An incomplete submission needs reconciliation before resume. Review the resulting decisions and receipts before replacing the numbered files here. Rebuild and test before shipping.

### Review notes

The Maze Tile Lab approach carries through at two scales. Preserve the sill, protected volume and worker clearance at each plot, then check the street and silhouette across the assembled neighborhood. A camera that framed an isolated plot ended up behind the opposite roof in a full district. Use the street approach in the assembled town for visual review. Native tests also check mill output in barrels after feeding cobblestone, since a spinning wheel alone cannot prove delivery.
