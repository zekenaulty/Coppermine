# What did the player mean to transfer? · [#773](https://github.com/zekenaulty/Coppermine/issues/773)

**The current JEI request cannot distinguish a stale iron-block order from a fresh gold-block order.** Both requests can have identical bytes and reach the same live inventory. A server check for *some* valid recipe would accept the gold block in both cases.

The [original two-player runs](https://github.com/zekenaulty/Coppermine/blob/263fc77f3da723d9f378f3414e1f237d44057947/docs/evidence/jei-stale-587/README.md) established what the player selected and what moved. This experiment asks what information could have prevented that move. [Disposable probe](Intent773Probe.java) · [server output](results.txt) · [offline check](verify.py). No production change.

## One request, two intentions

1. Put nine iron ingots in slot 1 of an Advanced Refinery workbench. For the loaded iron-block recipe, JEI’s `getRecipeTransferOperations` and `validateSlots` accepted nine unit moves from 1 to 1…9. Keep the proposed operations and a separate one-unit copy of each planned source.
2. Have a second player swap nine gold for the iron. The iron recipe no longer matches. The gold-block recipe matches. Plan that recipe against the live gold. JEI again chose the same nine moves.
3. Encode the two histories with matching request ID 42, ordinary click, complete sets. Compare the full payloads within each codec. Change only the ID or Shift flag as negative controls on the plain packet. Both change the bytes.
4. While the same gold is live, refuse the stale order in the fixture, then dispatch the fresh one. The new order put one gold in each cell, showed a gold block in the output and left all nine iron with the peer.

| JEI 19.76.1.484 payload | Iron order | Gold order | Bytes within each pair |
| --- | ---: | ---: | --- |
| PacketRecipeTransferWithResult | 96 bytes | 96 bytes | Equal |
| PacketRecipeTransferCountedWithResult | 105 bytes | 105 bytes | Equal |

The log records each encoding separately. These lengths exclude transport framing. The slot lists were 1…9 and 10…72. Each counted move adds an explicit 1 here. This unit fixture normally uses the plain packet. The counted comparison exercises its codec only. The planner had the real loaded ingredients, one available stack, minimal display adapters and an empty subtype interpreter registry. This is a server fixture with two menu actors, without a client connection.

The result ID correlates a response. The four packet classes (plain or counted, with a result or legacy) have no expected stack, recipe, menu session or menu revision. Counted transfers can represent quantities and repeated destinations. A drawer with many units does not itself select that codec. In the installed version the common handler derives the required stacks from live slots before payment. That is too late to reconstruct the selection. The [#587 trace](https://github.com/zekenaulty/Coppermine/blob/263fc77f3da723d9f378f3414e1f237d44057947/docs/evidence/jei-stale-587/observed/jeitrace587.jsonl) observes that common handler and cannot identify which packet class arrived.

## Refusal before the first withdrawal

The fixture held extra information across the peer action. It compared **all** referenced sources against their planned item and components with `ItemStack.isSameItemSameComponents` before dispatching anything. It never compared total stack size. A refusal here skips JEI entirely. For an accepted comparison the probe encodes and decodes a real plain WithResult packet, calls its server processor and collects the one correlated result. The unguarded controls use that same path. No new network message or recipe was registered.

| Change before submission | Guarded result | Control or recovery |
| --- | --- | --- |
| Piston iron becomes gold | Both clicks refused before dispatch | Stock JEI returned SUCCESS, put gold in the center and produced no recipe preview |
| Iron removed | Both refused before dispatch | Stock JEI returned REJECTED. Returning iron and making a fresh request gave a piston preview |
| Same iron, quantity 2 → 1 | Shift+ accepted | One set moved, the peer kept one iron, extra materials stayed in the bag. With two iron unchanged, two sets moved |
| Oak → birch | Both refused before dispatch | Both satisfy the loaded piston recipe. A fresh birch order succeeded |
| Named iron A → named iron B | Both refused before dispatch | The piston recipe accepts either. A separate strict NeoForge ingredient built for A rejects B. Fresh B piston order succeeded |
| Nine gold would be displaced, bag full and all 27 groups occupied | Both requests reached JEI and were refused by existing stowage protection | After freeing one slot, a fresh + stowed all nine and paid 3 planks, 4 cobblestone, 1 iron and 1 redstone |

For the piston controls the order used menu sources 71, 71, 71, 70, 1, 70, 70, 68, 70 in destination order. The lookup piston was in menu slot 72. These moves and flags match the original observations at ticks 4041, 4656 and 5749. That trace is independent of this fixture. The new run did not repeat the timed network hold.

Refusals compare slot contents on both menus, both cursors, offhands and nearby loose items. The overflow case also compares all installed counts for both viewers and checks that **two** native dispatches occurred before recovery. The eight existing JEI tests ran unchanged alongside the eight probe cases, including prior Belt and counted-storage rollback controls. [#596 live evidence](../jei-overflow-596/README.md) remains separate.

An exact comparison deliberately rejects a different valid plank until the player retries. It permits a change back to the same item and components before submission. It cannot detect edit history, an unrelated change in a destination, or a request sent to a different menu with identical slots. The fixture supplies the missing identity in memory. It does not connect a real client's click to the server.

## Proposed boundary for a repair

1. Capture the final validated JEI operations on execution only for [ProjectTableMenu crafting](../../../coppermine/src/main/java/dev/zythis/coppermine/compat/ProjectTableJEI.java#L138-L153). Keep the existing availability calculation for counted groups and worn Belts. The handler has the selected recipe, but a before-transfer listener lacks the finalized moves. Do not recalculate a different plan after the click.
2. Use one bounded station request containing the ordered moves, one-set quantities, flags, result correlation where present, menu identity and a per-opening token. Bind each distinct source to the item and components the player chose. A server-issued reference to an earlier synchronized stack could replace the literal representative if synchronization and lifetime are proven. A separate advisory message paired by arrival order would be ambiguous. Agree limits, compatibility and session binding before changing any protocol.
3. Validate against the current player and menu, permitted grid and inventory slots, allowed directions and live representatives on the server thread. Treat the submitted keys solely as comparisons. Never pay, craft, or reconstruct stock from those copies. Reject missing or changed references as a unit before withdrawal, refresh both sides as appropriate and explain how to retry. Retain native handling for split sources, partial layouts, counted moves and additional Shift sets. Do not require a complete matching recipe for every transfer. Some views have synthetic IDs such as [Omni repair](../../../coppermine/src/main/java/dev/zythis/coppermine/compat/CopperlineJEI.java#L295).
4. Keep the [payment boundary](../../../coppermine/src/main/java/dev/zythis/coppermine/mixin/CountedDrawerJeiRollback.java#L31-L55) and [stowage rollback](../../../coppermine/src/main/java/dev/zythis/coppermine/ProjectTableJeiTransfer.java) on the validated path. Close all plain, counted, result and legacy ways of submitting an unbound station request. Preserve non-station JEI, trusted server callers, availability previews and completion handling. Reject mismatched peers before use. No change to [filtered direct pickups](https://github.com/zekenaulty/Coppermine/issues/775).
5. Before integration, retest the original held update and a fresh retry in both clients. Also check menu replacement, repeated or missing requests, changed components, interchangeable ingredients, same-key count changes, repeated sources and destinations, partial and maximum transfers, Belt and full storage. The exact-key rule needs a decision on whether to allow a valid alternative silently. This experiment favors a fresh click because the two valid materials can have different value to the player.

## Reproduce

Use an isolated disposable checkout of [`b40d57028cdc9466f3c9386b04f487ca4aed6f5b`](https://github.com/zekenaulty/Coppermine/commit/b40d57028cdc9466f3c9386b04f487ca4aed6f5b) with this evidence folder, the repository test caches, Java 21, NeoForge 21.1.268 and JEI 19.76.1.484 (SHA-256 `792672a26e6f301916d2e234ca90311a3d9bc4ca2681fb2e4b967b07a97f0554`). The [init script](probe.gradle) adds only this temporary test source directory for the specified test invocation. Standard builds do not include the experiment.

```sh
set -eu
E=docs/evidence/jei-intent-773
mkdir -p .local/deep
mkdir .local/deep/fixture
cp "$E"/Intent773Probe.java .local/deep/fixture/
cp "$E"/probe.gradle .local/deep/
./gradlew --offline --project-cache-dir .gradle/copper-tests \
  --init-script .local/deep/probe.gradle -Pcoppermine -PcopperTests runGameTestServer \
  -PgameTests=intent773,fulljei,refusedjei,oneclickgrid,placedtablejei,placedrefineryjei,nativejeitransfers --console=plain >.local/deep/run.log 2>&1
python3 -B "$E"/verify.py --log .local/deep/run.log
```

Run `python3 -B "$E"/verify.py` for the archived results alone. Add `--trace PATH` to check the original #587 JSONL against its recorded digest and the three handler outcomes. The successful run logged **All 16 required tests passed**. A first selection by class name matched zero tests even though Gradle exited successfully. The command above selects test method names and the verifier requires the test count.
