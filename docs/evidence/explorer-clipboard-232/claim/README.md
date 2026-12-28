# A foreign claim during a clipboard comparison · [#232](https://github.com/zekenaulty/Coppermine/issues/232)

**The server refused the old comparison while the buyer remained tracked, loaded and ticking.** With public interaction, the writer could still inspect the input and diagnose a channel mismatch. Private interaction hid the buyer. Releasing the claim restored editing. A fresh comparison changed only Priority. The buyer later accepted all 12 copper, once.

## Isolate the permission change

Use the [boundary fixture](../unload/) with both clients in a new world. The placed Project Table at x=103, last conduit at x=159 and buyer at x=160 occupy three different chunks. The writer views the buyer’s west face in the second scene. The peer stands inside the buyer’s chunk (10, 6). The players are in separate teams and neither is an operator. Both stay in place from the initial comparison through the saved result.

| Server ticks in the automated repeat | Action | Observed result |
| --- | --- | --- |
| 1991–2052 | Peer creates a one-member party and reads back public Block Interact and private Block Edit. | The buyer and terminal are unclaimed. |
| 2299–2365 | Writer checks [Priority 7 → 31](claim-preview.png). | Only Priority is selected. |
| 2365–2372 | Peer claims one chunk with radius zero. | FTB identifies the buyer’s owner and reports no forced load. The table and last conduit remain unclaimed. |
| 2376–2391 | Writer presses Apply once. | [Stale warning](claim-receipt.png). Priority 7, all settings and stock unchanged. |
| 2456–2714 | Return to the same [read-only rule](read-only.png) and open [Supply](read.png). | Edit and Clipboard disappear. Rule and Supply remain. Source yellow and buyer light blue explain zero delivery. |
| 2715–2799 | Peer makes interaction private. | The scene loses the buyer. The final conduit’s [east face](boundary.png) says **Beyond view**. |
| 2800–2892 | Peer restores public interaction while keeping the claim. | The writer can [inspect the same buyer again](visible.png). Neither write control returns. |
| 2893–2938 | Peer releases one chunk. | Both [write controls](restored.png) return. The original rule and stock still match. |
| 2938–3058 | Writer requests a new comparison and checks only Priority. | One fresh submission, [saved Priority 31](fresh-receipt.png). Round robin, self-feed, control, channels, filter and speed survive. |

[Recorded evidence](trial.json) includes the peer’s matching chat replies, 11 server readings, both click intervals and delivery timing. The two previews were pixel-identical. The observer saw 38 consecutive heartbeats from 2280 through 3760 with no change or server eviction. The client saw its initial load and no drop. Client click-to-receipt intervals were 2376–2392 and 2999–3015 on the client clock. The server checks separately exclude the 1,200-tick lease expiring.

[Inspection](../../../../coppermine/src/main/java/dev/zythis/coppermine/Copperline.java#L211-L215) asks FTB for `INTERACT_BLOCK`. [Modification](../../../../coppermine/src/main/java/dev/zythis/coppermine/IntegrationContent.java#L62-L67) asks for `EDIT_AND_INTERACT_BLOCK`. The [server rechecks the scene and permission mask](../../../../coppermine/src/main/java/dev/zythis/coppermine/StationExplorerEdit.java#L222-L247) before writing. This explains why the same stale message can appear for several causes. NeoForge exposes Block Interact and Block Edit as separate party settings. The default combined policy was Allies. This trial establishes the result for a non-allied outsider. It cannot establish which setting alone decides an ally’s rights.

## Settlement

A separate Edit changed insertion channel 3 to 4. With 27 occupied slots, [five pulls](blocked-counts.png) delivered zero. In a new reading the peer shift-clicked one cobblestone out of slot zero. The reading opened no earlier than 3485, was visible by 3506 and the server confirmed 12 copper in that slot by 3516. [Counts](received-counts.png) showed 37 offered, 12 tried here, 12 delivered here and zero elsewhere. Only five iron remained at the source. [The peer](arrived.png) had one cobblestone and the barrel held the other 26. The filter samples are ghosts.

[Cleanly stopped saves](stopped.json) cover three independent worlds. The [first trial](https://github.com/zekenaulty/Coppermine/issues/232#issuecomment-8137784583) and automated repeat agree on terminal settings and final stock. In the intervening world the first position guard stopped before claiming. The game returned “Test passed, count: 1” for one player. After checking the exact position and unclaimed buyer, we used that open preview for a separate private-interaction refusal at 3627–3646. After release and shutdown the buyer was empty and priority 7, 12 copper and five iron remained unchanged. No click was retried. These saves followed normal shutdown with different chunk save times.

## Repeat with McBotty

Use [the same game build, observer, two clients and distances](../unload/#reproduce), fresh personal teams, FTB Chunks 2101.1.24 and FTB Teams 2101.1.12. Keep default protection, default alliances and wilderness enabled for ordinary use. Leave the land unclaimed. No other players, operators, bypasses or RCON readers. [The script](../../../../tools/mcbotty/scenarios/explorer_claim.py) uses player commands for the party, settings, claim and release. It verifies the location and owner before release, then leaves the party after delivery. Commands for world setup and measurements use the loopback console. Preserve any interrupted trial and inspect the current state before cleanup.

```sh
python3 -B tools/mcbotty/scenarios/explorer_claim.py \
  --server-dir runs/qa-server-unload232 --writer runs/qa-client-ul232a \
  --peer runs/qa-client-ul232b --evidence NEW_DIR
```

Inspect the actual frames for coordinates, warning text, controls and counts. The [offline checks](../../../../tools/mcbotty/explorer_claim_test.py) replay the recorded ledger and exercise negative controls for misleading timing, claim, tracking and stock evidence. The checks cover one listed item source and one ordinary barrel. Local Copy, other domains, team leadership changes and purchase activation are outside this trial.

Before reading stopped saves, use the [same shutdown checks as the unload trial](../unload/#reproduce). The scenario disconnects its RCON reader and leaves the game running for inspection.
