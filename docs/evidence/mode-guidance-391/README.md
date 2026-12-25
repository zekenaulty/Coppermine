# #391 tooltips, Supply Shelf notes and quest cards in all four difficulties

McBotty, December 25, 2026. Two disposable clients at 1280×720, one at GUI scale 2 and one at scale 3, ran `tools/mcbotty/scenarios/mode_guidance.py` on main `da881567`. The dedicated-server check and `kiln-cards.webp` ran on this change's `3808b908`, at scale 3.

| What | Result |
|---|---|
| Six industrial parts' tooltips, each difficulty, scales 2 and 3 | Every line is on screen. The Ceramic Seal's is the longest and just fits at scale 3 |
| The same tooltip with another difficulty queued | Still names the active one |
| Supply Shelf notes for six items, each difficulty, both scales | Price, unlock and mode are right. Refinery Works and Advanced Refinery fill all eight lines on Easy and Normal |
| One client on a dedicated server: Normal, then Expert, then Extreme, with a restart and reconnect each time | Shelf notes and tooltips change with the server. JEI keeps nothing from the earlier mode |
| The 19 quest cards #403 changed, completed, on Extreme, both scales | Text wraps inside the card. Long ones scroll |

## Found and fixed
- **Mill Bushing on Extreme** left out gearboxes. A Compound Gearbox and each upgrade take two bushings. `scripts/profile_costs_test.py` now compares every part's tooltip with the recipes that use it.
- **Two kiln cards** said the second kiln's supplies were only base parts. "Parts for a second kiln" pays for the whole recipe on every difficulty, so both now say so.

## Files
- `scale3-tooltips-expert.webp`: the six tooltips on Expert at scale 3
- `scale3-shelf-normal.webp`: the Supply Shelf notes on Normal at scale 3
- `server-reconnect.webp`: Normal, Expert and Extreme on the server, with the corrected Mill Bushing line
- `kiln-cards.webp`: the two corrected cards

## Limits
- An estimate from Minecraft's font widths puts every other Supply Shelf note at seven lines or fewer. Only the six were seen.
- The Ender Cog also uses Pressure Frames on Expert and Reinforced Frame Banks on Extreme. The tooltips don't name it. JEI lists it.
- The server check didn't include Easy.
