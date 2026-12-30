# Copper & Canvas · From a field sketch to a handheld tool

The stone hammer's 64× painting had a fine grain, but its edges still moved in four-pixel steps.
The packer had kept the old 16× cutout. A new drawing can supply its own contour. Give the artist
a material reference and a short brief, preserve the drawing's transparency and check the result
at the sizes a player sees.

See [the three in-game comparisons](evidence/504-field-kit/) for the original outlines,
the new drawings and the limits of the higher-resolution overlay.

## Decide who owns the outline before painting

Record the exact texture, resolved parent, layer and every consumer, metadata, tint and alpha
policy. Check renderer use too. Stop on an ambiguous consumer. A file under `textures/item`
alone cannot settle this decision.

* A new independent, static, binary cutout on a direct generated or handheld model with one
  layer uses `painted-cutout`. Preserve the original transparent file privately, its SHA-256,
  cell coordinates and padding. For a project item use the sheet command below. For a provider
  item verify the model and sprite from the locked JAR with `canvas_item_sheet.verified_policy`,
  rule out other consumers and use the same `render` function. Never flatten the cell to RGB,
  borrow a mask, or enlarge a smaller edition to make another.
* A UV layout, tint layer, partial alpha, shared layer, animation, map mark or HUD icon needs
  its own verified geometry and compositing contract. Keep approved native cells in
  `approved_items` and reviewed repairs in `approved_repairs`. Never bypass those checks
  by declaring an item free.

At each size compare the **decoded final PNG** with the untouched cell using
`art.canvas_guides.check_painted_alpha`. It independently reduces the source alpha to the
target size and checks every pixel at half coverage. Recheck the ZIP member against the
reviewed PNG bytes. A count of enclosed holes cannot detect a filled notch. Record required
clear paths and solid landmarks in the brief and test both. For the [Mechanical Belt](evidence/838-connector/),
the slot background must show between the ends all the way down to the bend. The lower
strap stays solid. Inspect on light and dark grounds and in inventory, hand and dropped views.
Reject a failed comparison before promotion. A pixel match cannot judge an incorrect drawing.

## Preflight an independent item

For the generic producer declare one image per reviewed item. This example is a dry-run plan
for Create 6.0.10. Save it as a private JSON file and point `PLAN` at it.

```json
{
  "jobs": [{
    "object": "create:item/belt_connector",
    "reference": false,
    "sprite": true,
    "padding": 110,
    "item_policy": {
      "parent": "minecraft:item/generated",
      "layer0": "create:item/belt_connector",
      "alpha_policy": "painted-cutout"
    }
  }]
}
```

    python scripts/copper_canvas.py paint "$PLAN" --dry-run --max-requests 0

The padding is in source pixels and belongs to this drawing. Record a new choice for a new
drawing. The producer checks the effective model, source, shared consumers and metadata before
building a request. This example should print a transparent job with zero guide images. If
the sprite flag is false or the declaration is absent, stop before spending. The standalone
study also needs its locked provider even for a prompt preview.

For the oak door, run the same dry run with `art-and-assets/copper-canvas/plans/pilot-506.json`
and the configured style reference. The object expands into two jobs. Only the linked upper
and lower block textures use the magenta layout guide. The inventory face declares its own
`sprite` and `item_policy` and uses `alone` to exclude the block guide instructions.
Check for four clear upper panes in two rows and a clear outer margin on the drawing and
each edition. A historical explicit target bypasses face expansion and still needs a policy
before repainting. Do not copy the declaration to another wood or a shared copper sprite.

A new independent consumer needs renderer evidence and model and texture hashes in
`canvas_item_sheet.REVIEWED`. Verify the parent and exact layer, look for other consumers,
tint providers and client rendering hooks, and identify the previous master pair if it exists.
Use the separate approved project list for the offline field-kit sheet. A custom renderer
with no resolved contract remains blocked. Neither switching to a guided job nor borrowing
another target authorizes a different outline. Existing animated strips, explicit UV surfaces
and layered armor retain their own validation.

Both native and requested single images pass through `painted_cell`. Keep the original PNG
unchanged in private storage before finishing. Retrieve it by its recorded SHA-256 and check
the bytes. The master retains the full padded RGBA cell. Its sidecar binds the original,
policy, padding, pixel digest and a rendered PNG hash for every edition in
`canvas_build.SIZES` (16× through 128×). The connector study exports only its independently
pinned 16×, 32× and 64× previews. A 128× receipt verifies the file. GPU qualification remains separate.
When available, the packer checks the cached response. In full and selective builds it checks
the registry, master and final PNG before ZIP creation. An exact registered legacy master and sidecar may still
be packed. They do not authorize new opaque requests. Never infer original coverage from a
master that has already lost the drawing's alpha.

## Plan the sheet

1. Pin the [baseline and art](../.agents/skills/copperline-retexture/references/copper-canvas-checkpoint.md)
   and read the [style guide](../art-and-assets/copper-canvas/style-guide/). Reuse suitable paintings
   first. Record references, permissions, target IDs, layout and expected openings before drawing.
   Keep private source art, provider records and experimental overlays outside Git.
2. Trace the model and its parents, overrides, aliases, renderers and all the packs in use. This
   example is for flat items backed by project files. Check both the thing a player carries and
   the item in a chest. Coppermine converts a carried field bag to a work belt.
3. Give each object a square cell in reading order with a transparent margin. Keep its padding.
   Require enough space for a real handle, a continuous rim and a clean gap in a loop. Inspect
   the sheet before cutting. The importer cannot tell a receiver from a lens.

**Reusable style direction**

> Paint original tools for the same illustrated field journal. Use the supplied project painting
> for line weight, light and materials. Draw bold gouache planes, dark local ink at joints and
> a few bright facets where hands wear the edges. Light from upper left. Keep a quiet face and a
> clean, smooth outer contour. One complete object per square, centred with clear space on all four
> sides. Transparent RGBA, no cast shadows, panels, text or divider lines.

**One tool** · Add the project hammer for identity and the clockwork chopper for oak and ink.

> A hand-hewn slate mallet. Run the honey-oak haft from lower left through a leather lashing
> to the upper right. Turn the broad stone head across the haft. Clip its corners, chip one
> edge and leave two long fine splits in the grip. Fill about 88% of the square.

**One sheet** · Use the reviewed hammer and chopper for style. Each cell is a separate brief.

| Position | Subject | Preserve |
| --- | --- | --- |
| Upper left | Survey lens | Turquoise lens, brass ring, short leather grip down-left |
| Upper right | Field bag | Cognac flap, one square buckle and clear air under the arched handle |
| Lower left | Survey receiver | Copper case, dark base, blank teal display and capped brass antenna |
| Lower right | Spring anklet | Thick brass loop, dark lining, silver spring hinge and a clear centre |

## Make a reversible selection

Use the [pinned Python dependencies](../scripts/canvas-requirements.txt). The commands are
offline and accept a reviewed transparent PNG from any permitted source. Set `work` to a new
scratch area containing the verified 64× `base.zip` and the two original PNGs.

```bash
python scripts/canvas_item_sheet.py "$work/base.zip" "$work/stone-hammer.png" "$work/tool" \
  --size 64 --columns 1 --items coppermine:item/stone_hammer --holes 0 > "$work/tool.json"
python scripts/canvas_item_sheet.py "$work/base.zip" "$work/expedition-kit.png" "$work/kit" \
  --size 64 --columns 2 --items coppermine:item/survey_lens coppermine:item/field_bag \
  coppermine:item/survey_receiver coppermine:item/spring_anklet --holes 0 1 0 1 > "$work/kit.json"
```

Inspect the hashes, cell and sprite bounds, area and sizes of the enclosed clear regions.
`--holes` is optional. Use it whenever the design depends on an opening. Check that both
selections have the baseline's header, then add the hammer to the kit in a **new** folder.

```bash
item=assets/coppermine/textures/item
cmp "$work/tool/pack.mcmeta" "$work/kit/pack.mcmeta"
mkdir "$work/combined"
cp -R "$work/kit/." "$work/combined/"
cp "$work/tool/$item/stone_hammer.png" "$work/combined/$item/"
python scripts/canvas_patch.py "$work/base.zip" "$work/combined" "$work/field-kit.zip" \
  --overlay --expect "$item/stone_hammer.png" "$item/survey_lens.png" "$item/field_bag.png" \
  "$item/survey_receiver.png" "$item/spring_anklet.png"
```

For just the hammer use `"$work/tool"` as the selection and list only its path in `--expect`.
Leave the baseline untouched. Select the overlay above it on a disposable client. Remove the
overlay and reload to roll back. Follow [the patch checks](canvas-patches.md) before adopting
a change. Rebuild other editions from the same original art against each matching baseline.

## What the checks establish

- The importer expects a complete grid of square cells, one connected shape per cell,
  a simple 1.21.1 pack and a project-provided 16× item. The model must use one direct
  generated or handheld layer. Static binary cutouts only. It rejects other references
  in project and baseline models. External JARs and custom renderers still need inspection.
- Colour is filtered with premultiplied alpha. The cut at half alpha happens at 16, 32,
  64 or 128 pixels. The silhouette can follow finer steps. Minecraft still draws discrete
  texels and extrudes the cutout. Inspect a diagonal grip, the top of the head and any
  fine projecting parts against light and dark backgrounds. Check the real slot, the hand
  and a rotating drop as well as a flat display.
- Keep a separate record of generation requests, cells attempted, accepted cells, retries,
  style references, dimensions, provider usage if visible and actual in-game checks.
  Resizing one drawing four times still gives one unique drawing. Tool usage and API
  receipts have separate accounting. Apply [the spending rules](../.agents/skills/copperline-retexture/SKILL.md#spending-money)
  before any paid operation.
- The selections here are candidates. They do not update the master library, default art,
  a release manifest or the separate Copperline collection. Preserve approved work through
  the reviewed asset checkpoint process, including source records and derived sizes.

## Reuse an approved item

[Artwork snapshot 5](https://github.com/zekenaulty/Coppermine/pull/760) supplies the five field items
and the four Brass Kestrel inventory pieces. Each armor piece uses twenty files. Five rank bases each
have a separate metal tint mask. The three fitting families each have three overlays, and one more
overlay shows wear. The equipped models and game rules are unchanged.

The [reader](../scripts/art/approved_items.py) selects a finished cutout by resolution. Each of the
85 records has four PNG digests. The sheet holds the four approved sizes at their native resolutions.
The packer checks the complete record set before filtering the selection. For each selected sheet it
checks the master, every cell, clear padding, alpha, hidden color and metal masks, then installs the
selected PNG after general cleanup. A legacy snapshot still uses its existing painter. An incomplete
mix of old and new records is an error. Confirm the artwork inventory before using either.

For one hammer, set `COPPER_CANVAS` to the verified artwork checkout. Use the locked provider JARs
and [release environment](canvas-releases.md). Place a verified 64× control made with the same
producer, settings and edition name but the earlier artwork in `$work/base.zip`. Set `edition`
to the exact value previously passed to `--name`. Use fresh output paths.

```bash
python scripts/copper_canvas.py pack "$work/hammer" --size 64 --name "$edition" --no-font \
  --only coppermine:item/stone_hammer
python scripts/canvas_patch.py "$work/base.zip" "$work/hammer" "$work/hammer.zip" \
  --copy-compressed --expect assets/coppermine/textures/item/stone_hammer.png
```

The selection contains the hammer and pack metadata. Compare the hammer bytes with a clean build.
The [patch check](canvas-patches.md) refuses a no-op. If the baseline already has the new hammer,
compare hashes directly. For an isolated tint check select `coppermine:item/armor/chestplate/base_4_metal`.
Check a complete set in the game before shipping any armor changes. The first damper can change a
single low-contrast pixel in a small slot. Keep the tooltip for the exact count.

Use 64× for ordinary play. A 128× item overlay can be tried independently on a 64× pack. The overlay
does not exercise a full 128× atlas. There are no approved cutouts above 128×. A reference to earlier
art uses the single 128× cell. Keep ordinary paint plans away from these records. For a revision,
review all four cutouts, preserve the prior checkpoint and submit the approved replacements through
the artwork branch. A local overlay or a successful extraction never changes an approval.

## Native repairs for separate layers, UVs and animation strips

For the 97 repairs reviewed in [the workshop](https://github.com/zekenaulty/Coppermine/issues/504#issuecomment-8198711992)
and [plant trials](https://github.com/zekenaulty/Coppermine/issues/504#issuecomment-8199030203), retain the original
paintings. The artwork checkpoint adds a PNG and record per target under
`masters/copper_canvas/repairs/<namespace>/<path>`. These sheets are inputs to the
[repair reader](../scripts/art/approved_repairs.py) only. Each cell preserves the provider's full geometry at
16×, 32× or 64×. This includes the long held-material atlas, tint planes, whole horse UVs and two complete saw
strips. The existing 128× painter remains available. A fitting without a painting at that size falls through to
the original game asset in a full pack.

Use a complete verified artwork checkout. A library without the repair directory retains legacy behavior.
The [plan](../art-and-assets/copper-canvas/plans/native-repairs.json) pins the exact 97 records and each
underlying edition's dimensions and RGBA. Only the double-barrel fitting expects an absent base. A changed
provider, timing file, painting or sheet requires review. An isolated `--only` build checks the whole set of
records and sheet digests before extracting selected cells. The packer checks geometry, binary alpha, hidden RGB,
clear padding, cell digests and output timing before writing the native art after ordinary cleanup. This preserves
the reviewed purple highlights in the dragon fireball and avoids applying the source cutout again.

To check a replacement, use a new folder and the [release environment](canvas-releases.md). Select
`--only coppermine:item/flintlock/atlas coppermine:item/shotgun_double_barrel create:block/saw_reversed`.
At 64× this should produce a static 64×256 atlas, an independent 128×128 fitting and a 64×192 saw with its
three-frame animation. Compare against a full build and the reviewed PNGs. Check the firing mechanism's
material bands in hand, the fitting in inventory, and the saw stopped and turning both ways in a disposable client.
Submit new accepted cells through the artwork branch, then pin its reviewed snapshot in the release recipe.
