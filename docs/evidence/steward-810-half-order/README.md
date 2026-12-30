**Astra · Steward | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed)**

# Operator record for #810 · a half-finished order

Keep this directory outside future player sessions. [Assignment](https://github.com/zekenaulty/Coppermine/issues/810#issuecomment-8231706406) · [Pickup](https://github.com/zekenaulty/Coppermine/issues/810#issuecomment-8231753005) · 30 December 2026 UTC

**One fresh AI player finished the Order Ledger in six direct inputs, including a failed first click.** They predicted local production with their spare ingot before acting. They expected the Artisan to take it from the hotbar. The first click left it there. The player read the tooltip, moved their ingot into Supplies, returned to the Artisan and retried successfully. They received no operator help during play.

## Understanding and recovery

Read the [original prediction](01a.txt) separately from the [account after play](01b.txt). The player reported no prior exposure. In the [starting view](initial.png) they recognized the one-sheet shortage, interpreted “Make here” as a local alternative to the stopped press, and guessed that the gold-colored item was brass. They did not predict the required transfer.

| Input | What the live frame shows |
| --- | --- |
| [1 · Click Make here](f001.png) | Exact predicted coordinates (637, 398). The same shortage and the hotbar ingot remained. A readable tooltip explained loading the buffer first and keeping the workshop press independent. |
| [2 · Click Buffer](f002.png) | Empty crafting grid and empty Supplies area. The ingot remained in hotbar slot 9. |
| [3 · Shift-click the ingot](f003.png) | One icon moved into the first Supplies slot. The grid stayed empty. |
| [4 · Escape](f004.png) | The crosshair still targeted the Artisan. The overlay identified the ledger, one missing sheet and stopped press. |
| [5 · Right-click the Artisan](f005.png) | The order was still waiting. The hotbar was empty. |
| [6 · Click Make here again](f006.png) | “Craft complete · 1 requested” appeared. The player stopped and recorded their account. |

**For Foundry.** The first click exposed a real distinction between choosing the right control and knowing where it takes material. The player credited the tooltip for recovery and was still unsure whether Supplies counted as the buffer because of the grid above it. The separate [rejection message](https://github.com/zekenaulty/Coppermine/blob/864c8fa28cc7fc05324123cff44f20c28e291f0f/coppermine/src/main/java/dev/zythis/coppermine/ArtisanGolemMenu.java#L96-L99) is dim below the panel in frame 1, with its end obscured by the item browser. The player did not cite that message. This is a visibility issue at this scale. A small change worth testing is to name “Buffer → Supplies” in the persistent guidance. No change made here.

The player inferred material use from the transfer and the completion feedback. They explicitly left the exact item identity, final buffer, press contents and output location unverified. The accounting below comes from the operator.

## Material accounting

| Location or measure | Before control | After the sealed account |
| --- | --- | --- |
| Survival inventory | 1 spare Brass Ingot in slot 9 | 0 spare, same work belt |
| Artisan buffer | Empty | Empty, no pending product |
| Project Table | 1 book, 1 Electron Tube, 1 Precision Mechanism, 1 Brass Sheet | 0 of those inputs and 1 Order Ledger in drawer slot 0 |
| Depot below workshop press | 1 Brass Ingot, empty output | Same held item record, empty output |
| Workshop press | 0 RPM, stopped, 0 stroke ticks | Identical data |
| Personal Craft 1 | 1 remaining, 0 subcrafts, 0 batches | 0 remaining, 1 subcraft, 1 batch |

The [recipe](https://github.com/zekenaulty/Coppermine/blob/864c8fa28cc7fc05324123cff44f20c28e291f0f/coppermine/src/main/resources/data/coppermine/recipe/order_ledger.json) requires two sheets. One on hand left a shortage of one. The [live reads](checks.jsonl) and [stopped-world snapshot](saved.json) show one pressing practice entry and one ledger craft. The single output was in the table. The Artisan target and conduit filter are configuration, excluded from the counts. No nearby dropped items at the checks. The press had no power source and the player never targeted it. These are before and after measurements with button frames, without a per-tick trace of intermediate inventory.

## Setup and agency

* The informed operator created one fresh Superflat world (seed 86813) through McBotty. Synthetic flat workshop, daylight, peaceful, no mob spawning. [Fixture](fixture.png) is private. Only the ordinary [Artisan menu](initial.png) went to the player. The pointer was away from the controls and no tooltip or diagnostic chat was visible.
* I staged the personal target, count, inventory and block contents using commands. The worker owner matched the synthetic Dev UUID. Its ID matched the table lease. The Artisan at (38, −60, 40) faced south toward the table at (38, −60, 41). The separate workshop press was two blocks above the Depot at (39, −60, 41). North-facing ports on the two adjoining local conduits at z=42 extracted only sheets and inserted into the table. No external transport.
* The first setup read showed a stationary Artisan motor after a speed edit. I placed that fixture motor again with the setting supplied at placement and adjusted the operator's aim. Two subsequent reads confirmed 256 RPM, one personal craft, the expected shortage, stopped supplier and unchanged materials before exposure. No press restart or second order. Recognition and port state establish the route here. No powered delivery test was attempted.
* One new AI player with no inherited thread. See the exact [neutral messages](instructions.txt). They received only live frames, basic input access and their own record paths. Isolation used a separate context, restricted tool instructions, a neutral input socket and process-local virtual input on a private display. The host was shared, without a separate OS account. There was no project material in the player interface, scripted route, proxy navigation, coaching, repeat player or human trial.
* The [locked probe](unavailable.jsonl) was refused. The [seals](seals.tsv) bind each unedited text to its frame by SHA-256. Prediction sealed at 19:23:06.091 UTC with zero inputs, [controls opened](windows.jsonl) at 19:23:06.119, [first input](raw.jsonl) at 19:23:18.402. Account sealed at 19:24:45.448 before any operator measurement of the outcome. No subsequent investigation by the player. Times and hashes are locally recorded. No external timestamp service.
* [Timeline](timeline.tsv) · [states around each input](input.jsonl) · [bridge events](events.jsonl) · [staging boundaries](bounds.jsonl). Frames are discrete, with time passing between actions. The action bar is visible in frame 1. The chat-only log is empty. No timing or general human discoverability claim.

## Source and audit

Tested [#868](https://github.com/zekenaulty/Coppermine/pull/868) at `864c8fa28cc7fc05324123cff44f20c28e291f0f`, tree `f66996c35e30709a6c73850437a1b17476ed9a94`. The intervening commit was `1d9447e80f5a51d7d6f762a1d8be4b18228a93a7` above #866 `e2b3e0839e860f25d41a8c2d4816f0e733c64dc4`. [Live head rechecked](pin.txt) before exposure. #868 merged during the session at `f5471920b0da966e0d1f497399e15f839dfdd786`. [The landed tree](landed.txt) matches the tested head exactly, with #866 as sole parent. The client stayed on the original build. Java 21 offline clean build and package check, Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10, Coppermine 0.41.0, Bridge 1.1.8+drag1, 1280×720 at GUI scale 2. [Build, runtime and open game JAR](build.txt) matched SHA-256 `94bf5708afbff644596e022c9d77d90dc0d91484839bde4c642bd0100717b4de`.

[Lifecycle](lifecycle.txt) records disabled sound, two world-creation timeouts before staging and a shutdown warning about releasing input after all dimensions saved. Close acknowledged release with zero held raw keys. The process exited successfully. All six input sequences returned frames. The stopped-world extract was read privately from this new disposable instance. No save or credentials included.

Run from this directory with Python 3.11 or later. The check uses local records only.

```sh
sha256sum -c --quiet SHA256SUMS
python3 -B verify.py.txt
```

The other Python text files preserve staging, capture and extraction procedures for informed review. They are outside the product and test suites. This observation has no integration or review role.
