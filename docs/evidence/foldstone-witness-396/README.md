# When does a barrel placement count? · #396

[McBotty instrument](../../../tools/mcbotty/fixtures/foldwitness/) · [Scenario](../../../tools/mcbotty/scenarios/foldroom_witness.py) · [Earlier equal-stamp comparison](../foldstone-placement-396/)

## First pair · disconnect and cold read

[Event samples](baseline-events.jsonl) · [Eight player, chunk and score observations](baseline-files.json). Fresh flat seed 396, Normal, Survival, vanilla Peaceful, empty offhand. No quest progression. The isolated server supplied one empty Copper Barrel with an inert fixture stamp in slot 0, thirteen iron ingots in slot 3 and an iron axe in slot 5. The player aimed at the top of polished andesite at 40, −61, 40.

1. The first Use was deliberately vetoed during the native placement event. The placement and item-destruction listeners had both run. The visible stack during the placement event matched the full starting stack. At the end of the tick the server still had that stack and air at the target. The player file agreed, with no use, break or loose item.
2. The client timed out after the flush. After reconnect, the same item, aim and scores were checked before the next Use. The next placement was allowed. Both event counts advanced again. The hand still matched the full starting stack during the placement event. This time it was empty afterward, with the event's exact block entity at the target. The player had one native use and zero breaks. Both unrelated stacks were unchanged.
3. Reading, opening and closing the empty Copper Barrel and flushing preserved the reference, stamp and lifetime 0. The client timed out again. The unload listener saw the same original and equal full data. The next sample saw the site unloaded and that original object removed. This interrupted the intended substitution controls. We stopped cleanly and checked the files.
4. On restart the barrel was present with the same saved fields and the same one-use total. The new process observed lifetime 1, no original reference and no placement in this session. Here `equalImage=false` means there was no original image in this process to compare. The stopped files still held one empty barrel, no portable copy and no loose items in the scene chunk. Level time 9521, chunk LastUpdate 9255.

These timestamps are samples. They do not identify the exact tick of the native events. The first pair used standard server view and simulation distances 8 and 6. Server delay warnings of 30.1 and 33.3 seconds coincided with the disconnects. The intervention after each interruption is part of this record. We treat this run as a partial control.

## Build

The [source under test](https://github.com/zekenaulty/Coppermine/commit/4a7aa13b5060e154b16d9aea2e2d7e5c276b5ba8) built to SHA-256 `e75f73d45671eb510f9ae4c0eea9fce1d6153af77b466444324c31c8a561ff84`. The first disposable observer jar had SHA-256 `7b810fe17e2af45d75b99c224039efbda3fb32dd77a9cc7e3cb5cd3e14b00a57`.

## Second pair · substitution and the save boundary

[Server samples in order](events.jsonl) · [Saved records](files.json). Same release and fresh pair, view distance 4 and simulation distance 3. The new observer adds event times, player-save reads and the replacement check during unload. Observer jar SHA-256 `acbf98385484a867387dab11045680db5659ce783c1c59649252ed8bd022832b`.

| Action | Observed in the disposable server |
| --- | --- |
| [Veto](cancel.webp) at game time 2509 | The placement event saw the stamped block and the original full stack. At 2510 the hand matched its starting value and the target was air. The client frame shows an empty selected slot. The server and saved file both retained the original. The following Use worked without reissuing it. |
| [Allow](allow.webp) at 2610 | Same pre-decision signals, including the item-destruction event. By 2611 there was one stamped block, the same instance observed at placement. The hand was empty. [The ordinary menu](open.webp) opened and closed with lifetime 0. |
| Player save at 3040 | The saved inventory contained zero barrels. The live use counter was 1 and the stats file still showed 0. After the same flush completed the file showed 1. The earlier save at 2580 had one portable barrel and both counters at 0. |
| Component removal and restoration within one call at 7857 | The instrument saw the stamp disappear. Across both observations the reference, saved block entity data, lifetime 0 and three cumulative capability invalidations all matched. |
| Reload at 7857 | Loading the identical data into the same object advanced the lifetime to 1, with no new invalidation. |
| [Replace](replacement.webp) at 7857 | Installing a different object from the identical data retired the first object. Lifetime was again 1. Invalidations rose to five. Native use stayed at one. |
| Leave and return | At 8187 the unload callback saw the replacement with the same full block entity data. The site was absent at 8195. Back at 8197 the data matched and the original stayed retired. No assertion about object identity across that unload. |

**Intervention.** After opening and closing the barrel the inventory check stopped on four unexpected cobblestone. The [placement frame](allow.webp) shows the Workshop dividend and six XP. The saved Building ledger had `LastStroke=2610`, `Found=1`, `Dry=0` and the player had six total XP. We verified the existing records, added a separate exact check for this award and continued with the same pair from before the component change. No inventory edits, replay, reconnect or second issue of the barrel. This is a staged run. Other awards need their own accounting.

The instrument compares `saveWithFullMetadata` on the block entity. It does not compare whole chunks or private runtime fields. Its adversarial edits are server controls for this one empty fixture. They do not show a player exploit. The scene check for loose items covers chunk (2, 2) only. A sampled split across player and stats files establishes that these signals can disagree. A later callback can supersede the sample before the observer reads it.

**Cold return.** With the server stopped the files showed level time 8456 and chunk time 8455. The [new process](reopened.webp) observed a stamped barrel at 9403 with lifetime 1, no previous object, no previous image and zero native events in this session. The offline comparison after the second successful exit gave level time 9531 and chunk time 9285. In all four saves from the closed menu onward, one installed empty barrel, one use, no breaks, no carried barrel or loose item, four cobblestone, thirteen iron and the axe. The installed barrel after the forced replacement and restart has the same saved fields we recorded before substitution.

## Third pair · what did the player see?

[Client and server hand samples](hand.jsonl) · [Server observations](repeat-events.jsonl) · [Saved records](repeat-files.json). Fresh pair with the second observer and the same settings. During the first flush the server reported a 35.2 second delay and the client timed out. No placement had started. After checking the setup in the saved files we rejoined once, verified zero uses and the aim, and resumed before the first Use. That run allowed this recovery only at the issued checkpoint. The current scenario stops on a disconnect during the save.

| Observation | Client slot 0 | Server hand |
| --- | --- | --- |
| After rejoining | 1 Copper Barrel | Copper Barrel |
| Veto at 7448, settled by 7449 | Empty | Copper Barrel |
| After the cancellation save | Empty | Copper Barrel |
| Allow at 7528, settled by 7529 | Empty | Empty |

These are sequential reads after each action. The native event saw the original item on both attempts. The second Use placed the barrel without a grant, a slot change or another reconnect. A future installer must synchronize the hand after a veto and explain the outcome. Issuing a replacement from the apparent empty slot would create a second carrier.

At the save callback at 7904 the player file held zero barrels, live uses were 1 and saved uses were 0. The flushed uses were 1. This time there was no extra dividend stack. The same component, reload and replacement controls ran across game times 7914–7918. Invalidation counts were 5, 5, 5 and 7, with lifetimes 0, 0, 1 and 1. The unload callback at 8114 saw the replacement. The first offline read gave level time 8428 and chunk time 8427.

On the second launch the fresh observer saw lifetime 1 at 9407 with zero native placement events this session. The final stopped files gave level time 9482 and chunk time 9309. The same one installed empty barrel and one native use survived, with the thirteen ingots and axe, zero portable barrels, zero breaks and no scene drops.
