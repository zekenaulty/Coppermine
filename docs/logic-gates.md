# Configurable logic gates

Proposal for #186. Apply the [shared logic rules](station-logic.md) for server authority, pin conflicts, loaded ticks, persistence and queue admission. The same item works on a block face or in Project Table Equipment. The refinery inherits the table controls. Names and dye colors identify each pin. Face directions below are local to the front of the block. All recipes and defaults are provisional.

## One part for interlocks

Example: allow a press only while a worker is ready and the output drawer has room. Keep vanilla comparators for measuring stock. Feed their levels into one configurable part instead of crafting a separate item for each truth table.

Bind A at the back to white, B on the left to yellow and C on the right to blue. Drive Result through the front on lime. Initially enable A and B in AND mode. Each enabled pin has a 1–15 threshold (default 1) and an invert checkbox. First compare the level with the threshold using greater than or equal, then invert if requested. Omit disabled pins completely. Require two or three enabled inputs except for NOT, which uses A alone. Reject any Result color used by an enabled input.

| Mode | Result is high when |
| --- | --- |
| AND / NAND | All enabled inputs are true / at least one is false |
| OR / NOR | At least one is true / all are false |
| XOR / XNOR | An odd / even number are true |
| NOT | A is false |

Persist only mode, active pins, thresholds, inversion and bindings. Recompute from the restored snapshot. Do not publish while a required source is unloaded, even for NOT. A loaded unpowered face is a valid zero. Only changed output levels notify neighbors. Recompute once after an atomic settings edit, with no intermediate outputs or order on initial attach.

## Build and read

One comparator, two redstone torches, a copper sheet and three red alloy wires yield one part at a Project Table. Etch the selected operator on a dark ceramic tile. Small input dots and a larger result bar show the live truth values. Equipment shows raw level, threshold, inversion, and a miniature truth table with the active row highlighted. Preview pending edits separately from the live output.

## Acceptance

* For A/B in order 00, 01, 10, 11 verify AND 0001, OR 0111, XOR 0110 and bitwise complements for their inverted modes. NOT maps 0 to 1 and 1 to 0.
* With C enabled, XOR of 111 is true and 110 is false. Disable C while high and verify it no longer counts.
* At threshold 8 verify levels 7, 8 and 15 produce false, true and true before pin inversion. Changing 8 to 15 must not send another high event.
* Reject empty masks, direct self-binding and a two-part local inversion cycle. Restore a saved NOT with an unavailable source and confirm no spurious high.
