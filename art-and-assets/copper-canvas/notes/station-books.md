# A station screen from existing art

The [workshop and blueprint pilot](../../../docs/evidence/504-station-books/README.md) needed a client layout change. In the old screens the navy area was a Java fill. Repainting a texture would have left it there.

## Reproduce the dry run

Run from the repository root with the Canvas dependencies. Use the ZIPs from one release, in the indicated order. Omit `--packs` to check just the source illustrations.

```sh
python3 scripts/canvas_station_books.py --dry-run --packs Copper-and-Canvas-16x-0033.zip Copper-and-Canvas-32x-0033.zip Copper-and-Canvas-64x-0033.zip
python3 scripts/canvas_station_books.py --dry-run --preview watermill
python3 -B -m unittest discover -s scripts -p canvas_station_books_test.py
```

The [editable brief](station-books.json) names each shared painting once. Keep the SHA from the reviewed **mod** PNG. Edit the prose or the checks in a copy and pass `--brief PATH`. A changed SHA is a reason to investigate lineage. Find every other use of the same StationArt key before proposing a replacement. The default run plans reuse and prepares no job.

If a real illustration gap survives inspection, try a private native study first. The optional preview builds one Images edit request in memory via the existing `art.canvas.Job` API. It passes the original square as image 1, never a user's screen, a private raw or a resampled ZIP. The JSON contains parameters, labels and digests only. Compare the request hash after art-direction changes. Changing the checklist affects the brief hash but should not change the job. The command has no submission path, account access, output writer, approval or release action. Future paid work requires separate approval and the normal private library and ledger. Keep API proposals out of the object generator and release plans.

## What transferred

1. Trace the actual entry, the server offer and the draw call. In this case the table opens a private shelf, and the book needs a registered machine. A mock list would miss the second page, print failure, replacement prompt and refresh.
2. Use one square per subject. Keep the important silhouette central. The game crops and washes the plate at draw time. Use an opaque plate behind separate translucent parchment, then station panels, controls, live labels and item stacks. Never paint a label, slot, bill, map symbol or selection into the art. Preserve transparency on the separate widget layers. The short fitting dialog crops more than the main guide.
3. Keep the native pitch, button focus, narration, tooltip and inverse labels. A button reading “This layer” offers a change. The heading shows the current scope. Put dark unshadowed text on paper and light type on panels. Reserve space for counts, offer a full tooltip for overflow and skip quantity rules on empty bills.
4. Validate actual providers. The 16× pack inherits the native kit. The 32× and 64× producer uses `station_pass` and `art.canvas_station`. Nine-slice and tile sizes are **GUI units**. In 0033 the 32× paper tile and 64× paper tile even have different logical dimensions. The dry run fingerprints the effective theme and the sprites used here, checks the plate inheritance and declared scales, and flags mixed pack versions. Overlays or filters require separate provider review. It does not certify the rest of a ZIP or all possible pack stacks.
5. Compare in a disposable world through the same inputs. Record the render revision, slot debits, state after Back and the effective pack after each reload. Include a dense page, a short page, a disabled action and the smallest visible height. Inspect the actual frames before accepting a change. Re-run with the final release candidate independently of this rehearsal.
