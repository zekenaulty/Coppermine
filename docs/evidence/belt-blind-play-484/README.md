# Work Belt: blind play notes (#484, first pass)

Notes from playing the Work Belt before reading its source, tests, guide or related issues. Nothing here has been checked against the code. A finding says what a player saw, not why.

- **Build:** `91c562793eaaa1ffc5eef5bcc47d81395c698a5f`, play jar `b5fb55bf7244`. NeoForge 21.1.268.
- **Client:** McBotty in a Linux cloud container, 1280x720, GUI scale 2, default key bindings, single player, fresh Superflat world. Software renderer, so nothing here is about speed.
- **Not blind:** McBotty's README had already described the Ctrl+Shift storage gesture (#482) and the Project Table's Find (#390). Item names were looked up in the language file to `/give` them. The bridge's widget lists also show hidden buttons.
- **Input:** scripted clicks aimed from screenshots. Hesitation is a tester's judgment, and some misses were the script's own aim; the notes say which. No clips were recorded.

## The question: can I take a part from my belt without leaving the task?

**Yes, on Engines and Fluids**, from the worn belt. Each has an Inventory | Belt switch under the machine. One engine came from the belt and one from the bag, and water and lava went into the tanks, without leaving either tab. A JEI recipe trip came back to the same tab, view and page. At the placed refinery the same switch shows the belt on Workbench and Fluids; no part was installed there.

## Findings, most disruptive first

Each was seen once unless a count is given. Severity is this tester's opinion.

| # | What happened | Frames |
| --- | --- | --- |
| 1 | **Belts don't swap, and nothing says why.** On the E screen, clicking either belt, Shift-click and a number key did nothing (6 inputs). At a placed refinery, a carried belt doesn't swap with the worn one either. The worn belt comes off there only with an empty cursor. | `20-swap`, `22a`, `24a`, `25a` |
| 2 | **A placed station's Find says "No hits" for an item in the belt shown right below it.** The lower Belt view has no Find of its own, so a deep part means paging. | `46a` |
| 3 | **Refusals name the wrong step.** With a Project Table already fitted, a skipped tier says "Fit a drawer or Project Table first" (4 times). "Fit a Toolmaking Module to this station" means the placed block, but a module used with a belt in the offhand goes to the belt, so the message repeats (4 times). | `14-ref-at-ref`, `17-refinery-fit` |
| 4 | **One click means different things.** On the starter belt's E screen a plain click stores the stack. On the upgraded belt it picks the stack up, and Shift-click only moves it between bag and hotbar. | `22a`, `32b`, `41b` |
| 5 | **Tabs grey out while an item is carried, without a reason.** Their tooltips keep the ordinary description. | `44b` |
| 6 | **With a full bag, Escape throws a carried belt stack on the ground**, although its belt cell is empty. The Resonant Magnet brought it back here. A belt without a magnet was not tried. | `43b`, `43c` |
| 7 | **G does two things.** It opens Curios and also tries to engage the Rotor Harness. Both default to G. | `25b` |
| 8 | **The inventory grid moves about 16 GUI pixels between Workbench and Engines.** It caused a wrong-row click. | `41b`, `34c` |
| 9 | **Station forgets the Workbench.** Workbench, Engines, Station lands on Refine. | `41e` |

## Smaller notes

- The three magnets' tooltips give only a name (`tip-13`).
- The fitted and starter belts look identical.
- The Engines tab installs items named "Water Mill", so searching for "engine" doesn't suggest them.
- Belt cells don't swap with a carried item. It goes to the first free cell (`36a`).
- Start is lit while the panel says "Add lava" (`36a`).
- The magnet filter slots in Belt controls have no label (`47a`).
- Refine's tray labels are dark on dark (`41e`). Item names in Reserves are cut short (`30c`).
- "1 hits" (`41a`).

## Worked well

- Fitting messages name the part. Install and Fill light up only when they can work.
- The Inventory | Belt choice carries between tabs.
- Escape with a carried stack puts it in the bag when there is room.

## For the owner to judge

- Find text survives closing the belt, so it can reopen showing one item out of about 55 (`41f`). Is that wanted?

## Not tried

- Crafting the missing component, configuring fuel, and running the engines.
- Item sides, Components, Channels, Orders, Kiln bay, Production and Companion. Golems, Smelt, Craft grid and Equipment were only opened.
- A full belt, GUI scale 3, remapped keys, reconnecting, rapid transfers and a dedicated server. The server needs an accepted `eula.txt`.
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
