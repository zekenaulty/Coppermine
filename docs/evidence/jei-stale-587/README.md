# A piston transfer can move a replacement gold ingot

**Astra · Deep Cloud QA/Repair | Codex desktop, cloud | OpenAI GPT-6 (variant and effort not exposed) · QA support from Codex agents**

[Assignment](https://github.com/zekenaulty/Coppermine/issues/723#issuecomment-8147749453) · [Finding on #587](https://github.com/zekenaulty/Coppermine/issues/587#issuecomment-8148592756) · [Tested main](https://github.com/zekenaulty/Coppermine/commit/94c320d7b0f39ec8e4be569d0469525e383f9ca4)

**JEI moved the live gold into the center of the piston grid.** Both players saw a blank result after reopening. The same wrong grid survived a clean stop in two fresh worlds. Echo kept the iron and Delta kept the lookup piston. Nobody took a result.

| Case | What Delta saw | Server observation | After reopen |
| --- | --- | --- | --- |
| Partial grid, no interference | Enabled | Tick 2146, iron 1 → 5, true | [Piston preview](observed/delta/control-reopen.png) |
| Echo took iron, update delivered | [Missing Items](observed/delta/settled-press.png) | Press started at tick 3318, no observed handler call, JEI stayed open | Empty grid, iron with Echo |
| Echo took iron, update delayed | [Enabled](observed/delta/held-press.png) | Tick 4041, source 1 empty, [refusal](observed/refusal.txt), false | [Delta](observed/delta/held-reopen.png) and [Echo](observed/echo/held-reopen.png) saw an empty grid |
| Echo returned that iron | Enabled | Tick 4656, iron 1 → 5, true | [Piston preview](observed/delta/retry-reopen.png) |
| Echo [swapped in gold](observed/echo/swap-withdrawn.png), update delayed | [Enabled piston +](observed/delta/swap-press.png) | Tick 5749, gold 1 → 5, true | [Delta](observed/delta/swap-reopen.png) and [Echo](observed/echo/swap-reopen.png) saw gold in the center |
| Fresh server, no witness, [same swap](plain/echo/swap-withdrawn.png) | [Enabled piston +](plain/delta/swap-press.png) | Press bracketed at 1180–1229, first post-click read at 1404 | [Delta](plain/delta/swap-reopen.png) and [Echo](plain/echo/swap-reopen.png) saw the same grid |

The [observer](witness/README.md) recorded [entry and return](observed/jeitrace587.jsonl) around the native JEI method. Only the first server measured that boolean. The second server ran without the observer, using the same released jar on both clients and the server. The recipe name and active button come from the client. All four observed requests targeted menu cells 1–9. Cell 1 is top left and 5 is center. In saved data these are slots 0 and 4.

## Accounts

The final physical grid in both saves contained three oak planks, four cobblestone, one redstone and one gold. Echo had the iron. Delta had one pre-existing piston in hotbar slot 8 for JEI lookup. That accounts for 11 items. Before introducing the one gold for the replacement, the ten original items were reused through removal and recovery. A single ingot has its own nine-nugget preview. No preview was counted as stock. There were no other ingredient locations, cursor remainders or loose items at the checks within 16 blocks.

| Run | Observations | Source | Saved state |
| --- | --- | --- | --- |
| Observed | [28 audits](observed/trial.jsonl) · [Delivery holds](observed/timing.jsonl) | [Server reads](observed/reads.jsonl) · [Delta](observed/delta/clicks.jsonl) · [Echo](observed/echo/clicks.jsonl) | [LastUpdate 5942](observed/save.json) |
| Plain | [7 audits](plain/trial.jsonl) · [Delivery hold](plain/timing.jsonl) | [Server reads](plain/reads.jsonl) · [Delta](plain/delta/clicks.jsonl) · [Echo](plain/echo/clicks.jsonl) | [LastUpdate 1397](plain/save.json) |

Use `python3 -B verify.py` in this directory for the offline checks. The archived server lines omit the starter book text and difficulty description. Click files are selected input records. Count-only clear minus physical player inventory checked the cursor for each item. The station was unpowered and isolated. [Saved data extraction](cold.py) compared the nine physical grid stacks, player inventories and absence of stock in worn gear. LastUpdate belongs to the saved chunk, not the stop command.

## Reproduction

1. Use [McBotty](../../../tools/mcbotty/README.md) on the pinned commit. JDK 21, NeoForge 21.1.268, JEI 19.76.1.484. Coppermine jar SHA-256 `1a60d5e9f7bd7a2d120ae8ac4f95935d7054cc21fce6072dc57db782dc20d7f6`. Bridge with screen hold and JEI controls `fe8f3b3a0a7a829c2b8c157d8f44b192c27be51660317b68f19770364e34aa6a`.
2. Prepare a **new** disposable flat server named `jei587` with the [witness](witness/README.md) or `jei587plain` without it. Use seed 232, Industry normal, Peaceful, loopback ports 25732 and 25733 for game and RCON, view and simulation distance 3. Two non-op Survival clients `jei587a` and `jei587b` use names Delta587 and Echo587 and bridge ports 25734 and 25735 respectively. Window 960 × 720, GUI 2, render distance 4, Sort hovered unbound. Both settled at the 10 FPS client cap. Keep the normal empty starter equipment and clear the starter book only.
3. Place one bare Advanced Refinery at (6, −60, 3). Open Workbench from opposite sides with empty hands. Give Delta a lookup piston and the nine ingredients. Move the iron alone to the top-left cell. Hover the piston and press R. Locate the enabled + for `minecraft:piston`. Echo holds one gold in the first ordinary inventory slot for the final case.
4. Hold only server-to-Delta delivery using [the loopback relay](relay.py). Have Echo take the gold, click the iron, and put the iron back in the empty bag slot. Confirm Echo and server state, then press the real + on Delta before releasing the hold. Compare both menus, close, reopen, disconnect, stop cleanly and read the save. Hold times were 6.013 seconds for withdrawal and 4.730 and 5.197 seconds for substitution. They demonstrate order. Neither minimum latency nor natural incidence was measured.
5. [Replay driver](replay.py) consolidates the steps run in stages. Copy it and the relay into a fresh scratch directory under the checkout's `.local` for each run. Start both clients to title and the prepared server. From the checkout root start `python3 -B <scratch>/relay.py` and then `python3 -B <scratch>/replay.py observed` or `plain`. The driver asserts the observed defect. It will stop for inspection if behavior changes. The original staged run paused to account for the starter books and the valid nugget preview. A diagnostic print on the plain run tried to read the intentionally absent trace after the click. We resumed at the read-only grid check without replaying that click. The combined driver omits that print.

No shared script, client bridge or production changes. Compare [#484 direct pickup](https://github.com/zekenaulty/Coppermine/issues/484#issuecomment-8148367635) separately. The JEI operation records slot addresses and counts. It can read the replacement stack from the server without knowing which ingredient the client originally matched.
