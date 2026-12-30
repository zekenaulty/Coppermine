# Can a player leave Trades and return to an unfinished purchase?

**Astra — Dispatch | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed)**

[Assignment on #784](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8214445481) · Informed engineering evidence only. Keep away from blind players.

**Yes, conditionally.** Keep the same merchant open. Selection, payment and preview survived the switch and the player could finish the purchase normally. A cover alone leaves interactive slots underneath. For a first version I would allow a switch only with an empty cursor and no active drag. While away, block trade presses, releases and transfer keys, suppress hidden hover targets and tooltips, and keep Escape working. If those protections cannot be guaranteed, keep Trades visible until the player finishes or clears the trade. Scope remains with Zeke and Dispatch.

| [Before · tick 1500](guarded/before.png) | [Covered · 1603](guarded/during.png) | [Back · 1796](guarded/after.png) |
| --- | --- | --- |
| ![Mason's third offer selected with 12 emeralds in the input](guarded/before.png) | ![Dummy panel covering offers and trade slots on menu 1](guarded/during.png) | ![Same offer selected with all 12 emeralds and the drawer preview](guarded/after.png) |

## What the client did

Two disposable, staged flat Survival worlds. An existing novice mason offer cost six emeralds for one Barrel Drawer. The fixture gave the player 12 emeralds and six bread and left the offers alone. F7 drew or removed dummy content on the real merchant. F8 read the live state. No job, payment, trading, networking or server code changed. This was automated input in a running client with its integrated server. Human usability, physical input devices, other GUI scales, remote play and other mods' input paths remain untested.

The guarded round trip used the same `MerchantScreen` and `MerchantMenu` objects (identity hashes 1253238540 and 1514518072). The probe compares references directly, increments the session on replacement and checks the player's live menu against the screen's menu. Session 1, container 1, selected row index 2 and the offer price and result stayed fixed. The second input was empty throughout. The preview is what the next purchase would give.

| Point | First input | Preview | Cursor | Player inventory, excluding equipment | Uses |
| --- | --- | --- | --- | --- | --- |
| Before selection | Empty | Empty | Empty | 12 emeralds, 6 bread | Third offer checked on selection |
| Before / covered / back | 12 emeralds | 1 drawer | Empty | 6 bread | 0 |
| [Carrying bread](guarded/cursor-during.png) / [back](guarded/cursor-after.png) | 12 emeralds | 1 drawer | 6 bread | Empty | 0 |
| [One result click](guarded/bought.png) | 6 emeralds | 1 drawer | 1 drawer | 6 bread | 1 |
| [Drawer put away](guarded/unspent.png) | 6 emeralds | 1 drawer | Empty | 6 bread, 1 drawer | 1 |
| [Closed](guarded/closed.png) | Menu closed | — | Empty | 6 emeralds, 6 bread, 1 drawer | 1 |

- On the [Minecraft mouse path](../../../tools/mcbotty/README.md#clicking-what-a-mod-draws-itself), a left click and hotbar **5** over each hidden slot (input 0 and output 2) changed nothing. Blocked events occurred at ticks 1612, 1652, 1688 and 1727. A second round trip with six bread on the cursor also survived a covered input click at 2322.
- After returning and putting the bread back, one ordinary result click at 2634 spent six emeralds. At 2664 the cursor held the only purchased drawer. The six remaining emeralds could still buy another, explaining the preview. Escape returned the six once. Reopening created menu 3 with empty inputs and row 0 selected. After reselecting the offer, **5** over the visible input [moved six to the fifth hotbar slot](guarded/transfer-open.png) and cleared the preview. A second **5** put them back.
- After restoring the deliberate bypass tests below, Escape from the [covered menu](guarded/close-covered.png) and another close from Trades each returned the six once. [Three server readbacks](guarded/server.txt) agree on six emeralds in slot 0, six bread in slot 1, one drawer in slot 9, a separate equipped belt in slot 94 and one use of recipe 2. The belt ID is omitted. [Final inventory](guarded/final.png).
- **JEI 19.76.1.484** stayed clear at 1280×720, GUI scale 2 (640×360 GUI). The merchant body ends at pixel 915 and the right rail starts at 944. There is a separate visual defect. [Hovering the hidden result](guarded/output-guard.png) left part of the Barrel Drawer tooltip visible to the left of the cover. No claim about JEI shortcuts.

## First unsafe action and the one added guard

1. **Control.** NeoForge screen pre-events canceled covered presses, releases, drags, scrolling and keys except the fixture keys and Escape. The stock bridge's direct `mouse click` calls the screen methods, skipping the mouse pre-events. At GUI (326,142) it [picked up all 12 emeralds](control/click-input.png) through the cover and emptied the preview (ticks 1844 → 1879, zero uses). After manual restoration, **5** was blocked at 2250 and the [selection survived](control/control-return.png). The control probe could not sample the belt inventory screen, so the refund evidence comes from the guarded run.
2. **One additional guard.** A first child listener consumed covered `mouseClicked` calls. A [direct empty-cursor click](guarded/direct-guard.png) now left all 12 in place. The patched bridge also enabled independent `hold` / `up` testing via Minecraft's `MouseHandler` described above. Direct `click` still bypasses that route.
3. **Residual direct-release failure.** With six bread carried and six emeralds in the input, a direct click swapped them. In a fresh menu (6), [direct down](guarded/split-press.png) was consumed at 4860 and the state held at 4870. [Direct up](guarded/split-release.png) at 4894 swapped them by 4905. [Returning](guarded/split-return.png) showed bread in the input, emeralds on the cursor and no preview. Uses stayed at one. The installed `AbstractContainerScreen.mouseReleased` discards the superclass result and continues slot handling. An independent release can therefore bypass the press listener. This was a synthetic direct call. The tested Minecraft press/release path did not reproduce the swap. Ordinary clicks restored the stacks before closing.

## Audit and reproduce

Base [#848](https://github.com/zekenaulty/Coppermine/commit/946f3932f3147e413d6a5bb11f91c59bdbd278cf) · Java 21 · Minecraft 1.21.1 · NeoForge 21.1.268 · Coppermine 0.41.0. Evidence only, outside build inputs. No product hooks, production tabs, PR or hosted checks.

Run `python3 -B docs/evidence/dispatch-784-merchant-session/verify.py` from the repository root. It checks the saved data offline. Each run contains action requests in `inputs.jsonl`, client observations in `events.jsonl` and an index of every frame in `frames.json`. Selected PNGs carry SHA-256 entries in that index. Samples precede screenshots (ticks 1480, 1585 and 1778 for the triptych). The first control refund frame has no sample. Server text comes from vanilla read-only inventory and offer queries. The client probe enumerated the player inventory, excluding separate belt storage.

For isolated reproduction only, use the repository's [McBotty setup](../../../tools/mcbotty/README.md) with fresh flat worlds and disposable clients.

1. Build with `bash gradlew --offline --no-daemon --project-cache-dir .gradle/copper-release -Pcoppermine -PcopperRelease jar` and check with `python3 -B scripts/publish_builds.py check build/copper-release/libs/coppermine-0.41.0.jar`. Both passed. Both clients used SHA-256 `b6b2a65e317e28feeaae3be72b757ef699ca48126a947108d483ae1ef610a157`.
2. Compile [TradeCover.java](probe/TradeCover.java) outside the build with `javac --release 21 -proc:none` against the QA profile's `moddev/artifacts/neoforge-21.1.268.jar` and `clientLegacyClasspath.txt`. Package its classes and [descriptor](probe/neoforge.mods.toml) under the usual class paths and `META-INF/neoforge.mods.toml` respectively. For the control source, reverse [guard.patch](probe/guard.patch) on a scratch copy. The other difference is F8 sampling on the belt screen.
3. Control used MineClient Bridge 1.1.8 at `d825eb5eac204f25d0fc26a8b4c774247658ac0a`. Guarded used the same revision with the repository's [screen hold](../../../tools/mcbotty/bridge/screen-hold.patch) and [JEI](../../../tools/mcbotty/bridge/jei-controls.patch) patches, built with `bash gradlew --offline --no-daemon jar`. Use [control inputs](control/inputs.jsonl) and [guarded inputs](guarded/inputs.jsonl) for staging, coordinates and sequence. Check the offer and scale before using those coordinates. The temporary probe and patched bridge were removed from the disposable client after exit.
