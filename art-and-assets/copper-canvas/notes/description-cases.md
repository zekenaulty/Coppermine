# Where descriptions earn their keep

Running notes for [#506](https://github.com/zekenaulty/Coppermine/issues/506), kept while piloting it on [#504](https://github.com/zekenaulty/Coppermine/issues/504). Each case records a failure seen in a painting or in game, what the description layer can say about it, and where it stands. Add new cases at the end.

## 1. The describer misreads the material

**Seen:** the generated mechanical press record called the press stone brick and asked to avoid wood grain. The game's sprites show pale alloy frames around dark stained timber. The side came out as dark metal and the pole as alloy plates.

**Description fix:** set `materials` from what the sprites show, and describe each face concretely ("a riveted alloy frame around vertical stained timber boards").

**Status:** fixed by hand edit and repaint. The describer's instructions now say to name materials from the sprites and never to avoid one that the sprites show.

## 2. An object-wide line leaks onto every face

**Seen:**
- "A dark central press throat" in the object's details gave the press side a central fitting.
- After that was fixed, "the top and the underside both show the I-shaped socket" in `preserve` gave the pole small sockets at its ends.

**Description fix:** a detail of one face belongs in that face's `direction`, or in that face's own `preserve` and `avoid` lists, which `rules()` already supports. Object-wide text should hold only what is true of every face.

**Status:** the throat is fixed. The socket line is now in the top and underside's own `preserve`, and the pole's `preserve` says both ends stay plain. The press faces repaint on the next Create run. The describer is told not to put one face's detail in object-wide text.

## 3. Face lines too vague to steer

**Seen:** "Side view of the narrow shaft", "Top view of the press assembly". The model filled the gap with invention.

**Description fix:** say what the sprite shows: parts, materials, layout, and whether it shows fire, glass or an opening.

**Status:** instructions updated. Every machine record still needs a human read before production.

## 4. An atlas painted as a picture of the object (cogwheels)

**Seen:** the v1 cogwheel and large cogwheel were painted as cog icons. The game's texture is an atlas of flat strips: the wheel plate, the hub, the tooth bars and their ends. In game the wheels rendered as black discs with a magenta bar.

**Description fix (owner's suggestion):** machine details from the game's own model.
- `Sources.regions(texture)` reads every element face's `uv` in the texture's namespace and merges near-duplicates. Its output is the list of rectangles the model samples, each named by element and faces ("Gear up, down").
- With `"regions": true` on a face, the request adds a numbered region legend (Image 2) and the region list. The description then names each region as a physical surface and says which way its grain runs ("Region 3 is the hub's end: end grain with growth rings").
- The describer also receives `model_regions` in its facts.
- Materials are wood only. `avoid` forbids any picture of a whole cog.

**Status:** worked first time (`plans/pilot-506-cogs.json`, three paintings).
- Both atlases came back as wooden surfaces in the right rectangles: end grain on the hub and the tooth tips, lengthwise grain on the bars and edges.
- In game (McBotty scene P3-cogs), the large cogwheel turns as a proper wooden gear where the v1 painting showed a black disc, and the magenta bar is gone.
- The generated records still described a picture of a cog and added alloy; the generator itself had flagged that the sprite is mostly wood. The hand edit naming each region did the work.
- The small cog's texture has an 8×8 patch no model samples. It was left magenta and refilled, and never shows in game.

**Follow-up [#893](https://github.com/zekenaulty/Coppermine/issues/893#issuecomment-8240250919)**

The corrected atlas still put a continuous bright line around the small gear's teeth. Check where the model cuts through the paint. A worn highlight can look like a clipped border when four bars reuse it. In both small models the perpendicular bar turns its broad faces 90°. Follow the grain through that turn, inspect the end grain from both sides and look between the teeth for the exposed plate edge. Keep the intentional square hub border as a control.

From `scripts`, run `python -m art.cog_faces MODEL.json BEFORE.png AFTER.png` for both Create models (`block/cogwheel` and `block/cogwheel_shaftless`). Use the provider model and the actual packed atlas at each tier. Check half-unit bounds before rounding. The tool checks 28 UV assignments and compares 48 paired bar edges in physical order. Some spans are hidden. Do not choose artwork from a colour cutoff or the mean alone.

To distinguish painted trim from filtering, replace the surroundings of a single island with its own replicated boundary in a scratch copy, then repeat the same reduction and sharpening. Here the bright stroke survived, but the green cast weakened. The [comparison](https://github.com/zekenaulty/Coppermine/issues/893#issuecomment-8240131262) led to a local wood extension and separate reduction of four islands. The packer applies it only to the pinned guided painting at 16×, 32× and 64×. A new painting needs its own visual check. The ordinary 128× output remains unqualified. Confirm stopped and turning views in game.

**Millstone [#900](https://github.com/zekenaulty/Coppermine/issues/900#issuecomment-8242172121) — keep the physical rim**

The millstone needs the same visual weight as its base and hopper. The master painted a second cap inside each tooth. The stripe survived isolated reduction. Carrying smooth stone around the ends reduced the mean difference across joins, but lost the edging the owner wanted. Judge the location of the line and the material in context. The small cog's continuous wood is a separate decision.

Inspect Create 6.0.10 `block/millstone/inner` and `block/millstone/item` by element index. Two bars share the name Gear7. Each model uses the same end [9,10,10.5,13] eight times. Check its four edges against [0,8.5,9,10] and [0,10,9,13] in physical order, including the 90° and 180° broad turns. Check that `block/millstone/block` misses the end. In the packed 16×, 32× and 64× sheets the cap is 3×6, 6×12 and 12×24 texels. One lit row meets the dark top return directly. A stripe displaced into the face is a defect. Keep both adjacent strips and every alpha value unchanged. Compare stopped and moving views in game, especially the bright lip. A different painting or the ordinary 128× edition needs separate assessment.

**Open:**
- **UV rotation:** `Sources.regions` can describe turns, but the guided region legend still uses the default that omits them. Show rotations for other assets too. The small cog brief covers its own perpendicular bar only.
- **Unnamed elements:** these appear as "part". Their meaning has to come from the description.
- **A machinery default:** if the cogs come out right, regions may become the default for guided machinery faces. The pole (17 regions) and the press side would benefit.

## 5. State-only faces

**Seen:** the integrated kiln's top was painted with fire, but the game never lights it.

**Description fix:** a face shown in only one state says so ("no fire, because this face never lights"). A lit face and its unlit twin stay matched apart from the light.

**Status:** fixed by hand edit. A face could carry a `state` hint generated from blockstates (lit, powered, open) so the describer sees it.

## 6. Cut-outs that don't register (the oak door)

**Seen:** the owner judged the first door unacceptable: "the blurs add depth and the graphic itself is damaged".
- The painter turned each pane into a recessed, shaded box with a tan back wall and soft shadows.
- It moved the window up, and darkened the door's edges with a blurred gradient.
- The game's cut-out then punched the holes where the panes belong, leaving shaded sills inside them and cutting the muntins and the hinge.
- Code (despill) could only hide this; the fix belongs in the text.

**Text repairs, then reruns:**
1. **Profiles:** every cut-out kind now says magenta is empty space the game cuts away: no shadow, glow, glaze, blur or recess, and crisp edges. The door profile says the magenta squares are holes straight through the door, with no glass, back wall, sill or recess.
2. **Door family:** painted flat and evenly lit: no depth-of-field blur, vignette, cast shadow or darkened edges. Hinges cross only solid wood.
3. **Oak door record:** "lighter in focus" and "heavier shadow" are gone; the panes are holes on the magenta squares.

   Result: the blur and the dark edges went, and the hinge moved to the rail. The panes were still painted as boxes, placed slightly high.
4. **The record chose the guided layout** (`"guide": "guided"` on the face): the enlarged original instead of a bare silhouette. The painter now follows the original's frame and cross bars, and the holes line up. The near-black check fell from 0.99% to 0.28%. A thin sill remains at the foot of the upper panes.

**Lesson:** a silhouette leaves the painter free to design its own window. Where a cut-out's place matters, the description should pick the guided layout. Profiles are now tracked in stale checks (`profiles.json#<kind>`), so changing one flags masters painted since tracking began.

## 7. Animated textures

**Seen:** 182 textures animate through an `.mcmeta`. One square master would freeze them.

**Description fix:** a face can say what moves (flame, fluid, a flashing lamp). The work itself is a profile. Following the lab, it paints one master from the first frame, carries each frame's light changes across from the game's own frames, and keeps the timing exactly. A moving flame is painted as one registered sheet.

**Status:** `paint` skips animated targets and `pack` leaves them to the game until that profile exists.

## 8. Shared textures

**Seen:** the press draws Create's shaft and gearbox. The cogwheel's shaft texture is drawn by both cogwheels.

**Description fix:** one object owns a texture (its name, or name plus a suffix); the rest list it as `shared`. A shared texture is described and painted once, by its owner. `validate` reports a texture owned twice.

**Status:** working. The cogwheel owns `cogwheel_axis`, and the large cogwheel lists it as shared.

## 9. Face fields swapped (full-pack batch)

**Seen:** in the first full-pack batch, 137 of about 650 faces held the description in `part` and only the sides in `direction`, for example `"direction": "north, south"`. The painter still got the words, but in brackets, followed by a list of sides.

**Description fix:** the describer is now told that `part` names the piece in a few words and `direction` describes what the sprite shows, never listing sides. The swapped records were repaired by moving the text back, at no cost; the short label stays on as the `part`.

**Status:** fixed for new records. Masters painted from the old wording are reported stale and repaint as small sheets on their plan's next run.

## 10. A door's own edge texture

**Seen:** Create's andesite door has `andesite_door_side`, an edge strip, as well as its two halves. The door family made every face a door half, so the record failed (`needs exactly one linked lower half`).

**Fix:** a face in the door family with no linked lower half and no kind of its own is painted as an ordinary guided face.

## 11. Shared materials read as objects

**Seen:** a few Coppermine textures are bare materials that dozens of machine models sample: `quarry_band` (43 models), `project_table_copper` (38), `power/power_trim` (22), `quarry_iron` (14).
- The catalogue gave `project_table_copper` to the project table by its name, and the describer called it an atlas of drawer parts. It was painted as a table front with drawers, which would have shown on every machine that uses it as plain copper.
- `quarry_iron` was described with a dozen invented parts (sills, pins, guards, a bearing cheek).
- The same record pass found the project table's felt top painted as a metal mesh.

**Description fix:**
- `quarry_band` and `project_table_copper` are now `"kind": "tile"` faces described as plain sheets that show no object.
- `quarry_iron` is described as what its sprite shows: a framed plate with four bolts.
- The table top is felt.

Before painting, check any texture many models use (count `Sources.textures_of` across blocks): Create's axis, gearbox, casings and Coppermine's materials above.

**Status:** records repaired; `project_table_copper` and `project_table_top` repaint on the next Coppermine run.

## 12. Family and material slips that change how a texture is painted

The family decides a face's kind and whether it paints alone or on a sheet, so a wrong family can repaint a block's whole character. A check of the full batch before painting found:

- **Vanilla blocks in the Create and Coppermine machinery families.** 15 objects, including the blast furnace, brewing stand, grindstone, structure block and sculk sensor, would have carried clockwork-machine wording. They moved to `architecture.furnishing` or `mechanisms.redstone`, and the two minecarts to `items.goods`.
- **Opaque blocks in `flora.plants`.** 23 blocks, among them coral blocks, wart blocks, mushroom blocks, hay, dried kelp and sponge, would have painted as cut-out sprites. They moved to a new `flora.blocks` family: solid growth, edge to edge.
- **Cut-outs in solid kinds.** 38 faces with real transparency sat in tile, face or layout families: trapdoors, ladder, scaffolding, pointed dripstone, the grass overlay, the path side, Create's table cloths and brackets. They are now `"kind": "guided"` faces, so the guide shows their empty space. Glow lichen is a silhouette. Leaves stay tiles, because the game cuts their holes.
- **Wrong materials:**
  - iron ore had copper (verdigris words), so it now has iron;
  - chiseled sandstone, bone block, dripstone block and the beacon had end stone;
  - the zinc ores had crystal.

**Check before a paint run:** list objects whose family namespace differs from their own (vanilla in `machinery.create`), and textures whose transparency doesn't match their kind.


## 13. The shared identity leaks into each face (full-pack review)
A record's identity line goes into every face's prompt. When it names another face, the model paints that face's feature here as well:

- **Log sides with end rings.** The birch, cherry, dark oak, jungle and mangrove logs said "…bark on the sides and growth rings on the ends", so their sides grew sawn ends at the top and bottom. Two tops did the reverse and painted a log lying on its side.
- **Furnace sides and tops with fire openings.** The furnace identity described its front's openings and flame.
- **Snow on the plain grass side.** The grass block's identity mentioned its snowy variant.
- **Campfire logs on fire.** The identity named the central flame.

**Repair:** a face-level `avoid` that names the feature and says what the face is instead ("this face is the trunk's length, edge to edge, and stacks seamlessly"). Face-level words reach only that face's prompt, so the record's other faces stay current and are not repainted.

## 14. A texture painted as the object it belongs to
Some textures are a surface that the model wraps or fills, not a picture of the object. Painted from the object's identity, they came back as the object itself:

- the composter's compost fill came back as a whole crate;
- the dragon egg's shell came back as an egg on a background;
- the pumpkin side came back as a row of pumpkins;
- Create's connected window sheets came back as bookshelves.

**Repair:** say what fills the square: "only the compost surface inside, filling the shape edge to edge", or "every cell is the same iron-framed window".

## 15. A tile with a direction needs its own layout
A `tile` kind sends only a grey square. That's right for stone and soil, which repeat evenly. It's wrong for a side that has a band along its top, such as grass, snow or nylium over dirt; that face came back as stripes and checks.

**Repair:** such faces now paint `guided` from their own sprite, with `"wrap": "x"`. Their painting is quilted left to right only, so neighbouring blocks still join while the top band stays on top.

Grain also needs words. Basalt and bone block sides run vertically, and polished basalt's top is nested squares. The tile kind can't show either, so the description must say it.

## 16. Inherited layouts
The planks family is a `layout` kind, and its boards guide went to every face filed under it that had no kind of its own. The birch trapdoor and note block came back as plain boards, and the chiseled bookshelf's side and top came back as shelves. These are now `guided` from their own sprite. When filing an object under a layout family, check that each face really is that layout.

## 17. Colour the game adds
- **Tint.** The game colours leaves, grass, ferns and stems, so their sprites are grey; the painting must be grey too. The vanilla leaves carry two to four levels of colour noise, so the exact-grey test missed them. They were painted orange, and the foliage colour was multiplied over it. A nearly grey vanilla texture that a model face draws with a `tintindex` is now treated as tinted.
- **Overlays.** The potion bottle's liquid comes from a tinted overlay, so the base bottle must be empty clear glass. Painted with liquid, it would tint every potion.

## 18. Magenta read as a colour
The guide shows empty space as magenta. Two kinds of texture came back magenta:

- **See-through pixels.** The weathered iron windows' glass, Create's signal glows and the breaking-crack stages are partly transparent. The guide showed those pixels as magenta, so they were painted magenta. They are now shown over neutral grey; fully clear pixels stay magenta.
- **Glass in an item.** A few items with clear glass (Create's glass door, the splash potion, wheat flour's underside) painted the backdrop as if seen through the object. A face-level `avoid` says magenta is never a colour of the object.

A scan of every master finds these: count magenta-hued pixels that the original sprite does not have.

## 19. Frames the game switches between
The clock (64 frames) and the compasses (32 each) are one item drawn as one of many numbered textures. Painted separately, each frame got its own dial and needle, and the item flickered as it turned. The pack now composes them from the painted first frame: the case stays painted, the painted hand is filled over, and only the pixels the game moves change, taken from the game's own frames. Any future frame set needs the same treatment. A description can't make 64 paintings agree.

## 20. "Keep exactly" outweighs "Avoid"
The repair in case 13 (a face-level avoid against sawn ends) didn't hold for the birch log. Its side prompt still mentioned cut ends seven times: in the bark material, the wood family, the subject, its art direction, and the record's "Keep exactly: … cut wood on the top and bottom; pale circular growth rings on both end faces". The keep list describes the whole object, yet it reaches every face, and the model treats "keep exactly" as stronger than a closing avoid.

The same leak painted the copper project table's bare-copper face, whose own words say "one even tone, no drawer", as a cabinet with drawers.

**Repair:** a face marked `"alone": true` paints from its own words. The record's subject and its whole-object keep list are left out; materials, family, the face's words and its own keep and avoid lists remain, and so do the record's avoids. Other faces of the record keep their prompts, so nothing else repaints.

**Give an alone face positive words too.** Without the subject's painting directions, the first birch trial copied the guide's pixels as square blocks and invented magenta squares. Each alone face now has a keep line in its own words ("bark furrows painted from scratch along the guide's stripes, never square blocks") and an avoid against magenta on solid textures. With those, birch and oak came out as clean, seamless bark.

## 21. Objects and views where a flat face was asked for
A ranking of every guided face by how far its painting departs from the game's layout, plus a ranking of tile faces by large shapes, found these (Dec 23):

- **Solid objects in perspective:**
  - pointed dripstone painted as a lit cone on a backdrop;
  - Create's valve handles painted as bevelled blocks;
  - the pinion's striped underside painted as a studded disc (the describer misread the stripes as a disc);
  - the composter's underside painted as a crate full of compost.
- **Another face's view:** the purpur pillar's top got flutes below it, the dirt path's top got a side band, and the mycelium and podzol sides repeated their crust band down the face.
- **Light:** Create's limestone came out lit in the centre with dark corners, so it would show a grid in a wall.
- **Layout lost:** the polished stones, painted as tiles from a grey square, lost their bevelled frames and read as plain stone. They are now guided.

Repairs are face-level words, plus `guided` (and `"wrap": "x"` for the crust sides). The polished and pinion repairs also edit their records. The scans are quick to rerun after a paint wave; see the commit that added this case.

## 22. Squares copied from the guide, and strips painted as objects
- **Grid copies.** Where the game's texture draws a curve or diagonal as a staircase of pixels (glazed terracotta swirls, the emerald block's bevels, ore gems), the model sometimes painted the staircase itself under a paint texture. `finish` now reports a grid score; see `related-projects.md`. The repair is a face-level keep line: "paint the curve, swirl or slanted edge it stands for, in the same place".
- **Edge strips.** Create's door-side textures are stacks of thin edge strips with magenta gaps. Because their records describe a door, four of them came back as whole doors with windows, hinges and handles, cut into strips. They are now `alone` (case 20), with words that each band is a strip of the door's edge.

## 23. Refusals come from the words around a face
The image model refused TNT's side and two sheets of Coppermine gun parts for `safety_violations=[violence]`. `copper_canvas` records a refusal in `refused.json` with that category, plus a ledger row at $0.

- **TNT.** The describer's subject called it "a compact explosive crate", "dangerous" and "hazardous from the fuse mark", and every face's prompt carried those words. Lumina painted the same side without a refusal from its own words only (#504). The side is now `alone`, with a keep line for the lettering already in the guide, and it painted cleanly.
- **Guns.** The shotgun sheet's prompt said "gun" 30 times and "weapon" 14, and the mixed sheet showed flintlock shapes in its guide. One part, the body, was tried alone, on its own and from its own words, and was refused again, as `illicit`.

**Two kinds of refusal.** A refusal of the words comes back within seconds (TNT: 21 s) and repeats; the description needs repair. A refusal of the finished image (`moderation_blocked`, 50 to 125 s) is not repeatable: Lumina's identical retry of the shotgun passed (#504). `copper_canvas` now sends a safety-refused request again unchanged up to twice more, and records each attempt (`refused-N.json`, a $0 ledger row; whether a blocked image is billed is not reported).

**Gun parts, Dec 23.** Painted alone and individually (`"individual": true`, outside sheets), each direction opening with "Game asset art for the Coppermine Minecraft mod's Copper & Canvas resource pack, one inventory sprite", as Lumina's first-try pistol did. Eleven of twelve passed: eight on the first try, the body on its second, cock_up on its third, double on its fifth. The double barrel was refused seven times across three calls and keeps Coppermine's texture. The words describe the parts as they are; they are not adjusted to hide what the parts are.

**Check after a describe run:** look for subjects that dramatise, such as danger, harm or weapons. A face rarely needs them, and they reach every face of the record.


## 24. A top painted as a side shows as a zigzag in the world
The first McBotty scene of Test 1 showed every grass field as a green zigzag, like parquet. The grass top had been painted as a side view: blades over a soil band. The game turns grass tops at random, so the bands of neighbouring blocks met at right angles. Its avoid line ("a fine even carpet of short grass blades") had not been enough against the record's subject, a grass block with dirt sides. Podzol's top had the same band.

Both now paint `alone`, with a keep line for the surface "seen from directly above … edge to edge, the same in every direction" and an avoid naming the zigzag. Farmland's rows stay: they are its furrows.

**Check after a paint run:** compare the spread of row brightness with that of column brightness on each square block face. A top that is far more banded than its game texture has probably been painted from the side. Only a scene shows the zigzag; a single tile looks like an ordinary side.


## 25. Cut-outs painted on a ground show it as a haze
The owner saw wheat blurred in Test 3 (#504). Cut-out plants were painted on a ground and the edition cut the painting with the game's blocky 16 px shape, so the painted ground filled the shape between the stalks. A survey found 1809 of 1882 cut-out masters had lost the guide magenta that would have shown the problem.

Plants (`flora.plants` silhouettes) are now **sprites**: asked for with the images API's transparent background, one request each, and cut to their own painted outline within the game's shape grown two texels (`guides.sprite_alpha`). Editions resize them with premultiplied alpha and cut at half, as the game's cut-out layer does (`guides.sprite_edition`). Lessons from the pilots and the full run:

- **On a sheet** with a transparent ground the model composes its own sheet and moves subjects off their cells (bits from the row below, a missing tulip head). Sprites are painted alone.
- **Alone, a crop described as growth stages** painted every stage in a row, with a harvested sheaf beside them. Sprite words now ask for one subject over its shape, with no growth row or item beside it.
- **Not every plant texture is a sprite** (`catalog.sprite_shaped`). A texture any model maps in small pieces is a layout (cocoa pods, turtle eggs, small dripleaf, potted azalea, pink petals), and a shape that fills most of its box is a face (azalea and cactus sides, the sunflower's head, a lily pad). Painted as one free subject, these drew a whole plant somewhere in the frame. A growing stem's partial strips are full width, so stems stay sprites.
- **Words that ask for thin, airy, sparse growth** paint hair-thin wisps that cover a sixth to a third of the game's shape. This hit flax, which lost its flowers, and the cobweb, whose words asked for "broken, uneven linework" and "no center ring" against the game's radial web. It also hit the hanging plants. The game draws cave vines as a dense leafy column, weeping vines as two broad red strands, twisting vines as one broad stalk and hanging roots as a full-width curtain, but their words said slender, airy and mostly open space. Their words now ask for stalks, strands and threads as many and as broad as the shape shows, one sprite pixel or more each. Most plants whose words say thin (wheat, flowers, saplings) still painted well, so the words alone are no test. Kelp's item icon, described as "a thin kelp frond", came back as a slim twist across the game's broad diagonal blade (41%). The describer's instructions now ask it to describe a cut-out's strands as broad as the sprite draws them.
- **A face on a sheet paints the record's subject.** The sunflower's front cell, under the record's "a tall sunflower plant", painted a whole plant inside the round head, and its top grew a small bloom. Both faces are now `alone` (case 20), with words for the head filling its disk and for a bare stem. Their repaint changed the record, so the back and the bottom were repainted too, and each drew the whole plant in its turn. Every face of a record that shows only a part of its subject needs `alone`, not just the one that went wrong first.
- **A bent stem lost its bend.** The attached melon and pumpkin stems rise up the middle and turn sharply left to the fruit, but their words spoke of a "hooked top" and a "lateral spur", and both painted an upright stalk. Their words now give the shaft, the bend and the arm to the edge.
- **Requests run longer** (median 137 s against 85 s). Two workers lost a third of them to connection resets; one worker lost none.

**Check after a sprite run:** finishing a sprite now records its cover, the share of the game's opaque area it covers in an edition (`guides.sprite_cover`), and prints a check line under 45%. Also measure loose fragments and spill beyond the shape, and look at the flagged ones beside the game's texture.

## 26. Full blocks filed with items are painted as icons
A family's kind applies to every face of its records. `items.food`, `items.goods` and `items.materials` paint `silhouette` (an icon filling the shape), so the full blocks filed there were painted as objects: the melon's side as a rounded fruit with darker edges, the sniffer egg's six faces each as a shaded ball, the cake's side with a cut sponge inside. Honey, redstone and wet sponge blocks happened to come out flat.

Their block faces now carry `"kind": "guided"`, as the pumpkin's do, with flat-face words (case 21): each texture is one flat face that runs on into the next block, with no rounded outline or darker rim.

**Check after a describe run:** list block textures whose family paints `silhouette` and whose game texture is mostly opaque.

## 27. A plant's part painted as the whole plant, and saplings painted as twigs
The owner's Test 5 pass (Dec 25) found saplings that looked untouched and sugar cane painted as one solid plane. A side-by-side of every plant sprite against the game's found three causes.

- **A sprite face of a many-part record paints the record's subject** unless it is `alone` (the sunflower in case 25 was the first). Bamboo's leaf textures came back as whole bamboo canes with leaves, both dripleaf stems with their leaf on top, both peony halves as a whole peony (so the tall plant showed two), the pitcher crop's halves as whole plants in soil and the spore blossom with a ring of leaves its base texture already draws. Each part is now `alone`, and its words say what it is and name what another texture draws ("no cane, stalk or node bands; the cane is drawn by another texture"). The describer had also read the pitcher crop's side halves as top-down rosettes.
- **Saplings were described as thin, sparse, delicate young shoots** ("not a bush", "do not fill the empty spaces"), and painted as twigs covering half to three quarters of the game's shape, where the game draws a leafy clump. They passed the 45% thin check. Their words now ask for leaf masses as broad as the shape, covering most of the square, on a short stem.
- **Sugar cane's words called its block texture a repeating side wrap.** It is a cross of two planes showing three or four separate reeds with gaps between them, and it came back as one solid wall of canes. Its words now ask for separate reeds with empty space between every one.

**Check after a describe run:** list sprite faces of records with more than one face that are not `alone`, and read each one's words against its game texture: a part (a stem, leaves, one half of a tall plant) needs `alone` and words naming what it leaves out. A cross-model plant described as a "wrap", "panel" or "repeating side" has been misread as a block face.

## 28. A face drawn off its square, a face on a layer with none, and a negative that plants what it forbids
The owner saw a black sheep in game (Dec 25) whose face was "only half there". A contact sheet of every painted mob's head unwrap (game left, painting right, the front square outlined) found six faults, and the first plant repaints found a seventh.

- **A head described as a picture is painted as one.** The sheep's head was "a pale woolly mask" on "a white-faced sheep": the model painted one woolly sheep's head across the head's strip, its face two texels right of the front square and nearly twice as wide, so only part of it shows on the model and the rest wraps onto the side. The bogged's skull and the chicken's eyes (one on the side) did the same. The prompt's "keep every region exactly where it is" did not stop it. The words now say what each face of the head is: the front square is the bare face filling that square with its features where the game puts them, and the sides, top and back are plain, each painted as its own flat square.
- **The describer described the creature, not the layer.** The bogged's outer layer is the one carrying its face (two pale-green eyes and a mouth), yet its words said most of the head was transparent and its avoid list forbade faces, so the overlay came back as a smear with no eyes and the bogged had no face in game. The armorer's and fletcher's profession layers hold only a welding mask and a cap brim, but their words pictured the villager's face there, and the paintings added a second face on the mask and a small face on the brim.
- **Naming what to leave out can plant it.** The small bamboo leaves were reworded as "a few bamboo leaves and nothing else ... no cane, stalk, stem or node bands" (case 27) and still came back as a cane with leaves. Their words now describe only the shape wanted, without the plant's name or the parts to leave out.

`guides.face_drift` now runs on every painted head when its master is kept: it correlates the front square's light-and-dark pattern with the game's at shifts of up to three texels across and two up, and reports a face whose best match lies off its square (the sheep: -0.07 in place against 0.26 two texels right). It cannot see an eye moved to a corner of its own square, so the contact sheet stays.

**Check after a describe run:** for each entity layer, read its game texture's head front: if the game draws a face there, the words must place it on the front square; if the game draws none (a hat, a mask, an overlay that is empty there), the words must say this layer has no face. For a part sprite, describe the shape wanted, and leave out both the whole plant's name and the parts it should not show.

## 29. A name that means a different thing to the model, and a strip described as one picture (Dec 25)

- **A plant named after another plant.** The pitcher crop's lower stages were worded "the lower half of a growing
  pitcher plant", and both came back with brown cupped pouches. Those are the traps of the carnivorous pitcher plant,
  which the game's plant (the sniffer's pitcher, a fan of leaves under a purple trumpet flower) does not have. Their
  words now say "a tall crop" and describe the fan of leaves; the name stays out of the face words. The mature top
  stage kept its name and painted the right flower, because there the flower is the subject.
- **An animated texture described from its strip.** The describer saw the whole strip of an animated texture. The
  smoker's lit front was described as "three stacked lit stages of the same front face", and the stonecutter's saw as
  "three stacked pale metal saw forms". The painter now gets the first frame alone, so a face painted from those
  words would have stacked three copies into one square. Both were reworded from their first frame. The describer
  now sees that frame too (`Sources.image`).

**Check after a describe run:** search face words of animated textures for "stacked", "stages", "frames" or "three";
and for a plant or creature named after something else (pitcher plant, snapdragon, bat flower), describe the shape
the game draws rather than the name.

## 30. Small heads painted as portraits, a face moved onto another part, and two checks that could not see it (Dec 25)

The mob run's first forty paintings, on the head contact sheet:

- **Small heads painted as one portrait.** All eleven cats came back with one cat face across the head's strip: the
  eyes on or across the front square's edges, whiskers running onto the sides, and ears painted on the head's top
  although the ears are their own boxes. A cat's front is five texels by four, with the game's eyes at its corners,
  so a face only a little wider puts half an eye on the side, the sheep's fault (case 28) again.
- **Parts painted where the game has plain skin.** The axolotls drew their gills on the head's sides, and the gold
  one a crown of gill petals on its top. Lucy got outstretched arms and hands along the body's side strip, and the
  blue one two feet on its back. Lucy's preserve line asked for "the readable front-facing creature layout", which
  is a picture. Their words now give each face of the head and body its own flat panel of plain skin.
- **A face moved onto another part.** The chicken, reworded in case 28's pattern ("the front square is the
  chicken's face: a small dark eye in each of its two upper corners ..."), came back with a plain feathered front
  square and its eyes painted on the beak's box, above the wattle. The face legend labels every face, yet the
  painter put the face where the subject words place the front of the head ("the beak projecting from the front
  of the head"). Words alone did not hold the face on small heads. The chicken and the black cat are the first
  pilots for the face-work sheet on a whole skin (`"facesheet": true` on the face): every face in its own cell,
  so no portrait can span two of them. The villager A/B found that sheet loses a garment running across faces;
  fur and feathers carry less of that.
- **Two checks that could not see it.** `face_drift` flagged the black cat, ocelot, Siamese and cyan axolotl but
  passed the faceless chicken (0.45 in place: on a front five texels wide, a plain painting still correlates with
  the game's light and dark). A prototype that correlated the game's front at larger scales, to find a face
  painted too wide, picked scale 1.0 for good and bad cats alike. The head contact sheet stays the check.
- **A global finishing rule tried and dropped.** The skeleton's head-bottom frame (one grey texel around a hole)
  kept a faint purple cast, (107, 88, 110), that despill does not count as magenta. Capping such casts beside
  every cut-out would have changed 884 masters, and 452 when limited to the game's neutral texels, most of them
  painted purple on purpose (netherite's sheen, potions, the end crystal). A fault on one texture is fixed on that
  texture.

**The face-sheet pilot (Dec 25, six mobs).** On the face sheet the face came back inside its square on the black cat,
the chicken (eyes in the upper corners, the beak and wattle painted on the front below them), the sheep (ears on the
sides, where the game has them), the grey wolf and the witch. The witch's earlier painting had rebuilt the whole
layout around an old man's portrait. The reworded axolotls, painted the ordinary way, also kept their faces on the
front, though the cyan and Lucy still put gills on the head's sides and the gold its crown of petals on the top.
Two things the pilot did not fix:

- **Each cell its own portrait.** The black cat's two head sides each came back as a cat's head in profile, with
  its own ear and eye, and its back as the back of a cat's head with ears. A cell labelled "head, left side" reads
  to the painter as a request for a picture of the head from the left. The cats' and rabbits' words now say the
  front square holds the whole face and the sides, back and top are plain fur, because the ears are their own boxes.
- **The parrots were never the painter's fault.** The blue parrot came back lavender on the face sheet too, with
  "73% refilled" reported. Its raw return was a deep cobalt bird with a yellow eye patch, and the other four
  parrots' returns were as clean. The finish made them pale. A parrot's game texture is opaque white off the model,
  70% of the sheet, and calibration took its target colour from every opaque texel, so it pulled each bird toward
  white. The checks counted that white too. Entity skins are now measured where their model's boxes show them
  (`canvas_guides.on_model`), and the five parrots were refinished from their saved returns with no new request.
  Look at the raw return before rewording: a fault the finish adds is invisible in the words.

`face_drift` flagged the face-sheet cat (-3,-1 against its game face) with the face centred in its square, so on a
face-sheet painting its flag is a prompt to look, not a verdict. The rest of the run on the contact sheet: four
rabbits (black, salt, toast, white splotched) with eyes on the sides or a cat-like face off-centre, and eight of
the nine wolves with one wide wolf portrait across the head. Those, the other ten cats and the zoglin (tusks across
the face) went to the face sheet next.

**Check after a batch:** build the head contact sheet for every mob whose head front is under eight texels wide and
look at each one: eyes inside the front square, nothing face-like on the sides, top or a neighbouring part, and
separate boxes (ears, gills, beak) not painted again on the head. On a face-sheet painting, look at the side and
back cells as closely as the front: a profile there is the same fault one cell over.

## 31. A clear texel's hidden colour lit a whole model (Dec 25, Test 6 in game)

The Ender Dragon rendered solid glowing magenta in McBotty's boss hall, and the phantom pink, while both textures
looked right on every contact sheet. The game draws eyes layers (the dragon's, the phantom's, the enderman's) with
additive blending and no alpha test, so a texel's colour is added even where it is fully clear. After the finish
applied the game's alpha, the clear texels of those layers still held the guide's magenta, (233, 0, 247) on the
dragon's. Contact sheets composite alpha first, so they cannot show it. `pack` now writes black under every fully
clear texel (`blacken_clear`), as vanilla does; Minecraft's mipmaps take colour only from texels that are not clear,
so nothing else changes. Test 6 had 2,258 such textures; the dragon and phantom were dark again in the next shot.

The first re-shoot still showed magenta because the QA client loads a copy of the pack taken by `coppermine_client.py
packs`. Re-run `packs` after changing an edition, and check the client's copy before trusting a shot.

**Check after a batch:** an emissive or overlay layer is judged in game on its model, never only on a sheet.

## 32. Masked repair: repaint only the faulty texels (Dec 25, owner approved)

Small faults in approved masters were being fixed by repainting the whole texture, which risks the parts the owner
already liked and pays for all of it. `copper_canvas.py repair SPEC` (art/repair.py, from the Skin Lab's refinement)
sends one request with a work sheet of the faces involved and an aligned black-and-white guide, white where the model
may repaint. Whatever comes back, only the selected texels are copied into the masters; every other pixel and the
alpha stay byte-identical. Specs live in `repairs/` (the selection in game texels or model faces, `show` to limit the
context faces); `--max-requests 0` (the default) only writes the work sheet and guide to `review/repairs/NAME` to look
at first. The repair is recorded on the master, and a refinish from the same painting applies it again.

First six repairs, one request each:
- **fire-0-tongues**: frames 16 to 19's loose tongues and flame tops. The model repainted the whole sheet as glowing
  fire with smooth outlines, which did not matter, since only 102 texels came back: pink texels 17 to 2, flat 16 to 7.
- **skeleton-heads**: the skeleton's head-underside ring lost its purple corner. The same look found the stray's skull
  painted across its right, front and left faces (case 30's portrait fault); its sides are now plain frost.
- **cat-head-sides**, **wolf-head-sides-1 and -2**: ears off the head sides and tops of six cats and eight wolves. One
  face of 28 (the striped wolf's right side) kept a dark wedge; a second one-face repair (**wolf-striped-right**)
  naming the wedge cleared it.

Lessons: the guide works when the selection is whole faces or clear shapes; name a leftover feature in the words
("the dark wedge is a leftover ear") when a first pass keeps it; check the selected cells, not the response sheet,
because the response is free to wander outside them. A face painted on the front's top corners (wolf ears) is left:
the front was approved.

## 33. Painted duplicates of modelled parts (Dec 25, owner's Test 7 remarks, then an audit of every entity)

The owner saw the wolves' painted ears on the front of the head beside the modelled ears, and the earlier approval of
the fronts did not cover them (case 32 had left them). The camel showed the sheep's fault: a face in the wrong place.
Both were taken as classes. A contact sheet of the 105 entity textures whose models have separately modelled ears,
snouts, beaks, horns, gills, tendrils or noses put each head's front, top and sides beside each feature's own faces,
game texture against painting. It found the same mistake in several shapes: the painter draws a whole portrait or a
whole animal part on the main box when the model builds that part from its own box.

- **Ears on the head:** wolves (front's top corners, all nine coats), horses, donkey and mule (head top), three
  llamas (along the muzzle's top and underside) and the brown llama (head block's top), piglins (head sides).
- **A face on the wrong box:** the camel's full face on the front of its upper neck, below the muzzle block; its muzzle
  carried a bridle buckle, and a strap and buckle were painted round its left front foot. The llamas' eyes sat on the
  muzzle's sides as well as on the head block. The cod's eye was on the tip of its nose block, with none on its head.
  The polar bear's muzzle front was painted as a paw.
- **Gills on the head:** axolotls cyan and lucy (head sides), gold (a gill fan on the head top).
- **Tack on bare horses:** every horse texture (all seven coats, zombie, skeleton, donkey, mule) had a halter painted
  on its head and muzzle. The game adds the halter as its own pieces only when saddled, so every wild horse looked
  bridled, and a saddled one would wear two.
- **Left as they are (mostly hidden, or minor):** the chicken's painted beak and wattle and the villagers', witch's
  and pig's painted noses and snouts lie behind the modelled ones. The fox's eyes straddle its head's corners, and
  read as eyes in game. Two parrots have small beaks on the head front, the chestnut wolf's ear fronts carry a tiny
  face, and the gold rabbit has a faint ear shape on its head top.

Fixed by masked repair (case 32), 14 requests: wolf-front-ears-1/2 (the top two texel rows of each front), camel-face,
llama-snouts, llama-muzzle-strips, horse-tack-1 to -6 (the eyes left out of the selection), small-heads-1/2. The first
llama pass took the eyes off the muzzle but kept the ears on its top and underside: a second pass describing those
strips as plain fur running along their length, without naming what to remove, cleared them (case 28's rule).

**Check for every entity painting:** list the model's separately built parts (entity-uv.json rigs) and compare each
main face with the game's. A feature the game paints only on its own box must not appear on the main box. Tack,
harness and decor that the game draws as a separate layer or only when equipped must not be painted on the body.

## 34. The coverage review: classes of fault no earlier check had looked at (Dec 25)

The coverage ledger marked 1,585 edition textures as unevaluated: painted or inherited, but never looked at on a
sheet, in game or by the owner. All of them went through contact sheets (game beside edition at 72 px, 20 pages),
a colour-cast scan (Lab mean against the game's) and a guide-magenta scan. 284 were defective, in 17 groups; the
other 1,301 were recorded as visually reviewed (evidence events of 09:40).

Most faults fell into classes, and most classes had a deterministic fix at pack time, with no paint requests:

- **Partial dyes recoloured whole.** Create's dyed post boxes, belts, seats, table cloths, toolboxes, valve handles
  and sails dye only some texels; a whole-texture recolour blotched the rest. `MASKED_DYES` recolours only where the
  game's dyed and base textures differ. The valve handles had been painted as gems and are now dyes of the white one.
- **A state's light recoloured with its body.** Weathered and oxidised copper bulbs, lit or powered, took the green of
  the weathering on their glow. `GRAFTS` paints the body from the weathered bulb and the light from the plain one.
- **Overlays the game tints.** Destroy stages, the water overlay and redstone dust came back coloured; the game
  multiplies them, so the pack writes them grey (`GREY_OVERLAYS`).
- **Colours from misread words.** The slime block came back olive, the superheated blaze flame purple, a generator band
  copper. `COLOUR_FIX` takes the game's colour with the painting's shading. The signal lamps' lenses were described
  as magenta crystal: words rewritten, repainted, and their colour taken from the game's texels.
- **Small parts and glass.** Coppermine's armour, flintlock, shotgun and omni-tool parts (40 opaque texels or fewer),
  the potion bottles and glow lichen take the game's colour per texel (`texel_colour`), keeping painted shading.
- **Guide pink at edges.** The warped window and trapdoor, wheat flour and the spyglass kept magenta from the guide:
  a wider pink mask despills them (`FRINGE_FIX`). The flour's remaining mauve band turned out to be a cutout fault, not
  spill (section 6 of `automation-handoff.md`): the stepped game alpha keeps guide ground opaque under the flour.
- **Lettering.** The light block item's level digit came back faint grey; the game's pixel digits are stamped back.
- **Faces painted as objects.** The anvil's top as an anvil, the cactus bottom as a cactus, the honeycomb block as a
  glowing slab, the jukebox top without its slot: words fixed (`alone`, flat surface), repainted one by one.
- **Unpainted or misplaced parts.** The cocoa pods' tops were left as guide magenta; the potted azalea bushes had a
  pot painted inside them; the pitcher crop's bottom face was a whole plant. Masked repairs, except the azalea trunks:
  two passes still returned a pot (the trunk's stepped outline reads as one), so the pack takes the game's trunk
  colours instead (`TRUNKS`).
- **Found on the Test 8 recheck (low severity unless noted).** Frogspawn's grey-brown eggs came back pink-violet; they
  now take the game's colour per texel (`TEXEL_COLOUR`). Left open: the three turtle-egg stages paint a grey-white
  haze in their top cells (the egg tops) instead of shell, and Create's reversed saw blade is a plain white dome,
  without the game's checker glint.
- **Wolf head sides, again (Test 8 recheck).** The owner's front ears were gone, but a master-by-master look at the
  head strips found ears on the side cells. `wolf-head-sides-2` had cleared one side of the black, spotted and woods
  wolves and left the ear on the other: its result sheet was judged as a whole, not cell by cell. The clean side
  mirrored onto the eared one fixed all three deterministically, since a wolf's head sides are mirror images. The pale
  wolf, never in that repair, had brown ear triangles on both sides: masked repair `wolf-side-ears-pale`, one request.
  After a repair, check every selected cell against its neighbours, and run the class check on the whole family again.

**Rule:** before trusting a family of textures, ask what the game does to it at render time. If it tints, dyes,
grafts states or draws lettering, that is a pipeline rule, not words to the painter, and a coverage scan across the
whole family finds the members a sheet of favourites will not.

## 35. A nose that reads as a face (camel, Dec 25)

**What went wrong.** The camel-face repair (case 32) asked for the end of the nose with "two dark slit nostrils over
a split upper lip". The model drew a rounded nose bulb with curved nostrils and cheeks. On the 5×5-texel muzzle box,
at play distance, the nostrils read as eyes under brows and the lip as a mouth: a small human or lion face on the
snout. The work sheet looked like a camel's nose, so only the McBotty front view caught it.

**Fixed by** masked repair `camel-muzzle-end`, one request. The words describe the box (a short block jutting from
the neck; the eyes are on the neck block's sides and nowhere else) and ask for flat lighting, narrow slits slanting
toward the middle, a groove and a straight mouth line. They also forbid what failed: "no rounded nose bulb, no
cheeks, and nothing shaped or shaded like eyes, eyebrows or a face". It was checked in game on Test 8.

**Rule.** On a small front face of a muzzle or snout, any pair of dark marks reads as eyes. Describe nostrils as
narrow slits, ask for flat lighting, and judge the result on the model at play distance, not on the sheet.
