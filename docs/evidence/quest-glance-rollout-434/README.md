# #434 the glance on every quest card: GUI scales 2 and 3

McBotty captured a sample of the 176 cards after the owner's four changes. The scene is `tools/mcbotty/scenarios/quest_glance_cards.py --world --difficulties expert extreme easy`, on commit `2342598f`. The first six cards are the prototypes in [quest-glance-434](../quest-glance-434/README.md).

## Scene
- **Clients.** Two disposable QA clients with 1280×720 windows, one at GUI scale 2 (640×360) and one at scale 3 (427×240).
- **World.** Creative, Superflat, on Normal. The other difficulties are the same world after `/coppermine difficulty set` and a rejoin.
- **Startup.** Both clients' bridges timed out while the world was being created. Each world loaded anyway, and the scenario was started again in it without `--world`.
- **Claimed card.** The scenario completes cards but claims nothing. One extra click on the Gearbox icon claimed that reward for the last frame of `scale2-completed.webp`.

## Frames

| File | What it shows |
|---|---|
| `scale2-open.webp` | Six cards new to the glance, before completion |
| `scale2-completed.webp` | Five completed prototype cards, and "The copper streak" on Easy after its reward was claimed |
| `scale2-by-difficulty.webp` | "Parts for a second kiln" on Easy, Expert and Extreme, then three other cards on Easy, Expert and Extreme |
| `scale3.webp` | Six cards at scale 3, open and completed |
| `scale3-by-difficulty.webp` | Easy, Extreme and Expert at scale 3 |

## Findings
- **Wording.** Shared rewards read "Rewards (once per team)" before completion, after it and after claiming. "The first two fares" pays each player and says "once per player".
- **No claim line.** Cards that pay nothing go straight to what they open or earn.
- **Quantities.** Every "n × Item" in the frames stays on one line. In the scale 2 frame, the gaps around the × are one GUI pixel wider than the space after a comma. If a quantity doesn't fit, it moves to the next line whole, which can leave a short line above it ("Still to supply: Depot,").
- **Gap.** Two empty lines separate the summary from Ada's story at both scales.
- **Difficulty.** The second kiln pays different parts on Expert and Extreme. Two-wheel shed pays nothing on Expert. On Easy, "The copper streak" says its Gearbox isn't used by that recipe.
- **Long lists.** "Skyfire in the basin" opens the most machines. Its summary fits at scale 2 with the story starting below. At scale 3 its "Why" line and story need scrolling, as do the ends of "The second grain" and "The copper streak".

## Not covered
- A second player's view of a reward their teammate claimed
- The other 164 cards in the client: their text is checked by the compiler and `scripts/quests_test.py`
