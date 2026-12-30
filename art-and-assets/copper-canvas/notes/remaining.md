# What's left for a complete pack (Dec 26)

Counted with `scripts/art/coverage.py` on Test 28 (64×, tag `copper-canvas-test-28`). Of the 4,974 textures
Minecraft, Create and Coppermine draw, the pack changes 4,253 and keeps 122 of the game's on purpose (group 1
below). Another 22 are the game's enlarged texel for texel, 8 are left to the game on purpose (animated textures
and kept faces) and 569 have nothing planned, 327 of them particles (Test 26: 4,203 changed, 749 left; Test 21:
4,060 and 866). The 16× edition also leaves the interface and its font to the game (498 textures and 3 font
sheets), since the interface passes need 32× or more. The face audit lists 20 suspects, each a texel or a 1-pixel
rim but one: the conduit hallmark, painted as a gem from a wrong description, is the one-block demo's repair.
Blocks, items, the interface, mobs, armour, animated faces and the sky are done. What's left falls into three
groups.

## 1. Kept on purpose (Zeke's decision, Dec 26)

Recorded in `coverage/keeps.json` ([#504](https://github.com/zekenaulty/Coppermine/issues/504#issuecomment-8100566812)):
the coverage audit counts these 122 as kept, apart from replacements and outstanding work. The title logo's
`gui/title/realms.png` and the in-game `misc/vignette.png` are not among them.

- **Coppermine's 27 station plates** (`gui/station`): finished illustrations supplied by the mod. Ports and Watch are 214×214 and the other 25 are 192×192.
- **51 paintings:** they're pictures; repainting changes what they show.
- **18 default player skins:** Skin Lab skins are reference only.
- **The grass and foliage colour maps:** changing them recolours every biome.
- **Realms (9), the demo screen, world presets and the credits vignette:** rarely seen.
- **The crosshair (4):** the game draws it inverting what's behind it, so colour would invert too.
- **Transparent layers:** the panorama overlay and the tab header.
- **Font definitions (11):** the pack's own font file covers the text.

## 2. The owner's call, no paint

- **Create's other 28 GUI sheets:** done on Dec 26 (interface.md, "The rest of Create"). 18 are built like the pilot, the advancement tile is drawn from the pack's painting, and 9 are left as Create drew them: its loose-sprite sheets, the hologram overlay and the brand marks. Zeke can ask for retints of the sprite sheets.
- **The title logo** (6 title files): keep the game's, or one in the pack's style (Phase 5).
- **The book's parchment** (Phase 5, one paint request).

## 3. Paint

The paint tool's dry run prices each batch before anything is spent.

- **Coppermine's own creatures: done Dec 26 with one paid request** (Zeke approved the quote). They aren't skins
  but banks of flat material cells (brass, steel, leather, glass and so on) that the mod's models sample cube by
  cube, or small trims over the game's pillager, vindicator and iron golem. So they want material grain, not
  character painting:
  - **One sheet:** `plans/creature-materials.json` painted nine seamless swatches in the old Workshop sheet's order
    (copper, brass, steel, iron, wood, leather, teal, fabric, stone) as `copper_canvas:material/*` masters. Wood and
    steel show a faint join when repeated; at the small size they're used at, it doesn't show.
  - **The pass:** `art/creature_materials.py` keeps each cell's colour and adds its swatch's relief, using the earlier
    collection's reviewed layouts (`art/crew_materials.py`). 12 textures: the chopper, the dungeon bestiary, the work
    belt, the clockwork armour (5), the slag warden, the marksman's and axeman's trims and the assembly golem.
  - **In game** (`scenarios/creatures.py`, `docs/evidence/504-creatures/`): subtle at normal distance, as meant; the
    clockwork armour's copper and the axeman's helmet show the hammered grain most.
  - **Left as the mod draws it:** the bench golem (the golem blocks). Its renderer tints white cells per material and
    samples each cube from a texel or two, so the grain only dulled its lens glint. Not seen: `assembly_golem.png`
    (no renderer draws it now) and the work belt (drawn only on a player wearing it).
- **Armour:**
  - the metal armour is done without paint (Dec 26): iron, gold, diamond, netherite and chainmail, both layers, are
    the game's plates and light in the painted metal block's tone and grain (`art/material_entities.py` `ARMOUR`, the
    minecart's relief). The grain is held to the painted iron's own range, so diamond's facet edges don't read as
    cracks. Checked in the game on armour stands and a husk (`scenarios/armour.py`, `docs/evidence/504-armour/`);
  - leather (both layers and overlays), the turtle helmet, the elytra, the trident and Create's cardboard and diving
    armour are done without paint too (Dec 26, `art/material_entities.py` `GRAIN`): the game's colours kept texel
    for texel, so leather still takes its dye and the diving visors stay glass, with a painted material's fine grain
    (the leather and fabric swatches, cardboard, hammered copper, netherite). Checked in the game on armour stands
    (`scenarios/grained_armour.py`). Left as the game's: the netherite diving arm (its own 64 x 64 layout) and the
    trident's riptide swirl (the shield is done, under banners below);
  - Coppermine's clockwork armour (5) is done with the creatures above.
- **Armour trims stay the game's** (decided Dec 26, a known gap): 72 pattern layers and 8 item overlays. The game
  recolours each pattern through a palette by its exact key colours (paletted permutations), so a pattern can't take
  grain without losing its colour. Only the 15 material palettes could follow the pack's painted metals, and measured
  Dec 26 they would move little: iron about 10 levels darker and more neutral, the others 2 to 6, on lines a texel or
  two wide.
- **Banners and shields:** banners are done without paint (`art/banner_cloth.py`): the base pattern and all 43 masks carry the painted banner cloth's folds, each mask's shape kept texel for texel; checked in the game with McBotty (`scenarios/banner_cloth.py`). Shields are done too (Dec 26): `art/material_entities.py` builds both shield faces from painted spruce, iron and pale birch (the pattern ground), and the shield's 43 masks take that ground's grain the same way.
- **Boats are done without paint** (`art/boat_planks.py`, Dec 26): every face of the boat, chest boat and raft models
  takes the edition's painted planks of its wood, boards along the face, narrow faces cut within one board, each
  face at the game's brightness for it; the raft keeps its green bindings and the chest boat carries the painted
  chest. Checked in the game (`scenarios/boat_planks.py`).
- **Chest floors fixed** (`art/chest_interior.py`, Dec 26): the plain, double, Christmas and Lootr chests had a bright
  inside floor (the plain chest even had its lock plate there), seen when a chest opens. It's rebuilt from each
  chest's painted underside, darkened as the game's floor is. Checked as textures; the lid only opens behind the
  chest screen, so not in a shot.
- **Small entities:**
  - painted Dec 26 (`plans/environment.json`, checked in the game with `scenarios/environment.py`): the arrow,
    spectral and tipped arrows, the experience orb, fishing hook, lead knot, shulker bullet, dragon fireball, wind
    charge and the beacon and end gateway beams (both seamless tiles). The armour stand and the minecart are done
    without paint (`art/material_entities.py`);
  - still the game's: the end portal (drawn in layers), the guardian and end crystal beams (they scroll but aren't
    square, and only a square tile is made seamless) and the conduit's winds (clear in this version).
- **Create's entities and helpers:**
  - its entities (7): blueprints, coupling, hats and the glue slime;
  - its checkerboards and glue (6).
- **Small icons:** map decorations (36) and mob effect icons (39). A retint like the interface's would lose the
  effects' colour coding, so these want paint or should stay.
- **Particles:** the game's 227 and Create's 100. Many are tinted by the game as they play.
- **Sky and weather:** the sun, the moon phases and the end sky are painted (Dec 26). The painter twice turned the
  moon's faint glow into a haze that the sky would draw as a glowing square, so `art/sky_mend.py` keeps the painting
  on the moons and the game's glow around them. Still the game's: rain and snow (the paintings lost most streaks
  and flakes; rejected) and the clouds, whose shapes are seen from the ground.
- **Animated faces are painted** (Dec 26, frame sheets, `plans/animated-pilot.json` and `plans/animated.json`): the
  nether portal, kelp and its stalk, tall seagrass, the charged respawn anchor, both sculk sensor tendrils, both
  shrieker inner tops, the drive bearing and the wrench cog; checked in the game (`scenarios/animated.py`) except the
  two cogs, which the omni tool's default held view doesn't show. Seagrass stays the game's (both sheets failed; a
  retry waits on Zeke). Soul fire and both campfire flames are built from
  the painted fire now (Dec 26, `art/fire_family.py`), Create's potion fluid (still and flow) from the painted water
  (`art/potion_fluid.py`), and the campfire's logs no longer show pictures in their ends and lit bed
  (`art/campfire_logs.py`).
- **Sheets whose painting misread the layout** (`python -m art.face_audit --pack ZIP --out DIR`, Dec 26): it compares
  every model face with its painting and lists faces far worse than their texture. Mended without paint so far:
  the campfire's logs, the three turtle egg stages, the sea pickle, the bamboo stalk and the hanging mangrove
  propagule (`art/sheet_patches.py`
  refills each cell from the painting's best-matching patch), and the candles' wick, painted as a flame on most lit
  candles and pale on some unlit ones where the game's is dark (both states now take the unlit painting's wick,
  kept dark; `scenarios/candles.py`), Create's 19 table cloths' hem
  rows and fold column, and the fluid pipe's open-end hole, which the pipe family's painting covered in copper
  (`fixed_cells`; `scenarios/cloths_pipes.py`). Left, all small: 1-pixel frame rows on some
  Create casings, and a texel of the conduit hallmark (its painting is a different emblem)
  (`docs/evidence/504-sheets/audit-test-23.jpg`). Some suspects are the painting's own
  reading and look right (the cuckoo clock's dial, the desk bell's knob), so cells are mended by name only. With `--entities` it audits mobs and other entities by their
  rigs: it found the double chest's right latch half painted near black (normal and trapped), now rebuilt from the
  left half's painting (`art/chest_interior.py`). Its other entity suspects are a few texels each: hat brims, ear
  and nose tips, a horse's ear, the bell's rim underside, the elder guardian's eye
  (`docs/evidence/504-sheets/audit-entities-test-23.jpg`).

## Questions for the owner

Answered Dec 26 (#504, issuecomment-8100566812): group 1 is kept; Create's other 28 sheets are built like the
pilot; paint order is Coppermine's eight creatures (done Dec 26), then animated textures, the remaining armour,
then small environmental details, each batch priced privately before any spend.
