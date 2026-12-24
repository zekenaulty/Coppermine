# #392 and #379: storage upgrades and compressed fuel across a server restart

`tools/mcbotty/scenarios/server_storage.py`, run by McBotty on a disposable, loopback, dedicated server with a 2G heap and a separate client, both built from main at `b50563fc`, in a cloud container. A survival player who wasn't an operator used every kit by hand, holding two each time. The server's console built the scene and read the results.

| Check | Result |
| --- | --- |
| A named Copper chest takes an Iron kit | One kit spent. The name, facing, an enchanted and damaged "Keepsake" sword, a potion, 64 cobblestone and the 7 diamonds in the last slot are unchanged |
| The Iron kit again, on that Iron chest | Refused. Both kits kept, nothing changed |
| A Copper barrel in a running hopper line takes an Iron kit | One kit spent. All 256 cobblestone are still in the line, and it went on delivering (4 arrived by the upgrade, 24 eight seconds later) |
| A Gold chest with 81 full slots takes a Diamond kit | One kit spent. All 5,184 cobblestone are still there |
| A vanilla double chest | Refuses a Copper kit. Both kits kept, contents unchanged |
| **Server restart** | Every container holds what it held |
| Idle furnace with a compressed fuel reserve | 8 charcoal before and after the restart |
| Furnace stopped mid-burn | 1,445 ticks and 7 charcoal before the stop, 1,151 and 7 when read after rejoining. The 294 ticks are ordinary burning before the stop and after the start |
| Cobblestone in the idle furnace after the restart | It lights from the reserve, which falls to 7 |
| Break the named chest with an axe | The chest and every stack are picked up exactly once, components included |
| Break the furnace | 7 charcoal come back, its whole reserve |

[frames.webp](frames.webp): the chest just upgraded, the refused second kit, the refused double chest, the chest opened after the restart, and everything picked up. [report.json](report.json) has every reading. No server log has an `OutOfMemoryError` or a "Can't keep up" warning.

A first run had two failures, both mistakes in the scenario: vanilla's `container.N` commands stop at slot 53, and a stray space broke the furnace read. This is the complete rerun after fixing them.

**Not covered:** compressed stock made by a companion (#379), a locked container, crafting the kits, and an upgrade to or from the tiers not listed here. GameTests cover the tiers.
