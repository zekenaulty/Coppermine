# Reviewed item contours

For [#504](https://github.com/zekenaulty/Coppermine/issues/504), the owner selected the
[whisk and propeller](https://github.com/zekenaulty/Coppermine/issues/504#issuecomment-8194456244)
and [36 more icons](https://github.com/zekenaulty/Coppermine/issues/504#issuecomment-8195350293).
These one-bit stencils describe where each existing Snapshot 5 painting ends. They contain no
colour, provider textures, full paintings or generated source sheets. Fourteen recolours use the
same contours as their corresponding oak boats. This keeps all colour derivation in the packer.

* The item key selects a reviewed painting (RGB digest) and a specific 16×16 source (RGBA digest).
  A change to either, a new independent sprite or another size uses the ordinary pipeline.
* Filter premultiplied foreground. Cut at half coverage. Each join gives x, y and optionally the
  x, y of an adjacent painted sample for a thin wire. Open edges are pixels to clear. Coordinates
  start at the upper left. Opening counts are for 16, 32 and 64 px, in that order.
* Check one four-connected foreground, the opening count and the SHA-256 of row-major RGBA bytes
  against the selected edition. Install with the other reviewed items after generic colour cleanup.
  A second guide cleanup changed three legitimate shaded pixels on the 16 px tea alone.
* To inspect coverage offline run `python3 -m unittest discover -s scripts -p canvas_contours_test.py`.
  For a release, compare the **packed** PNGs against the per-size RGBA hashes in `items.json`.
  Keep the prior pack for rollback. New items require a separate visual review in every edition.
