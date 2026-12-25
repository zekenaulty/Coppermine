# #560: a server that never finished stopping, and #300's two-player checks

A server stopped during or just after a Wilds search could spin on "Saving worlds" forever. `StaleChunkUnloadMixin` fixes that. "Without the fix" is `92124508`'s code, or main at `73d81a61`, which has the same game code. "With the fix" is `0e14d8c8`.

## Cause
1. A chunk waits to unload, then a search asks for it again. Minecraft puts it back in use and starts generating it.
2. The old unload task stays. While the chunk is generating, the task puts itself back on the queue each time it runs.
3. A stopping server empties that queue with no time limit, on the server thread. If the generation also needs that thread, neither ends.

[server-thread.txt](server-thread.txt) shows the server thread during one of the hangs. It matches the hang seen in [the two-player rtp run](../two-players-263-387/README.md).

## Proof
| Check | Without the fix | With the fix |
| --- | --- | --- |
| New GameTest: the old unload must not keep queuing itself | Fails, the only failure in the suite (run locally) | Passes, with all 1661 (CI) |
| Server stopped while a stale unload is live | **Hung 4 of 15** | **Hung 0 of 15** |

The live stops used diagnostic builds that stop the server by themselves, in a real gate search on seed 299, the moment a stale unload would queue itself again. The two builds differ only by the fix, and ran in turn on fresh worlds. A hang means still running 60 s later; the clean stops took 2 to 6 s.

| When it stopped | Without the fix | With the fix |
| --- | --- | --- |
| As soon as a stale unload is live | 1 of 5 | 0 of 5 |
| Also with unread chunks nearby | 0 of 2 | 0 of 2 |
| As the first, with 1.5 s more before chunks are saved | 3 of 8 | 0 of 8 |

The live counts alone could be luck (about 1 in 20), so the GameTest is the firmer proof.

Before these, plain stops 20 s into two searches were clean both without the fix (6 of 6) and with it (8 of 8). They show that ordinary stops still work and that the world reopens. They say nothing about the hang.

## Two teams at the gate, and restarts
`tools/mcbotty/scenarios/wilds_gate_shared.py`, with two clients on a loopback server, with the fix.

| Check | Result |
| --- | --- |
| A clearing prepared before a restart is still there after it | Alpha's home opened in 9 s. The chunks had to be read from disk first; without a restart it took 2 s |
| Another team searches meanwhile | Bravo's own search ran, with its own progress messages |
| The server stops during Bravo's search | Stopped normally. Bravo came back at the gate with no home, and Alpha in their own |
| Bravo tries again | Home in 53 s |
| Two teams start fresh searches within a second (seed 7) | Homes after 164 s and 304 s, 16.6 km apart. Neither player waited more than 12 s between progress messages |

[bravo-after-stop.webp](bravo-after-stop.webp): Bravo back at the gate after the stop, then home.

Without the fix, the first try at the restart check hung at the stop during Bravo's search.

The searches were slow because two clients and the server shared 4 cores and nearly all of the machine's memory. An earlier side-by-side run was thrown out: the machine ran out of memory, a client was killed and the server stalled.

## Not covered
- Closing a single-player world, which stops its server through the same Minecraft code.
- More than two teams at once in a live game. GameTests cover the limit of six.

[report.json](report.json) has every stop, both players' chat with times, and each search.
