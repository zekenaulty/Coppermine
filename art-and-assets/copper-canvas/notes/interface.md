# The interface (#504, from Dec 25)

The owner wants the game's screens and the world unified under one visual style. That covers menus, inventory
screens, the HUD, buttons and icons.

## What a full HD interface pack does (PureBDcraft, studied locally)

PureBDcraft 64x was studied on this machine for how it is built: file list, sizes and `.mcmeta`. A few sheets were
opened locally to see its approach. Nothing was copied, traced or sent anywhere.

- **Coverage.** It replaces nearly the whole interface (614 files):
  - every container screen, the advancement window, the book and the recipe book
  - every GUI sprite: widgets, HUD, container sprites, icons, toasts, boss bars, statistics
  - all mob effect icons
  - the title panorama and the title logos
  - the font sheets
- **Scale.** Everything is drawn at 4x the game's pixels, in the game's own proportions:
  - a 256 screen is 1024
  - the 200 by 20 button is 800 by 80
  - a 9-pixel heart is 36
  - the hotbar is 728 by 88
- **Buttons are not stretched.** Since 1.20.2 a GUI sprite can carry `gui.scaling` in its `.mcmeta`. With
  `nine_slice`, the game draws the sprite's borders (the caps and edges) once and repeats its middle to fill any
  width or height. `width`, `height` and `border` are in GUI pixels whatever the texture's size, so a 4x texture
  keeps the game's numbers. PureBDcraft sets its own borders to fit its art (10-pixel caps on buttons, 20 on
  sliders, 8 on tabs), and even its own width (210 for the button). It also adds nine-slice metadata where the game
  has none (the advancement boxes). So a painted button needs caps that read at both ends and a middle that tiles
  seamlessly, which is the pack's seam work again.
- **Screens are designed objects.** A screen is one composed panel in the pack's materials. Its slots are sockets of
  the pack's own design, but at exactly the game's slot positions, because the game draws items and text at fixed
  pixels: a slot one pixel off at 16x is four pixels off at 64x.
- **Overlays are part of the screen.** The furnace's flame and arrow are separate opaque sprites drawn over the screen
  at fixed places. A repainted screen needs matching overlays, or the game's grey boxes show over it.
- **Fonts are deterministic.** Its `ascii.png` is the game's 16 by 16 glyph grid at 4x (512), in two colours only
  (white glyphs, clear ground). The game measures each glyph's width from its pixels, so no font JSON is needed. A
  font replacement is rendering work from a chosen typeface, not painting. The owner is fine keeping the game's
  font.

## How Copper & Canvas does it

- **One look.** Every screen, sprite and widget is made of the pack's own painted materials: pale oak planks in a
  riveted copper frame, with dark walnut sockets rimmed in brass.
- **Screens are built, not painted one by one.** The first pilot paintings followed the game's screen well but not to
  the pixel. A painted socket, window or arrow landed up to four game pixels off, and the painted frame came out ten
  pixels thick, over the edge slots. The game draws items, text and progress at fixed pixels, so the drift showed as
  doubled rims. Painting the screen without its slots only moved the problem to the frame and window. So one screen
  is painted as material: the inventory (`INTERFACE_PANEL`), as a plain oak board in a riveted copper frame. Each
  screen in `INTERFACE_SCREENS` is then laid out from the game's own (`guides.compose_screen`):
  - **Board.** The board is laid as planks 18 GUI pixels tall (`guides.plank_board`). Each plank is a strip of the
    painted board made to repeat left to right, so no repeat seam or grid of knots shows. The joints fall on the rows
    where the game cuts a chest's screen in two.
  - **Frame.** The frame lines the panel's edge, its corners drawn once and its strips repeated
    (`guides.draw_frame`). Every piece is scaled by one factor, never squashed, so its widest side (the bottom, with
    its shadow) is 6.5 GUI pixels. That keeps it clear of the slots, which start 7 pixels in.
  - **Black windows** (the inventory's player view) keep the game's size inside a slim bezel of the same frame.
  - **Marks.** The game's marks (arrows, the flame, the anvil's text box) are inlaid in walnut and brass by their
    grey, outlines smoothed (`guides.screen_marks`, `INLAY`).
  - **Sockets.** Every slot the game draws (`guides.find_slots`: the sunken 18 and 26-pixel squares) gets the
    painted socket (`gui/sprites/container/slot`). A result slot keeps an ordinary slot's rim (`guides.socket_at`).
- **Screens that wait.** Screens that draw extra sprites over their panel are left for later, until those sprites are
  done too: the beacon, brewing stand, enchanting table, loom, stonecutter, villager, horse, smithing table,
  grindstone, cartography table, crafter, the creative tabs and the gamemode switcher.
- **Overlays** are cut from the built screen (`guides.progress_overlay`). `guides.overlay_place` finds where the game
  draws them, by matching the empty flame or arrow under them. Where the overlay differs from the screen (the lit
  flame, the filled arrow), the screen takes the game's colours with its own shading.
- **Half icons.** Half hearts, hunger and armour are cut from the full ones by the game's own half shapes.
- **Widgets** are painted on a band sheet (`bands: true`): one band per piece, each at its own proportions. At pack
  time:
  - `NINE_SLICE` gives the pack's borders. The button's caps are 14 GUI pixels, so its rivets stay on the caps.
  - `tile_middle` evens out each row's large-scale light in the middle, so the middle meets the right cap and itself
    at one tone wherever the game stops or repeats it. Its fine texture is kept, and the pixels next to each cap
    stay as painted.
  - The highlighted and disabled states come from the plain one (`guides.lit_widget`, `guides.dim_widget`).
- **Proportions.** Interface textures are written at the game's proportions (`guides.gui_edition`), not as squares.
- **The GUI atlas.** The game packs every GUI sprite into one atlas, tallest first. When it runs out of room it adds
  a strip down the side or along the bottom. A strip along the bottom is only as wide as the atlas is so far. A
  sprite wider than that strip is left out with no warning, and the game draws the missing-texture check in its
  place. In the pilot the 4x hotbar (728 by 88) met exactly that: Curios's 256-pixel panel and the 96-pixel selection
  frame had made the atlas 512 wide. The pack now ships a clear 1024 by 512 sprite (`ATLAS_ANCHOR`). It is
  stitched first, so the atlas starts that wide and every strip has room. `guides.atlas_drops` copies the game's
  stitcher, and each pack build reports whether every sprite fits.
- **No tint, no pull.** Interface entries set `tint: false` and `calibrate: 0`. The game's screens are exactly grey,
  so the tint test would otherwise paint them grey and keep them grey.
- **Panorama.** It was painted on Dec 23 as one 360-degree view, cut into the six cube faces
  (`plans/menu-panorama.json`). Create's own menu panorama (`create:gui/title/background`) is the same six faces
  (`PANORAMA_TWINS`).

## The font (Dec 26)

The game draws text from three bitmap sheets listed in `font/include/default.json`: ascii, accented and
nonlatin_european. PureBDcraft (studied locally, structure only) replaces just `ascii.png`, at four times the
size, and keeps the game's JSON, so its accented and non-Latin letters stay at the game's size. Copper & Canvas
draws all three from one face, with no paint requests (`art/canvas_font.py`, `font_pass`):

- **Faces.** Zilla Slab Bold, whose slab serifs read as stamped plate lettering. Noto Serif Bold covers the
  accented, Greek and Cyrillic letters Zilla Slab lacks, and the digits: Zilla Slab's default figures are
  old-style, and Pillow can't switch on its lining ones without libraqm. Both are under the SIL Open Font
  License and installed on the build machine; the font files are never copied into the pack.
- **Weight.** The game draws text with nearest sampling. At GUI scale 2 it keeps every other sheet pixel, so the
  regular weights' strokes broke up; the bold ones hold.
- **Metrics.** Cells are 12 GUI pixels at 4 sheet pixels per GUI pixel. The baseline is 10 down and capitals are
  7 tall, as in the game, which leaves room for accents above and two pixels of descender below. A deeper
  descender or a taller accent is squeezed into that room, not cut off.
- **Width.** The game measures each glyph's advance from its ink, rounded to GUI pixels, plus one. Each glyph is
  cropped to its ink, and a wide one is resized by a sheet pixel or two to a whole width, so every letter gets
  the same gap. Faint fringes (under the shader's 0.1 alpha cut) are cleared, because they would still widen the
  advance.
- **Condensed to 90%.** At the game's capital height the face ran 11% wider than the game's font over 3,000
  English UI strings, and buttons have fixed widths. Condensed, "Save and Quit to Title" is within a few pixels
  of the game's 107.
- **Fallback.** A character neither face has is left out of our sheets, and the game's own providers follow ours
  in the written `include/default.json`. Our sheets live under `copper_canvas:font/`, so a pack above ours that
  replaces the game's `ascii.png` doesn't mix with them.
- **Editions.** A 16x edition keeps the game's pixel font. `pack --no-font` leaves the font out of any edition.
- **Test 13** (Test 12 plus the font), checked in game: container labels, stack counts, chat with accented,
  Cyrillic and Greek letters, the HUD level, and buttons at GUI scale 2. "Advancements" and "Give Feedback" come
  close to the rivets on the narrow buttons, as close as the game's own text does.

## The pilot

`plans/interface-pilot.json`, five requests on Dec 25:

1. **Panel.** The inventory, painted twice. The first time with sockets, which drifted. The second as the plain panel
   the screens are built from.
2. **Furnace.** Painted once, and no longer used.
3. **Icons.** A 3 by 3 sheet: the slot socket, heart container and full heart, empty and full hunger, empty and full
   armour, an air bubble, and the hotbar's selection frame.
4. **Widgets.** A band sheet: button, slider track, hotbar, and the experience bar's background and progress.

The pack builds or derives the rest.

Test 12 (Dec 25) carried the pilot. In game:
- The furnace, chest and crafting table were built on the game's layout, with every slot socketed and the flame
  lit. A chest's two-part screen joins on a plank joint.
- The HUD showed the copper hotbar, brass selection frame, hearts, hunger, armour and experience bar.
- The pause and title screens showed copper buttons with a rivet on each cap at every width, and the hovered one lit.
- Coppermine's Station replaces the player's own inventory screen, so the inventory texture is not drawn there.

## Phase 1 (Dec 26)

The owner's "Start Phase 1" (`notes/interface-plan.md`), with three remarks from the Test 13 check folded in: the
seam where a button's caps meet its middle, the matte painted round the button's cut corners, and the ask to bring
in every little button and mark the game and the mods draw, Inventory Tweaks' sort buttons and Curios's panel and
toggle among them.

**Screens.** The rest of the game's container screens are built on its layout (`compose_screen`):
anvil, beacon, brewing stand, cartography table, crafter, enchanting table, grindstone, horse, loom, smithing table,
stonecutter, villager, the gamemode switcher, the three creative screens, the recipe book and the advancements window.
Three builder fixes made that work:
- **Grounds.** A screen's flat areas (`screen_grounds`) give its panel colour, the largest light one, and its
  recesses: other large, boxy areas of one colour, such as the villager's trade list, the loom's and stonecutter's
  grids, the beacon's effect panels, the enchanting options, scrollbar tracks and the recipe book's well. Recesses
  are sunken walnut from the socket's floor (`walnut_floor`). Before, one panel colour for the whole screen took
  the beacon's two dark panels, larger together than its light one, for its panel.
- **Dark panels.** The gamemode switcher is walnut throughout, the game's see-through alpha kept, in a slim
  solid frame, because its icons sit 2.5 pixels in from its edge.
- **Shadows.** On a light screen, partly clear texels keep the game's colour: the advancements window's inner
  shadow stays a shadow.

**Buttons and sliders** are one surface now (`assemble_widget`):
- The middle is made to repeat and laid under the whole widget, in phase with where the game repeats it, so the
  caps share its background.
- From the painting, the caps keep only their frame (cut from the top and bottom rails along the frame's mitre) and
  their rivets (`find_rivets`), each set on a soft shadow.
- The outline and its cut corners are measured on the master (`widget_outline`). Everything outside them is clear,
  with no matte.
- The highlighted rim follows the cut corners.

**Sprites.** `art/canvas_sprites.py` retints the game's and the mods' small sprites into the pack's materials. It
keeps each sprite's shape and light levels, enlarges the pixel shapes with Scale2x, maps greys onto copper (from
the button), oak (from the board) or walnut (from the socket), and lays the material's painted grain over them.
Coloured pixels keep their colour, so a red cross, a green tick, the enchanting orbs and Curios's bow still mean
what they meant. `INTERFACE_SPRITES` gives each sprite a role:

| Role | Covers |
|---|---|
| copper | buttons, scrollers, handles, the beacon's buttons, recipe slots, Curios's buttons, Inventory Tweaks' sheet |
| plate | copper, the coloured body too (the recipe book's green "filter on" plate; the tick says it) |
| framed | an oak body in a copper rim: creative, recipe book and advancement tabs, the loom's patterns, the enchanting options, Curios's panel |
| field, inset | walnut in a copper rim, dark enough for white text: text fields, checkboxes, effect backgrounds, title boxes |
| mark | the inlay's walnut-to-brass ramp: arrows, ticks, level marks, page arrows |
| keep | colours kept, shape enlarged: the cartography table's paper maps, obtained advancement frames |
| hint | the socket with the game's hint inlaid: saddle, armour, banner, dye and pattern slots, the crafter's disabled slot |
| lit, dim, warn | made from the plain sprite, so a family matches (warn is the recipe book's red "missing ingredients") |

- **Over a screen.** Sprites drawn over a built screen at a fixed place are cut from that screen
  (`progress_overlay`): the anvil's, smithing table's, grindstone's and cartography table's error crosses, the
  villager's out-of-stock cross and the brewing stand's fuel bar. The fuel bar is drawn over an empty gauge, which
  matches nothing, so its place comes from the game's code (60, 44). The loom's error sprite is empty in 1.21.1.
- **Advancement backgrounds.** They are copies of sandstone top, end stone, farmland, netherrack and stone, and
  take the pack's painted blocks.
- **Editions.** A 16x edition keeps the game's pixel sprites.

**Test 14** (Dec 26), checked in game with McBotty's `scenarios/screen_gallery.py`, which opens every built screen
in turn:
- **Screens:** anvil, beacon, brewing stand (fuel bar, bubbles and progress drawn), cartography table, crafter,
  enchanting table, grindstone, loom, smithing table and stonecutter. Also a villager's trades (copper trade
  buttons, brass arrows, the red out-of-stock cross, our experience bar), a chested donkey (sockets on its chest
  slots, the saddle hint), Curios's slot column and Inventory Tweaks' copper sort buttons beside the chest. Then
  the effect backgrounds, the recipe book (oak tabs, copper filter plate, red-bordered uncraftable slots), the
  advancements (oak tabs, gold and copper frames on the pack's stone), the three creative screens, and the
  gamemode switcher over the world.
- **Widgets:** in the options and video settings screens, the caps share the middle's background with no seam,
  the cut corners are clear, the hovered button is lit along its cuts, the disabled one is dimmed, and slider
  tracks are walnut with copper handles.
- **Disabled scrollers** (the loom's and stonecutter's with nothing to scroll) are the dimmed copper, mostly grey,
  as the disabled button is.
- **Tooltips** are still the game's dark purple. They are drawn by code (plan, Phase 3).
- **The coverage ledger** counts a texture as generated only when it has a painting of its own or inherits one. The
  built screens and retinted sprites still count as game art there; the in-game events are recorded on the panel,
  socket, button and slider they are made from.

## Phase 2 (Dec 26)

Phase 2 of the plan turns the HUD's and the menus' remaining sprites into variants of what is already painted. The
new module is `art/canvas_hud.py`, and `hud_pass` in `copper_canvas.py` drives it. No paint was used.

**How each kind is made**
- **Recolour** (`recolour`). Our painting of a base sprite takes a variant's colours, as the game's own pair shows
  them:
  - Each of the base's colours is a class (body, shadow, gloss), and the variant's mean over a class is its new
    colour.
  - Our pixels are ranked by light and laid on the classes in the base's proportions, so our shading, gloss and grain
    stay.
  - A pattern the variant draws beyond its means (a frozen heart's frost, a hardcore heart's eyes) is added on top,
    enlarged with Scale2x.
- **Hearts:** every state. That means hardcore, poisoned, withered, frozen, absorbing and mount, plus all their
  blinking states from their own kind and all the halves. The container's blinking outline is our frame lit
  (`flash`), and the hardcore and mount containers are ours, as the game's are the same picture.
- **Hunger and air:** the hunger effect's drumsticks are recoloured, and the bursting air bubble is our bubble cut to
  the game's fragments.
- **Offhand slot:** cut from our hotbar (first slot's left half, last slot's right half, crossfaded).
- **Boss bars:** one smooth glass tube in our frame (`plain_bar`: a segment without dividers, the glass rows the
  segments' median with half the pane texture laid back), recoloured per column to each of the seven colours
  (`glass_bar`).
  - The backgrounds are the walnut track tinted 35% toward the game's.
  - The notched styles put our copper divider, with a soft shadow where its glass was, on the game's notches.
- **Jump bar:** the experience bar's glass recoloured to the game's blue with its amber end, and the cooldown's track
  tinted purple.
- **Toasts and the popup:** built like screens (`compose_screen`). Dark ones keep the full riveted frame
  (`INTERFACE_SCREEN_BEZEL`), and the popup keeps its nine-slice `.mcmeta`.
- **Toast icons:** retinted (copper mouse and keys; the book, speech bubble and tree kept). The planks icon is our
  painted oak planks.
- **HUD extras:** the effect frames (plain and ambient) and the hotbar attack indicator are retinted (`inset`, `mark`,
  `copper`).
- **Menus:** the see-through backgrounds are walnut at the game's opacity, darkened, their grain at half contrast.
  The list separators are copper rails, lit on the game's light row.
- **Hanging sign editors:** each wood's painted stripped log at the same place, shaded by the game's light. The chains
  (the pixels every wood's sign shares) keep the game's iron.

**Left as the game's, on purpose**
- **The crosshair and its attack indicator.** The game draws them inverting what is behind them, so colour would
  invert too.
- **The empty tab header background and panorama overlay** are fully transparent in the game.
- **Icons, server and world list buttons, statistics and spectator sprites** are not done yet.

**Test 15** (Dec 26), checked in game with McBotty's `scenarios/hud_gallery.py`:
- **HUD:** hearts poisoned, withered, frozen in powder snow, the hunger effect, air bursting under water, a horse's
  hearts and jump bar held and charging, all with a shield in the offhand slot.
- **Boss bars:** seven of them in two groups.
- **Toasts:** the advancement and recipe toasts.
- **Sign editors:** oak and crimson hanging signs.
- **Menus:** the controls list in world, then the world list, options and video settings at the title screen.
- **Faint horizontal lines over the blurred title panorama** measure the same with and without the veil's grain
  (row std 1.26 both). They are the blur's, not ours; the grain was halved anyway.

## The menus' small icons (Dec 26)

The last of the game's GUI sprite folders, 95 sprites, are retinted (`INTERFACE_SPRITES`, `_ARROWS`). The folders
are icon, notification, pending_invite, player_list, realm_status, server_list, social_interactions, spectator,
statistics, transferable_list and world_list.

- **Arrows and plain buttons are copper**, and their highlighted states are lit from the plain one (the game's blue
  would otherwise stay blue). These are the join, move, select and sort arrows, and the mute, unmute and report
  buttons, with report disabled dimmed.
- **Some keep their colours on copper:** the signal bars (green or blue, empty bars copper), the realm status lamps,
  and the statistics header plates.
- **Pictures keep their colours:** items, heads, globes, notification numbers, the tick and cross, the info and
  news icons, and the error and warning marks when highlighted.
- **The spectator menu's scroll arrows are brass** (`mark`), so they read on the hotbar's walnut.
- **The social interactions list entry is built like the popup:** walnut in a slim bezel, keeping its nine-slice.

**Test 16**, checked in game with McBotty's `scenarios/icon_gallery.py`:
- **Seen:** the world list's join arrow (lit on hover); the server list with an unreachable server, which was added
  and then removed; the statistics screen's general and item tabs; and the spectator menu.
- **Not seen:** the social interactions screen, which opens only in multiplayer, and the sort arrows (they show once
  a column is sorted).
- **Changed after the shots:** the spectator arrows were switched to brass in the Test 16 zip.

The game's GUI sprite folders are now all covered. The 16x edition keeps the game's pixel sprites. Left as the
game's: the crosshair, the realms and preset pictures, the demo background and the book page (the plan's Phase 5,
paint at the owner's word).

## Phase 3: Coppermine's station kit (Dec 26)

The owner said "Start Phase 3". Steps 1 to 3 of the plan are done.

**The mod side** is Coppermine PR #622, on its own branch off main.
- **Sprites:** `StationUi` draws its rim, panels, slots, ghost slots, progress bars and buttons from 15 GUI sprites
  under `coppermine:station/`.
- **Button states:** plain, highlighted, disabled, primary, primary highlighted, selected, selected highlighted and
  selected disabled. A selected tab is usually also disabled.
- **Exact copies:** the mod's own sprites replay the old fills (`scripts/station_sprites.py`).
- **Theme:** the six text colours, and tooltips, come from `assets/coppermine/station_theme.json`.

**The pack side** is `art/canvas_station.py`, called as `station_pass` at the end of `interface_pass`.

| Sprite | Made from |
|---|---|
| frame | the painted panel's copper frame, 3.5 GUI px, round walnut (`compose_screen` on a dark 64 px panel with the game's cut corners) |
| panel | see-through walnut (alpha 228) with a brass line along the top, where the mod has its light line |
| slot, slot_disabled, ghost_slot | the painted socket; dimmed; darkened with brass corner brackets |
| progress_background, progress_fill | a sunken walnut track; a near-white grained bar that the mod tints with the bar's colour |
| button, button_highlighted | the copper button and its lit state, cut to 3 px caps, so small square buttons keep whole corners and no rivet is halved |
| button_disabled | the same button in pale pewter, because the mod writes a disabled label in dark brown (`MUTED`) |
| button_primary(_highlighted) | the copper button with a brass rim inside its edge |
| button_selected(_highlighted, _disabled) | pressed walnut in a brass rim, like a socket |

- **Theme:** the pack's file has only a `tooltip`: walnut at alpha 0xf0, with a border from light to dark copper.
  The text colours stay the mod's, which read both on walnut and on the station art's parchment.
- **Plates:** the station art plates stay Coppermine's own.

**Checked with McBotty's `station_gallery.py`**, on a QA client in the PR's worktree. It framed the Project Table,
Advanced Refinery, Compact Reactor, Integrated Kiln and Precision Chute screens, a button with its tooltip, and an
item tooltip.
- **Main's jar against the PR's jar, both without a pack:** inside the screens, the only differences are the moving
  sparks and a fading chat line.
- **Test 17 with the PR's jar:** the kit is in the pack's style.

**Left for step 4:** the screens' own direct fills (216 calls) keep the mod's colours. Examples are the Project
Table's small side buttons and filter icon, the kiln's header band, the chute's ghost row, the crafting grid
buttons, the Conduit icons and the village board. The compact water mill and milling column didn't open from a bare
block, so they weren't framed.

## Phase 3, step 4: the screens' hand-drawn shapes (Dec 26)

The owner said "Start step 4". The Coppermine commit is on PR #622's branch, after steps 1 to 3.

**The mod side.** Where a screen filled a kit shape by hand, it now asks `StationUi` for it:
- **Buttons** use `buttonFace` and `buttonInk`: the Project Table's page arrows, the crafting grid buttons, the filter
  toggles and categories (a red `dangerFace` for Hide), and the Conduit icon buttons.
- **Title bands and dark cards** use `panel`. **Paper areas** use `paper`, **washes** `wash`, **trays and result
  boxes** `well`, and **dividers** `rule`.
- **Scrollbars.** `PageScrollbar`, the village board's and the workshop request list's use `scrollTrack` and
  `scrollThumb`.
- **Covers, boards and tiles.** The filter menu is a `cover` and the village board is a `board`. The Channels grid,
  the block-face tiles and the Precision Chute's samples are `tile`s.
- **Bars.** The kiln's, water mill's, assembly's and the station plate's bars use `progress`.

What a fill shows stays a fill: lamps, dyes, status and role colours, markers, glyphs, the Conduit pictograms, the
skill tree's rank colours, the port map and the station explorer.

**Without a pack** the screens move a little towards the rest of the kit: one teal for title bands, the kit's button
edges, and kit tiles for the chute's samples with a gold edge on the chosen one. The filter menu and the village board
keep their look exactly.

**The pack side** draws 18 more pieces in `canvas_station.py`.

| Sprite | Made from |
|---|---|
| paper, wash | the panel's oak, made to repeat both ways, 40% of the way to the art's parchment so dark labels read; the paper with a fine dark edge, the wash at alpha 110 |
| well | sunken walnut with a shadowed top edge |
| rule | a brass line |
| cover | opaque walnut lined in brass top and bottom |
| board | three oak planks over a walnut frame and heading band; the joints fall where the mod draws its plank lines |
| tile, tile_on | small walnut tiles with a copper edge; lifted, in brass |
| button_danger(_highlighted) | the copper button turned red |
| scroll_track, scroll_thumb, scroll_grip and their states | a sunken walnut track in brass; a copper thumb, lit under the cursor and more when dragged, pewter when unusable |

**Repeats.** The game repeats a sliced sprite's middle at the sprite's own size. A 64 px oak card broke its grain at
every repeat, and the board's shadow line inside the repeat drew an extra line every 18 rows. So paper and wash are
now as big as one seamless oak tile (152 x 71 GUI px). The board repeats three planks as wide as that tile, with no
shadow in the repeat. The walnut pieces are even enough that their repeat doesn't show.

**Checked with `station_gallery.py`**, which now also frames the drawers' filter menu and the village board.
- **Main's jar against the step 4 jar, without a pack:** the intended changes above. The village board and filter
  menu match.
- **The step 4 jar with Test 18:** every moved shape is in the pack's style, and no sprite errors were logged.
- **Not framed:** the garden pot and quarry refinery didn't open from a bare block, and neither did the water mill or
  milling column. The scrollbars only show with a long enough list, and the Conduit screens need a conduit network.

**Seen, not fixed:** with the pack's font, some labels are wider than the mod's layout allows. The kiln's "Output"
tab is clipped, and the village board's note runs past its paper. That is for the font, not the kit. (Fixed in Test
19: see the next section.)

## Text visibility and the font (Dec 26)

The owner said "Start it", for text visibility and the font. Zeke had noted that visibility "was already an issue
before the font change". `scripts/art/canvas_text.py` measures it, and `copper_canvas.py text PACK [--frames DIR ...]`
reports it for a built pack. Contrast is WCAG's ratio, and the target is 4.5:1 over the darkest tenth of what lies
under each label. A letter over dark grain is where reading fails.

**Container labels.** The game writes every container title and "Inventory" in `#404040` with no shadow. It chose
that grey for its own `#c6c6c6` panel, where the contrast is 6.1:1. On Test 18's oak the grey gave 2.7–4.3:1 over the
darkest tenth, with a median of 3.4.

The pack now overrides the game's text vertex shader (`assets/minecraft/shaders/core/rendertype_text.vsh`, written
by `text_pass` from the game's own copy). It changes exactly one colour: `#404040` becomes walnut ink `#24160c`. It
only does so for text drawn with the interface's orthographic projection, so signs and name tags in the world keep
their colours. Every other text colour, the mods' included, is left alone. A darker ink only helps on the game's
light grey panels too.

On Test 19's built screens the labels give 4.5–7.4:1 over the darkest tenth. Cartography's title is lowest, at 4.49.

**Buttons.** The game draws button labels white (grey when disabled) with a shadow.

| Face | Test 18 | Test 19 | Game's button |
|---|---|---|---|
| plain, white label | 4.2 | 5.0 | 5.0 |
| lit, white label | 3.3 | 4.5 | 4.6 |
| disabled, `#a0a0a0` label | 4.0 | 4.5 | 5.3 |

`fit_face` darkens each face as little as it takes, keeping its grain and its lit rim. The station kit's buttons are
drawn from these, so they follow.

**Font widths.** `CONDENSE` had evened the average width, not each letter. t, l, k and the round capitals stayed a
pixel wider than the game's, and m, w, M and W two to four pixels wider, so a word full of them overflowed a layout
made for the game's font. Each glyph is now fitted to the game's own width, read from its sheets (`game_widths`):
- a wider glyph is narrowed, so no string is wider than the game's;
- a narrower one (a, c, e, the digits) is widened by up to 35%, so the wide letters aren't the only ones to give way.
  Capping alone made text 14% narrower and squeezed M and W against roomy vowels.

**Coppermine's own text colours** (`station_theme.json`). Measured against the pack's station sprites:
- The ink (7.0:1 on the paper) and the panel text, success and warning colours (5–12:1 on walnut) read.
- The muted grey gave 4.1:1 over the paper's dark grain. The theme now deepens it, keeping its hue, to `#493f32`.
- The mod's error red is drawn on paper and on dark panels alike. It gives about 2.5:1 on both, and no single
  colour can read on both, so it is left to the mod. A follow-up could give the mod a second error colour for
  panels.

**Checked in game with Test 19:**
- **Vanilla screens.** `screen_gallery.py` on the canvas client: every label in the frames is drawn in the ink, and
  no grey pixels are left. Clear of the letters' soft edges, most labels measure 5.4–7.6:1. The titles the game
  sets at y 4–5 (cartography, loom, stonecutter) touch the frame's dark inner edge, but the letters themselves sit
  on oak.
- **Station screens.** `station_gallery.py` on the station client, which runs Iris and Sodium, with no shader pack
  and with Complementary Reimagined: the ink, font, buttons and theme are the same both ways. The kiln's "Output"
  tab fits. The text shader compiled with no errors in either client.


## Phase 4: the other mods (Dec 26)

The owner went to bed with "keep working through the remain phases" (Dec 26). Phase 4 uses no paint.
`scripts/art/canvas_mods.py` builds it, and `mods_pass` writes it after the station kit, whose pieces it reuses.
Each part is written only where its mod is installed.

| Mod | What the pack draws | Made from |
|---|---|---|
| JEI (50 sprites) | the recipe window, side lists, catalyst and options tabs, ingredient tooltip | `oak_frame`: an oak board in the riveted copper frame, its middle exactly one seamless oak tile |
| | the recipe area | the station kit's paper |
| | slots (18 and 26) | the painted socket |
| | buttons (plain, lit, disabled, pressed, pressed and lit) | the station kit's copper buttons |
| | scrollbar and marker | the kit's walnut track; a copper button |
| | search field | the game's text field, as the pack draws it |
| | category tabs | the oak frame cut off above its bottom edge, so a tab opens into the window; unselected ones darker |
| | icons, arrows, plus sign, brewing stand | retinted into the inlay's walnut and brass |
| Jade | its default theme (`jade_themes/dark.json`); its progress and energy sprites | walnut with a copper border, like the station tooltip; retinted |
| FTB Quests | its theme file, with a walnut background and copper widget border; FTB Library's three buttons | a seamless walnut tile a whole 64 GUI px repeat, calmed and softened so the repeat sits back; the pack's copper button at 200 x 20 |
| Lootr | its toast background and two marks | the game's toast as the pack builds it; retinted |
| Create (pilot) | `player_inventory`, `filters`, `toolbox` | built on their exact layout like the game's container screens (`build_sheet`) |

**Create.** The sheets are built, not retinted: the same builder the game's screens use (`compose_screen`) reads
Create's panels, slots and recesses well. Two fixes made it work:
- A sheet packs several panels, and Create draws each on its own. `regions` finds each opaque part, and `split`
  cuts parts that touch where two black outline lines meet. So each panel gets its own frame.
- Create's grey or brass title plate would become sunken walnut, and Create's dark title would vanish into it.
  `light_band` turns the plate into the panel's grey first, so it becomes oak and the title reads.

**The rest of Create (Dec 26).** Zeke decided on #504 to extend the pilot. Of Create's other 28 sheets:
- **Built like the pilot (18):** assemble, clipboard, computer, curiosities and curiosities_2, display_link,
  factory_gauge, filters_2, frogport_and_mailbox, requester, schedule and schedule_2, schematics and schematics_2,
  sequencer, stock_keeper, stock_keeper_categories, threshold_switch.
- **Drawn from the pack's painting (1):** `advancements` is Create's dripstone cut brick, texel for texel, as the
  game's advancement tabs are blocks. The pack's painting of that block takes its place (`CREATE_TWINS`).
- **Left as Create drew them (9):** the sheets of loose sprites, and the brand marks.
  - Sprite sheets: `icons`, `widgets`, `value_settings`, `jei/widgets` and `trainmap_sprite_sheet`. The builder
    frames a lone arrow or shadow as if it were a panel (tried on JEI's widgets), and it leaves smaller marks as
    drawn anyway.
  - `overlay`: the schematic hologram's checker.
  - Brand marks: `logo`, and the CurseForge and Modrinth icons.

Three fixes made the 18 work:
- **Cream fields stay paper.** Create's cream text fields (248, 248, 236) and its clipboard paper turned walnut, but
  Create writes dark text on them. `paper_fields` finds texels with every channel at least 225 (Create's grey is
  198), and `compose_screen`'s `paper` mask pales the board under them into the station kit's paper. The game's
  own screens pass no mask.
- **Patterned title bands turn light.** The postbox's blue band sits under a tab standing above the panel and varies
  by 4.9 across, so `light_band` passed it over and the postbox's dark title nearly vanished in game. It now looks
  below a tab for the outline and takes a plate as plain up to a spread of 6.
- **A part that is all slots** no longer crashes the ground finder.

**Checked in game** with `create_screens.py` (new) on Test 26: the clipboard, schedule, package filter, schematic
table, schematicannon, sequenced gearshift, threshold switch, redstone requester, frogport, postboxes and elevator
contact. Their titles and labels read; the postbox's title reads after the band fix. Frames are in
[docs/evidence/504-create](../../../docs/evidence/504-create).

**Not reached:** the linked controller, the stock ticker and keeper, the factory gauge and the display link need a
network, a target or a seated keeper first. `computer` needs ComputerCraft, and `assemble` a train station. These
are built but unchecked in game.

**Seen in passing:** Create crashed meshing a brass table cloth left at another scenario's site
(`TableClothModel.getCorner`, under Sodium). The pack ships no table-cloth models, only their PNGs, as Test 25 did.
Placing cloths at a clean spot, then blocks beside, above and in place of them, didn't crash it again.

**Checked in game** with `mods_gallery.py` (new) on the canvas client, using a copy of Test 19 with Phase 4:
- **JEI's overlay:** the page buttons, search field, config button and bookmark buttons are in the pack's style.
- **Create:** the filter, attribute filter and toolbox screens show the pack's frame, and the inventory under them
  matches the container screens.
- **Jade:** its tooltip is walnut and copper.
- **FTB Quests:** the book shows its background. The first try was a stripe every 22 GUI px; it now repeats every 64
  and sits back.

**Not checked in game:**
- **JEI's recipe window.** JEI finds the item under the game's own cursor, which McBotty doesn't move, so neither R
  nor a click on JEI's list or on its recipe area opened it. It was checked as an offline mock built from the
  sprites, with the window, tabs, paper, slots, arrow, buttons, scrollbar and search field.
- **Lootr's toast and FTB Library's buttons** don't come up without their events.
