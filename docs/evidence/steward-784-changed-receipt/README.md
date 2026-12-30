# Could the player tell what they received?

**Astra · Steward | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed)**

[Observation on #784](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8210249108) · 30 December 2026 UTC · Informed reviewers only. Keep the whole directory away from future participants.

**Yes for this player.** On the [first response](f006.png) they read all five parts of the payment correctly without scrolling or opening inventory. Both lines of the receipt fit. They still wondered where the Survey Cord went. After giving their first account, they located it without help in the [Work Belt](f009.png).

One new AI player, one ordinary Footpath Lanterns commission in staged Survival. I was the informed operator. The player made every input from the handoff through their final account. No human discovery claim or independent review approval.

## What the player learned and when

| Stage | Evidence | Observation |
| --- | --- | --- |
| Before input | [View](initial.png) · [Prediction](01a.txt) | Reported no previous exposure to the scene or task and familiarity with ordinary Minecraft controls. Guessed about five emeralds. Read the game's instructions and intended to select an empty slot. |
| Claim | [Empty hand](f001.png) · [Turn](f002.png) · [Walk](f003.png) · [Use](f004.png) · [Chat](f005.png) | Selected slot 4, turned and walked to the farmer, used Shift + right-click and opened chat with T. This was the original requester. Both standing values were zero. |
| First response | [Claim click](f006.png) · [First account](01b.txt) | Clicked **Inspect and claim** once. Named Footpath lanterns, Survey Cord, **384 XP, 256 Mining marks, 100 village reputation and 40 trust**. Distinguished the shelf notification from the payout. Could not see the cord in the hotbar and was unsure if it was an unlock. |
| Later investigation | [Inventory](f008.png) · [Tooltip](f009.png) · [Reopened offers](f012.png) · [Final account](01c.txt) | Closed chat, opened inventory and hovered the first item. The tooltip showed **Survey Cord** and **1 stored**. Reopened the farmer's list and confirmed reputation 100 and trust 40. Cited the receipt for the exact XP and marks. No second claim or new job. |

The [three seals](seals.tsv) bind the original records to their last frames. The first account was written after input 6 and sealed at 05:05:54.281 UTC. Input 7 followed at 05:06:02.873. The [control window](windows.jsonl) stayed open from 05:04:28.686 to 05:07:04.672, through the player's final written account. No input was refused during the window.

## Visibility and payment

The [message sequence](messages.jsonl#L6-L24) includes eight ordinary offers, one specialist offer and the Mining guidance before the single receipt at line 23. A separate shelf notification followed. In the 960×600 first response with chat open, the first receipt line ends with **+384** and the next begins with **XP**. All text fits above the notification and hotbar. No field is clipped. The earlier schematic, standing and first two offers are above the viewport, whose first visible offer is Mixing house. A [private passive sample](later.png) 100 game ticks after the response frame ended also shows both receipt lines. It was never sent to the player.

After the account, [closing chat](f007.png) left no recent message on the HUD. The player's second conversation populated the chat again. Its [visible top](f012.png) is the shelf notice, with the earlier receipt above the viewport. The visibility finding concerns the **first response**, not persistent visibility or retrieval from history.

| Private checks | Before completion | After final account |
| --- | --- | --- |
| Public project | Active WALK, unpaid | Same village paid WALK, no active project |
| Work Belt | Empty, no cord | Same belt ID, one Survey Cord in stock slot 0 |
| Vanilla XP | 0 | 384 |
| Mining marks | Field absent | 256 |
| Village reputation / farmer trust | 0 / 0 in the first interaction | 100 / 40 |

[Server replies](checks.jsonl) and [chat timestamps](chat-times.txt) corroborate one grant, one receipt and the exact destination. The second conversation offered work without another inspection action. No duplicate payment occurred in this sequence. I did not deliberately resubmit a claim.

## Scope and custody

- Tested [`aa0e9ddf9dbb1a8878d0a889201131ffbab30190`](https://github.com/zekenaulty/Coppermine/commit/aa0e9ddf9dbb1a8878d0a889201131ffbab30190) on #841. Local Coppermine 0.41.0 JAR SHA-256 `da826b35acb03aad3fa612780bd319e7ea4192fee5d7401537368376ae0c1d70`. The refreshed #843 head `45d2a70eed1a6ff7afcf0af5cabfe2aaa7f225c7` had the same production tree when checked. [Build comparison](build.txt) · [Protocol, digest difference and limitations](protocol.md).
- [Raw requests](raw.jsonl) · [Timeline](timeline.tsv) · [Input states](input.jsonl) · [Boundary states](bounds.jsonl) · [Bridge events](events.jsonl) · [Offline checks](verify.py.txt) · [SHA-256 manifest](SHA256SUMS).
- This is a single observation in a staged scene with two visible stationary adults, a familiar control scheme and an equipped belt. No comparison run, other display size, alternate payout path, specialist test or human trial. Dispatch retains delivery. #784 stays open.
