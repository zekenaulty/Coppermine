# Gunpowder and alternate mineral lines

Copperline 0.36.5 adds a dependable early gunpowder craft, efficient powered
mixing, and alternate tin and gold washing routes. The Advanced Refinery can
choose which terminal process its cobblestone line runs and exposes finished
goods through a distinct **Products** face setting.

## First powder, then powered batches

Craft **two charcoal and one flint into one gunpowder**: put two charcoal next
to each other, then place flint directly below the left charcoal. The small
shaped recipe fits the inventory crafting grid and the Project Table. Charcoal
comes from the tree and furnace economy; the existing gravel-milling recipe
guarantees one flint and one iron fine per gravel. Its optional Coal Dust is
not required for this recipe.

An **unheated Create Mechanical Mixer** turns the same two charcoal and one
flint into **two gunpowder**. It requires no fluid ingredient or heat source.
The manual recipe is shaped so Create does not also offer its lower-yield
shapeless-crafting conversion to the mixer. Both forms consume their actual
ingredients. Neither consumes XP.

The new recipes consume charcoal directly. They do not convert charcoal into
Coal Dust or change the established carbon-pellet and diamond recipes.
Gunpowder is the ordinary Minecraft item and can serve existing crafting and
Create machinery as well as future ammunition.

The existing Create route using Cinder Flour and regular Potion of Harming
fluid remains available to a workshop with brewing and fluid handling.

## Zinc washing also produces powder

The existing two-grain metal yield is preserved:

- **One zinc fine:** two washed zinc grains, plus a **1/18 chance** of one
  gunpowder, approximately **5.56%**.
- **One nine-fines zinc pile:** two washed zinc-grain piles, plus a **50%
  chance** of one gunpowder.

Loose and packed washing therefore give the same expected powder per input
fine. Packing still improves bulk handling; it does not create extra expected
powder by changing the unit of the recipe. These are independent probability
rolls, so a particular batch can differ from the average.

This calibration follows finished zinc yield: native Create washes crushed
raw zinc into nine nuggets with a 25% powder chance, while a Coppermine fine
washes into grains worth two nuggets. The new byproduct connects the pack's
actual cobblestone-derived fines to that existing industrial supply idea.

## Choose a useful sand or gravel branch

Each route consumes its feed. Existing non-metal washing results remain:

- **Wash gravel:** 25% chance of one flint, 12.5% chance of one iron nugget,
  and **25% chance of one tin fine**. Each result rolls independently.
- **Wash ordinary sand:** 25% chance of one clay ball and **10% chance of one
  gold fine**, rolled independently.
- **Crush ordinary sand:** the existing recipe gives **one guaranteed clay
  ball** and a **15% chance of one gold fine**.
- **Crush gravel:** the existing mixed-metal route retains its iron, copper,
  zinc, clay, flint, and Coal Dust outputs.

An Encased Fan washing setup or Hydraulic Washing Chamber can run the washing
recipes. Native Crushing Wheels and the Paired Roll Crusher can run the sand
crushing recipe. JEI displays the server's loaded recipe and every result.

Wash the resulting tin or gold fines again to make two washed grains per
fine, then smelt them; nine grains form a pile that smelts to one ingot. The
Advanced Refinery performs this established consolidation and finishing path
when **Refine** is enabled and the kiln has suitable heat.

These are alternate supply choices. A dedicated Iron Mesh gives one tin fine
per feed, four times the expected tin of gravel washing, plus its Coal Dust
byproduct. A Copper Mesh gives a 30% gold-fines chance, three times sand
washing's expected gold, and also guarantees Luminous Grit. These comparisons
describe material yields, not a measured survival production rate. In an
Advanced Refinery with several meshes fitted, the highest-tier usable mesh
runs every Gravel crush charge. Every upgrade retains earlier products:
Copper and later tiers also supply tin, and Gold and Diamond guarantee one
gold fine in addition to the inherited 30% extra roll.

Ordinary sand washing is extended at `create:splashing/sand`, and gravel
washing at `create:splashing/gravel`, replacing their native definitions.
There are no competing same-input washing recipes. Red-sand washing retains
its native results. Gravel crushing does not return sand: the pack already
mills sand into gravel, so returning it with valuable extras would create a
repeating resource loop.

## Select the Advanced Refinery route

Open **Refine** and select the cobblestone route:

- **Gravel crush** is the existing default. The line mills cobble into sand,
  mills sand into gravel, and crushes that gravel. This route also runs the
  highest-tier fitted mesh, keeping all of that tier's inherited products.
- **Gravel wash** uses the same two milling stages and then washes the gravel.
- **Sand crush** mills cobble once and then crushes the sand.
- **Sand wash** mills cobble once and then washes the sand.

Only Gravel crush uses the fitted meshes. They stay installed when choosing
another route. The deepslate line remains independent. Each selected route
uses its actual recipe stages and processing time; washing has its own fan
exposure cost.

The selector configures the refinery's built-in generated rock stream. Use
the ordinary fan, washing chamber, mill, or crusher for separately supplied
sand and gravel. The shared workshop continues to serve crafting and golems.

Changing route keeps products that were already produced and resets unpaid
source progress. The route travels with a packed refinery, and older saves
start on Gravel crush. Paid washing finishes when Refine is switched off;
that switch stops new finishing charges. Power, operating-fluid, and redstone
pauses continue to hold the existing work safely.

## Export every finished product

Open the refinery workbench's **Sides** controls and set a connected face to
**Products**. Attach an extracting funnel, hopper, or item-capable conduit.
This is the output for finished refinery materials and completed smelting or
mechanical-crafting results.

While **Refine** is enabled, fines, washed piles, and other materials awaiting
the line's consolidation stay available to finish processing. Finished
gunpowder, ingots, flint, clay, and other byproducts can leave. The private
working bay, unfinished timed jobs, crafting grid, and installed fittings are
not product inventory.

Completed products held behind a full drawer are also available to the
Products port. Extracting a byproduct therefore makes room for the remainder
of the same paid batch without rerolling it. Partial extraction leaves the
unmoved quantity in its original place. Saving or packing preserves those
quantities and any work still in progress.

**Storage** remains the all-stock drawer access for deliberately taking raw
materials. **Output** retains its existing meaning of the pinned crafting
result. Ordinary Project Tables do not offer the refinery-only Products role.
Like Storage extraction, Products moves physical stock without applying
crafting reserves. Reserves protect supplies from automated ingredient
spending; they do not prevent a configured hopper or funnel from taking goods.

## Source records

- [Manual and processing recipes](../coppermine/src/main/resources/data/coppermine/recipe/)
- [Native-ID washing overrides](../coppermine/src/main/resources/data/create/recipe/splashing/)
- [Bulk assay generator](../scripts/assay_piles.py)
- [Advanced Refinery](../coppermine/src/main/java/dev/zythis/coppermine/AdvancedRefineryEntity.java)
- [Pinned Create zinc washing](https://github.com/Creators-of-Create/Create/blob/mc1.21.1-6.0.10/src/generated/resources/data/create/recipe/splashing/crushed_raw_zinc.json)
- [Pinned Create gunpowder filling](https://github.com/Creators-of-Create/Create/blob/mc1.21.1-6.0.10/src/generated/resources/data/create/recipe/filling/gunpowder.json)
