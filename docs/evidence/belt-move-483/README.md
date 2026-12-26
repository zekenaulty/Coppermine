# Moving the main inventory into a worn Work Belt (#483)

McBotty pressed **To Belt** in a disposable singleplayer Superflat world, seed 483, with a survival player and JEI 19.76.1.484. The [scenario](../../../tools/mcbotty/scenarios/belt_move_inventory.py) used the release JAR from `2ac4ca83392c` on NeoForge 21.1.268. Its SHA-256 was `cf7eb2a65a6b2e287679dc6d252ee398fd7ec9554ba2fc2a99403fc71314806a`.

## Placement recommendation

Keep **To Belt** on the Inventory row beside Sort. It uses the paging area only while the main inventory is visible. The player sees the source directly below the action. **+ Belt** stays by the cursor controls. I would leave the action unbound. The compact tooltip temporarily covers part of the bag and JEI. Moving the pointer away reveals both, and no persistent panel competes with those slots.

Open the [annotated comparison](placement.html) locally beside the captures to toggle the callouts. On GitHub, compare the marked locations in these originals.

| Regular inventory · GUI 2 | Placed table · compact GUI 2 | Partial result · GUI 3 |
| --- | --- | --- |
| ![To Belt between the belt label and Sort](first-page-hover.webp) | ![Table and separate worn belt](station-hover.webp) | ![Partial notice, spare belt and separate cursor action](scale3-compact-after.webp) |
| The upper supplies belong to the worn belt. The bottom glass row is excluded. | The upper supplies belong to the table. The belt in Curios on the right is still the destination. | The notice clears the header. The spare stays in the fifth slot and + Belt stays at lower right. |

## Regular layout

At 1280 × 720 and GUI scale 2, the [disabled control](no-belt-hover.webp) explained how to equip a belt. With a two-page belt equipped, [carrying a stack](carrying-hover.webp) disabled **To Belt** and enabled **+ Belt**. Clicking the disabled button and returning the cobblestone restored all 27 source stacks.

[The tooltip](first-page-hover.webp) describes the 27 main slots. [One press](first-page-after.webp) filled page one with 26 single items and 44 oak logs. All nine hotbar stacks of glass, sizes 1 through 9, stayed in place with slot 7 selected. The player kept all four iron armor pieces and 11 offhand torches. The main inventory, belt supplies and hotbar totaled 115 items both times.

## Compact layout

The window shrank to 854 × 480 at GUI scale 2, giving a 427 × 240 layout. [The same control](filtered-hover.webp) remained between the belt caption and Sort with JEI visible. The Building filter hid the existing oak logs. The next batch contained 10 ordinary oak logs, four named Keepsake and seven birch logs.

One press raised the hidden oak stack from 44 to 54. The new stacks went to the first two cells on page two. A second press with an empty bag left the total at 136. After clearing the filter and turning the page, [the tooltip showed four Keepsake logs](page-two-keepsake.webp). The bridge reports item IDs and counts but omits custom names, so the tooltip verifies that distinction.

## Placed Project Table

[The player brought six birch logs and a spare belt](station-hover.webp) to a table with three stone in its grid. [Only the birch logs moved](station-after.webp). The spare belt stayed in the same slot, the station drawer stayed empty, and the grid and stone button preview remained visible. Opening the worn belt showed 13 birch logs. The main inventory, belt supplies and hotbar now totaled 143 after adding the six logs and spare belt.

The player saved, quit and reopened the same world. [The scale 2 readings](scale2.json) show the same 143 items, both belt pages, all equipment checked above, the spare belt and the table grid. A server command found no loose items within eight blocks.

## GUI scale 3

For a shorter second check, the player restored 1280 × 720 and changed GUI Scale in Video Settings to 3. The resulting 427 × 240 layout matched the compact layout at scale 2. With the spare belt still in place, five more birch logs went into the last main slot. [The tooltip](scale3-compact-hover.webp) fit alongside JEI. [The partial transfer notice](scale3-compact-after.webp) explained why an item remained. The [scale 3 readings](scale3.json) show the birch count rising from 13 to 18 and the spare belt staying put, with 148 items on each side of the transfer.

[Frame metadata](frames.json) links each lossless WebP to its McBotty capture and game ticks. The pointer moved to the top left after a press, which can also show a JEI tooltip there.

## How to repeat the check

Start a McBotty client with the patched MineClient Bridge 1.1.8+drag1 on a dedicated Xvfb display. Use a fresh client folder at 1280 × 720, GUI scale 2. Run from the title screen.

```sh
python3 tools/mcbotty/scenarios/belt_move_inventory.py --game-dir runs/qa-client-fold483 --evidence .local/mcbotty/fold483 --compact-window
```

On this shared cloud host, initial loading exceeded the title wait. Some world creation and reopening clicks returned `minecraft_thread_timeout` while the game continued loading. This run used McBotty interactively to wait for the next screen, retry timed-out reads and resume the scenario checks. The client paused temporarily during other local tests. The scale 2 notices expired before capture. The scale 3 pass used the same scenario's `button` and `check` functions on the reopened world. These checks cover one player on an integrated server.
