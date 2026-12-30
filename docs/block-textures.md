# Coppermine texture library

Open **Coppermine Textures.cmd** to scan the checkout and launch a private offline gallery that includes previews from local packs. Set `COPPERMINE_CLIENT` to your client directory. The launcher also accepts `COPPERLINE_CLIENT` for existing setups. Otherwise it checks `D:\Coppermine\client` and falls back to `D:\Copperline\client`. The examples below use the original Windows workspace. Substitute your own paths.

**Using older art in the game?** [Convert each resource pack to a separate Coppermine ZIP](../art-and-assets/README.md#use-copperline-packs-in-coppermine-0410-and-later). Keep the original dated Workshop ZIP for the archive checks below. Install the converted copy in the new instance.

Use Python 3.10 or newer with Pillow and Requests. On this Windows setup, `python` and `py -3` can select different interpreters. Install dependencies into the interpreter you use for this tool.

```powershell
python -m pip install Pillow requests
$client = 'D:\Copperline\client'
python scripts/block_textures.py scan --client $client
```

## Pick a collection

- **Patch alignment** considers the resource packs present in the client directory. It follows replacement models, skips textures already supplied, and draws a color palette from the local 64× PureBDcraft and Create 6 archives. The [Create 6 community patch](https://www.curseforge.com/minecraft/texture-packs/create-bdcraft/files/7485414) is a separate download. The tool reads reference colors locally and leaves the archives intact.
- **Original collection** uses the unpatched mod models, a separate workspace and a Copperline palette of enamel, brass, ink and oxidized turquoise. The source PNGs still guide layout. Use `--mode original` on plan, build and pack. For the intended geometry, leave model-changing patches disabled when testing this collection.

Search by texture or model name. **Shared across mods** finds assets such as Create casings used on Coppermine machines. **Base art** compares the original with a generated texture. **2 × 2** checks repeated edges. Click a gap to copy a PowerShell command for one image request. The gallery never executes commands or reads your key.

## Add a block

Declare a named resource such as `coppermine:block/power/charge_plate` in an ordinary block model. Keep the low-resolution PNG in the mod when possible. The tool can generate an opaque face from the name and `--brief` when a new Coppermine reference has no PNG. A missing base file remains missing for players without the overlay. Provide a base silhouette for cutouts or custom UV layouts.

From the repository root, substitute your block ID for `integrated_kiln`.

```powershell
$client = 'D:\Copperline\client'
python scripts/block_textures.py plan --client $client --block integrated_kiln
python scripts/block_textures.py build --client $client --block integrated_kiln --max-requests 1
python scripts/block_textures.py pack --client $client --install
```

The default namespace is `coppermine`. Block selection follows variants, multipart states, local parent models and texture slots. Multiple models can share a texture. Editing it affects all users. To target one resource, use `--texture 'power/battery_shell'`. A quoted glob such as `--texture '*_block'` selects a family.

## Add items to the overlay

The 16× textures in the mod are drawn from this collection, so painted art stays put when a source changes. A new item gets its own small sheet. Sheets that were already requested keep their cells.

```powershell
$client = 'D:\Copperline\client'
python scripts/copperline_pack.py plan --client $client
python scripts/copperline_pack.py paint --client $client --max-requests 1
python scripts/copperline_pack.py update --client $client --install
```

The plan lists outstanding sheets and the sprites that are new since the last assembly. Paint has the same request cap as the full build. Update renders only the new sprites, adds them to the manifest, then packs and installs the ZIP. It also redraws a swatch-painted conduit block if its source cutout changed. New blocks still go through `block_textures.py`. A new GUI texture uses the registered material swatches. Anything else needs a sheet in `scripts/art/collection.py` first.

## Rebuild the full Copperline overlay

For ordinary block additions, use the block commands above. They carry forward the collection icon, items, entity skins, armor, GUI, and animation metadata. Keep the whole `.local/copperline-64x` directory, including the manifest, generated sheets and receipts. A ZIP alone is enough for playing.

For the full collection, use the asset tree and JAR from the same build. This example uses the installed Coppermine 0.41.0 source. The full renderer also needs NumPy.

```powershell
python -m pip install numpy
$client = 'D:\Copperline\client'
$assets = 'D:\Copperline\source\coppermine\src\main\resources\assets\coppermine'
$jar = (Get-ChildItem 'D:\Copperline\source\.local\play-runtime' -Recurse -Filter 'coppermine-0.41.0.jar' | Select-Object -First 1).FullName
python scripts/copperline_pack.py plan --assets $assets --jar $jar --client $client
python scripts/copperline_pack.py assemble --assets $assets --jar $jar --client $client
```

Both commands are offline. The planner counts missing sheets. If artwork is missing, review the count before using `paint` with the same paths and an explicit `--max-requests` cap. Each missing sheet costs one Images API request. The command refuses a cap smaller than the outstanding count. It reuses the ten initial block textures when present. A clean workspace needs two extra sheets for those textures. Keep experiments in a different `--out` directory.

Assembly checks source files against the JAR, checks saved image hashes, preserves the masks of fitted components, and applies painted materials to the original UV layouts. It retains the mod's frame timing. The sheet layouts target this version of Copperline. Review new item groups or custom renderers before using those layouts for a newer version. Code-drawn menus are outside the PNG overlay.

To update the client, deselect Copperline and click **Done** if Minecraft has the ZIP open. Run the same assembly command with `--install`, then reselect Copperline above the other art packs.

## Work across mods

```powershell
python scripts/block_textures.py plan --client $client --namespace all
python scripts/block_textures.py plan --client $client --namespace create
python scripts/block_textures.py build --client $client --namespace create --texture 'table_cloth/price_tag' --max-requests 1
python scripts/block_textures.py plan --client $client --namespace all --mode original
python scripts/block_textures.py build --client $client --namespace lootr --mode original --max-requests 1
python scripts/block_textures.py pack --client $client --mode original --install
```

Use `--namespace all` on a build for one shared request cap across the modpack. The tool processes Coppermine first and then other namespaces in alphabetical order. A build defaults to zero requests. Each new request uses `OPENAI_API_KEY` from the environment, submits the brief and either a sheet of the selected base sprites or a text-only generation prompt, and asks for one PNG. Review the inputs you are authorized to send. The default is `gpt-image-2.6-sunburst` at medium quality. A request limit is a call count, not a dollar estimate. See the [OpenAI image guide](https://developers.openai.com/api/docs/guides/image-generation/).

The tool groups up to six static sprites in one edit. Each vertical animation gets a separate sheet of up to 16 frames. It crops before resizing, restores source alpha, and keeps the original frame sequence and timing metadata. Preview animated results in motion before accepting them. The gallery shows the first frame.

## Start an original pack across Minecraft and mods

Use Python 3.11+ for the full inventory. Supply a local Minecraft Java 1.21.1 **client** JAR and the cache containing the exact Coppermine lockfile versions. These commands run offline and leave the client untouched.

```powershell
$jar = "$HOME/.gradle/caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar"
$client = 'D:\Copperline\client'
$out = '.local/original-pilot'
$inputs = @('--mode','original','--out',$out,'--client',$client,'--minecraft-jar',$jar)
python scripts/texture_inventory.py --minecraft-jar $jar --mod-cache D:\Copperline\source\.local\mod-cache\coppermine --out "$out/inventory.csv"
python scripts/block_textures.py pack @inputs --workshop art-and-assets/2026-12-19/Copperline-64x.zip
python scripts/block_textures.py plan @inputs --namespace all
python scripts/block_textures.py scan @inputs
```

The CSV includes every source PNG under the texture directories, with dimensions, animation flags, review hints and hashes. It checks the pinned mod hashes and refuses to overwrite an earlier snapshot. Choose a new CSV name to recount. Identical PNGs may have different uses or timing. Count the generation work separately.

The optional Workshop step verifies the manifest and reuses only its listed original paintings. This snapshot contributes 12 blocks and 3 items. The registered material and animation finishes stay out of the original collection. The next pack can reuse those paintings without the archive. Use a separate output root for each experiment and keep the same client and JAR inputs on later runs.

Open `original/index.html` under the output folder for model consumers and repeat previews. Minecraft references without a namespace belong to Minecraft, including those in mod models. With the JAR present the planner also lists vanilla block textures used outside ordinary models for review. Review long animations, non-square static layouts and runtime sprites manually. Vanilla generation uses text alone. The local game artwork provides dimensions, masks and timing.

### Try the mill workshop materials

```powershell
$recipe = 'scripts/art/workshop_pilot.json'
python scripts/block_textures.py plan @inputs --sheet-plan $recipe
# Once the art is available, supply the finished, opaque PNG at the printed dimensions.
python scripts/block_textures.py pack @inputs --sheet-plan $recipe --sheet-art "$out/mill.png"
python scripts/block_textures.py scan @inputs
```

The plan prints the brief and grid. The first sheet pairs stone bricks and oak planks with Minecraft copper and Create brass. A recipe lists one to six, nine or sixteen unique opaque static block textures in row order, each written as `namespace:path` relative to `textures/block`. Import checks the entire sheet before saving 64× sprites. It retains the raw PNG, recipe, source hashes and output receipts locally. An identical import can run again. Conflicting artwork or a pending request stops the import.

For opaque two-block doors, paint two complete 1∶2 leaves side by side on one square sheet. List both tops, then their matching bottoms in the same order. Supply two measured left, top, right, bottom rectangles with exclusive right and bottom edges. For example, this recipe fits a 1024×1024 sheet with an exact center cut.

```json
{
  "textures": ["minecraft:spruce_door_top", "minecraft:dark_oak_door_top",
               "minecraft:spruce_door_bottom", "minecraft:dark_oak_door_bottom"],
  "brief": "Paint a strapped spruce mill door and a panelled oak door. Keep hardware aligned across the waist.",
  "doors": [[0, 0, 512, 1024], [512, 0, 1024, 1024]]
}
```

Use the same sheet import commands. Omit `cuts` for this layout. Each export filters the whole leaf before splitting it. Both width and half the height must support the target resolution. The gallery rejoins the actual packed halves for review. Check opened and closed pairs with left and right hinges in the client. Keep windowed designs in the cutout workflow.

Check the four materials as a floor and repeating wall, on a Create water wheel and beside a Coppermine Project Table. Inspect both near and far in a separate client with compatibility packs disabled before expanding. The gallery cannot verify a moving wheel, biome tint, occlusion or seams on the real model.

### Audit entity layers and export resolution previews

After the inventory and first 64× pack exist, use the same `$out` to create the review CSV and a fresh export folder.

```powershell
python scripts/entity_textures.py --inventory "$out/inventory.csv" --out "$out/entity-review.csv"
python scripts/texture_tiers.py --original "$out/original" --out "$out/tiers" --workshop-sources art-and-assets/2026-12-19/Copperline-art-sources.zip
```

The entity report groups identical PNGs and adds known renderer, layer and variant names to entity and worn armor rows. These mappings are review leads for Minecraft 1.21.1 and Coppermine. A common hash can still have two meanings. Check villager biome, profession and badge layers together, the charged creeper swirl separately from its skin, and the bench and mobile golem with the rotor harness. Unknown consumers and older declarations still need investigation. This audit does not certify UV fit.

To measure the actual pilot meshes, run from the repository root with JDK 21 and the usual Coppermine compile cache. This optional Gradle init script compiles the probe outside the game source set and does not start Minecraft.

```powershell
.\gradlew.bat -I scripts/art/texture_uv.gradle --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests "-PtextureCsv=$out/model-uv.csv" textureUV
```

The CSV records four ordered corners per baked face, with normalized UVs, positions and normals. Keep the winding when converting to pixel coordinates. Check the source aspect ratio for each layer. Distinct faces can share or overlap texture regions, especially on the golem chassis. The trace covers a villager, a creeper, its inflated charged shell and the shared clockwork golem rig in their initial pose. A trace includes fittings that can be hidden at runtime. It cannot show a moving energy effect or certify that a profession overlay looks right.

Open `tiers/index.html` for 16×, 32× and 64× comparisons, 3×3 repeats and links to the ZIPs. Each archive covers the finished artwork in the primary 64× pack. Missing artwork still inherits the active game resources. Compare the full inventory with `tiers/coverage.json` for omissions. The report includes each exported sprite's effective resolution, master grid and cell when available, source digests and ZIP hashes.

The 64× ZIP is copied exactly. Smaller tiers use the existing frame-aware baker. For opaque sheet cells the exporter verifies that the raw sheet, grid and per-cell rendering reproduce the 64× pixels before using extra detail. A 256× or 512× archive is created only if at least one verified cell reaches that size. Other textures in that archive keep their exact 64× PNGs. The first Workshop pilot has eight eligible cells and seven fallbacks in both larger archives.

Use this exporter for square block and item sprites and ordinary vertical animations. It refuses unknown layouts, explicit animation frame dimensions, entity skins and GUIs until they have dedicated mapping rules. Keep the complete original library and choose a fresh tier directory for changed art. Check poses, repeated surfaces, moving parts, frame time and reload cost in a comparable game scene before selecting a default.

### Compare a repeat and edit a join

For a five-tier comparison with exact X, Y and XY shifts, reflected deepslate, corner errors, gradient changes and repeated motifs, see the [repeat review and measured exceptions](texture-repeat-evidence.md). These options read existing ZIPs and write a separate report.

Use the mill brief as the starting point. Specify the courses and grain to continue on the opposite edge of **each individual material**. Keep a plate rim, door hardware and end grain bounded. Treat the animation, mask and entity UV paths separately.

Use the printed layout for a provider request. For an offline import, the actual sheet can have a different native pixel size. The default grid requires equal square cells. For measured boundaries add an optional `cuts` object to the sheet recipe. Use `{"x":[418,836],"y":[418,836],"inset":2}` for a regular 3×3 with confirmed edge contamination. For row-specific drift use `{"boxes":[[0,0,516,512],[516,0,1024,512],[0,512,512,1024],[512,512,1024,1024]]}`. List one rectangle per grid position, including unused cells, in reading order. Right and bottom coordinates are exclusive. Measure native pixels before resizing. A clean sheet needs no inset. The importer and exporter use the same crop before filtering. The coverage file records the nominal and actual bounds.

First inspect the original cell, the delivered sprite and its model. This command reads two sets of core tier archives. Omit either side to check just one version.

```powershell
python scripts/texture_repeat.py --before "$out/baseline" --after "$out/tiers" --names minecraft:oak_log minecraft:oak_planks minecraft:stone_bricks --out "$out/repeat-review"
```

Review the singles, whole 3×3 fields, difference view and edge measurements. Inspect shadows, repeating motifs and the first inner rows as well as the boundary. The gallery scales one lossless mosaic. Try the real rotated and mirrored placements in Minecraft. A copy can repeat perfectly in the browser and form chevrons on the ground.

For broken grain, use the Tile Lab technique of editing a region with surrounding context. Move the real joins to the center of each cell in an edit guide. Inspect that guide before sending any artwork to an approved image tool. Describe which interrupted shapes should connect. Keep the materials and the panel boundaries distinct. Both commands below are offline.

```powershell
$join = @('--sheet', "$out/timber.png", '--plan', "$out/timber.json", '--out', "$out/joins", '--names', 'minecraft:oak_log', 'minecraft:spruce_log', 'minecraft:stripped_oak_log', 'minecraft:stripped_spruce_log')
python scripts/texture_wall.py @join
# After saving the edit of joins/guide.png and measuring its cell boundaries
python scripts/texture_wall.py @join --response "$out/edit.png" --cuts '{"x":[627],"y":[627],"inset":4}'
```

The default pass retains a guard of original pixels around the shifted selection and restores the original phase. If that guard preserved a short cut in the middle of the stacked join, use the accepted candidate as input to a second pass with `--mode grain` in a fresh folder. That pass shifts vertically only. It admits paint around the remaining interruption and protects the corners and outer grain. Use it only on faces whose grain runs vertically in texture space. `--mode replace` instead exchanges whole named materials. Use it on both calls when a directional pattern needs a repaint. The tool keeps the old sheet, builds a new candidate with the same untouched neighbors and saves the guide and selection hashes. Archive the raw response and exact prompt with the review. Compare `review.png` at native scale. Import the accepted `candidate.json` and `candidate.png` through the existing `block_textures.py pack` workflow in a new library. An equal edge score alone cannot certify a good join.

### Paint seamless faces

Sheet requests paint many cells at once, and their edges rarely wrap. `--tiling` paints one static opaque face per request and trims the result so that its edges wrap. Animated faces, masked faces and faces with transparency stay on sheets, and the plan lists them as left for sheets. Use `--max-requests 1` as for any paid run.

- **`--tiling periodic`** restyles an existing face. The tool makes the reference periodic, tiles it 2 × 2 into the edit guide and asks for the same material in the collection style. It then cuts one period out of the response along the quietest seam. The reference is a face from `--tiling-reference`, which takes a pack ZIP or folder. For a mod namespace the reference defaults to the mod's own PNG. Minecraft pixels are never sent. Without a reference, the plan skips the face.
- **`--tiling cells`** needs no reference. The guide is a fixed pattern of stone cells, seeded by the texture name, with mortar along all four edges. The material cannot cross the edge, so it always tiles. The edge mortar shows the block grid, so use it for flagstone, tiles and masonry.

```powershell
$reference = 'D:\Copperline\client\resourcepacks\Copperline-Original-64x.zip'
$tile = @('--mode','original','--out',$out,'--minecraft-jar',$jar,'--namespace','minecraft','--texture','deepslate','--tiling','periodic','--tiling-reference',$reference)
python scripts/block_textures.py plan @tile
python scripts/block_textures.py build @tile --brief 'layered slate' --max-requests 1
```

The job folder keeps `guide.png`, `raw.png`, the 1024 px `master.png`, a 2 × 2 `preview.png` and `seam.json`. The texture record carries the seam result. To finish a face again after a change to the extractor, move its PNG and JSON out of `textures` and repeat the build. The build reuses the saved response, so no new request is made. A change to the prompt or the guide makes a new job.

The seam check tiles each face 2 × 2 and compares the wrap with the face's own interior. **Seam** compares the step across the wrap with a typical step between neighbouring lines. For texel art, it compares the wrap with the other texel boundaries. **Drift** compares the jump in average colour across the wrap with the face's larger interior jumps, which catches a gradient hidden under grain. A face passes when seam is at most 1.6 and drift is at most 1.8. These commands are offline.

```powershell
python scripts/texture_tiling.py check $reference --names minecraft:deepslate minecraft:dirt --out "$out/seams"
python scripts/texture_tiling.py compare $reference "$out/original/mods/minecraft/textures" --names minecraft:deepslate --out "$out/seams-compare"
python scripts/texture_tiling.py repair $reference --names minecraft:dirt --out "$out/seams-repaired"
```

`check` writes `report.json` and one 2 × 2 preview per face. With `--strict` it exits 1 on any failure. `compare` places two versions side by side. `repair` removes a smooth tone step across the wrap and writes to a new folder. It cannot mend a shape the edge cuts, such as a stone or a plank. Designed joints on the edge, such as plank ends, brick courses and metal plates, fail the seam check by design. Judge those by eye in the preview. The measured samples and calibration are in the [texture tiling evidence](evidence/texture-tiling/README.md).

### Build a private layered preview

Keep the original library, its tier exports and the fitted preview in different folders. Use the corresponding inventory and model trace above. Pillow and NumPy are required.

```powershell
python scripts/texture_collection.py --original "$out/original" --painted "$out/tiers" --inventory "$out/inventory.csv" --minecraft-jar $jar --mod-cache .local/mod-cache/coppermine --workshop-sources art-and-assets/2026-12-19/Copperline-art-sources.zip --uv-csv "$out/model-uv.csv" --out "$out/preview"
python scripts/texture_progress.py --inventory "$out/inventory.csv" --original "$out/preview" --out "$out/queue.csv"
```

The preview adds wood and dye variants, fitted entity, livestock, mechanism and GUI artwork, and registered material and animation finishes using local game and mod sources. Keep these archives private. A 64× layer on a UV atlas is four times its source dimensions along each axis. A dedicated square block face is 64 pixels wide. The preview gallery highlights only the dedicated paintings. Its downloads contain the whole layered build. Other resources still inherit from lower packs. Keep the layer manifest beside the ZIPs.

Fixed layouts are counted separately as `native`. This includes finished station paintings and crew atlases with fixed model coordinates. Preserve the station plates at their source dimensions in every tier. Ports and Watch are 214×214 to fit their recovered headers without stretching the circular details. The other 25 are 192×192. Only the pinned older source images receive the historical footer repairs. Copper & Canvas inherits the plates from the mod. The inventory verifier checks both dimensions and the same per-file digest across the core tiers. Unchanged paintings also have to match their source hash. Check HUD meters in empty, partial and full states, plus crew badges, masks and equipment in motion.

Pass an individual tier ZIP to `texture_progress.py` to check that archive, its effective tiers and metadata. The CSV groups remaining work into review batches of at most six. It distinguishes paintings, variants, registered treatments and inherited paths. A changed hash proves a byte change only. The shulker block sprite, for example, supplies particles while the placed box uses an entity skin. Run the Chromium gallery regression with `CHROME_BIN` set to a local Chromium executable.

### Fit the spyglass and check measured detail

Add `--optics "$out/optics"` to the layered export to register an original spyglass rim. Place an opaque, square, static painting in `sheet.png`. Its UTF-8 `selection.json` stores the original `prompt`, the PNG’s lowercase `sha256` and `aperture` as [left, top, right, bottom] in source pixels with exclusive right and bottom edges. Measure the four inner edges individually. The top and bottom can have different thicknesses. Allow at least 64 pixels for each edge and 896 for each inner span.

Only the four corners and four rails become art. Filter each region independently. Gui renders the center as a tinted lens. Preserve the entire original inner 224 × 224 region, including the reflection and almost opaque first row. Compare the field of view against the base game at the same zoom. For an overlay or light source, inspect the actual blend over the scene. A correct sprite preview can still produce a solid white sun.

For the optional 256× and 512× exports, measure the usable painting width for a single mapped face. Multiply that width by 16 and divide by the face’s UV width. The shell base and its matching fragments each use six units. Other conduit and celestial surfaces use eight. Plain and checked map papers cover the same view at 64 and 128 units respectively. Test each separately. An unsupported tier reuses the 64× PNG byte for byte. Earlier receipts with no measured capacity retain their 64× ceiling.

Run `python -m unittest optics_materials_test sky_materials_test tidal_materials_test chart_materials_test texture_progress_test` with `PYTHONPATH` set to `scripts`. Rebuild the five archives, validate each via `texture_progress.py` and compare the manifests and individual archive hashes on a second run. Keep high-tier offline checks separate from in-game results.

### Audit inherited textures

The verified ledger leaves absent files marked `Missing` with `inherited` provenance. The NextStep column recommends what to keep or investigate. A keep decision never adds coverage. Repeat the scan when a JAR or model changes. These decisions refer to the locked demo.

| Group | Evidence and review rule |
| --- | --- |
| Create icons and trains | AllIcons uses a tinted grid of 16-pixel cells. TrainMapManager and StationScreen share a 512 × 256 sheet with 16 color banks, eight headings and four slice rows. Keep the joins, livery and black and white cues registered. |
| Create overlays and particles | CardboardArmorStealthOverlay uses the blur as a visibility effect. The first two SteamJetParticle sprites carry one and two white pixels in a 23-sprite sequence. |
| FTB barriers | Keep the open barrier and its translucent connected companion together. Each holds 16 interpolated frames at two ticks per frame. The CTM path is conditional. |
| No matching consumer in the demo | SuperGlueRenderer suppresses the slime mesh. The selection tool uses the special glue sprite. Current Ponder tags use items. The four older Chunks waypoint icons, four Quests icons, the Library entity icon, six Teams icons and three Curios meshes have no matching consumer in the locked code or demo configuration. A third-party configuration can still select them. |
| Screen effects | Keep the shadow, glint, vignette, world border, visibility effects and precipitation sources. The End sky also participates in portal rendering. The two unknown pack and server icons are neutral fallback art. |
| Service interfaces | The loom error and tab header are transparent in this client. The demo intro and Realms assets belong to their respective service screens. |

### Check equipment, creatures and spectator controls

The Twilight group uses exact model registrations and the existing Workshop swatches. Test the Wither in both body states, the dragon with the eye pass, the Warden with pulse and heart overlays, and the phantom and Enderman with their original eyes. Keep the End crystal’s glass and beam separate. Check a patterned shield against a blank one, a resting and open elytra, the scrolling wind charge and an experience orb with vertex color applied. Compare ordinary and tipped arrows under the same lighting.

BannerRenderer maps the flag at UV (0, 0), the 2 × 42 × 2 pole at (44, 0) and the 20 × 2 × 2 crossbar at (0, 42). Fit the metal bands to the wood. The cloth and all dye passes must remain untouched. In the map item, the base paper sits under a 26-texel color mask. The held map has separate paper and decorations.

Inspect the spectator menu at full and quarter brightness. The game mode switcher still draws a 125 × 75 crop of a 128 × 128 background under separate slot sprites. Keep the tray’s translucency and the portraits on the teleport icons. The equipment, body, projectile and menu tests are `expedition_materials_test`, `twilight_materials_test`, `signal_materials_test`, `furniture_materials_test` and `spectator_materials_test`.

### Fit the nautilus and wildlife

Use `--tidal "$out/tidal"` with the optional sky, charts, drafting and liquid sheets. This adds the underwater **Minecraft** conduit. Coppermine transport conduits are separate. Supply an opaque static `sheet.png` and UTF-8 `selection.json` with `prompt`, lowercase `sha256` for the original PNG and four measured `boxes` named `base`, `cage`, `closed_eye` and `open_eye`. As for the sky, each cut is a non-overlapping square of at least 256 pixels. Omit the option to inherit these five layers.

The idle model uses six 6 × 6 faces. Four of those same faces fill the particle sheet. The powered shell uses six 8 × 8 faces cut through by the cage mask. Both eyes use only the top left 8 × 8 on the same 52-texel silhouette. Keep both wind strips and their fixed 32-pixel frame height together. Each strip has 22 frames at three ticks per frame. Check inactive, powered and hunting states underwater using 0, 16 and 42 correctly placed frame blocks.

The 19 wildlife body sheets reuse the Workshop finishes and model-specific islands. Compare sleeping and open armadillo plates, both spider faces under their eye pass, the bat’s folded wings and a snow golem with and without the pumpkin. Underwater, check the moving guardian pupil, turtle shell and egg belly, squid mouth and glow markings. The beam and animated render passes stay independent.

With the locked client available, run `python -m unittest tidal_materials_test overland_materials_test coast_materials_test sky_materials_test` with `PYTHONPATH` set to `scripts`.

### Fit daylight, lunar phases and navigation

For the optional sky pair add `--sky "$out/sky"`. Put the retained opaque atlas in `sheet.png`. Its UTF-8 `selection.json` records the original `prompt`, lowercase `sha256` and a `boxes` object with `sun` and `moon_phases`. Measure two separate square cuts of at least 256 pixels each. The coordinates are left, top, right and bottom with exclusive right and bottom edges.

Inspect the pair in clear conditions at solar noon and at eight successive midnights. The outer light is additive on black. Check the solar teeth against the rendered noon sky. Summing the uncorrected artwork and the sky clips the entire face to white. Register the gold-to-ivory relief as emitted light and preserve the original halo. A phase occupies one cell of a 4 × 2 atlas. Only the central 8 × 8 region of each 32 × 32 cell receives new surface art. The original dark rim, earthshine and halo remain. The bright areas occupy 64, 42, 32, 14, 0, 14, 32 and 42 source texels. Use the same crater coordinates across all phases.

Check the normal and firing ghast faces side by side. Compare a warm and a cold strider, the saddle overlay, piglin gear, exposed bone and the blaze’s rotating rods. Keep the FTB player pointer’s unfiltered texture metadata. Inspect the compass against light and dark terrain. Jade cuts the progress arrow from the left, and the two tip masks differ by one pixel.

The optional drafting layer also sets only `tasks_text_color` in FTB Quests’ stacked resource theme, to keep the blue heading readable on dark paper. No quest definitions or player preferences change. This text file does not count as a PNG.

With the locked client and Coppermine JARs, run `python -m unittest sky_materials_test navigation_materials_test nether_materials_test drafting_test` with `PYTHONPATH` set to `scripts`.

### Fit field maps, inventory guides and raiders

The exporter routes an exact namespace and texture pair to a single registered renderer before the general GUI and material passes. Duplicate claims fail the build. Apply the optional `--charts "$out/charts"` argument with an opaque square `sheet.png` at least 512 pixels wide. Its UTF-8 `selection.json` holds the retained `prompt` and the master’s lowercase `sha256`. Both map states come from this one master. Omit the option to inherit the pair.

- The hand renderer draws a 142-unit paper around 128 units of live map data. Check both states with the center covered. A one-texel inset on the original 64-wide paper lets the survey marks clear its irregular edge. Keep the torn alpha and the checker state’s double resolution. The inventory map and its runtime tint layer are separate.
- Check the 16 banner colors and the directional markers at oblique headings. Inspect the center opening of Create’s station ring on a map. Keep both off-map distance dots in their original white. The empty inventory guides need to contrast with the fitted well at rest and during the smithing fade. Check enchanting runes and green costs separately on normal, highlighted and unavailable offers.
- Compare resting and attacking mobs. Check the witch’s hat and nose, crossed arms, held items, evoker jaws and the translucent vex tail. Preserve the charging marks. The ravager fit is limited to the existing leg plates and saddle leather.

Run `python -m unittest chart_materials_test map_markers_test raider_materials_test slot_materials_test station_surfaces_test texture_collection_test texture_progress_test` with `PYTHONPATH` set to `scripts`. The source checks use the local Minecraft client and locked Create JAR.

For a verified layered ZIP, filter the progress CSV to `Provenance=inherited`. The `NextStep` column separates inputs to keep from art to review. A recommendation to keep a palette, transparent placeholder or shared mask still has `Status=Missing`, an empty effective tier and a batch number. These recommendations never increase coverage. A plain ZIP without the layer manifest retains the ordinary artwork planning queue.

### Fit the drafting desk and village fittings

The collection fits the enchanting book, armor stand, minecart, bell, Create train and logistics hats, and minecart coupling from their locked models. Compare turning and resting pages. Check the stand from the rear, the bell in motion, and both cart ends. The hats share geometry, but the logistics visor uses a different paint mask. The coupling connector stretches a narrow piece of the atlas. Inspect the joint on rails.

For the private drafting layer add `--drafting "$out/drafting"` to the layered export command. Keep two opaque square PNG masters and a UTF-8 `selection.json` in that folder. Use `sheet.png` for the cobalt board with small copper corner bindings and `vellum.png` for a quiet dark repeat. Give the JSON object two keys, `sheet` and `vellum`. Each value records the retained `prompt` and the lowercase `sha256` of that original PNG. Omitting the option keeps all four paths inherited.

- The small, medium and large Create blueprint faces cover one, two and three blocks per side. Their source sheets are 16, 32 and 64 pixels wide. Only the first 48 × 48 pixels of the large sheet are visible. Register the binding inside that region. Inspect the one-pixel sides and the small sheet’s rotated crop on the track station assembly flag.
- For the 1,254-pixel board, the available detail per block is 1,254, 627 and 418 pixels respectively. The large board falls back to 64× in the 512× pack. Count these as three fitted faces sharing one painting.
- FTB Quests tiles the fixed 256-pixel paper at 64 logical pixels behind both the quest tree and the key reference. Compare a full screen of repeated tiles under labels, lines and icons. Check the join against ordinary grid lines in the interior. The native sheet retains its size in every archive.

With the locked Coppermine JARs available, set `PYTHONPATH` to `scripts` and run `python -m unittest drafting_test create_plates_test village_fixtures_test`. The private proof and masters stay outside Git.

### Fit wildlife, fish and status sprites

The layered build recognizes 28 wildlife skins, 17 fish layers and 104 interface sprites on the locked Minecraft client. These are fitted finishes. Compare the same animal across states. Preserve the placement of sleeping fox eyes, angry bee eyes and nectar, panda expressions and the translucent fin texels. View both sides of the salmon and all three pufferfish inflations. Tropical fish need twelve colored combinations on the two rigs. A pattern can extend beyond its base mask, so test each tint pass independently and then composite them in game.

Check the regular, highlighted, warning and forbidden states in pairs. Check all server signal strengths and the scanning sequence offline. Verify the repeated system toast at multiple widths and the cartography controls on a live map. Unknown masks and dynamic sprites continue to inherit.

Set `PYTHONPATH` to `scripts` and run `python -m unittest fish_materials_test wildlife_materials_test status_materials_test` with the original client available. The tests check source identity and masks. Keep captures of the actual geometry and animated behavior in the private review folder.

### Fit currents, reading screens and finds

The layered exporter recognizes 15 book and menu surfaces, 12 Lootr container states and 28 pottery atlases on the locked build. Verify the book with editable text and both page arrows. Check a scrolling advancement graph, its title and the transparent opening. For Lootr, compare opened, unopened and trapped variants side by side. The renderer uses separate legacy materials. A matching silhouette alone cannot distinguish those states. Keep the narrow outlines of the pottery designs and the broken edges of opened pots.

Add `--liquids "$out/liquids"` to the layered export command to register an original transparent **accent sheet** over seven still and seven flowing surfaces. Without this argument the existing game and mod resources supply those surfaces. The solid water overlay carries tint and stays outside this layer. Keep the sheet and the selection private, next to the art library. The importer reads two files.

- `sheet.png` is the original transparent sheet. The nine cells are square, at least 128 pixels across. Inspect each cut for low-alpha marks, clipped strokes and detached flecks. Keep a clear margin on every side.
- `selection.json` holds the original `prompt`, the sheet’s lowercase `sha256`, a `boxes` object and a `sources` object. Each box is a measured [left, top, right, bottom] rectangle with exclusive right and bottom edges. Key them by `water`, `lava`, `potion`, `milk`, `chocolate`, `honey`, `tea`, `water_run` and `lava_run`. Every key in `art.fluid_materials.PROFILES` maps to a pair of SHA-256 digests in `sources`, first the PNG and then its untouched animation sidecar. Use JSON null for static honey. Recheck the renderer and frame order before accepting changed inputs.

A full-height falling side uses just the first half of each UV axis of the flowing texture. Inspect **a repeated quarter** as well as the whole atlas and the slanted top face. The first 07 trial passed a full-atlas check but broke the wall period. The detail repeats every block, with one source texel of downstream travel per animation frame. The six repeating source liquids retain four identical quarters. Water retains the differences among its four quarters. Lava flow wraps after 16 frames. Still lava uses 20 frames in a 38-step forward and reverse sequence. Use the original alpha at every size and leave water and potion neutral for runtime tinting.

A broad fall also exposes distracting repeated strokes that a single tile can hide. Compare several blocks of flowing lava, chocolate and honey from the same camera position. The smaller chips in 08a ride the downward motion of the underlying crest. Check a flat-color fixture too, where motion in the stock animation cannot hide an accent drifting in place.

From the repository root, set `PYTHONPATH` to `scripts` and run `python -m unittest fluid_materials_test reading_materials_test pottery_materials_test furniture_materials_test`. For the locked assets supply the local client and Lootr JARs as described by the tests. Use the [repeat review](texture-repeat-evidence.md) alongside the in-game moving surfaces. The layer receipt gives the names and hashes of fitted textures. It does not count these as independently painted full frames.

### Bring original paintings into the gallery

Add `--gallery "$out/gallery"` to the layered preview command. Give each selected sheet its own subfolder with a full-resolution `sheet.png` and a `selection.json`. Keep rejected experiments elsewhere. The gallery reads the sheets offline and makes no requests. Use a new output directory when a selection changes.

Each selection records the SHA-256 of the exact PNG, its original prompt, and one measured rectangle per painting. Keys are filenames without extensions from the Minecraft painting inventory. Coordinates are left, top, right, bottom in sheet pixels with exclusive right and bottom edges. Mixed row heights and unequal column counts are supported. For a 1200×600 sheet with a measured split at x=800, a possible selection is

```json
{
  "sha256": "<64 lowercase hex digits from sheet.png>",
  "prompt": "<the complete original brief>",
  "images": {
    "sea": [4, 102, 796, 498],
    "plant": [804, 101, 1196, 493]
  }
}
```

The exporter checks the crop against each painting's block dimensions in the locked inventory. A four-by-three painting needs at least 256×192 source pixels to ship at 64×. A higher tier falls back to the 64× export if either axis lacks enough detail. There is no interpolation from a smaller export. The gallery reads the packed images at their full aspect ratio. Select a thumbnail to compare all three core sizes, then inspect the artwork on walls facing different directions in the isolated client. Include the shared canvas back and edges in the review.

### Recover earlier Workshop paintings

If you have the original private job library, add both of the following arguments to `texture_collection.py` when making a new preview.

```powershell
--workshop-library "<private checkout>/.local/copperline-64x" --workshop art-and-assets/2026-12-19/Copperline-64x.zip
```

The optional path checks the archived jobs, sheets, masks and outputs before using them. The item replay also reads the local Git tree at `6c35fc094d4a11af1838fe3bead96669162aa009` for the pre-bake masks. A shallow checkout may lack that object. The tool never switches revisions or fetches missing objects. Preserve `collection`, `jobs`, `textures` and `Copperline-64x.zip` together in a private snapshot.

The audited set includes 119 static block outputs, six animations, 158 item paintings and 26 paired neutral masks. Some block faces share a cell or derive motion from it. The 16× result must match the current sprite pixel for pixel. The original 64× item silhouettes retain artist antialiasing. Fixed and tint layers keep reciprocal records and the same source cell. The Order Ledger differs from its earlier bake, so its old painting stays excluded. A new sheet or changed default needs a new comparison before reuse. Keep the ordinary export available on workers without the private library.

## Review and install

The default workspace is `.local/copperline-64x`. The original collection lives in its `original` subdirectory. The two ZIP names are `Copperline-64x.zip` and `Copperline-Original-64x.zip`. Each ZIP contains pack metadata, finished block art across the scanned namespaces, and applicable animation metadata. Reference packs, gallery previews, prompts and source sheets stay outside the ZIP. Reuse the same `--client` and `--out` for subsequent builds.

`--install` copies the selected ZIP to the client. Enable packs in **Options → Resource Packs**. For patch alignment place Copperline above Create 6, then PureBDcraft. Preserve the existing local compatibility pack. No client settings, mod JARs, game saves or source textures are rewritten. The scanner counts packs present on disk, even when disabled. Overlapping packs are read in filename order. This is an inventory, not a simulation of Minecraft's live resource stack.

The scan covers explicit block texture references in the repository's Coppermine models, ordinary client mod JARs and the launcher's locked Coppermine JAR cache. Vanilla block planning requires `--mode original --minecraft-jar <path>`. Items, entities, GUIs and arbitrary runtime renderers fall outside the block planner. A missing third-party sprite may be a dynamic binding. It is marked for review. Custom atlases and connected textures need visual checking. The tool does not assert redistribution rights.

## Recovery

Existing PNGs are preserved. A changed source is flagged for review. Use another `--out` folder for experiments. Keep the original output folder to retain request receipts. Under each namespace, `jobs` holds the exact prompt, input hashes, guide, raw response image and usage receipt. A saved raw sheet can finish an interrupted build locally with `build --max-requests 0`. If `pending.json` exists without a raw response, reconcile the request before archiving the marker. The tool avoids automatic paid retries.

Run `python -m unittest discover -s scripts -p 'block_textures_test.py'` for the offline tests.
