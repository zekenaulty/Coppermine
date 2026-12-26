# Work Belt and Project Table on a server, with two players (#484)

Two clients (Alpha and Bravo) and a dedicated server, all from commit `2342598f` on one Linux machine, GUI scale 2, 1280×720. The belt and table code is the same on main `c492686a`. Nothing was lost or duplicated, and both screens matched the server after every round.

## One drawer, two players at once: 40 of 40

`belt_two_players.py` had both players act on one Project Table together, five rounds per case. The items had to end where the case should put them, and the server's own count of both players, the table and the ground had to equal what was put in. Both screens had to agree with it, then again after closing and reopening. `rounds.json` has every round.

| Case | What happened |
| --- | --- |
| Alpha stores 64, Bravo only watches | Bravo's screen shows them without a click |
| Both Shift-click the only stack | One player gets 64, the other nothing |
| Both left-click it, then close | One player carries 64 |
| Both right-click it (`halves.webp`) | 32 and 16 carried, 16 left |
| Both store 64 with Ctrl+Shift-click | 128 in the table |
| Alpha stores while Bravo takes | 64 in the table, 64 with Bravo |
| Eight fast Shift-clicks on four stacks | 256 items shared out, none over |
| Both click it, then lose the connection | The carried 64 is in that player's bag after rejoining |

In `halves.webp`, the stack in the second row is the one each player is carrying.

The check on where items end was added after the runs. All 40 recorded rounds pass it, and an untouched start fails it in every case.

The cases where a stack is carried were run twice. The first run didn't compare the table's count on screen while a stack was carried, so `rounds.json` holds the second.

## One player on the server
- **Gestures:** `belt_gestures.py` passed 14 of 14 (`gestures.json`). Closing now returns a carried stack to the belt, as #542 intended. Otherwise the results match single player.
- **Ways a carry can end:** `belt_carry.py` passed 18 of 18 (`carry.json`), including death, the Nether and losing the belt.

## Not covered
- **Real latency.** Everything ran over loopback.
- **Dragging with two players** ([one player's drags](../belt-drag-553/README.md) were checked later, #553) and **JEI's own buttons**, also [checked later](../belt-jei-555/README.md) with one player (#555).
- **Two players at a refinery, or with automation running.** Only a table with a Barrel Drawer was shared.
- **Reaching another player's worn belt.** Not tried.
- **Large counts on screen.** McBotty reads at most one stack per cell, so 128 and 256 were checked on the server only.

## Memory
Clients ran at `--heap 3584M` and the server at `3G`, on a 16 GB machine. Over about 30 minutes, neither client ran out of memory or needed a full garbage collection.
