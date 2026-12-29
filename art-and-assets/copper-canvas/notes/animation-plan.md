# Animated textures: the plan (#504)

Until Test 5 every animated texture was left to the game: 49 Minecraft blocks, 4 Create blocks, 9 Create fluids,
6 Coppermine machine faces and 3 Coppermine items. This note says how each one is painted, following the methods
of MazeQuestTileLab (read-only reference: `LANTERNS.md`, `TORCHES.md`, `README.md` "Animated materials",
`src/LanternLighting.cs.source`, `src/TemporalSheetEdits.cs.source`). The owner's direction (Dec 25): build the
sheet properly and split it properly afterwards; it will need polish and prompt tuning; glowstone gave the Tile Lab
trouble.

Every method keeps the game's own `.mcmeta`: frame order, repeated indices, `frametime` and `interpolate` are
copied, never rewritten. Each frame is a square of the edition's size, stacked as the game's strip is.

## Counting them (reconciled Dec 25)

The README said 182 animated textures; this plan counted 71. The two numbers count different things.

- **182 was every texture `.mcmeta`.** Today's sources hold 181 of them: 80 with an `animation` section, 46 that only
  set `texture` options (blur and clamp), 41 GUI nine-slice files and 14 villager `hat` files. The 182nd cannot be
  rebuilt from today's sources (one file has since been dropped or replaced). Only the 80 animate.
- **71 was the animated blocks and items planned here.** That is 49 Minecraft, 4 Create, 9 Create fluids, 6 Coppermine
  blocks and 3 Coppermine items.
- **The 9 animated textures this plan never counted:**
  - ftbquests `block/barrier`, `barrier_open` and `barrier_open_ctm` (16 frames), and `tasks/input_only` (9 frames).
  - minecraft `entity/conduit/wind` and `wind_vertical` (22 frames).
  - GUI `sprites/icon/trial_available` (6 frames) and `realm_status/expires_soon` (2 frames).
  - `particle/vibration` (7 frames).

  The conduit wind and the GUI and particle strips stay the game's, like the rest of their categories. The four
  ftbquests textures are quest-book blocks the player rarely sees; they stay the game's until the blocks are painted.
- **Classified again, Dec 25 afternoon (80 in all; counted from `FRAME_SHEETS`, `LIGHT_FRAMES`, `ROLL_FRAMES`,
  `LIT_FROM` and `FLOW_FROM` against the game tree, with each texture's master checked):** 52 painted or built from
  paintings, 19 still the game's, 9 outside the plan. (Dec 26: 58 and 13, below.)
  - 3 frame sheets: fire_0, fire_1, water_still.
  - 32 fixed light, every first frame painted: lantern, sea_lantern, prismarine, smoker_front_on, campfire_log_lit,
    crimson_stem, warped_stem, magma, sculk, sculk_vein, stonecutter_saw, the 12 command block faces, Create
    saw_reversed, bell_anim, factory_panel_connections_animated and experience_block, Coppermine item/omni/drive_fixed,
    and the still fluids lava_still, chocolate_still, milk_still and tea_still (soft light, `SOFT_LIGHT`).
  - 4 rolled drums: crusher flutes east and west, quarry_millstone, and quarry_roll (rebuilt to repeat every period,
    `PERIODIC_ROLL`).
  - 7 lit from their idle state (`LIT_FROM`): washer and exchanger fronts, blast_furnace_front_on, the sculk catalyst's
    side and top bloom, soul_campfire_log_lit, soul_lantern.
  - 6 flowing from their still painting (`FLOW_FROM`): water_flow, lava_flow, and Create's chocolate, honey, milk and
    tea flows. potion_flow waits on potion_still.
  - 19 still the game's: potion_still and potion_flow (the description read the potion as a bottle, so it was not
    painted), drive_bearing and wrench_cog (their shapes turn), soul_fire_0 and soul_fire_1, campfire_fire and
    soul_campfire_fire, nether_portal, kelp and kelp_plant, seagrass, tall_seagrass top and bottom, the sculk sensor's
    tendrils active and inactive, the two shrieker inner tops, respawn_anchor_top.
  - 9 outside the plan (above).
  - **Dec 26, built from the painted fire (no paint requests, `art/fire_family.py`):** soul_fire_0 and soul_fire_1
    are the painted fire strips, frame for frame, recoloured by brightness rank to soul fire's palette (84% of soul
    fire's shape lies inside the painted fire's). campfire_fire keeps the game's tongue and light and takes a painted
    fire frame's licks, in the painting's palette; soul_campfire_fire is that recoloured. Create's potion_still is
    the painted water strip re-levelled by rank to the potion's greys, at water's timing (`art/potion_fluid.py`; its
    own frames match no other fluid's), and potion_flow flows from it. 13 are still the game's.
    The campfire's log sheets were also mended (`art/campfire_logs.py`): their paintings drew campfire pictures in the
    log end and the lit underside, and left out the lit bark's char, so the log end is now painted oak and each lit
    frame's bark, underside and coal bed are the unlit painting with the game's char and glow moved onto them.

  Nothing is counted twice. Shared frames are inherited, not painted again: the command blocks' faces share one
  description, fire_1 reuses fire_0's words, and the lit furnace fronts take their idle face's painting.

## What PureBDcraft animates that the game does not (Dec 25)

The owner's question: glowstone moves in PureBDcraft, so is it animated? Not in the game: the game's glowstone is one
still frame. PureBDcraft adds its own animation files. This compares the two by their `.mcmeta` files only: names,
frame counts and timing. PureBDcraft's art was not opened or sent anywhere.

- **Counts.** The game animates 80 textures, PureBDcraft 88 (64x, MC 1.21). 37 are animated in both; 51 only in
  PureBDcraft.
- **Not usable here (36 of the 51).**
  - 22 are alternative styles in its `block_alt` folder, which no model uses.
  - 8 are textures our game version doesn't have: the four copper lanterns, the firefly bush, and PureBDcraft's own
    three torch-flame textures.
  - 6 are GUI, particle and add-on textures.
- **The other way round.** PureBDcraft replaces the 12 command-block faces with still textures; ours keep the game's
  animation, painted. It leaves campfire flames, the respawn anchor top and conduit wind to the game.

**The 15 blocks that apply to our game** (PureBDcraft's frames, ticks a frame, and whether it blends between frames):

| texture | frames | ticks | blends | the kind of motion |
| --- | --- | --- | --- | --- |
| glowstone | 32 | 1 | no | glow |
| redstone_block | 32 | 1 | no | glow |
| redstone_ore, deepslate_redstone_ore | 2 | 40 | yes | slow pulse |
| crying_obsidian | 16 | 4 | yes | glow |
| nether_gold_ore, nether_quartz_ore | 16 | 4 | yes | shimmer |
| netherrack, soul_sand, soul_soil | 16 | 4 | yes | slow drift |
| crimson_nylium_side, warped_nylium_side | 16 | 4 | yes | slow drift |
| dragon_egg | 16 | 1 | no | sparkle |
| furnace_front_on | 8 | 1 | no | fire in the window |
| jukebox_top | 4 | 3 | no | playing |

**Why the current pipeline can't add these by itself.** All three methods above take their motion from the game's own
frames: a fixed-light frame moves colour only where the game's frame differs from its frame 0. These 15 have one
frame in the game, so there is nothing to follow. Each would need two new things:

- a motion source of our own;
- our own `.mcmeta`. Every `.mcmeta` the pack ships today is the game's, copied unchanged.

PureBDcraft's frames are not a source: it stays local and is never traced, edited or sent to the model.

**Options, for the owner to choose (none started):**

- **A procedural glow, built locally from the painted still (no paint requests).** It brightens the painting's own
  light texels over a loop. It suits the glowing ones: glowstone, redstone block and ores, crying obsidian, the
  nether ores, and maybe the dragon egg.
- **The furnace.** The game already animates the smoker's and blast furnace's lit fronts (`LIGHT_FRAMES`,
  `LIT_FROM`), but not the furnace's. A matching flicker needs a motion of our own, like the glow.
- **Paid frame sheets with no game frames to follow**, for real movement (soul sand drift, nylium, the jukebox). That
  is untested: every sheet so far followed game frames.

**Glow trial 1 (owner: "Try the glow", Dec 25).** It ships as its own add-on, `Copper-and-Canvas-64x-Glow-Trial-1.zip`,
to place above the main pack, so it can be switched off to compare. Built by `pack OUT --glow-addon` from `GLOW` and
`guides.glow_frames`, with no paint requests:

- **What it moves.** Only light texels move: each texel's weight rises from a low to a high percentile of the face's
  own luminance. Dark mortar and shadow stay byte-identical. Peaks lean toward a hotter, whiter light; troughs dim
  toward the texel's own shade.
- **Glowstone.** The crystals are regions of the light. Each pulses on its own phase, seeded from the texture name,
  so the block shimmers rather than blinks. Light specks under 12 texels in the mortar stay still. 16 frames, 3
  ticks each, blended (2.4 s).
- **Redstone block.** A wave of light travels over its brighter patches; its dark heart stays still. 16 frames, 5
  ticks each, blended (4 s).
- **Seams.** Regions and the wave wrap with the tile: a crystal the edge cuts is one region, and the wave has whole
  periods across the face. In game, 2 × 2 walls show no seams.
- **`.mcmeta`.** Ours, the first the pack writes rather than copies: `frametime` plus `interpolate: true`.
- **Strength.** The first in-game pass (amplitude 0.16 each) was too faint on the redstone block: a mean change of
  1.7 levels against glowstone's 4.7. It was raised to 0.22 for glowstone and 0.30 for redstone.
- **The still.** `still_edition` makes the still exactly as the main pack does. The refactor that shares it gave
  byte-identical output on eight reference textures, one for each finishing branch.

**Glow trial 2 (owner, Dec 25: trial 1 "almost imperceptible"; wanted a much longer, striking rolling light, and
glowstone without seams).** Delivered as `Copper-and-Canvas-64x-Glow-Trial-2.zip` above Test 8.

- **A rolling band.** A band of the material's own light rolls across every block once a loop. Its front is gently
  bent, and band and bend both wrap with the tile. All blocks show the same frame, so a wall carries long parallel
  bands sweeping across it.
- **Glowstone:** white-gold crests (255, 240, 185) through crystals that settle to deep amber (214, 120, 30)
  between them. The mortar catches 30% of the light. A faint per-crystal shimmer runs underneath. 96 frames of 2
  ticks: 9.6 s, against trial 1's 2.4 s.
- **Redstone block:** an orange-red current (255, 112, 52) on the other diagonal, which half the mortar catches. 96
  frames of 3 ticks: 14.4 s.
- **Colours are the material's own.** A generic "whiter" crest washed glowstone pale cyan, and dimming in a texel's
  own hue greyed its cool white highlights. So `hot` and `dim` name colours per texture.
- **In game** (4 x 3 walls, `canvas-glow-trial3`): glowstone changes up to 27 levels between frames (trial 1: about
  7) and redstone up to 14 (trial 1: about 4). Both walls show no block seams.
- **Seams.** Both stills now tile (`SEAMLESS_FIX`, see `seams.md`). Glowstone's grid was a sliver of the sheet's dark
  gutter on its edges, and the redstone block had a painted bright rim. Test 8 carries the seamless stills too.

## Three methods

**1. Fixed light (one painting, frames composed locally).** For textures whose shape stays put while light or colour
moves: a lantern's flicker, a sea lantern's shimmer, prismarine's colour cycle, magma's glow, the nether stems'
shimmer, command blocks, lit furnace fronts, campfire logs, sculk. Frame 0 is painted like any face. Each other frame
is that painting with its colour moved where, and only where, the game's frame differs from its frame 0
(`guides.state_variant`, the tool built for mob states): texels the game keeps still stay byte-identical, so nothing
shimmers that should not. This is the Tile Lab's `fixed-uv-source-luminance-v1`, extended from luminance to Lab
colour so prismarine's hue shift survives. It costs one request per texture. Requirement: every frame has frame 0's
alpha.

**2. Frame sheets (frames painted together).** For textures whose shape moves: water, lava, fire, campfire flames,
the nether portal, kelp and seagrass, sculk sensor tendrils, Create's fluids. Following the Tile Lab's temporal
sheets: up to twelve frames on one 4 x 3 sheet of square cells with flat dark gutters, the game's frames in the cells
as the guide. The first sheet is the appearance pass; its first frame becomes the permanent master reference. Later
sheets are animation passes: they carry the last two frames of the sheet before as overlap anchors, receive the
master and the game's frames as motion reference, and the last sheet receives the opening frames for loop closure.
Cells are cut by measured gutters, not requested coordinates; ambiguous grids stop. A 32-frame strip takes three
sheets.

**3. Texel map (frames rebuilt from frame 0's painting).** For Coppermine's own pixel-art machines and parts that
turn: each frame texel takes the painted block of the frame-0 texel with the same colour, nearest first, as the
clock and compass frames already do (`FRAME_SETS`, `guides.frame`). The motion is the game's, texel for texel; the
painting supplies the material. One request per texture.

## The textures

| Method | Textures | Requests |
| --- | --- | ---: |
| Fixed light | stonecutter_saw, Create saw_reversed, Coppermine item/omni/drive_fixed (Dec 25: their frames only glint), lantern, soul_lantern, sea_lantern, prismarine, magma, crimson_stem, warped_stem, the 12 command block faces, blast_furnace_front_on, smoker_front_on, campfire_log_lit, soul_campfire_log_lit, sculk, sculk_vein, sculk_catalyst_side_bloom, sculk_catalyst_top_bloom (its ring is texel-sized in game: check it reads at 64x); Create bell_anim, factory_panel_connections_animated, experience_block | 28 Minecraft, 4 Create, 1 Coppermine |
| Frame sheets | water_still, water_flow, lava_still, lava_flow, fire_0, fire_1, soul_fire_0, soul_fire_1, campfire_fire, soul_campfire_fire, nether_portal, kelp, kelp_plant, seagrass, tall_seagrass_top, tall_seagrass_bottom, sculk_sensor_tendril_active, sculk_sensor_tendril_inactive, respawn_anchor_top (its frames change their alpha), sculk_shrieker_inner_top and sculk_shrieker_can_summon_inner_top (the swirl turns: painted once, it would ghost); Create's nine fluids | about 60 |
| Rolled drums (built, Dec 25) | Coppermine crusher_flutes_east_active, crusher_flutes_west_active, quarry_millstone_active, quarry_roll_active (made periodic first) | none |
| Lit from idle (built, Dec 25) | Coppermine hydraulic_washing_chamber_front_active, thermal_exchanger_front_active | none |
| Still to place | Coppermine item/omni drive_bearing and wrench_cog (they turn: frame sheets) | 2 |

Left to the game: the conduit's wind (an entity effect strip).

**Rolled drums (`ROLL_FRAMES`, built Dec 25).** Four running machine faces open on a frame identical to their
painted idle face, and their frames are a drum's flutes scrolling under the face's fixed shading. Each frame is the
idle painting rolled by the game's scroll for that frame (`best_roll`, the shift that best carries frame 0 onto it),
then its colour moved where the game's frame still differs (the shading that stays put). Rows the game barely changes
(under 10 of 255 on average) stay put: the millstone's plain bands shift by a shade nobody sees in game, but their
painting has a curved corner that would slide across the base (seen on the first review sheet and fixed). The
crusher flutes repeat where the game's do (every 8 texels), so they roll without a seam. The quarry roll did not: its painting repeats at no height, and the review sheet showed a hard seam sliding down the face. Its drum is now made periodic before it rolls (below, "Built without paint requests"). Pack checks that each first frame is
still the idle face before using its painting.

## Lessons the still work taught (carried in, Dec 25)

Each of these went wrong on a still texture first; a frame strip multiplies the chance, so each becomes a rule here.

- **Words decide composition, not the guide.** The prompt already said "keep every region exactly where it is", yet a
  sheep described as "a pale woolly mask" came back as one portrait across its head strip, its face two texels off
  its square (the owner saw half a face in game). Saplings described as airy came back as twigs; a bamboo leaf
  described as a plant came back as a whole plant. So each frame's words describe that texture's own state in place
  ("the flame's tip two texels lower than frame 0", "the kelp tip, alone, curling left"), never the subject as a
  picture, and a part (kelp_plant is a stalk segment, tall_seagrass halves) is named `alone` with part words.
- **Say what is wanted, not what to leave out.** Small bamboo leaves worded "no cane, stalk or node bands" came back
  as a cane (case 28). Frame words name the motion and the shape wanted ("the flame narrows and leans right"),
  never "no flicker" or "no smoke", which can plant what they forbid.
- **Describe the layer the game draws, not the creature.** The describer gave a bogged's outer layer an "avoid
  faces" rule when that layer is the one carrying the face, and pictured a villager's face on an armorer's mask. For
  animation: read what each frame actually changes (the per-texel difference from frame 0, as the inventory table
  measured) before writing words, and say where the change is.
- **Measure placement after every paint.** A face drift check (`guides.face_drift`) now compares each painted head's
  front square with the game's at small shifts. Frames get the same treatment: each painted frame against its game
  frame at shifts of up to three texels, plus frame-to-frame registration of the parts that should not move. A
  frame whose best match is off its place is reported, never shipped.
- **Review contact sheets, game left and painting right, with the region outlined.** The head sheet caught six
  faults in five minutes that a list of numbers missed (the chicken's eye on its side has no numeric signature).
  Each animated texture gets a strip sheet (game frames above, painted frames below) and a GIF.
- **Scale each axis on its own.** Masters are square even for a 64 x 32 texture, so crops use separate x and y
  scales; a frame grid cut with one scale lands on the wrong rows.
- **The game's alpha decides.** Cut-out frames (fire, kelp, seagrass) keep each source frame's own alpha; frames are
  never merged into one silhouette. Magenta guide space must never take paint: refill and report spill per frame.
- **Dry runs show one wave.** A painting whose anchor is painted in the same run is listed as waiting even when it
  is current; count requests from the first wave and the new waiting entries, not the whole list.
- **One queue, receipts first.** Frame sheets are paid requests like any other: one paint process at a time, the
  saved response reused before any repeat, no automatic paid retries, workers 1 for anything cut-out.
- **The owner's eyes decide.** Each method is piloted on two or three textures and shown in McBotty before the rest
  are painted; the owner's pack order (the last entry in `resourcePacks` is on top) is checked when a result
  "looks unchanged".

## What is built (Dec 25)
- **Fixed light** (`LIGHT_FRAMES`, `light_strip`): 27 textures. Paint plans now paint their first frame (the
  describer and the painter both see that frame, not the whole strip); pack rebuilds every frame and copies the
  `.mcmeta`. Paint refuses one whose frames change their alpha. The smoker's lit front had been described from its
  strip ("three stacked lit stages") and was reworded for one frame. Waiting on the pilot paint (lantern,
  sea_lantern, prismarine, smoker_front_on) and descriptions for the eight new objects (sea lantern, prismarine,
  magma, sculk, sculk vein, the three command blocks).
- **Rolled drums** (`ROLL_FRAMES`): built and reviewed, no request (above).
- **Lit from idle** (`LIT_FROM`): the washer's and the exchanger's running fronts are their idle front with the
  window lit (under a tenth of the texels change much). Every frame is the idle painting with its colour moved
  where the game's frame differs from the idle face, as a mob state is built. Reviewed on a strip sheet: the
  washer's water churns and the exchanger's bars flicker, both in the painted hand. No request.
- **Frame sheets** (`FRAME_SHEETS`, `frame_batches`, `build_frames`): the pilot pair, water_still and fire_0.
  Each batch is one plan entry named after its first new frame (`minecraft:block/water_still@12`). It paints up to
  twelve cells on a 4 x 3 sheet (1536 x 1024, 341-pixel cells in magenta margins) and finishes each new cell into its
  own master (`TEXTURE@NN`) against its own game frame. Later batches anchor on the first batch and the one before,
  so the paint waves order them.
  - The first sheet is the appearance pass: game frames as guides, plus the style reference.
  - A later sheet is an animation pass: the two retained frames, then copies of the master where the silhouette is
    fixed (water) or the frame's own guide where it moves (fire). It also carries the game's frames as motion
    reference and the first frame as the permanent master.
  - The last sheet of several adds frames 0 and 1 for loop closure.
  - A retained frame that comes back restyled is reported, never accepted.
  - Pack stacks the frame masters as the game's strip with its `.mcmeta`.
  - The words live in `profiles.json` under `frames`.
  - Pilot cost: 3 sheets each for the 32-frame water and fire, so 6 requests, after the `water` and `fire` objects
    are described.
  - Once described, the catalog put water_still on a shared overlay sheet and fire_0 on a lighting sheet like any
    still texture. `frame_batches` copied that `sheet` key into every batch, so `units()` grouped the three batches
    as one sheet and `prepare()` built only the first: twenty of each texture's thirty-two frames would never have
    been painted. The batches now drop the sheet keys (test: a texture planned on a shared sheet still gets every
    frame sheet). Caught on the dry run, before any request; read a frame pilot's dry run for one line per batch.
  - Pilot results (Dec 25). fire_0: every painted frame follows its game frame's silhouette and motion; a few
    one-texel embers came out dull red. water_still: the first paint came back teal on sheet one and lavender on
    sheets two and three, a colour jump at frame 12. `tints()` never tests a texture planned as guided, so water was
    kept in colour although the game tints it. The water description's face now says `"tint": true`; repainted grey,
    the sheets agree and the loop closes (a step of 11 remains at frame 12, against 2 to 6 elsewhere). fire_1 joined
    `FRAME_SHEETS`, since a burning block shows both fire textures. Its first sheet matched fire_0, but its later
    sheets left the top of taller frames unpainted, refilled as flat tan blocks with pink embers. An animation pass
    on a moving silhouette now also gets the `shape` words (paint the subject over all of the guide's silhouette,
    out to its edges). That changed only those passes' jobs, so fire_1's later two sheets were repainted and came
    back whole. fire_0's later sheets were painted before these words: a run that names fire_0 will repaint them
    (two requests), so leave it out unless they need it.
  - Retained frames came back 40 to 90 levels off their approved paintings on every later sheet. They are never
    saved, so this costs nothing, but it shows the painter restyles the frames it is told to keep.

## Built without paint requests (Dec 25, after Test 7)

- **Lit twins (`LIT_FROM`):** four lit faces share their twin's alpha and change few texels, so each is its idle
  painting with colour moved where the game's frame differs.
  - blast_furnace_front_on: 5% of texels change.
  - sculk_catalyst_side_bloom and top_bloom: 2 to 5%.
  - soul_lantern: 13%, and it starts from the lantern's first frame, so it flickers as the painted lantern does.
  - soul_campfire_log_lit follows campfire_log_lit once that is painted.
  - That makes five fewer requests, and none of these faces can clash with its twin.
- **Flowing fluids (`FLOW_FROM`):** water_flow, lava_flow and Create's chocolate, honey, milk and tea flows.
  - The game's flows scroll down the face. Water moves a texel a frame; Create's flows are rolls of their first
    frame, within 1 to 6 levels.
  - Each flow frame is its still fluid's painted frame, tiled to the flow's size, rolled by the scroll that best
    carries the game's flow frame 0 onto it (`best_scroll`, never sideways).
  - Potion is left out: its frames change their alpha.
- **Fluids in fixed light:** lava_still and Create's chocolate, milk and tea stills joined `LIGHT_FRAMES`, painted as
  tiles (5 requests with honey's still face). Shifted texel by texel, as for a lantern, lava's later frames showed the
  game's 16 x 16 squares over the painting. Their colour change is now softened over a whole texel (`SOFT_LIGHT`), so
  the glow breathes across the painting.
- **Quarry roll (`PERIODIC_ROLL`):** its painting repeats at no height, so rolled as it is a seam slid down the face.
  - Its drum is rebuilt to repeat every 8 texels (`periodic_band`): the painting's best stripe period, crossfaded where
    it wraps and stretched to 8 texels.
  - The game rolls a texel a frame for 8 frames, so the step from the last frame back to the first now matches an
    ordinary step (2.1 against 1.1 levels).
  - The idle face keeps its own painting.

## Order and checks

1. Fixed light first: cheapest, and the lanterns and lit furnaces are seen in every base. Pilot with lantern,
   sea_lantern, prismarine and smoker_front_on.
2. Texel map for Coppermine's machines, so a running machine no longer flips back to its old art.
3. Frame sheets, piloted on water_still (opaque, tinted grey, tiles) and fire_0 (cut-out, moving silhouette), before
   the rest.

Each finished texture gets an animated GIF beside its master for review. In McBotty, each method is watched over a
whole loop at play distance, in daylight and in the dark: flicker on still parts, grain that crawls, seams that open
between frames, the jump from the last frame to the first, and a lit block switching on and off.

**Glow and motion trial 3 (owner, Dec 25).** The owner liked trial 2's glowstone band but wanted it quicker. The band
was wrong on the redstone block, which wants trial 1's subtle shimmer, as do the ores. The owner asked me to study
PureBDcraft's sheets for their effects, light and timing, not to copy them. Delivered as
`Copper-and-Canvas-64x-Glow-Trial-3.zip` above Test 8.

- **What the study showed** (local only; nothing traced, sent or shown):
  - **Redstone block:** each crystal facet pulses on one of a few offset beats, about 8 levels, with a still frame.
  - **Redstone ore:** the gems swell together over 4 s, two frames blended.
  - **Netherrack, the nether ores, soul soil and crying obsidian:** light flows along the cracks like heat, and ore
    nuggets stay still.
  - **Soul sand:** ripples travel through each face.
  - **Overall:** every effect is quiet, roughly 6 to 9 levels of change for a typical moving texel, and the
    striking look comes from a whole wall moving together.
- **Glowstone:** trial 2's band at 0.75 of its loop: 72 frames of 2 ticks, 7.2 s.
- **Redstone block:** a per-crystal shimmer, 32 frames of 2 ticks.
- **Redstone ore (both stones):** each gem cluster pulses on its own beat, 24 frames of 3 ticks. Redstone is found by
  its red (`key`), not its lightness, so grey stone highlights stay still.
- **Nether gold and nether quartz ore:** a per-nugget glint, 24 frames of 3 ticks.
- **Soul sand and soul soil:** our paintings have no faces, so these don't borrow the faces idea. A faint soul-fire
  teal glow wells up in the dark pits (`key="dark"`, `glow`), softened so it fades out from them (`soften`, a
  gaussian on the torus), and climbs the face (`rise`). 48 frames of 3 ticks. Soul soil is a little fainter.
- **Grass top** (the owner asked for very subtle, very cheap motion): a gust of wind rolls across the face
  (`guides.sway_frames`, 32 frames of 3 ticks).
  - **The design:** the face splits into its broad shading and its blade detail. Under the gust, the detail leans
    about a texel along the wind and gains a little contrast. The broad shading never moves.
  - **Why not a brightness sheen:** a first try at most 12 levels lined up into a diagonal corduroy across a field
    seen from above (`canvas-grass1`). The texture repeats every block, and distance blurs away the blades but keeps
    a brightness wave. Moving the blades instead keeps each frame's local average, so from afar the field changes by
    about 1 level and shows no stripes, while up close the blades stir.
  - **Cost:** it stays grey, so the biome tint still colours it. The game animates the one texture in the atlas, so a
    whole field costs the same as one block.
- **Checked in game:** 3 x 3 walls of every face show no seams (`canvas-glow-trial4`), and the grass field is shot
  from above and low (`canvas-grass2`).

**Where else this could go, once it's proven.** All candidates are faces the game keeps still. Each costs one
texture, not one per block.
- **Ore glints:** diamond, emerald, lapis, gold, copper and their deepslate forms. Amethyst and budding amethyst.
- **Heat:** light flowing through netherrack's cracks, crimson and warped nylium sides, and magma's cracks (the game
  animates magma, so a redo would replace its frames). Crying obsidian's tears.
- **Cold:** slow glints on ice, packed ice and blue ice, and sparkle on snow.
- **Life:**
  - wind sheen on moss and mycelium, a slow pulse on nether wart blocks and shroomlights;
  - leaves are worth a careful look: they are cut-out and tinted, so this needs testing.
- **Light sources:** froglights, the redstone lamp and copper bulbs when lit, the respawn anchor's glow.
- **Coppermine:**
  - lit machine windows, the glow core, electric lamps and generator bands;
  - active machine faces, for a working hum without block entities.

## Main-pack procedural motion (December 29, #504)

The owner's four Glow Trial overlays established the artistic direction. Trial 4
contains nine 64px animations: glowstone (72 frames, two ticks each), redstone
block (32, two), four ores (24, three), grass top (32, three), soul sand and soul
soil (48, three). All interpolate. Trial 4 revised the four ore paintings from
Trial 3, not the animation timelines. These are our own motion fields; they are
not traced from a reference pack.

On the verified Test 0031 static 64px pack (pipeline
`0387cd9e04275cf75e48077e687cdd5249bae510`, artwork Snapshot 5
`7c5d328565189b6b8c62407f813ae8d83e7b906d`), the surviving generator at
`cb4e2654f1f496367db7a62a9ec5cce737e889fa` reproduces every pixel of every
Trial 4 frame. The original 64px minimum connected-component area nevertheless
eliminates all motion from both soul blocks at 16px. Scale that area by
`(edition / 64) ** 2`, with a minimum of one texel. Do not downsample the
64px strip or change the historic 64px behavior.

Animate the final packed still *after* static consumers and finishing passes.
Only a still freshly produced for an intended target in the current run can
become a strip. This includes affected targets in a selective build, not
leftovers in an output folder. Preserve source non-animation metadata and
never replace a native animation through this route. Refuse wrong frame
dimensions, counts or alpha. `--glow-addon` is retained for historical or A/B
comparison, not required by the main pack.

Qualification checklist:

- Pin the artwork, pipeline, providers and actual packed base. Compare the
  nine PNGs and nine matching metadata files, preserve all unrelated paths,
  and verify the edition's own geometry and frame times. Native animation
  and pack-patch checks remain applicable.
- Measure per-frame alpha and the change across the loop, including the last
  to first transition; confirm the motion did not vanish in a smaller edition.
  Check material seams through the animation, not only the first frame.
- Review single blocks and tiled surfaces near and at play distance under
  matched lighting. Verify actual loaded pack and client logs. A sequence of
  still frames is not an independent normal-speed playback verdict. For
  grass, preserve gray biome tint and stable broad shading; for glowstone,
  keep the rolling light vivid without an artificial seam. These are
  artistic judgments in addition to deterministic checks.
- The local 0031-based previews at 16, 32 and 64px changed exactly nine PNGs
  and added nine metadata entries each, with no removals. All nine move at
  each size after area scaling; the 64px output matches Trial 4. Higher
  editions and the clean producer rebuild/real client need their own evidence.
