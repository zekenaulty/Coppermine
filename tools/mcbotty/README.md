# McBotty

McBotty lets an agent look at Coppermine in a real Minecraft client without taking over anyone's computer (#401, #447). It drives one disposable client through [MineClient Bridge](https://github.com/Campione01/MineClient-Bridge)'s loopback HTTP API, with process-local virtual input, and keeps frames as evidence. Each frame is tied to the action and game tick that produced it.

The first run was a blind before/after test of #454. McBotty identified the fixed build without knowing which was which, and found a bug on the way (#459). See `docs/evidence/worldedit-452-first-corner/`.

## Rules
- **Ask first.** Launching a client on the owner's desktop still needs the owner's OK (AGENTS.md).
- **Disposable folders only.** McBotty runs in `runs/qa-client-<name>`.
  - It never uses `runs/coppermine-client`, where Play Coppermine keeps played worlds, or the shared install.
  - `prepare` deletes only folders that carry its own `.mcbotty-disposable` marker.
- **Virtual input is always on.** `launch` sets `MINECLIENT_BRIDGE_ISOLATED_INPUT=true`, so keys and clicks stay inside the client process. Nothing reaches the real keyboard or mouse, and the window can sit behind other work.
- **Loopback only.** The CLI refuses a bridge host other than loopback.
- **The bridge token stays secret.** The CLI reads it from the game folder for each request and never prints or logs it. Never paste it anywhere.
- **Judge blind.** For before/after claims, write the verdict before opening the label mapping. `blind.py unseal` refuses until a verdict file exists.

## Files
| File | What it is |
|---|---|
| `mcbotty.py` | The bridge CLI. It knows only a game folder and an evidence folder. |
| `ui.py` | Scripted-run helpers: find widgets by label, cycle buttons, create a world. |
| `framediff.py` | Pixel diffs between frames. |
| `blind.py` | Random labels with a sealed mapping. |
| `coppermine_client.py` | The Coppermine glue: build revisions into play jars, and prepare and launch QA clients. |
| `template/` | The QA client's starting `options.txt` and bridge config. |
| `scenarios/` | Scripted checks, one file each. |
| `mcbotty_test.py` | Unit tests, run in CI. |

`mcbotty.py`, `ui.py`, `framediff.py` and `blind.py` contain nothing Coppermine-specific.

## Set up the bridge once
Build MineClient Bridge from reviewed source, pinned at commit `d825eb5` (mod 1.1.8), outside this checkout. Use its own Gradle with JDK 21, and pass the resulting `mineclient-bridge-neoforge-1.21.1-1.1.8.jar` to `prepare`. Don't use prebuilt jars from elsewhere. The source review is on #401.

## A run
From the checkout root, using the pilot names as an example:

```
python tools/mcbotty/coppermine_client.py build <before-rev> <after-rev> --blind .local/mcbotty/run-452
python tools/mcbotty/coppermine_client.py prepare pilot --bridge-jar <bridge jar>
python tools/mcbotty/coppermine_client.py launch pilot <digest from labels.json> --log .local/mcbotty/run-452/A/client.log
python tools/mcbotty/mcbotty.py --game-dir runs/qa-client-pilot --evidence .local/mcbotty/run-452/A wait-ready
python tools/mcbotty/scenarios/worldedit_first_corner.py --game-dir runs/qa-client-pilot --evidence .local/mcbotty/run-452/A
python tools/mcbotty/mcbotty.py --game-dir runs/qa-client-pilot --evidence .local/mcbotty/run-452/A close
```

1. `build` compiles each revision in its own worktree, `.local/mcbotty/build-tree`, and stages each jar for `-PcopperPlay`. It refuses a revision whose `pack.lock.json` or `coppermine/mods.lock.json` differs from this checkout's, because the client takes its base game and other mods from this checkout.
2. `launch` blocks until the client exits, so run it in the background. `--window 1280x720` sets the window size; the default, 854x480, allows GUI scale 2 at most, and scale 3 needs at least 960x720. NeoForge's early loading window decides the size, so `launch` writes it to the client's `config/fml.toml` as well as `options.txt`.
3. Repeat `prepare`, `launch` and the scenario for each label.
4. Compare frames with `framediff.py` and look at them.
5. Write the verdict, then run `blind.py unseal`.
6. Copy the frames you cite into `docs/evidence/<topic>/`. Lossless WebP keeps them small.

Other scenarios:

- `scenarios/storage_finishes.py --world` (#426) makes a Superflat world, places every chest and barrel look in a row, and saves a frame per look, the hotbar items and a labelled `grid.png`.
- `scenarios/worldedit_round_shapes.py` (#397) builds discs, a sphere, an ellipsoid, two cones and the round tower from `docs/worldedit.md` at y 100, then saves top-down, eye-level and tower frames. It clears its own space first, so it can run again in the same world.
- `scenarios/quest_glance_cards.py` (#434) opens the six prototype glance cards in the quest book, open and completed, through `/ftbquests open_book <id>`, and tries Tab, the arrows and Escape. Frame names carry the GUI scale. To capture another scale, change `guiScale` in the client's `options.txt` between launches.
- `scenarios/storage_slots.py` (#392) opens every chest and barrel tier and checks its capacity against the block's own saved items, read back with `/data get`. It also checks Find (Ctrl+F, Enter, a hopper taking a match, inventory hotkeys), the sort key and the Sort button, the chest's and kit's JEI pages, and a block on top. It prints a JSON report as well as saving frames.
- `scenarios/storage_kit_repaint.py` (#426) upgrades placed containers with finished and plain kits, beside a container placed from a finished item. It captures the row before, right after, and after Save and Quit and rejoining, and records the contents and screens.
- `scenarios/wrench_preview.py` (#400) clicks the nine regions of a side, top and bottom face on a furnace, a log and stairs, in Wrench mode and with Ctrl held in Smart mode. It aims each click with an exact yaw and pitch, captures the preview and the result, reads the state with `execute if block`, and checks the preview colour from the frame against what the click did.
- `scenarios/basin_seals.py` (#399) reruns the basin report under a hand-cranked Mechanical Press: seals from balanced and uneven loads, with and without a Ceramic Seal filter, loads arriving at a turning press, and diamonds over a lit Blaze Burner. It drops each stack onto the basin in order, cranks until nothing changes, and reads the basin's saved contents.
- `scenarios/origin_waypoint.py` (#459) makes a world on an old build (`--phase make`), then reopens it on the build under test (`--phase check`). It checks for FTB Chunks' gray dev-mode beam at 0, 65, 0 from #452's camera, then adds a player waypoint at the same spot and follows it through the Waypoint Manager, a Nether trip and a rejoin. Its camera frames keep the HUD on, because FTB Chunks draws no waypoint beams under F1.
- `scenarios/field_manual.py` (#386) opens every copy of the Field Manual in a fresh Hub world, as a survival player: the starter copy, the entrance lectern, `/coppermine guide`, a crafted copy and the crafted copy after rejoining. It saves each copy's first and last page.
- `scenarios/project_find_memory.py` (#390) checks a placed Project Table's Find through Item sides, reopening, right-click clearing and a rejoin. It reads each step's visible drawer items from the screen's slots. It then fits a Work Belt with a table and drawer, stocks it with Ctrl+Shift-click, and repeats Find on the belt's workbench. For the JEI round trip it presses R over JEI's own list: over a menu slot, R is Coppermine's sort key. In the belt view it frames both Find tooltips. It also right-clicks the field with and without a carried stack, and right-clicks a backpack stack to check the ordinary gesture still works.
- `scenarios/hub_no_progress.py` (#387) works in an Expert Hub world as a survival visitor. It inspects the gallery's water wheel, stressometer and millstone, and waits by the Kindled solar exhibit. It then rejoins and reads the progress advancements, which should be unchanged. Next it clones the same rigs outside the Hub's claimed columns and inspects them, and they should count.
- `scenarios/worldedit_corner_cases.py` (#452) covers the rest of the first-corner checks: pos2 first, the `sel pos1`/`pos2` commands, moving a lone corner, `show off`/`on`, a refused region edit with one corner, the completed box, a one-block box and clearing. Then it covers polygon and convex points clicked with the wand, before and after closing.
- `scenarios/compressed_fuel.py` (#379) burns compressed fuel at `/tick rate 100`. It reads each furnace's saved burn time and `coppermine:fuel_reserve` through shift-click, slice boundaries, idling, reopening, a real chunk unload, relighting, and breaking the furnace. It also covers a hopper-fed smoker, a blast furnace, a tier 9 block, plain coal, and a non-fuel block in a hopper.
- `scenarios/equipment_change.py` (#379) pays for Omni-Tool repairs and an investment with copper blocks, ingots and a Compressed Copper Block at the Equipment bench, and repairs in a crafting table. It counts the change, checks the bench holds a repair when the inventory is full at the quote or fills after it, and reads items on the ground.
- `scenarios/kinetic_paste.py` (#299) founds a Wilds home through the Hub gate and clones the Hub's water-wheel rig into it. It copies and pastes the rig with the WorldEdit wand, then compares the two networks' IDs, sources and capacity with `/data get` and Engineer's Goggles. It drains the original to show the copy runs on its own. `--preview` also tries `/coppermine rtp home preview`.
- `scenarios/rtp_travel.py` (#263) runs `/coppermine rtp` in the Hub (refused), then from a home in each of Stone, Sky, Ocean and Wilds. It records time, distance and a safe landing. Then it checks the cooldown, "already searching", cancel, a dimension change and a disconnect. A search finishes in about a second, so the cases that need a pending search run their commands in one tick from a small datapack function written into the save.
- `scenarios/compressed_extras.py` (#379) covers the rest of #414's client lines for compressed stock: nugget repairs that never invest, the same price from loose ingots and from a compressed block, a shift-clicked tier-2 batch with its change, and a queued fuel waiting behind the compressed reserve.
- `scenarios/wand_modes.py` (#222) follows #414's two Builder's Wand lines. It chooses Stone Bricks, cycles the modes by Shift-use (and by crouch-scroll with `--scroll`), and places Lines and Columns from every face it names. Each click is aimed at one face, checked against the crosshair, and framed before and after. It records the bricks used, Building marks and the wand's work. It then reaches Grade II with a frame for the chime's subtitle, builds in creative, repairs on an anvil, and checks two wands across a relog. Subtitles are turned on once through Accessibility Settings, whose option rows are not reported as widgets.
- `scenarios/seal_hint.py` (#399) frames the Ceramic Seal's tooltip and JEI pages, Compacting and Information, in each difficulty mode. Between modes it switches with `/coppermine difficulty set` and reopens the world. JEI's R key works from the creative inventory; the survival Work Belt screen keeps R for itself.

Useful CLI commands while writing a scenario:
- `widgets` lists the open screen's buttons with their positions.
- `state` gives the player, the crosshair target and the world tick.
- `frame NAME --settle N` waits N game ticks, then captures.

Each action is appended to `actions.jsonl` in the evidence folder.

## Known limits
- **Window size is set at launch.** The window opens at 854×480 (GUI 427×240 at scale 2) unless `launch --window` asks for another size, and it stays that size for the run. Compare frames only between runs at the same size.
- **One client at a time.** Every client takes the bridge port from `template/config/mineclient-bridge.json`.
- **No world snapshots yet.** A run starts from a fresh world. Restoring saved test worlds belongs to #446.
- **Possible gaps in screen coverage.** Screens without widget labels may need positions from `widgets`. Text the bridge does not expose has to be read from frames.
- **Held keys and modifiers.** The bridge reads keys from its own virtual key table, so `raw-key KEY down` and `up` hold a key the way `Screen.hasControlDown()` and JEI's key modifiers see it. Keys posted to the window by the operating system are ignored while input isolation is on.
- **JEI's own widgets.** JEI acts on mouse release and reads the cursor from the mouse handler, so a `mouse click` does not switch its tabs: use its keys, such as Shift+Page Down for the next category. `text` does not reach JEI's search box, and `mouse scroll` does not scroll its information text. Read long text from the lang file.
- **R over a slot is the sort key.** In container screens it sorts. Look up JEI recipes from the creative hotbar, which the sort key leaves alone.

## Where it could go
For now, McBotty is a tool inside Coppermine. Later it could become a complete project of its own:
- its own repository;
- possibly its own small client mod in place of MineClient Bridge;
- the environment management from #446: pinned instances, world snapshots and restores;
- move receipts tied to server state (#402);
- a library of scenarios that runs per PR.

Keeping the core free of Coppermine code keeps that move cheap.
