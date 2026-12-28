# Copper & Canvas

Copper & Canvas ([#504](https://github.com/zekenaulty/Coppermine/issues/504)) is Coppermine's resource pack. One set of full-size paintings supplies several resolutions. Start with the [illustrated style guide](style-guide/) or [try one texture offline](../../docs/canvas-patches.md). See [sizes and hardware](#sizes-and-hardware) before choosing an edition.

What lives in the repository:

| Path | What it is |
| --- | --- |
| `styles/*.json` | The global look. `copper-canvas` (2.0) is the wording Zeke approved on #504; `copper-canvas-v1` is the first pilot's, kept so its masters can be rebuilt. A plan names its style. |
| `profiles.json` | Technical profiles: the text for each job kind, the anchor, legend and tint sentences. |
| `materials/`, `families/` | Shared rules: one material (honey oak, forged iron, copper) or one family of objects (doors, Create machinery) per file. A family also sets its default job kind. |
| `descriptions/<namespace>/<kind>/<name>.json` | One editable art brief per object ([#506](https://github.com/zekenaulty/Coppermine/issues/506)): identity, art direction, faces, what to keep and avoid. |
| `notes/description-cases.md` | Running notes on failures the descriptions can prevent (materials, atlases, state-only faces, animation) and where each stands. |
| `plans/*.json` | What to paint: `{"object": ASSET}` entries painted from descriptions, or older entries with a target, kind and brief. |
| [`scripts/copper_canvas.py`](../../scripts/copper_canvas.py) | Paint, finish, pack, review, the source log, and the textures of a block. |
| [`scripts/art_descriptions.py`](../../scripts/art_descriptions.py) | Write, preview, validate and trace the descriptions. |
| [`scripts/art/canvas.py`](../../scripts/art/canvas.py), [`canvas_guides.py`](../../scripts/art/canvas_guides.py) | The request and library code, and the guides and finishes. |
| [`tools/mcbotty/scenarios/pack_scene.py`](../../tools/mcbotty/scenarios/pack_scene.py) | One fixed scene captured from the same cameras under every pack. |

Set `COPPER_CANVAS` to an isolated working library. [Published checkpoints](../../.agents/skills/copperline-retexture/references/copper-canvas-checkpoint.md) hold reviewed masters, records and fonts on a separate asset branch. Keep the private library, job history, reference illustration, receipts and credentials out of the code repository. Check [authorization](../../.agents/skills/copperline-retexture/SKILL.md#spending-money) before any paid description or painting request.

## Descriptions and layered prompts

Each object's brief is a small JSON record that survives across runs ([#506](https://github.com/zekenaulty/Coppermine/issues/506)). A prompt is composed from broad to specific:

| Layer | Owns | File |
| --- | --- | --- |
| Global style | Ink, gouache, light, detail and contrast | `styles/copper-canvas.json` |
| Technical profile | What the job sends and requires: guides, masks, tiling, alpha | `profiles.json`, chosen by the family or face |
| Material | Oak grain, hammered iron, copper patina | `materials/*.json` |
| Family | Door construction, machinery conventions, terrain repetition | `families/*.json` |
| Object | Identity, composition, palette, details, character | the description |
| Face or part | What one texture shows, and its linked half for a door | the description's `faces` |

`art_descriptions.py generate` writes a missing record with one text-only request to a vision-capable language model (`gpt-5.4-mini` by default). The model sees the original sprites, labelled by role, and any earlier painting, labelled "comparison only". It writes observations (`identity`, `preserve`) apart from creative choices (`art_direction`). It picks a family and materials from the existing files and lists anything it is unsure of under `uncertain`. Which textures an object owns, and how door halves link, come from the game's models, not from the model.

- **Edit freely.** A changed record changes the next prompt offline. `generate` only fills missing records, so a rerun makes no calls and leaves every file byte-identical. Ordinary paints never describe anything; they report a missing record instead.
- **Refresh on purpose.** `generate --target ASSET --refresh` writes `NAME.proposed.json` beside the record and prints the diff. `accept --target ASSET` takes it, but keeps any field you edited since it was generated.
- **See where a prompt came from.** `preview --target ASSET` prints each rule's layer, source file and hash, the images and the full prompt.
- **Atlases come with their map.** A face with `"regions": true` sends a numbered legend of the rectangles the game's models sample, read from their elements' face UVs, with each region's element and faces listed in the prompt. The description then names each region as a physical surface ("region 3 is the hub's end grain"). The describer receives the same map as `model_regions`.
- **Trace a shared rule.** Every master records the hashes of the rules it was painted from: the words each layer put in the prompt, so a finish setting such as a family's `calibrate` never makes a master stale. `affected --material copper` lists the textures a rule reaches and whether each is painted or stale. `validate` checks every layer and record and lists stale masters. Neither buys or repaints anything.
- **Account for everything.** `coverage --out CSV` gives every texture in the game, the mods and Coppermine as described, derived, or a gap.

## The look

The approved style (`styles/copper-canvas.json`, version 2.0) combines three things:

- the confident ink contours and graphic shadow shapes of a European adventure comic;
- the luminous hand-painted surfaces of Japanese animation backgrounds;
- the mechanical precision of a hand-colored Victorian engineering plate.

Chunky angular facets; dark local-color ink that tapers to fine broken strokes; two or three bold shadow shapes; translucent gouache over quiet planes. Exquisite craftsmanship alternates with areas of rest, and light is even. Materials carry the rest. Honey oak, forged iron, slate and copper each have their own file, written from the studies Zeke approved on #504.

Each finish pulls a vanilla texture's painting part of the way (60%) toward the game's own average colour, lightness and contrast. Players then still know oak by its colour, and the pack stays even in value. Only those statistics are used, never the game's pixels. Mod textures keep their painted colour unless a family, face or plan entry sets `calibrate`; Create machinery uses 0.5, so painted machines sit with unpainted ones.

### Style reference

`styles/copper-canvas.json` names a reference illustration, the owner's version of The Door Keeper. It is kept in the private library at `references/clockwork-caretaker.png`, never in Git. Every request in that style sends it as a labelled image to match ink, paint handling, palette and detail, never its subject or scene. If a style names a reference that isn't there, the build stops rather than send a different prompt. A plan entry can set `"reference": false` to leave it out.

### Anchors

A plan entry, face or family can name approved masters as style anchors. They are sent as labelled images to match palette and brushwork, never their layout. The first pilot's anchors (stone, dirt, oak planks, andesite casing) belong to the v1 style. Version 2 anchors are chosen from its first approved paintings.

## Job kinds

Each kind decides what images go with the prompt, labelled "Image 1", "Image 2" and so on, and how the response is finished. Anchors are always added after the kind's own image.

| Kind | Images sent | Finish |
| --- | --- | --- |
| `tile` | none | Quilted against itself, then made periodic: a seamless material. |
| `face` | none | As painted. It sits beside copies of itself but is not a wallpaper. |
| `layout` | our own flat-grey joint guide (`bricks`, `planks`, `grid`) | Made periodic. The joints stay where the guide put them. |
| `overlay` | an approved base master (for example stone for ores) | The base is kept near the edges, and the painting is taken inside. |
| `guided` | the game's texture, enlarged as a layout reference | As painted, cut to the game's alpha. Used where a model's UV layout must match: Create parts, atlases, machine faces. |
| `silhouette` | a flat grey shape on magenta, made from the game texture's alpha only | Cut to the game's alpha. Used for items, glass, torches and other cut-outs. |
| `door` | both halves of a door stacked as one tall guide (silhouette or enlarged) | Split back into the upper and lower textures, each cut to its alpha. One request paints a matching door. |
| `derive` | no request | Rebuilt at pack time from another texture's master, texel by texel. Used for Create's connected casings (`*_connected`) and short variants. |
| `recolor` | no request | A colour variant rebuilt at pack time from one painted master (`{"target": "minecraft:block/red_wool", "kind": "recolor", "from": "minecraft:block/white_wool"}`). The painting changes as the game's variant differs from the game's base: its average lands on the variant's colour, ink stays neutral, brushwork and layout stay. Used for dyed families and woods that share a layout. A variant painted in its own right wins. |

Where a painting and the game's cut-out don't quite meet, leftover guide magenta is refilled from neighbouring paint (`despill`); only strong magenta counts, so violet and pink paint stay.

A grey game texture that the game tints by biome (grass, leaves) is painted in neutral greys and matched to the original's grey level. `textures` reports such a texture as `grey`.

### Reference images

The owner's rule for #504: reference images are labelled examples and reference material, not a base for the model to retouch. Use them only where they add stability or are needed for a working texture.

- **Our own guides** come first. Layout guides, silhouettes and stacked door guides are drawn by `canvas_guides.py`. A silhouette carries only the shape, none of the original's colour or detail.
- **Game and mod textures** go out only as enlarged layout references, for `guided` jobs whose UV layout must match. The prompt says the image is for layout only and asks for a repaint from scratch. Each master's `.json` names its kind, its anchors and the JAR its layout came from. `python scripts/copper_canvas.py log OUT.csv` collects them into the source log: one row per texture, with a `third_party_layout` column (`yes` for a layout traced from game or mod art, `shape` for a silhouette, `no` otherwise). Each row also names the source, its version and the terms its files state, how it was used, and `replace_before_commercial_use`: `yes` where the source's pixels are carried, `review` where only its outline is, `no` for the project's own. Beside OUT it writes `OUT-families.csv`, one entry per family, including the families the pack builds in code from game or mod art. The current family log is [`source-log/families.csv`](source-log/families.csv) and records counts by source and use. Create's assets are All Rights Reserved.
- **Third-party resource packs** such as PureBDcraft are never sent and never copied. They are a local benchmark only.

## Paint one block

Check the [spending rules](../../.agents/skills/copperline-retexture/SKILL.md#spending-money) first.
`paint --max-requests 0` previews. `repair` defaults to zero requests and prepares review sheets only.
`repair --dry-run` writes nothing. Keep all ZIP destinations outside the edition being archived.
Give `waterline` and `compare_layouts` new output directories. Use fresh disposable profiles for the
capture scenarios. They place blocks, change player state and can leave chunks loaded in the fixture.

If a request stops early, keep the whole job folder. Check the private usage history and reconcile
the receipt and ledger before continuing. An image job's `pending` marker or a description in
`jobs/descriptions/<target hash>.jsonl` can be the only trace of an interrupted call. A description
may also have a recoverable answer there. Review existing proposals before refreshing. A completed
repair changes its input painting, so running it again with a positive cap can buy another request.
Use `--dry-run` to inspect it. A checkpoint's matching, intact masters can skip a paint job even
when the private response is absent. Restore incomplete jobs before paying for more work.

A failed paint or finish blocks later requests that need its outputs, including an overlay
waiting for its base. Independent jobs may still finish. For `paint --out DIR`, choose independent
jobs with `--only`. A trial keeps its results in DIR, including the source panorama. It cannot
supply an anchor to another job in the same run. When replaying an approved repair, restore
every recorded response and mask from the private library first. Missing or damaged inputs
stop the refinish before it overwrites that repaired master.

For saved sheets, `finish` uses each cell’s recorded request and crop, even after the plan
regroups cells. Animation sheets follow the same rule for each new frame. Retained frames
in a later sheet are references only. A frame set without records can be rebuilt from exact
cached requests. Restore a partially missing set of frame records before continuing.
Refinishing keeps the original painting rules. It cannot certify old pixels against new
words. Check for stale descriptions again after replay.

For inventory art see [one tool or a whole sheet](../../docs/canvas-items.md). For a block,
follow the steps below from the list of its textures to the block in game.

To find a block worth repairing, `python -m art.face_audit --pack ZIP --out DIR` (from `scripts`) ranks the faces that
look least like the game's texture.

1. **Describe it.** Reuse the record or write a brief by hand. With approval for a paid description, `python scripts/art_descriptions.py generate --target minecraft:block/oak_door` writes a missing record. Read it, fix anything wrong (materials and family first), and check the result with `preview`. Skip this for an old-style entry with a hand-written brief.

2. **List its textures.** `textures` follows blockstates, models, parents and partial models across namespaces, so a Create block shows the vanilla logs it borrows:

   ```powershell
   $env:PYTHONPATH = "scripts"; python scripts/copper_canvas.py textures create:mechanical_press
   ```

3. **Plan it.** Add `{"object": "minecraft:block/oak_door"}` to a plan in `plans/`. The description supplies each face's kind and text. Add a `derive` entry for each texture Create composes from another (`_connected`, `_short`, `_very_short`).

4. **Plan it offline.** Start with `--dry-run`. Only proceed to a paid call with approval, verified history and separate request and budget caps.

   ```powershell
   python scripts/copper_canvas.py paint art-and-assets/copper-canvas/plans/PLAN.json --only create:block/mechanical_press_top --dry-run
   ```

   A matching saved response allows offline reuse. Public snapshots omit those responses. Verify the private job cache and ledger before considering another request. A changed brief, anchor or style text is a new job; the earlier master moves to `history/`. A master already finished from its saved request is left alone, and saving the same painting again files nothing in `history/`. To re-apply a changed finish, use `finish PLAN` (step 7).

5. **Review it.** `review` draws each master alone and repeated 2 × 2 at 64 px. Repeating textures also print a seam report as they are painted.

6. **Pack it and see it.** Write an edition and load it in the McBotty client. Either relaunch after `coppermine_client.py packs NAME FOLDER`, or copy the folder into the client's `resourcepacks` and press F3 + T in game. Then capture fixed views:

   ```powershell
   python scripts/copper_canvas.py pack "D:\Copperline Assets\Copper-and-Canvas\editions\pilot-64" --size 64
   python tools/mcbotty/scenarios/pack_scene.py --game-dir runs/qa-client-NAME --evidence EVIDENCE --only assembly machines
   ```

7. **Repair it.** With the original saved responses, `finish PLAN` rebuilds the masters offline after a finish change. If the painting itself is wrong, edit the description, a material or the brief, check it with `preview`, and check authorization before repainting.

8. **Prove nothing else changed.** Build the edition again with the same `--name` and `--size` as the one before the change, then compare the two folders file by file. `compare` lists every changed, added or removed file and fails if any is outside `--expect`:

   ```powershell
   python scripts/copper_canvas.py compare BEFORE_FOLDER AFTER_FOLDER --expect assets/NAMESPACE/textures/block/NAME.png
   ```

   Read the lists too. A no-op or a missing expected edit can pass this check. The [patch tool](../../docs/canvas-patches.md) requires the exact change set and handles PNG metadata and removals explicitly.

   McBotty's `one_block.py` scenario shows the block placed, framed, held and enlarged on an item display, so the same views can be taken before and after.

### Worked example: the conduit hallmark (Dec 26)

Every step above, run once on a real repair for #504. Evidence: [docs/evidence/504-one-block](../../docs/evidence/504-one-block/).

1. **Find it.** The face audit on Test 26 ranked `coppermine:block/conduit_hallmark` worst by far (166.9; the next was
   86.7). Its description read the 16 px plate as a round medallion, so the painting was a gem. The game's plate is a
   brass hooked glyph around a turquoise line that runs to the right edge, on navy, framed brass and copper.
2. **List its textures.** `textures coppermine:conduit_hallmark` returns no resolved textures. That name identifies a face.
   Check providers and unresolved slots. The Ender Conduit item uses `remote_conduit.json`, the Copperline Conduit
   item uses `copperline_conduit_inventory.json` and the cog renderer loads `conduit_axle_plate.json`. All three
   models use the same mark. The Ender Conduit view checks one of those consumers.
3. **Correct the description** by hand: identity, art direction, preserve, avoid, the face's text, and materials
   (brass, copper and glass; the andesite alloy came off). The provenance keeps the generated hashes, so a later
   `accept` sees the fields as edited. `preview --target coppermine:block/conduit_hallmark` showed the brief.
4. **Dry run, then one request.** The texture was already in `plans/full/coppermine-block.json`:

   ```powershell
   python scripts/copper_canvas.py paint art-and-assets/copper-canvas/plans/full/coppermine-block.json --only coppermine:block/conduit_hallmark --dry-run
   ```

   The dry run planned one guided request with two images. Claude used one approved request with a one-request cap and a budget based on the private ledger. The public checkpoint supports rebuilding from the finished master.
5. **Review.** The new master is the hooked glyph and the line in the game's places (`textures-game-old-new.png`).
6. **Pack it** with the same name and size as the edition before:

   ```powershell
   python scripts/copper_canvas.py pack .local/copper-canvas/demo-hallmark-64 --size 64 --name "Test 26"
   ```

7. **See it.** The same McBotty views before and after, on Test 26 and on the new build:

   ```powershell
   python tools/mcbotty/scenarios/one_block.py --game-dir runs/qa-client-NAME --evidence EVIDENCE --block coppermine:remote_conduit --name after
   ```

   The plate is too small to read in a frame or the hand, so the scenario's enlarged item display (`--zoom 3`) is
   the view that shows it (`hallmark-before-after.jpg`).
8. **Prove nothing else changed:**

   ```powershell
   python scripts/copper_canvas.py compare .local/copper-canvas/test-26-64 .local/copper-canvas/demo-hallmark-64 --expect assets/coppermine/textures/block/conduit_hallmark.png
   ```

   `4453 files; 1 changed, 0 added, 0 removed; everything else byte-identical`, exit 0.

## The full pack

The whole pack is planned from the game, not by hand.

1. **Catalogue.** `python scripts/art/catalog.py` sorts every block and item texture of the game, Create and Coppermine.
   - It writes `plans/full/<namespace>-<folder>.json`.
   - Each texture becomes an object to describe and paint, a `recolor` of a variant's base, a `derive` (connected sheets), or an animated texture left to the game for now.
   - `--report CSV` lists each texture with what makes it.
2. **Describe.** Review missing records offline. For one approved paid description use `python scripts/art_descriptions.py generate --target ASSET --max-calls 1`. Inspect the result and receipt before any further request.
   - Review what matters; repairs are text edits.
3. **Paint plans.** `python scripts/art/catalog.py --paint art-and-assets/copper-canvas/plans/paint` turns each catalogue plan and its descriptions into a paint plan.
   - Each texture is individual or one cell of a 3x3 sheet on 2048, by family, following the comparison in `docs/evidence/canvas-layouts/`.
   - Individual: planks, masonry, ores, wood, doors, terrain, and anything with a door guide, model regions, anchors or a non-square texture.
   - Sheets: everything else, grouped by family and kind.
   - Rerun it after description changes. A sheet cell whose words and guide are unchanged stays painted whichever sheet it lands on.
4. **Preview.** Use `python scripts/copper_canvas.py paint PLAN --dry-run`. Only submit approved work within the reconciled budget. The default cap is one request. Stop on refusal or an unknown outcome. Review receipts before proceeding.
   - Sheets repaint only cells whose words changed: one alone, several as a smaller sheet.
5. **Pack and check.** Build `pack` at 64x, the owner's size, check each family in McBotty, then repair through the text.

### Sheets

Plan entries with the same `"sheet"` name paint in one request:
- `"grid"` and `"canvas"` set the layout (default 3x2 on 1536x1024; the full pack uses 3x3 on 2048x2048);
- Image 1 holds every cell's own guide on magenta;
- material and family words shared by the cells are said once, then each cell's own words follow;
- the sheet's words are `sheet` in `profiles.json`.

The painter fills the margins between cells and fades each cell's edge into them. Plain tiles lose that fade when they are re-seamed, but surfaces that keep their edges (planks, masonry) would show the block grid. That is why those families paint individually.

`paint --out DIR` saves trial textures beside the masters instead of over them. `scripts/art/compare_layouts.py` compares such trials with the individual masters: boards, measurements and per-layout packs for McBotty.

## Checks and limits

Lessons from the tile lab's torch and lantern studies (`D:\maze-quest\MazeQuestTileLab`, `LANTERNS.md` and `TORCHES.md`) apply here:

- **A finish never hides a misplaced part.** Every finish records `checks` in the master's record:
  - `dark_intrusion`: the share of drawn pixels that came out near-black where the game's texture is light (paint missing or moved, background showing through);
  - `magenta`: guide magenta left inside the cut-out.

  `despill` refills only the magenta, from neighbouring paint. Above 2% either one prints a `check` line: look at the master before using it. Filling a large gap can leave a part in the wrong place, so a refill is never evidence of a repair.
- **The whole atlas, not icons.** A guided atlas (a cogwheel's strips, an entity's skin) must keep every region where the game samples it. A painting that draws the object instead of its atlas is rejected: give the plan entry `"rejected": "reason"`, and `paint`, `finish` and `pack` leave it out. Its master moves to `history/` with a `-rejected` note.
- **Animated textures are painted as frame sheets, or not at all.** Textures that animate through an `.mcmeta` (lanterns, fire, fluids, some machines) would freeze as one square master. So only those in `FRAME_SHEETS` are painted, each as one sheet of registered frames keeping the `.mcmeta` timing: water, fire, the nether portal and `plans/animated.json`. Every other animated texture keeps the game's frames, and `pack` leaves it to the game.
- **See it in game.** Flat masters hid both cogwheel failures; McBotty's pack scene showed them at once.

## Editions

`pack OUT --size N` writes a resource pack folder at N pixels per block. Textures keep their proportion to the game's own, so a 32-pixel atlas is twice an ordinary face. Repeating textures are shrunk with wrap-around, so they stay seamless at every size. Sizes up to 128 get light sharpening.

### Gate tops

The six gates and the charged respawn anchor share `minecraft:block/respawn_anchor_top`. Both a full build and `--only minecraft:block/respawn_anchor_top` apply the [reviewed clockwise loop](../../docs/evidence/721-gate-tops/README.md) after sharpening. This keeps the rim still. The animation runs for 32 ticks at 16×, 32×, 64× and 128×. A different painting, size or timeline keeps its original animation and prints a notice for review.

Use the rebuilt edition on its own. Disable the old `Portal-64x.zip` trial and the previous edition when switching. The gate pass writes only the top texture and its timing file. It leaves the edition's font and interface resources alone.

### Rebuilding from GitHub

GitHub is the reference for a build, never a local ZIP. A build is named by:
- a commit or tag on the pack branch, such as `copper-canvas-test-27`;
- the asset snapshot holding its masters: the `assets/copper-canvas` branches (#584), whose `manifest/snapshot-000N.json` lists every master with its SHA-256.

To rebuild, check out the commit, point `COPPER_CANVAS` at a library holding that snapshot's masters, and run `pack`:

```powershell
$env:COPPER_CANVAS = "path\to\library"
py -3 scripts/copper_canvas.py pack OUT --size 64 --name "Test 27" --zip Copper-and-Canvas-64x-Test-27.zip
```

ZIP timestamps can differ. Record the actual ZIP hash for each client and compare member paths and bytes for rebuild equivalence. Match the code, providers, fonts, dependency versions, name and options. Apply the same documented fallbacks on both sides. The [Test 28 handoff](https://github.com/zekenaulty/Coppermine/pull/726) corrects five manifest fields while retaining the original artwork. It leaves the historical release definitions untouched.

Build every edition from a committed state, with no painting running against the library at the same time. A size started mid-paint picks up whatever masters exist at that moment. The Test 27 editions were built that way, so they don't match each other.

### Sizes and hardware

[Claude’s Test 28 results](https://github.com/zekenaulty/Coppermine/issues/504#issuecomment-8111471462) use `f59803ec` and snapshot 4 on an AMD Radeon RX 7600M XT with a 16,384-pixel texture limit. Only 64× and 128× loaded successfully in that check.

| Edition | ZIP | Textures | In the game |
|---|---|---|---|
| 16× | 11.6 MB | 3,854 | not loaded; its atlas is a sixteenth of 64×'s |
| 32× | 33.9 MB | 4,355 | not loaded; its atlas is a quarter of 64×'s |
| 64× | 108.6 MB | 4,355 | loads; block atlas 8,192 × 4,096 |
| 128× | 336.6 MB | 4,355 | loads; block atlas 16,384 × 8,192, the card's limit |
| 256× | 1,097 MB | 4,355 | **doesn't load:** "Unable to fit" while stitching the block atlas |
| 512× | not built | | would need about 1.77 Gpx for the block atlas alone |

- **16×** leaves the interface and its font to the game (498 textures and 3 font sheets), so its audit reports them missing; that's expected.
- **256× crashes the modpack at startup.** The game drops the pack and reloads, but the mods (Create, Coppermine, Iris and Sodium) fail that second load and the game closes. It clears the pack list as it goes, so the next launch comes up without packs. Picking the pack from the menu in a running game may fall back without the crash; that hasn't been tried.
- **Larger editions would need modular overlays**, so a player loads a chosen subset (blocks alone, say) at 256×.

Evidence: `docs/evidence/504-editions-test-28`.

## Costs

Every paid request writes a receipt and a ledger row in the private library. `python scripts/copper_canvas.py ledger` totals them. Costs are reported to the owner privately, never on GitHub.
