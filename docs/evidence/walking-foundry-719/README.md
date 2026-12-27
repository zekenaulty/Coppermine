# One player-built deck across two berths

[Trial #719](https://github.com/zekenaulty/Coppermine/issues/719) · [Replay instructions](../../../tools/mcbotty/fixtures/walkingfoundry/) · [Results by revision](https://github.com/zekenaulty/Coppermine/issues/719#issuecomment-8120549640)

The same player built and moved the pennant. The 11 blocks reached +16 twice and came back twice. After the second return the horizontal oak log still pointed east–west, glass still occupied the centre, the southwest notch stayed open and the three-colour mast still stood at the southeast corner.

| Before travel | First arrival | Second return |
| --- | --- | --- |
| [![At home](source.png)](source.png) | [![At +16](manual-1-out-16.png)](manual-1-out-16.png) | [![Back at home](manual-2-in-00.png)](manual-2-in-00.png) |
| Ticks 4765–4781 | Ticks 5472–5492 | Ticks 7236–7255 |

Look south from the fixed stone perch at (18, −52, −6). East is to the left. The lodestones never travel. The gap under the build is intentional. This pilot tests translation in whole cells. There is no rendered chassis or walking animation.

## What ran

- Clean base [64c06241](https://github.com/zekenaulty/Coppermine/commit/64c0624149f0336f1e882bab84d535515555ca96), Minecraft 1.21.1 and NeoForge 21.1.268. Client and server used the same staged Coppermine jar `299426f15b3263e1d8626b437c28aed1ba9731a95ade9a5a9448e22bb14b6048`. Flat seed 719613, Peaceful, mob spawning off. McBotty on loopback. QA add-on only on the server.
- [eb7a1933](https://github.com/zekenaulty/Coppermine/commit/eb7a19331244b8e99c4d90c64e59d764993f55c3) for construction. A non-op Creative player, QA_Archivist, placed one item at a time with the use key. Commands supplied blocks, set the two lodestones, moved the player to stances and added and removed two temporary perches. [Each click](placement.jsonl) records position, face, support, expected state and stance. The client crosshair and the resulting server state were both checked. No template or structure paste.
- Direct player chat worked. The first jar rejected console parsing of `execute as`. The server stopped normally **before binding**. [1050fd2e](https://github.com/zekenaulty/Coppermine/commit/1050fd2e2c0858de97f6e90852499cc2f972e745) added a parse correction, side checks, entity readiness and a guard for unreadable files. Jar `d9d6398b70618fb27ecc8df1553d646a860171250189158db2dd369f1e550c27` ran the entire test below on the original world. The builder changed to Survival. The console issued commands as the connected non-op player.
- The saved selection uses the builder’s UUID, minimum (9, −58, 7), extents 3 × 3 × 3, offsets and states. It contains no travel heading. Movement samples live blocks, checks the receipt and moves only the union of the old and new occupied positions. It does not withdraw blocks from the receipt.

## What survived

[Measurements](measurements.jsonl) are in execution order. Each row includes the command reply and a separate [vanilla observation](../../../tools/mcbotty/fixtures/walkingfoundry/observe.py) of the stationary world. All 121 rows, including the before and after readings for 16 refusals, cover 735 tested positions each. Its air and datum counts cover the inner 285 cells. The two lodestones are counted separately. Loose items are loaded item entities. Named exceptions describe only deliberately staged controls. An intentionally wrong +3 reading at +4 failed on the gold position (12, −58, 7).

| Intervention | Observed outcome |
| --- | --- |
| Stone on top of the mast, then a wall torch attached to the gold | Bind refused each time. After clearing just the control, 11 blocks bound. |
| 16 steps east, 16 west, twice | Every one of 64 stopped poses measured. At steps 16 and 48 gold was at x=25, at steps 32 and 64 it was at x=9. No additional material appeared. |
| Foreign FTB server team WalkingWitness in chunk (1, 0) | At +4, the next move would cross x=16. The server refused entry. Server log confirmed one chunk claimed at 12:46:50 UTC and one released at 12:47:18. |
| Stone in the cleared home cell, then removal of the home lodestone | Both directions held at +4 for each intervention. Removed the planted stone and restored the pad separately. |
| Extra gold at the far berth | Both directions held at +4. The scan found exactly two gold blocks during this control, one belonging to the intact pennant and one deliberate decoy. Only the decoy was removed. |
| Another connected Survival player (QA_Banks) | Their step and second bind both refused. Both players were non-operators. The server already listed the second player when these commands ran. Client loading was still underway. |
| Stationary armor stand in the next cell | Held at +4. Removed just the test stand. No entity travelled. |
| Stone at (16, −58, 9) | The mast stopped at x=15. The fifth step refused with the stone intact, including on each restart below. |

## Two different restarts

The first client's UI and all block reads agreed at step 68. In a 2 GiB server process, the second client had connected at 12:51:33 UTC after an earlier disconnection. The first player’s [held frame](fifth.png) spans ticks 13096–13156. During a diagnostic `save-all flush` shortly afterwards, both clients timed out. The watchdog terminated the session at 12:52:43. [Server thread sample](save-wait.txt) and [incident note](https://github.com/zekenaulty/Coppermine/issues/719#issuecomment-8120808701). The sample shows a wait in `ChunkMap.saveAllChunks`. It does not establish the cause. An earlier Wilds search had timed out at 12:49:03. [A similar diagnostic wait](https://github.com/zekenaulty/Coppermine/issues/446#issuecomment-8083350233) occurred in another test. [Conductor’s one-client flush](https://github.com/zekenaulty/Coppermine/issues/719#issuecomment-8120834243) timed out that client before motion but its server stayed up.

Preserved the stopped files. Continued in a new JVM with the same files and add-on, 3 GiB server heap and just the original player. The deck reopened stopped at +4. It refused the same fifth step and returned in four westward steps with the stone in place. Cleared that stone, advanced four steps and placed it again. This time I disconnected, confirmed zero clients and issued `stop`. The process exited successfully.

| Stopped files | Level clock | Chunk (0, 0) | Chunk (1, 0) | Position and successful steps |
| --- | ---: | ---: | ---: | --- |
| [Watchdog](interrupted-hold.json) | 8807 | 13175 | 13175 | +4, 68 |
| [Normal stop](normal-hold.json) | 9941 | 9719 | 9721 | +4, 76 |
| [After the final return](returned.json) | 11602 | 11472 | 11474 | 0, 80 |

The new JVM saw the same stopped +4 and the same refusal. The original player stepped back four times with the stone still present, removed only the control and verified the final build at 0.

For each stopped read, [world_files.py](../../../tools/mcbotty/world_files.py) checked the saved receipt and player file, both inventories, and every cell from (−8, −60, −9) through (44, 319, 25). The only non-air cells in that box were the 11 members, two markers, observation perch and the obstruction when present. No block entities, loose items in the 12 corresponding entity chunks or member items in player inventories. The saved builder’s usage counts also matched the 11 placement clicks. The receipt positions matched the click records after translation. Level time and chunk update times describe different saves. Count the contents of each file separately.

## What this establishes

[Conductor](https://github.com/zekenaulty/Coppermine/issues/719#issuecomment-8120803092) independently built in Survival and completed two trips with player chat and automatic discrete steps. [Steward](https://github.com/zekenaulty/Coppermine/issues/719#issuecomment-8120719846) separately staged the layout and checked obstructed recovery on a fresh world, including a normal stop and cold return. These are independent observations with their own builds.

The evidence covers a player’s inert blocks in a bounded, open, loaded area. The builder and the binder were the same person. Vanilla blocks do not prove who placed them. This test does not establish safe copying across files during a crash, newly generated terrain, arbitrary attached machinery, passengers, cargo or production permissions. Neither a moving factory nor a platform progression rule ships here. [Possible next experiment](https://github.com/zekenaulty/Coppermine/issues/613#issuecomment-8120862348) remains design only.
