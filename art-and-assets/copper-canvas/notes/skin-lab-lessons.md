# What MazeQuestTileLab's Skin Lab offers Copper & Canvas long term (#504, Dec 25)

Read from `D:\maze-quest\MazeQuestTileLab` (read-only): `src/SkinTools.cs.source`, `SkinEdits.cs.source`,
`SkinRefinement.cs.source`, `SkinVision.cs.source`, `SkinAuthoring.cs.source`, `README.md` "Local skins",
`skins/README.md`. The owner's view: it "worked amazingly well" for humanoid skins.

## How it paints a skin

One edit per skin on a fixed **face-work sheet**: all 72 faces of the player model (head, torso, arms, legs, and each
overlay) in a 9-column grid of 112 px cells on a 1024 canvas, each face scaled so its longer side is 100 px, dark
gutters between. The prompt opens with "a deterministic face-work sheet, NOT a character portrait or the final skin
UV atlas", lists every cell as `Cell N: part/face, rectangle x,y,w,h`, asks for skin tone, clothing and trims matched
across body parts, and keeps empty overlay faces empty. Packing reads each face back from its slot into its exact UV
rectangle and keeps the source alpha. Its own README is frank: this "enforces placement and transparency;
model-painted features within each rectangle still need visual review".

We already use this sheet (`scripts/art/facesheet.py`) for layers of two faces or fewer (the villagers' level
badges). The #504 A/B kept wrapping garments in place because the sheet lost a desert sash's front, and in-place
painting is what drifted the sheep's and bogged's faces (Dec 25). Each method fails where the other succeeds.

## Five things worth taking

1. **Targeted masked repair** (`SkinRefinement`): one request with the work sheet, a mask and a selection, and a
   "preserve generated pixels" policy, so only the selected faces are repainted and everything approved stays
   byte-identical. For us: a `repair` mode that sends the current master with a mask over the faulty faces (the
   sheep's head front, a chicken's eye) instead of repainting a whole texture and risking parts the owner already
   liked. This is the biggest gain for the precision phase the owner described. **Built Dec 25 (owner approved): `copper_canvas.py repair`, art/repair.py, case 32.**
2. **A face pass**: the Skin Lab's authoring modes paint `base`, `clothing`, `hair` and `face` as separate layers;
   `face` selects only the head's front. For mobs: paint the body in place (garments keep their run across faces)
   and the head's faces on a face sheet (each face alone in its cell, so no portrait can span them), then pack the
   head over the body. This takes each method where it is strong.
3. **Structured vision review** (`SkinVision`): a frozen plan of one to six labelled images sent to a vision model
   with a strict JSON schema, at most one request, response saved. For us: after a batch, ask our describer model
   per mob "does each face sit on its front square, is anything painted where the game is empty, is a face missing"
   with the game texture, the painting and the head contact sheet, about a cent each. It sorts what the owner should
   look at first; it does not replace in-game review.
4. **Layered NPC authoring** for Coppermine's own people and creatures (#504's open Skin Lab ask): a featureless base,
   then clothing and hair layers within coverage masks, then a face, each a frozen, hashed input. NPC variety
   comes from combining layers rather than painting each skin whole.
5. **The captioned skin catalog** (`SKINS.cmd`, SQLite FTS5 over a local 900k captioned skin dataset): searching
   captions for reference skins when describing an NPC. Those skins are other people's work: reference for the
   describer and the model's understanding only, never edited into a skin, and never sent anywhere without the
   owner's say.

The Skin Lab's habits we already share: frozen plans with hashes, saved responses reused before any repeat, no
automatic paid retry, one writer at a time.
