# Animated textures: the plan (#504)

Until Test 5 every animated texture was left to the game: 49 Minecraft blocks, 4 Create blocks, 9 Create fluids,
6 Coppermine machine faces and 3 Coppermine items. This note says how each one is painted, following the methods
of MazeQuestTileLab (read-only reference: `LANTERNS.md`, `TORCHES.md`, `README.md` "Animated materials",
`src/LanternLighting.cs.source`, `src/TemporalSheetEdits.cs.source`). The owner's direction (Dec 25): build the
sheet properly and split it properly afterwards; it will need polish and prompt tuning; glowstone gave the Tile Lab
trouble.

Every method keeps the game's own `.mcmeta`: frame order, repeated indices, `frametime` and `interpolate` are
copied, never rewritten. Each frame is a square of the edition's size, stacked as the game's strip is.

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
| Fixed light | lantern, soul_lantern, sea_lantern, prismarine, magma, crimson_stem, warped_stem, the 12 command block faces, blast_furnace_front_on, smoker_front_on, campfire_log_lit, soul_campfire_log_lit, sculk, sculk_vein, sculk_catalyst_side_bloom, sculk_catalyst_top_bloom, sculk_shrieker_inner_top, sculk_shrieker_can_summon_inner_top, respawn_anchor_top; Create bell_anim, factory_panel_connections_animated, experience_block | about 34 |
| Frame sheets | water_still, water_flow, lava_still, lava_flow, fire_0, fire_1, soul_fire_0, soul_fire_1, campfire_fire, soul_campfire_fire, nether_portal, kelp, kelp_plant, seagrass, tall_seagrass_top, tall_seagrass_bottom, sculk_sensor_tendril_active, sculk_sensor_tendril_inactive; Create's nine fluids | about 60 |
| Texel map | stonecutter_saw, Create saw_reversed; Coppermine crusher_flutes_east/west_active, hydraulic_washing_chamber_front_active, quarry_millstone_active, quarry_roll_active, thermal_exchanger_front_active, item/omni drive_bearing, drive_fixed, wrench_cog | about 11 |

Left to the game: the conduit's wind (an entity effect strip).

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

## Order and checks

1. Fixed light first: cheapest, and the lanterns and lit furnaces are seen in every base. Pilot with lantern,
   sea_lantern, prismarine and smoker_front_on.
2. Texel map for Coppermine's machines, so a running machine no longer flips back to its old art.
3. Frame sheets, piloted on water_still (opaque, tinted grey, tiles) and fire_0 (cut-out, moving silhouette), before
   the rest.

Each finished texture gets an animated GIF beside its master for review. In McBotty, each method is watched over a
whole loop at play distance, in daylight and in the dark: flicker on still parts, grain that crawls, seams that open
between frames, the jump from the last frame to the first, and a lit block switching on and off.
