# Work Belt audit (#484, second pass)

The first pass was [blind play](../belt-blind-play-484/README.md). This pass compares it with the source, the guide, the tests and earlier issues, and adds two repeatable checks. Finding numbers match the blind notes; 17 to 19 are new.

- **Build:** `91c562793eaaa1ffc5eef5bcc47d81395c698a5f`, play jar `b5fb55bf7244`.
- **Client:** McBotty in a Linux cloud container, 1280x720, GUI scale 2, single player.
- **Status:** no game code changed. The audit stays open; see [Not tested](#not-tested).

## Can I take a part from my belt without leaving the task?

**Yes with a worn belt** on Refine, Smelt, Craft grid, Golems, Equipment, Components, Channels, Fluids and Engines, and on the same screens at a placed station.
**No** on a golem's own page, Orders, Production or Reserves. **Also no when you open a belt from your hand:** its Engines and Fluids pages can't show its own supplies.

## Screens

Recorded by `belt_reach.py` in 11 configurations. "Worn gear" is the armor, offhand and Curios card. The last column says whether the lower Belt tab is there for a worn belt, a belt opened from the hand, and a placed station with a belt worn.

| Screen | Bag | Hotbar | Worn gear | Belt tab: worn / in hand / placed |
| --- | --- | --- | --- | --- |
| Supplies (starter or magnet belt), Workbench | yes | yes | yes | already above / already above / yes |
| Belt (Belt controls) | yes | yes | yes | yes / **no** / not offered |
| Refine, Smelt, Fluids, Engines | yes | yes | yes | yes / **no** / yes |
| Equipment, Components, Channels | yes | yes | yes | yes / **no** / yes |
| Craft grid, Golems | yes | yes | yes | yes / not run / not offered |
| Item sides | yes | yes | yes | placed stations only: yes |
| Golem page | yes | yes | **no** | **no** |
| Orders, Production | **no** | yes | **no** | **no** |
| Reserves | **no** | **no** | **no** | **no** |

| Configuration | E, or use, opens | Result |
| --- | --- | --- |
| No belt; belt only in the offhand | Minecraft's inventory | pass |
| Worn starter belt; worn belt with drawer and magnet | Supplies | pass |
| Worn belt with Project Table; with refinery; with refinery, coordinator and mechanical crafting | Workbench | pass |
| Refinery belt used from the hand | Workbench | pass |
| Refinery belt worn in Creative | Creative item tabs | pass |
| Placed Project Table; placed refinery | Workbench | pass |

## Gestures over a belt cell holding 64

Recorded by `belt_gestures.py`. After every gesture and closing the screen, the bag and belt again held 64 between them (14 of 14).

| Gesture | Workbench, belt above | Engines, lower Belt tab |
| --- | --- | --- |
| Left-click | takes 64 | takes 64 |
| **Right-click** | **takes 32** | **takes 1** |
| **Shift-click** | **sends 64 to the bag or hotbar** | **moves nothing** (dirt; it only feeds the machine) |
| Double-click | takes 64 | takes 64 |
| Number key 9 | 64 to hotbar slot 9 | 64 to hotbar slot 9 |
| Offhand key | 64 to the offhand | 64 to the offhand |
| Drop key | drops 1 | drops 1 |

Existing scenarios on the same build: `belt_store_all` and `project_find_memory` recorded what their descriptions expect, and `belt_store_views` passed 10 of 10. They cover storing with Ctrl+Shift, double-click, a carried stack, page 2, filtered views, Find through Item sides, JEI, reopening, right-click clearing and rejoining. `belt_store_binding` and `belt_store_cases` were not run again.

## Ways a carry can end

Since #542, closing the screen returns the carried stack to the belt ([newer run](../belt-return-542/README.md)). This table shows the build before it.

Recorded by `belt_carry.py` on `b2a900e4`'s code, on the Workbench and on the lower Belt tab of Engines (`carry.json`). Each row starts with 64 dirt in the belt. All but the wheel rows then pick up the 64 before the action. All 18 rows end with 64.

**Correction:** this table used to say what dragging does. McBotty couldn't drag inside a screen then, so `spread` and `ones` in `carry.json` were a press and a release, not drags. That leaves 14 rows that show what they claim. Real drags were [checked later](../belt-drag-553/README.md).

| Action | Result |
| --- | --- |
| Mouse wheel over the cell, with and without Shift, nothing carried | all 64 are in the belt afterwards |
| Click outside the window, left or right | drops all 64, or one |
| Move to another dimension | the stack goes to the bag |
| Take the worn belt away by command | the stack stays with the player |
| Die, with keepInventory on or off | the stack drops where the player died, as in Minecraft |

## Findings by priority

### Defects

| # | Finding | Cause | Impact |
| --- | --- | --- | --- |
| 11 | On **Item sides**, the Workbench's Spread, Balance, Rotate and Empty buttons show through and still work. Reproduced by script: the click moved a log out of the grid (`sides-stray`) | `CraftingGridButtons.updatePlacement()` sets `visible` without checking `showingSides()`. `CraftingGridAction.apply` has no check on the server either | Changes a grid the player can't see. Nothing is lost |
| 12b | After ordering, the **Request page says "Checking…" while the order book is full** (`Q2-after-order`). It needs no full belt, as the blind notes guessed | `WorkshopRequest.explain` returns no steps when the book is full. `WorkshopRequestScreen` reads "no steps" as "still checking" | Looks stuck. The real reason is in red below, cut short |
| 3 | A **skipped upgrade tier** says "Fit a drawer or Project Table first" when both are fitted | `BeltContent.fit` has one message for every refusal | Sends players to a step they have done |
| 13 | At GUI scale 3, "Lv 1" and "1%" touch and read "Lv 11%" | `StationProgress.draw` never checked that both fit the smaller picture | Misread level. Fixed: the percent is left out when it would touch, and the bar and tooltip still show it |

### Controls that can't be rebound

| # | Finding | Cause |
| --- | --- | --- |
| 17 | **Alt-click to the crafting grid** and **Ctrl+Shift-click on a grid square** have no entry in Controls. Their tooltips name fixed keys. Only the storage gesture has one | `ProjectTableScreen.slotClicked` reads `hasAltDown()` and `hasControlDown()` |
| 7 | **G** opens Curios and also tries to engage the Rotor Harness | `EquipmentClient.ENGAGE` defaults to G, as Curios does |

### Inconsistent conventions

| # | Finding | Cause |
| --- | --- | --- |
| 18 | **Right-click takes half on the Workbench, one on the lower Belt tab.** PLAY.md documents half for the drawer | `StationPlayerInventory.clicked` withdraws `button==1?1:64` |
| 19 | **Shift-click on the lower Belt tab does nothing** unless the machine takes the item. On the Workbench it sends the stack to the bag | `StationPlayerInventory.quickMove` offers a belt stack only to the host |
| 10 | "Bank on" is the current state; "Start" and "Pause" are actions | `AdvancedWorksClient` |

### Missing explanations or access

| # | Finding | Status |
| --- | --- | --- |
| 1 | A carried belt doesn't swap with the worn one, and nothing says why | #96 chose to lift the worn belt with an empty cursor only. The silence is the gap |
| 5, 15 | Greyed tabs don't say why: a carried item, or no Workshop Coordinator for Production | Both gates are intended |
| 12 | A full belt refuses items without a message. A request can say "Ready" with no room for the result | No code path reports it |
| 2 | The lower Belt tab has no Find | The guide says so. Not a regression |
| 16 | Golem pages, Orders, Production and Reserves have no Belt tab, nor does a companion's page | Their menus don't include the shared personal section |
| – | A belt opened from the hand can't show its own supplies on Engines or Fluids | The lower tab always means the worn belt, as the guide says |

### Working as designed

- **4, clicks differ by screen:** #128 chose this, and holding Shift over an item lists the gestures. Rows 18 and 19 aren't explained that way.
- **6, Escape drops a carried belt stack when the bag is full:** the usual Minecraft behaviour. See the owner questions.
- **8, the grid sits lower on some tabs:** a layout difference. Not traced.
- **9, Station lands on Refine after Engines:** `StationNavigation` sets it on purpose.
- **14, production output uses cells you empty:** normal for counted storage.
- **Find survives closing the table:** #390 asked for it.

## Follow-ups

| Issue | Findings |
| --- | --- |
| [#533](https://github.com/zekenaulty/Coppermine/issues/533) | 11 |
| [#534](https://github.com/zekenaulty/Coppermine/issues/534) | 1, 3, 5, 12, 12b, 15 |
| [#535](https://github.com/zekenaulty/Coppermine/issues/535) | 7, 17 |
| [#536](https://github.com/zekenaulty/Coppermine/issues/536) | 2, 16, 18, 19 and the belt opened from the hand |

#533, #534 and #535 are fixed. #536 made right-click take half everywhere; the gesture table above shows the build before it ([after](../belt-right-click-536/README.md)). Finding 13 and the cut "From block" label were fixed under #484 (`labels-fixed-scale2`, `labels-fixed-scale3`). Finding 10 waits for owner question 4.

### Reasons for refusals (#534)

`belt_notices.py` ran on `c4b634cd` at GUI scale 2 and passed. The bridge can't read drawn text, so these frames show the wording:

| Frame | Shows |
| --- | --- |
| `N1-production.webp` | The grey Production tab names the part it needs |
| `N2-carrying.webp` | A grey tab says to put the carried item down |
| `N3-swap.webp`, `N4-open.webp` | Clicking the worn belt with another belt, and Shift-clicking it. The belts now swap ([#544](../belt-swap-544/README.md)) |
| `N5-full.webp`, `N6-insert.webp` | Storing into a full belt with the storage key and with + Belt |
| `N7-no-room.webp` | A request whose result has no room in the belt |
| `N8-full-book.webp` | The Request page with a full order book. `Q2-after-order.webp` shows it before the fix |

## Owner questions

1. Should Escape put a carried belt stack back in its belt cell before dropping it?
2. Should a carried belt swap with the worn one, or is a message enough?
3. After Engines, should Station return to the last task used instead of Refine? Decided: yes ([#546](../station-tab-546/README.md)).
4. Should on/off buttons name the state or the action? Decided: the action ([#548](../toggle-labels-548/README.md)).
5. Should right-click take half everywhere, or one everywhere?

## Existing coverage

| Risk | Covered by | Gap |
| --- | --- | --- |
| Loss or duplication while moving belt stock | `StationPlayerInventoryGameTests`, `StationInventoryIntegrationGameTests`, `belt_gestures.py`, `belt_carry.py` | None found; `belt_two_players.py` and both scripts also ran on a server |
| Taking off, swapping or replacing the worn belt | `BeltCursorTransitionGameTests` | No message is expected or tested |
| Which screen E opens | `BeltInventoryKeyGameTests`, `belt_reach.py` | None found |
| Store gestures and rebinding | the four `belt_store_*` scenarios | Rebinding inside Controls was only checked by hand |
| Find | `ProjectTableFindGameTests`, `project_find_memory.py` | Lower Belt tab has no Find to test |
| Item sides | `ProjectTableSidesGameTests` covers clicks, sorting and paging while it is open | **Grid actions while it is open.** `belt_reach.py` now fails on it |
| Requests | `WorkshopRequestGameTests` covers ready, short and refused | **A full order book, and no room for the result** |
| Personal section on each screen | `StationPlayerInventoryGameTests` in part | `belt_reach.py` now records it for every screen it reaches |

The audit added no GameTest, because a test for either defect would have failed. The Item sides fix brings `itemSidesRefusesEveryGridActionUntilTheWorkbenchReturns`. The full order book still needs one with its fix.

## Run it again

About one minute per configuration, and two to three for the gestures. Start at the title screen for `--world`.

```bash
python3 tools/mcbotty/scenarios/belt_reach.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR --world
```

```bash
python3 tools/mcbotty/scenarios/belt_gestures.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR
```

`belt_reach.py` ends in `FAIL 11/12` on this build, because of the Item sides defect. With the #533 fix (commit `ada4fee2`), `placed_table` and `placed_refinery` pass and the buttons come back on the Workbench (`sides-fixed`). The other configurations were not run again. `reach.json` and `gestures.json` hold the recorded runs. The `placed_table` frame of Item sides is `sides-stray`.

## Not tested

Scrollbar clicks, the wheel, the filter panel and resizing the window were [checked later](../belt-panels-484/README.md). So was [networked play with two players](../belt-two-players-484/README.md), without real latency, and [dragging](../belt-drag-553/README.md).

- **JEI's + button:** [checked later](../belt-jei-555/README.md). It works from the Workbench. Engines has no crafting grid, so there is no + there.
- **GUI scale 3 and other window sizes:** the scripts expect scale 2, so scale 3 was only looked at.
- **Pages behind the golem pages:** **Order**, **Pots** and **Buffer** were not opened. The golem pages, Equipment's two views and the companion's page were [checked later](../golem-pages-551/README.md).
- **Magnet belt with a table or refinery on the gestures check:** the gesture run leaves the magnet out, because it picks dropped items back up.
