# The Builder's Wand in a running client (#222)

`tools/mcbotty/scenarios/wand_modes.py --scroll`, run on main at `c39ec252`, which includes #499's crouch-scroll. The world is Superflat, seed 222, played in survival with Stone Bricks. Stone Bricks earn one Building mark each; cobblestone earns none. The checks follow #414's two Builder's Wand lines. [report.json](report.json) has every reading.

## Choosing and modes
- **Choose:** Shift-use on a placed Stone Bricks block. The wand records `wand_block: stone_bricks`.
- **Shift-use in the air**, four times: Line, Column, Surface, Single.
- **Crouch and scroll** (#499): four notches down gave Line, Column, Surface, Single; two up gave Surface, Column.

## Placement
Before each click the scenario checks that the crosshair is on the intended block and face. It frames the preview outline, clicks, and frames the result ([preview-and-placed.webp](preview-and-placed.webp)). Then it checks every expected spot by command, and that the next spot past the end is empty.

| Case | Aim | Placed | Bricks used | Marks | Wand work |
|---|---|---|---|---|---|
| Line from the floor, facing east | top face, pitch 28° | 5 running east | 5 | +5 | +5 |
| Line from the floor, facing north | top face | 5 running north | 5 | +5 | +5 |
| Line from a floating block's west face, over air | west face | 5 running west, unsupported | 5 | +5 | +5 |
| Column from a top face | top face | 5 up | 5 | +5 | +5 |
| Column from a bottom face | bottom face, looking up | 5 down | 5 | +5 | +5 |
| Column from a side face, looking level | south face, pitch 3° | 5 up | 5 | +5 | +5 |
| Column from a side face, looking steeply down off a ledge | south face, pitch 70° | 3 down: the floor stopped it | 3 | +3 | +3 |
| Line of 9 at Grade II | top face | 9 running east | 6 (3 came back as Building's reserve) | +9 | +9 |

All pass, and the verdict includes each click's accounting.
- **Survival:** every placed block is paid for, earns one Building mark and one block of wand work, and each click wears the wand once.
- **Creative:** none of that happens.
- **The reserve:** Building's reserve sometimes hands back some of the block mid-click, with "Builder's reserve · 3 Stone Bricks +1 XP" on the action bar. The scenario establishes a payout apart from the brick count. Each payout gives exactly 1 XP, the only XP a placement gives, and takes 100 per block from the reserve ledger (`Building.Reserves`).
  - Where no payout happened, bricks used equal blocks placed, and the ledger grew by 35 per block.
  - On the Line of 9, XP rose by 1 and 3 bricks came back.

In the frames, each preview outline covers the same span as the blocks that followed; I compared them by eye. A Codex review of #500 asked for this stricter verdict; an earlier run of the scenario, judged on placement alone, had the reserve pay out on the bottom-face Column instead.

## Grades, creative, anvil and relog
- **Grade II:** a wand at 495 blocks of work placed a Line of 5. Chat read "Builder's Wand reached Grade II: Lines and Columns of 9, Surfaces of 25", and the next Line placed 9.
- **The chime:** with subtitles on, the click that reached Grade II shows "Amethyst chimes" beside "Block placed". It had no reserve payout, which plays the same chime. An ordinary click shows only "Block placed" ([chime-subtitles.webp](chime-subtitles.webp): ordinary, grade-up, reserve payout).
- **Creative:** a Line of 9 placed all 9, with no bricks used, no marks, no wand work, no wear and no reserve.
- **Anvil:** the wand with 9 damage and one copper ingot came out with 0 damage, keeping its block, mode and 509 blocks of work ([anvil-repair.webp](anvil-repair.webp)).
- **Two wands:** a second wand (Oak Planks, Column) placed a Column of 5 beside the first. After Save and Quit and rejoining:
  - The first wand kept Stone Bricks, Line, 509 work and 0 damage.
  - The second kept Oak Planks, Column, 5 work and 1 damage.

## Not covered here
- Building from an equipped Work Belt. These runs drew from the inventory; GameTests cover belts and reserves.
- Grade III (2,000 blocks), Surface placement, and protected terrain (claims, spawn protection).
- How the wand feels in your hands.
