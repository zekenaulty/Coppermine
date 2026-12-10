# Requesting a pinned recipe through a Project Table face

## Transfers in an actual server

Four [NeoForge GameTests](../../demo/src/testmod/java/dev/mycraft/copperline/TableExtractionTransportGameTests.java) ran vanilla hoppers and a Create 6.0.10 brass funnel against the table on Minecraft 1.21.1 and NeoForge 21.1.268. Each table had an empty physical grid, a pinned oak-log-to-four-planks recipe, two logs on its second drawer page, and eleven iron nuggets in its first drawer. Tests inspected real stock, the result held by the table and the destination after each transfer.

| Transport or request | Observed behavior |
|---|---|
| External preview | Twelve rounds of simulated requests for one plank and for a full stack gave previews of one and four. Mutating the returned previews had no effect. Both logs remained and there were no prepaid planks. |
| Full or incompatible hopper below the output | No craft occurred with five full slots, or with one slot that could accept only more cobblestone. Giving the hopper space for one matching plank spent one log, delivered one plank and left three real planks in the table. Making room for those three delivered them without spending the second log. |
| Filtered brass funnel into a depot | Filtering for raw iron nuggets yielded nothing. Asking for exactly eight planks also yielded nothing. An incompatible full depot stopped an exact request for two. Once the depot was emptied, it received two planks, one log was spent and two prepaid planks remained. |
| Hoppers pushing against the sides | Attached hoppers kept their diamonds and amethyst shards while their destination faces were Crafted Output and Off. Switching those faces to Storage and Input let the same hoppers deliver all six items. |
| Hoppers pulling drawer stock | Neither Input nor Off allowed a hopper below the table to take items. Restoring the original all-Storage settings let that hopper take the actual iron nuggets without crafting anything. |

**Transfer limit.** A fresh request offers at most one recipe batch. For a four-plank recipe, set a brass funnel to *up to* eight or *exactly* four to move a full batch. *Exactly eight* waits even when there are enough logs for two crafts. An outstanding paid balance is available for later pulls, including after unpinning.

## Why both hopper directions were tested

In NeoForge 21.1.268, a hopper looking above itself calls `VanillaInventoryCodeHooks.extractHook`. The hook probes one item and checks its destination slots before asking the capability for a real extraction. When a capability exists, refusal ends the pull. A hopper pushing into a block takes a different path. If its capability insertion fails, `HopperBlockEntity.ejectItems` can retry through the vanilla container API. The table's sided container also refuses insertions on Off and Crafted Output.

Create's belt funnel checks the depot, its filter and its requested quantity. Its item helper reads the visible stack, simulates the amount, and commits only after the checks allow it. These results cover the tested hopper and brass funnel on the pinned versions. They do not establish the behavior of every third-party transport.

[Read the focused server result](table-extraction-server-receipt.txt).

## Connected survival check

A commands-off survival client loaded Copperline 0.12.0, SHA-256 `9c6121e500a8690ea95bc3ea88ce4c7907cddff6961af8511fb49d31892aa484`. In a disposable save, the player opened drawer page two, configured the bottom face to Output in the Sides screen and returned to the same page. A real hopper accepted the last plank that fit its stack of 63. The open table displayed **Take 3**.

After the player unpinned the recipe, the ordinary result slot became empty. The three committed planks remained available. Clicking **Take 3** and depositing the cursor stack in the player's inventory recovered all three. One unspent oak log still occupied the drawer and the table held no more crafted output.

![The unpinned table offering the three real planks left after one hopper pull](project-table-take-output.png)

[Bottom face set to Crafted Output](project-table-output-face.png) · [Connected client observations](table-extraction-client-receipt.txt)
