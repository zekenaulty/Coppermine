# Network explorer on a 47-block branch

[Issue #232](https://github.com/zekenaulty/Coppermine/issues/232) · [QA checklist #414](https://github.com/zekenaulty/Coppermine/issues/414) · [Build 035e63b](https://github.com/zekenaulty/Coppermine/commit/035e63be3f9ec0ec205403d0d6a25f38c028ffb6) · December 25, 2026

At GUI scales 2 and 3 the explorer kept the same world face through rotation, reported the 32-block limit and returned to **Item sides** with east selected. All 47 block entities matched the baseline after each visit. At scale 3 the rotation hint ends in an ellipsis.

McBotty used two Creative clients at 960 × 720 on the same disposable Minecraft 1.21.1 dedicated server, superflat seed `672941`. Build digest `fb8f5692b20c29a74762dbab7993ceac640ee3cd2be23bc5899e501ba6af4efa`.

## Reproduce the branch

1. Place a south-facing Project Table at (110, 100, 110). Run 21 conduits east from x=111 through 131 on the same y and z.
2. At x=115 extend north to z=100 and south to z=119. At x=116, z=110 extend up through y=104. These arms add 10, 9 and 4 conduits respectively.
3. Put empty barrels at (112, 100, 109) and (112, 100, 111). Configure the first conduit west **To block** into the table. On the second, use **From block** north and **To block** south, all on white. The initially disabled Explore control and port edits were part of setup. Take the baseline once the east arm is open.
4. Open **Station → Item sides** with an empty cursor, pick **Right E**, then **Explore**. Advance one block, pick **N**, right-drag the map, then pick **S**. At scale 2 scroll once, press Home and exit with Esc. At scale 3 exit with Back.

The [table F3 view](north.png) shows the player looking north toward negative Z at the south-facing table. In the [barrel F3 view](barrel-f3.png) the player looks south toward positive Z at (112, 100, 109). The conduit at z=110 therefore touches that barrel's **south** face.

## Frame comparisons

| Check | GUI 2 · 480 × 360 | GUI 3 · 320 × 240 | Observation |
| --- | --- | --- | --- |
| East exit | [Entry](scale2-branch.png) | [Entry](scale3-branch.png) | Partial branch, block 2/32. The conduit at (111, 100, 110) faces west into the table's east side. Rule 1 shows **To · white**. |
| Next block, N | [Selected](scale2-pick.png) | [Selected](scale3-pick.png) | Block 3/32 is the barrel at (112, 100, 109). North is selected. |
| Right-drag | [Turned](scale2-turn.png) | [Turned](scale3-turn.png) | The view turns. The coordinates, north outline and **No visible link** stay with the same face. |
| S | [Contact](scale2-south.png) | [Contact](scale3-south.png) | South shows **Target face · south**, **To · Off**, **From · white**, consistent with extraction from the barrel. This is a settings view. Both barrels stayed empty. |
| Return | [Esc](scale2-return.png) | [Back](scale3-return.png) | Both show the table's **Item sides** page with **Right E** still highlighted. |

Both scales show all six direction controls and the rule values. The scale 3 map shows “Right-drag tur…” where scale 2 shows “Right-drag turns”. The N tooltip covers part of the link text until the pointer moves. The scale 3 return frame also shows JEI's warning about insufficient room for its bookmarks overlay.

## Read-only comparison and timing

RCON queried `data get block` for the table, 44 conduits and two barrels, including the part outside the displayed 32 blocks. The coordinate-keyed JSON snapshots before entry, after Esc and after Back were byte-identical. Each contained 47 replies and had SHA-256 `a05d1594fe69d86769beb8e0a0a77955a594cc7047f4e2ce856d0dcfb90db3e0`. This checks persisted differences between observations. It cannot detect a transient change reverted before the next read.

| McBotty command | Astra · GUI 2 | Bravo · GUI 3 |
| --- | ---: | ---: |
| Enter branch | 1.464 s | 2.876 s |
| Next block | 0.901 s | 1.055 s |
| Select N | 0.368 s | 1.048 s |
| Right-drag | 9.251 s | 19.618 s |
| Select S | 1.393 s | 1.210 s |
| Return | 0.742 s (Esc) | 0.739 s (Back) |

Each value is one wall-clock command duration on a shared software-rendered host (llvmpipe). Astra's window was inactive and Bravo's was active. A drag includes positioning, holding, three moves, four waits for game ticks and release. The drag distances also differed. These observations include bridge overhead and scheduling. They cannot isolate a GUI-scale cost or measure input-to-display latency.
