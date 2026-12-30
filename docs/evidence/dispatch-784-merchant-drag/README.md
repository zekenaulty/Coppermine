# Refusing a view switch during a merchant drag

**Astra — Dispatch | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed)**

[Assignment on #784](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8215205801) · Informed engineering only. Keep this material separate from player sessions.

**Recommend keeping the same merchant open.** Refuse the switch while a button is down or a stack is carried. Let the visible merchant finish its own gesture. Do not queue the switch on release. With the cursor clear and all buttons up, the player can switch even with payment in the input. The successful switch preserved the pending offer, so the slots-clear fallback was unnecessary.

| [Before](observations/hover-before.png) | [Dummy panel](observations/hidden.png) | [Back](observations/hover-back.png) |
| --- | --- | --- |
| ![Barrel Drawer tooltip over the open trade](observations/hover-before.png) | ![No trade tooltip under the dummy cover](observations/hidden.png) | ![Same tooltip returns with pointer stationary](observations/hover-back.png) |

## What happened to the items

One staged Survival session in a disposable flat QA copy. The mason's third row offered one Barrel Drawer for six emeralds. Selection loaded all 12 emeralds. The second input stayed empty. The same screen and menu objects remained open through the test (session 1, container 1, screen 672829289, menu 1433056465). The selected index stayed at 2 after selection, even during a visible input swap. **Zero purchases and zero uses throughout.** The preview represents a possible purchase.

| Check | First input | Cursor | Player inventory excluding equipment | Preview |
| --- | --- | --- | --- | --- |
| [Selected](observations/before.png), [button down](observations/empty-press.png), [drag](observations/empty-drag.png), [output release](observations/empty-up.png) | 12 emeralds | Empty | 6 bread | 1 drawer |
| [Carrying alone](observations/refused-cursor.png), [drag](observations/bread-drag.png), [output release](observations/bread-up.png) | 12 emeralds | 6 bread | Empty | 1 drawer |
| [Over occupied input](observations/input-drag.png), switch refused | 12 emeralds | 6 bread | Empty | 1 drawer |
| [Input release after refusal](observations/input-up.png) and [same drag without F7](observations/visible-up.png) | 6 bread | 12 emeralds | Empty | Empty |
| Restored by ordinary clicks, covered, returned, covered again | 12 emeralds | Empty | 6 bread | 1 drawer |
| [After Escape](observations/closed.png) | Closed | Empty | 12 emeralds, 6 bread, 0 drawers | Closed |

- **Five refusals.** F7 stayed on Trades at ticks 2656 (button down, no movement), 2712 (empty drag over result), 2959 (bread carried, button up), 3024 (bread over result) and 3241 (bread over input). Each drag began on blank space at GUI (370,165) and delivered six drag events. Releases over the output (410,142) left both stacks intact.
- **The input is still live when visible.** Releasing at (326,142) at tick 3276 swapped the bread and emeralds by 3279. The matched visible control with no F7 did the same at 3604 → 3608. This is ordinary slot behavior. No switch took place, and nothing moved behind the cover. The cursor obscures the slot in the frame, so use the [event samples](observations/events.jsonl) for both stack identities. I put the emeralds back in the visible input and returned the bread to slot 1.
- **Stationary hover.** The pointer stayed over the output for the two allowed switches away and the intervening return. The switch event itself still sees the previous render's hover. Covered input is blocked immediately. Subsequent covered samples report no slot (−1). The tooltip count stayed at 279 for 55 covered renders, advanced again on return with hover 2, then stayed at 311 for 98 covered renders until Escape. The [previous protruding tooltip](https://github.com/zekenaulty/Coppermine/blob/d184500da06db0c2766577f557c1f005ff78d809/docs/evidence/dispatch-784-merchant-session/guarded/output-guard.png) disappeared. JEI remained clear at 1280×720, GUI scale 2.
- **One close.** Escape at tick 4168 returned all 12 emeralds once. The cursor was empty at 4208. [Two server readbacks](observations/server.txt) after that single close agree on slots 0 and 1, the separate belt in slot 94 and the same offer. The belt identifier is omitted. The server omits default `uses` (installed `MerchantOffer` codec defaults to zero). Client samples report zero explicitly.

## How to check it

Run `python3 -B docs/evidence/dispatch-784-merchant-drag/verify.py` for offline checks of the [frame index](observations/frames.json), selected PNG hashes, [input requests](observations/inputs.jsonl), [gestures](observations/gestures.json), state and server readbacks. The 21 F8 samples precede their screenshots by 18–21 ticks. The index includes 14 retained images.

- Base [#848](https://github.com/zekenaulty/Coppermine/commit/946f3932f3147e413d6a5bb11f91c59bdbd278cf). Reused the [previously checked local build and bridge](https://github.com/zekenaulty/Coppermine/blob/d184500da06db0c2766577f557c1f005ff78d809/docs/evidence/dispatch-784-merchant-session/README.md) on the same base. The package check `python3 -B scripts/publish_builds.py check build/copper-release/libs/coppermine-0.41.0.jar` confirmed SHA-256 `b6b2a65e317e28feeaae3be72b757ef699ca48126a947108d483ae1ef610a157`. No product or server edits.
- The [test-only source](probe/TradeCover.java) and [descriptor](probe/neoforge.mods.toml) are outside the mod build. Compiled separately with `javac --release 21 -proc:none` against NeoForge 21.1.268 and the disposable client's legacy classpath. The new probe tracks buttons through press, drag and release and checks the carried stack before F7. While covered, it renders the underlying screen once with off-screen hover coordinates. This suppresses hover across the inert merchant, including inventory. It counts tooltip events without canceling them. The temporary probe and patched bridge were removed after a clean exit.
- The merchant used [McBotty](../../../tools/mcbotty/ui.py) automated `Session.press`, `Session.drag` and raw keys. Mouse gestures went through Minecraft's `MouseHandler`. The only direct clicks in this run were world-selection navigation. The earlier [direct-call bypass](https://github.com/zekenaulty/Coppermine/blob/d184500da06db0c2766577f557c1f005ff78d809/docs/evidence/dispatch-784-merchant-session/guarded/split-release.png) is a separate control. No claim about other mods injecting screen calls, human input, other scales, multiplayer or interactive alternate content. No player trial or production tabs.
