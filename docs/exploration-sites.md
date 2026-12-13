# Survey sites and new terrain

A shaft of daylight over a stone village, a lamp at the end of an ocean pier, or a fence silhouetted against the sky marks somewhere you can land. Some sites have working farms and beds. Others are empty landforms or old installations with a vault. The three home dimensions in a hub use the same catalog as their standalone world types.

## Finding a site

After earning Ada's Survey Compass, crouch-use it to cycle through its modes. Use the landform, village or dungeon setting to take a bearing in the current home world. The bearing uses the world's seed and checks saved structure starts. A visitor earns a discovery by entering the actual site. Flight high over an island does not count as arrival.

Sign the far station in Fieldwork to earn Ada’s compass. Crouch-right-click **in the air** to change mode. Right-click the air to refresh the bearing. Postmark mode still lets you take rubbings by crouch-using the marked block. An older named quest compass calibrates on its first use after the lesson. If you lose it, the Project Table can build a replacement from a regular compass, paper and two copper ingots.

Use `/copperline exploration` to read your personal atlas. Every sixteen distinct Survival chunks visited earn 2–6 vanilla XP, depending on your rank. Walker, Scout, Wayfinder, Surveyor and Cartographer begin at 0, 32, 128, 384 and 1,024 chunks. At Scout your bearings gain an elevation, handy when tunnelling toward a village. Entering a new survey site earns 8 XP once per explorer. The dimension generation count is a separate server-wide figure measured since installation. A friend's charted territory and old chunks can still be new to you.

For supplies and encounters see [settlements and vaults](expedition-settlements.md). For the flight controls see [Flying the Clockwork Chopper](clockwork-chopper.md).

For a reproducible tour, create a **Copperline Hub** with seed **672941**. Coordinates give the floor in the corresponding dimension. Each standalone preset with that seed uses its home dimension's placement pattern. Allow for the protected starting area before setting out.

| Expedition | X | Y | Z | What to look for |
| --- | ---: | ---: | ---: | --- |
| Sky village | 424 | 83 | -248 | Small fenced settlement, field and Line Fitter's shop |
| Ocean village | 392 | 66 | 840 | Larger settlement, lit landing and a stone shelf with navigable water underneath |
| Stone village | -728 | 53 | 488 | Large inhabited cavern, four streets, farms lit from above and side galleries |
| Ocean landform | 424 | 66 | -248 | Uninhabited island, with a supported sand beach and exposed stone |
| Sky dungeon | 72 | 70 | 472 | Installation on a floating island |
| Ocean dungeon | 888 | 66 | 88 | Approach the dock from open water |
| Stone dungeon | 472 | 51 | 472 | Find the galleries at the indicated depth |

Existing homes can keep their builds and start exploring by travelling into fresh chunks. The game leaves generated chunks alone. A structure that straddles the old exploration boundary can be partly missing on the old side. Newly founded ocean homes use the stone shelf foundation. Your existing homestead stays as you built it.

## Native placement and existing saves

`data/mycraft/worldgen/structure_set/survey_sites.json` uses native random-spread placement. The defaults are one candidate per 23 by 23 chunks, at least 13 chunks of separation, with salt 32041417. The structure rejects candidates within 160 blocks on both axes of any 4,096-block plot-grid intersection. This protects the hub's future team addresses as well as the original spawn. Every chunk chooses the same candidate independently of visitation order.

`SurveyStructure` is a narrow Minecraft structure codec. Its generation point uses the configured flat biome and layers to select the world environment. The settlement planner composes the native pieces first. Its combined bounding box provides the width, depth and headroom for the supporting terrain. The builder installs that terrain piece first, followed by roads, buildings or an installation. Minecraft saves the start, its pieces and references and calls `postProcess` clipped to each generating chunk. No player tick constructs an island and no part of terrain generation requests another chunk.

New presets explicitly include the structure set. Old presets saved an empty list in `level.dat`. At the creation of the server's generator state, `LegacyExplorationMixin` admits the survey set only in an Overworld or matching home dimension with the exact original layers and biome and an explicit empty set. A custom superflat Overworld that exactly duplicated those old settings is indistinguishable from the old preset. A server with structure generation disabled retains that setting. The hub plaza, ordinary noise Overworld, vanilla dimensions and Wilds keep their own generation.

The compass checks the native random-spread placement, sorts matching candidates in seven by seven cells, and consults Minecraft's saved start metadata until it finds a viable bearing. It never calls chunk generation for a predicted location. Arrival requires a native reference and a loaded saved start; the terrain piece checks the visitor's height and horizontal position.

## Authoring terrain

Put survey frequency, size classes and terrain profiles in `data/mycraft/worldgen/structure/survey_site.json`. Village chance defaults to 43%, dungeon chance to 26%, and the remaining 31% are uninhabited. The default large class is 13%. All three kinds of site can use all three sizes. The ordinary and small village classes differ in street count and number of buildings as well as foundation size.

Each entry in `terrain_profiles` selects a shore form (`ridge`, `crescent` or `fingers`), `base_radius` from 14 to 25 blocks and `size_step` from 2 to 7 blocks. The seed selects a profile and turns its coastline, terraces and stone bands. This radius is the fringe outside a village footprint, or the base of an uninhabited island. A stone site uses the profile to shape its central chamber, with separate vaulted galleries connected at floor level. Sky settlements get a fenced deck with gates. The ocean landing leads past the shoreline, where a boat can come alongside. The original floor, selected profile and actual envelope are stored on each native terrain piece so later data-pack edits do not reshape an already-started site.

Keep new settlement templates and dungeons under `data/mycraft/structure/expedition/v1/` and their jigsaw pools under `data/mycraft/worldgen/template_pool/expedition/v1/`. Keep a new composition within 48 blocks of its central floor on each horizontal axis. That leaves room for stable foundations and caverns within Minecraft's eight-chunk structure reference limit. A dungeon needs a reachable entrance and its terminal vault. Preserve or add native markers for real villagers, beds, work sites and loot when expanding a settlement.

For a Wilds adapter, register a **separate** structure set for noise terrain. Reuse the settlement composition and terrain pieces. Compute a floating site's floor above the local heightmap, select maritime sites inside suitable ocean biomes with adequate seabed clearance, and reject cavern envelopes that would pierce an adjacent ocean or cave aquifer. Include protected native structures in the placement tests. The flat-world signature is intentionally limited to the three home presets.
