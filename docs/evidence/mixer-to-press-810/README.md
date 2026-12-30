# One Order Ledger through two Tier III workshops

[GameTest](java/dev/zythis/coppermine/MixerToPress810.java) · [transition trace](run.txt) · [press setup](../../workshop-tiers.md#make-an-order-ledger-from-the-collection-barrel)

Evidence for #810 on #852 `4b857d1e183746c83ae0703d9f6178670c467830`. In a fresh disposable checkout of this evidence revision with JDK 21, pinned mod cache and offline Gradle dependencies, run `python3 -B docs/evidence/mixer-to-press-810/replay.py` from the root. The [runner](replay.py) creates a unique scratch directory and writes run.log. Its [init script](probe.gradle) adds this source for one GameTest only, bypassing quest compilation. Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10. One required pass and clean shutdown. The excerpt retains test transitions and completion. Fresh properties and an offline public-key lookup produced startup diagnostics.

## Rebuild the route

Use (right, height, depth) from the press corner looking in. Put the mixer corner at (0,0,9), facing the same way. Keep both wheel drives. Clear all trial items. The output Precision Funnels at (1,1,10) and (1,1,1) select Brass Ingot and Brass Sheet respectively. Both inputs unfiltered. First match ×1, Always, no cap.

From the right 2 aisle place four Coppermine Conduits at right 1, height 1, depths 5–8. On the Items map select the adjacent barrel at each end. At depth 8 use From block toward the mixer collection at 9. At 5 use To block toward press supply at 4. Both White. No other ports needed. Keep the table at (−1,1,−1), worker (0,1,−1), Advanced Compact Water Mill above table, Vertical Gearbox above worker, speed 64 RPM.

A captured Blaze Burner fits at (1,0,11). For access, walk along right −2. Step left at depth 8, descend one block per row to depth 11, then turn right under the floor with two clear blocks overhead. Feed one charcoal from below. For supply, keep going along right −2 to depth 13, turn right to (0,1,13) and open the barrel next to you.

## Observed run

| Tick | Observed state |
| --- | --- |
| 65, 125 | Both automatic plan checks passed before changing Copper Sheet. Mixer 32, press 8 and worker −64 RPM. Only press collection in reach. Machines and barrels empty. One Book, Precision Mechanism and Electron Tube in drawer. One personal Craft 1. |
| 125, 130, 138 | Shift-clicked one copper and one zinc ingot into mixer supply. Copper then zinc in the Basin. |
| 197, 280 | Both waited for 60 samples at Smouldering. One charcoal consumed, Kindled. Running mixer produced two Brass Ingots. |
| 282, 290, 294 | Mixer collection held one then two. Both moved to press supply. Conduit whole-tick reading at 295 showed two offered, two accepted, zero elsewhere. |
| 298, 306, 427, 434 | One on Depot, second waited in press inlet. First became a sheet then entered collection as the second ingot reached the Depot. |
| 446, 670, 674, 686 | One direct pickup from (1,1,0). First sheet and three other ingredients waited. Second sheet on Depot, in collection, then picked up at that same barrel. |
| 687, 719, 839 | Single debit into pending work. One ledger in drawer, still one after 120 ticks. No spare stock, active order, drops or pending units. Restored Copper Sheet and rechecked both trial lines. |

## Scope

Staged plan samples on separate 9×9 lots, terrain, captured burner, installer parts and tool, viewer positions, drawer inputs and personal order. Server-side clicks and menus exercised power, access, ports, supply and fuel. The outlet ghost payload used a synchronous test context. No client, walking trial, construction playthrough, bonus, ticket, hand transfer of intermediate goods or gameplay edits. The ordering player began empty and received only the two metals and later the fuel.

Each tick accounts for both metals up to conversion, then two units across the line including spent sheets. It checks power, reach, contents, drops and actual pickup item, source block and position. The mixer buffers and press outlet read zero between ticks. The press inlet held one. Same-tick movements can escape individual samples. Running-with-raw counts include return strokes. Compare the counts and sequence. Timing varies with the machine cycle.
