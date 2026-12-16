# Set/reset latch

Proposal for #185. Apply the [shared logic rules](station-logic.md) for server authority, pin conflicts, loaded ticks, persistence and queue admission. The same item works on a block face or in Project Table Equipment. The refinery inherits the table controls. Names and dye colors identify each pin. Face directions below are local to the front of the block. All recipes and defaults are provisional.

## Remember a run request

Use the latch to keep a loading line running between a low-stock event and a full-bin event. Start from Create's Powered Latch. Leave single-input toggling to the Powered Toggle Latch. The station part adds independent color bindings and a visible reset priority.

| Pin | Local face | Default color |
| --- | --- | --- |
| Set | Left | White |
| Reset | Right | Red |
| Running | Front | Lime |

Treat Set and Reset as levels. On a changed snapshot compute the following once. There is no repeating schedule.

| Set | Reset | Next stored bit |
| --- | --- | --- |
| Low | Low | Keep previous |
| High | Low | On |
| Low | High | Off |
| High | High | Off |

Running follows the bit. A held Set turns Running on when Reset is released. This is intentional. To require a fresh command use a Pulse Former before Set. A bound queue receives one request on a real off-to-on transition, never a request on attach or a high held across reload.

## Build and read

Combine one Powered Latch, two red alloy wires and a copper sheet at the Project Table. Show a two-position brass lever and a raised dot at the active end. Equipment displays the two input lamps, stored bit, reset priority and a guarded Clear button. Clear acts as Reset for one evaluation. Warn when Set remains high. Reset must be configured before enabling a remote run binding.

Save the bit and bindings with the item during packing. On attach resolve live Reset before publishing the saved bit. Removing the module withdraws its output immediately. The part remembers its bit even while unpowered. Unbinding the output disconnects the destination without clearing memory.

## Acceptance traces

* From Off, sample Set/Reset pairs 10, 00, 11, 10, 01. Expect Running 15, 15, 0, 15, 0 and exactly two rising events.
* Pack On, reload, and reinstall with both inputs low. Restore On with no duplicate order. Repeat with Reset high and verify there is no one-tick On flash.
* Reject Running bound to Set. Verify an external loop cannot recursively evaluate the latch within one tick.
* Rotate the placed block. Left and right move with its front. Color assignments and stored state remain unchanged.
