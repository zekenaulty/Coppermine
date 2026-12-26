# Twenty paces inside a barrel

[How to visit](../../fold-gallery.md) · [Owner’s pilot](https://github.com/zekenaulty/Coppermine/issues/478#issuecomment-8083164270) · [Server checks](report.json) · [Frame times and source digests](frames.json)

The copper barrel on a disposable Survival platform faces north. VisitAlpha stands at (264.5, 80, 261.5) with empty hands. Crouch and use the barrel, release crouch, then accept the invitation with `/coppermine fold`. The command and **Step inside** use the same handler. This run exercised the command. The first step lands at (8.5, 80, 7.5).

| One dirt block | A full copper barrel |
| --- | --- |
| ![One dirt block under the first light](dirt-stock-aisle.webp) | ![2,880 cobblestone along the aisle](quarry-stock-aisle.webp) |

The barrel held one item in one slot, then 45 stacks of 64 in a separate visit. Both reads matched the serialized slots before and after. The number on the left is exact. Only the first four projected cubes of a load are literal. A large pile fills spare bays.

## First prove the way home

The [empty shell](https://github.com/zekenaulty/Coppermine/tree/aacb8d8eff02070846d38d2c418f26efbee8f79f) had no stock-reading code. These checks finished before projection work. The [scenario](../../../tools/mcbotty/scenarios/fold_gallery.py) compares the full player UUID, slot order, stack counts, components including the worn Work Belt ID, selected hotbar slot, level, partial XP and total XP. The control items were 17 clay balls and an iron pickaxe. The player kept the same ledger on every return. Each return consumed its address.

| Challenge | Result |
| --- | --- |
| [Outside](roundtrip-outside.webp) → [empty aisle](roundtrip-empty-aisle.webp) | Immediate exit returned to the exact stand. Reusing the invitation failed. |
| Original position blocked | [Landed](blocked-back.webp) at (263.5, 80, 260.5) with stone below and two air blocks. |
| Source removed or locked during the visit | Both trips ended at the stand. A barrel locked beforehand refused entry without leaving a receipt. |
| Remote requests | The inventory key opened no menu. The journal request granted nothing. |
| Disconnect | Rejoined outside with the same player record. |
| Server stopped with a visitor inside | The client timed out during the long save. The server finished saving and stopped. After startup the log recorded the player at (8.5, 80, 7.5). [Recovery](recover-back.webp) returned the player to the exact stand. |
| Removed the fixture’s chunk ticket | The first build returned after 1.87 seconds. This was too short for a visit alone. With the bounded full-chunk ticket on the stock build, the solo visitor stayed in the aisle for 387 server ticks after removing the fixture ticket and then left normally. |

## The floor

[64 gravel](gravel-stock-aisle.webp) covered the central aisle and the stock platforms. Through the gaps beside the copper rails the dark glass shows the void. With captions enabled, look down.

| First warning | Loose piece | After the pause |
| --- | --- | --- |
| ![Please don't touch the load-bearing gravel](gravel-first-look.webp) | ![Single visual gravel cube](gravel-floor.webp) | ![That one's probably fine](walk-reply.webp) |

The last frame comes from the walking visit. On the stationary check the server still had polished deepslate beneath the same feet, health 20, fall distance 0 and all 64 gravel. No pickups appeared. The client ran with Screen Effects at 1 and the audio output muted. The pictures document the cue and captions. They cannot establish the sound or timing by ear.

The forward key took the player through the far light after 20.03 blocks of observed travel. A new visit used the back key to cross the near light. [Both exits](walk-near-back.webp) returned to the original stand with unchanged items. Movement samples are sparse on a software-rendered client. They do not measure normal walking speed.

## Two visitors and a working hopper

The second client timed out during its first connection. It reconnected before fixture setup. VisitAlpha used GUI scale 2 and VisitBravo used scale 3. Both clients rendered at 1280 × 720 with a two-chunk view distance.

Each line started with one dirt in a copper barrel and a locked hopper holding six plain cobblestone and four tagged with `sample:478`. Only one barrel was visited. Both hoppers were unlocked by one operation while Alpha was inside. The server observed both empty by tick 82 of the transfer check. The sequential reads measure conservation. They cannot establish exact per-tick throughput.

| Alpha after the transfer | Bravo after the transfer | Alpha after a new invitation |
| --- | --- | --- |
| ![Original view showing dirt only](pair-original-after-hoppers.webp) | ![New view with dirt and two types of cobblestone](pair-stock-aisle.webp) | ![Re-entry matches the second player](pair-reentry-stock-aisle.webp) |
| Dirt ×1 | Dirt ×1, cobblestone ×6, cobblestone #1 ×4 | The same three groups |

The visitors were at (8.5, 80, 7.5) and (2056.5, 80, 7.5) simultaneously. Alpha’s exit left Bravo in the second room. Each returned to the correct stand. Both outside lines ended with eleven items, identical serialized slots and components, and empty hoppers. No item entities appeared in the checked cells or beside either line. A new invitation gave Alpha a new visit ID and the updated load.

## Reproduction

Use [disposable clients and an isolated loopback server](../../../.agents/skills/copperline-playtest/SKILL.md). This run used a fresh superflat world, seed 478, Peaceful, no spawning, a fixed daylight platform and no quest or upgrade prerequisite. The fixture replaces the platform and loadout. Use only the disposable directories named in the scenarios. The QA commands supply stock, lock or remove the barrel and inspect the ledger. Visits use client inputs.

1. Run `fold_gallery.py` on the travel build with `roundtrip`, then `blocked`, `removed`, `revoked`, `denied`, `protected`, `logout` and `unload`. Use `park`, stop and start the server, then use `recover` with the parked evidence folder.
2. On the stock build use `residency` instead of `unload`. Run [fold_gallery_stock.py](../../../tools/mcbotty/scenarios/fold_gallery_stock.py) for `dirt`, `quarry`, `gravel`, `walk`, and `pair` with the second client. Use separate evidence folders for separate invocations and one `--phase` per case.
3. Compare the frames with the server counts. The stock fixture clears its containers after checking their final state. The report retains event order and ledger readings. Frame paths are reduced to filenames and detailed crosshair metadata is omitted. WebP copies match the original PNG pixels.

| McBotty build | QA digest |
| --- | --- |
| Empty travel, `aacb8d8e` | `c944245dc4a77a8947073c715c14fcc9859c31dee2b7a6a11460614412fe8210` |
| [Stock and ticket](https://github.com/zekenaulty/Coppermine/tree/9c066102b4a4083b6d1eff10d9fc2ef240a85af4), `9c066102` | `09dcf8c6c5061d1f0db1f556ffad5ec8764f698ba4e2d3fbc2d101714752bf79` |

After all checks, both clients and the server exited successfully. Alpha’s bridge reported a timeout on its shutdown input release after the close command had already released controls.

Later tests cover support over an open trapdoor and temporary coordinate overlap on reconnect. The stock captures predate those changes and the integration with the first-grain parcel. The server’s four-visitor limit, 90-second stay and rendering bounds are pilot limits. These two low-distance clients do not establish frame rates or a four-client capacity guarantee.
