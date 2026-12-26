# Running Copper & Canvas without a coding agent

Written Dec 25, 2026, for #504, at Lumina's request, and linked from zekenaulty/MazeTileLab#11. It describes:

- the judgment a coding agent supplies today between generation, inspection, correction and acceptance;
- three real cases from this pack;
- how that judgment maps onto scripted steps, with entry points and structured output.

Each step is marked **exists** (in this repository today), **to build** or **human** (needs the owner's judgment).

## 1. The loop as it runs today

| Step | What happens | Who decides |
|---|---|---|
| Describe | `art_descriptions.py generate` writes words per texture from the game art, model and context | script; an agent edits words when a misreading is found (signal lenses read as magenta crystal, Dec 25) |
| Paint | `copper_canvas.py paint PLAN` sends sheets; returns are saved under `jobs/<hash>` before anything else | script, within `--max-requests` and `--budget` |
| Finish | calibration, grid and spill checks, master written with its record (sha256, job, repairs) | script; its warnings ("look at it before using it") need a look |
| Inspect | contact sheets, the anatomy sheet, scans (colour cast, guide magenta), McBotty lineups | **agent or owner today** |
| Correct | reuse saved art, fix the pipeline, masked repair, repaint, or ask | **agent today** |
| Pack and verify | `pack`, then McBotty re-shoot of the same views; coverage ledger events | script plus a look |
| Accept | owner plays the pack | **human** |

The agent's work sits in two gaps: deciding **what is wrong and where** (inspection), and deciding **which correction fits** (triage).

## 2. Three cases, with the judgment spelled out

### 2a. Missed on the sheet, caught in game: the Ender Dragon (case 31)

- **Seen:** on the Test 6 bosses capture (`canvas-test6-bosses/dragon.png`, kept in the benchmark), the dragon rendered solid glowing magenta and the phantom pink. Every contact sheet had shown both as correct. The eyes layers, viewed flat, are black with small eyes.
- **Inspected:** the packed `dragon_eyes.png`. Its alpha was right, but the RGB under alpha 0 still held the guide's magenta. The game draws eyes layers additively without an alpha test, so colour under clear texels lights the whole model.
- **Chosen:** a pipeline fix, not a repaint. The cause was the packer, it applied to every texture with clear texels, and vanilla writes black there. `blacken_clear` now runs on every pack.
- **Evidence:** the re-shoots (`canvas-test6-bosses2`, `-bosses3`) show the dragon, phantom and enderman dark again. The shipped defective file was overwritten when the pack was rebuilt; the benchmark keeps a labelled recreation (`eyes-glow/.../recreated-unblackened.png`).
- **Lesson:** a sheet can't show a renderer's blending rule. Any layer drawn additively, emissively or with transparency needs a rendered check.

### 2b. A masked repair: wolf front ears (Dec 25)

- **Seen:** while watching McBotty, the owner saw wolves with painted ears on the front of the head as well as their modelled ear boxes. The earlier side repair had cleared the head sides and top but left the front (benchmark `wolf-ears`, v3 of each wolf). Sheets had shown the fronts as plausible faces, and the owner had approved the fronts before this.
- **Inspected:** the anatomy sheet, which shows each model face labelled with its box, the game texture beside the painting, and the ear boxes drawn separately. The painted ears sat in the top corners of the head front, duplicating the ear boxes on the model.
- **Chosen:** a masked repair. The rest of each face was approved, the fault was small and local (two corners per face), and repainting would risk faces the owner liked. Spec `repairs/wolf-front-ears-1.json` and `-2.json`: named model faces with rectangles in texels, and words that describe fur continuing to the face edge.
- **Evidence:** `review/repairs/wolf-front-ears-*/before-after.png`. Only the selected texels changed; `repair.apply` keeps every other pixel and the alpha byte-identical. The coverage ledger has a `repair` event for the new hash (v4).
- **Not yet done:** the in-game re-check. Until McBotty re-shoots the wolves, the status reads "repaired, not reverified".

### 2c. A false alarm: the wolf's red collar

- **Seen:** a red band round one wolf's neck on the Test 7 beasts capture.
- **Inspected:** the lineup definition rather than the texture. That wolf is summoned owned, with `CollarColor:14b`, which is red, and the game draws the collar layer on tamed wolves.
- **Chosen:** no action. The band is a legitimate collar, kept as a negative control.
- **Caveat:** the same wolf had painted front ears (2b). A correct accessory does not make the image clean. A reviewer must judge each region, not the picture.

### 2d. A repair that failed twice: the potted azalea trunks (Dec 25)

- **Seen:** the bush cells had a terracotta pot painted inside them, though the pot is a separate block.
- **Tried:** two masked repairs, one naming the trunk's texels, both returned a pot. The trunk's stepped outline reads as a pot to the model.
- **Chosen after the retry limit:** a deterministic fix. `TRUNKS` in the pack makes those texels take the game's colours by `texel_colour`, keeping the painted shading.
- **Lesson:** a bounded retry count, then a non-generative fallback or the owner. Never a third identical paid attempt.

## 3. The workflow as scripts

### 3a. Deterministic checks (exists unless marked)

| Check | Where | Catches |
|---|---|---|
| grid score, near-black share, magenta refill | finish | pixels copied as squares, holes, unpainted guide |
| colour cast against the game (Lab means) | scratch scan, **to build** into finish | misread colours (slime olive, flame purple) |
| guide-magenta leftovers | scratch scan, **to build** | spill at edges (warped window) |
| sprite cover | finish | plants painted too thin |
| painting outside model faces | `entity_uv` | art on unused UV |
| colour under clear texels | pack (`blacken_clear`) | additive-layer glow |
| loop step against frame step | animation tools | wrap jumps (quarry roll) |
| edition differs from the last only where expected | **to build** (pack diff) | regressions from a pipeline change |
| cutout agreement with the painting | `painted_cutout` report (pilot) | matte inside stepped openings, clipped edges |

Deterministic checks are cheap and run every time. They don't judge anatomy, style or taste.

### 3b. Visual reviews (to build; each reviewer independent)

| Reviewer | Receives | Returns |
|---|---|---|
| **UV and model fit** | the anatomy sheet: each face labelled with box and face name, game texture beside the painting, a list of the model's separate parts (ears, horns, gills, tack) | per face: features found with count and position, features expected there, verdict |
| **Rendered appearance** | McBotty captures (section 3c) with their sidecar JSON; the same view of vanilla where useful | per capture: findings with view, image region and suspected texture, or "unassessed" where a feature is not visible |
| **Animation continuity** | frame bursts across the loop's wrap, as stills in order and as a strip | per frame pair: pop, flicker, colour jump or none, with region |

Each reviewer works from the evidence alone, without the other reviewers' answers or the expected labels. Reviewers are prompted twice, in general terms and with class-specific questions ("count the ears; name the modelled ear boxes; is any ear painted on a face that has a modelled ear?"), and the answers are compared. The benchmark (`qa_benchmark.py`, section 5) holds labelled cases for scoring reviewers on missed defects, localisation, false alarms on controls and regressions.

**Vision through the generation API:** possible with the same OpenAI key (a small vision model costs about as much as a description). This is a new paid flow and needs the owner's yes before it runs (**human**).

**Capability gaps:**
- Localising a 4-pixel feature on a 64x texture.
- Counting small repeated features.
- Reading pixel coordinates.
- **Shared blind spots:** a reviewer from the generator's family shares its priors. It sees ears where a head "should" have them, and a pot in a stepped trunk.

Mitigations: class-specific prompts, rendered rather than flat evidence, deterministic cross-checks (feature positions against `entity_uv` faces), and at least one reviewer of a different family or a human.

**Disagreement:** keep every vote. One credible defect vote triggers a targeted second look by a class-specific prompt on a tighter crop. A majority never clears a defect on its own; the owner adjudicates what stays split (**human**).

### 3c. Reproducible McBotty captures by asset type (exists unless marked)

`tools/mcbotty/scenarios/villager_lineup.py` builds a stage in a disposable client and shoots fixed camera positions. `actions.jsonl` and each capture's JSON sidecar record the step, game time, window and wall time.

| Asset type | Stage and options | Views |
|---|---|---|
| mobs | `--mobs`, `--beasts` (`--rows` to limit) | front, close left, close right |
| other sides | `--turned` (backs), `--upside` (Dinnerbone undersides), `--babies` | same |
| bosses | `--bosses` | front, both sides, dragon |
| block entities and item frames | `--blocks` | same three |
| animation | `--animated --frames N` | N shots a quarter second apart |
| cut-outs | `--backdrop lime/magenta/black/white/checker` (added Dec 25) | the three plus an oblique view |
| lighting | **to build**: a night or dim pass (`time set 18000`, no froglight ceiling) | same |
| loop wrap | **to build**: shots timed by the texture's `frametime` and frame order, so the last-to-first step is captured on purpose | per frame |

Capturing evidence is not reviewing it. A lineup run produces images and sidecars only; review is a separate step with its own output (3b). Rendered-but-unreviewed evidence counts as nothing in the ledger.

### 3d. A finding, and how it routes

```json
{"id": "f-20261225-0007", "texture": "minecraft:entity/wolf/wolf_ashen", "sha256": "…v3…",
 "where": {"face": "head front", "texels": [4, 4, 10, 6], "capture": "canvas-test7-beasts/wolves-front.png",
           "image_box": [512, 300, 560, 330]},
 "class": "painted duplicate of a modelled part", "severity": "visible at play distance",
 "found_by": ["owner, watching McBotty"], "evidence": ["wolves-front.png", "anatomy sheet page 3"],
 "proposed": {"kind": "mask", "spec": "repairs/wolf-front-ears-1.json"}, "status": "repaired, not reverified"}
```

Routing, first match wins:
1. **Reuse saved art.** An earlier version in `history/` or another return in `jobs/<hash>` is right. Use it, free.
2. **Fix the pipeline.** The fault comes from a pack or finish rule, or recurs across a class (black under clear texels, grey overlays, partial Create dyes, weathered bulb grafts). Change code once, with a test; it applies everywhere. This needs code, so a person or an agent (**human or agent**).
3. **Masked repair.** The fault is local (under about a quarter of a face) in otherwise approved art. Write a spec with faces, rectangles or texels, then `repair NAME --max-requests 1`. At most two passes per region, then step 2's deterministic fallbacks or the owner.
4. **Repaint.** The composition is wrong (a face painted as an object, a bottom face painted as a plant). Revise the words first; a repaint with the same words repeats the fault.
5. **Ask the owner.** Taste, approval, scope, a new paid flow, or a finding reviewers disagree on (**human**).

### 3e. Repack and verify, including unchanged areas

- A repair is written only through `repair.apply`, which keeps every unselected pixel and the alpha byte-identical.
- The pack diff (**to build**) compares the new edition with the last and fails if any texture changed that the finding list does not name.
- The same McBotty views are re-shot and go to the same reviewers.
- Controls (benchmark `controls`, the tamed wolf's collar, glowstone's fixed geometry) must come back unchanged.

## 4. Ledger, hashes, spending and resuming (exists)

- **Coverage ledger** (`scripts/art/review_ledger.py`, `coverage/evidence.jsonl`): append-only events (visual, in_game, owner, defect, repair, reverified). Each event carries the content hash of every texture it covers, and counts only while that hash matches the live master. A repair or repaint changes the hash, so earlier reviews go stale by themselves and the texture shows as unverified. `status --pack ZIP` reports every texture of an edition by stage.
- **Spending:** `ledger.jsonl` records every paid request with its cost. Paint and repair stop at `--max-requests` and `--budget`. A pending marker is written before a request is sent and cleared only when its outcome is known.
- **Resuming:** every return is saved under `jobs/<hash>` (the hash of the prompt and inputs) before it is used. `finish` and `repair` rebuild masters from saved returns without paying again. A stopped run reruns the same command; completed jobs are found and skipped.
- **Unresolved findings** stay in the ledger as `defect` events without a later `repair`, and in the benchmark labels. They block acceptance, not the run.

## 5. Benchmark (exists since Dec 25)

`scripts/art/qa_benchmark.py preserve` copies, read-only, every saved version of the cases in `benchmark/cases.json`:
- game art, every painting from oldest to live, and the packed files from each test edition;
- background renders for cut-out cases;
- the McBotty captures and packs that show them;
- external evidence such as Lumina's horse comparison.

All of it goes to the private library's `benchmark/visual-qa`. `manifest.json` gives each copy's SHA-256, source, repairs and matching ledger events. Expected findings stay in a private `labels.json`, so blind packets can be built from the manifest alone.

**To build:** `qa_benchmark.py blind`, which shuffles neutral IDs among defects and clean controls, collects frozen votes per reviewer, then scores them.

## 6. Silhouette: RGB repair against alpha repair (pilot, Dec 25)

- **The shipped path:** `edition()` resizes the painting's RGB (Lanczos) and puts the game's own alpha on it, enlarged nearest-neighbour (`apply_alpha`). A 64x horse texture therefore steps every 4 pixels, while the painting follows its own contours.
- **What that causes:**
  - Guide ground inside the steps stays opaque: the mauve band under the flour, grey matte in the horse's jaw slots.
  - Paint past the steps is cut: bone, crumbs, flame tips.
- **The pilot:** `guides.painted_cutout`, used only by `pack --cutout-pilot` for `CUTOUT_PILOT`. It works inside a band one game texel wide around the game's edge:
  1. Flood the ground from ground pixels through smooth pixels that are not coloured like the nearby material. The guide colour and the model's soft glow are smooth; paint and its outline carry texture.
  2. Everything else in the band is material, except specks that touch nothing solid.
  3. Outside the band, keep the game's alpha exactly.
  4. A game opening the result would mostly close, or a solid piece it would mostly open, keeps the game's alpha and is flagged. That is a disagreement about the model, not its edge, and the fix there is an RGB repair (the painter filled the horse's one-texel rib gaps with bone).
  5. RGB near the edge is resized premultiplied by the new cutout, so ground never bleeds in.
  6. Every pixel outside the band and the resize kernel's reach is byte-identical to the ordinary edition, and the pack checks it (`changed_outside_band`, 0 for all 68 masters).

**Works without an inherited mask:** the flood and the texture test need only the painting on a plain guide ground, plus a coarse prior for where the band lies. For an original Maze Battle asset with no game alpha, the prior can come from the guide drawn for the painter.

**Still needs judgment:**
- whether a closed opening is a painter's error (RGB repair) or the right silhouette;
- whether a dark recess is a hole (the horse's eye sockets stay opaque);
- whether a ragged painted edge (the warped trapdoor's swirls) is better than a clean stepped one.

Results per case: section 8.

## 7. Carrying this into MazeTileLab#11 (glowstone first)

**Reusable logic, which is Minecraft-free or easily made so:**

| Piece | Here | Use for #11 |
|---|---|---|
| fixed light from one painting | `LIGHT_FRAMES`, `guides.state_variant`, `light_strip` | glowstone: one painting, light changes scripted, rock and crystal boundaries fixed by construction |
| masked repair core | `scripts/art/repair.py` (work sheet, guide, composite only selected texels, recorded on the master) | localised fixes with authorised regions |
| painted cutout | `guides.painted_cutout`, `cutout_edition` | silhouettes for assets without source alpha |
| colour tools | `despill`, `guide_pink`, `texel_colour`, `recolor` | spill and palette correction |
| loops | `periodic_band`, `best_scroll`, `flow_strip`, frame sheets | seamless motion, wrap checks |
| evidence | `review_ledger.py`, `qa_benchmark.py` | hash-keyed reviews, stale evidence, benchmark |
| spending and resume | `jobs/<hash>`, `ledger.jsonl`, pending markers | resumable paid runs |

**Minecraft adapters, which stay behind an interface:**
- McBotty capture (`villager_lineup.py`, `coppermine_client.py`, `mcbotty.py`);
- `entity_uv` (model faces);
- `Sources` (jar textures and `.mcmeta`);
- the pack writer and `pack_format`;
- renderer rules such as black under clear texels for additive layers;
- state grafts.

For Maze Battle, the capture adapter becomes MazeTileLab's own renderer: a 3x3 repeat, an in-game surface at close range and play distance, bright and dim, a full cycle including the wrap.

**Glowstone loop as stages:**
1. Material specification from text (**to build**; words reviewed by a human the first time).
2. One painting on a guide.
3. Deterministic checks: tiling seam, grid, cast.
4. Light frames from the painting (exists here).
5. Render through the adapter.
6. Independent reviews (3b).
7. Route findings (3d).
8. Re-render the same views.
9. Report with versioned inputs and outputs.

Glowstone's fixed geometry doubles as the cut-out control: it is a full opaque block, so `painted_cutout` has no band and must leave it byte-identical.

## 8. Transparency pilot results (Dec 25)

Scratch packs, opt-in: `pack OUT --only <the six> --cutout-pilot` writes the candidate and `cutouts.json`
(edge threshold, band width, pixels opened and closed, flags, and `changed_outside_band`, which was 0 for every
texture and frame in every candidate). The base is the same command without the flag. Both were overlaid on the
current pack in McBotty: the undead-horses and cutouts rows against lime, magenta, black, white and checker walls,
front, both close sides and one oblique view, four animation steps. Captures are in the benchmark as case
`cutout-pilot-dec25`, beside all three candidates.

| texture | candidate 2 against the shipped edition | verdict |
| --- | --- | --- |
| wheat flour | the mauve band under the pile is gone on every wall; the outline follows the crumbs | **better** |
| skeleton horse | bone edges follow the painting and the stepped look softens; jaw slots, eye-side holes and rib gaps stay open; 43 openings the painter filled are left to the game and flagged | **better, with flags** |
| skeleton horse, lower-left muzzle | the front of the upper-jaw opening is a painted dark hollow: every candidate keeps it as a rust patch where the shipped edition shows the floor | **fails; RGB repair** |
| fire 0 and 1 | tongues follow the painting and the base's dark-ringed bubbles go; detached embers float above the tips on black; frames not phase-matched (below) | **plausible, judgment** |
| warped trapdoor | openings follow the painted swirls: ragged, flecked edges where the shipped ones are crisp steps | **worse; keep game alpha, despill only** |
| spyglass | jagged barrel edge and one speck, too small to tell in hand | **inconclusive** |

What changed between candidates, each from an in-game finding:

1. Candidate 1 closed paint on the skeleton horse's mane box, a face the game leaves wholly clear. In game it floated
   as a thin dark line above the neck. Candidate 2 changes nothing outside the rig's faces (`entity_uv`) or on a face
   with no opaque game texel.
2. Candidate 1 notched the black hooves: dark paint read as ground. Candidate 2's ground test needs a blend of ground
   and material, or paint near the ground colour. A dark recess on light material is neither, so it stays.
3. Candidate 3 tried the reverse for the muzzle: close only material-coloured paint. Fewer openings then crossed
   the 50% guard, so openings candidate 2 had restored whole kept slivers of painted bone and a brown line inside
   them. It was rejected and reverted; the folder stays as a negative example.

What helped: the band (nothing outside it can change, and the check proves it), the ground flood stopped by texture,
the component guard (a disagreement about the model, not the edge, goes back to the game's alpha and gets flagged),
and contrasting walls. Magenta and lime show matte, black shows halos and detached specks, the checker shows both.

What needed judgment: whether embers above a flame are sparks or specks; whether a ragged edge that follows
painted swirls beats a crisp step (it did not for the trapdoor); and every flag, since a filled one-texel gap is
for an RGB repair or for the owner.

Scriptable now: building both packs, the outside-band check, flag lists, open and close counts per component,
backdrop captures, and pairing matched views (`scratch cutout_pairs.py`, to promote into `tools/`).

To build:

- **Frame-locked capture.** Texture animation follows the client clock, so a frame labelled f1 is not the same
  texture frame in every run. One scratch pack per frame, each fire `.mcmeta` holding a single frame, would make
  fire comparisons exact.
- **A colour-and-contour blind review** of flour, trapdoor and spyglass, which stay **unresolved** until it runs:
  independent reviewers, votes frozen before anyone sees the earlier "reads as shadow" assessment, raw, source alpha,
  final alpha and before/after despill side by side. This needs reviewers, or the owner's yes to a vision flow.

Recommendation: ship the cutout per texture, not pack-wide. Flour and skeleton horse can go on now. The horse's
filled muzzle and gap flags go to masked RGB repair. Fire waits for frame-locked captures. Trapdoor and spyglass stay
on the game's alpha with despill.

**Adopted (owner, Dec 25):** flour and skeleton horse take their painted cutout in every pack (`CUTOUT_ADOPTED`,
always on, recorded in `cutouts.json`); the other four stay behind `--cutout-pilot`. Test 8 was patched with the
two and checked again in game.

**Horse muzzle (Dec 25), fixed without paint.** The rust patch was the painting's dark recess closing 43% of the
enclosed 3x2 hole on the muzzle's side: under the 50% guard, while the mirror hole (56%) was reverted. A scratch pack
that coloured every closed pixel by region proved it in game: the patch was the muzzle box's closed pixels. Fix:
`CUTOUT_GAME_ALPHA` keeps the game's alpha on the muzzle box (UV 0,25-18,35). It is applied after the guard, so the
guard judges every opening as before: applied first, it lowered three openings that cross into the box under 50% and
changed 389 pixels outside it. Only the box changes now (404 px; same 43 flags). Two lessons for whoever scripts this:

- The guard's 50% is per opening across the whole skin. A hole just under it still shows as a painted patch in game.
- `coppermine_client.py packs` copies the pack into the client. Patch a library edition, then rerun `packs` before
  launching, or McBotty photographs the old copy (the first muzzle check did; its folder is marked STALE).

## 10. Interfaces: paint the materials, build the screen (Dec 25)

Lumina asked for this lesson on #504 (comment 8079611676); it was also copied to MazeTileLab#11. It applies to any layout the game fixes to the pixel.

- **Why.** In the pilot the painter followed a screen closely but never exactly. The frame came out about 10 game pixels thick, over the edge slots. The player window drifted about 4 pixels. Painted sockets sat off the game's slots, so the game's own items and highlights landed on doubled rims. Repainting cannot fix a drift that comes from how the painter works.
- **What runs now.** The game's layout is the source of truth.
  - The painter makes materials only: one plain panel (oak board in a riveted copper frame) and one socket.
  - `guides.compose_screen` measures the game's screen and builds it: slots from `find_slots`, black windows, and the marks (arrows, flame).
  - It lays planks, lines the panel with the frame (one scale, corners once, strips repeated), puts a bezel around each window, inlays the marks and stamps the socket on every slot.
  - Progress overlays are cut from the built screen. Half icons are cut from the full ones.
  - Buttons and sliders are one surface (`assemble_widget`, Dec 26). The repeating middle runs under the caps, and the
    caps keep only their frame and rivets. The matte round the cut corners is clear, because the owner saw both the
    seam and the matte.
  - Recesses (the villager's list, the loom's grid, scroll tracks) are sunken walnut, found as a screen's flat grounds
    (`screen_grounds`), not taken from one panel colour.
  - Small sprites are retinted, not painted (`art/canvas_sprites.py`, `INTERFACE_SPRITES`). Each keeps the game's
    shape and light levels, and its greys move onto copper, oak or walnut with the painted grain. Coloured marks
    keep their colour. Highlighted and disabled states are made from the plain sprite.
  - Colour variants are recoloured from our painting, not painted again (`art/canvas_hud.py`, Dec 26). Our pixels,
    ranked by light, take the variant's palette in the base's proportions, and the variant's own pattern is added.
    Every heart state, the hunger drumsticks, boss bars and the jump bar come from four paintings this way.
- **The negative-space guide** (Lumina, comment 8079530729) is still the right tool for one-off decoration. It is a per-screen guide from the same layout, reserving sockets, labels, arrows, the full travel of progress bars and the viewport, with quiet wood under all of them. Moving a slot never needs a repaint.
- **Checks.** In McBotty: items in corner slots, readable labels, hover highlights, and progress at empty, partial and full. Resized buttons at narrow and wide widths, for clipped hardware or repeated seams.
- **Atlas.** The pack also checks the GUI atlas, which can silently drop a sprite (`guides.atlas_drops`, `ATLAS_ANCHOR`).
- **Verified in Test 12:** furnace (lit), chest, crafting table, HUD, pause and title screens.
- **Not yet verified:** blast furnace, smoker, shulker box, dispenser and hopper, which are built the same way. Also brewing progress, and progress at empty and full.

## 9. Decisions that stay human

- Approving art. The owner's eye is the acceptance test, and the rendered model is what is approved, not the sheet.
- New paid flows (vision review, hybrid face passes, layered authoring) and batches beyond the standing budget.
- Splits between reviewers that a targeted second look does not settle.
- Whether a silhouette disagreement is the painter's error or the better shape.
- Scope: which textures to keep as the game's (iron golem cracks), and what ships as an add-on.
