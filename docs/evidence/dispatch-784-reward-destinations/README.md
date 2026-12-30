# Commission receipt destinations

Directed disposable QA for #784. Keep outside blind play. [Tested source](https://github.com/zekenaulty/Coppermine/commit/36dc961747c2824e7c2dd97af89d390ccbf1a5b2) · [Counts](counts.json) · [Server readings](server.json) · [Receipt text, selected tests and frame digests](observations.json).

## Setup

Fresh disposable superflat client, 1280 × 720 at GUI scale 2, McBotty virtual input. Staged two villages, stationary adults, emeralds, inventory capacity and structures. In Survival I used resident contact, the board take and start commands, and the normal inspection buttons. The first job's resident was a Farmer. A Mason inspected. The two specialist jobs were separate contracts in different villages. I placed each watch store from its template and replaced the entrance jigsaw with polished andesite. The game checked the builds and paid. No player discovery test.

## Observed

1. [Pending drawer trade](a-pending.png) → [resident](a-ready.png) → [receipt](a-paid.png) → [Trades](a-preserved.png). One Survey Cord went to the equipped starter Work Belt (stock 0 → 1). A staged offhand belt stayed empty. The Mason gained 40 trust, village reputation reached 100 and the player gained 384 XP, 256 Mining marks and the footpath design. No trade was bought. Escape returned all 12 emeralds.
2. [Board](b-ready.png) → [refusal](b-refused.png) → [receipt](b-paid.png). I removed the unused offhand belt and staged equipped stock of one cord and 251 lanterns. All 36 inventory slots were occupied. All readings matched across refusal. I cleared one stack of sticks from slot 10 and clicked Inspect and claim once more on the same open board. Twelve lanterns split into five stored (251 → 256) and seven loose (0 → 7). The first Mason reached 88 trust and job XP, village reputation 253. The watch store design unlocked.
3. [Second pending drawer trade](c-pending.png) → [resident](c-ready.png) → [receipt](c-paid.png) → [Trades](c-preserved.png). I cleared only the remaining sticks and kept the full lantern group equipped. All twelve lanterns went to the backpack (7 → 19). Stock stayed at 256. The second Mason gained 48 trust and job XP, with 153 reputation in the second village. Both specialist claims added 768 XP and 768 Building marks each. Final XP 1,920. Both resident receipts fit without scrolling. In both trades the 12 emeralds and drawer preview remained across the switch, with all emeralds back after close.

## Reading the evidence

- Server samples use Inventory, XpTotal, the commission ledger, Mining and Building marks and, for the specialist, separate equipped slot and resident reads. Count Stock Quantity in slot 94, not the representative stack's count. Missing initial marks mean no earned marks. A missing offers uses field is left as read. The final “Test failed” in each sample is the negative result of checking for any loose item entity within 48 blocks. No nearby drops.
- The server tests replay the identical claim ticket after success and reject the stale refused ticket after space opens. The client used one submission per successful payment. It showed one receipt per job. A world creation timeout resolved by observing entry, with no second click. One overlong villager setup command was refused and shortened before play. A bridge timeout occurred during shutdown after the world saved. The launch exited successfully.
- First local run caught the old exact wording in the conversation test. Updated its expected destination while preserving the order and duplicate checks. All 15 selected GameTests passed at this pin.
