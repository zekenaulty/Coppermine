# Workshop parts commissions

## Connected survival fixture

The check uses Minecraft 1.21.1, NeoForge 21.1.268 and Copperline 0.7.1 in the disposable `PartsCounter` save. A private desktop keeps its client separate from the player's world and screen.

The fixture starts with an empty player inventory and an empty Project Table. A table was placed to test spending the commission immediately. The original four-stone kiln advancement is the only progression fact staged. FTB processes the advancement and manages quest completion and the individual item claims.

| Input checked before starting | SHA-256 |
|---|---|
| Copperline release JAR | `1E3884B3235A02C18EE017CA1880CDABE2FD79CBA58A1E2782DCF8D15CBD8B68` |
| Generated Fieldwork chapter | `D5496046C13DC228F12A193D6205E1223490B63758E32854C04532868F92EB91` |
| Generated English FTB text | `AC73329DAD960CC3C7A1EF110ED3DE9369ECDD58357B3E1997E29624A72CC7C5` |

## What reached the player

Before receiving any advancement, the player opened the [Project Table introduction](workshop-bench-intro.png). The card gives the shaped recipe, names the optional barrel and copper commission, and explains how to make a second batch of torches from a pinned recipe.

Once the original kiln advancement arrived, FTB completed both “Four stone for the sill” and [“Parts for a second kiln”](workshop-kiln-commission.png). Four reward buttons appeared on the native card. Activating each button yielded three chests, three hoppers, one furnace and two copper ingots. The client reported four claimed rewards and the server counted those exact items in the player's bag.

JEI placed the claimed stock in the [nine physical cells of the Project Table](workshop-commission-on-bench.png). Taking the result produced one Integrated Kiln and its fabrication advancement. The nine ingredients were gone from the player's bag and the table was empty. The test neither granted the reward items nor spawned a finished kiln.

[Connected-client receipt](workshop-rewards-receipt.txt). This connected check involved a single survival player. It did not measure claiming the same stack from two connected clients.

The [server checks for new and existing teams](commission-compatibility.md) cover the original four-stone trial, second-member claims and preservation of a previously claimed compass after an upgrade.
