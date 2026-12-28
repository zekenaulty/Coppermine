# Copper & Canvas interface plan (drafted Dec 26)

The owner's aim: "the game and our UI look unified under our visual style". Test 13 carries the pilot: 9
container screens built on the game's layout, the HUD, buttons and sliders, the panorama and the font. This plan
covers the rest of the game's interface, Coppermine's own screens and the other mods' screens. It is ordered so
that almost all of it is deterministic work from materials already painted.

## Where it stands

**Phase 1 done in code (Dec 26), carried by Test 14:** every remaining container screen, the recipe book and the
advancements window are built; the builder fixes below are in; the screens' sprites, the creative, recipe book and
advancement tabs, the game's small widgets (Phase 2's widget list) and Curios's and Inventory Tweaks' sprites are
retinted (`art/canvas_sprites.py`); buttons and sliders are one surface with clear cut corners. See
`notes/interface.md`, "Phase 1".

**Phase 2 done in code (Dec 26), carried by Test 15:** every heart state, the hunger effect, bursting air, the
offhand slot, the effect frames, boss bars in all colours and notches, the jump bar, toasts and the popup, the
menus' veils and separators, and each wood's hanging sign editor, all made from our paintings (`art/canvas_hud.py`,
`hud_pass`). The crosshair stays the game's (it is drawn inverting). See `notes/interface.md`, "Phase 2". The
menus' 95 small icons (server and world lists, statistics, spectator, social, notifications) followed in Test 16,
so every game GUI sprite folder is now covered.

**Phase 3 steps 1 to 3 done (Dec 26), carried by Test 17 with Coppermine PR #622:** the owner said "Start Phase 3".
`StationUi` draws its kit from `coppermine:station/` sprites, and its text and tooltip colours come from
`station_theme.json`. The pack makes its copies from our pieces (`art/canvas_station.py`, `station_pass`). Without
the pack, the PR's screens match main's pixel for pixel. See `notes/interface.md`, "Phase 3".

**Phase 3 step 4 done (Dec 26), carried by Test 18 with the same PR:** the owner said "Start step 4". Where a screen
drew a kit shape by hand it now asks `StationUi` (buttons, title bands, paper, washes, wells, rules, scrollbars, the
filter menu's cover, the village board, the grids' tiles, the bars). What a fill shows stays a fill. The pack draws the
18 new pieces; paper, wash and board are sized to a seamless oak tile so their repeat doesn't show. See
`notes/interface.md`, "Phase 3, step 4".

**Next (owner, Dec 26): text visibility and the font.** Zeke: text visibility "was already an issue before the font
change". The game writes container titles and "Inventory" in a fixed `0x404040` with no shadow, made for its
`c6c6c6` panel (6.1:1). On our oak, measured on Test 12 and Test 14 frames (furnace, chest, enchanting, anvil), the
contrast is 4.0–4.3:1 against the oak's middle tone and 2.3–2.9:1 over the darker grain. Coppermine's layouts also
clip some labels in our wider font (the kiln's "Output" tab, the village board's note). Plan, posted in #504 comment
8086504308:
1. A McBotty contrast report over every container screen and the station gallery, label pixels against what is
   behind them, vanilla against the pack. Target: the game's ratio, and at least 4.5:1 over the darkest grain.
2. Paler, calmer oak under the title and Inventory rows of the built screens.
3. A pilot remapping exactly `0x404040` in the core text shader to a walnut ink, checked with Iris, Sodium, signs,
   books and mod screens. Drop it if it's fragile.
4. Glyph advances fitted to the game's widths at GUI scales 2 to 4.
5. Coppermine's six theme text colours set from the measurements where needed.

**Done in Test 19 (Dec 26):** items 1, 3, 4 and 5. A pack text shader turns the label grey into walnut ink, button
faces are fitted to their labels, and glyphs are fitted to the game's widths. The station theme deepens the muted
grey, and a `copper_canvas.py text` report measures it all. Item 2 (calmer oak) wasn't needed: with the ink, every
label reaches 4.5:1. Left: the mod's single error red can't read on both paper and walnut (a mod follow-up), and the
village board note was not framed again. Details are in interface.md, "Text visibility and the font".

**Queue after that, as posted on #625 (comment 8086508695):** Phase 4 (JEI, FTB Quests theme, Jade, Curios, a Create
retint pilot); the #504 coverage audit (comment 8081566543: PNGs that cleanup and the magenta scan skipped, grouped by
reason; mod UI targets against the zip); the #583/#584 reconciliation and inventory, with Archivist's controls
(#583 comment 8084199055); #579's repetition and seam items, cobblestone and gravel first.

Before Phase 1 (Dec 25):

- **Game textures.** The pack covers 41 of the game's 476 GUI textures.
- **Built screens:** inventory, furnace, blast furnace, smoker, crafting table, chests, shulker box, dispenser and
  hopper.
- **Sprites:** the slot socket, hearts, hunger, armour, air, the hotbar and its selection frame, the experience
  bar, buttons and sliders (plain, lit and dim), the furnace progress overlays, and the half icons.
- **Font:** all three sheets (Test 13).
- **Materials to build from:** the inventory panel (oak board in a riveted copper frame), the walnut socket with
  its brass rim, and the copper button.

## How each kind of interface is drawn

The method for each item follows from how the game or mod draws it.

| Kind | Examples | Method |
|---|---|---|
| A screen picture on the game's layout | container screens, recipe book, advancements window | **Build:** `compose_screen` from our board, frame, socket and inlay |
| A sprite with nine-slice borders | buttons, text fields, JEI panels | **Derive:** cut from our pieces, keep the caps, tile the middle |
| A small sprite with a shape | slot states, tabs, scrollers, advancement frames, toasts | **Derive** from pieces, or **retint** (below) |
| A colour variant of a sprite we have | heart variants, boss bars, hunger effect | **Recolour** from our painting |
| Drawn by code with fixed colours | Coppermine's station screens, tooltips | **Coppermine change:** draw from overridable sprites and colours |
| A mod with a theme file | FTB Quests (`ftb_quests_theme.txt`), Jade (`jade_themes/*.json`) | **Theme file** in the pack |
| UV-packed sheets in a mod's own style | Create's 37 GUI sheets | Retint pilot first; paint only if it fails |
| New subject matter | a book page, a title logo | **Paint:** one request each, owner's call |

**Retint** is a new deterministic tool. It keeps a game sprite's exact shape and its light levels, and maps those
levels onto our materials: the `INLAY` ramp for walnut and brass, a copper ramp, and the painted grain. It is how
the inlaid marks on built screens already work, generalised to whole sprites. It lets the small icons join the
style without paint and without drifting from the game's shapes.

## Phase 1: the game's remaining container screens (no paint)

A trial build of every waiting screen (Dec 26, scratchpad, not shipped) succeeded structurally on 12 of 13: anvil,
brewing stand, cartography table, crafter, enchanting table, grindstone, horse, loom, smithing table, stonecutter,
villager and the three creative tabs.

**Builder fixes first:**

1. **Dark recessed areas** are large dark grey areas that aren't pure black: the villager's trade list, the loom's
   pattern grid, the stonecutter's recipe grid, the enchanting options and the scrollbar tracks. Today they come out
   as dark-stained planks. Draw each as a sunken walnut board, from the socket's floor, inside a slim bezel, like
   the black windows.
2. **The beacon's panel** has two tones. The light lower area was read as one large mark and washed out pale. Take
   the panel colour per connected region, not one for the whole screen.
3. **The gamemode switcher** is a dark, see-through panel drawn over the world. Build it as a walnut board in the
   frame, keeping the game's alpha.

**Then the sprites those screens draw over themselves** (65 in all):

| Screen | Sprites | Method |
|---|---|---|
| Enchanting table | 9: three option states, level marks | option bars as nine-slice from the button; marks retinted |
| Villager | 9: experience bar (3), scroller (2), trade arrows (2), out-of-stock and discount marks | bar from ours; scroller from the button; marks retinted (the trade offers are ordinary buttons) |
| Loom | 9: pattern tile (3 states), pattern slot, banner and dye slot hints, scroller (2), error | tiles from the socket; hints and error retinted |
| Beacon | 6: button (4 states), confirm and cancel | from the button; marks retinted |
| Stonecutter | 5: recipe (3 states), scroller (2) | from the socket and button |
| Cartography table | 5: map, duplicated and scaled map, locked, error | retint |
| Anvil, grindstone, smithing | 5: text field, error marks | text field from the slider; error marks retinted (they stay red) |
| Horse | 4: armour, llama armour and saddle slots, chest slots | from the socket |
| Crafter | 3: disabled slot, powered and unpowered redstone | from the socket; redstone retinted (it stays red) |
| Brewing stand | 3: fuel, progress, bubbles | progress overlays from the built screen (already coded) |
| Bundle | 3: background, slot, blocked slot | from the panel and socket |
| Effects | 2: the inventory's effect backgrounds | nine-slice from the panel |
| Gamemode switcher | 2: slot and selection | from the socket and selection frame |

**Also built:** the recipe book (1 screen and 29 sprites: tabs, filter toggles, page arrows, craftable and
uncraftable slots), the advancements window (1 screen, 5 tab backgrounds, 33 sprites: frames, tabs, progress), and
the creative tabs (30 sprites).

## Phase 2: widgets, HUD and menus (no paint)

- **Widgets** (27): text fields, checkboxes, tabs, the scroller and its track, locked and unlocked buttons, cross
  buttons, page arrows. Derive them from the button and slider: one material, the same caps, and lit and dim
  states.
- **Hearts** (44): poisoned, withered, frozen, absorbing, hardcore, vehicle and their blinking states. Recolour
  from our hearts. The blinking states are the game's lightening, applied to ours.
- **HUD** (17): crosshair, jump bar, attack indicator, offhand slots, the hunger-effect drumstick. Derive them from
  the hotbar, the experience bar and the selection frame.
- **Boss bars** (22): seven colours, plus notched overlays. Recolour from the experience bar.
- **Menu backgrounds** (9): the menu and list backgrounds behind the options and world lists, their in-world
  see-through versions, the header and footer separators, and the tab header. Tile them from the board and the
  walnut floor.
- **Toasts** (11), **hanging-sign editor backgrounds** (11, from each wood's painted planks), and the panorama
  overlay (1).

## Phase 3: Coppermine's own screens (a Coppermine code change)

Coppermine's station screens are drawn by code. One shared kit, `client/StationUi.java` (191 lines, about 700
call sites), draws the copper rim and rivets, panels, slots, ghost slots, progress bars and the `StationButton`,
all from flat colour fills. The screens also make 242 direct `fill` calls of their own, mostly in Conduit icons,
the project table, the crafting grid buttons and the village board. No resource pack can reach any of it today.

The change:

1. **Draw the kit from GUI sprites** under `coppermine:station/`: frame, panel, slot, slot_disabled, ghost_slot,
   progress_background, progress_fill, and button in plain, highlighted, disabled, selected and primary states.
   Frames, panels and buttons get nine-slice `.mcmeta` borders.
   - The mod's own copies reproduce today's look pixel for pixel, so nothing changes without the pack.
   - The kit's methods keep their signatures, so the call sites don't change.
2. **Read the kit's text and status colours from a small JSON** (`assets/coppermine/station_theme.json`, defaults
   in the mod), so the pack can keep labels readable on wood. These are INK, MUTED, PANEL_TEXT, SUCCESS, WARNING
   and ERROR.
3. **Tooltips.** In 1.21.1 the game draws tooltips with fixed colours in code, and they show on every screen. A
   NeoForge `RenderTooltipEvent.Color` handler reading the same JSON gives them a walnut fill and a copper border.
4. **Then** move the screens' direct fills onto the kit where they draw kit shapes, file by file: Conduit icons,
   project table, crafting grid buttons, filter overlay, village board, skill tree. A fill that draws
   information, like a bar's colour or a status, stays as it is.

The pack supplies the Copper & Canvas sprites, made deterministically from our pieces.
- **Artwork plates.** The station plates (`textures/gui/station/*.png`, 28) are Coppermine's own engraved
  artwork. They stay; repainting them would be a later, paid choice.
- **Checks.** McBotty frames each station screen with and without the pack. Game tests run in CI.

## Phase 4: the other mods (no paint)

**Done in Test 20 (Dec 26):** JEI, Jade, FTB Quests and FTB Library, Lootr, and the Create pilot (the inventory,
filter and toolbox sheets, built rather than retinted). Curios and Inventory Tweaks were already done in Test 16.
Details are in interface.md, "Phase 4: the other mods". Waiting on the owner: whether the Create pilot should extend
to its other 28 sheets, and a look at JEI's recipe window, which McBotty can't open.


- **JEI** (50 sprites): panel backgrounds, recipe and preview backgrounds, button states, slots, tabs, scrollbar,
  arrow, plus sign and search field. They map directly onto our pieces, as nine-slice where JEI has it.
- **FTB Quests:** a pack copy of `ftb_quests_theme.txt` with our board as the background texture and our panel,
  text and highlight colours. FTB Library's three `nord_button` textures come from our button.
- **Jade:** a theme in `jade_themes/` with walnut fill and copper border colours.
- **Curios** (9): its panel and buttons, built from the board and button.
- **Lootr** (3), **Inventory Tweaks** (1): small sprites, retinted.
- **Create** (37 sheets): its screens have their own brass and andesite look, packed by UV. Pilot a retint of one
  sheet (filters or toolbox) that keeps every line and bevel and moves the palette and grain to ours, then judge it
  in game. Painting the sheets would bring back the drift the pilot left behind, so that is a last resort.
- **JourneyMap** is out of scope for now: it has its own themes.

## Phase 5: paint, only with the owner's yes

- **A parchment or page material:** for the book screen, the station plates' paper layer and the FTB Quests
  background if wanted. One request.
- **A title logo** in the pack's style, replacing the game's wordmark: the owner's call, and probably the
  modpack's own name. One or two requests.
- **Zeke's honey-coloured workbench board**, if wanted: one repaint of the panel material. Every built screen and
  derived sprite follows on the next pack build, so nothing above has to wait for it.

## Left for later

Mostly done by Dec 26: the server and world lists, social interactions, pending invites, notifications, the player
list, spectator, statistics and transferable lists are all in the pack. Of the game's 476 interface textures, 24
are left: Realms (9), the title logo (6, Phase 5), the crosshair (4), the book (Phase 5), the demo screen, the
isles preset, the transparent tab header and the container error sprite. `remaining.md` has the whole pack's list.

## Checking

- **McBotty screen gallery:** a scenario that opens every container through `setblock`, with items in corner
  slots, progress at empty, partial and full, hover on buttons, scrolled lists, and both GUI scales 2 and 4.
- **Station screens:** the same with Coppermine's stations.
- **Each build:** the atlas check (`atlas_drops`), the magenta check and the font tests.
- **Tests** for each builder fix.
- **Ledger:** in-game evidence recorded in the coverage ledger, with real times.

## Questions for the owner

1. ~~Coppermine change~~: answered Dec 26, "Start Phase 3" (PR #622).
2. Title logo: keep the game's, or one in the pack's style?
3. Create: try the retint pilot, or leave Create's look alone?
