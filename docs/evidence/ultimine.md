# FTB Ultimine

## Survival quarry check

The fixture used Minecraft 1.21.1 and NeoForge 21.1.268 in a fresh disposable save. The actual game client loaded Copperline 0.9.1, Inventory Tweaks ReFoxed and FTB Ultimine. No user profile, keybindings, save or running game window was changed.

| Installed JAR | SHA-256 |
|---|---|
| Copperline 0.9.1 | `441F9F9D7689B303765801B125DFDF80217D93751CC74A1A8B6D4EE81848E5CA` |
| FTB Ultimine 2101.1.15 for NeoForge | `1393A85CEB6E4794450D5F06043E3A033278E31B86DE8E03950D8B87604B2213` |

The fixture placed two touching control blocks, a separate six-block cobblestone patch, a directly adjacent andesite block and one disconnected cobblestone. A survival player started with a fresh, unenchanted iron pickaxe. The driver used Minecraft's ordinary start/continue-destroy controls against the ray-picked block. It never removed quarry blocks, granted drops or set tool damage during either mining action.

| Input during one continuous mining action | Cobblestone broken | New cobblestone drops | Iron pickaxe damage |
|---|---:|---:|---|
| Ultimine key released | 1 of 2 touching control blocks | 1 | 0 → 1 |
| Default grave accent key held in Shapeless mode | 6 of 6 selected blocks | 6 | 1 → 7 |

Minecraft's keyboard handler received the registered grave accent key press with no menu open. The native FTB overlay showed **FTB Ultimine is active** and **Mining 6 blocks**. The network-synchronized selection matched the six cobblestone positions. Inventory Tweaks ReFoxed was loaded with its default container shortcut. The shared key worked in this in-world test without a rebind.

The adjacent andesite, the disconnected cobblestone and the second control block all survived. The seven drops were counted across the player's inventory and nearby item entities. The six-block action moved food exhaustion from 0.005 to 0.635 while displayed hunger remained full.

![FTB Ultimine’s active Shapeless overlay showing Mining 6 blocks in the survival quarry](ultimine-selection.png)

[Read the result recorded by the fixture](ultimine-receipt.txt).
