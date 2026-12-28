# Project Table face after a JEI visit (#737)

The role belongs to the server. The face the player is looking at belongs to the open screen.
Rebuilding its controls should preserve that selection. Another screen should start with its own default.

We compared two anonymously labelled release builds after the [#484 session](https://github.com/zekenaulty/Coppermine/issues/484#issuecomment-8138400204).
The [decision](verdict.md) preceded the [identity and release jar SHA-256 disclosure](builds.json).
This is a scripted regression by the implementer. The original player observations are preserved separately.

| Check | [A](A.json) | [B](B.json) |
| --- | --- | --- |
| Face and role after R and Escape | All 6 pairs retained | Only Front retained |
| After Top Input → recipe → Output | Top Output only | Top Input and Front Output |
| Reserves → Station, another table, reopen original | Front Store on all three | Front Store on all three |
| Belt page, task and counted stock | Retained | Retained |

Compare [before R](before.png), [the recipe](recipe.png), [A on return](A.png) and [B on return](B.png).
Both return to the Item sides task on lower Belt page 5/5 with 15 brass sheets.
A is the repair at `091244a8` and B is the baseline at `085d0abb`. Only A still shows Top and Input. The replay reads the server's whole `TableItemSides` map after
the next click, restores Top Input, and checks each table still has seven logs and the belt still has 15 sheets.

## Repeat

Build each pinned revision with Java 21 and `bash gradlew --offline --project-cache-dir .gradle/copper-release -Pcoppermine -PcopperRelease jar`.
Use [McBotty](../../../tools/mcbotty/README.md) and `blind.py` to assign labels.
Join a fresh disposable dedicated flat overworld per run, seed 737, as the sole Survival player
`QA_Conductor` with an empty cursor. Use matching client and server jars, English, default JEI bindings,
1280 × 800, GUI scale 2. Start in the world with no menu open.

```sh
python3 tools/mcbotty/scenarios/table_face.py --game-dir CLIENT --server-dir SERVER --evidence OUT
```

The script stages two south-facing tables and a fresh five-page Work Belt. It exits unsuccessfully
after writing the report on a regression. A setup failure before the report is inconclusive.
The first A setup stopped on a world-wide dropped-item check before opening the table.
The interaction passed on that staging once the check cleared. The final replay checks for loose
items within 12 blocks of the tables and uses fresh worlds for both reports.

This covers one viewer, the placed table and an actual recipe round trip. No claim about a simultaneous
second player, other stations, every GUI scale or deliberate selection persistence across screens.
