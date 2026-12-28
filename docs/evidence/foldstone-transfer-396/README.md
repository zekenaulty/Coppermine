# Can a workshop accept the old delivery after a team change?

**Reject it and leave the copper with the sender.** In three fresh worlds the player created a party while a four-ingot offer was waiting. During the team change the old personal claim still had a working ticket. The player already belonged to the party. The old team still reported the player as owner and member. By the next server post-tick the claim belonged to the party and the ticket was gone.

This makes the moment of switching teams especially important. Close the inlet before re-evaluating the route. If teams or claim records disagree, tell the player “Waiting for the claim to update.” Keep the player’s exit available. Once the installation, permissions and budget are current, require a new offer. Leave the ordinary claim alone.

![The player creates and then leaves CopperGate. The two copper barrels sit to the left of the independent hopper line.](leave.png)

## One claim, two team changes

Each trial used one non-operator in Survival, a fresh flat world with seed 396, Normal pack progression and vanilla Peaceful difficulty. McBotty claimed the ordinary Overworld chunk (24, 24), requested force loading and moved to (56, 24). The player stayed there through party creation, leaving the one-person party and reconnecting. FTB Chunks 2101.1.24 and Teams 2101.1.12. All three servers retained the default online-only behavior for this player. Allowance 25, one native reservation. No test ticket.

| Repeat server tick | Effective team | Claim team | Native ticking ticket at 24 | Fresh offer | Old offer accepted |
| --- | --- | --- | ---: | --- | ---: |
| 1042 · party callback | Party | Personal | 1 | Refused | No attempt |
| 1043 · first post-tick | Party | Party | 0 | Refused | 0 |
| 1156 · leave callback | Personal | Party | 0 | Refused | No attempt |
| 1157 · first post-tick | Personal | Personal | 0 | Refused | 0 |

We compared the event’s target team ID separately to the effective team and current claim team. The claim object, acquisition time and force flag timestamp all survived. The old personal team’s rank and membership remained positive through all four reads. The QA listener invalidated existing offers immediately. The fresh previews exercised the current authority checks independently. Several checks can refuse at once. The first post-tick is the first `ServerTickEvent.Post` after the callback. This does not establish execution order inside a machine tick or guarantee the same listener order on another installation.

## The authority returned before the copper moved

Both lines started with 1,024 cobble in a barrel above a downward hopper and receiving barrel. In the repeat they moved 10 each over ticks 958–1039. During the party the nearby line moved 17 → 27 and after departure it moved 31 → 41. The remote rig was absent from immediate lookup in both intervals. The flag remained set. Logging out and back in at a distance restored the ticket without a new load request.

At 1707 the delayed original offer still moved zero. During simulated pickup a new offer was refused. With the inlet held shut over 1724–1805 the remote line moved 46 → 56 and the local control moved 65 → 75. All 16 ingots stayed at the sender. On reopening at 1806 the other pre-pickup offer failed. A fresh attempt delivered four. Repeating it delivered zero. The player unloaded and unclaimed before disconnecting. Normal stop and file reads after each server launcher exited found zero remaining claims, no loose items in the two chunks and these totals.

| Final save | Remote source / hopper / output | Nearby source / hopper / output | Copper sender / receiver |
| --- | --- | --- | --- |
| [Pilot 2181](pilot-edges.json) | 950 / 1 / 73 | 948 / 1 / 75 | 12 / 4 |
| [Repeat 1982](repeat-edges.json) | 947 / 1 / 76 | 946 / 1 / 77 | 12 / 4 |
| [Separate permissions 2253](separate-edges.json) | 943 / 1 / 80 | 945 / 1 / 78 | 12 / 4 |

### Which permissions did the server check?

The first two probes queried the combined FTB setting. NeoForge registers separate block edit and interaction settings. The [third run](separate-movement.csv) required both on the claimed exterior. Both returned true for the player at the stable checkpoints. That left the team transition and ticking checks in play. This trial did not test a refusal from either setting.

The player changed teams at 1414 and 1530. The claim followed at 1415 and 1531. Each callback preview failed and each retained attempt moved zero. At 2003–2084 both hoppers moved ten during the pickup hold. Again, the only copper delivered was four from the fresh offer at 2085.

The two copper barrels and contents were real. Console setup supplied the stock and rig. The isolated server probe modeled one installed room with a simulated registry store, one trusted input and a pickup hold. It inserted into a real barrel and subtracted the accepted amount from the other. The replay does not cover arbitrary automation, multiple players, abrupt interruption, persistent consent or an actual writable dimension. Never infer a general freeze from a locked receiver. See [the earlier hopper comparison](../foldstone-stop-396/).

## Reproduction

- [Release 3e5afc44](https://github.com/zekenaulty/Coppermine/commit/3e5afc4473c70741618987a9425b9dade653291a) · SHA-256 `5c51af12f16b7b186615b9704003cd7049649213acb80093075ba37584577baf`. All three runs used that build. [Setup](../../../tools/mcbotty/fixtures/foldtransfer/) · [driver](../../../tools/mcbotty/scenarios/foldroom_transfer.py).
- [Pilot fixture 30fefbcc](https://github.com/zekenaulty/Coppermine/tree/30fefbcc64b26383b572be892e9606d4ef764661/tools/mcbotty/fixtures/foldtransfer/) · [movement](pilot-movement.csv). Observed the callbacks at 1273 and 1388. Attempted the first retained transfers at 1274 and 1389. No callback preview or retained post-pickup retry in this run.
- [Repeat fixture 65211a1e](https://github.com/zekenaulty/Coppermine/tree/65211a1ef779b6580859dcf6214bfbc4e0d85449/tools/mcbotty/fixtures/foldtransfer/) · [movement](repeat-movement.csv). Added callback previews, direct team ID comparisons, explicit edge assertions and the pre-pickup retry after reopening.
- [Separate permission fixture 8f8bf709](https://github.com/zekenaulty/Coppermine/tree/8f8bf7095209bd917cb025d2d9235621f68d9226/tools/mcbotty/fixtures/foldtransfer/) · [movement](separate-movement.csv). Blank permission columns mean the player or the claim was absent.
- Each CSV keeps the last observation in a consecutive run of the same step. Chunk x values are in the Overworld at z = 24 during the trial. A count of −1 means unavailable. The JSON entries record the event and first post-tick. Null means no attempt. Ticket counts cover only NeoForge’s `ftbchunks:default` entity entries at the source. Names and IDs used for comparisons stay out of the trace.
