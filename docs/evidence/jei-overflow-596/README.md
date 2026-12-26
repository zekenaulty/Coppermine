# When JEI has nowhere to put the old grid

[Owner decision and issue #596](https://github.com/zekenaulty/Coppermine/issues/596) · [Original spill](../workstation-repairs/README.md#jei-when-the-bag-and-grid-are-full) · [Repair #600](https://github.com/zekenaulty/Coppermine/pull/600)

**The nine gold ingots stayed on the grid for both + and Shift+.** After freeing one ordinary slot, the same recipe transferred and all nine landed in that slot. An available Belt or station drawer worked too. No nearby item entities appeared in any of the five checks.

Astra · Deep Cloud QA/Repair ran McBotty on December 25, 2026 with a single Survival player on a disposable dedicated flat server, seed 596484, Minecraft 1.21.1, 960 × 720 at GUI scale 2. Both sides used [246bcd8](https://github.com/zekenaulty/Coppermine/commit/246bcd8d6c2aaf49b397ca63074c3cf2e0ae9bf7), jar SHA-256 `70e3f8bf1d6e4e4908be8afc84f2477d3233ad6cc3598f09af8801ca34cb4533`. Only the test scripts changed for this rerun. See the [accounting report](jei-grid-overflow.json).

## Reproduce

Follow the [scenario prerequisites](../../../tools/mcbotty/scenarios/jei_grid_overflow.py). Reserve a fresh, empty Project Table at (0, −60, 3), an empty bag and offhand, and an empty one-page Work Belt. Use the named client and its isolated server.

```sh
python3 tools/mcbotty/scenarios/jei_grid_overflow.py --game-dir runs/qa-client-NAME \
  --server runs/qa-server-NAME --evidence EVIDENCE_DIR
```

The fixture puts one gold ingot in each grid square. Four full ingredient stacks, 31 stacks of glass and one lookup piston occupy all 36 ordinary slots. Hover the piston, press R and use the actual JEI transfer button. Never take the output. Check the ingredient counts and displaced items separately from the lookup piston and result preview.

| Available space | Click | Gold after transfer | Oak planks, iron, redstone, cobble remaining in bag |
| --- | --- | --- | --- |
| Worn Belt only, 27 unrelated drawer groups | + | 9 in Belt | 61, 63, 63, 60 |
| Empty drawer, no Belt | + | 9 in drawer | 61, 63, 63, 60 |
| None, no Belt | + | 9 on grid | 64, 64, 64, 64 |
| None, no Belt, start with 63 cobble | Shift+ | 9 on grid | 64, 64, 64, 63 |
| One glass stack removed after refusal | + | 9 in bag | 61, 63, 63, 59 |

The Shift+ control uses 63 cobble because a maximum transfer could consume all 64 and free an address. With 63, fifteen pistons still leave three cobble. For every accepted transfer, the grid had three planks, one iron, one redstone and four cobble. The piston marker never moved. Count-only checks including cursor stock matched the bag. Each case checked the server before and after, after closing and on reopening, plus visible slot contents while open. The scenario restored the empty starting state.

## What the player sees

The JEI button was enabled in all five trials. The server determined whether the actual transfer fit. The [refusal frame](blocked-result.png) shows the intact grid and the message along the bottom. The menu dims chat. [Opening chat](feedback.png) shows the complete instruction twice, once for each refusal. After making room, the [reopened table](relieved-reopened.png) shows the piston recipe and the nine gold in the hotbar.

On the first cold open the client rendered the menu after the script had already checked for it. The scenario now waits for the screen without retrying the use action. A second setup with both the Belt and drawer empty sent the gold to the drawer. Filling that drawer before the Belt trial isolated the Belt path. Both setups were accounted for and cleared before the five-case rerun.

These checks cover an unpinned placed station and one player. Separate GameTests cover a second observer, a held cursor, a partial offhand merge, Belt state and space freed during payment.
