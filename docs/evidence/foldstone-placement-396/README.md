# Does this barrel still belong to the original placement?

**The saved state alone cannot tell.** One Survival use installed an empty marked Copper Barrel. After a restart I copied it, removed the original and moved the copy back. The installed tag, position, inventory, drop list, advancement of the use counter and lack of a break all agreed with the original. Even a complete count of copies would have missed that last substitution.

[Held item](01-key.webp) · [Placed](02-placed.webp) · [After relaunch](03-rejoined.webp) · [Replacement](04-replacement.webp) · [Saved records and frame ticks](observations.json) · [Separate Foundry clearance check](fit/)

## What changed

The stamp was inert fixture data, with seat QA396, serial 71 and generation 1. Both sites are at Y −60, Z 40 in the Overworld. X 40 is the original. X 44 is the temporary copy. The coordinates below come from saved block entities. All observations retained the same 13 iron ingots in slot 3 and iron axe in slot 5. No dropped items appeared in the fixture chunk.

| After | World tick | Chunk last update | Stamped item in slot 0 | Installed X | Uses / breaks |
|---|---:|---:|---:|---|---|
| Issue | 4420 | 4420 | 1 | none | 0 / 0 |
| Ordinary use | 4813 | 4681 | 0 | 40 | 1 / 0 |
| First stop | 5198 | 4681 | 0 | 40 | 1 / 0 |
| Join after restart | 6684 | 5309 | 0 | 40 | 1 / 0 |
| Copy empty barrel | 8161 | 8161 | 0 | 40, 44 | 1 / 0 |
| Clear original | 8163 | 8163 | 0 | 44 | 1 / 0 |
| Move copy back | 8165 | 8165 | 0 | 40 | 1 / 0 |
| Final stop | 9638 | 8463 | 0 | 40 | 1 / 0 |

McBotty action `e26dcdce6979` at client tick 4639 was the single right-click. Both player statistics and the corresponding scoreboard objectives were checked. Missing scores start at zero. The inventory item is `coppermine:copper_barrel`. The saved block entity is `coppermine:tiered_barrel`. The custom data survived the conversion and every installed barrel had an empty Items list. Differing last-write times are normal.

## Reproduction and limits

Disposable loopback server and one McBotty client, Normal industry, Superflat seed 396, Survival, peaceful. Release `f48313f388c44e2fbac7b6bde1bf350b61d3ef7c`, SHA-256 `7a2954f0eb98a8689ef132d62357837354a4697ac2f7b7acaed93146415b3db9`. No placement adapter was installed.

Use the [McBotty preparation instructions](../../../tools/mcbotty/README.md) for a new pair named door396 and player DoorKeeper. Start both, then run [the scenario](../../../tools/mcbotty/scenarios/foldroom_placement.py) from the repository root.

```sh
python3 tools/mcbotty/scenarios/foldroom_placement.py place --evidence .local/door-replay
# Relaunch the same disposable server, keeping the client at the menu.
python3 tools/mcbotty/scenarios/foldroom_placement.py reopen --evidence .local/door-replay
```

The recorded run used the individual McBotty steps interactively. A long flush timed out the client after the restart observation. Rejoined and checked the player, counters and original barrel again before making the copy. A frame wait also expired after moving it back. Captured the frame after the crosshair identified the replacement, without repeating any mutation. Both server stops were normal. The consolidated script adds guards for a fresh fixture, the expected player and each intermediate result. Its checks were applied to all eight records and its save reader reproduced the stopped result. The full wrapper has yet to run uninterrupted.

The three administrative commands demonstrate ambiguous evidence in a disposable fixture. They do not establish a Survival duplication route. A normal save flush can establish what appeared in these files, not a cross-file atomic transaction. The census here covers one player and one chunk. A real adapter must account for other carriers and independently attest to uninterrupted installation. See the [binding protocol](../../audits/foldstone-396.md).
