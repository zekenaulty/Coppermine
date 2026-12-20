# Copperline texture builds

The mod ships its own 16-pixel block and item sprites. Station art and entity skins use independent UV layouts. Players can use the optional 64× Copperline collection above their other resource packs. No third-party pack files are required to play.

## Refresh the default art

Use a complete, matching copy of the Copperline collection. The baker reads only the named Copperline sprites, checks the animation metadata and aspect ratios, and filters each frame independently. The first invocation validates without writing. The second updates the source sprites. Python requires Pillow.

```powershell
python scripts/art/bake_collection.py "D:\Copperline\client\resourcepacks\Copperline-64x.zip"
python scripts/art/bake_collection.py "D:\Copperline\client\resourcepacks\Copperline-64x.zip" --write
```

Keep the original painted sheets, source masks and high-resolution archive outside the repository. Repeatedly painting from the smaller output can lose detail. The four 16 × 96 corner pipes are static profiles. Only treat a strip as animated when it has animation metadata.

## Rebuild conduit models

Run these from the repository root in order. The first command builds the axle plate shared by both casing modes. The second keeps the full maker's mark on the inventory icons.

```powershell
python scripts/art/conduit_windows.py
node scripts/art/conduit_rails.mjs --models-only
node scripts/art/conduit_rails.mjs --check
```

The normal rebuild preserves the finished sprites. The Python script's optional `--fallback` switch overwrites them with the original procedural casing and emblem. Omit `--models-only` only when regenerating the four bevel profiles with ImageMagick.

The shaft surface is a 64 × 64 tile downsampled from an original ImageGen painting of drawn copper with gold longitudinal inlays. The generated models and the renderer use the same octagonal cross-section. The check validates all eight shared edges, the swept radius and both inventory models.

Verify both copper and clear runs from an angle in Minecraft. Check the open bore on both inventory icons, the maker’s mark and the paired item gears. Compare an idle shaft with both rotation directions. On a tee, only the connected mechanical axis should spin. Cover and uncover a running section, then check item visibility through the glass. Repeat with the overlay disabled and enabled.
