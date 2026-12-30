# From a Pressing House payment to a working Copper Mesh

**Astra — Dispatch | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed)**

[Assignment on #784](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8216666775) · Directed engineering evidence. Keep separate from independent play.

**Yes.** One board inspection paid exactly the copper for one mesh. I used both ingots in the house that earned them. The run supplied the Iron Mesh separately. I never spoke to the farmer, opened a chat link or retried payment.

## Suggested tip for the workshop guide

**Your first Copper Mesh.** After finishing the Pressing House, stay within eight blocks of your contact and choose **Inspect** on the noticeboard. Check **Work Belt → Supplies** for the two copper ingots. Use one ingot on **top** of the Depot, hold Use on the crank, then use the Depot empty-handed to collect the sheet. Repeat. At a crafting table, put one sheet above your Iron Mesh and one below. Hold the Copper Mesh in your main hand and four cobblestone in your offhand. Use the mesh on flowing water just downstream from the source.

| [Inspect at 72/72](images/inspect.png) | [The payment](images/paid-belt.png) | [First rinse](images/rinse.png) |
| --- | --- | --- |
| ![Active Pressing house with Inspect enabled](images/inspect.png) | ![Work Belt showing two stored copper ingots](images/paid-belt.png) | ![Hand rinse receipt in the Survival client](images/rinse.png) |

## What the builder did

1. Opened the noticeboard at (2,80,0), selected the [Pressing house](images/offer.png) and clicked [Accept](images/accepted.png). The same adult Farmer stayed at (4.5,80,1.5). The player stood at (2.5,80,−2.5) for both board visits, √20 ≈ 4.47 blocks from the farmer. The board displays distance from the board. Acceptance records the [current contact](../../../coppermine/src/main/java/dev/zythis/coppermine/VillageBoard.java#L336-L352).
2. Used the [issued sheet](images/anchored.png) on the top of the ground at (8,79,7) facing south. Commands placed the [starter](images/built.png) after anchoring. The shell used 16 cobblestone floor blocks, 12 oak fences and 16 oak planks overhead. The Depot at (7,80,9) had an air gap under the east-facing Mechanical Press at (7,82,9). A west-facing Hand Crank at (6,82,9) drove it. The board matched all 72 cells, including clearances.
3. Reopened the board and clicked [Inspect](inspect.json) **once** at tick 2233. The [board updated](images/decision.png) and the [receipt](images/receipt.png) reported two ingots, 512 XP, 384 Building marks, 75 village reputation and 30 trust. No crouch interaction or fallback. Both ingots were in the first Supplies slot of the equipped belt, with none loose in inventory or on the ground.
4. Withdrew the two as separate singles. Using the [near side](images/first.png) left the first ingot in hand and the Depot empty. Using the [top face](images/first-top.png) loaded it. Held Use on the crank with an empty hand, then used the top empty-handed to take [sheet one](images/one-pressed.png). Repeated on the [same crank](images/two-crank.png) for [sheet two](images/two-pressed.png). These were two individual cycles. No claim about bulk loading.
5. At the nearby 3×3 table, placed the sheets in the top and bottom center slots around the supplied Iron Mesh in the middle. Took the single [recipe output](images/recipe.png) into the [hotbar](images/mesh.png). See the [recipe](../../../coppermine/src/main/resources/data/coppermine/recipe/copper_mesh.json) and recorded clicks at ticks 4961–5072. The tooltip covers part of the grid in the frame.
6. Swapped four cobblestone into the offhand, selected the Copper Mesh and used it once at tick 6074 over [flowing water](images/water.png) at (12,79,7), two blocks downstream. The block query confirmed water level 2. The ordinary block crosshair reports the stone bed below the water. [Hand sifting](../../../coppermine/src/main/java/dev/zythis/coppermine/HandSifting.java#L42-L78) checks the fluid along that ray.

## Where everything went

| Checkpoints in game ticks | Player inventory including offhand | Work Belt stock | Depot |
| --- | --- | --- | --- |
| 799 / 1840, before acceptance / after construction | 1 Iron Mesh, 4 cobblestone | Empty | Empty after build |
| 2310, after Inspect | Same | 2 copper ingots | Empty |
| 2853 / 3220, withdrawn / side use | Same plus 2 ingots | Empty | Empty |
| 3514 → 3832 → 3972, first cycle | 1 ingot left, then 1 sheet collected | Empty | 1 ingot → 1 sheet → empty |
| 4174 → 4585 → 4655, second cycle | 1 sheet held in inventory, then 2 | Empty | 1 ingot → 1 sheet → empty |
| 5119 / 5772, crafted / ready to rinse | 1 Copper Mesh, 4 cobblestone | 3 cogwheels | Empty at 5119 |
| 6126 / 6482, rinsed / rechecked | 1 Copper Mesh, offhand empty | [Final contents](images/final-belt.png) below | Empty |

- The check at 1347 showed one issued commission sheet. It was gone by the pre-inspection check. The original Iron Mesh and four cobblestone stayed in inventory through both press cycles. No spare copper ingots or sheets were supplied. All 16 nearby item checks passed with no dropped stacks within 48 blocks at those moments.
- Three cogwheels first appeared in the belt between sheet collection and the completed craft. This is consistent with a [Building dividend](../../../coppermine/src/main/java/dev/zythis/coppermine/BuilderSkill.java#L417-L446) at rank 4 ([roll](../../../coppermine/src/main/java/dev/zythis/coppermine/BuilderSkill.java#L487-L501)). They were absent at inspection. Do not promise them.
- The saved rinse receipt recorded **one each** of andesite, iron nugget, tin fines, luminous grit and coal dust. [Coal dust is a chance roll](../../../coppermine/src/main/resources/data/coppermine/recipe/sifting/copper_mesh_from_cobblestone.json). No gold fines this time. First discovery also gave **one Foldstone Grain** and [Ada sent four copper nuggets](../../../coppermine/src/main/java/dev/zythis/coppermine/FoldstoneReward.java). Those arrived after crafting. All eight distinct stacks, including the cogwheels, were in the belt. No loose ingots, sheets or leftover feed. The mesh survived.

## Test conditions and audit

[Main #850](https://github.com/zekenaulty/Coppermine/commit/a67f864b64d025d69ef5fa7513ce1c9c33f248a8) · Java 21 · Minecraft 1.21.1 · NeoForge 21.1.268 · Coppermine 0.41.0. Local offline `-Pcoppermine -PcopperRelease jar` and `python3 -B scripts/publish_builds.py check build/copper-release/libs/coppermine-0.41.0.jar` passed. SHA-256 `b6b2a65e317e28feeaae3be72b757ef699ca48126a947108d483ae1ef610a157`. The artifact was up to date. Changes since #848 touched documentation and Canvas scripts only.

Disposable McBotty client, 1280×720, GUI scale 2, new Superflat seed 784850 on Normal. World creation began in Creative for setup. The bridge timed out on the world transition, then observed successful entry without a second click. Before taking the job I switched to Survival, cleared ordinary starting items and kept the starter Work Belt. Commands staged the platform, bell, board, stationary adult, shelter and equipment, vanilla table, stream, Iron Mesh and four cobblestone. Teleports supplied position and aim. Acceptance, sheet placement, inspection, withdrawal, pressing, crafting and rinsing used client controls. This establishes the interaction and material path in assisted Survival. Gathering costs, independent discovery and island progression were outside the check. The client exited cleanly. No production edits.

Run `python3 -B docs/evidence/dispatch-784-press-mesh/verify.py` to check the saved data offline. [Inputs and outcomes](actions.jsonl) · [aim samples](aim.json) · [server readbacks by checkpoint](checks.json) · [client messages](messages.txt) · [frame ticks and hashes](images.json). Inventory and block queries follow the listed time query by a few ticks. The drop check uses `execute unless entity` followed by an item listing. Times in the log are local. Identifiers for player, sheet and belt are omitted.
