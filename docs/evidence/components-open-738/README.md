# Components on a quiet Project Table (#738)

Open the Components task and leave the table alone. The four icons arrive through normal slot updates.
Names, controls and page count need the first view packet. A changing machine can hide a missing update.

I recorded a [verdict](verdict.md) against anonymous labels before reading the
[source and release jar pins](builds.json). This is a scripted comparison by the implementer after
the [#484 observation](https://github.com/zekenaulty/Coppermine/issues/484#issuecomment-8138400204).

| Two openings per build | A · stock [report](A.json) | B · repair [report](B.json) |
| --- | --- | --- |
| Visible Eject buttons on All | 0, 0 | 4, 4 |
| All after waiting | Still 0 after 133 and 135 ticks | Still 4 after 135 and 134 ticks |
| Next page on All | Disabled | Enabled |
| Change to Storage | 4 rows, 1 enabled, no next page | 4 rows, 1 enabled, no next page |

Compare the second opening on [stock](A.png) and [repair](B.png) before any interaction.
Both have icons. B names the Barrel Drawer, shows one occupied slot out of 54 and page 1/5.
[Changing the category on stock](A-storage.png) also makes the rows appear.
The installed drawer and seven oak logs matched before and after both runs. No ejection was requested.

## Repeat

Build each pinned revision on Java 21 with
`bash gradlew --offline --project-cache-dir .gradle/copper-release -Pcoppermine -PcopperRelease jar`.
Use [McBotty](../../../tools/mcbotty/README.md) and `blind.py` with a fresh matched disposable client and
dedicated flat server per label. Seed 738, one Survival player named `QA_Conductor`, empty cursor,
English, 1280 × 800, GUI scale 2. Join with no screen open.

```sh
python3 tools/mcbotty/scenarios/components_open.py --game-dir CLIENT --server-dir SERVER --evidence OUT
```

The script stages one placed table and waits for the client to see it. The first setup on A read
the target too early, before any click. After adding the target wait, I ran the two visits against
the already staged table on A and from a fresh start on B. Both used the same interaction code.
A missing opening list fails after writing the report. A setup error is inconclusive.

Opening means the first sample after navigation settles. Frames establish visibility. For packet
counts, the dedicated `station_components_open` GameTest counts actual view payloads before ownership,
on opening, on idle ticks and after filling a drawer slot. No claim about a second viewer or every host.
