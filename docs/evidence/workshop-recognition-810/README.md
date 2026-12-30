# Can Angus see a sheet supplier before the first sheet?

**He can see a possible path. He cannot tell who owns the ingot.** Today's [direct fetch](../../../coppermine/src/main/java/dev/zythis/coppermine/AbstractMechanicalGolemEntity.java#L770-L793) asks what is in reach. The extra observations below are a test of what existing APIs can tell an observer. They do not run in the worker.

## Try one change

Place an Artisan immediately north of a Project Table, facing south toward the table. Keep the Artisan unpowered for inspection. Put a Depot east of the table, a Mechanical Press two blocks above the depot with air between, and a Copperline Conduit immediately south of each of the table and depot. Leave the press stopped at first. Set a personal Order Ledger in Crafting, Craft 1. Stock only a Book, an Electron Tube and a Precision Mechanism at the table.

Use the [Omni Tool](../../conduits.md#opening-a-face) on the two north arms. On the depot arm choose Items, Extract filter, sample a Brass Ingot, Deny, From block. On the table arm enable To block. Leave both channels white. Put one ingot on the depot. Change **only the table arm’s insert channel** to orange. The [channel swatches](../../../coppermine/src/main/java/dev/zythis/coppermine/client/ConduitScreen.java#L292-L313) now disagree while both pipes still touch. That is the first visible clue. Restore white before starting the press. A stopped shaft by itself says nothing about the channel. The current Artisan has no route diagnosis. Use the [raised layout](../../village-workshop-houses.md#from-presswright-to-order-ledger) for actual production.

## What the probe saw

Each case started with the same order and three non-sheet ingredients, one raw ingot in direct reach and zero sheets or ledgers. A synthetic owner and Creative Motor staged the order and press drive. The worker had zero RPM, so there was no race against its normal fetch. The [probe](java/dev/zythis/coppermine/WorkshopRecognition810.java) read the loaded state twice in one callback and checked stock and order before, between and after. A sheet stack was a query argument only. No sheet sample was placed, no extraction was requested and no processing or delivery was awaited.

| Starting state | Press recipe and drive | Table face on any channel | Matching table target | Would take a sheet now | Other accepting targets |
| --- | --- | --- | --- | --- | --- |
| Ordinary chest | None | — | — | — | — |
| Filtered depot alone | None | 1 | 1 | Yes | 0 |
| Disconnected press | Brass, 8 RPM | No extractor | — | — | — |
| Connected, stopped | Brass, 0 RPM | 1 | 1 | Yes | 0 |
| Connected, powered | Brass, 8 RPM | 1 | 1 | Yes | 0 |
| Wrong color | Brass, 8 RPM | 1 | 0 | No | 0 |
| Table allows only apples | Brass, 8 RPM | 1 | 1 | No | 0 |
| Second destination | Brass, 8 RPM | 1 | 1 | Yes | 1 |
| Same powered line, different intent | Brass, 8 RPM | 1 | 1 | Yes | 0 |

Every configured extractor excluded raw brass and passed a sheet. The observer starts with the worker’s [candidate table](../../../coppermine/src/main/java/dev/zythis/coppermine/AbstractMechanicalGolemEntity.java#L512) and [reachable ports](../../../coppermine/src/main/java/dev/zythis/coppermine/GolemReach.java#L56-L86). It checks two sheet inputs in the ledger recipe, the actual press recipe and its guaranteed output, then the open, enabled depot rule. It compares [any channel and the extractor’s channel](../../../coppermine/src/main/java/dev/zythis/coppermine/ConduitRoutes.java#L83-L129), resolves [real handlers and filters](../../../coppermine/src/main/java/dev/zythis/coppermine/ConduitItemRouting.java#L83-L101) and [simulates insertion](../../../coppermine/src/main/java/dev/zythis/coppermine/ConduitTransfer.java#L93-L103) into known fixture receivers. Acceptance measures present room. It makes no reservation and predicts neither who wins a shared pull nor whether the press will ever finish.

## Open decision

In one powered room the player wants the press to do all pressing. In its twin the player wants Angus to use this ingot independently while the connected line remains available for later batches. Only the player's plan differs. Both give the same observation even with one matching destination. A second receiver adds another uncertainty, since the first sheet can go elsewhere.

**Recommendation for Zeke.** Describe a verified path as possible supply and a zero-speed press as stopped. Keep independent jobs and explicit pressing orders intact. Ask for an explicit choice of supplier before reserving work or silently changing a personal order. A shared, stalled or incompletely observed path gives no authority to take a disputed ingot. This test covers one loaded unbranched input rule and native receivers, plus a second destination. It cannot certify absence beyond the loaded walk or its 256-node bound, discover all suppliers, or safely generalize simulated insertions to arbitrary modded handlers.

## Replay

From a fresh checkout of this evidence branch with the locked offline mod cache and Java 21, run `python3 -B docs/evidence/workshop-recognition-810/replay.py`. The [runner](replay.py) creates a new directory under ignored `runs/`, uses [test-only sources](probe.gradle) and compares the sorted observations with [nine expected rows](expected.txt). The first exploratory run established the controls. The final check adds the all-channel comparison and ledger ingredient assertion. [Log excerpt](observed.txt) includes the fresh properties and offline public-key warnings, test count and shutdown. Source base `979d31176b4c318ee8d50da6ed8a8e9742b4f518`, Java 21, Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10. No client or human trial here.
