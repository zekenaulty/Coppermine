# The Proving Ground

The Proving Ground is a flat Creative dimension, `coppermine:proving_ground`, for testing village buildings and Underworks courts.

- **One village of the largest size (2)** at the origin, on flat grass, so you can see how each foundation, path and
  lamp meets the ground.
- **The showcase.** Every village building stands alone on its own plot, south of the village.
- **The Drafting Hall** between them. Its lecterns hold six guide books.
- **The dungeon wing** has six full-size courts with editable mechanisms, individual ledgers and linked Schematic Tables.
  Optional [room studio packs](dungeon-studio/README.md) add rehearsal drafts after those six courts.

Export your edits and ledger notes for a pack update, or publish them live. Newly generated villages and Underworks courts in the same save can then use the edited template. Studio drafts have no generation pool. Publishing under their own ID only updates that draft.

## Getting in and out

Craft a **Proving Gate** from one dirt and one glass, shapeless. To travel, use it with an empty hand:

- Outside the Proving Ground, the gate takes you in.
- Inside, it takes you back to the place you entered from. If that place is gone, it takes you to the Overworld
  spawn.

The Drafting Hall has a fixed gate. Every visitor also gets one in their kit. `/coppermine qa go` and
`/coppermine qa leave` do the same thing as the gate.

Inside, you are in Creative with an **inventory of your own**:

- On the way in, your survival inventory, ender chest and game mode are stored.
- On the way out, they are restored, and the Proving Ground inventory is kept for your next visit.
- Your first visit gives you a kit: the WorldEdit Wand, the six guides, eight survey markers, a Schematic Table and a
  Proving Gate.

Leaving by any route swaps the inventories back. That includes team home gates, `/coppermine home`, `/tp` and dying.
A bed in the Proving Ground never becomes a respawn point.

> [!NOTE]
> Only the vanilla inventory and the ender chest are swapped. Other mods' slots, such as Curios accessories and the
> Work Belt, are not. Leave anything valuable in those slots outside.

On your first visit you arrive in the Drafting Hall. The village and the showcase are built a few chunks at a time, and
the chat tells you when each is ready. After that you arrive on the village plaza. The Proving Ground stays at noon with no weather, raids or natural monster spawns.

The server config `serverconfig/coppermine-server.toml` has two settings in `[playtesting]`:

| Setting | Default | Meaning |
| --- | --- | --- |
| `provingGroundOpen` | `true` | Any player may use the gate and `/coppermine qa`. Set `false` to allow only operators. |
| `provingGroundFolder` | empty | Absolute folder for exports, history and the inbox. When empty, the `qa/` folder in the game folder is used. |

## The village and the showcase

**The village.** Grass is at y 0, and the village is centered on the origin.

- `/coppermine qa rebuild village` lays the village out again with the same seed.
- To use a world style and a new seed, add `plain`, `sky`, `stone` or `ocean`, for example
  `/coppermine qa rebuild village sky`.

A rebuild clears a 273-block square back to flat ground. It also removes the villagers and everything else in it.

**The showcase.** It starts at x -160, z 200. Each row holds one pool:

- squares
- homes
- workshops
- jobs
- works
- yards
- greens
- decor
- industry (the village industry plans)
- pieces (streets, roads, lamps and the fitter's shop)
- other (any further `coppermine:village/` or `coppermine:expedition/v1/` template)

Each village building is placed exactly as its template stores it:

- unstyled and unrotated;
- with its jigsaw blocks kept;
- at the height a village gives it.

That height is read from sample village layouts.

Plots stand 20 blocks apart. On each plot:

- **Survey markers.** Four linked markers stand on the ground one block outside the corners of the template box. They
  carry the template id and frame exactly the box, from its lowest layer to its highest. Their lines trace it.
- **A Schematic Table** beside the sign, linked to the markers. Its buttons select, export, publish, revert and rebuild
  the plot without commands. See [Survey markers and the Schematic Table](#survey-markers-and-the-schematic-table).
- **Gaps.** Where the template has no block, the plot has an invisible structure void, so an export keeps the gap.
- **The ledger.** A lectern in front of the box holds the plot's ledger, a book and quill. It lists the template id,
  size, corners, height against the ground, the script that builds the template, and its pools. The last page is for
  your notes. Exports carry every page.
- **A sign** with the template's name.

`/coppermine qa goto <template>` takes you to a plot. `/coppermine qa rebuild showcase` resets the village showcase from the
current templates, live templates included. `/coppermine qa rebuild plot <template>` resets one plot. A rebuild
discards edits, so export first.

## Review an Underworks court

Use **`/coppermine qa dungeons`** for the court directory. Click a hall name to visit it. The ledger and Schematic Table stand outside the markers near the entrance. On a visit to an existing Proving Ground, missing courts look for clear ground along the east aisle. The installer skips player builds and occupied sites. If every candidate for a hall is occupied, chat names the missing hall and you can make space for it later.

1. Walk the room before flying over it. At Bellfoundry Ring, check whether you can see the gallery marksman from cover and get clear of the Colossus's hammer. At Counterweight Gallery, read the wall casting from the controls, then follow each piston to the weight it moves.
2. Edit blocks in the frame. The Survey Vault seal carries the encounter definition. Inputs, spawn points, gate, lamps and payout outlet are positioned relative to its facing. If you relocate a lever, keep its connection to the sampled input or update the encounter definition in source.
3. Press **Try room** on the plot's Schematic Table to test a copy of your current edits. The editor's seal stays dormant while you work the encounter in a private bay. Use the **Restart** chat link to replay the same draft, or **Return to plot** to revise it and take a new copy.
4. Write what you changed and what you observed in the plot's ledger, then replace the book on its lectern. **Export** captures the current room, the block changes, the seal definition and your notes. You can export an unfinished draft.
5. **Go live** publishes a validated room for newly generated courts that choose its template in this world save. Existing generated blocks and claimed hoards keep their state. Publish between expeditions because a partly generated court can contain chunks placed at different times. **Revert** removes the override and rebuilds the editing plot. Export work you want to keep first.

The reserved court space is **41 wide × 14 high × 41 deep**, including the floor. A live replacement must fit, contain one configured seal and enclose its rotated encounter bounds. A draft can be larger while you work.

| Bellfoundry Ring editing plot | Its linked Schematic Table | Counterweight Gallery draft |
| --- | --- | --- |
| ![Bellfoundry Ring with the survey frame and ledger outside the entrance](evidence/underworks/drafting-plot.webp) | ![Schematic Table showing the room bounds and Try room control](evidence/underworks/schematic-table.webp) | ![Editable pistons and weight rails inside the gallery](evidence/underworks/counterweight-draft.webp) |

Up to four authors can rehearse at once. On first use, stay near the table while it finds a clear site. The search skips existing builds and occupants. You keep Creative flight and invulnerability while reviewing triggers, cover, spawn positions and gate operation. Use a Survival expedition to judge incoming damage, supplies and fight difficulty. Rehearsals award no campaign purse or dungeon field notes.

For a permanent pack change, use the generator listed in the export's `owner` field. The two arenas use `scripts/dungeon_arenas.py` and the piston gallery uses `scripts/dungeon_puzzle.py`. Encounter definitions live in `coppermine/content/dungeons/`. Port both the physical edits and any changes to relative encounter anchors before regenerating the native template.

The export records the room as it stands. Unwaxed copper can oxidize while you review it. If that patina appears in the diff, use the ledger to say whether it belongs in the shipped room.

## Survey markers and the Schematic Table

Markers and a table export a building without commands, much like BuildCraft's land marks and architect table. They
work in any dimension. Export, Go live, Revert and Rebuild follow the same rules as the commands: anyone may use them
while `provingGroundOpen` is `true`, otherwise only operators. Rebuild works only on showcase plots.

| Block | Recipe (shapeless) |
| --- | --- |
| **Survey Marker** | One lapis lazuli and one stick make four. |
| **Schematic Table** | A crafting table, a paper and a lapis lazuli. |

To frame a building:

1. Stand a marker on the ground one block outside each corner of the building. Three markers in an L are enough.
2. Use a marker with an empty hand and press **Link in line**. It links to the nearest marker in line east or west,
   and to the nearest north or south. It looks up to 64 blocks along the line and 16 blocks up or down. Each marker
   takes one link per axis, so four corners make one ring, and a framed building never links to its neighbour. Press
   it on the opposite corner to close the ring.
3. Linked markers draw blue lines between them. White lines show the box's floor, its roof at a fixed height, and its
   vertical extent at each marker.
4. Place a Schematic Table nearby. It frames the marker group nearest it, within 16 blocks. **Link markers** on the
   table picks the nearest group again.

The box is the space strictly between the markers, so the markers themselves are never exported. The markers must
span both directions with at least one block between them. Every marker in a linked group shares these settings. The
marker screen and the table screen both edit them, and **Save** applies them to the whole group:

| Setting | Meaning |
| --- | --- |
| Schematic name | The template id, such as `village/homes/my_cottage`. The `coppermine` namespace is assumed; write `minecraft:` in front for a vanilla house. |
| Down | Layers below the markers' own layer that the box includes: foundations, cellars, the dirt under a path. `0` starts at the markers' layer. A negative value starts above it. Range -16 to 64. |
| Height | Layers counted up from the markers' own layer. Range 0 to 64. |
| Height: auto | Ignore Height and reach the tallest block inside the frame, up to 64 layers. The box grows as you build. |

Every button saves the typed settings first, then acts:

| Table button | Does |
| --- | --- |
| Save | Applies the settings to every marker of the group. |
| Link markers | Frames the nearest marker group again. |
| Select | Makes the box your WorldEdit selection, so `/we` commands and the outline work on it. |
| Export | Like `/coppermine qa export <name>` on the box: writes the template, the `.json` with its diff, and history. On a showcase plot the ledger notes come along. |
| Go live | Like `export`, then publishes the template in this world save. |
| Revert | Removes the live template, and rebuilds the plot when this is a showcase plot. |
| Rebuild | Resets a showcase plot from the current template. Edits are lost. |
| Try room | On a dungeon plot, opens a separate copy of the current framed room for an encounter rehearsal. |

A marker's own screen has **Save**, **Link in line** and **Unlink**. Unlink removes all of that marker's links;
breaking a marker does the same. Markers break at a touch, give light and let you walk through.

## Commands

Every command is under `/coppermine qa`:

| Command | Does |
| --- | --- |
| `/coppermine qa` | Status: what is built, the queue, and the export and inbox folders. Click a folder to copy its path. |
| `go`, `leave` | In and out, like the gate. |
| `village`, `hall`, `goto <template>` | Moves you inside. From outside, these take you in first. |
| `dungeons` | Visits the dungeon wing and lists its courts. Click a name to visit its plot. |
| `tryout restart`, `tryout leave` | Replays your copied room or returns you to its editing plot. |
| `select [<template>]` | Sets your WorldEdit selection to a plot's template box: the plot you stand in, or the one you name. |
| `export [<template>]` | Exports your selection, or the plot you stand in. Name a new id to export a new building. |
| `live [<template>]` | Exports, then publishes the template in this world save. |
| `overrides` | Lists live templates. Each is marked as new, the same as shipped, or different from shipped. |
| `revert <template>` | Removes a live template and rebuilds its plot. |
| `import` | Publishes every template in the inbox live, then rebuilds their plots. |
| `rebuild [hall\|village [style]\|showcase\|plot <template>]` | Rebuilds part of the Proving Ground, or all of it. |
| `rebuild dungeons` | Resets the six standard courts from their current templates. Export outstanding edits first. Installed studio drafts are preserved. |
| `books` | Gives the six guides again. |

Commands run from the console or a function need operator level 2.

## Exporting for an agent

`/coppermine qa export` writes two files in `qa/exports/<namespace>/<path>` in the game folder:

- `<path>.nbt`, the template;
- `<path>.json`, the hand-off for the agent.

It also copies both files to `qa/history/<UTC time>/`. On the shared test instance the folder is
`D:\Copperline\qa\exports`.

The export reads your WorldEdit selection if you have a complete cuboid. Otherwise it reads the plot you stand in. Two
things are filtered out:

- **Entities.** Fixtures are kept: item frames, paintings, armor stands, displays, and any entity type the shipped
  template has. Mobs and dropped items are left out.
- **Untouched ground.** Where the shipped template has a gap and the world still holds untouched ground, the gap is
  kept.

The JSON holds:

| Field | Meaning |
| --- | --- |
| `template`, `title`, `group`, `pools` | What the building is |
| `exportedAt`, `player`, `live` | When, by whom, and whether it was also published |
| `size`, `shippedSize` | The new size and the shipped size |
| `world.min`, `world.max`, `world.ground` | Where it was read, and the ground plane |
| `shift` | Add this to an export position to get the shipped template position. It is zero unless the box grew or moved. |
| `firstLayer` | How far above the ground the first layer sits; negative means below |
| `owner` | `kind`, `script`, `shipped` path and `advice`. See the next section. |
| `diff.changes` | Every position that differs from the shipped template, lowest layer first, as `x y z: before -> after`. Positions are in shipped-template coordinates. `gap` means the template leaves that position alone. At most 5000 entries are listed. |
| `jigsaws` | Each jigsaw's position, orientation, name, target and pool |
| `ledger` | The pages of the plot's ledger, or of a book held in either hand |
| `sourceTemplate`, `surveySeals`, `owner.encounterSource` | For a dungeon plot, the room you edited, each seal's location and facing with its embedded encounter, and the corresponding encounter source when present. Naming a draft separately preserves the original room identity. |

### Picking up exports (for agents)

When the user asks you to pick up Proving Ground exports:

1. Read each `qa/exports/**/*.json`. On the shared test instance this is `D:\Copperline\qa\exports`. The `ledger`
   pages say what the user wanted.
2. Act on `owner.kind`:
   - **`script`.** The template is generated, so do not just copy the nbt: the next run of the script would undo it.
     - Port every `diff.changes` line into `owner.script`. Shipped-template coordinates are the coordinates the
       script uses.
     - Run the script.
     - Check that the regenerated nbt now matches the export, block for block (nbtlib).
     - `village/v1` industry belongs to `scripts/village_schematics.py`. Coordinate with that script's owner before
       changing it.
   - **`hand`.** Replace `owner.shipped` with the exported nbt.
   - **`new`.** Copy the nbt to `owner.shipped`. Add it to a pool in
     `data/coppermine/worldgen/template_pool/expedition/v1/`, or use the steps in [WorldEdit](worldedit.md#building-for-villages).
     A building needs a `minecraft:building_entrance` jigsaw.
   - **`vanilla`.** This is a Minecraft plains template. You can ship the change as an override under
     `data/minecraft/structure/`, which also changes vanilla villages. Or copy it under `coppermine:` and point the pool
     at the copy.
3. Run the GameTest suite and open the pull request as usual.
4. To give the user a fixed template before a release, write it to `qa/inbox/<namespace>/<path>.nbt`. Then ask them to
   run `/coppermine qa import`.
5. Once a jar with the change is installed, ask the user to revert the live template:
   `/coppermine qa revert <template>`.

## Live templates

`/coppermine qa live` and `/coppermine qa import` write the template into the world save's
`generated/<namespace>/structures/` folder. They also drop the cached copy. Minecraft reads that folder before any
data pack, so:

- **Takes effect at once.** Every village this world save generates from then on uses the new template, in every
  dimension, with no restart and no new jar.
- **Existing villages keep their blocks.** Rebuild the village here, or explore new land, to see the change.
- **Other world saves are unaffected.** They keep the shipped buildings.
- **Ponder scenes still show the shipped building.** They read client resources.
- **A half-built village can mix versions.** It may place the new template into an area sized for the old one. Change
  live templates away from half-explored villages.

`/we template save` also writes into the same folder, as `coppermine:<category>/<name>`.

`/coppermine qa overrides` lists every live template. It marks one as safe to revert when it matches the shipped
template block for block.
