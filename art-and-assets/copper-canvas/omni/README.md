# Omni-Tool edition sources

[Zeke accepted checkpoint 03 for shipment](https://github.com/zekenaulty/Coppermine/issues/994#issuecomment-8297837354)
after the [in-game comparison](https://github.com/zekenaulty/Coppermine/issues/994#issuecomment-8296436401).
Each set has 80 final textures and three animation sidecars. The base mod supplies
16× directly from `coppermine/src/main/resources/assets/coppermine/textures/item`.
The 32× and 64× directories here mirror that item tree for the reviewed layers.
All three use the mod's models, including its first-person transform and held inlay faces.
These files are finished game inputs. Generation originals stay private.

For Test 0036 the packer prefers these exact bytes over the older masters in
snapshot 7. This also covers the accessory icons and the stone hammer. Do not
apply the old silhouettes, regenerate these PNGs with the procedural drawing
studies or scale one tier to fill a missing tier. No 128× set was reviewed.
The three animations have their own reviewed timing and frame counts.

For a replacement, review the icon and held views with each layer in place.
Update only the accepted edition files and corresponding SHA-256 values under
`omni` in `scripts/canvas_approved.json`, then review the ledger pin in
`scripts/canvas_publish.py`. Preserve the approval history for older recipes.
Run `python scripts/art/omni_tool.py --check` and
`python -m unittest discover -s scripts -p 'canvas_omni_test.py'`, then
[stage the recipe](../../../docs/canvas-releases.md) and compare uncompressed members.

The blade reads the existing fitting. The eight inlays read independent bits
from the optional visual record on the stack. The review supplied those bits
in a fixture. Earning them at a Cobble Forge remains work on #994.
