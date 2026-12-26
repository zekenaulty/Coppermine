# Moving a Wilds base and bringing it back (#285)

`tools/mcbotty/scenarios/home_move.py` on a disposable server (seed 299) with two players on one team: QA_Alpha, an operator, and Bravo, an ordinary teammate. Main at `40eedb2e` was tested first and duplicated machines. The fixed build is `dddc9702`; the game code merged later differs only in comments and the punctuation of one message.

The test base had a chest (37 diamonds, a named damaged sword, 64 cobblestone), a barrel, a loaded furnace, a linked pair of remote conduits, four large water wheels, a framed clock, an armor stand, a cow and a bed, on 25 claimed chunks. Every block of both 48 × 49 × 48 sites was read from the saved world and compared with the undo file.

## The bug

| | `40eedb2e` | Fixed |
|---|---|---|
| Large water wheels at the new site | 4, turning | 4, turning |
| Large water wheels on the ground at the old site | **4 duplicates** | none |
| Loose items at the other site after the revert | not tried | none, twice |
| Experience a used furnace owed (64 iron) | not tried here; the GameTest shows it duplicated | still owed once, no orbs at either site |
| Refusal for a force-loaded claim | after 176 s of searching | after 2 s |

Overwriting one outer block of a large wheel makes Create break the wheel and drop it, though it had already been copied. WorldEdit replaces blocks through the same code and had the same bug.

## What held

| Check | Result |
|---|---|
| Move | 3,000–10,000 blocks away in 308 s and 84 s. Storage, entities, wheel speed and both conduit links arrived once each |
| Blocks | 112,896 compared per site. No block data was lost. After the second revert, no block at the base differed. Other differences were water, lava, gravel and snow settling at the edges |
| Claims | All nine sampled columns moved with the base and came back; the other site was unclaimed each time |
| Server restart after a move | Same contents, wheels, home and claims |
| Bravo, offline during the move | Respawn followed the base. Bravo could go home and open the chest |
| Bravo, offline during the revert | Had logged off inside the moved base. Logged in at the same spot on open ground, unhurt, with the respawn back at the base; `/coppermine home wilds` and the chest worked |
| Revert with an old column claimed again | Refused, naming the chunk. The moved base stayed intact |
| Revert with a new link across the edge | Refused, naming the block. The moved base stayed intact |
| Revert after changing the chest | The chest went back to its contents before the move, as the guide warns |

[move-and-back.webp](move-and-back.webp) shows the base before the move, at its new site and after the revert. The wheels are missing from the middle frame: Flywheel doesn't always draw them on this machine's software graphics after a long teleport ([#299's check](../wheel-preview-299/README.md) has the comparison). The server reported all four there at −4 RPM.

[report.json](report.json) has every reading.

## Not covered

- Both players online inside the base at once. This machine can't run two clients beside a server in Wilds terrain, so they took turns.
- A server crash in the middle of a move, and links kept by other mods.
- Freezing, and wheels on a real graphics card.
