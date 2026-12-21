# Coppermine texture builds

The mod ships its own 16-pixel block and item sprites. Station art and entity skins use independent UV layouts. No extra resource packs are required. To play with older 64× Workshop art, [convert a copy for 0.41.0](../art-and-assets/README.md#use-copperline-packs-in-coppermine-0410-and-later) and select that copy in the new client.

## Refresh the default art

Use a complete collection that matches the source tree. The baker accepts an original Copperline archive or its converted Coppermine copy. It reads only the named block and item sprites, checks the animation metadata and aspect ratios, and filters each frame independently. The first invocation validates without writing. The second updates the source sprites. Python requires Pillow.

```powershell
python scripts/art/bake_collection.py "D:\Copperline\client\resourcepacks\Copperline-64x.zip"
python scripts/art/bake_collection.py "D:\Copperline\client\resourcepacks\Copperline-64x.zip" --write
```

Keep the private collection's original painted sheets, source masks and high-resolution archive outside the repository. The [Workshop snapshot](../art-and-assets/README.md) contains its own new paintings and a separate preview pack. Repeatedly painting from the smaller output can lose detail. The four 16 × 96 corner pipes are static profiles. Only treat a strip as animated when it has animation metadata.

## Rebuild conduit models

Run these from the repository root in order. The first command builds the axle plate shared by both casing modes. The second keeps the full maker's mark on the inventory icons.

```powershell
python scripts/art/conduit_windows.py
node scripts/art/conduit_rails.mjs --models-only
node scripts/art/conduit_rails.mjs --check
```

The normal rebuild preserves the finished sprites. The Python script's optional `--fallback` switch overwrites them with the original procedural casing and emblem. Omit `--models-only` only when regenerating the four bevel profiles with ImageMagick.

The shaft surface is a 64 × 64 tile downsampled from an original ImageGen painting of drawn copper with gold longitudinal inlays. The inventory models and renderer use a 4-pixel square rotor, fixed bevel channels and a 6.25-pixel frame. The check verifies the eighth-pixel edges, swept clearance and both inventory models.

The clear junction uses a shorter baked arm so the edge stops at the socket. A center strip is only valid on a straight span. The renderer supplies the recessed bearings and any engaged bevel keys. When changing this geometry, check an idle elbow and a tee from behind as well as a powered cross. Send a real item from one barrel to another. Look for the item at the center of the glass, behind the near rim and in front of the far rim. A copper or covered junction should hide the same sample. The client draws committed item samples before the block-entity glass pass because that glass writes depth.

Verify both copper and clear runs from an angle in Minecraft. Check the open bore on both inventory icons, the maker’s mark and the paired item gears. Compare an idle shaft with both rotation directions. On a tee, compare each coupled sleeve with the shaft at that face. An item-only branch stays still. Inspect the two staggered crowns through a clear six-way union. Cover and uncover a running section, then check item visibility through the glass. Repeat with the overlay disabled and enabled.

## Preview a partial set of paintings

Use this path for new ImageGen artwork when you have the materials sheet and only some of the new paintings. Put the selected 64 × 64 originals into a separate directory under `block/` and `item/` with their in-game names. The materials job must retain its 3 × 3 layout, request and SHA-256 receipt. The preview uses only Copperline assets. It adds surface detail to the existing color and alpha maps for every other sprite. These registered finishes are for the optional overlay only.

```powershell
python scripts/material_overlay.py .local/copperline-64x/collection/jobs D:/Art/paintings D:/Art/workshop-preview.zip
python scripts/art/bake_collection.py D:/Art/workshop-preview.zip
```

Choose a new ZIP name for each build. Check the dry-run count against the selected paintings before using `--write`. The baker reads the embedded list of original paintings and leaves the material passes out of the defaults. It preserves native sprite widths, including fitted 32-pixel layers and the 64-pixel shaft. A full original collection without a preview manifest still bakes every block and item.

Place the ZIP above **Mod Resources** in the resource pack list. The Project Table should show a wood-grain front with two aligned copper handles. The pack uses the model installed by the mod.

[Default workbench](evidence/workshop/bench.png) and [four alloys](evidence/workshop/metals.png) in a disposable Minecraft 1.21.1 client. Set resource pack priority before entering a world. Reloading the full set of models while playing exhausted the test client's heap even with 7 GiB allocated.
