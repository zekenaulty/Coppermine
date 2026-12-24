# #222: the Builder's Wand against claims and spawn protection

McBotty used the wand as a survival player who isn't an operator, on a dedicated server unpacked from the pack exported at `c22734fe`. The wand was in Line mode with Stone Bricks, so an open Line is five blocks. The scenario is `tools/mcbotty/scenarios/wand_protection.py`.

| Case | Built | Bricks spent | Wear |
| --- | --- | --- | --- |
| Open ground | 5 | 5 | 1 |
| Line running into another team's claim | 3, none inside | 3 | 1 |
| Click inside that claim | 0 | 0 | 0 |
| Inside the player's own claim | 5 | 5 | 1 |
| Line running into spawn protection | 3, none inside | 3 | 1 |
| Click inside spawn protection | 0 | 0 | 0 |
| The same claimed spot after the claim is released | 5 | 5 | 1 |

[frames.webp](frames.webp) has the four protected cases, before and after each click. [report.json](report.json) has every reading, from a rerun that also read the player's XP and Building's reserve ledger. The reserve paid nothing back in any case, so the bricks spent are exactly the bricks built. The frames are from the run before it, which gave the same counts. An earlier run, in which the claim hadn't been made and spawn protection was off, built all five blocks in every case, so the refusals come from the protection.

**The preview didn't know about protection** in that build. It outlined all five spots even where the server would refuse them. In a claim, FTB says "Interaction prevented here by claim protection!". Under spawn protection the refused click says nothing.

## With the preview fixed

The preview now asks the server which spots it would refuse and leaves them out. The same scenario, with the fixed jar on both sides, built and charged exactly as before ([report-preview-fixed.json](report-preview-fixed.json)). [preview-fixed.webp](preview-fixed.webp) compares the outlines before each click: three at both edges, none inside protected land. They come back once the claim is released.

Only Line mode was tried. The other modes go through the same check for each block.
