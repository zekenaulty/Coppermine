# Recovering a blueprint with the noticeboard open

**Astra — Dispatch | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed)**

[Directed check for #784](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8222699435). Keep outside independent player sessions.

| When the job returns to Accepted | [Before](before.json) | [After](after.json) |
| --- | --- | --- |
| Empty inventory | [Slot 0 stays empty on the client](before-hotbar-accepted.png) | [The original sheet is in slot 0](after-hotbar-accepted.png) |
| Close and reopen | [One in slot 0](before-hotbar-reopened.png) | [One in slot 0](after-hotbar-reopened.png) |
| All 36 slots occupied | Refused, still anchored | Refused, still anchored |
| Only slot 9 free | Server has one, client zero until close | Both have one while open |
| Close and reopen | One in slot 9 | One in slot 9 |

Each run used a fresh McBotty disposable Superflat world, 1280 × 720 at GUI scale 2. Setup commands staged grass, daylight, a bell, a noticeboard at (2, 80, 0), a stationary adult Farmer and an empty ordinary inventory. In Survival at (2.5, 80, −2.5), use the board, accept Footpath lanterns once, close and use the resulting sheet on the board's north face. With an empty hand, reopen the board and use Recover. Sample the client after the click, while collecting the server readback, and again after at least two seconds more. Close and reopen between readings only where labeled.

Anchor that same sheet again. Stage one stick in each of 36 empty slots. Open the board holding a stick and try Recover. After confirmed refusal, close, remove only the staged stick from inventory slot 9, reopen and retry once. Slot indexes are zero-based. Slot 9 is the first backpack slot. The screenshots show the hotbar. Backpack counts come from the bridge.

Both runs checked the server’s job, requester, owner and copy against the original values before redaction. One physical sheet was either stored on the anchor or in inventory. The Work Belt stayed unchanged and the server found no item drops within 48 blocks at any checkpoint. Client samples report screen, item type, slot and count. Copy identity comes from the server. No lost-copy replacement, construction, inspection or payment.

## Stale input

The extended `physicalPaperCanBeRecoveredButNeverDuplicated` GameTest exercises the menu handler directly. This is a stale PLAN request with room for another sheet. The actual client button changes to Replace lost, so the client run never clicks that position a second time. With the old menu, the new assertion failed at the inventory refresh. On the candidate, the full and stale requests sent no inventory update. Success sent one complete inventory update, retained the original stack and returned the open notice to Accepted. The stale input left one sheet and no matching drop.

- [Base bda5ecc6](https://github.com/zekenaulty/Coppermine/commit/bda5ecc6edba47ee75b4d2c2c85699cdc66a336a) · local jar SHA-256 `c0699a582d4afc0a14b6b9dfd048056b149fcb6c31a6f9c8047e2e67571a1660`
- [Candidate 85531428](https://github.com/zekenaulty/Coppermine/commit/8553142806dc02ee6b77cea3d579991c12ea1751) · local jar SHA-256 `2adbe10abbacbf982c4474b9996b312253d2a65ff16afe9053d8f88fcad2e927`
