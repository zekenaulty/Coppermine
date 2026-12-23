# Compressed fuel in a running client (#379)

`tools/mcbotty/scenarios/compressed_fuel.py`, run on `8a90ec25`. It has main's compressed fuel (#417): furnace code unchanged since. The world is Superflat, seed 379, played in survival. Burns ran at `/tick rate 100`, five times normal speed. Every tick count is a game-tick count read back from the block with `/data get`. The reserve is the furnace's `coppermine:fuel_reserve` attachment, and [report.json](report.json) has every reading.

## Furnace: one Compressed Charcoal (9 charcoal), cobblestone to smelt
| Step | Burn left | Reserve | Notes |
|---|---|---|---|
| Shift-clicked in | 1,333 of 1,600 | 8 charcoal | The fuel slot is already empty: the block lit the furnace and the other 8 went to the reserve. A shift-clicked Compressed Iron Block stays in the inventory. |
| About 2,000 ticks on | 400 | 7 | One boundary passed: a second charcoal drawn, cooking carried on, 14 stone made. |
| About 3,200 ticks on | 265 | 6 | Another boundary, 22 stone. |
| Input and output taken out, 3,600 ticks idle | 0 | 5 | The flame ran down and went out; the reserve stays. A fifth charcoal was drawn while the cobblestone was still in. |
| Save and Quit, rejoin | 0 | 5 | |
| Cobblestone back, fuel slot empty | 1,341 | 4 | Lit from the reserve alone. |
| Broken (`setblock … destroy`) | | | Drops 4 charcoal, plus the furnace, 46 cobblestone and 2 stone. The 9 charcoal are exactly accounted for: 5 burned, 4 returned. |

**Unloading.** A second furnace 200 blocks out held 8 charcoal in reserve. With the player 5,000 blocks away, `/data get` said "That position is not loaded". Back again it still held 8, and its burn had not advanced while unloaded. The first try at this was inside the spawn chunks, which singleplayer keeps loaded, so it isn't counted.

## Other furnaces
- **Smoker, fed by a hopper on its side:** the hopper passed it a Compressed Coal Block, and the smoker cooked all 16 beef on one 8,000-tick burn, half a coal block. It then went out with **8 coal blocks** reserved. The hopper was empty.
- **Blast furnace, shift-click:** a Compressed Coal Block lit it for 8,000 ticks, with 8 coal blocks reserved.
- **Tier 9 Compressed Coal Block:** a furnace holds **387,420,488** coal blocks in reserve, which is 9⁹ − 1. It burned 16,000-tick coal-block burns until its 64 stone filled the output.
- **Plain coal:** an ordinary furnace burned 1,600 ticks and made 8 stone, with no reserve.
- **Not fuel:** a hopper holding a Compressed Iron Block kept it, and the furnace beside it never lit.

[fuel-gauges.webp](fuel-gauges.webp) shows each screen's flame gauge: lit, out, relit from the reserve, the blast furnace, and tier 9.

## Not covered here
- **Companion-compressed stock.** The blocks came from `/give` and `item replace`; they're the same items a companion makes.
- **Paying for gear with compressed blocks at the Project Table, and repair change.** That's a separate check.
