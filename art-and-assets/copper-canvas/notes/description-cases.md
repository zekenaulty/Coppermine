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

**Status:** the throat is fixed. The pole sockets remain: moving the socket line to the top and bottom faces' own `preserve` is the next press edit. The describer is told not to put one face's detail in object-wide text.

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

**Open:**
- **UV rotation:** a face with `rotation: 90` turns its strip in game, so "grain along the strip" in the atlas becomes grain across it on the model. The region list could note rotated regions.
- **Unnamed elements:** these appear as "part". Their meaning has to come from the description.
- **A machinery default:** if the cogs come out right, regions may become the default for guided machinery faces. The pole (17 regions) and the press side would benefit.

## 5. State-only faces

**Seen:** the integrated kiln's top was painted with fire, but the game never lights it.

**Description fix:** a face shown in only one state says so ("no fire, because this face never lights"). A lit face and its unlit twin stay matched apart from the light.

**Status:** fixed by hand edit. A face could carry a `state` hint generated from blockstates (lit, powered, open) so the describer sees it.

## 6. Cut-outs that don't register

**Seen:** door windows painted slightly off the game's cut-out leave a sliver of painted frame inside each pane, and the hinge crosses a window. The item door shows the same offset.

**Description fix:** limited. Words help ("the four panes sit exactly on the cut-out"), but the real fix is spatial. The tile lab's lantern study found native higher-resolution references reduce drift, and part-fitting into model UV regions can recover a misplaced part. That fitting is still experimental there.

**Status:** open; measured by the finish `checks`.

## 7. Animated textures

**Seen:** 182 textures animate through an `.mcmeta`. One square master would freeze them.

**Description fix:** a face can say what moves (flame, fluid, a flashing lamp). The work itself is a profile. Following the lab, it paints one master from the first frame, carries each frame's light changes across from the game's own frames, and keeps the timing exactly. A moving flame is painted as one registered sheet.

**Status:** `paint` skips animated targets and `pack` leaves them to the game until that profile exists.

## 8. Shared textures

**Seen:** the press draws Create's shaft and gearbox. The cogwheel's shaft texture is drawn by both cogwheels.

**Description fix:** one object owns a texture (its name, or name plus a suffix); the rest list it as `shared`. A shared texture is described and painted once, by its owner. `validate` reports a texture owned twice.

**Status:** working. The cogwheel owns `cogwheel_axis`, and the large cogwheel lists it as shared.
