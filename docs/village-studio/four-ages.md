# Four Ages

The landmark experiment extends the [three workshop trials](README.md). The Minecraft templates are separate candidates for a new district. No quest, recipe, profession, world generation or player save migration is installed.

| Review numbers | Site | Foundation | Second | Third | Fourth |
| --- | --- | --- | --- | --- | --- |
| 0–3 | Twinwheel Mill | Two large Create wheels under the loft | Coppermine ore wing | Lantern spire | Market canopies |
| 4–7 | Ironbridge Gate | Carriage arch and bridge rooms | Watchtower | Recessed guild store | Curtain walls and pools |
| 8–11 | Hearthleaf Inn | Veranda, kitchen and beds | Banquet hall | Sleeping tower | Hedge gardens with hidden chests |
| 12–15 | Meridian College | Reading rooms | Ribbed copper dome | Library annex | Orchard and covered walk |

The [saved proposal](landmarks.json) came from one Terra request using written descriptions of the references. Terra chose the room programs, siting, sequence, tower forms and palettes. The Python script makes the block decisions. The output follows the layout choices. The milestone prose is concept text. Both working wheels arrive at the first stage so the mill can operate throughout.

## Reproduce the trial

From the repository root with the Java 21 Coppermine setup and the [studio dependencies](../../scripts/underworks/requirements.txt), use a fresh output directory.

~~~powershell
python scripts/village_landmarks.py build docs/village-studio/landmarks.json .local/district
python scripts/village_landmarks_test.py
$trial = @('--offline','-Pcoppermine','-PcopperTests','-Plandmarks','-I','gradle/village-pilot.gradle','-PvillagePack=.local/district/landmarks.zip')
.\gradlew.bat @trial runGameTestServer
.\gradlew.bat @trial runClient
~~~

At the title screen send a request from a second shell. Wait for the flat world to open before sending the second request. Use a new nonce for each request.

~~~powershell
$request = 'runs/landmarks-client/village-workshop-review.request'
Set-Content $request 'open1 bootstrap' -Encoding ascii
# Once the world is visible
Set-Content $request 'show1 display' -Encoding ascii
~~~

Use `/village_workshop_review view 3` for the completed mill and `/village_workshop_review view 3 back` to look from behind. Each view places the building once in its own plot in **Copperline Landmark District**. F1 toggles the HUD. Use creative mode for interaction. Revisions require a fresh review save because a previous plot is retained once the entrance marker exists. The pack supplies structures only. A full template placed over a working site can overwrite inventory.

To request new design choices explicitly, use `python scripts/village_landmarks.py generate .local/new-district` with OPENAI_API_KEY. This sends one paid request and records the brief, response receipt and design. Compile the resulting street.json offline. An untested combination can fail validation or need visual work.

## Construction boundary

Each lot occupies 45 × 39 blocks with north at decreasing Z. The entrance jigsaw is fixed at (22, 0, 0) on the paving plane. The millstone drive changes direction behind the wheel. A cogwheel beside each millstone leaves its bottom free for a chute. The west wing imports the functional column and mill tags from the shipped ore mill template.

The semantic blueprint experiment in Maze Tile Lab informed the separate landing, access, stair and wing checks. Measurements are Minecraft blocks. Each later stage starts with the previous stage in memory. The compiler preserves tagged and modded cells, checks headroom along the approach and searches for routes to room and stair landmarks. The tower ladder and roof are outside this walking check. It approximates collision and assumes a flat site.

The ZIP contains sixteen full NBT structures. The JSON beside each structure records predecessor and target digests, unchanged coordinates, reverse-height removals, ascending placements and gross block demand. These are planning records for a possible construction crew. They do not account for salvage, scaffolds, item conversion, chunk residency, live inventories or partial failure. No golem build order is executed.

The isolated GameTest places all sixteen stages, checks each entrance, verifies water drive and rotation, puts cobblestone into eight millstones and requires sand in the corresponding barrels. It checks for the three later Coppermine milling columns. It does not prove the ore workflow, pathfinding, or automatic construction.

## Fourth-stage Minecraft captures

| Twinwheel Mill | Ironbridge Gate |
| --- | --- |
| ![Mill](mill-four.png) | ![Gate](gate-four.png) |
| **Hearthleaf Inn** | **Meridian College** |
| ![Inn](inn-four.png) | ![College](stars-four.png) |
