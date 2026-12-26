# What's left for a complete pack (Dec 26)

Counted with `scripts/art/coverage.py` on Test 21. Of the 4,974 textures Minecraft, Create and Coppermine draw, the
pack changes 4,060 and leaves 866 to the game with no plan. Blocks, items, the interface and most mobs are done. What's left falls into three groups.

## 1. Keep on purpose (needs only the owner's nod)

Recording these would stop the audit calling them missing.

- **Coppermine's 27 station plates** (`gui/station`): already finished 192 px illustrations, drawn by the mod.
- **51 paintings:** they're pictures; repainting changes what they show.
- **18 default player skins:** Skin Lab skins are reference only.
- **The grass and foliage colour maps:** changing them recolours every biome.
- **Realms (9), the demo screen, world presets and the credits vignette:** rarely seen.
- **The crosshair (4):** the game draws it inverting what's behind it, so colour would invert too.
- **Transparent layers:** the panorama overlay and the tab header.
- **Font definitions (11):** the pack's own font file covers the text.

## 2. The owner's call, no paint

- **Create's other 28 GUI sheets** wait for a verdict on the three-sheet pilot (Test 20 onward).
- **The title logo** (6 title files): keep the game's, or one in the pack's style (Phase 5).
- **The book's parchment** (Phase 5, one paint request).

## 3. Paint

The paint tool's dry run prices each batch before anything is spent.

- **Coppermine's own creatures** (8 skins): assembly and bench golems, clockwork chopper, dungeon bestiary, ratchet
  marksman, rivet axeman, slag warden and the work belt. They're the most worth doing: the pack's own mobs still
  wear their original look.
- **Armour:**
  - the game's 15 layers, plus the elytra, shield and trident (5);
  - Create's cardboard and diving armour (6);
  - Coppermine's clockwork armour (5).
- **Armour trims:** 72 pattern layers and 8 item overlays. The 15 trim palettes could follow the pack's metals
  without paint.
- **Banners and shields:** 86 pattern masks the game dyes; a cloth grain could go on without paint.
- **Small entities:**
  - boats and chest boats (18);
  - arrows (4), the minecart, experience orb, fishing hook, lead knot and armour stand;
  - beams, the end portal and the conduit's spark.
- **Create's entities and helpers:**
  - its entities (7): blueprints, coupling, hats and the glue slime;
  - its checkerboards and glue (6).
- **Small icons:** map decorations (36) and mob effect icons (39). A retint like the interface's would lose the
  effects' colour coding, so these want paint or should stay.
- **Particles:** the game's 227 and Create's 100. Many are tinted by the game as they play.
- **Sky and weather:** sun, moon phases, clouds, rain, snow and the end sky (6).
- **Animated faces still the game's** (19, `animation-plan.md`): potion fluid, soul fire, campfire flames, the
  nether portal, kelp and seagrass, and the sculk sensor and shrieker parts.

## Questions for the owner

1. Record group 1 as kept on purpose?
2. Create's pilot: build the other 28 sheets, or leave Create's look?
3. Which paint batches, and in what order? Coppermine's creatures first is my suggestion.
