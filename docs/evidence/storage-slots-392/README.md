# #392 chests and barrels in the real client: capacity, Find, Sort and JEI

McBotty opened every chest and barrel tier and checked their screens. The scene is `tools/mcbotty/scenarios/storage_slots.py`, in a Creative Superflat world.

## Builds
- **GUI scale 3.** A build of the #477 branch, whose storage code (`TieredStorage*`, `TieredChestBlock`, `TieredBarrelBlock`, `TieredStorageScreen`, `SortShortcut`) matches main at `d97c2044`. Window 1280×720 (GUI 427×240).
- **GUI scale 2.** `bae7aaa1`, the Ctrl+F fix in this PR. Window 1280×720 (GUI 640×360). The kit's JEI text in `jei-scale2.webp` predates this PR's wording change for the Netherite kit.

## Frames

| File | What it shows |
|---|---|
| `capacity-scale3.webp`, `capacity-scale2.webp` | Each tier with an emerald in its first slot and a diamond in its last, scrolled to the end. |
| `find-scale2.webp` | Find on a Netherite chest with an "Ore Note" in its first and last rows. |
| `sort-and-block-above-scale2.webp` | The sort key, the Sort button, and stone on top of an iron chest and an upright iron barrel. |
| `jei-scale2.webp` | JEI's pages for a Netherite chest and a Netherite Storage Upgrade. |
| `report-scale3.json`, `report-scale2.json` | What the screens and blocks held at each step. |

## Results

| Check | Scale 3 | Scale 2 |
|---|---|---|
| Wood 27, Copper 45, Iron 54, Gold 81, Diamond 108, Netherite 126 slots, chests and barrels alike | pass | pass |
| The last slot keeps its item; an item one slot past the end is dropped on load | pass | pass |
| Six rows show; the wheel scrolls one row at a time to the last ("Rows 9–14 of 14") | pass | pass |
| Ctrl+F moves the keys to Find | fail: JEI's search box took it | pass with the fix |
| Typing E, 1 and Q into Find stays text; no item moves, nothing drops, the screen stays open | pass | pass |
| Matches light up and the scrollbar marks their rows, off-screen rows included | pass | pass |
| Enter jumps to the next match and wraps back to the first | — | pass |
| A hopper takes a match out: its mark goes, nothing else moves | — | pass |
| The sort key (R over a storage slot) and the Sort button merge and order the whole storage | pass (button) | pass (both) |
| Stone on top: the chest stays shut, the upright barrel opens from its side | pass | pass |
| JEI: crafting, Create automation and information pages for the chest and the kit | — | pass |

- **How capacity is read.** The counts come from the block's own saved items, read back with `/data get`, not from the screen. The screen only ever holds six rows.
- **Ctrl+F.** JEI binds Ctrl+F to its own search and sees key presses before the screen does. The storage screen's own Ctrl+F check never ran in the pack. This PR claims Ctrl+F first, as `ProjectTableFindInput` already does for the Project Table.
- **Hotkeys while Find has focus.** With the cursor over the diamonds and Find focused, R, U and D went into the box. JEI opened no recipe page and nothing sorted.
- **Not checked here.** Normal stack limits and the material routes for each tier. The GameTests `everyTierHoldsItsSlotsOnEverySide` (a full stack of 64 into every slot, then refused) and `everyStepCraftsDirectlyOrAsAKitAndNothingElseMatches` cover those.
