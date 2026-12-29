# Finding the two jobs from Orders

[Baseline direct trial](https://github.com/zekenaulty/Coppermine/issues/818#issuecomment-8201196388) · [One screen change](https://github.com/zekenaulty/Coppermine/compare/0ad294535972a4fe7875c578396b681acbd87631...bdb9c7e5331b241c467d10743d641a371cb928a9) · [Approval](https://github.com/zekenaulty/Coppermine/issues/810#issuecomment-8201517575)

**Operator notes. Keep these and the branch out of the player brief.** The earlier reader tried Reserves, read the order and eventually found Trip on input 15. Test whether a question beside the order helps a new reader associate Trip with priority. It cannot change what someone does before first seeing Orders.

Dispatch, informed, disposable McBotty singleplayer, Survival, English 1280 × 720 at GUI scale 2. Source `bdb9c7e5331b241c467d10743d641a371cb928a9`, offline Java 21 jar SHA-256 `e2bb1a1f7dfab31a6502a32e2afd28a734921b7aace5fea47ed97dbc92ef9029`. Its base has the same game as the earlier direct test at d9e0bda7. No #825 changes.

## What the row knows

A placed Project Table already sends its order list, crew count and Trip availability. The cue requires an unpaused Keep order for Stone Bricks, at least two attached workers and room for the full label. It adds no query, packet, interaction or stored state. Only opening Trip checks the destinations. Two workers can be doing unrelated work, and the order can outlive its jobs. That makes this a general question, never a report of a conflict or permission to intervene.

The [first attempt](initial.png) at `3a4c97e84e2bf1a9580997a3a36427e55a30f421` did not fit beside the normal count. The row kept the name and count and dropped the prompt. The revision puts “Who first? Trip” on the left. The existing tooltip can cover the right side. The label change also affects automation that looks up a row by its old text prefix.

## Reproduce the assisted check

1. Use the [K2 barrel and lamp setup](../trip-818/README.md#how-to-replay). Keep the owner near the printed plan. Empty the barrel and open the four holes. Assign the builder, resume Keep 68, release the brake and withhold stone. These are controlled setup steps. The original direct trial used a second table as receiver.
2. Open Production. Read the [unselected order](orders.png) and [hover the same part of the row](hover.png) as the earlier reader. The cue remains visible under that hover. Move off to read the whole row. [Selecting it](selected.png) still edits the order. [Pause](paused.png) removes the cue and [Resume](resumed.png) restores it.
3. Open [Trip](trip.png), [queue once](queued.png), [undo](undone.png) and queue again before supplying stone. Close the screen. Give four stone twice with a settling interval between. Read the actual drawer, courier, barrel, lamp and four cells at each stop.

| Settled observation | Home | Port | Gaps | Lamp | Spring DU |
| --- | ---: | ---: | ---: | --- | ---: |
| Queued again | 64 | 0 | 4 | Dark | 22,398 |
| First four | 64 | 4 | 4 | Lit | 22,220 |
| Second four | 64 | 4 | 0 | Lit | 22,220 |

The courier was docked with repeating delivery off at each reading. [Both destinations](cue-next.png) show the lit lamp and filled path. The [running order](after.png) still displays the question after both jobs finish. [Opening Trip](settled.png) then shows four here, no comparison available and a Keep deficit of four. This is a real limitation for a player returning to a settled shop. Avoid treating the cue as a signal to resupply or as proof of two competing jobs.

The setup, supply, camera positions, inventory probes and spectator overview were assisted. Explicit input release and close succeeded. The bridge warned on shutdown after save and the client exited 0.

## What to measure independently

Retain the original operator protocol, including the second table, ordinary opening view, unchanged player sheet and sealed predictions. A fresh reader drives all inputs. Count the first intervention, first view of Orders, first visible cue, first Trip input and intervening detours using the same input convention as before. Record spontaneous explanations and mistakes, particularly clicking the order expecting to change priority. Check the prediction before each supply and both physical destinations. A shorter route alone cannot show why someone found the control.

This run establishes what the screen displayed and how controls behaved in the assisted setup. It cannot establish unprompted discovery, other font widths, multiplayer behavior or a human learning effect. Keep this experiment off #825.
