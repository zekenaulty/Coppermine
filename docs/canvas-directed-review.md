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
  crops, PNGs and capture sidecars. Capture JSON must include the runtime context shown in the
  fixture, recorded at capture time. An older screenshot without that context needs a fresh capture.
  Matching the declaration checks consistency. It cannot independently verify a client's active pack.
* Drift suppresses the matched set's findings. Changed exports or frozen answers block reporting.
  Use a new batch for new evidence. Keep raw material and scorer outputs outside the repository.

## Text-only pilot result

A reader of two opaque-ID, 48 by 48 synthetic front images described two eyes on the control and
one on the candidate. A separate 24 by 12 crop localized the absent eye to [16,16,20,20) on screen.
Both side views stayed unassessed. Changing only state left both source reviews current and both
runtime receipts stale. A scripted initial miss also stayed a miss after a directed finding.
This checks evidence handling on a single synthetic pair. It does not measure reviewer accuracy.
