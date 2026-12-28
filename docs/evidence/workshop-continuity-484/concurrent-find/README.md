# [#484](https://github.com/zekenaulty/Coppermine/issues/484) · A second player changes the results while Find has focus

[Assignment](https://github.com/zekenaulty/Coppermine/issues/723#issuecomment-8144822169) · [Claim](https://github.com/zekenaulty/Coppermine/issues/484#issuecomment-8144871880) · [Replay](pair.py) · [Recorded observations](records) · [Check](verify.py) · [Stopped save](records/stopped.json)

**The search kept focus and the selected text while the other player changed stock.** The new result appeared beside the last one on page 2/2. Its empty cell remained after removal and gave nothing on click. The next withdrawal picked up the original six Red28 items. Both players reopened the same placed table and the server saved the expected amounts.

This informed check continues the [two-page Find comparison](../find/README.md), where the player's own click immediately blurred the field. Here two Survival players used the same placed Project Table at (6, −60, 3). A kept Find open while B changed the unfiltered drawer on its second page. The held belt stayed in A's hotbar and B wore an empty starter belt.

## Two pages with a partial selection

A hovered the upper drawer, pressed Ctrl+F and typed `red`. Ctrl+F, Right and Shift+Left selected the last letter. Enter moved to the second filtered page. B's left clicks lifted five **Red29** from the first hotbar slot and put them in the second cell of the second physical page, then reversed that move.

| State | A's filtered view | B and the table |
| --- | --- | --- |
| [02](records/a-02-focused.png) | 28 hits, final `d` highlighted, page 2/2. Six Red28 in cell one | Physical slot 53, menu index 108 |
| [04](records/a-04-added.png) | 29 hits. Six Red28 still first, five Red29 second. Same focus, selection and page | [B sees Red29 before Red28](records/b-04-added.png). Its physical slot is 28, menu index 83 |
| [06](records/a-06-empty.png) | 28 hits. Second cell empty. Same focus, selection and page | Five back in B's hotbar |
| [07](records/07-miss.json)–[09](records/a-09-park.png) | A left-clicked the empty cell. Focus cleared and the cursor stayed empty. Clicking cell one lifted exactly six Red28. After stowing, 27 hits and two empty cells on 2/2 | B stayed open on physical page two and saw both cells empty |
| [10](records/a-10-reopen.png) | A closed and reopened. `red` returned unfocused, 27 occupied cells, no page arrows | B's menu stayed open. Same table and stock |

The new match had an earlier physical position. It did not displace the original result. [ItemFilters.settle](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/main/java/dev/zythis/coppermine/ItemFilters.java#L372-L396) keeps previously shown positions. The [periodic refresh](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/main/java/dev/zythis/coppermine/client/ProjectTableScreen.java#L242-L267) counts hits separately from those positions. Cell indices and screen coordinates are recorded independently.

## One result with a full selection, then none selected

1. A replaced the query with `red29` and pressed Ctrl+F over the drawer. [No hits](records/a-11-none.png) and zero active result cells. B placed the same five in slot 28. [One hit](records/a-12-single.png) showed all five. B retrieved them. [No hits](records/a-13-none.png) now showed **one empty cell**. Find retained focus and the full text highlight during both changes. No page arrows appeared.
2. [A clicked the empty cell](records/14-miss.json). Nothing moved. Ctrl+F and Right left the caret without a selection and rebuilt the empty result with no active cell. [B placed the five again](records/a-16-again.png). A still had focus, no highlight and one result. A clicked the stack and [withdrew exactly five Red29](records/17-real.json) into the third hotbar slot.
3. **Same session** · Both closed and reopened. [A's new menu](records/a-19-new.png) remembered `red29` unfocused, with no hits or retained empty result. B opened unfiltered and advanced to the second physical page again.
4. **New connection** · B left. A logged out and back in, then opened the placed table alone. [Find was closed on page one](records/rejoin-a.png). The hotbar still held both named stacks. No second player joined for this control.

## Counts and reproducibility

Run `python3 -B verify.py` here. The checker reconciles 19 paired states, the solo rejoin, both player saves and the table. Its inputs include server groups, both live cursor counts checked against recovery attachments, inventory slots, nearby drops and each client's active drawer cells, page arrows and focus. Query text, hit labels and highlight come from the unedited frames. The tooltips in some frames cover part of the crafting grid. The query and drawer remain visible.

* The table went from 33 Red sand and three gold to 27 Red sand and three gold. A received six Red28 and five Red29 in slots 1 and 2. B started with five Red29, ended with none, and retained the same empty starter belt. Live slot 94 mirrors that worn belt. The final save has it only in Curios. No grid items, recovery stack or observed drops remained.
* A's held belt stayed at 35 Ore sand and five gold. Every observation checked its full named stock against [the original fixture](../find/check.py) before omitting the repeated stock from the JSON. The stopped save includes it. Totals are **73 sand and eight gold**, including the held belt.
* [Same QA build and settings](../find/README.md#coverage-and-verification), directly connected to the stopped and relaunched `f250s` pair. Dedicated loopback on flat seed 484. The client and server jars and B's additional client all used SHA-256 `5c51af12f16b7b186615b9704003cd7049649213acb80093075ba37584577baf`. Two independent private displays, profiles, run trees and bridge ports. Both clients used 1280 × 800 at scale 3 with 40 and 30 FPS caps respectively.
* For live repetition, start from the first run's final stock, one returned QA_Conductor and one fresh QA_CopperPeer with the normal empty starter belt. Prepare B as McBotty `c484b` on a separate loopback bridge. Set `PC` to the marked B client directory, `C` and `S` as before, a new `OUT` and include `../find`, McBotty and its scenarios on `PYTHONPATH`. Join both in Survival and run `python3 -B pair.py`. It replaces B's disposable inventory and aims the players. After setup only ordinary menu actions move stock. The replay collects the interactive steps in order. Disconnect A after the last close and verify zero online, clean shutdown, released lock and all three launcher exits. Run `python3 -B stopped.py > "$OUT/stopped.json"` then `python3 -B verify.py "$OUT"`.

The two clients paused long enough to observe each change. This does not test a stale packet racing a replacement, an unseen add/remove between refreshes, or a disconnect while carrying. The [dropped remainder](../held/README.md) remains a separate limitation. No new blind verdict, binding, gesture or page policy.
