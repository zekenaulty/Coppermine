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
- **A cell shows the wrong count while a stack is carried.** The carried stack is drawn at the mouse, over the cell just clicked, and hides that cell's own number. Move the mouse to an empty cell before the frame.
  - *Found in:* #484 (`belt_two_players.py`), where it looked like a stale count.
- **`join_server` waits ten minutes.** A client already in the world counts as joined only with no screen open. Close its screen first.
  - *Found in:* #484.
- **Create machines vanish, turn black or lose parts after a long teleport.** On software graphics, Flywheel's default `flywheel:indirect` backend can fail to draw them. Confirm with `/data get block`, then run `/flywheel backend flywheel:instancing` before taking frames.
  - *Found in:* #299 (`wheel_preview.py`), with large water wheels.
  - *Recheck:* after a Flywheel, Create or Mesa update.

## JEI and Coppermine's keys

- **R over a slot sorts instead of opening JEI.** Until #519 (`6499ccc0`), Coppermine's Sort hovered key was bound to R. `SortShortcut` took R over a slot in every container screen except the creative inventory, the Work Belt screen included, so JEI only got R over its own item list. Sort hovered is now unbound by default: R and U over a slot reach JEI, and Inventory Tweaks' middle-click sorts.
  - A client folder whose `options.txt` was written before #519 can still bind it to R. Prepare the folder again, or run `tools/mcbotty/scenarios/server_profile_jei.py --phase unbind` while the client is stopped.
  - *Found in:* #500, for #390 and #399. Fixed for #389.
  - *Recheck:* `key_key.coppermine.sort_hovered` in `coppermine/overrides/config/defaultoptions/keybindings.txt`.
- **JEI search.** On the [tested patched bridge](../../../../docs/evidence/player-controls-401/README.md#observations), a patched press inside the visible inventory search field followed by `text stick` displayed the word and filtered the list. Verify both in a frame after a bridge or game update. This check covers that input path only. Ctrl+F alone, stock clicks and other modded fields need their own evidence.
- **Shift-click doesn't put an item in a belt's supplies.** On every belt screen, with or without a workbench, plain Shift-click moves stacks between hotbar and backpack (#132, #571). Ctrl+Shift-click stores.
- **Station panels aren't centred.** The side rail shifts them, so measure slots from a visible widget. Hidden widgets can share its label: the lower Belt tab has its own "‹".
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

- **A long command does nothing from chat.** Chat stops at 256 characters, which a Work Belt's copied components easily pass. Write the command into a datapack function in the save and run the function, as `belt_store_cases.py` does.
  - *Found in:* #517, for #482.
- **`item replace` refuses the Work Belt.** The belt is worn in a Curios slot, not the chest slot. Use `curios replace belt 0 @s with <id>[components]`, with the components read from `data get`, and `with minecraft:air` to take it off.
  - *Found in:* #517, for #482.
- **A renamed stack can't be found by name.** The bridge reports items without their custom names. Track such a stack by its slot.
  - *Found in:* #517, for #482.

- **A click after `tp ... facing X Y Z` misses the block.** `facing` measures the angle from the feet, so the crosshair passes above anything close. Give the yaw and pitch from eye height, or use `aim` in `wand_modes.py`.
  - *Found in:* #905 (`quest_actions.py`), placing a Millstone two blocks away.
- **An "old" client shows the new quest text.** Quest bundles are config files that `prepare` copies from this checkout, not part of the jar. For a before run, put the old revision's `coppermine/overrides/config/ftbquests` in the disposable client's `config` at the title screen, then open the world.
  - *Found in:* #905.

## Builds

- **`coppermine_client.py build HEAD` built an older commit.** Once, a short name resolved to a stale HEAD in the build tree. Pass the full 40-character SHA, and check the digest in the build output.
  - *Found in:* the #517 runs.

## Accounting in scenarios

- **A shared refinery opens empty despite a successful data command.** Seed a bare placed Advanced Refinery under `CopperlineRefiner.SharedTable`. A top-level `SharedTable` can disappear on load. Read the saved grid and drawer back and compare both menus before clicking. Count `Quantity` once and ignore the one-item `Type` key.
  - *Found in:* #484 (`refinery_two_players.py`). Recheck `AdvancedRefineryEntity.write` and the module format after a save change.
- **A held stack disappears from the bag.** Pause both inputs and calibrate with a known stack. In this Workbench, subtract ordinary player inventory from count-only `clear PLAYER ITEM 0` for each cursor. Check ground items and both player views after reconnect. Other menus can include personal crafting cells. See [multiplayer accounting](../../../learning/records/multiplayer-cursor-accounting.json).
  - *Found in:* #484, using one plain marker. Recheck if the menu, player inventory or commands change.
- **Two overlapping clicks do not measure latency.** Measure each input request separately. For a delay test, connect both clients through `click_latency.Relay`, enable the delay after login, and record the added time in each direction. Compare against the same scenario without the relay. The server can still execute the clicks sequentially.
  - *Recheck:* when the bridge, transport or test topology changes.

- **A Builder's Wand line uses fewer blocks than it placed.** Each placement adds to the Building reserve. A payout returns blocks, gives +1 XP and shows "Builder's reserve" on the action bar. Count the refund and the XP before calling a shortfall a bug.
  - *Found in:* #500, for #222.
  - *Recheck:* `BuilderSkill.reserve` in the source.

## Servers and clean-up

- **An unrelated player appears in a block read.** Serialize RCON sampling across the entire server, including join helpers running in separate processes. Keep client mouse input concurrent. Require the reply to identify the requested target, then repeat an ambiguous sample with other readers idle.
  - *Found in:* [#232 and #484](../../../../docs/evidence/workstation-repairs/README.md). A second connection's player data appeared before a conduit record. An isolated repeat matched all 47 original records.
  - *Recheck:* if the server or RCON response handling changes.

- **Two clients can't join an Open to LAN world.** The integrated server checks each player with Mojang's session server, and development clients have no account. Use the loopback QA server from the [README](../../../../tools/mcbotty/README.md#two-players).
  - *Found in:* #503.
- **An rtp cooldown fires right after a restart.** A killed server rolls the world clock back to its last save, so a cooldown stamped later appears to be in the future. Stop the server cleanly through RCON where you can.
  - *Found in:* #503.
- **`jcmd -l` can't tell this checkout's QA servers apart.** Every QA server started from one checkout launches with the same `serverRunProgramArgs.txt`. Read each process's `user.dir`, which is its server folder, from `jcmd PID VM.system_properties`, as `server_memory.py` does, or find the process that holds the folder's ports with `rcon.server_process`.
  - *Found in:* #522, from Codex's review.
- **`jcmd PID VM.log output=...` fails with a quote error.** On Windows, an absolute path with a drive colon is misparsed ("Output name has opening quote but is missing a terminating quote"). Give a plain file name, which lands in the JVM's working directory (the server folder), and copy it out from there.
  - *Found in:* #522.
- **`git status` lists quest files after a run.** A client launch re-stages the quest files with LF endings. Commit your own changes first, then restore:

  ```bash
  git checkout -- coppermine/overrides coppermine/src/testmod/resources/fixtures/coppermine/quest_lessons.json docs/quest-rewards.md
  ```

  Never commit those rewrites.
  - *Found in:* every McBotty launch since #462.
- **A server stopped while chunks are generating could spin forever on builds before #560's fix.** Its thread loops in `ChunkMap.processUnloads` after "Saving worlds". On such a build, wait about 20 seconds after a Wilds search before `stop`. On any build, give the wait for the exit a limit.
  - *Found in:* #263 and #300.
- **Chat reading stops at midnight.** The client starts a new `latest.log`, so `chat_since` loses its place. Read `logs/<date>-N.log.gz` for the rest.
  - *Found in:* #300, on a run across 00:00 UTC.
- **Two clients and a server nearly fill 16 GB.** Building at the same time got a client killed, which stalled the server for 60 seconds. Build first, start fresh clients, and check `dmesg` for an out-of-memory kill before blaming the mod.
  - *Found in:* #560.
- **In Wilds terrain, two clients and a server don't fit in 16 GB at all.** Run each player's part with only that client open (`home_move.py` splits its phases that way).
  - *Found in:* #285.
- **RCON `tp` moves a player within the overworld**, wherever they stand. Use `execute in coppermine:wilds run tp …`; otherwise the player lands over the Hub's void.
  - *Found in:* #285.
- **`tp … facing x y z` aims from the feet**, but the client looks from the eyes, 1.62 higher. Subtract that from the target's height, or a click meant for a chest passes over it.
  - *Found in:* #285.
- **JourneyMap's first J press in a fresh client opens its "What's New" page**, not the map. Press it once and close it before taking map frames. Light a tunnel before judging its map: unlit caves are drawn black.
  - *Found in:* #394.
