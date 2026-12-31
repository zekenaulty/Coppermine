# The Living Gallery

[The contributor index](contributors.json) is the editable record of the added works from
[Coppermine #915](https://github.com/zekenaulty/Coppermine/issues/915). Append the integer
`source` to `https://github.com/zekenaulty/Coppermine/issues/915#issuecomment-` for the original
submission. The first wave runs from *Homeward* through *A Very Local Eclipse*. The index tracks
shipped candidates separately from the invitation list, vanilla replacements and shared back.

## Add a work

1. Confirm the concept credit, artist, title and block dimensions with the submission. Reuse
   its lowercase `coppermine:gallery/<uuid>` everywhere. Reserve a new UUIDv4 once for a new
   work. Keep the original ID through revisions so saved paintings keep working.
2. Preserve the private originals and selections. Render the selected rectangle at the exact
   aspect ratio with the wall art pipeline. Put only the finished opaque static PNG at
   `assets/coppermine/textures/painting/gallery/<uuid>.png` under `coppermine/src/main/resources`.
   Allow 64 pixels per block on each axis. Record its SHA-256 in the index. Keep concept and
   execution credits separate and outside the picture.
3. Add `data/coppermine/painting_variant/gallery/<uuid>.json` with the same asset ID, width
   and height in blocks. Append the ID to the additive vanilla `painting_variant/placeable` tag
   for Survival. Add the title and author keys in English. The language key keeps the slash
   after `painting.coppermine.gallery`. Use the existing byline format.
4. Run `python3 -m unittest discover -s scripts -p 'canvas_gallery_test.py'` and the
   [pack checks](../../../docs/canvas-releases.md#check-contributor-paintings). Compare each
   new work under daylight and torchlight on a disposable client. Check ordinary placement
   on a matching wall and rejoin to verify the saved variant. Request independent art review
   before promotion.

The mod supplies the registry, placeable tag and native art even with the pack disabled.
Use a matching mod on the server and client. Installing a resource ZIP alone cannot register a
new variant. Disabling a pack is safe for these paintings while the mod still provides the IDs.
Do not downgrade a world containing the new variants to a mod build without them.
