**Astra · Steward | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed) · Support: Codex subagent, OpenAI GPT-6**

# JEI firework previews · #705

In Normal Survival a player pressing **U** on a crafting station gets a large list of recipes. JEI asks whether the current menu can lay out each recipe. Its firework examples treated the station as an ingredient. When the example had no slots, the player inventory preview indexed an empty list. The placed Workbench instead offered **+** on a blank recipe. A related **R** lookup on a star kept retrying the missing example each tick until closed.

## Reproduction

Use two fresh, disposable Coppermine pairs with Java 21, Minecraft 1.21.1 and NeoForge 21.1.268. Both peers use JEI 19.76.1.484 and MezzConfig 0.7.1. Only the client has [McBotty](../../../tools/mcbotty/README.md) with the screen hold and JEI controls patches. Dedicated flat seed 705, Peaceful, Normal profile, one Survival player, English, 960×720 at GUI 2. The materials are **supplied**. No world or profile migration.

| Pair | Source | Release jar SHA-256 on both peers |
| --- | --- | --- |
| Before | [9e80c3af](https://github.com/zekenaulty/Coppermine/commit/9e80c3af935a3cee4f6e8b2018bdaa48a34b8c87) | `6cfc829ea530a43a147641ed9e50f5c464230457e38d9a6b98ced1fa7d5e96dc` |
| Candidate | [a9e5dab8](https://github.com/zekenaulty/Coppermine/commit/a9e5dab8873741298aa484544055e18006ac9a79) | `0c0ca4e273588d2b5350313d9a44d4b15f1032e8fcb81b1aa3a4b5b5cbca1225` |

1. Press E. In Worn gear, click the Work Belt and place it in the bottom-right inventory slot. Escape. Check that E opens the vanilla inventory and close it. Leave the top row and the last two hotbar slots empty. Reserve air at `6 -60 3`.
2. From the repository root run the [scenario](../../../tools/mcbotty/scenarios/jei_firework_layout.py) below. Add `--baseline` only for the broken revision. Give each run its own evidence directory.
3. Compare `firework.json` and the frames. Check the source item, ingredient colors and shape, recipe IDs, visible controls and any `PlayerRecipeTransferHandler.filterSlots` entries. The script returns promptly from Recipes to bound repeated logging. The counts on R depend on the time the screen was open.
4. For a manual replay, hover each item listed below in turn and press the indicated key. Escape returns to the parent screen. Repeat the station and Bedplate rows from the unpowered Advanced Refinery Workbench. Page Down three times on the crafting lists. Leave **+** untouched during these observations.

```sh
python3 tools/mcbotty/scenarios/jei_firework_layout.py \
    --game-dir runs/qa-client-NAME --server runs/qa-server-NAME --evidence EVIDENCE_DIR
```

**Independent control.** The [plain MDK run](https://github.com/zekenaulty/Coppermine/issues/705#issuecomment-8116190937) used those same versions without Coppermine, at 854×480 GUI 2. A vanilla Crafting Table produced eight caught inventory previews, or eight blank cards with enabled transfer controls from the placed table. Bare-star R logged 53 errors, including 52 while ticking. White dye and gunpowder Uses both worked. This isolates the trigger to the pinned JEI stack with the client bridge present.

## Visible results

The two runs each captured **11 lookups, 17 pages and 56 card appearances**. The server inventory and block data hashes matched before and after every lookup, with no loose items nearby. The client logged **247 → 0** caught player transfer previews during the lookups. No transfer buttons were pressed in this comparison.

| Selection | Parent menu | Before | Candidate |
| --- | --- | --- | --- |
| U on Advanced Refinery or Crafting Table | Inventory | 8 errors each, even with populated cards on screen | Both showed star and fade cards, no errors |
| R on a bare star | Inventory | No fade layout, 76 errors | Both layouts populated |
| R on red | Inventory | No fade layout, 78 errors | [Red dye and gunpowder](red.png) still make the red star |
| R on red with blue fade | Inventory | [No base layout](fade-before.png), 77 errors | [Red star and blue dye](fade.png) still make the fade |
| U on white dye or gunpowder | Inventory | Populated fade and base recipes respectively | Same recipes present |
| U on One-Piece Bedplate | Both | Refinery Hall directly | Same single Hall display and conduit output |
| U on Advanced Refinery or Crafting Table | Refinery Workbench | [8 empty firework cards](before.png) each with active **+** | Same eight IDs with outputs. [2 available](after.png) and [6 short of materials](materials.png) for each lookup |

JEI orders the cards by availability. Matching IDs across pages caught two different failures that a first-page screenshot alone would miss. The regression now checks all eight controls, including the six JEI samples. The assertions for the final stock requirements and individual recipe IDs were tightened after the captures and rerun on both reports. A second live candidate run with the final scenario and a fresh unpowered refinery repeated all 11 checks and 56 populated card appearances with zero caught previews.

### What a generic card means

JEI can find both making and fading when only one can produce the selected star. Each working recipe keeps its focused inputs. The previously blank companion card now shows **a rotating example**. Its colors can differ from those queried. Check the actual output before crafting.

On the candidate I supplied one each of diamond, glowstone dust, feather, gold nugget, fire charge and creeper head, plus two each of red and yellow dye. Repeating the two Workbench lookups enabled all eight controls for each. Inventory and station were unchanged by browsing.

After removing those extra supplies, I pressed **+** on the formerly blank base card from the faded-star lookup in inventory. The available gunpowder and white dye moved to the grid, one each. [The result was a white Small Ball](white.png). I left the output alone. Escape returned both ingredients to free hotbar slots. Every server-side stack, quantity and component matched the starting multiset. This checks a layout transfer and cancellation. It does not exercise taking the output.

## Existing workstation protections

Use fresh unclaimed stations at `0 -60 3` and `3 -60 3`, starter Work Belt equipped, bag and offhand empty. Use the same client and server flags as above, with a fresh evidence directory for each run. I used these controls on the candidate.

| Check | Outcome |
| --- | --- |
| [Mixed transfer](../../../tools/mcbotty/scenarios/belt_jei_mixed.py) with `partial full refinery` | The piston recipe worked with one incorrectly placed iron ingot and with a full reversed grid. The Mechanical Crafting Module worked at the refinery. All nine inputs stayed accounted for in each layout through closing, reopening and withdrawal. No stored or loose copies. |
| Same scenario with `starter` | Four planks laid out the crafting table in the 2×2 grid. Closing returned them. |
| [Grid overflow](../../../tools/mcbotty/scenarios/jei_grid_overflow.py) | Nine displaced gold ingots reached the belt, drawer or one freed bag slot when it was the only destination. With no room, JEI still offered **+**. The server refused both normal and Shift clicks, left the nine gold and all other stock in place, and [explained how to make room](blocked.png). The script checked after reopening and restored the starter belt. |
| Pin grid and Item sides | **Move Items** enabled for a normal piston. [Pin grid](pinned.png) disabled it with the unpin instruction. After unpinning, [Item sides](sides.png) disabled it with the Workbench instruction. The two disabled buttons were inspected without pressing. |

For the last check, supply three oak planks, four cobblestone, one iron ingot and one redstone dust. Keep one piston on the hotbar for lookup. In the Project Table's Workbench press **R** over the piston and click **+**. Use **Pin grid**, repeat the lookup and hover **+**. Escape, unpin and select **More… → Item sides**. Repeat the lookup and hover. Return via **‹ Tasks → Workbench**, close and reopen. All nine inputs remained in their cells. Only the marker piston was in the bag. No loose or stored copies.

These checks exercise the pinned client integration and dedicated server. They do not establish compatibility with a different JEI release. Recheck the [two internal methods](../../dependency-integrations.md) on updates.
