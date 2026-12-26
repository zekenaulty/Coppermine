# What's left for a complete pack (Dec 26)

Counted with `scripts/art/coverage.py` on Test 26 (64×). Of the 4,974 textures Minecraft, Create and Coppermine
draw, the pack changes 4,203, keeps 122 of the game's on purpose (group 1 below) and leaves 607 to the game, 327
of them particles (Test 25: 4,174 and 636; Test 21: 4,060 and 866). The 16× edition changes 3,778: it has no
interface, since the interface passes need 32× or more. The face audit lists 20 suspects, each a texel or a
1-pixel rim but one: the conduit hallmark, painted as a gem from a wrong description, is the one-block demo's
repair. Blocks, items, the interface and most mobs are done. What's left falls into three groups.

## 1. Kept on purpose (Zeke's decision, Dec 26)

Recorded in `coverage/keeps.json` ([#504](https://github.com/zekenaulty/Coppermine/issues/504#issuecomment-8100566812)):
the coverage audit counts these 122 as kept, apart from replacements and outstanding work. The title logo's
`gui/title/realms.png` and the in-game `misc/vignette.png` are not among them.

- **Coppermine's 27 station plates** (`gui/station`): already finished 192 px illustrations, drawn by the mod.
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

- **Coppermine's own creatures** (8 textures and the clockwork armour's 5): these aren't skins. Checked Dec 26:
  - **Material atlases.** The bench golem, chopper, dungeon bestiary, work belt and clockwork armour are banks of
    flat material cells (brass, steel, leather, glass and so on). The mod's models sample them cube by cube:
    2,808 faces on the bench golem's 64x64. `TextureProbe.java` now traces them (`-PtextureLayers=coppermine`).
  - **Liveries.** The assembly golem is a brass weave with a few details. The ratchet marksman, rivet axeman and slag
    warden are small trim overlays worn over the game's pillager, vindicator and iron golem.
  - **So they want material grain, not character painting.** The earlier collection did this in
    `art/crew_materials.py`: each cell keeps its colour and takes the relief of a seamless material swatch.
    Its swatches come from one painted 3x3 materials sheet.
  - **Tried with the pack's block paintings as swatches:** brass reads well. But block faces carry frames, and tiling
    one crop shows a grid or, mirrored, diamonds. The old seamless Workshop sheet would work but brings that pack's
    angular look.
  - **The clean route is one paint request:** a 3x3 sheet of seamless materials in this pack's style, then the
    existing relief pass for all 13 textures. The other choice is to keep the mod's look.
- **Armour:**
  - the metal armour is done without paint (Dec 26): iron, gold, diamond, netherite and chainmail, both layers, are
    the game's plates and light in the painted metal block's tone and grain (`art/material_entities.py` `ARMOUR`, the
    minecart's relief). The grain is held to the painted iron's own range, so diamond's facet edges don't read as
    cracks. Checked in the game on armour stands and a husk (`scenarios/armour.py`, `docs/evidence/504-armour/`);
  - left: leather (dyed, with its overlay) and the turtle helmet, the elytra and the trident (the shield is done,
    under banners below);
  - Create's cardboard and diving armour (6);
  - Coppermine's clockwork armour (5) goes with the creatures above: it's a material atlas too.
- **Armour trims:** 72 pattern layers and 8 item overlays. The 15 trim palettes could follow the pack's metals
  without paint, but measured Dec 26 only iron (neutral where the game's runs cool) and gold (more muted) would
  visibly change. Do them with the armour.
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
  - arrows (4), experience orb, fishing hook and lead knot (the armour stand is done: painted oak and smooth stone,
    `art/material_entities.py`; so is the minecart, Dec 26: the game's light in painted iron's tone and grain, so
    its ribs, floor panel and rivets stay, checked in the game with `scenarios/minecarts.py`);
  - beams, the end portal and the conduit's spark.
- **Create's entities and helpers:**
  - its entities (7): blueprints, coupling, hats and the glue slime;
  - its checkerboards and glue (6).
- **Small icons:** map decorations (36) and mob effect icons (39). A retint like the interface's would lose the
  effects' colour coding, so these want paint or should stay.
- **Particles:** the game's 227 and Create's 100. Many are tinted by the game as they play.
- **Sky and weather:** sun, moon phases, clouds, rain, snow and the end sky (6).
- **Animated faces still the game's** (13, `animation-plan.md`): the nether portal, kelp and seagrass, the drive
  bearing and wrench cog, and the sculk sensor and shrieker parts. Soul fire and both campfire flames are built from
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
pilot; paint order is Coppermine's eight creatures, then animated textures, the remaining armour, then small
environmental details, each batch priced privately before any spend. The creatures' quote is with Zeke.
