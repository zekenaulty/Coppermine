# Offline directed review

Use this pilot on trusted synthetic or open fixtures with a matched control. Keep the plan, answer
key, source records and reports with the scorer. Give a fresh reader **only the contents of first/**
under a neutral name. Ask what each object looks like. Record their observations before showing
any crops, comparisons, filenames, prior findings or targeted questions. Check the whole pixels for
captions, HUD hints and other identifying marks yourself. The exporter removes metadata and aliases
but cannot recognize text in a scene.

## Reproduce the synthetic check

From the repository root, with Python 3.12 and the Canvas Pillow dependency, run

```sh
python3 -B -m unittest discover -s scripts -p 'canvas_directed_review_test.py'
```

The tests build the example in a temporary directory and invoke the CLI as a subprocess. To prepare a
fresh run for a separate reader, set WORK to an empty local directory and run

```sh
export WORK
PYTHONPATH=scripts python3 -B -c 'from canvas_directed_review_test import fixture
import os, pathlib
fixture(pathlib.Path(os.environ["WORK"]))'
python3 -B scripts/art/directed_review.py prepare "$WORK/plan.json" "$WORK/batch"
```

The first index contains random case IDs, class, edition and named whole views. No answer order is
preserved. Record responses in a JSON array. Substitute the actual opaque ID in each row.

```json
[{"case":"<id>","phase":"first","view":"front","status":"observed","observation":"Describe what was visible."}]
```

Use observed, defect or unassessed. A defect also needs expected, severity, confidence and region
as half-open integer pixel coordinates [left, top, right, bottom] in the displayed image. Missing
answers, unavailable views and explicit abstentions stay unassessed. Retain disagreements.
Save first.json outside the export and freeze it before giving the reader only directed/ for the
follow-up. Ask the targeted question at that point. Use phase directed in directed.json.

```sh
python3 -B scripts/art/directed_review.py direct "$WORK/plan.json" "$WORK/batch" "$WORK/first.json"
python3 -B scripts/art/directed_review.py report "$WORK/plan.json" "$WORK/batch" "$WORK/directed.json"
```

Report translates crop coordinates back to screen space and keeps the two phases separate. The
scorer adjudicates observations against the private expected field. A directed discovery cannot
supply an initial observation. A current receipt makes no judgment about quality or approval.

## Evidence boundary

* The fixture function is the plan example. Paths resolve from the plan directory. Use one cohort
  per batch, with the same texture, model, renderer, edition, scene, state, views, dimensions and
  crop geometry. The scorer selects known clean controls and checks camera and lighting matches.
* For a single master, only supplied visual events in the existing ledger format count toward
  source review. No events means unassessed. No archive or ledger is opened or modified.
* The runtime receipt binds the source, complete ZIP, member path and bytes, optional .mcmeta
  bytes or absence, edition, model and renderer IDs and file hashes, scene, state, required views,
  crops, PNGs and capture sidecars. The fixture's inline runtime declaration is for synthetic
  examples only. Acquire McBotty frames as described below. Never annotate an older screenshot.
* Drift suppresses the matched set's findings. Changed exports or frozen answers block reporting.
  Use a new batch for new evidence. Keep raw material and scorer outputs outside the repository.

## Capture one stationary McBotty view

Use an already prepared disposable client and a trusted private plan for an open scene. In each
case set `"acquisition": "mcbotty"` and point each capture at a fresh directory under the plan,
for example `"captures": {"front": "attempt-01/frame.png"}`. Keep the source ZIP in `pack`.
Before launching, stage a byte-identical copy named `cc-<full lowercase ZIP SHA-256>.zip` as the
only user pack with McBotty's existing `packs` command. Use a clean launch for each selection.

Position the player and let the scene settle first. Use fixed first-person cameras, the same
lighting, hidden HUD and frozen daylight and weather as in the pack scene. For each case and view run

```sh
python3 -B tools/mcbotty/directed_capture.py "$WORK/plan.json" "$ALIAS" front --game-dir "$QA_CLIENT"
```

The adapter calls the existing frame action. Its step is the digest of the context sampled before
the request. The native sidecar stays intact. Only after checking the returned frame, tick range
and a second sample does the adapter write a private `.capture.json` with the context, action ID
and exact PNG and native JSON hashes. Prepare checks that binding again and matches member path,
player pose, configured FOV, window, dimension, daylight, weather and underlying pack order across
cases. Continue with the same independent first pass above. Never send capture folders to readers.

A timeout, changing context, menu, failed reload check or incomplete frame earns no coverage.
Keep failed attempts private. Retry in a new directory or omit the failed view from captures and
crops on **both** sides before preparing. Leave it in required so it remains unassessed. Without
a matched captured view and a planned crop there is no batch.

This checks the selected copy, options, last logged resource stack and subsequent GUI atlas build.
These are observations around the frame. The bridge cannot attest to the effective provider, camera
projection, model, renderer, animation phase or subject visibility. The scorer supplies model and
renderer identities and files, edition, scene, state and view, and checks the visible match separately.
The receipt detects drift in trusted evidence. It does not authenticate the operator.

For the offline acquisition regression run

```sh
python3 -B -m unittest discover -s scripts -p 'canvas_capture_test.py'
```

It uses the public synthetic pair, temporary pack staging and synthetic reload lines. Only bridge
transport is mocked. No client, art library or reviewer is needed.

## Text-only pilot result

A reader of two opaque-ID, 48 by 48 synthetic front images described two eyes on the control and
one on the candidate. A separate 24 by 12 crop localized the absent eye to [16,16,20,20) on screen.
Both side views stayed unassessed. Changing only state left both source reviews current and both
runtime receipts stale. A scripted initial miss also stayed a miss after a directed finding.
This checks evidence handling on a single synthetic pair. It does not measure reviewer accuracy.
