# Trace a Copper & Canvas texture

Use this report before deciding whether a texture needs a new brief, a source repair or a rebuild.
It joins current provider files to the accepted descriptions, local artwork, producer mappings and a
specific ZIP. It reads existing inputs offline. It creates one new CSV and leaves the historical
coverage files and job plans alone.

Use the producer checkout for that edition, its locked client and mod cache, a verified artwork
checkout in `COPPER_CANVAS`, and a single verified pack. See [build inputs](canvas-releases.md).
Set `pack` to that ZIP and `work` to your scratch directory. Choose a new output path each time.

```bash
python scripts/art/brief_inventory.py --pack "$pack" --out "$work/briefs.csv"
```

Record the producer and artwork revisions alongside the two printed hashes. Run a separate report for
each edition. File presence accounts for the ZIP's enabled overlays. A mismatch between these inputs
can suggest false leads. The census does not identify the builder from pixels or certify the release.

## Read the row

- **Inventory.** One row per provider texture PNG, plus the core font definitions. Core means Minecraft,
  Create and Coppermine as indexed by [coverage](../scripts/art/coverage.py). Other providers have
  membership checks only. An edition-exclusive asset with no provider counterpart is outside this
  inventory. Read the coverage extras list separately.
- **Pack.** `supplied` records actual membership. `pack` compares the core edition against the game.
  A matching copy, a differing painting, a planned fallback and an uncovered path are different outcomes.
  A declared family may be omitted at 16×. A model reference can point to a missing pack entry.
  For editions without the default font include, the report identifies the retained game definitions.
  Bitmap consumers include declarations in both provider and pack fonts sharing the same name.
- **Brief.** `owners` names accepted objects. `shared_by` records explicit consumers. `linked` joins faces
  such as door halves. Draft proposals cannot create ownership. For a repair, inspect the whole object
  and its [paint plan](../.agents/skills/copperline-retexture/SKILL.md) before editing.
- **Producer.** `master` and `frames` describe local artwork. `inherits` names likely direct inputs.
  Follow those rows too. A copper bulb can use a body and a separate light. `layer_base` records the
  surface under a face. `family` names a deterministic construction. These are declared dependencies.
  They do not prove that a particular generator ran or that every required master is valid.
- **Consumers.** `model_references` includes provider model slots, parents and face aliases.
  `indirect_models` lists consumers through named atlas aliases and palette permutations.
  `particle_references` and `font_references` give particle and bitmap declarations. These are
  static clues. Check special renderers, tint, equipment, atlas filters and actual use separately.
  An empty cell cannot prove that a file is unused.
- **Animation.** `animated` and `pack_animation` record metadata signals, including unreadable metadata
  flagged for inspection. Confirm frame dimensions, physical order, timing, UVs and playback separately.
  The two Realms animations should come from the provider. A divisible strip can still have the wrong
  frame shape or count.

## Decide where to work

Filter `resolution` for `ambiguous` and `gap` first. Start with any **supplied** gaps. Look for a
deterministic recipe or a shared source before creating anything. Check the distinct `pack=missing`
rows even if they have descriptions. An unexplained file never authorizes a new job. A tint plane,
moving texture or derived state can lack its own brief by design. For a one-face change, use
[the patch checks](canvas-patches.md) after verifying the complete affected set.

For example, follow `create:fluid/potion_flow` through the potion still to the painted water strip.
For `create:item/cardboard_boots_amethyst_trim` inspect the base trim, palette key and amethyst
palette. A generated model sprite can have three inputs and no standalone PNG.

Run the offline checks from `scripts` with `python -m unittest art.brief_inventory_test`.
