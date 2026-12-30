# Mechanical Belt • private item study for #838

Review only. The release producer and artwork library do not read this plan.
No change to any scrolling sprite, material atlas, Ponder scene or renderer.
The moving belt uses separate resources.

## Evidence and lesson

Create 6.0.10 for 1.21.1 names create:belt_connector “Mechanical Belt”.
Its models/item/belt_connector.json declares minecraft:item/generated
with layer0 create:item/belt_connector. The 16×16 provider mask covers 136
pixels. Its upper right end is higher. The recipe crafting/kinetics/belt_connector
uses two rows of three dried kelp. Leather describes the visual treatment.

The superseded description in art-and-assets/copper-canvas/descriptions/create/item/belt_connector.json
calls for a solid rectangular fitting, interlocking plates and three metals.
The Snapshot 6 master record cites that description and all three materials.
That direction explains the block-like painting. It supplies no evidence of
an atlas fault. The current master SHA-256 is
a93a1a338f4ec4551d82397a48ea844c7a3a551e3c2881ee5e4ecef178d54b25.

## Rejected mask and corrected route

The earlier preview at `553c4ecddbfae0683339b11e6817282d48bfa14f` filled the bend
and stamped on the provider alpha. Its check required exactly the mistake it should
have caught. Keep `receipt.json` as historical evidence of that **rejected** preview.
The original prompt and source hash remain in the plan. The revised prompt is dry-run only.
The editable description now describes the belt itself. Its generated field hashes stay
unchanged so later brief updates can recognize the hand edits.

The Create JAR has one model reference to the item. The model, single layer,
static binary provider and private drawing have separate pins. Retain the untouched
1254 px RGBA painting and add 110 transparent pixels around each side without warping.
Use the [item sheet workflow](../../canvas-items.md). At each size compare the encoded
alpha with the drawing reduced directly to that size. Require clear space from the top
through the central eighth to just beyond half height, and a solid strap below.
The gap is open to the exterior. Both a U and a solid block can have zero holes.

| Size | Old opaque pixels over clear ground | Old missing strap pixels | Corrected discrepancies |
|---|---:|---:|---:|
| 16 | 63 | 2 | 0 |
| 32 | 241 | 7 | 0 |
| 64 | 969 | 29 | 0 |

Counts compare the two outputs against the new padded drawing. They include placement
differences outside the bend. The old preview fails the shared check at all three sizes.

## Replay

With the locked provider and private original study, run from the code root

    python scripts/connector_study.py --jar "$CREATE"
    python scripts/connector_study.py --jar "$CREATE" --source "$STUDY" --output "$NEW_DIR"
    PYTHONPATH=scripts python -m unittest canvas_connector_study_test canvas_item_sheet_test

The first invocation describes a possible API request. No submission,
payment or API result. The second checks the jar, layer, material and
edition pixels before writing three local files. Python 3.12.14, NumPy 2.3.5
and Pillow 13.0.0 reproduced the PNGs exactly. The plan in
art-and-assets/copper-canvas/plans/connector-study.json is a private-review
recipe. Changes to this design need fresh visual review and pixel pins.

## Verification

The ordinary producer ran against a disposable one-item library with the padded RGBA
master, kind `silhouette`, `sprite` and `alpha` true, `wrap` false. At each size,
`scripts/copper_canvas.py pack OUT --size N --no-font --no-variants --zip ZIP --only create:item/belt_connector`
wrote just the header and the exact study PNG. A separate selective replay of Snapshot 6
at `dea7d380cd82ce310d33a96ad030e1ccda587731` checked all 13 item sprite masters
and the legacy connector against the preserved full baseline at three sizes. All 42 PNGs
matched byte for byte. No replacement was made in that library.

A private offline client at `cb4e2654f1f496367db7a62a9ec5cce737e889fa` used a fresh
world, llvmpipe LLVM 19.1.7, 1200×750 and GUI scale 2. The actual Create item used the
corrected 32× file. Three direct generated item controls carried the rejected 32×,
corrected 16× and corrected 64× files on brick, paper and iron ingot respectively.
The four slots and brass control repeated pixel-exactly. Slot grain, ground and sky
show through the bend in inventory, first person and the dropped item. The hand view
crops the outer end. The 16× sample loses contrast on the dark slot. Hold for visual
review. No separate 16× or 64× client run for this revision. Bridge timeouts during
transitions recovered and the client closed cleanly. See `painted.json` for hashes.


## Request-path regression

At `e00c132a`, setting `sprite` to false still produced an opaque job with a silhouette
guide. Feeding the prepared finisher a flattened local copy restored an opaque center at
all three sizes. A finished-master comparison alone could accept that mistake.

The [ordinary dry-run plan](../../canvas-items.md#preflight-an-independent-item) now
requires the reviewed model and transparent declaration before constructing a job.
The native study and request finisher share the same transparent cell and per-size
checks. The separate single-item plan uses the editable description. The native study
retains the original text and image hash. Matching local input bytes establish deterministic
finishing only. No inference or equivalence of outputs from different prompts is implied.
The regression suite covers disabled transparency, missing or changed policy, an unknown
renderer, offline replay, incorrect archived bytes, missing full-build receipts, provider
mask substitution at each supported size and a one-pixel fill between cleanup and ZIP.
