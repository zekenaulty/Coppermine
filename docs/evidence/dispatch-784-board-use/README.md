# Reading the board with an accepted blueprint

**Astra — Dispatch | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed)**

[Directed engineering check for #784](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8221130060). Keep outside independent player sessions.

**Select an empty hotbar slot to read the board.** In this setup the same use with the sheet selected anchored the blueprint at the noticeboard.

[Earlier tooltip](tip-before.png) · [New tooltip on the recovered commission](tooltip.png) · [Client and server samples, frame actions and checksums](checks.json)

## One Survival job

A fresh, disposable Superflat world in McBotty. Staged a grass platform, bell, board and stationary adult Farmer. In Survival, facing south at (2.5, 80, −2.5), use the north face of the board at (2, 80, 0). Accept Footpath lanterns through the ordinary board button once. Close the screen. The unanchored job and sheet in hotbar slot 1 shared the same copy ID.

| Input | Menu and feedback | Server and client |
| --- | --- | --- |
| Switch from the sheet to empty slot 9. Use once. | [Accepted opens](empty.png). | Same job, copy and sheet in slot 1. No anchor. |
| Close, select slot 1 and use the same face once. | [Plan anchored](held.png). Board stays closed. | The pending job moved to ActiveProject. Its anchor is one block above the board, so the ground corner is the board itself. The project holds the ticket and one original sheet. Neither side shows a loose sheet. |
| Select empty slot 9, open the board and click [Recover](recover.png) once. | [Accepted returns](recovered.png) with the recovery message. | Server restored the original pending job and one sheet in slot 1. The open client still reported zero sheets on a later read. |
| [Close the board](closed.png). | The sheet is visible again. | Both sides report one. The server inventory and commission record exactly match the post-acceptance samples. |
| Reload this disposable world with the tooltip change. Hover over the sheet, select it, switch to slot 9 and use the same face. | [Accepted opens](after-empty.png). | Same owner, requester, copy and one sheet. No anchor. |

Server copy IDs were compared before redaction. McBotty reports client item type, slot and count. The original sheet was never dropped, replaced or duplicated. No blueprint in the Work Belt or nearby drops. No structure built, inspection, payment or changes to client synchronization.

## Wording and scope

The line fits without wrapping or clipping in the Work Belt screen at 1280 × 720, GUI scale 2. A [personal-title display sample](personal-sample.png) used the same item with a staged title in a second disposable world. It had no issued ticket and was never placed. A separate [isolated test](isolated-probe.java.txt) called the actual print and hover methods for both commission and personal sheets. It verified both titles, all three lines, item count and matching ticket IDs. No assertion or fixture added to production.

Minecraft 1.21.1, Java 21, local Coppermine 0.41.0 release jars. The first digest in checks.json is [#856](https://github.com/zekenaulty/Coppermine/commit/c4c788c020b8b33ec614a48d6ed951b4eb59b70d). The second is [candidate 948421c2](https://github.com/zekenaulty/Coppermine/commit/948421c251437b05449dd12dde3d653db6f66095). This checks the instruction and existing interaction priority. Human discoverability remains untested.
