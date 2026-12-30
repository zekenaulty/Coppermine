# Edit one Copper & Canvas brief

Use the [four-object pilot](../art-and-assets/copper-canvas/plans/pilot-506.json) in a disposable
checkout. Start with the matched provider files and an isolated copy of the artwork library in
`COPPER_CANVAS`. The public artwork omits private style references. If a named reference is missing,
stop at the layer report. The complete prompt and job identity are unverified.

## Try one face

Run these commands from the repository root. Save the output privately. The last command assembles
one request for inspection with generation disabled.

```bash
asset=create:block/mechanical_press
face=create:block/mechanical_press_pole
pilot=art-and-assets/copper-canvas/plans/pilot-506.json
python scripts/art_descriptions.py preview --target "$asset"
python scripts/art_descriptions.py validate
python scripts/copper_canvas.py paint "$pilot" --only "$face" --dry-run --max-requests 0
```

Edit only the pole's `direction` in the [press brief](../art-and-assets/copper-canvas/descriptions/create/block/mechanical_press.json)
and repeat. Check that the pole's prompt changed and that the other jobs kept their identities.
Reverting the edit should restore both hashes. A linked door is one job for both halves. A sheet
can include several objects. Inspect the selected job and its inputs before requesting a painting.
Use the [single-texture check](canvas-patches.md) for packaging and keep [approved item drawings](canvas-items.md)
on their native path.

## Try a different style

In the scratch checkout, copy `styles/copper-canvas.json` under `art-and-assets/copper-canvas` to
`styles/study.json`. Set its `id` to `study`. Adjust the words, reference caption and permitted
library-relative reference image together. Copy the pilot plan to your private work area, set its
`style` to `study` and set `trial` to that copy's path. Leave object identity, openings, geometry,
UVs, masks and frame links intact.

```bash
python scripts/art_descriptions.py affected --style copper-canvas
python scripts/art_descriptions.py preview --target "$asset" --style study
python scripts/art_descriptions.py validate
python scripts/copper_canvas.py paint "$trial" --only "$face" --dry-run --max-requests 0
```

Use the original style to find existing work. `affected` walks direct brief owners, filters existing
masters by their recorded style and also lists unpainted paths. `validate` compares recorded rules.
Neither command verifies the bytes of the reference illustration or every downstream derivative.
Record reference hashes and compare preview jobs before spending. Keep existing masters and approvals
separate from a trial. A new style needs its own visual review.

## Assemble an isolated style study

Use `pack --style-plan` to require current paintings before any pack output is written.
Use a separate `COPPER_CANVAS` for the study, with the permitted reference in it, and a
fresh destination. The plan must name its style and describe **all** masters in that
library. For example, for the mechanical press alone save this as `press-study.json`.

```json
{"style":"study","jobs":[{"object":"create:block/mechanical_press"}]}
```

Record the exact style file hash when choosing the study. Previewing requests makes no
paintings. Continue to assembly only with finished masters from the same plan and library.

```bash
pin=$(sha256sum art-and-assets/copper-canvas/styles/study.json | cut -d' ' -f1)
python scripts/copper_canvas.py paint press-study.json --dry-run --max-requests 0
python scripts/art_descriptions.py validate
python scripts/copper_canvas.py pack study-out --size 16 --no-font --no-variants \
  --style-plan press-study.json --style-sha256 "$pin" --only create:block/mechanical_press_pole
```

Keep the recorded pin across runs. The optional `--style-sha256` checks those exact JSON
bytes. The plan check also rebuilds each job identity offline, including the actual
normalized reference pixels sent with the prompt. It compares rules, target, style,
prompt, job and saved PNG hash. It cannot authenticate edited receipts or judge the art.
`validate` reports stale rules but can succeed with stale masters.

`--only` limits outputs. Other masters can contribute through layers, variants and UI,
so the entire study is checked. A missing planned master fails. An explicit
`keep_original` face or rejected job supplies no painting. A resource absent from the
pack falls through to the underlying pack or game. Neither permits a foreign master.
The oak door block pair is one request, separate from the oak door item, whose unresolved
renderer must still pass item policy before it can be painted.

This first route accepts independent requests, including linked doors. It rejects
extra or unclassified inputs, repair overlays, derived mappings, alternative names,
panoramas and grouped or frame sheets. There is no cross-style approval exception.
Ordinary builds without these options retain their existing behavior.

## Review a proposed refresh

Requesting a new description with `generate --refresh` requires separate authorization for a paid
text request. Review the proposed diff before running `python scripts/art_descriptions.py accept
--target "$asset"`. Acceptance consumes the proposal. It preserves edited fields as a whole,
including removed optional fields with a generated baseline. Use `--overwrite-edits` only to replace
those choices deliberately. Validate and inspect the final diff again before any image request.

Direction keys appear as sentences in file order. [The frozen order table](../scripts/art/legacy_direction_order.json)
records the keys of the 2,303 briefs at `3d0e9a55`. Only that order keeps the original mapping hash.
All other orders and new assets use ordered pairs. The previous hashes cannot establish the order
before this checkpoint. Keep the table fixed when editing, adding or refreshing briefs.
