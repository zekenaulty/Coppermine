# Applying a clipboard to one rule · [#232](https://github.com/zekenaulty/Coppermine/issues/232)

On the second Explorer page, one player changed the barrel's insertion channel while the other had a clipboard comparison open. The server refused the older comparison. A fresh selection changed only priority. The peer's channel survived, as did the filter, routing, self-feed, extraction control and speed.

The [chunk boundary and delivery trial](unload/) follows a separate preview through loss of tracking, return and full departure, then checks the buyer’s inventory against Supply.

The [claim trial](claim/) keeps the same buyer tracked and ticking while the second player changes its FTB protection. It separates permission to inspect from permission to write.

## Reproduce the contest

Use [the McBotty replay](../../../tools/mcbotty/scenarios/explorer_clipboard.py) with a fresh marked flat world, seed 232, Peaceful, Normal industry, no operators, and two English Survival clients at 960×720. The writer uses GUI scale 2 and the peer uses scale 3. Empty hotbar slot 8 and offhand on both. Start with neither ingot in either bag and no other RCON readers.

```sh
python3 -B tools/mcbotty/scenarios/explorer_clipboard.py \
  --server-dir runs/qa-server-NAME --writer runs/qa-client-A \
  --peer runs/qa-client-B --evidence NEW_DIR
```

Both worlds ran [8ba178a1](https://github.com/zekenaulty/Coppermine/commit/8ba178a14647665a786eeebe3f9a24a7207de884) from jar SHA-256 `bda8f91066ef5a15fa7252b497c243d8a873cc2e1ed7dd8d9fcbc8bf71435a31`. The fixture places the same 30-conduit U as the [supply replay](../machine-33-232/supply.md) and provides two offhand Omni-Tools with identical clips by RCON. The local Copy button was outside this replay. [Server tests](../../../coppermine/src/testmod/java/dev/zythis/coppermine/StationClipboardGameTests.java) also construct clips with the real copy operation, including a turned arm and an extraction-only fluid rule.

The barrel at (40, −59, 37) is past the first scene. Follow, select its north face and choose rule 2 of 3. This is **Items rule 4**, on the conduit’s south arm, targeting the top of the barrel. The selector's index and the stored rule number differ.

| Step | Insertion channel | Priority | Observation |
| --- | --- | --- | --- |
| Start and Cancel | 3 | 7 | Both offhand clips remain intact. No field starts checked. |
| Stage only Priority | 3 | 7 | The preview proposes 31. No write yet. |
| Peer applies a channel change | 2 | 7 | The channel changes before the first writer Apply. |
| Submit the earlier comparison | 2 | 7 | [Stale warning](refused.png). The server bracket excludes lease expiry. |
| Reopen and choose only Priority | 2 | 31 | [Fresh preview](fresh-preview.png) shows magenta. The [receipt](saved.png) shows all three unchecked settings retained. |

[Server readings and click counts](ledger.json) contain the baseline and only the two changing fields at each checkpoint. The replay compares the complete saved rule, primary faces, station exit and both barrels between scheduled pulls. Twelve copper and five iron stayed in supply. The receiver was empty. Checks at settlement also excluded loose ingots and ingots in the table or either player's inventory. The gold sample on the tool and copper sample on the rule are filters. Neither is stock.

## Additional first-world checks

- Select [Routing and Self-feed together](two-fields.png) on the peer. Priority is already 31 and disabled. Switch the peer to Adventure before Apply. Both settings stay unchanged. The stale warning appears, then [read-only inspection](inspection.png) keeps Rule and Supply available. Restoring Survival [brings both write controls back](reauthorized.png). This tests loss of build rights. It does not simulate a third-party claim change.
- Select Control in a fresh comparison. Wait 1,210 server ticks after the preview against its 1,200-tick lifetime. Apply once. The warning appears and control remains **Without signal**.
- Disconnect both players, stop the empty server, restart with the identical jar and reconnect both players. Verify the ledger, reopen and inspect the barrel. [Priority is already 31 and disabled](after-restart.png), as is Apply until a different field is checked. Cancel and compare again.

## Timing and limits

The first run stopped at the disputed receipt. Including the button lookup put the outer timing at 120 ticks. The stale warning was visible. McBotty recorded one disputed mouse click at client tick 13,419 and the reply was visible by 13,489. We checked the unchanged server state and continued with a new preview. The replay now brackets the actual click using the action log and stops on a missing, duplicate or unconfirmed click. The second world used this correction. All six automatic checkpoints completed. The dispute took at most 294 server ticks and 84 client ticks from pre-click to receipt. The outer shell reported 1 after the success message. Its `set -e` with explicit `exit 0` reproduced that status even in an empty command. An independent read verified the six records against a seventh live sample before disconnecting.

Both clients used software rendering. Login timeouts before the fixture and on reconnect recovered via McBotty. On one reconnect, the writer needed a second **Follow** click after the first scene remained visible. No setting submission was repeated. These observations do not measure server throughput.
