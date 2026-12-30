# Golem reach

For the five worker models, paint, names and equipment mounts, see [The docked golems](docked-golems.md).

Every golem reaches the 26 blocks around it: beside, above, below and diagonally. Besides its Project Table or Advanced Refinery, it uses two kinds of neighbouring block:

| Neighbour | Blocks | What golems do with it |
| --- | --- | --- |
| **Storage** | chests, trapped chests, barrels, Create Item Vaults | Fetch what a job is missing. Hold finished items when the drawer is full. |
| **Fluid source** | Springs, Create Fluid Tanks | Fill a golem's basin, water pots, and fill empty buckets for recipes. |
| **Conveyor** | Create Depots and belts | Take what a job is short of. Golems never put anything on them. |

## What golems do with reach

- **Fetch.** A golem short of an ingredient takes it from storage into the drawer. If the storage doesn't hold the ingredient itself, the golem looks up to three steps down for what makes it. A chest holding only a log is enough for an Artisan asked for sticks: it fetches the log, saws or crafts planks, then sticks. A golem makes at most one trip a second, and only while a job is short.
- **Workshop supplies.** Artisans leave a press Depot with a conduit extractor alone, even if it serves another table. They also leave the sawmill’s feed barrel, working Depot and conduit-linked collection barrel alone. Connect the [press](village-workshop-houses.md#from-presswright-to-order-ledger) or [sawmill](advanced-refinery.md#let-a-sawmill-supply-andesite-casings) to the Project Table so the Artisan waits for the missing part.
- **Overflow.** Finished items go to the drawer first. When the drawer is full, the whole batch goes into storage in reach, or the golem waits. A batch is never split.
- **Fluids.** Artisan and Process golems fill their basins from a Spring or tank in reach before they reach for filled buckets. The Gardener waters pots from one.
- **Buckets.** When a recipe needs a water or lava bucket and the drawer has an empty bucket, the golem fills it at a source in reach.

A Spring next to a golem is endless water. A golem never needs a bucket to use it.

## Feeding a station through its golems

A golem is also an intake port. Anything that inserts into a golem (a belt ending at it, a funnel, a chute, a hopper) goes straight into the drawer of the table or refinery it faces. Nothing comes back out that way. This is how a refinery with golems on all four sides still takes belt deliveries; it also catches items dropped on its top. A golem with no station in front refuses the items.

## Why only these blocks

Many blocks have slots, but slots don't say what they're for. A furnace's slots are input, fuel and output. A golem that treated it as a chest would take its coal and fill it with cobblestone. So a golem reaches only blocks a pack has marked as storage or as a fluid source. Everything else beside a golem is ignored, even if it has an inventory.

## How blocks are marked

Two block tags decide what golems reach:

- `data/coppermine/tags/block/golem_reach/storage.json`: item storage. It contains `#c:chests`, `#c:barrels` and `create:item_vault`.
- `data/coppermine/tags/block/golem_reach/fluid_sources.json`: tanks and endless sources. It contains `coppermine:spring`, `create:fluid_tank` and Create's creative tank.
- `data/coppermine/tags/block/golem_reach/conveyors.json`: take-only item sources. It contains `create:depot` and `create:belt`, as optional entries. Golems fetch from these but never overflow onto them, so a belt never fills up with a golem's output.

A block in a tag must provide the standard NeoForge item or fluid interface, which nearly every storage mod does. The golem asks from the face that looks toward it.

## Adding a mod later

**Storage and tanks** need no code. Add the mod's blocks to the tags as optional entries, so the pack still loads if the mod is removed:

```json
{
  "replace": false,
  "values": [
    { "id": "sophisticatedstorage:barrel", "required": false },
    { "id": "#sophisticatedstorage:chests", "required": false }
  ]
}
```

Many storage mods already add their blocks to `#c:chests` or `#c:barrels`. Those work as soon as the mod is installed.

**Machines** are a separate layer, still to be built. A machine needs a description of what its slots mean:

- which recipe type it runs;
- which side or slots take inputs, fuel and catalysts;
- where outputs come out;
- which tanks take fluids.

The plan is one data file per machine (or block tag), under `data/<namespace>/golem_machine/`. A golem in reach of a described machine would offer that machine's recipes to the planner, load its inputs, and collect its outputs. It would never guess. Machines with no slots, driven by right-clicks, would get a code adapter, as the Garden Pots have now.

## A new golem, or not?

| Need | Answer |
| --- | --- |
| A different job in the world (tending pots, moving freight) | A new golem |
| A new kind of recipe at the bench (filling, haunting, stonecutting) | A tool-slot mode on the Artisan |
| Reaching more storage or fluids | A tag entry |
| Running another mod's machine | A machine description (future) |
