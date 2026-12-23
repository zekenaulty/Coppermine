# McBotty pitfalls

These came up while scripting McBotty checks for #414 in December 2026. Each entry gives the symptom you would see, what to do instead, where it was found, and what would make it stale. The [McBotty README](../../../../tools/mcbotty/README.md) already covers window size, held modifier keys and JEI's own widgets; this file doesn't repeat them.

Check an entry against current source before relying on it. A bridge or mod update can change any of them.

## Keys and screens

- **`menu: key key.keyboard.escape failed mapping_not_found`.** The bridge's `key` action takes only KeyMapping names, such as `key.inventory`. Send Escape and other raw keys with `raw-key key.keyboard.escape`.
  - *Found in:* #500 (the `compressed_extras`, `kinetic_paste` and `rtp_travel` scenarios).
  - *Recheck:* if the bridge's `key` action starts accepting raw key names.
- **A frame never arrives while the game is paused.** `frame NAME --settle N` waits N game ticks, and a paused singleplayer world doesn't tick. Use `--settle 0` on the pause menu and its option screens.
  - *Found in:* #500, on the Accessibility screen.
- **`text` fails with `no_focused_widget`.** It types into the focused screen widget only. Click the field first. `raw-key` sends key codes without characters, so it can't type text.
  - *Found in:* #500.
- **Option rows can't be found by label.** Accessibility Settings' option rows aren't reported as widgets. Click them by position, then confirm the change in the client's `options.txt` (Show Subtitles is saved as `showSubtitles:true`). See `subtitles_on` in `tools/mcbotty/scenarios/wand_modes.py`.
  - *Found in:* #500.

## JEI and Coppermine's keys

- **R sorts a container instead of opening JEI.** Over any menu slot, R is Coppermine's sort key (`SortShortcut`). JEI only gets R and U while the cursor is over JEI's own item list. Hover there, then press the key. Ctrl+F focuses JEI's search, but the bridge can't type into it.
  - *Found in:* #500, for #390.
  - *Recheck:* `coppermine/src/main/java/dev/zythis/coppermine/client/SortShortcut.java`.
- **JEI won't open from the survival inventory.** The survival inventory is the Work Belt screen, which keeps R for itself. Open JEI with R from the creative inventory, or hover JEI's list in a screen that shows it.
  - *Found in:* #500, for #399.
- **Shift-click doesn't put an item in the belt workbench's drawer.** In the belt workbench, plain Shift-click moves stacks between hotbar and backpack (#132). Ctrl+Shift-click stores into the drawer.
  - *Found in:* #500, for #390.

## World setup

- **A fill or `setblock` silently does nothing, or the crosshair reports grass.** The target chunks weren't loaded. Teleport the player to the scene before building it.
  - Read the crosshair up to four times after a teleport or a game-mode change: the first reading can come before the client has picked a new target. See `aim` in `wand_modes.py`.
  - *Found in:* #500, for #222.
- **A cross-dimension `/clone` fails on unloaded chunks.** It checks loaded chunks in the dimension the command runs in. Force-load the same columns in both dimensions first.
  - *Found in:* #495, for #387.
- **A block lands one off on negative coordinates.** `"%d.5"` is the wrong centre for a negative coordinate: it gives -3.5 for -3, but block -3's centre is at -2.5. Use `floor(x) + 0.5`.
  - *Found in:* the #414 scenarios in #495 and #498.
- **A pending search finishes before the next command arrives.** rtp finishes in about a second, faster than separate bridge commands. Run same-tick pairs from a datapack function written into the save, as `rtp_travel.py` does.
  - *Found in:* #498, for #263.
- **A visitor's right-click does nothing in the Hub.** Claim protection blocks a non-member's hand use there. Script around it, or test outside the claimed columns.
  - *Found in:* #495, for #387.
- **A difficulty change shows no effect.** `/coppermine difficulty set MODE` applies when the world is reopened. Save and quit, reopen, and read the mode back before checking anything.
  - *Found in:* #500, for #399.

## Accounting in scenarios

- **A Builder's Wand line uses fewer blocks than it placed.** Each placement adds to the Building reserve. A payout returns blocks, gives +1 XP and shows "Builder's reserve" on the action bar. Count the refund and the XP before calling a shortfall a bug.
  - *Found in:* #500, for #222.
  - *Recheck:* `BuilderSkill.reserve` in the source.

## Servers and clean-up

- **Two clients can't join an Open to LAN world.** The integrated server checks each player with Mojang's session server, and development clients have no account. Use the loopback QA server from the [README](../../../../tools/mcbotty/README.md#two-players).
  - *Found in:* #503.
- **An rtp cooldown fires right after a restart.** A killed server rolls the world clock back to its last save, so a cooldown stamped later appears to be in the future. Stop the server cleanly through RCON where you can.
  - *Found in:* #503.
- **`git status` lists quest files after a run.** A client launch re-stages the quest files with LF endings. Commit your own changes first, then restore:

  ```bash
  git checkout -- coppermine/overrides coppermine/src/testmod/resources/fixtures/coppermine/quest_lessons.json docs/quest-rewards.md
  ```

  Never commit those rewrites.
  - *Found in:* every McBotty launch since #462.
