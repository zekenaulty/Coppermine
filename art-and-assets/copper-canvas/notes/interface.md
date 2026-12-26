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
