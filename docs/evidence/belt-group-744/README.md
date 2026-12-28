# Why did the sand stop moving?

[Issue #744](https://github.com/zekenaulty/Coppermine/issues/744) · [Assignment](https://github.com/zekenaulty/Coppermine/issues/723#issuecomment-8140141640) · [Original two reproductions](https://github.com/zekenaulty/Coppermine/issues/484#issuecomment-8139419544) · [PR #755](https://github.com/zekenaulty/Coppermine/pull/755)

**“No room left in your belt for this.”** [A](A/match-refuse.png) showed the same reason as the existing **+ Belt** button. [B](B/match-refuse.png) left the player looking at 26 empty cells without a reason. Both had exactly 110 sand in Supplies and 256 in the matching group. One matching group wins across all pages. An empty cell cannot take a second stack of that same type and components.

## Ordinary Shift-click from Supplies

The player used a placed Project Table, last upper cell on page one, lower Belt page five, no extra depth. The first Shift-click had room for two sand. After two refusals, the player lifted 64 from the same Belt group, put them into the hotbar and immediately tried the same source again. The bag had space throughout. No item was diverted to it.

| Step | Supplies | Worn Belt | Bag | Cursor | A | B |
| --- | ---: | ---: | ---: | ---: | --- | --- |
| Open | 112 | 254 | 0 | 0 | | |
| Partial | 110 | 256 | 0 | 0 | [Quiet](A/match-partial.png) | [Quiet](B/match-partial.png) |
| Refuse | 110 | 256 | 0 | 0 | [Reason](A/match-refuse.png) | [Quiet](B/match-refuse.png) |
| Repeat after expiry | 110 | 256 | 0 | 0 | [Reason](A/match-repeat.png) | [Quiet](B/match-repeat.png) |
| Pick up | 110 | 192 | 0 | 64 | | |
| Park in hotbar | 110 | 192 | 64 | 0 | | |
| Retry | 46 | 256 | 64 | 0 | [Old text still visible](A/match-retry.png) | [Quiet](B/match-retry.png) |
| Close and reopen | 46 | 256 | 64 | 0 | [Reopened](A/match-reopened.png) | [Reopened](B/match-reopened.png) |

**Timing matters.** The existing notice lasts three seconds. In A the first retry began 1,967 ms after the second refusal. It succeeded while the refusal was still visible. In a separate timed control the [refusal](A/expiry-repeat.png) and [successful retry](A/expiry-retry.png) were 1,998 ms apart. [This capture](A/expiry-between.png) completed 4,022 ms after the refusal and 2,024 ms after the retry. The notice had cleared. That fits the original timeout. The server regression also checks which action sends a notice.

## Other destinations

Both builds reached these same counts. A notice appeared only where indicated. The matching-group case on page one shows what happens when even the selected page looks empty.

| Control | Result | A | B |
| --- | --- | --- | --- |
| Room for a whole stack | 112 → 48 at table, 100 → 164 in Belt | [Quiet](A/room-attempt.png) | [Quiet](B/room-attempt.png) |
| Page five selected, capped sand on page one | 112 at table, 256 in Belt | [Reason](A/offpage-attempt.png) | [Quiet](B/offpage-attempt.png) |
| All 27 groups occupied by other types | 112 at table, zero sand in Belt | [Quiet](A/full-attempt.png) | [Quiet](B/full-attempt.png) |
| All 27 occupied, one capped sand group | 112 at table, 256 in Belt | [Quiet](A/fullmatch-attempt.png) | [Quiet](B/fullmatch-attempt.png) |
| Inventory selected, worn Belt capped | 64 to bag, 48 at table, 256 in Belt | [Quiet](A/bag-attempt.png) | [Quiet](B/bag-attempt.png) |
| Inventory selected and full | 36 × 64 cobblestone, 112 at table, 256 in Belt | [Quiet](A/bagfull-attempt.png) | [Quiet](B/bagfull-attempt.png) |
| Pick up 64 and press **+ Belt** | All 64 stayed on cursor. Returning them restored 112. | [Reason](A/plus-button.png) | [Reason](B/plus-button.png) |

The reason appears above the hovered stack. It briefly covers some empty upper cells and the Armor and Curios labels at this scale. The hovered item tooltip, source count, belt count and page controls remain readable. The existing placement and lifetime were left alone. A fully occupied Belt, including one with capped sand, is outside the [matching-group-only assignment](https://github.com/zekenaulty/Coppermine/issues/723#issuecomment-8140141640). Its ordinary Shift refusal remains silent.

## Evidence and limits

[Blind verdict](verdict.md) · [A records](A/counts.jsonl) · [B records](B/counts.jsonl) · [Offline checks](check.py) · [Replay](replay.py)

The verdict was written before opening the label key. Its SHA-256 is `45d40fd2427a61530cf6804309f1e75bf6f11e1bb6cd38b52bbdc9e3ddaa110a`. Both clients and dedicated servers exited cleanly.

| Label | Revision | Jar SHA-256 |
| --- | --- | --- |
| A | [605440b5](https://github.com/zekenaulty/Coppermine/commit/605440b5a141fc5b43df5011e26bd98e414b9c56) | `300a51b146e23c5d302108c6f070d651f9ad8383e07d72410d0d14a9fa99b428` |
| B | [33b1115b](https://github.com/zekenaulty/Coppermine/commit/33b1115b1133ea83b548fbf44c7ee75191407894) | `5c51af12f16b7b186615b9704003cd7049649213acb80093075ba37584577baf` |

One matched client and dedicated loopback server per label. Nine fresh tables and belt identities per pair, Survival, English, GUI scale 2, 1280 × 800 and 26 FPS cap. The controls compare the same interactions across builds. Judgment covers these frames and server samples. No claim about other GUI scales, the owner's preferred wording, or delay on an external network.

* Each row includes the physical bag, native cursor count checked against the workshop recovery record, complete worn stock and upper storage, an item-entity check within 16 blocks, menu ID and bracketing game ticks. The `sand` vector orders table, Belt, bag and cursor. Quantity is the stored count. The type exemplar and the mirrored Curios entry add zero items. The 60 checks per label include closed, reopened and closed-again totals for every fixture.
* `startMs` is the request start relative to that trial. `sampleMs` is after the capture returns, before server reads. These times bound the observation, without measuring a packet round trip. Both arrows disable on a held cursor. Closing and reopening selects the test destination afresh.
* One A setup at x = 28 stopped after lifting the stack because the initial guard expected an active page arrow while carrying it. The count was 110 + 192 + 64. The 64 were parked and verified before closing. Another A setup at x = 88 lost the command connection during a long fixture command. The table held 112 and no belt had been equipped. Neither setup is included. The replay accounts for disabled arrows and uses shorter item identifiers for the 27-group setup. All completed trials used fresh sites.

## Repeat the checks

Run `python3 check.py` here for the saved quantities, menu changes, trial order and timing intervals. Inspect the screenshots separately for the displayed text.

For a live comparison, use the [McBotty instructions](../../../tools/mcbotty/README.md) to prepare two new disposable flat pairs with seed 744 and matching client and server jars. Randomize their labels with `tools/mcbotty/blind.py` and keep the key private until the visual verdict is written. Connect only `QA_Conductor` in Survival on loopback. Use a private display, start with all menus closed and set C and S to the disposable client and server game directories. **The replay clears that player's inventory and Curios and places fixtures.** It requires a fresh output directory for each invocation. From the full checkout root with `proof` set to this directory and `results` to a new location per label, run

```sh
export PYTHONPATH="$PWD/tools/mcbotty:$PWD/tools/mcbotty/scenarios"
OUT="$results/series" python3 "$proof/replay.py"
EXPIRE=1 OUT="$results/extra" python3 "$proof/replay.py"
```

Keep the first eight trials in order and append the extra control under the name `expiry` instead of `match`. Repeat with the other pair. Stop both clients and servers cleanly. Keep raw control and launch logs private.
