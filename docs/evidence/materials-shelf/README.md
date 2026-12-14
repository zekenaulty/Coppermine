# Ada's materials shelf verification — Copperline 0.36.4

This change implements [issue #49](https://github.com/zekenaulty/Coppermine/issues/49).
Ada gains one **Metals & Gems** shelf in chat, the generated quest book, and
the existing JEI catalog. It adds twenty-two one-item offers: ingots and
sheets for ten metals, diamond, and emerald. The sixty existing offers and
the three existing shelf definitions retain their prior values. See the
[player and pricing guide](../../materials-shelf.md).

## Discovery and authority

Each of the twenty-one gated offers requires permanent personal evidence
of acquiring its exact item. Emerald has no discovery gate. Generated native
inventory-change advancements provide the ordinary inventory path; committed
reward, belt, portable-workshop, and transfer hooks cover direct storage
delivery. A five-second reconciliation and direct show/buy checks backfill
existing backpack, cursor, and held or equipped belt stock. An ingot and its
sheet never substitute for each other.

The service reads actual player possessions, rejects fake players and
spectators, and does not treat preview copies, filter samples, other players'
belts, backpack-contained carriers, or arbitrary nested inventory as owned
belt stock. Failed delivery cannot grant discovery. Material repair observes
the chosen actual belt ingot before it is consumed. Discovery grants no item
or XP reward and remains after consumption and reconnect.

Both user interfaces invoke the existing server purchase command. The server
checks the purchasing player's own discovery, XP points, and backpack room
on each sale. FTB team visibility does not confer purchase permission. The
existing purchase delivery and skill-mark policy are preserved.

Five missing sheet forms complete the set: tin, zinc, rose gold, steel, and
netherite. Each has a native one-ingot-to-one-sheet Create pressing recipe,
common and family plate tags, an English name, and a tinted sheet model.
Netherite sheet retains its material's fire resistance. Existing bronze and
the four Create sheet forms retain their items and recipes.

## Server and authoring verification

All **663 required native GameTests passed**. Ten added cases cover:

- Registration and recipes for all ten ingot/sheet pairs, plus an actual
  powered Mechanical Press processing each of the five new recipes.
- A locked catalog with only emerald initially available, with direct bulk
  purchase denial leaving XP untouched.
- Independent ingot and sheet inventory criteria, immediate book stock
  facts, consumption, advancement save/reload, and sheet-first discovery.
- A real FTB commission claim into an equipped belt, repeated-claim safety,
  failed delivery, and exact partial-acceptance counts.
- Legacy held belts, cursor items, copied or foreign belts, nested carriers,
  fake players, spectators, and shared-team purchase isolation.
- Affordable bulk purchases, full-backpack refusal, unchanged skill marks,
  and a first belt ingot consumed by automatic tool repair before polling.

Independent source review checked the pinned native inventory listener,
post-commit hook placement, exact belt identity, and the distinction between
discovery and stock advancement events. The pickup event accessor was
corrected before compilation. The initial compile then exposed an unsupported
cosmetic chest-name call in the test-only native-review helper; that call was
removed before the successful full run. No production behavior was changed
after the successful server suite.

All **22 Python authoring tests** passed. The quest check covers **13 chapters,
87 journal entries, and 115 generated files**. Metallurgy generation is
current. The new authoring tests verify every exact gate, separate native
criteria without rewards, all three purchase links, path validation,
deduplication, and the unchanged 16-cobblestone/24-XP anchor.

[validation.txt](validation.txt) records commands, outcomes, and log hashes.
The price guide documents the compressed ProjectE references, alloy yields,
sheet processing margin, and the existing high-rank crafting-dividend
boundary. This pass does not claim conservation of XP across every recipe.

## Native client review

See [native-client.md](native-client.md) for observed UI actions, screenshots,
quantities, fixture scope, and the exact reviewed base. The test-only helpers
are guarded by an explicit review property and the owning integrated player
in the exact disposable review world. They prepare fixtures and capture state;
they do not dispatch shop purchase commands.

The live client began with only emerald available. Native chat navigation
and an Emerald Buy click spent exactly 64 XP, reducing the supplied balance
from 256 to 192 and delivering one emerald. Moving the fixture bronze ingot
from its chest to the player's inventory unlocked only Bronze Ingot; returning
it to the chest preserved that gate while Bronze Sheet remained locked. A
native click on the generated book's Bronze Ingot Buy link then spent 8 XP,
leaving 184 and delivering one ingot without removing the chest's original.
Supplying all twenty-two items for a separately labeled model preview showed
the complete shelf and all five new sheet models. The client saved and exited
successfully. These fixtures do not establish Survival acquisition rates.

The first native setup disconnected because its test-only FTB team reset
used NeoForge's packet sender instead of FTB's Architectury transport. The
helper was corrected to the pinned FTB API before the purchase review. This
correction affects only the disposable fixture and is absent from the jar.

## Release records

[release.json](release.json) records the 0.36.4 jar digest and qualification:
ZIP integrity passed, all **854 production classes** match the server-tested
compilation byte for byte, no class from the test source set is included, and
all **117 checked catalog, language, sheet, and shop advancement resources**
match the source files.

[source-snapshot.sha256](source-snapshot.sha256) pins changed source,
configuration, generated data, tests, and player guides. Evidence files are
excluded to avoid recursive hashes. The artifact is a qualified local build;
this record does not claim installation into the owner's Minecraft instance.
