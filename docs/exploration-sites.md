# Survey sites and new terrain

A shaft of daylight over a stone village, a lamp at the end of an ocean pier, or a fence silhouetted against the sky marks somewhere you can land. Some sites have working farms and beds. Others are empty landforms or old installations with a vault. The three home dimensions in a hub use the same catalog as their standalone world types.

## Finding a site

After earning Ada's Survey Compass, crouch-use it to cycle through its modes. Use the landform, village or dungeon setting to take a bearing in the current home world. The bearing uses the world's seed and checks saved structure starts. A visitor earns a discovery by entering the actual site. Flight high over an island does not count as arrival.

In [The Underworks](dungeon-world.md#find-a-place-worth-exploring), **Vaults** mode uses a bounded prediction on the current deck. It skips fully loaded rooms that contain no native seal, including claimed barrels, while keeping unverified predictions for missing or partially loaded rooms. This check never force-loads chunks or rebuilds existing terrain, and it does not establish that the destination is undiscovered.

Sign the far station in Fieldwork to earn Ada’s compass. Crouch-right-click **in the air** to change mode. Right-click the air to refresh the bearing. Postmark mode still lets you take rubbings by crouch-using the marked block. An older named quest compass calibrates on its first use after the lesson. If you lose it, the Project Table can build a replacement from a regular compass, paper and two copper ingots.

Use `/coppermine exploration` to read your personal atlas. Every sixteen distinct Survival chunks visited earn 2–6 vanilla XP, depending on your rank. Walker, Scout, Wayfinder, Surveyor and Cartographer begin at 0, 32, 128, 384 and 1,024 chunks. At Scout your bearings gain an elevation, handy when tunnelling toward a village. Entering a new survey site earns 8 XP once per explorer. The dimension generation count is a separate server-wide figure measured since installation. A friend's charted territory and old chunks can still be new to you.

For supplies and encounters see [settlements and vaults](expedition-settlements.md). For the flight controls see [Flying the Clockwork Chopper](clockwork-chopper.md).

For an End expedition, use the [Wilds stronghold route](end-journey.md). Eyes find native strongholds in the Wilds; peaceful home worlds keep their survey settlements and do not generate strongholds.

For a reproducible tour, create a **Coppermine Hub** with seed **672941** and the default village gap. Coordinates give the floor in the corresponding dimension. Each standalone preset with that seed uses its home dimension's placement pattern. Allow for the protected starting area before setting out.

| Expedition | X | Y | Z | What to look for |
| --- | ---: | ---: | ---: | --- |
| Sky village | -360 | 83 | 1528 | Small fenced settlement, field and Line Fitter's shop |
| Ocean village | 1256 | 66 | -248 | Larger settlement, lit landing and a stone shelf with navigable water underneath |
| Stone village | -1096 | 51 | 4872 | Large inhabited cavern, four streets, farms lit from above and side galleries |
| Ocean landform | 424 | 66 | -248 | Uninhabited island, with a supported sand beach and exposed stone |
| Sky dungeon | 72 | 70 | 472 | Installation on a floating island |
| Ocean dungeon | 888 | 66 | 88 | Approach the dock from open water |
| Stone dungeon | 472 | 51 | 472 | Find the galleries at the indicated depth |

Existing homes can keep their builds and start exploring by travelling into fresh chunks. The game leaves generated chunks alone. A structure that straddles the old exploration boundary can be partly missing on the old side. Newly founded ocean homes use the stone shelf foundation. Your existing homestead stays as you built it.

New Sky village starts also finish with a soil-support pass beneath the village deck. This fills air left by the buildings' template padding with dirt and exposed grass. It preserves placed blocks and fluids. Already-generated villages retain their saved terrain; the update does not rewrite their foundations or player builds.

The released **Last Siding** trial also gains survey islands beyond explored territory. Renaming the save or its folder is fine. Ada's sky bearings work there after the same Fieldwork lesson.

## Views from seed 672941

The views below show the earlier, smaller layout. At **6360, 78, 120** in Sky, the fenced plateau holds a 29-piece settlement. The stone tapers to a point below the village. [View from beneath the island](evidence/expeditions/expedition-sky-keel.webp)

![Farm plots, branching streets and houses on the large Sky island](evidence/expeditions/expedition-sky.webp)

At **8, 52, −280** in Stone, follow the lit path past the village bell and fountain. The farm grows under hanging lanterns.

![The Stone village square and its lantern-lit farm under the cavern roof](evidence/expeditions/expedition-stone.webp)

At **424, 66, 120** in Ocean, the pier meets the village road. At **−360, 66, 8** in the same dimension, an abandoned tide pump has a service gallery and a raised vault chamber. [Ocean village and landing](evidence/expeditions/expedition-ocean.webp) · [Tide pump exterior](evidence/expeditions/expedition-vault.webp) · [Vault chamber](evidence/expeditions/tide-pump-vault.webp)

![Across the Tide Pump gallery, the steps lead into the lit vault room](evidence/expeditions/tide-pump-gallery.webp)

## Village spacing

The default target is **40 clear chunks (640 blocks)** between the edges of two newly generated villages. It applies in standalone Sky, Ocean and Stone, their Hub home dimensions, the Wilds and the ordinary Overworld.

With the world closed, set the following in `config/coppermine-server.toml` or the save's `serverconfig/coppermine-server.toml` override. If the section already exists, edit its entry.

```toml
[worldgen]
villageGapChunks = 40
```

Use a whole number from 0 to 96. Zero restores the previous placement rules. Reopen the world or restart the server to apply the change. Existing villages and empty chunks stay as generated. Old and new villages can be closer across a generation boundary.

The planner allows a 15 × 15 chunk square for an island or a vanilla village and 17 × 17 for a Stone cavern and its galleries. At the default, starts on the same axis must be at least **55 chunks apart** in Sky, Ocean, the Wilds and the Overworld, or **57 chunks apart** in Stone. Diagonal gaps are measured between the nearest edges or corners. The actual terrain, buildings and streets vary in shape. Uninhabited islands and dungeons can still lie between villages.

The generator compares candidate sites by seed before placing blocks. It leaves room around possible home plots for [starter villages](nearby-villages.md). Wilds and Overworld candidates must also pass Minecraft's biome checks, so some journeys can be longer. Changing the gap does not change the 12-chunk starter search or move an established home.

## Native placement and existing saves

`data/coppermine/worldgen/structure_set/survey_sites.json` uses native random-spread placement. The defaults are one candidate per 23 by 23 chunks, at least 13 chunks of separation, with salt 32041417. Stone rejects candidates within 176 blocks on both axes of any 4,096-block home address. New Sky and Ocean islands use 240 blocks on both axes, protecting standalone spawn and future team plots. If two ordinary Sky or Ocean candidates are less than 19 chunks (304 blocks) apart, a seeded priority selects which one yields. This leaves more open sky or water between islands without moving an existing address. The rule uses only neighboring grid calculations, so it works in either order and never loads a neighboring chunk.

The wider spacing applies to fresh starts. Saved islands can still sit closer together. The compass keeps confirmed older starts and applies the same spacing rule as generation when predicting new ones.

`SurveyStructure` is a narrow Minecraft structure codec. Its generation point uses the configured flat biome and layers to select the world environment. The settlement planner composes the native pieces first. Its combined bounding box provides the width, depth and headroom for the supporting terrain. The builder installs that terrain piece first, followed by roads, buildings or an installation. Minecraft saves the start, its pieces and references and calls `postProcess` clipped to each generating chunk. No player tick constructs an island and no part of terrain generation requests another chunk.

New Sky village starts append a saved `survey_foundations_v1` piece last. It fills only air in the four support layers at the village's fixed floor and clips every write to the village footprint and generating chunk. A saved start without this piece keeps its original behavior. The pass is idempotent and does not repair terrain during world loading.

New presets explicitly include the structure set. Old presets saved an empty list in `level.dat`. At the creation of the server's generator state, `LegacyExplorationMixin` admits the survey set only in an Overworld or matching home dimension with the exact original layers and biome and an explicit empty set. A custom superflat Overworld that exactly duplicated those old settings is indistinguishable from the old preset. A server with structure generation disabled retains that setting. The hub plaza, ordinary noise Overworld, vanilla dimensions and Wilds keep their own generation.

A [fresh Last Siding trial](skyblock-trial.md) has a different signature, a single block of air in the plains generator on seed 260712. On that exact Overworld with empty overrides, the loader checks the trial’s world identity or its `data/coppermine_last_siding_v1.txt` marker. Keep that file with the rest of its world. Use only maps built for this release. An unrelated void world with the same seed and layers keeps its original empty generation.

The compass checks the native grid, sorts matching candidates by distance and checks saved starts before predicting new ones. It searches seven by seven cells for landforms and dungeons. The village search expands with the configured gap, up to 33 by 33 cells. It never calls chunk generation for a predicted location. Arrival requires a native reference and a loaded saved start; the terrain piece checks the visitor's height and horizontal position.

## Authoring terrain

Put survey frequency, size classes and terrain profiles in `data/coppermine/worldgen/structure/survey_site.json`. Village chance defaults to 43%, dungeon chance to 26%, and the remaining 31% are uninhabited. The default large class is 13%. All three kinds of site can use all three sizes. The ordinary and small village classes differ in street count and number of buildings as well as foundation size.

Each entry in `terrain_profiles` selects a shore form (`ridge`, `crescent` or `fingers`), `base_radius` from 14 to 25 blocks and `size_step` from 2 to 7 blocks. The seed selects a profile and turns its coastline, terraces and stone bands. This radius is the fringe outside a village footprint, or the base of an uninhabited island. A stone site uses the profile to shape its central chamber, with separate vaulted galleries connected at floor level. Sky settlements get a fenced deck with gates. The ocean landing leads past the shoreline, where a boat can come alongside. The original floor, selected profile and actual envelope are stored on each native terrain piece so later data-pack edits do not reshape an already-started site.

Keep new settlement templates and dungeons under `data/coppermine/structure/expedition/v1/` and their jigsaw pools under `data/coppermine/worldgen/template_pool/expedition/v1/`. Keep a new composition within 48 blocks of its central floor on each horizontal axis. That leaves room for stable foundations and caverns within Minecraft's eight-chunk structure reference limit. A dungeon needs a reachable entrance and its terminal vault. Preserve or add native markers for real villagers, beds, work sites and loot when expanding a settlement.

For a Wilds adapter, register a **separate** structure set for noise terrain. Reuse the settlement composition and terrain pieces. Compute a floating site's floor above the local heightmap, select maritime sites inside suitable ocean biomes with adequate seabed clearance, and reject cavern envelopes that would pierce an adjacent ocean or cave aquifer. Include protected native structures in the placement tests. The flat-world signature is intentionally limited to the three home presets.

## Dedicated server checks

On December 12, 2026, the NeoForge server generated one village, one natural landform and one dungeon in each of the three hub home dimensions at seed 672941. A second fresh server world generated the same nine sites in reverse site and chunk order. The first server then reopened its saved world. Across all three runs, the compass and native start agreed at every site. Each site's sampled block states matched across all three runs. The probe sampled every third X and Z and every Y from 26 blocks below the site's floor to 13 above.

| Village | Native pieces | Chunks requested | First generation | After restart | Used server heap after first scan |
| --- | ---: | ---: | ---: | ---: | ---: |
| Small sky village | 11 | 63 | 2.86 s | 0.43 s | 388 MiB |
| Ordinary ocean village | 20 | 99 | 4.64 s | 0.61 s | 493 MiB |
| Large stone village | 31 | 169 | 7.64 s | 0.87 s | 525 MiB |

Each timing covers a synchronous request for the village's whole bounding rectangle, including Minecraft's neighboring chunk generation. The heap measurement covers the whole server. Players approaching a site stream chunks gradually. All 54 farmland blocks checked in the stone village had light level 9 or higher above the soil. The ocean village had open water beneath its stone shelf.

A separate hub fixture was created with revision `5adc36d`, before survey sites existed. It generated the future sky-village chunk and placed a gold block there. Opening the same save with the new generator preserved the block and returned no discovery at that location. Ada's next bearing led to a genuine new village at `504 91 -632`.

Three more dedicated runs checked Last Siding compatibility. A detached copy of a renamed, played trial retained its Advanced Refinery, installed meshes and reservoirs, and found a genuine village at `-664 73 72` from spawn. An otherwise matching archived trial without either identity marker received no structure set and no compass bearing. The same archive with the new Copperline marker found a village at `-216 75 392`. Prior exploration accounts for the different first bearings.
