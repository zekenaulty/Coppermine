# The Proving Ground

The Proving Ground is a flat Creative dimension, `mycraft:proving_ground`, for testing and editing village buildings.
It holds three things:

- **One village of the largest size (2)** at the origin, on flat grass, so you can see how each foundation, path and
  lamp meets the ground.
- **The showcase.** Every village building stands alone on its own plot, south of the village.
- **The Drafting Hall** between them. Its lecterns hold five guide books.

Edits made here can be exported for an agent to fold into the source. They can also be published live, so that new
villages in the same world save use them at once.

## Getting in and out

Craft a **Proving Gate** from one dirt and one glass, shapeless. To travel, use it with an empty hand:

- Outside the Proving Ground, the gate takes you in.
- Inside, it takes you back to the place you entered from. If that place is gone, it takes you to the Overworld
  spawn.

The Drafting Hall has a fixed gate. Every visitor also gets one in their kit. `/copperline qa go` and
`/copperline qa leave` do the same thing as the gate.

Inside, you are in Creative with an **inventory of your own**:

- On the way in, your survival inventory, ender chest and game mode are stored.
- On the way out, they are restored, and the Proving Ground inventory is kept for your next visit.
- Your first visit gives you a kit: the WorldEdit Wand, the five guides and a Proving Gate.

Leaving by any route swaps the inventories back. That includes team home gates, `/copperline home`, `/tp` and dying.
A bed in the Proving Ground never becomes a respawn point.

> [!NOTE]
> Only the vanilla inventory and the ender chest are swapped. Other mods' slots, such as Curios accessories and the
> Work Belt, are not. Leave anything valuable in those slots outside.

On your first visit you arrive in the Drafting Hall. The village and the showcase are built a few chunks at a time, and
the chat tells you when each is ready. After that you arrive on the village plaza. The dimension has no mobs, no
weather and no raids, and it is always noon.

The server config `serverconfig/mycraft-server.toml` has two settings in `[playtesting]`:

| Setting | Default | Meaning |
| --- | --- | --- |
| `provingGroundOpen` | `true` | Any player may use the gate and `/copperline qa`. Set `false` to allow only operators. |
| `provingGroundFolder` | empty | Absolute folder for exports, history and the inbox. When empty, the `qa/` folder in the game folder is used. |

## The village and the showcase

**The village.** Grass is at y 0, and the village is centered on the origin.

- `/copperline qa rebuild village` lays the village out again with the same seed.
- To use a world style and a new seed, add `plain`, `sky`, `stone` or `ocean`, for example
  `/copperline qa rebuild village sky`.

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
- other (any further `mycraft:village/` or `mycraft:expedition/v1/` template)

Dungeons are left out for now. Each building is placed exactly as its template stores it:

- unstyled and unrotated;
- with its jigsaw blocks kept;
- at the height a village gives it.

That height is read from sample village layouts.

Plots stand 20 blocks apart. On each plot:

- **Glass posts.** Light blue posts stand one block outside the four corners of the template box. They run from its
  lowest layer to its highest. The box is the space between them.
- **Gaps.** Where the template has no block, the plot has an invisible structure void, so an export keeps the gap.
- **The ledger.** A lectern in front of the box holds the plot's ledger, a book and quill. It lists the template id,
  size, corners, height against the ground, the script that builds the template, and its pools. The last page is for
  your notes. Exports carry every page.
- **A sign** with the template's name.

`/copperline qa goto <template>` takes you to a plot. `/copperline qa rebuild showcase` resets every plot from the
current templates, live templates included. `/copperline qa rebuild plot <template>` resets one plot. A rebuild
discards edits, so export first.

## Commands

Every command is under `/copperline qa`:

| Command | Does |
| --- | --- |
| `/copperline qa` | Status: what is built, the queue, and the export and inbox folders. Click a folder to copy its path. |
| `go`, `leave` | In and out, like the gate. |
| `village`, `hall`, `goto <template>` | Moves you inside. From outside, these take you in first. |
| `select [<template>]` | Sets your WorldEdit selection to a plot's template box: the plot you stand in, or the one you name. |
| `export [<template>]` | Exports your selection, or the plot you stand in. Name a new id to export a new building. |
| `live [<template>]` | Exports, then publishes the template in this world save. |
| `overrides` | Lists live templates. Each is marked as new, the same as shipped, or different from shipped. |
| `revert <template>` | Removes a live template and rebuilds its plot. |
| `import` | Publishes every template in the inbox live, then rebuilds their plots. |
| `rebuild [hall\|village [style]\|showcase\|plot <template>]` | Rebuilds part of the Proving Ground, or all of it. |
| `books` | Gives the five guides again. |

Commands run from the console or a function need operator level 2.

## Exporting for an agent

`/copperline qa export` writes two files in `qa/exports/<namespace>/<path>` in the game folder:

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
     `data/mycraft/worldgen/template_pool/expedition/v1/`, or use the steps in [WorldEdit](worldedit.md#building-for-villages).
     A building needs a `minecraft:building_entrance` jigsaw.
   - **`vanilla`.** This is a Minecraft plains template. You can ship the change as an override under
     `data/minecraft/structure/`, which also changes vanilla villages. Or copy it under `mycraft:` and point the pool
     at the copy.
3. Run the GameTest suite and open the pull request as usual.
4. To give the user a fixed template before a release, write it to `qa/inbox/<namespace>/<path>.nbt`. Then ask them to
   run `/copperline qa import`.
5. Once a jar with the change is installed, ask the user to revert the live template:
   `/copperline qa revert <template>`.

## Live templates

`/copperline qa live` and `/copperline qa import` write the template into the world save's
`generated/<namespace>/structures/` folder. They also drop the cached copy. Minecraft reads that folder before any
data pack, so:

- **Takes effect at once.** Every village this world save generates from then on uses the new template, in every
  dimension, with no restart and no new jar.
- **Existing villages keep their blocks.** Rebuild the village here, or explore new land, to see the change.
- **Other world saves are unaffected.** They keep the shipped buildings.
- **Ponder scenes still show the shipped building.** They read client resources.
- **A half-built village can mix versions.** It may place the new template into an area sized for the old one. Change
  live templates away from half-explored villages.

`/we template save` also writes into the same folder, as `mycraft:<category>/<name>`.

`/copperline qa overrides` lists every live template. It marks one as safe to revert when it matches the shipped
template block for block.
