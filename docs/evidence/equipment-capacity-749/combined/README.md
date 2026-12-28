# Equipment capacity with the quote guard

[PR #758 at eccab4e8ef398c49cc397c0892e97bafab12b4ce](https://github.com/zekenaulty/Coppermine/commit/eccab4e8ef398c49cc397c0892e97bafab12b4ce) on [#754 main](https://github.com/zekenaulty/Coppermine/commit/be93d8c2b58f1d072c6421e52fbba3b4f5d052db). The tested merge tree is `f6d707e1b7785dd26e4ff28a88671932dee6c5c6`. This directory records a separate run of the [eight original cases](../README.md). No existing world or stock was reused.

Run `python3 -B verify_combined.py` here with Python 3.10+ for the live, client and stopped checks. It imports the original server and saved-stock checks from [the parent verifier](../verify.py). Use `python3 -B test_combined.py` to check that four corruptions of this specific trace are rejected. No game or credentials needed.

## Outcomes

[703 client observations](trace.rows) and [58 server observations](server.rows). Read row numbers within each file. Menu numbers and player time can repeat across restart. The order of initial content packets identifies visits. The observer adds only two callbacks to the previous trace. `status` records the Shift space message returned by the status helper. `send.N` records the screen handing action N to its send helper. These are client code observations. They cannot measure frame visibility, perceived latency or delivery by themselves. The server rows and stopped saves independently check the resulting custody.

| Case | Client rows | Outcome |
| --- | --- | --- |
| Last slot | [66–70](trace.rows#L66-L70) | Ordinary pickup still quotes eight. Shift reports “Make room for change”. There is no purchase request between press and return. Both inputs remain, with the same unpaid piece and two blocks at [stop and rejoin](server.rows#L8-L9). |
| Matching stack | [132–134](trace.rows#L132-L134) | One request. The piece occupies the vacancy and 56 ingots become 57. |
| Two vacancies | [211–213](trace.rows#L211-L213) | One request. One four-step piece and one ingot. |
| Late fill | [303–326](trace.rows#L303-L326) | Shift withheld at revision 4 with the same explanation. Restoring the space allowed one payment at revision 5. The original quote was revision 3. |
| Full | [424–426](trace.rows#L424-L426) | Both quotes unavailable. Shift reports “Make room for 1 stack of change” and sends no purchase. |
| Number key | [507–539](trace.rows#L507-L539) | Vanilla SWAP on an empty hotbar destination. Server state advanced to 9 with the inputs intact. Client preview hidden on full content until the last display marker restored the single quote. |
| Worn | [598–600](trace.rows#L598-L600) | Equipped Apply sent one bulk payment. The same chestplate stayed on the player and one ingot filled the last vacancy. |
| Cursor | [683–685](trace.rows#L683-L685) | One single payment. Same piece on the cursor with one investment, eight ingots to the bag. |

The withheld Shift clicks qualify client behavior. [The separate late-fill GameTest](https://github.com/zekenaulty/Coppermine/blob/eccab4e8ef398c49cc397c0892e97bafab12b4ce/coppermine/src/testmod/java/dev/zythis/coppermine/ToolmakingCapacityGameTests.java#L98-L117) submits the old quote to the server before its next poll, tries it again after room returns, then pays once on the new quote. Vanilla SWAP has its own correction path.

[First stopped save](before.json) matched the unpaid item and both blocks. [Final stopped save](saved.json) accounted for eight distinct original pieces, all denominated change, zero loose entities in the fixture area and zero forced chunks. No observed transfer needed ground pickup.

## Repeating the check

Use the [original procedure](../README.md#reproduction) on the pinned refreshed commit in a new marked disposable export only. Retain Java 21, the same bridge and configuration digests, flat seed 740750, Normal pack, Peaceful difficulty, one non-op Survival player, kit off and a private display. Use [this client mixin](QuotePackets740.java) instead of the old file. All other observer and driver sources are unchanged, including the two stopped-save checks. The resulting instrumented mod SHA-256 was `9190c53e7eaf5581fb2f7893ea63236c8093c9adfae9edcba1383c4879c9176a`. Never include the observer in a shipped build.

Keep private profiles, raw bridge responses, identity markers and credentials local. For offline verification place only the four named receipt files beside this verifier, with the original verifier one directory above. A different packet sequence can require investigation. Keep the recorded evidence unchanged.
