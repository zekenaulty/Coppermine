# McBotty

McBotty lets an agent look at Coppermine in a real Minecraft client without taking over anyone's computer (#401, #447). It drives disposable clients, one or two at a time, through [MineClient Bridge](https://github.com/Campione01/MineClient-Bridge)'s loopback HTTP API, with process-local virtual input, and keeps frames as evidence. Each frame is tied to the action and game tick that produced it.

The first run was a blind before/after test of #454. McBotty identified the fixed build without knowing which was which, and found a bug on the way (#459). See `docs/evidence/worldedit-452-first-corner/`.

## Rules
- Follow the [standard engineering authorization](../../AGENTS.md#standard-engineering-authorization) and the [playtest procedure](../../.agents/skills/copperline-playtest/SKILL.md#safety-first). Running on the owner's desktop still requires separate approval.
- **Disposable folders only.** McBotty runs in `runs/qa-client-<name>`, and its two-player server in `runs/qa-server-<name>`.
  - It never uses `runs/coppermine-client` or `runs/coppermine-server`, where Play Coppermine keeps played worlds, or the shared install.
  - `prepare` and `prepare-server` delete only folders that carry its own `.mcbotty-disposable` marker.
- **Virtual input is always on.** `launch` sets `MINECLIENT_BRIDGE_ISOLATED_INPUT=true`, so keys and clicks stay inside the client process. Nothing reaches the real keyboard or mouse, and the window can sit behind other work.
- **Loopback only.** The CLI refuses a bridge host other than loopback. The QA server is offline-mode, so it listens on 127.0.0.1 only, and `rcon.py` refuses a server that doesn't.
- **Secrets stay secret.** The bridge token (in each client's `config/mineclient-bridge.token`) and the QA server's RCON password (random, in its `server.properties`) are read from their folders for each request and never printed or logged. Never paste them anywhere.
- **No new EULA acceptance.** `prepare-server` copies the operator's already accepted `eula.txt`, as `scripts/check_demo_export.py` does. It never writes `eula=true` itself. If the file is missing, use the operator’s explicit acceptance for this setup to create a local record. With no such acceptance, ask the operator. Never accept on their behalf.
- **Judge blind.** For before/after claims, write the verdict before opening the label mapping. `blind.py unseal` refuses until a verdict file exists.

## Files
| File | What it is |
|---|---|
| `mcbotty.py` | The bridge CLI. It knows only a game folder and an evidence folder. |
| `ui.py` | Scripted-run helpers: find widgets by label, cycle buttons, create a world. |
| `jei.py` | Finds and clicks JEI's own buttons by role and recipe. |
| `framediff.py` | Pixel diffs between frames. |
| `blind.py` | Random labels with a sealed mapping. |
| `rcon.py` | A loopback RCON client for scenarios that read or set up the server's side. |
| `world_files.py` | Reads blocks and block data straight from a saved world's region files. Never writes. |
| `server_memory.py` | Samples a QA server's JVM during a run (heap, GC pauses, working set, TPS) and summarises it by phase. Works on Windows and Linux. |
| `coppermine_client.py` | The Coppermine glue: build revisions into play jars, and prepare and launch QA clients. |
| `template/` | The QA client's starting `options.txt` and bridge config. |
| `scenarios/` | Scripted checks, one file each. |
| [scenario_index.py](scenario_index.py) | [Find a scenario](#find-a-scenario) by filename or first docstring line, offline. |
| `mcbotty_test.py` | Unit tests, run in CI. |

`mcbotty.py`, `ui.py`, `rcon.py`, `framediff.py` and `blind.py` contain nothing Coppermine-specific.

## Set up the bridge once
Build MineClient Bridge from reviewed source, pinned at commit `d825eb5` (mod 1.1.8), outside this checkout. Use its own Gradle with JDK 21, and pass the resulting `mineclient-bridge-neoforge-1.21.1-1.1.8.jar` to `prepare`. Don't use prebuilt jars from elsewhere. The source review is on #401.

Dragging, clicking JEI's buttons and other real presses need our two small patches on top of that commit (#553, #555). In the bridge's own folder, run this before building, and pass `mineclient-bridge-neoforge-1.21.1-1.1.8+drag1.jar` instead:

```
git apply <checkout>/tools/mcbotty/bridge/screen-hold.patch <checkout>/tools/mcbotty/bridge/jei-controls.patch
```

`screen-hold.patch` holds a mouse button through Minecraft's own input. `jei-controls.patch` reports JEI's buttons and the recipes on its screen, and changes nothing. Rebuild a bridge made before December 25, 2026: `jei.categories()` needs the recipe list (#391). Everything else works the same with or without them. A helper that needs a missing patch stops and names it.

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

## Find a scenario

From the checkout root run `python3 tools/mcbotty/scenario_index.py`. It reads the current tree without importing a scenario, connecting to a game or launching one. For blind work, let the fixture operator handle this step and keep the evaluator away from source and prior results until the verdict is sealed.

Read the selected file's opening instructions for arguments and initial state. The index reports stale README paths as errors. It includes new files immediately and flags missing descriptions without blocking a concurrent scenario addition. When documenting a scenario, include its `scenarios/` path, starting conditions, observation and evidence limits here. Run the index with `--strict` to catch undocumented paths too.

| Scenario | Setup and measured result |
|---|---|
| [scenarios/fold_gallery.py](scenarios/fold_gallery.py) · #478 | Use a running disposable superflat server and client with a new evidence directory. Check entry, invitations, protection and return. Pass a second client with `--bravo` for the pair exercise. Follow the script for the two restart phases. |
| [scenarios/fold_gallery_stock.py](scenarios/fold_gallery_stock.py) · #478 | Same setup with `--digest BUILD`. Compare the gallery views against stock, including gravel and the solo hopper or pair case. Use `--phase walk` for the lit exits. The gravel fixture can leave Ada enabled for this QA player. |
| [scenarios/foldroom_hall.py](scenarios/foldroom_hall.py) · #396 | Use the [hall396 disposable pair](../../docs/evidence/foldstone-hall-396/) at the recorded Hall revision. Seat the plate, draw one order and walk the enclosed aisles. |
| [scenarios/foldroom_latch.py](scenarios/foldroom_latch.py) · #396 | Only the [latch396 disposable preview](fixtures/foldlatch/). Two players, cancellation, late save, return, timeout and fresh confirmation. |
| [scenarios/foldroom_map.py](scenarios/foldroom_map.py) · #396 | Only the [map396 disposable pair](fixtures/foldmap/). Check native claim map and player commands against a stand-in, retained flags, ticket restoration on login and final stock. |
| [scenarios/foldroom_nested.py](scenarios/foldroom_nested.py) · #396 | Only the [nest396 loopback fixture](fixtures/foldroom/). Compare FTB reservations and actual ticket withdrawal with parent, child and neighboring hopper balances. |
| [scenarios/foldroom_placement.py](scenarios/foldroom_placement.py) · #396 | New disposable door396 client and loopback server, flat seed 396, player DoorKeeper. Run `place` then relaunch the server and run `reopen` with the same evidence path. Both phases stop the server. Compare the player, barrel, native counts and a deliberately copied fixture. |
| [scenarios/foldroom_service.py](scenarios/foldroom_service.py) · #396 | Fresh hall396 pair. [Lift a full collector](../../docs/evidence/foldstone-service-396/), recover both draws and return through the workshop exit on foot. |
| [scenarios/foldroom_stop.py](scenarios/foldroom_stop.py) · #396 | Use only the [hall396 departure fixture](fixtures/foldstop/). Compare pending pickup and physical pause on fresh servers, then resume each paid order after a cold restart. |
| [scenarios/foldroom_transfer.py](scenarios/foldroom_transfer.py) · #396 | Use only the [transfer396 loopback pair](fixtures/foldtransfer/). Change teams with a pending copper offer, reconnect, suspend the inlet, then check the stopped inventories. |
| [scenarios/foldroom_party.py](scenarios/foldroom_party.py) · #396 | Use the [two-player fixture](fixtures/foldtransfer/#two-player-leadership-trial). Pass leadership back and forth, remove and reinvite the writer, then compare held deliveries and [stopped stock](../../docs/evidence/foldstone-party-396/). |
| [scenarios/foldroom_witness.py](scenarios/foldroom_witness.py) · #396 | Only the [witness396 loopback pair](fixtures/foldwitness/). Cancel one native placement and follow the next through live replacement and a cold restart. |
| [scenarios/foldstone_fitting.py](scenarios/foldstone_fitting.py) · #270 | Start at title in a fresh disposable instance with the bridge patches, 1280×720, GUI scale 2. Check the rinse, JEI transfer, equipment and rejoin. The fixture supplies stock and tools. |
| [scenarios/foldstone_discovery.py](scenarios/foldstone_discovery.py) · #396 | Fresh disposable English title screen, patched isolated bridge, 1280×720 scale 2. Select a book with `--profile`. Inspect search before and after a paid rinse, the opened card, the chat click and the walk back. Use a separate evidence directory per profile. |
| [scenarios/landfall_loft.py](scenarios/landfall_loft.py) · #606 | Walk a prepared Survival client up and down a fresh farmer cottage. See [setup, stat checks and input limits](../../docs/evidence/stairs-606/README.md#survival-client). |
| [scenarios/expert_hub.py](scenarios/expert_hub.py) · #446 | On Linux follow the [two-run procedure](expert_hub.md). Compare fresh Expert admission, Ocean stock and return after restart with two private receipts. [Pilot limits](../../docs/evidence/expert-hub-446/README.md) distinguish phased evidence from unattended replay. |
| [scenarios/incident_basin.py](scenarios/incident_basin.py) · #402 | Start at title with no saves or incidents. Compare recording off and on at a prepared press. Use `--inspect` offline on a synthetic case. Keep all raw incidents private. [Observed counts and limits](../../docs/evidence/incident-basin-402/README.md). |
| [scenarios/quest_live.py](scenarios/quest_live.py) · #434 | Use `--world` for solo or two clients on a fresh flat server. Check [live cards, stock and plan notices](../../docs/evidence/quest-live-434/README.md). The setup supplies prerequisite witnesses. |
| [scenarios/compact_layout.py](scenarios/compact_layout.py) · #148 and #232 | Prepare Channels or Explorer in English at 960×720. Check bounds at GUI scales 2 and 3 and inspect the [hover frames](../../docs/evidence/workstation-repairs/README.md) for readable labels. |
| [scenarios/native_boiler.py](scenarios/native_boiler.py) · #681 | [Native boiler controls](../../docs/steam-audit.md). Compare heat and water against actual shaft work in a disposable flat world. |
| [scenarios/reactor_jacket.py](scenarios/reactor_jacket.py) · #148 | [Disposable four-load fixture](../../docs/compact-reactor.md#replay-the-four-receiver-test). Fit both banks in the real UI, interrupt, repair and verify every paid interval. |
| [scenarios/reactor_service.py](scenarios/reactor_service.py) · #148 | [Disposable three-load bays](../../docs/compact-reactor.md#replay-a-service-stop). Shift-click a cartridge in or collect 64 shells. Check the next paid step, then disable. |
| [scenarios/explorer_edit.py](scenarios/explorer_edit.py) · #232 | Stage different colors on two clients. Check one save, the discarded proposal, the filter and actual delivery using the [two-barrel setup](../../docs/evidence/explorer-edit-232/README.md). |
| [scenarios/explorer_clipboard.py](scenarios/explorer_clipboard.py) · #232 | Use a new marked flat loopback server, seed 232, Peaceful, Normal industry and two English Survival clients at 960×720, GUI 2 and 3. RCON supplies two offhand Omni-Tools with matching clips. Cancel one preview, change the channel under the other and apply only Priority from a fresh preview. Inspect both clients’ frames for the proposed values and stale warning. Local Copy is outside this replay. |
| [scenarios/explorer_unload.py](scenarios/explorer_unload.py) · #232 | In the [two-player fixture](fixtures/cliptrace/README.md), drop the buyer’s chunk during a clipboard comparison. Check separate client and server traces, the refused edits, return before Apply and full departure. Free one slot and compare Supply with the [saved stock](../../docs/evidence/explorer-clipboard-232/unload/). |
| [scenarios/explorer_supply.py](scenarios/explorer_supply.py) · #232 | Use a new flat McBotty server, seed 232, Peaceful, Industry normal, and two named Survival clients at 960×720, GUI 2 and 3. The script builds the U, follows its far barrel, compares a channel mismatch with a fully used extraction budget, and checks both barrels and the fixed-order cursor. Add `--check-shared` to install a duplicate pull rule after drain and capture its deferred turns. Inspect both viewers’ Supply frames for the actual 100-tick readings. |
| [scenarios/station_upgrades.py](scenarios/station_upgrades.py) · #641 | On a build with station orders enabled, use a fresh marked flat server, seed 641, Peaceful, Normal industry and two English Survival clients at 960×720, GUI 2 and 3. Compare the Table and Refinery across 40 conduits, overlapping clicks, a cut and unload. `--stop-during-order` requests a clean QA shutdown. Rejoin the same world with both players and run `--resume` for a cold read. Add `--cycle` to that read for a full refund, 50-key install and return. [Setup and evidence](../../docs/evidence/station-upgrades-641/). |
| [scenarios/belt_move_inventory.py](scenarios/belt_move_inventory.py) · #483 | With JEI on a disposable flat world, try To Belt from E and a placed Project Table at both GUI scales. Compare page contents, reopening and [server counts](../../docs/evidence/belt-comparison-483/README.md). |
| [scenarios/belt_jei_mixed.py](scenarios/belt_jei_mixed.py) · #484 | With both bridge patches, a flat QA server and empty starter inventory, press JEI's + in the belt and placed menus. Check [payment sources](../../docs/evidence/belt-integration-484/README.md) without taking the result. |
| [scenarios/refinery_jei_grid.py](scenarios/refinery_jei_grid.py) · #484 | Start with an empty Advanced Refinery and ordinary inventory on the QA server. Inspect the [5×5 Crushing Wheel transfer](../../docs/evidence/belt-integration-484/README.md) and remaining stock. |
| [scenarios/jei_grid_overflow.py](scenarios/jei_grid_overflow.py) · #596 | One Survival player and a fresh Project Table on an isolated flat server. Test [blocked and relieved transfers](../../docs/evidence/jei-overflow-596/README.md). Check all nine displaced ingots, dropped items and drawn feedback. |
| [scenarios/jei_firework_layout.py](scenarios/jei_firework_layout.py) · #705 | Inspect [JEI previews and firework examples](../../docs/evidence/jei-firework-705/) in vanilla inventory and at a fresh Advanced Refinery. Use both bridge patches on a disposable flat server at 960×720, GUI 2. Use `--baseline` only to reproduce the old errors. Leaves its samples in place. |
| [scenarios/supply_preview.py](scenarios/supply_preview.py) · #484 | One Survival client with screen hold and an empty Project Table. Compare held counts with release and reopen on both Workbench belts, the lower Belt and ordinary Inventory. Includes partial groups, a capped hotbar slot and [server counts](../../docs/evidence/supply-preview-484/README.md). |
| [scenarios/belt_lower_drag.py](scenarios/belt_lower_drag.py) · #484 | Two Survival clients at one empty Project Table drag separate stacks across their lower Belt tabs. Compare [both views and authoritative stock](../../docs/evidence/workstation-repairs/README.md). |
| [scenarios/refinery_two_players.py](scenarios/refinery_two_players.py) · #484 | Two players share an unpowered refinery. Compare [withdrawal, carry and kick](../../docs/evidence/belt-integration-484/README.md) with direct and delayed input. Account for cursor, drawer, grid, bag and loose stock before a pass. |
| [scenarios/pack_scene.py](scenarios/pack_scene.py) · #504 | Use `--build` from title in a new disposable client, then relaunch with each [pack](../../.agents/skills/copperline-retexture/SKILL.md). Without `--build` it reopens the most recent world. Keep only the fixture in that instance. Compare matching camera frames. |
| [scenarios/brick_wall.py](scenarios/brick_wall.py) · #504 | Run it in the pack scene's world; `--build` places the wall once. Compare repeats close up and at play distance between packs. `--block ID` swaps the block, `--floor` paves the ground with it too and adds two floor shots (#579), and `--reload` reloads resources between shots. |
| [scenarios/moire_sweep.py](scenarios/moire_sweep.py) · #579 | Run it in the pack scene's world; `--build` places eight brickwork panels and a matching floor at x 300. Give each round its own `--suffix=-NAME` after changing the packs or `mipmapLevels` in the disposable client's options and relaunching. `--score` measures beats that survive a one-block blur per panel. Compare against a round with the game's own textures. |
| [scenarios/waterline.py](scenarios/waterline.py) · #579 | Run it in the pack scene's world with the Fusion waterline probe or accent pack; `--build` places a cobblestone bank 23 blocks long at x 376 to 398, with a pool along 15 of them, an inner corner and a pillar in the pool. It shoots the bank, the waterline, the corner and a run along the bank: dry, at one and two blocks of still water, drained, with flowing water, and with waterlogged slabs. Compare the markers or accent against the dry ends and the return wall's dry back. |
| [scenarios/grass_field.py](scenarios/grass_field.py) · #504 | Run it in a superflat world of a disposable client. Spectator at noon, HUD hidden. Compare the down and low frames to see whether a grass top moves and how the field reads. |
| [scenarios/villager_lineup.py](scenarios/villager_lineup.py) · #504 | Run it in the pack scene's world; `--build` places the lit stage and summons the line-up. Compare painted villager and zombie villager skins by biome, profession and level. |
| [scenarios/one_block.py](scenarios/one_block.py) · #504 | Inspect a single placed, framed and held item in a fresh disposable world. Supply `--block`, optionally `--item`. The enlarged view uses `--zoom` as the display scale. |
| [scenarios/animated_pilot.py](scenarios/animated_pilot.py) · #504 | Capture the portal and kelp tank at two times. Use a separate live playback review to judge motion. |
| [scenarios/animated.py](scenarios/animated.py) · #504 | Sample the animation gallery twice per view. A pair of stills cannot establish loop timing. |
| [scenarios/armour.py](scenarios/armour.py) · #504 | Compare equipment on armour stands and a husk. Use `--build` once in the disposable fixture. |
| [scenarios/grained_armour.py](scenarios/grained_armour.py) · #504 | Inspect painted material grain on worn armour. |
| [scenarios/banner_cloth.py](scenarios/banner_cloth.py) · #504 | Compare dyed and patterned banners over their painted fabric. |
| [scenarios/boat_planks.py](scenarios/boat_planks.py) · #504 | Check plank direction across the boat and chest boat rows. |
| [scenarios/candles.py](scenarios/candles.py) · #504 | Compare lit and unlit wicks with the particle effects. |
| [scenarios/cloths_pipes.py](scenarios/cloths_pipes.py) · #504 | Check Create tablecloths and the open end of a fluid pipe. |
| [scenarios/create_screens.py](scenarios/create_screens.py) · #504 | Inspect each Create screen in the interface pilot. |
| [scenarios/creatures.py](scenarios/creatures.py) · #504 | Compare the Coppermine creature lineup and its shared materials. |
| [scenarios/environment.py](scenarios/environment.py) · #504 | Inspect sky and environmental details, including the sun, moon and beacon beam. |
| [scenarios/fires.py](scenarios/fires.py) · #504 | Compare regular fire and its recoloured soul fire variant. |
| [scenarios/minecarts.py](scenarios/minecarts.py) · #504 | Inspect the daylight rail lineup, including specialized minecarts. |
| [scenarios/potion_tanks.py](scenarios/potion_tanks.py) · #504 | Compare tinted potion tanks against water and milk. |
| [scenarios/propagules.py](scenarios/propagules.py) · #504 | Inspect all five hanging propagule ages beneath the leaves. |
| [scenarios/sheets.py](scenarios/sheets.py) · #504 | Check the repaired turtle egg, sea pickle and bamboo layouts on their models. |
| [scenarios/shields.py](scenarios/shields.py) · #504 | Inspect shields and the armour stands carrying them. |
| [scenarios/pack_gallery.py](scenarios/pack_gallery.py) · #504 | Pass catalogue plans from `art-and-assets/copper-canvas/plans/full/`. It builds the rows in the current world (`--no-build` reuses them) and photographs a page at a time. Compare against the plan's list. |
| [scenarios/interface_shots.py](scenarios/interface_shots.py) · #504 | Joins the most recent world in Survival. It shoots the HUD, inventory, a burning furnace and a chest. Compare the pack's interface against the game's. |
| [scenarios/screen_gallery.py](scenarios/screen_gallery.py) · #504 | Joins the most recent world in Survival and opens each vanilla screen block in front of the player, then a villager's trades, the recipe book and the options. Use a fresh disposable world. Inventory, effects and XP can change. |
| [scenarios/hud_gallery.py](scenarios/hud_gallery.py) · #504 | Joins the most recent world in Survival. It shoots boss bars, heart and hunger states, air, a mount's hearts, toasts, menus and sign editors. Compare against the game's own. |
| [scenarios/icon_gallery.py](scenarios/icon_gallery.py) · #504 | Start at title in a new disposable profile with no saved servers. It shoots the title, world and server lists' small icons, then the statistics and advancements screens in the most recent world. The unreachable server it adds is removed again. |
| [scenarios/mods_gallery.py](scenarios/mods_gallery.py) · #504 | Joins the most recent world. It shoots JEI's list and recipe screen, FTB Quests' book, Create's filters and toolbox, and Jade's tooltip, then clears what it placed. JEI's recipe window may not open, because JEI reads the game's own cursor. |

### Other scenarios

- [scenarios/refinery_hall.py](scenarios/refinery_hall.py) (#673) measures one and four compact refineries on a 64 RPM shaft. Use a fresh disposable flat world with seed 673 and a Normal Survival client. Measures staged work and conduit supply separately.
- [scenarios/tank_admission.py](scenarios/tank_admission.py) (#692) compares a new and a previously fitted 375 mB tank. Join a fresh flat 692 loopback fixture alone in Survival, GUI 2. Inspect the cursor and Shift-click notices. Commands supply both items. [Receipts](../../docs/evidence/tank-admission-692/README.md) cover separate pickup and migration checks.

- `scenarios/storage_finishes.py --world` (#426) makes a Superflat world, places every chest and barrel look in a row, and saves a frame per look, the hotbar items and a labelled `grid.png`.
- `scenarios/click_latency.py` (#250) joins a QA server through a relay that adds delay, times each Project Table action, and checks that rapid clicks lose nothing. Evidence: `docs/evidence/click-latency-250`.
- `scenarios/exported_pack_modes.py` (#389) runs `server_profile_jei.py`'s phases on a server unpacked from the exported pack. Evidence: `docs/evidence/server-exported-pack-389`.
- `scenarios/wand_protection.py` (#222) runs the Builder's Wand into another team's FTB claim and into spawn protection. Evidence: `docs/evidence/wand-protection-222`.
- `scenarios/worldedit_round_shapes.py` (#397) builds discs, a sphere, an ellipsoid, two cones and the round tower from `docs/worldedit.md` at y 100, then saves top-down, eye-level and tower frames. It clears its own space first, so it can run again in the same world.
- `scenarios/worldedit_open_shapes.py` (#397) does the same for the frustum, arch and torus: a chimney, the cooling tower, bridge and gate from `docs/worldedit.md`, and a hollow ring cut open. Then it undoes them all. Evidence: `docs/evidence/worldedit-397-open-shapes`.
- `scenarios/worldedit_dome_helix.py` (#397) does it for the dome and helix, with the domed tower from `docs/worldedit.md` cut open. Evidence: `docs/evidence/worldedit-397-dome-helix`.
- `scenarios/quest_glance_cards.py` (#434) opens a sample of the glance cards in the quest book, open and completed, through `/ftbquests open_book <id>`, and tries Tab, the arrows and Escape. `--difficulties expert extreme easy` also switches the world, rejoins and captures the cards whose rewards or parts differ. Frame names carry the GUI scale. To capture another scale, change `guiScale` in the client's `options.txt` between launches.
- `scenarios/storage_slots.py` (#392) opens every chest and barrel tier and checks its capacity against the block's own saved items, read back with `/data get`. It also checks Find (Ctrl+F, Enter, a hopper taking a match, inventory hotkeys), the sort key and the Sort button, the chest's and kit's JEI pages, and a block on top. It prints a JSON report as well as saving frames.
- `scenarios/storage_kit_repaint.py` (#426) upgrades placed containers with finished and plain kits, beside a container placed from a finished item. It captures the row before, right after, and after Save and Quit and rejoining, and records the contents and screens.
- `scenarios/wrench_preview.py` (#400) clicks the nine regions of a side, top and bottom face on a furnace, a log and stairs, in Wrench mode and with Ctrl held in Smart mode. It aims each click with an exact yaw and pitch, captures the preview and the result, reads the state with `execute if block`, and checks the preview colour from the frame against what the click did. It also runs unchanged on the QA server for an operator who has already joined: `docs/evidence/wrench-preview-server-400`.
- `scenarios/basin_seals.py` (#399) reruns the basin report under a hand-cranked Mechanical Press: seals from balanced and uneven loads, with and without a Ceramic Seal filter, loads arriving at a turning press, and diamonds over a lit Blaze Burner. It drops each stack onto the basin in order, cranks until nothing changes, and reads the basin's saved contents.
- `scenarios/origin_waypoint.py` (#459) makes a world on an old build (`--phase make`), then reopens it on the build under test (`--phase check`). It checks for FTB Chunks' gray dev-mode beam at 0, 65, 0 from #452's camera, then adds a player waypoint at the same spot and follows it through the Waypoint Manager, a Nether trip and a rejoin. Its camera frames keep the HUD on, because FTB Chunks draws no waypoint beams under F1.
- `scenarios/field_manual.py` (#386) opens every copy of the Field Manual in a fresh Hub world, as a survival player: the starter copy, the entrance lectern, `/coppermine guide`, a crafted copy and the crafted copy after rejoining. It saves each copy's first and last page.
- `scenarios/project_find_memory.py` (#390) checks a placed Project Table's Find through Item sides, reopening, right-click clearing and a rejoin. It reads each step's visible drawer items from the screen's slots. It then fits a Work Belt with a table and drawer, stocks it with Ctrl+Shift-click, and repeats Find on the belt's workbench. For the JEI round trip it presses R over JEI's own list, because over a menu slot R was Coppermine's sort key until #519. In the belt view it frames both Find tooltips. It also right-clicks the field with and without a carried stack, and right-clicks a backpack stack to check the ordinary gesture still works.
- `scenarios/table_face.py` (#737) visits JEI from every Item sides face on lower Belt page five. Check the next role edit, a menu change, a second table and reopening. Join a fresh disposable flat server at seed 737 as QA_Conductor in Survival. Use GUI scale 2, English and the stock controls. Pass `--server-dir`, `--game-dir` and `--evidence`.
- `scenarios/hub_no_progress.py` (#387) works in an Expert Hub world as a survival visitor. It inspects the gallery's water wheel, stressometer and millstone, and waits by the Kindled solar exhibit. It then rejoins and reads the progress advancements, which should be unchanged. Next it clones the same rigs outside the Hub's claimed columns and inspects them, and they should count.
- `scenarios/worldedit_corner_cases.py` (#452) covers the rest of the first-corner checks: pos2 first, the `sel pos1`/`pos2` commands, moving a lone corner, `show off`/`on`, a refused region edit with one corner, the completed box, a one-block box and clearing. Then it covers polygon and convex points clicked with the wand, before and after closing.
- `scenarios/compressed_fuel.py` (#379) burns compressed fuel at `/tick rate 100`. It reads each furnace's saved burn time and `coppermine:fuel_reserve` through shift-click, slice boundaries, idling, reopening, a real chunk unload, relighting, and breaking the furnace. It also covers a hopper-fed smoker, a blast furnace, a tier 9 block, plain coal, and a non-fuel block in a hopper.
- `scenarios/equipment_change.py` (#379) pays for Omni-Tool repairs and an investment with copper blocks, ingots and a Compressed Copper Block at the Equipment bench, and repairs in a crafting table. It counts the change, checks the bench holds a repair when the inventory is full at the quote or fills after it, and reads items on the ground.
- `scenarios/kinetic_paste.py` (#299) founds a Wilds home through the Hub gate and clones the Hub's water-wheel rig into it. It copies and pastes the rig with the WorldEdit wand, then compares the two networks' IDs, sources and capacity with `/data get` and Engineer's Goggles. It drains the original to show the copy runs on its own. `--preview` also tries `/coppermine rtp home preview`.
- `scenarios/wheel_preview.py` (#299) uses the same world and rig, adds four large water wheels side by side, and runs the real `/coppermine rtp home preview`. It checks every wheel, network and loose item in the copy, drains the original, then freezes the copy.
- `scenarios/home_move.py` (#285) moves a two-player team's Wilds base with `/coppermine rtp home move` and brings it back. It compares every block of both sites with the undo file, and checks storage, claims, links, wheels, entities, loose items, respawns, the refusals, a restart and a teammate who was offline. Run its phases with one client at a time if memory is short: only `base` needs both. Evidence: `docs/evidence/home-move-285`.
- `scenarios/home_move_confirm.py` (#285) founds a Wilds home with one player and checks that `/coppermine rtp home move` changes nothing until **[Move base]** is clicked, and that a late confirmation is refused. It then checks the same for undoing the move.
- `scenarios/home_jockeys.py` (#388) counts hostiles and jockey chickens at home after round trips to the Wilds, Nether and End, with the home loaded and unloaded, then reloads a jockey saved by the old bug and one that came through a Nether portal. It needs a server prepared with `--level-type minecraft:normal`. `--only CASE` runs one case.
- `scenarios/netherite_mesh.py` (#430) opens the seven mesh quest cards, looks up the Netherite route in JEI, sifts gravel by hand, fits the mesh to a Quarry Refinery and an Advanced Refinery, and turns flecks into scrap. It needs a server prepared with `--level-type minecraft:flat`. `--only CASE` runs chosen cases.
- `scenarios/wheel_reward.py` (#432) restarts a server into each difficulty, claims The Shed with Two Wheels, and looks up Cobbled Deepslate and Redstone Grit in JEI. It needs Pillow and a server prepared with `--level-type minecraft:flat`.
- `scenarios/joined_blocks.py` (#573) photographs the same generated buildings on two servers with one seed, to compare how fences and panes join before and after a change.
- `scenarios/rtp_travel.py` (#263) runs `/coppermine rtp` in the Hub (refused), then from a home in each of Stone, Sky, Ocean and Wilds. It records time, distance and a safe landing. Then it checks the cooldown, "already searching", cancel, a dimension change and a disconnect. A search finishes in about a second, so the cases that need a pending search run their commands in one tick from a small datapack function written into the save.
- `scenarios/compressed_extras.py` (#379) covers the rest of #414's client lines for compressed stock: nugget repairs that never invest, the same price from loose ingots and from a compressed block, a shift-clicked tier-2 batch with its change, and a queued fuel waiting behind the compressed reserve.
- `scenarios/wand_modes.py` (#222) follows #414's two Builder's Wand lines. It chooses Stone Bricks, cycles the modes by Shift-use (and by crouch-scroll with `--scroll`), and places Lines and Columns from every face it names. Each click is aimed at one face, checked against the crosshair, and framed before and after. It records the bricks used, Building marks and the wand's work. It then reaches Grade II with a frame for the chime's subtitle, builds in creative, repairs on an anvil, and checks two wands across a relog. Subtitles are turned on once through Accessibility Settings, whose option rows are not reported as widgets.
- `scenarios/seal_hint.py` (#399) frames the Ceramic Seal's tooltip and JEI pages, Compacting and Information, in each difficulty mode. Between modes it switches with `/coppermine difficulty set` and reopens the world. JEI's R key works from the creative inventory. In survival, R over a slot was Sort hovered until #389 unbound it by default.
- `scenarios/mode_guidance.py` (#391) frames all six industrial parts' tooltips and a sample of Ada's Supply Shelf notes in JEI, in each difficulty mode, and one tooltip with the next mode queued. Run it once per GUI scale. Evidence: `docs/evidence/mode-guidance-391`.
- `scenarios/two_players.py` (#263, #387) runs two players on the QA server. It covers random travel beside a second player: requests in the same tick, a cancel, a kick and a dimension change while the other player's search goes on. It also covers a pending search across a restart, and travel from inside someone else's claim. For that, FTB Chunks' `no_wilderness` is on for the Wilds only, so the only permitted columns are claimed ones. Then it waits beside the Hub's Skyfire receiver and a copy outside the Hub, with a bystander, a teammate, and the owner in another dimension. Alpha is the operator; Bravo is an ordinary player, and everything they do goes through their own clients. The scenario restarts the server three times itself.
- `scenarios/server_profile_jei.py` (#389) checks a dedicated server's industrial mode from a separate client: a Normal start, Expert queued from the console across a restart, a fresh client login, back to Normal, and Easy and Extreme the same way. In each it reads `/coppermine difficulty`, presses U over each Expert part and R over each product in the survival inventory, and crafts the Mill Gear Stage, Mechanical Pump and Solar Heat Receiver through the server with every mode's inputs. Run its `unbind` phase first on a client whose options still bind Sort hovered to R. Evidence: `docs/evidence/server-profile-jei-389` and `docs/evidence/server-profile-modes-389`.
- `scenarios/server_storage.py` (#392, #379) has a survival player upgrade placed containers with kits on the QA server, one of them in a running hopper line, and try two upgrades that must be refused. It leaves one furnace idle with a compressed fuel reserve and one burning, restarts the server and compares everything, then breaks a chest and a furnace and counts what comes back. Evidence: `docs/evidence/server-storage-392-379`.
- `scenarios/belt_plain_shift.py` (#571) wears a Work Belt with a Barrel Drawer but no workbench and opens it with E. It checks that Shift-click only moves stacks between hotbar and inventory, that Ctrl+Shift-click and double-click store them, that Shift-click takes supplies back, and that the tooltip names the shortcuts. It fails on the first wrong count.
- `scenarios/belt_store_all.py` (#482) opens a fitted Work Belt's workbench as a survival player. It checks three Ctrl+Shift gestures: a single click stores one stack, a double-click stores every matching stack and leaves other items, and a double-click with a stack on the cursor stores the matches and keeps the cursor. It reads the player's slots after each step.
- `scenarios/belt_store_binding.py` (#482) checks that the storage gesture follows the "Belt storage" key in Controls. Its `bind` mode sets the key in a stopped client's `options.txt` (`--key default` resets it to Ctrl). Its `run` mode checks four things: the tooltip names the bound key; Ctrl+Shift-click no longer stores; the bound key with Shift stores one stack; and a double-click stores every match.
- `scenarios/belt_store_cases.py` (#482) covers the remaining store cases:
  - a worn belt opened with E;
  - a renamed stack of the same item, which no sweep takes;
  - a vanilla chest for comparison.

  The fitted belt is worn by copying its components into Curios' `replace` command, through a datapack function if the command is too long for chat. The bridge reports no item names, so the renamed stack is tracked by its slot.
- `scenarios/belt_store_views.py` (#482) uses the store gestures while the belt's drawer shows a full page, its second page or a filtered view. It checks which cells the stacks join, a full cell's remainder, and the same cells after reopening. It resets the client's saved drawer filters first. `--server ADDRESS` runs it on a QA server, where the player must be an operator. Evidence: `docs/evidence/belt-store-views-482`.
- `scenarios/belt_reach.py` (#484) opens the belt and stations in 11 configurations, from no belt to a placed refinery, and visits every lit tab and task. It records whether the bag, hotbar, Worn gear and belt stock can be reached on each. It checks that each configuration opens the expected screen, and that Item sides doesn't expose the Workbench's grid buttons. Name one or more configurations to run only those. Evidence: `docs/evidence/belt-audit-484`.
- `scenarios/belt_gestures.py` (#484) makes seven gestures over a belt cell of 64 dirt, on the Workbench and on the lower Belt tab of Engines. It records where the items went and checks that all 64 are still there after closing. Run it in `belt_reach.py`'s world. Evidence: `docs/evidence/belt-audit-484`.
- `scenarios/grid_keys.py` (#535) checks the crafting grid gestures on whatever keys Controls has. `bind` sets them in a stopped client's options, and `run` fills the grid, empties it into supplies and tries Alt when the grid key is elsewhere. Run it in `belt_reach.py`'s world. Evidence: `docs/evidence/grid-keys-535`.
- `scenarios/belt_carry.py` (#484) ends a carry from the belt in nine ways, including closing with a full bag (#542), clicking outside, changing dimension, losing the belt and dying, and checks that all 64 items are still there. Run it in `belt_reach.py`'s world. Evidence: `docs/evidence/belt-audit-484`.
- `scenarios/industrial_capacity.py` (#484) measures one and four 256 RPM Advanced Refineries on a common shaft, shared input and separate extraction faces. Use a fresh, empty, disposable flat server at seed 484239. See [runbook and limits](../../docs/evidence/factory-limits-484) for timing, stress and full stock accounting.
- [scenarios/foundry_pour.py](scenarios/foundry_pour.py) (#673) follows one paid charge from a fixed aisle camera, cuts heat mid-tip and verifies collection. Use its fresh flat seed 613 fixture once per run. The default uses a Smart Omni-Tool. Pass `--form` for the button and `--watch` to sample Pour availability over consecutive heat cycles.
- [Save checks during terrain generation](../../docs/evidence/save-generation-414) (#414) cover the Foldroom, gallery and wand probes. Use `recovery_save.save_records` for ordinary record saves. For live region reads, `read_live` checks the clients and pauses a running disposable server. JDK 21 `jcmd` must observe two consecutive quiet five-second windows in up to seven samples. An active generator or busy worker defers immediately. Keep the evidence and inspect any partial action before starting over. Verify ticks resumed. For stopped reads, `recovery_stop.stop_and_verify` checks the empty roster, fresh shutdown messages and world lock release. Check the launcher exit code separately before relaunching. An empty roster alone says nothing about generation.
- `scenarios/industrial_recovery.py` (#484, #414) uses two disposable clients and separate flat servers at seed 484239. The full-bag case and routine endurance stop use ordinary saves. Check both clients, wait for clean server process exit, then follow the [offline checks and restart sequence](../../docs/evidence/factory-limits-484). An ordinary save receipt alone cannot prove chunk durability. Among these industrial cases only the separately authorized interruption controls request synchronous flushes. They require JDK 21 `jcmd`, a responsive frozen tick and two five-second windows with unchanged parked worker counters and region files. This samples activity and cannot guarantee an empty queue. On deferral preserve the fixture and report, stop normally and investigate before a fresh run. Never repeat a partial charge. The script never sends a process signal.
- `scenarios/industrial_endurance.py` (#484, #239) coordinates two clients, competing refinery lanes and a native Create line. It checks paid work, equipment recovery, power cuts, chunk unloading and shutdown with both workbenches open. Follow the [disposable server runbook](../../docs/evidence/industrial-endurance-484/README.md#reproducing-the-run) before staging.
  - [scenarios/industrial_line.py](scenarios/industrial_line.py) accounts for raw piles, washed piles and ingots on the plain iron line.
  - [scenarios/industrial_wheels.py](scenarios/industrial_wheels.py) runs the parallel Create crushing line on the loaded test platform.
  - [scenarios/industrial_portable.py](scenarios/industrial_portable.py) compares equipped and placed refinery recovery. Run this phase last with the clean Survival inventory specified by the module.
- `scenarios/belt_two_players.py` (#484) has two players act on one Project Table's drawer at the same moment, on a QA server: taking, splitting, storing, rapid clicks, and disconnecting while carrying. After each round the server's count and both screens must agree. Evidence: `docs/evidence/belt-two-players-484`.
- `scenarios/belt_panels.py` (#484) turns belt pages with the scrollbar's track and wheel, uses the filter panel, and resizes the window while a belt stack is on the cursor. It needs an X display bigger than the window and no window manager. Run it in `belt_reach.py`'s world. Evidence: `docs/evidence/belt-panels-484`.
- `scenarios/golem_pages.py` (#551) opens the pages of three docked golems with the belt stopped, turning and paused during a step. It checks that each opens, that no buttons overlap and that **Golems** leads back. Read the status lines in its frames. Run it in `belt_reach.py`'s world. Evidence: `docs/evidence/golem-pages-551`.
- `scenarios/station_tab.py` (#546) opens each station task, visits other top tabs, and checks that **Station** leads back to it, on a fully fitted belt and at a placed Project Table. Run it in `belt_reach.py`'s world. Evidence: `docs/evidence/station-tab-546`.
- `scenarios/components_open.py` (#738) opens Components on a quiet Project Table twice. Count visible rows before and after 100 idle ticks and after changing All. Join a fresh flat disposable server at seed 738 as QA_Conductor in Survival, English, GUI scale 2. Pass `--game-dir`, `--server-dir` and `--evidence`.
- `scenarios/toggle_labels.py` (#548) clicks the engine bank, conduit face and shaft, and companion on/off buttons twice each, and checks that the label or reported state follows. Run it in `belt_reach.py`'s world. Evidence: `docs/evidence/toggle-labels-548`.
- `scenarios/belt_notices.py` (#534) tries what the Work Belt refuses: upgrades out of order, grey tabs, moving the worn belt, storing into a full belt, and requests without room or with a full order book. It checks the chat reasons and that no item moved, and saves frames for the drawn text. Run it in `belt_reach.py`'s world. Evidence: `docs/evidence/belt-audit-484`.
- `scenarios/diamond_filter_hint.py` (#399) frames the Fired Carbon Pellet's tooltip, its JEI pages (Smelting, Bulk Blasting, Information) and the quest card "A stone the quarry never found". It completes the card's prerequisite first. All three should end with the Diamond output-filter hint.
- `scenarios/fuel_reserve_jade.py` (#379) frames a 1× Compressed Charcoal's tooltip with its fuel line, and a Compressed Block of Iron's tooltip without one. It also frames Jade's panel on a furnace lit by the charcoal block, which shows its reserve, and on one lit by plain charcoal, which shows none. It reads each furnace's saved reserve with `/data get`.
- `scenarios/connected_shaders.py` (#520, #521) sets Create's windows, casings and turning cogs in front of fixed cameras, by day and night and with a middle block removed. Run it with `--build` once, then again after changing mods, packs or shaders. Evidence: `docs/evidence/connected-shaders-520-521`.
- `scenarios/wilds_search_times.py` (#300) founds a Wilds home through the Hub gate on a fresh dedicated server, then runs `/coppermine rtp home preview` as often as `--previews` asks. It reads each search's result, refusals and per-phase times from the server log into `times.json`. Set `reserveSize = 0` for fresh searches, or use `--reserve-wait` to time a prepared clearing. Evidence: `docs/evidence/wilds-search-300`.
- `scenarios/wilds_gate_shared.py` (#300, #560) has two teams use the Hub's Wilds gate. It restarts the server between preparing a clearing and using it, stops it in the middle of the other team's search, and checks where everyone is afterwards. `--fresh` runs two fresh searches side by side, and `--stops N` stops the server N times during searches, with one player or two. Evidence: `docs/evidence/server-stop-560`.
- `scenarios/station_gallery.py` (#504) sets each Coppermine station block on a stone platform, opens its screen and frames it, with a lit button and its tooltip, a drawer's filter menu where there is one, and an item tooltip in the game's inventory. Run it once per jar and resource pack to compare: without a pack the station kit's own sprites must match the old drawing, and a pack's sprites and `station_theme.json` must take over. Stations that need a multiblock, such as the water mill, don't open from a bare block. Evidence: `.local/mcbotty/` in the worktree, summarised on #504 and PR #622.

## In a cloud container
McBotty also runs without a display or a graphics card (#520, #521):
- **Display:** start `Xvfb :77 -screen 0 1280x720x24 +extension GLX`, then launch with `DISPLAY=:77 LIBGL_ALWAYS_SOFTWARE=1`. One client reaches the title screen in about a minute on four cores.
- **Bridge build:** if Maven Central answers 429 to a shared cloud address, build the same pinned source with this checkout's ModDevGradle and NeoForge versions, and add `https://maven.neoforged.net/releases` as an unfiltered repository.
- **Limits:** the renderer is Mesa's llvmpipe at OpenGL 4.5. Judge pictures there, never frame rates.
- **A QA server:** `prepare-server` still needs the operator's accepted `eula.txt`. For a fresh container see [Rules](#rules). Check free memory with `free -g` before adding a server (2G) beside a client (4G).

## Two players
Multiplayer checks need two clients and a server. Singleplayer's Open to LAN doesn't work here: the integrated server checks each joining player with Mojang's session server, and the development clients have no real account. So the two clients meet on a local dedicated server instead: offline mode, loopback only, started from the same staged jar by `runServer`. Nothing extra is downloaded.

```
python tools/mcbotty/coppermine_client.py prepare-server pair --eula-file runs/guidance-server/eula.txt --seed 263
python tools/mcbotty/coppermine_client.py launch-server pair <digest> --heap 3G --log .local/mcbotty/pair/server.log
python tools/mcbotty/rcon.py --server-dir runs/qa-server-pair --wait list
python tools/mcbotty/coppermine_client.py prepare alpha --bridge-jar <bridge jar> --user QA_Alpha --port 38122
python tools/mcbotty/coppermine_client.py prepare bravo --bridge-jar <bridge jar> --user QA_Bravo --port 38123
python tools/mcbotty/coppermine_client.py launch alpha <digest> --log .local/mcbotty/pair/alpha.log
python tools/mcbotty/coppermine_client.py launch bravo <digest> --log .local/mcbotty/pair/bravo.log
python tools/mcbotty/scenarios/two_players.py --alpha runs/qa-client-alpha --bravo runs/qa-client-bravo --server runs/qa-server-pair --digest <digest> --evidence .local/mcbotty/pair/run
```

- **Each client is its own player.** `prepare --user` sets the client's offline name (the development default is `Dev`, and two `Dev`s would kick each other off). `--port` gives it its own bridge port, written to its bridge config, so the CLI finds the right client from the game folder alone.
- **The server.** `prepare-server` writes `server.properties` for a loopback, offline-mode server on port 25601 with RCON on 25611. The world uses the Hub preset (`--level-type coppermine:hub`) unless told otherwise. `function-permission-level=4` lets a scenario's datapack functions kick or stop in a chosen tick. The server loads mods one at a time, like the GameTest server, because FTB's parallel mod constructors can lose Architectury packet codecs.
- **Launch order.** Start the server, then the clients, each `launch` in the background. Three Gradle runs share the checkout, and each needs its own daemon. Clients get a 4G heap, and a server 2G, unless `--heap` says otherwise. 2G is measured for one player (`docs/evidence/server-heap-389`), so the two-player server above passes 3G. On a 16 GB machine, start the clients with `--heap 3584M`: each then took about 4.7 GB in all, the server 2 GB, and neither client ran short in the #484 session. Nothing smaller has been tried.
- **Driving two sessions.** Make one `ui.Session(game_dir, evidence, name)` per client, each with its own evidence folder, and drive both from one script. `Session.join_server(address)` joins by Direct Connection from the title screen, the server list or a disconnect screen. `Session.disconnect()` leaves through the pause menu. `chat_mark()` and `chat_since(mark)` read that client's own chat. `ui.together(step, step)` runs steps at once and waits for both.
- **The server's side.** `rcon.Rcon.for_server(server_dir).command(text)` runs a command and returns the reply text, so a scenario reads positions, advancements and claims without needing a player to be an operator. `rcon.py --server-dir DIR COMMAND` does the same from the shell.
- **Restarts.** A scenario can stop the server through RCON, or with a function that stops it a set number of ticks after something else, and launch it again. The clients see a disconnect screen, and `join_server` brings them back.
- **A server that hangs while stopping.** Once in two-player run 2, a stop that came half a second after a player teleported into fresh terrain spun in "Saving worlds" for good (see `docs/evidence/two-players-263-387`). `two_players.py` waits three minutes after a stop. If the server still answers, it records who the server still lists and a thread dump (`jstack`, from `PATH` or `JAVA_HOME`), and ends the process. That process is found by holding both the folder's game port and its RCON port on loopback (`rcon.server_process`). Players were saved before the hang; chunks since the last autosave are lost.

### Dragging
`ui.Session.drag(step, points, button=0, at=None)` drags on the open screen:

- It presses at the first point, moves through the rest with the button held, a few game ticks per leg, and releases at the last. Points are screen coordinates, as `widgets` reports them, at any GUI scale.
- `at(index, hold)` runs at each point before the release, for frames and checks.
- It returns the drag events the screen was sent. If there were none, or the screen closed under the drag, it raises `NoDrag`.
- If `at` raises, the button is let go first. That is still a release: Minecraft finishes the drag over the cells already passed.

The press goes through Minecraft's `MouseHandler` (`mouse hold`), which then makes the drag events itself. Nothing sets a slot or a scrollbar. The bridge also lets go when the screen changes, on `release-all`, and after 30 seconds without a mouse request. `status` shows all this under `mouse.screen_hold`. `scenarios/belt_drag.py` is the worked example.

### Clicking what a mod draws itself
`Session.press(step, x, y)` clicks through Minecraft's own mouse handling, a real press and release. Use it wherever `mouse click` reports success and nothing happens: that call goes straight to the screen, past the events mods such as JEI listen for.

JEI also adds no widgets to its recipe screen, so `widgets` lists nothing there. `jei.py` finds its buttons by role and recipe:

- `jei.press(session, step, "transfer", recipe="minecraft:oak_stairs")` clicks that recipe's +. Add `shift=True` for as many as fit, and `hover="NAME"` for a frame with the mouse on it.
- `jei.find(session, role, recipe=, output=, category=)` says whether the button is `enabled`, `disabled`, `absent` or `ambiguous`, with its bounds and, for a disabled +, JEI's reason.
- `jei.categories(session)` names the recipe categories on screen. Pages of notes, such as Ada's Supply Shelf, have no buttons of their own, so `find` can't tell them apart.
- `press` clicks only a single enabled match. Otherwise it saves a frame and the matches, and raises `NoControl`.

`scenarios/belt_jei.py` is the worked example.

Useful CLI commands while writing a scenario:
- `widgets` lists the open screen's buttons with their positions.
- `state` gives the player, the crosshair target and the world tick.
- `frame NAME --settle N` waits N game ticks, then captures.

Each action is appended to `actions.jsonl` in the evidence folder.

## Known limits
- **Check Create machinery with time running.** In Create 6.0.10, a frozen server can spend heat and transfer water during `tick step` while a press reports a stored speed and never starts. Unfreeze and verify a real input becomes the expected output. See the [paired boiler runs](../../docs/evidence/native-boiler-681/README.md).
- **Window size is set at launch.** The window opens at 854×480 (GUI 427×240 at scale 2) unless `launch --window` asks for another size, and nothing in the bridge changes it. `belt_panels.py` resizes it through X11 on Linux. Compare frames only between runs at the same size.
- **`mouse down`, `move`, `up` is not a drag.** The bridge calls the screen's press and release itself, so Minecraft never knows a button is down: a stack is not spread over cells and a scrollbar thumb does not follow, yet every call reports success. Use `Session.drag`, below.
- **Ports.** The template's bridge port is 38121. A second client needs `prepare --port`, or the two collide.
- **No world snapshots yet.** A run starts from a fresh world. Restoring saved test worlds belongs to #446.
- **Possible gaps in screen coverage.** Screens without widget labels may need positions from `widgets`. Text the bridge does not expose has to be read from frames.
- **Held keys and modifiers.** The bridge reads keys from its own virtual key table, so `raw-key KEY down` and `up` hold a key the way `Screen.hasControlDown()` and JEI's key modifiers see it. Keys posted to the window by the operating system are ignored while input isolation is on.
- **JEI's own widgets.** A `mouse click` never reaches JEI, so it doesn't press JEI's buttons or tabs. Use `Session.press` and `jei.py`, above, or JEI's keys, such as Shift+Page Down for the next category. In the [neutral control trial](../../docs/evidence/player-controls-401/README.md), a patched press inside the visible inventory search field followed by `text stick` showed the word and filtered the list. Recheck both after an upgrade. `mouse scroll` does not scroll JEI information text. Keep source and language files out of ordinary player trials.
- **R over a slot belongs to JEI.** Until #519, R over a slot in a container screen was Coppermine's Sort hovered key. A client whose `options.txt` predates #519 may still bind it there. Prepare the client again, or run `server_profile_jei.py --phase unbind` while it's stopped.

## Where it could go
For now, McBotty is a tool inside Coppermine. Later it could become a complete project of its own:
- its own repository;
- possibly its own small client mod in place of MineClient Bridge;
- the environment management from #446: pinned instances, world snapshots and restores;
- move receipts tied to server state (#402);
- a library of scenarios that runs per PR.

Keeping the core free of Coppermine code keeps that move cheap.
