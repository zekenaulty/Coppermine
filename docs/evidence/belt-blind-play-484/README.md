# Work Belt: blind play notes (#484, first pass)

Notes from playing the Work Belt before reading its source, tests, guide or related issues. Nothing here has been checked against the code. A finding says what a player saw, not why.

- **Build:** `91c562793eaaa1ffc5eef5bcc47d81395c698a5f`, play jar `b5fb55bf7244`. NeoForge 21.1.268.
- **Client:** McBotty in a Linux cloud container, 1280x720, single player. GUI scale 2 and default keys, then GUI scale 3 with the belt storage key moved to Left Alt. Four sittings in one fresh Superflat world. The fourth went back to scale 2. Software renderer, so nothing here is about speed.
- **Not blind:** McBotty's README had already described the Ctrl+Shift storage gesture (#482) and the Project Table's Find (#390). Item names were looked up in the language file to `/give` them. The bridge's widget lists also show hidden buttons.
- **Input:** scripted clicks aimed from screenshots. Hesitation is a tester's judgment, and some misses were the script's own aim; the notes say which. No clips were recorded.

## The question: can I take a part from my belt without leaving the task?

**Yes, on Engines and Fluids**, from the worn belt. Each has an Inventory | Belt switch under the machine. One engine came from the belt and one from the bag, and water and lava went into the tanks, without leaving either tab. A JEI recipe trip came back to the same tab, view and page. At the placed refinery the same switch shows the belt on Workbench and Fluids; no part was installed there.

**Crafting a missing part does mean leaving.** From Engines, JEI's recipe page has no + button. From Workbench it does (`53c`, `54a`). A hand craft from belt stock worked.

## Findings, most disruptive first

Each was seen once unless a count is given. Severity is this tester's opinion.

| # | What happened | Frames |
| --- | --- | --- |
| 1 | **Belts don't swap, and nothing says why.** On the E screen, clicking either belt, Shift-click and a number key did nothing (6 inputs). At a placed refinery, a carried belt doesn't swap with the worn one either. The worn belt comes off there only with an empty cursor. | `20-swap`, `22a`, `24a`, `25a` |
| 2 | **A placed station's Find says "No hits" for an item in the belt shown right below it.** The lower Belt view has no Find of its own, so a deep part means paging. | `46a` |
| 3 | **Refusals name the wrong step.** With a Project Table already fitted, a skipped tier says "Fit a drawer or Project Table first" (4 times). "Fit a Toolmaking Module to this station" means the placed block, but a module used with a belt in the offhand goes to the belt, so the message repeats (4 times). | `14-ref-at-ref`, `17-refinery-fit` |
| 4 | **One click means different things.** On the starter belt's E screen a plain click stores the stack. On the upgraded belt it picks the stack up. Shift-click moves between bag and hotbar there, and feeds the machine on Smelt. Holding Shift over a bag item lists the gestures clearly (`74a`), which softens this; I found that only in the third sitting. | `22a`, `32b`, `41b` |
| 5 | **Tabs grey out while an item is carried, without a reason.** Their tooltips keep the ordinary description. | `44b` |
| 6 | **With a full bag, Escape throws a carried belt stack on the ground**, although its belt cell is empty. The Resonant Magnet brought it back. With the magnet switched off, a second try left the item on the ground. | `43b`, `43c` |
| 7 | **G does two things.** It opens Curios and also tries to engage the Rotor Harness. Both default to G. | `25b` |
| 8 | **The inventory grid moves about 16 GUI pixels between Workbench and Engines.** It caused a wrong-row click. | `41b`, `34c` |
| 9 | **Station forgets the Workbench.** Workbench, Engines, Station lands on Refine. | `41e` |
| 10 | **"Bank on" turned the engines off.** Its label is the current state, while Start/Pause on Fluids is the action. The magnet button reads "Magnet 10m" on or off. | `51c`, `63b` |
| 11 | **Item sides is drawn over Workbench buttons** at its left edge, at GUI scales 2 and 3, and "From block" is cut to "rom block". **The hidden buttons still work:** clicking the visible strip of Empty grid, from Item sides, moved a log from the crafting grid to the drawer. | `60f`, `72c`, `82a`, `83a`, `84a` |
| 12 | **A full belt refuses silently.** Neither the storage gesture nor + Belt says it is full. Refine shows "Overflow !", but Fluids still says "Reservoirs ready". A golem order said "Ready", then sat on "Checking..." until cells were freed; only the Golems page said "Output full". | `61-full`, `63a`, `63d`, `93a`, `93c`, `94a` |
| 13 | **GUI scale 3 hides meaning.** The top tabs shrink to S R F E P, and "Lv 1" runs into "1%" and reads "Lv 11%". | `70a` |
| 14 | **Running production moves your items.** Refinery output took cells just emptied, so stored items came back on page 3. | `58b`, `59c` |
| 15 | **The Production tab stays grey while its page is in use elsewhere.** With a golem fitted, Workbench's "Supplies" title becomes a Request button that opens the Production page. The tab is grey again on leaving, on the belt and at a placed refinery with a golem beside it. Its tooltip gives no reason. | `85p`, `91a`, `91b`, `93d` |
| 16 | **A golem's own page has no Belt switch**, and neither does the companion's. The Golems list and the Request page do. | `87d`, `91c`, `94a` |

## Smaller notes

- The three magnets' tooltips give only a name (`tip-13`).
- The fitted and starter belts look identical.
- The Engines tab installs items named "Water Mill", so searching for "engine" doesn't suggest them.
- Belt cells don't swap with a carried item. It goes to the first free cell (`36a`).
- Start is lit while the panel says "Add lava" (`36a`).
- The magnet filter slots in Belt controls have no label (`47a`).
- Refine's tray labels are dark on dark (`41e`). Item names in Reserves are cut short (`30c`).
- "1 hits" (`41a`).
- Components lists icons without names (`60a`). Channels cuts colour names, so two both read "Light ..." (`60b`).
- Orders shows the hotbar only, with no bag or belt switch (`60d`).

## Worked well

- Fitting messages name the part. Install and Fill light up only when they can work.
- The Inventory | Belt choice carries between tabs.
- Escape with a carried stack puts it in the bag when there is room.
- Rapid transfers: 106 unpaced clicks in 17 seconds while the refinery ran. The nine stacks being moved all ended complete at 8 each (`58a`, `59a`, `59c`). In two of the six rounds only 8 slots came out for 9 clicks. A repeat with production paused explains it: a stored stack fills the first empty cell, so the row's last cell was empty and the ninth click had nothing to take. In that repeat, 103 clicks lost none (`85-1`).
- The belt, tanks, engines and bag survived three restarts.
- Moving the belt storage key works: the old gesture stops storing, the new one stores, the tooltip names the new key, and Controls lists it (`72b`, `74a`, `74b`). Binding it to H inside Controls and pressing Reset there also worked, without a restart (`81a`, `81-newh`).
- The Request page shows the steps and what is in stock before you order (`93a`). The iron sheet arrived once the belt had room (`95b`).
- Smelt's "Turn on the bank in Engines" names the exact fix (`51d`).

## For the owner to judge

- Find text survives closing the belt, so it can reopen showing one item out of about 55 (`41f`). Is that wanted?

## Not covered

- **Pressing JEI's + button:** McBotty couldn't click JEI's own buttons then. [Checked later](../belt-jei-555/README.md): it works.
- **A dedicated server:** needs an accepted `eula.txt`. All timing and conservation results are single player.
- **Screens not used in depth:** Orders, Craft grid, Equipment, Components and Channels were only opened. One Press Golem order was run. The companion was deployed and opened, not put to work; the belt's own Companion entry was never seen.
- Conflicts with other mods' keys. No Controls entry was seen for the Alt-click crafting gesture.
- Fuels other than lava, and clips.
- All of the second pass, including whether any finding is already known or intended.

## Raw notes

Bracketed names are frames. Only the ones cited above are kept in this folder.

- N1 [03] Survival, new world, never fitted a belt: E opens "Work Belt" with 27 cells, tabs Station/Reserves/Fluids/Engines/Production. Unsure if I am wearing a belt. Four tabs look struck through/smudged: disabled labels hard to read.
- N2 [03] Armor column shows full-colour copper helmet/chest/legs/boots although armor bar is empty: looks as if I'm wearing armor. Curios column has outlines except one full-colour satchel.
- N3 [03] "Belt above" next to Inventory; "Import" enabled with empty slot, "Transfer" disabled; difference not evident.
- N4 [03] "Armor" heading is clipped by the panel edge.
- N1/N2 corrected by hovering [04,05]: the armor and belt are real starter gear. What misled me: nothing says "worn", and I had been given gear silently. Not a defect claim.
- N5 [05] Belt tooltip: "...crouch-use fittings on a Project Table or refinery" - found how to upgrade by hovering the worn belt.
- N6 [06,07] Import is a mode switch ("Click to switch") that looks like an action button; Transfer below is the action. Tooltip needed to tell them apart.
- N7 [tip-13..15] Belt Magnet, Focused, Resonant: tooltip is the name only. No effect, range or how to fit, and nothing distinguishes the three tiers.
- N8 [tip-11] Work Belt tooltip names "fittings" but not which items count as fittings.
- N9 [fit-1..6] Fitting works by crouch-use with clear "Fitted X to your Work Belt". But the refusal for a Resonant Magnet / Industrial Matrix is "Fit a drawer or Project Table first. Check upgrade order..." when a Project Table (and later a drawer) IS fitted. It names a step already done, not the missing lower tier. Had to guess tier order.
- N10 [fit-2] Advanced Refinery with a belt in offhand: "Fit a Toolmaking Module to this station before installing refinery equipment." Is "this station" the belt or the table I'm clicking? Unclear.
- N11 [14-17] "Fit a Toolmaking Module to this station" meant the PLACED station, not the belt. With the belt in my offhand, the module I had went to the belt, so the message repeated at both blocks. I only got past it by emptying my offhand. Fitting the module to the station itself gave no message. 3 failed tries, biggest snag so far.
- N12 [19-22b] SWAP GEAR: with my upgraded belt in the hotbar and the starter belt worn, E screen: left-click either belt, click worn slot, Shift-click, number key 5 over the worn slot - nothing moves, no sound seen, no message. 6 inputs, 0 effect. Control: same click on a matrix stack works.
- N13 [22a] In the E screen a plain LEFT-CLICK sends the stack to belt storage instead of picking it up. Not what E does in vanilla. "Left: stack / Right: one" under Crafting is the only hint, and I read it as being about crafting.
- N14 [23a-25a] Placed refinery screen: click DOES pick up. Carried belt onto worn belt slot: refused, no message. Worn belt comes off with an empty cursor, so a swap = take off, stow, pick up, place (4 clicks) and only at a station or Curios' screen, not from E.
- N15 [23a] While anything is on the cursor all other tabs, Refine/Smelt/More, Find, Import turn grey. No explanation seen yet.
- N16 [25b] G opened Curios AND showed "Equip a charged, repaired Rotor Harness before engaging." Curios open and harness engage both default to G.
- N17 [25a] The upgraded and starter belts have identical icons; only hovering tells them apart.
- N18 [30a-31d] Engines and Fluids show Inventory | Belt under the machine panel: I expected to reach belt parts from there. Good first impression.
- N19 [31a] Terms: tab "Engines", panel "Engine bank", tooltip "matching sealed mill", item "Advanced Compact Water Mill". Searching for "engine" in creative/JEI would not find it.
- N20 [30b] Fluids: "Shared pool - hover for stored..." and "Tanks 0/32 - 0/5,000 ..." are cut off with ellipses at 1280x720 GUI 2.
- N21 [30c] Reserves hides the player inventory altogether; item names cut to ~12 letters ("Industrial Sto", "Crystalline St").
- N22 [30d] More... replaces the list with Equipment/Components/Channels and "< Tasks" to go back: 2 levels for Equipment.
- N23 [32a-b] Storing into the belt. Starter belt: plain click stores. Upgraded belt workbench: Shift-click just moved the engine bag->hotbar, not into Supplies directly above. Expected Shift-click to store, as in a chest. (I know from the README that Ctrl+Shift stores; nothing on screen told me so far.)
- N24 [32b vs 33a] The inventory grid is ~16 GUI px higher on Engines than on Workbench. Reusing the same position clicked the wrong row: a real misclick on my part.
- N25 [34a-c] ENGINE TASK PASS: took a mill from the belt and one from the bag, installed both, never left Engines. 3 clicks from belt (Belt, item, Install), 2-3 from bag. Install says "Load 0 / 12,288 SU" at once. Good.
- N26 [34a] Install only lights up while I carry a mill; other tabs grey out while carrying.
- N27 [35a-36a] TANK TASK: water from the bag OK, empty bucket stays on the cursor. Clicking the belt's lava bucket while holding the empty one did not swap; the empty bucket went to the first free belt cell and I still held nothing, so Fill stayed grey. One wasted Fill click. Worked on the second try.
- N28 [36a] "Start" is lit although the panel says "Add lava" in red.
- N29 [37a] Hit Drain instead of Fill (my aim); no harm: it is greyed when it can't work.
- N30 [38a-b] Closing and reopening with E returns to Station > Workbench and to the Inventory view, not to the tab/Belt view I left.
- N31 [39a] Second empty bucket sent with + Belt stacked with the first. Good.
- N32 [39b-c] JEI TRIP PASS: U on iron from Engines, Escape: back on Engines, still on Belt, same page.
- N33 [40b-c] Pages by button work and Find opens on the page I was on. Tooltip tells me I can scroll.
- N34 [41a] Find "blaze": "1 hits". Right-click took half (4 of 8). Good.
- N35 [41b] Carrying: every tab, Find x stays, Sort, Import, Station list grey. No text says "put the item down first".
- N36 [41d] JEI trip keeps the Find text and results.
- N37 [41e] Workbench > Engines > Station lands on REFINE, not the Workbench I left. Unexpected, one extra click.
- N38 [41f] Find text survives closing with E and reopening: belt opens showing 1 item of ~55. The black box is the only clue. Handy or alarming, owner's call.
- N39 [41e] Refine: seven slot labels above the trays are dark on dark, unreadable.
- N40 [42a-b] Escape with a stack on the cursor: it goes to the bag, not back to the belt cell it came from. Fine.
- N41 [43a] Bag completely full: Shift-click on a belt item does nothing, no message.
- N42 [43b-c] Bag full, belt stack on cursor, Escape: thrown on the ground though its belt cell was empty. My resonant magnet returned it to the belt [44a], so nothing lost here. Without a magnet it would lie there. Not tried without one.
- N43 [44b-d] Hovering tabs greyed by a carried item shows their normal description, never the reason they are off.
- N44 [45b-c] Placed refinery: Inventory | Belt works on Workbench and Fluids too.
- N45 [46a] Placed refinery Workbench, Belt view below, Find "blaze": "No hits", though the belt holds 4 blaze rods (41f).
- N46 [47a-b] Belt controls: dark panel of yellow crosses, no caption. Worked out from "All items" / "Allow list" that these are the magnet's filter slots.

**Second sitting** (same world after a client restart)

- N47 [51a] After quitting and relaunching: belt, bag, tanks and engines all as left.
- N48 [51b-c] Clicked "Bank on" to switch the engines on: it switched them OFF. The label is the current state. Fluids' Start/Pause label is the action. Same-looking buttons, opposite meaning.
- N49 [51d] Smelt says "Turn on the bank in Engines": clear, named the tab to go to. Good.
- N50 [52a] Second click on the button: engines drive at +128 RPM, Load 7,936 / 12,288 SU. Readable.
- N51 [52b] Smelt: Shift-click fed the stack into Input (third meaning for Shift-click: bag<->hotbar on Workbench, machine here). 64 raw iron were done before my first frame, ~1 s. Note says "Inputs join the next kiln batch" even when idle.
- N52 [53a-b] With the cursor in Find, U over an item did not open its uses. Clicking out of Find first is needed. Reasonable for typing, but there is no visible cue beyond the caret.
- N53 [53c] From Engines the JEI page has only bookmark buttons, no "+". From Workbench [41c] the same kind of page has "+". So a missing part can be looked up from Engines but not crafted: Escape, Station, Workbench, look it up again.
- N54 [53d] Once started, the refinery adds gravel to my belt by itself (8 -> 44). Expected from "Line: Gravel crush", but nothing on Fluids or Engines said output goes into the belt.
- N55 [54a] JEI "+" is lit for recipes whose parts are only in the belt. BLOCKED BY TOOL: McBotty cannot press JEI's buttons (documented limit), so the actual transfer is untested.
- N56 [56a-b] Hand craft from belt stock: Alt+right-click put one rod in the grid, took the powder. Pass. The Alt hint only shows at some times (seen on the Project Table tooltip, not on the refinery's).
- N57 [58a-59c] RAPID: 6 rounds, 106 unpaced clicks in 17 s while the refinery ran. Nothing left behind in the bag. (Written as "every click registered" at first; two rounds gave 8 slots for 9 clicks, so that is not shown.) Outputs claimed the cells I had just emptied, so my items came back on page 3: clicking the same cell again would have taken raw metal instead.
- N58 [60a] Components: a dark list with four icons and no names, counts or states. "Pick up or Shift-click a compon..." is cut off.
- N59 [60b] Channels: colour names cut ("Mage...", "Light ..." twice, so light blue and light gray read the same); "Pause: block reds..." cut.
- N60 [60c] Kiln bay had 2 raw items left from the refinery's own work. Clear enough.
- N61 [60d] Orders: no bag and no Inventory | Belt switch, hotbar only. A white sort button sits on the last hotbar slot.
- N62 [60e-f] Item sides exists only at the placed station (More). Buttons from the Workbench show through at its left edge, over the "E" and up-arrow tiles and "To block"; "From block" is cut to "rom block". Tile text is very faint.
- N63 [61-full] BELT FULL (81 kinds): storing an 82nd kind leaves it in the bag with no message, no "belt full" and no count of used cells anywhere on the Workbench.
- N64 [63a] BELT FULL: + Belt with a carried stack leaves it on the cursor, no message. The button still looks usable.
- N65 [63b] Magnet switched off still reads "Magnet 10m"; only the green highlight goes. Another button whose text doesn't say its state.
- N66 [63d] Refinery running into a full belt: Refine shows "Overflow !". Good flag, but only on Refine; Fluids said "Reservoirs ready" and Pause was lit as if all was well.
- N67 [64z] Magnet OFF, bag full, belt item on cursor, Escape: on the ground, still there 3 s later. First try was void (a hotbar slot was free, the item went there). Confirms N42 without a magnet's rescue.

**Third sitting:** relaunched at GUI scale 3, "Belt storage" key set to Left Alt in options.txt

- N68 [70a] Scale 3: top tabs become single letters S R F E P. I only know what they mean because I saw scale 2.
- N69 [70a] Scale 3: "Lv 1" and "1%" collide on the station picture and read "Lv 11%".
- N70 [71a] Old gesture after the remap: Ctrl+Shift-click only moved dirt hotbar -> bag. Correct, no store.
- N71 [72b] Alt+Shift-click stored it: belt dirt 8 -> 40. (First try clicked an empty slot, my mistake.)
- N72 [72a, 74a] CORRECTS N23: hovering a bag item says "Hold Shift for shortcuts", and Shift lists every gesture, naming the remapped key. I had not hovered a bag item before. The help is good; it needs finding.
- N73 [74b] Controls > Key Binds lists "Belt storage (hold with Shift, then click)" with Reset. Searching "belt" finds only that. No entry seen for the Alt-click crafting-grid gesture. With storage on Alt, both gestures share Alt.
- N74 [72c] Item sides at scale 3 has the same show-through and "rom block".

**Fourth sitting:** GUI scale 2 again, same world

- N75 [80b, 81a] In Controls, bound Belt storage to H. Saved at once. Alt+Shift-click then only moved sand hotbar -> bag; H+Shift-click stored it. Tooltip said "H+Shift-click" [81-newh]. Reset put Left Control back and Ctrl+Shift-click stored again.
- N76 [82a-82e] Put one log in the placed refinery's grid, opened Item sides, clicked the arrow I could see at the left edge. It hit "To block" instead and turned that on. Two tooltips drew on top of each other when hovering the edge.
- N77 [83a, 84a] One pixel strip further left: tooltip "Return grid ingredients to the drawer". Clicked. Back on Workbench the grid was empty and the log was in the drawer.
- N78 [85-0 to 85z] Rapid test, production paused: 9 out, then 8, 8, 8, 8, 8. The frame before each round shows the ninth cell empty. No lost clicks.
- N79 [85p] Production tooltip: "Manage stock targets and orders for this station's crew."
- N80 [87b, 88e] Press Golem fitted in the belt, engines on, belt started: golem "Ready", Production still grey.
- N81 [88a] `<` and `>` on the golem page did nothing with no output chosen.
- N82 [89a, 90a] Press Golem placed beside the refinery names it as its workshop. The refinery's Production tab is still grey.
- N83 [91a, 91b] "Supplies" is now "Request"; it opens Production.
- N84 [92a, 92d] Picking up copper greyed every tab and Request's own buttons. Clicking the round slot with it chose copper: "No attached golem can ru..." (cut off).
- N85 [93a-94b] Iron sheet: "Ready", ordered, "Checking..." for 8 s and more. Golems: "Output full - fit a drawer..." (cut off). Orders: "Iron Sheet 1 left".
- N86 [95a, 95b] Took three stacks out of the belt; the order finished within 4 s and the sheet was in the belt.
- N87 [95e] Took the golem out: Request went back to "Supplies". So the fitted golem, not the companion, brings the button.
- N88 [91c] Companion page: no Belt switch.
